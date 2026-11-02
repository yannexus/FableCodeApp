# FableCode 交接报告

- **交接日期：** 2026-10-26
- **当前阶段：** **UI 优先阶段（ADR-013）**；M0、M1 完成，M2 工作台壳层与聊天视觉复核基本完成，接下来做 M3/M4/M5 的主要界面与状态，再填充真实逻辑
- **代码状态：** 已有可编译、可测试的 Java 骨架、ACP 服务层、命令行原型与 FableUI 主窗口；M3–M5 当前只规划 UI 骨架，权限审批、配置持久化、Git 分支切换等逻辑后置

> 本报告只写**现状、决策与下一步**。产品设计、协议细节、界面布局、日志与 i18n 规范一律以 `docs/DESIGN.md` 为准，本文不复制，避免两处漂移。
> 项目长期记忆在 `.mem/`（`MEMORY.md` 存稳定事实、`YYYY-MM-DD.md` 存逐日流水）。

## 1. 当前状态

> **2026-10-28（第十四步）：彻底修掉自绘文字发虚**
>
> 现象：个别区域文字发虚、笔画发灰像「弯曲」，而按钮上的 label 清晰锐利。
>
> 根因不是字体缺失也不是 DPI 缩放（实测 `Microsoft YaHei UI` 存在、`defaultTransform` 为 1.0 / 96 DPI），而是**抗锯齿方式不一致**：框架 `FFormPainter` 有两条文字路径——不透明表面上用跟随平台的子像素抗锯齿（本机 `awt.font.desktophints` 为 `LCD HRGB`，即 ClearType），透明表面上用灰度 `VALUE_TEXT_ANTIALIAS_ON`。框架绘制的按钮走前者，而项目里 13 处自绘文字**全部硬编码了灰度**，同一屏上就出现「按钮清晰、表格/日志发虚」。
>
> 量化验证：同一段文字在 surface 底色上渲染，灰度抗锯齿着色像素 437、平均亮度 188.3；ClearType 着色像素 756、平均亮度 150.5。笔画着墨多 1.7 倍、整体更暗实，这就是「清晰」与「发虚」的客观差别。
>
> 修法：13 处按文字底下的表面分类替换——
> - **自己填了不透明底色**（`ActivityPane`、`AgentTable` 表头、`TitleBarStrip`、`WorkspacePanel`）→ `applyOpaqueSurfaceTextHints`；
> - **依赖祖先链底色**（`WrapText`、`RichTextView`、`ComposerPanel` 占位、`InlineApprovalBlock`、`ToolActivityRow`、`DrawerTabButton`、`SettingLabel`、`EllipsisLabel`、`AgentTable` 行、`AgentEditDialog` 错误行）→ `applyTextHintsFor(g, this)` 按祖先链自动判定。
> - 窗口标题栏的两个场景此前完全没有设置提示，一并补上。
>
> 遗留说明：`TextBox` 一类由 Swing 自己绘制的文字本来就跟随平台，无需处理；本次只统一了自绘部分。`UI_DESIGN.md` §4.2 新增「自绘文字的抗锯齿（强制）」，新增 `TextAntialiasingTest` 3 项（不透明→子像素、透明→灰度、祖先链判定）钉住这个约定。全量 119 项通过，`check-i18n.ps1` 通过。

> **2026-10-28（第十三步）：原型与实现的四处细节修正（字体 / Cancel / 弹窗形态）**
>
> 用户逐条指出四处问题，先改 `design/ui-prototype.html` 再同步 Java：
>
> 1. **字体统一**：`--sans` 与 `--mono` 同族，均以微软雅黑为主（先保证中英文观感一致，字形细节留后调）。Java 侧 `FableCodeTokens` 的 `SANS` / `MONO` 从逻辑字体 `Dialog` / `Monospaced` 改为显式族名，并新增 `resolveFamily(...)` 逐候选比对已安装族——`new Font(name,...)` 对不存在的族会静默回退，不校验就不知道设没设上。对应测试 `fontsUseLogicalFamilies` 改写为 `fontsUseUnifiedFamily`（同族 + 族真实存在）。
> 2. **设置页 Cancel 只有文字**：根因是弹窗/设置页底色与 `.btn` 默认底色同为 `--raised`（`#23252c`），填充看不出来。原型给弹窗内非主色按钮改用 `#2e313a` 填充 + 明确描边；Java 侧新增 `SecondaryButton`（32 高、填充 + 描边、含 disabled 态），Agents / Logging / AgentEditDialog 三处 Cancel 统一换用它，删掉原先的 `borderless + transparent` 的 `styleQuiet`。
> 3. **弹窗里重复的关闭按钮**：原型与 Java 都移除正文右上角的 X——框架已给 JDialog 装自绘标题栏且自带关闭按钮。
> 4. **弹窗不要 footer**：改为单一整体面板（标题 / 字段 / 操作行同层流式排布），去掉分隔线与另一套底色。操作行 **Cancel 与主行动紧挨成组靠右**，不做左右两端。
>
> 顺带修掉一个实机才暴露的布局缺陷：弹窗原用 `setSize(640, 560)` 写死高度，而 560 是含标题栏的总高，内容稍长正文就装不下，一打开就挂滚动条；且原 `root.add(createBody())` 未开 grow，正文按首选高度占满会把固定 footer 挤出可视区（底部按钮整块消失）。现改为「面板给首选尺寸 + `pack()`」，并按内容计算高度（装得下不滚动，超过屏幕上限才滚，操作行恒在底部），首选高度补回框架标题栏占位。`UI_DESIGN.md` 新增 §9.2.1「弹窗形态（强制）」与 §4.2 字体族约定。
>
> 验证：`mvn -B test` 115 项全绿（4 项按环境变量跳过），`check-i18n.ps1` 通过；原型两个弹窗 + 默认场景截图核对，Java 弹窗实机确认无滚动条、按钮成组、字体统一。

