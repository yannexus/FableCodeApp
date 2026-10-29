# FableCode 项目长期记忆

> 维护约定：本文件只保存稳定的跨会话事实与已拍板决策，就地更新并保持精简；逐日操作流水写入同目录的 `YYYY-MM-DD.md`。超过 30 天的流水按主题蒸馏进本文件后删除。
> 目录名说明：FableCode 使用仓库根 `.mem/`（用户 2026-10-25 指令）；兄弟项目 FableUI 用的是 `.memory/`，两者不通用。

## 项目定位

- **FableCode**：Windows 桌面「编程 Agent 工作台」。自身只做 GUI + ACP 客户端 + 权限审批 + 配置/日志/i18n/便携打包；**不自研 Agent Runtime**，模型调用、代码分析、工具执行全部交给本机 CLI 子进程（首期 OpenCode）。
- **权威设计文档**：`docs/DESIGN.md`（由原 `docs/fablecode开发文档.md` 拆分而来；动工前先读对应章节）。文档与代码冲突时以文档为准并同步修正，**不确定的改动先问用户**。
- **UI 权威顺序（2026-10-27 起）**：`docs/UI_DESIGN.md`（规则层，唯一 UI 规格）→ `design/ui-prototype.html`（基线层，实现视觉基线）→ 现有代码。冲突时先修文档、再改原型、最后改 Java；`DESIGN.md` §4/§8/§16.5 的 UI 内容只是服务契约与背景。偏差只能走 `UI_DESIGN.md` §16.4 登记（表在 `HANDOFF.md` §7.4），未登记即缺陷。
- **UI 基准取值**：标题栏 40 / 状态栏 24 / 活动栏 48 / 左面板 256 / 右面板 288 / 消息列 840 / 抽屉 200 / 分支浮层 360 / 圆角 6（输入类 8）；accent `#7b7ff6`；无渐变/玻璃/发光，阴影仅浮层；仅 Lucide 图标。
- **交接报告**：`docs/HANDOFF.md`（2026-10-25 建，随阶段推进就地更新）。只写现状 / 决策 / 下一步 / 风险，不复制设计细节，避免与开发文档漂移。
- 交付形态：Windows 10/11 x64 免安装便携目录（`jpackage --type app-image`，不依赖外部 JDK）。首期语言仅英文 en-US。
- 通信协议：Agent Client Protocol（ACP v1），JSON-RPC 2.0 over 子进程 stdin/stdout；stderr 必须独立泵出，不混入协议流。

## 技术栈与 Maven 坐标（已实测）

| 项 | 值 |
|---|---|
| Java | **JDK 25（LTS）**；具体安装路径与补丁版本以本机 `java -version` 为准 |
| Maven | **3.9+**；具体版本以本机 `mvn -v` 为准 |
| 本项目坐标 | `io.github.yannexus:fablecode:0.1.0`（用户 2026-10-25 已改版本号） |
| GUI | `io.github.yannexus:fableui:0.0.4`（包名 `com.fable.*`，无 module-info） |
| JSON | **Jackson**（用户 2026-10-25 拍板；Gson 已排除，不得再引入第二套；当前 `jackson-databind:2.22.4`） |
| 日志 | JDK 内置 `java.util.logging` + 自定义异步 Handler（不引 SLF4J/Logback） |
| i18n | JDK `ResourceBundle` + UTF-8 `.properties`（不引 ICU4J） |
| Git | 调系统 `git` 可执行文件（不引 JGit） |
| 包名 | `com.fablecode`（文档 §5 目录约定） |

**本机 Maven 本地仓库位置不固定**：以本机 `conf/settings.xml` 的 `localRepository` 为准（不同开发机可能不同）。查依赖是否装好要去该路径，不要假设 `%USERPROFILE%\.m2`。

**FableUI 0.0.4 来源**：本机 Maven 本地仓库的 `io/github/yannexus/fableui/0.0.4/`（路径见 `conf/settings.xml` 的 `localRepository`），含 `fableui-0.0.4.jar` / `-sources.jar` / `-javadoc.jar` 与 `.asc`；`mvn dependency:resolve` 已 BUILD SUCCESS。

## 本机环境基线

