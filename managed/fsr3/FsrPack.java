package ggtusr.fsr3;

import com.maxim.resolutionscaler.compat.IrisCompat;
import ggtusr.Provider;
import java.util.regex.Pattern;

/** Hand temporal reconstruction to FSR without writing Oculus options or pack files. */
public final class FsrPack {
    private static final Pattern NOSTALGIA = toggle("taaEnabled");
    private static final Pattern TAA = toggle("TAA");
    private static final Pattern TAAU = toggle("TAAU");
    private static final Pattern COMPLEMENTARY = Pattern.compile(
            "(?m)^[ \\t]*#[ \\t]*define[ \\t]+TAA_DEFINE[ \\t]+-?1[ \\t]*(?://.*)?$");
    private static volatile boolean diagonalProjection;
    private static volatile Boolean compiledForFsr;
    static volatile int generation;

    private FsrPack() {}

    private static Pattern toggle(String name) {
        return Pattern.compile("(?m)^[ \\t]*#[ \\t]*define[ \\t]+" + name + "[ \\t]*(?://.*)?$");
    }

    public static void beginLoad() {
        generation++;
        diagonalProjection = false;
        compiledForFsr = null;
    }

    public static String preprocess(String source) {
        // Match expanded settings, even for renamed ZIPs. Do not touch FXAA,
        // independent spatial filters, or a pack's own internal upscaler.
        if (source.contains("#undef ResolutionScale") && source.contains("#define ResolutionScale (1.0)")
                && (source.contains("#ifndef taaEnabled") || source.contains("!defined(taaEnabled)"))
                && source.contains("TAAU_FXAA_PostPass") && source.contains("indirectResReduction")) {
            // The original pack without the full-resolution branch still
            // runs its temporal pass when the taaEnabled define is removed.
            if (source.contains("diag4(gl_ProjectionMatrix)")) diagonalProjection = true;
            return resolve(source, NOSTALGIA, "Nostalgia");
        }
        if (source.contains("TAA_DEFINE") && source.contains("TAA_MOVEMENT_IMPROVEMENT_FILTER")
                && source.contains("SSAO_QUALI_DEFINE"))
            return resolve(source, COMPLEMENTARY, "Complementary");
        if (source.contains("TAA_MODE") && source.contains("TAA_SELECTIVE")
                && source.contains("RETRO_FILTER_DEPTH"))
            return resolve(source, TAA, "BSL");
        if (source.contains("TAAU_RENDER_SCALE") && source.contains("BLOOM_UPSAMPLING_FILTER")
                && source.contains("DEBUG_VIEW_HISTOGRAM") && !TAAU.matcher(source).find()) {
            if (source.contains("project(gl_ProjectionMatrix, view_pos)")) diagonalProjection = true;
            return resolve(source, TAA, "Photon");
        }
        return source;
    }

    private static String resolve(String source, Pattern toggle, String pack) {
        var match = toggle.matcher(source);
        if (!match.find()) return source;
        int start = match.start(), end = match.end();
        if (match.find()) return source;
        boolean selected = Provider.fsrSelected();
        if (compiledForFsr == null && selected) {
            System.getLogger("GGTU Render Manager").log(System.Logger.Level.INFO,
                    "FSR 3.1 handling temporal AA for " + pack + " (in memory)");
        }
        compiledForFsr = selected;
        if (!selected) return source;
        String replacement = toggle == COMPLEMENTARY ? "#define TAA_DEFINE 0" : "// Temporal AA handled by FSR";
        return source.substring(0, start) + replacement + source.substring(end);
    }

    public static boolean useViewJitter() {
        return diagonalProjection && Provider.wantsFsr();
    }

    public static void sync() {
        Boolean compiled = compiledForFsr;
        if (compiled == null || compiled == Provider.fsrSelected() || !IrisCompat.isShaderPackInUse()) return;
        // Switching providers may already have reloaded the pack. If the old
        // programs are still live, recompile once, including on GPU fallback.
        compiledForFsr = null;
        IrisCompat.reloadShaderpack();
    }
}
