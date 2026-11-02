# FableCode · 任务清单（TODO.md）

> 本文记「当前动作级待办」；阶段结论与交接细节以 `docs/HANDOFF.md` 为准（`docs/` 下没有独立的 ROADMAP 文件，历史上有过，已合并进本文）。
> 完成任务后勾选，并同步 `docs/HANDOFF.md`、`.mem/` 当日记忆。
>
> **勾选规矩（2026-11-02 起强制）**：`[x]` 必须能指出**实现文件路径**。指不出来的一律写 `[ ]`。
> 进度表骗人的代价比缺一条待办大得多：上一版把 11 个不存在的类勾成了完成，见下面的核对记录。

状态图例：`[ ]` 待办 · `[x]` 已完成 · `[~]` 进行中

## 进度核对记录（2026-11-02）

**错因**：UI 从 Swing 迁到 JavaFX 时，旧 `ui` 包整体删除重做，但进度表沿用了「当时写完过」的勾选状态，
于是一批 **Swing 期（或计划期）的类名**被当成 FX 期已完成。

**逐条核对结果**（用 `grep "class <名字>"` 在 `src/main/java` 全量搜过，以下 11 个类在 FX 代码里不存在）：

| TODO 曾勾成已完成 | 实际 |
|---|---|
| `MessageBlock` / `RichTextView` / `SystemNoteRow` | 不存在；对应能力由 `ConversationView` + `FMessage`/`FMessageBody`/`FSystemNote` 承担 |
| `ToolActivityRow` | 不存在；只有模型 `conversation/ToolActivity`，无视图 |
| `ComposerPanel` | 不存在；输入器是 `Workbench.buildComposer()` 里的临时代码，只有排版 |
| `DrawerPanel` / `ActivityPane` / `OutputPane` / `LogsPane` | 不存在；`FDrawer` 组件有，未挂到界面 |
| `InlineApprovalBlock` / `ApprovalResultRow` | 不存在；只有模型 `ApprovalRequest` / `ApprovalResult` |
| `ui/fixture` 包 | 不存在；预览数据在 `ui/shell/PreviewFixtures` |
| 「依赖 FableUI 0.1.1」 | 已不成立；现为 JavaFX **27.0.1** + `release 25` |

**同时确认属实**（保留原勾选）：M1 的 ACP / 日志 / i18n / 运行时全部在（见下方 M1 小节）；
脚本 `run-app.ps1` / `run-ui.ps1` / `preview-ui.ps1` / `shot-window.ps1` / `check-i18n.ps1` 均在。

## 现状快照（2026-11-02，按文件核对）

**已经在跑的东西**：

| 能力 | 实现文件 |
|---|---|
| 入口（JavaFX 27） | `App` → `FxApp`（`-Dfablecode.shot` 可导出场景图验收） |
| 窗口壳（EXTENDED + HeaderBar） | `ui/FxWindow` + `ui/titlebar/FTitleBar`、`FTitleBarButton` |
| 工作台骨架（标题栏 / 双活动栏 / 左右面板 / 中央 / 状态栏） | `ui/shell/Workbench` |
| 面板空态（无目录 / 无会话 / 非 Git 仓库） | `Workbench.panelEmpty(...)` |
| 会话正文（消息 / 系统提示 / 错误块） | `ui/conversation/ConversationView` |
| Markdown（段落 / 标题 / 列表 / 围栏代码 / 行内代码 / 加粗） | `conversation/MarkdownRenderer` + `markdown/MarkdownParser` |
| 代码块（语言 + Copy + 横向滚动） | `ui/components/FCodeBlock` |
| 输入器 | **只有排版**，`Send` 恒禁用（无会话服务） |
| 图标（Lucide 几何 + 主题色） | `ui/icon/LucideIcon`、`FIconRegistry` |
| 主题 token / 配色守卫 | `ui/theme/*` + `ThemePaletteTest` |
| 预览数据 | `ui/shell/PreviewFixtures`（`-Dfablecode.preview=standard\|long`） |
| ACP 协议层 / 日志 / i18n / 运行时 | `acp/*`、`logging/*`、`i18n/*`、`runtime/*`（M1，完整） |

**还没有的东西**（组件可能已存在，但没接到界面上）：

