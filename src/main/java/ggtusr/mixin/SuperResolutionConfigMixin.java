package ggtusr.mixin;

import io.homo.superresolution.common.config.SuperResolutionConfig;
import io.homo.superresolution.common.framegeneration.FrameGenerationMode;
import io.homo.superresolution.common.presentation.api.PresentationBackendType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SuperResolutionConfig.class, remap = false)
abstract class SuperResolutionConfigMixin {
    @Inject(method = "getPresentationBackend", at = @At("HEAD"), cancellable = true)
    private static void useGameSurface(CallbackInfoReturnable<PresentationBackendType> result) {
        result.setReturnValue(PresentationBackendType.OPENGL);
    }

    @Inject(method = "getFrameGenerationMode", at = @At("HEAD"), cancellable = true)
    private static void useGgtuFrameGeneration(CallbackInfoReturnable<FrameGenerationMode> result) {
        result.setReturnValue(FrameGenerationMode.OFF);
    }
}