> 各开发机的 JDK / Maven / git / OpenCode 版本可能不同，**具体小版本不作为项目约束**。只要求 JDK 25、Maven 3.9+、系统 git、可用的 `opencode acp`。

- JDK 25：以本机 `java -version` 为准。
- Maven 3.9+：以本机 `mvn -v` 为准；本地仓库路径看 `conf/settings.xml` 的 `localRepository`。
- git：系统 `git`，以 `git --version` 为准。
- OpenCode CLI：需支持 `acp` 子命令（`opencode acp --help` 可验证）。**2026-10-26 已实测 `opencode acp` 可用**；版本号以本机 `opencode --version` 为准。
- FableUI 源码：`D:\IdeaProjects\FableUI`，分支/版本 `v0.0.4`，commit `7eaf31e`（2026-10-25「升级 JDK 25 并同步运行环境文档」）。改动 UI 前**读该仓库源码 + `docs/USAGE.md`**，不要凭类名猜 API。
- 本仓库已是 git 仓库：当前分支 `v0.1.0`，远端 `origin` = `https://gitee.com/qsyan/FableCode.git`（**私有**）。本地与远端 `master` 均已删除；Gitee 默认分支与 `origin/HEAD` 均为 `v0.1.0`。`.idea/`、`target/` 不入库；`docs/`、`.mem/`、`.agents/` 入库。
- **远端凭据纪律**：Gitee 访问令牌**只用于一次性推送**（走 `-c credential.helper=` + 带凭据的临时 URL，不写入 `.git/config`、不进 Windows 凭据管理器）。**任何情况下不得把令牌写进仓库文件、记忆或提交信息。**

## 已验证的 FableUI 事实（0.0.4，供 FableCode 直接使用）

- **布局类是容器，不是 LayoutManager**：`FStack` / `FContainer` / `FHeader` / `FMain` / `FFooter` / `FAside` 全部 `extends JPanel`；真正的管理器是 `FStackLayout` / `FRowLayout`。禁止 `new JPanel(new FStack(...))` 与 `(FStack) getLayout()`（前者编译失败、后者运行期 ClassCastException）；自定义容器请 `extends FStack`，或 `new JPanel(new FStackLayout(dir, gap))` 再用静态方法 `FStackLayout.applyAlignment/applyGrow`。`FStackLayout` 只读 preferred，不读 max/min。
- **主题 CSS 字体值必须全引号**：`--font-family: "Segoe UI", "Microsoft YaHei UI"`；写 `system-ui` / `sans-serif` 会让 `FableThemeLoader` 抛 "既不是颜色、长度，也不是字体族列表"，窗口启动即失败。
- **标题栏高度固定 38**（`WindowConstants.TITLE_HEIGHT`），与 `UI_DESIGN` 的 40 差 2px（允许偏差，登记 D-001）。
- **无 i18n 机制**：全库 grep `ResourceBundle` / `messages_` / `i18n` 零命中 → 文案必须由应用层 `I18n` 门面自建（文档 §15 第 12 条已预判），不要指望框架提供。
- 依赖极薄：仅 `jna` + `jna-platform` 5.19.1（编译期硬依赖，`WindowController` 会加载 `NativeWindowSupport` → jlink/jpackage 必须带 JNA）、JUnit 5 仅 test。
- 类前缀两套：`com.fable.components` / `com.fable.layout` 用 `F*`（`FTable`、`FSplitter`、`FTree`、`FRow`…）；`core` / `laf` / `config` / `theme` 保留 `Fable*`（`FableUI`、`FableLookAndFeel`、`FableThemeColors`、`FableLog`…）。
- 双侧工作台布局所需控件齐备：`FTable` + `FTableModel` + `FTableColumn`、`FSwitch`、`FDropdown`（分支浮层可复用）、`FSplitter` / `FSplitterPanel`、`FTree`（支持节点图标 provider）、`FPathField`、`FFileDialogs` / `FFileChooser`、`FMessageBox`、`FTitleBar`（含自定义插槽）、`FTabbedPaneUI` 以及 `com.fable.layout` 的 `FRow` / `FCol` / `FStack` / `FContainer` / `FHeader` / `FFooter` / `FAside` / `FMain`。
- 颜色统一走主题（`FableThemeColors` / `theme.css`）；语义色作**文字前景**必须用 `semanticTextColor` 派生变体，作填充才用基色 —— 直接拿基色当文字达不到 4.5:1。
- 字体族可用性判断不能用 `getAvailableFontFamilyNames()` 集合匹配（中文 Windows 返回本地化族名），要用 `new Font(family, PLAIN, n).getFamily(Locale.ENGLISH)` 比对。
- FableUI 自身约定 `src/main/java` 内禁用 `BorderLayout`/`BoxLayout`/`GridLayout`/`FlowLayout`/`GridBagLayout`，统一用 `com.fable.layout`；布局装的是 `LayoutManager` 而非容器（`super(new FStack())`）。**FableCode 是否沿用该约定：待用户确认**（建议沿用，保持同源风格）。
- FableUI 自带 `FableLog`（debug 默认静默 / warn 单行 stderr）。FableCode 用文档定义的 `AppLog` 体系，**两者不混用**，也不要把 FableCode 日志塞进 FableUI 的门面。

