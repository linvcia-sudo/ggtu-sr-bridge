package ggtusr.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import ggtusr.framegen.OpaqueDepth;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LevelRenderer.class, priority = 1100, remap = false)
abstract class TranslucentLayerMixin {
    @Inject(method = "m_109599_", at = @At("HEAD"))
    private void beginLevel(CallbackInfo ci) {
        OpaqueDepth.begin();
    }

    // Run before Embeddium can cancel the vanilla chunk draw.
    @Inject(method = "m_172993_", at = @At("HEAD"))
    private void beforeLayer(RenderType layer, PoseStack stack, double x, double y, double z,
                             Matrix4f projection, CallbackInfo ci) {
        if (layer == RenderType.m_110466_()) OpaqueDepth.capture();
    }
}
