"""Check only the Forge preview. Optionally exercise its actual shaders on a local GPU."""
import json
import os
import subprocess
import sys
import tempfile
from pathlib import Path
from zipfile import ZipFile
from build import FSR_VERSION, HERE, ROOT
from test_release import check_jar, compile_fixtures
from fsr3.shaders import PASSES, PREFIX


def main():
    if not __debug__:
        raise RuntimeError('Assertions are required')
    target = "1.20.1-forge"
    jar = ROOT / "releases" / f"ggtu-render-manager-{FSR_VERSION}+mc{target}.jar"
    check_jar(jar, target, FSR_VERSION)
    with ZipFile(jar) as archive:
        assert "META-INF/LICENSE-FidelityFX.txt" in archive.namelist()
        mixins = json.loads(archive.read("ggtu_sr_bridge.mixins.json"))["client"]
        assert {"FsrPackLoadMixin", "FsrPackSourceMixin", "FsrConfigMixin", "FsrWorldMixin",
                "FsrLifetimeMixin", "LegacyTextureMixin", "FrameDepthMixin", "FrameShaderMixin"}.issubset(mixins)
        assert {"FsrOptionMixin", "FsrPropertiesMixin", "FsrProgramMixin", "BenchmarkConfigMixin",
                "BenchmarkProfileMixin"}.issubset(mixins)
        assert b"historyFast(params.iPxHrPos" in archive.read(PREFIX + "accumulate.comp")
        assert b"BenchmarkScreen" in archive.read("ggtusr/ui/ManagerScreen.class")
        for name in (*PASSES, "motion", "depth_check"):
            src = archive.read(PREFIX + name + ".comp")
            assert b"#version 450 core" in src and b"#include " not in src
        assert not any(path.startswith("bridgeqa/") for path in archive.namelist())

    for sr in (False, True):
        with tempfile.TemporaryDirectory() as tmp:
            compile_fixtures(Path(tmp), jar, sr, False)
            cp = os.pathsep.join((tmp, str(jar)))
            subprocess.run(["javac", "-proc:none", "-cp", cp, "-d", tmp,
                            HERE / "tests/FsrProviderTest.java", HERE / "tests/ShaderOptionsTest.java"], check=True)
            for test in ("ProviderTest", "FsrProviderTest", "fsr3.ShaderOptionsTest"):
                subprocess.run(["java", "-ea", "-Xverify:all", f"-Dsr={str(sr).lower()}",
                                "-cp", cp, "ggtusr." + test], cwd=tmp, check=True)
            print(target, "with SR" if sr else "without SR", "passed")

    if len(sys.argv) == 2:
        with tempfile.TemporaryDirectory() as tmp:
            cp = os.pathsep.join([tmp, str(jar), *Path(sys.argv[1]).read_text("utf-8-sig").splitlines()])
            subprocess.run(["javac", "-proc:none", "-cp", cp, "-d", tmp,
                            HERE / "tests/FsrGpuTest.java", HERE / "tests/FrameShaderTest.java"], check=True)
            subprocess.run(["java", "-ea", "-cp", cp, "ggtusr.fsr3.FsrGpuTest"], check=True)


if __name__ == '__main__':
    main()
