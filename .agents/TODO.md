# FableCode · 任务清单（TODO.md）

> 与 `docs/ROADMAP.md`（里程碑追踪）配套：ROADMAP 记"阶段进展"，本文记"当前动作级待办"。完成任务后勾选并同步 ROADMAP、HANDOFF、MEMORY、CHANGELOG。

状态图例：`[ ]` 待办 · `[x]` 已完成 · `[~]` 进行中

## 2026-11-02 全量 UI 校验（对照 design/ui-prototype.html）

> 结论：**外壳几何与配色已对齐，主体内容尚未接线**。几何/颜色类问题本轮已改；「未接」的项按里程碑排。

### 已对齐（实机 1440×900 采样）

| 项 | 原型 | 实测 |
|---|---|---|
| 标题栏高 | 40 | 40（本轮从 38 改回） |
| 活动栏宽 | 48 | 48 |
| 左 / 右面板宽 | 256 / 288 | 256 / 288 |
| 页签栏高 | 36 | 36 |
| 状态栏高 | 24 | 24 |
| 消息列 / 输入器宽 | 840 | 840 |
| 背景层级 | #17181C / #1C1D22 / #23252C | 一致（HB-021） |
| 主色 | #7B7FF6 | 一致 |

### 本轮改掉的偏差

- `FButton.Variant.QUIET` 与 `.f-button-quiet`：原型已删除「无底无边」按钮（`79feeaa`），组件侧同步删除；次级操作统一 `DEFAULT`。
- `FCodeBlock` 的「复制 / 已复制」硬编码中文 → `action.copy` / `action.copied`，英文资源。
- `FxApp` 里的演示骨架（假会话、假文件、中文占位）→ `ui/shell/Workbench`，全英文、空态优先，不放假数据（§12）。

### 待修（按优先级）

- [x] **图标统一**：活动栏 / 空态 / 页签关闭已换成 `LucideIcon`（几何照抄原型 sprite，24 栅格、stroke 1.75、按尺寸缩放）。**标题栏三枚系统按钮不换**（2026-11-02 决议）：保留 `FTitleBarButton` 的 18 栅格 1px 方头直角图形，原型 sprite 已新增 `#i-win-min / #i-win-max / #i-win-restore / #i-win-close` 与之一字不差，见 `UI_DESIGN.md` §11.1「唯一例外」。
- [ ] **激活页签底色**：原型 `.tab.active{background:canvas}`，实测仍是 surface，只有顶部 2px 主色线；顺带检查页签栏底边框是否被激活页盖住。
- [ ] **抽屉**：`FDrawer` 组件已就绪，未挂到中央区（Activity / Output / Logs 三页签）。
- [ ] **分支条**：原型 `.branch-bar`（32 高）未实现，Workspace 面板缺它。
- [ ] **文件树 / 会话列表**：`FFileTree` / `FListView` 已就绪，未接数据源。
- [ ] **设置页**：Agents / Logging / About 三页 + 编辑弹窗未做（`FSidePanel` 换内容可承载）。
- [~] **会话正文**：`ConversationView` 已落地（消息 / 系统提示 / 错误块三类可渲染，限宽 840 + 滚动 + 空态）；预览入口 `-Dfablecode.preview=standard|long`。**Markdown 已接**：`MarkdownRenderer` 把段落 / 标题 / 列表 / 围栏代码块落到 `FMessageBody` 与 `FCodeBlock`，行内代码用 Label 做浅底胶囊（Text 没有背景）。待补：流式追底与 Jump to latest、审批块与审批结果行、代码块语法高亮（原型有 `.tok-*`，当前单色）。偏差：列表后到下一段的间距当前 6px，原型 `ul margin-bottom:10px` + 段落 `margin-top:12px` 约 22px，视觉验收时再定。
- [ ] **输入器行为**：Enter / Shift+Enter / IME / Send↔Stop / Agent 选择器 / 权限档位均未接（当前只有排版）。
- [ ] **权限审批块**：行内审批视图未做（模型层 `ApprovalRequest` 等已在）。
- [x] **空态原型缺失**：`No folder open` / `No sessions yet` 已补进原型（场景 `#no-project` / `#no-sessions`，`.panel-empty` 版式），Java 侧 `Workbench.panelEmpty(...)` 已按同一版式实现。`Open folder` 动作按钮待打开目录流程接上后再加。

## 当前执行顺序（UI 优先，ADR-013）

