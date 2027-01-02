package ggtusr;

import io.homo.superresolution.common.config.SuperResolutionConfig;
import io.homo.superresolution.common.workmode.SRWorkModeManager;

// Only link SR classes after the loader has confirmed that SR is installed.
final class SrSupport {
    private SrSupport() {}

    static boolean compatible() {
        return SRWorkModeManager.isCurrentMode(SRWorkModeManager.SHADER_COMPAT);
    }

    static boolean enabled() { return SuperResolutionConfig.isEnableUpscaleOriginal(); }
    static boolean active() { return SuperResolutionConfig.isEnableUpscale(); }

    static void preview(boolean enable) {
        SuperResolutionConfig.setEnableUpscale(enable);
    }

    static void sync(boolean enable) {
        if (enabled() == enable) return;
        if (SuperResolutionConfig.setEnableUpscale(enable)) SuperResolutionConfig.SPEC.save();
    }
}
