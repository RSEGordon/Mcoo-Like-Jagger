package dev.mcoo.aerobatics.ui;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.hiore.core.geom.Rect2f;
import dev.mcoo.aerobatics.ui.PanelElements.Layer;
import dev.mcoo.aerobatics.AerobaticsClient;
import org.slf4j.LoggerFactory;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.resources.Identifier;

/** Satin instrument bezels with a narrow highlight near the pointer. */
final class VisionHighlight {
    private static final float SHADOW_PAD = 5;

    private static final class Pipeline {
        private static final Identifier SHADER = Identifier.fromNamespaceAndPath(AerobaticsClient.MOD_ID, "vision/highlight");
        static final RenderPipeline OUTLINE = builder("highlight", BlendFunction.TRANSLUCENT).build();
        static final RenderPipeline CUTOUT = builder("cutout",
                new BlendFunction(BlendFactor.ZERO, BlendFactor.ONE_MINUS_SRC_ALPHA))
                .withShaderDefine("JAGGER_CUTOUT").build();

        private static RenderPipeline.Builder builder(String name, BlendFunction blend) {
            return RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath(AerobaticsClient.MOD_ID, "pipeline/vision/" + name))
                    .withVertexShader(SHADER).withFragmentShader(SHADER)
                    .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
                    .withColorTargetState(new ColorTargetState(blend))
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withCull(false);
        }
    }

    private boolean ready, failed;
    private float scale, originX, originY, opacity;

    void begin(boolean drawing, float scale, float x, float y, float opacity) {
        this.scale = scale;
        originX = x;
        originY = y;
        this.opacity = opacity;
        ready = false;
        if (failed || !drawing) return;
        try {
            var device = RenderSystem.getDevice();
            ready = device.precompilePipeline(Pipeline.OUTLINE).isValid()
                    && device.precompilePipeline(Pipeline.CUTOUT).isValid();
            if (!ready) throw new IllegalStateException("Invalid HUD outline pipeline");
        } catch (RuntimeException | LinkageError error) {
            failed = true;
            LoggerFactory.getLogger(AerobaticsClient.MOD_ID).warn("HUD 轮廓光不可用，保留基础材质", error);
        }
    }

    boolean frame(Rect2f b, Layer layer, float lift, float alpha, boolean overlaps,
                  float pointerX, float pointerY, float hot) {
        if (!ready) return false;
        if (opacity*alpha < .002f || b.isEmpty()) return true;
        float cut = HudFrame.cut(layer);
        int visibility = channel(opacity*alpha)<<24;
        if (overlaps) {
            // Erase lower HUD pixels inside the foreground silhouette. The filtered
            // world is in a separate target, so the panel keeps its usual opacity.
            submit(b, visibility, 0, cut, Pipeline.CUTOUT);
            Minecraft.getInstance().gameRenderer.gameRenderState().guiRenderState.nextStratum();
        }
        submit(b, visibility | channel(lift)<<16, SHADOW_PAD, cut, Pipeline.OUTLINE);
        int data = visibility | channel((pointerX-b.x())/b.width())<<16
                | channel((pointerY-b.y())/b.height())<<8 | channel(hot);
        submit(b, data, 0, cut, Pipeline.OUTLINE);
        return true;
    }

    private void submit(Rect2f b, int data, float padding, float cut, RenderPipeline pipeline) {
        var state = Minecraft.getInstance().gameRenderer.gameRenderState().guiRenderState;
        state.addGuiElement(new Highlight(originX+(b.x()-padding)*scale, originY+(b.y()-padding)*scale,
                (b.width()+2*padding)*scale, (b.height()+2*padding)*scale,
                Math.round(b.width()*8), Math.round(b.height()*8), data, padding, cut, pipeline));
    }

    private static int channel(float value) { return Math.round(Math.clamp(value,0f,1f)*255); }

    private record Highlight(float x, float y, float w, float h, int halfW, int halfH, int data, float padding,
                             float cut, RenderPipeline pipeline)
            implements GuiElementRenderState {
        @Override public TextureSetup textureSetup() { return TextureSetup.noTexture(); }
        @Override public ScreenRectangle scissorArea() { return null; }
        @Override public ScreenRectangle bounds() {
            return new ScreenRectangle((int)Math.floor(x), (int)Math.floor(y),
                    (int)Math.ceil(w)+1, (int)Math.ceil(h)+1);
        }
        @Override public void buildVertices(VertexConsumer out) {
            vertex(out, x, y, -1,-1);
            vertex(out, x, y+h, -1,1);
            vertex(out, x+w, y+h, 1,1);
            vertex(out, x+w, y, 1,-1);
        }
        private void vertex(VertexConsumer out, float x, float y, float u, float v) {
            // Preserve the unexpanded shape in UV2. Encode padding and cut in UV0.
            out.addVertex(x,y,0).setColor(data).setUv(u*(1+padding), v*(1+cut)).setUv2(halfW,halfH);
        }
    }
}
