"""Build against the two upstream release jars and the loader's runtime-mapped client jar."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parents[1]
VERSION = "1.2.0"
MS = "0.3.7-beta.1"
TARGETS = {"1.21.1-neoforge", "1.21.1-fabric", "1.21.11-fabric", "1.20.1-forge"}


def runtime_names(source, loader):
    # Member names from RenderTarget and its subclasses in the released runtime namespace.
    if loader == "neoforge":
        return source
    width, height, destroy = ("field_1482", "field_1481", "method_1238") if loader == "fabric" else (
        "f_83915_", "f_83916_", "m_83930_")
    source = source.replace(".width", "." + width).replace(".height", "." + height).replace(".destroyBuffers(", "." + destroy + "(")
    if loader == "fabric":
        source = source.replace("net.minecraft.client.Minecraft", "net.minecraft.class_310")
        for name, mapped in [("RenderTarget", "class_276"), ("TextureTarget", "class_6367")]:
            source = source.replace("com/mojang/blaze3d/pipeline/" + name, "net/minecraft/" + mapped)
            source = source.replace("com.mojang.blaze3d.pipeline." + name, "net.minecraft." + mapped)
            source = source.replace(name, mapped)
    return source


def toml(mc, loader, gg, sr):
    neo = loader == "neoforge"
    result = f'''modLoader="lowcodefml"
loaderVersion="{('[4,)' if neo else '[47,)')}"
license="All Rights Reserved"
[[mods]]
modId="ggtu_sr_bridge"
version="{VERSION}"
displayName="GGTU + Super Resolution Bridge"
description="First-person depth alignment and upscaler selection for GGTU frame generation."
'''
    if neo:
        result += '[[mixins]]\nconfig="ggtu_sr_bridge.mixins.json"\n'
    for mod, version in [("minecraft", mc), ("resolutionscaler", gg), ("super_resolution", sr)]:
        kind = 'type="required"' if neo else "mandatory=true"
        result += f'[[dependencies.ggtu_sr_bridge]]\nmodId="{mod}"\n{kind}\nversionRange="[{version}]"\nordering="NONE"\nside="CLIENT"\n'
    return result


def build(a, stage):
    inputs = json.loads((ROOT / "ports/upstream.json").read_text())[a.target]
    for key in ("gg", "sr", "mixinsquared"):
        path = getattr(a, key)
        with path.open("rb") as stream:
            digest = hashlib.file_digest(stream, "sha512").hexdigest()
        if digest != inputs[key]["sha512"]:
            raise ValueError(f"Unexpected {key} JAR for {a.target}: {path}")
    mc, loader = a.target.split("-")
    java = 17 if loader == "forge" else 21
    common = ROOT / "src/main"
    sources = []
    for src in (common / "java").rglob("*.java"):
        if src.name == "IrisWorldDepth.java":
            src = ROOT / "ports" / src.name
        body = runtime_names(src.read_text("utf-8-sig"), loader)
        body = body.replace("v26_3.", "v" + mc.replace(".", "_") + ".")
        source = stage / src.name
        source.write_text(body, "utf-8")
        sources.append(str(source))
    classes = stage / "classes"
    classes.mkdir()
    api = a.mixinsquared
    if loader != "fabric":
        api = stage / "common.jar"
        with zipfile.ZipFile(a.mixinsquared) as z:
            api.write_bytes(z.read(f"META-INF/jars/MixinSquared-{MS}.jar"))
    cp = os.pathsep.join(map(str, [a.gg, a.sr, api, a.mixin, a.minecraft]))
    subprocess.run([a.javac, "--release", str(java), "-encoding", "UTF-8", "-proc:none", "-cp", cp, "-d", str(classes), *sources], check=True)
    gg = inputs["gg"]["version"]
    sr = inputs["sr"]["version"]
    mixins = json.loads((common / "resources/ggtu_sr_bridge.mixins.json").read_text())
    mixins["compatibilityLevel"] = f"JAVA_{java}"
    nested = f"META-INF/jars/mixinsquared-{loader}-{MS}.jar"
    jar = a.output / f"ggtu-sr-bridge-{VERSION}+mc{mc}-{loader}.jar"
    a.output.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(jar, "w", zipfile.ZIP_DEFLATED) as z:
        manifest = "Manifest-Version: 1.0\r\n"
        if loader == "forge":
            manifest += "MixinConfigs: ggtu_sr_bridge.mixins.json\r\n"
        z.writestr("META-INF/MANIFEST.MF", manifest + "\r\n")
        z.writestr("ggtu_sr_bridge.mixins.json", json.dumps(mixins, indent=2))
        z.write(common / "resources/LICENSE-MixinSquared.txt", "LICENSE-MixinSquared.txt")
        z.write(a.mixinsquared, nested)
        for c in classes.rglob("*.class"):
            z.write(c, c.relative_to(classes))
        if loader == "fabric":
            meta = json.loads((common / "resources/fabric.mod.json").read_text())
            meta.update(version=VERSION, jars=[{"file": nested}])
            meta["depends"].update(minecraft="=" + mc, java=f">={java}", fabricloader=">=0.19.0",
                                   resolutionscaler="=" + gg, super_resolution="=" + sr)
            z.writestr("fabric.mod.json", json.dumps(meta, indent=2))
        else:
            name = "neoforge.mods.toml" if loader == "neoforge" else "mods.toml"
            z.writestr("META-INF/" + name, toml(mc, loader, gg, sr))
            z.writestr("META-INF/services/com.bawnorton.mixinsquared.api.MixinCanceller", "ggtusr.PresentationCanceller\n")
            dep = {"identifier": {"group": "com.github.bawnorton.mixinsquared", "artifact": "mixinsquared-" + loader},
                   "version": {"range": f"[{MS},)", "artifactVersion": MS}, "path": nested}
            z.writestr("META-INF/jarjar/metadata.json", json.dumps({"jars": [dep]}, indent=2))
    print(jar)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("target", choices=sorted(TARGETS))
    for opt in ("gg", "sr", "mixin", "mixinsquared", "minecraft"):
        parser.add_argument("--" + opt, required=True, type=Path)
    parser.add_argument("--javac", default="javac")
    parser.add_argument("--output", type=Path, default=ROOT / "releases")
    with tempfile.TemporaryDirectory() as directory:
        build(parser.parse_args(), Path(directory))

