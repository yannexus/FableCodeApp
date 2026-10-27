# FableCode 开发者上手指南（DEVELOPMENT.md）

> 本项目**实操入口**：环境要求、常用命令、目录导航、开发流程与代码约定。完整设计方案见 [DESIGN.md](DESIGN.md)，参考资料见 [REFERENCES.md](REFERENCES.md)。
> 打包发布请读 [BUILD.md](BUILD.md)，Agent 协作规则见 [.agents/AGENTS.md](../.agents/AGENTS.md)。

## 1. 环境要求

| 项 | 要求 |
|---|---|
| JDK | **JDK 25（LTS）**；编译、`jpackage`、`jlink` 必须使用同一 JDK 25 安装 |
| Maven | 3.9+；`pom.xml` 使用 `maven.compiler.release=25` |
| git | 系统 `git`（项目通过子进程调用，不引入 JGit） |
| OpenCode CLI | 支持 ACP 的 CLI（`opencode`，用于 M1 验证与运行） |
| 目标平台 | Windows 10/11 x64（开发可在任意平台，打包产物为 Windows 便携目录） |

环境确认命令：

```powershell
java -version          # 期望 openjdk 25
mvn -version           # 期望 Maven 3.9+
git --version
```

> 若构建链仍锁定 JDK 21，必须在 `pom.xml` 统一 `maven.compiler.release` 并在发布说明中注明原因，不得默默降级。

## 2. 常用命令

```powershell
# 编译
mvn -B dependency:resolve   # 拉取依赖（首次）
mvn compile                 # 编译

# 测试
mvn test

# 完整 ACP 提示词实测（需本机安装并配置 opencode）
$env:FABLECODE_LIVE_PROMPT='true'
mvn test -Dtest=OpenCodeAcpLiveTest#promptRoundTrip

# 权限 / 取消 / 端到端实测（按需开启）
$env:FABLECODE_LIVE_PERMISSION='true'
mvn test -Dtest=OpenCodeAcpLiveTest#permissionRoundTrip
$env:FABLECODE_LIVE_CANCEL='true'
mvn test -Dtest=OpenCodeAcpLiveTest#cancelRoundTrip
$env:FABLECODE_LIVE_E2E='true'
mvn test -Dtest=OpenCodeAcpLiveTest#readsProjectFileAndExplains

# 命令行 ACP 原型（M1；日志在 target/cli-home/data/logs）
.\scripts\run-cli.ps1 -Prompt "Reply with exactly the single word PONG. Do not use any tools."

# FableUI 主窗口（M2 开发期；日志在 target/ui-home/data/logs）
.\scripts\run-ui.ps1

# 打包（详见 BUILD.md）
mvn clean package
```

> 构建链路：`mvn compile` / `mvn test` 应随时可跑；若失败，检查 Maven `settings.xml` 的 `localRepository` 是否指向本机仓库，避免 `%USERPROFILE%\.m2` 权限问题。
> `OpenCodeAcpLiveTest` 在未安装 `opencode` 时自动跳过；默认只跑握手与建会话，完整提示词、权限、取消与端到端用例需显式设置对应 `FABLECODE_LIVE_*` 环境变量。
> JDK 25 对 JNA 的受限原生访问默认会打印警告；`scripts/run-ui.ps1` / `scripts/run-cli.ps1` 已带 `--enable-native-access=ALL-UNNAMED`。在 IDEA 中必须把它放在 **VM options**，不能放在 Program arguments（放到 Program arguments 会出现在主类之后，JVM 不会把它当作启动参数）。仓库提供共享运行配置 `.run/FableCode.run.xml`，可直接使用。

## 3. 目录导航

```text
FableCode/
├── pom.xml                        # Maven 配置，依赖 fableui:0.0.4
├── README.md                      # 项目门面（本文的上一级入口）
├── LICENSE                        # 许可证（待定）
├── docs/                          # 全部文档
│   ├── DEVELOPMENT.md             # ← 本文件（实操上手指南）
│   ├── DESIGN.md                  # 设计与规范（完整方案）
│   ├── CHANGELOG.md               # 版本变更记录
│   ├── HANDOFF.md                 # 交接文档
│   ├── ROADMAP.md  USAGE.md  TECH_DECISIONS.md  TESTING.md  BUILD.md
├── src/main/java/com/fablecode/
│   ├── ui/                        # 主窗口、工作区、分支条、Git/日志/设置面板、审批
│   ├── acp/                       # ACP 客户端：连接、请求管理、事件分发、权限
│   │   └── protocol/              #   JSON-RPC 消息 / 请求 / 响应 / 通知
│   ├── agent/                     # Agent 配置模型、仓库、校验、原子存储
│   ├── workspace/                 # 工作区服务
│   ├── git/                       # Git 探测与分支（只读 + 受控切换）
│   ├── i18n/                      # 文案门面、key 常量、locale 解析、格式化
│   ├── persistence/               # 设置 / 最近工作区持久化
│   ├── logging/                   # 结构化日志：异步写入、轮转、脱敏、诊断导出
│   └── runtime/                   # 路径定位、平台命令解析、FableCodeCli
├── src/main/resources/
│   ├── icons/
│   ├── i18n/                      # messages.properties / messages_en.properties
│   └── acp.default.json           # 内置 Agent 默认模板
├── scripts/                       # 开发脚本（run-cli.ps1 / run-ui.ps1）
├── docs/                          # 方案、路线图、使用、ADR、测试、构建
├── .agents/                       # RULES.md + AGENTS.md + TODO.md
└── .mem/                          # MEMORY.md + 每日进度
```

