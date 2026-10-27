# FableCode · 任务清单（TODO.md）

> 与 `docs/ROADMAP.md`（里程碑追踪）配套：ROADMAP 记"阶段进展"，本文记"当前动作级待办"。完成任务后勾选并同步 ROADMAP、HANDOFF、MEMORY、CHANGELOG。

状态图例：`[ ]` 待办 · `[x]` 已完成 · `[~]` 进行中

## 当前执行顺序（UI 优先，ADR-013）

> 先完成主要 UI 骨架、状态与交互，再做真实逻辑。M3–M5 分为“UI 完成”和“逻辑完成”两个门槛。
>
> **UI 执行前提**：一律对齐 `design/ui-prototype.html`（视觉基线）；规则见 `docs/UI_DESIGN.md` §16，偏差写 `docs/HANDOFF.md` §7.4 登记表。冲突时权威顺序：UI_DESIGN.md > 原型 > 现有代码。

- [~] **M2 UI 重建**（旧代码已删除）：入口 + 工作台骨架、工作区树（模拟）、Agent Session、Git 只读、空会话态、输入器外壳、状态栏已完成；**已迁移到 FableUI 0.1.0（按钮/图标/分割器/限宽列/空态）**；聊天流与抽屉待做。
- [ ] **M3 UI 骨架**：对话流行内权限审批块、活动列表、错误/通知展示（模拟数据）。
- [ ] **M4 UI 骨架**：Agent 配置页面、Git 暂存/未暂存分区、设置页入口（只读/模拟数据）。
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
- [ ] conversation：消息流、工具活动行、代码块、输入器（自动增高、Enter/Shift、IME）
- [ ] 底部抽屉：Activity / Output / Logs（Output 只放脱敏 stderr）
- [ ] 八组原型场景可复现；100% / 125% / 150% 截图比对并登记偏差
- [ ] 键盘焦点、可访问名称、i18n 静态扫描复核

## M3 · 审批与活动（UI 骨架优先）

### UI

- [ ] 行内权限审批块：请求内容、目标资源、允许/拒绝/取消、长文本滚动、待处理计数
- [ ] 活动列表：工具开始/进行中/完成/失败状态与空态
- [ ] 错误/通知展示：可恢复错误、详细技术信息入口、关闭与重试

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

- [ ] 选定 LICENSE 协议并替换占位文本
- [ ] 同步维护 README / DEVELOPMENT / ROADMAP / HANDOFF / MEMORY
