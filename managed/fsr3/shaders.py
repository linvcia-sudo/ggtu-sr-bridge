"""Translate AMD FidelityFX SDK v1.1.4 Vulkan GLSL to desktop OpenGL at build time."""
from pathlib import Path
import re

PASSES = ("prepare_inputs", "shading_change_pyramid", "shading_change",
          "prepare_reactivity", "luma_instability", "accumulate")
PREFIX = "assets/ggtu_sr_bridge/fsr3/"
OPTIONS = """#version 450 core
#define FFX_GPU 1
#define FFX_GLSL 1
#define FFX_HALF 0
#define FFX_SPD_NO_WAVE_OPERATIONS 1
#define FFX_FSR3UPSCALER_OPTION_LOW_RESOLUTION_MOTION_VECTORS 1
#define FFX_FSR3UPSCALER_OPTION_JITTERED_MOTION_VECTORS 0
#define FFX_FSR3UPSCALER_OPTION_INVERTED_DEPTH 0
#define FFX_FSR3UPSCALER_OPTION_HDR_COLOR_INPUT 0
#define FFX_FSR3UPSCALER_OPTION_APPLY_SHARPENING 0
#define FFX_FSR3UPSCALER_OPTION_REPROJECT_USE_LANCZOS_TYPE 0
#define FFX_FSR3UPSCALER_OPTION_UPSAMPLE_USE_LANCZOS_TYPE 2
"""


def shaders(root):
    gpu = root / "sdk/include/FidelityFX/gpu"
    passes = root / "sdk/src/backends/vk/shaders/fsr3upscaler"

    def expand(path):
        def include(match):
            name = match[1]
            if name in ("ffx_core_cpu.h", "ffx_core_hlsl.h"):
                return ""
            local = path.parent / name
            return expand(local if local.is_file() else gpu / name)
        return re.sub(r'(?m)^[ \t]*#include "([^"]+)".*$', include, path.read_text("utf-8-sig"))

    yield "META-INF/LICENSE-FidelityFX.txt", (root / "LICENSE.txt").read_bytes()
    for name in PASSES:
        src = expand(passes / f"ffx_fsr3upscaler_{name}_pass.glsl")
        src = re.sub(r"(?m)^#version 450.*$", OPTIONS, src)
        src = re.sub(r"(?m)^#extension GL_(GOOGLE_include|EXT_samplerless|EXT_shader_image_load).*", "", src)
        src = re.sub(r"(?m)^layout .*uniform sampler s_.*", "", src)
        src = src.replace("set = 0, ", "").replace("uniform texture2D", "uniform sampler2D")
        src = src.replace("uniform utexture2D", "uniform usampler2D")
        src = re.sub(r"sampler2D\((\w+), s_LinearClamp\)", r"\1", src)
        # OpenGL has separate texture, image and uniform buffer namespaces.
        first = int(re.search(r"#define FSR3UPSCALER_BIND_UAV_\w+\s+(\d+)", src)[1])
        src = re.sub(r"(#define FSR3UPSCALER_BIND_UAV_\w+\s+)(\d+)",
                     lambda m: m[1] + str(int(m[2]) - first), src)
        for cb, index in (("FSR3UPSCALER", 0), ("SPD", 1)):
            src = re.sub(r"(#define FSR3UPSCALER_BIND_CB_" + cb + r"\s+)\d+", rf"\g<1>{index}", src)
        src = src.replace("/* app controlled format */", ", rgba8")
        src = src.replace("#extension GL_EXT_shader_explicit_arithmetic_types : require", "")
        # The SDR adapter has no variable exposure or separate transparency
        # attachment. These were constant 1x1 dummy texture lookups.
        src = src.replace("texelFetch(r_input_exposure, FfxInt32x2(0, 0), 0).x", "1.0")
        src = src.replace("textureLod(r_transparency_and_composition_mask, fUV, 0.0).x", "0.0")
        if name == "accumulate":
            original = "HistorySample(params.fReprojectedHrUv, PreviousFrameUpscaleSize())"
            hook = "void ReprojectHistoryColor("
            if src.count(original) != 1 or src.count(hook) != 1:
                raise ValueError("Unexpected FidelityFX reprojection code")
            fast = Path(__file__).with_name("history.glsl").read_text("utf8")
            src = src.replace(hook, fast + "\n" + hook)
            src = src.replace(original, "historyFast(params.iPxHrPos, params.fMotionVector, PreviousFrameUpscaleSize())")
        if name == "prepare_inputs":
            # In the SDR permutation exposure is fixed at one. The only
            # remaining consumer of luma SPD needs its first 2x2 depth mean.
            # Preserve the intermediate R16F rounding inside each 8x8 tile.
            store = "StoreFarthestDepth(iPxPos, fFarthestDepthInMeters);"
            main = "PrepareInputs(FfxInt32x2(gl_GlobalInvocationID.xy));"
            if src.count(store) != 1 or src.count(main) != 1:
                raise ValueError("Unexpected FidelityFX prepare pass")
            src = src.replace("void PrepareInputs(", "shared float farTile[64];\nvoid PrepareInputs(")
            src = src.replace(store, "farTile[gl_LocalInvocationIndex] = "
                              "unpackHalf2x16(packHalf2x16(vec2(fFarthestDepthInMeters,0))).x;")
            src = src.replace(main, """ivec2 p = ivec2(gl_GlobalInvocationID.xy);
    if (all(lessThan(p, RenderSize()))) PrepareInputs(p);
    barrier();
    if (all(equal(p & 1, ivec2(0))) && all(lessThan(p + 1, RenderSize()))) {
        uint i = gl_LocalInvocationIndex;
        float d = (farTile[i] + farTile[i+1] + farTile[i+8] + farTile[i+9]) * 0.25;
        StoreFarthestDepth(p / 2, d);
    }""")
        if name in ("prepare_reactivity", "luma_instability", "accumulate"):
            # Do not let padded invocations splat depth or locks into visible pixels.
            size = "UpscaleSize" if name == "accumulate" else "RenderSize"
            src, count = re.subn(r"void main\(\)\s*\{", "void main() {\n"
                                 f"    if (any(greaterThanEqual(ivec2(gl_GlobalInvocationID.xy), {size}()))) return;", src)
            if count != 1:
                raise ValueError(f"Unexpected SDK entry point in {name}")
        if name == "shading_change" and "s_MipLevelsToUse = 3;" not in src:
            raise ValueError("Unexpected FidelityFX shading change mip count")
        # The pack's final pass is display encoded. Accumulate in linear light.
        src = src.replace("FfxFloat32x4(fColor, 1.0)", "vec4(sqrt(max(fColor, vec3(0))), 1.0)")
        yield PREFIX + name + ".comp", src
    for shader in ("motion.comp", "depth_check.comp"):
        yield PREFIX + shader, Path(__file__).with_name(shader).read_text("utf8")
