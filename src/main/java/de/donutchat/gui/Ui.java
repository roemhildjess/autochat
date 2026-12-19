package de.donutchat.gui;

import de.donutchat.config.ConfigManager;
import net.minecraft.client.gui.DrawContext;

/** Farben und Zeichen-Helfer für das dunkle, minimalistische Theme. */
public final class Ui {
    public static final int BG = 0xFF181920;
    public static final int SIDEBAR = 0xFF121319;
    public static final int ROW = 0xFF21232C;
    public static final int ELEMENT = 0xFF2D303B;
    public static final int ELEMENT_HOVER = 0xFF3C4050;
    public static final int TEXT = 0xFFE8E9EE;
    public static final int DIM = 0xFF8B8FA0;
    public static final int WARN = 0xFFE5534B;
    public static final int OK = 0xFF4CC38A;

    private Ui() {}

    public static int accent() { return ConfigManager.get().accent | 0xFF000000; }

    public static int lerp(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int r = (int) (((a >> 16) & 255) + ((((b >> 16) & 255) - ((a >> 16) & 255)) * t));
        int g = (int) (((a >> 8) & 255) + ((((b >> 8) & 255) - ((a >> 8) & 255)) * t));
        int bl = (int) ((a & 255) + (((b & 255) - (a & 255)) * t));
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** Rechteck mit abgerundeten Ecken (Radius r), nur mit fill() gezeichnet. */
    public static void roundRect(DrawContext c, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) return;
        r = Math.max(0, Math.min(r, Math.min(w, h) / 2));
        c.fill(x, y + r, x + w, y + h - r, color);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int dx = r - (int) Math.round(Math.sqrt(r * r - dy * dy));
            c.fill(x + dx, y + i, x + w - dx, y + i + 1, color);
            c.fill(x + dx, y + h - i - 1, x + w - dx, y + h - i, color);
        }
    }
}
