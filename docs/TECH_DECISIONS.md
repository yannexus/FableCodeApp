# FableCode · 架构决策记录（TECH_DECISIONS.md / ADR）

> 记录本项目的**关键技术决策、理由与权衡**，避免后续开发者/Agent 重复评估或无意推翻已定决策。格式：**状态**（Accepted / Proposed / Superseded）、**日期**、**上下文**、**决策**、**理由**、**权衡**。
>
> 新增决策时必须追加一条；调整既有决策须先写新 ADR 说明，再改代码。部分选型来自 `DESIGN.md` §3，落地为决策。

---

## ADR-001 · 使用 JDK 25（LTS）作为语言与工具链基线

- **状态**：Accepted
- **日期**：2026-10-25
- **上下文**：FableCode 基于 FableUI（Swing/JNA），需确定 Java 版本。FableUI 目标分支仍可能锁定 21。
- **决策**：以 **JDK 25（LTS）** 为基线；`maven.compiler.release=25`；编译、`jpackage`、`jlink` 使用同一 JDK 25 安装。
- **理由**：JDK 25 为 LTS，与 21 相比模块结构无破坏性变化；Swing、`java.util.logging`、`ResourceBundle`、`jpackage`、`jlink` 用法一致。
- **权衡**：若 FableUI 依赖树仅在 21 及以下可用，需临时将字节码降到 21——但**不得默默降级**，必须写入 `pom.xml` 注释与发布说明。

## ADR-002 · GUI 基于自有 FableUI（Swing/JNA），不引入重型 UI 框架

- **状态**：Accepted
- **日期**：2026-10-25
- **上下文**：需要一个 Windows 桌面 GUI，且开发者已有 FableUI 框架（公开仓库 `qsyan/FableUI`）。
- **决策**：GUI 层基于 **FableUI + Swing**；应用层只负责展示与交互，不把业务逻辑塞入框架。
- **理由**：复用自有框架、掌控组件与主题；避免引入额外 GUI 框架带来的依赖与打包复杂度。
- **权衡**：FableUI 组件 API 需以实际分支源码为准（开发方案 §4、§15）；不臆造框架方法。

## ADR-003 · 使用 JDK 内置 `java.util.logging` + 自定义异步 Handler，不引入第二套日志门面

- **状态**：Accepted
- **日期**：2026-10-25
- **上下文**：需要结构化、可脱敏、可轮转、可诊断导出的日志，且要保持 `jlink` 模块精简。
- **决策**：首选 **`java.util.logging`** + 自定义异步 Handler/Formatter，按通道分文件、轮转、脱敏。
- **理由**：零第三方依赖，`jlink` 只需 `java.logging`；避免日志门面冲突。
- **权衡**：后续若确需更成熟生态，再评估 SLF4J + Logback，但必须保证全项目**只保留一套日志门面**且打包链路已验证。

## ADR-004 · i18n 使用 JDK `ResourceBundle` + UTF-8 `.properties`，不引入 ICU4J

- **状态**：Accepted
- **日期**：2026-10-25
- **上下文**：需要所有用户可见文案资源化；第 1 版仅英文（en-US）。
- **决策**：用 **`java.util.ResourceBundle`** + `.properties`（UTF-8），应用层 `I18n` 门面 + `I18nKeys`；不引入 ICU4J。
- **理由**：避免额外依赖与打包复杂度；`jlink` 只需 `java.base`；`MessageFormat` 足够覆盖首期占位符需求。
- **权衡**：第 1 版不实现完整 ICU 复数/性别语义；英文单复数采用简单约定（开发方案 §17.5）。**禁止** `Properties.load(InputStream)` 的 ISO-8859-1 老路径。

## ADR-005 · Git 调用系统 `git` 可执行文件，不引入 JGit

- **状态**：Accepted
- **日期**：2026-10-25
- **上下文**：首期只需 Git 只读状态 + 分支切换。
- **决策**：调用本机 `git`，解析稳定输出；不引入 **JGit**。
- **理由**：首期范围小，避免额外依赖与打包复杂度。
- **权衡**：必须验证目标机器 `git` 存在及版本；命令固定参数、限定超时，**禁止拼接用户输入**（防注入）。

## ADR-006 · ACP 通过子进程 stdin/stdout 通信，不直接请求模型 API

