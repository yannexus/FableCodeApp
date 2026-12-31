# FableCode 设计与规范（DESIGN.md）

> 本文是当前架构与服务契约；历史设计与过期说明已清理。构建 / 运行命令见根 [README.md](../README.md)，参考资料见 [REFERENCES.md](REFERENCES.md)。
>
> **2026-11-02 技术栈变更**：UI 已迁移到 **JavaFX 27**，旧 Swing 实现与依赖已移除；2026-11-18 起 FableUI
> 以本地 JavaFX 模块 `fableui` 重建。2026-12-02 文档清理删除了过期的 Swing §4 对接大表与 §16.5 布局备份；
> 界面结构 / 视觉 / 交互以 `UI_DESIGN.md` + `design/ui-prototype.html` 为准，现状与待办以
> `docs/HANDOFF.md` / `.agents/TODO.md` 为准。本文继续有效的是服务契约部分（ACP / 配置 / 日志 / i18n / 安全）。

- **修订记录：** 本文不设版本号、不写修订历史，要改就直接改正文；变更历史见 `.mem/DOC-REVISIONS.md`。
- **日期：** 2026-10-27（初版 2026-10-25）
- **目标平台：** Windows 10/11 x64
- **GUI 框架：** **JavaFX 27.0.1**（旧 Swing 版已移除；`fableui` 为本地 JavaFX 组件模块）
- **通信协议：** Agent Client Protocol（ACP v1）
- **首期 Agent：** OpenCode ACP
- **交付形式：** Windows 免安装便携目录
- **首期语言：** 英文（en-US）

> FableUI 组件与方法以本仓库 `fableui/src/main/java` 为准；除已确认的 API 外，不臆造框架方法。文中新增类名均属于 FableCode 应用层设计。

> **文档权威划分（UI 部分，必读）**
>
> 1. **界面规范唯一来源**：界面结构、信息架构、视觉 token、几何尺寸、组件状态、交互规则、键盘/可访问性与 UI 验收矩阵，一律以 [UI_DESIGN.md](UI_DESIGN.md) 为准。本文不再维护第二套 UI 规格。
> 2. **实现视觉基线**：`design/ui-prototype.html` 是经评审的 HTML+CSS 原型，即实现的视觉基线。新 UI 必须按它对齐；允许的偏差仅限 JavaFX 与 CSS 盒模型差异，且必须逐条登记（见 UI_DESIGN.md §16）。
> 3. **本文相关章节的定位**：§8 用户界面与交互只保留与 ACP / 服务契约直接相关的约束，不是完整 UI 规格。与 UI_DESIGN.md 冲突时以 UI_DESIGN.md 为准。
> 4. **本文仍独占的内容**：ACP 协议、`acp/acp.json` 与 `settings.json`、日志子系统、打包、安全与可靠性、i18n 基础设施、图标资源来源约束。UI_DESIGN.md 只引用，不重定义。

## 1. 项目目标

开发一个基于 JavaFX + FableUI 组件库的 Windows 桌面编程 Agent 工作台。应用通过 ACP 代理本机已安装、且支持 ACP 的 CLI Agent；FableCode 自身主要负责桌面 GUI、ACP 客户端、会话呈现、权限交互、配置管理、日志、国际化基础设施与便携发布。

首期不自行实现完整的编程 Agent 执行循环，不直接重复实现 CLI 已具备的模型调用、代码分析和工具执行能力。

### 1.1 首期必须具备

1. 选择本地项目工作目录。
2. 在设置页通过 GUI 管理 ACP Agent：添加、编辑、删除、启用/禁用、设为默认，保存到 `acp/acp.json`；同时兼容用户手动编辑该文件。
3. 完成 ACP 初始化并创建会话。
4. 发送用户消息，接收并实时显示会话更新。
5. 显示 Agent 文本、工具执行状态、错误与完成状态。
6. 支持用户取消当前任务；具体取消行为按目标 Agent 的 ACP 能力实现。
7. 对 Agent 发起的权限请求显示审批界面，并将用户决定回传；对 Agent 发起的表单提问（question 工具）显示行内问题块并回传字段答案。
8. 保存应用配置与本地会话索引。
9. 记录可配置的结构化日志，支持敏感信息脱敏、轮转保留与诊断导出。
10. 在工作区面板顶部查看并快速切换 Git 分支。
11. 所有 FableCode 自带用户可见文案通过国际化资源文件提供；**第 1 版只提供英文（en-US）**，不硬编码字符串。
12. 在 Windows 上打包为不依赖外部 JDK 的便携目录。

### 1.2 首期暂不实现

- 自研完整 Agent Runtime。
- 多 Agent 并行协作与复杂任务调度。
- 自建模型推理服务或独立实现 OpenAI API 客户端。
- 完整 IDE 编辑器、语言服务器和调试器。
- 自动下载、升级或静默安装第三方 CLI。
- 默认允许 Agent 无审批地执行任意系统命令。
- 远程日志上报、集中式日志服务与日志分析平台对接。
- Git 变基（逐文件暂存与暂存区提交、Stash 与分支切换「Stash 后切换」、Tag 创建 / 删除 / 推送、远端 / upstream 管理与 Git 提交身份设置 2026-12-17 起提供；Fetch / Pull / Merge / Commit / Push 等受控写操作与分支管理自 2026-11-25 起分批提供）。
- 语言切换 UI、中文及其他语言包、RTL 语言支持、CLDR 区域数据完整覆盖。
- 对 Agent 返回内容、ACP 协议字段、文件路径、分支名进行翻译。
- Agent 配置的导入/导出、批量编辑、远程下发。
- 保存时的完整 ACP 握手连通性测试（首期只做命令可执行性检查）。
- 多用户配置合并与权限模型。
- Agent 配置热重载（运行中修改后需手动「重新加载」）。

## 2. 总体架构

```text
┌──────────────────────────────────────────────┐
│                 FableCode GUI               │
│ JavaFX + FableUI                             │
│ 项目树 | 对话区 | 任务状态 | 审批 | 设置       │
└──────────────────────┬───────────────────────┘
                       │ 应用事件 / 命令
┌──────────────────────▼───────────────────────┐
│                ACP Client Layer              │
│ AcpClient / AcpSessionService                 │
│ JSON-RPC / 请求匹配 / 事件分发 / 权限响应       │
└──────────────────────┬───────────────────────┘
                       │ stdin / stdout
┌──────────────────────▼───────────────────────┐
│            本地 CLI Agent 子进程               │
│ 首期：OpenCode ACP                            │
│ 模型调用、代码分析、工具执行由 Agent 负责       │
└──────────────────────────────────────────────┘

旁路 1：UI / ACP / 进程层 → 日志子系统 → data/logs
旁路 2：左侧分支条 / 右侧 Git 面板 → GitService → git 命令
旁路 3：UI 文案 / 系统提示 / 错误摘要 → I18n → resources/i18n
旁路 4：设置页 Agent 配置 → AcpConfigRepository → acp/acp.json
```

### 2.1 分层原则

- **UI 层：** 只负责展示和用户交互，不直接解析 JSON-RPC，不直接执行 git 命令，不直接读写 `acp/acp.json`，不硬编码用户可见字符串。
- **Agent 配置层：** 负责从 `acp/acp.json` 加载 Agent 启动定义，校验字段；文件缺失或非法时只记 WARN 并返回空配置（不内置任何 Agent、不写盘）；对外暴露查询与「保存」接口，保存采用原子写入并维护备份。UI 只调用该层，不直接读写文件。
- **I18n 层：** 负责文案资源加载、占位符格式化、locale 解析与回退；不参与业务决策，不翻译 Agent 返回内容与协议字段。
- **ACP 层：** 负责协议消息、请求响应、通知、会话与权限 / 提问流程。
- **进程层：** 负责启动 CLI、标准输入输出、标准错误、退出码和资源回收。
- **Git 层：** 负责仓库探测、分支列表与当前分支状态；只读操作为主，分支切换为受控写操作。
- **持久化层：** 负责应用配置、最近工作区、会话索引与 UI 状态。
- **可观测性层：** 负责应用、ACP、子进程 stderr、Git 操作、Agent 配置保存的结构化日志、脱敏、轮转与诊断导出；不参与业务决策，不阻塞 UI 线程与协议读写线程。
- **UI 层（JavaFX）：** 只做展示与交互，不为适配 ACP / i18n / 配置管理把业务逻辑塞进 UI；组件源码在 `ui/components`。
- **UI 框架边界（2026-11-17）：** `ui` 根与 `core` / `components` / `icon` / `theme` / `layout` / `dialog` / `titlebar` 是可抽出的框架层，不得依赖 `i18n` / `logging` / `session` / `acp` / `git` / `settings` / `workspace`。文案经 `FxStrings` 由应用注入 `I18n`，运行模式经 `FxTestMode`，主题经 `FxTheme.install/apply`；`ui.shell` / `ui.conversation` 属于应用页面，可直接使用这些服务。边界由 `UiFrameworkBoundaryTest` 机检。
- **大型壳类拆分约定（2026-12-04）：** `Workbench` / `SettingsPane` / `SessionPane` / `SessionController` / `AcpSessionService` 这类多职责壳类按「一个职责一个类」分阶段拆（预览场景、设置分区页、日志抽屉、Git 操作、回放事件、工具模型、选择 / 权限 / 提问）。纯排版助手抽到包内工具类（如 `SettingsChrome`）；**不为行数拆单一机制类**（`FTabBar` / `FPopover` / `FTextSelection`）。拆分必须保持现有包内测试钩子为委托门面，行为不变，定向测试与离屏截图通过后再继续下一块。**设置页第二批（2026-12-04）：** `SettingsPane` 只保留导航、分区显隐与对外门面；每个分区页自持草稿、脏标记、保存 / 回滚与页脚，共用 `SettingsChrome` 的排版与 `SettingsFooter` 的页脚；`setLogging*` / `setGit*` / `setFonts*` / `stageCommandRunner` / `saveAgents` / `revertDraft` 等原方法继续作为委托门面，供 `Workbench` 与包内测试使用。**Workbench 日志抽屉（2026-12-04 第三阶段）：** Logs 的过滤、实时增量节流、跟底与行渲染整体移到 `WorkbenchLogsView`，`Workbench` 只保留抽屉挂载、可见性同步以及 `WorkbenchLogTest` 使用的包内钩子（`acceptLogEvent` / `logUiLive` / `pendingLogEventCount`）；Output 抽屉的 stderr 缓冲暂留 `Workbench`，待 Git 之后单独拆。**Git 写操作（2026-12-04 第三阶段续）：** 分支切换、fetch / pull / merge / commit / push、回滚与删除未跟踪整体移到 `WorkbenchGitActions`，通过 `Host` 接口取得工作区快照、面板、覆盖层、任务中心、执行器与通知；`Workbench` 保留按钮 / 弹窗宿主、`branchSwitching()` 门禁和布局接线，分支确认与写操作并发约束由控制器自持。 **壳类第二批拆分（2026-12-29）：** `GitService` 保留公共门面与记录 / 枚举，命令执行与跨操作共用工具集中到 `GitOperationsBase`，读 / 分支 / 工作区 / 远端 / 提交 / stash 与 tag 操作分到六个操作助手；`WorkbenchGitActions` 保留宿主接线与包内静态测试钩子门面，写操作公共门禁落在 `WorkbenchGitSupport`，分支 / 远端 / 发布 / 暂存 / stash / tag 行为拆到对应助手；`Workbench` 的会话页签生命周期、列表索引、后台会话、重命名 / 删除 / 归档与恢复移到 `WorkbenchSessions`，包内静态钩子 `sessionsOfWorkspace` / `belongsToWorkspace` / `orderSessionIds` 仍留在 `Workbench` 委托；`SessionPane` 的引用卡片与 Markdown 引用编解码移到 `SessionQuoteStrip`，待发队列面板移到 `SessionQueuePanel`，原有公共方法、包内钩子与 CSS 节点结构不变；`AcpSessionService`、`ConversationView`、`SessionController` 分别把认证 / 失败映射 / 模型选项解析 / 权限 / 提问 / 选择恢复 / 更新映射、行与虚拟化皮肤 / 滚动几何与追踪 / 条目渲染、事件泵 / 请求映射 / 工具模型 / 转写持久化拆成单职责助手，原入口继续作为委托门面。

## 3. 技术选型

| 项目 | 建议 |
|---|---|
| Java | **Java 25（LTS）**；`maven.compiler.release=25` 与本机 JDK 一致 |
| 字节码目标 | 默认 `maven.compiler.release=25`；若为兼容旧运行时或第三方依赖，可临时降低到 21，但必须写入 pom 注释与发布说明 |
| GUI | **JavaFX 27.0.1**（`javafx-controls` / `graphics` / `base`，module-path） |
| 国际化 | 首选 JDK 内置 `java.util.ResourceBundle` + `.properties`（UTF-8）；不引入 ICU4J；`jlink` 只需 `java.base`。第 1 版仅 `en-US` |
| HTTP/网络 | 首期 ACP 使用子进程 stdin/stdout，不需要自行请求模型 API |
| JSON | 选择 Jackson 或 Gson 之一；避免重复引入 JSON 库 |
| 并发 | `ExecutorService`、线程安全队列；UI 更新切回 JavaFX 应用线程（`Platform.runLater`），后台线程不碰节点 |
| 持久化 | `acp/acp.json`（应用根目录下 `acp/`）保存 Agent 启动配置，GUI 可读写、手动编辑兼容，原子写入 + `.bak` 备份；`settings.json`（`data/`）保存用户偏好与 `activeAgent`；`data/key_set.json`（version 1）保存用户键位映射（缺失 / 非法回退内置默认），内置默认来源于 classpath 资源 `/key_set.json`；`sessions.json` 保存会话索引；`data/sessions/` 保存本地对话快照，恢复时优先读取，ACP `session/load` 负责恢复连接与续聊上下文；`data/attachments/` 按内容摘要保存图片附件，快照只存引用，不嵌 base64 |
| Git | 调用本机 `git` 可执行文件，解析稳定输出格式；不引入 JGit，避免额外依赖与打包复杂度 |
| 日志 | 首选 JDK 内置 `java.util.logging` + 自定义异步 Handler；零第三方依赖，`jlink` 只需 `java.logging`。不混用第二套日志门面 |
| 构建 | Maven，`maven.compiler.release=25` 与 JDK 25 工具链一致 |
| 运行时 | `jlink` 可选裁剪，`jpackage --type app-image` 生成应用映像；两者均使用 JDK 25 自带工具 |
| 发布 | Windows x64 便携目录压缩包 |

**注意：** ACP 通过子进程通信时，不应把模型 API 密钥硬编码进 FableCode。模型配置通常由 CLI 自己管理；应用只需配置 Agent 命令、参数、工作目录及必要环境变量。

**JDK 25 说明：**

- JDK 25 为 LTS 版本，与 JDK 21 相比模块结构无破坏性变化；`java.util.logging`、`ResourceBundle`、`jpackage`、`jlink` 用法保持一致。JavaFX 走 module-path，需 `--enable-native-access=javafx.graphics`。
- 若需利用 JDK 22–25 的新语言或并发能力（如部分预览特性转正），首期仅使用已正式化 API；预览特性不得进入首期发布。
- 若第三方依赖锁定更低版本，需在 pom 中统一 `maven.compiler.release`，避免混用导致 `UnsupportedClassVersionError`。
- 打包链路需分别验证：用 JDK 25 编译、用 JDK 25 的 `jpackage` 生成运行时，二者版本必须一致。

**国际化选型说明：**

- 使用 `ResourceBundle` 而非第三方 i18n 框架，避免额外依赖与打包复杂度；第 1 版仅英文，`MessageFormat` 足够覆盖占位符需求。
- `.properties` 在 Java 9+ 通过 `ResourceBundle` 默认按 UTF-8 读取；不得使用 `Properties.load(InputStream)` 的 ISO-8859-1 老路径。
- 第 1 版不实现复数规则与性别变化的完整 ICU 语义；英文单复数采用简单约定（见 17.5），复杂场景再评估 ICU4J。

**Git 选型说明：** 首期只读状态 + 分支切换，调用系统 `git` 足够；必须验证目标机器 `git` 是否存在及版本，缺失时分支条隐藏并在右侧 Git 面板给出提示。命令执行需固定参数、限定超时，禁止拼接用户输入。

**日志选型说明：** 首期使用 `java.util.logging` 是为了避免额外依赖、简化 `jlink` 模块集合，并通过自定义 `Handler`/`Formatter` 实现异步写入、按通道分文件、轮转与脱敏。若后续确有更成熟生态需求，再评估 SLF4J + Logback，但必须保证全项目只保留一套日志门面，且打包链路已验证。

## 4. FableUI 对接策略

> FableUI 已在本仓库落地为 JavaFX 模块（`fableui`，包名 `com.fableui.ui.*`）。旧 Swing 对接说明已于
> 2026-12-02 删除；一维布局用 `FFlex`、换行用 `FWrapRow`、权重网格用 `FGrid`、面板分隔用 `FSplitter`，
> 组件能力映射见 `UI_DESIGN.md` §15。使用前直接读 `fableui/src/main/java` 的真实源码，不按旧 README 猜 API。

## 5. 建议的工程目录

> **物理布局（2026-11-18 起）**：构建是两个 Maven 模块，依赖方向 `app` → `fableui`。
> 框架包名已中性化为 `com.fableui.ui.*`，应用包名保持 `com.fablecode.*`；应用专用组件与图标资源在 `app`。
> 逐目录现状见 `docs/README.md` 与实际代码；下面的类名清单是 2026-10-27 的设计建议，
> 实现后类名与归属已有调整，以代码与 HANDOFF 为准。

```text
FableCode/
├── pom.xml                          # 聚合 POM（版本 / 依赖 / 插件集中管理）
├── fableui/                         # 可复用框架 + 主题资源（com.fableui.ui.*）
│   ├── src/main/java/com/fableui/ui/   # FxWindow + components / core / theme / layout / dialog / titlebar
│   └── src/main/resources/com/fableui/ui/theme/   # tokens / typography / base / theme-dark / theme-light
└── app/                             # 应用层（com.fablecode.*）
    ├── src/main/java/com/fablecode/
    │   ├── App.java / FxApp.java    # 入口
    │   ├── ui/shell/                # 工作台骨架、会话页、文件页、设置页、Git 面板、预览场景
    │   ├── ui/conversation/         # 会话流模型、Markdown、审批块、工具活动行
    │   ├── ui/components/           # 应用专用组件：消息 / 代码块 / 错误块 / 文件树 / 抽屉 / 图标
    │   ├── ui/icon/                 # 图标资源层（Lucide / SVG 注册表）
    │   ├── acp/（含 protocol）      # ACP 客户端与 JSON-RPC
    │   ├── agent/ workspace/ git/ session/ settings/ logging/ i18n/ runtime/ persistence/
    ├── src/main/resources/
    │   ├── com/fablecode/ui/pages/         # 页面栅格（shell / conversation / file / panels / settings / drawer / interactions）
    │   ├── com/fablecode/ui/components/    # 应用组件外观（components.css）
    │   ├── icons/                          # Lucide sprite + THIRD_PARTY.md
    │   └── i18n/                           # messages.properties / messages_en.properties
```

- 框架包（`fableui`）只允许依赖 JavaFX，源码里不得出现任何 `com.fablecode` 引用；
  `UiFrameworkBoundaryTest` 与 Maven 依赖方向共同守这条边界。
- 框架不内置图标集：组件只接受调用方给的 `Node`，页签关闭叉 / 状态行箭头这类控件 chrome 由框架本地绘制。
- 应用层仍是「UI 不碰协议 / 文件 / git」：`ui.*` 只通过服务与控制器访问 `acp` / `git` / `workspace` 等包。


上述为建议新增类名，不代表 FableUI 已经包含这些类。

