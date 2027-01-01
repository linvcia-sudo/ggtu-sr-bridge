package ggtusr.mixin;

import ggtusr.fsr3.FsrRenderer;
import ggtusr.fsr3.FsrPack;
import ggtusr.Provider;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = Minecraft.class, remap = false)
abstract class FsrLifetimeMixin {
    @Inject(method = "m_91383_(Z)V", at = @At("HEAD"))
    private void checkFsrLifetime(CallbackInfo ci) {
        Provider.prepareFsr();
        if (((Minecraft)(Object)this).f_91073_ != null) FsrPack.sync();
        FsrRenderer.beginFrame(((Minecraft)(Object)this).f_91073_);
    }

    @Inject(method = "close()V", at = @At("HEAD"))
    private void stopFsr(CallbackInfo ci) {
        FsrRenderer.close();
    }
}
