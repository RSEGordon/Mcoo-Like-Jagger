package dev.mcoo.aerobatics.ui;

import dev.hiore.components.ComponentContext;
import dev.hiore.components.OreWidget;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.components.platform.IInputEvent;
import dev.hiore.core.geom.Rect2f;
import dev.hiore.layout.LayoutStyle;
import dev.hiore.theme.ColorRole;
import dev.mcoo.aerobatics.ui.AerobaticsScreen.Section;
import dev.mcoo.aerobatics.ui.VisionDynamics.Role;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/** HiOre reads bounds for drawing, clipping and input. Keep its layout frames as fixed anchors. */
final class VisionMotion extends OreWidget {
    private final List<VisionWindow> planes = new ArrayList<>(5);
    private final List<VisionWindow> shelf = new ArrayList<>(5);
    private VisionWindow captured, hovered, raised, lastTap;
    final VisionHighlight highlight = new VisionHighlight();
    private float cursorX, cursorY;
    private boolean pressed, moved, folding;
    private long lastTapTime;
    private float pointerX, pointerY, startX, startY;
    private static final float TRAVEL = 8;
    private final VisionLayout layout;
    private final VisionSurface surface;
    private float dx, dy;
    private long closeAt;
    private boolean firstUpdate = true;
    private static final long EXIT_NANOS = 172_000_000L;
    private float sceneScale, originX, originY;
    private float pixelsPerUnit;

    boolean hasChips() { return !shelf.isEmpty(); }
    boolean closing() { return closeAt != 0; }
    boolean finished() { return closing() && System.nanoTime() >= closeAt; }

    boolean beginExit() {
        if (closing()) return true;
        if (context.theme().reducedMotion()) return false;
        closeAt = System.nanoTime() + EXIT_NANOS;
        captured = hovered = null;
        return true;
    }

    // Match the scene's CONTAIN viewport, then work in Minecraft GUI units. Never
    // ask HiOre to rasterize the same glyph again at a succession of new sizes.
    private void prepareTransform() {
        var win = Minecraft.getInstance().getWindow();
        int scale = layout.scale();
        float ratio = scale/(float)win.getGuiScale();
        float w = Math.round(win.getGuiScaledWidth()/ratio), h = Math.round(win.getGuiScaledHeight()/ratio);
        float fit = Math.clamp(Math.min((w-8)/layout.width(), (h-8)/layout.height()), .1f, 1f);
        sceneScale = ratio*fit;
        pixelsPerUnit = scale*fit;
        originX = (w*ratio-layout.width()*sceneScale)*.5f;
        originY = (h*ratio-layout.height()*sceneScale)*.5f;
    }

    void transform(IRenderContext g, Rect2f from, Rect2f to) {
        float s = to.width()/from.width();
        if (!surface.active()) {
            g.pushTransform(to.x()-from.x(), to.y()-from.y(), 1);
            return;
        }
        var panelMap = new VisionTransform(s, (1-s)*originX + (to.x()-from.x()*s)*sceneScale,
                (1-s)*originY + (to.y()-from.y()*s)*sceneScale);
        mark(panelMap);
    }

    void endTransform(IRenderContext g) {
        if (surface.active()) {
            mark(VisionTransform.END);
        }
        else g.popTransform();
    }

    private static void mark(VisionTransform transform) {
        var state = Minecraft.getInstance().gameRenderer.gameRenderState().guiRenderState;
        state.nextStratum();
        state.addGuiElement(transform);
        state.nextStratum();
    }

    VisionMotion(ComponentContext context, VisionLayout layout, VisionSurface surface) {
        super(context);
        this.layout = layout;
        this.surface = surface;
        style().width(layout.width()).height(layout.height()).flexShrink(0);
        prepareTransform();
    }

    void place(Panel widget, int x, int y, Role role) {
        place(widget, x, y, role, null, null);
    }

    void place(Panel widget, int x, int y, Role role, Section tool, Runnable dockAction) {
        widget.style().position(LayoutStyle.Position.ABSOLUTE).left(x).top(y);
        var p = new VisionWindow(widget, role, tool, dockAction);
        if (context.theme().reducedMotion()) p.motion.still();
        planes.add(p);
        addChild(widget);
    }

