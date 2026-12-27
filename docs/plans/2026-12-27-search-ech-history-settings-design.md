# NodeFlow 新功能与设置重构设计文档

> **日期**：2026-12-27
> **范围**：SOV2EX 站内搜索、浏览历史（含 Room v1→v2 迁移）、ECH 并发测速与节点优选、设置界面 Material 3 Expressive 全面重构

---

## 一、目标、非目标与设计原则

### 目标
1. **补齐高频核心功能**：新增 SOV2EX 站内搜索与本地浏览历史，增强日常找帖与回溯体验。
2. **升级 ECH 实用度与可观测性**：基于现有纯 Kotlin + Conscrypt + DoH 链路，实现多候选并发真实 TLS+ECH 握手测速、自动/手动节点优选及 4 个 V2EX 域名逐项加密体检。
3. **重构设置信息架构**：采用纯正 **Android Material 3 Expressive** 视觉语言重构设置体系，解决当前单页过长、层级扁平、难以承载 ECH 测速等复杂配置的问题。

### 非目标与反目标
- **绝不抄袭 iOS / v2pal 界面**：仅借鉴功能能力边界，所有布局、组件层级、交互与配色均遵循 Material 3 Expressive 与 NodeFlow 既有设计系统（`NodeFlowTheme`、`NodeFlowShapes`、`NodeFlowMotion`）。
- **保持圆形用户头像不变**；**不修改首页与节点列表的已读标题颜色**（浏览历史仅作为「我的」页独立入口展示）。
- **不引入 Rust / NDK 原生库**：ECH 测速完全复用现有 Conscrypt + OkHttp + dnsjava 基础设施。
- **严守隐私与数据隔离**：SOV2EX 为第三方服务，请求严禁携带 V2EX Cookie 或账号凭据；`/cdn-cgi/trace` 仅解析 `h/sni/tls/http/colo`，绝不记录或展示客户端 IP 等隐私字段；Room 升级严禁破坏性迁移。

---

## 二、已确认的关键产品决策

| 议题 | 选定方案 | 放弃的备选方案及原因 |
| --- | --- | --- |
| **搜索入口位置** | **首页 `TopAppBar` 右上角搜索图标**，点击通过根 NavHost 进入全屏搜索页 | 放弃新增第 5 个底部 Tab：保持主壳底栏清爽 4 栏，与现有 `ui-navigation.md` 规范一致 |
| **浏览历史范围** | **仅在「我的」页提供独立「浏览历史」列表**（未登录同样可用），列表页不置灰已读标题 | 放弃首页/节点列表已读置灰：保持主信息流视觉纯净，减少列表每行额外状态订阅 |
| **设置界面架构** | **M3 Expressive 大标题（`LargeTopAppBar`）+ 圆角分组卡片 + 3 个独立二级子页**（ECH 测速优选 / 内容与图床 / 存储与数据） | 放弃单页平铺或仅拆 ECH 一页：避免主设置页持续膨胀，三二级页职责高度内聚且易于扩展 |

---

## 三、分模块架构与界面设计

### 模块 1：浏览历史与 Room v1 → v2 迁移

#### 1.1 数据库与迁移设计
- `NodeFlowDatabase` 版本从 `1` 升级为 **`2`**，导出 schema 至 `app/schemas/app.mystery0.nodeflow.core.database.NodeFlowDatabase/2.json`。
- 新增表 `browsing_history`（`BrowsingHistoryEntity`）：
  - `topicId: Long`（主键）
  - `title: String`
  - `nodeName: String`
  - `nodeTitle: String`
  - `authorUsername: String`
  - `avatarUrl: String?`
  - `replyCount: Int`
  - `viewedAtEpochSeconds: Long`（建立索引 `index_browsing_history_viewedAtEpochSeconds`）
- 在 `DatabaseModule` 注册显式 **`MIGRATION_1_2`**（仅执行 `CREATE TABLE IF NOT EXISTS browsing_history (...)` 与索引创建），保持零破坏性迁移。
- 扩展 `DatabaseMigrationPolicyTest`：在真实 SQLite 临时文件上写入 v1 版本草稿与缓存数据，经 `MIGRATION_1_2` 打开 v2 数据库，断言原有草稿/缓存 100% 保留且 `browsing_history` 可正常读写。

