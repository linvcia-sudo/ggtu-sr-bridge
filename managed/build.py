"""Build the managed edition from its matching first-person bridge and runtime classpath."""
import argparse
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
VERSION = "1.6.3"
ICON = "assets/ggtu_sr_bridge/icon.png"
TARGETS = {"1.20.1-forge": 17, "1.21.1-neoforge": 21, "26.3-fabric": 25}


def allow_upstream_fabric_updates(meta):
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
    return prefix + found + block + boundary + tail


def build(args, stage):
    target = args.target
    forge = target.endswith("-forge")
    fabric = target.endswith("-fabric")
    files = ["Provider", "BridgePlatform", "NativeSwitchesMixin"]
    files += ["EmbeddiumMenuMixin", "EmbeddiumPage"] if forge else [
        "ViraCaptureMixin", "ViraSupport", "ViraGateMixin", "SodiumOptionAccessor", "SodiumPage"]
    for name in files:
        folder = HERE / "platform" / target.split("-")[1] if name == "BridgePlatform" else HERE
        src = (folder / (name + ".java")).read_text("utf-8-sig")
        if name == "NativeSwitchesMixin":
            if forge:
                src = src.replace("runTick(Z)V", "m_91383_(Z)V").replace(
                    "render(Lnet/minecraft/client/DeltaTracker;Z)V", "m_109093_(FJZ)V")
                src = src.replace("ClientLevel level;", "ClientLevel f_91073_;").replace("if (level !=", "if (f_91073_ !=")
            elif fabric:
                src = src.replace("runTick(Z)V", "renderFrame(Z)V").replace(
                    "render(Lnet/minecraft/client/DeltaTracker;Z)V", "render()V")
        if name == "SodiumPage":
            src = src.replace("// NEO_ANNOTATION", "" if fabric else '@net.caffeinemc.mods.sodium.api.config.ConfigEntryPointForge("ggtu_sr_bridge")')
            if fabric:
                src = src.replace("ResourceLocation", "Identifier")
        (stage / (name + ".java")).write_text(src, "utf-8")
    if not forge:
        original = ROOT / ("src/main/java/ggtusr" if fabric else "ports") / "IrisWorldDepth.java"
        src = original.read_text("utf-8-sig").replace("private static TextureTarget cropped;",
            "public static RenderTarget viraDepth;\n    private static TextureTarget cropped;")
        src = src.replace("forCapture(RenderTarget main) {", "forCapture(RenderTarget main) {\n        if (viraDepth != null) return viraDepth;\n        if (!BridgePlatform.HAS_SR) return main;")
        (stage / "IrisWorldDepth.java").write_text(src, "utf-8")
        # Link the frame generation compatibility mixin only when SR is present.
        sr_mixin = ROOT / "src/main/java/ggtusr/mixin/SuperResolutionConfigMixin.java"
        src = sr_mixin.read_text("utf-8-sig").replace("@Mixin(value = SuperResolutionConfig.class",
            '@org.spongepowered.asm.mixin.Pseudo\n@Mixin(targets = "io.homo.superresolution.common.config.SuperResolutionConfig"')
        (stage / sr_mixin.name).write_text(src, "utf-8")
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
    mixins["client"] += ["NativeSwitchesMixin"] + (["EmbeddiumMenuMixin"] if forge else [
        "ViraGateMixin", "ViraCaptureMixin", "SodiumOptionAccessor"])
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
        meta = meta.replace('version="1.2.0"', f'version="{VERSION}"')
        meta = meta.replace('displayName=', f'logoFile="{ICON}"\ndisplayName=')
        meta = allow_upstream_forge_updates(meta, "super_resolution")
        meta = allow_upstream_forge_updates(meta, "resolutionscaler")
        if not forge:
            meta = meta.replace('modId="super_resolution"\ntype="required"', 'modId="super_resolution"\ntype="optional"')
        entries[name] = meta
        entries["pack.mcmeta"] = json.dumps({"pack": {"pack_format": 15 if forge else 34, "description": "Upscaler settings"}})
    entries[ICON] = (ROOT / "src/main/resources" / ICON).read_bytes()
    for lang in ("en_us", "zh_cn"):
        entries[f"assets/ggtu_sr_bridge/lang/{lang}.json"] = (HERE / (lang+".json")).read_text("utf-8-sig")
    for f in classes.rglob("*.class"):
        entries[f.relative_to(classes).as_posix()] = f.read_bytes()
    out = ROOT / "releases" / f"ggtu-sr-bridge-{VERSION}+mc{target}.jar"
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
        for path, data in entries.items():
            z.writestr(path, data)
    print(out)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("target", choices=TARGETS)
    parser.add_argument("--base", type=Path, required=True)
    parser.add_argument("--classpath-file", type=Path, required=True, help="One compile-time dependency per line")
    parser.add_argument("--javac", default="javac")
    with tempfile.TemporaryDirectory() as tmp:
        build(parser.parse_args(), Path(tmp))