- 会话服务接线（发消息、流式入正文、取消）——**最影响「能不能用」的一项**
- 输入器行为（Enter / Shift+Enter / IME、Send↔Stop、Agent 选择器、权限档位芯片）
- 多页签行为（新建 / 关闭 / 复用、代码文件页签、空态）——`FTabBar` 有，界面只有 1 个固定页签
- 底部抽屉（Activity / Output / Logs）——`FDrawer` 有，未挂
- 行内审批块与审批结果行（模型齐、视图缺）
- 工具活动行（模型齐、视图缺）
- 流式追底 / 上滚暂停 / Jump to latest
- 文件树、会话列表、分支条（`FFileTree` / `FListView` 有，未接线）
- Git 面板内容（当前只有「Not a Git repository」空态）
- 设置页（Agents / Logging / About + 编辑弹窗）
- 代码块语法高亮（原型有 `.tok-*`，当前单色）
- 状态栏 `Logs` 按钮的真实行为

## 下一步执行顺序（按「能不能用」排，不再按里程碑序号）

1. **会话服务接线**：`AcpClient` → `ConversationView`（发送、流式追加、取消），输入器随状态切 Send/Stop。
2. **抽屉**：先定一件事——原型 `.drawer.collapsed{display:none}`（完全隐藏、由状态栏 Logs 按钮打开）
   与 `UI_DESIGN.md` §16.3「折叠后仅剩 34 的标签条」冲突。**按原型做**（视觉基线优先），并改掉文档那一句。
3. **行内审批块 + 审批结果行**（原型 `#permission` 已画）。
4. **文件树 / 会话列表 / 分支条**接线（原型 `#standard` / `#git` 已画）。
5. **多页签**（新建 / 关闭 / 复用 / 空态，原型 `#tabs` 已画）。
6. **设置页**（原型 `#settings*` 五个场景已画）。
7. **UI 验收**：100% / 125% / 150% 缩放、长文本、键盘焦点、i18n 静态扫描。

> 规则不变：**原型里没有的界面或状态，先补 `design/ui-prototype.html`（含 `#场景` 入口），确认后再写 Java**；
> 空态 / 加载态 / 错误态同样算界面（`UI_DESIGN.md` §16.5 第 0 步）。

## 2026-11-02 全量 UI 校验（对照 design/ui-prototype.html）

> 结论：**外壳几何与配色已对齐，主体内容尚未接线**。

已对齐（实机 1440×900 采样）：标题栏 40 / 活动栏 48 / 左面板 256 / 右面板 288 / 页签栏 36 / 状态栏 24 /
消息列与输入器 840 / 背景层级 `#17181C`·`#1C1D22`·`#23252C` / 主色 `#7B7FF6`。

本轮已修：无底无边按钮已删（组件侧同步删 `FButton.Variant.QUIET`）、组件内中文字面量走 i18n、
演示假数据删除（改空态）、标题栏 38→40、活动栏指示条左右对称（HB-022）、图标几何对齐 Lucide（HB-024/025）、
标题栏底线贯通（HB-026）、活动栏分隔线恢复（HB-023）。

## M1 · ACP 原型（已完成，2026-10-26；2026-11-02 复核仍在）

- [x] **M1-1** 不依赖 GUI 的 ACP 命令行原型（`acp/` + `runtime/FableCodeCli`）：`AcpProcessManager`、
  `AcpStderrPump`、`AcpConnection`/`AcpClient`、`protocol/`、`AcpRequestManager`、`AcpPermissionHandler`
- [x] **M1-2** 文件日志：`app` / `acp` / `agent-stderr` / `process` 通道落盘（异步队列、脱敏、轮转）
- [x] **M1-3** i18n 门面（`I18n` / `I18nKeys` / 英文资源）
- [x] **M1-4** 从 `acp/acp.json` 加载 OpenCode 配置并完成一次 ACP 往返
- [x] **M1-5** 验收：初始化 / 会话创建 / 消息往返 / 权限 / 取消 / 异常 / 日志 / i18n / 配置来源 / 退出清理

> M1 是纯 Java 层，不受 UI 重做影响；`mvn -o test` 里 ACP 用例在无 `opencode` CLI 时自动跳过。

## M2 · JavaFX 工作台重建（进行中，见顶部现状快照）

### 已完成（每个都能指出文件）

