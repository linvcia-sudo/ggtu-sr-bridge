# GGTU Render Manager · GGTU 渲染管理

Minecraft 客户端模组，原名 GGTU + Super Resolution Bridge。搭配 GGTU 使用，按光影状态切换世界超分辨率。**Super Resolution（SR）可选。** 补帧始终由 GGTU 单独控制。

## 安装

1. 安装与当前实例匹配的 [GGTU](https://modrinth.com/mod/ggtu) 和它所需的依赖。Forge 1.20.1 还需要 [Mixin Args](https://www.curseforge.com/minecraft/mc-mods/mixin-args/files/all?gameVersionTypeId=1&page=1&pageSize=20)。
2. 从 [Releases](https://github.com/linvcia-sudo/ggtu-sr-bridge/releases) 下载对应的 `ggtu-render-manager-*.jar`，放进 `mods`。升级时移除旧版 `ggtu-sr-bridge-*.jar`。两个文件使用相同的内部 ID `ggtu_sr_bridge`，不能同时安装。
3. 如需 SR 超分，可另装 [Super Resolution](https://modrinth.com/mod/superresolution)。只用 GGTU 超分或补帧时可以跳过这一步。

| Minecraft | 加载器 | Java |
| --- | --- | --- |
| 1.20.1 | Fabric、Forge | 17 |
| 1.21.1 | Fabric、NeoForge | 21 |
| 1.21.11 | Fabric | 21 |
| 26.2、26.3 | Fabric（OpenGL） | 25 |

26.2 和 26.3 使用 Fabric Loader 0.19.5 或更新版本。

## 设置

打开 **视频设置 → GGTU 渲染管理**。在 Embeddium 或旧版 Sodium 里再点「打开渲染管理」。选择来源后点「应用」，按 Esc 或点「取消」会放弃本次修改。页面上的「当前生效」显示正在使用的来源。

| 选择 | 开启光影时 |
| --- | --- |
| 自动 | 优先使用支持当前光影的 SR，其次是可用的 Vira，最后是 GGTU |
| GGTU / Super Resolution / Vira | 只用指定来源。列表仅显示当前版本可用且已安装的选项。手动指定 SR 时，由 SR 判断光影兼容性 |
| 关闭超分 | 始终使用原生分辨率，重载光影也不会重新打开超分 |

**没有启用光影时，所有来源都暂停超分。** 重新开启光影后按之前的选择恢复。只想补帧时，在管理器里关闭「启用超分辨率」并应用，再到 GGTU 设置补帧。

如果在 GGTU 或 SR 原设置页关闭受管理的超分，游戏会提示去管理器关闭。原设置页仍可调整算法、预设和锐度。旧配置继续使用 `config/ggtu-sr-provider.txt`，可选值为 `AUTO`、`GGTU`、`SR`、`VIRA`、`OFF`，移除对应模组后不可用的来源按自动模式处理。

## 透过玻璃和半透明界面看世界

从 1.7.1 起，所有版本会自动处理 GGTU 补帧中的两类抖动。质量模式在绘制半透明地形前保存背景深度，避免贴近玻璃时把远景按玻璃的距离移动。质量和简单模式都会识别半透明界面，保留文字和边框的位置，让透出的场景跟随镜头移动。无需安装 SR 或启用超分。

修复只在运行时生效。遇到无法识别的 GGTU 着色器布局时保留原来的着色器。光影中的折射、反射和动态模糊仍可能影响透过玻璃看到的画面。

## Forge 1.20.1 的地形兼容

某些模组（例如 LDLib）会为 Minecraft 主渲染目标启用模板缓冲。GGTU 切换至缩小的世界渲染目标时，Oculus 可能把新的深度纹理和旧的模板纹理挂到同一帧缓冲上，导致地形消失且日志重复报告 `GL_INVALID_FRAMEBUFFER_OPERATION`。管理器在 GGTU 创建目标时匹配主目标的模板设置。这项修复无需安装 SR，也无需移除 LDLib。

## 构建

- `managed/fabric_ports.py --help` 列出 1.20.1、1.21.1、1.21.11 和 26.2 的 Fabric 构建参数。编译须提供目标版本的运行命名空间 Minecraft 客户端、加载器库和客户端渲染依赖。classpath 文件每行一个 JAR。
- `managed/build.py --help` 列出 1.20.1 Forge、1.21.1 NeoForge 和 26.3 Fabric 的构建参数。这些构建需要基础桥接包。Forge 和 NeoForge 基础包由 `ports/build.py` 生成，26.3 基础包由 `build.ps1` 生成。
- 1.21.1 的 Fabric 和 NeoForge 构建都兼容两代 Sodium 设置接口。编译时把 Sodium 0.6 放在 0.8 前面，游戏里只装一个匹配的版本。
- [上游构件清单](ports/upstream.json) 记录构建用的模组版本和 SHA-512，安装时按实际运行兼容性选择上游小版本。
- 构建全部版本后，用 Python 3.11+ 和 JDK 25 运行 `python managed/test_release.py`。它检查 JAR 元数据，并用模拟的外部接口测试实际打包的超分切换逻辑。帧缓冲和界面效果需要进入游戏验证。
- 在支持 OpenGL 4.5 的机器上，用 `python managed/test_framegen.py <上游模组目录> <classpath文件>` 编译各版本的三段补帧着色器并测试半透明面板。目录内的 GGTU 文件名与上游清单一致，classpath 文件需包含 LWJGL、GLFW、OpenGL 及本机原生库。
