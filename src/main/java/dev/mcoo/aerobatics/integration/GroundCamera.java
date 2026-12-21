package dev.mcoo.aerobatics.integration;

import dev.flymetothemcoo.api.*;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.config.Settings;
import net.minecraft.client.Minecraft;

/** Owns the FlyMe camera handle and its per-vehicle smoothing history. */
final class GroundCamera {
    private boolean rear;
    private float pullback;
    private CameraOverrideHandle camera;
    private float offset, followTarget;
    private boolean padCamera;
    private static final CameraFollowOptions PAD_FOLLOW = new CameraFollowOptions(true, true, true,
            true, true, true, true, true);
    private static final CameraFollowOptions FOLLOW = new CameraFollowOptions(true, false, true,
            true, false, false, false, true);

    boolean rearView() { return rear; }

    void suspend() {
        rear = false;
        if (!Minecraft.getInstance().isWindowActive()) release();
        else if (camera != null) {
            if (padCamera) camera.setGroundLook(0, 0);
            else camera.setThirdPersonYawOffset(offset);
        }
    }

    void update(GroundControlContext ctx, Settings settings, GroundProvider.Pedals p, float slip) {
        boolean first = Minecraft.getInstance().options.getCameraType().isFirstPerson();
        if (padCamera != (p != null)) release();
        padCamera = p != null;
        rear = false;
        if ((padCamera || !first) && !FlightProvider.freeLook()) {
            camera = FlyMeApi.requestCameraOverride(AerobaticsClient.MOD_ID, ctx.instanceId(), padCamera ? PAD_FOLLOW : FOLLOW).orElse(null);
            // Two low-pass stages ease into a new slide and slow down before reversing.
            // FlyMe interpolates these samples on the render clock.
            float speedWeight = Math.clamp((ctx.forwardSpeedMps() - 2f) / 4f, 0f, 1f);
            float slipWeight = Math.clamp((Math.abs(slip) - 1f) / 3f, 0f, 1f);
            float follow = settings.driftCamera && slip != 0 ? -slip * .65f * speedWeight * slipWeight : 0;
            followTarget += (follow - followTarget) * .36f;
            offset += Math.clamp((followTarget - offset) * .36f, -4f, 4f);
            if (follow == 0 && Math.abs(offset) < .05f && Math.abs(followTarget) < .05f) offset = followTarget = 0;
            float target=settings.dynamicCamera && !first ? Math.min(2.8f,Math.abs(ctx.forwardSpeedMps())*.052f
                    + Math.min(.7f,Math.abs(slip)*.012f)) : 0;
            pullback+=(target-pullback)*(target>pullback?.12f:.18f);
            if (camera != null) camera.setThirdPersonOffset((float)settings.groundRight,
                    (float)settings.groundUp, Math.clamp((float)settings.groundDistance+pullback,-16,16));
            if (camera != null && p != null) {
                rear = p.rearView();
                double length = Math.hypot(p.lookX(), p.lookY());
                float gain = length > .1 ? (float)((Math.min(1, length) - .1) / (.9 * length)) : 0;
                float yaw = gain > 0 ? p.lookX() * gain * 150 : first ? 0 : offset;
                camera.setGroundLook(yaw, p.lookY() * gain * 65);
            } else if (camera != null) camera.setThirdPersonYawOffset(offset);
        } else release();
    }

    void release() {
        rear = false;
        if (camera != null) camera.close();
        camera = null;
        offset = followTarget = pullback = 0;
    }
}