> **2026-10-28（第十二步）：设置页落地（M4 UI）+ 「原型先行」规则确立**——本轮先把规则钉死：**原型里没画出来的界面或状态，先补 `design/ui-prototype.html`（含可通过 `#场景名` 直接打开的场景入口），经确认后再写 Java**；`UI_DESIGN.md` 的文字规范只约束「画成什么样」，不能替代「原型里可见」。写进 `UI_DESIGN.md` §16.5 第 0 步与 `.agents/TODO.md` 执行前提。
>
> 按此规则核对后发现：Agents 页的**只读态、未保存态、校验失败态、空列表态**在原型里都只是 `hidden` 元素或仅有一条 CSS，没有可见实例——于是先补四个场景（`#settings-readonly` / `#settings-dirty` / `#settings-invalid` / `#settings-empty`）连同场景按钮、状态 CSS、切换脚本，逐张截图确认后再移植。补设计时还发现一处「承诺了做不到」：只读横幅写「you can still copy the path」，而路径行只有 `Reload` + `Open` → 改为只读时 `Open` 换成 `Copy path`（`Reload` 保留）。
>
> Java 侧新增 `ui/settings` 包：`SettingsView`（左导航 200 + 内容列限宽 840 居中）、`SettingsNav` / `SettingsBody`（纵向滚动、宽度跟随视口）/ `SettingsPage`、`AgentsPage`（路径行 + 只读横幅 + 五列只读表格 + 工具栏 + 保存区）、`LoggingPage`（即时生效 / 下次启动生效两组，两个内容记录开关**默认关**）、`AboutPage`（运行信息 + 许可两张键值表，语言只读）、`AgentEditDialog`（640 宽，args 原样不按空格拆分，校验失败保留输入）。控件 `MiniButton` / `SegmentedControl` / `SwitchToggle`（30×17 自绘，避开框架焦点内边距撑高设置行）/ `TokenBadge` / `RadioDot` / `SettingLabel` / `ConfigPathRow` / `ReadOnlyBanner` / `AgentTable`，共享 `ui/component/WrapText`。接线：`CenterHost` 让聊天与设置互斥切换（进设置收左面板与 Git、关抽屉），设置齿轮可再次点击返回，状态栏切成「Settings · 分区」，`CenterPanel.state()` 单点持有会话状态供返回时恢复。
>
> 修掉的实现缺陷（都是先跑起来才暴露的）：`AgentTable` 行容器用 `FStack` 会把行压成 0 高（改用空布局统一算行高）、`LoggingPage` 把已本地化文案当 key 二次取（日志 3 条 `i18n_missing_key`）、`AgentEditDialog` 正文滚动区从未获得 bounds（整片空白）、并排两栏字段被压成 8px（改用等分容器）、About 键值行右侧按钮贴边（补左右内边距）。测试 `SettingsViewTest` 12 项，全量 114 项全绿，`check-i18n.ps1` 通过。偏差登记 D-014（四种状态原型未画，已补）、D-015（只读态 Open → Copy path）。

> **2026-10-28（第十一步）：错误/通知展示落地（M3 UI 收尾）**——新增 `ui/conversation` 的 `ErrorSeverity` / `ErrorActionKind` / `ErrorAction` / `ErrorNotice` 与视图 `ErrorNoticeBlock`，`ConversationItem` 扩到五种（sealed 保证 switch 漏分支编译失败）。错误块按 §10 分四段：语义色图标 + 一句结论 → 影响与下一步（可换行）→ 可折叠技术详情（等宽、长行横向滚动、超 10 行内部滚动、整段可复制）→ 动作行（`Open logs` 左、`Show details` 中、主行动 `Reconnect` 右）。错误**不自动消失**、不弹模态；动作只渲染模型给出的项，视图不发明按钮（§12）。`SystemNote` 补 `severity`（info / warning / error），系统通知行按级别换图标形状与文字色。状态栏新增常驻提示位：`LogSystem.isWritable()` 为假时显示「Logs are read-only; new entries stay in memory」并可点击跳日志页。顺带修掉 FAILED 在状态栏仍是绿色圆点（与标题栏红点矛盾）——新增 `StatusBar.State.FAILED`，三处状态色统一走同一映射。预览新增 `-Scenario failed`。测试 103 项（新增 6 项），`check-i18n.ps1` 通过。
>
> **2026-10-28（第十步）：行内权限审批块落地（M3 UI 起点）**——新增 `ui/conversation` 的`ApprovalRequest` / `ApprovalOption` / `ApprovalOptionKind` / `ApprovalDecision` / `ApprovalResult` 与视图 `InlineApprovalBlock` / `ApprovalResultRow`；`ConversationItem` 扩到四种，`ConversationView` 的 switch 补分支（sealed 保证漏渲染会编译失败）。审批块按原型三段式：头部（警告图标 + 标题 + 风险说明 + pending 胶囊）、可滚动详情区（Tool / Target + 复制 / Request 等宽原文 / 说明条）、固定操作行（Cancel 左，协议选项按危险度递增右排，Allow once 为主按钮）；决定后就地收起成结果行并保留在会话里。会话头新增 `Review request` 入口（有待处理时才出现）。**操作行只渲染协议给出的选项**，没有选项时只留取消；应答回传原始 `optionId`。测试 97 项（新增 12 项），`check-i18n.ps1` 通过。
>
> **2026-10-28（第九步）：日志通道列改为自适应**——原实现把通道列写死 14 字符（`[agent-stderr]` 的长度），导致即使只有 `[app]` / `[acp]` 也让消息列右移约 36px。改为按当前可见内容取最长通道名，下限 9 字符（原型 68px 通道列在等宽 12px 下的等效宽度）；宽度变化时整篇重排，但若内容未变则保住用户当前阅读行，跟随末尾时仍贴底。关闭偏差 D-009，新增 `LogsPaneColumnTest` 3 项（共 85 项）。
>
> **2026-10-28（第八步）：底部抽屉落地**——新增 `ui/diagnostics`：`DrawerPanel`（默认收起、展开 200、开合不抢焦点）、`DrawerTabButton`（图标 + 文案 + 激活下划线）、`ActivityPane`（时间/状态/工具/目标/耗时五列，与对话流共用 `ToolActivity`）、`OutputPane`（脱敏 stderr 只读视图，明确不显示 ACP 报文）、`LogsPane`（内存环形缓冲、级别“不低于”过滤、通道过滤、Follow、Clear view 只清视图、Open directory 真实可用、Export 未实现故禁用并说明）。状态栏 Logs / Activity 按钮接线并随开合高亮；原型 running 场景默认展开 Activity。测试 82 项（新增 8 项），`check-i18n.ps1` 通过。
>
> **2026-10-28（第七步）：跟进 FableUI 0.1.1 复查修复**——框架侧同日修复了 `FEmpty` 操作区盖住多行描述、`FSplitter` 折叠后拖拽预算与结构不变量、`FButtonUI` 加载指示器/度量同步、SVG 严格解析等问题。本项目用重建后的 0.1.1 重新编译并跑测试（74 项全绿），关闭偏差 D-007：空态按原型补回示例行动（点击只填草稿并聚焦，不直接发送）；同时更正 `FButtonUI.setMinWidth` 的过期注释（0.1.1 复查起对 PRIMARY 形态已生效，按钮宽度仍按当前字体度量现算以适配缩放）。
>
> **2026-10-28（第六步）：颜色 token 收敛到 CSS（ADR-015）**——`FableCodeTokens` 从 `static final Color` 字面量改为按主题键读取的方法，色值唯一来源是 `theme/fablecode-theme.css` 的 `--fc-*` 命名空间（20 个变量）；顺带修掉标题栏系统按钮底色与标题栏不一致（框架 `var(--title-background)` 在解析期定值，不跟随本文件覆盖）；组件里 3 处残留的 hover/危险字色字面量一并收进 token。渲染逐像素不变（同一场景截图 `diffPixels=0`）。新增 `FableCodeTokensTest` 做 `KEY_*` ↔ `--fc-*` 双向校验，测试 74 项。
>
> **2026-10-28（第五步）：conversation 模块落地**——新增 `ui/conversation`（消息流、Markdown 子集、代码块、工具活动行、输入器）与 `ui/component`（`TextFit`、`IconHolder`）；中央区改为「会话头 → 消息流 → 输入器」，空态换成原型文案；输入器具备自动增高、Enter / Shift+Enter / Ctrl+Enter、IME 组合保护、Send ↔ Stop 稳定宽度；新增预览入口 `-Dfablecode.preview=` 与 `scripts/preview-ui.ps1`，四场景截图比对并修复 8 处偏差。测试 71 项（新增 22 项），`check-i18n.ps1` 通过。
>
> **2026-10-27（第四步）：按原型复核并修偏差**——标题栏左偏移 73px（框架空标题区）、三处监听器布局首帧 0 宽、输入器列 0 宽、空态字号 14/13、Details 文字被裁、长文本无省略号，共 6 处；其中 3 处是框架修复（空标题区收起、无边框按钮首选宽度计入内边距、空态描述字号可设），已随 0.1.0 落地。
>
> **2026-10-27（第三步）：已迁移到 FableUI 0.1.0**——按钮全部回归 `FButtonUI`（自定义度量 + 四态配色）、图标改走框架 SVG 注册表、左右面板改用 `FSplitter` 折叠（开合不重建中央区）、消息列改用 `FCenterColumn`、空态改用 `FEmpty`；标题栏高度偏差 D-001 与图标偏差 D-002 关闭，新增 D-003/D-004 待评审。测试 49 项全绿。
>
> **2026-10-27（第二步）：M2 UI 重建已开工**——`App` 与 `ui/workbench` 骨架已落地并实机运行：标题栏内容、双活动栏、左 Workspace / Agent Session、右 Git 只读面板、中央空会话态 + 输入器外壳、状态栏。conversation 真实消息流、行内审批、底部抽屉、设置页仍是下一步。
>
> **2026-10-27：现有 UI 代码已全部删除**（`App` 入口、整个 `ui` 包、UI 测试、权限预览脚本），准备按 `UI_DESIGN.md` + `design/ui-prototype.html` 重构。本节下方关于 M2 界面与 GUI 验证的记录属于**已删除实现的历史记录**，只用于追溯，不代表当前代码状态。当前可运行的是 `FableCodeCli`（`scripts/run-cli.ps1`）。

