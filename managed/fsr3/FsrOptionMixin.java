package ggtusr.mixin;

import ggtusr.fsr3.OculusOptions;
import net.irisshaders.iris.shaderpack.option.values.OptionValues;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.option.OptionAnnotatedSource", remap = false)
abstract class FsrOptionMixin {
    @ModifyVariable(method = "asTransform", at = @At("HEAD"), argsOnly = true, require = 0)
    private OptionValues compileOptions(OptionValues values) {
        return OculusOptions.forCompile(values);
    }
}
