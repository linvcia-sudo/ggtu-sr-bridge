package ggtusr;

import com.bawnorton.mixinsquared.api.MixinCanceller;
import java.util.List;

public final class PresentationCanceller implements MixinCanceller {
    private static final String SR_CAPTURE = "io.homo.superresolution.common.mixin.presentation.v26_3."
            + "VulkanPresentationMinecraftCaptureMixin";

    @Override
    public boolean shouldCancel(List<String> targets, String mixin) {
        // GGTU owns OpenGL presentation while SR handles upscaling.
        return SR_CAPTURE.equals(mixin);
    }
}
