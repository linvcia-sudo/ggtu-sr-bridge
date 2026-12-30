package ggtusr;

import com.maxim.resolutionscaler.render.FrameGenerator;
import com.maxim.resolutionscaler.render.GpuCompat;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import io.homo.superresolution.common.config.SuperResolutionConfig;
import io.homo.superresolution.common.minecraft.handler.RenderHandlerManager;
import io.homo.superresolution.common.workmode.SRWorkModeManager;

public final class IrisWorldDepth {
    private static TextureTarget cropped;
    private IrisWorldDepth() {}

    public static RenderTarget forCapture(RenderTarget main) {
        if (!com.maxim.resolutionscaler.compat.VersionCompat.isModLoaded("super_resolution")) return main;
        if (SuperResolutionConfig.isEnableUpscaleOriginal()
                && SRWorkModeManager.isCurrentMode(SRWorkModeManager.SHADER_COMPAT)) {
            int width = RenderHandlerManager.getRenderWidth();
            int height = RenderHandlerManager.getRenderHeight();
            if (width <= main.width && height <= main.height && (width < main.width || height < main.height)) {
                var source = GpuCompat.depthTexture(main);
                if (source != null) {
                    if (cropped == null || cropped.width != width || cropped.height != height) {
                        release();
                        cropped = createDepth("GGTU SR world depth", width, height, true);
                        FrameGenerator.invalidate();
                    }
                    // Copy the lower-left world viewport before GGTU samples normalized UVs.
                    GpuCompat.copyDepthTexture(GpuCompat.encoder(), source, GpuCompat.depthTexture(cropped), width, height);
                    return cropped;
                }
            }
        }
        if (cropped != null) {
            release();
            FrameGenerator.invalidate();
        }
        return main;
    }

    // GGTU changed the declared return type from TextureTarget to RenderTarget.
    // Resolve by parameters only, on resize, so either binary descriptor works.
    static TextureTarget createDepth(String label, int w, int h, boolean depth) {
        try {
            return (TextureTarget) GpuCompat.class.getMethod("createTarget",
                    String.class, int.class, int.class, boolean.class).invoke(null, label, w, h, depth);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException("Cannot allocate world depth", ex);
        }
    }

    public static void release() {
        if (cropped != null) {
            cropped.destroyBuffers();
            cropped = null;
        }
    }
}
