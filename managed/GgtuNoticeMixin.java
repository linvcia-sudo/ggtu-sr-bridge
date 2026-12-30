package ggtusr.mixin;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import ggtusr.Provider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = TemporalUpscalerConfig.class, remap = false)
abstract class GgtuNoticeMixin {
    @Inject(method = "setUpscalingEnabled(Z)V", at = @At("HEAD"), cancellable = true)
    private void warnOnDisable(boolean enable, CallbackInfo ci) {
        if (!enable && Provider.interceptDisable(Provider.GGTU)) ci.cancel();
    }
}