- `BranchSwitcher` 为左侧工作区面板顶部的分支快捷切换条，与右侧 `GitPanel` 共用 `GitService` 状态，不各自读取仓库。
- `AcpConfig` 对应 `acp/acp.json` 的内存模型；`AcpConfigRepository` 对外提供加载、查询、保存、重新加载，持有当前内存配置（来源只可能是 user 文件；无内置模板，缺失/非法时为空配置）；`AcpConfigValidator` 负责字段校验与归一化；`AcpConfigStore` 负责路径定位、原子写入、备份与 mtime 记录，只做 IO。
- `AgentSettingsPanel` 为设置页 Agent 列表与操作；`AgentEditDialog` 为添加/编辑表单。
- 应用根目录默认是 `~/.fablecode`（`user.home` + `.fablecode`），`-Dfablecode.home` 可显式覆盖且优先级最高；`acp/acp.json`、`data/settings.json`、`data/sessions.json`、`data/sessions/`、`data/logs/` 都位于该根目录下。程序不再内置任何 Agent 配置（`src/main/resources/acp.default.json` 已删除）：`acp.json` 缺失或非法时 Agent 列表为空、只记 WARN、不报错、不写盘；首次运行由 `AppPaths.ensureAppRoot()` 只创建 `~/.fablecode/{acp,data,data/logs,data/sessions}` 空目录，Agent 由用户在设置页手动添加。仓库内现存的 `acp/`、`data/` 只是迁移来源备份（gitignored），程序不再读取。
- `acp/` 目录下除 `acp.json` 与 `.bak` 外的文件第 1 版不读取。
- `I18n` 为应用层文案门面；`I18nKeys` 集中声明 key 常量，避免字符串散落；`LocaleResolver` 负责解析并校验 locale，第 1 版固定回退 `en-US`。
- 第 1 版 `messages.properties` 与 `messages_en.properties` 内容一致；后续新增语言时只需追加 `messages_xx.properties` 与对应 locale，不改业务代码。

## 6. ACP v1 通信设计

### 6.1 基本通信模型

ACP 使用 JSON-RPC 2.0 消息。客户端启动 Agent 子进程，通过其标准输入发送协议消息，通过标准输出接收协议消息。标准错误输出必须单独读取并写入日志，不能混入协议流。

实现前必须依据 ACP 官方规范和目标 Agent 的实际版本确认消息编码、初始化能力、会话方法、更新事件及权限请求格式。不要把不同 ACP 版本的字段混合使用。

### 6.2 首期流程

```text
用户启动 FableCode
  └─ 读取 acp/acp.json（缺失或非法则 Agent 列表为空，仅记 WARN）
      └─ 读取 settings.json 的 activeAgent
          └─ 检查 CLI 命令可执行
              └─ 启动 ACP 子进程
                  └─ initialize
                      └─ session/new（传入工作目录及支持的模式）
                          └─ session/prompt
                              ├─ 接收 session/update
                              ├─ 展示文本与活动状态
                              ├─ 处理权限请求
                              └─ 处理完成、取消或错误
```

### 6.3 协议实现要求

- JSON-RPC 请求使用唯一 ID，并维护待处理请求表。
- 正确区分请求、响应和通知。
- 支持消息按行读取；每行解析失败时记录诊断信息并采取可恢复策略。
- 处理 stdout EOF、进程提前退出、错误响应和初始化失败。
- stdout 只用于 ACP 协议；stderr 单独异步读取，避免缓冲区阻塞。
- 普通请求必须有超时；`session/prompt` 这类时长由 Agent 决定的长请求**不设固定截止时间**，必须提供显式取消（`session/cancel`），并在连接关闭 / 子进程退出时失败所有待处理请求——既不能无限等待，也不能用固定超时假装取消。
- 取消采用请求级状态：Stop 后先发 `session/cancel`，最多等待 2 秒协议收尾；Agent 无响应则断开连接并强制终止旧进程，释放串行 worker。取消终态只发一次；取消终态已反馈但旧 worker 尚未退出时，新的 prompt 最多排队一条，绝不与旧 prompt 并发。连接断开后保留原 sessionId，下次发送先 `session/load` 恢复，恢复失败明确报错，不静默新建空上下文。握手、RPC、进程回收不得在状态锁内或 JavaFX 线程等待；连接/回合版本失效后丢弃迟到事件。
- ACP 服务的 cwd 必须由当前工作区显式传入；新建会话必须建立新的控制器与协议上下文，不能只清空视图。任务运行时新建只聚焦当前任务，不重置状态。
- 对消息大小、待处理请求数和日志大小设置合理上限。
- 关闭应用时先请求取消/结束会话，再终止子进程；必要时强制结束并回收线程。
- 将协议版本和 Agent 能力保存在连接会话中，UI 不假定所有 Agent 支持相同功能。
- 上述关键节点均需写入日志（见第 10 章），便于事后定位协议问题。
- 协议字段、错误码、Agent 返回文本一律不翻译；FableCode 展示时按原文或经应用层映射后展示（见 17.4）。
- `initialize` 请求需携带 `protocolVersion`、`clientCapabilities` 和 `clientInfo`（ACP v1 官方字段名；早期文档写作 `capabilities`/`info`，以官方 schema 与实测为准）；消息按行分隔，每行一个完整 JSON-RPC 对象；`session/new` 的 `params.cwd` 必须为绝对路径；`session/prompt` 的 `prompt` 字段必须是内容块数组，而非纯文本字符串。
- 恢复历史会话优先读本地快照：`data/sessions/<16 位 sha256 前缀>.json` 以无 BOM 的 UTF-8 明文 JSON 保存用户 / Agent 正文、图片附件引用、文件引用元数据、工具活动、系统提示、错误块与审批结果，写入采用同目录临时文件 + 原子替换；快照缺失或损坏时回退到 ACP 回放。快照的 JSON 解析放在专用后台线程，命中后回到 FX 线程分批渲染历史，同时后台调用 `session/load` 恢复连接；回放事件只用于同步连接状态，不再参与构建显示模型（2026-11-19）。
- 快照文件名（2026-12-28）：`data/sessions/<16 位 SHA-256 前缀>.json`（20 字符），替代旧版 64 位完整摘要文件名；旧长名文件在读取成功时自动改名为短名，启动刷新会话列表时后台批量迁移，删除 / 写入兼容清理旧路径。
- 快照实时性（2026-11-26；2026-12-28 内存优化；2026-12-31 明文可读）：流式正文与未收尾的工具段在流式期间按约 1 秒节流写入同一份快照（条目超过 400 条的会话放宽到约 5 秒），不再只在发送 / 回合结束 / 审批变化等离散节点落盘。快照写入标准 UTF-8（无 BOM）紧凑明文 JSON，可直接用记事本等文本编辑器查看；读取仍按 gzip 魔数兼容旧版 gzip 压缩快照与旧版明文 JSON；写线程把排队请求合并为「只写最新一份」，避免长会话序列化堆积。退出时同步 flush（有界等待约 2 秒）后再关闭写线程。进行中的正文按普通（非流式）助手消息落盘，恢复后不显示流式光标；会话工具详情设有常驻预算（约 2M 字符 / 会话）：读入与回合收尾时从最新向旧累计，超出预算的旧工具清空 `detailLines`、保留名称 / 目标 / 状态 / 耗时 / 增删统计，避免长会话常驻几十 MB 字符串；进程被强杀时最多丢失最后约 1~5 秒增量，而不是整轮内容。
- 剪贴板图片（2026-11-23）：输入器 `Ctrl/Cmd+V` 检测系统剪贴板位图，图片优先（同时存在的文本不粘贴）；读取优先走 AWT `imageFlavor`（截图工具的 DIB / 位图最可靠），失败再退 JavaFX `Clipboard.getImage()`，避免缩略图发黑。缩放至长边 ≤2048、PNG 优先 / 超 2MB 退 JPEG，单条 ≤4 张。发送时按 ACP v1 构造 `image` ContentBlock，要求 `initialize` 的 `promptCapabilities.image=true`，否则忽略并提示；图片字节只写 `data/attachments/`，日志不记 base64。
- 客户端代读（2026-12-15）：`initialize` 声明 `clientCapabilities.fs.readTextFile=true`（写文件与终端仍为 false），Agent 发来的 `fs/read_text_file` 由 `AcpFileReader` 处理：路径 `toRealPath` 解符号链接后必须仍在会话工作目录内，限 4 MB、拒二进制，`line` / `limit` 可选；越界与格式问题回 `-32602`，读取在专用单线程执行，不占协议读线程。doubao 因此可以收 `resource_link`，但只接受会话工作目录内的文件——界面在添加附件阶段就拒绝工作区外文件，不等发出去吃错（2026-12-15）。
- 文件引用（2026-11-23）：输入器回形针按钮、拖拽与剪贴板文件列表统一进入 `FileAttachments.collect`，只做路径级校验（目录拒绝、规范化路径去重、单条 ≤8 个），不读取内容。发送顺序固定 `text` → `image` → `resource_link`；文件块只带 `uri`（`Path.toUri()`）、`name`、可选 `mimeType` / `size` 与工作区相对路径 `title`，属于 ACP baseline，不做能力门控。Agent 未声明 `promptCapabilities.image` 时，图片文件降级为 `resource_link`。会话快照只存文件路径与元数据，恢复时按存在性显示 `File unavailable`，发送前剔除已消失的文件。
- 无本地快照时使用 `session/load`：先确认 `initialize` 返回的 `agentCapabilities.loadSession`；`params.cwd` 必须与会话创建时一致（不一致时 Agent 返回错误）。Agent 在响应前通过 `session/update` 回放 `user_message_chunk` / `agent_message_chunk` / `tool_call` / `tool_call_update`，客户端按普通流事件累积消息模型；回放期间不逐事件创建节点、刷新工具行或排队滚底，`HistoryLoaded` 时按最终模型分批重建消息列并补写本地快照（2026-11-19）。响应返回 `configOptions`，此后用同一 `sessionId` 调 `session/prompt` 续聊。OpenCode 2.2 的 ACP 会话 id 对应其 `session_v2` 表，旧 `session` 表的 id 会报 `session not found`。
- 回放事件在 FX 线程按 6ms 时间预算排空（不再按固定条数整批处理），单帧内处理不完的留到下一脉冲；工具合并状态按 `toolCallId` 直查所属工具段，展示模型按工具调用缓存，合并后才失效，避免长会话回放时反复做脱敏与路径归一化（2026-11-19）。
- `agent_thought_chunk` 提供推理增量，仅用于实时回合中工具组总行的临时思考态；不写入消息历史、不落日志，`session/load` 回放时不展示。
- `session/update` 的 `usage_update` 提供上下文占用 `used` 与窗口 `size`（可选 `cost`）。客户端按 `used / size` 展示输入器上下文计量；`size <= 0` 视为 Agent 未上报，隐藏计量；换 Agent / 新建会话清空旧值。`cost` 首期不展示、不落日志（2026-11-22）。
- Agent 子进程启动解析（2026-11-27，2026-12-14 补第三种壳）：命令先在 `PATH` 上解析成具体文件。Windows 下命中 `.cmd` / `.bat` 批处理壳时**先拆壳**，把 `%~dp0` / `%dp0%` 展开、校验目标文件真实存在后直接执行——省掉 `cmd.exe` 中间进程，也不强制用户使用系统自带的旧 cmd。三种 npm 形态都要拆：①末尾一行直接是 `"...\tool.exe"`；②`SET "_prog=…"` + `"%_prog%" "…run.cjs"`；③同②但目标是**无扩展名**的 bin 入口（`…\bin\codebuddy`，首行 `#!/usr/bin/env node`）。判据是「`%_prog%` 指向的解释器 + 真实存在的目标文件」，不是文件后缀。拆不开（壳里跑的是解释不了的东西、或目标不存在）才需要解释器：此时用 `settings.json` 的 `commandRunner`（见 §9.2），未配置则回退平台默认（Windows 为 `cmd.exe`）。注意 PowerShell runner 的 `$input |` 管道会按系统代码页重编码标准输入，ACP 报文一旦经它就必然损坏（HB-094 / HB-104）。其它平台不套 shell，直接执行目标文件。参数始终以数组传递，不拼成命令行字符串。
- 会话连接与预加载（2026-11-27）：**启动不自动创建会话页签**——没有页签时中央区走「No open tabs」空态（`New session` 主行动），用户点空态 / 左栏 `+` / 从列表打开会话时才建页签。每个会话页签独享一个 `AcpSessionService`，页签在构造期预加载（`prepareAgent`）握手取模型 / 思考强度 / 模式，因此**任何真实页签一出现就带完整芯片**；预加载期间输入器以一行流光文字替代芯片。恢复历史会话时客户端在 `restore` 路径内懒启动，且**不发 `Started`**（此时 sessionId 还为空，本地快照先渲染完会把页签的会话 id 清掉），连接身份由 `HistoryLoaded` 承担、模型能力由 `Models` 承担。Agent 配置变更（删除 / 禁用当前 Agent）后，页签清空旧 Agent 的模型 / 思考强度 / 模式 / 上下文芯片，未在回合中时按新的当前 Agent 重新预加载。**恢复时若记录里的 Agent 已被删除 / 禁用**：不建立 `session/load`（Agent 与会话绑定，换 Agent 无法复用旧上下文），本地快照只走展示路径；芯片与会话列表显示 `Agent unavailable`，Send / Queue 禁用，直到用户手选一个当前启用的 Agent；无本地快照时直接落空闲态，不无限 `Connecting`。

### 6.4 输入器的 Agent 模式

