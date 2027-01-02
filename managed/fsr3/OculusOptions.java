package ggtusr.fsr3;

import java.util.LinkedHashMap;
import java.util.Map;
import net.irisshaders.iris.shaderpack.LanguageMap;
import net.irisshaders.iris.shaderpack.option.values.OptionValues;

/** Called only from Oculus mixins. Keep UI, export and config serialization
 *  on the original option object. All compiler paths see the same copy. */
public final class OculusOptions {
    private static OptionValues original, effective;
    private static Map<String,String> labels = Map.of();
    private static int generation = -1;

    public static void language(LanguageMap map) {
        original = effective = null;
        labels = Map.of();
        if (map != null) {
            var english = map.getTranslations("en_us");
            var chinese = map.getTranslations("zh_cn");
            if (english != null) labels = english;
            else if (chinese != null) labels = chinese;
        }
        generation = FsrPack.generation;
    }

    public static OptionValues forCompile(OptionValues values) {
        if (generation != FsrPack.generation) language(null);
        if (values == original) return effective;
        original = effective = values;
        try {
            var set = values.getOptionSet();
            // Packs with coupled vertex downscaling need a full-resolution
            // path before we can turn off their TAA. Check it in FsrPack.
            if (set.getStringOptions().containsKey("ResolutionScale")
                    && set.getBooleanOptions().containsKey("taaEnabled")) return values;
            var options = new LinkedHashMap<String, ShaderOptions.Value>();
            set.getBooleanOptions().forEach((name, option) -> {
                if (ShaderOptions.relevant(name) && !set.getStringOptions().containsKey(name))
                    options.put(name, ShaderOptions.Value.bool(values.getBooleanValueOrDefault(name)));
            });
            set.getStringOptions().forEach((name, option) -> {
                if (ShaderOptions.relevant(name) && !set.getBooleanOptions().containsKey(name))
                    options.put(name, new ShaderOptions.Value(values.getStringValueOrDefault(name),
                            option.getOption().getAllowedValues()));
            });
            var overrides = FsrPack.options(ShaderOptions.identify(options, labels));
            if (!overrides.isEmpty()) {
                var copy = values.mutableCopy();
                copy.addAll(overrides);
                effective = copy;
            }
        } catch (RuntimeException | LinkageError ex) {
            System.getLogger("GGTU Render Manager").log(System.Logger.Level.WARNING,
                    "Cannot read shader AA options, keeping pack defaults", ex);
            FsrPack.ignoreOptions();
        }
        return effective;
    }

    private OculusOptions() {}
}
