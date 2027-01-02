package ggtusr.mixin;

import ggtusr.fsr3.OculusOptions;
import java.util.Map;
import net.irisshaders.iris.shaderpack.ShaderPack;
import net.irisshaders.iris.shaderpack.option.ShaderPackOptions;
import net.irisshaders.iris.shaderpack.option.values.OptionValues;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.ShaderPack", remap = false)
abstract class FsrProgramMixin {
    @ModifyArg(method = "<init>", index = 1, require = 0, at = @At(value = "INVOKE",
            target = "Lnet/irisshaders/iris/shaderpack/option/ShaderPackOptions;<init>("
                    + "Lnet/irisshaders/iris/shaderpack/include/IncludeGraph;Ljava/util/Map;)V"))
    private Map<String,String> readLabels(Map<String,String> original) {
        OculusOptions.language(((ShaderPack)(Object)this).getLanguageMap());
        return original;
    }

    // program.<name>.enabled = <option> is evaluated separately from #if.
    @Redirect(method = "lambda$new$7", require = 0, at = @At(value = "INVOKE",
            target = "Lnet/irisshaders/iris/shaderpack/option/ShaderPackOptions;"
                    + "getOptionValues()Lnet/irisshaders/iris/shaderpack/option/values/OptionValues;"))
    private OptionValues compilePrograms(ShaderPackOptions options) {
        return OculusOptions.forCompile(options.getOptionValues());
    }
}
