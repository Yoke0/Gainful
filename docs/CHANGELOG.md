# Changelog

本文件记录盈迹 (Gainful) 应用的所有重要变更。格式基于 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.0.0/)。

## [1.3.4] - 2026-12-17

### 新增功能

#### 持仓
- 股票详情改为缓存优先：先展示本地行情与日/周/月/分钟 K 线，再在后台增量刷新，网络失败时保留缓存数据
- K 线按标的、复权方式与周期缓存；原始价格在首次拉取可用历史后增量更新，周/月 K 线从自然周期起点刷新并原子替换重叠区间
- 行情快照写入按请求开始时间排序并保留已有分时走势，避免较慢请求覆盖新数据
- 新增 Room v7 → v8 迁移，保留已有日线前复权数据；原始 K 线可用前图表回退到前复权数据
- 统一股票详情 K 线与日线走势图样式：固定蜡烛宽度、仅横向平移、短历史左对齐，并共享网格、日期区间、进度条与提示框组件
- 提示框靠近选中点并避让绘制点与屏幕安全区，移动平均线图例数值上移到图表卡片

#### 通用 UI
- 抽取共享的 `StockRow` 组件，仪表盘、持仓与关注列表使用统一的名称/价格与代码/涨跌网格，分隔线内缩、数值自适应字号
- 仪表盘持仓盈亏迷你走势图区间从 22 个交易日改为最近三个月

#### 设计系统
- `GainfulTheme` 接入完整 Material 3 主题（`colorScheme`、`typography`、`shapes`），设计系统组件、日期时间选择器、图表与各功能页统一改用 `MaterialTheme` 角色
- 新增中英双语设计系统参考文档 `docs/design-system.html`，并同步 README 与 AGENTS 的主题和样式约定

### 体验优化

- 持仓详情弹层：长名称自动换行，窄屏或大字体下报价换行显示、指标网格自动降为两列，备注对齐并统一区块间距
- 仪表盘卡片：统一圆角、内边距与分区间距，汇总指标支持自适应堆叠，放大盈亏标签、翻页与日历排版，修复大字号下趋势脚注换行与盈亏数值截断

### 性能优化

- Compose 热点路径：动画读取延迟到 layout/draw 阶段，懒加载列表补充 key/contentType，缓存文本测量与图表绘制资源
- `AutoSizeText` 改用内建 `TextAutoSize`，移除逐格 `BoxWithConstraints` 与二分测量
- 持仓占比共享元素过渡、K 线图尺寸与拖拽、`ExpandableSheet` 内容高度与仪表盘行高改为在布局/绘制阶段计算，减少重组与布局开销
- `initKoin` 移到平台入口，设置页分钟计时器下沉到叶节点，自选高亮与摘要卡装饰改在绘制阶段读取

### 修复问题

- 修复行情与 K 线缓存竞态：取消或失败的后台刷新不会覆盖当前周期，较慢的行情请求不会覆盖较新的快照
- 修复周/月 K 线未完成周期的日期漂移问题

### 构建与依赖

- Release 工作流新增 macOS DMG、Windows MSI 与 Linux DEB 桌面安装包构建
- CI 在较新的 Ubuntu 运行器上安装 `libasound2t64`
- Android versionCode 升级到 11，应用版本升级到 1.3.4
- iOS MARKETING_VERSION 升级到 1.3.4，CURRENT_PROJECT_VERSION 升级到 11

## [1.3.3] - 2026-12-11

### 新增功能

#### 仪表盘
- 重做仪表盘：总资产、今日盈亏、历史盈亏汇总卡，配合持仓走势与持仓概览分区，窄屏和宽屏共用一套自适应卡片布局
- 重做盈亏概览：日/周/月/年切换、上一期/下一期导航与左右滑动翻页，日期网格固定高度并支持拖动阻尼
- 新增盈亏明细弹层：本期盈亏、总盈亏、手续费、盈收与股息分项，可按标的与日期区间展开，非交易日和无行情时显示明确占位
- 新增无交易记录空状态，直接引导添加第一笔交易，并在顶部提供「刷新行情」入口

