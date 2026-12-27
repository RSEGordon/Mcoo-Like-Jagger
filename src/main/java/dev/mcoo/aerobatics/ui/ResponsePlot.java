package dev.mcoo.aerobatics.ui;

import dev.hiore.components.IconRegistry;
import dev.hiore.components.OreLabel;
import dev.hiore.components.OreWidget;
import dev.hiore.components.SvgDocument;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.core.geom.Rect2f;
import dev.mcoo.aerobatics.control.RoadControl;
import dev.mcoo.aerobatics.input.PadInput;

import java.util.function.DoubleSupplier;

import static dev.mcoo.aerobatics.ui.AerobaticsScreen.*;

/** The graph samples the driving functions at the same precision as the slider.
 * HiOre rasterizes a vector once per resolution, including at fractional GUI scales. */
final class ResponsePlot extends OreWidget {
    private final boolean road;
    private final DoubleSupplier value;
    private final OreLabel midpoint;
    private final Rect2f plot = new Rect2f();
    private int position = Integer.MIN_VALUE;
    private SvgDocument graph;

    ResponsePlot(Panel card, boolean road, DoubleSupplier value) {
        super(card.components());
        this.road = road;
        this.value = value;
        int w = card.width - 32;
        card.heading("response_plot");
        midpoint = card.value("", card.width - 112, 17, 96);
        card.put(this, 16, 42, w, card.height - 91);
        card.note(tr(road ? "plot_road" : "plot_hint"), 16, card.height - 34, w, 2);
        sample();
    }

    private float output(float input) {
        return road ? RoadControl.stick(input, position / 100.0, 0, 0) : PadInput.shape(input, position / 100.0);
    }

    private void sample() {
        int next = (int) Math.round(Math.clamp(value.getAsDouble(), -1, 1) * 100);
        if (position == next) return;
        position = next;
        updateText(midpoint, "50%  →  " + Math.round(output(.5f) * 100) + "%");
        // The two modes each have 201 possible positions. Register only those the user visits.
        var key = HiOreHub.key("response/" + (road ? "steer/" : "flight/") + (position + 100));
        if (!IconRegistry.isRegistered(key)) IconRegistry.registerSvg(key, vector());
        graph = IconRegistry.getSvg(key);
    }

    private String vector() {
        int w = 192, h = road ? 76 : 96;
        StringBuilder grid = new StringBuilder(), line = new StringBuilder(), guide = new StringBuilder();
        for (int i = 0; i <= 4; i++) {
            grid.append("M").append(w * i / 4).append(" 0v").append(h)
                    .append("M0 ").append(h * i / 4).append('h').append(w);
        }
        for (int x = 0; x <= w; x += 3) {
            line.append(x == 0 ? 'M' : 'L').append(x).append(' ').append(h * (1 - output(x / (float) w)));
            if (x % 12 == 0 && x < w)
                guide.append("M").append(x).append(' ').append(h * (1 - x / (float) w))
                        .append("l6 ").append(-6f * h / w);
        }
        return "<svg xmlns='http://www.w3.org/2000/svg' viewBox='-6 -6 204 " + (h + 12) + "'>"
                + "<path fill='none' stroke='#313a4b' stroke-width='.75' d='" + grid + "'/>"
                + "<path fill='none' stroke='#8191aa' d='" + guide + "'/>"
                + "<path fill='#ff557f' fill-opacity='.16' d='" + line + "V" + h + "H0Z'/>"
                + "<path fill='none' stroke='#ff557f' stroke-width='2' stroke-linejoin='round' d='" + line + "'/>"
                + "<circle cx='96' cy='" + (h * (1 - output(.5f))) + "' r='3.5' stroke='#ffffff' stroke-width='1.6' fill='#ff557f'/>"
                + "</svg>";
    }

    @Override public void update(float dt) {
        super.update(dt);
        sample();
    }

    @Override public void renderBackground(IRenderContext ctx) {
        var b = bounds();
        ctx.submitSdfRect(b, Panel.BASE, 6, 0);
        ctx.submitSvg(graph, plot.set(b.x() + 6, b.y() + 5, b.width() - 12, b.height() - 10), Panel.PINK);
    }
}