> 先完成主要 UI 骨架、状态与交互，再做真实逻辑。M3–M5 分为“UI 完成”和“逻辑完成”两个门槛。
>
> **UI 执行前提**：一律对齐 `design/ui-prototype.html`（视觉基线）；规则见 `docs/UI_DESIGN.md` §16，偏差写 `docs/HANDOFF.md` §7.4 登记表。冲突时权威顺序：UI_DESIGN.md > 原型 > 现有代码。
>
> **原型先行（强制）**：原型里**没有画出来**的界面或状态，先补 `design/ui-prototype.html`（含场景入口，可通过 `#场景名` 直接打开），**经确认后**再写 Java。文档里的文字规范只约束「画成什么样」，不能替代「原型里可见」。

- [x] **M2 UI 重建**（旧代码已删除）：入口 + 工作台骨架、工作区树（模拟）、Agent Session、Git 只读、空会话态、状态栏、conversation 消息流 / 代码块 / 工具活动行 / 输入器行为、**底部抽屉 Activity / Output / Logs** 全部完成；依赖 FableUI 0.1.1。下一步进入 M3 行内审批的 UI 骨架。
- [x] **M3 UI 骨架**：对话流行内权限审批块 ✅（含结果行、Review request 入口、选项语义约束）；活动列表 ✅（抽屉 Activity，按工具 ID 原地更新留逻辑阶段）；错误/通知展示 ✅（`ErrorNoticeBlock` 错误块：摘要 / 影响 / 折叠技术详情可复制 / 安全动作不虚构；`SystemNote` 三档语义；状态栏常驻降级提示）。M3 UI 完成，下一步 M4 UI。
- [x] **M4 UI 骨架**：设置页（Agents / Logging / About + 编辑弹窗）、设置页四种状态（只读 / 未保存 / 校验失败 / 空列表）、设置齿轮入口与聊天↔设置切换；Git 暂存/未暂存/未跟踪分区与只读说明此前已完成。原型补了四个状态场景后再移植。下一步 M5 UI。
- [ ] **M5 UI 骨架**：分支选择浮层、搜索、切换确认框（模拟分支）。
- [ ] **原型一致性**：八个评审场景逐一复现，截图与原型比对并登记偏差。
- [ ] **UI 验收**：100% / 125% / 150% 缩放、长文本、键盘焦点、i18n 静态扫描。
- [ ] **逻辑填充**：UI 评审通过后按 M3 → M4 → M5 接入权限、持久化、Git 与分支逻辑。

## M1 · ACP 原型（已完成，2026-10-26）

- [x] **M1-1** 编写不依赖 GUI 的 Java ACP 命令行原型（`acp/` 层类 + `runtime/FableCodeCli`）：
  - [x] `AcpProcessManager`（启动 CLI 子进程、stdin/stdout、退出码、资源回收）
  - [x] `AcpStderrPump`（stderr 泵，防阻塞）
  - [x] `AcpConnection` / `AcpClient`（JSON-RPC 连接与收发）
  - [x] `protocol/`（`JsonRpcMessage`、`AcpRequest`、`AcpResponse`、`AcpNotification`）
  - [x] `AcpRequestManager`（请求 ID 匹配）
  - [x] `AcpEventDispatcher`（当前由 `AcpConnection` + `AcpClient` 承担，暂不单独建类）
  - [x] `AcpPermissionHandler`（`session/request_permission` 处理、默认拒绝、取消待处理请求）
  - [x] `AcpSessionService`（M1 由 `AcpClient` 承担；独立拆分留待 M2 按需重构）
- [x] **M1-2** 接入文件日志：`app` / `acp` / `agent-stderr` / `process` 通道落盘（异步队列、脱敏、按日/按大小轮转）。
- [x] **M1-3** 接入 i18n 门面（`I18n` / `I18nKeys` / 英文资源 + CLI 提示与错误摘要已接入）。
- [x] **M1-4** 从 `acp/acp.json`（或内置默认）加载 OpenCode 配置，完成一次 ACP 请求往返（用户文件与内置默认均通过，日志记录来源）。
- [x] **M1-5** 验收：初始化、会话创建、消息往返、权限、取消、异常路径、日志落盘、i18n 加载、配置来源、退出清理全部通过；M1 已完成，下一步 M2。

## M2 · 桌面聊天（UI 已删除，待按原型重建）

> 2026-10-27：`App` + `ui` 包 + UI 测试 + 权限预览脚本已整体删除。下方 `[x]` 是已删除实现的历史记录，仅作追溯；重建完成前 M2 记为未完成。

历史（代码已删除）：

