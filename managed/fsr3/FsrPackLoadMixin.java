package ggtusr.mixin;

import ggtusr.fsr3.FsrPack;
import net.irisshaders.iris.Iris;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.Iris", remap = false)
abstract class FsrPackLoadMixin {
    @org.spongepowered.asm.mixin.Unique private static boolean ggtusr$preserveOptions;

    @Inject(method = "loadShaderpack()V", at = @At("HEAD"), require = 0)
    private static void resetPack(CallbackInfo ci) {
        ggtusr$preserveOptions = (FsrPack.reloading() || ggtusr.Provider.benchmarking())
                && Iris.getShaderPackOptionQueue().isEmpty() && !Iris.shouldResetShaderPackOptionsOnNextReload();
        FsrPack.beginLoad();
    }

    // Oculus normally rewrites the .txt even if no option changed. Skip
    // that write only on our own reload, never for a queued user edit.
    @Inject(method = "tryUpdateConfigPropertiesFile", at = @At("HEAD"), require = 0, cancellable = true)
    private static void keepOptions(CallbackInfo ci) {
        if (ggtusr$preserveOptions) ci.cancel();
    }

    @Inject(method = "loadExternalShaderpack", at = @At("RETURN"), require = 0)
    private static void loadResult(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValue()) FsrPack.failedLoad();
    }

    @Inject(method = "createPipeline", at = @At("RETURN"), require = 0)
    private static void compileResult(CallbackInfoReturnable<?> cir) {
        if (Iris.isFallback()) FsrPack.failedLoad();
    }
}
