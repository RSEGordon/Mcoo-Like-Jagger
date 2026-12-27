package dev.mcoo.aerobatics.integration;

import dev.flymetothemcoo.api.FlyMeApi;
import dev.mcoo.aerobatics.config.Settings;
import dev.mcoo.aerobatics.control.FlightController;
import dev.mcoo.aerobatics.input.PadInput;
import dev.mcoo.aerobatics.input.PilotAxes;
import dev.mcoo.aerobatics.input.VehicleBindings;
import net.minecraft.client.Minecraft;

final class AircraftControls {
    private final FlightController controller = new FlightController(FlyMeCapabilities::aeroAvailable);
    private final PilotAxes pilotAxes = new PilotAxes();
    private final VehicleBindings.Flight keys;
    private final Settings settings;

    AircraftControls(Settings settings, VehicleBindings.Flight keys) {
        this.settings = settings;
        this.keys = keys;
    }

    String sample(FlightFrame frame) {
        var ctx = frame.context();
        var caps = frame.capabilities();
        var axes = frame.axes();
        boolean observing = frame.observing();
        double dx = frame.dx(), dy = frame.dy();
        boolean airplane = "AIRPLANE".equals(caps.flightProfile());
        // A shallow mouse curve gives precise small corrections without reducing the
        // largest gestures. It runs before Controlify adds the analog heading input.
        double mouse = airplane ? dx * (0.75 + 0.25 * Math.min(Math.abs(dx) / 60, 1)) : dx;
        var keysDown = FlightController.Input.keys(keys.increase.isDown(), keys.decrease.isDown(),
                keys.down.isDown(), keys.up.isDown(), keys.left.isDown(), keys.right.isDown(),
                observing ? 0 : mouse, observing);
        double mousePitch = observing ? 0 : -dy;
        if (Minecraft.getInstance().options.invertMouseY().get()) mousePitch = -mousePitch;
        var params = settings.assist && !airplane
                ? FlyMeApi.currentVehicleFlightParams().orElse(null) : null;
        var pad = PadInput.current();
        var requested = pad == null ? keysDown
                : pad.merge(keysDown, caps.yawRate(), settings.sensitivity, settings.stickCurve);
        var input = pilotAxes.sample(requested, keysDown, "HELICOPTER".equals(caps.flightProfile()));
        var f = controller.sample(ctx, caps, params, input, mousePitch, settings.assist,
                settings.sensitivity, settings.response, settings.damping, settings.trim);
        axes.setAxes(f.throttle(), f.yaw(), f.pitch(), f.roll(), false);
        return f.status();
    }

    void reset() {
        controller.reset();
        pilotAxes.reset();
    }
}
