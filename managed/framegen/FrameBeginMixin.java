package ggtusr.mixin;

import com.maxim.resolutionscaler.render.WorldRenderHook;
import ggtusr.framegen.OpaqueDepth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WorldRenderHook.class, remap = false)
abstract class FrameBeginMixin {
    @Inject(method = "beforeLevelRender", at = @At("HEAD"))
    private static void resetOpaqueDepth(CallbackInfo ci) {
        OpaqueDepth.begin();
    }
}