#### 1.2 业务边界与交互
- **记录时机**：`TopicDetailViewModel` 成功加载有效主题详情后，通过 `RecordBrowsingHistoryUseCase` 异步写入/更新该主题的 `viewedAtEpochSeconds`；自动按上限 **500 条**裁剪最旧记录。**写入异常捕获并记英文日志，绝不影响主题详情正常展示**。
- **账号无关**：本地阅读记录不绑定登录态，未登录和已登录均可在「我的」页访问与管理，登出与清除常规缓存不自动删除浏览历史（存储二级页提供独立的「清除浏览历史」入口）。
- **页面设计（`feature/history`）**：
  - 入口：「我的」页 `AccountMenu` 卡片内展示「浏览历史」（已登录顺序：收藏主题 → 浏览历史 → 设置；未登录顺序：浏览历史 → 设置）。
  - 路由：`NodeFlowDestinations.BrowsingHistory = "browsing-history"`（根 NavHost 全屏页）。
  - 界面：顶部栏含标题“浏览历史”与右上角“清空”操作（`error` 警示色二次确认弹窗）；列表顶部提供紧凑本地过滤搜索框（按标题/节点/作者过滤）；列表项复用 `TopicListItem` 风格并支持右侧删除单条或长按移除，展示“浏览于 X 分钟前 / MM-dd HH:mm”，点击直达 `TopicDetail`。

---

### 模块 2：SOV2EX 站内搜索

#### 2.1 网络隔离与协议契约
- 在 `core/network` 提供独立的**匿名 `OkHttpClient`**（限定命名如 `sov2exClient`）：**不挂载 `V2exCookieJar`、`AuthInterceptor`、`EchRouting`**，配置合理连接/读取超时（10s），发送 `Accept: application/json`。
- 接口：`GET https://www.sov2ex.com/api/search`
  - 查询参数：`q`（必填关键词）、`from`（偏移）、`size=20`、`sort`（`sumup` 综合 / `created` 发帖时间）、`order`（`0` 降序 / `1` 升序）、可选 `node`（节点名精确过滤）、可选 `username`（发帖人精确过滤）。
- 数据分层：`Sov2exApi` / `Sov2exRemoteDataSource` → `SearchRepository`（Paging 3 `Sov2exPagingSource` + 本地最近搜索词 DataStore 存储，上限 15 条，去重前置）→ `SearchTopicsUseCase` / `SearchHistoryUseCase` → `SearchViewModel`。

#### 2.2 界面与交互设计（`feature/search`）
- 入口：首页 `HomeScreen` 的 `TopAppBar` 右上角新增搜索图标（位于刷新图标左侧），点击跳转根 NavHost `NodeFlowDestinations.Search = "search"`。
- 界面草图（纯正 Material 3）：
  ```text
  ┌──────────────────────────────────────────┐
  │ ←  [ 搜索 V2EX 主题…             (×) ]   │  <- M3 顶部内嵌搜索栏，支持 IME 搜索键
  ├──────────────────────────────────────────┤
  │ [✓ 综合] [最新] [节点: 全部▾] [作者: 全部▾]│  <- 水平滚动 FilterChip 排序与筛选栏
  ├──────────────────────────────────────────┤
  │  (未搜索时)                              │
  │  最近搜索                       [清空]   │
  │  [Claude] [Android] [宽带症候群]         │  <- FlowRow InputChip（可点击回填/×删除）
  │                                          │
  │  (有结果时)                              │
  │  共约 1,240 条结果                       │
  │  ┌────────────────────────────────────┐  │
  │  │ 主题标题（高亮/粗体两行）       42 │  │
  │  │ 正文摘要片段（最多两行淡色预览）   │  │
  │  │ author · 12-25 18:30              │  │
  │  └────────────────────────────────────┘  │
  └──────────────────────────────────────────┘
  ```
- 排序/筛选变更且已有关键词时自动重新触发分页搜索；空关键词显示搜索历史与引导；支持加载态（`ScreenStateContent` Expressive `LoadingIndicator`）、错误重试、空结果提示、分页底部 `LinearWavyProgressIndicator`。点击任意结果跳转现有 `TopicDetailScreen`。

---

### 模块 3：ECH 并发测速、节点优选与加密体检

#### 3.1 核心引擎升级（`core/network/ech`）
基于现有 `EchDns`、`EchTls`、`EchRouting` 渐进升级，保持对外 OkHttp `Interceptor` 零破坏：
1. **候选池扩容与去重（`EchDns`）**：
   - 遍历 `builtInResolvers + fallback`（系统 DNS、阿里 DoH、腾讯 DoH、用户自定义备用 DNS），收集 `targetHost` 与 `cloudflare-ech.com` 的去重候选列表（按 `InetAddress` 去重，最多保留 **12 个**公网候选 IP，记录每个候选的来源解析器标识与 TTL）。
