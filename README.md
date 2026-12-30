# FableCode

> 基于 JavaFX 27 的 Windows 桌面编程 Agent 工作台

FableCode 是一个 Windows 桌面应用，通过 [Agent Client Protocol（ACP v1）](https://agentclientprotocol.com) 代理本机已安装、且支持 ACP 的 CLI Agent。首期内置对 [OpenCode](https://opencode.ai) ACP 的支持。

> 当前状态：**阶段 A（界面全量落地）已完成**——工作台壳层、会话流（消息 / 代码块 / 工具组 / 输入器 / 行内权限审批与结果行）、底部抽屉（Output / Logs）、多页签、文件树 / 会话列表 / 分支条、设置页（Agents / Logging / Git / About）、Git 面板与状态栏都已按 `design/ui-prototype.html` 落地；除 `small` / `project` 外，全部原型场景均可离屏复现。真实 OpenCode ACP 往返、权限、取消、异常路径与文件日志已通过 M1 验证。**阶段 B 已基本落地**：会话服务、权限往返、真实数据源（Agent 配置 / 工作区 / Git / 文件 / 日志）、设置页读写持久化、会话索引与历史恢复、流式跟底 / Jump to latest、Git 自动刷新与分支切换均已接通。**P1 Maven 多模块拆分已完成（2026-11-18）**：`fableui`（可复用 UI 框架 + 主题资源，包名 `com.fableui.ui.*`）/ `app`（应用层，包名 `com.fablecode.*`），应用专用组件与图标资源已下沉 `app`。剩余项（浅色主题校准、真实高 DPI 与人工交互走查、诊断包导出、命令面板）见 [docs/HANDOFF.md](docs/HANDOFF.md) 与 [.agents/TODO.md](.agents/TODO.md)。

## 界面预览

![FableCode 界面预览](preview/app.jpg)

## 模块结构

| 模块 | 内容 | 依赖 |
|---|---|---|
| `fableui` | 可复用 JavaFX 框架（`com.fableui.ui.*`）：`FxWindow` + `core` / `components`（37 个通用件）/ `theme` / `layout`（`FFlex` / `FWrapRow` / `FGrid` + `FSplitter`）/ `dialog` / `titlebar`，自带主题 CSS 与图标着色默认层 | JavaFX |
| `app` | 应用层（`com.fablecode.*`）：入口、ACP / Git / 会话 / 设置 / 日志 / 工作区、`ui.shell` / `ui.conversation`、应用专用组件（消息 / 代码块 / 文件树 / 抽屉 / 图标）、页面样式与 i18n 资源 | `fableui`、Jackson |

依赖方向固定为 `app` → `fableui`；框架源码不得出现任何 `com.fablecode` 引用（Maven 依赖方向 + `UiFrameworkBoundaryTest` 双重守卫）。构建在仓库根执行 `mvn -o package` 即可（聚合构建，产物为 `app/target/fablecode-0.1.0.jar`）。需要单文件可运行的 fat 包时用 `mvn -Pfat-jar -Djavafx.platform=<平台> package`（平台为 `win` / `mac-aarch64` / `mac` / `linux`，见 `app/pom.xml` 的 `fat-jar` profile；macOS 版还需目标机安装 JDK 25）。

## 特性

- 选择本地项目工作目录
- 通过 ACP 连接本机 CLI Agent，创建会话、实时收发消息
- 设置页 **GUI 管理 Agent**（添加 / 编辑 / 删除 / 启用 / 禁用 / 设为默认）
- 对话流内的行内权限审批
- 会话内代码块语法着色（注释 / 字符串 / 关键字 / 数字，按围栏语言切换）
- 客户端按 ACP 代读文件（`fs/read_text_file`，只读、限会话工作目录、限 4 MB）
- 会话列表整理：重命名 / 归档 / 删除（删除只清本地快照与索引，不动 Agent 侧会话）
- 左侧分支条 + 右侧 Git 状态面板
- 统一页签栏（会话 / 文件 / 设置）与无页签空态
- 结构化、可脱敏、可诊断导出的日志系统
- 国际化基础设施（第 1 版仅英文 en-US）
- 通用布局原语 `FFlex` / `FWrapRow` / `FGrid`（一维弹性、换行、权重网格）
- Windows 10/11 x64 **免安装便携目录**发布（jlink 裁剪运行时 + jpackage app-image）；JDK 25 AOT 缓存（Project Leyden）的打包段已整段注释、暂不启用（需要时恢复脚本中的块注释即可）

## 快速开始

FableCode 通过子进程与 CLI Agent 通信，因此使用前需先安装一个支持 ACP 的 CLI（首期为 OpenCode），并配置好其模型密钥（模型配置由 CLI 自行管理，FableCode 不接触密钥）。

1. 安装并配置 OpenCode（`opencode` 需在 `PATH` 中）。
2. 启动 FableCode，在项目树选择本地项目工作目录。
3. 在设置页手动添加 Agent 配置（程序不再内置任何 Agent，首次运行列表为空）。
4. 新建会话，发送消息；必要时在对话流内处理权限审批。

> **数据与配置位置**：默认根目录为 `~/.fablecode`（`user.home` + `.fablecode`），开发运行、CLI 与 jpackage 产出的 exe 都使用该目录；`acp/acp.json`、`data/settings.json`、`data/sessions.json`、`data/logs/` 都在其中。`-Dfablecode.home` 可显式覆盖（优先级最高，脚本隔离与显式便携数据依赖）。程序不再内置任何 Agent 配置：`acp.json` 缺失或非法时 Agent 列表为空、只记一条 WARN 日志，不报错、不写盘；首次运行只创建 `~/.fablecode/{acp,data,data/logs}` 空目录，Agent 由用户在设置页手动添加。仓库内的 `acp/`、`data/` 仅为迁移来源备份（gitignored），程序不再读取。
>
> 环境与运行命令见下方「开发期运行」；构建用 `mvn -o package`。

### 开发期运行

JavaFX 主窗口可直接运行：

```powershell
.\scripts\run-ui.ps1
```

窗口会打开当前目录作为工作区；脚本通过 `-Dfablecode.home=target\ui-home` 覆盖默认根目录，配置与日志写入 `target/ui-home/`（`acp/`、`data/`、`data/logs/`），不污染源码目录。不带该参数时默认根目录为 `~/.fablecode`。

要看界面评审场景（模拟数据，仅开发期；生产启动不传该参数即为真实空会话）：

```powershell
.\scripts\preview-ui.ps1 -Scenario standard   # 场景名见 design/prototype/js/design-00-core.js
```

场景名与原型一致（`standard` / `long` / `running` / `permission*` / `failed` / `git*` / `tabs` /
`settings*` / `empty` / `no-project` / `no-sessions`），另有 `drawer`。离屏出图（脚本会建目录并走 `-Dfablecode.shot`）：

```powershell
.\scripts\preview-ui.ps1 -Scenario standard -Shot target\smoke\ui-standard.png -Size 1280x820
```

脚本内部按多模块拼 classpath：`app\target\classes` + `app\target\ui-classpath.txt`（同级模块由 reactor 解析到各自 `target\classes`）。

离屏出图默认读取 `~/.fablecode`；需要隔离时可加 `-Dfablecode.home=<dir>` 覆盖（优先级最高，`preview-ui.ps1` 即用 `target\ui-home` 隔离）。

M1 的 ACP 命令行原型仍保留：

```powershell
.\scripts\run-cli.ps1 -Prompt "Reply with exactly the single word PONG. Do not use any tools."
```

脚本会编译项目、生成依赖 classpath，并通过 `-Dfablecode.home=target\cli-home` 覆盖默认根目录，在 `target/cli-home/` 下初始化 `acp/`、`data/`、`data/logs/`；不带该参数时默认根目录为 `~/.fablecode`。Agent 权限请求默认拒绝，需在控制台按编号明确选择。

## 文档导航

| 文档 | 定位 |
|---|---|
| [docs/README.md](docs/README.md) | **文档地图**（权威文档、协作入口、归档与维护规则） |
| [docs/DESIGN.md](docs/DESIGN.md) | 设计与规范（架构 / ACP / i18n / 日志 / 里程碑） |
| [docs/UI_DESIGN.md](docs/UI_DESIGN.md) | **界面规范唯一来源**（信息架构 / 几何 / token / 状态 / 交互 / UI 验收 / 原型一致性） |
| [docs/HANDOFF.md](docs/HANDOFF.md) | **当前**交接状态（基线、最近完成、未验证项、下一步） |
| [docs/HARD-BUGS.md](docs/HARD-BUGS.md) | **疑难问题排查记录**（类型 / 现象 / 排查过程 / 根因 / 解法 / 验证） |
| [docs/REFERENCES.md](docs/REFERENCES.md) | 参考资料 |
| [docs/archive/README.md](docs/archive/README.md) | 历史审计 / 发布说明 / 旧交接（只作追溯） |
| [design/ui-prototype.html](design/ui-prototype.html) | **实现视觉基线**（24 个评审场景的 HTML+CSS 原型，浏览器直接打开） |
| [.agents/AGENTS.md](.agents/AGENTS.md) | Agent 协作工作规则总入口 |
| [.agents/RULES.md](.agents/RULES.md) | 编码与注释规范 |
| [.agents/TODO.md](.agents/TODO.md) | **当前**任务清单；历史在 `.agents/archive/` |
| [.mem/MEMORY.md](.mem/MEMORY.md) | 项目长期记忆 |
| [.mem/DOC-REVISIONS.md](.mem/DOC-REVISIONS.md) | 设计决策记录（2026-12 起；2026-11 已归档） |

## 技术栈

Java 25（LTS）、JavaFX 27.0.1（controls / graphics / base）、Maven、ACP v1 / JSON-RPC 2.0、Jackson、`jpackage`/`jlink`。

## License

项目当前为私有仓库，许可证待定，详见 [LICENSE](LICENSE)。
