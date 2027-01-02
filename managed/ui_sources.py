"""Runtime names for the management screen and legacy options button."""
import re


# Render target, client lifetime and camera members used only by the FSR preview.
# Apply after mapping inherited Screen names (Screen.width != RenderTarget.width).
def fsr_source(src, name, mc, loader):
    if name == "BenchmarkScreen":
        src = ui_source(src, mc, loader)
    if loader == "forge":
        return src
    members = {
        "m_91087_": "getInstance", "m_91385_": "getMainRenderTarget", "f_91073_": "level",
        "m_91288_": "getCameraEntity", "m_20185_": "getX", "m_20186_": "getY", "m_20189_": "getZ",
        "m_146908_": "getYRot", "m_146909_": "getXRot", "f_83915_": "width", "f_83916_": "height",
        "m_91390_": "isWindowActive", "f_91066_": "options", "m_231817_": "enableVsync",
        "m_231551_": "get", "m_91268_": "getWindow", "m_85409_": "updateVsync",
        "m_91265_": "getOverlay", "m_7861_": "removed", "m_237110_": "translatable",
        "m_237113_": "literal", "m_92834_": "plainSubstrByWidth", "m_91383_": "runTick",
        "m_91275_": "getFramerateLimit",
    }
    return re.sub(r"\b[mf]_\d+_\b", lambda match: members[match[0]], src)


def legacy_sodium(src, mc):
    src = src.replace("EmbeddiumPage", "LegacySodiumPage")
    if mc == "1.21.1":
        src = src.replace("me.jellysquid.mods.sodium", "net.caffeinemc.mods.sodium")
        src = src.replace("me/jellysquid/mods/sodium", "net/caffeinemc/mods/sodium")
    return src


def fabric_legacy_mixin(src):
    return (src.replace("net.minecraft.client.gui.screens.Screen", "net.minecraft.class_437")
            .replace("((Screen)(Object)this).width", "((class_437)(Object)this).field_22789")
            .replace("net.minecraft.network.chat.Component", "net.minecraft.class_2561")
            .replace("Lnet/minecraft/network/chat/Component;", "Lnet/minecraft/class_2561;")
            .replace("Component.literal(", "class_2561.method_43470("))


def ui_source(src, mc, loader):
    fabric = loader == "fabric" and not mc.startswith("26.")
    forge = loader == "forge"
    if mc.startswith("26.") or mc == "1.21.11":
        src = src.replace("mouseClicked(double x, double y, int button) {",
            "mouseClicked(net.minecraft.client.input.MouseButtonEvent event, boolean twice) {\n"
            "        double x = event.x(), y = event.y(); int button = event.button();")
        src = src.replace("keyPressed(int key, int scan, int mods) {",
            "keyPressed(net.minecraft.client.input.KeyEvent event) {\n        int key = event.key();")
        src = src.replace("super.keyPressed(key, scan, mods)", "super.keyPressed(event)")
    if mc.startswith("26."):
        return (src.replace("GuiGraphics", "GuiGraphicsExtractor").replace("void render(", "void extractRenderState(")
                .replace("g.drawString(", "g.text(").replace("getInstance().screen", "getInstance().gui.screen()")
                .replace("client.getToasts()", "client.gui.toastManager()")
                .replace("SystemToast.multiline(client, ", "new SystemToast("))
    if not (fabric or forge):
        return src
    if mc == "1.20.1":
        src = src.replace("new SystemToast.SystemToastId()", "SystemToast.SystemToastIds.TUTORIAL_HINT")
    if fabric:
        for name, cls in {
            "client.Minecraft": "class_310", "client.gui.GuiGraphics": "class_332",
            "client.gui.screens.Screen": "class_437", "client.gui.components.toasts.SystemToast": "class_370",
            "network.chat.Component": "class_2561", "client.input.KeyEvent": "class_11908",
            "client.input.MouseButtonEvent": "class_11909"
        }.items():
            src = src.replace("net.minecraft." + name, "net.minecraft." + cls)
            src = re.sub(r"\b" + name.split(".")[-1] + r"\b", cls, src)
        src = src.replace("class_370.SystemToastIds.TUTORIAL_HINT", "class_370.class_371.field_2218")
        src = src.replace("class_370.SystemToastId", "class_370.class_9037")
        src = src.replace("event.x()", "event.comp_4798()").replace("event.y()", "event.comp_4799()")
        src = src.replace("event.button()", "event.method_74245()").replace("event.key()", "event.comp_4795()")
    # Names common to the mapped Screen and inherited GuiEventListener.
    for member, intermediary, srg in [
        ("getInstance", "method_1551", "m_91087_"), ("screen", "field_1755", "f_91080_"),
        ("getToasts", "method_1566", "m_91300_"), ("addToast", "method_1999", "m_94922_"),
        ("multiline", "method_29047", "m_94847_"), ("translatable", "method_43471", "m_237115_"),
        ("onClose", "method_25419", "m_7379_"), ("render", "method_25394", "m_88315_"),
        ("mouseClicked", "method_25402", "m_6375_"), ("keyPressed", "method_25404", "m_7933_"),
        ("width", "field_22789", "f_96543_"), ("height", "field_22790", "f_96544_"),
        ("fill", "method_25294", "m_280509_"), ("font", "field_22793", "f_96547_"),
    ]:
        if member == "font":
            src = src.replace("font.field_22789(", "font.method_27525(").replace("font.f_96543_(", "font.m_92852_(")
            src = src.replace("font.split(", "font.method_1728(" if fabric else "font.m_92923_(")
            if "ControlElement" in src: continue
        suffix = r"(?=\()" if member == "render" else r"\b"
        src = re.sub(r"\b" + member + suffix, intermediary if fabric else srg, src)
    src = src.replace("g.drawString(field_22793, line,", "g.method_51430(field_22793, line,")
    src = src.replace("g.drawString(f_96547_, line,", "g.m_280649_(f_96547_, line,")
    return src.replace("g.drawString(", "g.method_51439(" if fabric else "g.m_280614_(")
