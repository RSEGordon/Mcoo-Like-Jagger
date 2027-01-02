package dev.mcoo.aerobatics.ui;

import dev.hiore.components.IconKey;
import dev.hiore.components.LiteralText;
import dev.hiore.components.OreInteractive;
import dev.hiore.components.OreWidget;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.core.geom.Rect2f;
import dev.hiore.theme.ControlState;
import dev.hiore.theme.SoundRole;
import dev.hiore.theme.TypeRole;
import net.minecraft.client.Minecraft;

import static dev.hiore.theme.ColorRole.*;
import static dev.mcoo.aerobatics.ui.AerobaticsScreen.tr;
import static dev.mcoo.aerobatics.ui.PanelElements.*;

/** A single focusable target including icon, title and selected indicator. */
final class NavItem extends OreInteractive {
    private static final int RAIL_TEXT = 38;
    private final String id;
    private final IconKey icon;
    private final LiteralText title;
    private final TypeRole font;
    private final boolean selected;
    private final Runnable action;
    private final float textY, textWidth;
    private final Rect2f indicator = new Rect2f();
    private final Feedback feedback = new Feedback();

    NavItem(Panel panel, String id, String icon, String title, boolean selected, Runnable action,
            int x, int y, int width, int height) {
        super(panel.components());
        this.id = id;
        this.icon = icon == null ? null : HiOreHub.key(icon);
        this.title = new LiteralText(title);
        this.selected = selected;
        this.action = action;
        font = id.equals("about") ? TypeRole.LABEL : TypeRole.BODY;
        var metrics = context.textMeasurer().measure(this.title, font, 0);
        textY = textCenterY(0, height, metrics);
        textWidth = metrics.width();
        panel.put(this, x, y, width == 0 ? Math.round(textWidth) + 16 : width, height);
    }

    static void shortcuts(Panel links, String leftId, Runnable leftAction, String rightId, Runnable rightAction) {
        links.rule(4, 0, links.width - 8);
        int half = links.width / 2;
        var left = new NavItem(links, leftId, leftId, "", false, leftAction, 6, 24, half - 12, 40);
        var right = new NavItem(links, rightId, rightId, "", false, rightAction, half + 6, 24, half - 12, 40);
        // A shared caption keeps the labels inside the rail even at small GUI scales.
        links.put(new OreWidget(links.components()) {
            final LiteralText leftLabel = new LiteralText(tr(leftId));
            final LiteralText rightLabel = new LiteralText(tr(rightId));

            @Override public void renderForeground(IRenderContext ctx) {
                var label = left.hot() ? leftLabel : right.hot() ? rightLabel
                        : left.focusVisible() ? leftLabel : right.focusVisible() ? rightLabel : null;
                if (label == null) return;
                var b = bounds();
                var m = context.textMeasurer().measure(label, TypeRole.LABEL, 0);
                textClipped(ctx, label, b.x() + (b.width() - m.width()) * .5f,
                        textCenterY(b.y(), b.height(), m), TypeRole.LABEL, ACCENT_HIGHLIGHT, b);
            }
        }, 0, 3, links.width, 20);
    }

    boolean highlighted() { return hot() || focusVisible(); }

    private boolean hot() {
        return state() == ControlState.HOVER || state() == ControlState.PRESSED;
    }

    private boolean focusVisible() {
        // HiOre can move keyboard focus without toggling the optional ring flag.
        return isEnabled() && isFocused()
                && (isFocusRingVisible() || Minecraft.getInstance().getLastInputType().isKeyboard());
    }

    @Override protected void activate() {
        context.sound().play(SoundRole.CLICK, 1, 1);
        action.run();
    }

    @Override public void update(float dt) {
        super.update(dt);
        if (Panel.vision(context)) feedback.update(this, dt, context.theme().reducedMotion());
    }

    @Override public void renderBackground(IRenderContext ctx) {
        var b = bounds();
        boolean hot = hot();
        if (Panel.vision(context)) {
            renderHud(ctx, b, hot);
            return;
        }
        if (icon == null) {
            if (selected || hot) ctx.submitSdfRect(indicator.set(b.x() + 8, b.y() + b.height() - 2,
                    textWidth, 2), selected ? Panel.PINK : color(TEXT_MUTED), 1, 0);
        } else {
            if (selected || hot) ctx.submitSdfRect(b, selected ? Panel.SOFT : color(SURFACE_RAISED_DEFAULT), 7, 0);
            boolean iconOnly = title.text().isEmpty();
            int size = iconOnly && b.height() >= 36 ? 22 : 16;
            icon(ctx, icon, b.x() + (iconOnly ? (b.width() - size) / 2 : 10),
                    b.y() + (b.height() - size) / 2, size,
                    selected || focusVisible() ? ACCENT_HIGHLIGHT : hot ? ICON_PRIMARY : ICON_MUTED);
            if (selected) icon(ctx, HiOreHub.key("chevron"), b.x() + b.width() - 21,
                    b.y() + (b.height() - 11) / 2, 11, ACCENT_HIGHLIGHT);
        }
        drawFocus(ctx);
    }

    private void renderHud(IRenderContext ctx, Rect2f b, boolean hot) {
        boolean focused = focusVisible();
        feedback.outline(ctx, b, 5, selected ? 0xa8ffffff : 0x00ffffff,
                focused ? color(FOCUS_RING) : 0);
        if (icon != null) {
            boolean iconOnly = title.text().isEmpty();
            int size = b.height() >= 36 ? 22 : 18;
            float centerY = b.y() + b.height() * .5f;
            float left = iconOnly ? (b.width() - size) * .5f : 21 - size * .5f;
            icon(ctx, icon, b.x() + left, centerY - size * .5f, size,
                    focused ? FOCUS_RING : selected || hot ? ICON_PRIMARY : ICON_MUTED);
        }
    }

    @Override public void renderForeground(IRenderContext ctx) {
        if (title.text().isEmpty()) return;
        if (Panel.vision(context)) {
            float left = icon == null ? (bounds().width() - textWidth) * .5f : RAIL_TEXT;
            textClipped(ctx, title, bounds().x() + left, bounds().y() + textY, font,
                    selected || hot() || focusVisible() ? TEXT_PRIMARY : TEXT_MUTED, bounds());
            return;
        }
        textClipped(ctx, title, bounds().x() + (icon == null ? 8 : 34), bounds().y() + textY,
                font, selected ? (icon == null ? TEXT_PRIMARY : ACCENT_HIGHLIGHT)
                        : state() == ControlState.DEFAULT ? TEXT_SECONDARY : TEXT_PRIMARY, bounds());
    }
}
