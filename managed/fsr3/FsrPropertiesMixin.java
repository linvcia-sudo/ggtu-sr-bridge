package ggtusr.mixin;

import ggtusr.fsr3.OculusOptions;
import net.irisshaders.iris.shaderpack.option.ShaderPackOptions;
import net.irisshaders.iris.shaderpack.option.values.OptionValues;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.preprocessor.PropertiesPreprocessor", remap = false)
abstract class FsrPropertiesMixin {
    @Inject(method = "preprocessSource(Ljava/lang/String;Lnet/irisshaders/iris/shaderpack/option/ShaderPackOptions;Ljava/lang/Iterable;)Ljava/lang/String;",
            at = @At("RETURN"), require = 0, cancellable = true)
    private static void skipEmptyResolve(String source, ShaderPackOptions options, Iterable<?> defines,
                                         CallbackInfoReturnable<String> cir) {
        String properties = cir.getReturnValue();
        String result = OculusOptions.optimize(properties, options);
        if (result != properties) cir.setReturnValue(result);
    }

    @Redirect(method = {"lambda$getBooleanValues$3", "lambda$getStringValues$4"}, require = 0,
            at = @At(value = "INVOKE", target = "Lnet/irisshaders/iris/shaderpack/option/ShaderPackOptions;"
                    + "getOptionValues()Lnet/irisshaders/iris/shaderpack/option/values/OptionValues;"))
    private static OptionValues compileProperties(ShaderPackOptions options) {
        return OculusOptions.forCompile(options.getOptionValues());
    }
}
