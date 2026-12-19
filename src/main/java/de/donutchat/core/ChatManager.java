package de.donutchat.core;

import de.donutchat.DonutChatMod;
import de.donutchat.config.ConfigManager;
import de.donutchat.config.ModConfig;
import de.donutchat.config.ModConfig.Entry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Tick-basierter Scheduler: wählt Nachrichten, hält Intervalle/Limits ein und sendet sie.
 * Alle Methoden laufen auf dem Client-Thread (Tick- und Nachrichten-Events).
 */
public final class ChatManager {
    private static final ChatManager INSTANCE = new ChatManager();
    public static ChatManager get() { return INSTANCE; }

    private static final int MAX_LEN = 256;
    private static final String ALNUM = "abcdefghijklmnopqrstuvwxyz0123456789";

    private final Random rng = new Random();
    private final Deque<Long> sendTimes = new ArrayDeque<>();

    private boolean enabled, wasOnServer, warnedEmpty;
    private long nextSendAt, joinTime, enabledAt, lastOtherChat;
    private int sessionSent, enabledSent, seqIndex;
    private Entry lastEntry;
    private String lastText = "";
    private String lastShown = "–";
    private String status = "Aus";
    private volatile String emergencyReason;

    private ChatManager() {}

    private static ModConfig cfg() { return ConfigManager.get(); }

    // ------------------------------------------------------------ Status (für GUI/HUD)

    public boolean isEnabled() { return enabled; }
    public String status() { return status; }
    public String lastSent() { return lastShown; }
    public int sessionSent() { return sessionSent; }
    public long totalSent() { return cfg().totalSent; }
    public double secondsUntilNext() {
        return enabled ? Math.max(0, (nextSendAt - System.currentTimeMillis()) / 1000.0) : 0;
    }

    // ------------------------------------------------------------ Steuerung

    public void setEnabled(boolean on) {
        if (on == enabled) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (on) {
            if (!isActiveServer(mc)) {
                notifyUser(mc, "Nicht auf dem konfigurierten Server verbunden – Auto-Chat bleibt aus.", true);
                return;
            }
            long now = System.currentTimeMillis();
            enabled = true;
            enabledAt = now;
            enabledSent = 0;
            warnedEmpty = false;
            emergencyReason = null;
            nextSendAt = Math.max(joinTime + (long) (cfg().startDelay * 1000), now + 2000);
            status = "Aktiv";
            notifyUser(mc, "Auto-Chat aktiviert.", false);
        } else {
            stop("Auto-Chat deaktiviert.", false);
        }
    }

    private void stop(String reason, boolean error) {
        enabled = false;
        status = "Aus";
        notifyUser(MinecraftClient.getInstance(), reason, error);
    }

    public void onDisconnect() {
        enabled = false;
        wasOnServer = false;
        status = "Aus";
        sendTimes.clear();
        ConfigManager.save();
    }

    // ------------------------------------------------------------ Eingehende Nachrichten

    public void onIncoming(String raw) {
        if (raw == null || raw.isEmpty()) return;
        if (!lastText.isEmpty() && raw.contains(lastText)) return; // eigenes Echo ignorieren
        lastOtherChat = System.currentTimeMillis();
        ModConfig c = cfg();
        if (enabled && c.emergencyStop) {
            String low = raw.toLowerCase(Locale.ROOT);
            for (String k : c.emergencyKeywords) {
                if (k != null && !k.isBlank() && low.contains(k.toLowerCase(Locale.ROOT))) {
                    emergencyReason = "Schlüsselwort \"" + k + "\" erkannt";
                    break;
                }
            }
        }
    }

    // ------------------------------------------------------------ Tick

    public void tick(MinecraftClient mc) {
        long now = System.currentTimeMillis();
        boolean on = isActiveServer(mc);

        if (on && !wasOnServer) {
            joinTime = now;
            sessionSent = 0;
        }
        if (!on && wasOnServer && enabled) {
            enabled = false; // Verbindung/Server verlassen
        }
        wasOnServer = on;

        if (!on) { status = "Nicht verbunden"; return; }
        if (!enabled) { status = "Aus"; return; }

        ModConfig c = cfg();

        String er = emergencyReason;
        if (er != null) {
            emergencyReason = null;
            stop("NOTFALL-STOPP: " + er + ". Auto-Chat wurde ausgeschaltet.", true);
            return;
        }
        if (c.autoPauseAfterMessages > 0 && enabledSent >= c.autoPauseAfterMessages) {
            stop("Auto-Pause: " + enabledSent + " Nachrichten gesendet.", false);
            return;
        }
        if (c.autoPauseAfterMinutes > 0 && now - enabledAt >= c.autoPauseAfterMinutes * 60_000L) {
            stop("Auto-Pause: " + c.autoPauseAfterMinutes + " Minuten erreicht.", false);
            return;
        }
        if (now < joinTime + (long) (c.startDelay * 1000)) { status = "Start-Verzögerung"; return; }
        if (c.pauseOnOthers && now - lastOtherChat < (long) (c.pauseOthersSeconds * 1000)) {
            status = "Pausiert (Chat-Aktivität)";
            return;
        }
        if (now < nextSendAt) { status = "Aktiv"; return; }

        // Limits pro Minute / Stunde
        while (!sendTimes.isEmpty() && sendTimes.peekFirst() < now - 3_600_000L) sendTimes.pollFirst();
        int perMinute = 0;
        for (long t : sendTimes) if (t >= now - 60_000L) perMinute++;
        if ((c.maxPerHour > 0 && sendTimes.size() >= c.maxPerHour)
                || (c.maxPerMinute > 0 && perMinute >= c.maxPerMinute)) {
            status = "Limit erreicht";
            return;
        }

        Entry e = pick();
        if (e == null) {
            status = "Keine aktive Nachricht";
            if (!warnedEmpty) {
                notifyUser(mc, "Keine aktivierten Nachrichten in der Liste – nichts zu senden.", true);
                warnedEmpty = true;
            }
            nextSendAt = now + 2000;
            return;
        }
        warnedEmpty = false;
        status = "Aktiv";
        send(mc, e, now);
    }

