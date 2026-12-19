package de.donutchat.hud;

import de.donutchat.DonutChatMod;
import de.donutchat.config.ConfigManager;
import de.donutchat.config.ModConfig;
import de.donutchat.core.ChatManager;
import de.donutchat.gui.Ui;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Optionales HUD-Overlay: Status, Countdown, Zähler, letzte Nachricht. */
public final class HudRenderer {
    private HudRenderer() {}

    public static void register() {
        HudElementRegistry.addLast(Identifier.of(DonutChatMod.MOD_ID, "hud"), HudRenderer::render);
    }

    private record Line(String text, int color) {}

    private static void render(DrawContext ctx, RenderTickCounter tick) {
        MinecraftClient mc = MinecraftClient.getInstance();
        ModConfig c = ConfigManager.get();
        if (!c.hudEnabled || mc.player == null || mc.options.hudHidden) return;

        ChatManager m = ChatManager.get();
        TextRenderer f = mc.textRenderer;

        List<Line> lines = new ArrayList<>();
        lines.add(new Line("AutoChat: " + (m.isEnabled() ? "AN" : "AUS"), m.isEnabled() ? Ui.OK : Ui.WARN));
        lines.add(new Line("Status: " + m.status(), Ui.TEXT));
        if (c.hudShowCountdown && m.isEnabled()) {
            lines.add(new Line(String.format(Locale.ROOT, "Nächste in: %.1f s", m.secondsUntilNext()), Ui.TEXT));
        }
        lines.add(new Line("Gesendet: " + m.sessionSent() + " (gesamt " + m.totalSent() + ")", Ui.DIM));
        if (c.hudShowLast) {
            lines.add(new Line("Zuletzt: " + f.trimToWidth(m.lastSent(), 150), Ui.DIM));
        }

        int w = 0;
        for (Line l : lines) w = Math.max(w, f.getWidth(l.text()));
        w += 14;
        int h = lines.size() * 10 + 6;

        float s = (float) c.hudScale;
        float sw = ctx.getScaledWindowWidth() / s;
        float sh = ctx.getScaledWindowHeight() / s;
        int x = (int) (c.hudX * Math.max(0, sw - w));
        int y = (int) (c.hudY * Math.max(0, sh - h));

        var matrices = ctx.getMatrices();
        matrices.pushMatrix();
        matrices.scale(s, s);
        Ui.roundRect(ctx, x, y, w, h, 4, 0xC0121319);
        ctx.fill(x + 2, y + 4, x + 4, y + h - 4, Ui.accent());
        int ty = y + 4;
        for (Line l : lines) {
            ctx.drawText(f, l.text(), x + 8, ty, l.color(), false);
            ty += 10;
        }
        matrices.popMatrix();
    }
}
