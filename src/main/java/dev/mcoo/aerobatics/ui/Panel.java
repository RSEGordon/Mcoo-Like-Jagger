package dev.mcoo.aerobatics.ui;

import dev.hiore.components.ComponentContext;
import dev.hiore.components.ControlSize;
import dev.hiore.components.LabelOverflow;
import dev.hiore.components.LiteralText;
import dev.hiore.components.OreButton;
import dev.hiore.components.OreLabel;
import dev.hiore.components.OreSlider;
import dev.hiore.components.OreToggle;
import dev.hiore.components.OreWidget;
import dev.hiore.components.SliderMode;
import dev.hiore.components.TextAlign;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.core.geom.Rect2f;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.ButtonVariant;
import dev.hiore.theme.OreTheme;
import dev.hiore.theme.OreTokens;
import dev.hiore.theme.TypeRole;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

import static dev.hiore.theme.ColorRole.*;
import static dev.mcoo.aerobatics.ui.AerobaticsScreen.tr;

/** One logical HiOre slot. Its children use local coordinates inside the Vue flex layout. */
final class Panel extends OreWidget {
    static final int BASE = 0xff11151d, RAIL = 0xff171c26, CARD = 0xff1c222e, EDGE = 0xff303846;
    static final int PINK = 0xffff557f, SOFT = 0xff392332, GREEN = 0xff68dfbe;
    static final OreTheme THEME = OreTokens.SOFT.derive()
            .override(SURFACE_BASE, BASE).override(SURFACE_CARD, CARD).override(SURFACE_SUNKEN, BASE)
            .override(SURFACE_RAISED_DEFAULT, 0xff293140).override(SURFACE_RAISED_HOVER, 0xff343f51)
            .override(SURFACE_RAISED_PRESSED, 0xff202936).override(BORDER_OUTER, EDGE)
            .override(TEXT_PRIMARY, 0xfff5f7fb).override(TEXT_SECONDARY, 0xffb5c0d1)
            .override(TEXT_ON_LIGHT, 0xfff3f6fb).override(BEVEL_LIGHT, EDGE).override(BEVEL_DARK, EDGE)
            .override(TEXT_MUTED, 0xff97a5bb).override(TEXT_DISABLED, 0xff788499)
            .override(ICON_PRIMARY, 0xfff5f7fb).override(ICON_MUTED, 0xffa4b1c4)
            .override(ACCENT_DEFAULT, PINK).override(ACCENT_HOVER, 0xffff7296)
            .override(ACCENT_HIGHLIGHT, 0xffff92ae).override(ACCENT_PRESSED, 0xffda3562)
            .override(ACCENT_DISABLED, 0xff515d70).override(TEXT_ON_ACCENT, 0xff140911)
            .override(SECONDARY_DEFAULT, 0xff30394a).override(SECONDARY_HOVER, 0xff424e63)
            .override(SECONDARY_PRESSED, 0xff242d3b).override(SECONDARY_DISABLED, EDGE)
            .override(SWITCH_TRACK, 0xff465369).override(SWITCH_THUMB, 0xfff5f7fb)
            .override(SLIDER_TRACK, 0xff3b4558).override(SLIDER_KNOB, 0xfffcf6fb)
            .override(FOCUS_RING, 0xffff9eb6).override(TOAST_SUCCESS_ACCENT, GREEN)
            .build();

    final int width, height;
    private final int fill, radius;

    Panel(ComponentContext context, int width, int height) {
        this(context, width, height, 0, 0);
    }

    private Panel(ComponentContext context, int w, int h, int fill, int radius) {
        super(context);
        this.width = w;
        this.height = h;
        this.fill = fill;
        this.radius = radius;
        style().width(w).height(h).flexShrink(0);
    }

    ComponentContext components() { return context; }

    @Override public void renderBackground(IRenderContext ctx) {
        if (fill != 0) ctx.submitSdfRect(bounds(), fill, radius, 0);
        super.renderBackground(ctx);
    }

