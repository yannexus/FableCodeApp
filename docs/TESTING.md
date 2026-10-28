# FableCode · 测试清单（TESTING.md）

> 整理自 `DESIGN.md` §14。用于指导开发与验收；测试新增/变更时同步更新本文。执行方式以对应里程碑的单元/手动测试为准。

## 自动化实测（OpenCode ACP 与日志）

```powershell
# 单元测试 + ACP 握手/建会话；未安装 opencode 时自动跳过实测用例
mvn -B test

# 完整提示词往返（会产生一次模型调用；免费模型上游可能重试）
$env:FABLECODE_LIVE_PROMPT='true'
mvn -B test -Dtest=OpenCodeAcpLiveTest#promptRoundTrip

# 权限审批往返（在临时目录写 opencode.json，强制 bash 命令审批）
$env:FABLECODE_LIVE_PERMISSION='true'
mvn -B test -Dtest=OpenCodeAcpLiveTest#permissionRoundTrip

# 权限等待中取消（断言 stopReason=cancelled）
$env:FABLECODE_LIVE_CANCEL='true'
mvn -B test -Dtest=OpenCodeAcpLiveTest#cancelRoundTrip

# 端到端：读取 AcpClient.java 并解释用途；验证用户配置来源日志
$env:FABLECODE_LIVE_E2E='true'
mvn -B test -Dtest=OpenCodeAcpLiveTest#readsProjectFileAndExplains

# 命令行原型（日志写到 target/cli-home/data/logs）
.\scripts\run-cli.ps1 -Prompt "Reply with exactly the single word PONG. Do not use any tools."
```

- 实测用例位于 `src/test/java/com/fablecode/acp/OpenCodeAcpLiveTest.java`。
- 默认只验证 `initialize` 与 `session/new`，不依赖模型认证；完整往返与权限/取消/端到端用例需显式开启环境变量。
- 握手与提示词用例使用 `src/main/resources/acp.default.json`；端到端用例在 JUnit 临时目录创建 `<appRoot>/acp/acp.json`，验证用户配置加载，**不会**在项目根目录创建或修改 `acp/`。
- 权限/取消用例在临时项目写入 `opencode.json`，把 bash 权限设为 `ask`，从而强制真实权限请求。
- 实测会初始化 `target/test-logs/acp-live/` 文件日志，并断言 `ACP` / `PROCESS` / `APP` 通道真实落盘与配置来源。
- 日志自动化覆盖：密钥脱敏、四通道写入、`ERROR` 汇总、级别过滤、按日切分、按大小滚动。
- 日志尚未自动化覆盖：队列满丢弃计数、保留期/总量清理、只读降级、多线程并发交错。
- 失败时先确认 `opencode acp --help` 可执行、CLI 认证/模型可用，再排查协议。

## ACP 协议

- [x] 正常初始化与新建会话。
- [x] 请求 ID 匹配与响应错误。
- [x] 多条通知连续到达。
- [x] 分块输出、无效 JSON、stdout EOF。
- [x] Agent 在初始化前或任务中退出。
- [x] 权限请求批准与拒绝。
- [x] 任务取消与进程强制终止。

## GUI

> M2 工作台壳层（双侧活动栏、Workspace / Agent Session、右侧 Git、分支条）与对话流（消息、代码块、工具活动行、输入器）已实现，均使用模拟数据；真实发送、深层文件树、关闭窗口属于 M1/M2 逻辑阶段的验收项。下方对话流条目对应 2026-10-28 的实现。

