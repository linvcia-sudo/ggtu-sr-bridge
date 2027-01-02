"""Build the managed edition from its matching first-person bridge and runtime classpath."""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import zipfile
from ui_sources import legacy_sodium, ui_source, fsr_source

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
VERSION = "1.7.0"
FSR_VERSION = "1.8.0-alpha.7"
FRAMEGEN = HERE / "platform" / "forge" / "framegen"
COMMON_MIXINS = ["NativeSwitchesMixin", "GgtuNoticeMixin", "SrNoticeMixin", "ShaderPauseMixin"]
sys.path.insert(0, str(ROOT))
from ports.build import runtime_names

ICON = "assets/ggtu_sr_bridge/manager.png"
TARGETS = {"1.20.1-forge": 17, "1.21.1-neoforge": 21, "26.3-fabric": 25}


def allow_upstream_fabric_updates(meta):
    meta.update(name="GGTU Render Manager", description="Shader-aware upscaling with independent GGTU frame generation.")
    meta["depends"]["resolutionscaler"] = "*"
    meta["depends"].pop("super_resolution", None)
    meta.setdefault("suggests", {})["super_resolution"] = "*"
    if "breaks" in meta:
        meta["breaks"].pop("super_resolution", None)
        if not meta["breaks"]:
            del meta["breaks"]


def allow_upstream_forge_updates(meta, mod_id):
    header = f'modId="{mod_id}"\n'
    prefix, found, rest = meta.partition(header)
    block, boundary, tail = rest.partition("[[")
    block, count = re.subn(r'(?m)^versionRange="[^"]*"', 'versionRange="[0,)"', block)
    if not found or count != 1:
        raise ValueError(f"Missing {mod_id} version range")
    if mod_id == "super_resolution":
        block = block.replace("mandatory=true", "mandatory=false").replace('type="required"', 'type="optional"')
    return prefix + found + block + boundary + tail