#### 持仓
- 重做持仓概览：总市值、持仓数、今日盈亏、累计盈亏汇总，持仓列表与已清仓分组，支持按持仓数量、市值、今日盈亏、涨跌幅排序
- 新增持仓详情弹层与逐笔交易盈亏图：按现价计算单笔盈亏并含手续费，时间倒序、年份分隔展示
- 重做持仓占比热力图并新增全屏视图，卡片与全屏之间使用共享元素过渡，打开时隐藏底层内容的无障碍焦点
- 重做股票详情：价格主卡、日线收盘价走势图（买卖/分红标记、左右平移、双指或滚轮缩放、可视区间统计）、行情数据卡、持仓卡与交易记录卡
- 交易记录支持按全部、买入、卖出、股息筛选，并展示现价较成交、手续费与金额

#### 设置
- 重做 CSV 导入为可展开面板，承载「选择文件 → 校验预览 → 完成」三步流程，支持表头别名识别、模板下载与格式说明
- 预览按有效、重复、无效分类筛选，支持批量移除与撤销，并标注具体失败原因
- 新增最近导入记录，设置页展示上次导入时间与条数；完成后可跳转交易记录或继续导入，未完成时关闭会确认是否放弃

#### 设计系统
- 新增 `GainfulExpandableSheet`、`GainfulFilterChip` 与 `GainfulSectionHeading`，交易页、新增交易页与导入面板改用统一组件
- 导航图接入共享元素过渡，全屏面板打开时隐藏底层内容并拦截焦点与按键

### 修复问题

- 修复持仓页最后一个分区紧贴底部导航栏、落入底部渐变遮罩的问题
- 加固股票详情图表状态：快速切换周期、手动刷新与失败重试时丢弃过期结果，避免旧数据覆盖当前周期
- 修复盈亏概览在切换周期或加载中仍会提交滑动翻页的问题；日/周翻页限制在首个交易月至当前月，月视图限制在首个交易年至当前年，年视图不再提供翻页
- 修复 K 线图纵向拖动被误判为横向滚动的问题，提示框在视口边缘自动翻转
- 修复 Android 选择 CSV 文件时取不到真实文件名的问题

### 重构

- 统一盈亏口径：股息仅展示、不计入当日与区间盈亏，已清仓的已实现盈亏计入历史盈亏，并同步更新股票计算规则文档
- 抽取共享的筛选标签与分区标题组件，移除交易页和新增交易页中的重复实现
- 清理 Xcode 工程中误引入的 16.8 万余行自身工程引用

### 构建与依赖

- 新增 `compose-uiBackhandler` 依赖，全屏持仓占比面板统一处理系统返回
- Android versionCode 升级到 10，应用版本升级到 1.3.3
- iOS MARKETING_VERSION 升级到 1.3.3，CURRENT_PROJECT_VERSION 升级到 10

## [1.3.2] - 2026-12-08

### 新增功能

#### 交易
- 重做交易记录页：搜索、类型筛选、交易汇总、吸顶月份分组与紧凑卡片，并新增交易详情和删除入口
- 重做新增交易流程：买入/卖出/股息紧凑切换、统一标的选择弹层、自动手续费与金额汇总，并补充输入校验与无障碍标签
- 新增统一的 `GainfulBottomSheet`，交易详情与仪表盘盈亏详情改用统一弹层，支持内容/全屏高度、系统安全区与滑动关闭

#### 设置
- 统一设置页设计：账户卡片、交易时段、偏好、数据与关于分区使用一致的行样式与字体
- 新增涨跌颜色与行情刷新间隔选项；导出交易记录增加确认与结果弹层，并展示记录数、上次导出时间与云端同步时间
- 新增退出登录确认，明确提示会清空本地交易记录和待同步数据

#### 日期与时间
- 新增统一 `PickerSheet` 弹层外壳，日期+时间、仅日期、仅时间三种模式共用
- 日历支持上下拖动切月并保持固定高度；时间轮盘支持吸附滚动、选择震动与常用时间快捷项

