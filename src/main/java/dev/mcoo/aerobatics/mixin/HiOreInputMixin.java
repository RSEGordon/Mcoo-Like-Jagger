package dev.mcoo.aerobatics.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.hiore.adapter262.OreFabricScreenHost;
import dev.hiore.components.platform.IInputSink;
import dev.mcoo.aerobatics.ui.AerobaticsScreen;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Correct the pointer after conversion to HiOre units and before viewport fitting. */
@Mixin(value = OreFabricScreenHost.class, remap = false)
abstract class HiOreInputMixin {
    @Shadow @Final private Screen screen;

    // Read the original sink on every bind. This leaves the stored sink and other
    // screens intact even when another mod also decorates the bridge constructor.
    @ModifyExpressionValue(method = "bindScreenEvents", at = @At(value = "FIELD",
            target = "Ldev/hiore/adapter262/OreFabricScreenHost;inputSink:Ldev/hiore/components/platform/IInputSink;"))
    private IInputSink jagger$route(IInputSink sink) {
        if (!(screen instanceof AerobaticsScreen panel) || !(sink instanceof IInputSink.Routing route))
            return sink;
        // Routing.accept also forwards passive hover here.
        return (IInputSink.Routing) event -> panel.exiting() || route.dispatch(panel.adjustPointer(event));
    }
}
