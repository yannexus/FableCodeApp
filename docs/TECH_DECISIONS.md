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

## ADR-016 · 文字抗锯齿下沉到 FableUI（0.1.2），应用层不再逐组件设置

- **状态**：Superseded by FableUI ADR-002（保留作过程记录）
- **日期**：2026-10-29（同日两次修订）
- **上下文**：Swing 的 `Graphics2D` **默认不做**文字抗锯齿（实测 13px 正文在屏幕上只有 1 种亮度级，边缘是硬锯齿），而 FableUI 0.1.1 只在自身绘制路径（按钮等）里设置提示。应用层于是变成「谁画字谁负责设置」，一度有 15 处散落调用。第一版方案是把「根容器 + 三档开关」做在应用层（`ui/theme/TextRendering` + `ui/component/TextSurfacePane`）；随后确认这套机制与业务无关、任何 FableUI 使用方都需要，且标题栏（`layeredPane` 装饰层，不是内容面板子节点）的同类问题也应在框架内解决。
- **决策**：
  1. **能力下沉到 FableUI 0.1.2**：`com.fable.paint.FTextAntialiasing`（三档策略，系统属性 `-Dfable.text.antialiasing=platform|grayscale|off`）+ `com.fable.components.FTextSurface`（根容器，在 `paint()` 入口注入一次）。
  2. **标题栏由框架自己解决**：`FTitleBar.paint()` 统一设置，使用方通过 `addAccessoryComponent` 塞进去的控件不再需要自己声明。`FMessageBox` 内容面板也改由 `FTextSurface` 承载。
  3. **应用层归零**：删除 `ui/theme/TextRendering`、`ui/component/TextSurfacePane` 与 `TextAntialiasingTest`（框架已有覆盖）；业务代码不再出现任何 `applyTextHints*` 调用。
  4. **主窗口与弹窗各包一层框架根容器**：`frame.setContentPane(new FTextSurface(root))`、`dialog.setContentPane(new FTextSurface(panel))`。这是全项目仅剩的两处相关代码。
  5. **不做用户可见设置**：抗锯齿跟随操作系统 ClearType 才是正确行为（框架读 `awt.font.desktophints` 并监听其变化），再叠一层应用内开关会让「系统关了应用还开着」成为可能。
- **理由**：这套机制与业务无关，放在应用层等于每个使用方各复制一份；下沉后策略只定义一次，新增组件零负担。实测 8 个场景（standard / long / running / empty / failed / settings×3）+ Agent 编辑弹窗，在 `PLATFORM` 档下与逐组件方案**逐像素完全一致**（`diffPixels=0`），证明是纯粹的重构而非视觉改动。
- **权衡**：
  - 依赖 `Graphics` 继承这一 Swing 既有机制，属于隐式契约；框架侧有 `FTextAntialiasingTest` 与 `FTitleBarTest` 钉住（应用侧不再重复覆盖）。
  - 全局强制子像素在**缩放变换**下会产生彩边（实测 1.5× 缩放时彩色像素 906、色偏 148），`GRAYSCALE`/`OFF` 档为 0；当前项目无缩放绘制路径。
  - 曾试过 `UIManager.put(KEY_TEXT_ANTIALIASING, …)` 与 `-Dswing.aatext` / `-Dawt.useSystemAAFontSettings`，**实测均不改变 `Graphics2D` 上的 hint**，不能作为全局开关，故未采用。
  - 代价是升级依赖：`fableui.version` 0.1.1 → 0.1.2，需先 `mvn install` 框架（离线或无私钥加 `-Dgpg.skip=true -Dmaven.source.skip=true -Dmaven.javadoc.skip=true`）。

## ADR-017 · 按钮字号以组件字体为唯一真源（修 TD-001）

- **状态**：Accepted（2026-10-29，随 FableUI 0.1.2 发布，框架侧 ADR-003）
- **上下文**：`FButtonUI` 的字号有两条独立来源 —— 布局（`BasicButtonUI.layout`）与基线（`FFormPainter.centeredBaselineY`）都读 `component.getFont()`，绘制（`paintText`）却读 `metrics.fontSize()`。二者不一致时文字被画进按另一个字号量出来的框里，表现为「文案不居中」，严重时被裁。设置页三个 Save 按钮踩过：只调 `setType` + `setFont(13)`、未调 `setMetrics`，度量停在默认 14，当时的补救是补 `setMetrics(32, 12, 13, …)` 让两个 13 恰好相等 —— 任何一方单独调整都会静默复发。详见 TD-001 记录。
- **决策**：按 ADR-014 第 5 条，改在框架层（FableUI 0.1.2，`docs/adr/0003-button-font-size-single-source.md`）：
  1. **组件字体是唯一真源**：`paintText` 改用 `component.getFont()`；`measureContentWidth` 同口径（否则首选宽度按另一字号算出来会把文字裁掉）。
  2. **度量的 `fontSize` 退化为「写入时同步一次」的输入**：`setMetrics` / `setFontSize` 仍然生效，但它们改的就是组件字体；之后使用方 `setFont` 的字号不会被渲染路径覆盖。
  3. **`updateMetrics` 只在字号真变时回写字体**：改内边距 / 圆角 / 最小宽度不再顺手撤销使用方的 `setFont`。
  4. **应用层不再需要「配对 setMetrics」的纪律**：`UI_DESIGN.md` §4.3 的「先 `setFont` 再 `setMetrics`」强制顺序作废；三个 Save 按钮上的 `setMetrics(..., 13, ...)` 保留，但其作用是高度 / 内边距 / 圆角，不再是「把字号凑齐」。