- **已完成**：开发文档通读并提炼；FableUI 0.0.4 依赖接入并验证可解析；长期记忆建立；Git 仓库初始化并推送 Gitee 私有仓库（`master`）；**M0 工程基线收尾**（`release=25`、插件固定版本、Jackson、JUnit 5、包骨架、资源文件）；**M1 ACP 原型**：
  - 子进程管理、stderr 泵、JSON-RPC 连接与请求匹配；
  - `initialize` / `session/new` / `session/prompt` / `session/cancel` 真实 OpenCode 往返；
  - `session/request_permission` 服务层处理、默认拒绝、取消待处理权限；
  - 用户配置 `<appRoot>/acp/acp.json` 加载与内置模板回退，日志记录来源；
  - 命令行入口 `FableCodeCli` + `scripts/run-cli.ps1`，i18n 提示与错误摘要；
  - 异步文件日志（6 通道、脱敏、轮转、ERROR 汇总）；
  - 取消、stdout EOF、进程提前退出、超时、无效 JSON、权限批准/拒绝等测试；
  - 端到端任务：Agent 读取项目文件并解释用途，日志可定位完整往返与配置来源。
  - ~~**M2 界面**：`App`、`FableCodeFrame`、`ChatPanel`、`BottomPanel`、`AcpChatController`~~（已删除，见 §7.3）。
  - ~~**M2 对话视觉复核**：You / Agent 角色标签、跨增量 Markdown 代码围栏、等宽代码块、居中空对话提示、错误提示危险色、输入框占位与可访问名称；打开工作区不再污染对话区。~~（已删除）
  - ~~**M2 工作台壳层**：左右活动栏、Workspace / Agent Session 切换、右侧 Git 只读面板、左侧分支条、面板收起/展开、底部日志折叠；工作区树按需加载深层目录；输入框 Enter/Ctrl+Enter 发送、Shift+Enter 换行。~~（已删除）
  - ~~**关闭修复**：`windowClosed` 统一关闭 ACP、停止定时器与 Git 执行器并 `System.exit(0)`。~~（已删除，重构时需重新实现关闭编排）
