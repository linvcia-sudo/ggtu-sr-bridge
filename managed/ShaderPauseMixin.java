package ggtusr.mixin;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import com.maxim.resolutionscaler.compat.IrisCompat;
import ggtusr.Provider;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.maxim.resolutionscaler.ClientBoot", remap = false)
abstract class ShaderPauseMixin {
    // GGTU checks for missing shaders at the end of the tick, before rendering.
    // Apply the pause first and leave all of its warning logic intact. The render
    // hook still handles versions without this check and changes between ticks.
    @Inject(method = "checkShaderWarning", at = @At("HEAD"), require = 0)
    private static void pauseBeforeShaderCheck(Minecraft client, CallbackInfo ci) {
        if (client.level != null && TemporalUpscalerConfig.get().isUpscalingEnabled()
                && !IrisCompat.isShaderPackInUse()) {
            Provider.syncNativeSwitches(true);
        }
    }
}
