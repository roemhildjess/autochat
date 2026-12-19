package de.donutchat.core;

import de.donutchat.DonutChatMod;
import de.donutchat.gui.MainScreen;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

/** Frei belegbare Minecraft-Keybindings (Steuerung → Tastenbelegung → DonutAutoChat). */
public final class Keybinds {
    public static KeyBinding toggle;
    public static KeyBinding openGui;

    private Keybinds() {}

    public static void register() {
        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of(DonutChatMod.MOD_ID, "main"));
        // Toggle ist standardmäßig unbelegt (keine Konflikte) – in den Steuerungs-Einstellungen belegen.
        toggle = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.donutautochat.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, cat));
        openGui = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.donutautochat.gui", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, cat));
    }

    public static void poll(MinecraftClient mc) {
        while (toggle.wasPressed()) {
            ChatManager.get().setEnabled(!ChatManager.get().isEnabled());
        }
        while (openGui.wasPressed()) {
            if (mc.currentScreen == null) mc.setScreen(new MainScreen());
        }
    }
}
