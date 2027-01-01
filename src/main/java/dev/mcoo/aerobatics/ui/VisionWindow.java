package dev.mcoo.aerobatics.ui;

import dev.hiore.components.platform.IRenderContext;
import dev.hiore.core.geom.Rect2f;
import dev.mcoo.aerobatics.ui.VisionDynamics.Role;

import static dev.mcoo.aerobatics.ui.PanelElements.*;

/** A window keeps one HiOre layout, one motion state and one visible hit target. */
final class VisionWindow {
    final Panel widget;
    final Role role;
    final Layer layer;
    VisionDynamics motion;
    final Rect2f chip = new Rect2f();
    boolean minimized, overButton;
    float offsetX, offsetY, lift, hover, fold, depthGain, exit;
    private final Rect2f projected = new Rect2f(), travelBox = new Rect2f();
    private float lightX, lightY;
    private boolean lit;

    VisionWindow(Panel widget, Role role) {
        this.widget = widget;
        this.role = role;
        layer = switch (role) {
            case TOP, BOTTOM -> Layer.DOCK;
            case RAIL -> Layer.RAIL;
            default -> Layer.MAIN;
        };
        motion = new VisionDynamics(role);
    }

    Rect2f rect() { return minimized ? chip : widget.bounds(); }
    boolean dock() { return !role.foldable(); }
    float buttonX() { return widget.bounds().right() - 20; }
    float buttonY() { return widget.bounds().y() + (role == Role.MAIN ? 23 : 16); }

    boolean button(float x, float y) {
        return role.foldable() && Math.abs(x-buttonX()) <= 11 && Math.abs(y-buttonY()) <= 11;
    }

    boolean contains(float x, float y) {
        return HudFrame.contains(widget.bounds(), layer, x, y);
    }

    boolean grip(float x, float y) {
        if (dock()) return false;
        if (button(x,y)) return true;
        var b = rect();
        // Reserve the vehicle toggle on the right of the title strip.
        if (role == Role.MAIN) return y < b.y()+58 && (x < b.right()-182 || y > b.y()+36);
        return y < b.y()+32;
    }

    void followLight(float x, float y, float seconds, boolean reduced) {
        float rate = reduced || !lit ? 1 : -(float)Math.expm1(-22*Math.max(0, seconds));
        lightX += (x-lightX)*rate;
        lightY += (y-lightY)*rate;
        lit = true;
    }

    void update(float seconds, boolean front, boolean over, boolean reduced) {
        float step = reduced ? 1 : Math.clamp(seconds, 0f, .1f);
        lift += Math.clamp((front ? 1 : 0)-lift, -step*6, step*7);
        hover += Math.clamp((over ? 1 : 0)-hover, -step*6, step*10);
        fold += Math.clamp((minimized ? 1 : 0)-fold, -step/.34f, step/.235f);
    }

    void follow(float tx, float ty, float seconds) {
        motion.update(tx, ty, seconds);
        // A selected pane comes slightly closer. Change its parallax only after release.
        depthGain = VisionDynamics.ease(lift) * .38f * (1-role.depth);
    }

    private static float travel(float distance, float remaining) {
        float delta = distance*remaining;
        // Compress large overshoots smoothly instead of holding at a hard stop.
        return remaining >= 0 ? delta : delta/(float)Math.sqrt(1 + delta*delta/64);
    }

    Rect2f visualBounds() {
        var b = widget.bounds();
        float s = motion.entryScale();
        if (fold == 0 && exit == 0 && s == 1) return b;
        float x = b.x()+b.width()/2, y = b.y()+b.height()/2;
        if (fold > 0) {
            float f = 1-VisionSpring.response(1-fold, .022f);
            x += travel(chip.x()+chip.width()/2-x, f);
            y += travel(chip.y()+chip.height()/2-y, f);
            s *= 1-.86f*f;
        }
        if (exit > 0) {
            float u = exit*exit*(2-exit);
            s *= 1+.006f*VisionDynamics.ease(exit/.24f)-.16f*u;
            x -= 12*role.entryX*u;
            y -= 13*role.entryY*u;
        }
        float w = b.width()*s;
        float h = b.height()*s;
        travelBox.set(x-w/2, y-h/2, w, h);
        return travelBox;
    }

    void render(IRenderContext g, VisionMotion owner, boolean dragging) {
        if (fold >= 1) return;
        var b = widget.bounds();
        if (b.isEmpty()) return;
        // Keep all native layout coordinates stationary during extraction. HiOre rounds
        // text and SVGs at different stages, so moving each widget separately makes
        // the labels drift against the glass. Move the finished vertices as one panel.
        projected.set(visualBounds());
        boolean opaque = owner.backing(this);
        float alpha = motion.reveal() * (1 - VisionDynamics.ease((fold-.35f)/.65f));
        if (alpha <= 0) return;
        float z = role.depth*.6f + .4f*VisionDynamics.ease(lift);
        var base = widget.layoutNode().frame();
        float shiftX = b.x()-base.x(), shiftY = b.y()-base.y();
        boolean relocate = !base.isEmpty() && (shiftX != 0 || shiftY != 0);
        if (relocate) VisionMotion.projectTree(widget, 0, 0);
        try {
            owner.transform(g, b, projected);
            g.pushOpacity(alpha);
            try {
                float hot = dragging ? 1 : VisionDynamics.ease(hover);
                if (!owner.highlight.frame(b, layer, z, alpha, opaque, lightX-shiftX, lightY-shiftY, hot)) {
                    if (opaque) plate(g, b, HudFrame.cut(layer), 0, 0xff141618);
                    HudFrame.paint(g, b, layer);
                }
                if (role.foldable()) owner.foldButton(g, buttonX(), buttonY(), this);
                widget.renderBackground(g);
                widget.renderForeground(g);
            } finally {
                g.popOpacity();
                owner.endTransform(g);
            }
        } finally {
            if (relocate) VisionMotion.projectTree(widget, shiftX, shiftY);
        }
    }
}