- **下一步**：按 `UI_DESIGN.md` §12 模块与 `design/ui-prototype.html` 重建 UI 骨架——先入口 `com.fablecode.App` + workbench 骨架，再 conversation（消息流 / 输入器）、再行内审批，然后 settings / Git / 分支浮层；每步截图比对原型并按 §7.4 登记偏差。UI 评审通过后才进入逻辑填充。
- **未开始**：持久化、完整 Git 面板（M4）、打包。
- **验证记录**：
  - `mvn -B test` → **42 个用例**，38 通过、4 个实时用例按环境变量跳过（未安装 `opencode` 时握手用例也会跳过）。删除 UI 代码前为 44 个（含 `ChatPanelTest` 2 个）。
  - `.\scripts\check-i18n.ps1` → `i18n static scan passed.`；`I18nTest#everyDeclaredKeyExistsInBundles` 校验 `I18nKeys` 全量 key。
  - ~~对话渲染：`ChatPanelTest` 覆盖跨增量代码围栏与行内反引号；500 个流式增量约 51 ms；100% / 150% 缩放视觉检查通过。~~（测试已随 UI 删除）
  - `FABLECODE_LIVE_PROMPT=true mvn -B test -Dtest=OpenCodeAcpLiveTest#promptRoundTrip` → 通过。
  - `FABLECODE_LIVE_PERMISSION=true mvn -B test -Dtest=OpenCodeAcpLiveTest#permissionRoundTrip` → 通过（临时 `opencode.json` 强制 bash 审批）。
  - `FABLECODE_LIVE_CANCEL=true mvn -B test -Dtest=OpenCodeAcpLiveTest#cancelRoundTrip` → 通过（权限等待中取消，`stopReason=cancelled`）。
  - `FABLECODE_LIVE_E2E=true mvn -B test -Dtest=OpenCodeAcpLiveTest#readsProjectFileAndExplains` → 通过（读取 `AcpClient.java`，日志记录 `source=user`）。
  - `.\scripts\run-cli.ps1 -Prompt "Reply with exactly the single word PONG. Do not use any tools."` → 输出 `PONG`，`target/cli-home/data/logs/` 生成 app / acp / process 日志。
  - ~~`.\scripts\run-ui.ps1`（等效 `java ... com.fablecode.App`）→ 主窗口启动，后台 `initialize` / `session/new` 成功，日志写入 `target/ui-home/data/logs/`。~~（入口类已删除，脚本待新入口重建后可用）
  - ~~GUI 真实发送：输入 “Reply with exactly: PONG”，Agent 返回 `PONG`，发送/停止按钮状态正确。~~（随 UI 删除）
  - ~~GUI 关闭：空闲与提示词运行中分别触发关闭，Java 进程均在约 1–2 秒内 `exit=0`。~~（随 UI 删除，重构需重新验证）
  - ~~GUI 深层树：程序化展开 `src/main/java/com/fablecode/...`，各层子节点按需加载；左右活动项收起/展开、Workspace/Agent Session 切换均通过。~~（随 UI 删除）
  - `mvn -B package -DskipTests` → BUILD SUCCESS。
  - JDK 25/JNA 原生访问：`java --enable-native-access=ALL-UNNAMED ... com.fablecode.App` 启动后 stderr 为空；`run-ui.ps1` / `run-cli.ps1` 已内置该参数。
  - `target/test-logs/acp-live/`：权限、取消、端到端日志均已落盘。
  - `javap -v target/classes/com/fablecode/acp/AcpClient.class` → `major version: 69`（Java 25）。

## 2. 工程现状

| 路径 | 现状 |
|---|---|
| `pom.xml` | `io.github.yannexus:fablecode:0.1.0`；`maven.compiler.release=25`；固定 `maven-compiler-plugin` / `maven-resources-plugin` / `maven-surefire-plugin` 版本；依赖 `fableui:0.1.1`、`jackson-databind:2.22.4`、`junit-jupiter:5.14.4`（test）。 |
| `src/main/java/com/fablecode/` | `acp` / `acp/protocol` / `agent` / `i18n` / `logging` / `runtime` 已有实现；`git` 已实现只读 `GitService`；`ui` 含 `theme` / `icon` / `component` / `workbench` / `conversation` / `fixture`（conversation 已可渲染消息流、代码块、工具活动行与输入器）；`workspace` / `persistence` 仍为包骨架。 |
| `src/main/resources/` | `acp.default.json`、`i18n/messages.properties`、`i18n/messages_en.properties`、`icons/.gitkeep`。 |
| `src/test/java/com/fablecode/` | 17 个测试类 + `FakeAcpAgent`：ACP 6 个（含 4 个按环境变量跳过的实时用例）、配置 / i18n / 日志 5 个、运行时 3 个、图标 2 个、对话 2 个（`MarkdownParserTest` 10 项、`ComposerPanelTest` 12 项）。共 71 项，4 项跳过。 |
| `scripts/run-cli.ps1` | 编译、生成依赖 classpath，并运行 `FableCodeCli`；日志写到 `target/cli-home/data/logs/`。 |
| `scripts/preview-ui.ps1` | 以 `-Dfablecode.preview=standard|long|running|empty` 启动主窗口，加载评审模拟对话；生产启动不传该参数即为真实空会话。 |
| `scripts/check-i18n.ps1` | 静态扫描 Java 源码中的 Swing/FableUI 文本入口，发现硬编码用户可见文案时失败。 |
| `docs/DESIGN.md` | 权威设计文档（由原 `fablecode开发文档.md` 拆分而来）。 |
| `.agents/RULES.md` | 9 条工程规约（中文注释、常量类、禁内联样式、改完同步文档、UTF-8、不确定先问、复杂逻辑先想、UI 一致、SQL 同步）。 |
| `.mem/` | `MEMORY.md` + 逐日流水。 |
| 版本控制 | 主分支 `v0.1.0`，远端 `origin` = `https://gitee.com/qsyan/FableCode.git`（**私有**）。本地与远端 `master` 均已删除，Gitee 默认分支与 `origin/HEAD` 均为 `v0.1.0`。`.idea/` 与 `target/` 不入库，`.mem/` 与 `docs/` 入库。 |

## 3. 本机环境

> 各开发机的 JDK / Maven / git / OpenCode 版本可能不同，本节**不作为硬性版本要求**；只要求 JDK 25、Maven 3.9+、系统 git、可用的 `opencode acp`。以本机命令实测为准。

- 启动前确认：`java -version`、`mvn -v`、`git --version`、`opencode --version`。
- **Maven 本地仓库位置按本机 `conf/settings.xml` 的 `localRepository` 为准**，不要假设是 `%USERPROFILE%\.m2`。
- OpenCode 需支持 `acp` 子命令（`opencode acp --help` 可验证）；模型配置与认证由 CLI 自行管理。

## 4. FableUI 0.0.4 对接事实

