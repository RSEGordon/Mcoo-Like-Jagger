package lab.mixin;

import lab.Probe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only in the disposable probe JAR. Reproduce the same expired pose as a stalled server. */
@Pseudo
@Mixin(targets = "dev.flymetothemcoo.adapter262.client.state.ClientProxyStateRegistry$ClientProxyState", remap = false)
abstract class MissingPose {
    @Inject(method = "hasLiveTelemetry", at = @At("HEAD"), cancellable = true, require = 0)
    private void lab$gap(CallbackInfoReturnable<Boolean> result) {
        if (Probe.withholdPose) result.setReturnValue(false);
    }
}
