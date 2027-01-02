package ggtusr.fsr3;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Reimagined and Unbound share these post passes. A shader update may add
 *  unrelated work to composite6, so only skip known copy-only programs. */
final class Complementary {
    static final Set<String> OPTIONS = Set.of("TAA_DEFINE", "FXAA_DEFINE", "TAA_MOVEMENT_IMPROVEMENT_FILTER",
            "IMAGE_SHARPENING", "SSAO_QUALI_DEFINE", "LIGHTSHAFT_QUALI_DEFINE", "BLOCK_REFLECT_QUALITY");
    private static final Map<String,String> WORLDS = Map.of("world0", "OVERWORLD", "world-1", "NETHER", "world1", "END");

    // Explicit opt-in. Don't change shadow distance, draw lists, filtering,
    // or the pack's low-resolution tier. Require its known resolution tree.
    static String scaleShadows(String source) {
        if (!source.contains("#if SHADOW_QUALITY >= 5 || SHADOW_SMOOTHING < 3")
                || !source.contains("TAA_MOVEMENT_IMPROVEMENT_FILTER")
                || !source.contains("const int shadowMapResolution = 1024;")) return source;
        return source.replace("const int shadowMapResolution = 4096;", "const int shadowMapResolution = 2560;")
                .replace("const int shadowMapResolution = 2048;", "const int shadowMapResolution = 1280;");
    }

    static String properties(String properties, Function<String,String> source) {
        if (properties.contains("/composite6.") || properties.contains("flip.composite6.")
                || !properties.contains("program.world0/composite7.enabled=false")) return properties;
        String pass = source.apply("/program/composite6.glsl").replaceAll("\\s+", "");
        if (pass.isEmpty()) return properties;
        try {
            String id = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(pass.getBytes(StandardCharsets.UTF_8)));
            if (!id.equals("8ecea10d56e07024240b47ace39ffaa0808127d59bd0b59fb7daea63342dc251")
                    && !id.equals("ac91a36decf2baaf4dd8d02428c43c18022fdad65ed7cda27b9f2ee31f16f14b"))
                return properties;
        } catch (NoSuchAlgorithmException ignored) { return properties; }
        var out = new StringBuilder(properties);
        for (var world : WORLDS.entrySet()) {
            String prefix = "/" + world.getKey() + "/composite6";
            if (!wrapper(source.apply(prefix + ".fsh"), "FRAGMENT", world.getValue())
                    || !wrapper(source.apply(prefix + ".vsh"), "VERTEX", world.getValue())
                    || !source.apply(prefix + ".csh").isBlank() || !source.apply(prefix + ".gsh").isBlank()
                    || !properties.contains("program." + world.getKey() + "/composite7.enabled=false")) return properties;
            out.append("\nprogram.").append(world.getKey()).append("/composite6.enabled=false\n");
        }
        return out.toString();
    }

    private static boolean wrapper(String source, String stage, String world) {
        return source.replaceAll("\\s+", "").equals("#version130#define" + stage + "_SHADER#define" + world
                + "#defineCOMPOSITE6#include\"/program/composite6.glsl\"");
    }

    private Complementary() {}
}
