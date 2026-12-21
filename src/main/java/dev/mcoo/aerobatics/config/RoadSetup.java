package dev.mcoo.aerobatics.config;

/** Per-car snapshot. Field names are the existing JSON keys under cars.<instanceId>. */
final class RoadSetup {
    private final double gear, drift, brake, suspension, steering;
    private final double split, power, coast;
    private final double curve, right, up, distance;
    private final boolean follow, dynamic, abs, tcs, esc, counter, manual;

    RoadSetup(Settings source) {
        gear = source.groundGear;
        drift = source.groundDrift;
        brake = source.groundBrake;
        suspension = source.groundSuspension;
        steering = source.groundSteering;
        split = source.frontBias;
        power = source.powerLock;
        coast = source.coastLock;
        curve = source.groundCurve;
        right = source.groundRight;
        up = source.groundUp;
        distance = source.groundDistance;
        follow = source.driftCamera;
        dynamic = source.dynamicCamera;
        abs = source.roadAbs;
        tcs = source.roadTcs;
        esc = source.roadEsc;
        counter = source.counterAssist;
        manual = source.manualGears;
    }

    /** A garage submission cannot change the driver's controls, assists or camera. */
    void applyTuning(Settings target) {
        target.groundGear = gear;
        target.groundDrift = drift;
        target.groundBrake = brake;
        target.groundSuspension = suspension;
        target.groundSteering = steering;
        target.frontBias = split;
        target.powerLock = power;
        target.coastLock = coast;
    }

    void apply(Settings target) {
        applyTuning(target);
        target.groundCurve = curve;
        target.groundRight = right;
        target.groundUp = up;
        target.groundDistance = distance;
        target.driftCamera = follow;
        target.dynamicCamera = dynamic;
        target.roadAbs = abs;
        target.roadTcs = tcs;
        target.roadEsc = esc;
        target.counterAssist = counter;
        target.manualGears = manual;
    }
}
