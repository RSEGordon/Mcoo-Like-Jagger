package dev.mcoo.aerobatics.ui;

import dev.hiore.components.IconRegistry;
import dev.hiore.components.OreInteractive;
import dev.hiore.components.OreLabel;
import dev.hiore.components.SvgDocument;
import dev.hiore.components.TextAlign;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.core.geom.Rect2f;
import dev.hiore.theme.ColorRole;
import dev.hiore.theme.ControlState;
import dev.hiore.theme.TypeRole;

import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;

import static dev.mcoo.aerobatics.ui.AerobaticsScreen.*;
import static dev.mcoo.aerobatics.ui.PanelElements.rect;

/** The graph samples the driving functions at the same precision as the slider.
 * HiOre rasterizes a vector once per resolution, including at fractional GUI scales. */
final class ResponsePlot extends OreInteractive {
    private final ResponseCurve curve;
    private final DoubleSupplier value;
    private final OreLabel midpoint;
    private final Rect2f plot = new Rect2f();
    private final int w, h;
    private DoubleConsumer set;
    private float grabY, grabOutput;
    private int position = Integer.MIN_VALUE;
    private SvgDocument graph;

    ResponsePlot(Panel card, ResponseCurve curve, DoubleSupplier value) {
        this(card, curve, value, 16, 42, false);
    }

    static ResponsePlot compact(Panel card, int x, int y, DoubleSupplier value) {
        return new ResponsePlot(card, ResponseCurve.FLIGHT, value, x, y, true);
    }

    private ResponsePlot(Panel card, ResponseCurve curve, DoubleSupplier value, int x, int y, boolean compact) {
        super(card.components());
        this.curve = curve;
        this.value = value;
        boolean road = curve == ResponseCurve.ROAD;
        w = compact ? 96 : 192;
        h = compact ? 48 : road ? 76 : 96;
        if (compact) {
            midpoint = card.label("", TypeRole.BODY, x, y, 116, 1, TextAlign.CENTER)
                    .setColorOverride(ColorRole.ACCENT_HIGHLIGHT);
            card.put(this, x, y + 21, 116, 68);
        } else {
            card.heading("response_plot");
            midpoint = card.value("", card.width - 112, 17, 96);
            card.put(this, x, y, card.width - 32, card.height - 91);
            card.note(tr(road ? "plot_road" : "plot_hint"), x, card.height - 34, card.width - 32, 2);
        }
        sample();
    }

    void bind(DoubleConsumer set) { this.set = set; }

    // Keyboard and controller users already have the full slider in the tab order.
    @Override public boolean isFocusable() { return false; }

    @Override public boolean pointerDown(float x, float y) {
        if (set == null || !super.pointerDown(x, y)) return false;
        sample();
        grabY = y;
        grabOutput = output(.5f);
        return true;
    }

    @Override public boolean pointerMove(float x, float y) {
        if (state() != ControlState.PRESSED) return false;
        // Grab anywhere without jumping. Only the change in height moves the marker.
        double next = curve.curveAtMidpoint(grabOutput + (grabY - y) / h);
        if (next != position / 100.0) {
            set.accept(next);
            sample();
        }
        return true;
    }

    @Override public boolean pointerUp(float x, float y) {
        pointerMove(x, y);
        return super.pointerUp(x, y);
    }

    private float output(float input) {
        return curve.output(input, position / 100.0);
    }

    private void sample() {
        int next = (int) Math.round(Math.clamp(value.getAsDouble(), -1, 1) * 100);
        if (position == next) return;
        position = next;
        updateText(midpoint, "50%  →  " + Math.round(output(.5f) * 100) + "%");
        // The HUD's thin grid and moveable marker have a separate cache from classic.
        boolean hud = Panel.vision(context);
        var key = HiOreHub.key((hud ? "response/hud/" : "response/") + h + "/" + (position + 100));
        if (!IconRegistry.isRegistered(key)) IconRegistry.registerSvg(key, vector(hud));
        graph = IconRegistry.getSvg(key);
    }

