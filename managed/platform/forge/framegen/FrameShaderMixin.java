package ggtusr.mixin;

import ggtusr.framegen.HudShaders;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "com.maxim.resolutionscaler.render.PipelineCompat$GlProgram", remap = false)
abstract class FrameShaderMixin {
    @Inject(method = "read(Ljava/lang/String;)Ljava/lang/String;", at = @At("RETURN"),
            cancellable = true, require = 0)
    private static void overlay(String file, CallbackInfoReturnable<String> result) {
        String original = result.getReturnValue();
        String patched = HudShaders.patch(file, original);
        if (patched != original) result.setReturnValue(patched);
    }
}
