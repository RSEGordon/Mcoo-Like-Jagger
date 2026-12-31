package dev.mcoo.aerobatics.integration;

import dev.flymetothemcoo.api.FlyMeApi;
import dev.flymetothemcoo.api.GroundWheelTelemetry;

/** Negative slip values mean no usable sample. Null spin keeps the legacy HUD estimator. */
record WheelFeedback(float spin, float skid, Boolean serverSpin) {
    static final WheelFeedback NONE = new WheelFeedback(-1, -1, null);

    record Axles(float frontSpin, float rearSpin, float frontSkid, float rearSkid,
                 float yawRateDegPerSec) {
        static final Axles NONE = new Axles(0, 0, 0, 0, 0);
    }

    static WheelFeedback read(int id) {
        return from(FlyMeApi.getGroundWheelTelemetry(id, 1).orElse(null));
    }

    static WheelFeedback from(GroundWheelTelemetry frame) {
        if (frame == null) return NONE;
        float spin = -1, skid = -1;
        for (var wheel : frame.wheels()) {
            if (!wheel.grounded()) continue;
            if (wheel.driven()) spin = Math.max(spin, Math.max(0, wheel.slipRatio()));
            skid = Math.max(skid, wheel.locked() ? 1 : Math.max(0, -wheel.slipRatio()));
        }
        return new WheelFeedback(spin, skid, FlyMeCapabilities.Ground.SPIN ? frame.spinning() : null);
    }

    static Axles axles(GroundWheelTelemetry frame) {
        if (frame == null || frame.wheels().size() < 4) return Axles.NONE;
        float frontSpin = 0, rearSpin = 0, frontSkid = 0, rearSkid = 0;
        for (int i = 0; i < 4; i++) {
            var wheel = frame.wheels().get(i);
            if (!wheel.grounded()) continue;
            float spin = wheel.driven() ? Math.max(0, wheel.slipRatio()) : 0;
            float skid = wheel.locked() ? 1 : Math.max(0, -wheel.slipRatio());
            if (i < 2) {
                frontSpin = Math.max(frontSpin, spin);
                frontSkid = Math.max(frontSkid, skid);
            } else {
                rearSpin = Math.max(rearSpin, spin);
                rearSkid = Math.max(rearSkid, skid);
            }
        }
        return new Axles(frontSpin, rearSpin, frontSkid, rearSkid, frame.yawRateDegPerSec());
    }
}
