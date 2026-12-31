# Gainful 盈迹

> 让每一次增长，都有迹可循。

[English](README.en.md) · [文档](docs/README.md) · [更新日志](docs/CHANGELOG.md)

![Platforms](https://img.shields.io/badge/platforms-Android%20%7C%20iOS%20%7C%20Desktop-2F81F7?style=flat-square)
![Kotlin](https://img.shields.io/badge/Kotlin-Multiplatform-7F52FF?style=flat-square&logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Compose-Multiplatform-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)
[![License](https://img.shields.io/badge/license-Apache%202.0-3FB950?style=flat-square)](https://www.apache.org/licenses/LICENSE-2.0)

![Gainful 多端界面：桌面端仪表盘与手机端持仓页](docs/assets/hero-zh.png)

Gainful 是一款面向个人用户的收益追踪与财务分析工具。应用基于 Kotlin Multiplatform 与
Compose Multiplatform 构建，覆盖 Android、iOS 和桌面端（macOS、Windows、Linux）；数据默认
保存在本机，登录后可通过 Ktor 服务端同步交易与自选。

Kotlin Multiplatform · Compose Multiplatform · Ktor · Room · DataStore

## 功能

- **资产总览** — 总资产、当日盈亏与历史盈亏，按日/周/月/年查看盈亏概览。
- **持仓分析** — 持仓与清仓记录、投资权重、可展开的矩形树图，以及个股 K 线与交易标记。
- **自选与交易** — 自选支持拖拽排序与同步；交易支持筛选、CSV 导入与导出。
- **多账号与同步** — 本机多账号数据隔离；登录后可同步交易与自选，支持多端会话管理。
- **本地优先** — 行情与 K 线缓存，弱网或离线时仍可查看已有数据。
- **服务端** — Ktor + PostgreSQL，提供 JWT 认证、邮箱验证、会话管理、限流与 Flyway 迁移。
- **桌面体验** — 可折叠/调宽侧边栏、窗口状态记忆、原生文件选择器、Windows/Linux 应用自绘标题栏，Windows 11 使用系统圆角。

## 多端

| 平台 | 版本 | 适配亮点 |
| --- | --- | --- |
| Android | 26+ | 手机与平板；底部导航、宽屏导航栏、主屏小组件 |
| iOS | 18.2+ | iPhone 与 iPad；主屏小组件 |
| Desktop | macOS 13+ / Windows 10+ / Ubuntu 22.04+ | 可折叠侧边栏、窗口状态记忆、原生文件选择器 |
| Web | 支持 WebAssembly GC、OPFS 的桌面浏览器 | Compose Web、浏览器本地数据、Cookie 会话 |
| Server | Ktor + PostgreSQL | JWT 认证、会话管理、交易与自选同步 API |

桌面端不是把手机界面简单放大，而是提供独立的侧边栏工作区：侧边栏可在 180–320dp 之间拖拽
调宽，可收起为图标栏；窗口大小、位置与最大化状态会被记住。macOS 保留原生窗口控制按钮
（红绿灯），Windows/Linux 使用应用自绘标题栏；Windows 11 使用 DWM 系统圆角，Linux 保持直角。

## 界面预览

### 移动端

同一套界面在手机上使用底部导航，在平板或展开宽度下切换为侧边导航栏。

![Android 实机截图：左侧是仪表盘的资产总览和日内走势，右侧是持仓页的投资比重和持仓明细。](docs/assets/portfolio-zh.png)

点开持仓页的投资比重条，可以按面积比较各项持仓；收起后回到原来的持仓列表。

![Android 实机演示：投资比重条展开为全屏矩形树图，再收回持仓页。](docs/assets/allocation-zh.gif)

### 桌面端

桌面端提供可折叠、可拖拽调宽的侧边栏，以及适配大屏的卡片网格和侧边抽屉。

<p align="center">
  <img src="docs/assets/desktop-zh.png" width="49%" alt="桌面端仪表盘，侧边栏展开">
  <img src="docs/assets/desktop-zh-collapsed.png" width="49%" alt="桌面端仪表盘，侧边栏收起">
</p>

<p align="center"><sub>左：侧边栏展开 · 右：侧边栏收起</sub></p>

## 快速开始

### Android

```bash
./gradlew :androidApp:assembleDebug
```

### Desktop

```bash
./gradlew :desktopApp:run
./gradlew :desktopApp:hotRun --auto
```

`hotRun --auto` 启用热重载。macOS、Windows、Linux 分别可用 `packageDmg`、`packageMsi`、
`packageDeb` 打包。

桌面端支持 macOS 13+（Apple Silicon）、Windows 10+（x64）和 Ubuntu 22.04+（x64）。数据目录、
签名和发布流程见 [桌面发布指南](docs/desktop-release.md)。

### Web

```bash
./gradlew :web:app:wasmJsBrowserDistribution
```

Web 构建、跨源隔离响应头、同源部署与浏览器会话说明见 [Web 客户端](docs/web.md)。

### iOS

打开 `iosApp/iosApp.xcodeproj`，在 `iosApp/Configuration/Config.xcconfig` 中设置
`TEAM_ID`，然后在 Xcode 中运行。

### Server

```bash
APP_ENV=development ./gradlew :server:app:run
```

先执行 Flyway 迁移。数据库配置与部署说明见 [server/README.md](server/README.md)。

客户端可在本地模式下直接使用。需要登录与多端同步时，在项目根目录的 `local.properties` 中
设置 `SERVER_BASE_URL` 后重新构建。

环境要求、测试与开发约定见 [docs/development.md](docs/development.md)。

## 文档

- [架构](docs/architecture.md)
- [开发指南](docs/development.md)
- [API 契约](docs/api-contract.md)
- [服务端](server/README.md)
- [UI 组件](docs/ui-components.md)
- [设计系统](docs/design-system.html)
- [完整文档索引](docs/README.md)

## 许可证

Apache License 2.0，见 <https://www.apache.org/licenses/LICENSE-2.0>。
