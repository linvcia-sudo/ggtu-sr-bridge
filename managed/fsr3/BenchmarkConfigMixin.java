package ggtusr.mixin;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import com.maxim.resolutionscaler.TemporalUpscalerConfig.FrameGenMode;
import ggtusr.Provider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TemporalUpscalerConfig.class, remap = false)
abstract class BenchmarkConfigMixin {
    @Inject(method = "getFrameGenMode", at = @At("HEAD"), cancellable = true, require = 0)
    private void realFramesOnly(CallbackInfoReturnable<FrameGenMode> cir) {
        if (Provider.benchmarking()) cir.setReturnValue(FrameGenMode.OFF);
    }

    @Inject(method = "isUpscalingEnabled", at = @At("HEAD"), cancellable = true)
    private void noNativeUpscaling(CallbackInfoReturnable<Boolean> cir) {
        if (Provider.benchmarking()) cir.setReturnValue(false);
    }
}