2. **真实 TLS+ECH 握手并发测速（`EchTls` + `EchRouting`）**：
   - `EchTls.probe(host, candidate)` 建立无 Cookie 匿名临时连接，计时发起真实 **TLS 1.3 ECH 握手 + `GET https://$host/cdn-cgi/trace`**，校验 `sni=encrypted` 与 `h=$host`，并提取 `latencyMs`、`colo`（机房代码如 `HKG`/`SIN`）、`tls`（如 `TLSv1.3`）、`http`（如 `http/2`）。**严格丢弃 `ip=` / `uag=` / `loc=` 等可能含用户信息的字段**。
   - 使用协程信号量（`Semaphore(3)`）3 路并发探测全部候选节点（单节点 3s 超时，整轮测速总超时 8s），收集所有可用节点并按 `latencyMs` 升序排列。
3. **自动优选 + 手动节点锁定**：
   - `SettingsStore` 新增 `ech_preferred_ip`（空字符串表示「自动优选」）。
   - 选路优先级：若用户配置了 `echPreferredIp` 且在本次测速可用节点中存在，则优先走该 IP；否则自动选择延迟最低节点（并在快照中标记已自动回退）。
   - 切换节点后立即更新主站和图片拦截器缓存的连接路由，无需重启 App。
4. **逐域名加密体检**：
   - 对 4 个受管 V2EX 域名（`www.v2ex.com`、`cdn.v2ex.com`、`i.v2ex.co`、`i.v2ex.com`）逐项通过当前选定 ECH 链路请求 `/cdn-cgi/trace`，实时回传每个域名的 `Encrypted / Plaintext / Failed` 状态、耗时与 `TLS · HTTP · 机房` 详情（支持中途取消）。
5. **领域状态契约（`domain/settings/EchConnection.kt`）**：
   - 保留 `status: StateFlow<EchStatus>` 兼容（或由 `snapshot: StateFlow<EchSnapshot>` 派生），新增操作接口：`speedTest()`（并发测速并重新优选）、`selectNode(ip: String?)`（切换手动/自动优选）、`inspectDomains()`（执行 4 域名逐项体检）。

---

### 模块 4：设置界面 Material 3 Expressive 全面重构

#### 4.1 视觉语言与设计规范（纯正 M3 Android，无 iOS 痕迹）
- **顶栏**：使用 `LargeTopAppBar` + `TopAppBarDefaults.exitUntilCollapsedScrollBehavior()`，大标题下滑收起为标准标题栏，匹配 Android 15/16 系统设置与 Pixel 原生应用质感。
- **分组卡片**：页面背景使用 `MaterialTheme.colorScheme.surface`，每组设置放入独立的 `Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow)` 圆角分组卡片，组上方放置 `labelLarge` + `primary` 分组小标题，卡片内部条目间使用 `HorizontalDivider(modifier = Modifier.padding(start = 56.dp), thickness = 0.5.dp)`，彻底摒弃旧版全宽硬分割线堆叠。
- **强调主开关卡片（M3 Expressive Main Switch）**：在 ECH 二级子页顶部，使用 `primaryContainer` / `surfaceContainerHighest` 胶囊大卡片作为「启用 ECH 直连」总开关（与 Android 系统设置二级页一致），视觉层次鲜明。

#### 4.2 信息架构与导航路由

新增 3 个根 NavHost 二级设置路由（复用现有视差转场）：
- `NodeFlowDestinations.Settings = "settings"`（主设置页）
- `NodeFlowDestinations.SettingsEch = "settings/ech"`（ECH 测速与节点优选）
- `NodeFlowDestinations.SettingsContent = "settings/content"`（内容与图床）
- `NodeFlowDestinations.SettingsStorage = "settings/storage"`（存储与数据）

