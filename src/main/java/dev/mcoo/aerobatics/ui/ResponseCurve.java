package dev.mcoo.aerobatics.ui;

import dev.mcoo.aerobatics.control.RoadControl;
import dev.mcoo.aerobatics.input.PadInput;

/** The marker is always at half stick travel, including the road dead zone. */
enum ResponseCurve {
    FLIGHT, ROAD;

    float output(float input, double curve) {
        return this == ROAD ? RoadControl.stick(input, curve, 0, 0) : PadInput.shape(input, curve);
    }

    double curveAtMidpoint(double target) {
        // Both controllers interpolate linearly on each side of the neutral setting.
        double neutral = output(.5f, 0);
        int side = target > neutral ? -1 : 1;
        double fraction = (target - neutral) / (output(.5f, side) - neutral);
        return Math.round(side * Math.clamp(fraction, 0, 1) * 100) / 100.0;
    }
}