- [x] ~~FableUI 主窗口布局（`FContainer` / `FHeader` / `FMain` / `FFooter` / `FSplitter`）~~
- [x] ~~消息显示 / 发送 / 停止（流式追加、Enter / Ctrl+Enter、Shift+Enter）~~
- [x] ~~日志查看器（内存环形缓冲，底部活动/日志标签页）~~
- [x] ~~工作区树与目录切换（`FTree` + 惰性加载）~~
- [x] ~~工作台壳层：左右活动栏、Workspace / Agent Session、右侧 Git、分支条、面板收起展开~~
- [x] ~~关闭窗口彻底退出~~
- [x] ~~i18n 门面 + 英文资源；`check-i18n.ps1` 通过~~
- [x] ~~聊天消息视觉层级、代码块、空态/错误态复核~~

重建（按 `design/ui-prototype.html`）：

- [x] 入口 `com.fablecode.App` 重建（日志 → 主题 → 主窗口），`run-ui.ps1` 恢复可用
- [x] workbench 骨架：标题栏 / 双活动栏 / 左右面板 / 中央持久区 / 状态栏；默认左开右收抽屉收
- [x] workspace 树 + Agent Session 列表 + 分支条（模拟数据，见 `ui/fixture`）
- [x] conversation 显示模型与 Markdown 子集解析（`ui/conversation/markdown`：段落 / 标题 / 列表 / 围栏代码，行内代码与加粗，流式容忍）
- [x] 消息流：`ConversationView`（跟底、上滚暂停、空态切换）、`MessageBlock`、`RichTextView`（自绘富文本 + 流式光标）、`SystemNoteRow`
- [x] 代码块：`CodeBlock`（文件名 + 语言 + Copy 反馈、长行横向滚动、超 18 行内部滚动）
- [x] 工具活动行：`ToolActivityRow`（单行摘要 + 可展开详情，状态色 + 文案，与 Activity 抽屉共用模型）
- [x] 输入器：`ComposerPanel`（自动增高 52→200、Enter / Ctrl+Enter 发送、Shift+Enter 换行、IME 组合保护、Send ↔ Stop 稳定宽度、按状态切提示与占位）
- [x] 预览入口：`-Dfablecode.preview=` 与 `scripts/preview-ui.ps1`（standard / long / running / empty）
- [x] 底部抽屉：`DrawerPanel` + `ActivityPane` / `OutputPane` / `LogsPane`（Output 只放脱敏 stderr；Logs 读内存环形缓冲，级别/通道过滤 + Follow + Clear view + Open directory，Export 未实现故禁用）
- [ ] 抽屉行为补齐（逻辑阶段）：活动按工具 ID 原地更新、日志复制选区、诊断导出真实实现
- [ ] 对话推进（Jump to latest、未读计数、流式批量合并）：原型未覆盖，需先补原型
- [~] 八组原型场景可复现：已比对 1440×900 / 960×640 / 125% / 150%，其余场景随 M3–M5 UI 骨架补齐
- [x] i18n 静态扫描复核（`check-i18n.ps1` 通过）

## M3 · 审批与活动（UI 骨架优先）

### UI

- [x] 行内权限审批块：`InlineApprovalBlock` + `ApprovalResultRow`（请求内容、目标与复制、协议选项、Cancel、长文本块内滚动、pending 计数、会话头 Review request）
- [x] 活动列表：`ActivityPane`（工具开始/进行中/完成/失败状态；原地更新待接 ACP 事件）
- [x] 错误/通知展示：`ErrorNoticeBlock`（摘要 + 影响 + 折叠技术详情可复制 + 安全动作 `Open logs` / `Show details` / `Reconnect`，不自动消失、不虚构动作）；`SystemNote` 三档语义（info / warning / error）；状态栏常驻降级提示（日志不可写 → 可点击跳日志页）
- [ ] 关闭与重试的**真实行为**（Dismiss 语义、重试只重放安全动作）：随 M3 逻辑接 ACP 事件后接线；当前按钮只派发动作回调

### 逻辑（UI 评审后）

- [ ] 权限批准/拒绝往返、取消处理
- [ ] 活动记录与权限/取消审计日志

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

- [ ] JDK 25 的 app-image / 运行时
- [ ] 发布说明、诊断导出
- [ ] 干净 Windows 环境验收

## 其他 / 流程

- [x] **TD-001 按钮字号一致性隐患**（已修，2026-10-29 / FableUI 0.1.2 / ADR-017）：`FButtonUI` 布局/基线读 `getFont()`、绘制改为也读 `getFont()`（原先读 `metrics.fontSize()`），首选宽度同口径；`updateMetrics` 只在字号真变时回写字体。应用层不用再配对 `setMetrics`，动字号不会再偏心；回归保护在框架 `FButtonUITest`（2 项逐像素等价用例）。
- [ ] 选定 LICENSE 协议并替换占位文本
- [ ] 同步维护 README / DEVELOPMENT / ROADMAP / HANDOFF / MEMORY