#### 导航
- 重绘五个导航图标，统一底栏/侧栏切换动画并新增图标按压反馈
- 调整底部导航为 仪表盘 / 持仓 / 关注 / 交易 / 设置，并将「记录」更名为「交易」

### 修复问题

- 修复输入框获得焦点时被键盘遮挡的问题：Android 改为 `adjustResize`，登录与注册页按 IME 高度滚动到完整输入框
- 修复交易月份头部统计未右对齐的问题，窄屏或大字号下自动换行
- 修复导航胶囊在 RTL 下平移方向错误、快速切换时弹簧速度清零，以及进场延迟不遵循系统动画倍率的问题

### 重构

- 关注列表移除「显示持仓」筛选，始终展示全部关注股票并保留行内持仓徽标
- 统一底部弹层实现，交易详情与盈亏详情不再使用 Material3 `ModalBottomSheet`
- 桌面端移除自定义 `createDmg` 任务，统一使用 jpackage 的 `packageDmg`
- 同步 README、AGENTS 与股票计算规则文档至当前架构

### 构建与依赖

- Android versionCode 升级到 9，应用版本升级到 1.3.2
- iOS MARKETING_VERSION 升级到 1.3.2，CURRENT_PROJECT_VERSION 升级到 9

## [1.3.1] - 2026-12-03

### 新增功能

#### 关注列表
- 拖拽排序切换槽位时新增触感反馈
- 优化列表交互与边缘遮罩：页面固定不再整体滚动，金色弧形遮罩覆盖隐藏行，自动滚动仅在 84dp 边缘带内触发
- 列表短于视口时卡片随最后一行收缩，脚注紧跟列表内容

### 修复问题

- 折线图趋势线和网格/基线细线改用密度无关的 dp 单位并钳制到至少一个物理像素，修复低密度屏幕上线条过细的问题
- 修复年度盈亏标签月份未补零的问题
- 裁剪关注行 Sparkline，避免零基线渗入相邻条目

### 重构

- 统一基于状态的输入框组件并修复重置行为

### 构建与依赖

- 升级 Kotlin 多平台技术栈：Kotlin 2.4.21、AGP 9.5.3、Compose Multiplatform 1.13、Ktor 3.6.2、Room 2.8.5、Exposed 1.6.1
- 收紧头像上传读取大小限制，并可靠释放 multipart 分片
- 桌面端 KSafe 存储增加命名空间，macOS 默认使用软件密钥库
- 新增桌面存储和头像上传回归测试
- Android versionCode 升级到 8，应用版本升级到 1.3.1
- iOS MARKETING_VERSION 升级到 1.3.1，CURRENT_PROJECT_VERSION 升级到 8

## [1.3.0] - 2026-12-01

### 新增功能

#### 关注列表
- 新增关注列表页面，支持股票搜索、关注、持仓筛选和行情时间展示
- 支持编辑模式下拖拽排序，并在取消关注前显示确认弹窗
- 关注列表顺序使用本地 DataStore 持久化，行情数据可离线展示并在后台刷新

#### UI
- 新增关注页底部导航入口和星形导航图标
- 提取通用 Sparkline 组件，复用在持仓卡片和关注列表中

### 修复问题

- 修复拖拽松手后邻近条目抖动、同一位置连续拖拽选中旧条目和自动滚动目标位置错误
- 避免旧行情回推覆盖新的排序，并在排序或删除失败时恢复可靠状态
- 修复关注列表重排可能误删新条目或恢复已删除条目的问题
- 关注列表本地成员和顺序不再等待行情网络请求完成后才显示

### 构建与依赖

- Android versionCode 升级到 7，应用版本升级到 1.3.0
- iOS MARKETING_VERSION 升级到 1.3.0，CURRENT_PROJECT_VERSION 升级到 7

## [1.2.1] - 2026-07-26

### 新增功能

#### UI
- 改进持仓详情和盈亏概览标签

#### 网络
- 为公共 HTTP 客户端添加平台标识 User-Agent

