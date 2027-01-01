package dev.mcoo.aerobatics.ui;

import dev.hiore.components.ComponentContext;
import dev.hiore.components.OreButton;
import dev.hiore.components.OreInteractive;
import dev.hiore.components.OreKeybind;
import dev.hiore.components.OreSlider;
import dev.hiore.components.OreToggle;
import dev.hiore.components.OreWidget;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.core.geom.Rect2f;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.ButtonVariant;
import net.minecraft.client.Minecraft;

import static dev.hiore.theme.ColorRole.*;
import static dev.mcoo.aerobatics.ui.PanelElements.*;

/**
 * Only replace the native background pass. HiOre's child keeps its own input,
 * focus, labels, conflict markers and keyboard / gamepad handling.
 */
final class VisionControl extends OreWidget {
    private static final int RECESS = 0xed111315;
    private final OreInteractive control;
    private final Feedback feedback = new Feedback();
    private float thumb = -1;

    static OreWidget skin(ComponentContext context, OreWidget child, int w, int h) {
        if (child instanceof OreButton || child instanceof OreToggle
                || child instanceof OreSlider || child instanceof OreKeybind) {
            return new VisionControl(context, (OreInteractive) child, w, h);
        }
        return child;
    }

    private VisionControl(ComponentContext context, OreInteractive control, int w, int h) {
        super(context);
        this.control = control;
        control.style().position(LayoutStyle.Position.ABSOLUTE).left(0).top(0).width(w).height(h);
        addChild(control);
    }

    @Override public void update(float dt) {
        super.update(dt);
        boolean reduced = context.theme().reducedMotion();
        feedback.update(control, dt, reduced);
        if (control instanceof OreToggle toggle) {
            float target = toggle.isOn() ? 1 : 0;
            thumb = thumb < 0 || reduced ? target : ease(thumb, target, dt);
        }
    }

    @Override public void renderBackground(IRenderContext g) {
        Rect2f b = control.bounds();
        if (b.isEmpty() || control.isQuarantined()) return;
        boolean focused = control.isEnabled() && control.isFocused()
                && (control.isFocusRingVisible() || Minecraft.getInstance().getLastInputType().isKeyboard());
        if (control instanceof OreSlider slider) {
            slider(g, b, slider, focused);
        } else if (control instanceof OreToggle toggle) {
            toggle(g, b, toggle, focused);
        } else {
            button(g, b, focused);
        }
    }

    private void button(IRenderContext g, Rect2f b, boolean focused) {
        if (!control.isEnabled()) {
            plate(g, b, 3, 0x21ffffff, 0);
            return;
        }
        int focus = focused ? color(FOCUS_RING) : 0;
        if (control instanceof OreKeybind key && (key.isConflict() || key.isCapturing())) {
            int edge = key.isConflict() ? color(DANGER_DEFAULT) : Panel.AMBER;
            plate(g, b, 3, focused ? focus : edge, key.isConflict() ? 0xb3392421 : 0xb3362c22);
            return;
        }
        boolean primary = control instanceof OreButton button && button.variant() == ButtonVariant.PRIMARY;
        feedback.outline(g, b, 3, primary ? 0x94ffffff : 0x3effffff, focus);
    }

    private void toggle(IRenderContext g, Rect2f b, OreToggle toggle, boolean focused) {
        // The state may be initialised after the panel has added the control.
        if (thumb < 0) thumb = toggle.isOn() ? 1 : 0;
        float x = b.x() + (b.width() - 30) * .5f, y = b.y() + (b.height() - 14) * .5f;
        boolean enabled = toggle.isEnabled();
        int edge = enabled ? feedback.tint(mix(0xff656969, 0xff989d9c, thumb), Panel.SILVER, Panel.ICE)
                : color(ACCENT_DISABLED);
        int lever = enabled ? feedback.tint(mix(0xff929696, Panel.SILVER, thumb), Panel.ICE, Panel.STEEL)
                : color(TEXT_DISABLED);
        if (focused) rect(g, x - 1, y - 1, 32, 16, color(FOCUS_RING));
        rect(g, x, y, 30, 14, edge);
        rect(g, x + 1, y + 1, 28, 12, RECESS);
        // Slide over the two fixed I / O legends, exposing only the active one at rest.
        rect(g, x + 7, y + 4, 2, 6, enabled ? Panel.AMBER : color(TEXT_DISABLED));
        rect(g, x + 19.5f, y + 4, 5, 6, enabled ? Panel.STEEL : color(TEXT_DISABLED));
        rect(g, x + 20.5f, y + 5, 3, 4, RECESS);
        float handle = x + 2 + 14 * thumb;
        rect(g, handle, y + 2, 12, 10, lever);
    }

    private void slider(IRenderContext g, Rect2f b, OreSlider slider, boolean focused) {
        float x = b.x(), y = b.y() + b.height() * .5f + 1;
        // Match HiOre's full-width drag mapping, including both endpoints.
        float at = x + b.width() * slider.value();
        boolean enabled = slider.isEnabled();
        int fill = enabled ? feedback.tint(Panel.SILVER, Panel.ICE, Panel.ICE) : color(ACCENT_DISABLED);
        for (int i = 0; i <= 4; i++) {
            float tick = x + b.width() * i / 4;
            rect(g, tick - .375f, y - 4.5f, .75f, 3, enabled ? 0x70e1e8e6 : 0x447b8080);
        }
        rect(g, x, y - .5f, b.width(), 1, 0x76878b8b);
        rect(g, x, y - .625f, at - x, 1.25f, fill);
        int marker = !enabled ? color(TEXT_DISABLED) : focused ? Panel.AMBER
                : feedback.tint(Panel.SILVER, Panel.ICE, Panel.AMBER);
        if (focused) rect(g, at - 5, y - 7, 10, 14, color(FOCUS_RING));
        rect(g, at - 4, y - 6.5f, 8, 13, RECESS);
        rect(g, at - 3, y - 5.5f, 6, 11, marker);
        rect(g, at - .75f, y - 3.5f, 1.5f, 7, RECESS);
    }
}