- **状态**：Accepted
- **日期**：2026-10-25
- **上下文**：首期代理本机 CLI Agent（OpenCode）。
- **决策**：ACP 使用子进程 **stdin/stdout（JSON-RPC 2.0）** 通信；不自行实现模型 API 客户端。
- **理由**：模型调用、代码分析、工具执行由 CLI 负责；FableCode 专注桌面 GUI、ACP 客户端与配置。
- **权衡**：模型密钥由 CLI 自行管理，FableCode **不硬编码、不接触密钥**。

## ADR-007 · Agent 配置持久化到 `<应用根目录>/acp/acp.json`，GUI 可读写、兼容手动编辑

- **状态**：Accepted
- **日期**：2026-10-25
- **上下文**：需要管理 Agent 启动配置，且希望用户可手动编辑。
- **决策**：`acp/acp.json` 采用**原子写入 + `.bak` 备份**；启动加载不创建目录/不写文件；GUI 首次保存时按需创建 `acp/` 目录；保存前检测外部修改。
- **理由**：兼顾 GUI 便利与手动编辑兼容；原子写入 + 备份防止损坏。
- **权衡**：第 1 版不做运行中热重载（需手动「重新加载 Agent 配置」）；`acp/` 目录下其他文件第 1 版不读取。

## ADR-008 · JSON 库选用 Jackson，不引入 Gson

- **状态**：Accepted
- **日期**：2026-10-25（2026-10-26 落地）
- **上下文**：需要解析/序列化 JSON-RPC 报文与配置。
- **决策**：全项目使用 **Jackson**（`com.fasterxml.jackson.core:jackson-databind`，当前 `2.22.4`），只保留一个 JSON 库；**不引入 Gson**。
- **理由**：避免重复引入与依赖膨胀；Jackson 对 record、`JsonNode` 与流式解析支持完整。
- **权衡**：新增依赖会进入 jlink/jpackage 打包链路；必须与 FableUI 的依赖树一起验证。

## ADR-009 · 发布为 Windows x64 免安装便携目录（app-image），可选 `jlink` 裁剪

- **状态**：Accepted
- **日期**：2026-10-25
- **上下文**：需交付不依赖外部 JDK 的 Windows 应用。
- **决策**：用 **`jpackage --type app-image`** 生成应用映像；如需控制体积再用 `jlink` 裁剪运行时；最终交付便携目录压缩包。
- **理由**：免安装、易分发、用户偏好与程序文件分离（`data/`）。
- **权衡**：编译、`jlink`、`jpackage` 必须用同一 JDK 25；`acp/` 初始内容（预置 vs 首次保存创建）需在打包脚本中明确（`DESIGN.md` §15 第 20 项）。

## ADR-010 · ACP v1 按官方 schema 实现，字段名以实测为准

- **状态**：Accepted
- **日期**：2026-10-26
- **上下文**：早期设计文档把 `initialize` 字段写作 `capabilities` / `info`；ACP v1 官方 schema 为 `clientCapabilities` / `clientInfo`，两者不一致。
- **决策**：以 ACP v1 官方 schema 与真实 Agent 实测为准。`initialize` 使用 `protocolVersion` / `clientCapabilities` / `clientInfo`；消息按行分隔，每行一个 JSON-RPC 对象；`session/new` 携带绝对路径 `cwd` 与 `mcpServers`。
- **理由**：本机 OpenCode 2.x 实测确认上述字段与换行分隔可正常握手、创建会话并完成提示词往返（见 `OpenCodeAcpLiveTest`）。
- **权衡**：后续 ACP 版本升级时需重新核对 schema；不得把不同版本的字段混用。

## ADR-011 · Windows 批处理入口通过 `cmd.exe /d /c` 启动

- **状态**：Accepted
- **日期**：2026-10-26
- **上下文**：Windows 上 npm 安装的 `opencode` 实际为 `opencode.cmd`，ProcessBuilder 无法直接执行批处理文件。
- **决策**：`PlatformCommandResolver` 在 PATH 中优先解析 `.exe`，遇到 `.cmd` / `.bat` 时用 `cmd.exe /d /c <脚本路径> <参数...>` 启动；参数仍以数组传递，禁止拼接成单一命令行字符串。
- **理由**：保证默认配置 `command: "opencode"` 在 Windows 可直接使用，同时不解析或改写用户参数。
- **权衡**：批处理路径含特殊字符时需额外验证；`.exe` 路径不经过 shell，优先使用。

