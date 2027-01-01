package ggtusr.framegen;

import com.maxim.resolutionscaler.render.PipelineCompat;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Augment only recognized GGTU passes in memory. No shader pack edits. */
public final class HudShaders {
    private static final String MAIN = "void main() {";
    private static final String QUALITY = "if (fgInfo.HandParams.x < 0.5) {";
    private static final String MASK = "fragColor = vec4(max(pinned ? 1.0 : 0.0, texelFetch(HandSampler, px, 0).r), 0.0, 0.0, 1.0);";
    private static final String PIN = "if (pinned >= 0.999) {";
    private static final String CURRENT = "1.0 - textureLod(CurrMaskSampler, uvC, 0.0).r";
    private static final String PREVIOUS = "1.0 - textureLod(PrevMaskSampler, uvP, 0.0).r";

    private HudShaders() {}

    private static String read(Class<?> owner, String path) {
        try (var in = owner.getResourceAsStream(path)) {
            return in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

    private static final String FIT = read(HudShaders.class, "/assets/ggtu_sr_bridge/shaders/transmission.glsl");

    private static boolean matches(String source, String... anchors) {
        for (String anchor : anchors) {
            if (source.indexOf(anchor) < 0 || source.indexOf(anchor) != source.lastIndexOf(anchor)) return false;
        }
        return true;
    }

    public static String patch(String file, String source) {
        if (FIT.isEmpty()) return source;
        return switch (file) {
            case "framegen.fsh" -> quality(source);
            case "simplemask.fsh" -> simpleMask(source);
            case "frameblend.fsh" -> simpleBlend(source);
            default -> source;
        };
    }

    private static String quality(String source) {
        if (!matches(source, MAIN, QUALITY, "vec3 full = texture(FullSampler, uv).rgb;",
                "vec3 synthWorld(vec2 uv, vec2 size, vec3 full, float uiWeight)",
                "uniform sampler2D HandCurrSampler;", "vec3 vignetteAt(vec2 uv)")) return source;
        // Old builds store separate hand and HUD masks. New builds select
        // the relevant channel when creating a single-channel mask.
        String mask;
        if (source.contains("float uiHere = texture(UiMaskSampler, uv).r;")) mask = "uiHere";
        else if (source.contains("vec4 uiHere = texture(UiMaskSampler, uv);"))
            mask = "(fgInfo.HandParams.x < 0.5 ? uiHere.r : uiHere.g)";
        else return source;

        return source.replace(MAIN, """
                vec3 bridgeVig(ivec2 p) {
                    return vignetteAt((vec2(p) + 0.5) / fgInfo.Params.xy);
                }
                """ + FIT + "\n" + MAIN).replace(QUALITY, """
                if (BRIDGE_MASK > 0.99 && texture(HandCurrSampler, uv).r < 0.01) {
                    ivec2 p = ivec2(gl_FragCoord.xy);
                    vec3 base = texelFetch(WorldCurrSampler, p, 0).rgb * vignetteAt(uv);
                    float t = bridgeTransmission(WorldCurrSampler, p, full, base);
                    if (t > 0.0) {
                        // Use the uncomposited scene for rejection too, or the
                        // overlay is added twice at disocclusions.
                        vec3 mid = synthWorld(uv, size, base, 0.0);
                        fragColor = vec4(full + t * (mid - base), 1.0);
                        return;
                    }
                }
                """.replace("BRIDGE_MASK", mask) + QUALITY);
    }

    private static boolean maskLayout(String src) {
        return matches(src, MAIN, MASK, "vec3 vig = vignetteAt(gl_FragCoord.xy);",
                "uniform sampler2D LevelSampler;", "vec3 vignetteAt(vec2 p)");
    }

    private static boolean blendLayout(String src) {
        return matches(src, MAIN, PIN, CURRENT, PREVIOUS, "float pinned = texelFetch(CurrMaskSampler, px, 0).r;");
    }

    // These shaders share an R8 encoding. Only enable it as a pair.
    private static final String CORE = "/assets/resolutionscaler/shaders/core/";

    private static String simpleMask(String src) {
        if (!maskLayout(src) || !blendLayout(read(PipelineCompat.class, CORE + "frameblend.fsh"))) return src;
        return src.replace(MAIN, """
                vec3 bridgeVig(ivec2 p) { return vignetteAt(vec2(p) + 0.5); }
                """ + FIT + "\n" + MAIN).replace(MASK, """
                float hand = texelFetch(HandSampler, px, 0).r;
                float code = pinned ? 1.0 : hand * (127.0 / 255.0);
                if (pinned && hand < 0.01) {
                    vec3 full = texelFetch(FullSampler, px, 0).rgb;
                    vec3 base = texelFetch(LevelSampler, px, 0).rgb * vig;
                    float t = bridgeTransmission(LevelSampler, px, full, base);
                    if (t > 0.0) code = (128.0 + t * 126.0) / 255.0;
                }
                fragColor = vec4(code, 0.0, 0.0, 1.0);
                """);
    }

    private static String simpleBlend(String src) {
        if (!blendLayout(src) || !maskLayout(read(PipelineCompat.class, CORE + "simplemask.fsh"))) return src;
        // Simple only retains composited colour. Sample within the same
        // panel, never drag text, a panel edge or the hand into the scene.
        return src.replace(MAIN, """
                float bridgeWeight(float src, float dst) {
                    if (src >= 0.999) return 0.0;
                    if (dst > 0.5) return src > 0.5 && abs(src - dst) < 0.045 ? 1.0 : 0.0;
                    return max(0.0, 1.0 - src * (255.0 / 127.0));
                }
                """ + MAIN).replace(PIN, """
                float bridgeCode = pinned;
                if (pinned < 0.999) pinned = pinned > 0.5 ? 0.0 : pinned * (255.0 / 127.0);
                """ + PIN)
                .replace(CURRENT, "bridgeWeight(textureLod(CurrMaskSampler, uvC, 0.0).r, bridgeCode)")
                .replace(PREVIOUS, "bridgeWeight(textureLod(PrevMaskSampler, uvP, 0.0).r, bridgeCode)");
    }
}
