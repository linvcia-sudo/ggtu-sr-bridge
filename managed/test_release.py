"""Check the packaged provider and metadata with Python 3.11+ and JDK 25."""
import json
import os
from pathlib import Path
import subprocess
import tempfile
import tomllib
from zipfile import ZipFile

from build import COMMON_MIXINS, HERE, ROOT, VERSION


def check_jar(path, target):
    mc, loader = target.split("-")
    with ZipFile(path) as jar:
        assert jar.testzip() is None
        if loader == "fabric":
            mod = json.loads(jar.read("fabric.mod.json"))
            assert mod["id"] == "ggtu_sr_bridge" and mod["name"] == "GGTU Render Manager"
            assert mod["depends"]["minecraft"] == "=" + mc
            assert mod["depends"]["resolutionscaler"] == "*"
            assert "super_resolution" not in mod["depends"]
            assert mod["suggests"]["super_resolution"] == "*"
            icon = mod["icon"]
        else:
            name = "mods.toml" if loader == "forge" else "neoforge.mods.toml"
            meta = tomllib.loads(jar.read("META-INF/" + name).decode())
            mod = meta["mods"][0]
            assert mod["modId"] == "ggtu_sr_bridge" and mod["displayName"] == "GGTU Render Manager"
            deps = {dep["modId"]: dep for dep in meta["dependencies"]["ggtu_sr_bridge"]}
            assert deps["minecraft"]["versionRange"] == f"[{mc}]"
            for key, required in (("super_resolution", False), ("resolutionscaler", True)):
                dep = deps[key]
                assert dep["versionRange"] == "[0,)"
                if loader == "forge":
                    assert dep["mandatory"] == required
                else:
                    assert dep["type"] == ("required" if required else "optional")
            icon = mod["logoFile"]

        assert mod["version"] == VERSION and icon in jar.namelist()
        mixins = json.loads(jar.read("ggtu_sr_bridge.mixins.json"))["client"]
        assert set(COMMON_MIXINS).issubset(mixins)
        legacy = mc in ("1.20.1", "1.21.1")
        layer = "TranslucentLayerMixin" if legacy else "PearlLayerMixin" if mc == "26.3" else "GroupedLayerMixin"
        shader = "FrameShaderMixin" if legacy else "ManagedShaderMixin"
        assert {"FrameBeginMixin", "FrameDepthMixin", layer, shader}.issubset(mixins)
        assert ("LegacyTextureMixin" in mixins) == legacy
        assert ("ModernTextureMixin" in mixins) == (mc in ("1.21.11", "26.2"))
        assert "ggtusr/framegen/OpaqueDepth.class" in jar.namelist()
        assert b"bridgeTransmission" in jar.read("assets/ggtu_sr_bridge/shaders/transmission.glsl")
        assert not any(name.startswith(("bridgeqa/", "com/maxim/", "io/homo/")) for name in jar.namelist())
        assert ("WorldStencilMixin" in mixins) == (loader == "forge")
        if mc in ("1.20.1", "1.21.1") and loader != "forge":
            assert "LegacySodiumMenuMixin" in mixins and "ggtusr/ui/LegacySodiumPage.class" in jar.namelist()
        if loader != "forge" and mc != "1.20.1":
            assert "ggtusr/ui/SodiumPage.class" in jar.namelist()
        for mixin in mixins:
            data = jar.read(f"ggtusr/mixin/{mixin}.class")
            if mixin in ("SrNoticeMixin", "SuperResolutionConfigMixin", "LegacySrResolveMixin"):
                assert b"org/spongepowered/asm/mixin/Pseudo" in data
        assert "ggtusr/ui/ManagerScreen.class" in jar.namelist()
        en, zh = (json.loads(jar.read(f"assets/ggtu_sr_bridge/lang/{lang}.json")) for lang in ("en_us", "zh_cn"))
        assert en.keys() == zh.keys()