## 已实测的 ACP / OpenCode 事实（2026-10-26）

- **传输**：stdout 每行一个完整 JSON-RPC 2.0 对象（换行分隔），不是 `Content-Length` 分帧。
- **`initialize` 字段**：ACP v1 官方字段为 `protocolVersion` / `clientCapabilities` / `clientInfo`（早期设计文档写成 `capabilities` / `info`，已在 `DESIGN.md` §6.3 修正）。OpenCode 2.x 实测接受该字段组合。
- **`session/new`**：必须带绝对路径 `params.cwd` 与 `mcpServers`（可为空数组）；返回 `sessionId` 与 `configOptions`（模型 / 推理强度 / 模式）。
- **`session/prompt`**：`prompt` 必须是内容块数组，例如 `[{"type":"text","text":"..."}]`；结果返回 `stopReason`。
- **`session/update`**：通知形态 `params.sessionId` + `params.update.sessionUpdate`；文本增量在 `update.content.text`。
- **OpenCode 可用性**：`opencode acp`（无额外参数）可启动；未登录时也可用内置免费模型；`session/new` 默认模型由 CLI 决定。免费模型上游可能 503 并重试。
- **Windows 启动**：npm 安装的 `opencode` 实际入口是 `opencode.cmd`，ProcessBuilder 需经 `cmd.exe /d /c`；已由 `PlatformCommandResolver` 处理并通过实测。
- **实测用例**：`OpenCodeAcpLiveTest`（默认握手 + 建会话；`FABLECODE_LIVE_PROMPT=true` 时跑完整提示词往返）。

## 日志子系统事实（M1-2，2026-10-26）

- 入口：`LogSystem.initialize(LogConfig)` 装配 JUL logger + 通道 Handler + `AsyncLogWriter`；退出调用 `LogSystem.shutdown()`。
- 通道：`APP` / `ACP` / `AGENT_STDERR` / `PROCESS` / `GIT` / `ERROR`；WARN 及以上同时写 `error.log`。
- 文件：`app-YYYY-MM-DD.log`、`acp-YYYY-MM-DD.log`、`agent-stderr-YYYY-MM-DD.log`、`process-YYYY-MM-DD.log`、`git-YYYY-MM-DD.log`、`error.log`。
- 异步：有界 `ArrayBlockingQueue`（默认 8192）+ 单 `fablecode-log-writer` 线程；低级别队列满时丢弃并计数，WARN/ERROR 短超时后同步写 `ERROR`。
- 脱敏：键值（api_key/token/secret/password/authorization）、Bearer、`sk-`/`ghp_`/`gho_`/`xoxb-` 前缀；作用于消息与异常堆栈。
- 轮转：按日切分、单文件 8 MB、最多 5 个滚动文件、保留 7 天、目录总量 50 MB；stderr 单独 20 MB 上限。
- 测试：`LogRedactorTest`、`LogSystemTest`、`ChannelFileWriterTest`；ACP 实测会断言日志真实落盘到 `target/test-logs/acp-live/`。

## 用户已拍板的决策

