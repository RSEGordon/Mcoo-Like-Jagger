package dev.mcoo.aerobatics.mixin;

import dev.hiore.components.IconKey;
import dev.hiore.components.scene.ToolHubScene;
import dev.mcoo.aerobatics.AerobaticsClient;
import dev.mcoo.aerobatics.ui.HiOreHub;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** HiOre 26.70.90 passes null for all hub icons. Yield to a future native icon. */
@Mixin(value = ToolHubScene.Tool.class, remap = false)
abstract class HiOreToolIconMixin {
    @Inject(method = "icon", at = @At("RETURN"), cancellable = true, require = 0)
    private void jagger$hubIcon(CallbackInfoReturnable<IconKey> result) {
        if (result.getReturnValue() == null
                && AerobaticsClient.MOD_ID.equals(((ToolHubScene.Tool) (Object) this).id())) {
            result.setReturnValue(HiOreHub.HUB_LOGO);
        }
    }
}
