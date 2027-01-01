package ggtusr.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "com.maxim.resolutionscaler.render.GpuCompat$PassHandle", remap = false)
abstract class LegacyTextureMixin {
    @Unique private static int ggtusr$uncachedFrom = Integer.MAX_VALUE;

    // Vanilla 1.20/1.21 tracks only 12 units. Iris and some loaders extend
    // this cache. Use the actual cache wherever available, and bypass it only
    // for GGTU's additional samplers. PassHandle.close resets the active unit.
    @Redirect(method = "bindTexture", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/platform/GlStateManager;_bindTexture(I)V"))
    private void bindExtraSampler(int texture) {
        int unit = GlStateManager._getActiveTexture() - GL13.GL_TEXTURE0;
        if (unit < ggtusr$uncachedFrom) {
            try {
                GlStateManager._bindTexture(texture);
                return;
            } catch (ArrayIndexOutOfBoundsException e) {
                if (unit < 12) throw e;
                ggtusr$uncachedFrom = unit;
            }
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
    }
}
