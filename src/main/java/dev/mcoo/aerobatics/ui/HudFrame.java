package dev.mcoo.aerobatics.ui;

import dev.hiore.components.platform.IRenderContext;
import dev.hiore.core.geom.Rect2f;

import static dev.mcoo.aerobatics.ui.PanelElements.*;

/** Instrument partitions and the flat fallback for the silhouette shader. */
final class HudFrame {
    private HudFrame() {}

    static int cut(Layer layer) {
        return switch (layer) {
            case DOCK -> 8;
            case RAIL -> 14;
            default -> 16;
        };
    }

    // The renderer and picking use the same cutouts. The small controls
    // remain in the interior, away from the two sockets at the midline.
    static boolean contains(Rect2f b, Layer layer, float x, float y) {
        if (!b.contains(x,y)) return false;
        float bx = Math.min(x-b.x(), b.right()-x), by = Math.min(y-b.y(), b.bottom()-y);
        if (bx + by < cut(layer)) return false;
        boolean strip = layer == Layer.DOCK;
        float ax = b.width()*.5f-bx, ay = b.height()*.5f-by;
        float shoulder = Math.min(24f, b.width()*.10f);
        float notch = (strip ? 3 : 5.5f) * (1 - VisionDynamics.ease((ax-shoulder)/(strip ? 10 : 16)));
        float socket = (strip ? 2 : 5) * (1 - VisionDynamics.ease(strip ? (ay-2)/4 : (ay-5)/10));
        return bx >= socket && by >= notch;
    }

    static void paint(IRenderContext g, Rect2f b, Layer layer) {
        if (layer != Layer.CONTENT) {
            plate(g, b, cut(layer), 0x40bdc6c4, layer == Layer.DOCK ? 0xea171a1c : 0xdb141618);
            return;
        }
        rect(g, b.x()+5, b.y(), b.width()-10, .6f, 0x42d4dcdb);
    }
}