| 日期 | 决策 |
|---|---|
| 2026-10-25 | JSON 库选 **Jackson**（不引 Gson） |
| 2026-10-25 | FableUI 已作为 Maven 依赖接入 `pom.xml`：`io.github.yannexus:fableui:0.0.4` |
| 2026-10-25 | 项目长期记忆写入仓库根 `.mem/`（本文件 + 逐日流水） |
| 2026-10-25 | 项目版本号 `1.0-SNAPSHOT` → `0.1.0` |
| 2026-10-25 | Gitee 仓库 **`qsyan/FableCode` 私有**，默认分支 **`master`**；半成品阶段先私有 |
| 2026-10-26 | 本地与远端主分支切换为 **`v0.1.0`**；本地/远端 `master` 已删除，Gitee 默认分支为 `v0.1.0` |

## 架构硬边界（违反即错）

- **UI 层**：不许解析 JSON-RPC、不许执行 git 命令、不许直接读写 `acp/acp.json`、不许硬编码任何用户可见字符串（含 tooltip / `AccessibleName` / 空状态 / 错误摘要）。
- **文案**：第 1 版仅 en-US，全部经 `I18n.get(key, args...)`；缺 key 显示 key 本身并记 `WARN`，禁止空白或 `!key!`。Agent 文本、代码、路径、分支名、协议字段与错误码**一律不翻译**。日志固定英文，且只记 key + 参数，不记译后文本。
- **i18n key 命名**：`模块.场景.含义`，全小写下划线分词；常量集中声明在 `I18nKeys`，不在 UI 里手写字符串 key。
- **`acp/acp.json`**：启动只读、不建目录、不写文件；GUI 首次保存才按需创建 `acp/` 目录与文件；原子写入（临时文件 + rename）+ 保留一份 `.bak`；保存前比对 mtime 检测外部修改（冲突默认「取消」）；只读目录降级为只读模式；只读写 `acp.json` 与 `.bak`，不扫描目录。
- **校验双保险**：GUI 就地校验 ≠ 服务层校验，保存前必须再过 `AcpConfigValidator`。
- **日志**：UI/ACP 读线程/Git 线程零磁盘 IO，统一进有界队列（默认 8192）由单 writer 线程落盘；写入前脱敏（Key/Token/Bearer/env 值），脱敏作用于「写文件」与「导出诊断包」两条路径；6 通道 `APP` / `ACP` / `AGENT_STDERR` / `PROCESS` / `GIT` / `ERROR` 分文件；审计类（权限、取消、强杀、分支切换、配置保存）不随级别配置丢失。
- **Git**：固定参数调用、禁止拼接用户输入、必须设超时、不在 UI 线程执行；分支切换前检查「未提交更改 → 确认」与「Agent 任务运行中 → 阻止」；无 git 时分支条整条隐藏。`GitService` 为唯一状态源，左右两侧共享，不各自轮询。
- **布局**：左右两侧独立状态（`leftActiveTool` / `rightActiveTool` / 两侧可见性与宽度），切换面板不得重建中央工作区、不得清空输入或关闭标签页。
- **图标**：`git-branch` **固定 Feather**，其余优先 Lucide、缺则 Feather 补；必须取官方 SVG 并登记来源库 + 图标名 + 许可证；不臆造近似图形。
- **编码**：源码、`.properties`、日志、配置统一 UTF-8；Maven `resources` 插件显式 `encoding=UTF-8`。

## 工程约定（来自 `.agents/RULES.md`）

1. 配置文件、类、方法、常量都要**中文注释**；常量为对象/集合时每个分项也要注释（UI 组件的变量、每个区块同理）。
2. 高频常量（状态码、HTTP 状态码等）抽**常量类**，禁止重复手写。
3. **禁止内联样式**，样式类要复用不重复（Swing 场景即：颜色/几何走主题与常量，不散落字面量）。
4. 改完代码**同步更新文档**。
5. 中文 UTF-8，避免乱码。
6. 不确定的修改**先问**。
7. 反复改不好的复杂逻辑先想清楚再动手。
8. 全项目 UI/布局/配色风格完全一致。
9. 数据库结构变更同步结构代码与初始化 SQL（当前项目暂未涉及）。

## 现状与待办

已完成（2026-10-26）：