    <T extends OreWidget> T put(T widget, int x, int y, int w, int h) {
        widget.style().position(LayoutStyle.Position.ABSOLUTE).left(x).top(y).width(w).height(h);
        addChild(widget);
        return widget;
    }

    Panel card(int x, int y, int w, int h) {
        return put(new Panel(context, w, h, CARD, 10), x, y, w, h);
    }

    void rule(int x, int y, int w) {
        put(new Panel(context, w, 1, EDGE, 0), x, y, w, 1);
    }

    OreLabel label(String text, TypeRole role, int x, int y, int w) {
        return label(text, role, x, y, w, 1, TextAlign.START);
    }

    OreLabel note(String text, int x, int y, int w, int lines) {
        return label(text, TypeRole.LABEL, x, y, w, lines, TextAlign.START);
    }

    OreLabel label(String text, TypeRole role, int x, int y, int w, int lines, TextAlign align) {
        var label = new OreLabel(context, new LiteralText(text), role,
                lines > 1 ? LabelOverflow.WRAP : LabelOverflow.ELLIPSIS, w, lines, align);
        return put(label, x, y, w, role.lineHeight() * label.lines().size());
    }

    OreLabel value(String value, int x, int y, int w) {
        return label(value, TypeRole.BODY, x, y, w, 1, TextAlign.END).setColorOverride(ACCENT_HIGHLIGHT);
    }

    void heading(String key) {
        label(tr(key), TypeRole.HEADING, 16, 15, width - 32);
    }

    OreButton button(String text, int x, int y, int w, Runnable action) {
        return put(new OreButton(context, ButtonVariant.SECONDARY, ControlSize.MD,
                new LiteralText(text), action), x, y, w, 22);
    }

    OreToggle toggle(String text, int x, int y, int w, boolean initial, Consumer<Boolean> setter) {
        return toggle(text, x, y, w, initial, setter, TextAlign.START);
    }

    OreToggle toggle(String text, int x, int y, int w, boolean initial, Consumer<Boolean> setter, TextAlign align) {
        label(text, TypeRole.BODY, x, y + 4, w - 39, 1, align);
        var toggle = put(new OreToggle(context), x + w - 32, y, 32, 20);
        toggle.setOn(initial);
        toggle.setOnChanged(setter);
        return toggle;
    }

    OreSlider slider(String key, double initial, double fallback, double min, double max, String format,
                     DoubleConsumer update, int x, int y, int w, List<Runnable> resets) {
        label(tr(key), TypeRole.BODY, x, y, w - 64);
        var value = value(String.format(Locale.ROOT, format, initial), x + w - 64, y, 64);
        var slider = put(new OreSlider(context, SliderMode.CONTINUOUS), x, y + 15, w, 16);
        slider.setValue((float) ((initial - min) / (max - min)));
        DoubleConsumer apply = next -> {
            update.accept(next);
            value.setText(new LiteralText(String.format(Locale.ROOT, format, next)));
        };
        resets.add(() -> {
            slider.setValue((float) ((fallback - min) / (max - min)));
            apply.accept(fallback);
        });
        int digits = format.contains(".3") ? 1000 : format.contains(".2") ? 100 : format.contains(".1") ? 10 : 1;
        slider.setOnChanged(fraction -> apply.accept(Math.round((min + fraction * (max - min)) * digits) / (double) digits));
        return slider;
    }

    static OreWidget backdrop(ComponentContext context, int width, int height) {
        return new OreWidget(context) {
            { style().position(LayoutStyle.Position.ABSOLUTE).left(0).top(0).width(width).height(height); }
            @Override public void renderBackground(IRenderContext ctx) {
                ctx.submitSdfRect(bounds(), BASE, 14, 0);
                ctx.submitSdfRect(new Rect2f(0, 0, 160, height), RAIL, 14, 0);
                ctx.submitPixelRect(new Rect2f(140, 0, 20, height), RAIL);
                ctx.submitPixelRect(new Rect2f(159, 0, 1, height), EDGE);
            }
        };
    }
}