    private String vector(boolean hud) {
        StringBuilder grid = new StringBuilder(), line = new StringBuilder(), guide = new StringBuilder();
        for (int i = 0; i <= 4; i++) {
            grid.append("M0 ").append(h * i / 4).append('h').append(w);
        }
        for (int x = 0; x <= w; x += 24) {
            grid.append("M").append(x).append(" 0v").append(h);
        }
        for (int x = 0; x <= w; x += 3) {
            line.append(x == 0 ? 'M' : 'L').append(x).append(' ').append(h * (1 - output(x / (float) w)));
            if (x % 12 == 0 && x < w)
                guide.append("M").append(x).append(' ').append(h * (1 - x / (float) w))
                        .append("l6 ").append(-6f * h / w);
        }
        String svg = "<svg xmlns='http://www.w3.org/2000/svg' viewBox='-6 -6 " + (w + 12) + " " + (h + 12) + "'>";
        if (hud) {
            return svg
                    + "<path fill='none' stroke='#bac1c0' stroke-opacity='.2' stroke-width='.6' d='" + grid + "'/>"
                    + "<path fill='none' stroke='#cad0ce' stroke-opacity='.5' stroke-width='.75' d='" + guide + "'/>"
                    + "<path fill='currentColor' fill-opacity='.065' d='" + line + "V" + h + "H0Z'/>"
                    + "<path fill='none' stroke='currentColor' stroke-width='1.4' stroke-linejoin='round' d='" + line + "'/>"
                    + "</svg>";
        }
        return svg
                + "<path fill='none' stroke='#809eaf' stroke-opacity='.34' stroke-width='.65' d='" + grid + "'/>"
                + "<path fill='none' stroke='#8ca4ba' stroke-opacity='.8' d='" + guide + "'/>"
                + "<path fill='currentColor' fill-opacity='.13' d='" + line + "V" + h + "H0Z'/>"
                + "<path fill='none' stroke='currentColor' stroke-width='2' stroke-linejoin='round' d='" + line + "'/>"
                + "<circle cx='" + w / 2 + "' cy='" + (h * (1 - output(.5f)))
                + "' r='4' stroke='#ffffff' stroke-width='1.5' fill='currentColor'/>"
                + "</svg>";
    }

    @Override public void update(float dt) {
        super.update(dt);
        sample();
    }

    @Override public void renderBackground(IRenderContext ctx) {
        var b = bounds();
        boolean vision = Panel.vision(context);
        int accent = vision ? Panel.SILVER : Panel.PINK;
        boolean hot = state() == ControlState.HOVER || state() == ControlState.PRESSED;
        if (vision) {
            rect(ctx, b.x(), b.y(), b.width(), b.height(), hot ? 0xe6191c1d : 0xc5101214);
        } else if (hot) {
            PanelElements.framed(ctx, b, 6, .75f, accent, Panel.BASE);
        } else {
            ctx.submitSdfRect(b, Panel.BASE, 6, 0);
        }
        float x = b.x() + (b.width() - w) * .5f, y = b.y() + (b.height() - h) * .5f;
        ctx.submitSvg(graph, plot.set(x - 6, y - 6, w + 12, h + 12), accent);
        float mx = x+w/2f, my = y+h*(1-output(.5f));
        if (vision) {
            instruments(ctx, x, y, mx, my, hot);
        } else if (hot) {
            // The short ticks mark the sampled input and its current output on the axes.
            PanelElements.rounded(ctx, mx-.75f, y+h-2, 1.5f, 5, .5f, accent);
            PanelElements.rounded(ctx, x-3, my-.75f, 5, 1.5f, .5f, accent);
            PanelElements.disc(ctx, mx, my, state() == ControlState.PRESSED ? 9 : 7,
                    (accent & 0xffffff) | 0x40000000);
        }
    }

    private void instruments(IRenderContext ctx, float x, float y, float mx, float my, boolean hot) {
        // The two short ticks on the axes read off the exact same sample as the label.
        int frame = hot ? 0xadd3d8d6 : 0x719ca2a1;
        for (int i = 0; i <= 4; i++) {
            rect(ctx, x - 3, y + i*h/4f - .375f, 3, .75f, frame);
            rect(ctx, x + i*w/4f - .375f, y + h, .75f, 3, frame);
        }
        rect(ctx, x, my - .375f, mx - x - 4, .75f, frame);
        rect(ctx, mx - .375f, my + 4, .75f, y + h - my - 4, frame);
        rect(ctx, x - 4, my - .625f, 5, 1.25f, Panel.SILVER);
        rect(ctx, mx - .625f, y + h - 1, 1.25f, 5, Panel.SILVER);
        float r = state() == ControlState.PRESSED ? 4 : 3;
        rect(ctx, mx - r - 1, my - r - 1, 2*r + 2, 2*r + 2, 0xff14171a);
        rect(ctx, mx - r, my - r, 2*r, 2*r, Panel.AMBER);
        if (hot) {
            PanelElements.glyph(ctx, mx - 3, my - 10, 6, 20,
                    "M0 4L12 0L24 4ZM0 20H24L12 24Z", Panel.ICE);
        }
    }
}
