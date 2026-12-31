package ggtusr.mixin;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import ggtusr.Provider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TemporalUpscalerConfig.class, remap = false)
abstract class FsrConfigMixin {
    // Use GGTU's pack-aware projection jitter without overwriting the user's mode.
    @Inject(method = "isTemporalUpscale()Z", at = @At("HEAD"), cancellable = true)
    private void temporalForFsr(CallbackInfoReturnable<Boolean> result) {
        if (Provider.wantsFsr()) result.setReturnValue(true);
    }
}
