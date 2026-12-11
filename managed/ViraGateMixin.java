package ggtusr.mixin;

import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

@Pseudo
@Mixin(targets = "dev.vira.render.RenderScale", remap = false)
abstract class ViraGateMixin {
    @Inject(method = "beginWorld()V", at = @At("HEAD"))
    private static void beginFrame(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        ggtusr.ViraSupport.resolvedEarly = false;
    }

    @Inject(method = "endWorld()V", at = @At("HEAD"), cancellable = true)
    private static void resolveOnce(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if (ggtusr.ViraSupport.resolvedEarly) ci.cancel();
    }

}

