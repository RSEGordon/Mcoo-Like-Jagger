package dev.mcoo.aerobatics.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mcoo.aerobatics.ui.VisionSurface;
import dev.mcoo.aerobatics.ui.VisionTransform;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Capture just the marked HiOre layers, preserving vanilla clipping, text and blur ordering. */
@Mixin(GuiRenderer.class)
abstract class GuiRendererMixin {
    @Shadow @Final private List<?> draws;
    @Shadow private StagedVertexBuffer.Draw previousDraw;
    @Unique private int jagger$start;
    @Unique private int jagger$end;
    @Unique private VisionSurface.Layer jagger$layer;
    @Unique private VisionTransform.Batch jagger$batch;

    @Inject(method = "prepare", at = @At("HEAD"))
    private void jagger$reset(CallbackInfo ci) {
        jagger$start = jagger$end = -1;
        jagger$layer = null;
        jagger$batch = null;
    }

    // Return the upstream consumer unchanged for all other screens, including Clair.
    @ModifyArg(method = "addElementsToMeshes", index = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/state/gui/GuiRenderState;forEachElement(Ljava/util/function/Consumer;Lnet/minecraft/client/renderer/state/gui/GuiRenderState$TraverseRange;)V"))
    private Consumer<GuiElementRenderState> jagger$mark(Consumer<GuiElementRenderState> emit) {
        if (!(Minecraft.getInstance().gui.screen() instanceof VisionSurface.Host host)
                || !host.hasVisionSurface()) return emit;
        return element -> {
            if (element instanceof VisionTransform transform) {
                jagger$batch = transform.batch();
                return;
            }
            if (element instanceof VisionSurface.Layer layer) {
                jagger$batch = null;
                previousDraw = null;
                if (layer.opening()) {
                    jagger$start = draws.size();
                    jagger$layer = layer;
                    return;
                }
                if (jagger$layer == null || layer.target() != jagger$layer.target() || draws.size() <= jagger$start) return;
                jagger$end = draws.size(); // The next draw composites the curved mesh.
            }
            emit.accept(jagger$batch == null ? element : jagger$batch.wrap(element));
        };
    }

    @WrapOperation(method = "draw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/render/GuiRenderer;executeDrawRange(Ljava/util/function/Supplier;Lcom/mojang/blaze3d/pipeline/RenderTarget;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;II)V"))
    private void jagger$drawHud(GuiRenderer renderer, Supplier<String> label, RenderTarget output,
                               GpuBufferSlice uniforms, int start, int end, Operation<Void> draw) {
        if (jagger$start < start || jagger$end <= jagger$start || jagger$end >= end) {
            draw.call(renderer, label, output, uniforms, start, end);
            return;
        }
        if (start < jagger$start) draw.call(renderer, label, output, uniforms, start, jagger$start);
        jagger$layer.filterScene(output);
        var target = jagger$layer.target();
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
                target.getColorTexture(), GuiRenderer.CLEAR_COLOR, target.getDepthTexture(), 0d);
        draw.call(renderer, label, target, uniforms, jagger$start, jagger$end);
        draw.call(renderer, label, output, uniforms, jagger$end, end);
    }
}
