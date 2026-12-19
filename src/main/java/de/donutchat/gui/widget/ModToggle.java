package de.donutchat.gui.widget;

import de.donutchat.gui.Ui;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Toggle-Switch (Pille mit animiertem Knopf). Liest den Zustand jedes Frame aus dem Supplier. */
public class ModToggle extends ButtonWidget {
    private final BooleanSupplier state;
    private float anim = -1;

    public ModToggle(int x, int y, BooleanSupplier state, Consumer<Boolean> setter) {
        // voller Name: ButtonWidget.Text würde sonst net.minecraft.text.Text verdecken
        super(x, y, 30, 20, net.minecraft.text.Text.empty(),
                b -> setter.accept(!state.getAsBoolean()), DEFAULT_NARRATION_SUPPLIER);
        this.state = state;
        setAlpha(0f); // Vanilla-Button-Textur ausblenden
    }

    @Override
    public void drawIcon(DrawContext ctx, int mouseX, int mouseY, float delta) {
        float target = state.getAsBoolean() ? 1f : 0f;
        if (anim < 0) anim = target;
        anim += (target - anim) * 0.3f;
        int ty = getY() + (getHeight() - 14) / 2;
        int track = Ui.lerp(isHovered() ? Ui.ELEMENT_HOVER : Ui.ELEMENT, Ui.accent(), anim);
        Ui.roundRect(ctx, getX(), ty, 30, 14, 7, track);
        Ui.roundRect(ctx, getX() + 2 + (int) (anim * 16), ty + 2, 10, 10, 5, Ui.TEXT);
    }
}