def build(args, stage):
    target = args.target
    forge = target.endswith("-forge")
    fabric = target.endswith("-fabric")
    neo = target.endswith("-neoforge")
    sdk = args.fsr_sdk
    if sdk and not (forge or neo):
        raise ValueError("FSR3 preview requires a supported OpenGL target")
    version = FSR_VERSION if sdk else VERSION
    files = ["Provider", "ManagerScreen", "SrSupport", "BridgePlatform", *COMMON_MIXINS]
    files += ["EmbeddiumMenuMixin", "EmbeddiumPage", "StencilAccess", "WorldStencilMixin"] if forge else [
        "ViraCaptureMixin", "ViraSupport", "ViraGateMixin", "SodiumOptionAccessor", "SodiumPage"]
    if neo:
        files += ["EmbeddiumPage", "LegacySodiumMenuMixin"]
    for name in files:
        folder = HERE / "platform" / target.split("-")[1] if name in ("BridgePlatform", "StencilAccess", "WorldStencilMixin") else HERE
        src = (folder / (name + ".java")).read_text("utf-8-sig")
        if sdk and name == "Provider":
            src = src.replace("HAS_FSR3 = false", "HAS_FSR3 = true")
        if sdk and name == "ManagerScreen":
            src = src.replace("// FSR_BENCHMARK", "BenchmarkScreen.start(this, draftOptions);")
            src = src.replace("// FSR_AA_STATUS", "info = ggtusr.fsr3.FsrPack.statusKey();")
        if name in ("ManagerScreen", "EmbeddiumPage"):
            src = ui_source(src, *target.split("-"))
        if neo and name in ("EmbeddiumPage", "LegacySodiumMenuMixin"):
            src = legacy_sodium(src, "1.21.1")
            name = name.replace("EmbeddiumPage", "LegacySodiumPage")
        if name == "ShaderPauseMixin" and forge:
            src = src.replace("client.level", "client.f_91073_")
        if name == "NativeSwitchesMixin":
            if forge:
                src = src.replace("runTick(Z)V", "m_91383_(Z)V").replace(
                    "render(Lnet/minecraft/client/DeltaTracker;Z)V", "m_109093_(FJZ)V")
                src = src.replace("ClientLevel level;", "ClientLevel f_91073_;").replace("syncNativeSwitches(level", "syncNativeSwitches(f_91073_")
            elif fabric:
                src = src.replace("runTick(Z)V", "renderFrame(Z)V").replace(
                    "render(Lnet/minecraft/client/DeltaTracker;Z)V", "render()V")
        if name == "SodiumPage":
            src = src.replace("// NEO_ANNOTATION", "" if fabric else '@net.caffeinemc.mods.sodium.api.config.ConfigEntryPointForge("ggtu_sr_bridge")')
            if fabric:
                src = src.replace("ResourceLocation", "Identifier")
        (stage / (name + ".java")).write_text(src, "utf-8")
    if sdk:
        for path in (HERE / "fsr3").glob("*.java"):
            src = fsr_source(path.read_text("utf-8"), path.stem, *target.split("-"))
            (stage / path.name).write_text(src, "utf-8")
        if forge:
            for path in FRAMEGEN.glob("*.java"):
                (stage / path.name).write_bytes(path.read_bytes())
    original = ROOT / ("src/main/java/ggtusr" if fabric else "ports") / "IrisWorldDepth.java"
    src = original.read_text("utf-8-sig")
    guard = "if (!BridgePlatform.HAS_SR) return main;"
    if forge:
        src = runtime_names(src, "forge")
    else:
        src = src.replace("private static TextureTarget cropped;",
            "public static RenderTarget viraDepth;\n    private static TextureTarget cropped;")
        guard = "if (viraDepth != null) return viraDepth;\n        " + guard
    src = src.replace('if (!com.maxim.resolutionscaler.compat.VersionCompat.isModLoaded("super_resolution")) return main;', guard)
    (stage / "IrisWorldDepth.java").write_text(src, "utf-8")
    sr_mixin = ROOT / "src/main/java/ggtusr/mixin/SuperResolutionConfigMixin.java"
    (stage / sr_mixin.name).write_text(sr_mixin.read_text("utf-8-sig"), "utf-8")
    classes = stage / "classes"
    classes.mkdir()
    cp = [str(args.base)] + args.classpath_file.read_text("utf-8-sig").splitlines()
    params = ["--release", str(TARGETS[target]), "-encoding", "UTF-8", "-proc:none", "-cp", os.pathsep.join(cp),
              "-d", str(classes), *map(str, stage.glob("*.java"))]
    argfile = stage / "javac.args"
    argfile.write_text("\n".join('"'+p.replace("\\","/")+'"' for p in params), "utf-8")
    subprocess.run([args.javac, "@"+str(argfile)], check=True)
    with zipfile.ZipFile(args.base) as base:
        entries = {i: base.read(i) for i in base.namelist() if not i.endswith("/")}
    mixins = json.loads(entries["ggtu_sr_bridge.mixins.json"])
    mixins["minVersion"] = "0.8"
    mixins["client"].remove("GgtuConfigMixin")
    del entries["ggtusr/mixin/GgtuConfigMixin.class"]
    mixins["client"] += COMMON_MIXINS + (["EmbeddiumMenuMixin", "StencilAccess", "WorldStencilMixin"] if forge else [
        "ViraGateMixin", "ViraCaptureMixin", "SodiumOptionAccessor"])
    if neo:
        mixins["client"].append("LegacySodiumMenuMixin")
    if sdk:
        from fsr3.shaders import shaders
        entries.update(shaders(sdk))
        if forge:
            entries["assets/ggtu_sr_bridge/shaders/transmission.glsl"] = (FRAMEGEN / "transmission.glsl").read_bytes()
            mixins["client"] += ["TranslucentLayerMixin", "FrameDepthMixin", "FrameShaderMixin", "LegacyTextureMixin"]
        mixins["client"] += ["FsrWorldMixin", "FsrConfigMixin", "FsrViewAccess", "FsrLifetimeMixin", "FsrMotionMixin"]
        mixins["client"] += ["FsrPackLoadMixin", "FsrPackSourceMixin"]
        mixins["client"] += ["FsrOptionMixin", "FsrPropertiesMixin", "FsrProgramMixin"]
        mixins["client"] += ["BenchmarkConfigMixin", "BenchmarkProfileMixin"]
    entries["ggtu_sr_bridge.mixins.json"] = json.dumps(mixins, indent=2)
    if fabric:
        meta = json.loads(entries["fabric.mod.json"])
        assert meta["depends"]["minecraft"] == "=26.3"
        meta["version"] = VERSION
        meta["icon"] = ICON
        allow_upstream_fabric_updates(meta)
        meta["entrypoints"]["sodium:config_api_user"] = ["ggtusr.ui.SodiumPage"]
        entries["fabric.mod.json"] = json.dumps(meta, indent=2)
    else:
        name = "META-INF/" + ("mods.toml" if forge else "neoforge.mods.toml")
        meta = entries[name].decode()
        assert 'version="1.2.0"' in meta and f'versionRange="[{target.split("-")[0]}]"' in meta
        meta = meta.replace('version="1.2.0"', f'version="{version}"')
        meta = meta.replace('displayName=', f'logoFile="{ICON}"\ndisplayName=')
        meta = allow_upstream_forge_updates(meta, "super_resolution")
        meta = allow_upstream_forge_updates(meta, "resolutionscaler")
        meta = re.sub(r'(?m)^displayName=.*', 'displayName="GGTU Render Manager"', meta)
        entries[name] = meta
        entries["pack.mcmeta"] = json.dumps({"pack": {"pack_format": 15 if forge else 34, "description": "Upscaler settings"}})
    entries.pop("assets/ggtu_sr_bridge/icon.png", None)
    entries[ICON] = (ROOT / "src/main/resources" / ICON).read_bytes()
    for lang in ("en_us", "zh_cn"):
        entries[f"assets/ggtu_sr_bridge/lang/{lang}.json"] = (HERE / (lang+".json")).read_text("utf-8-sig")
    for f in classes.rglob("*.class"):
        entries[f.relative_to(classes).as_posix()] = f.read_bytes()
    out = ROOT / "releases" / f"ggtu-render-manager-{version}+mc{target}.jar"
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for path, data in entries.items():
            z.writestr(path, data)
    print(out)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("target", choices=TARGETS)
    parser.add_argument("--base", type=Path, required=True)
    parser.add_argument("--classpath-file", type=Path, required=True,
                        help="One dependency per line. On NeoForge put Sodium 0.6 before 0.8 to compile both settings APIs.")
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--fsr-sdk", type=Path, help="FidelityFX SDK v1.1.4 checkout for the Forge FSR3 preview")
    with tempfile.TemporaryDirectory() as tmp:
        build(parser.parse_args(), Path(tmp))