- [ ] 长文本与代码块不阻塞窗口（流式增量需批量合并后再测；旧 UI 的 51 ms 结论已随代码删除作废）。
- [ ] 快速连续事件不造成消息错序（接 ACP 后验证）。
- [ ] 真实提示词往返（发送 → 流式 → 结束）。
- [ ] 对话区错误态与失败重试（待 M3）。
- [x] `scripts/check-i18n.ps1` 通过；`I18nKeys` 全量 key 存在性测试通过。
- [x] 输入框可见、可通过 Enter / Ctrl+Enter 发送，Shift+Enter 换行。
- [ ] 工作区树可逐层展开深层目录与文件（惰性加载；当前为模拟树）。
- [ ] 切换工作区不会把任务发送到错误目录。
- [ ] 关闭窗口时有运行中任务也能退出 Java 进程（关闭编排待 M2 逻辑阶段重建）。
- [x] 左右活动项可切换 Workspace / Agent Session / Git，并再次点击收起对应内容面板。
- [x] 分支条正确显示当前分支与脏状态。
- [ ] 非 Git 仓库时分支条隐藏。
- [ ] 分支名过长省略显示，悬停可见全名。
- [ ] 分支列表搜索能过滤本地分支；当前分支高亮正确。
- [ ] 切换成功后文件树与右侧 Git 面板同步刷新。
- [ ] 未提交更改时切换弹出确认，取消后分支不变。
- [ ] Agent 任务运行中切换被阻止，提示文案可读。
- [ ] 切换失败时保持当前分支并显示错误。
- [ ] 快速连续点击分支条不产生并发切换请求。
- [x] 左侧面板收起/展开后，分支条状态与宽度正确恢复。
- [x] JDK 25 启动脚本带 `--enable-native-access=ALL-UNNAMED`，控制台无 JNA restricted method 警告。

### 对话流与输入器（2026-10-28 起，模拟数据 / 未接 ACP）

- [x] Markdown 子集：段落、标题、无序/有序列表、围栏代码（语言 + 文件名）、行内代码、加粗渲染正确（`MarkdownParserTest` 10 项）。
- [x] 不支持的语法（链接、斜体、表格）降级为可读文本，不丢内容。
- [x] 未闭合围栏与未闭合行内标记按流式中间态处理，不抛异常、不吞后文。
- [x] 代码块：文件名 + 语言 + Copy；Copy 后 1.6 s 内显示 Copied；长行横向滚动不折行；超过 18 行块内滚动。
- [x] 工具活动行：单行摘要（图标 + 名称 + 目标 + 状态 + 耗时），状态不只靠颜色（文案同时给出结论）；有详情时可点击展开/收起。
- [x] 用户消息只有正文使用轻底色气泡，角色行不进气泡；Agent 消息不加卡片。
- [x] 消息流默认贴底；用户上滚后暂停跟随、滚回底部自动恢复；内容变高不会被误判成「用户上滚」。
- [x] 输入器：空白禁用、Enter / Ctrl+Enter 发送、Shift+Enter 换行（`ComposerPanelTest` 12 项）。
- [x] 输入器自动增高（52 → 200），超长草稿内部滚动且高度有上限。
- [x] 运行中主按钮为 Stop 且宽度不变；取消中禁用；无会话时保留草稿但禁用发送。
- [x] IME 组合期间 Enter 不发送（监听 `InputMethodEvent` 的已提交字符数）。
- [x] 会话头、标题栏摘要与状态栏三处状态一致（同一 `ConversationState` 驱动）。
- [x] 1440×900 / 960×640 / 125% / 150% 截图比对，无裁切与重叠。
- [ ] 流式增量批量合并与 Jump to latest（待接 ACP，原型待补）。
- [x] 抽屉默认收起；状态栏 Logs / Activity 点击展开对应页并高亮，再次点击收起；Collapse 按钮收起；开合不抢输入焦点。
- [x] 抽屉展开高度 200、关闭后高度归零且输入器回到原位（`DrawerPanelTest` 4 项）。
- [x] 日志过滤：级别按「不低于」、通道精确匹配、Clear view 只隐藏当前视图（`LogsPaneFilterTest` 4 项）。
- [x] 日志正文等宽不折行、长行横向滚动；Follow 勾选时自动贴底；Export 禁用并有 tooltip（导出尚未实现）。
- [ ] 活动页按工具调用 ID 原地更新同一行（待接 ACP 事件）。
- [x] 行内审批块就地插入在触发它的工具活动之后，不覆盖会话、不抢焦点（Headless 下核对组件与回调）。
- [x] 操作行只有协议给出的选项：无选项时只剩 `Cancel request`，不虚构批准（`InlineApprovalBlockTest`）。
- [x] 视觉顺序 = Tab 顺序：Cancel → Reject → 自定义 → Always allow → Allow once（`InlineApprovalBlockTest`）。
- [x] 点选项回传原始 `optionId`；Cancel 走独立回调（cancelled ≠ rejected）（`InlineApprovalBlockTest`）。
- [x] 决定后审批块就地换成结果行并保留在会话中，`requestId` 一并回传给应用层（探针实测）。
- [x] 会话头 `Review request` 只在有待处理请求时出现，处理后立即消失（探针实测）。
- [ ] 长请求在详情区滚动、操作行不被挤出（已实测 6 行命令；>240 时的滚动条外观待评审）。
- [ ] 小窗口（960×640）下整块高于可视区时需滚动才能看到操作行（D-011，待评审确认是否接受）。