- 文档通读；FableUI 依赖接入并验证可解析；长期记忆建立；Git 仓库推送。
- **M0 工程基线**：`pom.xml`（`release=25`、插件固定版本、Jackson、JUnit 5）、`com.fablecode` 包骨架、`acp.default.json` 与 `messages*.properties`。
- **M1 ACP 原型（完成）**：
  - 子进程管理 / stderr 泵 / JSON-RPC 连接与请求匹配 / `initialize` / `session/new` / `session/prompt` / `session/cancel`；真实 OpenCode 往返通过。
  - `session/request_permission` 服务层处理：异步审批线程、默认拒绝、取消时回复 `cancelled`；真实权限往返通过。
  - `AcpConfigRepository.loadFromAppRoot()` 读取 `<appRoot>/acp/acp.json`，缺失/非法回退内置模板；日志记录 `source=user` / `source=builtin`。
  - `FableCodeCli` + `scripts/run-cli.ps1` 命令行原型；`AppPaths` 用 `-Dfablecode.home` 覆盖应用根目录。
  - **文件日志**：6 通道异步落盘、脱敏、按日/按大小轮转、ERROR 汇总。
  - 取消、stdout EOF、进程提前退出、超时、无效 JSON、错误响应、配置回退、CLI 参数测试。
  - 端到端：Agent 读取 `AcpClient.java` 并解释用途，日志可定位完整往返与用户配置来源。
- **测试**：`mvn -B test` → 71 个用例，67 通过、4 个实时用例按环境变量跳过（2026-10-28）；`OpenCodeAcpLiveTest` 含握手（默认）、提示词（`FABLECODE_LIVE_PROMPT`）、权限（`FABLECODE_LIVE_PERMISSION`）、取消（`FABLECODE_LIVE_CANCEL`）、端到端（`FABLECODE_LIVE_E2E`）。
- **颜色 token 事实（2026-10-28，ADR-015）**：色值唯一来源是 `src/main/resources/theme/fablecode-theme.css` 的 `--fc-*` 命名空间；`FableCodeTokens` 只是语义读取层（方法，不是常量），组件里出现 `new Color(...)` 即缺陷；新增颜色必须先加 CSS 变量。字体不走 `--font-family`（框架把字体栈解析成单一族，拉丁文会变成雅黑），正文/代码固定逻辑字体 `Dialog`/`Monospaced`。`FableCodeTokensTest` 双向校验两边一致。
- **审批模块事实（2026-10-28，M3 UI）**：`ApprovalRequest` / `ApprovalResult` 是 `ConversationItem` 的两种新条目；`ApprovalOptionKind` 只决定按钮视觉权重，协议应答必须回传原始 `optionId`（不能自造 ID）；操作行只渲染协议给出的选项，无选项时只有 Cancel；Cancel（cancelled）与 Reject（协议 reject）是不同语义。审批块背景必须由块自己画（`Area` 组合左侧直角 + 右侧圆角），footer 不能自己 opaque，否则右下角会露出直角。
- **对话模块事实（2026-10-28）**：`ui/conversation` 是唯一的对话实现——消息渲染走 `RichTextView`（`TextLayout` 自绘，不用 HTML/JEditorPane）；`ConversationState` 是会话状态的唯一定义（no_session / ready / running / waiting_approval / cancelling / failed），会话头、标题栏、状态栏、输入器全部由它驱动；`ui/fixture` 里的 `ConversationFixtures` / `PreviewScenario` 只在 `-Dfablecode.preview=` 时加载，生产启动保持「无会话」。输入器的发送/停止只发回调，ACP 接线在 M2 逻辑阶段。
- **M2 界面（2026-10-27 已删除）**：`App`、`ui/` 全部类、`ChatPanelTest`、`PermissionDialogPreview`、`scripts/preview-permission.ps1` 已 `git rm`，准备按 `UI_DESIGN.md` + `design/ui-prototype.html` 重构；删除前版本见提交 `91b5409`。当前唯一可运行入口是 `FableCodeCli`（`run-cli.ps1`）。

待办（UI 优先，ADR-013）：

