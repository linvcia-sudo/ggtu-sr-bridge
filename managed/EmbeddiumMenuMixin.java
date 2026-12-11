package ggtusr.mixin;

import ggtusr.ui.EmbeddiumPage;
import org.embeddedt.embeddium.api.OptionGUIConstructionEvent;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "org.embeddedt.embeddium.api.OptionGUIConstructionEvent", remap = false)
abstract class EmbeddiumMenuMixin {
    @Inject(method = "<init>", at = @At("RETURN"))
    private void addResolutionPage(CallbackInfo ci) {
        ((OptionGUIConstructionEvent)(Object)this).addPage(EmbeddiumPage.build());
    }
}
