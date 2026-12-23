package dev.mcoo.aerobatics.integration;

import dev.mcoo.aerobatics.AerobaticsClient;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;

/** Angles of the rendered view, including Fly's quaternion-only camera rotation. */
public final class FlightAssistantView {
    private FlightAssistantView() {}

    public static boolean applies(Camera camera) {
        return camera != null && camera == Minecraft.getInstance().gameRenderer.mainCamera()
                && AerobaticsClient.flying();
    }

    public static float pitchDown(Camera camera) {
        var forward = camera.forwardVector();
        return (float) Math.toDegrees(Math.atan2(-forward.y(), Math.hypot(forward.x(), forward.z())));
    }

    public static float yaw(Camera camera) {
        var forward = camera.forwardVector();
        if (Math.hypot(forward.x(), forward.z()) < 1e-6) return camera.yRot();
        return (float) Math.toDegrees(Math.atan2(-forward.x(), forward.z()));
    }
}
