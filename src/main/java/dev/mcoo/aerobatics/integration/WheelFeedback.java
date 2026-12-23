package dev.mcoo.aerobatics.integration;

import dev.flymetothemcoo.api.FlyMeApi;
import dev.flymetothemcoo.api.GroundWheelTelemetry;

/** Negative slip values mean no usable sample. Null spin keeps the legacy HUD estimator. */
record WheelFeedback(float spin, float skid, Boolean serverSpin) {
    static final WheelFeedback NONE = new WheelFeedback(-1, -1, null);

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
}
