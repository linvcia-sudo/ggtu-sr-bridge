package ggtusr.framegen;

import com.maxim.resolutionscaler.render.GpuCompat;
import com.maxim.resolutionscaler.render.Tex;

final class ModernCopy {
    static int save() { return 0; }
    static void restore(int binding) {}

    static boolean copy(Tex src, Tex dst, int w, int h) {
        GpuCompat.copyDepthTexture(GpuCompat.encoder(), src, dst, w, h);
        return true;
    }
}
