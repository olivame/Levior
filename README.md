<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="./docs/brand/levior-wordmark-dark.svg" />
    <source media="(prefers-color-scheme: light)" srcset="./docs/brand/levior-wordmark-light.svg" />
    <img alt="Levior 悬锚" src="./docs/brand/levior-wordmark-light.svg" width="380" />
  </picture>
</p>

<p align="center">
  <strong>悬锚（Levior）</strong> — 开源、免费、免 Root 的现代 Android 虚拟定位工具（Android 10–17）
</p>

<p align="center">
  <a href="./LICENSE"><img alt="License: AGPL-3.0-only" src="https://img.shields.io/badge/License-AGPL--3.0--only-111827?style=flat-square" /></a>
  <img alt="Android 10–17" src="https://img.shields.io/badge/Android-10%20--%2017%20(API%2029--37)-007AFF?style=flat-square" />
  <img alt="Kotlin & Compose" src="https://img.shields.io/badge/Kotlin%20%2B%20Compose-Material%203-334155?style=flat-square" />
  <img alt="16 KB Page Ready" src="https://img.shields.io/badge/16%20KB%20Page-Ready-1E293B?style=flat-square" />
</p>

---

## 界面预览

| 首页（标准中文底图） | 搜索先预览再落点 | 卫星图 + 悬浮摇杆 | 暗夜底图 + 收藏侧栏 |
| :---: | :---: | :---: | :---: |
| <img src="./docs/screenshots/01_home.png" width="210" alt="首页标准底图" /> | <img src="./docs/screenshots/02_search_preview.png" width="210" alt="搜索预览确认" /> | <img src="./docs/screenshots/03_joystick.png" width="210" alt="卫星图与悬浮摇杆" /> | <img src="./docs/screenshots/04_dark_sidebar.png" width="210" alt="暗夜底图与侧栏" /> |

## 功能特性

- **全屏地图与毛玻璃交互**：启动即 Edge-to-Edge 全屏地图，顶部搜索胶囊、右侧工具栏和底部卡片采用高透明毛玻璃样式（可在设置中关闭），状态栏图标颜色随当前底图明暗自动切换。
- **4 套境内直连底图**：内置标准中文、高清卫星、极简浅色、暗夜深炭底图，国内网络直接加载、无需代理；同时支持自定义天地图 Token 或瓦片/样式 URL，底层自动完成 GCJ-02 / WGS-84 / BD-09 坐标互转。
- **免密基础搜索 + 剪贴板分享短链识别**：支持直接粘贴经纬度、地图分享短链（高德 / 百度 / 腾讯 / Google / Apple 分享链接切回应用自动识别并提示预览）、系统地理编码与境内直连检索；设置中可填入个人免费高德或天地图 Key 增强中文 POI 搜索（内置桌面控制台入口，复制后一键返回填入）。
- **防误触选点**：
  - 点击搜索结果先飞到目标并落蓝色预览点，确认后再点「设为落点」，也可一键「返回搜索」保留原列表；
  - 地图轻点不改点，长按或开启「中心准星」模式微调后再确认落点。
- **多途经点路线模拟与 GPX 轨迹回放**：支持 A→B 及多途经点（`A → B → C → ...`）沿真实道路自动巡航（优先高德路径规划，无 Key 时走 OSRM 路线，并支持自由折线与**地图连续打点**手绘），支持步行 / 骑行 / 驾车速度波动、转弯自动计算朝向 `bearing`、到达停止 / 循环 / 折返三种模式、倍速（`0.5x–5x`）与进度条拖动，支持收藏路线至本地库及标准 3D `.gpx` 轨迹导入导出。
- **真实地形海拔自动跟随**：选点与路线巡航时自动通过境内直连公开 DEM 高程接口匹配当地真实海拔（路线巡航自动插值上下坡海拔变化；也可在设置中关闭改为手动指定）。
- **高透明跨应用悬浮摇杆**：支持圆形方向盘 / 八向微调两种模式，步行、跑步、骑行、驾车四档速度切换与自然微漂移；外框任意空白区域单手平滑拖拽，静置自动变淡，支持一键收边停靠；路线巡航期间自动展开紧凑进度与倍速条。
- **下拉快捷磁贴 & 收藏地点/路线库**：支持系统下拉快捷磁贴（Quick Settings Tile）一键启停上次落点；左侧 2/3 毛玻璃抽屉包含「收藏 / 路线 / 最近」三栏，支持分组筛选、一键导入/导出 JSON 备份与路线一键开跑。
- **应用内检查更新 & Obtainium 支持**：设置页支持一键检查 GitHub Releases 最新版本并自动匹配当前设备架构安装包（如 `arm64-v8a`），同时兼容 Obtainium 订阅自动追更。
- **ADB / Tasker 自动化接口（默认关闭）**：可在设置中按需开启外部 Broadcast 控制接口，方便脚本、CI 测试或 Tasker / MacroDroid 联动切点、启停和调速。
- **Android 17（API 37）适配**：`compileSdk = 37` / `targetSdk = 37`，支持 16 KB 内存页对齐、大屏/折叠屏自适应布局、预测性返回与单色主题图标。

