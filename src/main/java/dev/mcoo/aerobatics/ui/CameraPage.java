package dev.mcoo.aerobatics.ui;

import dev.hiore.components.IconRegistry;
import dev.hiore.components.OreLabel;
import dev.hiore.components.SvgDocument;
import dev.hiore.components.OreWidget;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.core.geom.Rect2f;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.integration.FlightProvider;

import java.util.function.Consumer;

import static dev.mcoo.aerobatics.ui.AerobaticsScreen.*;
import static dev.mcoo.aerobatics.ui.PanelElements.*;

final class CameraPage {
    private final AerobaticsScreen screen;
    private final Settings settings;

    CameraPage(AerobaticsScreen screen, Settings settings) {
        this.screen = screen;
        this.settings = settings;
    }

    void build(Panel body, OreLabel hint, Page page) {
        boolean road = page == Page.GROUND;
        boolean supported = road ? AerobaticsClient.groundAvailable() : FlightProvider.supportsCameraOffset();
        var left = body.card(0, 0, 316, 298);
        var controls = new Tuning(screen, left, "camera_title", "camera_reset", 60);
        controls.reset.setEnabled(supported);
        double side = Settings.CAMERA_SIDE_LIMIT, distance = Settings.CAMERA_DISTANCE_LIMIT;
        controls.add("camera_right", road ? settings.groundRight : settings.cameraRight, 0, -side, side, "%+.1f",
                v -> { if (road) settings.groundRight = v; else settings.cameraRight = v; }).setEnabled(supported);
        controls.add("camera_up", road ? settings.groundUp : settings.cameraUp, 0, -side, side, "%+.1f",
                v -> { if (road) settings.groundUp = v; else settings.cameraUp = v; }).setEnabled(supported);
        controls.add("camera_distance", road ? settings.groundDistance : settings.cameraDistance, 0, -distance, distance, "%+.1f",
                v -> { if (road) settings.groundDistance = v; else settings.cameraDistance = v; }).setEnabled(supported);
        left.rule(16, 225, 284);
        left.note(tr(supported ? "camera_hint" : "camera_unavailable"), 16, 243, 284, 4);
        var right = body.card(328, 0, screen.previewWidth(), 298);
        int viewWidth = right.width - 32;
        right.heading("offset_preview");
        int height = switch (page) {
            case FLIGHT -> 202;
            case HELI -> 162;
            default -> 112;
        };
        right.put(new OreWidget(body.components()) {
            private final Rect2f rect = new Rect2f();
            private final String texture = AerobaticsClient.MOD_ID + ":textures/gui/camera/" + page.key + ".png";
            private final float aspect = 896f / switch (page) {
                case FLIGHT -> 248;
                case GROUND -> 584;
                case HELI -> 415;
                case SHIP -> 293;
            };

            private final SvgDocument scope = Panel.vision(body.components()) ? sight(viewWidth, height) : null;

            @Override public void renderBackground(IRenderContext ctx) {
                var b = bounds();
                float cx = b.x() + b.width()/2, cy = b.y() + b.height()/2;
                if (scope != null) {
                    rect(ctx, b.x(), b.y(), b.width(), b.height(), 0x39060809);
                    ctx.submitSvg(scope, b, Panel.ICE);
                } else {
                    classicSight(ctx, b, cx, cy);
                }
                // Keep the rear elevations to scale. Move the subject opposite to
                // the camera, using only the free space left at the current zoom.
                double depth = (road ? settings.groundDistance : settings.cameraDistance) / distance;
                float zoom = (float)(.79 - .20 * depth);
                float w = Math.min(b.width()-24, (b.height()-18)*aspect)*zoom;
                float h = w/aspect;
                float dx = (float)((road ? settings.groundRight : settings.cameraRight) / side);
                float dy = (float)((road ? settings.groundUp : settings.cameraUp) / side);
                float x = cx - dx * ((b.width()-w)/2-7);
                float y = cy + dy * ((b.height()-h)/2-7);
                ctx.submitTexture(texture, rect.set(x-w/2, y-h/2, w, h), 0xffffffff);
                if (scope != null) pointers(ctx, b, x, y, h, dy);
            }
        }, 16, 42, viewWidth, height);
        right.note(tr("preview_hint"), 16, 51 + height, viewWidth, 2);
        switch (page) {
            case GROUND -> {
                option(right, "follow", 192, settings.driftCamera, v -> settings.driftCamera = v);
                option(right, "dynamic", 226, settings.dynamicCamera, v -> settings.dynamicCamera = v);
                option(right, "racing_hud", 260, settings.racingHud, v -> settings.racingHud = v);
                updateText(hint, tr("follow_help") + "  " + tr("dynamic_help"));
            }
            case SHIP -> {
                option(right, "star_hud", 192, settings.shipHud, v -> settings.shipHud = v);
                option(right, "star_motion", 226, settings.shipMotion, v -> settings.shipMotion = v);
                option(right, "star_fov", 260, settings.shipFov, v -> settings.shipFov = v);
                updateText(hint, tr("ship_camera_hint"));
            }
            case HELI -> {
                option(right, "heli_hud", 260, settings.heliHud, v -> settings.heliHud = v);
                updateText(hint, tr("heli_mouse"));
            }
            case FLIGHT -> updateText(hint, tr("flight_camera_hint"));
        }
    }

