package dev.mcoo.aerobatics.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import dev.hiore.components.OreToolCard;
import dev.hiore.components.platform.IRenderContext;
import dev.hiore.core.geom.Rect2f;
import dev.hiore.theme.ColorRole;
import dev.hiore.theme.SizeToken;
import dev.mcoo.aerobatics.AerobaticsClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * In 26.70.90 the hub paints a square badge even for transparent SVG logos.
 * Suppress just that square on our tile. HiOre still draws the face, hover,
 * focus, pin, launch arrow, labels, and all other mods' icon backgrounds.
 */
@Mixin(value = OreToolCard.class, remap = false)
abstract class HiOreLogoLayerMixin {
    @Unique
    private boolean jagger$badge(float width, float height) {
        return width == height && width <= SizeToken.HUB_TILE_ICON_BOX.value()
                && AerobaticsClient.MOD_ID.equals(((OreToolCard) (Object) this).toolId());
    }

    @ModifyExpressionValue(method = "renderTile", require = 0, at = @At(value = "FIELD",
            target = "Ldev/hiore/theme/SizeToken;HUB_TILE_ICON:Ldev/hiore/theme/SizeToken;"))
    private SizeToken jagger$useIconArea(SizeToken original) {
        return AerobaticsClient.MOD_ID.equals(((OreToolCard) (Object) this).toolId())
                ? SizeToken.HUB_TILE_ICON_BOX : original;
    }

    // Ore uses a fill and outline, Modern and Soft use two nested rectangles.
    @WrapWithCondition(method = "renderTile", require = 0, at = @At(value = "INVOKE",
            target = "Ldev/hiore/components/OreToolCard;fill(Ldev/hiore/components/platform/IRenderContext;Ldev/hiore/theme/ColorRole;FFFF)V"))
    private boolean jagger$oreFill(OreToolCard self, IRenderContext ctx, ColorRole role,
                                  float x, float y, float w, float h) {
        return !jagger$badge(w, h);
    }

    @WrapWithCondition(method = "renderTile", require = 0, at = @At(value = "INVOKE",
            target = "Ldev/hiore/components/OreToolCard;outline(Ldev/hiore/components/platform/IRenderContext;Ldev/hiore/theme/ColorRole;FFFFF)V"))
    private boolean jagger$oreRim(OreToolCard self, IRenderContext ctx, ColorRole role,
                                 float x, float y, float w, float h, float stroke) {
        return !jagger$badge(w, h);
    }

    @WrapWithCondition(method = "renderTile", require = 0, at = @At(value = "INVOKE",
            target = "Ldev/hiore/components/platform/IRenderContext;submitPixelRect(Ldev/hiore/core/geom/Rect2f;I)V"))
    private boolean jagger$modernBadge(IRenderContext ctx, Rect2f rect, int color) {
        return !jagger$badge(rect.width(), rect.height());
    }

    @WrapWithCondition(method = "renderTile", require = 0, at = @At(value = "INVOKE",
            target = "Ldev/hiore/components/platform/IRenderContext;submitSdfRect(Ldev/hiore/core/geom/Rect2f;IFF)V"))
    private boolean jagger$softBadge(IRenderContext ctx, Rect2f rect, int color, float radius, float border) {
        return !jagger$badge(rect.width(), rect.height());
    }
}
