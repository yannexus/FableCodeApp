# Changelog

本项目遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/) 的格式约定，版本号遵循 [Semantic Versioning](https://semver.org/lang/zh-CN/)。

## [Unreleased]

### 新增
- **版本控制**：主分支由 `master` 切换为 `v0.1.0`；本地与远端 `master` 均已删除，Gitee 默认分支为 `v0.1.0`，`origin/HEAD` 指向 `v0.1.0`。
- **M0 工程基线收尾**：
  - `pom.xml` 改为 `maven.compiler.release=25`，固定 compiler / resources / surefire 插件版本，资源按 UTF-8 打包。
  - 接入 Jackson（`jackson-databind`）与 JUnit 5（test）。
  - 建立 `com.fablecode` 包骨架：`ui` / `acp` / `acp/protocol` / `agent` / `workspace` / `git` / `i18n` / `persistence` / `logging` / `runtime`。
  - 新增资源：`acp.default.json`（OpenCode 模板）、`i18n/messages.properties` + `messages_en.properties`、`icons/` 占位。
- **M1 ACP 原型（完成）**：
  - `acp/protocol`：JSON-RPC 2.0 请求 / 响应 / 通知 / 错误模型。
  - `AcpProcessManager` + `AcpStderrPump`：子进程启动、stderr 异步泵、退出与强制回收。
  - `AcpConnection` + `AcpRequestManager`：按行收发、请求 ID 匹配、超时、请求与通知分发、无效 JSON 容错。
  - `AcpClient`：`initialize`、`session/new`、`session/prompt`、`session/cancel` 与关闭。
  - 权限：`session/request_permission` 解析、异步审批回调、默认拒绝、取消时统一回复 `cancelled`；真实 OpenCode 权限往返已通过。
  - 配置：`AcpConfigRepository.loadFromAppRoot()` 读取 `<appRoot>/acp/acp.json`，缺失/非法回退内置模板；日志记录 `source=user` / `source=builtin`。
  - `PlatformCommandResolver` + `AppPaths`：Windows `.exe` / `.cmd` / `.bat` 解析；应用根目录由 `-Dfablecode.home` 覆盖，开发环境回退工作目录。
  - `FableCodeCli` + `scripts/run-cli.ps1`：不依赖 GUI 的命令行原型，支持 `--cwd` / `--agent` / `--prompt`、流式输出与权限编号选择。
  - `I18n` + `I18nKeys` + 英文资源：缺失 key 回退显示 key 并记录 WARN；CLI 提示与错误摘要已资源化。
  - **日志子系统**：`AppLog` / `LogChannel` / `LogLevel` / `LogEvent` / `LogConfig` / `LogFormatter` / `LogRedactor` / `LogRingBuffer` / `AsyncLogWriter` / `ChannelFileWriter` / `LogStorageCleaner` / `LogSystem`；异步有界队列、单 writer 线程、按通道落盘、按日与按大小轮转、保留期/总量清理、写入前脱敏、WARN 及以上汇总到 `error.log`。
- **测试**：
  - `AcpConnectionTest`：请求匹配、错误响应、无效 JSON 恢复、stdout EOF、超时、未知方法。
  - `AcpEarlyExitTest`：Agent 未握手即退出时请求失败。
  - `AcpPermissionFlowTest`：权限批准/拒绝、取消待处理权限、未知方法与非法参数。
  - `AcpConfigRepositoryTest`：内置模板、用户配置、缺失/非法配置回退。
  - `AppPathsTest`：应用根目录覆盖与回退。
  - `FableCodeCliTest`：帮助、未知选项、缺失参数、Agent 不存在。
  - `I18nTest`：文案加载、占位符格式化与缺失 key 回退。
  - `PlatformCommandResolverTest`：Windows 批处理入口包装与参数不拆分。
  - `LogRedactorTest` / `LogFormatterTest` / `LogSystemTest` / `ChannelFileWriterTest`：脱敏、格式、通道落盘、ERROR 汇总与轮转。
  - `OpenCodeAcpLiveTest`：握手 + 建会话默认执行；提示词、权限、取消、端到端读文件用例按 `FABLECODE_LIVE_*` 环境变量开启。
  - `ChatPanelTest`：跨增量代码围栏隐藏、等宽代码样式、行内反引号保持正文。
  - `I18nTest`：除文案加载与回退外，静态校验 `I18nKeys` 所有常量均存在于基础与 en-US bundle。
- **M2 桌面聊天（进行中，工作台壳层已对齐）**：
  - `App`：日志初始化 → FableUI LAF → 主窗口。
  - `FableCodeFrame`：`FContainer` / `FHeader` / `FMain` / `FFooter` + `FSplitter`；左右活动栏、Workspace / Agent Session 切换、右侧 Git 面板、左侧分支条、左右面板收起/展开、底部日志折叠。
  - `WorkspaceTree`：惰性加载文件树，深层目录首次展开时才读取。
  - `ChatPanel`：富文本消息视图、流式 Agent 文本、工具状态、可见输入框与占位文案、Enter / Ctrl+Enter 发送、Shift+Enter 换行、发送/停止按钮。
  - 对话视觉层级：You / Agent 角色标签、消息间距、代码围栏跨增量识别、等宽代码块、空对话居中提示、错误提示危险色；行内反引号保持正文样式。
  - 活动栏按钮恢复键盘焦点与可访问名称；输入框不再弹出重复占位 tooltip。
  - 打开工作区不再向对话区插入提示，工作区信息保留在状态栏，空对话状态可正常显示。
  - `scripts/check-i18n.ps1`：静态扫描 Swing/FableUI 文本入口，阻止新增硬编码用户可见文案。
  - `AcpChatController`：后台启动 Agent、建立会话、串行发送、取消、默认拒绝权限，ACP 回调切回 EDT。
  - `GitService` / `GitPanel` / `GitStatus`：只读 `git status --porcelain=v1 --branch`，左侧分支条与右侧面板共享快照；分支切换仍属 M5。
  - `BottomPanel`：活动/日志标签页、空状态，日志来自内存环形缓冲。
  - 关闭：`windowClosed` 统一停止定时器 / Git 执行器、关闭 ACP 并 `System.exit(0)`。
  - ADR-012：所有布局使用 `com.fable.layout`，禁用 Swing 原生布局管理器。
  - 活动栏使用 Feather 官方 SVG 几何；来源与 MIT 许可证登记在 `src/main/resources/icons/THIRD_PARTY.md`。
  - `scripts/run-ui.ps1`：开发期一键启动主窗口。

### 变更
- **开发计划调整为 UI 优先（ADR-013）**：先完成 M2 工作台 UI 收尾与 M3–M5 主要界面骨架，再按 M3→M4→M5 填充权限、持久化、Git/分支逻辑，最后进入 M6 打包。里程碑编号仍表示功能域，M3–M5 区分“UI 完成”与“逻辑完成”。

### 修复
- JDK 25 下 FableUI/JNA 启动时的 restricted method 警告：开发脚本、文档中的 IDE 配置说明与 `jpackage` 启动器统一加入 `--enable-native-access=ALL-UNNAMED`；新增 `.run/FableCode.run.xml`，IDEA 中该参数必须放在 **VM options**，不能放在 Program arguments。

### 验证
- `mvn -B test` → **44 个用例**，40 通过、4 个实时用例按环境变量跳过（未安装 `opencode` 时握手用例也会跳过）。
- `scripts/check-i18n.ps1` → `i18n static scan passed.`
- 对话视觉检查：100% / 150% 缩放下角色标签、代码块、空态与输入区无裁切；500 个流式增量渲染约 51 ms。
- `FABLECODE_LIVE_PROMPT=true ... OpenCodeAcpLiveTest#promptRoundTrip` → 通过。
- `FABLECODE_LIVE_PERMISSION=true ... OpenCodeAcpLiveTest#permissionRoundTrip` → 通过（临时 `opencode.json` 强制 bash 审批）。
- `FABLECODE_LIVE_CANCEL=true ... OpenCodeAcpLiveTest#cancelRoundTrip` → 通过（`stopReason=cancelled`）。
- `FABLECODE_LIVE_E2E=true ... OpenCodeAcpLiveTest#readsProjectFileAndExplains` → 通过（用户配置 `source=user`，日志可定位完整往返）。
- `.\scripts\run-cli.ps1 -Prompt "Reply with exactly the single word PONG..."` → 输出 `PONG`，日志落到 `target/cli-home/data/logs/`。
- `.\scripts\run-ui.ps1` → 主窗口启动，后台 `initialize` / `session/new` 成功，日志落到 `target/ui-home/data/logs/`。
- GUI 实测：发送 “Reply with exactly: PONG” 返回 `PONG`；深层目录展开、左右面板切换/收起、运行中关闭窗口均通过。
- `mvn -B package -DskipTests` → BUILD SUCCESS。
- `javap -v` 确认 class 主版本 **69**（Java 25）。

### 说明
- 第 1 版仅提供英文（en-US）UI 文案。
- 模型密钥由 CLI 自行管理，FableCode 不接触密钥。
- 许可证尚未确定，见 `LICENSE`。

## [0.1.0] - 2026-10-25

### 新增
- 项目初始化：Maven 工程骨架，`pom.xml`（`io.github.yannexus:fablecode:0.1.0`），依赖 `fableui:0.0.4`。
- 文档体系：
  - 根目录：`README.md`、`LICENSE`（占位）；`docs/`：`DEVELOPMENT.md`（实操）、`DESIGN.md`（设计）、`REFERENCES.md`（参考）、`CHANGELOG.md`（本文件）等。
  - `.agents/`：`AGENTS.md`（Agent 协作规则）、`TODO.md`（任务清单），与既有 `RULES.md` 配套。
  - `docs/`：`ROADMAP.md`（里程碑追踪）、`USAGE.md`（使用手册）、`TECH_DECISIONS.md`（ADR）、`TESTING.md`（测试清单）、`BUILD.md`（构建发布）。
- Git 仓库初始化并推送 Gitee 私有仓库（`master`）。

### 未发布
- M2–M6 里程碑（桌面聊天、审批与活动、持久化与 Git 面板、分支切换、便携版）尚未完成，见 `docs/ROADMAP.md` 与 `.agents/TODO.md`。
