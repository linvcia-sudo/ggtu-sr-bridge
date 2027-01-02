package ggtusr;

import com.maxim.resolutionscaler.TemporalUpscalerConfig;
import com.maxim.resolutionscaler.compat.IrisCompat;
import ggtusr.fsr3.FsrPack;
import java.nio.file.*;
import static ggtusr.Provider.*;

public final class FsrProviderTest {
    private static void checkPack() {
        String original = "#define TAAU_FXAA_PostPass\n#define indirectResReduction 4\n"
                + "#define taaEnabled\n#define ResolutionScale 0.75\n"
                + "#ifndef taaEnabled\n#undef ResolutionScale\n#define ResolutionScale (1.0)\n#endif\n"
                + "vec4 p = diag4(gl_ProjectionMatrix);\n";
        String off = original.replace("#define taaEnabled", "//#define taaEnabled");
        String unrelated = "#define taaEnabled\n";
        String legacy = original.replace("#undef ResolutionScale", "");
        FsrPack.beginLoad();
        assert FsrPack.preprocess(unrelated) == unrelated;
        String generic = "#define TAA\n#define FXAA\n";
        String bsl = "TAA_MODE TAA_SELECTIVE RETRO_FILTER_DEPTH\n" + generic;
        String photon = "TAAU_RENDER_SCALE BLOOM_UPSAMPLING_FILTER DEBUG_VIEW_HISTOGRAM\n" + generic;
        String scaled = photon + "#define TAAU\n";
        String ambiguous = bsl + generic;
        String complementary = "TAA_MOVEMENT_IMPROVEMENT_FILTER SSAO_QUALI_DEFINE\n  #define TAA_DEFINE -1 // auto\r\n";
        assert FsrPack.preprocess(generic) == generic;
        assert FsrPack.preprocess(scaled) == scaled;
        assert FsrPack.preprocess(ambiguous) == ambiguous;
        assert FsrPack.preprocess(complementary).contains("#define TAA_DEFINE 0");
        for (String example : new String[]{bsl, photon}) {
            String result = FsrPack.preprocess(example);
            assert !result.contains("#define TAA") && result.contains("#define FXAA");
        }
        FsrPack.beginLoad();
        assert FsrPack.preprocess(legacy) == legacy;
        assert !FsrPack.useViewJitter();
        assert FsrPack.preprocess(off) == off;
        assert FsrPack.useViewJitter();
        String patched = FsrPack.preprocess(original);
        assert !patched.contains("#define taaEnabled") && patched.contains("#ifndef taaEnabled");
        assert FsrPack.preprocess(patched).equals(patched);
        FsrPack.sync();
        assert IrisCompat.reloads == 0;
        select(OFF);
        FsrPack.sync();
        FsrPack.sync();
        assert IrisCompat.reloads == 1 && !FsrPack.useViewJitter();
        FsrPack.beginLoad();
        assert FsrPack.preprocess(original) == original;
        select(FSR3);
        FsrPack.sync();
        assert IrisCompat.reloads == 2;
        FsrPack.beginLoad();
        assert FsrPack.preprocess(original).equals(patched);
        fsrStatus(false, true);
        FsrPack.sync();
        assert IrisCompat.reloads == 3 && FsrPack.preprocess(original) == original;
        fsrStatus(false, false);
        FsrPack.beginLoad();
        assert !FsrPack.useViewJitter();
    }

    public static void main(String[] args) throws Exception {
        var config = TemporalUpscalerConfig.get();
        Files.writeString(Path.of("ggtu-sr-provider.txt"), "FSR3");
        var path = Path.of("ggtu-fsr3.txt");
        Files.writeString(path, "PERFORMANCE\n50\ntrue\nGGTU\n");
        assert current() == FSR3;
        prepareFsr();
        assert !config.isUpscalingEnabled();
        assert fsr().quality() == Quality.PERFORMANCE && fsr().stabilize() && fsr().aa() == ShaderAA.AUTO;
        assert fsr().adjustSharpness(1) == 55 && fsr().adjustSharpness(-1) == 45;
        assert new FsrOptions(Quality.NATIVE, 0, true, AUTO).adjustSharpness(-1) == 0;
        assert new FsrOptions(Quality.ULTRA, 100, true, AUTO).adjustSharpness(1) == 100;
        new FsrOptions(Quality.BALANCED, 55, false, GGTU, ShaderAA.TEMPORAL).save();
        assert Files.readAllLines(path).equals(java.util.List.of("BALANCED","55","false","GGTU","TEMPORAL"));
        IrisCompat.shaders = true;
        checkPack();
        syncNativeSwitches(true);
        assert !active(SR) && !config.isUpscalingEnabled() && !active(FSR3);
        fsrStatus(true, false);
        assert active(FSR3) && !active(GGTU) && !interceptDisable(GGTU);
        IrisCompat.shaders = false;
        syncNativeSwitches(true);
        assert resolve(current()) == OFF && !config.isUpscalingEnabled() && current() == FSR3;
        IrisCompat.shaders = true;
        syncNativeSwitches(true);
        fsrStatus(false, true);
        assert !active(GGTU);
        syncNativeSwitches(true);
        assert resolve(current()) == GGTU && active(GGTU) && !active(FSR3);
        select(AUTO);
        ProviderTest.compatible = true;
        syncNativeSwitches(true);
        assert resolve(current()) == (BridgePlatform.HAS_SR ? SR : GGTU);
        var prior = fsr();
        save();
        var savedSettings = Files.readString(path);
        beginBenchmark();
        assert benchmarking() && current() == OFF && !active(SR);
        benchmarkPreset(FsrOptions.DEFAULT.withQuality(Quality.QUALITY));
        assert fsrSelected() && fsr().quality() == Quality.QUALITY && !active(SR);
        save();
        assert Files.readString(Path.of("ggtu-sr-provider.txt")).trim().equals("AUTO");
        assert Files.readString(path).equals(savedSettings);
        fsrStatus(false, true);
        endBenchmark();
        endBenchmark();
        assert !benchmarking() && current() == AUTO && fsr() == prior;
        assert active(SR) == BridgePlatform.HAS_SR && active(GGTU) != BridgePlatform.HAS_SR;
        select(FSR3);
        syncNativeSwitches(true);
        assert wantsFsr() && !active(SR) && !config.isUpscalingEnabled();
        beginBenchmark();
        benchmarkPreset(FsrOptions.DEFAULT);
        endBenchmark();
        assert wantsFsr() && fsr() == prior && !active(SR);
        select(OFF);
        syncNativeSwitches(true);
        assert !wantsFsr() && !config.isUpscalingEnabled();
    }
}
