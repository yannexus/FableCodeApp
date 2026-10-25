# FableCode · 任务清单（TODO.md）

> 与 `docs/ROADMAP.md`（里程碑追踪）配套：ROADMAP 记"阶段进展"，本文记"当前动作级待办"。完成任务后勾选并同步 ROADMAP、HANDOFF、MEMORY、CHANGELOG。

状态图例：`[ ]` 待办 · `[x]` 已完成 · `[~]` 进行中

## 当前焦点：M1 · ACP 原型

- [ ] **M1-1** 编写不依赖 GUI 的 Java ACP 命令行原型（`acp/` 层类）：
  - [ ] `AcpProcessManager`（启动 CLI 子进程、stdin/stdout、退出码、资源回收）
  - [ ] `AcpStderrPump`（stderr 泵，防阻塞）
  - [ ] `AcpConnection` / `AcpClient`（JSON-RPC 连接与收发）
  - [ ] `protocol/`（`JsonRpcMessage`、`AcpRequest`、`AcpResponse`、`AcpNotification`）
  - [ ] `AcpRequestManager`（请求 ID 匹配）
  - [ ] `AcpEventDispatcher`（事件分发）
  - [ ] `AcpPermissionHandler`（权限请求处理）
  - [ ] `AcpSessionService`（初始化、创建会话、发送/取消）
- [ ] **M1-2** 接入文件日志：`app` / `acp` / `agent-stderr` 通道落盘。
- [ ] **M1-3** 接入 i18n 门面（命令行提示走 key）。
- [ ] **M1-4** 从 `acp/acp.json`（或内置默认）加载 OpenCode 配置，完成一次 ACP 请求往返。
- [ ] **M1-5** 验收：初始化、会话创建、消息往返、日志落盘、i18n 加载、退出清理全部通过后，再接入 FableUI。

## M2 · 桌面聊天（后续）

- [ ] FableUI 主窗口布局
- [ ] 消息显示 / 发送 / 停止
- [ ] 日志查看器、异步写入与脱敏
- [ ] i18n 门面 + 英文资源文件；全量文案资源化

## M3 · 审批与活动（后续）

- [ ] 活动列表、权限审批、错误提示
- [ ] 权限与取消审计日志

## M4 · 持久化、Git 面板与 Agent 配置 GUI（后续）

- [ ] 配置 / 最近工作区 / 会话索引 / 日志配置持久化
- [ ] 右侧 Git 状态只读展示
- [ ] 设置页 Agent 配置 GUI（增删改 / 启用禁用 / 设默认 / 外部修改检测 / 只读降级）

## M5 · 分支快捷切换（后续）

- [ ] 左侧分支条、切换流程、安全检查（未提交更改、Agent 运行中阻止）
- [ ] `GIT` 审计日志

## M6 · 便携版（后续）

- [ ] JDK 25 的 app-image / 运行时
- [ ] 发布说明、诊断导出
- [ ] 干净 Windows 环境验收

## 其他 / 流程

- [ ] 选定 LICENSE 协议并替换占位文本
- [ ] 同步维护 README / DEVELOPMENT / ROADMAP / HANDOFF / MEMORY
