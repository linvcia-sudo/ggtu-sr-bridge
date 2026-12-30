package ggtusr.mixin;

import ggtusr.Provider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "io.homo.superresolution.common.config.SuperResolutionConfig", remap = false)
abstract class SrNoticeMixin {
    @Inject(method = "setEnableUpscale(Z)Z", at = @At("HEAD"), cancellable = true)
    private static void warnOnDisable(boolean enable, CallbackInfoReturnable<Boolean> ci) {
        if (!enable && Provider.interceptDisable(Provider.SR)) ci.setReturnValue(false);
    }
}
