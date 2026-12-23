package dev.mcoo.aerobatics.mixin;

import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.integration.FlightProvider;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Shadow private double accumulatedDX;
    @Shadow private double accumulatedDY;

    // During aircraft free look both deltas belong to the camera, never the player.
    @Inject(method = "turnPlayer", at = @At("HEAD"), cancellable = true)
    private void aerobatics$turn(double elapsed, CallbackInfo callback) {
        if (AerobaticsClient.capture(accumulatedDX, accumulatedDY)) {
            callback.cancel();
        } else if (accumulatedDY != 0 && FlightProvider.freeLook() && AerobaticsClient.flying()) {
            accumulatedDY = 0;
        }
    }
}