- **无 i18n 机制**：全库检索 `ResourceBundle` / `messages_` / `i18n` 零命中 → 文案必须走应用层 `I18n` 门面（`DESIGN.md` §15 第 12 条已预判），不要指望框架提供。
- **依赖极薄**：仅 `jna` + `jna-platform` 5.19.1（**编译期硬依赖**，`WindowController` 会加载 `NativeWindowSupport` → jlink / jpackage 必须带 JNA），JUnit 5 仅 test 范围。
- **类前缀两套**：`com.fable.components` / `com.fable.layout` 用 `F*`（`FTable`、`FSplitter`、`FTree`、`FDropdown`、`FRow`…）；`core` / `laf` / `config` / `theme` 保留 `Fable*`（`FableUI`、`FableLookAndFeel`、`FableThemeColors`、`FableLog`…）。写代码前对照源码，不要凭记忆。
- **双侧工作台所需控件齐备**：`FTable` + `FTableModel` + `FTableColumn`、`FSwitch`、`FDropdown`（分支浮层可复用）、`FSplitter` / `FSplitterPanel`、`FTree`（支持节点图标与展开箭头 provider）、`FPathField`、`FFileDialogs` / `FFileChooser`、`FMessageBox`、`FTitleBar`（含插槽）、`FTabbedPaneUI`，以及 `com.fable.layout` 的 `FRow` / `FCol` / `FStack` / `FContainer` / `FHeader` / `FFooter` / `FAside` / `FMain`。
- **颜色走主题**：`FableThemeColors` + `theme.css`。语义色作**文字前景**必须用 `semanticTextColor` 派生变体（基色当文字达不到 4.5:1），作**填充**才用基色。
- **字体族判断**不能用 `getAvailableFontFamilyNames()` 集合匹配（中文 Windows 返回本地化族名），要用 `new Font(family, PLAIN, n).getFamily(Locale.ENGLISH)` 比对。
- FableUI 自带 `FableLog`（debug 默认静默、warn 单行 stderr）。**FableCode 用自己的 `AppLog` 体系，两者不混用。**

## 5. 已拍板决策

| 日期 | 决策 | 影响 |
|---|---|---|
| 2026-10-25 | JSON 库选 **Jackson** | 全部序列化统一 `ObjectMapper`；**不得再引 Gson** |
| 2026-10-25 | FableUI 作为 Maven 依赖接入 | `io.github.yannexus:fableui:0.0.4`，已可解析 |
| 2026-10-25 | 项目版本号 `1.0-SNAPSHOT` → `0.1.0` | 与 `jpackage --app-version 0.1.0` 对齐 |
| 2026-10-25 | 长期记忆目录 `.mem/` | 与 FableUI 的 `.memory/` 区分 |
| 2026-10-26 | Jackson 落地为 `jackson-databind:2.22.4` | ADR-008 由 Proposed 改为 Accepted |
| 2026-10-26 | ACP v1 字段以官方 schema 为准 | `initialize` 使用 `protocolVersion` / `clientCapabilities` / `clientInfo`；按行分隔 JSON |
| 2026-10-26 | **UI 优先、逻辑后置（ADR-013）** | M2 UI 收尾 → M3/M4/M5 UI 骨架 → UI 评审 → 逻辑填充；里程碑编号仍表示功能域 |
| 文档 v0.8 | 首期仅英文 en-US；JDK 25；`java.util.logging`；`ResourceBundle`；调系统 `git`；`jpackage` 便携目录 | 见 `docs/DESIGN.md` |

## 6. 硬边界（违反即返工）

完整清单见 `.mem/MEMORY.md`「架构硬边界」与 `docs/DESIGN.md` §2.1 / §12。最容易踩的四条：

1. **UI 层四不许**：不许解析 JSON-RPC、不许执行 git、不许直接读写 `acp/acp.json`、不许硬编码任何用户可见字符串（含 tooltip / `AccessibleName` / 空状态 / 错误摘要）。
2. **`acp/acp.json` 写入纪律**：启动只读、不建目录、不写文件；GUI 首次保存才按需创建；原子写入（临时文件 + rename）+ 一份 `.bak`；保存前比 mtime 检测外部修改，冲突默认「取消」；只读写 `acp.json` 与 `.bak`，不扫描目录。
3. **日志不阻塞、不泄密**：UI / ACP 读线程 / Git 线程零磁盘 IO，统一进有界队列（默认 8192）由单 writer 落盘；写入前脱敏；日志只记 message key 与参数，**不记 `I18n.get()` 的返回值**。
4. **Git 受控**：固定参数、禁拼接用户输入、必须超时、不在 UI 线程跑；切分支前检查「未提交更改 → 确认」与「Agent 任务运行中 → 阻止」；`GitService` 是唯一状态源。

## 7. 下一步执行顺序

### 7.1 M0 收尾（已完成，2026-10-26）

1. `pom.xml`：`maven.compiler.release=25`、固定 compiler / resources / surefire 插件版本、资源 UTF-8、Jackson。
2. 包骨架：`com.fablecode` 下 `ui` / `acp` / `acp/protocol` / `agent` / `workspace` / `git` / `i18n` / `persistence` / `logging` / `runtime`。
3. 资源：`acp.default.json`、`messages.properties` + `messages_en.properties`、`icons/`。
4. 验收：`mvn clean compile` 通过；class 主版本 69。

### 7.2 M1 ACP 原型（已完成，2026-10-26）

已完成并验证：

- 子进程启动（Windows `.cmd` 经 `cmd.exe /d /c`）、stderr 异步泵、退出与强制回收。
- 按行 JSON-RPC 收发、请求 ID 匹配、超时、通知分发、无效 JSON 容错。
- `initialize` → `session/new` → `session/prompt` → 收 `session/update` → 关闭；真实 OpenCode 往返已通过。
- `session/request_permission`：服务层审批回调、默认拒绝、取消时统一回复 `cancelled`；真实权限往返通过。
- `session/cancel`：真实取消在权限等待阶段验证，`stopReason=cancelled`。
- 用户配置 `<appRoot>/acp/acp.json` 与内置模板回退；日志记录 `source=user` / `source=builtin`。
- `FableCodeCli` 命令行入口：支持 `--cwd`、`--agent`、`--prompt`，权限按编号确认，默认拒绝；`scripts/run-cli.ps1` 一键运行。
- `I18n` 门面、英文资源、CLI 提示与错误摘要。
- **文件日志**：`APP` / `ACP` / `AGENT_STDERR` / `PROCESS` / `GIT` / `ERROR` 分通道落盘；异步有界队列、单 writer、脱敏、按日/按大小轮转、保留期与总量清理。
- **测试**：权限、取消、stdout EOF、进程提前退出、超时、无效 JSON、错误响应、配置回退、CLI 参数；端到端任务读取项目文件并解释用途。

**验收结论**：已满足 `DESIGN.md` §13 / §7 的 M1 标准——能从 `acp/acp.json` 加载配置、连接 ACP 完成请求，日志可定位完整往返与配置来源。