    // The reference ring stays on the optical axis. Register only the fixed artwork,
    // never a fresh SVG for a moving slider or a moving window.
    private static SvgDocument sight(int width, int height) {
        var key = HiOreHub.key("sight/" + width + "x" + height);
        if (!IconRegistry.isRegistered(key)) {
            float cx = width / 2f, cy = height / 2f;
            float r = height * .36f, bow = height * .12f;
            var arcs = new StringBuilder();
            var ticks = new StringBuilder();
            var minor = new StringBuilder();
            for (int side : new int[] {-1, 1}) {
                float edge = cx + side * (cx - 14);
                float tip = edge - side * bow;
                // The quadratic's midpoint is at the outer edge. Its y is linear,
                // so a tick at t lies exactly bow * t² in from that edge.
                arcs.append("M").append(tip).append(' ').append(cy-r)
                        .append("Q").append(edge+side*bow).append(' ').append(cy)
                        .append(' ').append(tip).append(' ').append(cy+r);
                for (int i = -8; i <= 8; i++) {
                    float t = i / 8f;
                    float x = edge - side*bow*t*t, y = cy + r*t;
                    float length = i % 4 == 0 ? 7 : i % 2 == 0 ? 4 : 2;
                    (i % 4 == 0 ? ticks : minor).append("M").append(x-side*2).append(' ').append(y)
                            .append("l").append(-side*length).append(' ').append(-.66f*t*length);
                }
                for (int end : new int[] {-1, 1}) {
                    float y = cy+end*r;
                    minor.append("M").append(tip-side*4).append(' ').append(y)
                            .append("l").append(-side*6).append(' ').append(end*6)
                            .append("h").append(-side*16);
                    for (int j=0; j<4; j++) {
                        minor.append("M").append(cx+side*(r+7+5*j)).append(' ').append(y)
                                .append("v1.6");
                    }
                    ticks.append("M").append(cx+side*(r*.82f)).append(' ').append(cy+end*r*.55f)
                            .append("l").append(side*4).append(' ').append(end*2.7f);
                }
            }
            IconRegistry.registerSvg(key, "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 "
                    + width + " " + height + "'><g fill='none' stroke='currentColor'>"
                    + "<circle cx='" + cx + "' cy='" + cy + "' r='" + r
                    + "' stroke-opacity='.22' stroke-width='.8'/>"
                    + "<path stroke-opacity='.46' stroke-width='.8' d='" + arcs + "'/>"
                    + "<path stroke-opacity='.7' stroke-width='1' d='" + ticks + "'/>"
                    + "<path stroke-opacity='.39' stroke-width='.85' d='" + minor + "'/>"
                    + "</g></svg>");
        }
        return IconRegistry.getSvg(key);
    }

    private static void pointers(IRenderContext ctx, Rect2f b, float x, float y, float h, float dy) {
        // The side scales show the vertical setting, independent of the current zoom.
        float inset = 14 + b.height()*.12f*dy*dy;
        float level = b.y() + b.height()*(.5f + .36f*dy);
        glyph(ctx, b.x()+inset-9, level-2.5f, 6, 5, "M0 0L24 12L0 24Z", 0xffffae6b);
        glyph(ctx, b.x()+b.width()-inset+3, level-2.5f, 6, 5, "M24 0L0 12L24 24Z", 0xffffae6b);

        // The lower index follows the projected centre of the vehicle. Stop the
        // leader short of the silhouette and omit it when the available gap closes.
        float axis = b.x()+b.width()*.5f, foot = b.bottom()-5;
        float start = y+h*.5f+4;
        if (foot-start > 7) rect(ctx, x-.375f, start, .75f, foot-start-4, 0x8cd7dbd8);
        if (Math.abs(x-axis) > 5) {
            rect(ctx, axis-.4f, foot-2, .8f, 4, 0xa6e1e8e6);
            rect(ctx, Math.min(axis,x)+2, foot-.375f, Math.abs(x-axis)-4, .75f, 0xaaffae6b);
        }
        disc(ctx, x, foot, 2.25f, 0xffffae6b);
        disc(ctx, x, foot, 1.15f, 0xff1a1714);
    }

    private static void classicSight(IRenderContext ctx, Rect2f b, float cx, float cy) {
        framed(ctx, b, 6, .75f, Panel.EDGE, Panel.BASE);
        for (int i = -2; i <= 2; i++) {
            int color = i == 0 ? 0x7176bdcf : 0x2844829b;
            rounded(ctx, cx + i*b.width()/6, b.y()+8, .75f, b.height()-16, 0, color);
            rounded(ctx, b.x()+8, cy + i*b.height()/6, b.width()-16, .75f, 0, color);
        }
        int accent = Panel.PINK;
        for (int i = -1; i <= 1; i += 2) {
            float rim = cx + i*(b.width()/2 - 9);
            for (int j = -1; j <= 1; j += 2) {
                float top = cy + j*(b.height()/2 - 9);
                rounded(ctx, rim-(i>0?10:0), top, 11, 1, .5f, accent);
                rounded(ctx, rim, top-(j>0?10:0), 1, 11, .5f, accent);
            }
            for (int j = -3; j <= 3; j++) {
                int tick = j == 0 ? 6 : 3;
                rounded(ctx, rim-(i>0?tick:0), cy+j*b.height()/11, tick, .75f, 0, 0x8dc3e4ed);
            }
        }
    }

    private void option(Panel card, String key, int y, boolean value, Consumer<Boolean> setter) {
        card.toggle(tr(key), 16, y, card.width-32, value, on -> {
            setter.accept(on);
            screen.changed();
        });
    }
}