1. **M2 UI 重建**：入口与 workbench 骨架、workspace 树 / sessions / 分支条（模拟）、Git 只读面板、空会话态、状态栏**已完成（2026-10-27）**；**conversation 消息流 / 代码块 / 工具活动行 / 输入器行为已完成（2026-10-28）**；下一步底部抽屉 → 行内审批。
2. **M3 UI 骨架**：**对话流行内权限审批块**（不是弹窗）、活动列表、错误/通知展示（模拟数据）。
3. **M4 UI 骨架**：Agent 配置页面、Git 只读三分组、设置页入口（只读/模拟数据）。
4. **M5 UI 骨架**：分支选择浮层、搜索、切换确认框（模拟分支）。UI 评审通过后再填充真实逻辑。
5. **文档待修**：`DESIGN.md` §9.2 的 `settings.json` 示例缺 `logging.maxPayloadLogKb` / `maxRollFiles` / `stderrMaxTotalMb` 三个键（§10.9 配置表里有）。
6. **待实测**：`jpackage` 产物根目录能否注入 `acp/`（`DESIGN.md` §15 第 16、20 条）。

## M2 关键事实（2026-10-26）

> **2026-10-27 注**：本节 UI 类已删除。下方涉及具体类（`FableCodeFrame` / `WorkspaceTree` / `AcpChatController` / `ChatPanel`）的描述是**历史实现记录**；其中「布局约定」「GitService 参数」「线程模型」「关闭坑」「i18n 扫描」「图标许可」属于仍需遵守的工程结论，重构时继续适用。

- **交付顺序**：ADR-013 已改为 **UI 优先、逻辑后置**；里程碑编号仍表示功能域，M3–M5 拆成“UI 完成”和“逻辑完成”两个门槛。
- **布局约定**：ADR-012 已确认沿用 FableUI 约定，业务代码禁止新增 `BorderLayout` / `BoxLayout` / `GridLayout` / `FlowLayout` / `GridBagLayout`；统一用 `FContainer` / `FHeader` / `FMain` / `FFooter` / `FStack` / `FSplitter`。
- **UI 结构（已删除，仅存档）**：旧实现为 `FableCodeFrame` = header（路径输入 + 浏览/打开）+ main（`FSplitter`：左活动栏、Workspace/Agent Session 面板、中央 `ChatPanel` + `BottomPanel`、右侧 Git、右活动栏）+ footer 状态栏，左右活动栏固定 56 px。**新结构以 `design/ui-prototype.html` 为准**：标题栏只放项目切换 + 会话/Agent 状态 + 窗口控制，活动栏 48，无独立路径输入栏。
- **工作区树**：`WorkspaceTree` 使用 `DefaultTreeModel` + `TreeWillExpandListener` 惰性加载；目录首次展开才 `listFiles`，不再用 `FTree.setFileSystemRoot(file, 2)` 固定深度。
- **Git 预览**：`GitService.readStatus()` 固定参数 `git status --porcelain=v1 --branch`、5 秒超时、后台单线程执行；左侧分支条与右侧 Git 面板共享同一快照。分支切换仍属 M5。
- **线程模型**：`AcpChatController` 的 ACP 操作在单线程 `fablecode-ui-acp` 上串行执行；ACP 读线程/权限线程回调 listener，UI 适配器用 `SwingUtilities.invokeLater` 切回 EDT。
- **权限**：服务层 `AcpPermissionHandler.denyAll()` 可在 UI 未接通时兜底；M3 起改为**对话流内联审批块**——原模态 `PermissionDialog` 已删除，不再恢复（`UI_DESIGN.md` §7）。
- **关闭（旧实现，重构需重做）**：FableUI 自定义关闭按钮只 `dispose()`，所以 `windowClosed` 必须统一停止定时器 / Git 执行器、关闭 ACP 并 `System.exit(0)`；已验证空闲与运行中任务关闭均退出。
- **输入**：`ChatPanel` 输入框有主题边框与占位文案（空且聚焦时仍显示）；Enter / Ctrl+Enter 发送，Shift+Enter 换行；发送成功后清空并重新聚焦。占位文案不再重复设置 tooltip。
- **对话渲染**：You / Agent 角色标签 + 段落间距；跨增量识别 Markdown 三反引号围栏（围栏行隐藏、代码等宽 + 浅色底），行内反引号保持正文；空文档居中绘制空态；`.error.` key 使用危险色。
- **i18n 静态扫描**：`scripts/check-i18n.ps1` 检查 Swing/FableUI 文本入口；`I18nTest` 校验所有 `I18nKeys` 常量都存在于基础与 en-US bundle。
- **图标**：活动栏图标使用 Feather 官方 SVG 几何（folder / message-square / git-branch / sliders），来源与 MIT 许可证登记在 `src/main/resources/icons/THIRD_PARTY.md`；不手绘近似图标。