> 类名与分层以开发方案第 5 章为准。UI 层不解析 JSON-RPC、不直接执行 git、不直接读写 `acp/acp.json`、不硬编码用户可见字符串。

## 4. 开发流程

整体遵循「探查 → 约束 → 证据 → 执行 → 验证 → 交付」：

1. **动手前**：阅读 `.mem/MEMORY.md`、`.agents/TODO.md`、`docs/HANDOFF.md`，确认当前里程碑与既有决策。
2. **选型约束**：遵守 `.agents/RULES.md` 与 [docs/TECH_DECISIONS.md](docs/TECH_DECISIONS.md) 中的既有决策；新决策必须追加 ADR，不得静默推翻。
3. **代码约定**：见下节；所有用户可见文案走 i18n key，不硬编码英文。
4. **验证**：按 [docs/TESTING.md](docs/TESTING.md) 的清单执行；测试通过才标记任务完成。
5. **交接**：完成一个里程碑后，更新 `docs/HANDOFF.md`、`.mem/` 每日文件与 `.agents/TODO.md`。

## 5. 代码约定（摘要，细则见 .agents/RULES.md）

- 用户可见文案必须来自 `messages_en.properties`（通过 `I18n` 门面），**禁止硬编码英文字面量**。
- 所有文件 UTF-8；`.properties` 用 `ResourceBundle`（Java 9+ 默认 UTF-8），**禁止** `Properties.load(InputStream)` 的 ISO-8859-1 老路径。
- 不使用模板/工具生成不确定代码前，先核对 FableUI 目标分支真实存在的 API（见开发方案第 4、15 章）。
- 日志中不得出现密钥、Bearer 头、`env` 值；默认不记录用户消息内容。
- 敏感信息（API Key 等）不得写入 `acp.json`、`settings.json` 或普通日志，由 CLI 自行管理。
- 分支切换、取消、错误提示等系统提示均走 i18n key + 参数，日志只记录 key 与参数。

## 6. 常用 Agent 开发建议

- 先实现不依赖 GUI 的 Java ACP 原型（命令行），接入文件日志与 i18n 门面；通过后再接入 FableUI。
- Git 服务层、Agent 配置服务层可独立于 UI 先行验证，避免把 Git / 配置 / 界面问题混在一起定位。
- 遵循 [DESIGN.md](DESIGN.md) 第 15 章的「开发前需要确认的事项」清单，尤其 FableUI 分支的 Java 版本与 API。
- **动 UI 前先看基线**：打开 [design/ui-prototype.html](../design/ui-prototype.html) 对应场景，按 [UI_DESIGN.md](UI_DESIGN.md) §16 对齐；权威顺序为 UI_DESIGN.md > 原型 > 现有代码，冲突先改文档再改代码。

## 7. 相关文档导航

| 文档 | 定位 |
|---|---|
| [README.md](../README.md) | 项目门面、特性、快速开始 |
| **本文件（DEVELOPMENT.md）** | **实操上手指南**：环境 / 命令 / 目录 / 流程 / 约定 |
| [DESIGN.md](DESIGN.md) | 设计与规范（架构 / ACP / i18n / 日志 / 里程碑）；UI 部分指向 UI_DESIGN.md |
| [UI_DESIGN.md](UI_DESIGN.md) | **界面规范唯一来源**；写 UI 代码前必读 §15（FableUI 能力）与 §16（原型一致性） |
| [design/ui-prototype.html](../design/ui-prototype.html) | **实现视觉基线**，浏览器直接打开；改界面前先对照对应场景 |
| [REFERENCES.md](REFERENCES.md) | 参考资料 |
| [CHANGELOG.md](CHANGELOG.md) | 版本变更记录 |
| [LICENSE](../LICENSE) | 许可证（待定） |
| [.agents/AGENTS.md](../.agents/AGENTS.md) | Agent 协作工作规则总入口 |
| [.agents/RULES.md](../.agents/RULES.md) | 编码规范（9 条） |
| [.agents/TODO.md](../.agents/TODO.md) | 当前任务清单 |
| [.mem/MEMORY.md](../.mem/MEMORY.md) | 项目长期记忆 |
| [ROADMAP.md](ROADMAP.md) | 里程碑 M0–M6 追踪 |
| [USAGE.md](USAGE.md) | 用户使用手册 |
| [TECH_DECISIONS.md](TECH_DECISIONS.md) | 架构决策记录（ADR） |
| [TESTING.md](TESTING.md) | 测试清单 |
| [BUILD.md](BUILD.md) | 构建与便携发布 |