### 7.3 M2 桌面聊天（UI 代码已删除，待按原型重建）

**2026-10-27 变更**：现有 UI 代码**整体删除**，准备按 `UI_DESIGN.md` + `design/ui-prototype.html` 重构。删除范围见下，均可从提交 `91b5409` 之前的版本恢复。

已删除（`git rm`）：

| 文件 | 原职责 |
|---|---|
| `App.java` | Swing 入口：日志初始化 → FableUI LAF → 主窗口 |
| `ui/FableCodeFrame.java` | 工作台骨架、左右活动栏、面板收起/展开、关闭流程 |
| `ui/ChatPanel.java` | 消息视图、流式文本、输入与发送/停止 |
| `ui/WorkspaceTree.java` | `FTree` 惰性目录加载 |
| `ui/GitPanel.java` | 右侧只读 Git 面板 |
| `ui/BottomPanel.java` | 活动 / 日志标签页 |
| `ui/AgentSessionPanel.java` | Agent 会话列表 |
| `ui/ActivityBar.java`、`ui/ActivityIcon.java` | 左右活动栏与图标 |
| `ui/PermissionDialog.java`、`ui/PermissionPrompt.java` | 模态权限审批（已废弃的交互形态） |
| `ui/AcpChatController.java` | ACP 事件 → UI 的胶水层 |
| `ui/package-info.java` | 包说明 |
| `test/ui/ChatPanelTest.java`、`test/ui/PermissionDialogPreview.java` | UI 测试与权限预览入口 |
| `scripts/preview-permission.ps1` | 权限对话框预览脚本 |

保留且**未受影响**：

- `acp` / `acp/protocol`：协议、连接、子进程、stderr 泵、请求匹配、权限回执数据结构。
- `agent`：`acp.json` 加载与校验、内置模板回退。
- `git`：`GitService` / `GitStatus` 只读状态快照。
- `i18n`：门面与 key（UI 文案 key 保留，重构时复用）。
- `logging`：6 通道异步日志、脱敏、轮转、环形缓冲。
- `runtime`：`AppPaths`、`FableCodeCli`、`PlatformCommandResolver`。
- `scripts/run-cli.ps1`、`scripts/check-i18n.ps1`、`scripts/run-ui.ps1`、`.run/FableCode.run.xml`。

> `scripts/run-ui.ps1` 与 `.run/FableCode.run.xml` 仍指向 `com.fablecode.App`。**在新入口按同一 FQN 重建之前，这两个入口会因类不存在而失败**；重建入口后无需修改脚本。

已完成（2026-10-27，第一步）：

1. ~~重建入口 `com.fablecode.App`：日志初始化 → 主题 → 主窗口~~（已重建，`run-ui.ps1` 可用）。
2. ~~workbench 骨架~~（标题栏内容 / 双活动栏 / 左面板 / 右 Git / 中央空态 + 输入器外壳 / 状态栏，实机 1440×900 截图比对）；`ui/theme`、`ui/icon`（22 个 Lucide 矢量图标）、`ui/fixture`（评审模拟数据）同步落地。

已完成（2026-10-28，第二步）：

1. ~~conversation 消息流~~：`ui/conversation` 落地——`ConversationView`（滚到底 + 用户上滚暂停跟随）、`MessageBlock`（角色行 → 正文 → 工具活动；用户消息只有正文套轻底色气泡）、`RichTextView`（`TextLayout` 自绘：段落/标题/列表、行内代码底色、加粗、流式光标）、`CodeBlock`（头部文件名 + 语言 + Copy 反馈、长行横向滚动、超 18 行内部滚动）、`ToolActivityRow`（单行摘要 + 可展开详情）、`SystemNoteRow`。
2. ~~输入器~~：`ComposerPanel` 取代 `ComposerShell`——自动增高 52→200、Enter / Ctrl+Enter 发送、Shift+Enter 换行、IME 组合期间 Enter 不发送、空白禁用、运行中变 Stop（宽度按当前字体度量稳定）、取消中禁用、按状态切占位与提示。
3. ~~预览入口~~：`PreviewScenario` + `scripts/preview-ui.ps1`；四场景（standard / long / running / empty）1440×900、960×640、125%、150% 截图比对，修掉 8 处偏差（消息列与输入器错位、气泡包住角色行、滚动不跟底、标题不加粗、代码块末尾被横向滚动条压住、标题栏与状态栏状态不一致、占位不随状态变化、高 DPI 下 Send 被裁）。
4. ~~测试与扫描~~：`MarkdownParserTest` 10 项、`ComposerPanelTest` 12 项；`mvn -B test` 71 项全绿（4 项实时用例按环境变量跳过）；`check-i18n.ps1` 通过。

已完成（2026-10-28，第三步 / 抽屉）：

1. ~~底部抽屉~~：`ui/diagnostics` —— `DrawerPanel` + `DrawerTab`（Activity / Output / Logs，默认收起、展开 200、Collapse 收起、开合不抢输入焦点）、`ActivityPane`（自绘五列，运行中在耗时列显示状态文案）、`OutputPane`（顶部说明条 + 等宽只读正文 + 空态）、`LogsPane`（环形缓冲增量视图：级别「不低于」过滤、通道过滤、Follow、Clear view 只清视图、Open directory 打开真实目录、Export 禁用并给原因）。
2. ~~状态栏接线~~：Logs / Activity 按钮从禁用改为可用，开合与当前页签随之高亮；`syncPanelToggles` 只同步开合指示，不再顺手把状态文本重置成 Ready。
3. ~~预览数据~~：`DrawerFixtures`（活动 + Output 示例，仅预览装载）；`PreviewScenario.RUNNING` 默认展开 Activity，与原型一致。
4. ~~测试~~：`DrawerPanelTest` 4 项（默认收起 / 展开高度 / toggle 语义 / 活动条目）、`LogsPaneFilterTest` 4 项；`mvn -B test` 82 项全绿。

待完成：

