"""Build Fabric releases against the matching game and upstream JARs."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import zipfile

from ui_sources import fabric_legacy_mixin, legacy_sodium, ui_source
from framegen_sources import ROOT as FRAMEGEN, TRANSMISSION, stage_framegen
from build import HERE, ROOT, ICON, VERSION, COMMON_MIXINS, allow_upstream_fabric_updates
sys.path.insert(0, str(ROOT))
from ports.build import runtime_names

COMMON = ROOT / "src/main"
FABRIC = HERE / "platform/fabric"
TARGETS = {"1.20.1": 17, "1.21.1": 21, "1.21.11": 21, "26.2": 25}
MODE_CHECK = "SRWorkModeManager.isCurrentMode(SRWorkModeManager.SHADER_COMPAT)"


def mapped_source(path, mc):
    text = path.read_text("utf-8-sig")
    oldest = mc == "1.20.1"
    vira = mc != "1.21.11"
    if path.stem in ("EmbeddiumPage", "LegacySodiumMenuMixin"):
        text = legacy_sodium(text, mc)
    if path.stem == "LegacySodiumMenuMixin":
        return fabric_legacy_mixin(text)
    if path.stem in ("ManagerScreen", "EmbeddiumPage"):
        return ui_source(text, mc, "fabric")
    if path.stem == "NativeSwitchesMixin" and mc == "26.2":
        text = text.replace("runTick(Z)V", "renderFrame(Z)V")
    elif path.stem == "ShaderPauseMixin" and mc != "26.2":
        text = text.replace("Minecraft client", "class_310 client").replace("client.level", "client.field_1687")
    elif path.stem == "NativeSwitchesMixin":
        render_args = "FJZ" if oldest else "Lnet/minecraft/class_9779;Z"
        text = text.replace("net.minecraft.client.multiplayer.ClientLevel", "net.minecraft.class_638")
        text = text.replace("ClientLevel level", "class_638 field_1687").replace("syncNativeSwitches(level", "syncNativeSwitches(field_1687")
        text = text.replace("runTick(Z)V", "method_1523(Z)V").replace(
            "Lnet/minecraft/client/renderer/GameRenderer;render(Lnet/minecraft/client/DeltaTracker;Z)V",
            f"Lnet/minecraft/class_757;method_3192({render_args})V")
    if path.stem == "IrisWorldDepth":
        guard = "if (!BridgePlatform.HAS_SR) return main;"
        if vira:
            text = text.replace("private static TextureTarget cropped;", "public static RenderTarget viraDepth;\n    private static TextureTarget cropped;")
            guard = "if (viraDepth != null) return viraDepth;\n        " + guard
        if oldest:
            guard += "\n        if (LegacySrCapture.worldDepth != null) return LegacySrCapture.worldDepth;"
        text = text.replace('if (!com.maxim.resolutionscaler.compat.VersionCompat.isModLoaded("super_resolution")) return main;', guard)
    if oldest:
        if path.stem == "MinecraftCloseMixin":
            text = text.replace("IrisWorldDepth.release();", "IrisWorldDepth.release();\n        if (ggtusr.BridgePlatform.HAS_SR) ggtusr.LegacySrCapture.release();")
        text = text.replace("common.workmode.SRWorkModeManager", "common.minecraft.handler.ShaderCompatHandler")
        text = text.replace(MODE_CHECK, "(BridgePlatform.HAS_IRIS && ShaderCompatHandler.isShaderPackCompatSuperResolution())")
        if path.stem == "BridgePlatform":
            text = text.replace("    private BridgePlatform()", '    public static final boolean HAS_IRIS = FabricLoader.getInstance().isModLoaded("iris");\n\n    private BridgePlatform()')
        text = text.replace("if (SuperResolutionConfig.setEnableUpscale(enable)) SuperResolutionConfig.SPEC.save();",
                            "SuperResolutionConfig.setEnableUpscale(enable);\n        SuperResolutionConfig.SPEC.save();")
        if path.stem == "SrNoticeMixin":
            text = text.replace("setEnableUpscale(Z)Z", "setEnableUpscale(Z)V")
            text = text.replace("ci.setReturnValue(false);", "ci.cancel();")
            text = text.replace("CallbackInfoReturnable<Boolean>", "CallbackInfo").replace("CallbackInfoReturnable", "CallbackInfo")
    if path.stem == "BridgePlatform" and not vira:
        text = text.replace("HAS_VIRA && dev.vira.ViraConfig.enabled()", "false")
        text = text.replace('FabricLoader.getInstance().isModLoaded("vira")', 'false')
        text = text.replace("if (HAS_VIRA) ViraSupport.syncEnabled(owner == Provider.VIRA);", "")
    if path.stem == "SodiumPage" and mc == "26.2":
        text = text.replace("ResourceLocation", "Identifier")
    elif path.stem == "SodiumPage":
        text = text.replace("net.minecraft.network.chat.Component", "net.minecraft.class_2561")
        text = text.replace("Component.translatable", "class_2561.method_43471")
        text = text.replace("net.minecraft.resources.ResourceLocation", "net.minecraft.class_2960")
        text = text.replace("ResourceLocation.fromNamespaceAndPath", "class_2960.method_60655")
        if not vira:
            text = text.replace("import ggtusr.ViraSupport;", "").replace(
                "if (BridgePlatform.hasVira()) ViraSupport.refreshSettings = SodiumPage::refreshViraSettings;", "")
    text = text.replace("v26_3.", "v" + mc.replace(".", "_") + ".")
    return text if mc == "26.2" or path.parent == FABRIC else runtime_names(text, "fabric")


def build(args, stage):
    mc = args.minecraft
    oldest = mc == "1.20.1"
    java = TARGETS[mc]
    lock = json.loads((ROOT / "ports/upstream.json").read_text())[mc + "-fabric"]
    deps = {"gg": args.gg, "sr": args.sr}
    if not oldest:
        if not args.mixinsquared:
            raise ValueError(f"--mixinsquared is required on {mc}")
        deps["mixinsquared"] = args.mixinsquared
    for key, path in deps.items():
        if hashlib.sha512(path.read_bytes()).hexdigest() != lock[key]["sha512"]:
            raise ValueError(f"Unexpected {key} for {mc}")
    sources = [HERE / "Provider.java", FABRIC / "BridgePlatform.java",
               ROOT / "ports/IrisWorldDepth.java"]
    sources += [HERE / (name + ".java") for name in ["ManagerScreen", "SrSupport", *COMMON_MIXINS]]
    mixins = ["WorldCaptureMixin", "MinecraftCloseMixin", *COMMON_MIXINS]
    mixins += stage_framegen(stage, mc, "fabric")
    common = COMMON / "java/ggtusr"
    sources += [common / "mixin" / (name + ".java") for name in mixins[:2]]
    if not oldest:
        mixins += ["SuperResolutionConfigMixin", "SodiumOptionAccessor"]
        sources += [common / "PresentationCanceller.java", common / "mixin/SuperResolutionConfigMixin.java",
                    HERE / "SodiumOptionAccessor.java", HERE / "SodiumPage.java"]
    if mc != "1.21.11":
        mixins += ["ViraGateMixin", "ViraCaptureMixin"]
        sources += [HERE / (name + ".java") for name in ["ViraGateMixin", "ViraCaptureMixin", "ViraSupport"]]
    if mc in ("1.20.1", "1.21.1"):
        mixins += ["LegacySodiumMenuMixin"]
        sources += [HERE / "EmbeddiumPage.java", HERE / "LegacySodiumMenuMixin.java"]
    if oldest:
        mixins += ["SodiumMotionWriterMixin", "LegacyViraPageMixin"]
        sources += [FABRIC / name for name in ("SodiumMotionWriterMixin.java", "SodiumMixinPlugin.java", "LegacyViraPageMixin.java")]
        mixins += ["LegacyWorldCaptureMixin", "LegacySrResolveMixin"]
        sources += [FABRIC / name for name in ("LegacyWorldCaptureMixin.java", "LegacySrResolveMixin.java", "LegacySrCapture.java")]
    for source in sources:
        (stage / source.name.replace("EmbeddiumPage", "LegacySodiumPage")).write_text(mapped_source(source, mc), "utf-8")
    classes = stage / "classes"
    classes.mkdir()
    cp = list(map(str, deps.values())) + args.classpath_file.read_text("utf-8-sig").splitlines()
    opts = ["--release", str(java), "-encoding", "UTF-8", "-proc:none", "-cp", os.pathsep.join(cp),
            "-d", str(classes), *map(str, stage.glob("*.java"))]
    argfile = stage / "javac.args"
    argfile.write_text("\n".join('"' + x.replace("\\", "/") + '"' for x in opts), "utf-8")
    subprocess.run([args.javac, "@" + str(argfile)], check=True)
    meta = json.loads((COMMON / "resources/fabric.mod.json").read_text())
    meta.update(version=VERSION, icon=ICON)
    allow_upstream_fabric_updates(meta)
    # 26.2 SR's Iris mixins need the MixinExtras bundled with Fabric Loader 0.19.5.
    loader = ">=0.19.5" if mc == "26.2" else ">=0.19.0"
    meta["depends"].update(minecraft="=" + mc, fabricloader=loader, java=f">={java}")
    config = dict(required=True, minVersion="0.8", package="ggtusr.mixin", compatibilityLevel=f"JAVA_{java}",
                  client=mixins, injectors={"defaultRequire": 1})
    if oldest:
        del meta["jars"], meta["entrypoints"], meta["depends"]["mixinsquared"]
        config["plugin"] = "ggtusr.SodiumMixinPlugin"
    else:
        meta["entrypoints"]["sodium:config_api_user"] = ["ggtusr.ui.SodiumPage"]
    out = ROOT / "releases" / f"ggtu-render-manager-{VERSION}+mc{mc}-fabric.jar"
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as jar:
        jar.writestr("fabric.mod.json", json.dumps(meta, indent=2))
        jar.writestr("ggtu_sr_bridge.mixins.json", json.dumps(config, indent=2))
        jar.write(COMMON / "resources" / ICON, ICON)
        jar.write(FRAMEGEN / "transmission.glsl", TRANSMISSION)
        if not oldest:
            jar.write(args.mixinsquared, meta["jars"][0]["file"])
            jar.write(COMMON / "resources/LICENSE-MixinSquared.txt", "LICENSE-MixinSquared.txt")
        for lang in ("zh_cn", "en_us"):
            jar.write(HERE / (lang + ".json"), f"assets/ggtu_sr_bridge/lang/{lang}.json")
        for c in classes.rglob("*.class"):
            jar.write(c, c.relative_to(classes))
    print(out)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("minecraft", choices=TARGETS)
    for key in ("gg", "sr", "mixinsquared"):
        parser.add_argument("--" + key, type=Path, required=key != "mixinsquared")
    parser.add_argument("--classpath-file", type=Path, required=True,
                        help="One JAR per line: runtime-named client, loader libraries, Sodium and (except on 1.21.11) Vira. "
                             "On 1.21.1 put Sodium 0.6 before 0.8 to compile both settings APIs.")
    parser.add_argument("--javac", default="javac")
    with tempfile.TemporaryDirectory() as temp:
        build(parser.parse_args(), Path(temp))
