package ggtusr.mixin;

import ggtusr.fsr3.FsrRenderer;
import ggtusr.fsr3.FsrPack;
import ggtusr.Provider;
import ggtusr.ui.BenchmarkScreen;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = Minecraft.class, remap = false)
abstract class FsrLifetimeMixin {
    @Inject(method = "m_91383_(Z)V", at = @At("HEAD"))
    private void checkFsrLifetime(CallbackInfo ci) {
        BenchmarkScreen.beginFrame((Minecraft)(Object)this);
        Provider.prepareFsr();
        if (((Minecraft)(Object)this).f_91073_ != null) FsrPack.sync();
        FsrRenderer.beginFrame(((Minecraft)(Object)this).f_91073_);
    }

    @Inject(method = "m_91383_(Z)V", at = @At("RETURN"))
    private void sampleBenchFrame(CallbackInfo ci) {
        BenchmarkScreen.endFrame((Minecraft)(Object)this);
    }

    @Inject(method = "m_91275_()I", at = @At("HEAD"), cancellable = true, require = 0)
    private void unlimitedRealFrames(CallbackInfoReturnable<Integer> cir) {
        if (Provider.benchmarking()) cir.setReturnValue(260);
    }

    @Inject(method = "close()V", at = @At("HEAD"))
    private void stopFsr(CallbackInfo ci) {
        BenchmarkScreen.cancel();
        FsrRenderer.close();
    }
}