    // ------------------------------------------------------------ Senden

    private void send(MinecraftClient mc, Entry e, long now) {
        ModConfig c = cfg();
        String text = resolve(e.text, mc);
        if (c.suffixEnabled && !text.startsWith("/")) text = text + " " + randomSuffix(c.suffixLength);
        if (text.isBlank()) { nextSendAt = now + 1000; return; }
        if (text.length() > MAX_LEN) {
            notifyUser(mc, "Nachricht zu lang (" + text.length() + "/" + MAX_LEN + ") – übersprungen.", true);
            lastEntry = e;
            nextSendAt = now + computeDelay(e);
            return;
        }
        try {
            ClientPlayNetworkHandler handler = mc.getNetworkHandler();
            if (handler == null) return;
            if (text.startsWith("/")) handler.sendChatCommand(text.substring(1)); // Befehle getrennt
            else handler.sendChatMessage(text);
        } catch (Throwable t) {
            DonutChatMod.LOGGER.error("Senden fehlgeschlagen", t);
            stop("Senden fehlgeschlagen (" + t.getClass().getSimpleName() + ") – Auto-Chat gestoppt.", true);
            return;
        }
        lastText = text;
        lastShown = text;
        lastEntry = e;
        sendTimes.addLast(now);
        sessionSent++;
        enabledSent++;
        c.totalSent++;
        ConfigManager.save();
        nextSendAt = now + computeDelay(e);
    }

    private long computeDelay(Entry e) {
        ModConfig c = cfg();
        double lo = Math.min(c.minInterval, c.maxInterval);
        double hi = Math.max(c.minInterval, c.maxInterval);
        double base = (e != null && e.interval > 0) ? e.interval : lo + rng.nextDouble() * (hi - lo);
        base = Math.max(base, c.minGap);                       // Mindestabstand
        if (c.humanizer) base += rng.nextDouble() * c.jitterMax; // Jitter
        base += c.cooldown;                                    // Cooldown nach dem Senden
        return (long) (base * 1000);
    }

    // ------------------------------------------------------------ Auswahl

    private Entry pick() {
        ModConfig c = cfg();
        List<Entry> all = c.messages;
        int n = all.size();
        if (n == 0) return null;

        if (c.mode == ModConfig.Mode.SEQUENTIAL) {
            for (int k = 0; k < n; k++) {
                int i = (seqIndex + k) % n;
                if (usable(all.get(i))) { seqIndex = (i + 1) % n; return all.get(i); }
            }
            return null;
        }
        List<Entry> cand = new ArrayList<>();
        for (Entry e : all) if (usable(e)) cand.add(e);
        if (cand.isEmpty()) return null;
        if (c.mode == ModConfig.Mode.RANDOM_NO_REPEAT && cand.size() > 1) cand.remove(lastEntry);

        double sum = 0;
        for (Entry e : cand) sum += Math.max(0.0001, e.weight);
        double r = rng.nextDouble() * sum;
        for (Entry e : cand) {
            r -= Math.max(0.0001, e.weight);
            if (r <= 0) return e;
        }
        return cand.get(cand.size() - 1);
    }

    private static boolean usable(Entry e) {
        return e != null && e.enabled && e.text != null && !e.text.isBlank();
    }

    // ------------------------------------------------------------ Hilfsfunktionen

    private String resolve(String t, MinecraftClient mc) {
        String player = mc.player != null ? mc.player.getName().getString() : "";
        return t.replace("{player}", player)
                .replace("{time}", LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")))
                .replace("{random}", String.valueOf(rng.nextInt(1000)))
                .replace("{counter}", String.valueOf(cfg().totalSent + 1))
                .strip();
    }

    private String randomSuffix(int len) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < len; i++) sb.append(ALNUM.charAt(rng.nextInt(ALNUM.length())));
        return sb.toString();
    }

    public static boolean isActiveServer(MinecraftClient mc) {
        if (mc.player == null || mc.getNetworkHandler() == null) return false;
        ModConfig c = cfg();
        if (!c.onlyOnServer) return true;
        ServerInfo si = mc.getCurrentServerEntry();
        if (si == null || si.address == null) return false;
        String addr = si.address.toLowerCase(Locale.ROOT);
        for (String s : c.serverAddress.split("[,;\\s]+")) {
            if (!s.isBlank() && addr.contains(s.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }

    private void notifyUser(MinecraftClient mc, String msg, boolean error) {
        mc.execute(() -> {
            if (mc.player == null || mc.inGameHud == null) return;
            mc.inGameHud.getChatHud().addMessage(
                    Text.literal("[AutoChat] ").formatted(Formatting.AQUA)
                            .append(Text.literal(msg).formatted(error ? Formatting.RED : Formatting.GRAY)));
        });
    }
}
