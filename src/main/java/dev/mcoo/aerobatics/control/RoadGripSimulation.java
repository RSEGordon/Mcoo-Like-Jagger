package dev.mcoo.aerobatics.control;

/**
 * Lightweight control-side estimate of front/rear grip state.
 *
 * <p>This is deliberately not a physics solver. It consumes the values exposed by FlyMe and
 * produces smoothed state for input shaping, recovery shifting, and diagnostics.</p>
 */
public final class RoadGripSimulation {
    private static final float LOW_SPEED_REFERENCE = 2f;
    private static final float LATERAL_PEAK_DEG = 22f;
    private static final float LONGITUDINAL_PEAK = .22f;
    private static final float MAX_DEMAND = 2f;
    private float frontDemand;
    private float rearDemand;
    private float recovery;

    public record Input(float forwardSpeed, float planarSpeed, float driftAngleDeg,
                        float yawRateDegPerSec, float wheelbase, float frontSpin, float rearSpin,
                        float frontSkid, float rearSkid, boolean serverSpin, boolean drifting,
                        boolean grounded, boolean handbrake, float dt) {}

    public record Estimate(float frontDemand, float rearDemand, float frontReserve,
                           float rearReserve, float frontSlipAngleDeg, float rearSlipAngleDeg,
                           float recovery, boolean rearSliding, boolean frontRecovered) {
        public boolean active() {
            return rearSliding || frontDemand > .35f || rearDemand > .35f;
        }
    }

    public Estimate step(Input input) {
        if (input == null || !input.grounded()) {
            frontDemand = approach(frontDemand, 0f, response(input == null ? .05f : input.dt(), .20f));
            rearDemand = approach(rearDemand, 0f, response(input == null ? .05f : input.dt(), .20f));
            recovery = 0f;
            return estimate(0f, 0f, 0f, 0f, false, false);
        }
        float dt = finitePositive(input.dt()) ? Math.min(input.dt(), .2f) : .05f;
        float planar = finiteNonNegative(input.planarSpeed()) ? input.planarSpeed() : 0f;
        float forward = finite(input.forwardSpeed()) ? input.forwardSpeed() : 0f;
        float drift = finite(input.driftAngleDeg()) ? input.driftAngleDeg() : 0f;
        float yaw = finite(input.yawRateDegPerSec())
                ? (float) Math.toRadians(input.yawRateDegPerSec()) : 0f;
        float halfBase = finitePositive(input.wheelbase()) ? input.wheelbase() * .5f : .8f;
        float lateral = planar * (float) Math.sin(Math.toRadians(Math.min(89f, Math.abs(drift))))
                * Math.signum(drift);
        float forwardReference = Math.max(Math.abs(forward), LOW_SPEED_REFERENCE);
        float frontLateral = lateral + yaw * halfBase;
        float rearLateral = lateral - yaw * halfBase;
        float frontAngle = (float) Math.toDegrees(Math.atan2(frontLateral, forwardReference));
        float rearAngle = (float) Math.toDegrees(Math.atan2(rearLateral, forwardReference));
        float frontRaw = demand(frontAngle, input.frontSpin(), input.frontSkid());
        float rearRaw = demand(rearAngle, input.rearSpin(), input.rearSkid());
        float smoothing = response(dt, .16f);
        frontDemand = approach(frontDemand, frontRaw, smoothing);
        rearDemand = approach(rearDemand, rearRaw, smoothing);

        boolean rearSliding = rearDemand > .55f || positive(input.rearSpin()) > .08f
                || positive(input.rearSkid()) > .08f || Math.abs(rearAngle) > 12f;
        boolean frontRecovered = frontDemand < .45f;
        float targetRecovery;
        if (input.handbrake()) {
            targetRecovery = 0f;
        } else if (input.serverSpin()) {
            targetRecovery = 1f;
        } else if (input.drifting() && rearSliding) {
            targetRecovery = .25f;
        } else if (!rearSliding && frontRecovered) {
            targetRecovery = 1f;
        } else {
            targetRecovery = .4f;
        }
        float recoveryResponse = response(dt, targetRecovery > recovery ? .45f : .75f);
        recovery = approach(recovery, targetRecovery, recoveryResponse);
        return estimate(frontAngle, rearAngle, frontDemand, rearDemand, rearSliding, frontRecovered);
    }

    public void reset() {
        frontDemand = rearDemand = recovery = 0f;
    }

    private Estimate estimate(float frontAngle, float rearAngle, float front, float rear,
                              boolean rearSliding, boolean frontRecovered) {
        return new Estimate(front, rear, 1f - Math.clamp(front, 0f, 1f),
                1f - Math.clamp(rear, 0f, 1f), frontAngle, rearAngle, recovery,
                rearSliding, frontRecovered);
    }

    private static float demand(float angle, float spin, float skid) {
        float lateral = Math.abs(angle) / LATERAL_PEAK_DEG;
        float longitudinal = Math.max(positive(spin), positive(skid)) / LONGITUDINAL_PEAK;
        return Math.min(MAX_DEMAND, (float) Math.hypot(lateral, longitudinal));
    }

    private static float response(float dt, float seconds) {
        return 1f - (float) Math.exp(-Math.max(0f, dt) / Math.max(.01f, seconds));
    }

    private static float approach(float current, float target, float amount) {
        return current + (target - current) * Math.clamp(amount, 0f, 1f);
    }

    private static boolean finite(float value) {
        return Float.isFinite(value);
    }

    private static boolean finitePositive(float value) {
        return finite(value) && value > 0f;
    }

    private static boolean finiteNonNegative(float value) {
        return finite(value) && value >= 0f;
    }

    private static float positive(float value) {
        return finite(value) ? Math.max(0f, value) : 0f;
    }
}
