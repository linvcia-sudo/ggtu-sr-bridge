package ggtusr.fsr3;

import com.maxim.resolutionscaler.compat.IrisCompat;
import ggtusr.Provider;
import ggtusr.Provider.ShaderAA;
import java.util.Map;
import java.util.regex.Pattern;

/** Pack lifecycle and fallback for older preprocessing paths. */
public final class FsrPack {
    private static final System.Logger LOG = System.getLogger("GGTU Render Manager");
    private static final Pattern NOSTALGIA = toggle("taaEnabled");
    private static final Pattern TAA = toggle("TAA");
    private static final Pattern TAAU = toggle("TAAU");
    private static final Pattern COMPLEMENTARY = Pattern.compile(
            "(?m)^[ \\t]*#[ \\t]*define[ \\t]+TAA_DEFINE[ \\t]+-?1[ \\t]*(?://.*)?$");
    private static volatile boolean diagonalProjection;
    private static ShaderOptions.Plan plan;
    private static ShaderAA compiled;
    private static boolean legacy, retry, bypass, reloading, restoring, complementary;
    private static boolean scaledShadows;
    static volatile int generation;

    private FsrPack() {}

    private static Pattern toggle(String name) {
        return Pattern.compile("(?m)^[ \\t]*#[ \\t]*define[ \\t]+" + name + "[ \\t]*(?://.*)?$");
    }

    public static void beginLoad() {
        generation++;
        diagonalProjection = false;
        compiled = null;
        plan = null;
        legacy = complementary = scaledShadows = false;
        bypass = restoring;
        retry = false;
    }

    private static ShaderAA mode() {
        return Provider.fsrSelected() && !bypass ? Provider.fsr().aa() : ShaderAA.KEEP;
    }

    static Map<String,String> options(ShaderOptions.Plan options) {
        plan = options;
        compiled = mode();
        var overrides = options.overrides(compiled);
        if (!overrides.isEmpty()) LOG.log(System.Logger.Level.INFO,
                "FSR 3.1 shader AA overrides (in memory) " + overrides);
        if (options.internal() && compiled != ShaderAA.KEEP) LOG.log(System.Logger.Level.INFO,
                "FSR 3.1 found active pack upscaling, preserving shader AA");
        return overrides;
    }

    static void ignoreOptions() {
        bypass = true;
        compiled = ShaderAA.KEEP;
    }

    static boolean complementary(boolean recognized) {
        complementary = recognized && plan != null && !plan.internal();
        return complementary && compiled.automatic();
    }

    public static String statusKey() {
        if (bypass) return "ggtusr.aa.retry";
        if (mode() == ShaderAA.KEEP) return "ggtusr.aa.kept";
        if (plan != null && plan.internal()) return "ggtusr.aa.internal";
        if (compiled == null || compiled == ShaderAA.KEEP) return "ggtusr.aa.unchanged";
        boolean temporal = legacy || (plan != null && !plan.temporal().isEmpty());
        boolean spatial = plan != null && compiled.automatic() && !plan.spatial().isEmpty();
        return temporal ? spatial ? "ggtusr.aa.both" : "ggtusr.aa.temporal"
                : spatial ? "ggtusr.aa.spatial" : "ggtusr.aa.unchanged";
    }

    public static boolean hasInternalUpscaling() { return plan != null && plan.internal(); }
    public static boolean reloading() { return reloading; }
    public static boolean retrying() { return retry || bypass; }

    public static void failedLoad() {
        if (!bypass && compiled != null && compiled != ShaderAA.KEEP
                && (legacy || complementary || (plan != null && !plan.overrides(compiled).isEmpty()))) retry = true;
    }

    public static String preprocess(String source) {
        if (complementary && compiled == ShaderAA.COMPACT_SHADOWS) {
            String scaled = Complementary.scaleShadows(source);
            if (!scaledShadows && scaled != source) {
                scaledShadows = true;
                LOG.log(System.Logger.Level.INFO, "FSR 3.1 Complementary shadow map scaling enabled");
            }
            source = scaled;
        }
        // Some packs drop off-centre projection terms in vertex programs.
        // The regular path above already applied all confirmed options.
        if (!diagonalProjection && source.contains("project(gl_ProjectionMatrix, view_pos)"))
            diagonalProjection = true;
        if (source.contains("#undef ResolutionScale") && source.contains("#define ResolutionScale (1.0)")
                && (source.contains("#ifndef taaEnabled") || source.contains("!defined(taaEnabled)"))
                && source.contains("TAAU_FXAA_PostPass") && source.contains("indirectResReduction")) {
            // The original pack without the full-resolution branch still
            // runs its temporal pass when the taaEnabled define is removed.
            if (source.contains("diag4(gl_ProjectionMatrix)")) diagonalProjection = true;
            return resolve(source, NOSTALGIA, "Nostalgia");
        }
        if (plan != null) return source;
        if (source.contains("TAA_DEFINE") && source.contains("TAA_MOVEMENT_IMPROVEMENT_FILTER")
                && source.contains("SSAO_QUALI_DEFINE"))
            return resolve(source, COMPLEMENTARY, "Complementary");
        if (source.contains("TAA_MODE") && source.contains("TAA_SELECTIVE")
                && source.contains("RETRO_FILTER_DEPTH"))
            return resolve(source, TAA, "BSL");
        if (source.contains("TAAU_RENDER_SCALE") && source.contains("BLOOM_UPSAMPLING_FILTER")
                && source.contains("DEBUG_VIEW_HISTOGRAM") && !TAAU.matcher(source).find()) {
            return resolve(source, TAA, "Photon");
        }
        return source;
    }

    private static String resolve(String source, Pattern toggle, String pack) {
        var match = toggle.matcher(source);
        if (!match.find()) return source;
        int start = match.start(), end = match.end();
        if (match.find()) return source;
        if (!legacy && mode() != ShaderAA.KEEP)
            LOG.log(System.Logger.Level.INFO, "FSR 3.1 handling temporal AA for " + pack + " (in memory)");
        legacy = true;
        compiled = mode();
        if (compiled == ShaderAA.KEEP) return source;
        String replacement = toggle == COMPLEMENTARY ? "#define TAA_DEFINE 0" : "// Temporal AA handled by FSR";
        return source.substring(0, start) + replacement + source.substring(end);
    }

    public static boolean useViewJitter() {
        return diagonalProjection && Provider.wantsFsr();
    }

    public static void sync() {
        if (reloading) return;
        if (!retry) {
            if (compiled == null || compiled == mode() || !IrisCompat.isShaderPackInUse()) return;
            boolean changed = legacy && (compiled == ShaderAA.KEEP || mode() == ShaderAA.KEEP);
            changed |= complementary && (compiled.automatic() || mode().automatic());
            if (plan != null) changed |= !plan.overrides(compiled).equals(plan.overrides(mode()));
            if (!changed) { compiled = mode(); return; }
        } else LOG.log(System.Logger.Level.WARNING, "Retrying shader pack once with its original AA");
        reloading = true;
        restoring = retry;
        retry = false;
        compiled = null;
        try { IrisCompat.reloadShaderpack(); }
        finally { restoring = reloading = false; }
    }
}