def compile_fixtures(folder, jar, sr, legacy):
    def stub(name, body):
        package, cls = name.rsplit(".", 1)
        (folder / (cls + ".java")).write_text(
            f"package {package};\npublic class {cls} {{\n{body}\n}}", encoding="utf-8")

    stub("ggtusr.BridgePlatform", """
        public static boolean HAS_SR = Boolean.getBoolean("sr"), HAS_IRIS = true, vira;
        public static java.nio.file.Path configDir() { return java.nio.file.Path.of("."); }
        public static boolean hasVira() { return Boolean.getBoolean("vira"); }
        public static boolean viraActive() { return vira; }
        public static void syncVira(Provider owner) { vira = owner == Provider.VIRA; }
    """)
    stub("ggtusr.ui.ManagerScreen", """
        public static int notices;
        public static boolean editing = true;
        public static boolean editingNativeOptions() { return editing; }
        public static void showNotice() { notices++; }
    """)
    stub("com.maxim.resolutionscaler.compat.IrisCompat", """
        public static boolean shaders;
        public static boolean isShaderPackInUse() { return shaders; }
    """)
    stub("com.maxim.resolutionscaler.TemporalUpscalerConfig", """
        static final TemporalUpscalerConfig config = new TemporalUpscalerConfig();
        boolean on = true;
        public static TemporalUpscalerConfig get() { return config; }
        public boolean isUpscalingEnabled() { return on; }
        public void setUpscalingEnabled(boolean enable) {
            if (!enable) assert !ggtusr.Provider.interceptDisable(ggtusr.Provider.GGTU);
            on = enable;
        }
        public void save() {}
    """)
    # A no-SR run must have no SR classes on the classpath, including stubs.
    if sr:
        if legacy:
            stub("io.homo.superresolution.common.minecraft.handler.ShaderCompatHandler", """
                public static boolean isShaderPackCompatSuperResolution() { return ggtusr.ProviderTest.compatible; }
            """)
        else:
            stub("io.homo.superresolution.common.workmode.SRWorkModeManager", """
                public static boolean isCurrentMode(String mode) { return ggtusr.ProviderTest.compatible; }
            """)
        stub("io.homo.superresolution.api.config.ModConfigSpec", "public void save() {}")
        stub("io.homo.superresolution.common.config.SuperResolutionConfig", """
            public static io.homo.superresolution.api.config.ModConfigSpec SPEC =
                new io.homo.superresolution.api.config.ModConfigSpec();
            static boolean on = true;
            public static boolean isEnableUpscaleOriginal() { return on; }
            public static boolean isEnableUpscale() { return on; }
            public static %s setEnableUpscale(boolean enable) {
                if (!enable) assert !ggtusr.Provider.interceptDisable(ggtusr.Provider.SR);
                on = enable;
                %s
            }
        """ % (("void", "") if legacy else ("boolean", "return true;")))
    subprocess.run(["javac", "-proc:none", "-cp", jar, "-d", folder, *folder.glob("*.java"),
                    HERE / "tests/ProviderTest.java"], check=True)


def main():
    if not __debug__:
        raise RuntimeError("Assertions are required")
    targets = json.loads((ROOT / "ports/upstream.json").read_text("utf-8"))
    jars = {t: ROOT / "releases" / f"ggtu-render-manager-{VERSION}+mc{t}.jar" for t in targets}
    for target, jar in jars.items():
        check_jar(jar, target)
    for sr, legacy in ((False, False), (True, False), (True, True)):
        with tempfile.TemporaryDirectory() as tmp:
            compile_fixtures(Path(tmp), next(iter(jars.values())), sr, legacy)
            for target, jar in jars.items():
                if sr and (target == "1.20.1-fabric") != legacy:
                    continue
                for vira in (False, True):
                    subprocess.run(["java", "-Xverify:all", "-ea", f"-Dsr={str(sr).lower()}",
                                    f"-Dvira={str(vira).lower()}", "-cp", tmp + os.pathsep + str(jar),
                                    "ggtusr.ProviderTest"], cwd=tmp, check=True)
                print(target, "with SR" if sr else "without SR", "passed")


if __name__ == "__main__":
    main()
