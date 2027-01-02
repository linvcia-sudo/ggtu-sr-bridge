package ggtusr.mixin;

import ggtusr.Provider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.maxim.resolutionscaler.compat.ShaderProfileSync", remap = false)
abstract class BenchmarkProfileMixin {
    // A temporary OFF getter must not cause native shader backups to be restored.
    @Inject(method = {"ensureAntiAliasingDisabled", "syncToGpu"}, at = @At("HEAD"), cancellable = true, require = 0)
    private static void holdProfile(CallbackInfo ci) {
        if (Provider.benchmarking()) ci.cancel();
    }
}
