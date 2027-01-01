package ggtusr.framegen;

import com.maxim.resolutionscaler.render.GpuCompat;
import com.maxim.resolutionscaler.render.Tex;
import org.lwjgl.opengl.GL;
import static org.lwjgl.opengl.GL43C.*;

final class PearlCopy {
    static int save() { return 0; }
    static void restore(int binding) {}

    static boolean copy(Tex src, Tex dst, int w, int h) {
        // RenderPearl keeps its render pass open between solid and translucent
        // draws. The command encoder forbids a transfer inside that pass.
        int from = GpuCompat.glTextureIdOf(src), to = GpuCompat.glTextureIdOf(dst);
        if (from <= 0 || to <= 0 || GL.getCapabilities().glCopyImageSubData == 0) return false;
        glCopyImageSubData(from, GL_TEXTURE_2D, 0, 0, 0, 0,
                          to, GL_TEXTURE_2D, 0, 0, 0, 0, w, h, 1);
        return true;
    }
}
