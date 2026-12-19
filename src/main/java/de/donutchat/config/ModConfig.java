package de.donutchat.config;

import java.util.ArrayList;
import java.util.List;

/** Alle persistenten Einstellungen (wird per Gson als JSON gespeichert). */
public class ModConfig {

    /** Eine Chat-Nachricht der Liste. */
    public static class Entry {
        public String text = "";
        public boolean enabled = true;
        /** Gewicht für die Zufallsauswahl (höher = wahrscheinlicher). */
        public double weight = 1.0;
        /** Eigenes festes Intervall in Sekunden; 0 = globales Min/Max verwenden. */
        public double interval = 0.0;

        public Entry() {}
        public Entry(String text) { this.text = text; }

        public Entry copy() {
            Entry e = new Entry(text);
            e.enabled = enabled;
            e.weight = weight;
            e.interval = interval;
            return e;
        }
    }

    public enum Mode {
        RANDOM("Zufällig"),
        SEQUENTIAL("Der Reihe nach"),
        RANDOM_NO_REPEAT("Zufällig ohne Wiederholung");

        public final String label;
        Mode(String label) { this.label = label; }
        public Mode next() { return values()[(ordinal() + 1) % values().length]; }
    }

    // --- Nachrichten ---
    public List<Entry> messages = new ArrayList<>();
    public Mode mode = Mode.RANDOM;
    public boolean suffixEnabled = false;
    public int suffixLength = 3;

    // --- Timing ---
    public double minInterval = 30;
    public double maxInterval = 60;
    public boolean humanizer = true;
    public double jitterMax = 3;
    public double startDelay = 10;
    public double cooldown = 0;
    public double minGap = 5;
    public boolean pauseOnOthers = false;
    public double pauseOthersSeconds = 5;
    public int maxPerMinute = 4;
    public int maxPerHour = 150;
    public int autoPauseAfterMessages = 0;
    public int autoPauseAfterMinutes = 0;

    // --- Allgemein ---
    public boolean onlyOnServer = true;
    public String serverAddress = "donutsmp.net";
    public int accent = 0xFF5865F2;
    public long totalSent = 0;

    // --- Sicherheit ---
    public boolean emergencyStop = true;
    public List<String> emergencyKeywords = new ArrayList<>(List.of(
            "you have been muted", "you are muted", "warning", "warned",
            "kicked", "banned", "slow down", "spam", "verwarn", "stumm"));

    // --- HUD ---
    public boolean hudEnabled = true;
    public double hudX = 0.01;   // 0..1 (Anteil des Bildschirms)
    public double hudY = 0.30;
    public double hudScale = 1.0;
    public boolean hudShowLast = true;
    public boolean hudShowCountdown = true;
}
