"""Select GGTU interpolation hooks for each rendering backend and runtime namespace."""
from pathlib import Path

ROOT = Path(__file__).parent / "framegen"
TRANSMISSION = "assets/ggtu_sr_bridge/shaders/transmission.glsl"


def stage_framegen(stage, mc, loader):
    legacy = mc in ("1.20.1", "1.21.1")
    pearl = mc == "26.3"
    layer = "TranslucentLayerMixin" if legacy else "PearlLayerMixin" if pearl else "GroupedLayerMixin"
    shader = "FrameShaderMixin" if legacy else "ManagedShaderMixin"
    backend = "LegacyCopy" if legacy else "PearlCopy" if pearl else "ModernCopy"
    mixins = ["FrameBeginMixin", "FrameDepthMixin", layer, shader]
    if legacy:
        mixins.append("LegacyTextureMixin")
    elif not pearl:
        mixins.append("ModernTextureMixin")
    mappings = {}
    if loader == "forge":
        mappings = {"getInstance": "m_91087_", "target.width": "target.f_83915_", "target.height": "target.f_83916_",
                    "renderSectionLayer": "m_172993_", "translucent()": "m_110466_()"}
    elif loader == "fabric" and mc.startswith("1."):
        mappings = {
            "net.minecraft.client.Minecraft": "net.minecraft.class_310",
            "Minecraft.getInstance()": "class_310.method_1551()",
            "target.width": "target.field_1482", "target.height": "target.field_1481",
            "net.minecraft.client.renderer.LevelRenderer": "net.minecraft.class_761",
            "LevelRenderer.class": "class_761.class",
            "net.minecraft.client.renderer.RenderType": "net.minecraft.class_1921",
            "RenderType": "class_1921", "translucent()": "method_23583()",
            "renderSectionLayer": "method_3251", "com.mojang.blaze3d.vertex.PoseStack": "net.minecraft.class_4587",
            "PoseStack": "class_4587",
            "net.minecraft.client.renderer.ShaderManager": "net.minecraft.class_10151",
            "ShaderManager.class": "class_10151.class", "loadShader": "method_62939",
            "net.minecraft.resources.Identifier": "net.minecraft.class_2960", "Identifier id": "class_2960 id",
            "net.minecraft.server.packs.resources.Resource": "net.minecraft.class_3298", "Resource resource": "class_3298 resource",
            "net/minecraft/client/renderer/chunk/ChunkSectionLayerGroup": "net/minecraft/class_11531",
            "TRANSLUCENT:": "field_61023:", "lambda$addMainPass$0": "method_62214",
        }
    for name in [*mixins, backend, "OpaqueDepth", "HudShaders"]:
        src = (ROOT / (name + ".java")).read_text("utf-8-sig")
        if name == "TranslucentLayerMixin" and mc == "1.20.1":
            src = src.replace("RenderType layer,", "RenderType layer, PoseStack stack,").replace("Matrix4f view, ", "")
        elif name == "ManagedShaderMixin" and pearl:
            src = src.replace("com.mojang.blaze3d.shaders", "com.mojang.renderpearl.api.pipeline")
            src = src.replace("Map<?, ?> resources, ", "")
        if name == "OpaqueDepth":
            src = src.replace("FrameCopy.", backend + ".")
        if name in (layer, shader, "OpaqueDepth"):
            for token, mapped in mappings.items():
                src = src.replace(token, mapped)
        (stage / (name + ".java")).write_text(src, "utf-8")
    return mixins
