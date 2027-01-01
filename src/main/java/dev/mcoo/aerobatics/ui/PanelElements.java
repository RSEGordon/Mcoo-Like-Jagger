package dev.mcoo.aerobatics.ui;

import dev.hiore.components.IconRegistry;
import dev.hiore.components.OreInteractive;
import dev.hiore.components.SvgDocument;
import java.util.HashMap;
import java.util.Map;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.core.geom.Rect2f;
import dev.hiore.theme.ControlState;

/** Primitives drawn in the same local coordinates as HiOre's controls. */
final class PanelElements {
    private PanelElements() {}

    enum Layer { FRAME, MAIN, RAIL, CONTENT, DOCK }
    // The lower corner is always opposite the upper cut.
    enum Bevel { TOP_LEFT, TOP_RIGHT }

    // Cache fixed control sizes only. Changing values use primitives, so
    // dragging a slider never allocates a new panel texture.
    private record Shape(String path, int w, int h, int cut, Bevel bevel, boolean stroke) {}
    private static final Map<Shape, SvgDocument> MASKS = new HashMap<>();
    private static final int HALO = 3;

    private static SvgDocument mask(Shape shape) {
        return MASKS.computeIfAbsent(shape, k -> {
            int w = k.w(), h = k.h(), c = k.cut();
            String path = k.path();
            String scale = "";
            if (path != null) {
                scale = " transform='scale(" + (w/24f) + " " + (h/24f) + ")'";
            } else if (k.bevel() == Bevel.TOP_RIGHT) {
                path = "M0 0H" + (w-c) + "L" + w + " " + c + "V" + h + "H" + c + "L0 " + (h-c) + "Z";
            } else {
                path = "M0 " + c + "L" + c + " 0H" + w + "V" + (h-c) + "L" + (w-c) + " " + h + "H0Z";
            }
            // Put the falloff into the same cached mask as the hairline. Extra space
            // keeps the glow off the clipping edge without expanding the hit area.
            int pad = k.stroke() ? HALO : 0;
            String content = k.stroke()
                    ? stroke(path, 6, .035f) + stroke(path, 3, .08f) + stroke(path, .85f, 1)
                    : "<path d='" + path + "' fill='currentColor'" + scale + "/>";
            var key = HiOreHub.key("instruments/" + MASKS.size());
            IconRegistry.registerSvg(key, "<svg xmlns='http://www.w3.org/2000/svg' viewBox='"
                    + (-pad) + " " + (-pad) + " " + (w+2*pad) + " " + (h+2*pad) + "'>" + content + "</svg>");
            return IconRegistry.getSvg(key);
        });
    }

    private static String stroke(String path, float width, float opacity) {
        return "<path d='" + path + "' fill='none' stroke='currentColor' stroke-linejoin='round'"
                + " stroke-width='" + width + "' stroke-opacity='" + opacity + "'/>";
    }

    static void glyph(IRenderContext g, float x, float y, float w, float h, String path, int color) {
        if (w <= 0 || h <= 0 || color >>> 24 == 0) return;
        var svg = mask(new Shape(path, Math.max(1, Math.round(w)), Math.max(1, Math.round(h)), 0, null, false));
        g.submitSvg(svg, new Rect2f(x, y, w, h), color);
    }

    static void rect(IRenderContext g, float x, float y, float w, float h, int color) {
        rounded(g, x, y, w, h, 0, color);
    }

    static void plate(IRenderContext g, Rect2f b, float cut, int edge, int face) {
        plate(g, b, cut, Bevel.TOP_LEFT, edge, face);
    }

    static void plate(IRenderContext g, Rect2f b, float cut, Bevel bevel, int edge, int face) {
        int w = Math.round(b.width()), h = Math.round(b.height());
        if (w <= 0 || h <= 0) return;
        int c = Math.clamp(Math.round(cut), 0, Math.min(w,h)/2);
        if (face >>> 24 != 0) g.submitSvg(mask(new Shape(null,w,h,c,bevel,false)), b, face);
        if (edge >>> 24 != 0) {
            var padded = new Rect2f(b.x()-HALO, b.y()-HALO, b.width()+2*HALO, b.height()+2*HALO);
            g.submitSvg(mask(new Shape(null,w,h,c,bevel,true)), padded, edge);
        }
    }

    // HiOre packs SDF dimensions and radii into integers. Quarter units preserve
    // thin lines and concentric corners when the GUI is scaled up.
    private static final float UNITS = 4f;

    static void rounded(IRenderContext g, float x, float y, float w, float h, float radius, int tint) {
        if (w <= 0 || h <= 0 || tint >>> 24 == 0) return;
        g.pushTransform(x, y, 1f / UNITS);
        try {
            g.submitSdfRect(new Rect2f(0, 0, w * UNITS, h * UNITS), tint,
                    Math.min(radius, Math.min(w, h) * .5f) * UNITS, 0);
        } finally {
            g.popTransform();
        }
    }

    static void rounded(IRenderContext g, Rect2f b, float radius, int tint) {
        rounded(g, b.x(), b.y(), b.width(), b.height(), radius, tint);
    }

    static void disc(IRenderContext g, float x, float y, float radius, int tint) {
        rounded(g, x - radius, y - radius, radius * 2, radius * 2, radius, tint);
    }

    // Nested fills work both before and after HiOre's change to stroke-only borders.
    static void framed(IRenderContext g, Rect2f b, float radius, float inset, int edge, int face) {
        rounded(g, b, radius, edge);
        rounded(g, b.x() + inset, b.y() + inset, b.width() - inset * 2, b.height() - inset * 2,
                Math.max(0, radius - inset), face);
    }

    static int mix(int from, int to, float t) {
        if (t <= 0) return from;
        if (t >= 1) return to;
        int result = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int channel = (from >>> shift) & 255;
            result |= Math.round(channel + (((to >>> shift) & 255) - channel) * t) << shift;
        }
        return result;
    }

    static float ease(float value, float target, float dt) {
        if (Math.abs(target - value) < .002f) return target;
        return target + (value - target) * (float) Math.exp(-20 * dt);
    }

    static final class Feedback {
        private float hover, press;

        void update(OreInteractive control, float dt, boolean reducedMotion) {
            var state = control.state();
            boolean down = state == ControlState.PRESSED;
            float hot = down || state == ControlState.HOVER ? 1 : 0;
            hover = reducedMotion ? hot : ease(hover, hot, dt);
            press = down ? 1 : reducedMotion ? 0 : ease(press, 0, dt);
        }

        int tint(int normal, int hot, int down) {
            return mix(mix(normal, hot, hover), down, press);
        }

        void outline(IRenderContext g, Rect2f b, int cut, int idle, int focus) {
            int edge = focus != 0 ? focus : tint(idle, mix(idle, Panel.ICE, .42f), 0xdfffffff);
            plate(g, b, cut, edge, tint(0x00ffffff, 0x0bffffff, 0x1bffffff));
        }
    }
}
