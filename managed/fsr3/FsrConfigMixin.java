package ggtusr.mixin;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import com.maxim.resolutionscaler.render.WorldRenderHook;
import com.maxim.resolutionscaler.render.TemporalJitter;
import ggtusr.Provider;
import ggtusr.fsr3.FsrPack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Only the world pass needs the low-resolution target. Leave the real config,
// settings UI and GGTU shader-profile writer in their native disabled state.
@Mixin(value = WorldRenderHook.class, remap = false)
abstract class FsrConfigMixin {
    private static final String CONFIG = "Lcom/maxim/resolutionscaler/TemporalUpscalerConfig;";

    // A diagonal-only vertex transform drops projection.m20/m21. Apply the
    // same pixel offsets through GGTU's view path so FSR sees real samples.
    @Inject(method = "viewJitterOnly", at = @At("HEAD"), cancellable = true, require = 0)
    private static void viewJitter(TemporalUpscalerConfig config, CallbackInfoReturnable<Boolean> cir) {
        if (FsrPack.useViewJitter()) cir.setReturnValue(true);
    }

    @Redirect(method = "shearView", require = 0, at = @At(value = "INVOKE",
            target = CONFIG + "isTaauViewJitter()Z"))
    private static boolean ggtusr$viewJitter(TemporalUpscalerConfig config) {
        return FsrPack.useViewJitter() || config.isTaauViewJitter();
    }

    @Redirect(method = "applyGpuJitter", require = 0, at = @At(value = "INVOKE",
            target = CONFIG + "isTaauViewJitterRotate()Z"))
    private static boolean ggtusr$rotate(TemporalUpscalerConfig config) {
        return !FsrPack.useViewJitter() && config.isTaauViewJitterRotate();
    }

    @Redirect(method = {"beforeLevelRenderUnguarded", "applyGpuJitter", "entityMotionFor"},
            at = @At(value = "INVOKE", target = CONFIG + "isUpscalingEnabled()Z"))
    private static boolean ggtusr$needsWorld(TemporalUpscalerConfig config) {
        return Provider.wantsFsr() || config.isUpscalingEnabled();
    }

    @Redirect(method = {"beforeLevelRenderUnguarded", "applyGpuJitter", "promoteHandTarget"},
            at = @At(value = "INVOKE", target = CONFIG + "isTemporalUpscale()Z"))
    private static boolean ggtusr$temporal(TemporalUpscalerConfig config) {
        return Provider.wantsFsr() || config.isTemporalUpscale();
    }

    @Redirect(method = {"beforeLevelRenderUnguarded", "applyGpuJitter"},
            at = @At(value = "INVOKE", target = CONFIG + "getRenderScale()F"))
    private static float ggtusr$scale(TemporalUpscalerConfig config) {
        return Provider.wantsFsr() ? Provider.fsr().quality().scale : config.getRenderScale();
    }

    @Redirect(method = "applyGpuJitter", at = @At(value = "INVOKE", target = CONFIG + "getJitterPoints()I"))
    private static int ggtusr$phases(TemporalUpscalerConfig config) {
        return Provider.wantsFsr() ? Provider.fsr().quality().phases() : config.getJitterPoints();
    }

    @Redirect(method = "applyGpuJitter", at = @At(value = "INVOKE",
            target = "Lcom/maxim/resolutionscaler/render/TemporalJitter;next(IIF[F)V"))
    private static void ggtusr$sample(int count, int order, float scale, float[] offset) {
        TemporalJitter.next(count, order, scale, offset);
        if (Provider.wantsFsr() && Provider.fsr().stabilize()) {
            // Keep horizontal coverage for upright edges. A vertical step on
            // a grazing floor can cross many blocks in a single input pixel.
            offset[1] *= 0.35f;
        }
    }

    // Avoid stacking GGTU's negative TAA bias on top of the scale bias.
    @Redirect(method = "beforeLevelRenderUnguarded",
            at = @At(value = "INVOKE", target = CONFIG + "getTaauMipBias()F"))
    private static float ggtusr$bias(TemporalUpscalerConfig config) {
        return Provider.wantsFsr() ? 0 : config.getTaauMipBias();
    }

    @ModifyArg(method = "beforeLevelRenderUnguarded", index = 1, at = @At(value = "INVOKE",
            target = "Lcom/maxim/resolutionscaler/render/MipBias;apply(ZFFI)V"))
    private static float ggtusr$mipScale(float scale) {
        return Provider.wantsFsr() && Provider.fsr().stabilize() ? 1 : scale;
    }
}
