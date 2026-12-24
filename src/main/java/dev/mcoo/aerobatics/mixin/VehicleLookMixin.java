package dev.mcoo.aerobatics.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.integration.GroundProvider;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Render-time offsets on the active FlyMe camera lease. */
@Pseudo
@Mixin(targets = "dev.flymetothemcoo.adapter262.client.compat.McooFlightSimCompat", remap = false)
abstract class VehicleLookMixin {
    // FlyMe shares these local rotations between rotor and ship cameras, the
    // cockpit transform and the frustum. Its public setters exclude airplanes.
    @ModifyReturnValue(method = "shipYaw(F)F", at = @At("RETURN"), require = 0)
    private static float aerobatics$aircraftYaw(float yaw, float partialTick) {
        return AerobaticsClient.aircraftLook(false, yaw, partialTick);
    }

    @ModifyReturnValue(method = "shipPitch(F)F", at = @At("RETURN"), require = 0)
    private static float aerobatics$aircraftPitch(float pitch, float partialTick) {
        return AerobaticsClient.aircraftLook(true, pitch, partialTick);
    }

    @ModifyReturnValue(method = "groundYawOffset(F)F", at = @At("RETURN"), require = 0)
    private static float aerobatics$rearYaw(float yaw) {
        if (!AerobaticsClient.groundAvailable() || !GroundProvider.rearView()) return yaw;
        return Minecraft.getInstance().options.getCameraType().isMirrored() ? 0f : 180f;
    }

    @ModifyReturnValue(method = "groundLookPitch(F)F", at = @At("RETURN"), require = 0)
    private static float aerobatics$rearPitch(float pitch) {
        return AerobaticsClient.groundAvailable() && GroundProvider.rearView() ? 0f : pitch;
    }
}