主设置页结构草图：
```text
┌──────────────────────────────────────────┐
│ ←                                        │
│ 设置                                     │  <- LargeTopAppBar（滚动折叠）
├──────────────────────────────────────────┤
│ 外观                                     │
│ ╭──────────────────────────────────────╮ │
│ │ ◐ 深色模式                           │ │
│ │   [✓ 跟随系统] [浅色] [深色]          │ │  <- FlowRow FilterChip（自适应大字号）
│ │ ──────────────────────────────────── │ │
│ │ ✦ 动态颜色                     [开关] │ │
│ ╰──────────────────────────────────────╯ │
│                                          │
│ 网络                                     │
│ ╭──────────────────────────────────────╮ │
│ │ 🛡 ECH 加密直连   [HKG · 78ms]   ›  │ │  <- 实时状态胶囊 + 进入二级页
│ ╰──────────────────────────────────────╯ │
│                                          │
│ 内容与图床                               │
│ ╭──────────────────────────────────────╮ │
│ │ 🖼 内容浏览与图床                ›  │ │  <- 副标题摘要：V2EX 图床 · Polish 标签已开启
│ ╰──────────────────────────────────────╯ │
│                                          │
│ 通知与数据                               │
│ ╭──────────────────────────────────────╮ │
│ │ 🔔 新消息提醒                  [开关] │ │  <- 保留 Android 13+ 权限检查逻辑
│ │ ──────────────────────────────────── │ │
│ │ 🗄 存储与数据                    ›  │ │  <- 副标题摘要：清理缓存、浏览与搜索历史
│ ╰──────────────────────────────────────╯ │
│                                          │
│ 关于                                     │
│ ╭──────────────────────────────────────╮ │
│ │ NodeFlow  v0.1.6 (230)               │ │
│ │ 现代 Android V2EX 第三方客户端       │ │
│ │ 隐私政策 · Apache License 2.0        │ │
│ ╰──────────────────────────────────────╯ │
└──────────────────────────────────────────┘
```

#### 4.3 三个独立二级子页职责
1. **ECH 测速与节点优选（`settings/ech`）**：
   - 顶部 M3 Expressive 主开关卡片：「启用 ECH 加密直连」；
   - **当前连接与测速卡片**：展示当前节点（自动优选 / 手动锁定）、IP、机房 `colo`、延迟 `ms`，右侧/底部提供「重新测速」Tonal 按钮（测速期间使用定尺寸进度圈与禁用态）；
   - **节点列表卡片**：可展开/收起，首项为「自动优选（推荐）」，下方按延迟升序列出所有可用节点（IP + 机房标签 + 延迟 `ms` + 单选态），点击即可切换；
   - **逐域名加密体检卡片**：提供「检测 4 个域名」按钮，逐项展示 `www.v2ex.com`、`cdn.v2ex.com`、`i.v2ex.co`、`i.v2ex.com` 的加密态标签（绿色已加密 / 警告未加密 / 红色失败）与 `TLS · HTTP · 机房 · 延迟`；
   - **备用 DNS 服务器卡片**：展示当前配置的备用 DNS（未配置时显示“仅使用内置 DNS”），点击弹出原有校验弹窗编辑保存。
2. **内容与图床（`settings/content`）**：
   - **回复图片上传图床卡片**：`FlowRow` `FilterChip` 单选（带勾选图标与禁用/未知状态提示）；
   - **自定义图床域名卡片**：说明已内置域名、右上角 `+ 添加` 按钮、已添加域名列表及删除操作；
   - **Polish 用户标签卡片**：开关 + 「立即同步」按钮 + 上次同步时间。
3. **存储与数据（`settings/storage`）**：
   - **清除应用缓存卡片**：清除主题/节点/用户缓存（明确说明保留草稿、浏览历史、设置与登录态）；
   - **清除浏览历史卡片**：显示当前历史条数，点击弹出警示色二次确认弹窗；
   - **清除搜索历史卡片**：一键清理本地最近搜索词。

---

## 四、分阶段实施规划（4 个独立验收包）

每阶段均串行执行 Gradle 构建与测试，并通过模拟器实机视觉与交互验收后再推进下一阶段：

| 阶段 | 范围 | 核心交付与测试重点 |
| --- | --- | --- |
| **阶段 A** | **Room v1→v2 迁移 + 浏览历史** | `BrowsingHistoryEntity/Dao`、`MIGRATION_1_2` + `2.json` schema、`DatabaseMigrationPolicyTest` 真实 v1→v2 升级测试、`BrowsingHistoryScreen` + 「我的」页入口 |
| **阶段 B** | **SOV2EX 站内搜索** | 独立匿名 `sov2exClient` + `Sov2exRemoteDataSource`（MockWebServer 校验不带 Cookie）+ Paging + 搜索历史 + `SearchScreen` + 首页顶栏入口 |
| **阶段 C** | **ECH 并发测速、优选与逐域名体检引擎** | `EchDns` 多源 12 候选去重、`EchTls` 真实握手耗时与 `colo` 解析、`EchRouting` 3 并发测速/手动锁定/4 域名体检、`SettingsStore` 持久化 + 完整替身与并发单测 |
| **阶段 D** | **设置界面 M3 Expressive 全面重构 & 三大二级页** | `SettingsScreen`（`LargeTopAppBar` + 圆角分组卡片）+ `EchSettingsScreen` + `ContentSettingsScreen` + `StorageSettingsScreen` + 全套设备 UI 测试（深浅色、横屏、200% 大字号）与实机视觉验收 |
