package ggtusr.fsr3;

import java.util.LinkedHashMap;
import java.util.Map;
import net.irisshaders.iris.shaderpack.LanguageMap;
import net.irisshaders.iris.shaderpack.include.AbsolutePackPath;
import net.irisshaders.iris.shaderpack.option.ShaderPackOptions;
import net.irisshaders.iris.shaderpack.option.values.OptionValues;

/** Called only from Iris/Oculus mixins. Keep UI, export and config serialization
 *  on the original option object. All compiler paths see the same copy. */
public final class OculusOptions {
    private static OptionValues original, effective;
    private static Map<String,String> labels = Map.of();
    private static int generation = -1;
    private static boolean optimize;

    public static void language(LanguageMap map) {
        original = effective = null;
        optimize = false;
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
            var names = set.getStringOptions();
            optimize = FsrPack.complementary(names.keySet().containsAll(Complementary.OPTIONS));
            if (optimize && names.get("IMAGE_SHARPENING").getOption().getAllowedValues().contains("0")) {
                // Avoid boosting sub-pixel noise before reconstruction. The
                // output-resolution sharpness control remains in effect.
                overrides.put("IMAGE_SHARPENING", "0");
            }
            if (!overrides.isEmpty()) {
                var copy = values.mutableCopy();
                copy.addAll(overrides);
                effective = copy;
            }
        } catch (RuntimeException | LinkageError ex) {
            optimize = false;
            System.getLogger("GGTU Render Manager").log(System.Logger.Level.WARNING,
                    "Cannot read shader AA options, keeping pack defaults", ex);
            FsrPack.ignoreOptions();
        }
        return effective;
    }

    public static String optimize(String properties, ShaderPackOptions options) {
        if (!optimize || generation != FsrPack.generation || options == null || properties == null
                || original != options.getOptionValues()) return properties;
        try {
            if (!"0".equals(effective.getStringValueOrDefault("TAA_DEFINE"))
                    || !"-1".equals(effective.getStringValueOrDefault("FXAA_DEFINE"))
                    || effective.getOptionSet().getBooleanOptions().containsKey("TAA")
                    && effective.getBooleanValueOrDefault("TAA")) return properties;
            var nodes = options.getIncludes().getNodes();
            var optimized = Complementary.properties(properties, path -> {
                var node = nodes.get(AbsolutePackPath.fromAbsolutePath(path));
                return node == null ? "" : String.join("\n", node.getLines());
            });
            if (optimized != properties) System.getLogger("GGTU Render Manager").log(System.Logger.Level.INFO,
                    "FSR 3.1 Complementary: skipping redundant TAA copy, sharpening at output resolution");
            return optimized;
        } catch (RuntimeException | LinkageError ex) {
            return properties;
        }
    }

    private OculusOptions() {}
}
