package ggtusr;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import com.maxim.resolutionscaler.render.FrameGenerator;
import com.maxim.resolutionscaler.render.GpuCompat;
import com.maxim.resolutionscaler.render.WorldRenderHook;
import io.homo.superresolution.common.config.SuperResolutionConfig;
import io.homo.superresolution.common.minecraft.handler.RenderHandlerManager;
import net.minecraft.class_276;
import net.minecraft.class_310;
import net.minecraft.class_6367;

public final class LegacySrCapture {
    private static class_276 pendingDepth;
    private static class_276 pendingHand;
    private static class_276 destination;
    private static class_6367 sceneSnapshot;
    private static boolean usedSnapshot;
    public static class_276 worldDepth;

    public static boolean awaitResolvedColor() {
        if (!TemporalUpscalerConfig.get().isFrameGenerationEnabled() || !SuperResolutionConfig.isEnableUpscale()) return false;
        var main = class_310.method_1551().method_1522();
        var original = RenderHandlerManager.getOriginRenderTarget();
        if (original == null || original.asMcRenderTarget() == main) return false;
        var scaled = RenderHandlerManager.getRenderTarget();
        if (scaled == null || scaled.asMcRenderTarget() != main) return false;
        // The first-person pass can overwrite the scaled depth before SR resolves color.
        // Preserve the scene at GGTU's original capture point.
        var depth = GpuCompat.depthTexture(main);
        if (depth == null) return false;
        if (sceneSnapshot == null || sceneSnapshot.field_1482 != main.field_1482 || sceneSnapshot.field_1481 != main.field_1481) {
            release();
            sceneSnapshot = IrisWorldDepth.createDepth("GGTU legacy SR scene depth", main.field_1482, main.field_1481, true);
        }
        GpuCompat.copyDepthTexture(GpuCompat.encoder(), depth, GpuCompat.depthTexture(sceneSnapshot), main.field_1482, main.field_1481);
        usedSnapshot = true;
        pendingDepth = sceneSnapshot;
        destination = original.asMcRenderTarget();
        return true;
    }

    public static boolean awaitHandMask() {
        if (pendingDepth == null || FrameGenerator.isSimple()) return false;
        pendingHand = class_310.method_1551().method_1522();
        return true;
    }

    public static void finish() {
        if (pendingDepth == null || class_310.method_1551().method_1522() != destination) return;
        worldDepth = pendingDepth;
        var hand = pendingHand;
        pendingDepth = null;
        pendingHand = null;
        destination = null;
        try {
            WorldRenderHook.afterLevelRender();
            if (hand != null) {
                FrameGenerator.handDepthFrom(GpuCompat.depthTexture(hand));
                WorldRenderHook.captureHandMask();
            }
        } finally {
            worldDepth = null;
        }
    }

    public static void reset() {
        pendingDepth = null;
        pendingHand = null;
        destination = null;
        if (!usedSnapshot) release();
        usedSnapshot = false;
    }

    public static void release() {
        if (sceneSnapshot != null) {
            sceneSnapshot.method_1238();
            sceneSnapshot = null;
        }
    }
}
