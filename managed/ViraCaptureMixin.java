package ggtusr.mixin;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import com.maxim.resolutionscaler.render.WorldRenderHook;
import ggtusr.BridgePlatform;
import ggtusr.IrisWorldDepth;
import ggtusr.ViraSupport;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WorldRenderHook.class, remap = false)
abstract class ViraCaptureMixin {
    @Inject(method = "afterLevelRender()V", at = @At("HEAD"))
    private static void resolveBeforeWorldCapture(CallbackInfo ci) {
        IrisWorldDepth.viraDepth = BridgePlatform.hasVira() && TemporalUpscalerConfig.get().isFrameGenerationEnabled()
                ? ViraSupport.finishWorld() : null;
    }

    @Inject(method = "afterLevelRender()V", at = @At("RETURN"))
    private static void finishCapture(CallbackInfo ci) {
        IrisWorldDepth.viraDepth = null;
    }
}