- [ ] 日志「复制选区」与「导出诊断」（导出需真实实现后才启用）。


## UI 优先阶段验收（ADR-013）

> 本阶段只验证界面骨架、状态与交互；权限、持久化、Git 切换等真实逻辑在后续阶段验收。

- [ ] M2 工作台所有主面板可到达、可收起/展开，中央聊天区状态不丢失。
- [ ] M3 对话流行内权限审批块、活动列表、错误/通知展示可用模拟数据完整渲染。
- [ ] M4 Agent 配置页面、Git 暂存/未暂存分区、设置页入口可完整导航。
- [ ] M5 分支选择浮层、搜索、当前分支高亮、切换确认框可完整渲染。
- [ ] 空态、加载态、错误态、长文本滚动均有明确视觉反馈；空态「Explain this repository」只填草稿并聚焦输入器，不自动发送。
- [ ] 100% / 125% / 150% 缩放下主要界面不截断；截断处有 tooltip。
- [ ] 键盘焦点顺序、Enter/Escape 行为与可访问名称完整。
- [ ] 模拟数据仅用于 UI 评审，生产路径未将模拟结果误报为真实能力。

### 原型一致性（强制，见 `docs/UI_DESIGN.md` §16）

- [ ] 八个原型场景（标准 1440 / 960×640 / 空会话 / 长消息 / 运行中 / 行内审批 / Git / 设置）在实现中均可复现。
- [ ] 骨架与默认态一致：左 Workspace 展开、右侧 Git 收起、底部抽屉收起。
- [ ] 几何一致：标题栏 40、状态栏 24、活动栏 48、左面板 256、右面板 288、消息列 840、抽屉 200（偏差 ≤2 px）。
- [ ] Token 一致：背景四级、边框两级、文本三级、accent/success/warning/danger 取值与用途符合 §16.3。
- [ ] 无渐变、无玻璃拟态、无发光；阴影只出现在浮层。
- [ ] 全部偏差已登记在 `docs/HANDOFF.md` §7.4，未登记偏差按缺陷计。

## 国际化

- [ ] 所有 UI 文案来自 `messages_en.properties`，代码中无硬编码英文字面量（可用静态扫描规则检查）。
- [ ] 缺失 key 时显示 key 本身并记 `WARN`，界面无空白按钮或 `!key!`。
- [ ] `MessageFormat` 占位符在含单引号、含花括号的参数下正确渲染。
- [ ] 系统提示（分支切换、取消、错误摘要）通过 key + 参数渲染，日志只记录 key 与参数。
- [ ] Agent 返回的文本、代码、命令、路径、分支名不被翻译。
- [ ] `ui.locale` 为 `en-US` 时正常加载；非法值回退 `en-US` 并记录 WARN。
- [ ] 在 100% / 125% / 150% 缩放下英文文案不截断或截断处有 tooltip。
- [ ] 逻辑字体使用正确，无硬编码物理字体名。
- [ ] 伪本地化冒烟（可选）：替换为带重音与扩展长度的伪文本后界面布局不崩溃。
- [ ] `.properties` 按 UTF-8 读取，非 ASCII 字符正确显示。

## ACP Agent 配置

