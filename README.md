# Gainful 盈迹

> 让每一次增长，都有迹可循。

[English](README.en.md) · [更新日志](docs/CHANGELOG.md)

Gainful 是一款面向个人用户的收益追踪与财务分析工具，基于 Kotlin Multiplatform + Compose Multiplatform 构建，支持 Android、iOS 和 Desktop (JVM) 三端，后端采用 Ktor 提供 RESTful API 与 JWT 认证。

## 架构设计

采用 **MVI (Model-View-Intent)** 架构，单向数据流驱动 UI 更新。

```
User Action → Intent → ViewModel → State → UI
     ↑                                    │
     └────────────────────────────────────┘
```

### 项目结构

采用 **Clean Architecture** 分层架构，参考 [Now in Android](https://github.com/android/nowinandroid) 项目组织：

```
Gainful/
├── shared/                    # 共享 KMP 模块
│   └── src/
│       ├── commonMain/        # 平台无关代码
│       ├── androidMain/       # Android 平台实现
│       ├── iosMain/           # iOS 平台实现
│       └── jvmMain/           # Desktop 平台实现
├── core/                      # 核心模块
│   ├── common/                # 通用工具、扩展函数、常量
│   ├── model/                 # 数据模型（DTO、Entity）
│   ├── ui/                    # 图表、日期时间选择器与业务 UI 组件
│   ├── designsystem/          # 设计系统组件、Material 3 主题与配色
│   ├── data/                  # Repository 接口与离线实现
│   ├── database/              # 本地数据源（Room + BundledSQLiteDriver）
│   ├── datastore/             # 偏好设置与 Proto DataStore
│   ├── network/               # 远程数据源（Ktor）
│   ├── domain/                # UseCase（按业务分包）
│   │   ├── asset/             # 资产搜索
│   │   ├── dashboard/         # 仪表盘（盈亏计算）
│   │   ├── holding/           # 持仓相关
│   │   ├── quote/             # 行情补全与缓存
│   │   ├── transaction/       # 交易相关
│   │   └── watchlist/         # 关注列表
│   ├── sync/                  # 后台数据同步（行情拉取、K线缓存）
│   ├── file/                  # 文件 I/O 工具
│   ├── navigation/            # 导航配置（Navigation3）
│   ├── ksafe/                 # 安全存储（平台原生密钥存储）
│   ├── widget/                # 小组件数据桥接（iOS/Android 桌面小组件）
│   └── proto/                 # Protobuf 数据模型（Wire）
├── feature/                   # 功能模块（按业务拆分）
│   ├── dashboard/             # 仪表盘（资产、盈亏、持仓走势）
│   ├── watchlist/             # 关注列表（全量搜索、拖拽排序、确认取消关注）
│   ├── holdings/              # 持仓（概览、详情、日线/日K/周K/月K、持仓占比）
│   ├── transactions/          # 交易记录（筛选、新增、详情）
│   ├── settings/              # 设置（偏好、CSV 导入/导出）
│   └── account/               # 账户（login/ + register/ + avatar/ + di/）
├── api/                       # API 契约
│   └── contract/              # 共享 DTO、API 路径常量
├── androidApp/                # Android 应用入口
├── desktopApp/                # Desktop 应用入口
├── iosApp/                    # iOS 应用（Xcode 项目）
└── server/                    # Ktor 后端服务
```

### 技术栈

| 类别 | 技术 | 用途 |
|------|------|------|
| 网络请求 | Ktor | HTTP 客户端，支持多平台，平台标识 User-Agent |
| 本地存储 | Room + DataStore | 跨平台数据库、偏好设置与 Proto 本地数据 |
| 依赖注入 | Koin | 轻量级 DI 框架 |
| 导航 | Navigation3 | Compose 跨平台导航 |
| 日期时间 | kotlinx-datetime | 跨平台日期时间处理 |
| UI 框架 | Compose Multiplatform | 跨平台声明式 UI |
| 国际化 | Compose Resources | 多模块字符串本地化（中文/英文） |
| 后端服务 | Ktor + Exposed | RESTful API、JWT 认证、数据库操作 |

### 关键版本

| 组件 | 版本 |
|------|------|
| Gainful | 1.3.5 |
| Kotlin | 2.4.21 |
| Compose Multiplatform | 1.13.0 |
| Material3 | 1.13.0 |
| Gradle | 9.6.1 |
| AGP | 9.5.3 |
| Ktor | 3.6.2 |
| Room | 2.8.5 |
| Koin | 4.2.2 |
| Exposed | 1.6.1 |
| kotlinx-datetime | 0.8.0 |

### 平台支持

- **Android**: minSdk 26, targetSdk 37, compileSdk 37.1
- **iOS**: iOS 18.2+, arm64 (真机 + Apple Silicon 模拟器)
- **Desktop**: JVM 11+, 支持 macOS/Windows/Linux

## 快速开始

### Android

```bash
./gradlew :androidApp:assembleDebug
```

### Desktop

```bash
# 标准运行
./gradlew :desktopApp:run

# 热重载（开发推荐）
./gradlew :desktopApp:hotRun --auto

# macOS DMG 打包（含 Applications 拖拽安装）
./gradlew :desktopApp:packageDmg
```

### iOS

1. 打开 `iosApp/iosApp.xcodeproj`
2. 在 Xcode 中选择模拟器或真机
3. 点击运行（首次构建会自动触发 Gradle 编译共享模块）

> ⚠️ iOS 构建需要先设置 `iosApp/Configuration/Config.xcconfig` 中的 `TEAM_ID`

### Server

后端服务提供 RESTful API、JWT 认证和数据管理。

```bash
# Local development: apply Flyway migrations first (see server/README.md)
APP_ENV=development ./gradlew :server:run
```

> 生产环境默认 `APP_ENV=production`，必须显式设置 `JWT_SECRET`；部署前请先执行数据库迁移。

**技术栈**: Kotlin + Ktor (Netty) + Exposed 1.6.1 (DSL) + PostgreSQL

| 类别 | 技术 |
|------|------|
| HTTP 框架 | Ktor (Netty engine) |
| ORM | Exposed 1.6.1 (DSL) |
| 数据库 | PostgreSQL（生产）/ H2（测试） |
| 认证 | JWT + 服务端 Session 管理 |
| 文档 | Swagger UI (`/swagger`，仅开发环境；生产环境关闭) |

**API 端点**:

| 端点 | 说明 |
|------|------|
| `GET /health` | 存活检查（返回 `ok`，无需认证，不限流） |
| `POST /api/auth/register` | 注册 |
| `POST /api/auth/login` | 登录（返回 JWT） |
| `POST /api/auth/refresh` | 刷新并轮换 Token |
| `GET /api/users/me` | 获取用户信息 |
| `PUT /api/users/me` | 更新用户信息 |
| `POST /api/users/avatar` | 上传头像（multipart） |
| `GET /api/users/sessions` | 列出会话 |
| `DELETE /api/users/sessions/{sessionId}` | 撤销指定会话 |
| `DELETE /api/users/sessions` | 撤销当前会话（退出登录） |
| `GET /api/transactions` | 分页/增量列出交易记录（`?cursor=&limit=`，含软删除 tombstone） |
| `GET /api/transactions/{id}` | 获取单笔交易 |
| `POST /api/transactions` | 创建交易 |
| `PUT /api/transactions/{id}` | 更新交易 |
| `DELETE /api/transactions/{id}` | 删除交易 |

> 生产环境关闭 Swagger UI 与 OpenAPI 文档，部署就绪检查请使用 `GET /health`。

> **时间字段**: API 时间字段（交易的 `tradeDate`/`createdAt`/`updatedAt`/`deletedAt`，以及用户/会话的 `createdAt`）统一使用 **Long（epoch 毫秒）**，服务端以数据库时间戳存储；客户端仅用设备时区展示。完整契约见 [`docs/api-contract.md`](docs/api-contract.md)。

**项目结构**:

```
server/
├── src/main/kotlin/com/yoke/gainful/server/
│   ├── Application.kt          # 入口
│   ├── config/                 # AppConfig, DatabaseFactory, KoinModule
│   ├── db/                     # Exposed 表定义
│   ├── model/dto/              # Request/Response DTOs
│   ├── plugins/                # Ktor 插件（Security, Routing, Serialization）
│   ├── routes/                 # 路由处理（Auth, User, Transaction）
│   ├── security/token/         # JWT 相关（TokenConfig, TokenService）
│   ├── service/                # 业务逻辑（Auth, User, Session, Transaction, Avatar）
│   └── util/                   # 密码哈希等工具
├── src/main/resources/
│   ├── application.conf        # HOCON 配置
│   ├── db/migration/           # Flyway 迁移脚本
│   └── openapi/documentation.yaml
└── src/test/                   # 单元测试（H2）
```

## 开发指南

### 项目约定

- **包名**: `com.yoke.gainful`
- **依赖管理**: Gradle Version Catalog (`gradle/libs.versions.toml`)
- **项目引用**: 使用 `projects.shared` 而非 `:shared`（已启用 `TYPESAFE_PROJECT_ACCESSORS`）
- **iOS 框架**: 静态框架，名称为 `Shared`
- **Compose 资源**: 每个模块独立维护 `src/commonMain/composeResources/values/strings.xml`（中文）和 `values-en/strings.xml`（英文）
- **生成的资源 ID**: `gainful.<module>.generated.resources.*`（如 `gainful.feature.dashboard.generated.resources.*`）
- **格式化字符串**: 使用位置参数 `%1$d`、`%2$s`（CMP 要求）
- **时区与日期时间**: 界面通过 `LocalTimeZone.current` 使用 `TimeZoneMonitor` 观察到的设备时区；纯格式化/解析放在 `core/common`，本地化日期显示辅助放在 `core/ui`，相对时间标签放在 `core/timeago`，不要在功能代码中手工拼接日期时间字符串
- **响应式导航**: 紧凑窗口使用 `BottomBar`（仅顶层页面），宽度 ≥ 840dp 时始终显示 `NavigationRail`（含二级页面）；顶级导航项在 `shared/src/commonMain/kotlin/com/yoke/gainful/navigation/NavItem.kt` 中定义
- **底部间距**: 页面尾部统一 16dp；`Modifier.pageBottomPadding()` 自动处理 80dp 底栏（仅窄屏顶层页面）和平台底部 inset；键盘页使用 `Modifier.platformImePadding()`
- **宽屏内容宽度**: 所有页面统一最大 960dp，通过 `GainfulScaffold(contentMaxWidth = PageContentMaxWidth)` 居中
- **测试命令**: `./gradlew allTests` 运行所有平台测试
- **网络请求**: `publicHttpClient` 添加平台标识 User-Agent（Android/iOS/Desktop），其他客户端不添加

### 通用 UI 组件

设计系统组件位于 `core/designsystem`，图表、选择器与业务组件位于 `core/ui`，相对时间标签位于 `core/timeago`。

#### 设计系统 (`core/designsystem`)

| 组件 | 文件 | 说明 |
|------|------|------|
| `GainfulScaffold` | `components/Scaffold.kt` | 通用页面布局容器（可选顶栏） |
| `GainfulTheme` | `theme/Theme.kt` | Material 3 深色主题（colorScheme / typography / shapes） |
| `NavIconButton` | `components/Button.kt` | 圆形图标按钮 |
| `PrimaryButton` / `SecondaryButton` | `components/Button.kt` | 填充按钮 / 描边按钮 |
| `SelectChip` | `components/Button.kt` | 可选中 chip，icon + label |
| `SquareIconButton` | `components/Button.kt` | 方形图标按钮 |
| `GainfulDialog` / `ConfirmDialog` | `components/Dialog.kt` | 通用对话框 / 确认对话框 |
| `GainfulTopAppBar` / `BackNavigationIcon` | `components/TopAppBar.kt` | 顶部导航栏 / 返回图标 |
| `BottomBar` / `BottomBarItem` / `Modifier.pageBottomPadding()` | `components/BottomBar.kt` | 底部导航栏 / 导航项 / 页面底部间距修饰符 |
| `NavigationRail` / `NavigationRailItem` | `components/NavigationRail.kt` | 大屏侧边导航栏 |
| `GainfulBottomSheet` | `components/BottomSheet.kt` | 统一底部面板外壳（底部安全区 + 12dp） |
| `GainfulExpandableSheet` | `components/ExpandableSheet.kt` | 内容自适应入口面板，可展开为全屏工作区 |
| `Modifier.platformImePadding()` | `components/PlatformImePadding.kt` | 键盘页底部 IME 与平台安全区间距 |
| `GainfulFilterChip` | `components/FilterChip.kt` | 紧凑胶囊筛选标签（可选计数），用于交易筛选与股票详情交易记录筛选 |
| `GainfulSectionHeading` | `components/SectionHeading.kt` | 分区标题与分隔线，可附加元信息 |
| `GainfulTextField` / `LabeledTextField` / `LabeledPasswordField` | `components/TextField.kt` | 状态化输入框与带标签输入框 |
| `LoadingDots` / `LoadingSpinner` | `components/Loading.kt` | 加载状态指示器 |
| `DashboardIcon` / `HoldingsIcon` / `WatchlistIcon` / `RecordsIcon` / `SettingsIcon` | `components/NavIcons.kt` | 导航图标（单一进度驱动形变） |

#### 主题与样式

- `GainfulTheme` 提供完整的 Material 3 `colorScheme`、`typography` 和 `shapes`；页面通过 `MaterialTheme.*` 使用，不直接硬编码颜色、字号、字重、行高和页面级圆角。
- `Color.kt` 使用颜色相关命名：`Midnight950`–`Midnight700`（深色表面）、`CloudWhite`/`SlateGray`、`Green`/`Red`（涨跌）、`Gold*` 与图表色板；语义角色映射集中在 `Theme.kt`。
- 间距使用 4/8dp 网格：页面边距 16dp、分区间距 16dp、卡片内边距 16dp、嵌套间距 12dp、行内间距 8dp、Sheet/Dialog 内边距 24dp。
- 例外：图表色板与图表内部密集排版、固定成功色 `Green`、涨跌色 `LocalGainLossColors`、导入预览高密度字号、品牌图标圆角、Glance 小组件。
可视化介绍见 [docs/design-system.html](docs/design-system.html)（默认英文，可切换中文）。

#### 图表与选择器 (`core/ui`)

| 组件 | 文件 | 说明 |
|------|------|------|
| `DatePickerField` / `DatePickerSheet` | `DatePicker.kt` | 日期选择器 |
| `DateRangePickerField` / `DateRangePickerSheet` | `DateRangePicker.kt` | 日期范围选择器 |
| `TimePickerField` / `TimePickerSheet` | `TimePicker.kt` | 时间选择器 |
| `DateTimePickerField` / `DateTimePickerSheet` | `DateTimePicker.kt` | 日期时间选择器 |
| `PickerSheet` | `PickerSheet.kt` | 三种日期时间模式共享的面板外壳（内部） |
| `MonthPickerPanel` | `MonthPicker.kt` | 月份选择面板（内部） |
| `PickerQuickChip` / `PickerNavButton` / `PickerSectionLabel` / `PickerHintDot` | `PickerControls.kt` | 选择器共享控件（内部） |
| `WeekdayHeader` / `SwipeMonthHint` | `CalendarComponents.kt` | 日历表头与滑动提示（内部） |
| `Sparkline` | `Sparkline.kt` | 迷你走势折线图，复用于持仓卡片和关注列表 |
| `StockRow` | `StockRow.kt` | 股票条目，仪表盘、持仓与关注共用（含走势图、徽标与拖拽插槽） |
| `LineChart` | `LineChart.kt` | 可复用折线图组件（支持趋势线、基准线、触摸交互） |
| `KLineChart` | `KLineChart.kt` | K 线图组件（蜡烛图、MA 均线、成交量柱、十字光标、工具提示） |
| `DailyPriceChart` | `DailyPriceChart.kt` | 日线收盘价折线图（买卖点、左右平移、双指/滚轮缩放、可视区间统计） |
| `ChartPlaceholder` | `ChartPlaceholder.kt` | 预留稳定图表头部与绘图区高度的加载/空状态占位 |
| `ChartRangeStatsRow` | `ChartRangeStatsRow.kt` | 图表可视区间涨跌幅/最高/最低统计行（内部） |
| `MarketCapTreemap` | `MarketCapTreemap.kt` | 持仓占比热力图（投资权重） |
| `TransactionCard` | `TransactionCard.kt` | 交易卡片 |
| `TransactionTypeBadge` | `TransactionTypeUi.kt` | 交易类型徽标与展示辅助 |
| `GainfulSnackbar` / `ObserveSnackbarEvents` | `Snackbar.kt` | 统一 Snackbar 与事件桥接 |
| `GainfulErrorPage` | `ErrorPage.kt` | 错误页 |
| `AutoSizeText` | `AutoSizeText.kt` | 按 MaterialTheme 文本样式自适应字号 |
| `ProvideGainLossColors` | `GainLossColors.kt` | 涨跌配色上下文 |

#### 相对时间 (`core/timeago`)

| 组件 | 文件 | 说明 |
|------|------|------|
| `rememberTimeAgoText` / `rememberTimeAgoLabel` / `formatTimeAgoLabel` | `TimeAgoText.kt` | Social 风格相对时间（刚刚/X秒前/.../固定日期），自动刷新 |

### 测试

```bash
./gradlew allTests
```

## 许可证

本项目基于 [Apache License 2.0](LICENSE) 开源。
