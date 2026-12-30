package ggtusr.mixin;

import ggtusr.ui.LegacySodiumPage;
import java.util.List;
import me.jellysquid.mods.sodium.client.gui.options.OptionPage;
import me.jellysquid.mods.sodium.client.util.Dim2i;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

// Sodium 0.5 and 0.6. Newer Sodium uses ConfigEntryPoint.
@Pseudo
@Mixin(targets = "me.jellysquid.mods.sodium.client.gui.SodiumOptionsGUI", remap = false)
abstract class LegacySodiumMenuMixin {
    @Shadow @Final private List<OptionPage> pages;
    @Unique private OptionPage ggtusr$page;

    @Inject(method = "<init>", at = @At("RETURN"))
    private void addUpscalerPage(CallbackInfo ci) {
        ggtusr$page = LegacySodiumPage.build();
        pages.add(ggtusr$page);
    }

    // Legacy Sodium reserves the rightmost 128 pixels for its donation buttons
    // but lays out every tab on one line. Only move our own tab when necessary.
    @ModifyArgs(method = "rebuildGUIPages", require = 0, at = @At(value = "INVOKE",
            target = "Lme/jellysquid/mods/sodium/client/gui/widgets/FlatButtonWidget;<init>("
                    + "Lme/jellysquid/mods/sodium/client/util/Dim2i;Lnet/minecraft/network/chat/Component;Ljava/lang/Runnable;)V"))
    private void ggtusr$fitTab(Args args) {
        if (ggtusr$page == null || args.get(1) != ggtusr$page.getName()) return;
        Dim2i tab = args.get(0);
        int right = ((Screen)(Object)this).width - 6;
        if (tab.getLimitX() <= right - 128) return;
        // The options column ends at x=246. Leave a six-pixel gutter.
        int w = tab.width();
        if (right - w < 252) {
            args.set(1, Component.literal("GGTU"));
            w = 54;
        }
        args.set(0, new Dim2i(right - w, 28, w, tab.height()));
    }
}
