# FableCode 交接报告

- **交接日期：** 2026-10-25
- **当前阶段：** M0（源码与环境核对）→ 即将进入 M1（ACP 原型）
- **代码状态：** **尚无任何 Java 源码**。本报告记录的是「动工前的既成事实」，不是功能交付。

> 本报告只写**现状、决策与下一步**。产品设计、协议细节、界面布局、日志与 i18n 规范一律以 `docs/fablecode开发文档.md`（v0.8）为准，本文不复制，避免两处漂移。
> 项目长期记忆在 `.mem/`（`MEMORY.md` 存稳定事实、`YYYY-MM-DD.md` 存逐日流水）。

## 1. 当前状态

- **已完成**：开发文档通读并提炼；本机环境核对；FableUI 0.0.4 依赖接入 `pom.xml` 并验证可解析；FableUI 源码关键能力核对；长期记忆建立；本交接报告；**Git 仓库初始化并推送 Gitee 私有仓库**（`master`，首提交 `3d03cb1`）。
- **未开始**：工程骨架（包结构 / 资源 / 构建插件）、ACP 客户端、GUI、日志、i18n、Git、打包。**零行 Java 代码，零个 `.properties`，零个图标资源。**
- **验证记录**：`mvn -B dependency:resolve` → `io.github.yannexus:fableui:jar:0.0.4:compile -- module fableui (auto)`，**BUILD SUCCESS**。尚未执行过 `mvn compile` / `test` / `package`（无源码，无可测内容）。

## 2. 工程现状

| 路径 | 现状 |
|---|---|
| `pom.xml` | 25 行。`io.github.yannexus:fablecode:0.1.0`；`maven.compiler.source/target=25`；`project.build.sourceEncoding=UTF-8`；唯一依赖 `io.github.yannexus:fableui:0.0.4`。**无 Jackson、无任何构建插件。** |
| `src/main/java/io/github/yannexus/` | 空目录（疑似 IDEA 按 groupId 自动创建）。**与文档 §5 约定的 `src/main/java/com/fablecode/` 不一致**，建骨架时按文档处理，可清掉这串空目录。 |
| `src/main/resources/` | 空。缺 `acp.default.json`、`i18n/messages*.properties`、`icons/`。 |
| `src/test/java/` | 空。 |
| `docs/fablecode开发文档.md` | v0.8，1250 行 / 95166 字节，内容完整。 |
| `docs/HANDOFF.md` | 本文件。 |
| `.agents/RULES.md` | 9 条工程规约（中文注释、常量类、禁内联样式、改完同步文档、UTF-8、不确定先问、复杂逻辑先想、UI 一致、SQL 同步）。 |
| `.mem/` | `MEMORY.md` + `2026-10-25.md`。 |
| 版本控制 | 已是 git 仓库：分支 `master`，远端 `origin` = `https://gitee.com/qsyan/FableCode.git`（**私有**），首个提交 `3d03cb1`（2026-10-25）。`.idea/` 与 `target/` 不入库，`.mem/` 与 `docs/` 入库。 |

## 3. 本机环境基线（已实测）

| 项 | 实测值 |
|---|---|
| JDK | `openjdk 25 2025-09-16` / `25+36-3489`，位于 `D:\jdk-25` |
| Maven | 3.9.9，`Maven home: D:\apache-maven-3.9.9`，`platform encoding: UTF-8` |
| **Maven 本地仓库** | **`D:\apache-maven-3.9.9\repository`**（`conf/settings.xml` 显式配置）。**不是** `%USERPROFILE%\.m2` —— 查依赖装没装要去前者，去后者会得到错误的「未安装」结论。 |
| git | `2.53.0.windows.3` |
| OpenCode CLI | `D:\node\node_global\opencode.cmd`（在 PATH 上）。**版本号、`opencode acp` 是否被接受、是否提供 ACP v1 均未实测。** |
| FableUI 源码 | `D:\IdeaProjects\FableUI`，分支与版本 `v0.0.4`，commit `7eaf31e`（2026-10-25「升级 JDK 25 并同步运行环境文档」） |
| 操作系统 | Windows 11，amd64 |

## 4. FableUI 0.0.4 对接事实

