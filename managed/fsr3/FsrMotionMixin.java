package ggtusr.mixin;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import com.maxim.resolutionscaler.render.GeometryMotion;
import ggtusr.Provider;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

// Keep entity-vector capture alive independently of both native switches.
@Mixin(value = GeometryMotion.class, remap = false)
abstract class FsrMotionMixin {
    @Redirect(method = "beginFrame", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/maxim/resolutionscaler/TemporalUpscalerConfig;isUpscalingEnabled()Z"))
    private static boolean ggtusr$motion(TemporalUpscalerConfig config) {
        return Provider.wantsFsr() || config.isUpscalingEnabled();
    }

    @Redirect(method = "beginFrame", require = 0, at = @At(value = "INVOKE",
            target = "Lcom/maxim/resolutionscaler/TemporalUpscalerConfig;isTemporalUpscale()Z"))
    private static boolean ggtusr$temporal(TemporalUpscalerConfig config) {
        return Provider.wantsFsr() || config.isTemporalUpscale();
    }
}