- **理由**：框架侧一次修掉，所有使用方受益；相比「按钮工厂 + 架构测试兜底」（TD-001 方案 1/2），它消除的是**成因**而不是**症状**，也不需要给每个按钮加约定或给全项目加遍历断言。
- **权衡**：
  - **语义变化**：`setMetrics` 与 `setFont` 谁后调用谁赢（以前是「谁读谁说了算」）。这与 Swing 直觉一致，但意味着「先 `setMetrics(…13)` 再 `setFont(14)`」最终是 14px。
  - **度量里的 `fontSize` 会与实际字体脱节**（`setFont(20)` 后读 `metrics.fontSize()` 仍是 12）。这是有意的：它记录「请求过的值」，且不再有代码依赖它做布局或绘制。
  - 代价是升级依赖：`fableui.version` 0.1.1 → 0.1.2（与 ADR-016 同一次升级）。
- **验证**：框架 `FButtonUITest` 新增 2 项逐像素等价用例（度量字号过期 / 只调 `setFont`），反向验证（把 `paintText` 改回按度量派生）会立刻失败；本项目 9 个界面场景重截与本改动前 `diffPixels=0`，即既有观感不变，修掉的是潜在陷阱。

---

## ADR-018 · Agent 接入抽象为「传输 × 服务商」两维，不绑定 CLI 与 ACP

- **状态**：Accepted（2026-10-29）
- **上下文**：ADR-006 把 Agent 接入定为「子进程 stdin/stdout + ACP v1」，`acp/acp.json` 的每条配置只有 `command` / `args` / `env` —— 这三个字段共同隐含了「必须是本机 CLI 进程」这一前提。实际要接的服务商形态不止一种：
  1. **本机 CLI + ACP**（OpenCode、Qwen Code、Claude Code 的 ACP 模式）—— 现有形态；
  2. **本机 CLI + 其它行协议**（Aider 的脚本模式、自研工具的 JSON-Lines）—— 传输同是子进程，但协议不同；
  3. **HTTP 服务 + 流式响应**（OpenAI 兼容 `/v1/chat/completions`、Anthropic Messages、各类自建网关）—— 没有子进程，靠 HTTP + SSE / chunked 流；
  4. **HTTP 但协议是 ACP**（远程 ACP server / WebSocket 承载）—— 传输与协议两个维度各自独立组合。
  把「CLI + ACP」写死在配置模型里，等于把维度 1 的一个具体取值当成全部，后续每加一种都要改 `AgentProfile`、设置页、连接层与权限流。
- **决策**：把 Agent 接入拆成两个正交维度，配置里分别声明：
  - **传输（transport）**：Agent 进程/连接怎么建立。首期 `stdio`（子进程）与 `http`（HTTP 客户端）两种；预留 `ws`。
  - **协议（protocol）**：连接建立后说什么，即**响应格式（wire format）**。`transport=stdio` 下为 `acp`；`transport=http` 下有 `openai-chat`（Chat Completions）、`openai-responses`（Responses API）、`anthropic-messages`（Claude Messages）。三者请求体/响应体形状互不相同：Chat Completions 用 `messages[]` + `choices[].delta`，Responses 用 `input` + 语义化事件流（`response.output_text.delta` 等），Messages 用 `system` 独立字段 + `content[].text_delta` 与 `event:` 命名 SSE。首期只实现 `stdio+acp`，其余三种建模型与 UI、连接时明确拒绝。
  配置项从「命令三元组」改为**带 `transport` / `protocol` 判别字段的联合体**：
  ```json
  {
    "id": "opencode",
    "displayName": "OpenCode",
    "enabled": true,
    "transport": "stdio",
    "command": "opencode",
    "args": ["acp"],
    "env": {},
    "protocol": "acp"
  }
  ```
  HTTP 形态：
  ```json
  {
    "id": "local-gateway",
    "displayName": "Local Gateway",
    "enabled": true,
    "transport": "http",
    "baseUrl": "http://127.0.0.1:8080/v1",
    "protocol": "openai-chat",
    "model": "gpt-4o-mini",
    "headers": { "X-Org": "team-a" },
    "auth": { "type": "bearer", "envVar": "FABLECODE_GW_TOKEN" }
  }
  ```
  实现上引入 `AgentConnector` 接口（连接、发送、取消、关闭），按 `transport` 分派到 `StdioConnector` / `HttpConnector`；`protocol` 侧引入 `AgentProtocolAdapter`（把协议事件翻译成应用层 `SessionEvent`），按 `protocol` 分派到 `AcpAdapter` / `OpenAiChatAdapter`。**UI 层只见应用层 `SessionEvent`，不感知协议差异。**