## M1 关键事实（2026-10-26）

- **权限协议**：Agent 请求 `session/request_permission`，params 含 `sessionId`、`toolCall`、`options[]`；响应 `{"outcome":{"outcome":"selected","optionId":"..."}}` 或 `{"outcome":{"outcome":"cancelled"}}`。`AcpClient` 在独立权限线程调用 `AcpPermissionHandler`，不阻塞协议读线程。
- **安全默认**：未提供 handler 时使用 `AcpPermissionHandler.denyAll()`，优先选 `reject_once`，无拒绝选项则 `cancelled`；绝不自动允许。
- **取消语义**：`session/cancel` 是通知；取消时把该会话待处理权限请求统一回复 `cancelled`，真实 OpenCode 返回 `stopReason=cancelled`。
- **配置来源**：`AppPaths.appRoot()` 优先 `-Dfablecode.home`，开发环境回退工作目录；`<appRoot>/acp/acp.json` 启动只读，缺失/非法回退 classpath `acp.default.json`。
- **CLI**：`FableCodeCli` 在 `runtime` 包；`scripts/run-cli.ps1` 生成依赖 classpath 并把日志写到 `target/cli-home/data/logs/`。权限请求按编号选择，回车默认拒绝。
- **实时测试技巧**：OpenCode 默认策略可能自动放行工具；需在临时项目写 `opencode.json`：
  ```json
  {"permission":{"bash":{"*":"ask"}}}
  ```
  并让 `session/new` 的 cwd 指向该临时项目，才能稳定触发权限请求。

## 已知风险与坑

- **字节码/运行时必须同版本**：编译、jlink、jpackage 全用同一个 JDK 25，混用会 `UnsupportedClassVersionError`。
- **JDK 25 JNA 原生访问**：FableUI 经 JNA 加载系统库，启动参数必须带 `--enable-native-access=ALL-UNNAMED`（脚本、IDE VM options、jpackage `--java-options`），否则出现 restricted method 警告，未来 JDK 可能阻止。
- **子进程 stdout 只承载 ACP 协议**：任何日志/调试输出混进去都会破坏协议流；stderr 必须异步读，否则缓冲区写满导致子进程挂起。
- **`env` 不得存密钥**：GUI 要提示，日志只记键名不记值。
- **Windows 路径与空格**：进程启动参数按数组原样传递，禁止走 shell 二次解析。
- **`.properties` + `MessageFormat`**：单引号需双写（`It''s`），资源评审逐条检查；不得用 `Properties.load(InputStream)` 的 ISO-8859-1 老路径。
- **逻辑字体**（`Dialog` / `SansSerif`），不硬编码物理字体名；不为「恰好放下某段英文」写死像素宽度。
- **文字抗锯齿由框架统一处理（2026-10-29，FableUI 0.1.2 / ADR-002）**：Swing 的 `Graphics2D` 默认**不做**文字抗锯齿，但没有进程级开关（实测 `UIManager.put(KEY_TEXT_ANTIALIASING, …)`、`-Dswing.aatext`、`-Dawt.useSystemAAFontSettings` **全部无效**）。FableUI 0.1.2 起由 `FTextSurface` 根容器在 `paint()` 入口注入一次、子孙经 `Graphics` 继承，策略在 `com.fable.paint.FTextAntialiasing`（`-Dfable.text.antialiasing=platform|grayscale|off`，默认 platform）。**应用层不要再出现任何抗锯齿代码**：内容区 / 弹窗各包一层 `new FTextSurface(...)` 即可，标题栏与 `FMessageBox` 框架已自带。
- **按钮字号以组件字体为唯一真源（TD-001 已修，2026-10-29 / FableUI 0.1.2 / ADR-017）**：`FControlMetrics.fontSize` 只在 `setMetrics` / `setFontSize` 写入度量的那一刻同步到组件字体，之后布局 / 基线 / 绘制都读 `getFont()`，所以**不再需要**「先 `setFont` 再 `setMetrics`」的配对纪律。改字号仍推荐 `FButtonUI.setFontSize(...)`；`setMetrics` 与 `setFont` 谁后调用谁赢。
