package dev.mcoo.aerobatics.ui;

import dev.hiore.components.OreLabel;
import dev.hiore.theme.ColorRole;
import dev.hiore.theme.TypeRole;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.integration.FlyMeCapabilities;
import net.minecraft.client.Minecraft;

import static dev.mcoo.aerobatics.ui.AerobaticsScreen.*;

final class FlightPage {
    private final AerobaticsScreen screen;
    private final Settings settings;
    private final Settings defaults = new Settings();

    FlightPage(AerobaticsScreen screen, Settings settings) {
        this.screen = screen;
        this.settings = settings;
    }

    Runnable build(Panel body, OreLabel hint, Page page) {
        var left = body.card(0, 0, 316, 298);
        var tuning = new Tuning(screen, left, "tuning", "reset_tuning", page == Page.SHIP ? 40 : 48);
        if (page == Page.SHIP) return ship(body, left, hint, tuning);
        var plot = new ResponsePlot(body.card(328, 88, 248, 210), ResponseCurve.FLIGHT, () -> settings.stickCurve);
        var helper = body.card(328, 0, 248, 76);
        if (page == Page.HELI) {
            tuning.add("heli_pitch", settings.heliPitch, defaults.heliPitch, .01, .5, "%.2f°/px", v -> settings.heliPitch = v);
            tuning.add("heli_roll", settings.heliRoll, defaults.heliRoll, .01, .5, "%.2f°/px", v -> settings.heliRoll = v);
            tuning.add("response", settings.heliResponse, defaults.heliResponse, .15, .85, "%.2f", v -> settings.heliResponse = v);
            tuning.add("heli_step", settings.heliStep, defaults.heliStep, .005, .05, "%.3f", v -> settings.heliStep = v);
            curve(tuning, plot);
            helper.heading("hover");
            helper.note(tr("hover_hint", AerobaticsClient.controls().heli.hover.getTranslatedKeyMessage().getString(),
                    AerobaticsClient.controls().heli.level.getTranslatedKeyMessage().getString()), 16, 38, 216, 3);
            updateText(hint, tr("heli_mouse"));
            return () -> {};
        }
        tuning.add("sensitivity", settings.sensitivity, defaults.sensitivity, .01, 1, "%.2f°/px", v -> settings.sensitivity = v);
        tuning.add("response", settings.response, defaults.response, .05, .30, "%.2f", v -> settings.response = v);
        tuning.add("damping", settings.damping, defaults.damping, .10, .85, "%.2f", v -> settings.damping = v);
        tuning.add("trim", settings.trim, defaults.trim, -15, 15, "%.1f°", v -> settings.trim = v);
        curve(tuning, plot);
        var assist = helper.toggle(tr("assist"), 16, 10, 216, settings.assist, on -> {
            settings.assist = on;
            screen.changed();
        });
        var explanation = helper.note("", 16, 39, 216, 3);
        return () -> {
            assist.setEnabled(settings.enabled);
            updateText(explanation, tr(!settings.enabled ? "assist_off" : settings.assist ? "assist_help" : "manual_help"));
            updateText(hint, initialPage() == Page.FLIGHT ? AerobaticsClient.status() : tr("hint"));
        };
    }

    private void curve(Tuning tuning, ResponsePlot plot) {
        tuning.curve("stick_curve", settings.stickCurve, defaults.stickCurve, v -> settings.stickCurve = v, plot);
    }

    private Runnable ship(Panel body, Panel steering, OreLabel hint, Tuning tuning) {
        tuning.add("sensitivity", settings.shipSensitivity, defaults.shipSensitivity, .01, 1, "%.2f°/px",
                v -> settings.shipSensitivity = v);
        tuning.add("landing_height", settings.landingHeight, defaults.landingHeight, 0, 32, "%.0f",
                v -> settings.landingHeight = Math.round(v));
        curve(tuning, ResponsePlot.compact(steering, 184, 190, () -> settings.stickCurve));
        steering.rule(16, 174, 284);
        steering.toggle(tr("star_tether"), 16, 192, 154, settings.shipTether, on -> {
            settings.shipTether = on;
            screen.changed();
        });
        steering.toggle(tr("star_level"), 16, 226, 154, settings.shipLevel, on -> {
            settings.shipLevel = on;
            screen.changed();
        });
        steering.toggle(tr("star_bank"), 16, 260, 154, settings.shipBank, on -> {
            settings.shipBank = on;
            screen.changed();
        });
        var coast = body.card(328, 0, 248, 142);
        coast.heading("coasting");
        coast.label(tr("coast_keys", AerobaticsClient.controls().ship.coast.getTranslatedKeyMessage().getString()),
                TypeRole.BODY, 16, 43, 216).setColorOverride(ColorRole.ACCENT_HIGHLIGHT);
        coast.note(tr("coast_help"), 16, 68, 216, 3);
        var availability = coast.note("", 16, 111, 216, 2);
        var takeoff = body.card(328, 154, 248, 144);
        takeoff.heading("launch_landing");
        takeoff.note(tr("launch_help"), 16, 45, 216, 3);
        takeoff.rule(16, 81, 216);
        takeoff.note(tr("landing_help"), 16, 96, 216, 3);
        updateText(hint, tr("ship_camera_hint"));
        return () -> {
            boolean connected = Minecraft.getInstance().level != null;
            boolean supported = connected && FlyMeCapabilities.coastAvailable();
            availability.setColorOverride(!connected ? ColorRole.TEXT_SECONDARY :
                    supported ? ColorRole.TOAST_SUCCESS_ACCENT : ColorRole.TOAST_WARNING_ACCENT);
            updateText(availability, tr(!connected ? "coast_wait" : supported ? "coast_ready" : "coast_unavailable"));
        };
    }
}
