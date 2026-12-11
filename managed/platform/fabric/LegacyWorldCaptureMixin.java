package ggtusr.mixin;

import com.maxim.resolutionscaler.render.WorldRenderHook;
import ggtusr.BridgePlatform;
import ggtusr.LegacySrCapture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WorldRenderHook.class, remap = false)
abstract class LegacyWorldCaptureMixin {
    @Inject(method = "afterLevelRender()V", at = @At("HEAD"), cancellable = true)
    private static void waitForLegacyUpscale(CallbackInfo ci) {
        if (BridgePlatform.HAS_SR && LegacySrCapture.awaitResolvedColor()) ci.cancel();
    }

    @Inject(method = "captureHandMask()V", at = @At("HEAD"), cancellable = true)
    private static void waitForWorldCapture(CallbackInfo ci) {
        if (BridgePlatform.HAS_SR && LegacySrCapture.awaitHandMask()) ci.cancel();
    }
}