## 当前限制（关于 Root）

> **现阶段暂未支持 Root 模式**。目前仅通过 Android 系统官方「开发者选项 → 选择模拟位置信息应用」接口实现免 Root 定位模拟，未包含 Root / LSPosed 底层注入或反检测能力。如果你的目标应用会强检测模拟位置标志，请先使用支持 Root 的工具；Root 模式后续将视情况评估补充。

## 使用步骤

1. 安装 APK，打开手机 **系统设置 → 开发者选项 → 选择模拟位置信息应用**，选中 **悬锚（Levior）**；
2. 打开应用，按需授予位置、通知及悬浮窗权限（权限状态可在「设置」页一键自检）；
3. 通过搜索、长按、中心准星或坐标输入确定落点，点击 **开始模拟**；需要实时移动或沿路巡航时，点击右侧栏开启 **路线模拟 / GPX** 或 **悬浮摇杆**；也可在下拉控制中心添加 **悬锚** 快捷磁贴一键启停。

### ADB / Tasker 自动化接口（可选）

在应用「设置 → 开发者与自动化」中开启接口后，可通过标准 Android Broadcast 控制：

```bash
# 启动并定位到指定坐标（支持 WGS84 / GCJ02 / BD09）
adb shell am broadcast -a app.levior.geo.action.START \
  -n app.levior.geo/.LeviorAutomationReceiver \
  --ed lat 39.90872 --ed lon 116.39748 --es system WGS84 --es name "Tiananmen"

# 运行中瞬移到新坐标
adb shell am broadcast -a app.levior.geo.action.MOVE \
  -n app.levior.geo/.LeviorAutomationReceiver \
  --ed lat 39.90919 --ed lon 116.46184

# 暂停 / 继续 / 停止 / 开关悬浮摇杆
adb shell am broadcast -a app.levior.geo.action.PAUSE  -n app.levior.geo/.LeviorAutomationReceiver
adb shell am broadcast -a app.levior.geo.action.RESUME -n app.levior.geo/.LeviorAutomationReceiver
adb shell am broadcast -a app.levior.geo.action.STOP   -n app.levior.geo/.LeviorAutomationReceiver
adb shell am broadcast -a app.levior.geo.action.JOYSTICK -n app.levior.geo/.LeviorAutomationReceiver --ez show true
```

## 源码构建

环境要求：

- JDK 21 / 25（推荐 Android Studio 内置 JBR）
- Android SDK Platform 37（`android-37.0`）

```bash
# 运行单元测试并构建 Debug APK
./gradlew testDebugUnitTest assembleDebug

# 构建开启 R8 混淆与资源压缩的 Release APK
./gradlew assembleRelease
```

产物输出路径：

- Debug：`app/build/outputs/apk/debug/app-arm64-v8a-debug.apk`（及 `universal` / `armeabi-v7a` / `x86_64`）
- Release：`app/build/outputs/apk/release/app-arm64-v8a-release.apk`（主流手机推荐，约 17 MB）及 `app-universal-release.apk`

## 模块结构

采用多模块解耦设计，地图引擎与定位引擎均通过接口隔离，方便替换扩展：

```text
Levior/
├── app/                   # 应用入口、Hilt 装配、常驻地图容器与自适应壳
├── core-model/            # 纯 Kotlin 领域模型与 WGS-84 / GCJ-02 / BD-09 坐标转换
├── core-location/         # 前台模拟定位服务、状态机、微漂移与权限自检
├── core-data/             # Room (KSP) 本地数据库与 DataStore 偏好配置
├── core-map-api/          # 地图渲染与地理编码抽象接口
├── map-maplibre/          # MapLibre Native 13.x 渲染实现、境内底图与多源地理编码
├── core-designsystem/     # Material 3 主题、Haze 毛玻璃组件、内置桌面控制台 WebView
├── feature-map/           # 主地图、胶囊搜索、预览确认、中心准星与坐标输入
├── feature-library/       # 收藏与最近历史抽屉面板
├── feature-joystick/      # 独立跨应用悬浮摇杆服务
└── feature-settings/      # 权限体检、底图/搜索 Key 配置、摇杆与精度偏好设置
```

## 社区交流

- 欢迎在 [LINUX DO (https://linux.do)](https://linux.do) 社区交流使用体验与反馈建议。

## 开源许可、贡献与商标

- **开源协议**：本项目源代码依据 **[GNU Affero General Public License v3.0 only (`AGPL-3.0-only`)](./LICENSE)** 开源。
- **参与贡献**：欢迎提 Issue 与 PR，贡献前请阅读 [CONTRIBUTING.md](./CONTRIBUTING.md) 并同意 [CLA.md](./CLA.md)。
- **商标声明**：**悬锚 / Levior** 名称、应用包名（`app.levior.geo`）及官方 Logo / 品牌图形资产受 [TRADEMARK.md](./TRADEMARK.md) 保护，不随源代码一并授权；二次分发需遵守 `AGPL-3.0-only` 并更换名称、包名及品牌图标。
- **合规提示**：本工具仅用于 Android 位置相关开发调试、地图功能验证与正常合法测试用途，请遵守当地法律法规及第三方服务条款。
