package dev.mcoo.aerobatics.input;

import dev.mcoo.aerobatics.control.FlightController.Input;

/** Adds inertia to pilot commands. Yaw already has its own rate controller. */
public final class PilotAxes {
    private float throttle;
    private float pitch;
    private float roll;
    private float lateral;

    public Input sample(Input requested, Input keys, boolean helicopter) {
        return sample(requested, keys, helicopter, false);
    }

    public Input sample(Input requested, Input keys, boolean helicopter, boolean digitalRoll) {
        float cyclicRamp = helicopter ? .2f : .27f;
        throttle = step(throttle, requested.throttle(), requested.throttleHeld(), keys.throttleHeld() ? .34f : .6f);
        pitch = step(pitch, requested.pitch(), requested.pitchHeld(), keys.pitchHeld() ? cyclicRamp : .65f);
        roll = step(roll, requested.roll(), requested.rollHeld(),
                keys.rollHeld() || digitalRoll ? cyclicRamp : .65f);
        lateral = step(lateral, requested.lateral(), requested.lateralHeld(), keys.lateralHeld() ? .2f : .6f);
        return new Input(throttle, pitch, roll, requested.mouseDx(), requested.freeLook(),
                requested.throttleHeld(), requested.pitchHeld(), requested.rollHeld(), lateral, requested.lateralHeld());
    }

    public static final float COUNTER_RAMP = .22f;
    public static final float UNWIND_STEP = .6f;

    /** Unwind before changing lock. A short correction must not build a full opposite command. */
    public static float roadSteer(float value, boolean left, boolean right, float slipDeg) {
        int target = Boolean.compare(left, right);
        return step(value, target, left || right, target * slipDeg > 8f ? COUNTER_RAMP : .45f);
    }

    public void reset() {
        throttle = pitch = roll = lateral = 0;
    }

    public static float step(float value, float target, boolean held, float ramp) {
        if (target == 0 && held) return 0;
        // Brake before reversing, then accelerate in the new direction on the next tick.
        if (value * target < 0) return Math.copySign(Math.max(0, Math.abs(value) - UNWIND_STEP), value);
        float step = Math.abs(target) < Math.abs(value) ? .35f : ramp;
        float difference = target - value;
        return Math.abs(difference) <= step ? target : value + Math.copySign(step, difference);
    }
}
