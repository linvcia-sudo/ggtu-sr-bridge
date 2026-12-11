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
        if (SuperResolutionConfig.isEnableUpscaleOriginal()
                && SRWorkModeManager.isCurrentMode(SRWorkModeManager.SHADER_COMPAT)) {
            int width = RenderHandlerManager.getRenderWidth();
            int height = RenderHandlerManager.getRenderHeight();
            if (width <= main.width && height <= main.height && (width < main.width || height < main.height)) {
                var source = GpuCompat.depthTexture(main);
                if (source != null) {
                    if (cropped == null || cropped.width != width || cropped.height != height) {
                        release();
                        cropped = GpuCompat.createTarget("GGTU SR world depth", width, height, true);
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

    public static void release() {
        if (cropped != null) {
            cropped.destroyBuffers();
            cropped = null;
        }
    }
}
