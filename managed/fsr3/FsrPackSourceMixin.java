package ggtusr.mixin;

import ggtusr.fsr3.FsrPack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Pseudo
@Mixin(targets = "net.irisshaders.iris.shaderpack.preprocessor.JcppProcessor", remap = false)
abstract class FsrPackSourceMixin {
    @ModifyVariable(method = "glslPreprocessSource(Ljava/lang/String;Ljava/lang/Iterable;)Ljava/lang/String;",
            at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private static String temporalResolve(String source) {
        return FsrPack.preprocess(source);
    }
}
