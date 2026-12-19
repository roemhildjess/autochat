package de.donutchat.core;

import de.donutchat.gui.MainScreen;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.client.MinecraftClient;

/** Client-Befehl: /autochat gui öffnet das GUI. */
public final class Commands {
    private static boolean pendingOpen;

    private Commands() {}

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommandManager.literal("autochat")
                        .then(ClientCommandManager.literal("gui").executes(ctx -> {
                            // Nicht sofort öffnen: der Chat-Screen schließt sich nach dem Befehl und würde das GUI überschreiben.
                            pendingOpen = true;
                            return 1;
                        }))));
    }

    /** Wird jeden Tick aufgerufen und öffnet das GUI, sobald der Chat zu ist. */
    public static void poll(MinecraftClient mc) {
        if (pendingOpen && mc.currentScreen == null) {
            pendingOpen = false;
            mc.setScreen(new MainScreen());
        }
    }
}
