# Gainful 盈迹

> 让每一次增长，都有迹可循。

[English](README.en.md) · [文档](docs/README.md) · [更新日志](docs/CHANGELOG.md)

![Gainful 图标](docs/assets/app-icon.png)

Gainful 是一款面向个人用户的收益追踪与财务分析工具，基于 Kotlin Multiplatform + Compose
Multiplatform 构建，支持 Android、iOS 和 Desktop (JVM)，后端采用 Ktor 提供 RESTful API 与 JWT
认证。

Kotlin Multiplatform · Compose Multiplatform · Ktor · Room · DataStore

![Android 实机截图：左侧是仪表盘的资产总览和日内走势，右侧是持仓页的投资比重和持仓明细。](docs/assets/portfolio-zh.png)

## 功能

- 资产总览与日/区间盈亏
- 持仓、清仓记录与持仓占比
- 自选列表，支持拖拽排序与服务端同步
- 交易记录，支持筛选、CSV 导入与导出
- 本机多账号数据隔离
- 行情、交易与自选后台同步
- Ktor 服务端：JWT 认证、邮箱验证与会话管理

### 投资比重

点开持仓页的投资比重条，可以按面积比较各项持仓；收起后回到原来的持仓列表。

![Android 实机演示：投资比重条展开为全屏矩形树图，再收回持仓页。](docs/assets/allocation-zh.gif)

## 支持平台

- Android 26+
- iOS 18.2+
- Desktop（macOS、Windows、Linux）
- Server (Ktor + PostgreSQL)

## 快速开始

### Android

```bash
./gradlew :androidApp:assembleDebug
```

### Desktop

```bash
./gradlew :desktopApp:run
```

热重载使用 `./gradlew :desktopApp:hotRun --auto`。

### iOS

打开 `iosApp/iosApp.xcodeproj`，在 `iosApp/Configuration/Config.xcconfig` 中设置 `TEAM_ID`，然后在
Xcode 中运行。

### Server

```bash
APP_ENV=development ./gradlew :server:run
```

先执行 Flyway 迁移。数据库配置与部署说明见 [server/README.md](server/README.md)。

环境要求、测试与开发约定见 [docs/development.md](docs/development.md)。

## 文档

- [架构](docs/architecture.md)
- [开发指南](docs/development.md)
- [API 契约](docs/api-contract.md)
- [UI 组件](docs/ui-components.md)
- [设计系统](docs/design-system.html)
- [完整文档索引](docs/README.md)

## 许可证

Apache License 2.0，见 <https://www.apache.org/licenses/LICENSE-2.0>。
