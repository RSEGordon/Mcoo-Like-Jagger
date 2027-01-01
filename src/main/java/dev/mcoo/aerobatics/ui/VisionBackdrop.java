package dev.mcoo.aerobatics.ui;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import dev.mcoo.aerobatics.AerobaticsClient;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import org.slf4j.LoggerFactory;

import java.util.Optional;

/** The world is filtered once, before either the text or the curved HUD is composited. */
final class VisionBackdrop implements AutoCloseable {
    private TextureTarget scene, scratch;
    private boolean failed;

    private static final class Filter {
        static final RenderPipeline REDUCE = pipeline(0), X = pipeline(1), Y = pipeline(2), DIM = pipeline(3);

        private static RenderPipeline pipeline(int step) {
            return RenderPipeline.builder(RenderPipelines.POST_PROCESSING_SNIPPET)
                    .withLocation(Identifier.fromNamespaceAndPath(AerobaticsClient.MOD_ID, "pipeline/vision/backdrop_" + step))
                    .withVertexShader("core/screenquad")
                    .withFragmentShader(Identifier.fromNamespaceAndPath(AerobaticsClient.MOD_ID, "vision/backdrop"))
                    .withShaderDefine("FILTER_STEP", step)
                    .withBindGroupLayout(BindGroupLayouts.IN_SAMPLER)
                    .withColorTargetState(ColorTargetState.DEFAULT)
                    .withCull(false).build();
        }
    }

    boolean failed() { return failed; }

    void render(RenderTarget output) {
        if (failed) return;
        try {
            var device = RenderSystem.getDevice();
            if (!device.precompilePipeline(Filter.REDUCE).isValid() || !device.precompilePipeline(Filter.X).isValid()
                    || !device.precompilePipeline(Filter.Y).isValid() || !device.precompilePipeline(Filter.DIM).isValid())
                throw new IllegalStateException("Invalid backdrop filter");
            int w = (output.width+3)/4, h = (output.height+3)/4;
            scene = resize(scene, w, h, "Jagger backdrop");
            scratch = resize(scratch, w, h, "Jagger Gaussian");
            var encoder = device.createCommandEncoder();
            draw(encoder, Filter.REDUCE, output, scene);
            draw(encoder, Filter.X, scene, scratch);
            draw(encoder, Filter.Y, scratch, scene);
            draw(encoder, Filter.DIM, scene, output);
        } catch (RuntimeException | LinkageError failure) {
            failed = true;
            LoggerFactory.getLogger(AerobaticsClient.MOD_ID).warn("高斯模糊不可用，保留暗色背景", failure);
            close();
        }
    }

    private static TextureTarget resize(TextureTarget target, int w, int h, String name) {
        if (target == null) return new TextureTarget(name, w, h, false, GpuFormat.RGBA8_UNORM);
        if (target.width != w || target.height != h) target.resize(w, h);
        return target;
    }

    private static void draw(CommandEncoder encoder, RenderPipeline pipeline, RenderTarget from, RenderTarget to) {
        try (var pass = encoder.createRenderPass(() -> "Jagger backdrop", to.getColorTextureView(), Optional.empty())) {
            pass.setPipeline(pipeline);
            RenderSystem.bindDefaultUniforms(pass);
            pass.bindTexture("InSampler", from.getColorTextureView(),
                    RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
            pass.draw(3, 1, 0, 0);
        }
    }

    @Override public void close() {
        if (scene != null) scene.destroyBuffers();
        if (scratch != null) scratch.destroyBuffers();
        scene = scratch = null;
    }
}
