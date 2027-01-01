package ggtusr.framegen;

import com.maxim.resolutionscaler.render.GpuCompat;
import com.maxim.resolutionscaler.render.Tex;
import com.mojang.blaze3d.platform.GlStateManager;
import org.lwjgl.opengl.GL11;

final class LegacyCopy {
    // GGTU restores the FBOs but unbinds the active 2D texture.
    static int save() { return GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D); }
    static void restore(int binding) { GlStateManager._bindTexture(binding); }

    static boolean copy(Tex src, Tex dst, int w, int h) {
        GpuCompat.copyDepthTexture(GpuCompat.encoder(), src, dst, w, h);
        return true;
    }
}
