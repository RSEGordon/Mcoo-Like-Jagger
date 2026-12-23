package dev.mcoo.aerobatics.integration;

import dev.flymetothemcoo.api.GroundWheelTelemetry;
import dev.flymetothemcoo.api.WheelTelemetry;
import java.util.List;

public final class WheelFeedbackTest {
    public static void main(String[] args) {
        var air = new WheelTelemetry(false, true, false, 0);
        var free = new WheelTelemetry(true, false, false, .95f);
        var driven = new WheelTelemetry(true, true, false, .4f);
        var brake = new WheelTelemetry(true, false, false, -.6f);
        var locked = new WheelTelemetry(true, true, true, 0);
        assert WheelFeedback.from(null).equals(WheelFeedback.NONE);
        assert sample(false, air, air, air, air).equals(new WheelFeedback(-1, -1, false));
        assert sample(true, free, brake, driven, air).equals(new WheelFeedback(.4f, .6f, true));
        assert sample(false, free, brake, air, air).equals(new WheelFeedback(-1, .6f, false));
        assert sample(false, free, brake, locked, air).equals(new WheelFeedback(0, 1, false));
        System.out.println("Official wheel feedback and server spin passed");
    }

    private static WheelFeedback sample(boolean spinning, WheelTelemetry... wheels) {
        return WheelFeedback.from(new GroundWheelTelemetry(7, 10, spinning, 0, List.of(wheels)));
    }
}