#### Server
- 将交易时间字段从 String 改为 Long (epoch 毫秒)
- 将 tradeDate 从 date 改为 datetime

### 修复问题

- 执行数据库迁移语句并修复 tradeDate ISO 格式
- 处理启动时 API 失败，优雅降级
- 升级 upload-artifact 到 v5 以兼容 Node.js 24
- 修复 release 工作流中的 heredoc 语法

### 重构

- 服务器使用 Long epoch 毫秒存储交易时间

### 构建与依赖

- 新增 macOS DMG 打包任务 (含 Applications 快捷方式)
- 新增 update-docs skill 用于文档更新

### 文档

- 更新 README 和 AGENTS 文档
- 添加交易时间字段格式说明
- 添加平台标识 User-Agent 说明

## [1.2.0] - 2026-07-21

### 新增功能

#### UI
- 新增平板/大屏导航栏 (Navigation Rail) 支持

#### Server
- 新增 Ktor 后端服务器，支持认证、交易和用户管理
- 优化 Swagger 规范和日志配置

#### 认证
- 实现 Access Token + Refresh Token 双 token 认证，使用 KSafe 加密存储

#### 数据同步
- 新增服务器同步功能，支持同步队列和登录过期处理

#### 账户
- 新增用户认证和账户管理功能

#### DataStore
- 迁移到 Proto DataStore (Wire protobuf)

#### Dashboard
- 新增标签切换动画和交易前日期样式
- 优化 PnL 概览导航和详情点击

#### Common
- 从 local.properties 提取服务器地址到 BuildConfig

### 修复问题

- 简化 token 刷新逻辑，移除未使用的 session expiresAt

### 重构

- 简化服务器会话架构，使用 session ID 作为 refresh token jti
- 将股票价格轮询移至 Dashboard 并添加同步倒计时
- 重写交易同步逻辑，采用 pull-first-then-push 和 DataStore 时间戳
- 提取 api:contract 模块并重构网络层

### 构建与依赖

- 新增 GitHub Actions release 工作流，简化构建脚本
- 新增 Docker 容器化和 Shadow fat JAR 构建

### 文档

- 添加服务器文档并更新项目结构

## [1.1.0] - 2026-07-12

### 新增功能

#### UI
- 新增 KLineChart K 线图组件，支持蜡烛图、MA 均线、成交量柱、十字光标和工具提示
- 新增可复用 LineChart 折线图组件，替换所有内联图表实现
- PnL 概览区域改版，新增关键指标网格展示

#### Dashboard (仪表盘)
- 使用聚合日内 PnL 数据优化图表展示

### 修复问题

- 修复 formatMinimumFractionDigits 精度问题

### 重构

- 优化 LineChart 和 HoldingCard 在桌面端的展示效果

### 构建与依赖

- 升级 Gradle 至 9.6.1 并修复废弃警告

## [1.0.2] - 2026-07-07

### 新增功能

#### Dashboard (仪表盘)
- PnL 概览卡片
- 基于 K 线数据的真实 PnL 计算，替代模拟数据
- 股票详情弹窗，展示持仓和交易信息
- PnL 详情改用 ModalBottomSheet 展示

#### 持仓
- 持仓热力图替换为 squarify treemap 布局，提升可读性

#### Widgets (小组件)
- Android 和 iOS 小组件，展示当日盈亏
- Android 小组件尺寸优化为 2x2/2x4
- 小组件支持即时刷新和后台同步

#### UI
- 所有文本/Emoji 图标替换为矢量 XML drawable

### 修复问题

- 统一各页面底部间距和屏幕内边距一致性
- 禁用 R8 full mode 修复 release 构建中 Glance 小组件渲染问题

### 重构

- PnL 计算引入缓存机制，分离计算与查询

### 构建与依赖

- GitHub Actions 添加 spotlessCheck 代码格式化检查

### 文档

- 添加股票计算规则文档
- 更新项目文档

## [1.0.1] - 2026-06-30

