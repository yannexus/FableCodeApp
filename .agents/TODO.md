# FableCode · 任务清单（TODO.md）

> 与 `docs/ROADMAP.md`（里程碑追踪）配套：ROADMAP 记"阶段进展"，本文记"当前动作级待办"。完成任务后勾选并同步 ROADMAP、HANDOFF、MEMORY、CHANGELOG。

状态图例：`[ ]` 待办 · `[x]` 已完成 · `[~]` 进行中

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

## M2 · 桌面聊天（进行中）

- [x] **开始前确认**：沿用 FableUI「禁用 Swing 原生布局管理器」约定（见 ADR-012）
- [x] FableUI 主窗口布局（`FContainer` / `FHeader` / `FMain` / `FFooter` / `FSplitter`）
- [x] 消息显示 / 发送 / 停止（流式追加、Enter / Ctrl+Enter 发送、Shift+Enter 换行、停止按钮）
- [x] 日志查看器（内存环形缓冲，底部活动/日志标签页）
- [x] 工作区树与目录切换（`FTree` + 惰性加载 + 目录选择）
- [x] DESIGN §8.1 工作台壳层：左右活动栏、Workspace / Agent Session、右侧 Git、分支条、左右/底部面板收起展开
- [x] 关闭窗口彻底退出（空闲与运行中任务均验证）
- [~] i18n 门面 + 英文资源文件；全量文案资源化（新增文案已接入，待静态扫描复核）
- [ ] GUI 长文本 / 快速事件人工验收与 100% / 125% / 150% 缩放检查

## M3 · 审批与活动（后续）

- [ ] 活动列表、权限审批、错误提示
- [ ] 权限与取消审计日志

## M4 · 持久化、Git 面板与 Agent 配置 GUI（后续）

- [ ] 配置 / 最近工作区 / 会话索引 / 日志配置持久化
- [ ] 右侧 Git 状态只读展示（M2 已提前接入分支与变更预览；M4 补暂存/未暂存分组、刷新与共享状态）
- [ ] 设置页 Agent 配置 GUI（增删改 / 启用禁用 / 设默认 / 外部修改检测 / 只读降级）

## M5 · 分支快捷切换（后续）

- [~] 左侧分支条、切换流程、安全检查（M2 已完成显示当前分支/脏标记/非 Git 隐藏；切换与确认流程待做）
- [ ] `GIT` 审计日志

## M6 · 便携版（后续）

- [ ] JDK 25 的 app-image / 运行时
- [ ] 发布说明、诊断导出
- [ ] 干净 Windows 环境验收

## 其他 / 流程

- [ ] 选定 LICENSE 协议并替换占位文本
- [ ] 同步维护 README / DEVELOPMENT / ROADMAP / HANDOFF / MEMORY
