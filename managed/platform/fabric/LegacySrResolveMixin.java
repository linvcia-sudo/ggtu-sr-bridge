package ggtusr.mixin;

import ggtusr.LegacySrCapture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "io.homo.superresolution.common.minecraft.handler.RenderHandlerManager", remap = false)
abstract class LegacySrResolveMixin {
    @Inject(method = "onRenderBegin()V", at = @At("HEAD"))
    private static void startFrame(CallbackInfo ci) {
        LegacySrCapture.reset();
    }

    @Inject(method = "onRenderWorldEnd", at = @At("RETURN"))
    private static void captureResolvedFrame(CallbackInfo ci) {
        LegacySrCapture.finish();
    }
}
