package ggtusr.fsr3;

import com.maxim.resolutionscaler.compat.IrisCompat;
import ggtusr.Provider;
import ggtusr.Provider.FsrOptions;
import ggtusr.Provider.ShaderAA;
import java.util.List;
import java.util.Map;

import static ggtusr.fsr3.ShaderOptions.Value;

public final class ShaderOptionsTest {
    private static Value option(String current, String... all) {
        return new Value(current, List.of(all));
    }

    private static void switches() {
        var on = Value.bool(true);
        var off = Value.bool(false);
        var plan = ShaderOptions.identify(Map.of("TAA", on, "FXAA", on, "TAAU", off,
                "TAA_MODE", option("1", "0", "1"), "TAA_SELECTIVE", on, "TAA_JITTER", on,
                "FXAA_STRENGTH", on, "SHARPEN", on, "CLOUD_TAAU_ENABLED", on), Map.of());
        assert plan.overrides(ShaderAA.AUTO).equals(Map.of("TAA","false", "FXAA","false"));
        assert plan.overrides(ShaderAA.TEMPORAL).equals(Map.of("TAA","false"));
        assert plan.overrides(ShaderAA.KEEP).isEmpty();

        var another = ShaderOptions.identify(Map.of("Use_Temporal_AA", on, "enableSMAA", on,
                "TAA_ENABLED", off, "AntiAliasing", option("2","0","1","2"), "AA_MODE", option("1","0","1","2"),
                "AA_HISTORY", on, "TAAU_RENDER_SCALE", option("0.75","0.5","0.75","1.0")),
                Map.of("value.AA_MODE.0","§aOff", "value.AntiAliasing.0","Fast"));
        assert another.overrides(ShaderAA.AUTO).equals(Map.of(
                "Use_Temporal_AA", "false", "enableSMAA", "false", "AA_MODE", "0"));
        assert another.overrides(ShaderAA.TEMPORAL).equals(Map.of("Use_Temporal_AA", "false"));
        var numeric = ShaderOptions.identify(Map.of("TAA_DEFINE", option("-1","-1","0","1"),
                "FXAA_DEFINE", option("1","-1","1"), "SMAA", option("1","0","1")),
                Map.of("value.FXAA_DEFINE.-1","§aOFF", "value.TAA_DEFINE.-1","Auto",
                        "value.TAA_DEFINE.0","§cOFF [-]"));
        assert numeric.overrides(ShaderAA.AUTO).equals(Map.of("TAA_DEFINE","0", "FXAA_DEFINE","-1","SMAA","0"));
        assert numeric.overrides(ShaderAA.COMPACT_SHADOWS).equals(numeric.overrides(ShaderAA.AUTO));
        String declaration = "const int shadowMapResolution = 2048;";
        assert Complementary.scaleShadows(declaration).equals(declaration);
        String tree = "#if SHADOW_QUALITY >= 5 || SHADOW_SMOOTHING < 3\nTAA_MOVEMENT_IMPROVEMENT_FILTER\n"
                + "const int shadowMapResolution = 1024;\n" + declaration;
        assert Complementary.scaleShadows(tree).equals(tree.replace("2048", "1280"));
        String props = "program.world0/composite7.enabled=false";
        assert Complementary.properties(props, path -> "unknown version").equals(props);
        for (String name : List.of("TAAU", "TAA_UPSCALING", "enableTAAU", "TemporalUpsampling")) {
            var scaled = ShaderOptions.identify(Map.of(name, on, "FXAA", on, "TAA", on), Map.of());
            assert scaled.internal() && scaled.overrides(ShaderAA.AUTO).isEmpty();
        }
        for (var v : List.of(option("3", "0","1"), option("2","0","1","2"), option("1","1"))) {
            assert ShaderOptions.identify(Map.of("AA_MODE", v), Map.of()).overrides(ShaderAA.AUTO).isEmpty();
        }

        IrisCompat.shaders = true;
        Provider.select(Provider.FSR3);
        FsrOptions.DEFAULT.save();
        FsrPack.beginLoad();
        assert FsrPack.options(plan).size() == 2;
        FsrPack.sync();
        assert IrisCompat.reloads == 0;
        new FsrOptions(Provider.Quality.QUALITY, 55, true, Provider.AUTO, ShaderAA.TEMPORAL).save();
        FsrPack.sync();
        FsrPack.sync();
        assert IrisCompat.reloads == 1;
        FsrPack.beginLoad();
        assert FsrPack.options(plan).size() == 1;
        FsrPack.failedLoad();
        IrisCompat.shaders = false;
        IrisCompat.onReload = FsrPack::beginLoad;
        FsrPack.sync();
        assert IrisCompat.reloads == 2;
        IrisCompat.onReload = null;
        assert FsrPack.options(plan).isEmpty();
        FsrPack.failedLoad();
        FsrPack.sync();
        assert IrisCompat.reloads == 2;
        IrisCompat.shaders = true;
        FsrPack.beginLoad();
        assert FsrPack.options(plan).size() == 1;
        Provider.select(Provider.OFF);
        FsrPack.sync();
        assert IrisCompat.reloads == 3;
    }

    private static void timing() {
        FrameTimes timer = new FrameTimes();
        for (int i=0; i<700; i++) assert timer.frame(i*10_000_000L) == null;
        var s = timer.frame(7_000_000_000L);
        assert s.frames() == 500 && s.fps() == 100 && s.low() == 100 && !s.unstable();
        var times = new FrameTimes();
        for (int i=0; i<=200; i++) times.frame(i*10_000_000L);
        for (int i=201; i<=695; i++) assert times.frame(i*10_000_000L) == null;
        s = times.frame(7_000_000_000L);
        assert s.frames() == 496 && s.fps() == 99.2 && Math.abs(s.low() - 5000.0/90) < 1e-5;
        var results = new FrameTimes.Score[]{
                new FrameTimes.Score(100,90,500,false), new FrameTimes.Score(125,100,625,false),
                new FrameTimes.Score(120,99,600,false), new FrameTimes.Score(145,112,725,false)};
        assert FrameTimes.recommend(results,20) == 2;
        assert FrameTimes.recommend(results,25) == 1;
        assert FrameTimes.recommend(results,30) == 3;
        assert FrameTimes.recommend(results,50) == 0;
    }

    public static void main(String[] args) {
        switches();
        timing();
        System.out.println("AA selection, reload recovery and frame-time statistics passed");
    }
}
