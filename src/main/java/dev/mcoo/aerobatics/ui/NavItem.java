package dev.mcoo.aerobatics.ui;

import dev.hiore.components.IconKey;
import dev.hiore.components.LiteralText;
import dev.hiore.components.OreInteractive;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.core.geom.Rect2f;
import dev.hiore.theme.ControlState;
import dev.hiore.theme.SoundRole;
import dev.hiore.theme.TypeRole;

import static dev.hiore.theme.ColorRole.*;

/** A single focusable target including icon, title and selected indicator. */
final class NavItem extends OreInteractive {
    private final String id;
    private final IconKey icon;
    private final LiteralText title;
    private final boolean selected;
    private final Runnable action;
    private final float textY, textWidth;
    private final Rect2f indicator = new Rect2f();

    NavItem(Panel panel, String id, String icon, String title, boolean selected, Runnable action,
            int x, int y, int width, int height) {
        super(panel.components());
        this.id = id;
        this.icon = icon == null ? null : HiOreHub.key(icon);
        this.title = new LiteralText(title);
        this.selected = selected;
        this.action = action;
        var metrics = context.textMeasurer().measure(this.title, TypeRole.BODY, 0);
        textY = textCenterY(0, height, metrics);
        textWidth = metrics.width();
        panel.put(this, x, y, width == 0 ? Math.round(textWidth) + 16 : width, height);
    }

    @Override protected void activate() {
        context.sound().play(SoundRole.CLICK, 1, 1);
        action.run();
    }

    @Override public void renderBackground(IRenderContext ctx) {
        var b = bounds();
        boolean hot = state() == ControlState.HOVER || state() == ControlState.PRESSED;
        if (icon == null) {
            if (selected || hot) ctx.submitSdfRect(indicator.set(b.x() + 8, b.y() + b.height() - 2,
                    textWidth, 2), selected ? Panel.PINK : color(TEXT_MUTED), 1, 0);
        } else {
            if (selected || hot) ctx.submitSdfRect(b, selected ? Panel.SOFT : color(SURFACE_RAISED_DEFAULT), 7, 0);
            icon(ctx, icon, b.x() + (title.text().isEmpty() ? (b.width() - 16) / 2 : 10),
                    b.y() + (b.height() - 16) / 2, 16, selected ? ACCENT_HIGHLIGHT : hot ? ICON_PRIMARY : ICON_MUTED);
            if (selected) icon(ctx, HiOreHub.key("chevron"), b.x() + b.width() - 21,
                    b.y() + (b.height() - 11) / 2, 11, ACCENT_HIGHLIGHT);
        }
        drawFocus(ctx);
    }

    @Override public void renderForeground(IRenderContext ctx) {
        if (title.text().isEmpty()) return;
        textClipped(ctx, title, bounds().x() + (icon == null ? 8 : 34), bounds().y() + textY,
                TypeRole.BODY, selected ? (icon == null ? TEXT_PRIMARY : ACCENT_HIGHLIGHT)
                        : state() == ControlState.DEFAULT ? TEXT_SECONDARY : TEXT_PRIMARY, bounds());
    }
}