- [x] 入口 `App` → `FxApp`（JavaFX 27.0.1 / release 25），`run-app.ps1` 可用
- [x] 窗口壳 `FxWindow`（EXTENDED + HeaderBar）、`FTitleBar` + `FTitleBarButton`
- [x] 工作台骨架 `ui/shell/Workbench`：双活动栏 / 左右面板 / 中央页签栏 / 状态栏；默认左开右收
- [x] 面板空态 `Workbench.panelEmpty`（无目录 / 无会话 / 非 Git 仓库）
- [x] 会话正文 `conversation/ConversationView`：消息 / 系统提示 / 错误块 + 限宽 840 + 滚动
- [x] Markdown `conversation/MarkdownRenderer`（段落 / 标题 / 列表 / 围栏代码 / 行内代码 / 加粗）
- [x] 主题 token、配色守卫 `ThemePaletteTest`、图标 `LucideIcon` + `FIconRegistry`
- [x] 预览入口 `-Dfablecode.preview=` 与验收用的 `-Dfablecode.shot=`（场景图导出）

### 待做

- [ ] 输入器行为（Enter / Shift+Enter / IME / Send↔Stop / Agent 选择器 / 权限档位）
- [ ] 会话服务接线（发送、流式追加、取消、草稿隔离）
- [ ] 多页签（新建 / 关闭 / 复用 / 空态）与代码文件页签
- [ ] 底部抽屉（Activity / Output / Logs；`FDrawer` 已在，未挂）
- [ ] 工具活动行（`conversation/ToolActivity` 模型在，视图缺）
- [ ] 流式追底 / 上滚暂停 / Jump to latest（原型未画跳跃提示，需先补原型）
- [ ] 文件树 / 会话列表 / 分支条接线
- [ ] 状态栏 `Logs` 按钮行为与日志降级提示

## M3 · 审批与活动（UI 尚未开始）

- [ ] 行内权限审批块 + 审批结果行（模型 `ApprovalRequest` / `ApprovalResult` / `ApprovalOption` 齐；
  视图一行都没有，`ConversationView` 遇到这两类条目**故意跳过**，不画临时样式）
- [ ] 活动列表（抽屉 Activity 页签，按工具 ID 原地更新）
- [x] 错误/通知展示组件：`FErrorBlock`（标题 + 影响 + 可选详情 + 动作区；已接进 `ConversationView` 的标题/影响两段）、
  `FSystemNote`（info / warn 两档，已接）
- [ ] `FSystemNote` 补 error 档并把三档语义接到真实事件
- [ ] 权限批准/拒绝往返、取消处理、审计日志（逻辑阶段）

## M4 · 持久化、Git 面板与 Agent 配置 GUI（UI 骨架优先）

### UI

- [ ] Agent 配置页面：列表、表单、启用/禁用、设为默认、只读降级提示
- [ ] Git 面板：分支、暂存/未暂存分区、空工作区与错误态
- [ ] 设置入口与设置页导航骨架

### 逻辑（UI 评审后）

- [ ] 配置 / 最近工作区 / 会话索引 / 日志配置持久化
- [ ] 右侧 Git 状态刷新、暂存/未暂存分组与共享状态
- [ ] 设置页 Agent 配置读写（增删改 / 启用禁用 / 设默认 / 外部修改检测 / 只读降级）

## M5 · 分支快捷切换（UI 骨架优先）

### UI

- [ ] 分支选择浮层：搜索、本地分支列表、当前分支高亮
- [ ] 切换确认框：未提交更改提示、Agent 运行中阻止提示、失败摘要
- [ ] 分支名过长省略与 tooltip

### 逻辑（UI 评审后）

- [ ] 分支切换、安全检查（未提交更改、Agent 运行中阻止）
- [ ] 文件树与右侧面板同步刷新
- [ ] `GIT` 审计日志

## M6 · 便携版（后续）

- [ ] JDK 25 的 app-image / 运行时（当前 `release 25` + JavaFX 27.0.1）
- [ ] 发布说明、诊断导出
- [ ] 干净 Windows 环境验收

## 其他 / 流程

- [ ] `docs/HANDOFF.md` 仍停在 Swing 时代（M2/M3、抗锯齿那几轮），需按 JavaFX 现状重写——**会误导接手者，优先级高**
- [ ] 选定 LICENSE 协议并替换占位文本
- [ ] 同步维护 README / DEVELOPMENT / HANDOFF / `.mem`

> 历史条目（FableUI 期，框架已移除，仅作追溯）：TD-001 按钮字号一致性、`FButtonUITest` 像素等价用例、
> ADR-017 等结论针对 Swing 版 `FButtonUI`，对当前 JavaFX 侧不适用，不再列为待办。
