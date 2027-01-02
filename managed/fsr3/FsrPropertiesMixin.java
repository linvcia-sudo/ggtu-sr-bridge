package ggtusr.mixin;

import ggtusr.fsr3.OculusOptions;
import net.irisshaders.iris.shaderpack.option.ShaderPackOptions;
import net.irisshaders.iris.shaderpack.option.values.OptionValues;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.preprocessor.PropertiesPreprocessor", remap = false)
abstract class FsrPropertiesMixin {
    @Redirect(method = {"lambda$getBooleanValues$3", "lambda$getStringValues$4"}, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/irisshaders/iris/shaderpack/option/ShaderPackOptions;"
                    + "getOptionValues()Lnet/irisshaders/iris/shaderpack/option/values/OptionValues;"))
    private static OptionValues compileProperties(ShaderPackOptions options) {
        return OculusOptions.forCompile(options.getOptionValues());
    }
}
