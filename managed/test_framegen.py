"""Compile all three GGTU shader passes and exercise translucent HUD recovery on a GPU."""
import argparse
import json
import os
from pathlib import Path
import subprocess
import tempfile

from build import HERE, ROOT, VERSION


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("upstream", type=Path, help="Directory with the GGTU build inputs")
    parser.add_argument("classpath", type=Path, help="One JAR per line, including LWJGL, GLFW, GL and natives")
    args = parser.parse_args()
    libs = [s for s in args.classpath.read_text("utf-8-sig").splitlines() if Path(s).name.startswith("lwjgl")]
    targets = json.loads((ROOT / "ports/upstream.json").read_text("utf-8"))
    with tempfile.TemporaryDirectory() as tmp:
        for i, (target, record) in enumerate(targets.items()):
            manager = ROOT / "releases" / f"ggtu-render-manager-{VERSION}+mc{target}.jar"
            upstream = args.upstream / record["gg"]["file"]
            cp = os.pathsep.join([tmp, str(manager), str(upstream), *libs])
            if i == 0:
                subprocess.run(["javac", "-proc:none", "-cp", cp, "-d", tmp,
                                HERE / "tests/FrameShaderTest.java"], check=True)
            print(target, flush=True)
            subprocess.run(["java", "-ea", "-cp", cp, "ggtusr.framegen.FrameShaderTest"], check=True)


if __name__ == "__main__":
    main()