- **理由**：
  - 两个维度独立组合，避免「CLI/HTTP × ACP/OpenAI」四份重复实现；
  - 现有 ACP 路径可原样退化为 `transport=stdio, protocol=acp`，兼容已有 `acp.json`（缺 `transport`/`protocol` 字段时按此默认推断，见下）；
  - 设置页只需按 `transport` 切换表单字段（`stdio` 显示 command/args/env；`http` 显示 baseUrl/model/headers/auth），不必为每个服务商做专属页面；
  - 权限与取消语义统一由适配器映射（ACP `session/request_permission` → `ApprovalRequest`；OpenAI 兼容流式工具调用不产生审批 → 由应用层「权限档位」承担门禁）。
- **兼容规则**：读旧配置时，若条目**无** `transport` 且**有** `command`，推断为 `transport=stdio`；若**无** `protocol`，推断为 `protocol=acp`。保存时一律写出完整字段（`version` 升为 `2`，`version=1` 仍可读）。这样用户手上的旧 `acp.json` 不需要改就能继续用。
- **权衡**：
  - **安全面扩大**：HTTP 形态把「密钥」引入配置。决策是**只允许通过 `auth.envVar` 引用环境变量名，配置里不存密钥值**；UI 上该字段显示变量名而非值，且日志脱敏按 `DESIGN.md` §10.4 执行。
  - **能力差异必须显式表达**：ACP 有原生权限请求，OpenAI 兼容没有。应用层不能假装它们等价 —— 由适配器声明 `capabilities`（`permissions` / `cancel` / `toolUse` / `streaming`），UI 依据能力决定是否展示审批块、Stop 按钮语义与工具活动行。不支持的显示为不可用，不画假控件。
  - **成本**：新增两个接口与四个实现类，`AgentProfile` 改为密封层次；比「只改一个枚举」重，但避免了以后每接一家就改一次核心模型。
- **验证**：`AgentProfile` 反序列化同时接受 v1（命令三元组）与 v2（判别联合）两种形态，单测覆盖 4 组缺失字段推断；设置页两个 `transport` 的表单分支各有一个评审场景；`SessionEvent` 契约测试保证两种适配器产出一致形状。

## 待定 / 需确认的决策

- **LICENSE 协议选型**（项目当前私有，候选 MIT / Apache-2.0 / GPL-3.0，需核对 FableUI 许可后确定）。
- `jpackage` 产物中 `acp/` 的期望位置与初始内容（`DESIGN.md` §15 第 16、20 项）。

---

## 待办 · 技术隐患与清理项

> 已确认存在、但当前不阻塞交付的问题。每条须写清**成因**、**已踩过的现场**与**候选修复方案**，修复后从本节移除并把结论沉淀成 ADR。

### TD-001 · `FButtonUI`：`setFont` 与 `setMetrics` 的字号不一致会让按钮文字偏心

- **状态**：**已修复**（2026-10-29，FableUI 0.1.2 / 框架 ADR-003；本项目 ADR-017）
- **成因（留档）**：框架里字号有两个来源 —— 布局与基线读 `component.getFont()`，绘制读 `metrics.fontSize()`，不一致时「框按 A 号字量、字按 B 号字画」，表现为文案偏上 / 偏下、不居中，严重时被裁。
- **已踩过的现场**：设置页三个 Save 按钮（`AgentsPage` / `LoggingPage` / `AgentEditDialog`）只调 `setType` + `setFont(13)`、未调 `setMetrics`，度量落到默认 14，文案不居中；当时的补救是补 `setMetrics(32, 12, 13, RADIUS, 0)`，靠「两个 13 恰好相等」压住，任何一方单独调整都会静默复发。
- **修复**：`paintText` 与 `measureContentWidth` 改为读组件字体，`resolveFont` 不再按度量派生；`updateMetrics` 只在字号真变时回写字体。详见 ADR-017。
- **回归保护**：框架 `FButtonUITest.textRenderingIgnoresStaleMetricsFontSize` / `setFontAloneKeepsTextCentered` 两项逐像素等价用例；本项目侧无需再加架构断言把「字号必须配对」当纪律。
