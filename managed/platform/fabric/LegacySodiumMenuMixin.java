package ggtusr.mixin;

import ggtusr.ui.LegacySodiumPage;
import java.util.List;
import me.jellysquid.mods.sodium.client.gui.options.OptionPage;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.gui.SodiumOptionsGUI", remap = false)
abstract class LegacySodiumMenuMixin {
    @Shadow @Final private List<OptionPage> pages;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void addUpscalerPage(CallbackInfo ci) {
        pages.add(LegacySodiumPage.build());
    }
}
