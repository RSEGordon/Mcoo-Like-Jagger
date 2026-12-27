package dev.mcoo.aerobatics.ui;

import dev.hiore.components.OreLabel;
import dev.hiore.components.OreWidget;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.core.geom.Rect2f;
import dev.hiore.theme.ColorRole;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.integration.FlightProvider;

import java.util.function.Consumer;

import static dev.mcoo.aerobatics.ui.AerobaticsScreen.*;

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
        var right = body.card(328, 0, 248, 298);
        right.heading("offset_preview");
        int height = switch (page) {
            case FLIGHT -> 202;
            case HELI -> 162;
            default -> 112;
        };
        right.put(new OreWidget(body.components()) {
            private final Rect2f rect = new Rect2f();
            @Override public void renderBackground(IRenderContext ctx) {
                var b = bounds();
                ctx.submitSdfRect(b, Panel.BASE, 6, 0);
                float cx = b.x() + b.width() / 2, cy = b.y() + b.height() / 2;
                double offset = road ? settings.groundDistance : settings.cameraDistance;
                int size = Math.round((float) (24 - offset * 10 / distance));
                float dx = (float) ((road ? settings.groundRight : settings.cameraRight) / side * (b.width() / 2 - 19));
                float dy = (float) ((road ? settings.groundUp : settings.cameraUp) / side * (b.height() / 2 - 19));
                for (int i = -1; i <= 1; i++) {
                    int color = i == 0 ? 0xff566378 : Panel.EDGE;
                    ctx.submitPixelRect(rect.set(cx + i * 49, b.y() + 7, 1, b.height() - 14), color);
                    ctx.submitPixelRect(rect.set(b.x() + 7, cy + i * (height / 4f), b.width() - 14, 1), color);
                }
                icon(ctx, HiOreHub.key(page.key), cx - dx - size * .5f, cy + dy - size * .5f, size,
                        ColorRole.ACCENT_HIGHLIGHT);
            }
        }, 16, 42, 216, height);
        right.note(tr("preview_hint"), 16, 51 + height, 216, 3);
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

    private void option(Panel card, String key, int y, boolean value, Consumer<Boolean> setter) {
        card.toggle(tr(key), 16, y, 216, value, on -> {
            setter.accept(on);
            screen.changed();
        });
    }
}
