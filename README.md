

<div align="center">
  <h1 style="font-size: 28px; margin: 10px 0 0 0;">Spline Roads</h1>
  <p>Spline-based road building mod for Minecraft.<br>Unofficial 1.21.1 NeoForge port of Spline Roads 3.0.0.</p>
</div>



<p align="center">
  <a href="https://github.com/BlueStarrySky233/Spline-Roads-1.21.1-NeoForge/graphs/contributors">
    <img alt="GitHub Contributors" src="https://img.shields.io/github/contributors/BlueStarrySky233/Spline-Roads-1.21.1-NeoForge" />
  </a>
  <a href="https://github.com/BlueStarrySky233/Spline-Roads-1.21.1-NeoForge/issues">
    <img alt="Issues" src="https://img.shields.io/github/issues/BlueStarrySky233/Spline-Roads-1.21.1-NeoForge?color=0088ff" />
  </a>
  <a href="https://github.com/BlueStarrySky233/Spline-Roads-1.21.1-NeoForge/pulls">
    <img alt="GitHub pull requests" src="https://img.shields.io/github/issues-pr/BlueStarrySky233/Spline-Roads-1.21.1-NeoForge?color=0088ff" />
  </a>
  <br/>
    <img alt="Stars" src="https://img.shields.io/github/stars/BlueStarrySky233/Spline-Roads-1.21.1-NeoForge" />
    <img alt="Forks" src="https://img.shields.io/github/forks/BlueStarrySky233/Spline-Roads-1.21.1-NeoForge" />
</p>

## 简介

Spline Roads 是 Minecraft 的道路建造模组。你可以绘制样条道路，连接路口与匝道，建造立交、桥梁和隧道，也可以设置道路标志和交通信号灯。模组还提供可选的 MTR 和 Create 铁路路基联动。

本仓库是非官方的 Minecraft 1.21.1 / NeoForge 移植，版本号为 `1.21.1-3.0.0-1`。原版 Spline Roads 3.0.0 面向 Minecraft 1.20.1 / Forge；本移植不隶属于原作者，也不代表原作者认可或维护。

## 免责声明

- **这是非官方移植版本，尚未经过完整的功能组合与兼容性测试。** 编辑器、道路生成、渲染、多人联机及与其他模组同时使用时都可能存在未知缺陷。
- **使用前请备份存档。** 模组会写入世界数据（包括道路记录、方块状态和持久化数据）；出现异常时可能导致存档损坏、道路数据丢失或世界无法加载。本移植不提供数据恢复或存档迁移保证。
- **3.0.0 不自动迁移旧 2.2 存档。** 从旧版本升级前请复制完整存档，确认新版本可正常使用后再继续。
- **可选联动依赖第三方模组。** MTR、Create、Distant Horizons、Xaero、Voxy、Iris/Oculus、Vettura 的兼容性取决于其具体版本和组合；安装前请自行验证。
- **多人服务器使用风险自负。** 客户端与服务端必须使用相同版本；在服务器部署前，请先在单人测试世界验证。
- **本移植按「现状」提供，不附带任何明示或暗示的担保。** 使用本模组所产生的一切后果，包括但不限于存档损坏、数据丢失、服务器故障或模组冲突，由使用者自行承担；移植者与原作者均不承担责任。

## 安装与使用

1. 准备 Java 21、Minecraft 1.21.1 和 NeoForge 21.1.x（开发时使用 21.1.264）。
2. 从 GitHub Releases 下载 `splineroads-1.21.1-3.0.0-1.jar`，或自行构建后，将 JAR 放入游戏实例的 `mods` 目录。升级时先移出旧版 JAR。联机时，客户端和服务端安装相同版本。
3. 使用 NeoForge 启动游戏，在创造模式中按默认键 `P` 打开城市道路编辑器。键位可在原版按键设置中修改。

可选联动：

- **MTR 4.1.x**：铁路路基与 MTR 轨道联动。
- **Create**：Create 列车轨道自动识别与铁路路基联动。
- **Distant Horizons 3.3 / 3.4**：远景道路渲染。
- **Xaero's World Map / Xaero's Minimap**：地图道路叠加。
- **Voxy**：远景道路 LOD 渲染（已在 Voxy `0.5.0-beta` 上测试）。
- **Iris / Oculus**：Distant Horizons 光影管线中的远景道路渲染。
- **Vettura**：车辆与连续路面碰撞联动。

未安装上述模组时，对应联动自动跳过；MTR 与 Create 联动需要对应模组提供运行时类型。

## 获取源码与构建

安装 **JDK 21**，在源码根目录执行：

```bash
# Windows
gradlew.bat build

# Linux / macOS
./gradlew build
```

首次构建需要联网下载 NeoForge、MTR 和 Distant Horizons API 等编译依赖。构建完成后，安装包位于 `build/libs/splineroads-1.21.1-3.0.0-1.jar`。

构建期的 MTR 依赖解析顺序：优先使用 `run/mods/` 下的 MTR NeoForge JAR，没有时从 Modrinth 按 `mtr_version` 下载。准备离线构建时，可把 MTR JAR 放入 `run/mods/`；MTR 不会被打包进本模组。

开发时可直接运行：

```bash
gradlew.bat runClient
```

## 移植说明

- 本移植已完成 3.0.0 图结构/编辑器重写及 1.21.1 API 迁移，包含 NeoForge 网络、SavedData、数据组件、Mixin 兼容层与资源目录调整。
- 上游 3.0.0 的 8 个 JS coremod 已替换为 Mixin/插件实现；MTR、Create、Distant Horizons、Xaero、Voxy、Iris/Oculus、Vettura 等联动均为可选。
- 3.0.0 使用新的 `splineroads_graph` 世界存储。旧 2.2 存档中的道路不会自动迁移，旧存档里的 `splineroads:road_collision` / `road_infill` 方块也已在 3.0.0 注册表中移除；升级前请先备份存档。
- Voxy 远景使用简化的 LOD 几何和材质贴图，车道线会加宽显示；远景不含标牌文字，近景仍由完整道路网格负责。
- 本移植尚未覆盖所有模组组合和编辑器模式的完整回归测试。多人服务器使用前请先在单人测试世界验证，并保留存档备份。

## 许可

Spline Roads 原创内容采用[自定义非商业许可](LICENSE)。随附资源、编辑器字体和构建工具的许可见[第三方声明](THIRD_PARTY_NOTICES.md)。

本移植不是原作者的官方发布；原版 Spline Roads 3.0.0 及其内容的版权归原作者 ShiraAya 所有。