盈迹 v1.0.1 是第一个正式发布版本。这是一款 Kotlin Multiplatform + Compose Multiplatform 投资组合管理应用，支持 Android、iOS 和 Desktop 三端。

### 新增功能

#### 核心架构
- 基于 Clean Architecture 的模块化架构，包含 core、feature、shared 三层结构
- Navigation3 导航框架，支持多端共享导航逻辑
- DataStore 用户偏好存储模块
- Koin 依赖注入框架集成
- GitHub Actions CI/CD 工作流，支持单元测试和构建验证

#### Dashboard (仪表盘)
- 实时展示投资组合数据，连接数据库和网络数据源
- 每日盈亏 (PnL) 卡片，直观展示当日收益

#### Holdings (持仓)
- 热力图式持仓展示，紧凑卡片设计
- 股票详情页面，支持导航跳转
- 已平仓列表展示
- 涨跌颜色方案自定义设置

#### Transactions (交易)
- 交易记录页面，支持资产搜索
- 新增交易界面，支持快速选择持仓资产
- 日历对话框日期选择器，替代文本输入
- 交易日期字段和 UUID 唯一标识
- 按交易日期排序，持仓按数量排序

#### Settings (设置)
- 频率选择器和时间选择器
- CSV 导入功能，支持重复检查、删除对话框和资产信息补全
- 益损颜色方案设置

#### UI 组件
- TimePicker 滚轮选择器组件
- DateTimePicker 组合日期时间选择器
- GainfulTopAppBar 顶部导航栏组件
- GainfulDialog 对话框组件
- 可复用按钮组件 (NavButton, PrimaryButton, SecondaryButton, SelectChip, SquareIconButton)
- BottomBar 底部导航栏组件
- ScreenScaffold 屏幕容器组件
- 设计系统模块 (core/designsystem)，统一管理 UI 组件

#### 数据层
- 东方财富 (EastMoney) API 客户端，实现股票数据获取
- Room 数据库，支持 BundledSQLiteDriver 跨平台
- 股票价格缓存和后台刷新
- iOS CsvFileUtil 原生 UIKit 实现

#### 国际化
- 多模块字符串本地化，支持中文和英文
- 应用名称本地化为 "盈迹"

#### 平台
- Android 图标设计
- Desktop 构建配置
- Android core/common 模块集成 android.icu

### 修复问题

- 修复导航栏 ViewModel 泄漏和 TopLevelBackStack removeLast 错误
- 修复 ViewModel 在组合重建时丢失的问题
- 修复 DatePicker 月份跨年导航崩溃
- 修复 CalendarDialog 月份切换时的高度动画问题
- 修复 formatDecimal 浮点精度错误，改用整数运算
- 修复交易记录排序和持仓芯片排序问题
- 修复持仓 sparkline X 轴方向
- 修复 iOS RoomDatabaseConstructor 问题
- 禁用 Android 预测性返回手势
- 禁用全局水波纹效果 (NoOpIndication)

### 重构

- 重新组织项目结构，引入 feature 子包和 Route 抽象
- 提取 GainfulScaffold 到 core/designsystem 模块
- 提取 BottomBar 到 core/ui 模块
- 提取 reusable button components 到 core/ui 模块
- 统一对话框模式，提取 GainfulDialog
- 集中化数字和日期格式化到 core/common
- 简化 TransactionCard 组件
- 重新设计设置页面布局
- 导航重构为 nowinandroid 模式，使用 entry providers

### 构建与依赖

- 添加 release 构建脚本，支持 R8 混淆和 ProGuard
- 简化 release 签名配置
- 添加 spotless 和 ktlint 代码格式化
- 替换废弃的 androidLibrary 块
- 更新 GitHub Actions 到 v7/v5/v6，支持 Node.js 24

### 文档

- 更新 README 和 AGENTS.md
- 添加 UI 组件参考文档
- 添加 ViewModel 重建修复文档 (MIUI 主屏幕启动)
- 添加 Screen Composition 规则

## [1.0.0] - 未发布

初始版本（内部开发）。
