package de.donutchat.gui.widget;

import de.donutchat.gui.Ui;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

/** Schlanker Slider mit Akzentfarbe. Der Zahlenwert steht im Textfeld daneben (siehe MainScreen). */
public class ModSlider extends SliderWidget {
    private final double min, max, step;
    private final DoubleConsumer setter;
    private final DoubleConsumer onChange;

    public ModSlider(int x, int y, int w, int h, double min, double max, double step,
                     DoubleSupplier getter, DoubleConsumer setter, DoubleConsumer onChange) {
        super(x, y, w, h, Text.empty(), norm(getter.getAsDouble(), min, max));
        this.min = min;
        this.max = max;
        this.step = step;
        this.setter = setter;
        this.onChange = onChange;
    }

    private static double norm(double v, double min, double max) {
        return Math.max(0, Math.min(1, (v - min) / (max - min)));
    }

    public double actual() {
        double v = min + value * (max - min);
        if (step > 0) v = Math.round(v / step) * step;
        return Math.max(min, Math.min(max, v));
    }

    /** Setzt den Slider von außen (z. B. nach Eingabe im Textfeld). */
    public void setActual(double v) { this.value = norm(v, min, max); }

    @Override protected void updateMessage() { }

    @Override
    protected void applyValue() {
        double v = actual();
        setter.accept(v);
        if (onChange != null) onChange.accept(v);
    }

    @Override
    public void renderWidget(DrawContext ctx, int mouseX, int mouseY, float delta) {
        int ty = getY() + (getHeight() - 4) / 2;
        Ui.roundRect(ctx, getX(), ty, getWidth(), 4, 2, Ui.ELEMENT_HOVER);
        Ui.roundRect(ctx, getX(), ty, Math.max(4, (int) (value * getWidth())), 4, 2, Ui.accent());
        int kx = getX() + (int) (value * (getWidth() - 8));
        Ui.roundRect(ctx, kx, getY() + 4, 8, getHeight() - 8, 3, isHovered() ? 0xFFFFFFFF : Ui.TEXT);
    }
}
