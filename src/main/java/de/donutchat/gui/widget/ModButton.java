package de.donutchat.gui.widget;

import de.donutchat.gui.Ui;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Flacher Button mit abgerundeten Ecken und weicher Hover-Animation. */
public class ModButton extends ButtonWidget {
    private float hover;
    private boolean accentStyle;

    public ModButton(int x, int y, int w, int h, String label, PressAction action) {
        super(x, y, w, h, Text.literal(label), action, DEFAULT_NARRATION_SUPPLIER);
    }

    public ModButton accent(boolean a) { this.accentStyle = a; return this; }

    public void setLabel(String s) { setMessage(Text.literal(s)); }

    @Override
    public void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
        float target = (active && isHovered()) ? 1f : 0f;
        hover += (target - hover) * 0.3f;
        int base = accentStyle ? Ui.accent() : Ui.ELEMENT;
        int high = accentStyle ? Ui.lerp(Ui.accent(), 0xFFFFFFFF, 0.2f) : Ui.ELEMENT_HOVER;
        Ui.roundRect(ctx, getX(), getY(), getWidth(), getHeight(), 3, Ui.lerp(base, high, hover));
        TextRenderer f = MinecraftClient.getInstance().textRenderer;
        String s = f.trimToWidth(getMessage().getString(), getWidth() - 4);
        ctx.drawText(f, s, getX() + (getWidth() - f.getWidth(s)) / 2,
                getY() + (getHeight() - 8) / 2, active ? Ui.TEXT : Ui.DIM, false);
    }
}
