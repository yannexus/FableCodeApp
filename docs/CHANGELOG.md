# Changelog

本项目遵循 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/) 的格式约定，版本号遵循 [Semantic Versioning](https://semver.org/lang/zh-CN/)。

## [Unreleased]

### 新增
- **中央区改为页签布局（2026-10-30，原型）**：`design/ui-prototype.html` 的中央区从「单一聊天视图」改为页签容器，Agent 会话、代码文件与设置共用同一条页签栏。本次只改原型与设计文档，Java 侧未实现。
  - 页签栏：36 高常驻在中央区顶部；三类页签混排；激活页签用 canvas 底色 + 顶部 2 px 强调条，并盖住栏的下边框。
  - 打开路径：文件树点文件 → 只读预览页签（同一路径复用，不重复开）；Agent sessions 点会话 → 打开/聚焦会话页签；页签栏 `+` → 新建会话；进入设置 → 设置页签（记住上次分区）。
  - 管理：`×` 或中键关闭；关闭激活页签后接续相邻页签；右键页签或栏尾 `⋯` 打开菜单（Close / Close others / Close all + 已打开页签列表可跳转）；关完最后一个页签进入 `No open tabs` 空态，页签栏与 `+` 保留，避免没有回来的入口。
  - 文件页签：面包屑 + 行号 + 轻语法着色（Java / properties / XML）+ Modified 徽标；只读，不做编辑、保存与 diff。
  - 左栏联动：已打开的文件/会话有「已打开」标记，当前页签在左栏高亮；页签切换不重建会话，草稿与运行状态跟随会话。
  - 评审场景：新增 `#tabs`（1 个会话 + 3 个文件页签）；切换场景会重置页签栏，保证每个场景可复现。
  - 文档：`UI_DESIGN.md` 新增 §3.4（页签规则），同步 §2 职责表、§3.1 线框、§5.2/§5.3、§13、§14 验收矩阵、§15.2/§15.3（`TabStrip` 需 DIY）、§16.3 对齐清单。
  - 结构：新增 `prototype/js/04-tabs.js`，页签样式并入 `prototype/css/03-shell.css` §3.5；`04-shell.js` / `05-settings.js` / `08-scenes.js` 改为经页签驱动中央区。
- **设置页（2026-10-28，M4）**：Agents / Logging / About 三页 + Agent 编辑弹窗，以及在原型中补齐的四种状态设计。
  - **原型先行（本次新增规则）**：只读态、未保存态、校验失败态、空列表态原本在原型里只是 `hidden` 元素或仅有一条 CSS，没有可见实例。按新规则先在 `design/ui-prototype.html` 补齐四个场景并在场景切换器与 URL hash 中可复现（`#settings-readonly` / `#settings-dirty` / `#settings-invalid` / `#settings-empty`），再移植 Java。同步把「原型没有的界面先补设计再实现」写进 `UI_DESIGN.md` §16.5 第 0 步。
  - 设计修正：只读横幅承诺「you can still copy the path」，但原设计的路径行仍只有 `Reload` + `Open` → 改为只读时 `Open` 换成 `Copy path`（`Reload` 保留），承诺与入口对齐。
  - `ui/settings`：`SettingsView`（左导航 200 + 右侧内容列限宽 840 居中）、`SettingsNav`、`SettingsBody`（纵向滚动、宽度跟随视口）、`SettingsPage`、`AgentsPage`、`LoggingPage`、`AboutPage`。
  - Agents：配置路径行（图标 + 等宽路径 + 来源徽标 + Reload/Open）、只读横幅、五列只读表格（Name / ID / Command / Default 圆点 / Enabled 开关）、工具栏五项、保存区（Unsaved changes + Cancel + Save）。
  - Logging：按「即时生效 / 下次启动生效」分组；级别与 ACP 级别用分段控件，缓冲行数与轮转用紧凑数字框；协议报文与会话内容两个开关**默认关闭**（隐私优先）；目录行 Copy path + Open。
  - About：运行信息键值表（版本 / 运行时 / 平台 / 配置文件 + Copy path / 日志目录 + Open / 语言 + Read-only 徽标）与第三方许可表；语言只读，不做无效切换器。
  - `AgentEditDialog`：宽 640，字段 id / displayName / command（含 Check command）/ args（每行一个、原样保存不按空格拆分）/ env（键值行 + Remove + Add variable，提示不存密钥）/ enabled；校验失败保留输入、错误显示在字段下方、弹窗不关闭。
  - 控件：`MiniButton`（24 高）、`SegmentControl`、`SwitchToggle`（30×17 自绘，避开框架焦点内边距把设置行撑高）、`TokenBadge`、`RadioDot`、`SettingLabel`、`ConfigPathRow`、`ReadOnlyBanner`、`AgentTable`；共享 `ui/component/WrapText`（按宽度折行的纯文本）。
  - 接线：`CenterHost` 在聊天与设置间互斥切换（切设置时收左面板与 Git 面板、关抽屉），`WorkbenchPanel` 的设置齿轮真正可用且可再次点击返回，`FableCodeWindow` 把状态栏切成「Settings · 分区」。`CenterPanel` 新增 `state()` 单点持有会话状态，返回聊天时状态栏不再被凭空重置。
  - 预览：`-Dfablecode.preview=settings-agents|settings-logging|settings-about|settings-readonly|settings-dirty|settings-empty`，`scripts/preview-ui.ps1` 同步。
  - 修掉的实现缺陷：`AgentTable` 行容器改用空布局（`FStack` 会用 0 首选高度把行压扁）、`LoggingPage` 把已本地化文案当 key 二次取（日志里 3 条 `i18n_missing_key`）、`AgentEditDialog` 正文滚动区未获 bounds 导致整片空白、并排两栏字段被压成 8px、About 键值行右侧按钮贴边（缺左右内边距）。
  - 测试：`SettingsViewTest` 12 项（导航、切页保状态、只读禁用与 Copy path 降级、开关标脏、空态、Logging 默认关闭、About 行数、args 原样、必填校验）；`mvn -B test` 114 项全绿；`check-i18n.ps1` 通过。
  - 偏差登记：`HANDOFF` §7.4 新增 D-014（设置页四种状态原型未画，已补）、D-015（只读态 Open → Copy path）。
- **conversation 模块（2026-10-28，M2 第二步）**：对话流与输入器从骨架变为可交互实现。
  - `ui/conversation/markdown`：`MarkdownParser` + `MarkdownBlock` / `MarkdownInline`——段落、标题、无序/有序列表、围栏代码（语言 + 文件名），行内代码与加粗；不支持的语法降级为可读文本；未闭合围栏/标记按流式中间态容忍，不吞内容。
  - `ui/conversation`：`ConversationView`（限宽 840、贴底跟随时用户上滚暂停、空态/消息栈切换）、`MessageBlock`（角色行 → 正文 → 工具活动；用户消息只有正文套轻底色气泡）、`RichTextView`（`TextLayout` 自绘换行、行内代码圆角底色、尾部流式光标）、`CodeBlock`（文件名 + 语言 + Copy 反馈 1.6 s、长行横向滚动、超 18 行内部滚动）、`ToolActivityRow`（34 高单行摘要 + 可展开脱敏详情）、`SystemNoteRow`、`ComposerPanel`、`ConversationState` / `ChatMessage` / `ToolActivity` 等展示模型（sealed `ConversationItem`）。
  - `ComposerPanel`：自动增高 52 → 200、Enter / Ctrl+Enter 发送、Shift+Enter 换行、IME 组合期间 Enter 不发送、空白禁用、运行中切 Stop（宽度按当前字体度量稳定）、取消中禁用、按状态切换提示与占位（`Message OpenCode…` / `Edit your next message…` / `You can draft your next message…`）、可访问名称与占位分离。
  - `ui/component`：`TextFit`（单行省略）、`IconHolder`（把 `Icon` 包成可布局组件，支持换图标/换色）。
  - `ui/icon`：新增 10 个 Lucide 图标（chevron-up、check-circle、alert、alert-circle、clock、pencil、code、copy、loader、info），路径取自原型 symbol。
  - 中央区 `CenterPanel` 改为「会话头 → 消息流 → 输入器」；会话头状态改由 `ConversationState` 驱动（无会话 / 就绪 / 运行中 / 等待审批 / 取消中 / 失败），标题栏摘要与状态栏同步刷新，避免上下显示不一致。
  - 空态改用原型文案（`Start a conversation` + `Ask {agent} to…`）。
  - 预览入口：`PreviewScenario` + `-Dfablecode.preview=standard|long|running|empty`，配套 `scripts/preview-ui.ps1`；生产启动不传该参数即为真实空会话（未连接）。
  - 测试：`MarkdownParserTest`（10 项）、`ComposerPanelTest`（12 项）；`mvn -B test` 71 项全绿（4 项实时用例按环境变量跳过）；`check-i18n.ps1` 通过；i18n 新增 30 个 key。
  - 截图比对：1440×900、960×640、125%、150% 四组；修掉 8 处偏差（消息列与输入器错位 48 px、气泡包住角色行、滚动不跟底、标题不加粗、代码块末尾被横向滚动条压住、标题栏/状态栏状态不一致、占位不随状态变化、高 DPI 下 Send 被裁成 "Se…"）。
  - 偏差登记：`HANDOFF` §7.4 新增 D-005（消息列文本宽 840 vs 原型 792）、D-006（代码块 18 行上限）、D-007（空态示例行动暂缺，因 `FEmpty.setExtra` 位置缺陷）、D-008（运行中 loader 不做旋转动画）。

- **行内权限审批块（2026-10-28，M3 UI 起点）**：`ui/conversation` 新增审批显示模型与视图。
  - 模型：`ApprovalRequest`（requestId / toolName / target / requestText / options / pendingCount）、`ApprovalOption`（保留协议 `optionId` 与原始文案）、`ApprovalOptionKind`（仅决定视觉权重，不参与应答）、`ApprovalDecision`、`ApprovalResult`；`ConversationItem` 从两种扩到四种。
  - `InlineApprovalBlock`：左 3px 警告竖条 + 右侧圆角；头部（图标底座 / 标题 / 风险说明 / pending 胶囊）；详情区（Tool、Target + 复制、Request 等宽原文、说明条，最大 240 内部滚动）；固定操作行（Cancel 在左，协议选项按「拒绝 → 自定义 → 始终允许 → 允许一次」右排）。
  - 决策语义按 `UI_DESIGN` §7.2：只渲染协议给出的选项，没有选项时只留取消；Cancel 走独立回调（cancelled），与拒绝选项区分；应答回传原始 `optionId`；未知选项按原文展示，不冒充 allow/reject。
  - 决定后审批块就地收起为 `ApprovalResultRow`（允许绿 / 拒绝红 / 取消与自定义中性，图标也区分，不只靠颜色），留在会话里供回溯。
  - 会话头新增 `Review request` 胶囊（仅在有待处理审批时出现，点击滚到该请求）；`ConversationView` 在有等待审批时把该条带入视野，而不是盲目贴底。
  - 预览：`ConversationFixtures.permission()` + `PreviewScenario.PERMISSION`（WAITING_APPROVAL + 抽屉展开 Activity）。
  - 测试：`ApprovalModelTest` 8 项、`InlineApprovalBlockTest` 4 项；`mvn -B test` 97 项全绿；`check-i18n.ps1` 通过；新增 17 个 i18n key。
  - 偏差：`HANDOFF` §7.4 新增 D-010（结果行暂无 Details）、D-011（小窗口下整块仍可能高于可视区）。

- **错误与通知展示（2026-10-28，M3 UI 收尾）**：对话流与状态栏补齐失败态的呈现与出口。
  - 模型：`ErrorSeverity`（info / warning / error）、`ErrorActionKind`（reconnect / retry / open logs）、`ErrorAction`（kind + i18n key）、`ErrorNotice`（severity / 摘要 key + 参数 / 影响说明 / 脱敏技术详情 / 动作列表，含 `sameAs` 内容比对用于去重）；`ConversationItem` 从四种扩到五种。
  - `ErrorNoticeBlock`：左 3px 语义竖条 + 右侧圆角，四段——摘要（语义色图标 + 加粗结论）、影响与下一步（`RichTextView` 换行）、可折叠技术详情（等宽、长行横向滚动、超 10 行内部滚动、`Copy details` 带 1.6 s 反馈）、动作行（`Open logs` 左 / `Show details` 中 / 主行动右）。错误不自动消失、不弹模态；动作只渲染模型给出的项，没有动作时只留说明与详情入口。
  - `SystemNote` 增加 `severity`：系统通知行按级别换图标形状（圆形 i / 三角 / 圆形感叹号）与文字色，原两参构造保留为信息级。
  - `CenterPanel.appendError` 跳过与上一条完全相同的重复提示，避免同一故障堆叠把对话推出视野；`ConversationView` 新增 `lastItem()` 与 `onErrorAction` 回调。
  - 状态栏新增常驻提示位（`StatusBar.setNotice`）：`LogSystem.isWritable()` 为假时显示「Logs are read-only; new entries stay in memory」，点击跳日志页；提示是按钮而非标签，键盘可达。
  - 修正 FAILED 状态下状态栏圆点仍为绿色（与标题栏红点矛盾）：新增 `StatusBar.State.FAILED`，会话状态到三处状态色的映射收敛到 `FableCodeWindow.statusStateOf`。
  - 预览：`ConversationFixtures.failed()` + `PreviewScenario.FAILED`，`preview-ui.ps1` 支持 `-Scenario failed`。
  - 测试：`ErrorNoticeBlockTest` 6 项；`mvn -B test` 103 项全绿（4 项实时用例按环境变量跳过）；`check-i18n.ps1` 通过；新增 11 个 i18n key。
  - 偏差：`HANDOFF` §7.4 新增 D-012（原型无错误块，形态按 §10 自定）、D-013（系统通知三档语义色）。

- **底部辅助抽屉（2026-10-28，M2 第三步）**：`ui/diagnostics` 落地，状态栏 Logs / Activity 按钮从禁用改为可用。
  - `DrawerPanel`：Activity / Output / Logs 三页签（图标 + 文案 + 激活下划线）+ Collapse；默认收起，展开 200（`WorkbenchMetrics.DRAWER_HEIGHT`），三个页只切可见性、保留各自滚动与过滤状态；开合不抢输入焦点。
  - `ActivityPane`：自绘五列（时间 78 / 状态图标 13 / 工具名 ≥52 / 目标自适应省略 / 耗时右对齐，行高 28），数据与对话流共用 `ToolActivity` 与 `ToolState`；运行中在耗时列显示状态文案，目标超长进 tooltip。
  - `OutputPane`：顶部说明「第三方 stderr、已脱敏、不显示 ACP 报文」+ 等宽只读正文（不折行、横向滚动）+ 空态。
  - `LogsPane`：读 `LogSystem.ringBuffer()`（不碰磁盘）；级别按「不低于」过滤、通道精确过滤、Follow 自动贴底、Clear view 只清视图不删文件、Open directory 打开真实日志目录、Export 因未实现而禁用并给 tooltip；等宽三列 + 消息（通道列按可见最长通道自适应，下限 9 字符），长行横向滚动、可复制选区；可见时 1.5s 增量刷新（只追加新事件，不整体重建）。
  - 状态栏接线：`syncPanelToggles` 只同步开合指示，不再顺手把状态文本重置成 Ready（旧实现会把「运行中」刷回「就绪」）。
  - 图标：新增 `trash`、`external`（Lucide，路径取自原型 symbol），共 34 个。
  - 预览：`DrawerFixtures`（活动 + Output 示例，仅 `-Dfablecode.preview=` 装载）；`PreviewScenario.RUNNING` 默认展开 Activity（与原型一致）。
  - 测试：`DrawerPanelTest` 4 项、`LogsPaneFilterTest` 4 项；`mvn -B test` 82 项全绿；`check-i18n.ps1` 通过；新增 13 个 i18n key。
  - 偏差 D-009 已关闭：通道列改为按可见内容自适应（初版写死 14 字符，只有短通道时也会把消息列推右约 36px）。宽度变化触发整篇重排，内容未变时保住当前阅读行。

### 修复
- **原型页签的两处缺陷（2026-10-30）**：
  - **页签关闭 `×` 不居中**：`<button>` 继承了浏览器默认 `padding:1px 6px`，`display:grid; place-items:center` 的图标被挤到内容框右侧——实测按钮 18×18、图标 12×12 时偏移为左 6 / 右 0（水平偏 3 px，垂直偏 1 px）。统一给纯图标按钮（页签关闭、窗口控制、活动栏、工具按钮）加 `padding:0`；修复后实测四边均为 3 px。窗口控制按钮原先偏左 9 px、活动栏图标偏左 2 px，属同一缺陷。
  - **左侧 New session 无响应**：Agent sessions 面板标题行的「+」与面板底部的 `New session` 从未绑定事件。改为统一 `data-new-session` 入口（与页签栏「+」、空态按钮同一函数），并在会话列表插入对应行：新会话同时出现在列表与页签栏，关掉页签后行仍在、点一下可恢复；场景切换时清理这些动态行，保证评审场景可复现。

### 变更
- **原型：拆掉多余的 New session，会话头收成一行状态（2026-10-30）**：
  - 删除 Agent sessions 面板底部的 `New session` 按钮与样式（`session-new` / `session-new-wrap`）：它与面板标题行的 `+` 完全重复，还白占 48 px 列表高度。新建入口收敛为两处——面板标题行 `+`、页签栏 `+`（空态里的 New agent session 保留）。
  - 会话头 76 → 34：删掉与页签重复的会话标题，只保留一行状态（圆点 + Agent + 状态 + Details + 待审批入口）；内边距 14/12 → 8/7，`Details` 22 → 18、`Review request` 胶囊 21 → 18（等待审批时头部不再跳 3 px），小窗内边距 7/6，详情浮层锚点 52 → 36。消息区多出 42 px。`#sessionTitle` 的写入一并删掉，避免留一个永远查不到的 DOM 引用。
  - 文档：`UI_DESIGN.md` §3.4 / §5.3 的入口描述收敛为两处；新增会话头几何（§4.2 字号例外、§6.1 规则、§16.3 量取项）。
- **Agent 弹窗补全协议格式（2026-10-29）**：`Protocol` 下拉此前 HTTP 组只有 `OpenAI-compatible chat` 一项，等于把「OpenAI 兼容」当成了全部 HTTP 形态，Claude 与 Responses 无处可选。
  - **HTTP 组补三项**：`OpenAI Chat Completions`（`openai-chat`）/ `OpenAI Responses`（`openai-responses`）/ `Anthropic Messages (Claude)`（`anthropic-messages`）。
  - **认证方式补 `x-api-key`**：Anthropic 不用 `Authorization: Bearer`，用 `x-api-key` 且必须带 `anthropic-version` 头。选 `anthropic-messages` 时自动预置该认证方式并换提示文案；用户手动改过认证方式后不再被覆盖（`data-touched` 标记）。
  - **`DESIGN.md` §9.1 补三种响应格式差异表**：端点路径、认证头、请求体关键字段、流式事件形状逐项对照，并点出三处最易接错的地方——系统提示位置三种都不同（`messages[]` 里的 system / 顶层 `instructions` / 顶层 `system`）、`anthropic-messages` 的 `max_tokens` 必填、`anthropic-version` 由适配器注入而非存配置。
  - `baseUrl` 只到版本段，路径由适配器按 `protocol` 拼接，避免换协议时端点拼错。
- **原型拆分为多文件 + 权限档位 + 任意服务商支持（2026-10-29）**：
  - **拆分**：`design/ui-prototype.html` 从 2836 行降到 1006 行，只剩 HTML 结构；样式拆到 `design/prototype/css/`（8 个文件，按 UI_DESIGN 章节分区，`01..08` 前缀即层叠顺序），脚本拆到 `design/prototype/js/`（10 个文件，`00..09` 前缀即依赖顺序）。用 `<link>` / `<script src>` 而非 ES module 与 `fetch`——后两者在 `file://` 下被 CORS 拦掉，双击打开必须仍可用。拆分只做物理切分，5 个场景重截与本改动前 `diffPixels=0`；JS 侧 91 个顶层声明跨文件零重名，`node --check` 全通过。
  - **会话级权限档位（新 §7.3）**：输入器操作栏在 Agent 选择器右侧新增档位芯片（`Ask every time` / `Allow file edits` / `Allow everything` / `Plan only`），列表由 Agent 声明、应用只回传 `modeId`；每档带一句后果说明，`Allow everything` 用危险语义（不是成功绿）并在选中后换警示文案；运行/审批/取消中禁用；与 Agent 浮层互斥展开；新增 `#perm-open` / `#perm-plan` 两个评审场景。
  - **任意 Agent 服务商**：新增 ADR-018，把接入拆成「传输 × 协议」两个正交维度（`stdio`/`http` × `acp`/`openai-chat`），配置条目改为按 `transport` 判别的联合体。`DESIGN.md` §9.1 重写配置模型（含 v1→v2 兼容推断规则、http 字段组、密钥只存环境变量名）；`UI_DESIGN.md` §9.2 补字段组切换规则。原型侧：Agent 编辑弹窗加 Transport 分段控件，`stdio` 组（command/args/env/protocol）与 `http` 组（baseUrl/model/headers/auth/protocol）共用同一弹窗；表格 `Command` 列改为 `Endpoint`，新增一条 HTTP 服务行作实例。
  - **修掉弹窗操作行被裁的缺陷**：`.modal-layer` 由 `absolute` 改 `fixed`（原包含块是 `.stage`，小窗口下弹窗底部操作行落到可视区外，违反 §9.2.1「操作行始终可见」）；`.modal-actions` 改 `position:sticky` 贴底。修前 1000×700 下 `Cancel / Save` 完全不可见，修后两侧窗口尺寸均可见。
- **原型补齐交互：Agent 增删改查、会话级 Agent 选择、权限选项（2026-10-29）**：
  - **Agents 工具栏此前只有 Edit 能开弹窗**，Add / Delete / Set as default / Check command 全是死按钮。现按 §9.2 补齐：`Add` 打开同一弹窗的空白态（标题与主行动都是 `Add agent`）；保存按服务端规则校验（id 必填 + `^[a-z0-9][a-z0-9_-]{0,63}$` + 唯一、command 必填），错误贴在字段下、保留输入、不关弹窗；通过后追加行并置未保存态。`Delete` 走确认弹窗（复用分支切换那套结构，主行动为危险样式）；`Set as default` 移动单选点；`Check command` 只探测可执行性（Checking → Found / Not found），不做模型调用。
  - **会话级 Agent 选择**（§6.3 新增规则）：输入器操作栏左侧新增 `OpenCode ⌄` 选择器，展开已启用 Agent 与 `Manage agents…`；运行中 / 等待审批 / 取消中禁用（进程已起，换 Agent 等于换会话）；切换后标题栏、会话头、`Details` 三处同步。
  - **权限选项改为数据驱动**（§7.2 原文「展示协议实际提供的 options，保留 optionId」，但原型此前写死四个按钮）：审批操作行由 `APPROVAL_PRESETS` 渲染，`Cancel request` 固定在最左、选项按协议顺序排列、主行动由 option 自己声明；左右方向键在选项间移动，Enter 只激活已聚焦按钮。新增两个评审场景：`Approval · custom option`（含应用不认识的 `Allow for this folder`，按原始名称展示）与 `Approval · no options`（只留 Cancel，说明文字改为「只能取消」，不再教用户点 Allow once）。
  - 确认弹窗泛化为 `showConfirm(config)`，分支切换与删除 Agent 共用，避免再复制一套结构。
  - **操作可用性联动**：Agents 工具栏的 Edit / Delete / Set as default / Check command 在没有选中行（或列表为空）时禁用，避免「点了没反应」；删到空会落到 `No agents configured` 空态，而不是留一张没有行的表。只读态下整排按钮保持锁定，不被这条联动解锁。
- **原型补齐 §6/§8/§10 要求的状态（2026-10-29）**：`design/ui-prototype.html` 此前只有「有改动」的 Git 面板、「就绪/运行/审批」三种会话状态，错误与降级路径没有实例，评审时无据可依。本次补齐：
  - **错误块（§10.1）**：新增 `failed` 场景——摘要（图标 + 结论）→ 影响与下一步 → 可折叠技术详情 → 动作行（Open logs 在左，Reconnect / Retry request 在右且只有 Retry 强调），左缘 3px 危险色竖条沿用审批块造型；会话状态点转红、输入器禁用并提示「Session closed · reconnect to continue」。
  - **状态栏常驻警告（§10.3）**：日志只保留在内存时，状态文字右侧常驻 `Logs are read-only · kept in memory`，可聚焦、点击跳 Logs 抽屉。
  - **Git 面板状态（§8.1）**：补 `git-clean`（干净工作区）与 `git-norepo`（非仓库）两个场景，分组与分支行按状态收起。
  - **会话详情浮层（§6）**：`Details` 此前是死按钮，现在展开技术 ID（Agent / Session ID / Workspace / Model / Started），标题行仍只保留「Agent · 状态」。
  - **工具活动行展开（§10）**：`.tool-detail` 此前只有静态展开态，现在点击工具行可折叠/展开，箭头随之翻转。
  - **Logs 抽屉（§10）**：级别 / 通道过滤、Follow、Clear 真正生效，带 `N of M lines` 计数与空态；`Export diagnostics` 因未实现而**禁用**（不伪报成功）。
  - **设置场景**：补 `settings-logging` / `settings-about` 两个评审场景（Java 侧早已实现，原型无法直接切换）。
  - 顺手修掉重复的 `.field-error` 定义、About 页 FableUI 版本号（0.1.1 → 0.1.2）。
  - **Review 栏改为换行**：场景从 12 增到 17 后，原 `overflow-x:auto` + 隐藏滚动条把右侧几个按钮（`Settings · unsaved` 之后）藏掉了，评审时点不到。改为 `flex-wrap` 多行 + 栏高自适应（`body` 改纵向 flex，舞台 `flex:1` 吃掉剩余高度，不再写死 `calc(100vh - 40px)`）。
- **color token 改为「CSS 单一来源」（2026-10-28，ADR-015）**：`fablecode-theme.css` 新增 `--fc-*` 应用命名空间（canvas / surface / raised / sunken / border / text / accent / success / warning / danger / 正文与代码专项色，共 20 个），`FableCodeTokens` 从 `static final Color` 字面量改为按点分键读取主题的方法（`canvas()` / `textMuted()` / `accentSoft()` …），代码里不再出现色值；`ComposerPanel` 里残留的 3 处 hover/危险字色字面量一并收进 token。渲染逐像素不变（1440×900 截图 `diffPixels=0`）。
- **字体族不跟随 `--font-family`**：框架会把 CSS 字体栈解析成单一已安装族（并要求显示中文，实际落到 Microsoft YaHei UI），会使拉丁文变成雅黑字形；正文与代码仍用逻辑字体 `Dialog` / `Monospaced`（带逐字回退），理由记入 ADR-015 与 `UI_DESIGN` §4.1。
- **跟进 FableUI 0.1.1 复查修复（2026-10-28）**：框架修复了 `FEmpty` 操作区盖住多行描述、`FSplitter` 折叠后拖拽预算/结构不变量、`FButtonUI` 加载指示器与度量同步、SVG 严格解析等问题；本项目用重建后的 0.1.1 重新编译验证（74 项测试全绿）。据此关闭偏差 D-007：空态按原型补回「Explain this repository」示例行动（点击只填草稿并聚焦，不直接发送，间距取框架常量 20 而原型 16）；更正 `ComposerPanel.ActionButton` 里关于 `FButtonUI.setMinWidth` 的过期注释（0.1.1 起对 PRIMARY 已生效，按钮宽度仍按当前字体度量现算以适配缩放）。新增 i18n key `ui.chat.empty_action`。
- **修复标题栏系统按钮底色与标题栏不一致**：`fablecode-theme.css` 补声明 `--title-button-background` / `--close-button-background`。框架内置主题里写的是 `var(--title-background)`，而 `var()` 在解析期就按内置主题定值，不跟随本文件的覆盖，导致三个按钮透出 `#26282B`（标题栏为 `#1C1D22`）。
- **测试**：新增 `FableCodeTokensTest`（3 项，反射校验 `KEY_*` ↔ `--fc-*` 双向一致、字体族为逻辑字体）；`mvn -B test` → 74 项，0 失败、4 跳过。
- **登记 FableUI 隐患 TD-001（2026-10-28，仅文档）**：`FButtonUI` 的布局/基线读 `getFont()`、绘制读 `metrics.fontSize()`，任何按钮**只调 `setFont` 不调 `setMetrics`**（或两者字号冲突）都会文字偏心——设置页三个 Save 按钮的「文案不居中」即此因。`TECH_DECISIONS.md` 新增「待办 · 技术隐患与清理项」章节记录成因、已踩现场、影响范围与四套候选修复方案（按钮工厂收敛 / 架构测试兜底 / API 顺序约定 / 上游修 `paintText`）；`UI_DESIGN.md` §4.3 补入强制顺序**先 `setFont` 定族、再 `setMetrics` 定字号**。
- **修掉 TD-001：按钮文字偏心（2026-10-29，FableUI 0.1.2 / ADR-017）**：`FButtonUI` 的布局与基线读 `component.getFont()`、绘制却读 `metrics.fontSize()`，两条路径一旦不一致（只调 `setFont` 不调 `setMetrics`，或先 `setMetrics(…13)` 再 `setFont(14)`），文字就被画进按另一个字号量出来的框里 —— 这就是设置页三个 Save 按钮「文案不居中」的根因，此前的补法是让两个 13 恰好相等。
  - **框架侧修复**（`FButtonUI`）：`paintText` 直接用 `component.getFont()`，`measureContentWidth` 同口径（与 `BasicButtonUI.layout` 一致，否则首选宽度按另一字号算会把文字裁掉），`resolveFont` 不再按度量派生；`updateMetrics` 只在字号真变时回写字体（改内边距 / 圆角不再撤销使用方 `setFont`）。
  - **应用层无需改动**：`UI_DESIGN.md` §4.3 的「先 `setFont` 再 `setMetrics`」强制顺序作废；三个 Save 按钮上的 `setMetrics(..., 13, ...)` 保留，作用回到「高度 / 内边距 / 圆角」。
  - **验证**：框架 `FButtonUITest` 新增 2 项逐像素等价用例（度量字号过期 / 只调 `setFont`），把 `paintText` 改回按度量派生会立刻失败；本项目 9 个场景重截 `diffPixels=0`（既有观感不变，修掉的是潜在陷阱）；`mvn -B test` 116 项全绿。

- **文字抗锯齿改为框架级能力（2026-10-29，ADR-016 → FableUI 0.1.2 / ADR-002）**：Swing 的 `Graphics2D` 默认不做文字抗锯齿（实测 13px 正文在屏幕上只有 1 种亮度级，即硬锯齿），此前靠 15 处 `FFormPainter.applyTextHints*` 逐个组件设置，漏一处就发虚。
  - **第一版（应用层）**：新增 `ui/theme/TextRendering` + `ui/component/TextSurfacePane`，主窗口 / 弹窗各包一层。验证 8 场景 + 弹窗逐像素一致（`diffPixels=0`）。
  - **下沉框架（最终形态）**：确认这套机制与业务无关后移植进 FableUI 0.1.2 —— `com.fable.paint.FTextAntialiasing`（三档 `-Dfable.text.antialiasing=platform|grayscale|off`，默认 `platform`）+ `com.fable.components.FTextSurface`（根容器，在 `paint()` 入口注入一次，子孙经 `Graphics` 继承）；`FTitleBar.paint()` 与 `FMessageBox` 由框架自己处理标题栏 / 消息框。
  - **应用层归零**：删除 `ui/theme/TextRendering`、`ui/component/TextSurfacePane`、`TextAntialiasingTest`；移除 14 处逐组件调用；主窗口与 `AgentEditDialog` 各留一行 `new FTextSurface(...)`，全项目再无抗锯齿相关代码。
  - **验证**：`pom.xml` `fableui.version` 0.1.1 → 0.1.2；8 个预览场景 + Agent 编辑弹窗在 `platform` 档下与改造前**逐像素完全一致**（`diffPixels=0`）；`grayscale` / `off` 档正文与标题栏同步变化。实测 `UIManager.put(KEY_TEXT_ANTIALIASING, …)` 与 `-Dswing.aatext` / `-Dawt.useSystemAAFontSettings` 均不生效，不能作为全局开关。
  - **测试**：`mvn -B test` → 116 项全绿（框架侧 361 项，新增 `FTextAntialiasingTest` 11 项 + `FTitleBarTest` 1 项）。

### 删除
- **现有 UI 代码整体删除（2026-10-27）**，准备按 `UI_DESIGN.md` + `design/ui-prototype.html` 重构：
  - `src/main/java/com/fablecode/App.java`（Swing 入口）
  - `src/main/java/com/fablecode/ui/` 全部 12 个文件：`FableCodeFrame`、`ChatPanel`、`WorkspaceTree`、`GitPanel`、`BottomPanel`、`AgentSessionPanel`、`ActivityBar`、`ActivityIcon`、`PermissionDialog`、`PermissionPrompt`、`AcpChatController`、`package-info`
  - `src/test/java/com/fablecode/ui/ChatPanelTest.java`、`PermissionDialogPreview.java`
  - `scripts/preview-permission.ps1`
  - 保留：`acp` / `agent` / `git` / `i18n` / `logging` / `runtime` 全部服务层代码与测试；`run-ui.ps1` 与 `.run/FableCode.run.xml` 仍指向 `com.fablecode.App`，新入口按同 FQN 重建后自动恢复可用。
  - 验证：`mvn -B clean compile` 通过；`mvn -B test` → 42 个用例，0 失败、4 跳过（删除前 44）。
  - 同步更新 `HANDOFF` §1/§2/§7.3、`ROADMAP` M2、`.agents/TODO` M2、`UI_DESIGN` §14/§15.2/§15.3、`.mem/MEMORY.md`，删除失效的类引用。

### 变更
- **文档权威划分（2026-10-27）**：`DESIGN.md` 升至 0.9，头部新增「文档权威划分（UI 部分）」：界面规范唯一来源为 `UI_DESIGN.md`，`design/ui-prototype.html` 为实现的视觉基线；`DESIGN.md` §4 / §8 / §16.5 降为服务契约与背景说明，冲突时以 `UI_DESIGN.md` 为准。§8、§16.5、§4 已就地加引用说明，§8.1.1 尺寸条目指向 `UI_DESIGN.md` §3.2 与原型取值。
- **原型基线（2026-10-27）**：`UI_DESIGN.md` 升至 1.3，新增 §16「原型基线与实现一致性（强制）」：三层分工与权威顺序、必须逐项对齐清单（骨架/几何/token/标题栏/消息流/审批/Git/分支/设置/抽屉/图标/文案）、允许偏差与偏差登记表、实现与评审七步流程、原型变更流程；§12/§13/§14 补入原型一致性要求（新增四行验收），§13 改为六步并加入「第 4 步不通过不进逻辑填充」。
- **原型头部**：`design/ui-prototype.html` 注释改为「implementation visual baseline」，指向 `UI_DESIGN.md` v1.3，并声明偏差登记规则。
- **执行约束同步**：`HANDOFF.md` 新增 §7.4「原型基线与偏差登记」（含登记表模板）与 UI 权威顺序；`ROADMAP.md` 阶段 A、`.agents/TODO.md` 增加原型一致性与偏差登记项；`TESTING.md` 新增「原型一致性（强制）」六条检查。
- **UI 设计（2026-10-27）**：权限审批由模态窗口改为**对话流内联审批块**；同步更新 `UI_DESIGN.md` §1.2/§2/§4.3/§6.4/§7/§11.3/§13/§14、`DESIGN.md` §8.3 与 M3 验收、`ROADMAP` / `HANDOFF` / `TODO` / `TESTING` / `USAGE` 的相关表述。
- **视觉原型**：新增 `design/ui-prototype.html`，按 `UI_DESIGN.md` v1.3 提供八组评审场景（标准 1440、960×640、空会话、长消息/代码、运行中、行内权限审批、Git、Agent 设置），仅用于评审，不接生产逻辑。
- **FableUI 能力评估**：新增 `UI_DESIGN.md` §15 与 `TECH_DECISIONS.md` ADR-014；明确标题栏/布局/分割器/树/表/标签页/表单/主题直接复用，对话流、行内审批、Markdown/代码块、分支浮层与 SVG 图标由应用层继承/组合实现。

### 新增
- **迁移到 FableUI 0.1.0（2026-10-27，第二步）**：
  - 依赖 `fableui 0.0.4 → 0.1.0`；删除自建 `SvgPathParser` / `LucideIcon`，图标渲染改为框架 `com.fable.icon`（`FableCodeIcons` 只负责把 `IconName` 路径注册进 `FIconRegistry`）。
  - 五类按钮回归 `FButtonUI`：Send（PRIMARY + 四态配色 + 30 高）、新建会话（无边框 + 1px 描边 + 32 高）、Details（无边框 21 高）、面板头工具按钮（无边框 28×28）、状态栏按钮（无边框 20 高 / 4px 圆角）；活动栏按钮 36×36 用 `FControlColors` 表达选中底色，2px 指示条仍由活动栏绘制。
  - 工作台改用 `FSplitter`：左面板 256（220–360）、右 Git 288（240–400）可拖动，折叠保留实例与宽度、分隔条自动隐藏 → 开合不再重建中央区。
  - 中央消息列与输入器改用 `FCenterColumn`（840 上限、留白 24/16），删除自写 `CenteredColumn`。
  - 空会话态改用 `FEmpty`（图标 28 + 标题 18 + 描述，关闭装饰插画）。
  - 主题补 `--title-height: 40px` / `--row-height*`：标题栏高度偏差（D-001）随之关闭。
  - **按原型逐项复核并修复 6 处偏差**：
    1. 标题栏内容被框架预留标题区挤到 73px → 空标题时收起该区域，并从 8px 起排（框架改动）；
    2. 分支条、新建会话按钮、Git 说明三处依赖 `ComponentListener` 手动定界，首帧为 0 宽 → 改 `FStack` 布局；
    3. 输入器列容器首帧 0 宽（同上）→ 改 `FStack` + 固定行高；
    4. 空态描述字号 14 → 13（新增 `FEmpty.setDescriptionFontSize`）；
    5. 无边框按钮首选宽度未计入内边距，Details 显示成 "Det…" → 框架首选宽度加上 `paddingX`；
    6. 树节点/会话标题/Git 文件名无省略号 → 新增 `EllipsisLabel`（tooltip 保留全文），并让名称吃掉剩余宽度；
    7. 主按钮（Send）在原型里无描边 → `FButtonUI.setBorderWidth(0)`，仅用填充表达启用/禁用。
  - 验证：`mvn -B test` → 49 项（新增图标测试 2），0 失败、4 跳过；布局探针对照原型逐项核对（标题栏 40 / 活动栏 48+36 / 面板 256/288 / 行高 28 / 消息列 840 / 状态栏 24）。
- **M2 UI 重建（2026-10-27，第一步：入口 + 工作台骨架）**：
  - `com.fablecode.App` 按原 FQN 重建：日志 → `FableCodeTheme` → 主窗口，`run-ui.ps1` / `.run/FableCode.run.xml` 恢复可用。
  - `ui/theme`：`FableCodeTheme`（`FableTheme.deriveFrom` + `theme/fablecode-theme.css`）与 `FableCodeTokens`（canvas/surface/raised/border/文字/语义色、字号字体），颜色与几何不再散落字面量。
  - `ui/icon`：`IconName`（22 个 Lucide 图形，路径取自原型 symbol）、`SvgPathParser`（M/L/H/V/C/S/Q/T/A/Z，含椭圆弧 endpoint→center）、`LucideIcon` / `FableCodeIcons`（Path2D 矢量绘制，任意 DPI 清晰、随主题着色），`SvgPathParserTest` 覆盖解析边界与 headless 绘制。
  - `ui/workbench`：`WorkbenchPanel`（左活动栏 48 / 左面板 256 / 中央 / 右 Git 288 / 右活动栏 48，默认左开右收）、`ActivityBar`（36 按钮、20 图标、2px 选中条）、`TitleBarStrip`（项目切换 + 会话摘要）、`PanelHeader`、`ToolButton`、`GhostButton`、`IconView`、`StatusBar`（24 高，Logs / Activity / Git）、`CenteredColumn`（消息列 840 居中，窄窗 16 留白）、`CenterPanel`（会话头 + 空会话态 + 输入器外壳）、`WorkspacePanel`（分支条 + 模拟树）、`SessionsPanel`、`GitPanel`（只读三分组）。
  - `ui/fixture`：明确标注的评审模拟数据，逻辑填充阶段整体删除。
  - i18n：新增 18 个 key（面板头、标题栏、Git 分组、状态栏、输入器提示），`messages.properties` 与 `messages_en.properties` 同步。
  - 验证：`mvn -B test` → 47 个用例，0 失败、4 跳过；`mvn -B compile` 通过；`scripts/check-i18n.ps1` → `i18n static scan passed.`；1440×900 实机启动截图比对原型（标题栏、双活动栏、面板宽度、消息列、状态栏一致）。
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

### 修复
- **右分隔条拖拽目标（2026-10-27）**：拖右分隔条此前调整的是中央区（分隔条前面的面板），右侧 Git 面板整体位移；FableUI 0.1.1 起拖拽优先调整已定尺寸一侧，右面板宽度随手、中央区不再被推走。
- **分隔条拖动临界点难找（2026-10-27）**：紧凑分隔条命中区只向分割线右侧扩 5px（总 6px），悬停有调整光标与主色线反馈。
- **项目树无横向滚动（2026-10-27）**：Workspace 树滚动容器改 `AS_NEEDED`，`TreeRow` 首选宽度改为内容实际宽度（高度仍钉行高），面板收窄出现横向滚动条，长文件名可滚动查看全文。
- **依赖**：`fableui 0.1.0 → 0.1.1`。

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
