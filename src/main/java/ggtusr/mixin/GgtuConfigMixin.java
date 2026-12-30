package ggtusr.mixin;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import io.homo.superresolution.common.config.SuperResolutionConfig;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = TemporalUpscalerConfig.class, remap = false)
abstract class GgtuConfigMixin {
    @Inject(method = "isUpscalingEnabled()Z", at = @At("RETURN"), cancellable = true)
    private void useExternalUpscaler(CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValueZ() && com.maxim.resolutionscaler.compat.VersionCompat.isModLoaded("super_resolution")
                && SuperResolutionConfig.isEnableUpscaleOriginal()
                && SuperResolutionConfig.isEnableUpscale()) {
            result.setReturnValue(false);
        }
    }
}
