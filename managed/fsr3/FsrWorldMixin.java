package ggtusr.mixin;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import com.maxim.resolutionscaler.render.*;
import com.mojang.blaze3d.pipeline.RenderTarget;
import ggtusr.Provider;
import ggtusr.fsr3.FsrRenderer;
import ggtusr.ui.BenchmarkScreen;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = WorldRenderHook.class, remap = false)
abstract class FsrWorldMixin {
    @Shadow @Final private static Matrix4f projCurr, invViewProjCurr, viewProjPrev;
    @Shadow private static double camXCurr, camYCurr, camZCurr, camXPrev, camYPrev, camZPrev;
    @Shadow private static boolean hasPrevFrame, hasAccumFrame;
    @Shadow private static TexView entityMotionFor(int w, int h) { throw new AssertionError(); }
    @Unique private static RenderTarget ggtusr$world;

    // Before GGTU restores the main target. Its worldTarget field type varies by build.
    @Inject(method = "afterLevelRender()V", at = @At("HEAD"))
    private static void rememberWorld(CallbackInfo ci) {
        if (Provider.benchmarking()) BenchmarkScreen.worldRendered(Minecraft.m_91087_().m_91385_());
        ggtusr$world = Provider.wantsFsr() ? Minecraft.m_91087_().m_91385_() : null;
    }

    @Inject(method = "accumulateAndSharpen", at = @At("HEAD"), cancellable = true)
    private static void upscaleWorld(TemporalUpscalerConfig config, int dw, int dh, TexView depth,
                                     float jitterX, float jitterY, CallbackInfo ci) {
        if (!Provider.wantsFsr()) return;
        RenderTarget world = ggtusr$world;
        ggtusr$world = null;
        RenderTarget main = Minecraft.m_91087_().m_91385_();
        try {
            if (world == null || world == main || depth == null || DepthConvention.reversed() || DepthConvention.zeroToOne())
                throw new IllegalStateException("Expected separate world color and standard GL depth");
            int w = world.f_83915_, h = world.f_83916_;
            if (Math.max(w,h) < 64 || w < 2 || h < 2) {
                FsrRenderer.close();
                return;
            }
            TexView entities = config.isTaauEntityMotion() ? entityMotionFor(w, h) : null;
            FsrRenderer.draw(world, main, depth, entities, dw, dh, config, projCurr, invViewProjCurr, viewProjPrev,
                    (float)(camXCurr-camXPrev), (float)(camYCurr-camYPrev), (float)(camZCurr-camZPrev),
                    jitterX, jitterY, hasPrevFrame);
            // Never feed a stale GGTU history into the first frame after switching back.
            hasAccumFrame = false;
            ci.cancel();
        } catch (Exception | LinkageError e) {
            FsrRenderer.fallback(e);
        }
    }
}
