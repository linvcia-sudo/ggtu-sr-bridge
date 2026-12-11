package ggtusr.mixin;

import ggtusr.IrisWorldDepth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.Minecraft", remap = false)
abstract class MinecraftCloseMixin {
    @Inject(method = "close()V", at = @At("HEAD"))
    private void releaseWorldDepth(CallbackInfo ci) {
        IrisWorldDepth.release();
    }
}