1. 抽屉的行为补齐（留到逻辑阶段）：活动页按工具 ID 原地更新同一行、日志「复制选区」与「导出诊断」（导出需真实实现后才启用）。
2. 之后按 `UI_DESIGN.md` §12 继续：approval（行内审批）→ git 分组完善 → settings 页 → 分支浮层；每步先静态骨架、截图比对、登记偏差（§7.4），再接行为。
3. M3 行内审批块、活动列表、错误/通知；M4 Agent 配置页、Git 只读分组、设置页；M5 分支浮层、搜索、切换确认（均用模拟数据）。
4. UI 评审通过后再填充真实逻辑；权限默认仍为拒绝，直到行内审批接通。
5. 对话流的推进行为（Jump to latest 悬浮提示、未读计数、流式增量批量合并）留到接入 ACP 事件时一并做——原型没有该控件，先补原型再写代码（§16.6）。
5. 实现前先读三件套：`design/ui-prototype.html`（视觉基线，切到对应场景截图对照）、`UI_DESIGN.md` §16（原型一致性与偏差登记）与 §15（FableUI 能力映射）、`TECH_DECISIONS.md` ADR-014（DIY 策略）。骨架/树/表/标签页/表单/主题复用 FableUI；对话流、行内审批、代码块、分支浮层、Lucide 图标走应用层继承/组合。
6. **UI 权威顺序**：`UI_DESIGN.md` > `design/ui-prototype.html` > 现有代码。三者冲突时先修文档、再改原型、最后改 Java，不允许直接改代码「看起来对」（`DESIGN.md` 头部「文档权威划分」、`UI_DESIGN.md` §16.2）。

### 7.4 原型基线与偏差登记（强制）

实现必须对齐 `design/ui-prototype.html`。允许偏差仅限 Swing/CSS 盒模型差异（≤2 px）、字体渲染、滚动条与焦点环样式；结构性差异（区域增减、默认开合、栏宽/消息列宽、审批改弹窗、Git 加写操作、新增卡片或装饰）必须先登记并取得确认。

**原型偏差登记表**（逐条累加，不删历史；未登记的偏差按缺陷处理）

| 编号 | 位置（模块 / 类） | 原型 | 实现 | 原因 | 影响 | 用户确认 | 状态 |
|---|---|---|---|---|---|---|---|
| D-001 | 标题栏 / `FableCodeWindow` | 标题栏 40 | 0.1.0 起读主题 `--title-height`，FableCode 主题设为 40 | 框架已支持度量 | 无 | 已随 0.1.0 关闭 | 已关闭 |
| D-002 | 图标 / `FableCodeIcons` | Lucide 描边渲染 | 0.1.0 起由框架 `com.fable.icon` 渲染（SVG）、`FableCodeIcons` 只注册路径 | 框架能力 | 无 | 已随 0.1.0 关闭 | 已关闭 |
| D-003 | 面板分隔 / `FSplitter` | 1px 边框分割线 | 框架分隔条 6px 命中区 + 居中 1px 线 | §4.3 要求命中区 6–8，框架只提供该形态 | 面板之间多 5px 视觉空隙 | 待评审确认 | 待确认 |
| D-004 | 活动栏/工具按钮 / `FButtonUI` | 图标 hover 变亮 | 框架无边框按钮的图标为静态颜色，hover 只变底色 | 图标是独立 Icon，框架不做着色联动 | 悬停时图标不上浮 | 待评审确认 | 待确认 |
| D-005 | 消息列宽度 / `ConversationView` | `.thread` 内容宽 840 + 内边距 24（文本实际 792） | 消息文本与输入器同为 840，左右边界严格对齐 | 让「消息列 = 输入器列」在视觉上完全对齐，避免两套内边距 | 文本行比原型宽 48（每侧 24） | 待评审确认 | 待确认 |
| D-006 | 代码块高度 / `CodeBlock` | 无上限，整块展开 | 超过 18 行改为块内纵向滚动 | 避免超长代码把整段对话压到看不见（§6.2 不倾倒完整内容） | 长代码块需块内滚动 | 待评审确认 | 待确认 |
| D-007 | 空态 / `FEmpty` | 图标 + 标题 + 说明 + 一个示例行动按钮（间距 16） | 四项齐备，示例行动只填草稿不发送；间距取框架常量 20 | 框架 0.1.1 复查已修复操作区与多行描述重叠 | 按钮与描述间距比原型多 4px | 随 0.1.1 复查关闭 | 已关闭 |
| D-008 | 工具活动行状态 / `ToolActivityRow` | 运行中是旋转的 loader | 静态 loader 图标 + 文案 | 首期不做逐帧动画（§4.3 动画只用于状态反馈） | 运行中不可见旋转 | 待评审确认 | 待确认 |
| D-010 | 结果行 / `ApprovalResultRow` | 结果行右侧有 Details 按钮 | 暂无 Details | 结果行只有「谁被决定成什么」，没有可展开的真实详情；放一个点了没反应的按钮违反 §10 | 结果行少一个按钮 | 待评审确认 | 待确认 |
| D-011 | 审批块高度 / `InlineApprovalBlock` | 详情区最大 240，操作行常驻 | 同上；但整块仍可能高于可视区（960×640 + 抽屉展开时） | 块内滚动只能保证操作行不被详情内容挤出，不能保证它在视口内 | 小窗口需滚动才能看到操作行 | 待评审确认 | 待确认 |
| D-009 | 日志列宽 / `LogsPane` | 时间 82 / 级别 44 / 通道 68（grid，通道列会溢出） | 等宽 12 + 定宽填充：时间 12 字符、级别 5、通道列**自适应**（取视图内最长通道，下限 9 字符 ≈ 原型 68px） | 固定 14 字符会把消息列在绝大多数时候推右约 36px；按内容算 + 原型等效下限，既对齐又不多占 | 出现 `[agent-stderr]` 时列宽由 9 变 14、消息列右移 5 字符（此时整篇重排，并保住阅读行） | 已按自适应实现 | 已关闭 |
| D-012 | 错误提示 / `ErrorNoticeBlock` | 原型没有错误/通知块，只有 §10 的文字规范（就地展示、不自动消失、详情可复制） | 新增一种卡片：左 3px 语义竖条 + 右侧圆角，四段（摘要 / 影响 / 折叠详情 / 动作行），造型语言与审批块一致 | 规范要求「错误就地展示」但未给视觉形态；弹模态或纯系统通知行都无法承载「详情 + 安全动作」 | 对话流新增一种卡片类型 | 待评审确认 | 待确认 |
| D-013 | 系统通知 / `SystemNoteRow` | `.sys-note` 只有一种低强调样式（灰图标 + 灰字） | 按 `severity` 分三档：info 灰 / warning 警告色三角 / error 危险色圆形感叹号，图标形状先于颜色区分 | §10 要求「错误不得自动消失」且不能每条都弹模态，需要一条比错误块轻、但比纯灰字更能区分级别的通知行 | 同一行通知在三种级别下颜色与图标不同 | 待评审确认 | 待确认 |
| D-014 | 设置页状态 / Agents 面板 | 原型只画了「正常」态；只读横幅、`Unsaved changes`、字段错误、空列表都只是 `hidden` 元素或仅有一条 CSS，**没有可见实例** | 已在原型补齐四个状态与场景入口（`#settings-readonly` / `#settings-dirty` / `#settings-invalid` / `#settings-empty`），Java 按新场景对齐 | 用户要求：原型没有的界面先补设计再移植；这四个状态在实现阶段无法回避（保存、只读、校验、空表都是必经路径） | 原型新增四个场景；`UI_DESIGN.md` 新增 §9.3.1 与 §16.5 第 0 步 | 待确认 | 待确认 |
| D-015 | 设置页只读态 / 配置路径行 | 横幅文案承诺「you can still copy the path」，但只读时路径行仍只有 `Reload` + `Open` | 只读时把 `Open` 换成 `Copy path`（`Reload` 保留） | 文案承诺了就必须有对应入口，否则是「承诺了做不到」 | 只读态下路径行按钮文案随状态变化 | 待确认 | 待确认 |