## ADR-012 · M2 起的界面布局沿用 FableUI 的 `com.fable.layout`

- **状态**：Accepted
- **日期**：2026-10-26
- **上下文**：FableUI 全仓约定禁用 Swing 原生布局管理器（`BorderLayout` / `BoxLayout` / `GridLayout` / `FlowLayout` / `GridBagLayout`），统一使用 `com.fable.layout`。FableCode 是否沿用需用户确认。
- **决策**：**沿用**。FableCode 的界面布局统一使用 `FContainer` / `FHeader` / `FMain` / `FFooter` / `FAside`、`FStack`、`FRow` / `FCol`、`FSplitter` / `FSplitterPanel` 等 `com.fable.layout` API；业务代码不得新增 Swing 原生布局管理器。
- **理由**：与 FableUI 同源风格、同一套 grow / gap / 断点语义，避免混用两套布局心智模型；用户已确认。
- **权衡**：Swing 原生布局管理器的第三方示例不能直接照搬；需要按 `docs/LAYOUT.md` 的模型改写。非布局用途的 `JPanel` 仍可使用，但必须安装 `com.fable.layout` 的布局管理器。

## ADR-013 · 采用「UI 优先、逻辑后置」的交付顺序

- **状态**：Accepted
- **日期**：2026-10-26
- **上下文**：M2 工作台已可运行，但界面与 `DESIGN.md` §8 的双侧工作台仍有差距；如果继续按 M3→M4→M5 先填逻辑，容易出现界面反复返工、后端能力先于交互验证的问题。
- **决策**：里程碑编号继续表示**功能域**，但执行顺序调整为：
  1. 先完成 M2 工作台 UI 收尾；
  2. 再完成 M3 / M4 / M5 的主要界面骨架、状态与交互（允许使用只读/模拟数据做 UI 评审）；
  3. UI 评审通过后，按 M3→M4→M5 顺序填充 ACP 权限、持久化、Git/分支等真实逻辑；
  4. 最后进入 M6 便携版打包。
- **理由**：先锁定布局、文案、空态/错误态、键盘焦点和视觉反馈，减少后续逻辑接入导致的界面返工；符合 `DESIGN.md` §8 的双侧工作台要求。
- **权衡**：M3–M5 的“完成”拆成 **UI 完成** 与 **逻辑完成** 两个门槛；文档中必须区分 `[~] UI` 与 `[ ] 逻辑`，不得把仅完成界面的阶段误报为里程碑完成。生产路径不得用模拟数据冒充真实能力。

## ADR-014 · FableUI 能力边界：骨架复用，对话/审批/图标走应用层 DIY

- **状态**：Accepted
- **日期**：2026-10-27
- **上下文**：`design/ui-prototype.html` 定义了双侧工作台、行内权限审批、连续消息流、Markdown/代码块、可搜索分支浮层与 Lucide 图标。需确认 FableUI **0.0.4** 能否直接承载，避免再次出现“UI 不达预期后返工”。
- **决策**：
  1. **直接复用** FableUI 的标题栏/窗口控制（`FTitleBar` + `WindowController`）、布局（`FContainer` / `FHeader` / `FMain` / `FFooter` / `FStack` / `FRow` / `FCol` / `FAside` / `FBreakpoint`）、分割器（`FSplitter` / `FSplitterPanel`）、文件树（`FTree`）、表格（`FTable` / `FTableModel` / `FTableColumn`）、标签页（`JTabbedPane` + `FTabbedPaneUI`）、表单控件、`FButtonUI`、`FTag` / `FBadge`、`FAlert` / `FEmpty` / `FResult` / `FSkeleton` / `FLoading`、`FMessageBox` 与主题（`FableTheme.deriveFrom`）。
  2. **应用层 DIY**：`ConversationView`、`MessageBlock`、`MarkdownView`、`CodeBlock`、`ToolActivityRow`、`InlineApprovalBlock`、`ComposerPanel`、`BranchPopover`、`ProjectSwitcher`、`FableCodeIcons`、`ActivityBar` / `ActivityIcon`。以继承或组合实现，不复制或修改 FableUI 源码。
  3. **SVG 图标**：构建期把官方 Lucide SVG 预渲染为多倍 PNG，经 `FImageIcon` 加载；记录图标名、版本与 ISC 许可；禁止手绘近似。
  4. **主题**：新增 `fablecode-theme.css`，用 `FableTheme.deriveFrom(FableTheme.of(ThemeMode.DARK), "/theme/fablecode.css", "fablecode")` 覆盖 `--window-background`、`--title-background`、`--color-primary`、`--border-*`、`--fill-*`、`--radius-base`；只用 `--` 变量，不写 at-rule / 嵌套 / calc。
  5. **不改框架**：若某项能力必须改 FableUI，先新增 ADR 说明范围与风险，再动框架；业务逻辑不得进入框架。
