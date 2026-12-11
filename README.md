# GGTU + Super Resolution Bridge

Minecraft 客户端桥接模组，可搭配 Super Resolution 超分辨率和 GGTU 补帧。在 Sodium 或 Embeddium 的视频设置中可以选择超分来源。

## 安装

从 [Releases](https://github.com/linvcia-sudo/ggtu-sr-bridge/releases) 下载与实例匹配的 JAR，放进 `mods` 并移除旧桥接包。另行安装适合该实例的 [GGTU](https://modrinth.com/mod/ggtu) 和 [Super Resolution](https://modrinth.com/mod/superresolution)。

| Minecraft | 加载器 | Java |
| --- | --- | --- |
| 1.20.1 | Fabric、Forge | 17 |
| 1.21.1 | Fabric、NeoForge | 21 |
| 1.21.11 | Fabric | 21 |
| 26.2、26.3 | Fabric（OpenGL） | 25 |

1.20.1 Forge 还需安装 [Mixin Args](https://www.curseforge.com/minecraft/mc-mods/mixin-args/files/all?gameVersionTypeId=1&page=1&pageSize=20)。26.2 和 26.3 使用 Fabric Loader 0.19.5 或更新版本。

## 构建

- `managed/fabric_ports.py --help` 列出 1.20.1、1.21.1、1.21.11 和 26.2 的 Fabric 构建参数。编译须提供目标版本的运行命名空间 Minecraft 客户端、加载器库和客户端渲染依赖。classpath 文件每行一个 JAR。
- `managed/build.py --help` 列出 1.20.1 Forge、1.21.1 NeoForge 和 26.3 Fabric 的构建参数。这些构建需要基础桥接包。Forge 和 NeoForge 基础包由 `ports/build.py` 生成，26.3 基础包由 `build.ps1` 生成。
- [上游构件清单](ports/upstream.json) 记录构建用的模组版本和 SHA-512，安装时按实际运行兼容性选择上游小版本。
