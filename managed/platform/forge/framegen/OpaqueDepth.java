package ggtusr.framegen;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import com.maxim.resolutionscaler.compat.IrisCompat;
import com.maxim.resolutionscaler.render.*;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.opengl.GL11;

/** Render-thread snapshot for GGTU's camera reprojection only. */
public final class OpaqueDepth {
    private static Tex snapshot;
    private static int width, height;
    private static boolean ready;

    private OpaqueDepth() {}

    public static void begin() {
        ready = false;
        if (snapshot != null && !enabled()) release();
    }

    private static boolean enabled() {
        return TemporalUpscalerConfig.get().isFrameGenerationEnabled()
                && !FrameGenerator.isSimple() && FramePacer.isGenerationActive();
    }

    public static void capture() {
        // Shader packs may draw the translucent layer for a shadow map first.
        if (ready || !enabled() || IrisCompat.areShadowsBeingRendered()) return;
        var target = Minecraft.m_91087_().m_91385_();
        int w = target.f_83915_, h = target.f_83916_;
        Tex source = GpuCompat.depthTexture(target);
        if (source == null || w <= 0 || h <= 0) return;

        // GpuCompat's depth blit restores the FBOs but unbinds GL_TEXTURE_2D.
        int binding = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            if (snapshot == null || width != w || height != h) {
                release();
                snapshot = GpuCompat.createCopyTexture(() -> "ggtusr_opaque", TexFmt.DEPTH32, w, h);
                width = w;
                height = h;
            }
            GpuCompat.copyDepthTexture(GpuCompat.encoder(), source, snapshot, w, h);
            ready = true;
        } finally {
            GlStateManager._bindTexture(binding);
        }
    }

    public static Tex take(Tex original, int w, int h) {
        if (!ready) return original;
        ready = false;
        // SR shader compatibility uses the lower-left subrectangle. GGTU's
        // copyDepthTexture blits exactly w by h without normalizing its UVs.
        return w <= width && h <= height ? snapshot : original;
    }

    public static void release() {
        ready = false;
        if (snapshot != null) snapshot.close();
        snapshot = null;
    }
}
