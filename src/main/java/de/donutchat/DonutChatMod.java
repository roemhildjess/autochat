package de.donutchat;

import de.donutchat.config.ConfigManager;
import de.donutchat.core.ChatManager;
import de.donutchat.core.Keybinds;
import de.donutchat.hud.HudRenderer;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Einstiegspunkt: registriert Config, Keybinds, HUD, Tick-Scheduler und Chat-Events. */
public class DonutChatMod implements ClientModInitializer {
    public static final String MOD_ID = "donutautochat";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitializeClient() {
        ConfigManager.load();
        Keybinds.register();
        HudRenderer.register();

        // Scheduler läuft einmal pro Client-Tick (alle Zugriffe auf dem Client-Thread)
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            Keybinds.poll(mc);
            ChatManager.get().tick(mc);
        });

        // Eingehende Nachrichten: Chat-Aktivität erkennen + Notfall-Stopp
        ClientReceiveMessageEvents.GAME.register((msg, overlay) -> {
            if (!overlay) ChatManager.get().onIncoming(msg.getString());
        });
        ClientReceiveMessageEvents.CHAT.register((msg, signed, sender, params, ts) ->
                ChatManager.get().onIncoming(msg.getString()));

        // Beim Trennen immer stoppen
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> ChatManager.get().onDisconnect());

        LOGGER.info("DonutAutoChat geladen.");
    }
}