    // Preserve the user's arrangement when only the controls change.
    void inherit(VisionMotion old) {
        if (old == null) return;
        dx = old.dx;
        dy = old.dy;
        for (var previous : old.planes) {
            var p = find(previous.role, previous.tool);
            if (p == null) continue;
            p.motion = previous.motion;
            p.offsetX = previous.offsetX;
            p.offsetY = previous.offsetY;
            // The suggested tool position can change between tabs. A drag
            // pins the window in screen space until it is docked again.
            if (previous.positioned) {
                p.positioned = true;
                p.offsetX += previous.widget.style().insetLeft() - p.widget.style().insetLeft();
                p.offsetY += previous.widget.style().insetTop() - p.widget.style().insetTop();
            }
            if (previous.minimized) {
                p.fold = 1;
                minimize(p, true);
            }
            if (!p.dock() && !p.minimized) raise(p);
        }
    }

    void bringToFront(Role role, Section tool) {
        var p = find(role, tool);
        if (p == null) return;
        if (p.minimized) minimize(p, false);
        raise(p);
    }

    void reset() {
        for (var p : List.copyOf(shelf)) minimize(p, false);
        for (var p : planes) {
            p.offsetX = p.offsetY = 0;
            p.positioned = false;
        }
        project(true);
    }

    void input(IInputEvent.Kind kind) {
        pressed = kind == IInputEvent.Kind.POINTER_DOWN;
    }

    private void raise(VisionWindow p) {
        if (p == raised || p.dock()) return;
        planes.remove(p);
        int pos = planes.size();
        while (pos > 0 && planes.get(pos-1).dock()) pos--;
        planes.add(pos, p);
        raised = p;
    }

    private VisionWindow at(float x, float y) {
        // Restore chips are drawn over the rail.
        for (var p : shelf) if (p.chip.contains(x,y)) return p;
        int i = planes.size()-1;
        for (; i>=0; i--) {
            var p = planes.get(i);
            if (!p.minimized && p.contains(x,y)) return p;
        }
        return null;
    }

    @Override public OreWidget hitTest(float x, float y) {
        var p = at(x,y);
        cursorX = x;
        cursorY = y;
        hovered = p;
        if (p == null) return null;
        if (p.minimized) return this;
        p.overButton = p.button(x,y);
        if (p.fold > 0) return p.widget;
        if (pressed) raise(p);
        if (p.grip(x,y)) return this;
        var target = p.widget.hitTest(x,y);
        return target == null ? p.widget : target;
    }

    @Override public boolean pointerDown(float x, float y) {
        var p = at(x,y);
        if (p == null || (!p.minimized && !p.grip(x,y))) return false;
        if (!p.minimized) raise(p);
        captured = p;
        folding = p.minimized || p.button(x,y);
        moved = false;
        pointerX = x;
        pointerY = y;
        startX = p.offsetX;
        startY = p.offsetY;
        return true;
    }

    @Override public boolean pointerMove(float x, float y) {
        if (captured == null) return false;
        float mx = x-pointerX, my = y-pointerY;
        moved |= mx*mx+my*my > 2.25f;
        if (moved && !folding) {
            if (captured.role == Role.TOOL) captured.positioned = true;
            captured.offsetX = startX + mx;
            captured.offsetY = startY + my;
            project(false);
        }
        return true;
    }

    @Override public boolean pointerUp(float x, float y) {
        if (captured == null) return false;
        pointerMove(x,y);
        var p = captured;
        captured = null;
        if (folding) {
            if (p.minimized ? p.chip.contains(x,y) : p.button(x,y)) minimize(p, !p.minimized);
        } else if (!moved) {
            long now = System.nanoTime();
            if (lastTap == p && now-lastTapTime < 350_000_000L) {
                if (p.dockAction != null) {
                    p.dockAction.run();
                    return true;
                }
                p.offsetX = p.offsetY = 0;
                project(false);
                lastTap = null;
            } else {
                lastTap = p;
                lastTapTime = now;
            }
        }
        return true;
    }