- **无 i18n 机制**：全库检索 `ResourceBundle` / `messages_` / `i18n` 零命中 → 文案必须走应用层 `I18n` 门面（文档 §15 第 12 条已预判），不要指望框架提供。
- **依赖极薄**：仅 `jna` + `jna-platform` 5.19.1（**编译期硬依赖**，`WindowController` 会加载 `NativeWindowSupport` → jlink / jpackage 必须带 JNA），JUnit 5 仅 test 范围。
- **类前缀两套**：`com.fable.components` / `com.fable.layout` 用 `F*`（`FTable`、`FSplitter`、`FTree`、`FDropdown`、`FRow`…）；`core` / `laf` / `config` / `theme` 保留 `Fable*`（`FableUI`、`FableLookAndFeel`、`FableThemeColors`、`FableLog`…）。写代码前对照源码，不要凭记忆。
- **双侧工作台所需控件齐备**：`FTable` + `FTableModel` + `FTableColumn`、`FSwitch`、`FDropdown`（分支浮层可复用）、`FSplitter` / `FSplitterPanel`、`FTree`（支持节点图标与展开箭头 provider）、`FPathField`、`FFileDialogs` / `FFileChooser`、`FMessageBox`、`FTitleBar`（含插槽）、`FTabbedPaneUI`，以及 `com.fable.layout` 的 `FRow` / `FCol` / `FStack` / `FContainer` / `FHeader` / `FFooter` / `FAside` / `FMain`。
- **颜色走主题**：`FableThemeColors` + `theme.css`。语义色作**文字前景**必须用 `semanticTextColor` 派生变体（基色当文字达不到 4.5:1），作**填充**才用基色。
- **字体族判断**不能用 `getAvailableFontFamilyNames()` 集合匹配（中文 Windows 返回本地化族名），要用 `new Font(family, PLAIN, n).getFamily(Locale.ENGLISH)` 比对。
- FableUI 自带 `FableLog`（debug 默认静默、warn 单行 stderr）。**FableCode 用自己的 `AppLog` 体系，两者不混用。**

## 5. 已拍板决策

| 日期 | 决策 | 影响 |
|---|---|---|
| 2026-10-25 | JSON 库选 **Jackson** | 全部序列化统一 `ObjectMapper`；**不得再引 Gson** |
| 2026-10-25 | FableUI 作为 Maven 依赖接入 | `io.github.yannexus:fableui:0.0.4`，已可解析 |
| 2026-10-25 | 项目版本号 `1.0-SNAPSHOT` → `0.1.0` | 与 `jpackage --app-version 0.1.0` 对齐 |
| 2026-10-25 | 长期记忆目录 `.mem/` | 与 FableUI 的 `.memory/` 区分 |
| 文档 v0.8 | 首期仅英文 en-US；JDK 25；`java.util.logging`；`ResourceBundle`；调系统 `git`；`jpackage` 便携目录 | 见开发文档 §3 |

## 6. 硬边界（违反即返工）

完整清单见 `.mem/MEMORY.md`「架构硬边界」与开发文档 §2.1 / §12。最容易踩的四条：

1. **UI 层四不许**：不许解析 JSON-RPC、不许执行 git、不许直接读写 `acp/acp.json`、不许硬编码任何用户可见字符串（含 tooltip / `AccessibleName` / 空状态 / 错误摘要）。
2. **`acp/acp.json` 写入纪律**：启动只读、不建目录、不写文件；GUI 首次保存才按需创建；原子写入（临时文件 + rename）+ 一份 `.bak`；保存前比 mtime 检测外部修改，冲突默认「取消」；只读写 `acp.json` 与 `.bak`，不扫描目录。
3. **日志不阻塞、不泄密**：UI / ACP 读线程 / Git 线程零磁盘 IO，统一进有界队列（默认 8192）由单 writer 落盘；写入前脱敏；日志只记 message key 与参数，**不记 `I18n.get()` 的返回值**。
4. **Git 受控**：固定参数、禁拼接用户输入、必须超时、不在 UI 线程跑；切分支前检查「未提交更改 → 确认」与「Agent 任务运行中 → 阻止」；`GitService` 是唯一状态源。

## 7. 下一步执行顺序

### 7.1 M0 收尾（半天，纯构建与骨架，无业务逻辑）

1. 补 `pom.xml`：`maven.compiler.release=25`（替换现在的 `source/target`）、固定 `maven-compiler-plugin` / `maven-surefire-plugin` 版本、`maven-resources-plugin` 的 `encoding=UTF-8`、Jackson（`jackson-databind`）。
2. ~~`git init` + 首次提交~~ **已完成**：`master` 分支、私有远端 `origin`，首提交 `3d03cb1`。后续每次收尾按「改完 → 更新记忆 → 提交 → 推送」四步。
3. 建 `src/main/java/com/fablecode/` 包骨架（按文档 §5：`ui` / `acp` / `acp/protocol` / `agent` / `workspace` / `git` / `i18n` / `persistence` / `logging` / `runtime`）。
4. 建资源：`acp.default.json`（OpenCode 模板，字段与文档 §9.1 一致）、`i18n/messages.properties` + `messages_en.properties`（初始 key 集）、`icons/`。
5. **验收**：`mvn clean compile` 通过；`release=25` 生效（`javap -v` 看 class 文件主版本 69）。

### 7.2 M1 ACP 原型（不碰 GUI，本项目风险最高的验证点）

