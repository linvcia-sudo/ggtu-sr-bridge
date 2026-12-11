package ggtusr.mixin;

import ggtusr.ViraSupport;
import java.lang.ref.WeakReference;
import me.jellysquid.mods.sodium.client.gui.options.OptionPage;
import net.minecraft.class_2561;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "dev.vira.client.ViraSodiumPage", remap = false)
abstract class LegacyViraPageMixin {
    @Inject(method = "create", at = @At("RETURN"))
    private static void bindMasterSwitch(CallbackInfoReturnable<OptionPage> result) {
        var name = class_2561.method_43471("vira.options.enabled");
        for (var option : result.getReturnValue().getOptions()) {
            if (name.equals(option.getName())) {
                var master = new WeakReference<>(option);
                ViraSupport.refreshSettings = () -> {
                    var displayed = master.get();
                    if (displayed != null) displayed.reset();
                };
                return;
            }
        }
    }
}
