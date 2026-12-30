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

    // The shader pack draws geometry in the lower-left internal viewport of the
    // full-size main depth attachment. GGTU samples depth with normalized screen UVs.
    public static RenderTarget forCapture(RenderTarget main) {
        if (!com.maxim.resolutionscaler.compat.VersionCompat.isModLoaded("super_resolution")) return main;
        if (main.getDepthTexture() != null && SuperResolutionConfig.isEnableUpscaleOriginal()
                && SRWorkModeManager.isCurrentMode(SRWorkModeManager.SHADER_COMPAT)) {
            int width = RenderHandlerManager.getRenderWidth();
            int height = RenderHandlerManager.getRenderHeight();
            if (width <= main.width && height <= main.height && (width < main.width || height < main.height)) {
                var format = main.getDepthTexture().getFormat();
                if (cropped == null || cropped.width != width || cropped.height != height
                        || cropped.getDepthTexture().getFormat() != format) {
                    release();
                    cropped = new TextureTarget("GGTU SR world depth", width, height, null, format);
                    FrameGenerator.invalidate();
                }
                GpuCompat.copyDepthTexture(GpuCompat.encoder(), GpuCompat.depthTexture(main),
                        GpuCompat.depthTexture(cropped), width, height);
                return cropped;
            }
        }
        if (cropped != null) {
            release();
            FrameGenerator.invalidate();
        }
        return main;
    }

    public static void release() {
        if (cropped != null) {
            cropped.destroyBuffers();
            cropped = null;
        }
    }
}
