package ggtusr.mixin;

import ggtusr.Provider;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.Minecraft", remap = false)
abstract class NativeSwitchesMixin {
    @Shadow public ClientLevel level;

    @Inject(method = "runTick(Z)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V"))
    private void applyUpscalerSettings(CallbackInfo ci) {
        Provider choice = Provider.current();
        if (level != null || (choice != Provider.AUTO && choice != Provider.SR)) {
            Provider.syncNativeSwitches();
        }
    }
}