按文档 §6.2 顺序：加载 `acp.json` → 检查命令可执行 → 启子进程 → `initialize`（带 `protocolVersion` / `capabilities` / `info`）→ `session/new`（`params.cwd` 绝对路径）→ `session/prompt`（`prompt` 必须是内容块数组，不是字符串）→ 收 `session/update` → 权限往返 → 取消 → 退出清理。同步落地 `APP` / `ACP` / `AGENT_STDERR` / `PROCESS` 四通道日志与 `I18n` 门面。

**验收**：完成至少一次端到端任务（例如让 Agent 读项目里一个文件并解释用途），且日志能定位这次请求的完整往返与配置来源。**只看「命令能启动」不算通过**（文档 §7 明确要求）。

### 7.3 之后

M2 桌面聊天 → M3 审批与活动 → M4 持久化 + Git 面板 + Agent 配置 GUI → M5 分支快捷切换 → M6 便携版。详见文档 §13 里程碑表。

## 8. 未决问题（需用户确认）

1. **FableCode 是否沿用 FableUI 的「禁用 Swing 原生布局管理器」约定**（`BorderLayout` / `BoxLayout` / `GridLayout` / `FlowLayout` / `GridBagLayout` 一律用 `com.fable.layout` 替代）。建议沿用，保持同源风格；但这是 FableUI 自己的仓库约定，未确认前不擅自套用。
2. **开发文档 §9.2 的 `settings.json` 示例缺 3 个键**：`logging.maxPayloadLogKb`、`maxRollFiles`、`stderrMaxTotalMb`（§10.9 配置表里有定义）。按 `.agents/RULES.md` 第 4 条应补齐并同步，本轮未改文档。
3. **`acp/` 目录在 jpackage 产物中的位置**：是打包后手动复制，还是 `jpackage --app-content` 注入，还是发布包不预置、完全靠 GUI 首次保存创建（文档 §15 第 16、20 条）。需实测后定。
4. **`pom.xml` 是否立即改为 `maven.compiler.release=25`**：文档要求 `release`，现状是 `source`/`target`。两者在「不引 `--release` 时可能误用新 JDK API」上有实质差别，建议改；改前确认。
5. **OpenCode 版本与 ACP 能力范围**：`opencode acp` 是否只要 `acp` 一个参数、是否有 `--version` 可读、权限请求与取消的具体形态。M1 首要任务。

## 9. 风险与坑

- **JDK 版本必须三处一致**：编译、jlink、jpackage 全用同一 JDK 25，混用会 `UnsupportedClassVersionError`。FableUI 也是 `25` 编译，无差异。
- **子进程 stdout 只走协议**：任何调试输出混入 stdout 都会破坏 JSON-RPC 流；stderr 必须**异步**读，否则缓冲区写满导致子进程挂起。
- **`env` 不存密钥**：GUI 需提示，日志只记键名。模型密钥交给 CLI 自己管理。
- **Windows 路径与空格**：进程启动参数按数组原样传递，禁止过 shell 二次解析。
- **`.properties` 编码**：Java 9+ 的 `ResourceBundle` 默认 UTF-8；**不要**回退到 `Properties.load(InputStream)` 的 ISO-8859-1 老路径。
- **`MessageFormat` 单引号要双写**（`It''s`），资源评审逐条检查。
- **查本地 Maven 仓库先看 `settings.xml` 的 `localRepository`**（本轮已因此误判一次「FableUI 未安装」）。
- **不要把 FableUI 的能力当已知**：用某个组件前读 `D:\IdeaProjects\FableUI` 源码与 `docs/USAGE.md`，类名对不上就去源码找，不臆造方法。

## 10. 交接检查清单（下一位接手先跑这五条）

1. `java -version` → 是否为 25；`mvn -v` → JDK 与 Maven home 是否正确。
2. `Select-String -Path D:\apache-maven-3.9.9\conf\settings.xml -Pattern localRepository` → 确认真实本地仓库路径。
3. `mvn -B dependency:resolve` → 是否仍 BUILD SUCCESS。
4. 读 `.mem/MEMORY.md`（10 分钟）→ 掌握硬边界与待办。
5. 读 `docs/fablecode开发文档.md` 的 §2（架构）、§6（ACP）、§8（界面）、§9（配置）、§10（日志）→ 再动代码。

## 11. 相关文档与记忆索引

| 文件 | 内容 |
|---|---|
| `docs/fablecode开发文档.md` | 唯一权威设计文档（v0.8，18 章） |
| `.mem/MEMORY.md` | 长期事实：技术栈、环境基线、FableUI 事实、决策、硬边界、待办、风险 |
| `.mem/2026-10-25.md` | 本日流水：文档通读、环境核对、源码核对、决策、验证 |
| `.agents/RULES.md` | 9 条工程规约 |
| `D:\IdeaProjects\FableUI\docs\USAGE.md` | FableUI 公开 API（权威） |
| `D:\IdeaProjects\FableUI\.memory\MEMORY.md` | FableUI 侧事实（类前缀、主题色、布局约定、踩坑） |
