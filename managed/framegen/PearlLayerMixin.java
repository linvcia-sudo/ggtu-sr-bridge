package ggtusr.mixin;

import ggtusr.framegen.OpaqueDepth;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = LevelRenderer.class, remap = false)
abstract class PearlLayerMixin {
    @Inject(method = {"executeClassicTransparency", "executeOit"}, at = @At("HEAD"))
    private void beforeTransparency(CallbackInfo ci) {
        OpaqueDepth.capture();
    }
}
