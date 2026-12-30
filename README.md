# FableCode

> 基于 JavaFX 27 的 Windows 桌面编程 Agent 工作台

FableCode 是一个 Windows 桌面应用，通过 [Agent Client Protocol（ACP v1）](https://agentclientprotocol.com) 代理本机已安装、且支持 ACP 的 CLI Agent。支持接入 **OpenCode CLI**、**CodeBuddy CLI**、**Doubao CLI**、**Codex CLI**、**Qoder CLI** 等多种 ACP CLI Agent。

> 当前状态：**阶段 A（界面全量落地）已完成**——工作台壳层、会话流（消息 / 代码块 / 工具组 / 输入器 / 行内权限审批与结果行）、底部抽屉（Output / Logs）、多页签、文件树 / 会话列表 / 分支条、设置页（Agents / Logging / Git / About）、Git 面板与状态栏均已落地；除 `small` / `project` 外，全部审阅场景均可离屏复现。已接通 OpenCode CLI、CodeBuddy CLI、Doubao CLI、Codex CLI、Qoder CLI 等 ACP CLI Agent 的真实往返、权限审批、取消与异常路径。**阶段 B 已基本落地**：会话服务、权限往返、真实数据源（Agent 配置 / 工作区 / Git / 文件 / 日志）、设置页读写持久化、会话索引与历史恢复、流式跟底 / Jump to latest、Git 自动刷新与分支切换均已接通。**P1 Maven 多模块拆分已完成（2026-11-18）**：`fableui`（可复用 UI 框架 + 主题资源，包名 `com.fableui.ui.*`）/ `app`（应用层，包名 `com.fablecode.*`），应用专用组件与图标资源已下沉 `app`。剩余项（浅色主题校准、真实高 DPI 与人工交互走查、诊断包导出、命令面板）在项目内部交接与任务文档中跟踪（未随仓库发布）。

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
- 通过 ACP 连接本机 CLI Agent：支持 **OpenCode CLI**、**CodeBuddy CLI**、**Doubao CLI**、**Codex CLI**、**Qoder CLI** 等，可创建会话、实时收发消息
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

FableCode 通过子进程与 CLI Agent 通信，因此使用前需先安装并配置一个支持 ACP 的 CLI（支持 **OpenCode CLI**、**CodeBuddy CLI**、**Doubao CLI**、**Codex CLI**、**Qoder CLI**，模型密钥由各 CLI 自行管理，FableCode 不接触密钥）。

### 配置第一个 Agent

首次启动时 FableCode 不内置任何 Agent，需要手动添加一个 ACP CLI 配置（只做一次，之后可随时在设置页增删或切换）。

1. 安装并登录任一支持的 CLI：OpenCode（`opencode`）、CodeBuddy CLI（`codebuddy`）、Doubao CLI（`doubao`）、Codex CLI（`codex`）或 Qoder CLI（`qoder`），确保对应命令在 `PATH` 中（或在下一步填写可执行文件的绝对路径）。
2. 启动 FableCode，在左侧项目树选择本地项目工作目录。
3. 点击左下角 **Settings** 齿轮图标，在设置页左侧选择 **Agents**。
4. 点击 **Add**，在弹出的 **Add agent** 对话框中填写：
   - **ID**：稳定标识，仅小写字母、数字、`-`、`_`，例如 `opencode`；同一配置中不能重复。
   - **Display name**：界面上显示的名称，例如 `OpenCode`。
   - **Command**：可执行文件名或绝对路径，不做 shell 展开。可点击右侧 **Check command** 验证是否能在本机找到。
   - **Arguments**：每行一个参数，原样传给 CLI，不按空格拆分；不需要参数时留空。
   - **Environment**：可选的环境变量键值对；不要在这里保存密钥，敏感凭据交由各 CLI 自己的配置或系统环境变量管理。
   - **Enabled**：保持打开；**Save agent** 保存到草稿并回到列表。
5. 常见 CLI 的填写示例：

   | CLI | ID | Command | Arguments |
   |---|---|---|---|
   | OpenCode CLI | `opencode` | `opencode` | `acp` |
   | CodeBuddy CLI | `codebuddy` | `codebuddy` | `--acp` |
   | Doubao CLI | `doubao` | `doubao` | `--acp` |
   | Codex CLI | `codex` | `codex-acp` | 留空（需安装 `codex-acp` 适配器） |
   | Qoder CLI | `qoder` | `qoder` | `--acp` |

   具体命令名以本机安装的 ACP 入口为准；若命令不在 `PATH`，在 **Command** 中填写完整路径。
6. 第一个添加的 Agent 会自动成为默认项（多 Agent 时可在列表中选中一行后点击 **Set as default** 切换）。最后点击设置页底部的 **Save changes** 写入 `~/.fablecode/acp/acp.json`，改动对新会话生效。
7. 回到工作台新建会话，选择或使用默认 Agent，发送消息即可；遇到工具权限请求时在对话流内批准或拒绝。

> **数据与配置位置**：默认根目录为 `~/.fablecode`（`user.home` + `.fablecode`），开发运行、CLI 与 jpackage 产出的 exe 都使用该目录；`acp/acp.json`、`data/settings.json`、`data/sessions.json`、`data/logs/` 都在其中。`-Dfablecode.home` 可显式覆盖（优先级最高，脚本隔离与显式便携数据依赖）。程序不内置任何 Agent 配置：`acp.json` 缺失或非法时 Agent 列表为空、只记一条 WARN 日志，不报错、不写盘；首次运行只创建 `~/.fablecode/{acp,data,data/logs}` 空目录，Agent 由用户在设置页手动添加。仓库内的 `acp/`、`data/` 仅为迁移来源备份（gitignored），程序不再读取。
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
.\scripts\preview-ui.ps1 -Scenario standard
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

## 技术栈

Java 25（LTS）、JavaFX 27.0.1（controls / graphics / base）、Maven、ACP v1 / JSON-RPC 2.0、Jackson、`jpackage`/`jlink`。

## License

项目当前为私有仓库，许可证待定，详见 [LICENSE](LICENSE)。
