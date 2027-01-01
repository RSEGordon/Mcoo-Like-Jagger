package dev.mcoo.aerobatics.ui;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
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
        static final RenderPipeline OUTLINE = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath(AerobaticsClient.MOD_ID, "pipeline/vision/highlight"))
                .withVertexShader(SHADER).withFragmentShader(SHADER)
                .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
                .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
                .withVertexBinding(0, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withCull(false).build();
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
            ready = RenderSystem.getDevice().precompilePipeline(Pipeline.OUTLINE).isValid();
            if (!ready) throw new IllegalStateException("Invalid HUD outline pipeline");
        } catch (RuntimeException | LinkageError error) {
            failed = true;
            LoggerFactory.getLogger(AerobaticsClient.MOD_ID).warn("HUD 轮廓光不可用，保留基础材质", error);
        }
    }

    boolean frame(Rect2f b, Layer layer, float lift, float alpha, boolean opaque,
                  float pointerX, float pointerY, float hot) {
        if (!ready) return false;
        if (opacity*alpha < .002f || b.isEmpty()) return true;
        float cut = HudFrame.cut(layer);
        int visibility = channel(opacity*alpha)<<24;
        submit(b.x(), b.y(), b.width(), b.height(), visibility | channel(lift)<<16, SHADOW_PAD, cut);
        // Pointer position in RG. The high bit of B requests a solid backing
        // where windows overlap, leaving seven bits for the focus highlight.
        int data = visibility | channel((pointerX-b.x())/b.width())<<16
                | channel((pointerY-b.y())/b.height())<<8 | (opaque ? 128 : 0) | Math.round(127*hot);
        submit(b.x(), b.y(), b.width(), b.height(), data, 0, cut);
        return true;
    }

    private void submit(float x, float y, float w, float h, int data, float padding, float cut) {
        var state = Minecraft.getInstance().gameRenderer.gameRenderState().guiRenderState;
        state.addGuiElement(new Highlight(originX+(x-padding)*scale, originY+(y-padding)*scale,
                (w+2*padding)*scale, (h+2*padding)*scale, Math.round(w*8), Math.round(h*8), data, padding, cut));
    }

    private static int channel(float value) { return Math.round(Math.clamp(value,0f,1f)*255); }

    private record Highlight(float x, float y, float w, float h, int halfW, int halfH, int data, float padding, float cut)
            implements GuiElementRenderState {
        @Override public RenderPipeline pipeline() { return Pipeline.OUTLINE; }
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