- [x] `acp/acp.json` 存在且合法时正确加载，日志记录来源为 user 与实际路径。
- [x] `acp/` 目录缺失时加载内置默认，日志记录来源为 builtin，设置页有提示。
- [x] `acp/` 目录存在但 `acp.json` 缺失时行为与目录缺失一致。
- [x] `acp.json` 语法错误时回退内置默认并记 WARN（含路径）。
- [ ] `acp.json` 的 agents 为空或字段类型错误时回退内置默认。
- [ ] `defaultAgent` 引用不存在的 id 时回退第一个 enabled 条目。
- [ ] `settings.json` 的 `activeAgent` 引用不存在的 id 时正确回退。
- [ ] 应用运行期间不修改 `acp/acp.json`；退出后文件内容与修改前一致（无 GUI 保存时）。
- [ ] 应用不自动创建 `acp/` 目录；目录不存在时启动正常。
- [ ] 应用根目录或 `acp/` 只读时启动正常；「打开配置文件」降级为复制路径或展示期望路径。
- [ ] `acp/` 目录下无关文件不被加载，也不影响启动。
- [ ] 点击「重新加载 Agent 配置」后，新建会话使用新配置，运行中会话不受影响。
- [ ] `command` 相对名通过 PATH 解析；绝对路径不存在时给出可读错误。
- [ ] `args` 含空格与引号时按数组原样传递，不被 shell 二次解析。
- [ ] `env` 键值正确注入子进程；日志中不出现 `env` 的值。
- [ ] 设置页可添加新 Agent，保存后 `acp.json` 内容正确，重启后仍存在。
- [ ] 编辑 `displayName`/`command`/`args`/`env`/`enabled` 后保存，文件与列表一致。
- [ ] 删除当前默认或 `activeAgent` 引用的 Agent 时提示，保存后正确回退。
- [ ] id 重复、id 非法字符、command 为空、args 含 null 时，保存被拦截并就地提示。
- [ ] 首次保存时 `acp/` 目录不存在，正确创建目录与文件。
- [ ] 保存时保留 `acp.json.bak`；用 `.bak` 可人工恢复。
- [ ] 保存过程中模拟磁盘满或权限失败，原文件不被破坏，界面保留未保存状态。
- [ ] 手动修改 `acp.json` 后点击保存，弹出外部修改提示；取消不覆盖、重新加载放弃本地修改。
- [ ] 只读目录下 GUI 进入只读模式，按钮禁用，启动与加载正常。
- [ ] 「检查命令」对不存在的命令返回失败提示，不阻止保存。
- [ ] 全部 Agent 禁用时，Agent Session 面板显示空状态并可跳转设置。
- [ ] 保存成功后新建会话使用新配置，运行中会话不受影响。

## 日志

- [ ] 高频日志（如 10 万条/分钟）下 UI 不卡顿，协议线程不被磁盘 IO 阻塞。
- [ ] 队列满时按级别丢弃并累加计数，WARN/ERROR 不丢失。
- [ ] 按日切分与按大小滚动均正确，保留策略能清理旧文件。
- [ ] 构造含 API Key、Bearer 头、敏感环境变量的报文，断言日志文件中不出现原始值。
- [ ] 默认配置下用户消息内容不落盘。
- [ ] 子进程 stderr 大流量时不阻塞协议流，且日志总量受限。
- [ ] `data/logs` 只读或磁盘满时应用继续运行，UI 有可见提示。
- [ ] 应用关闭后日志尾部完整，writer 线程退出。
- [ ] 导出诊断包可解压、内容脱敏、不含工作区源码。
- [ ] 多线程并发写日志不出现交错乱行。
- [ ] 每次分支切换在 `GIT` 通道留下请求、结果两条可配对记录。
- [ ] 被阻止的切换记录阻止原因，且不因级别配置丢失。
- [ ] **应用启动日志中的 Java 版本与预期 JDK 25 一致。**
- [ ] **日志中不出现 `I18n.get()` 的返回值，只出现 key 与参数。**
- [ ] 每次保存产生可配对记录：保存请求、结果、备份写入。
- [ ] 外部修改冲突记录检测结果与用户选择。
- [ ] 校验失败记录字段名与原因，不记录 `env` 值。

## 便携版

- [ ] 无 JDK 环境可运行。
- [ ] 路径包含空格和非 ASCII 字符。
- [ ] CLI 未安装、配置错误、认证失败。
- [ ] `git` 未安装或版本过低。
- [ ] 目录只读、日志过大、意外退出。
- [ ] **`jpackage` 运行时目录中 `release` 显示 `JAVA_VERSION="25"`。**
- [ ] **在 JDK 25 下编译并在打包环境中启动，功能与开发环境一致。**
- [ ] **干净环境启动后英文文案完整，无缺 key。**
