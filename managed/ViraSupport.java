package ggtusr;

import dev.vira.ViraConfig;
import dev.vira.render.RenderScale;
import com.mojang.blaze3d.pipeline.RenderTarget;

public final class ViraSupport {
    public static boolean resolvedEarly;
    public static Runnable refreshSettings;
    private ViraSupport() {}

    public static void syncEnabled(boolean enable) {
        if (enable == ViraConfig.enabled()) return;
        ViraConfig.setEnabled(enable);
        ViraConfig.save();
        if (refreshSettings != null) refreshSettings.run();
    }

    public static RenderTarget finishWorld() {
        if (!RenderScale.isWorldRenderActive()) return null;
        RenderTarget depth = RenderScale.worldTarget();
        RenderScale.endWorld();
        resolvedEarly = true;
        return depth;
    }
}

