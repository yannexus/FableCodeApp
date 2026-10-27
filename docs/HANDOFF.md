# FableCode 交接报告

- **交接日期：** 2026-10-26
- **当前阶段：** **UI 优先阶段（ADR-013）**；M0、M1 完成，M2 工作台壳层与聊天视觉复核基本完成，接下来做 M3/M4/M5 的主要界面与状态，再填充真实逻辑
- **代码状态：** 已有可编译、可测试的 Java 骨架、ACP 服务层、命令行原型与 FableUI 主窗口；M3–M5 当前只规划 UI 骨架，权限审批、配置持久化、Git 分支切换等逻辑后置

> 本报告只写**现状、决策与下一步**。产品设计、协议细节、界面布局、日志与 i18n 规范一律以 `docs/DESIGN.md` 为准，本文不复制，避免两处漂移。
> 项目长期记忆在 `.mem/`（`MEMORY.md` 存稳定事实、`YYYY-MM-DD.md` 存逐日流水）。

## 1. 当前状态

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
| `pom.xml` | `io.github.yannexus:fablecode:0.1.0`；`maven.compiler.release=25`；固定 `maven-compiler-plugin` / `maven-resources-plugin` / `maven-surefire-plugin` 版本；依赖 `fableui:0.0.4`、`jackson-databind:2.22.4`、`junit-jupiter:5.14.4`（test）。 |
| `src/main/java/com/fablecode/` | `acp` / `acp/protocol` / `agent` / `i18n` / `logging` / `runtime` 已有实现；`git` 已实现只读 `GitService`；**`App` 入口与 `ui` 包已按原型重建第一步**（`ui/theme`、`ui/icon`、`ui/workbench`、`ui/fixture`），中央消息流仍是骨架；`workspace` / `persistence` 仍为包骨架。 |
| `src/main/resources/` | `acp.default.json`、`i18n/messages.properties`、`i18n/messages_en.properties`、`icons/.gitkeep`。 |
| `src/test/java/com/fablecode/` | 13 个测试类 + `FakeAcpAgent`：`AcpConnectionTest`、`AcpEarlyExitTest`、`AcpPermissionFlowTest`、`OpenCodeAcpLiveTest`、`AcpConfigRepositoryTest`、`I18nTest`、`PlatformCommandResolverTest`、`AppPathsTest`、`FableCodeCliTest`、`LogRedactorTest`、`LogFormatterTest`、`LogSystemTest`、`ChannelFileWriterTest`。UI 测试已随 UI 删除。 |
| `scripts/run-cli.ps1` | 编译、生成依赖 classpath，并运行 `FableCodeCli`；日志写到 `target/cli-home/data/logs/`。 |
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

待完成：

1. conversation：消息流（`ConversationView` / `MessageBlock` / `CodeBlock` / `ToolActivityRow`）与输入器行为（自动增高、Enter / Shift+Enter、IME），替换当前空态与禁用发送按钮。
2. 底部抽屉：Activity / Output / Logs 三个标签页（状态栏 Logs / Activity 按钮当前禁用）。
3. 之后按 `UI_DESIGN.md` §12 继续：approval（行内审批）→ git 分组完善 → settings 页 → 分支浮层；每步先静态骨架、截图比对、登记偏差（§7.4），再接行为。
3. M3 行内审批块、活动列表、错误/通知；M4 Agent 配置页、Git 只读分组、设置页；M5 分支浮层、搜索、切换确认（均用模拟数据）。
4. UI 评审通过后再填充真实逻辑；权限默认仍为拒绝，直到行内审批接通。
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
- **不要把 FableUI 的能力当已知**：用某个组件前读 `D:\IdeaProjects\FableUI` 源码与 `docs/USAGE.md`，类名对不上就去源码找，不臆造方法。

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