规则与填写方式见 `UI_DESIGN.md` §16.4；同一类偏差出现 3 次以上，回到文档/原型收敛，而不是继续在代码里打补丁。

### 7.5 之后

UI 优先阶段：M2 UI 收尾 → M3 / M4 / M5 UI 骨架 → UI 评审 → M3 / M4 / M5 逻辑填充 → M6 便携版。详见 `DESIGN.md` §13 与 ADR-013。

## 8. 未决问题（需用户确认）

1. **`DESIGN.md` §9.2 的 `settings.json` 示例缺 3 个键**：`logging.maxPayloadLogKb`、`maxRollFiles`、`stderrMaxTotalMb`（§10.9 配置表里有定义）。按 `.agents/RULES.md` 第 4 条应补齐并同步。
2. **`acp/` 目录在 jpackage 产物中的位置**：是打包后手动复制，还是 `jpackage --app-content` 注入，还是发布包不预置、完全靠 GUI 首次保存创建（`DESIGN.md` §15 第 16、20 条）。需实测后定。
3. **LICENSE 协议选型**：候选 MIT / Apache-2.0 / GPL-3.0，需核对 FableUI 许可后确定。

## 9. 风险与坑

- **JDK 版本必须与打包链路一致**：编译、jlink、jpackage 使用同一 JDK 25，混用会 `UnsupportedClassVersionError`。
- **JDK 25 原生访问**：FableUI 通过 JNA 调用系统 API；运行脚本、IDE 运行配置和 jpackage 启动器必须带 `--enable-native-access=ALL-UNNAMED`，否则控制台会打印 “restricted method” 警告，未来 JDK 可能直接阻止。
- **子进程 stdout 只走协议**：任何调试输出混入 stdout 都会破坏 JSON-RPC 流；stderr 必须**异步**读，否则缓冲区写满导致子进程挂起。
- **`env` 不存密钥**：GUI 需提示，日志只记键名。模型密钥交给 CLI 自己管理。
- **Windows 路径与空格**：进程启动参数按数组原样传递；批处理入口经 `cmd.exe /d /c` 包装，但不拼接用户输入。
- **`.properties` 编码**：Java 9+ 的 `ResourceBundle` 默认 UTF-8；**不要**回退到 `Properties.load(InputStream)` 的 ISO-8859-1 老路径。
- **`MessageFormat` 单引号要双写**（`It''s`），资源评审逐条检查。
- **查本地 Maven 仓库先看 `settings.xml` 的 `localRepository`**，不要假设是 `%USERPROFILE%\.m2`。
- **OpenCode 免费模型可能临时不可用**：实测提示词往返时出现过上游 503 重试；`OpenCodeAcpLiveTest` 的提示词用例默认关闭，避免把外部服务波动当成本地失败。
- **组件源码已在本仓库**（2026-11-02 由 FableUI 并入 `com.fablecode.ui`）：用某个组件前直接读本仓库源码，不要凭 FableUI 时代的记忆，也不要去外部仓库找。
- **颜色只有 CSS 一个来源（ADR-015）**：色值写在 `theme/fablecode-theme.css` 的 `--fc-*`，Java 侧只经 `FableCodeTokens.xxx()` 读取。组件里出现 `new Color(...)` 就是缺陷；新增颜色先加 CSS 变量，否则 `FableCodeTokensTest` 会失败，运行时也会画出洋红错误色。
- **框架主题里的 `var()` 在解析期就定值**：`--x: var(--y)` 不会跟随本文件对 `--y` 的覆盖。应用自己的派生色必须写字面量（`--title-button-background` 的坑即此）。

## 10. 交接检查清单（下一位接手先跑这五条）

1. `java -version` → 是否为 25；`mvn -v` → JDK 与 Maven home 是否正确。
2. 查看本机 Maven `conf/settings.xml` 的 `localRepository` → 确认真实本地仓库路径。
3. `mvn -B test` → 单元测试与 ACP 握手/建会话测试是否通过（当前 42 个用例，38 通过、4 个实时用例按环境变量跳过；未安装 `opencode` 时握手用例也会跳过）。
4. 读 `.mem/MEMORY.md`（10 分钟）→ 掌握硬边界与待办。
5. 读 `docs/DESIGN.md` 的 §2（架构）、§6（ACP）、§9（配置）、§10（日志）；**界面读 `docs/UI_DESIGN.md` + `design/ui-prototype.html`**（`DESIGN.md` §8 只作服务契约补充）→ 再动代码。

## 11. 相关文档与记忆索引

| 文件 | 内容 |
|---|---|
| `docs/DESIGN.md` | 唯一权威设计文档（架构 / ACP / 界面 / 配置 / 日志 / i18n） |
| `.mem/MEMORY.md` | 长期事实：技术栈、FableUI 事实、决策、硬边界、待办、风险 |
| `.mem/2026-10-25.md` | 首日流水：文档通读、环境核对、源码核对、决策、验证 |
| `.mem/2026-10-26.md` | 本日流水：M0 收尾、ACP 实测、代码与测试 |
| `.agents/RULES.md` | 9 条工程规约 |
| `D:\IdeaProjects\FableUI\docs\USAGE.md` | FableUI 公开 API（权威） |
| `D:\IdeaProjects\FableUI\.memory\MEMORY.md` | FableUI 侧事实（类前缀、主题色、布局约定、踩坑） |
