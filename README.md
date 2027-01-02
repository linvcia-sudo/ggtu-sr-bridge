# GGTU Render Manager · GGTU 渲染管理

Minecraft 客户端模组，原名 GGTU + Super Resolution Bridge。搭配 GGTU 使用，按光影状态切换世界超分辨率。**Super Resolution（SR）可选。** 补帧始终由 GGTU 单独控制。

## Forge 1.20.1 · FSR 3.1 测试版

用 [1.8.0-alpha.5](https://github.com/linvcia-sudo/ggtu-sr-bridge/releases/tag/v1.8.0-alpha.5) 替换旧的渲染管理或 Bridge JAR，保留 GGTU 和它的依赖。

**半透明补帧修复随 GGTU 补帧自动生效**，无需开启 FSR 或安装 SR。质量模式在绘制半透明方块前保存一份深度，按玻璃后景物的距离计算补帧位移。质量和简易模式都会尝试识别半透明 HUD 底色，让面板后的场景继续移动。简易模式只在同一面板内混合。强折射、玻璃花纹、多层透明物体和复杂渐变 UI 仍可能出现重影或局部跳动。

如需 FSR，进入世界开启光影，在 **视频设置 → GGTU 渲染管理** 下方单独打开 **FSR 3.1**，选好预设后点击「应用」。上一版已选 FSR3 的玩家会保留开启状态。

- **质量预设** 控制世界渲染宽高相对输出尺寸的比例。原生抗锯齿 100%，质量约 67%，平衡约 59%，性能 50%，超级性能约 33%。默认质量。HUD 保持原分辨率。
- **锐度** 可独立调整 0–100，默认 30。FSR 使用完整的横向和纵向采样范围。地砖接缝、提灯边框和锁链等细节在相邻帧中可能采到边缘两侧的不同颜色。管理器会检查周围 3×3 像素的颜色范围，减少误判。物体移开后，旧颜色超出当前范围时会加快更新。
- **远景防闪烁** 默认开启。慢速转头或移动时保留更多历史细节，并按深度和运动稳定远处斜视地面的密集条纹。额外使用一张内部渲染尺寸的 RGBA16F 纹理。关闭后恢复 FSR 默认的运动权重和按比例调整的纹理偏移，接缝与轮廓的颜色检查仍然生效。
- FSR 3.1.4 使用 GGTU 的世界缓冲、相机矩阵、实体运动数据和末端锐化，独立执行时域重建。正常运行时 GGTU 和 SR 原生超分开关均关闭。补帧仍在 GGTU 内设置。关闭 FSR 后恢复上方选定的来源。要完全停止超分，关闭顶部总开关。
- **光影抗锯齿** 可以保留原设置。对能识别的 Nostalgia v5.1 SR、AA-Toggle、Complementary、Photon 和 BSL 程序，FSR 在运行时接管重复的时域抗锯齿。退出 FSR 时按原选项恢复，可能重载一次光影。管理器不写入光影 ZIP 或其设置文件。未识别的光影仍用原有处理。
- 若此前 GGTU 自动关闭过光影抗锯齿，停用其超分时它可能恢复先前备份。FSR 的质量、锐度、防闪烁和恢复来源保存在 `config/ggtu-fsr3.txt`，不会改写 GGTU 的质量预设。

同一高度上相隔四五个区块的黑白地砖可能只占几行像素。防闪烁会让过密的横纹趋于稳定的平均色，无法保证每条细线都能分辨。想保留更多细节可优先提高质量预设。

此版面向标准 OpenGL 深度和 SDR 输出，需要 OpenGL 4.5 或等效的计算着色器与直接状态访问扩展。初始化失败会记录原因并回退到 GGTU。光影自带的 TAA、景深、动态水面和透明粒子都可能影响重建，尤其是快速转动时。若有明显残影，先在同一场景切换 GGTU 对照。没有光影时仍会暂停超分。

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

如果在 GGTU 或 SR 原设置页关闭受管理的超分，游戏会提示去管理器关闭。原设置页仍可调整算法、预设和锐度。旧配置继续使用 `config/ggtu-sr-provider.txt`，可选值为 `AUTO`、`GGTU`、`SR`、`VIRA`、`OFF`，Forge 测试版另支持 `FSR3`。不可用的来源按自动模式处理。

## Forge 1.20.1 的地形兼容

某些模组（例如 LDLib）会为 Minecraft 主渲染目标启用模板缓冲。GGTU 切换至缩小的世界渲染目标时，Oculus 可能把新的深度纹理和旧的模板纹理挂到同一帧缓冲上，导致地形消失且日志重复报告 `GL_INVALID_FRAMEBUFFER_OPERATION`。管理器在 GGTU 创建目标时匹配主目标的模板设置。这项修复无需安装 SR，也无需移除 LDLib。

## 构建

Forge FSR3 测试版额外使用 [AMD FidelityFX SDK v1.1.4](https://github.com/GPUOpen-LibrariesAndSDKs/FidelityFX-SDK/releases/tag/v1.1.4)（`c6efa6bf7f2027b3ec94f28578bb5965eabb9e55`）。检出该版本，将 SDK 根目录传给 `--fsr-sdk`。构建脚本展开上游 GLSL 头文件、转换纹理和图像绑定，将七个 FSR 计算阶段、运动矢量着色器和 AMD 许可一起打包。无需安装原生 SDK 或另行下载 DLL。

```text
python managed/build.py 1.20.1-forge --base <Forge基础JAR> --classpath-file <classpath.txt> --fsr-sdk <FidelityFX-SDK根目录>
python managed/test_fsr3.py <classpath.txt>
```

测试命令使用本机 OpenGL 检查实际打包的着色器、颜色回读、历史累积、重置、远处斜面和近景的响应差异、尺寸切换。接缝和细杆测试会检查静止时的闪烁、移动时的对比度与位置误差，以及移除物体后首帧的残影。测试还会从 GGTU JAR 读取补帧着色器，验证注入后的编译和 HUD 透过率。classpath 需包含 Forge GGTU、LWJGL、OpenGL、GLFW、对应平台的 natives 和 JOML。省略测试命令的 classpath 参数可只做元数据和来源切换测试。

- `managed/fabric_ports.py --help` 列出 1.20.1、1.21.1、1.21.11 和 26.2 的 Fabric 构建参数。编译须提供目标版本的运行命名空间 Minecraft 客户端、加载器库和客户端渲染依赖。classpath 文件每行一个 JAR。
- `managed/build.py --help` 列出 1.20.1 Forge、1.21.1 NeoForge 和 26.3 Fabric 的构建参数。这些构建需要基础桥接包。Forge 和 NeoForge 基础包由 `ports/build.py` 生成，26.3 基础包由 `build.ps1` 生成。
- 1.21.1 的 Fabric 和 NeoForge 构建都兼容两代 Sodium 设置接口。编译时把 Sodium 0.6 放在 0.8 前面，游戏里只装一个匹配的版本。
- [上游构件清单](ports/upstream.json) 记录构建用的模组版本和 SHA-512，安装时按实际运行兼容性选择上游小版本。
- 构建全部版本后，用 Python 3.11+ 和 JDK 25 运行 `python managed/test_release.py`。它检查 JAR 元数据，并用模拟的外部接口测试实际打包的超分切换逻辑。帧缓冲和界面效果需要进入游戏验证。