- **理由**：FableUI 已覆盖工作台骨架、树/表/标签页/表单/主题，直接复用可保持视觉与打包一致；但 0.0.4 没有聊天/Markdown/代码块/SVG/任意内容 popover，强行找“近似组件”会造成体验与维护问题。应用层组合能保持依赖精简，并把 UI 迭代限制在 FableCode 内。
- **权衡**：应用层组件数量增加（约 8–10 个），需自行处理焦点、IME、滚动锚定、DPI 与主题重绘；Swing 与 HTML 存在像素差异，必须按 `UI_DESIGN.md` §15.5 验收；若后续 FableUI 升级提供聊天/富文本/SVG 能力，应优先替换 DIY 实现并记录 ADR。

## ADR-015 · 颜色 token 以主题 CSS 为唯一来源，Java 只保留语义读取

- **状态**：Accepted
- **日期**：2026-10-28
- **上下文**：`FableCodeTokens` 原先把 18 个色值写成 `static final Color` 字面量，而 `theme/fablecode-theme.css` 里同时声明了同一套取值，形成两套来源。已经产生过真实故障：CSS 漏声明 `--title-button-background`，框架默认 `#26282B` 透出，而代码里 `SURFACE` 与 CSS 的 `--title-background` 都是 `#1C1D22`——同一块标题栏两种底色，编译与测试都不报错。此外 `CLOSE_HOVER` 与 `--close-button-hover-background` 同值且从未被使用，是典型的漂移产物。
- **决策**：
  1. **值只写在 CSS**：应用自有颜色用 `--fc-*` 命名空间声明在 `fablecode-theme.css`，不直接复用框架语义键（面板底色不应等于标题栏底色，否则改一处连带改另一处）。
  2. **Java 侧只做语义读取**：`FableCodeTokens` 保留语义命名（`textMuted()` / `surface()`），实现为方法而非常量，值经 `FableThemeColors.color(key, null)` 读取；缺键时返回显式错误色（洋红）并 WARN 一次，不静默回退。
  3. **必须用方法而不是 `static final`**：静态常量在类加载期定型，可能早于主题安装，会把框架默认色固化。
  4. **字体不跟随 `--font-family`**：框架把 CSS 字体栈解析成单一已安装族（且要求可显示中文，实际落到 Microsoft YaHei UI），会让拉丁文全部变成雅黑字形；逻辑字体 `Dialog` / `Monospaced` 才带逐字回退，是 CSS 字体栈在 Swing 里的对应物。字号属于布局取值，仍留在 Java。
  5. **一致性有测试兜底**：`FableCodeTokensTest` 反射收集 `KEY_*` 常量，与样式表里的 `--fc-*` 声明双向校验（缺声明、死变量都失败）。
- **理由**：主题切换、浅色主题、配色评审都只需要改 CSS；代码里不再出现色值字面量，评审 diff 能直接看出「改的是颜色还是逻辑」。
- **权衡**：颜色改为调用期读取，已成型的组件仍持有构造期取到的 `Color` 实例，运行期换主题需要组件重新应用（与改造前一致，框架提供 `refreshTheme`）；少数字面量（缺失键的洋红诊断色、`alpha()` 派生色）仍留在 Java，属于诊断与派生，不构成第二套色板。

---

## 待定 / 需确认的决策

- **LICENSE 协议选型**（项目当前私有，候选 MIT / Apache-2.0 / GPL-3.0，需核对 FableUI 许可后确定）。
- `jpackage` 产物中 `acp/` 的期望位置与初始内容（`DESIGN.md` §15 第 16、20 项）。