    private void minimize(VisionWindow p, boolean minimize) {
        if (!p.role.foldable() || p.minimized == minimize) return;
        p.minimized = minimize;
        if (minimize) {
            // Detached windows cannot capture Tab, wheel or keyboard actions.
            removeChild(p.widget);
            shelf.add(p);
            raised = null;
        } else {
            shelf.remove(p);
            addChild(p.widget);
            raise(p);
        }
        positionShelf();
        markDirty();
    }

    // Use the compass area only. A full set of section windows fits in two rows.
    private void positionShelf() {
        if (shelf.isEmpty()) return;
        var rail = window(Role.RAIL).rect();
        int columns = Math.min(3, shelf.size());
        int w = columns == 3 ? 40 : 64;
        int h = shelf.size() > 3 ? 26 : 36;
        for (int i = 0; i < shelf.size(); i++) {
            int count = Math.min(columns, shelf.size() - i/columns*columns);
            int x = (VisionLayout.RAIL - count*(w+6)+6)/2 + (i%columns)*(w+6);
            int y = h == 26 ? 289 + i/columns*30 : 300;
            shelf.get(i).chip.set(rail.x()+x,rail.y()+y,w,h);
        }
    }

    @Override public void update(float seconds) {
        if (closing()) return;
        // Mount time and font warmup do not count as time spent entering on screen.
        if (firstUpdate) {
            seconds = Math.min(seconds, 1f/60);
            firstUpdate = false;
        }
        super.update(seconds);
        boolean reduced = context.theme().reducedMotion();
        for (var p : planes) {
            p.update(seconds, p == raised, p == hovered, reduced);
            p.followLight(cursorX, cursorY, seconds, reduced);
        }
        var mc = Minecraft.getInstance();
        var mouse = mc.mouseHandler;
        var window = mc.getWindow();
        if (reduced) {
            dx = dy = 0;
            for (var plane : planes) plane.motion.still();
            project(false);
            return;
        }
        if (captured != null || mouse.isLeftPressed() || GLFW.glfwGetMouseButton(window.handle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS
                || (overlayManager() != null && overlayManager().top() != null)) {
            // A held mouse stops parallax, never the entrance of a newly mounted panel.
            boolean entering = false;
            for (var p : planes) entering |= p.motion.advanceEntry(seconds);
            if (entering) project(false);
            return;
        }
        float x = (float)Math.clamp(2 * mouse.xpos() / Math.max(1, window.getScreenWidth()) - 1, -1, 1);
        float y = (float)Math.clamp(2 * mouse.ypos() / Math.max(1, window.getScreenHeight()) - 1, -1, 1);
        float tx = VisionLens.response(x, y), ty = VisionLens.response(y, x);
        dx = VisionLens.follow(dx, tx, seconds);
        dy = VisionLens.follow(dy, ty, seconds);
        for (var plane : planes) plane.follow(tx, ty, seconds);
        project(false);
    }

    @Override public void renderBackground(IRenderContext g) {
        // Paint both passes per window in renderForeground, in the same order used for picking.
    }

    // The bounds test only culls empty masks. Include a moving panel until its fold ends.
    boolean overlaps(VisionWindow window, Rect2f b) {
        for (var other : planes) {
            if (other == window) break;
            if (other.fold == 1) continue;
            var a = other.visualBounds();
            if (a.right() > b.x() && a.x() < b.right() && a.bottom() > b.y() && a.y() < b.bottom()) return true;
        }
        return false;
    }

    @Override public void renderForeground(IRenderContext g) {
        float exit = closing() ? Math.clamp(1 - (closeAt-System.nanoTime())/(float)EXIT_NANOS, 0f, 1f) : 0;
        if (exit >= 1) return;
        for (var p : planes) p.exit = exit;
        boolean drawing = surface.begin(dx, dy, overlayManager() != null && overlayManager().top() != null);
        if (drawing) prepareTransform();
        float opacity = 1-VisionDynamics.ease((exit-.08f)/.92f);
        highlight.begin(drawing, sceneScale, originX, originY, opacity);
        if (exit > 0) g.pushOpacity(opacity);
        try {
            var state = Minecraft.getInstance().gameRenderer.gameRenderState().guiRenderState;
            for (var p : planes) {
                if (p.fold == 1) continue;
                state.nextStratum();
                p.render(g, this, p == captured && !folding);
            }
            for (var p : shelf) {
                state.nextStratum();
                var b = p.chip;
                PanelElements.plate(g, b, 5, p == hovered ? 0xadffffff : 0x60ffffff, 0xe5191c1e);
                String symbol = p.tool == null ? (p.role == Role.MAIN ? "tune" : "scope") : switch (p.tool) {
                    case BINDINGS -> "keys";
                    case CAMERA -> "scope";
                    case AIDS -> "wheel";
                    case CONTROL -> "tune";
                };
                float mid = b.y()+b.height()/2;
                icon(g, HiOreHub.key(symbol), b.x()+b.width()*.3f-8, mid-8, 16, ColorRole.ACCENT_HIGHLIGHT);
                icon(g, HiOreHub.key(p.tool == null ? "expand" : "dock"),
                        b.x()+b.width()*.72f-6, mid-6, 12, ColorRole.TEXT_PRIMARY);
            }
        } finally {
            if (exit > 0) g.popOpacity();
            if (drawing) surface.end();
        }
    }

    void foldButton(IRenderContext g, float x, float y, VisionWindow p) {
        boolean hot = hovered == p && p.overButton;
        // Inset the drawing inside the full hit target, parallel to the window bevel.
        PanelElements.plate(g, new Rect2f(x-10, y-9, 20, 18), 6, PanelElements.Bevel.TOP_RIGHT,
                hot ? 0x94ffffff : 0x38ffffff, hot ? 0x10ffffff : 0);
        icon(g, HiOreHub.key("fold"), x-7, y-7, 14, ColorRole.ACCENT_HIGHLIGHT);
    }

    @Override public void syncFrames() {
        super.syncFrames();
        // A resize or page switch replaces the bounds, including the scroll pane content.
        project(true);
    }

    private void project(boolean force) {
        // A theme switch can update the freshly mounted stage before its first layout pass.
        if (bounds().isEmpty()) return;
        for (var plane : planes) {
            if (plane.minimized) continue;
            var motion = plane.motion;
            var base = plane.widget.layoutNode().frame();
            if (base.isEmpty() || base.width()+2 > bounds().width() || base.height()+2 > bounds().height()) continue;
            float sx = (motion.horizontal()-plane.depthGain*dx)*TRAVEL;
            float sy = (motion.vertical()-.7f*plane.depthGain*dy)*TRAVEL;
            float x = Math.clamp(plane.offsetX+sx, bounds().x()+1-base.x(), bounds().right()-1-base.right());
            float y = Math.clamp(plane.offsetY+sy, bounds().y()+1-base.y(), bounds().bottom()-1-base.bottom());
            if (plane == captured && moved) {
                plane.offsetX = x - sx;
                plane.offsetY = y - sy;
            }
            x = align(x);
            y = align(y);
            var actual = plane.widget.bounds();
            if (force || actual.x() != base.x()+x || actual.y() != base.y()+y)
                projectTree(plane.widget, x, y);
        }
        positionShelf();
    }

    // Snap exactly once, at framebuffer resolution. Sampling SVG atlases between
    // texels independently from the SDF can otherwise shift icons by a screen pixel.
    private float align(float offset) { return Math.round(offset*pixelsPerUnit)/pixelsPerUnit; }

    private VisionWindow find(Role role, Section tool) {
        for (var p : planes) if (p.role == role && (tool == null || p.tool == tool)) return p;
        return null;
    }

    private VisionWindow window(Role role) {
        var p = find(role, null);
        if (p != null) return p;
        throw new IllegalArgumentException(role.name());
    }

    float[] windowRect(String name) {
        var b = window(Role.valueOf(name)).rect();
        return new float[]{b.x(), b.y(), b.width(), b.height()};
    }
    float[] minimizePoint(String name) {
        var p = window(Role.valueOf(name));
        return new float[]{p.buttonX(), p.buttonY()};
    }
    boolean minimized(String name) { return window(Role.valueOf(name)).minimized; }

    static void projectTree(OreWidget widget, float x, float y) {
        widget.bounds().set(widget.layoutNode().frame()).offset(x, y);
        var children = widget.children();
        for (int i=0; i<children.size(); i++) projectTree(children.get(i), x, y);
    }
}