- Chat 输入框下方原「权限档位」选择器展示 Agent 实际声明的会话模式，不使用固定 Ask / Edits / All / Plan 枚举，也不修改客户端审批策略。逐次审批仍按 Agent 请求展示，客户端默认 ASK。
- 选择器统一采用 mode 命名；浮层展示 Agent 名称与选中勾，取消条目图标和条目描述，保留底部通用说明；外观见 UI_DESIGN.md §7.3。
- `session/new` / `session/load` 提供 `configOptions` 时，优先使用 `category=mode`、`type=select` 项；缺少 category 时仅兼容明确的 `id=mode`。配置 ID 与选项 value 均取 Agent 原值，名称 / 说明保留原文；分组展开展示。不根据名称猜测权限范围、风险颜色或当前值。
- 声明了 `configOptions` 且其中确有 mode 选项时以它为准；**没有 mode 选项时回退 `modes.availableModes` / `currentModeId`**（doubao 的形态：`configOptions` 只带模型 / 推理强度 / `_permissions` 权限策略，权限模式仍在旧版 modes 里）。前者通过 `session/set_config_option(sessionId, configId, value)` 切换，后者通过 `session/set_mode(sessionId, modeId)` 切换。
- 选择后保留最后确认值并暂时禁用发送 / 模式切换；Agent 响应后回填实际值，失败保留确认值并显示错误。`config_option_update` 完整替换模型、思考强度与模式配置，`current_mode_update` 同步旧版当前模式；切换 Agent 清空旧列表，不支持模式时控件隐藏且不占位。
- 权限模式按「Agent 配置 id」记住用户上次确认的模式，写入 `data/settings.json`（最多 32 条，同 Agent 只保留最新）。**这只是「新建会话的默认值」与老数据兜底**：恢复历史会话优先用该会话自己的记录（见下条）。部分 Agent（如 CodeBuddy）在 `session/load` 会把模式重置为默认值，只信任 Agent 返回值会导致恢复后权限模式丢失。
- **会话级选择记录（2026-11-28，2026-11-29 合并存储）**：模型 / 思考强度 / 权限模式的**选中值与上次见到的列表**按会话 id 写入 `data/sessions.json` 对应 `SessionRecord.selection`（原先独立的 `selection.json` 已删除）。索引本身只有 KB 级，且每个会话只在首次活动时创建记录，因此不再需要单独的小文件。这是「这个会话当时用的是什么」，与 `settings.json` 的「上次用了什么」语义不同：恢复历史会话必须回到该会话自己的值，不能用另一个会话最近一次的选择覆盖。恢复时按 **模型 → 思考强度 → 权限模式** 的顺序补写（模型切换会重建档位选项，顺序反了会把档位写进即将失效的选项表），每项都要求 Agent 仍声明该值；会话没有记录某类别时才退回 `settings.json` 的跨会话记忆。**Agent 在 `session/load` 完全不声明某类配置时，用会话记录的列表兜底**（芯片至少能显示该会话当时的值，不整体消失）；Agent 一旦给了列表就以 Agent 为准，不合并、不追加，避免把已下线选项留在界面上。写入在 worker 线程完成，读失败 / 文件损坏一律回退空记录，不得阻断会话恢复。
- 当前连接仍协商 ACP v1，本任务不升级协议版本。官方 [v2 schema](https://agentclientprotocol.com/protocol/v2/schema.md) 未定义 `session/list_permissions` / `session/clear_permission`；历史待办中的 Chump 扩展不能当作 ACP 标准或 OpenCode 能力。

### 6.4.1 会话按工作区归属（2026-12-14）

- **归属键是索引里的 `cwd`**：`data/sessions.json` 仍是一份共享索引，但左栏「Agent sessions」只显示 `cwd` 等于当前工作区的记录（两边都绝对化 + `normalize` 后比较，Windows 上大小写不敏感）。切工作区时重算一次列表，别的项目的会话不出现，也不会被「最近活动」顶上来。
- **会话整理字段（2026-12-15）**：`SessionRecord` 增加 `customTitle` 与 `archived`。`customTitle=true` 表示用户手工改过标题，之后的回合不再用提示词覆盖（`touched()` 跳过标题），重命名也不改 `updatedAt`；`archived=true` 只影响左栏可见性——记录与快照都保留，归档会话仍可打开、改名、取消归档或删除。删除会话是本地动作：先关页签（关闭回写一次快照），再删索引记录与 `data/sessions/<16 位 sha256 前缀>.json`，不动 Agent 侧会话，也不删 `data/attachments/`（内容寻址、可能被其它会话共用）。
- **没有打开工作区时**只显示 `cwd` 为空的旧记录——它们本来就无处归属，正好在这个状态下补一次目录。任何工作区打开时，空 `cwd` 的记录都不混进该项目的列表。
- **旧记录补目录只补一次**：`SessionIndex.record` 对已有记录只在 `cwd` 为空时采用本次的目录（`SessionRecord.adoptCwd`）；已经有目录的记录不会被后来的工作区覆盖，所以切工作区继续对话不会把会话搬到新项目里。
- **筛选在读盘线程完成**：捕获调用那一刻的工作区根，把过滤放进后台读盘里做，避免「读盘时在 A、结果应用时已经在 B」的串味；连续刷新仍只应用最后一次结果。
- **页签跟着收掉（2026-12-14 改判）**：切换工作区时，属于别的项目的会话页签直接关闭——走既有页签关闭回调 → `SessionController.close()` → 结束该会话的 Agent 进程，正在跑的回合随之中止。页签记着创建时的工作区（`SessionTab.workspace`，绝对化路径）；`workspace` 为空串表示「还没有工作区时建的页签」，它不算别的项目，切过去后绑定新目录继续用（首次启动选目录那条路径靠它）。改判前的规则是「切工作区不关页签，避免杀掉正在跑的回合」，用户明确要求换项目即收工，因此不再保留跨工作区的页签。

### 6.5 输入器的思考强度（Effort）

- 思考强度来自 `configOptions` 中 `category=thought_level`、`type=select` 的项；只有缺少 category 时才兼容真实 OpenCode 的 `id=effort`。客户端不硬编码 Low / High / Max 枚举，也不按名称推断档位；Agent 未声明时整枚控件隐藏、不占位。
- 配置 ID、选项 value、名称与说明均取 Agent 原文；分组展开展示，空值与重复值忽略。`default` 是 Agent 提供的普通档位，不表示「清空」；当前值不在声明列表中时原样显示，不擅自回退到第一项。
- 切换通过 `session/set_config_option(sessionId, configId, value)`，只接受当前声明列表中的值。选择后保留 Agent 最后确认值并暂时禁用发送与思考强度芯片；响应返回的 `configOptions` 完整替换模型 / 思考强度 / 模式三组状态，失败保留确认值并显示错误。
- 记忆按「Agent 配置 id + 模型 id」保存用户上次确认的档位，写入 `data/settings.json`（最多 64 条，同键只保留最新）。**该记忆只作为新建会话的默认值与老数据兜底**；恢复历史会话优先用会话自己的选择记录（§6.4 同一条规则，见 `SessionRecord.selection`）。新建会话、切换模型与恢复历史会话后都会自动补写；恢复时只在 Agent 仍声明该档位、且返回的当前值与目标值不同才发一次 RPC。部分 Agent（如 CodeBuddy）在 `session/load` 会把档位重置为默认值，只信任 Agent 返回值会导致恢复后思考强度丢失。
- 补写失败只记 WARN，不得阻断会话创建或模型切换；模型切换后 Agent 可能替换或移除思考强度声明，UI 完全以新返回值为准。切换 Agent 清空旧档位与记忆键。外观见 UI_DESIGN.md §7.3.1。

### 6.6 ACP 认证（2026-12-22）

- **依据**：ACP v1 标准认证流程。`initialize` 结果可带 `authMethods: [{ id, name, description, type?, args?, env? }]`；客户端在 `clientCapabilities` 中声明 `auth.terminal = true`，表示支持在交互式终端执行 `type = "terminal"` 的登录方式（`args` / `env` 追加到 Agent 启动命令与环境）。
- **失败信号**：需要登录时，Agent 对 `session/new`、`session/load`、`session/prompt` 返回错误码 `-32000`（auth_required），可带 `data.authMethods`。客户端优先采用错误 `data` 中的认证方式，没有则回退 `initialize` 声明的列表；两者都没有时不按登录处理（个别 Agent 复用 `-32000` 报 `model not found` 等普通错误，仍走原失败块）。`initialize` 本身没有“是否已登录”字段，但打开会话页的准备阶段（`prepareAgent`）就会调用 `session/new`，因此未登录在模型列表加载阶段即可检测到，无需用户先发消息。
- **客户端行为**：
  - `session/new` / `session/load` / `session/prompt` 遇到 `-32000` 时**不丢弃已启动的 Agent 连接**，保留后续可直接 `authenticate`；会话不标为新建失败，而是记录被中断的操作（待重发的提示词、待恢复的会话 id，或待重跑的准备流程），发出 `AuthRequired` 事件。
  - 准备阶段命中认证门：模型列表回落为空并立即发出 `AuthRequired`（对话流直接出现 `Sign in` 入口）；登录成功后发出 `Authenticated(PREPARE)`，自动重新 `session/new` 并推送模型列表，无需用户重新打开页面或重发消息。
  - `type = "terminal"` 的认证方式：客户端不得调用 `authenticate`，而是在内置 PTY 终端对话框中启动“Agent 原启动命令 + Agent 原 args + 方式 args”，并注入 Agent 原 env 与方式 env；退出码 0 视为登录成功，随后丢弃旧连接（保留会话 id 以走 `session/load`）并重新 `initialize`，再自动重试被中断的操作；非 0 退出保持错误块与登录入口。
  - 其它认证方式：调用 `authenticate({ methodId })`，超时 5 分钟；成功后在同一连接上自动重试被中断的操作（提示词回合直接续流，不重复追加用户消息；恢复会话重新走 `session/load`；准备阶段重新准备并刷新模型列表）。认证失败会保留认证入口并显示失败提示。
  - 自动重试前先向 UI 发 `Authenticated(resumeKind)`：`PROMPT` 时控制器把界面接回运行中并重新打开流式接收，`RESTORE` 时重新进入恢复态，`PREPARE` 时界面回到空闲等待模型列表，`NONE` 时回到空闲；同时移除本次的登录错误块。
- **错误块与入口**（外观见 UI_DESIGN.md §10.1）：认证失败沿用对话流错误块，标题 `acp.error.auth_required`，有认证方式时动作行追加 `Sign in` 按钮（排在 `Open logs` 前），点击弹出认证方式对话框；认证方式名称 / 说明为 Agent 原文，不翻译。登录方式弹窗与登录终端弹窗为模态 `FxDialog`，不改变主窗口输入器布局。
- **持久化**：登录错误块可落盘，但 `AUTH` 动作不写入会话快照（重启后旧登录入口不再可点，重新发送即可再次触发认证）。

## 7. OpenCode 首个适配器

首期优先验证 OpenCode 的 ACP 启动方式。启动定义来自应用根目录（`~/.fablecode`，可被 `-Dfablecode.home` 覆盖）下的 `acp/acp.json`；程序不内置任何 Agent 配置，该文件缺失或非法时 `agents` 为空、只记 WARN（设置页显示空态），Agent 由用户在设置页手动添加。示例条目如下：

```json
{
  "version": 1,
  "defaultAgent": "opencode",
  "agents": [
    {
      "id": "opencode",
      "displayName": "OpenCode",
      "command": "opencode",
      "args": ["acp"],
      "enabled": true,
      "env": {}
    }
  ]
}
```

说明：

- `command` 与 `args` 是 FableCode 应用层字段，**不是 ACP 协议标准**；ACP 只规定 Agent 启动后的通信格式，不规定启动方式。
- 不提供 `workingDirectory` 字段；会话工作目录由 `session/new` 的 `params.cwd` 以绝对路径传递。
- `env` 用于追加环境变量；值为敏感信息时应从外部注入，不写入 `acp/acp.json`。
- OpenCode 条目不再是内置默认（内置模板已删除）；由用户在设置页手动添加，或手动写入 `acp/acp.json`，两者在配置中无差别。

实现前必须在实际安装版本上验证：

1. `command` 是否可执行，`args` 是否被该版本接受。
2. 该版本是否提供 ACP v1。
3. 是否需要额外环境变量（通过 `env` 注入，不硬编码）。
4. 当前用户的模型配置和认证是否已完成。
5. ACP 初始化和创建会话是否成功。
6. `session/new` 的 `cwd` 是否被正确传递并生效。
7. 权限请求、会话更新、取消和退出行为是否符合预期。

不要只依据命令成功启动就认定 ACP 集成完成。必须完成至少一次端到端任务，例如让 Agent 读取项目中的一个文件并解释其用途。

以后新增其他 CLI 时，**优先通过设置页 GUI 添加**，或手动编辑 `acp/acp.json`；不在 UI 中写 CLI 名称判断。若协议行为有差异，再在 `agent` 包下引入专门适配器。

## 8. 用户界面与交互

> **本章不是 UI 规格。** 本章只保留与 ACP/服务契约直接相关、且必须在服务层保证的 UI 约束（事件模型、取消与审批回执、分支切换的安全前置条件、文案资源化）。完整的界面结构、视觉、几何尺寸、组件状态、交互细节与 UI 验收见 **[UI_DESIGN.md](UI_DESIGN.md)**。
>
> 实现视觉基线为 `design/ui-prototype.html`：新 UI 必须按其对齐，偏差须逐条登记（UI_DESIGN.md §16）。本章与 UI_DESIGN.md 表述不一致时，以 UI_DESIGN.md 为准。

### 8.1 主窗口与双侧工具栏布局

采用左右分工明确的 IDE 工作台布局：**左侧负责工作区与 Agent 会话，右侧负责 Git 与其他开发工具，中央工作区保持持久**。左右两组工具栏和面板分别管理，既可同时展开，也可独立收起或调整宽度。

- **左侧工具栏与面板：** 在工作区文件树（Workspace）和 Agent Session 之间切换。工作区面板顶部为 Git 分支快捷切换条，下方为当前项目目录与文件树；Agent Session 面板显示会话列表、运行状态和新建会话入口。
- **右侧工具栏与面板：** 在 Git 状态和其他开发工具之间切换。Git 面板首期显示当前分支、工作区变更、暂存/未暂存文件；其他工具入口可逐步扩展终端、调试器、数据库等功能。
- **中央工作区：** 承载 Agent 对话、任务执行结果和后续代码编辑标签页。切换左右面板不得重建中央区域，不得丢失当前标签页、未提交输入、会话上下文或正在运行的任务。中央区域底部保留可折叠的「活动 / 输出 / 日志」面板。
- **独立状态：** 左右两侧分别维护激活工具、面板展开状态和面板宽度；一侧的切换不应强制改变另一侧状态。
- **布局实现：** 用本仓库已核实的 JavaFX 容器与分隔器；一维伸缩用 `FFlex`、换行用 `FWrapRow`、权重网格用 `FGrid`、面板分隔用 `FSplitter`。不得假定框架内置 IDE 工作台或图标渲染器。
- **滚动容器渲染：** 面板滚动统一使用 `FScrollPane`，它在皮肤创建 / 替换后关闭 `.viewport` 缓存；页签横向条与会话队列等原生 `ScrollPane` 也调用同一入口。`ScrollPaneSkin` 默认缓存整个视口，视口内任何小改动（行 hover、光标、追加一行）都会重建整张纹理；在核显与单通道内存机器上会拖慢 hover 和滚动。取舍与实测见 UI_DESIGN.md §4.3。
- **会话滚动位置。** 长会话在专用视口皮肤内统一确认行前缀高度、物化范围、节点位置和滚动条投影。滚轮、键盘和拖选按像素移动。拖动滑块按按下时的行坐标映射，测高后保持目标行和行内偏移。跟底由输入与明确的跳转控制。空态、小列表和自定义内容沿用原生皮肤。旧实现与诊断证据见 `HARD-BUGS.md` HB-093、HB-096、HB-097。

### 8.1.1 交互原则

1. 左右活动栏宽度统一 44 px（与主窗口 / 子窗口关闭按钮同宽，宽度真源为 token `-fx-fableui-title-button-width`），面板初始宽度建议 240–300 px；右侧面板初始宽度可按 Git/工具内容调整。**具体数值、默认开合与响应阈值以 UI_DESIGN.md §3.2 与 `design/ui-prototype.html` 为准**（原型取值：活动栏 44、图标 16 / 按钮盒 32、左面板 256、右面板 288、消息列 840、标题栏 40、状态栏 24、抽屉 200）。
2. 左侧活动项至少包含“工作区”和“Agent Session”；右侧活动项至少包含“Git”和可扩展的“其他工具”。设置入口可放在活动栏底部或标题栏中，但不得与工作区/Git 的职责混淆。
3. 点击活动栏图标只切换对应侧面板内容；再次点击当前图标可按统一规则收起该侧面板。左右两侧的开合相互独立。
4. 两侧面板都应支持拖动分隔线调整宽度。面板收起后，中央工作区自动扩展；窗口变窄时优先收起或压缩面板，不得压缩活动栏图标，也不得让中央工作区失去合理的最小宽度。
5. 选择 Agent Session 后，在中央工作区打开对应会话；选择文件时可在中央工作区打开文件标签页。Git 工具切换不应改变当前 Agent 会话。
6. 右侧“其他工具”采用可扩展的工具注册/路由设计，新增工具不应要求重写主窗口布局。
7. 标题栏项目名之后提供「Git 分支切换按钮」：显示当前分支名与脏状态标记，点击展开可搜索的分支列表并切换。该条只负责查看当前分支与切换操作，不承载变更文件列表、暂存或提交；上述能力由右侧 Git 面板负责。两侧共享同一 `GitService` 状态，任一侧操作后另一侧同步刷新。
8. 分支切换的安全约束：工作区存在未提交更改时，切换前必须弹出确认；Agent 任务运行中默认禁止切换，并提示用户先停止任务；切换失败（冲突、分支不存在、仓库忙）时保持当前分支并展示可读错误。2026-12-17 起脏工作区确认框提供「Stash and switch」（先 `git stash push --include-untracked` 再切换，失败时改动已安全留在 stash）；不提供自动提交。
8a. 变更文件操作均由 Git 面板文件行右键或分组标题动作触发（2026-12-17 起提供逐文件暂存）：**Stage / Unstage** 把选中文件加入 / 移出暂存区（分组标题提供全部 Stage / Unstage），只改索引、不改工作区，不弹确认；未解决的冲突文件不可直接 Stage / Unstage，必须走冲突横幅的 Accept Yours / Accept Theirs / Mark resolved（`GitService` 侧同样过滤冲突路径）。破坏性动作仍需二次确认（`FxDialog` danger 语气、列出待处理文件）：**Rollback** 把已跟踪文件退回 HEAD（`git restore --staged` 后 `git restore --worktree`，已暂存改动一并丢弃），**Delete file** 删除未跟踪文件。已暂存的新增文件在 HEAD 里没有版本，取消暂存后会变成未跟踪文件，因此 Rollback 对它额外删除，确认弹窗单独说明。`GitService` 侧强制校验路径必须落在仓库内，越界路径既不进 git 也不删除；执行期间沿用「Git 工具按钮全部禁用」的并发约束。提交只提交暂存区，不再隐式 `git add -A`；提交前检查暂存区非空、无未解决冲突、提交信息非空且不含非法控制字符（允许换行组成摘要 + 正文）、已暂存内容无空白错误，并检查 `user.name` / `user.email` 是否已配置（缺身份时给出明确提示，不代写配置）。提交区提供 **Amend last commit**（修改最近提交信息，可选并入当前暂存改动，确认后执行）与**撤销最近提交**（`reset --soft HEAD~1`，根提交用 `update-ref -d HEAD`，改动保留在暂存区，确认后执行）。仍不提供任意 git 命令透传。

8d. 工作区暂存（Stash）与标签（Tag）（2026-12-17 起提供，GIT_PLAN M2）：Stash 由 `GitService` 提供 `stashPush`（可选说明，`includeUntracked` 走 `--include-untracked`；未解决冲突时拒绝；没有可暂存改动时明确失败）、`listStashes`、`stashApply`、`stashPop`、`stashDrop`，全部共享同一仓库写锁；stash 引用只接受 `stash@{N}` 形态，越界或不存在直接拒绝；Drop 需危险确认，Apply / Pop 冲突时保留 stash 并展示可读错误。Tag 由 `GitService` 提供 `listTags`、`createTag`（轻量或附注，附注必须填信息；目标可为提交 hash 或本地 / 远程分支，先 `rev-parse` 解析成提交）、`deleteTag`、`pushTag`、`deleteRemoteTag`；tag 名校验同 ref 规则且不允许重名，删除本地 tag、推送 tag、删除远端 tag 均二次确认并展示目标与远端。`GitStatus` 在状态读取时尽力附带 stash 列表与本地 tag 列表，写操作后随工作区刷新更新界面。仍不提供任意 git 命令透传。
8e. 远端、upstream 与提交身份（2026-12-17 起提供，GIT_PLAN M3）：`GitService` 提供 `listRemoteDetails` / `addRemote` / `setRemoteUrl` / `renameRemote` / `removeRemote` 管理远端配置；`fetchRemote`、`pullFrom`、`pushTo`（可选 `setUpstream` 与 `forceWithLease`，后者只走 `--force-with-lease`，不提供裸 `--force`）、`setUpstream` 支持指定远端 / 分支同步与绑定上游。远端名、URL 与分支名沿用既有校验；不存在的远端 / 远端分支返回专用 key；删除远端、强制推送都必须危险确认并展示目标远端 / 分支。远端管理只改 remote 配置与跟踪引用，不改工作区。提交身份由 `readIdentity` / `saveIdentity` 读写，支持 Global 与仓库 Local 两级；设置页显示当前生效值，Local 仅在当前工作区是 Git 仓库时可编辑，空白表示清除该级配置。仍不提供任意 git 命令透传。
8f. 历史救援（2026-12-17 起提供，GIT_PLAN M4）：进行中操作统一由 `GitService.readMergeState` 识别 `MERGE_HEAD` / `REVERT_HEAD` / `CHERRY_PICK_HEAD`，返回操作类型（`MERGE` / `REVERT` / `CHERRY_PICK`）与未解决冲突文件；Git 面板横幅按类型切换标题、Continue 文案与 Abort，Cherry-pick 额外提供 Skip；`continueOperation` / `skipOperation` / `abortMerge` 统一受仓库写锁控制，Continue / Skip 使用 `-c core.editor=true` 避免阻塞。Revert 指定提交用 `git revert --no-edit <commit>` 生成反向提交，冲突留下 `REVERT_HEAD`；Cherry-pick 用 `git cherry-pick <hash...>` 按旧→新顺序执行多个提交，冲突留下 `CHERRY_PICK_HEAD`；Reset 当前分支到指定提交仅支持 Soft / Mixed / Hard，先解析成提交、拒绝在有进行中操作时执行；Hard 必须 danger 二次确认并列出会被丢弃的未提交改动。不提供 Reflog 查看或任意 ref 重置。

8g. Rebase / 分支比较 / 提交操作 / 忽略规则（2026-12-17 起提供，GIT_PLAN M5）：`MergeState.Operation` 增加 `REBASE`，`readMergeState` 通过 `rev-parse --git-path rebase-merge|rebase-apply` 检测；`rebase` 仅允许本地分支名或提交 hash（先校验并解析为完整 hash），要求工作区 clean、无进行中操作且 HEAD 非 detached，执行 `git -c core.editor=true rebase <target>`，冲突返回 `UI_GIT_REBASE_CONFLICT`；Continue / Skip / Abort 复用通用操作流程（`rebase --continue|--skip|--abort`）。分支比较 `compareBranches(base,target)` 返回 ahead / behind、两侧独有提交与两分支差异文件列表。提交行右键支持「从此提交创建分支（不切换）」「复制短 hash」「检出此提交（detached HEAD）」；detached 时 `currentBranch` 返回空串，面板显示「Detached HEAD」，检出前提示后续提交不属于任何分支。未跟踪文件右键「Add to .gitignore」只在仓库根 `.gitignore` 追加去重的根锚定模式，保留原有内容；更多菜单不再提供 `.gitignore` 编辑弹窗，仓库根 `.gitignore` 直接在主区域文件页签中编辑保存。

8h. 提交图搜索 / Reflog / 片段级操作（2026-12-17 起提供，GIT_PLAN M6）：提交图顶部筛选条支持按主题 / 作者 / hash 搜索当前已加载历史（纯客户端过滤），以及按路径过滤（`git log --all -- <path>` 后台重读，拒绝绝对路径与 `..`）。Reflog 对话框读取 `git reflog show` 最近 100 条记录，可在记录上创建分支或发起 Reset（复用既有 Reset 三模式与危险确认）。工作区 diff 页签行右键提供 hunk 级 Stage / Unstage / Discard：数据层按单文件 `git diff` / `git diff --cached` 拆出带文件头的 hunk patch，写入临时 patch 后分别用 `git apply --cached`、`git apply --cached --reverse`、`git apply --reverse` 应用到索引或工作区；Discard 必须先 danger 确认。提交内只读 diff 不启用 hunk 操作。
8i. 工作区文件树新建 / 复制 / 剪切 / 粘贴 / 重命名 / 删除（2026-12-21 起提供，2026-12-30 增加新建文件 / 文件夹）：文件树右键标题下先给 `New File…` / `New Folder…`，目录行目标为该目录、文件行为其父目录、空白处为工作区根；新建弹输入框实时校验名称并禁用非法确认，后台调用 `WorkspaceFileOps.create`（`WorkspaceService.createPath` 委托）用 `Files.createFile` / `Files.createDirectory` 落盘空文件或空文件夹，同名返回 `NAME_TAKEN` 不覆盖并给 error 通知，成功静默、展开目标目录、刷新并选中新条目。剪贴板由文件树自持一份**应用内状态**（相对路径 + 绝对路径 + `cut` 标志 + 是否已写入系统剪贴板），并**与操作系统剪贴板互通**：文件剪贴板统一经 `ClipboardFiles` 读写，优先走 AWT `DataFlavor.javaFileListFlavor`（Windows 下即原生 `CF_HDROP`，资源管理器 Ctrl+C / Ctrl+X 复制的文件可被读取，应用复制 / 剪切也能被资源管理器粘贴），AWT 不可用或读不到时退回 JavaFX `Clipboard`；复制 / 剪切时把条目的磁盘绝对路径写入系统剪贴板（可切到资源管理器直接粘贴）；系统剪贴板被外部内容替换或清空后，应用内剪贴板随之作废并取消剪切压暗；粘贴时优先沿用应用内相对路径与剪切标记（剪切即移动），应用内为空则读取系统剪贴板里的文件，按绝对路径复制进工作区（从资源管理器复制进来的文件 / 文件夹因此也能粘贴，重名同样自动编号；外部来源一律按复制处理）。已知限制：剪切写入系统剪贴板后，在资源管理器侧只表现为复制（JavaFX 无法写 Windows 的 `Preferred DropEffect`）；系统剪贴板不可用或无绝对路径时退化为纯应用内剪贴板。单次操作一项，文件与文件夹一视同仁。右键菜单在标题下固定提供 `Cut` / `Copy` / `Paste`（无可用来源时不显示 Paste）、`Rename…`（快捷键 `F2`）与 `Delete…`（快捷键 `Delete`），文件与目录都有；Paste 的落点：目录行 → 该目录，文件行 → 其父目录，空白处右键 → 工作区根；键盘 `Ctrl+C` / `Ctrl+X` / `Ctrl+V` / `F2` 与菜单同一套方法（行聚焦按该行条目、树容器聚焦按当前选中或工作区根）；单击空白区域或 `Esc` 清空当前选中态。剪切项在树里以 `:cut` 伪类压暗，粘贴成功后清空剪贴板（若曾同步则一并清空系统剪贴板），复制则保留可重复粘贴。文件系统写操作在数据层 `WorkspaceFileOps`（`WorkspaceService.copyPaths` / `movePaths` / `renamePath` / `deletePath` 委托），UI 只传路径与目标目录：复制 / 移动的源可以是工作区内相对路径或系统剪贴板来源的绝对路径，目标必须是工作区根内已存在目录；目录不能复制 / 移动到自身或其子目录（`INTO_SELF`）；目标重名时自动追加 ` (2)`、` (3)`… 编号（文件保留扩展名，点开头无扩展名的隐藏文件整体加编号），**不覆盖已有文件**；文件夹递归复制（不跟随符号链接），剪切用 `Files.move`（跨卷由 JDK 退化为复制后删除）。重命名只在原目录内改名（`Files.move` 到同目录新名，不移动），新名称走 `WorkspaceFileOps.isValidName`：拒绝空白、`.` / `..`、以点或空格结尾、含 `<>:"/\|?*` 或控制字符、Windows 保留设备名（CON / PRN / AUX / NUL / COM1-9 / LPT1-9，带扩展名同样拒绝）及超过 255 字符；与原名称完全相同视为无操作成功，目标已存在其它条目返回 `NAME_TAKEN`（不覆盖），仅大小写不同的改名允许；重命名对话框预填当前名称、实时校验并禁用不合法 / 同名的确认按钮，Enter 提交。全部源先校验再执行，失败返回 `WorkspaceFileOps.Error`（`INVALID_SOURCE` / `INVALID_TARGET` / `INTO_SELF` / `INVALID_NAME` / `NAME_TAKEN` / `IO_FAILED`）与已完成的路径，失败时 UI 映射为错误通知；复制 / 剪切 / 粘贴 / 重命名成功均静默，不弹应用内通知，只清空目录列举缓存、刷新工作区并在树中展开 / 选中新落盘的条目。删除经右键 `Delete…` 或聚焦树行的 `Delete`（无 Ctrl/Alt/Shift）触发，先弹 `FxDialog` 危险确认框（`MEDIUM`，`DANGER` 色调与危险确认按钮），正文按文件 / 文件夹区分并明确提示永久删除、不可撤销；确认后后台调用 `WorkspaceFileOps.delete`，校验源必须在工作区内、非工作区根且存在，用 `Files.walkFileTree` 递归删除（不跟随符号链接，只删链接本身），**不进入回收站**；成功后清空目录列举缓存并刷新文件树，关闭被删路径及其子路径下已打开的文件页签，若剪贴板指向被删路径或其子路径则清空剪贴板，且不弹应用内通知；失败仅弹 error 通知（`INVALID_SOURCE` / `IO_FAILED`）。不提供覆盖确认与撤销。

8b. Git 面板可打开**只读 diff 页签**（2026-12-04）：数据由 `GitService.readDiff` 提供，命令固定为 `git -c core.quotePath=false diff --no-color --no-ext-diff --unified=3 HEAD -- <path>`，即**工作区（含已暂存）相对 HEAD**，不暴露三态切换。仓库还没有任何提交（HEAD 不存在）时降级为 `--cached` 与工作区两段拼接；未跟踪文件由 UI 侧读文件后合成「全部新增」（`DiffText.addedFile`），保证渲染只有一条路径。单文件 diff 超时 10s、文本上限 40 万字符（按行截断并标记）、二进制只返回标记。解析交给纯函数 `DiffText.parse`（hunk / 上下文 / 增删 / 无换行标记 + 双行号），UI 只按行类型上色。diff 为只读：不 stage、不 stash、不写工作区；正文可拖选复制，行号与 `+`/`-` 标记不进入选区，拖选时钉住已物化行避免虚拟化回收打断选区（文件页签同理）。

8c. 提交历史与会话式详情（2026-12-14）：`GitService.readHistory` 跑 `git -c core.quotePath=false log --all --date-order -n <cap> -z --pretty=format:…`（字段 0x1F、记录 0x00、超时 10s），`GitHistory.parse` 容错解析，`CommitGraph.layout` 是纯函数布局，UI 不解析 `--graph` 的 ASCII 图。`GitService.readCommitDetail` 用三条命令拼一份详情：`show -s --format=%B` 取正文，`show --format= --name-status -M` 取状态，`show --format= --numstat -M` 取 ± 行数——**`--name-status` 与 `--numstat` 不能写在同一条命令里**（后写的覆盖前一个），因此分两次跑再按输出下标对齐；重命名 / 复制取新路径（numstat 里是 `old => new`，拼不出同一个键），二进制行数是 `-`（记 -1 并隐藏计数），文件数上限 400。`GitService.readCommitDiff` 跑 `show --no-color --no-ext-diff --unified=3 --format= <hash> -- <path>`，与工作区 diff 共用二进制识别与 40 万字符截断。凡把用户提供的 hash 拼进 argv 前先过 `[0-9a-fA-F]{4,40}` 白名单，防止 `--output=…` 之类的「引用」被 git 当成选项。提交内 diff 页签 id 为 `commit:<hash>:<path>`，内容不可变，因此不参与 Git 刷新重读。

9. 中央工作区使用独立的标签页/会话状态管理。切换 Agent Session、工作区、Git 或其他工具时，不得清空正在编辑的输入、关闭中央标签页、意外切换工作目录，或把消息发送到错误的会话。
10. 窄窗口下优先收起或压缩两侧内容面板；活动栏图标本身保持可点击，中央工作区保留合理最小宽度。若空间不足，应允许独立隐藏一侧或两侧面板。
11. 中央工作区底部日志面板高度可折叠，展开时不应挤压中央对话至不可用；面板内容来自内存环形缓冲，不阻塞 UI。
12. 标题栏空间不足以容纳完整分支名时，分支按钮保持可点击，分支名从中间省略，悬停显示全名。
13. 分支切换成功后，中央会话区插入一条应用层系统提示（如「Switched to branch feature/x」），不发送给 Agent，便于用户回溯上下文变化。
14. 所有用户可见文案（按钮、标签、tooltip、placeholder、错误摘要、系统提示、空状态）必须通过 `I18n` 获取；不得在 UI 代码中直接写英文字面量。
15. 布局必须适应英文文本长度：按钮和标签预留弹性宽度，长文本使用省略号 + tooltip，不得为「恰好放下某段英文」而写死像素。
16. 字体统一走 `FontCatalog`：正文 / 代码字体族与字号可配置，默认使用系统 UI 字体 + 随包 `JetBrains Mono`（等宽）；不在页面里硬编码物理字体名，保留 CJK 回退链。

### 8.2 消息模型

应用层应将 ACP 事件转换为统一 UI 事件，例如：

- `TextDelta`
- `MessageCompleted`
- `ToolStarted`
- `ToolProgress`
- `ToolCompleted`
- `PermissionRequested`
- `SessionStateChanged`
- `AgentError`
- `ProcessExited`

这些是应用内部事件，不是 ACP 官方消息名。事件应在后台线程解析，再安全地派发到 JavaFX Application Thread。

Git 相关应用层事件独立定义，不与 ACP 事件混用，例如：`GitStatusRefreshed`、`GitBranchChanged`、`GitOperationBlocked`、`GitOperationFailed`。

系统提示事件（如分支切换成功）携带 message key 与参数，由 UI 层负责本地化渲染，不把已格式化文本写入事件对象。

会话文本选区属于 UI 层能力，不进入消息模型：`FTextSelection`（fableui）在会话视图根节点上按场景图顺序收集已布局的 `Text` 与 `Label` 文本，维护一份跨组件的 `anchor / focus` 字符偏移；高亮由每个文本宿主 `Pane` 里一张不参与布局的离屏画布绘制在文字下方，颜色取主题选区 token，不修改文字填充；`TextFlow` 的行盒含行内代码等深下降字体时会被撑高，高亮按正文主字体的行高截断，避免文字在蓝底里偏上（见 HB-069）。复制把选区按视觉行拼接为纯文本（同段直接拼接、同行标签补空格、跨行补换行），装饰性界面文字通过 `f-selection-ignore` 标记排除。流式更新只调用 `refresh()` 重算高亮，不清选区；会话重建由视图显式清除。应用层只提供「追加到输入框」回调，不把输入器状态放入选区控制器。

**输入框右键菜单（2026-12-14）：** 所有 `TextInputControl` 的原生 `ContextMenu`（皮肤自建、系统外观、每个输入框各弹一个）统一替换为 `FTextInputMenu`：`FTextField` / `FTextArea` 构造时安装一个 `CONTEXT_MENU_REQUESTED` 事件过滤器并消费事件，皮肤的处理函数注册在冒泡阶段，收不到事件就不再弹原生菜单。菜单本身是共享的 `FPopover`（同一时刻只挂一处），五项固定为复制 / 粘贴 / 撤销 / 全选 / 删除，文案走 `FxStrings`（`action.copy` / `action.paste` / `action.undo` / `action.select_all` / `action.delete`），快捷键提示按平台显示 `Ctrl+C` / `⌘C`。可用性按控件状态评估：复制 / 删除要求有选区，粘贴要求可编辑且剪贴板有文本，撤销 / 全选要求可编辑且文本非空；不可用的行置灰而不隐藏，菜单高度保持稳定。JavaFX 输入框获得焦点时会把整段文字全选（失焦 → 点菜单行 → 再聚焦会把结果选区毁掉），所以聚焦前后都原样写回 anchor / caret。

**文件树拖到输入器（2026-12-14）：** 附件落点本来就有：`SessionPane.configureDropTarget` 在输入器外层 `StackPane` 上装 `DRAG_OVER` / `DRAG_EXITED` / `DRAG_DROPPED` 过滤器，只认 `Dragboard.hasFiles()`，落下后把 `getFiles()` 转成 `Path` 走 `addPaths`（与右键「Add to current conversation」同一条 `attachFiles` 校验链：目录拒绝、去重、图片分流、数量上限）。缺的只是拖的来源：`FFileTree` 的文件行现在挂 `setOnDragDetected`，以 `TransferMode.COPY` 发起拖拽，`ClipboardContent` 同时 `putFiles`（附件落点靠它）与 `putString`（落到普通输入框是一段路径），并给一个透明底的行快照当拖拽影像。树里存的是相对工作区根的路径，因此新增 `setPathResolver`，由 `Workbench` 注入 `resolveWorkspacePath` 把相对路径落到磁盘绝对路径；解析失败（无工作区、路径非法）就不发起拖拽，不拿一个错的路径去喂附件链路。目录行不启拖：目录不是附件。

**文件 / diff 页签的横向滚动（2026-12-14）：** 代码预览与 diff 预览原来都是 `FScrollPane.of(null).verticalOnly().fitToWidth(true)`：横条被 `HbarPolicy.NEVER` 关掉，`fitToWidth` 又把内容宽度按视口写死，长行的行尾只能被视口右边界裁掉。现在两处都改成 `bothDirections()` + `fitToWidth(false)`（`FScrollPane` 新增的组合方法，两个方向都是 `AS_NEEDED`）：内容保留自己的宽度，宽于视口出横条，窄于视口仍撑满。内容宽度由 `CodeLinesView.computePrefWidth` / `DiffLinesView.computePrefWidth` 给出：`max(行号列 + 最宽一行, 视口宽)`，其中「最宽一行」不逐行测量——`LineWidths` 先按显示列宽（Tab 记 4 列、CJK 记 2 列）挑出 8 个候选行，再用真实字体精确量一次，大文件也只量固定次数。测量放在 `computePrefWidth` 而不是 `layoutChildren`：`ScrollPaneSkin` 把内容宿主 `viewContent` 设为 unmanaged，`Parent.requestParentLayout` 在父节点 `performingLayout` 时直接丢弃请求（javafx-graphics 27 源码 `!p.performingLayout || forceParentLayout`），布局期间补的 `requestLayout()` 到不了皮肤，第一次布局量晚就再也不会重排；放在 prefWidth 查询里，同一趟布局就能拿到正确宽度。字体取隐藏探针（`.fx-code-measure` / `.fx-diff-measure`，不可见 + `managed=false` + `f-selection-ignore`）的 CSS 结果，探针挂在视图里所以 CSS 在首帧布局前就已应用；探针刻意不用 `.fx-code-line-text` / `.fx-diff-text` 类，否则按这些类做的 `lookupAll`（选区拖拽、复制）会把探针算成一个可见行。

**页签横向溢出（2026-12-14）：** `FTabBar` 的页签条一直在 `ScrollPane` 里横向滚动，但滚动条被隐藏（`HbarPolicy.NEVER`），溢出后用户除了滚轮没有任何可见入口。现在在页签视口两端各放一个 26px 宽、整栏高的 `FButton`（`IconPaths` 画 24 栅格 chevron，`managed=false`、绝对定位、压在页签上不占常驻宽度），`updateOverflow()` 只在「内容宽 > 视口宽」且该方向还有被裁掉的页签时显示对应箭头（左：`hvalue > 0`；右：`hvalue < 1`），点一次按 `0.85 × 视口` 推进 `hvalue`。触发源是 `hvalue`、`viewportBounds`、`strip` 宽度三个属性加 `layoutChildren` 末尾，不需要轮询；页签重新装得下时两个箭头一起消失，不会留下永久占位的假按钮。滚轮处理补上触控板横向增量（取 `deltaX` / `deltaY` 中绝对值大的那个），竖向滚轮仍映射为横向。

**文本文件编辑与保存（2026-12-23）：** 文件页签在满足「正常编辑会话（非预览场景）、非图片、非二进制且未截断」时可编辑；图片 / 二进制 / 截断预览继续只读，并在状态栏显示只读标记。`CodeLinesView` 自持编辑状态：点击放置光标（虚拟化窗口内按行 / 列换算像素，超长折行行按视觉段定位）、方向键 / Home / End / PageUp / PageDown、Enter 换行、Tab 插入两个空格、Backspace / Delete、Ctrl/Cmd+V 粘贴、Ctrl/Cmd+Z 撤销、Ctrl/Cmd+Shift+Z 或 Ctrl/Cmd+Y 重做（撤销栈上限 200）；IME 提交字符与普通字符输入走同一编辑入口。每次修改前压入行数组快照与光标位置，正文回到载入 / 保存基线时脏标记自动清除；`Ctrl/Cmd+S` 触发保存（不可编辑时也消费按键但不写盘）。保存由 `Workbench.saveFileTab` 在后台线程调用 `WorkspaceService.saveTextFile(root, relativePath, content, encoding)`：按读取时识别出的编码写回（UTF-8 BOM / UTF-16 LE / UTF-16 BE 保留 BOM，GBK 用 GB18030 编码，其余 UTF-8），沿用原文件的换行风格（CRLF / LF）与末尾换行。保存成功后 `markSaved` 更新基线、页签标题去掉 `*`、刷新工作区并重算状态栏；**页签有未保存改动（标题带 ` *`）时，磁盘扫描与 Git 刷新带来的重读一律跳过**，避免覆盖用户编辑。保存失败当前只保留脏状态，不弹通知、不自动重试；关闭脏页签不弹确认（已知限制，当前无未保存更改保护）。`WorkspaceService.saveTextFile` 只接受工作区内的普通文件，先经 `resolveRegularFile` 校验路径在工作区内且存在。

**输入队列（2026-11-26）：** 运行 / 等待审批 / 等待提问时输入器仍可编辑，提交的 `ComposerPayload` 进入 `SessionController` 内的内存队列（`ComposerQueue`，上限 10 条，先进先出），不写消息流、不写 `session` 快照、不持久化。当前回合正常结束后自动发送队首；Stop 与失败只暂停并保留队列，用户点 `Send queue` 或手动发送一条新消息成功后恢复。自动发送前重新校验文件引用，失效时把该条留在队首并暂停，不自动重试。视图只接收队列展示快照（id / 单行摘要 / 附件数），删除与「取回输入框编辑」都按 id 回传控制器，不依赖文本内容。

**文件树紧凑目录链（2026-12-24）：** 文件树在顶层目录以下把「连续的单子目录链」合并成一行显示（如 `src/main/java` 一行），折叠时只占一行且不展示末端子项；顶层目录保持独立显示不参与合并。合并行以链尾真实目录为交互目标（选中 / 展开 / 右键 / 拖拽 / 路径解析都指向链尾），链中间目录也映射到同一行（`rowByItem` 指向同一 `RowView`）；选中态若落在链中间会自动上移到链尾。懒加载补出单子目录后，若链首已展开则自动打开整条链。`allCollapsed()` 与可见行差量刷新（`sameDisplayRow`）都按整条目录链比对，仅改链成员但目标与深度不变时也要重建该行。

### 8.3 取消与审批

- “停止”按钮只在任务运行时启用。
- 如果 Agent 支持协议级取消，优先使用对应能力。
- 如果协议级取消不可用，提示用户并提供安全的进程终止后备方案。
- 权限请求应在对话流内就地呈现请求内容、目标资源和可选操作，不覆盖会话；长内容在审批块内滚动。
- 用户批准、拒绝或取消后，必须向 Agent 返回协议规定的响应。
- Cancel（cancelled）与 Reject（协议 reject option）语义不同，必须分别呈现；不得把关闭或收起审批块等同于拒绝。
- 等待审批期间，在会话头、页签与底部活动行显示等待状态，状态栏不重复；审批块不得抢占输入焦点或强制改变滚动位置。
- 底部活动行固定占 20px 行高：READY / FAILED 时只隐藏文本、停止扫光，保留节点与 managed 状态；不得在会话结束时摘除，避免滚动内容高度回缩导致视口跳动。只有切空态或重建历史时才整体让位。
- 每次权限请求与用户决定都必须写入审计日志（见 10.7）。
- 权限审批块中 FableCode 自带的按钮、说明与提示走 i18n；Agent 提供的请求内容与命令原文不翻译。

**提问（question 工具 / ACP elicitation）：** 与权限审批是不同的往返——Agent 不是请求执行权限，而是向用户收集字段答案。客户端在 `initialize` 的 `clientCapabilities` 声明 `elicitation.form={}`（ACP SDK 1.6.0 起 `form` 是对象类型，空对象表示支持，布尔 `true` 会被反序列化成未声明，见 HB-061）；Agent 随后以 JSON-RPC request `elicitation/create`（`mode=form`、`sessionId`、`message`、`requestedSchema`，可选 `toolCallId`）提问。服务层把 schema 的 `properties` 转成 UI 无关字段（单选 `oneOf[].const/title/description`、多选 `items.anyOf` 与 `minItems`、自定义答案派生键 `<key>_custom`），以 `Event.QuestionAsked` 事件交给 UI，并阻塞等待 `answerQuestion` / `cancelQuestion`。**`required` 是 JSON Schema 根节点的数组（`required: [key, ...]`），不是字段上的布尔值**；解析时两者都兼容，但根节点为准。提交时回传 `{"action":"accept","content":{...}}`，取消时回传非 accept 动作让 Agent 取消 ask；会话取消、服务关闭、回合终止都要唤醒等待者，不能让提问线程永久阻塞。自定义答案以 `<key>_custom` 与字段答案**同时**回传：OpenCode 对单选会用自定义文本覆盖选项、对多选把自定义文本追加到数组，只发一个会静默丢答案。无选项的自由文本字段**没有** `_custom` 派生键，答案必须直接写到字段键 `key`；只有「有选项 + 允许自定义」的字段才使用 `<key>_custom`。首期 UI 支持 `string` 与多选（`array`）字段；`number` / `integer` / `boolean` 暂按自由文本展示并原样回传字符串，不作为标准能力承诺。提问字段文案是 Agent 原文，不翻译；应用自带的标题、按钮与提示走 i18n。请求级活动用 `WAITING_QUESTION`（与 `WAITING_APPROVAL` 分列），会话列表、页签与底部活动行统一文案。

**多 Agent 提问适配（QuestionCodec）：** 不同 Agent 的 question 报文形状不同，统一由 `com.fablecode.acp.QuestionCodec` 策略接口收敛：`OpenCodeQuestionCodec` 解析 `elicitation/create` 的 JSON Schema；`CodeBuddyQuestionCodec` 解析 `AskUserQuestion` 的 `toolCall.rawInput.questions[]`（`question` / `header` / `options[].label|description` / `multiSelect`）。服务层按报文形状选策略（`QuestionCodec.forPayload`），把字段转成统一的 `QuestionField` 交给 UI，UI 不感知 Agent 差异。CodeBuddy 的 `AskUserQuestion` 借 `session/request_permission` 到达，识别依据是 `toolCall._meta["codebuddy.ai/toolName"]=="AskUserQuestion"`（或 `rawInput.questions` 形状）；它走 `QuestionView` 而非审批块。答案**不能**靠 permission 的 `optionId` 回传（Agent 只认 allow / reject / allowAll / reject_and_exit_plan，其余按 deny 处理）：**必须先**发扩展 JSON-RPC request `_codebuddy.ai/resolveInterruption`（`params: {sessionId, toolCallId, decision:"allow"|"deny", answers:{问题原文: 文案或文案数组}}`），**再**回 `session/request_permission` 的 allow / reject。CodeBuddy 在 `resolveInterruption` 里同时完成 `doneAsk(answers)` 与 approval；若先回 permission，它会立即清空 interruption，随后到达的 answers 会因「No active interruption」被丢弃（见 HB-062）。识别还要兼容 Code Mode 包装：外层 `toolCall._meta.toolName` 可能是 `DeferExecuteTool`，真工具名在 `toolCall.rawInput.toolName`，questions 在 `rawInput.params.questions`。**CodeBuddy 默认延迟加载交互工具并包成 `DeferExecuteTool`，其 `handleResolveInterruption` 只按 `rawItem.name === "AskUserQuestion"` 决定 `doneAsk(answers)`，包装名下答案会被丢弃（HB-063）；FableCode 启动 CodeBuddy 时默认注入 `CODEBUDDY_DEFER_TOOL_LOADING=false`（用户可在 profile.env 覆盖），让提问工具以本名直接调用。**该扩展方法是厂商私有协议，识别失败时必须回退到常规审批块，不得误吞权限请求。

### 8.4 分支快捷切换

**位置与结构：** 标题栏项目名之后，与项目按钮同一行，高度 28 px。左起依次为 `git-branch` 图标、当前分支名、脏状态标记（有未提交更改时显示 `*`）、右对齐的 `chevron-down` 图标。分支名过长时从中间省略，悬停显示全名。

**交互：**

1. 点击展开分支列表浮层：顶部为搜索输入框，下方为本地分支列表，当前分支高亮；列出远程分支属于后续阶段。
2. 选择分支后按 8.1.1 第 8 条执行检查，通过后调用 `GitService.switchBranch`。
3. 切换成功后：刷新工作区文件树、同步右侧 Git 面板、记录审计日志；若中央工作区打开了文件标签页，仅提示文件可能已变化，不自动重载（后续阶段再评估）。
4. 切换失败：保持当前分支，按钮进入 danger 态并以 tooltip 给摘要，选择浮层底部追加警告行，完整信息写入日志。
5. 非 Git 仓库或 Git 命令不可用时，整个分支按钮隐藏，不占标题栏空间。
6. 快速连续点击或重复选择同一分支时，需去重并禁止并发切换请求。

**与 Agent 会话的关系：** 分支切换不改变 ACP 会话本身，但会改变 Agent 后续看到的工作目录内容。因此任务运行中禁止切换（见 8.1.1 第 8 条），并在切换成功后向中央会话区插入一条系统提示，便于用户回溯上下文变化。该提示属于应用层事件，不发送给 Agent。

**与右侧 Git 面板的关系：** 右侧 Git 面板负责变更文件列表、暂存状态和后续提交入口；标题栏分支按钮只负责当前分支展示与切换。两者不各自维护状态，统一由 `GitService` 提供并广播变更。

### 8.5 国际化与文案规范

- **文案来源：** 所有 FableCode 自带用户可见文案来自 `resources/i18n/messages_en.properties`（第 1 版）；不得在代码中写死。
- **获取方式：** 统一通过 `I18n.get(key, args...)`；UI 组件在创建时或 locale 变化时设置文本。
- **占位符：** 使用 `MessageFormat`，参数从右到左编号 `{0}`、`{1}`；不得用字符串拼接构造句子。
- **系统提示：** 事件携带 key 与参数，由 UI 渲染；日志只记录 key 与参数，不记录已翻译文本。
- **错误摘要：** 用户可见错误使用资源化摘要 + 可选技术细节；技术细节（异常类名、错误码、原始 stderr）保持原文。
- **空状态与占位符：** 空列表、空搜索、加载中等状态文案同样走 i18n，不得留空或写死。
- **tooltip 与可访问性文本：** 图标按钮的 tooltip、`AccessibleName`、`AccessibleDescription` 均需资源化。
- **禁止事项：** 不得在资源文件中拼接 HTML；不得把多个句子合并为一个 key；不得在 UI 代码中用三元表达式选择英文文案。
- **布局检查：** 新增文案后需在 100%、125%、150% 缩放下检查是否截断；长文案优先改短，其次用省略号 + tooltip。
- **Agent 内容：** Agent 返回的文本、代码、命令、文件路径、分支名原样展示，不翻译；如需在展示层加前缀，前缀本身走 i18n。

### 8.6 Agent 配置管理界面

**入口：** 设置 → Agent 配置。

**布局：**

```text
┌─ Agent 配置 ────────────────────────────────────────────────┐
│ 配置文件：<应用根目录>/acp/acp.json          [打开] [重新加载] │
│ 来源：User file（无内置默认；无文件时列表为空）             │
│ [!] 只读模式：目录不可写，编辑已禁用（仅提示，不阻断启动）      │
│                                                             │
│ ┌─────────────────────────────────────────────────────────┐ │
│ │ ID        Name        Command          Default  Enabled │ │
│ │ opencode  OpenCode    opencode acp     ●        [x]     │ │
│ │ qwen      Qwen Code   qwen --acp                [ ]     │ │
│ └─────────────────────────────────────────────────────────┘ │
│ [添加] [编辑] [删除] [设为默认] [检查命令]                    │
└─────────────────────────────────────────────────────────────┘
```

**交互：**

1. **列表：** 显示 id、displayName、command + args 摘要、是否默认、是否启用、来源（user；无内置模板，文件缺失/非法时列表为空）。每行 `enabled` 开关可直接切换，切换后立即进入「未保存」状态。
2. **添加/编辑：** 弹出 `AgentEditDialog`，字段包括 id、displayName、command、args（每行一个参数）、env（键值表格）、enabled。底部提供「检查命令」按钮，只做可执行性探测，不发起 ACP 握手。
3. **删除：** 若删除的是当前默认或 `activeAgent` 引用项，先提示，并说明保存后将回退到 `defaultAgent` 或第一个 enabled 条目。
4. **设为默认：** 更新 `defaultAgent`；同一时刻仅一个默认。
5. **保存：** 一次性提交所有未保存变更；采用原子写入并生成 `.bak`。保存成功后更新内存配置，运行中会话不受影响，新建会话使用新配置。
6. **重新加载：** 放弃未保存变更，重新读取磁盘文件；用于响应用户手动编辑。
7. **外部修改检测：** 保存前比较磁盘文件 mtime；若与上次读取时不一致，弹出「文件已被外部修改」对话框，提供「覆盖」「重新加载」「取消」三个选项，默认「取消」。
8. **只读模式：** 探测 `acp/` 目录与 `acp.json` 可写性；不可写时禁用添加/编辑/删除/保存按钮，顶部显示原因，「打开配置文件」降级为「复制路径」。只读模式不影响启动与加载。
9. **首次保存：** 首次运行已由 `ensureAppRoot()` 建好 `acp/` 等空目录；若 `acp.json` 不存在，将当前列表（用户在设置页添加的条目）整体落盘。
10. **空状态：** 列表为空或全部禁用时，Agent Session 面板显示「未启用任何 Agent，请前往设置」并可跳转。

**校验规则（`AcpConfigValidator`）：**

| 字段 | 规则 |
|---|---|
| `id` | 非空，`^[a-z0-9][a-z0-9_-]{0,63}$`，全局唯一 |
| `displayName` | 可选，最长 64 字符；为空时回退 `id` |
| `command` | 非空；允许含空格的绝对路径；相对名不含路径分隔符 |
| `args` | 字符串数组；单个元素最长 512 字符；不接受 `null` 元素 |
| `env` | 键名符合环境变量命名；值最长 2048 字符 |
| `enabled` | 布尔，默认 `true` |
| `defaultAgent` | 必须是存在的 `id`；否则回退第一个 enabled 条目 |

校验失败时在对应字段就地提示，不关闭弹窗；服务层在保存前再次校验，防止绕过 GUI 的调用。

**错误与提示：**

- 保存失败（磁盘满、权限、被占用）：保留未保存状态，显示可读错误，完整信息写入日志。
- `acp.json` 解析失败：列表为空，顶部提示解析错误与文件路径，提供「打开配置文件」。
- 命令不可执行：「检查命令」返回失败原因，仅提示，不阻止保存。

**i18n：** 界面文案全部走 `I18nKeys`，新增 key 见 17.3 命名规则，例如 `settings.agent_config.title`、`settings.agent_config.add`、`settings.agent_config.readonly`、`settings.agent_config.external_changed`。

### 8.7 通知与桌面提醒

- 应用内通知由应用层 `com.fablecode.ui.notify.FNoticeCenter` / `FNotice` 统一承载（2026-12-21 从 `fableui` 迁入 `app`，样式位于应用 `components.css`），固定出现在主窗口右下角，堆叠、可手动关闭、按语义档位自动消失；不覆盖输入器、不抢焦点、不使用模态。
- 首批自动接入：回合完成、等待审批、等待提问、回合失败、Git 操作成功 / 失败。审批与提问仍同时在对话流内就地呈现，通知只做「需要用户注意」的提醒，不替代原块。
- 桌面提醒使用 JDK AWT `SystemTray` + `TrayIcon.displayMessage`，不引入新依赖；只在主窗口最小化或失焦时触发，避免用户正看着应用时重复打扰。系统不支持托盘或通知被系统关闭时静默降级，应用内通知仍照常显示。
- 文案全部走 `I18nKeys`；桌面气泡标题与正文复用同一份本地化结果。错误通知同样自动消失（停留 8 秒）。
- 托盘图标常驻时点击图标 / 系统气泡回窗；右键菜单不再用 AWT 原生 `PopupMenu`（无法换肤），改由 `TrayMenu` 绘制独立透明 JavaFX 窗口，复用主窗口样式表与 `FPopover` / `PopoverItem`（暗色卡片、圆角、阴影、悬停高亮），无标题行、无菜单图标，只含 Show / Exit 两项文字；按指针位置在左上方弹出并夹取到当前显示器可视区域，Esc、失焦或选中后收起。
- 通知与托盘组件归应用层所有：直接使用 `com.fablecode.i18n` 文案与 `com.fablecode.ui.components.FIcon`，桌面能力由同包 `DesktopNotifier` 注入；`fableui` 不再提供通知组件。

## 9. 配置与便携数据

建议目录结构：

```text
FableCode/
├── FableCode.exe
├── acp/
│   └── acp.json                  # Agent 启动配置（GUI 可读写，手动编辑兼容）
├── app/
│   └── FableCode.jar
├── runtime/
├── data/
│   ├── settings.json             # 用户偏好（activeAgent、ui、git、logging）
│   ├── key_set.json               # 用户键位映射（version 1；缺失 / 非法回退内置默认）
│   ├── recent-workspaces.json
│   ├── sessions/                 # 本地对话快照（<16 位 sha256 前缀>.json）
│   └── logs/
│       ├── app-2026-10-25.log
│       ├── acp-2026-10-25.log
│       ├── agent-stderr-2026-10-25.log
│       ├── process-2026-10-25.log
│       ├── git-2026-10-25.log
│       └── error.log
└── README.txt
```

具体目录由 `jpackage --type app-image` 生成后再核对，不要假设它必然与示例完全一致。应用根目录默认是 `~/.fablecode`（`user.home` + `.fablecode`），exe 与开发运行一致；只有打包时显式加 `-ImageLocalData` 才注入 `-Dfablecode.home=$ROOTDIR`，把数据固定在映像目录内。首次运行在应用根目录下只创建 `acp/`、`data/`、`data/logs/`、`data/sessions/` 空目录。若目录不可写，应给出明确错误并允许用户选择其他数据目录。日志目录随 `data` 目录定位，规则见 10.6。仓库内现存的 `acp/`、`data/` 仅为迁移来源备份（gitignored），程序不再读取。

### 9.1 `acp/acp.json`（Agent 启动配置）

位置：应用根目录下的 `acp/` 子目录，即 `<应用根目录>/acp/acp.json`；应用根目录默认 `~/.fablecode`，可被 `-Dfablecode.home` 覆盖。**GUI 可读写，手动编辑兼容；程序不再内置任何 Agent 配置，`acp.json` 缺失或非法时列表为空、只记 WARN、不报错、不写盘；首次运行只创建 `acp/`、`data/`、`data/logs/`、`data/sessions/` 空目录，GUI 首次保存时才写 `acp.json`。**

Agent 条目是**按 `transport` 判别的联合体**，不是「命令三元组」：本机 CLI 与远程 HTTP 服务各有自己的字段集（ADR-018）。`version` 为 `2` 时写出完整字段；读取 `version=1`（只有 `command`/`args`/`env`）时按 `transport=stdio`、`protocol=acp` 推断，旧文件无需改动即可继续使用。

本机 CLI（`transport=stdio`）：

```json
{
  "version": 2,
  "defaultAgent": "opencode",
  "agents": [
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
  ]
}
```

HTTP 服务（`transport=http`，无子进程）：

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

公共字段：

| 字段 | 必填 | 说明 |
|---|---|---|
| `version` | 是 | 配置格式版本；`2` 为当前，`1` 仍可读（按 stdio+acp 推断） |
| `defaultAgent` | 否 | 默认选中的 Agent `id`；缺失时取第一个 `enabled=true` 的条目 |
| `agents[].id` | 是 | 唯一标识，供 `settings.json` 的 `activeAgent` 引用；`^[a-z0-9][a-z0-9_-]{0,63}$` |
| `agents[].displayName` | 否 | UI 显示名；缺失时回退 `id` |
| `agents[].enabled` | 否 | 默认 `true`；`false` 时不在 UI 中展示 |
| `agents[].transport` | 是 | `stdio`（本机子进程）/ `http`（远程服务）；`ws` 预留 |
| `agents[].protocol` | 是 | 响应格式（wire format）。`transport=stdio` 时：`acp`；`transport=http` 时：`openai-chat`（Chat Completions）/ `openai-responses`（Responses API）/ `anthropic-messages`（Claude Messages）。未知值在加载期报错，不静默回退 |

`transport=stdio` 专属：

| 字段 | 必填 | 说明 |
|---|---|---|
| `command` | 是 | 可执行文件名或绝对路径 |
| `args` | 否 | 启动参数数组，原样传递 |
| `env` | 否 | 追加环境变量；**不得存放密钥**，敏感值从外部注入 |

`transport=http` 专属：

| 字段 | 必填 | 说明 |
|---|---|---|
| `baseUrl` | 是 | 服务基址（含版本段，如 `/v1`）；必须是 `http`/`https` 绝对 URL |
| `model` | 否 | 模型标识，随请求发送；缺失时用服务端默认 |
| `headers` | 否 | 追加请求头；**不得存放密钥** |
| `auth` | 否 | `{ "type": "bearer"\|"header"\|"none", "envVar": "VAR_NAME" }`；**只存环境变量名，不存密钥值**，运行时读取并注入 |

**协议能力差异必须显式表达**：适配器声明 `capabilities`（`permissions` / `cancel` / `toolUse` / `streaming`）。ACP 有原生权限请求，OpenAI 兼容没有——后者靠会话级「权限档位」（[UI_DESIGN.md](UI_DESIGN.md) §7.3）承担门禁。UI 依能力决定是否展示审批块、Stop 与工具活动行，**不支持的不画假控件**。

#### 三种 HTTP 响应格式的差异（`transport=http`）

`protocol` 指的是**响应格式（wire format）**，不是「服务商名字」。三者请求体与流式事件形状互不相同，适配器必须各自实现，不能靠一个「OpenAI 兼容」覆盖：

| `protocol` | 服务商 | 端点 | 认证 | 请求体关键字段 | 流式响应 |
|---|---|---|---|---|---|
| `openai-chat` | OpenAI / 兼容网关（vLLM、Ollama、DeepSeek…） | `POST {baseUrl}/chat/completions` | `Authorization: Bearer <key>` | `model`、`messages[]`（`role`+`content`，system 为一条 message）、`stream` | SSE，每帧 `choices[0].delta.content`；结束帧 `data: [DONE]` |
| `openai-responses` | OpenAI Responses API | `POST {baseUrl}/responses` | `Authorization: Bearer <key>` | `model`、`input[]`（内容块数组）、`instructions`（系统提示，独立字段）、`stream` | SSE，**语义化事件流**：帧带 `event:` 名，文本增量在 `response.output_text.delta`，结束于 `response.completed` |
| `anthropic-messages` | Anthropic Claude | `POST {baseUrl}/messages` | `x-api-key: <key>` + **必需** `anthropic-version: 2023-06-01` | `model`、`max_tokens`（**必填**）、`system`（系统提示，**独立顶层字段，不是 message**）、`messages[]`（仅 user/assistant）、`stream` | SSE，**命名事件**：`content_block_delta` 的 `delta.text`；结束于 `message_stop` |

三处最容易接错的地方，写在这里避免重复踩：

1. **系统提示的位置三种都不同**：`openai-chat` 是 `messages[]` 里一条 `role: "system"`；`openai-responses` 是顶层 `instructions`；`anthropic-messages` 是顶层 `system` 字符串（不接受 system role 的 message）。
2. **`anthropic-messages` 的 `max_tokens` 必填**，缺了直接 400；另外两家可选。
3. **`anthropic-messages` 必须自带 `anthropic-version` 头**，版本号是日期串且会随时间演进；它不是 API key，不该走 `auth.envVar`，由适配器按常量注入并在升级时集中改一处。

`baseUrl` 只写到版本段（如 `https://api.openai.com/v1`），**路径段由适配器按 `protocol` 拼接**（`/chat/completions`、`/responses`、`/messages`），不让用户在配置里手填完整端点——否则换协议时必然拼错。

**首期实现范围**：`transport=stdio` + `protocol=acp` 是唯一走通的组合。上表三种 HTTP 格式**只建配置模型与 UI，不做实现**；连接时返回 `UNSUPPORTED_COMBINATION` 并给出可读原因，不允许「保存成功但连不上却不说明为什么」。

`acp.json` 由 `AcpConfigStore` 原子写入，写入前保留 `acp.json.bak`（仅保留一份）。字段校验见 8.6。

加载与保存规则：

1. 启动时读取 `<应用根目录>/acp/acp.json`；目录或文件不存在、不可读时，Agent 列表为空，仅记一条 WARN（`acp_config_missing`），不报错、不写盘，设置页显示空态。
2. 解析失败或字段非法：记录 `WARN`（`acp_config_invalid`），Agent 列表为空，设置页显示可读错误与路径。
3. 保存由 GUI 触发：校验 → 检测外部修改 → 原子写入 → 更新内存配置 → 记录日志。启动加载本身不写回。
4. GUI 首次保存时，若 `acp/` 目录不存在则创建；若 `acp.json` 不存在则写入当前完整列表。
5. 第 1 版不热重载运行中会话；设置页提供「重新加载 Agent 配置」，用于放弃未保存变更并重读磁盘。
6. `acp/` 目录下其他文件第 1 版不读取、不扫描；仅读写 `acp.json` 与 `.bak`。

### 9.2 `settings.json`（用户偏好）

```json
{
  "version": 1,
  "activeAgent": "opencode",
  "commandRunner": "",
  "ui": {
    "theme": "dark",
    "locale": "en-US",
    "workspace": "D:\\work\\fablecode",
    "recentWorkspaces": ["D:\\work\\fablecode", "D:\\work\\fable-ui"],
    "window": { "width": 1440, "height": 900, "maximized": false },
    "fonts": {
      "bodyFamily": "",
      "bodySize": 13,
      "smoothing": "LCD"
    },
    "editorFont": { "family": "", "size": 12.5, "lineHeight": 1.55 },
    "layout": {
      "leftWidth": 256,
      "rightWidth": 288,
      "drawerHeight": 200,
      "drawerTab": "console",
      "leftPanel": "workspace",
      "leftCollapsed": false,
      "rightCollapsed": true
    }
  },
  "console": { "fontFamily": "", "fontSize": 12, "shell": "auto" },
  "git": {
    "enabled": true,
    "statusRefreshIntervalSec": 5,
    "allowSwitchDuringAgentTask": false,
    "runner": "",
    "autoFetchOnStartup": true
  },
  "logging": {
    "level": "INFO",
    "acpProtocolLevel": "INFO",
    "logAcpPayload": false,
    "logUserContent": false,
    "jsonLines": false,
    "maxPayloadLogKb": 16,
    "maxFileSizeMb": 8,
    "maxRollFiles": 5,
    "retainDays": 7,
    "maxTotalSizeMb": 50,
    "queueCapacity": 8192,
    "uiBufferLines": 2000,
    "stderrMaxTotalMb": 20
  }
}
```

- `activeAgent` 引用 `acp/acp.json` 中的 `agents[].id`；引用无效时回退 `defaultAgent`。
- `commandRunner` 是本机命令行解释器路径（空串 = 平台默认）。只在 Agent 命令是脚本、且拆不出真实 exe 时才用到：配成 PowerShell（`pwsh` / `powershell`）时批处理改用同名 `.ps1` 壳并以 `-NoProfile -File` 执行；配成 cmd 类解释器用 `/d /c`；配成 POSIX shell（`bash` / `zsh` …）用同名无扩展名 sh 壳。**批处理只有 `cmd.exe` 能解释**，找不到对应壳时回退 `cmd.exe`。设置在设置页 Agents 分区（见 [UI_DESIGN.md §9.2](UI_DESIGN.md)），只影响之后新建的 Agent 子进程，已在跑的回合不受影响。设置页对它的编辑遵循 Agents 页草稿语义：`Browse...` / `Clear` 只改本地草稿并点亮未保存提示，点 `Save changes` 才与 Agent 列表一起落盘，`Cancel` 回滚到上次保存值（2026-11-27 修订）。
- `ui.locale` 第 1 版仅接受 `en-US`；非法值回退到 `en-US` 并记录一条 `WARN` 到 `APP` 通道。第 1 版不提供语言切换 UI，配置项为后续扩展预留。
- `ui.window` / `ui.layout` 只由生产入口读写：预览（`-Dfablecode.preview`）与离屏截图（`-Dfablecode.shot`）不读不写，保证场景图可复现。退出时保存窗口几何与面板 / 抽屉布局；数值越界按 §3.2 的 min / max 回退。
- 上次打开的工作区不再写 `settings.json`，改存 `data/workspace.json` 的第一个条目（与文件树视图状态同文件，按最近使用排序）。
  启动优先级：`-Dfablecode.project` > `workspace.json` 第一项（目录存在时）> 开发环境的进程当前目录；
  **便携版（jpackage 映像）没有 CWD 回退**：无保存工作区时保持空工作区（标题栏项目按钮与文件树显示 `No folder open`、只禁用发送并提示先打开文件夹、状态栏 `No project open`），
  绝不把安装目录当成工作区。**打开空目录仍视为有效工作区**：保留分支条与文件树（树内 `No files`），状态栏不回退 `No project open`。
  标题栏项目按钮打开 `.project-pop`，`Open folder…` 通过系统目录选择器切换；切换只更新后续会话的 cwd，旧页签与正在跑的回合保留，
  原本因「没有工作区」没有控制器的空会话页会补建控制器并解除 `No folder open`，随后重扫文件树 / Git。
- `ui.recentWorkspaces` 是最近工作区列表（最新在前，最多 5 个，去重）。菜单总是先列当前工作区（勾选），再补最近项；不存在的目录不展示。切换时把旧目录一并压入列表，不提供单独的「清空最近」动作。
- `ui.fonts` 是会话字体（正文 / 代码族与字号、平滑方式）；`ui.editorFont` 是**文件编辑器字体**（2026-12-23），与会话字体完全独立：`family` 为空串表示继承会话等宽字体族，`size` 默认 12.5（范围 8–24，按 0.5 取整），`lineHeight` 默认 1.55（范围 1.0–2.4，按 0.05 取整），坏值回默认。旧配置缺该字段时按默认值处理。运行期由 `EditorFontStyles` 生成作用于 `.fx-file-pane .fx-code-*` 的样式表（`data/fonts/editor-font-*.css`）并追加在 Scene 最后；保存后立即替换。
- `console` 是控制台字体（族 / 字号 8–24，按 0.5 取整）与默认 Shell（`auto` / `pwsh` / `powershell`）；`git.runner` 是命令行解释器路径（见上）；`git.autoFetchOnStartup` 默认 `true`，旧配置缺字段按开启处理。
- `logging` 在启动时套用到日志子系统；在设置页保存后级别与 UI 缓冲即时生效，轮转 / 保留 / 队列容量等结构性配置下次启动生效。`acpProtocolLevel` 的 `OFF` 在 `LogConfig` 里没有对应档位，按 `ERROR` 处理（只留错误）。
- 当前 Git / 文件树自动刷新固定每 5 秒一次（`git.statusRefreshIntervalSec` 尚未接入偏好模型，不宣称可配置）。
  生产工作台统一调度扫描，左右面板共享快照：扫描中定时 tick 跳过，手动请求最多合并一次补刷；
  工作区切换按版本使旧结果失效，关闭时停止定时器并拒绝在途结果。无变化不重建控件；文件列表或目录列表变化时保留目录展开、选择及滚动状态，工作区之间不继承。
  已加载目录的周期回填合并成一次可见行刷新（`FFileTree.setChildren(Map)`），扫描结果与当前子项同名 / 同类型 / 同顺序时直接跳过，避免展开目录多时每 5 秒重复重建行。
  展开目录的列举结果按**目录 mtime** 缓存（`DirectoryListingCache`，2026-12-28 增加 256 条 LRU 上限，陈旧 mtime 命中时顺带移除）：mtime 与上次一致时直接返回缓存，省掉目录遍历；mtime 落在最近 2 秒内的目录不信任缓存（FAT / 网络盘 mtime 粒度可能到 2 秒），每次重新列举；切换项目根时清空缓存。缓存只影响「列举」这一步，文件内容读取、Git 状态不受影响。
   扫描同时返回目录列表，空目录（没有任何文件）也进文件树；跳过系统隐藏条目（Windows `hidden` 属性 / Unix 点号前缀，`.git` 因此不展示），其余不按目录名或深度剪枝，`target`、`node_modules` 等非隐藏目录仍全部展示。
- 用户偏好与程序文件分离，便于更新程序时保留数据。
- 密钥不应保存在 `settings.json`、`acp/acp.json` 或普通日志中；模型密钥优先交由 CLI 自身配置管理。

### 9.3 `data/key_set.json`（用户键位映射）

位置：`<应用根目录>/data/key_set.json`（应用根目录默认 `~/.fablecode`，可被 `-Dfablecode.home` 覆盖）。**键位不再硬编码在 Java 里**：内置默认来自 classpath 资源 `/key_set.json`，用户文件只保存覆盖项，缺失时全部走内置默认，不写盘。结构：

```json
{
  "version": 1,
  "bindings": [
    {
      "id": "chat.send",
      "key": { "code": "ENTER", "modifiers": ["CTRL"] }
    },
    {
      "id": "chat.newline",
      "key": { "code": "ENTER", "modifiers": [] }
    },
    {
      "id": "chat.paste",
      "key": { "code": "V", "modifiers": ["CTRL"] }
    }
  ]
}
```

- `version` 为格式版本，当前 `1`；缺失时按 `1` 处理，不符时整文件回退内置默认并记 WARN。
- `bindings[].id` 为动作 id（`chat.send` / `chat.newline` / `chat.paste` / `chat.cancel_selection` / `chat.copy_selection`），未知 id 与非法 `key.code`（非 `KeyCode` 枚举名）条目跳过并 WARN，其余条目仍生效；`modifiers` 接受 `SHIFT` / `CTRL` / `META`（`CTRL` 同时表达 macOS `Cmd`）/ `ALT`，未知修饰忽略。
- 解析失败 / JSON 非法均记 WARN 并回退内置默认，不抛异常、不阻断启动；加载结果只在打开会话页时注入一次（`KeyBindings.load()`），运行中改文件需重开会话页才生效。
- 空文本发送 / 入队、换行插入与自定义粘贴（位图 / 文件 chip）的键位判定统一走 `KeyBindings.forAction(action).matches(code, shift, ctrl, alt)`；Send tooltip 在用户覆盖时用绑定 label 生成，否则走 `ui.composer.hint_idle`。
- 会话正文选区的取消与复制也走同一份配置：`fableui` 的 `FTextSelection` 定义 `KeyMatcher` 回调，按动作 id 询问当前绑定（`chat.cancel_selection` / `chat.copy_selection`），不依赖 `com.fablecode`；框架未注入时沿用与内置 JSON 一致的默认行为，应用层由 `KeyBindings::matches` 注入。`Ctrl` 同时接受 `Cmd`；右键菜单打开时取消键先收菜单，再按一次才清选区（菜单自身也处理 Esc）。

## 10. 日志子系统

### 10.1 目标与原则

1. **可诊断：** ACP 通信、进程生命周期、权限往返、会话状态变化、Git 操作、Agent 配置保存、i18n 加载与异常，都能在事后通过日志定位。
2. **不阻塞：** UI 线程、ACP 读线程、请求匹配线程、Git 状态读取线程不做磁盘 IO；日志统一进入有界队列，由独立 writer 线程落盘。
3. **不泄密：** 密钥、令牌、认证头、敏感环境变量、用户聊天内容默认不落盘；脱敏在写入前完成。
4. **不污染：** 本进程 stdout 不用于日志；子进程 stdout 只承载 ACP 协议；子进程 stderr 单独泵入日志通道。
5. **可运维：** 日志级别可运行时调整，文件按通道与日期切分，支持轮转、保留上限、一键打开目录与导出诊断包。
6. **可降级：** 日志目录只读、磁盘满、队列积压时，应用继续可用，并在 UI 上给出可见提示。
7. **不翻译：** 日志内容是开发者信息，一律使用英文；用户可见文案通过 message key 关联，不在日志中写翻译文本。

### 10.2 日志通道与文件

| 通道 | 文件 | 主要内容 | 默认级别 |
|---|---|---|---|
| `APP` | `app-YYYY-MM-DD.log` | 应用启动/退出、配置加载、主题与布局状态、UI 关键操作、i18n 加载与回退、`acp/acp.json` 加载来源、解析错误、GUI 保存请求与结果、外部修改检测、备份写入、`activeAgent` 回退、未捕获异常 | INFO |
| `ACP` | `acp-YYYY-MM-DD.log` | JSON-RPC 收发元数据：方向、id、method、字节数、耗时、结果或错误码 | INFO |
| `AGENT_STDERR` | `agent-stderr-YYYY-MM-DD.log` | CLI 子进程标准错误原样内容（按行） | INFO |
| `PROCESS` | `process-YYYY-MM-DD.log` | 子进程启动参数（脱敏）、工作目录、PID、退出码、运行时长、强制终止记录 | INFO |
| `GIT` | `git-YYYY-MM-DD.log` | 分支列表刷新、分支切换请求与结果、被阻止原因、Git 命令失败 | INFO |
| `ERROR` | `error.log` | 所有通道 WARNING 及以上的汇总副本，便于快速排查 | WARNING+ |

约定：

- 各通道文件位于 `data/logs/`；`ERROR` 通道不按日切分，超过大小上限后滚动为 `error.log.1`、`error.log.2`。
- 单条日志至少包含：时间戳（ISO-8601 带毫秒与时区）、级别、通道、线程名、logger 名、消息、可选 `key=value` 字段；ERROR 级别附带异常栈。**结构化上下文（2026-12-24）**：`LogContext` 以 ThreadLocal 作用域维护 `sessionId / agentId / requestId`，`AcpSessionService` 在 prompt / restore / prepare 等回合任务中用 try-with-resources 打开作用域（`Round` 自带递增 `requestId`，形如 `r1`、`r2`…，准备与恢复另有固定/会话标识），日志事件自动携带非空字段：文本格式在 logger 名后追加 `[session=… agent=… request=…]`，JSON Lines 追加同名字段；上下文为空时不输出空括号 / 空字段。
- 默认单行文本格式，便于人工阅读；可通过配置切换为 JSON Lines，便于工具分析。**JSON Lines 必须保持一行一个 JSON**：序列化失败时回退到内置转义函数生成的单行 JSON 兜底（附 `log_error=serialization_failed`、`log_error_type=<异常类名>`），不再退回纯文本破坏结构。
- 第三方 JUL 日志由 `ThirdPartyLogBridge` 在启动时桥接到 `APP` 通道（见 10.3）。
- `GIT` 通道中，分支切换属于审计类记录，不随其他通道级别降低而丢弃。命令输出仅在 `DEBUG` 级别记录，且需经 `LogRedactor` 脱敏。
- 示例：

```text
2026-10-25T10:42:07.123+08:00 INFO  [acp-out] AcpRequestManager - id=12 method=session/prompt bytes=184 durMs=0
2026-10-25T10:42:08.017+08:00 INFO  [acp-in ] AcpConnection    - id=12 kind=notification method=session/update bytes=642
2026-10-25T10:42:09.401+08:00 WARN  [acp-in ] AcpConnection    - parse_failed line=1 reason=unexpected_token sample="{\"jsonrpc\":\"2.0\",\"id\":…"
2026-10-25T10:43:11.882+08:00 INFO  [git    ] GitService       - switch_branch from=main to=feature/acp-logging result=ok durMs=214
2026-10-25T10:44:02.155+08:00 WARN  [git    ] GitService       - switch_branch blocked reason=agent_task_running from=feature/acp-logging to=main
2026-10-25T10:45:00.001+08:00 INFO  [main   ] I18n             - bundle_loaded locale=en-US file=messages_en.properties keys=247
2026-10-25T10:45:00.002+08:00 WARN  [main   ] LocaleResolver   - locale_invalid value=zh-CN fallback=en-US
2026-10-25T10:45:01.001+08:00 INFO  [main   ] AcpConfigRepository - acp_config_loaded source=user path=D:\FableCode\acp\acp.json agents=1 default=opencode
2026-10-25T10:45:01.002+08:00 WARN  [main   ] AcpConfigRepository - acp_config_invalid reason=agents_empty path=D:\FableCode\acp\acp.json agents=0
2026-10-25T10:46:10.001+08:00 INFO  [main   ] AcpConfigStore    - acp_config_save path=D:\FableCode\acp\acp.json agents=2 bak=written bytes=412
2026-10-25T10:46:10.002+08:00 INFO  [main   ] AcpConfigRepository - acp_config_reloaded source=user agents=2 default=opencode
2026-10-25T10:46:10.003+08:00 WARN  [main   ] AcpConfigStore    - acp_config_external_change detected=user_modified action=cancel
```

### 10.3 日志级别与记录规范

- 级别集合：`TRACE`、`DEBUG`、`INFO`、`WARN`、`ERROR`，映射到 `java.util.logging` 的 `FINEST`、`FINE`、`INFO`、`WARNING`、`SEVERE`。
- 默认级别 `INFO`；`ACP` 通道可单独设置 `acpProtocolLevel`，避免协议调试日志淹没应用日志。
- 记录规范：
  - 请求与响应必须成对记录，包含 `id`、`method`、耗时；未匹配响应、超时、取消分别记录。
  - 协议报文全文只在 `logAcpPayload=true` 且级别为 `DEBUG` 时记录，单条截断到 `maxPayloadLogKb`（默认 16 KB），且必须先脱敏。
  - 用户消息内容默认不写入日志，只记录长度与字符数；需要排查时由用户在设置中显式开启 `logUserContent`。
  - 异常记录必须包含异常类型、消息与堆栈；不要只记录 `e.getMessage()`。
  - Git 分支切换必须成对记录请求与结果，包含源分支、目标分支、耗时与结果；被阻止时记录原因。
  - 系统提示只记录 message key 与参数，不记录已格式化英文文本；例如 `system_message key=git.branch.switched args=feature/x`。
  - i18n 加载记录 locale、bundle 文件、key 数量；缺失 key 记录 `WARN` 并回退显示 key 本身（仅 DEBUG 可见时输出完整 key）。
  - Agent 配置保存记录请求、校验结果、外部修改检测、备份写入与最终路径；不记录 `env` 值。
  - **第三方日志统一桥接（2026-12-24）**：`ThirdPartyLogBridge.install()` 在运行时初始化时替换 JUL 根 logger 的默认 `ConsoleHandler`，只接收非 `fablecode.*` 包的记录并按级别映射为 `third_party_log logger=… message=…` 转发到 `APP` 通道（保留异常栈），使第三方库日志同样经过脱敏、滚动、总量清理与内存环形缓冲；`fablecode.*` 日志已由分通道 Handler 接管，不重复桥接。`AppLog` 新增 `trace` / `debug` 入口对应 JUL `FINEST` / `FINE`。
  - **核心路径日志覆盖（2026-12-24）**：应用启动记录 `app_started version=… os=… java=… locale=… timezone=… root=… logs=…`，UI 启动失败 / FX 线程未捕获异常写 `APP` ERROR 并 `awaitIdle(1500ms)` 后退出；退出前写 `app_stopping` / `app_stopped`；`AcpSessionService` 补 `session_service_initialized` / `session_service_session_ready`（DEBUG）与终端认证续跑日志；工作区扫描失败写 `workspace_scan_failed` / `workspace_scan_shallow_failed`；`ScriptRunner` 写脚本启动、解释器失败回退默认打开与最终失败；`TerminalConsoleView` / `AgentAuthDialog` 写控制台与登录终端的启动、错误、退出。
- 禁止事项：
  - 禁止在业务代码中直接使用 `System.out` / `System.err` 打印日志；启动早期将两者重定向到 `APP` 通道，防止第三方库输出丢失。
  - 禁止在日志中拼接完整环境变量表、完整命令行认证参数。
  - 禁止把 `I18n.get()` 的返回值写入日志，避免日志随语言变化。

### 10.4 敏感信息脱敏

`LogRedactor` 在写入前统一处理所有通道内容，规则至少包括：

| 类型 | 匹配方式 | 处理 |
|---|---|---|
| API Key / Token | 字段名含 `api_key`、`apikey`、`token`、`secret`、`password`、`authorization`、`cookie`、`set-cookie`、`session_id`（兼容 `sessionId` 写法与 `session-id`）、`csrf` | 值替换为前 4 位 + `****` + 后 4 位；过短则全部替换 |
| Bearer / Basic 认证 | `Bearer\s+…` 与 `Basic\s+…` | 保留 `Bearer ****` / `Basic ****` |
| 常见密钥前缀 | `sk-`、`ghp_`、`gho_`、`xoxb-` 等后接长串 | 整串替换为 `****` |
| 独立 JWT | 三段 base64url 且首段以 `eyJ` 开头 | 整串替换为 `****` |
| PEM 私钥块 | `-----BEGIN … PRIVATE KEY-----` 到对应 `END`（含 RSA / EC / OPENSSH 等标题） | 整块替换为 `****PRIVATE_KEY****` |
| URL 内嵌凭据 | `scheme://user:password@host` | 保留协议与用户名，密码替换为 `****` |
| 环境变量 | 键名含 `KEY`、`TOKEN`、`SECRET`、`PASSWORD` | 只记录键名，不记录值 |
| 用户聊天内容 | 默认关闭 | 开启后同样经过上述规则 |
| 路径中的用户名 | 可选 | 便携场景默认不处理，但诊断导出时提示 |

补充要求：

- 脱敏作用于「写入日志文件」与「导出诊断包」两条路径，不能只在导出时补救。
- 脱敏失败（正则异常等）时，宁可丢弃该条日志的敏感字段，也不原样输出。
- 单元测试必须包含含密钥的构造报文，断言日志文件中不出现原始值。

### 10.5 异步写入与背压

- 日志调用只做：级别过滤、事件对象构造、入队。磁盘 IO 全部在 `AsyncLogWriter` 单线程完成。
- 使用有界队列 `ArrayBlockingQueue`（默认容量 `queueCapacity=8192`），保证多线程写入不交错、不乱行。
- 队列满时的背压策略（2026-12-24 修订）：
  - `TRACE` / `DEBUG` / `INFO`：丢弃并累加丢弃计数，不阻塞调用线程。
  - `WARN` / `ERROR`：不再在调用线程上短超时阻塞，而是投递到独立的紧急队列（容量 1024），由专用降级线程同步写入 `ERROR` 通道；紧急队列也满时，调用线程才直接写 `ERROR` 通道；仍失败则写入内存环形缓冲并累计丢弃计数，并在日志抽屉状态后缀显示磁盘降级。异步关闭（`close()`）期间与关闭后不接收新记录，但已入队日志与关闭信号按 `offerLock` 串行，保证收尾阶段不丢日志。
- 每 30 秒或每 N 条输出一次「丢弃计数汇总」，避免静默丢失。
- 文件写入使用带缓冲的 `BufferedWriter`，按时间或行数定期 flush（默认 1 秒）；应用退出时执行 flush + close，防止尾部日志丢失。
- writer 线程命名固定（如 `fablecode-log-writer`），便于线程转储排查。

### 10.6 轮转、保留与失败降级

- 按日切分：文件名带本地日期，跨天自动切换到新文件。
- 单文件超过 `maxFileSizeMb`（默认 8 MB）时滚动为 `.1`、`.2`……，单通道最多保留 `maxRollFiles`（默认 5）个滚动文件。
- 保留策略：启动时与**运行期每 60 秒**（在日志写入线程内调度，不额外起线程）清理超过 `retainDays`（默认 7 天）或总量超过 `maxTotalSizeMb`（默认 50 MB）的旧日志，从最旧文件开始删除。清理器 `LogStorageCleaner` 接收各通道当前活动文件集合，**正在写入的文件不删**；先按保留期删除过期文件，再超总量时按修改时间最旧优先删除。
- 单通道文件写入器 `ChannelFileWriter` 写失败（磁盘满、文件被占用等）降级后，按 1s → 2s → 4s … 最长 30s 指数退避；退避到期后下一次写入尝试重新打开文件恢复，成功即重置退避；暴露 `activeFile()` 供清理器保护活动文件。
- `AGENT_STDERR` 单独限制总大小（默认 20 MB），防止 CLI 刷屏拖垮磁盘；超出后停止写文件，只保留丢弃字节数统计。
- 失败降级：
  - `data/logs` 不可创建或不可写：降级为仅内存环形缓冲，在状态栏与设置页显示「日志写入不可用」，并提示更换数据目录。
  - 运行中写入失败（磁盘满、文件被占用）：记录一次 `ERROR` 到内存缓冲后暂停该通道文件写入，按上述指数退避自动尝试恢复，不等待重启。
  - 任何降级都不得抛出异常到 UI 事件链或 ACP 读线程。

### 10.7 ACP、进程、Git、i18n 与 Agent 配置集成点

| 位置 | 记录内容 | 通道 / 级别 |
|---|---|---|
| 应用启动 | 版本、便携目录、数据目录、**Java 运行时版本（JDK 25）**、OS 版本、日志配置摘要、locale | `APP` INFO |
| `I18n` | bundle 加载成功：locale、文件名、key 数量；缺失 key：key 名与调用点 | `APP` INFO / WARN |
| `LocaleResolver` | locale 解析结果与回退原因 | `APP` INFO / WARN |
| `AcpConfigRepository` | 加载来源、Agent 数量、默认 Agent、解析错误与回退；保存请求、校验失败、外部修改检测、备份写入 | `APP` INFO / WARN |
| `AcpProcessManager` | 命令（可执行名保留，参数脱敏）、工作目录、PID、环境变量键名白名单 | `PROCESS` INFO |
| `AcpProcessManager` | 退出码、运行时长、是否强制终止、线程回收结果 | `PROCESS` INFO/WARN |
| `AcpStderrPump` | 子进程 stderr 每行原样写入，并同步到内存环形缓冲供「输出」标签展示 | `AGENT_STDERR` INFO |
| `AcpConnection` | 每行收发元数据：方向、id、method、字节数；解析失败附截断样本 | `ACP` INFO / WARN |
| `AcpRequestManager` | 请求发出、响应匹配、超时、取消、未匹配响应 | `ACP` INFO / WARN |
| `AcpSessionService` | `initialize`、`session/new`、`session/prompt`、取消的开始/结束与耗时；结构化上下文（`sessionId / agentId / requestId`）；服务初始化、会话就绪（DEBUG）、终端认证与续跑 | `ACP` INFO / DEBUG |
| `AcpPermissionHandler` | 权限请求的工具与目标资源（脱敏）、用户决定（允许一次/始终允许/拒绝）、回传结果 | `ACP` INFO（审计） |
| `WorkspaceService` | 工作区扫描失败 / 浅层扫描失败 | `APP` WARN |
| `ScriptRunner` | 脚本启动、解释器缺失回退系统默认打开、最终失败 | `APP` INFO / WARN |
| `TerminalConsoleView` / `AgentAuthDialog` | 内嵌控制台与登录终端启动、退出、启动失败（控制台 `PROCESS`，认证流程 `ACP`） | `PROCESS` / `ACP` INFO / WARN |
| 第三方 JUL 日志 | `ThirdPartyLogBridge` 桥接的 `third_party_log`（logger、脱敏消息、异常栈） | `APP` 按原级别 |
| `GitService` | 仓库探测、分支列表刷新、当前分支变化、切换请求与结果 | `GIT` INFO |
| `GitService` | 切换被阻止（未提交更改 / Agent 任务运行中）、切换失败原因 | `GIT` WARN（审计） |
| 应用退出 | 先取消会话、关闭 stdin、等待、必要时 destroy 的每一步结果 | `PROCESS` INFO / WARN |

说明：

- 审计类记录（权限、取消、强制终止、分支切换、Agent 配置保存）一旦产生，不随 `acpProtocolLevel` 降低而丢失。
- 协议报文全文仅在显式开启时记录，且必须先脱敏、再截断。
- `AGENT_STDERR` 内容属于第三方输出，可能包含路径或命令，需在文档与设置中提示用户导出前自行确认。
- i18n 记录不包含已翻译文本，只记录 key、locale、参数。
- Agent 配置日志不记录 `env` 值，只记录键名。

### 10.8 UI 集成与诊断导出

- **日志标签页：** 中央工作区底部面板增加「日志」标签，与「活动」「输出」「问题」并列；显示内存环形缓冲中的最近 `uiBufferLines`（默认 2000）条记录（2026-12-24 起抽屉实际展示行数跟随该配置，范围 100–2000 封顶）。
  - 支持按级别、通道过滤（抽屉工具条的 `FPopover` 菜单）；支持暂停自动滚动、清空视图（不清文件）、复制选中行。
  - 提供「打开日志目录」「导出诊断包」入口。
  - 不直接在 UI 线程读取日志文件。
- **设置 → 日志分区：** 级别、ACP 协议级别、是否记录 ACP 报文、是否记录用户消息、JSON Lines、单通道文件数、目录总量上限、报文截断 KB、异步队列容量、stderr 总量上限、UI 缓冲行数、保留天数、打开日志目录、导出诊断包、恢复默认（2026-12-24 起新增项均可在页内编辑并即时保存，结构性配置下次启动生效）。
- **状态栏 / 日志抽屉状态后缀：** 日志写入异常、队列丢弃计数显著增加时显示提示；日志抽屉工具条状态后缀显示 `dropped=N` 丢弃数与磁盘降级标记（`UI_LOG_DROPPED` / `UI_LOG_DEGRADED`）。
- **导出诊断包：** `DiagnosticsExporter` 生成 zip，包含版本信息、OS/Java 版本、脱敏后的 `settings.json`、最近日志（可裁剪）、丢弃计数与最近错误摘要；导出前统一再过一遍 `LogRedactor`。默认不包含工作区源码文件。
- 图标建议：日志标签可使用 Lucide 的 `scroll-text`（以官方目录实际名称为准），遵循 16.1 的选型规则。
- 日志面板自身的 UI 文案（标签、按钮、过滤项）同样走 i18n；日志内容本身不翻译。

### 10.9 配置项

| 配置键 | 默认值 | 说明 |
|---|---|---|
| `logging.level` | `INFO` | 全局默认级别 |
| `logging.acpProtocolLevel` | `INFO` | ACP 通道独立级别 |
| `logging.logAcpPayload` | `false` | 是否记录脱敏后的协议报文全文 |
| `logging.maxPayloadLogKb` | `16` | 单条报文日志截断上限 |
| `logging.logUserContent` | `false` | 是否记录用户消息内容 |
| `logging.jsonLines` | `false` | 输出 JSON Lines 而非单行文本 |
| `logging.maxFileSizeMb` | `8` | 单文件滚动阈值 |
| `logging.maxRollFiles` | `5` | 单通道滚动文件数 |
| `logging.retainDays` | `7` | 日志保留天数 |
| `logging.maxTotalSizeMb` | `50` | 日志目录总量上限 |
| `logging.queueCapacity` | `8192` | 异步队列容量 |
| `logging.uiBufferLines` | `2000` | UI 日志面板缓冲行数 |
| `logging.stderrMaxTotalMb` | `20` | 子进程 stderr 日志总量上限 |

配置修改后，级别与 UI 缓冲行数可即时生效；文件路径、队列容量等结构性配置在下次启动生效。

### 10.10 技术实现边界

- 日志层不得反向依赖 UI 组件；UI 只订阅内存环形缓冲的增量。
- 日志层不得持有 ACP 连接、进程对象或 Git 仓库对象，避免生命周期耦合。
- 日志层可依赖 `I18nKeys` 常量，但不得调用 `I18n.get()` 生成日志文本。
- 自定义 `Handler` 必须保证 `close()` 幂等，并与 shutdown hook 配合。
- 若未来切换日志实现，必须保持 `LogChannel`、脱敏规则与文件布局不变，避免破坏用户已有日志与诊断流程。
- 编码前需核对 `java.util.logging` 在 JDK 25 中的行为，以及 `jpackage` 产物中 `data/logs` 的实际可写性。

## 11. 便携版打包

FableUI 和 FableCode 可以保持非模块化。`jlink` 不能直接把普通 JAR 当作模块打包，但可以为应用创建仅包含所需 JDK 模块的运行时；`jpackage --type app-image` 可生成包含应用启动器与运行时的应用映像。

**JDK 25 打包要求：**

- 编译、`jlink`、`jpackage` 必须使用同一 JDK 25 安装，避免版本错配。
- JDK 25 对 JNA 的受限原生访问会打印警告；开发脚本、IDE 运行配置和 `jpackage --java-options` 必须带 `--enable-native-access=ALL-UNNAMED`。
- `pom.xml` 中设置 `maven.compiler.release=25`（或明确的最低目标版本），并在 `maven-compiler-plugin` 中固定。
- 若 FableUI 依赖尚未在 JDK 25 上验证，需先在独立分支完成构建与冒烟测试，再合入主线。
- `resources/i18n/` 下的 `.properties` 必须按 UTF-8 编码打包；Maven `resources` 插件需显式设置 `encoding=UTF-8`。
- 程序不再内置任何 Agent 配置，`src/main/resources/acp.default.json` 已删除、不随应用打包；`acp/acp.json` 不由打包器生成，首次运行只创建空的 `acp/` 目录，Agent 由用户在设置页手动添加后保存。

### 推荐路线

第一轮先用 `jpackage --type app-image` 验证打包；体积优化已接入 `jlink`（便携包 134.7 → 61.5 MB）。

实际命令固定在 `scripts/package-portable.ps1`（编译 → 复制运行时依赖 → jlink 裁剪 → jpackage）：

```powershell
.\scripts\package-portable.ps1 -Clean
```

关键参数：

- `--main-class com.fablecode.App`、`--input target/package`（应用 jar 与依赖同目录，JavaFX 走 classpath）。
- `jlink --add-modules java.base,java.desktop,java.logging,java.prefs,java.sql,java.xml,jdk.jfr,jdk.unsupported --strip-debug --no-header-files --no-man-pages --compress=zip-6 --output target/runtime`。
  模块清单来自 `jdeps` 结果加运行时必需项；`jpackage` 对非模块化应用默认会塞入整个 JDK，必须用 `--runtime-image` 才会裁剪。
- `--runtime-image target/runtime`；排查模块缺失可用 `-FullRuntime` 跳过 jlink。
- `--java-options "-Dfile.encoding=UTF-8"`。
- 默认不注入 `-Dfablecode.home`：exe 与开发运行一样读取 `~/.fablecode`。只有打包时显式加 `-ImageLocalData` 才注入 `--java-options "-Dfablecode.home=$ROOTDIR"`，把 `acp/` 与 `data/` 固定在映像目录内。
- `--java-options "--enable-native-access=ALL-UNNAMED"`（非模块化 classpath 运行时的正确写法；写成 `javafx.graphics` 会报未知模块）。
- 构建与 jpackage 必须使用同一个 JDK 25；脚本启动前校验 `java -version` 含 25，并校验产物 `runtime/release`。

打包结果与验收记录见 `docs/RELEASE-0.1.0.md`。

如果手动调整运行时模块集合：先改脚本里的 `$Modules`，用 `jdeps --print-module-deps` 复核，再跑一次离屏启动与真实回合；JavaFX 以 classpath 分发，不需要列入 jlink 模块。最终模块集合以实际依赖为准。

### 便携发布验收

- 在未安装 JDK 的 Windows 10/11 x64 环境运行。
- 从含空格的目录路径启动。
- 从只读目录启动时有清晰错误提示或可更换数据目录。
- 关闭窗口后子进程能正确退出。
- CLI 不存在或 ACP 初始化失败时，GUI 仍能展示可读错误。
- 复制应用目录后可以启动；需明确 CLI 本身仍可能要求单独安装。
- 不将第三方 CLI 自动包含进发布包，除非许可、运行时和分发策略已确认。
- 日志目录不可写时应用可运行，且有可见降级提示。
- 日志总量受配置上限约束，长时间运行不会无限增长。
- 目标机器未安装 `git` 时，分支条隐藏且应用其余功能正常。
- **打包生成的运行时报告版本为 JDK 25；应用启动日志中的 Java 版本与构建 JDK 一致。**
- **在干净环境启动后，UI 文案完整显示为英文，无缺 key 导致的 `!key!` 或空白按钮。**
- **`acp/` 目录缺失时启动正常；设置页首次保存可创建目录与文件；只读目录下 GUI 进入只读模式。**

## 12. 安全与可靠性要求

- 默认使用用户明确选择的工作目录。
- 不在 GUI 中自动执行任意 shell 命令。
- 所有审批请求都必须可见、可追踪，并写入审计日志。
- 进程启动参数应正确处理 Windows 路径和空格。
- stderr 独立读取，避免子进程因缓冲区写满而挂起。
- 对话和日志避免记录 API 密钥、环境变量中的敏感值。
- 日志脱敏在写入前完成，不能只在导出时处理；日志与诊断包均不得包含明文密钥。
- 用户消息内容默认不落盘；开启后需在设置页明确提示。
- 对进程退出、网络错误、协议解析错误和用户取消分别处理。
- 应用退出时释放线程池、输入输出流、子进程与文件句柄，并 flush 日志。
- 日志写入失败不得影响主流程，且必须在 UI 上可见。
- 分支切换属于写操作，必须在执行前完成未提交更改检查与 Agent 任务状态检查，检查结果写入审计日志。
- Git 命令通过固定参数调用，不拼接用户输入；分支名来自枚举列表而非自由文本输入，避免命令注入。
- Git 命令必须设置超时；仓库不可用或命令挂起时不得阻塞 UI 线程。
- 字节码目标版本与运行时版本必须一致；混用 JDK 25 编译与旧运行时会导致启动失败。
- 第三方依赖需确认支持 JDK 25；不引入依赖已废弃 API 的库。
- **所有 `.properties`、源码、日志与配置文件统一使用 UTF-8；不得依赖平台默认字符集。**
- **启动时显式设置 `file.encoding=UTF-8` 或使用 JDK 18+ 默认 UTF-8 行为，并在启动日志记录实际编码。**
- **资源文件中不得包含可执行代码或 HTML；文案只允许纯文本与 `MessageFormat` 占位符。**
- **缺失 key 时显示 key 本身并记录 `WARN`，不得静默显示空白，避免用户界面出现无法解释的空按钮。**
- **`acp/acp.json` 由 GUI 保存时采用原子写入（临时文件 + rename），并保留 `.bak` 备份；写入失败不得破坏原文件。**
- **保存前必须比较 mtime 检测外部修改；存在冲突时默认不覆盖。**
- **保存前必须经 `AcpConfigValidator` 校验；GUI 校验不能替代服务层校验。**
- **首次运行只创建应用根目录及 `acp/`、`data/`、`data/logs/`、`data/sessions/` 空目录，不写任何配置文件；`acp.json` 缺失或非法时只记 WARN、列表为空、不写盘；GUI 首次保存时才写 `acp.json`。**
- **`acp/acp.json` 中的 `command` 与 `args` 必须原样作为进程启动参数，禁止拼接用户输入；`command` 为相对名时通过系统 PATH 解析，为绝对路径时校验存在性。**
- **`env` 不得用于存放密钥；GUI 中对该字段给出提示，设置页与发布说明同步说明。**
- **只读目录下 GUI 进入只读模式，不得因保存失败反复报错或阻断启动。**
- **删除默认或 `activeAgent` 引用的条目时，必须提示并说明回退规则。**
- **`acp/` 目录下除 `acp.json` 与 `.bak` 外的文件第 1 版不读取，避免误加载非预期内容。**

## 13. 里程碑与验收

| 阶段 | 交付 | 验收标准 |
|---|---|---|
| M0：源码核对 | 确定 FableUI 分支、API、JDK 25 与 Maven 依赖兼容性、FableUI 是否已有 i18n 机制 | 项目可在 JDK 25 下独立编译，组件 API 已核实，字节码目标明确，i18n 方案确定 |
| M1：ACP 原型 | Java 命令行原型、启动进程、初始化、创建会话、基础日志落盘（app/acp/agent-stderr） | 能成功从 `acp/acp.json` 加载 OpenCode 配置并连接 ACP 完成一次请求；日志可定位该请求的完整往返与配置来源 |
| M2：桌面聊天 | FableUI 主窗口、消息显示、发送/停止、日志查看器、异步写入与脱敏、**i18n 门面与英文资源文件** | 流式内容持续显示，GUI 不冻结；高频输出下 UI 不卡顿；日志中无明文密钥；**所有可见文案来自 `messages_en.properties`，无硬编码英文字面量** |
| M3：审批与活动 | 活动列表、权限审批、错误提示、权限与取消审计日志 | 审批往返成功，每次审批都可追溯；异常可恢复或明确终止；行内审批块自带文案已资源化 |
| M4：持久化、Git 面板与 Agent 配置 GUI | 配置、最近工作区、会话索引、日志配置持久化；右侧 Git 状态只读展示；**设置页 Agent 配置 GUI** | 重启后可恢复应用设置与日志配置；Git 状态展示正确；`activeAgent` 非法值回退；Agent 配置可添加/编辑/删除/启用/设为默认并保存；外部修改检测与只读降级可用 |
| M5：分支快捷切换 | 左侧分支条、切换流程、安全检查、`GIT` 审计日志 | 未提交更改与 Agent 运行中均被正确阻止；切换成功后文件树与右侧面板同步刷新；系统提示走 i18n |
| M6：便携版 | JDK 25 的 app-image、运行时、发布说明、诊断导出 | 干净 Windows 环境可运行，不依赖外部 JDK；运行时版本为 25；只读目录下降级可见；英文文案完整 |

> **交付顺序（ADR-013，2026-10-26 调整）：** 上表里程碑表示**功能域**，不表示严格执行顺序。当前先完成 M2 工作台 UI 收尾，再完成 M3 / M4 / M5 的主要界面骨架、状态与交互（可使用只读/模拟数据做 UI 评审）；UI 评审通过后，再按 M3→M4→M5 填充权限、持久化、Git 与分支切换等真实逻辑，最后进入 M6 打包。M3–M5 的“完成”拆成 **UI 完成** 与 **逻辑完成** 两个门槛。
>
> **UI 完成的判定**：按 [UI_DESIGN.md](UI_DESIGN.md) §14 验收矩阵与 §16 原型一致性检查通过；未登记的原型偏差视为缺陷，不计入 UI 完成。

## 14. 测试清单

### ACP 协议
- 正常初始化与新建会话。
- 请求 ID 匹配与响应错误。
- 多条通知连续到达。
- 分块输出、无效 JSON、stdout EOF。
- Agent 在初始化前或任务中退出。
- 权限请求批准与拒绝。
- 任务取消与进程强制终止。

### GUI
- 长文本与代码块不会阻塞窗口。
- 快速连续事件不会造成消息错序。
- 发送按钮和停止按钮状态正确。
- 切换工作区不会意外把任务发送到错误目录。
- 关闭窗口时有运行中任务的处理提示。
- 分支条正确显示当前分支、脏状态，非 Git 仓库时隐藏。
- 分支名过长时省略显示，悬停可见全名。
- 分支列表搜索能过滤本地分支；当前分支高亮正确。
- 切换成功后文件树与右侧 Git 面板同步刷新。
- 未提交更改时切换弹出确认，取消后分支不变。
- Agent 任务运行中切换被阻止，提示文案可读。
- 切换失败时保持当前分支并显示错误。
- 快速连续点击分支条不产生并发切换请求。
- 左侧面板收起/展开后，分支条状态与宽度正确恢复。

### 国际化
- 所有 UI 文案来自 `messages_en.properties`，代码中无硬编码英文字面量（可用静态扫描规则检查）。
- 缺失 key 时显示 key 本身并记录 `WARN`，界面不出现空白按钮或 `!key!`。
- `MessageFormat` 占位符在含单引号、含花括号的参数下正确渲染。
- 系统提示（分支切换、取消、错误摘要）通过 key + 参数渲染，日志中只记录 key 与参数。
- Agent 返回的文本、代码、命令、路径、分支名不被翻译。
- `ui.locale` 为 `en-US` 时正常加载；非法值回退 `en-US` 并记录 `WARN`。
- 在 100%、125%、150% 缩放下，英文文案不截断或截断处有 tooltip。
- 字体走 `FontCatalog`，无页面级物理字体名硬编码。
- 伪本地化（pseudo-localization）冒烟：将资源值替换为带重音与扩展长度的伪文本后，界面布局不崩溃（可选，作为后续扩展的验证手段）。
- `.properties` 文件按 UTF-8 读取，非 ASCII 字符（如测试用 emoji 或重音）正确显示。

### ACP Agent 配置
- `acp/acp.json` 存在且合法时正确加载，日志记录来源为 user 与实际路径。
- `acp/` 目录缺失时 Agent 列表为空，仅记一条 WARN，不报错、不写盘，设置页显示空态。
- `acp/` 目录存在但 `acp.json` 缺失时行为与目录缺失一致。
- `acp.json` 语法错误、agents 为空、字段类型错误时 Agent 列表为空并记录 WARN，日志包含路径。
- `defaultAgent` 引用不存在的 id 时回退第一个 enabled 条目。
- `settings.json` 的 `activeAgent` 引用不存在的 id 时正确回退。
- 应用运行期间不修改 `acp/acp.json`；退出后文件内容与修改前一致（无 GUI 保存时）。
- 首次运行只创建应用根目录及 `acp/`、`data/`、`data/logs/`、`data/sessions/` 空目录，不写任何配置文件；目录不存在或为空时启动正常。
- 应用根目录或 `acp/` 目录只读时启动正常，设置页「打开配置文件」降级为复制路径或展示期望路径。
- `acp/` 目录下放入无关文件时不被加载，也不影响启动。
- 点击「重新加载 Agent 配置」后，新建会话使用新配置，运行中会话不受影响。
- `command` 为相对名时通过 PATH 解析；为绝对路径且不存在时给出可读错误。
- `args` 中含空格与引号时按数组原样传递，不被 shell 二次解析。
- `env` 中的键值正确注入子进程；日志中不出现 `env` 的值。
- 设置页可添加新 Agent，保存后 `acp/acp.json` 内容正确，重启后仍存在。
- 编辑 `displayName`、`command`、`args`、`env`、`enabled` 后保存，文件与列表一致。
- 删除当前默认或 `activeAgent` 引用的 Agent 时提示，保存后正确回退。
- id 重复、id 非法字符、command 为空、args 含 null 时，保存被拦截并就地提示。
- 首次保存时 `acp/` 目录不存在，正确创建目录与文件。
- 保存时保留 `acp.json.bak`；用 `.bak` 可人工恢复。
- 保存过程中模拟磁盘满或权限失败，原文件不被破坏，界面保留未保存状态。
- 手动修改 `acp.json` 后点击保存，弹出外部修改提示；选「取消」不覆盖，选「重新加载」放弃本地修改。
- 只读目录下 GUI 进入只读模式，按钮禁用，启动与加载正常。
- 「检查命令」对不存在的命令返回失败提示，不阻止保存。
- 全部 Agent 禁用时，Agent Session 面板显示空状态并可跳转设置。
- 「重新加载」放弃未保存变更并重读磁盘。
- 保存成功后新建会话使用新配置，运行中会话不受影响。

### 日志
- 高频日志（如 10 万条/分钟）下 UI 不卡顿，协议线程不被磁盘 IO 阻塞。
- 队列满时按级别丢弃并累加计数，WARN/ERROR 不丢失。
- 按日切分与按大小滚动均正确，保留策略能清理旧文件。
- 构造含 API Key、Bearer 头、敏感环境变量的报文，断言日志文件中不出现原始值。
- 默认配置下用户消息内容不落盘。
- 子进程 stderr 大流量时不阻塞协议流，且日志总量受限。
- `data/logs` 只读或磁盘满时应用继续运行，UI 有可见提示。
- 应用关闭后日志尾部完整，writer 线程退出。
- 导出诊断包可解压、内容脱敏、不含工作区源码。
- 多线程并发写日志不出现交错乱行。
- 每次分支切换在 `GIT` 通道留下请求、结果两条可配对记录。
- 被阻止的切换记录阻止原因，且不因级别配置丢失。
- **应用启动日志中的 Java 版本与预期 JDK 25 一致。**
- **日志中不出现 `I18n.get()` 的返回值，只出现 key 与参数。**
- 每次保存产生可配对记录：保存请求、结果、备份写入。
- 外部修改冲突记录检测结果与用户选择。
- 校验失败记录字段名与原因，不记录 `env` 值。

### 便携版
- 无 JDK 环境。
- 路径包含空格和非 ASCII 字符。
- CLI 未安装、配置错误、认证失败。
- `git` 未安装或版本过低。
- 目录只读、日志过大、意外退出。
- **`jpackage` 生成的运行时目录中 `release` 文件显示 `JAVA_VERSION="25"`。**
- **在 JDK 25 下编译并在打包环境中启动，功能与开发环境一致。**
- **干净环境启动后英文文案完整，无缺 key。**

## 15. 已确认基线

> 2026-10 的开发前问题已由代码、测试与打包脚本落定，不再保留 21 条历史提问；当前命令见根
> [README.md](../README.md)，仍未关闭的长期项见 [.agents/TODO.md](../.agents/TODO.md)。

## 16. 图标库与资源管理

### 16.1 选型

FableCode 采用 **Lucide 优先、Feather 补充** 的图标选型策略，但有一项明确例外：**Git 状态入口的 `git-branch` 必须使用 Feather 版本**。除该图标外，其他图标先在 Lucide 官方库中选择；若 Lucide 缺少合适图标，或语义不准确，再从 Feather 补充。Lucide：<https://lucide.dev/icons/>；官方仓库：<https://github.com/lucide-icons/lucide>。Feather：<https://feathericons.com/>；Git 图标搜索：<https://feathericons.com/?query=git>；官方仓库：<https://github.com/feathericons/feather>。

Feather 是一套以 SVG 文件形式提供的简洁线框图标集，官方仓库采用 MIT License。实际分发前仍应核对所选版本中的许可证文件，并随应用保留许可证及版权声明。官方仓库说明其图标资源可以作为 SVG 使用，也可按需复制到项目资源目录。参考：<https://github.com/feathericons/feather/blob/main/README.md>。

**重要约定：除 `git-branch` 固定使用 Feather 外，其余图标先查 Lucide，再由 Feather 补充。** 必须使用对应官方站点或官方仓库取得的实际 SVG 文件，不要把聊天中的示意图或自行绘制的近似图形冒充官方图标。每个图标都应记录来源库与图标名，不能因为两个库存在同名图标就默认图形相同。

### 16.2 资源目录

建议将选定的 SVG 文件放入应用资源目录，并统一由 FableCode 的图标加载层读取：

```text
app/src/main/resources/
├── icons/
│   ├── message-square.svg
│   ├── folder.svg
│   ├── git-branch.svg
│   ├── chevron-down.svg
│   ├── settings.svg
│   └── scroll-text.svg
```
```text
app/src/main/resources/i18n/
├── messages.properties
└── messages_en.properties
```

这些文件名是建议的资源命名示例，不代表文件已自动下载或已经存在。提交代码前，应从对应官方资源取得 SVG，并逐个检查图形、文件名和许可证信息。建议在图标清单中记录来源库（Feather 或 Lucide）、原始图标名及许可证。

### 16.3 双侧活动栏图标建议

左右活动栏职责不同，图标清单按侧拆分。Git 属于右侧活动栏，不得放入左侧表。

**左侧活动栏（工作区 / Agent Session）**

| 入口 | 图标名 | 来源规则 | 用途与注意事项 |
|---|---|---|---|
| 工作区 | `folder` | 优先 Lucide，缺少合适语义时再用 Feather | 表示项目/工作区文件；不要求必须使用树形图标 |
| Agent Session | `messages-square` 或 `message-square` | 优先 Lucide；若选择 `messages-square`，以 Lucide 实际名称为准 | 表示 Agent 对话与会话列表；最终名称须对照所选版本的官方目录核实 |
| 设置（如放在左侧底部） | `settings` | 优先 Lucide，必要时由 Feather 补充 | 应用设置入口；也可改放标题栏，二选一，不重复 |

**右侧活动栏（Git / 其他开发工具）**

| 入口 | 图标名 | 来源规则 | 用途与注意事项 |
|---|---|---|---|
| Git 状态 | `git-branch` | **固定使用 Feather** | 表示分支/版本控制，不是 Git 品牌 Logo，也不是 VS Code 原版 Source Control 图标 |
| 其他工具（终端等，后续阶段） | 按工具语义在 Lucide 中选取 | 优先 Lucide，必要时由 Feather 补充 | 首期可只保留入口占位；新增工具时逐一登记来源库与图标名 |

**非活动栏图标**

| 位置 | 图标名 | 来源规则 | 用途与注意事项 |
|---|---|---|---|
| 左侧工作区分支条 | `git-branch` | **固定使用 Feather** | 与右侧活动栏 Git 入口同源同图，保持语义一致；仅出现在分支条内部 |
| 左侧工作区分支条下拉 | `chevron-down` | 优先 Lucide | 表示可展开分支列表；不得用其替代 `git-branch` |
| 底部日志标签 | `scroll-text` | 优先 Lucide | 表示日志/输出记录；名称以官方目录为准，不属于活动栏入口 |

Git 图标以 Feather 官方 SVG 为准：<https://feathericons.com/?query=git>。Lucide 图标名称应在官方目录逐个确认：<https://lucide.dev/icons/>。不要仅凭相同的图标名称假设两个库中的图形完全一致。

### 16.4 在 Java / FableUI 中的使用原则

- 优先将核对过的 SVG 作为应用内资源，避免运行时依赖网络加载图标。
- 图标加载、尺寸、描边颜色、缩放和深色/浅色主题适配应封装为 FableCode 应用层能力；不要假定 FableUI 已经内置 Feather 图标包或支持通过字符串名称自动渲染图标。
- 统一侧边栏图标的视觉尺寸、描边宽度、留白和选中态；活动项可通过背景或边框表达，不要只依靠颜色区分。活动栏图标 16（按钮盒 32），应用内图标只用 Lucide，标题栏三枚系统按钮按 UI_DESIGN §11.1 例外；主窗口与子窗口关闭按钮统一 44，不设子窗口 46 例外。
- 如果 SVG 解析或缩放在当前 JavaFX / FableUI 组合下不稳定，可评估将 SVG 转为 PNG 多倍图，或使用经验证的 SVG 渲染依赖；选型后在目标 Windows 环境实测。
- 除 Git 状态入口的 `git-branch` 固定使用 Feather 外，其他图标优先从 Lucide 选择，Lucide 不合适时再用 Feather 补充；尽量保持线框风格、图标尺寸、描边粗细与留白一致，避免混搭造成视觉不统一。
- 随应用分发图标时，分别核对并保存所用 Feather / Lucide 版本及对应许可证文件，便于后续更新与合规核对。
- **图标按钮的 tooltip、`AccessibleName` 与 `AccessibleDescription` 必须走 i18n；纯图形按钮不得缺少可访问性文本。**
- **图标与文案的间距不得写死为恰好放下某段英文；使用布局容器的默认间距或可配置常量。**

## 17. 国际化（i18n）支持

### 17.1 首期范围

**第 1 版仅提供英文（en-US）。** 本节定义基础设施、资源规范与边界，确保后续新增语言时不需要重构业务代码。

| 能力 | 第 1 版 | 说明 |
|---|---|---|
| 英文（en-US） | 提供 | 唯一正式语言 |
| 语言切换 UI | 不提供 | 设置页可显示当前语言为只读 |
| 中文及其他语言包 | 不提供 | 仅预留文件名与加载路径 |
| RTL 语言 | 不提供 | 布局不为 RTL 做镜像适配 |
| CLDR 完整区域数据 | 不提供 | 使用 JDK 内置 `Locale` 与默认格式 |
| 复数与性别完整 ICU 语义 | 不提供 | 英文采用简单约定，见 17.5 |
| Agent 内容翻译 | 不提供 | 由 Agent 负责 |

### 17.2 技术方案

- **资源格式：** `.properties`，UTF-8 编码。
- **加载 API：** `java.util.ResourceBundle`，基于 `Locale` 自动匹配；默认回退到 `messages.properties`。
- **门面：** 应用层 `I18n` 类，提供 `get(key)`、`get(key, args...)`、`getOrDefault(key, fallback)`；UI 层不得直接调用 `ResourceBundle`。
- **key 常量：** `I18nKeys` 集中声明，编译期可检查拼写；不得在 UI 代码中手写字符串 key。
- **locale 解析：** `LocaleResolver` 读取 `ui.locale`，校验后返回 `Locale`；第 1 版非法值回退 `en-US` 并记录 `WARN`。
- **格式化：** `MessageFormatter` 封装 `MessageFormat`，统一处理单引号转义与参数数组。
- **线程安全：** `I18n` 方法可在任意线程调用；`ResourceBundle` 本身线程安全，但 locale 切换需保证 UI 在 JavaFX Application Thread 上重建文案。

### 17.3 资源文件与命名

```text
app/src/main/resources/i18n/
├── messages.properties      # 默认回退（与 en 内容一致）
└── messages_en.properties   # 英文（en-US）
```

- 第 1 版两个文件内容保持一致；后续新增语言时增加 `messages_zh_CN.properties` 等，无需改代码。
- `.properties` 使用 UTF-8；Maven `resources` 插件显式设置编码。
- key 命名：`模块.场景.含义`，全小写，下划线分词。示例：
  - `app.title`
  - `ui.workspace.branch_switcher.tooltip`
  - `git.branch.switched`
  - `error.acp.init_failed`
  - `dialog.permission.allow_once`
- 值文本：美式英语，Sentence case（首字母大写，其余小写，专有名词除外）。
- 不在资源文件中写 HTML、Markdown 或代码片段；需要富文本时由 UI 层组合多个 key。

**Agent 配置界面新增 key 命名示例：**

```text
settings.agent_config.title
settings.agent_config.add
settings.agent_config.edit
settings.agent_config.delete
settings.agent_config.set_default
settings.agent_config.check_command
settings.agent_config.reload
settings.agent_config.open_file
settings.agent_config.readonly
settings.agent_config.source.user
settings.agent_config.source.empty
settings.agent_config.external_changed
settings.agent_config.empty_state
settings.agent_config.validation.id_duplicate
settings.agent_config.validation.command_required
```

### 17.4 翻译范围界定

| 内容 | 是否走 i18n | 说明 |
|---|---|---|
| FableCode 自带 UI 文案 | 是 | 菜单、按钮、标签、tooltip、placeholder、空状态 |
| 应用生成的系统提示 | 是 | 如 `git.branch.switched`；事件携带 key + 参数 |
| 用户可见错误摘要 | 是 | 摘要走 i18n，技术细节保留原文 |
| 图标可访问性文本 | 是 | `AccessibleName`、`AccessibleDescription` |
| 设置页选项标签 | 是 | 包括日志级别、主题、locale 显示名 |
| 日志内容 | 否 | 开发者信息，固定英文，不随 locale 变化 |
| Agent 返回文本 | 否 | 由 Agent 负责；FableCode 不翻译 |
| ACP 协议字段与错误码 | 否 | 原样传递与记录 |
| 文件路径、分支名、命令 | 否 | 原样展示 |
| 代码块与 Diff | 否 | 原样展示 |
| 异常类名与堆栈 | 否 | 日志与技术详情中保留原文 |

### 17.5 占位符与复数

- 占位符使用 `MessageFormat`：`git.branch.switched=Switched to branch {0}`。
- 参数顺序固定，从 `{0}` 开始；不得在文案中假设参数为字符串，必要时在调用前格式化。
- `MessageFormat` 中单引号需双写：`It''s` 输出 `It's`；`'{'` 输出 `{`。资源评审时逐条检查。
- 英文单复数采用简单约定：
  - 优先改写文案避免复数，如 `Files changed: {0}` 而非 `{0} files changed`。
  - 无法避免时，提供 `key.one` 与 `key.other` 两个 key，由调用方按数量选择；第 1 版不引入 ICU `ChoiceFormat` 的完整规则。
- 数字、日期、时间使用 `Locale` 感知格式；日志时间戳除外（固定 ISO-8601）。

### 17.6 布局与字体

- 字体由 `FontCatalog` / `SessionFontStyles` 统一生成，正文与代码字体可配置；不硬编码物理字体名。
- 按钮、标签、菜单项预留弹性宽度；长文案优先改短，其次省略号 + tooltip。
- 不在布局中写死像素宽度以「恰好容纳某段英文」；使用布局管理器的 preferred/minimum 尺寸。
- 为后续 CJK 语言预留字体回退链配置项，但第 1 版不实现。
- 在 100%、125%、150% 缩放下验证关键界面不截断。

### 17.7 配置与回退

- 配置项：`ui.locale`，默认 `en-US`。
- 第 1 版仅接受 `en-US`；非法值（如 `zh-CN`、`fr`）回退 `en-US`，记录 `WARN` 到 `APP` 通道。
- 设置页显示当前语言为只读文本（如 `Language: English (en-US)`），不提供切换控件。
- 缺失 key 时：
  - UI 显示 key 本身（便于发现），并记录 `WARN`。
  - 不得显示空白或 `!key!`。
  - 不得静默回退到其他语言，避免掩盖遗漏。

### 17.8 与日志、ACP、Git 的关系

- 日志：固定英文，不调用 `I18n.get()`；系统提示记录 key 与参数。
- ACP：协议字段、错误码、Agent 文本不翻译；FableCode 展示 Agent 文本时原样输出，必要时加 i18n 前缀。
- Git：分支名、文件路径、命令输出不翻译；FableCode 自带的 Git 提示（如切换成功、被阻止原因）走 i18n。
- 权限审批：FableCode 自带按钮与说明走 i18n；Agent 提供的请求内容原样展示。
- Agent 配置：界面文案走 i18n；`id`、`command`、`args`、`env` 原样展示与保存，不翻译。

### 17.9 测试

- 静态扫描：UI 源码中不得出现用户可见英文字面量（可通过自定义规则或代码评审清单保证）。
- 缺失 key：临时删除某 key，验证 UI 显示 key 本身并记录 `WARN`。
- 占位符：含单引号、花括号、特殊字符的参数渲染正确。
- 回退：`ui.locale` 为非法值时回退 `en-US` 并记录 `WARN`。
- 范围：Agent 文本、路径、分支名、命令不被翻译。
- 布局：缩放下不截断；长文案有 tooltip。
- 编码：`.properties` 中非 ASCII 字符（测试用）正确读取。
- 伪本地化（可选）：将资源值替换为扩展长度伪文本，验证布局不崩溃，为后续语言扩展做预演。

### 17.10 技术边界

- 不引入 ICU4J；第 1 版英文场景下 `MessageFormat` 足够。若后续需要完整复数、性别、日期区间语义，再评估引入，并同步更新 `jlink` 模块集合与许可证清单。
- 不实现语言热切换；locale 变化需重启应用（第 1 版无切换 UI）。
- 不翻译第三方组件（如 FableUI 自带对话框）的内部文案；若无法通过 API 设置，记录为已知限制并在发布说明中说明。
- 不把文案放入数据库或远程配置；资源文件随应用打包，便于离线与便携。
- `I18n` 层不得依赖 UI 组件；UI 只调用 `I18n.get()`。

---

**推荐实施顺序：** 核对目标分支源码、JDK 25 兼容性与 FableUI i18n/表格控件能力 → 完成独立 Java ACP 原型并接入基础日志与 i18n 门面 → 接入 FableUI 聊天界面 → 增加权限与活动面板 → 接入左侧分支条与右侧 Git 面板 → 实现设置页 Agent 配置 GUI 与 `acp/acp.json` 读写 → 完善日志查看、脱敏与诊断导出 → 实现便携打包与干净环境测试。
