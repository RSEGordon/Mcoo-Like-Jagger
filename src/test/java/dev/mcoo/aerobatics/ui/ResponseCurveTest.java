package dev.mcoo.aerobatics.ui;

import dev.mcoo.aerobatics.control.RoadControl;
import dev.mcoo.aerobatics.input.PadInput;

public final class ResponseCurveTest {
    public static void main(String[] args) {
        for (ResponseCurve plot : ResponseCurve.values()) {
            assert plot.curveAtMidpoint(-.1) == 1;
            assert plot.curveAtMidpoint(1.1) == -1;
            double previous = 1;
            for (int step = -100; step <= 100; step++) {
                double curve = step / 100.0;
                double output = plot == ResponseCurve.ROAD
                        ? RoadControl.stick(.5f, curve, 0, 0) : PadInput.shape(.5f, curve);
                assert output < previous;
                assert plot.curveAtMidpoint(output) == curve : plot + " " + curve;
                if (step > -100) {
                    assert plot.curveAtMidpoint(.75 * output + .25 * previous) == curve;
                    assert plot.curveAtMidpoint(.25 * output + .75 * previous) == (step - 1) / 100.0;
                }
                previous = output;
            }
        }
        System.out.println("Flight and road response curve round trips, snapping and clamping passed");
    }
}
