package ggtusr.mixin;

import ggtusr.fsr3.FsrPack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.Iris", remap = false)
abstract class FsrPackLoadMixin {
    @Inject(method = "loadShaderpack()V", at = @At("HEAD"), require = 0)
    private static void resetPack(CallbackInfo ci) {
        FsrPack.beginLoad();
    }
}
