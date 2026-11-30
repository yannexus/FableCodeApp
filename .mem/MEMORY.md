- **历史会话 Agent 不可用（2026-11-27）**：`SessionRecord` 只存 Agent 显示名。恢复时会话记录里的 Agent 已被删除 / 禁用（`Workbench.agentIdOf` 只认仍启用的 Agent）时，**不静默回落到默认 Agent**——ACP 会话与 Agent 绑定，换 Agent 无法复用旧上下文。改为 `SessionController.restoreUnavailable()`：不建 `session/load`，只加载本地快照（无快照直接落 IDLE），`agentSelectionRequired` 丢弃构造期预加载事件并拦住 Send / Queue；芯片 / Details / 会话列表统一显示 `Agent unavailable`（列表由 `sessionAgentLabel()` 映射，写回索引仍是原值），占位 `Select an agent to continue…`，用户手选当前启用 Agent 后解除（等于开新会话）。
- **Shell runner 纳入 Settings 草稿（2026-11-27）**：设置页 `Shell runner` 的 `Browse...` / `Clear` 只改草稿并点亮 unsaved（`stageCommandRunner`），`Save changes` 才在 Agent 配置保存成功后 `persistCommandRunner()` 落盘，失败在分区下方就地报错并保留未保存状态可重试；`Cancel` / `revertDraft()` 回滚到 `savedCommandRunner`。未保存状态按 Agent 草稿 + runner 实际值一起重算，改回已保存值不会误点亮 Save。
- **首次无工作区选目录后会话不可用（2026-11-26，已修复）**：无工作区时创建的会话页没有 `SessionController`，切目录只 rebind 已有 controller，导致页签永久 `No folder open`。修法是抽 `attachSessionController()`，切工作区时给无 controller 的空页签补建并置 workspaceReady；同时把上次工作区从 `settings.json` 迁到 `data/workspace.json` 第一项，启动逐条跳过失效目录。
# FableCode 项目长期记忆
- **行内代码与正文的中线对齐（2026-11-30）**：正文 14px / 行内代码 12.5px 等宽共用基线时，墨迹高度差让代码看起来「只有底部对齐」。修法是给代码 `Text` 设 `translateY = -1.2`（`INLINE_CODE_LIFT`）。**不要用字体度量盒算差值**：度量盒给出 2.3px，但等宽字体可见墨迹比盒子小一圈，抬 2.3 反而上浮；1.2 是离屏 A/B 实测值（0.8 偏低 / 1.6 偏高）。`Text.baselineOffset` 只读，改不了；`translateY` 不参与行高，选区从 `rangeShape` 经 `localToScene` 映射会跟着移动。
- **列表标记列必须定宽（2026-11-30）**：`FMessageBody.listItem` 的标记 TextFlow 与正文原本都是 `shrink=1`，长正文把标记压到 0 宽 → `"2."` 折成两行、正文左缘随内容浮动。修法是标记单独成列：`minWidth=20` + `FFlex.setShrink(markFlow, 0)` + 右对齐，与正文固定 2px，正文左缘恒 22。列宽必须按**两位数**取（`"10."` 在 14px 下约 20px），否则第 10 项起整体右移 2px。嵌套层级放 `MarkdownBlock.ListItem.depth`，用缩进栈按相对缩进判定，段落 / 标题 / 表格 / 围栏要清栈。
- **流式增量不能把尾块算进前缀（2026-11-30）**：`renderIncremental` 比较「已渲染前缀」时若包含尾块，尾段落 / 尾列表项一分片一变就退化成整表重建（节点全换、选区与滚动被重置）。只比较除尾块以外的前缀，尾块走就地更新；但就地更新前必须校验**标记文案与层级**，不一致就返回 false 交回重建。
- **`-fx-effect` 会放大命中区（2026-11-29）**：`boundsInLocal` 包含 effect，Region 的命中判定走 bounds，所以给可交互节点加 `dropshadow` 等于把可点区域撑大（28×28 按钮 + `dropshadow(18, offset 6)` → 命中区 64×64），会吃掉相邻的分隔条 / 滚动条拖拽带。投影要挂到 `mouseTransparent` 的兄弟装饰节点上，可交互节点本身不带 effect。
- **Git 逐文件写操作只有两项（2026-11-29）**：Git 面板文件行右键 → `Rollback`（已跟踪文件退回 HEAD）与 `Delete file`（未跟踪文件）。Rollback 必须先 `git restore --staged --` 再 `git restore --worktree --`（顺序反了「已暂存修改」只回暂存版本）；已暂存新增文件 HEAD 里没有，取消暂存后要额外删除。路径在 `GitService.existingRepoPaths` 里硬校验必须落在仓库内，删除不可逆、不信任调用方。两者都要 `FxDialog` danger 确认并列出文件名，执行期间沿用「Git 工具按钮全部禁用」。
- **列表行的焦点与多选会打架（2026-11-29）**：`row.requestFocus()` 会**同步**触发 focus 监听里「获得焦点即选中」，把 Ctrl/Shift 刚建好的多选改回单选。修法是 `selectingByPointer` 这类标志必须在 `requestFocus()` **之前**置位、`finally` 复位；键盘 ↑/↓ 同样要包进去。
- **异步切换的成功判定（2026-11-29，HB-081）**：Agent 常先发 `config_option_update` 通知、后回 RPC 响应；不能用「状态对象引用是否变化」判定切换失败，否则通知先到会让 `rememberSelection` 被跳过（模型 / 权限模式改完没持久化，恢复回旧值）。正确判据是「最终当前值 == 请求值」，且记录动作要放在版本校验之外。
- **会话级选择记录（2026-11-28，HB-080；2026-11-29 合并进 sessions.json）**：模型 / 思考强度 / 权限模式的**选中值与列表**存在 `data/sessions.json` 的 `SessionRecord.selection`；独立的 `selection.json` / `SessionSelectionStore` 已删除。服务层只认 `SessionSelectionMemory`，`Workbench` 用内存 `ConcurrentHashMap` + `persistenceExecutor` 串行写索引。恢复时按 **模型 → 档位 → 模式** 顺序补写（切模型会重建档位选项表），每项要求 Agent 仍声明；会话无记录才退回 `settings.json` 的跨会话记忆。**Agent 完全不声明某类配置时用会话记录的列表兜底**——HB-079 那版只补值，遇到 Agent 不给列表就整类芯片消失，教训是「Agent 返回值为准」在 Agent 什么都不返回时等于放弃。`config_options_shape` 日志（load 前后各一条）专查这类问题。
- **Git 面板头部（2026-11-28）**：右栏分支名与 `落后↓ / 领先↑` 计数移到 `FSidePanel.leading()`（头部左侧，与工具同一行），不再占内容区一行。同步数字按方向着色（落后 warning / 领先 success、0 淡化），12px 比 11px 箭头大一档；六个 Git 工具为让位由 28 缩到 24px，分支名省略时靠 tooltip 看全名。默认 288 宽下分支名只能省略显示，这是已知权衡。
- **恢复会话补回 effort / 权限模式（2026-11-28，HB-079）**：部分 Agent（CodeBuddy）`session/load` 会把 `thought_level` 重置为 `enabled`、`mode` 重置为 `default`；恢复不再只信 Agent 返回值——思考强度按「Agent + 模型」记忆、权限模式按 Agent 记忆（`settings.json` 的 `modes`，上限 32），Agent 仍声明且当前值不同才补写一次 `set_config_option`。`ModeMemory` 由 `selectMode` 成功后记录。
- **工具动效必须收口（2026-11-28，HB-078）**：回合取消 / Stop（含协议已结束、子代理仍在跑的 `pendingTerminal` 分支）要把仍活跃的 `ToolCallEntry` 本地改成 `CANCELLED` 并刷新工具段；本地快照读取时把 `QUEUED/RUNNING/WAITING_APPROVAL` 收敛为 `CANCELLED`——快照是静止画面，恢复后不会再有终态补发，不归一就会永久扫光。
- **行内提问块去噪 + 结果行居中（2026-11-27）**：提问块正文只逐字段渲染，**不渲染整条 elicitation message**（常为 `Questions` 之类冗余，且与字段标题重复）；审批 / 提问共用结果行，标题与副标题垂直居中，副标题为空时不创建 Label（空 Label 仍有行高，会把单行标题顶到上半部）。
- **FFlex 交叉轴对齐（2026-11-27）**：`FFlex` 默认 `fillCrossAxis=true`（等价 HBox `fillHeight` / VBox `fillWidth`），子节点被填满后 `align(CENTER)` 不生效、内部默认顶对齐；要让子节点按自身尺寸居中必须 `.fillCrossAxis(false)`。结果行「文字贴行上半部」就是这个坑。
- **Git 面板文件行（2026-11-27）**：`GitChange.directory()` 返回相对仓库根的**完整父目录**（原只取最后一级），行挂完整路径 tooltip，长路径靠横向滚动。
- **Git 面板无标题 + 工具忙时禁用（2026-11-27）**：右栏 Git 面板不设标题行（`Source control` 字样与 `git.title` key 已删），头部只留工具按钮组；六个 Git 工具按钮（Fetch / Pull / Merge / Commit / Push / Refresh）是 `Workbench` 字段，任一 Git 操作执行期间由 `setGitToolsDisabled(true)` 全部禁用、完成后恢复——并发写操作会互相踩踏，必须让用户看到不可用而不是点了才弹 busy 提示。禁用只作用于 Git 工具按钮本身，不禁用整个工作台、不加遮罩。
- **会话列表状态实时推导（2026-11-27，HB-077）**：列表行状态必须由当前会话页 `stateOf` 立即推导，不能依赖 150ms 节流 + 索引记录 + session id 映射这条脆弱链；`SessionRow` 单击 / 双击 / 右键读最新 `current` 快照，`updateState` 同步快照。双击打开前校正行并用 `stateOf` 初始化新页签；关页签立即回落 Ready。
- **会话结束不抖动（2026-11-27，方案 A）**：底部活动行在 IDLE / FAILED 时只隐藏文字、停止扫光，`managed` 恒为 true，20px 槽位继续参与 `VBox` 布局；结束不摘节点、不触发跟底，消息列高度与滚动位置不变。只有空态 / 历史重建才整体让位，重建后由 `attachThread` / `setItems` / `setContent` 补回末尾。
- **Jump to latest（2026-11-27）**：28×28 纯图标按钮，停在滚动条一侧、离开消息列文字区域；「已到底」按像素余量 ≤2px 判定，不用固定 vvalue 比例，位置到底会自动恢复跟底并收起按钮；未读文字只进 tooltip / 无障碍名。Git 面板不再显示只读说明；无工作区时输入器只在占位符提示一次。
- **输入器消息队列（2026-11-26，2026-11-27 补）**：运行 / 等待审批 / 等待提问时可把下一条放进 `SessionController.ComposerQueue`（内存上限 10，先进先出）；正常回合结束自动发队首，Stop / 失败暂停并保留，点 `Send queue` 或手动发一条成功后恢复；点队列条目取回输入框编辑（用户拍板），队列不写消息流 / 快照，切工作区与关会话清空。2026-11-27：运行态 Queue 始终可见，无草稿时禁用；队列行尾 ⚡ 立即发送 = 先取消当前回合，`forcedPayload` 在协议终态回调里优先启动该条，其余队列保留原顺序。队列消息与工具汇总 / 分项行不再挂 tooltip。
- 动效真源（2026-11-26）：扫光 = `FTextShimmer`（2× 文字宽软渐变，1.2 s，NO_CYCLE，无接缝）；呼吸 = `FPulse`（1.1 s ↔ 0.70）；分支按钮在标题栏用 StackPane 居中、无边框。
- 标题栏两枚胶囊同规格（2026-11-26）：项目 / 分支都锁 28 高，13px 主文字色，图标与箭头 16，内边距 0 8 0 6，间距 6，无边框、hover 才给 fill；「折叠全部」跟随树状态实时启停。
- **Agent 启动解析（2026-11-27）**：Windows 下命中 `.cmd` / `.bat` 批处理壳时**先拆壳**——npm 的 cmd shim 末尾一行调用真正的 exe，展开 `%~dp0` / `%dp0%` 校验存在后直接执行该 exe，**不再经过 cmd.exe**；拆不出 exe 才回退 `cmd.exe /d /c`。`settings.json` 顶层 `commandRunner`（本机解释器路径，空 = 平台默认）只在拆壳失败时生效：PowerShell → 同名 `.ps1` 壳 + `-NoProfile -File`；cmd 类 → `/d /c`；POSIX shell → 同名无扩展名 sh 壳；**批处理只有 cmd.exe 能解释**，没有对应壳就回退 cmd.exe。其它平台直接执行、不套 shell。
- **启动即空态 + 页签预加载（2026-11-27，两轮结论）**：启动**不自动创建会话页签**（空页签会常驻一个 Agent 子进程），中央区走 `No open tabs` 空态（`New session` 主行动）；任何真实会话页签（`+` / 空态 / 恢复）在构造期**预加载** `prepareAgent` 取模型 / 思考强度 / 模式，芯片一出现就完整。恢复历史会话在 `restore` 路径内懒启动且**不发 `Started`**（避免带空 sessionId 在快照先渲染完时清掉页签会话 id）。Agent 配置变更删除 / 禁用当前 Agent 时报 `clearAgentConfig()` 清空旧芯片，未在回合中时按新 Agent 重新预加载。
- 文件树默认折叠 + 按工作区记忆（2026-11-26）：状态存 `data/workspace.json`，工具栏只留「折叠全部」；分支切换按钮移到标题栏项目名之后（高 28）。
> 维护约定：本文件只保存稳定的跨会话事实与已拍板决策，就地更新并保持精简；逐日操作流水写入同目录的 `YYYY-MM-DD.md`。超过 30 天的流水按主题蒸馏进本文件后删除。
> 文档修订约定（用户 2026-11-08 指令）：`docs/DESIGN.md` 与 `docs/UI_DESIGN.md` **不设版本号、不写修订历史**，要改就直接改正文；文档本身的变更历史写 `DOC-REVISIONS.md`（迁出前的旧修订链也留在那里），当日实现流水仍写 `YYYY-MM-DD.md`。
> 2026-11-11 起 `CHANGELOG.md` 已删除（用户指令）：实现 / 验证流水与影响范围一律写 `.mem/YYYY-MM-DD.md`。
> 目录名说明：FableCode 使用仓库根 `.mem/`（用户 2026-10-25 指令）；兄弟项目 FableUI 用的是 `.memory/`，两者不通用。

## 项目定位

- **FableCode**：Windows 桌面「编程 Agent 工作台」。自身只做 GUI + ACP 客户端 + 权限审批 + 配置/日志/i18n/便携打包；**不自研 Agent Runtime**，模型调用、代码分析、工具执行全部交给本机 CLI 子进程（首期 OpenCode）。
- **权威设计文档**：`docs/DESIGN.md`（由原 `docs/fablecode开发文档.md` 拆分而来；动工前先读对应章节）。文档与代码冲突时以文档为准并同步修正，**不确定的改动先问用户**。
- **UI 权威顺序（2026-10-27 起）**：`docs/UI_DESIGN.md`（规则层，唯一 UI 规格）→ `design/ui-prototype.html`（基线层，实现视觉基线）→ 现有代码。冲突时先修文档、再改原型、最后改 Java；`DESIGN.md` §4/§8/§16.5 的 UI 内容只是服务契约与背景。偏差只能走 `UI_DESIGN.md` §16.4 登记（表在 `HANDOFF.md` §7.4），未登记即缺陷。
- **UI 基准取值**：标题栏 40 / 状态栏 24 / 活动栏 44（图标 16、按钮盒 32）/ 左面板 256 / 右面板 288 / 消息列 840 / 抽屉 200 / 分支浮层 360 / 圆角 6（输入类 8）；accent `#7b7ff6`；无渐变/玻璃/发光，阴影仅浮层；仅 Lucide 图标。
  - **活动栏宽度真源（2026-11-16）**：token `-fx-fableui-activity-width: -fx-fableui-title-button-width`，主窗 / 子窗关闭按钮与左右活动栏统一 44（子窗 46 例外取消）；`Workbench.maxPanelWidth` 用 `88 = 2 × 44`（原 `2 × 48`）扣除两侧栏宽。**键盘方向键步长 `Shift ±48`（UI_DESIGN §3.2）是分隔条步长，不是活动栏宽度，别一起改。**
- **FableUI 布局原语（2026-11-18）**：`com.fableui.ui.layout` 提供 `FFlex`（row / column、`gap`、grow / shrink、`justify` / `align` / `alignSelf`、`spacer()`）、`FWrapRow`（断行、`lineGap`、行内 grow / shrink 与对齐）、`FGrid`（固定列数、`columnWeights`、`-fx-hgap` / `-fx-vgap`、跨行 / 跨列、单元格对齐 / 填充），共用包内 `FlexMath`。明确**不是** CSS Flexbox：不支持 `flex-basis` 百分比、`order`、百分比 margin、基线对齐、RTL 与 CSS `-fx-alignment`；`FGrid` 不支持行高权重与百分比列宽。测量 / 分配阶段必须 `snapSizeX/Y`、`snapSpaceX/Y`；交叉轴居中 / 靠尾允许负偏移（子节点大于可用空间时与 HBox / VBox 一致）。FableCode 已迁移主布局、标题栏、会话头 / 输入器、Git 面板、审批块、设置页、文件面包屑、代码块头、抽屉头、日志行、错误动作行、分支条与编辑弹窗表单。保留例外：`FMessage` 头部（基线）、`FFileTree` 行（树键盘 / 横向滚动）、`FDrawer.tools()`（公共 API HBox）、`CodeLinesView` 行（虚拟化），以及组件根 / 简单 VBox 堆叠。
- **交接报告**：`docs/HANDOFF.md`（2026-10-25 建，随阶段推进就地更新）。只写现状 / 决策 / 下一步 / 风险，不复制设计细节，避免与开发文档漂移。
- 交付形态：Windows 10/11 x64 免安装便携目录（`jpackage --type app-image`，不依赖外部 JDK）。首期语言仅英文 en-US。
- 通信协议：Agent Client Protocol（ACP v1），JSON-RPC 2.0 over 子进程 stdin/stdout；stderr 必须独立泵出，不混入协议流。
- **OpenCode question 工具（2026-11-24）**：走 ACP `elicitation/create`（不是 `session/request_permission`）；客户端必须在 `initialize` 的 `clientCapabilities` 声明 `elicitation.form={}`（**空对象**，见 HB-061；布尔 `true` 会被 ACP SDK 1.6.0 反序列化成未声明），Agent 才会发表单提问。`requestedSchema` 是标准 JSON Schema：**`required` 在根节点且为数组**（`required: [key,…]`），不是字段布尔；多选为 `type:array` + `items.anyOf[].const/title` + `minItems`；有选项时自定义答案派生键 `<字段键>_custom` 与字段答案必须同时回传（OpenCode 单选用 custom 覆盖、多选把 custom 追加到数组），**无选项自由文本直接写字段键**。回答 `{"action":"accept","content":{...}}`，取消回非 accept 动作。实现见 `.mem/2026-11-24.md`，坑见 `docs/HARD-BUGS.md` HB-059 / HB-060。
- **阶段 A（界面全量落地）已完成（2026-11-06）**：原型场景（`small` / `project` 除外）均可在 `-Dfablecode.preview=<scene>` 下离屏复现。**阶段 B 已基本落地**：会话服务接线（2026-11-09）、权限往返（2026-11-10）、真实数据源与设置页读写 / 会话索引（2026-11-10）、历史会话恢复（2026-11-11）、流式追底与 Jump to latest（2026-11-11）、Git 自动刷新与分支切换（2026-11-11）均已接通；生产入口可发送 / 流式 / 取消 / 审批，工作区与 Git 走真实数据。**剩余项**：会话内代码块语法高亮、浅色主题校准、真实高 DPI 与人工交互走查（见 `.agents/TODO.md`）。

- **会话快照实时性 + 通知（2026-11-26，2026-11-27 补）**：流式期间约 1 秒节流写入进行中的正文与未收尾工具段，写线程只取最新一份，退出有界 flush（2 秒）后再关闭；快照格式仍是整份替换，进行中的正文按普通助手消息落盘（恢复后无流式光标）。应用内通知由框架 `FNoticeCenter` 承载（右下角、最多 4 条、info / success 4 秒、warning 6 秒、error 8 秒；错误从 2026-11-27 起也自动消失）；桌面提醒只在窗口最小化 / 失焦时用 JDK AWT `SystemTray` 气泡，系统不可用时静默降级。框架不依赖 `com.fablecode`，文案由宿主本地化后传入。
- **会话视图双路径渲染（2026-11-26）**：工具行有整表（`renderMessage`）与实时（`updateToolSegment`）两条渲染入口；实时段收尾必须由 `SessionController.closeToolSegment()` 调 `ConversationView.bindToolSegment(消息)` 补登记到 `toolGroups`，否则迟到终态被 `updateToolMessage → false` 静默丢弃，行内一直停在 Running 直到整表重建。回放增量丢弃判据跨线程读 FX 标记，用 `volatile` + `!sending` 收窄判据（HB-074）。坑见 HB-071 / HB-072 / HB-073 / HB-074。
- **文件树批量装载（2026-11-26）**：`FFileTree` 的刷新抑制用嵌套计数 `batchDepth`（不是布尔）；`addFiles` / `addFolders` 必须复用 `batch(...)`，否则内层 `finally` 会放开外层批量，而中间态是「目录全展开」，一次要渲染上万行——启动时能把 FX 线程卡住约 2 秒（HB-075）。`WorkspacePanelView.setWorkspace` 固定「清空 → 加文件 → 加目录 → 排序 → 只展开顶层」，全程零渲染、结束时只刷一次。

## 技术栈与 Maven 坐标（已实测）

| 项 | 值 |
|---|---|
| Java | **JDK 25（LTS）**；具体安装路径与补丁版本以本机 `java -version` 为准 |
| Maven | **3.9+**；具体版本以本机 `mvn -v` 为准 |
| 本项目坐标 | 聚合 `io.github.yannexus:fablecode:0.1.0`（`packaging=pom`）；子模块 `fableui` / `app` 同版本继承父 POM（用户 2026-10-25 已改版本号；2026-11-18 拆多模块，框架包名 `com.fableui.ui.*`、应用 `com.fablecode.*`） |
| GUI | **JavaFX 27.0.1**（`javafx-controls` / `javafx-graphics` / `javafx-base`，走 module-path；字节码 `release 25`）；**无 FableUI / Swing 依赖** |
| JSON | **Jackson**（用户 2026-10-25 拍板；Gson 已排除，不得再引入第二套；当前 `jackson-databind:2.22.4`） |
| 日志 | JDK 内置 `java.util.logging` + 自定义异步 Handler（不引 SLF4J/Logback） |
| i18n | JDK `ResourceBundle` + UTF-8 `.properties`（不引 ICU4J） |
| Git | 调系统 `git` 可执行文件（不引 JGit） |
| 包名 | `com.fablecode`（文档 §5 目录约定） |

**本机 Maven 本地仓库位置不固定**：以本机 `conf/settings.xml` 的 `localRepository` 为准（不同开发机可能不同）。查依赖是否装好要去该路径，不要假设 `%USERPROFILE%\.m2`。

**JavaFX 来源**：`org.openjfx:javafx-*:27.0.1`（本机 Maven 仓库路径见 `conf/settings.xml` 的 `localRepository`）。启动必须带 `--enable-native-access=javafx.graphics`（module-path）或 `--enable-native-access=ALL-UNNAMED`（classpath；`javafx.graphics` 在 classpath 方式下会报 “Unknown module”）。GUI 组件源码在**本仓库**（通用件 `fableui/src/main/java/com/fableui/ui/components`，应用件 `app/src/main/java/com/fablecode/ui/components`），不要再去外部仓库找。

## 本机环境基线

> 各开发机的 JDK / Maven / git / OpenCode 版本可能不同，**具体小版本不作为项目约束**。只要求 JDK 25、Maven 3.9+、系统 git、可用的 `opencode acp`。

- JDK 25：以本机 `java -version` 为准。
- Maven 3.9+：以本机 `mvn -v` 为准；本地仓库路径看 `conf/settings.xml` 的 `localRepository`。
- git：系统 `git`，以 `git --version` 为准。
- OpenCode CLI：需支持 `acp` 子命令（`opencode acp --help` 可验证）。**2026-10-26 已实测 `opencode acp` 可用**；版本号以本机 `opencode --version` 为准。
- UI 组件源码就在本仓库：通用件在 `fableui/src/main/java/com/fableui/ui/components`，应用专用件（消息 / 代码块 / 文件树 / 抽屉 / 图标）在 `app/src/main/java/com/fablecode/ui/components`（2026-11-02 迁移 JavaFX 后重写，2026-11-18 按归属拆分）；用某个组件前直接读它的源码，不要凭记忆或外部文档。
- 本仓库已是 git 仓库：当前分支 **`master`**（2026-11-13 用 `git branch -a` 与 `git ls-remote --heads origin` 核对：本地与远端都只有 `master`，此前记录的 `feat/javafx-fx-kernel`、`v0.1.0` 已不存在），远端 `origin` = `https://gitee.com/qsyan/FableCode.git`（**私有**）。`.idea/`、`target/` 不入库；`docs/`、`.mem/`、`.agents/` 入库。
- **远端凭据纪律**：Gitee 访问令牌**只用于一次性推送**（走 `-c credential.helper=` + 带凭据的临时 URL，不写入 `.git/config`、不进 Windows 凭据管理器）。**任何情况下不得把令牌写进仓库文件、记忆或提交信息。**

## 已验证的 JavaFX 事实（27.0.1，2026-11-02）

细节与排查过程都在 `docs/HARD-BUGS.md`，这里只列「写代码前必须知道」的结论：

- **多层 `-fx-background-color` 先声明先画（在底）**，与 CSS「第一个在最上」相反（HB-023）。
- **`border` 属于 insets**：固定宽度容器加 1px border 会扣掉 1px 内容宽度（HB-022）。
- **`layoutBounds` 不含节点自身 transform**：带 `Scale` 的节点交给外层布局，量到的尺寸 ≠ 肉眼尺寸（HB-015 / HB-025）。
- **伪类不计入 CSS 特异性**：`:pressed` 与 `:hover` 同级，按下规则必须写在悬停之后（HB-007）。
- **`-fx-padding` 不接受 looked-up 值**，其它尺寸属性接受（HB-020）。
- **子节点绘制在父节点 background 与 border 之上**：不透明子节点会盖掉父级 1px 线（HB-026）。
- **「祖先伪类 + 后代」选择器会吃掉皮肤级属性**：`.f-field:disabled .f-field-label` 命中子树时，
  其中 `TextInputControl` 的 `-fx-text-fill` / `-fx-prompt-text-fill` 全部失效（深色主题输入文字变黑，
  底框 / padding 正常），且不需要伪类真的成立。`:disabled` 会向下传播，伪类写到标签自己身上（HB-046）。
- **颜色只有一个来源**：`fableui/src/main/resources/com/fableui/ui/theme/tokens.css` 定值、`theme-dark.css` 只覆盖明暗差异、
  `base.css` 只引用 token（0 个色值字面量）。token 前缀 `-fx-fableui-*`；取值必须能在 `design/ui-prototype.html` 的 CSS 里找到出处。
  组件里出现 `new Color(...)` 或色值字面量即缺陷，`ThemePaletteTest` 会拦住（HB-021 是整包搬旧主题的反例）。
- **样式分层（2026-11-08 起）**：`tokens` → `typography`（字体族与字号唯一来源）→ `base`（组件 `f-*`）→ `theme-dark/light`
  → `pages/{shell,conversation,file,panels,settings,drawer}.css`（页面 `fx-*`）→ `pages/interactions.css`（按下态，最后加载）。
  页面样式只写栅格；可点击行的状态属组件。字号只允许用 `typography.css` 的档位值；`CssIntegrityTest` 守这三条。
  `FButton` 不再有尺寸档枚举：高度 / 盒边长各一个默认值（`-fx-fableui-button-height` /
  `-fx-fableui-button-box-size`），调用点用 `setButtonHeight` / `setBoxSize` 或自己的 CSS 类覆盖，
  `set` 优先于 CSS；字号仍归 `typography`。**禁止行内样式**。
- **JavaFX 没有 `-fx-margin`**：原型 `margin-top/bottom` 的等价物是父容器布局约束
  `VBox.setMargin(node, new Insets(...))`（HBox 同理）。CSS 里写 `-fx-margin` 会被静默忽略；
  **不要用 `-fx-padding` 顶替** —— border 画在节点上边缘、padding 在 border 内侧，
  加 padding 只拉大「线 → 内容」，带 border 的节点本身不下移（HB-040）。
- **尺寸夹取的时序坑**：`root.widthProperty()` 首次会报 0 / 中间值，任何「只缩小不放大」的夹取
  （面板宽、抽屉高）必须在宽度 ≥900 时才执行，否则启动即被压到最小值（HB-034）。
- **原型 → JavaFX 移植检查单**：`.agents/AGENTS.md` §6（2026-11-08 建立、2026-11-09 补全）：
  七类根因分类、CSS→JavaFX 等价映射表、验收矩阵、迁移工作流与三阶段自检。
  **每新增一条 HB / D 必须回看并补写本节**——检查单不随实践生长就是下一轮返工的原因。
- **行按下态**：行不是 ButtonBase，`FRows.install(node)` 维护 `:pressed`；**文件树例外**（2026-11-11 用户确认）：文件 / 目录行不接 FRows，仅 hover / selected 背景、选中优先。离屏验收用
  `-Dfablecode.shot.force=.f-tab:pressed`（布局之后置伪类，早于 applyCss 会 0 命中）。
- **窗口是 EXTENDED**：`stage.setWidth/Height` 是含边框尺寸，场景比窗口小一圈（1440×900 窗口 → 1424×892 场景）；
  标题栏用 JavaFX `HeaderBar`（left/center/right 槽位），不自绘。
- **没有 i18n 框架**：文案全部走 `I18n` / `I18nKeys`（英文资源），组件里不许出现中文字面量。
- **预览与验收必须离屏渲染**（2026-11-02 硬规则）：`-Dfablecode.shot=<png>` 在 shot 模式下**不显示窗口**，
  直接 `applyCss → layout → snapshot` 后退出（`FxApp.renderOffscreen`，默认 1424×892，可 `-Dfablecode.shot.size=WxH`）；
  抓屏只用于必须看窗口层（系统按钮 / EXTENDED 装饰）的场合——它会拍到前台窗口 / 最小化返回 -32000 / 吸附改尺寸。
- **`ScrollPane.vvalue` 是比例不是像素**：内容变高时 `vvalue` 会自动变小（0.4 → 0.389）以保持像素偏移；
  验证「不抢阅读位置」必须比较 `vvalue * (contentHeight - viewportHeight)`，直接比 `vvalue` 会误报失败。
  `ConversationView` 的 Jump to latest 就靠这个语义：上滚后新内容只累计未读、像素位置不动。

## 已实测的 ACP / OpenCode 事实（2026-10-26）

- **传输**：stdout 每行一个完整 JSON-RPC 2.0 对象（换行分隔），不是 `Content-Length` 分帧。
- **`initialize` 字段**：ACP v1 官方字段为 `protocolVersion` / `clientCapabilities` / `clientInfo`（早期设计文档写成 `capabilities` / `info`，已在 `DESIGN.md` §6.3 修正）。OpenCode 2.x 实测接受该字段组合。
- **`session/new`**：必须带绝对路径 `params.cwd` 与 `mcpServers`（可为空数组）；返回 `sessionId` 与 `configOptions`（模型 / 推理强度 / 模式）。
- **输入器模式列表**（2026-11-19）：来自 configOptions 的 `category=mode` / `type=select`（缺类别仅兼容明确 id=mode），未提供 configOptions 时兼容 `modes.availableModes`；原固定 Ask / Edits / All / Plan 已移除。使用实际配置 ID + value 或 legacy modeId 切换，名称不翻译，无模式时隐藏；客户端审批默认 ASK，不由模式选择器改写。代码 / 资源统一 mode 命名；浮层无条目图标与条目描述，保留通用脚注、Agent 原始名称与选中勾，芯片保留中性锁图标。
- **输入器思考强度（2026-11-24）**：来自 configOptions 的 `category=thought_level` / `type=select`（缺类别仅兼容 `id=effort`），值 / 名称 / 说明保留 Agent 原文，`default` 是普通档位不是清空；未声明时芯片隐藏且不占位。切换走 `session/set_config_option`，确认前不改当前值。**OpenCode 2.3.2 不会跨模型切换或新会话记住档位**（实测 A→B→A 与新会话都回 `default`），偏好必须由客户端按 Agent + 模型写入 `settings.json`，并且只在 `session/new` 与模型切换后补写；`session/load` 以 Agent 返回值为准。补写失败只记 WARN，不阻断会话创建。
- **PopoverItem 换行**（2026-11-19，HB-051）：Button 外壳保留交互语义，内部 FFlex.row 分配侧边与可伸缩文字列，描述使用换行 Label；`getContentBias()` 在描述显示时返回 HORIZONTAL，让父布局先定宽再测高。不再固定扣除未显示的图标 / 勾选宽度，也不固定描述最小换行宽度。组件回归覆盖动态侧边内容与 180 / 240 / 336px 宽度。
- **OpenCode 模式确认时序**（2026-11-19，HB-050）：实测提供 Build / Plan；set_config_option 响应可能仍是旧 currentValue，后续 config_option_update 才是新值。请求期间收到的配置通知不能被 worker 的旧响应覆盖。离线回归与无提示词真实 Build → Plan → Build 已通过。
- **`session/prompt`**：`prompt` 必须是内容块数组，例如 `[{"type":"text","text":"..."}]`；结果返回 `stopReason`。**它没有客户端截止时间**：回合时长由模型与工具决定，固定超时只会让本地 future 失败而不会终止 Agent，必须靠 `session/cancel` 或连接关闭结束（2026-11-13 实测日志，HB-043）。
- **`session/update`**：通知形态 `params.sessionId` + `params.update.sessionUpdate`；文本增量在 `update.content.text`。OpenCode 会把 `session.reasoning.delta` 映射为 `agent_thought_chunk`，`content.text` 是推理增量；历史回放同样会发，UI 只在实时回合使用、恢复时忽略（2026-11-13）。
- **`session/load` 回放包**（2026-11-19 实测 `ses_e1261b31…`）：1457 个 update（用户分片 12 / Agent 分片 114 / 思考分片 171 / `tool_call` 578 / `tool_call_update` 578）；文本与思考分片带 `messageId`（思考带 `:reasoning:0` 后缀），工具带 `toolCallId`，所有 update **没有 time / date 字段**。恢复会话的时间只能由客户端本地记录或 Agent 私有存储提供，不能从回放直接取，也不能用回放时刻冒充。
- **历史回放性能**（2026-11-19，HB-052）：回放期间只累积消息模型与工具快照；`HistoryLoaded` 后由 `AnimationTimer` 每帧渲染一批（8ms + 24 行预算），渐进期间消息列 `managed=false + visible=false`（仍留在场景里，CSS 随脉冲分摊），活动行暂作宿主浮层；全部挂好后一次恢复布局并 `stickToBottomNow()` 直接停在底部。不要逐批整树 `applyCss + layout`（二次方），也不要逐条 `applyCss`（会把整棵树算很多遍），收尾时更不能整表重建。
- **恢复收尾与发送**（2026-11-19，HB-052）：本地快照渲染完成即结束恢复态，不等 `session/load`；本地历史路径的 `HistoryLoaded` 只收尾连接，不再走 `finish()` 重建。恢复回合 `Round.restore` 期间的发送排队，`finishRound` 不提前释放恢复回合，由 `markWorkerDone` 启动排队提示词；恢复失败撤销排队并保留目标会话。
- **恢复后的状态与焦点**（2026-11-19，HB-052）：`Started` 只表示握手成功，不能当作提示词回合开始——只有 `sending` 为 true 时才切 Thinking 并记录会话活动。恢复收尾必须 `focusInput()`：消息列重建会移除原焦点节点，`Scene.focusInitial` 会选中历史里第一个可聚焦节点并让 ScrollPane 把它滚进视口（跳到顶部、`following` 失效）。
- **日志 UI 不能跟着日志速率跑**（2026-11-19，HB-053）：`AcpConnection` 对每条通知都写 `notification_received` 日志，`session/load` 回放上千条时旧实现逐条排 `Platform.runLater`、建行、全量过滤并两次布局，恢复末尾必卡。日志监听器要按「抽屉是否可见」闸门（`Workbench.logUiVisible`，FX 写 / 日志线程读）：隐藏时只进环形缓冲，打开时按缓冲整表重建；可见时按 100ms 节流合并，队列只留最新 200 条。Output 抽屉同理：stderr 隐藏时只进 `pendingOutputLines`，打开时一次补齐，禁止逐行 `applyCss + layout`。
- **回放事件排空**（2026-11-19）：FX 线程按 6ms 时间预算排空事件队列，不按固定 256 条整批处理——实测 256 条工具回放事件单帧 336ms，是后半段卡死的主因。工具合并状态用 `toolCallId → 工具段` 直查，`ToolActivity` 按调用缓存、合并后才失效；非编辑工具不参与同路径合并探测。
- **会话本地快照**（2026-11-19）：`SessionTranscriptStore` 按会话 ID 的 SHA-256 写入 `data/sessions/<hash>.json`，原子替换；恢复优先读本地并后台 `session/load` 恢复连接，无快照才回放。快照 JSON 解析在专用后台线程完成，命中后回放事件在入队处直接丢弃。快照保存消息已有 `HH:mm`，本地恢复可继续显示；ACP 回放无时间字段时仍留空。
- **OpenCode 可用性**：`opencode acp`（无额外参数）可启动；未登录时也可用内置免费模型；`session/new` 默认模型由 CLI 决定。免费模型上游可能 503 并重试。
- **Windows 启动**：npm 安装的 `opencode` 实际入口是 `opencode.cmd`，ProcessBuilder 需经 `cmd.exe /d /c`；已由 `PlatformCommandResolver` 处理并通过实测。
- **实测用例**：`OpenCodeAcpLiveTest`（默认握手 + 建会话 + 模式切换 / 恢复；`FABLECODE_LIVE_PROMPT=true` 时跑完整提示词往返）。

## 日志子系统事实（M1-2，2026-10-26）

- 入口：`LogSystem.initialize(LogConfig)` 装配 JUL logger + 通道 Handler + `AsyncLogWriter`；退出调用 `LogSystem.shutdown()`。
- 通道：`APP` / `ACP` / `AGENT_STDERR` / `PROCESS` / `GIT` / `ERROR`；WARN 及以上同时写 `error.log`。
- 文件：`app-YYYY-MM-DD.log`、`acp-YYYY-MM-DD.log`、`agent-stderr-YYYY-MM-DD.log`、`process-YYYY-MM-DD.log`、`git-YYYY-MM-DD.log`、`error.log`。
- 异步：有界 `ArrayBlockingQueue`（默认 8192）+ 单 `fablecode-log-writer` 线程；低级别队列满时丢弃并计数，WARN/ERROR 短超时后同步写 `ERROR`。
- 脱敏：键值（api_key/token/secret/password/authorization）、Bearer、`sk-`/`ghp_`/`gho_`/`xoxb-` 前缀；作用于消息与异常堆栈。
- 轮转：按日切分、单文件 8 MB、最多 5 个滚动文件、保留 7 天、目录总量 50 MB；stderr 单独 20 MB 上限。
- 测试：`LogRedactorTest`、`LogSystemTest`、`ChannelFileWriterTest`；ACP 实测会断言日志真实落盘到 `target/test-logs/acp-live/`。

## 用户已拍板的决策

| 日期 | 决策 |
|---|---|
| 2026-10-25 | JSON 库选 **Jackson**（不引 Gson） |
| 2026-10-25 | ~~FableUI 作为 Maven 依赖接入~~（**2026-11-02 作废**：迁移 JavaFX 27，FableUI/Swing 依赖已移除） |
| 2026-10-25 | 项目长期记忆写入仓库根 `.mem/`（本文件 + 逐日流水） |
| 2026-10-25 | 项目版本号 `1.0-SNAPSHOT` → `0.1.0` |
| 2026-10-25 | Gitee 仓库 **`qsyan/FableCode` 私有**，默认分支 **`master`**；半成品阶段先私有 |
| 2026-10-26 | 本地与远端主分支切换为 **`v0.1.0`**；本地/远端 `master` 已删除，Gitee 默认分支为 `v0.1.0`（2026-11-13 核对：该状态已不成立，远端仅剩 `master`） |
| 2026-11-08 | `docs/DESIGN.md` / `docs/UI_DESIGN.md` **去掉版本号与修订记录**，正文直接改；修订历史迁到 `.mem/DOC-REVISIONS.md` |

## 架构硬边界（违反即错）

- **UI 层**：不许解析 JSON-RPC、不许执行 git 命令、不许直接读写 `acp/acp.json`、不许硬编码任何用户可见字符串（含 tooltip / `AccessibleName` / 空状态 / 错误摘要）。
- **文案**：第 1 版仅 en-US，全部经 `I18n.get(key, args...)`；缺 key 显示 key 本身并记 `WARN`，禁止空白或 `!key!`。Agent 文本、代码、路径、分支名、协议字段与错误码**一律不翻译**。日志固定英文，且只记 key + 参数，不记译后文本。
- **i18n key 命名**：`模块.场景.含义`，全小写下划线分词；常量集中声明在 `I18nKeys`，不在 UI 里手写字符串 key。
- **`acp/acp.json`**：启动只读、不写文件；首次运行只创建应用根目录及 `acp/`、`data/`、`data/logs/` 空目录（`AppPaths.ensureAppRoot()`），GUI 首次保存才写 `acp.json`；程序不再内置任何 Agent（`acp.default.json` 已删除），缺失/非法时列表为空、只记 WARN、不报错、不写盘；原子写入（临时文件 + rename）+ 保留一份 `.bak`；保存前比对 mtime 检测外部修改（冲突默认「取消」）；只读目录降级为只读模式；只读写 `acp.json` 与 `.bak`，不扫描目录。
- **校验双保险**：GUI 就地校验 ≠ 服务层校验，保存前必须再过 `AcpConfigValidator`。
- **日志**：UI/ACP 读线程/Git 线程零磁盘 IO，统一进有界队列（默认 8192）由单 writer 线程落盘；写入前脱敏（Key/Token/Bearer/env 值），脱敏作用于「写文件」与「导出诊断包」两条路径；6 通道 `APP` / `ACP` / `AGENT_STDERR` / `PROCESS` / `GIT` / `ERROR` 分文件；审计类（权限、取消、强杀、分支切换、配置保存）不随级别配置丢失。
- **Git**：固定参数调用、禁止拼接用户输入、必须设超时、不在 UI 线程执行；分支切换前检查「未提交更改 → 确认」与「Agent 任务运行中 → 阻止」；无 git 时分支条整条隐藏。`GitService` 为唯一状态源，左右两侧共享，不各自轮询。
- **布局**：左右两侧独立状态（`leftActiveTool` / `rightActiveTool` / 两侧可见性与宽度），切换面板不得重建中央工作区、不得清空输入或关闭标签页。
- **图标**：应用内**只用 Lucide**（几何照抄原型 sprite，`ui/icon/LucideIcon`）；**唯一例外**是标题栏三枚系统按钮（18 栅格 1px 方头图形，见 `UI_DESIGN.md` §11.1）。不臆造近似图形，不引入第二套图标库。
- **编码**：源码、`.properties`、日志、配置统一 UTF-8；Maven `resources` 插件显式 `encoding=UTF-8`。

## 工程约定（来自 `.agents/RULES.md`）

1. 配置文件、类、方法、常量都要**中文注释**；常量为对象/集合时每个分项也要注释（UI 组件的变量、每个区块同理）。
2. 高频常量（状态码、HTTP 状态码等）抽**常量类**，禁止重复手写。
3. **禁止内联样式**，样式类要复用不重复（Swing 场景即：颜色/几何走主题与常量，不散落字面量）。
4. 改完代码**同步更新文档**。
5. 中文 UTF-8，避免乱码。
6. 不确定的修改**先问**。
7. 反复改不好的复杂逻辑先想清楚再动手。
8. 全项目 UI/布局/配色风格完全一致。
9. 数据库结构变更同步结构代码与初始化 SQL（当前项目暂未涉及）。

## 历史快照与待办（2026-11-02 按文件核对；后续进展以 `.agents/TODO.md` 为准）

> **完整快照与顺序见 `.agents/TODO.md`**，这里只记口径。上一版本节把 Swing 期的进度当成 FX 期已完成，
> 已作废（11 个类在 FX 代码里不存在，见 TODO 的「进度核对记录」）。

- **已完成**：M0 工程基线；M1 ACP / 日志 / i18n / 运行时（`acp`、`logging`、`i18n`、`runtime` 全在，纯 Java 层不受 UI 重做影响）；
  JavaFX 外壳（`FxWindow` + `ui/shell/Workbench`：标题栏 / 双活动栏 / 左右面板 / 页签栏 / 状态栏）；
  面板空态；会话正文 `ConversationView` + Markdown（`MarkdownRenderer`）；主题 token + `ThemePaletteTest`；
  图标 `LucideIcon`；预览 fixture（`ui/shell/PreviewFixtures`）与场景图导出。
- **2026-11-02 时未完成 · 阶段 B 后续**：工具调用行尚未接真实 `session/update`；真机 OpenCode 权限往返待验收（需模型密钥）；
  历史会话正文恢复（D-016，缺 ACP `session/load`）。**上述三项已于 2026-11-11 前后落地**，当前剩余项见 `.agents/TODO.md`。
- **测试（2026-11-02 快照）**：`mvn -o test` → **124 项通过、4 项跳过**（ACP 实时用例在无 `opencode` CLI 时跳过）；
  **2026-11-15 全量复核为 223 项 / 47 个测试类 / 0 失败 / 4 跳过**。
  UI 侧已有少量 JavaFX 行为测试（composer、活动栏 / 页签入口、空目录判定、日志时间 / 通道宽度、日志过滤、会话选中）；视觉验收仍靠场景图导出 + 像素量取，行为探针（如 `JumpProbe`）临时放 `target/smoke`，不入库。

## 历史：Swing 期 M2 事实（已作废，仅存档）

> **2026-10-27 注**：本节 UI 类已删除。下方涉及具体类（`FableCodeFrame` / `WorkspaceTree` / `AcpChatController` / `ChatPanel`）的描述是**历史实现记录**；其中「布局约定」「GitService 参数」「线程模型」「关闭坑」「i18n 扫描」「图标许可」属于仍需遵守的工程结论，重构时继续适用。

- **交付顺序**：ADR-013 已改为 **UI 优先、逻辑后置**；里程碑编号仍表示功能域，M3–M5 拆成“UI 完成”和“逻辑完成”两个门槛。
- **布局约定**：ADR-012 已确认沿用 FableUI 约定，业务代码禁止新增 `BorderLayout` / `BoxLayout` / `GridLayout` / `FlowLayout` / `GridBagLayout`；统一用 `FContainer` / `FHeader` / `FMain` / `FFooter` / `FStack` / `FSplitter`。
- **UI 结构（已删除，仅存档）**：旧实现为 `FableCodeFrame` = header（路径输入 + 浏览/打开）+ main（`FSplitter`：左活动栏、Workspace/Agent Session 面板、中央 `ChatPanel` + `BottomPanel`、右侧 Git、右活动栏）+ footer 状态栏，左右活动栏固定 56 px。**新结构以 `design/ui-prototype.html` 为准**：标题栏只放项目切换 + 会话/Agent 状态 + 窗口控制，活动栏 48，无独立路径输入栏。
- **工作区树**：`WorkspaceTree` 使用 `DefaultTreeModel` + `TreeWillExpandListener` 惰性加载；目录首次展开才 `listFiles`，不再用 `FTree.setFileSystemRoot(file, 2)` 固定深度。
- **Git 预览**：`GitService.readStatus()` 固定参数 `git status --porcelain=v1 --branch`、5 秒超时、后台单线程执行；左侧分支条与右侧 Git 面板共享同一快照。分支切换仍属 M5。
- **线程模型**：`AcpChatController` 的 ACP 操作在单线程 `fablecode-ui-acp` 上串行执行；ACP 读线程/权限线程回调 listener，UI 适配器用 `SwingUtilities.invokeLater` 切回 EDT。
- **权限**：服务层 `AcpPermissionHandler.denyAll()` 可在 UI 未接通时兜底；M3 起改为**对话流内联审批块**——原模态 `PermissionDialog` 已删除，不再恢复（`UI_DESIGN.md` §7）。
- **关闭（旧实现，重构需重做）**：FableUI 自定义关闭按钮只 `dispose()`，所以 `windowClosed` 必须统一停止定时器 / Git 执行器、关闭 ACP 并 `System.exit(0)`；已验证空闲与运行中任务关闭均退出。
- **输入**：`ChatPanel` 输入框有主题边框与占位文案（空且聚焦时仍显示）；默认 Ctrl+Enter 发送、Enter 换行；发送成功后清空并重新聚焦。占位文案不再重复设置 tooltip。
- **对话渲染**：You / Agent 角色标签 + 段落间距；跨增量识别 Markdown 三反引号围栏（围栏行隐藏、代码等宽 + 浅色底），行内反引号保持正文；空文档居中绘制空态；`.error.` key 使用危险色。
- **i18n 静态扫描**：`scripts/check-i18n.ps1` 检查 Swing/FableUI 文本入口；`I18nTest` 校验所有 `I18nKeys` 常量都存在于基础与 en-US bundle。
- **图标**：活动栏图标使用 Feather 官方 SVG 几何（folder / message-square / git-branch / sliders），来源与 MIT 许可证登记在 `src/main/resources/icons/THIRD_PARTY.md`；不手绘近似图标。

## M1 关键事实（2026-10-26）

- **权限协议**：Agent 请求 `session/request_permission`，params 含 `sessionId`、`toolCall`、`options[]`；响应 `{"outcome":{"outcome":"selected","optionId":"..."}}` 或 `{"outcome":{"outcome":"cancelled"}}`。`AcpClient` 在独立权限线程调用 `AcpPermissionHandler`，不阻塞协议读线程。
- **安全默认**：未提供 handler 时使用 `AcpPermissionHandler.denyAll()`，优先选 `reject_once`，无拒绝选项则 `cancelled`；绝不自动允许。
- **取消语义**：`session/cancel` 是通知；取消时把该会话待处理权限请求统一回复 `cancelled`，真实 OpenCode 返回 `stopReason=cancelled`。
- **应用根目录（稳定）**：默认 `~/.fablecode`（`user.home` + `.fablecode`），`AppPaths.appRoot()` 优先 `-Dfablecode.home`（优先级最高，脚本隔离与便携版 `=$ROOTDIR` 依赖），不再回退当前工作目录；配置、日志（`data/logs`）、`settings.json`、`sessions.json`、`data/sessions/`、`acp/acp.json` 都在该根目录；首次运行只建 `~/.fablecode/{acp,data,data/logs,data/sessions}` 空目录。仓库内 `acp/`、`data/` 仅为迁移来源备份（gitignored），程序不再读取。
- **配置来源**：`<appRoot>/acp/acp.json` 启动只读；程序不再内置任何 Agent 配置（`acp.default.json` 已删除），缺失/非法时 Agent 列表为空、只记 WARN（`acp_config_missing` / `acp_config_invalid`）、不报错、不写盘，Agent 由用户在设置页手动添加。
- **CLI**：`FableCodeCli` 在 `runtime` 包；`scripts/run-cli.ps1` 通过 `-Dfablecode.home=target\cli-home` 覆盖默认根目录，把日志写到 `target/cli-home/data/logs/`（不带该参数时默认 `~/.fablecode`）。权限请求按编号选择，回车默认拒绝。
- **实时测试技巧**：OpenCode 默认策略可能自动放行工具；需在临时项目写 `opencode.json`：
  ```json
  {"permission":{"bash":{"*":"ask"}}}
  ```
  并让 `session/new` 的 cwd 指向该临时项目，才能稳定触发权限请求。

## 阶段 B 工具活动事实（2026-11-11）

- **工具事件**：`tool_call` / `tool_call_update` 由 `AcpSessionService.describeToolCall` 解析成 `ToolCallState`（缺失字段＝空串），UI 侧 `ToolCallEntry` 只覆盖非空字段；首次进入终态时锁定结束时间。
- **OpenCode 适配器**：kind 映射 `shell→execute`、`webfetch→fetch`、`edit/patch/write→edit`、`grep/glob→search`、`read→read`、`subagent→think`；**completed 更新不带 kind/title/rawInput**，必须保留旧值；`rawOutput` 在 `metadata` 下（bash：output/exit；edit：diff/filediff），工具详情优先取 `metadata.diff` 压缩成 `path (+N/-M)`、`metadata.output` 原文。
- **顺序**：会话流按「文字段 → 工具段 → 后续文字」拆成独立消息节点，工具段不带流式光标；工具段在 `items` 的插入位置必须记下（审批块可能插在它后面），否则失败重建会颠倒顺序。
- **stderr 消费**：`AcpProcessManager` 传入自定义 consumer 时，`AcpStderrPump` **不再**自动写 `AGENT_STDERR` 日志；服务侧 consumer 必须自己 `AppLog.infoRaw` 再发 `Event.AgentStderr`。
- **抽屉**：生产路径在 `SessionController` 创建时绑定 Activity / Output（`Workbench.bindProductionDrawers`）；Activity 行按 `toolCallId` 原地替换，Output 环形队列上限 2000 行。
- **偏好文件**：`data/settings.json`（默认根目录 `~/.fablecode/data/`，可被 `-Dfablecode.home` 覆盖）由 `SettingsStore` 读写（损坏/缺失回退默认，原子写 + `.bak`），`SettingsRuntime.initialize()` 调用 `AppPaths.ensureAppRoot()` 后在启动时套用日志配置；`SettingsRuntime.save()` 落盘后重启日志子系统，级别与 UI 缓冲即时生效，轮转参数下次启动生效。
- **预览守卫**：`fablecode.preview` 与 `fablecode.shot` 路径不读不写 settings.json；窗口几何与面板/抽屉布局只由生产入口保存（`FxApp.saveWindowState` + `Workbench.layoutSnapshot`）。
- **工作区**：`ui.workspace` 记上次目录、`ui.recentWorkspaces` 记最近 5 个（最新在前、去重）；启动优先级 `-Dfablecode.project` > 偏好 > 当前目录（此处指工作区/项目根；应用根目录默认 `~/.fablecode`，与当前目录无关）。标题栏 `.fx-title-project` 接 `FPopover`（`Open folder…` + `Recent` 分组，当前项勾选），切换会关全部页签、用新 cwd 重开会话并重扫工作区。无保存工作区（便携版首次启动）时项目按钮显示 `No folder open`；composer 输入区保持常规外观（只禁用 Send，三个芯片仍禁用），避免 borderless TextArea 的禁用底色出现断层。
- **历史恢复**：`session/load` 需 `agentCapabilities.loadSession` 且 `cwd` 与创建时一致；Agent 在响应前用 `session/update` 回放 `user_message_chunk` / `agent_message_chunk` / `tool_call(_update)`，响应后同一 `sessionId` 续聊。OpenCode 2.2 的 ACP id 来自 `session_v2`，旧 `session` 表 id 会 `session not found`。

## 已知风险与坑

- **字节码/运行时必须同版本**：编译、jlink、jpackage 全用同一个 JDK 25，混用会 `UnsupportedClassVersionError`。
- **JDK 25 JNA 原生访问**：FableUI 经 JNA 加载系统库，启动参数必须带 `--enable-native-access=ALL-UNNAMED`（脚本、IDE VM options、jpackage `--java-options`），否则出现 restricted method 警告，未来 JDK 可能阻止。
- **子进程 stdout 只承载 ACP 协议**：任何日志/调试输出混进去都会破坏协议流；stderr 必须异步读，否则缓冲区写满导致子进程挂起。
- **`env` 不得存密钥**：GUI 要提示，日志只记键名不记值。
- **Windows 路径与空格**：进程启动参数按数组原样传递，禁止走 shell 二次解析。
- **`.properties` + `MessageFormat`**：单引号需双写（`It''s`），资源评审逐条检查；不得用 `Properties.load(InputStream)` 的 ISO-8859-1 老路径。
- **ACP 权限线程是单线程 executor**：`AcpPermissionHandler` 在权限线程阻塞等待用户决定。取消整轮 / 关闭服务时**必须**唤醒等待者（`AcpSessionService.cancelPendingPermissions`），否则线程永久卡住，下一次权限请求永远不执行；daemon 线程不阻止退出，问题很隐蔽（2026-11-10）。
- **逻辑字体**（`Dialog` / `SansSerif`），不硬编码物理字体名；不为「恰好放下某段英文」写死像素宽度。
- （历史，已作废）**文字抗锯齿由框架统一处理（2026-10-29，FableUI 0.1.2 / ADR-002）**：Swing 的 `Graphics2D` 默认**不做**文字抗锯齿，但没有进程级开关（实测 `UIManager.put(KEY_TEXT_ANTIALIASING, …)`、`-Dswing.aatext`、`-Dawt.useSystemAAFontSettings` **全部无效**）。FableUI 0.1.2 起由 `FTextSurface` 根容器在 `paint()` 入口注入一次、子孙经 `Graphics` 继承，策略在 `com.fable.paint.FTextAntialiasing`（`-Dfable.text.antialiasing=platform|grayscale|off`，默认 platform）。**应用层不要再出现任何抗锯齿代码**：内容区 / 弹窗各包一层 `new FTextSurface(...)` 即可，标题栏与 `FMessageBox` 框架已自带。
- （历史，已作废）**按钮字号以组件字体为唯一真源（TD-001 已修，2026-10-29 / FableUI 0.1.2 / ADR-017）**：`FControlMetrics.fontSize` 只在 `setMetrics` / `setFontSize` 写入度量的那一刻同步到组件字体，之后布局 / 基线 / 绘制都读 `getFont()`，所以**不再需要**「先 `setFont` 再 `setMetrics`」的配对纪律。改字号仍推荐 `FButtonUI.setFontSize(...)`；`setMetrics` 与 `setFont` 谁后调用谁赢。


## 2026-11-11 · 工作区自动刷新

- 生产 `Workbench` 五秒扫描、左右共享快照；`WorkspaceRefreshGate` 单在途，手动合并一次，定时不排队，目录版本与 close 过滤旧结果。
- 相同快照不重建；列表变化按路径恢复树展开 / 选择 / 滚动，切目录清空。定时刷新不能覆盖运行 / 审批状态栏。
- Git 偏好未接，间隔暂固定五秒；预览不启动定时器。

## 2026-11-11 · 会话模型与页签生命周期

- ~~会话页有真实工作区与启用 Agent 时后台 `prepareAgent` 握手建空会话取模型，无需首次 prompt~~
  （**2026-11-27 修正**：页签构造期预加载**保留**；变的是启动不再自动开空页签——见上方「启动即空态 +
  页签预加载」。切 Agent 仍预加载模型：清旧列表、版本过滤过期结果。空会话不上报索引活动；
  选模型通过 `session/set_config_option` 写回。）
- 文件树选择不代表打开：单击 / 方向键选中，双击 / Enter / Space 通过独立 `setOnOpen` 打开。
- 页签关闭必须清对应缓存与控制器，活动栏重复点击仍是动作；关闭后同文件 / 设置可重开。
- 页签栏不设常驻 `⋯` / `+` 工具按钮：新建会话的常驻入口是 Agent sessions 面板标题行 `+`，页签管理只走右键动作菜单（Close / Close others / Close all / New session）。
- 活动栏选中态只跟面板开合走：`FActivityBar.addItem` 不再自动选中第一项；`Workbench` 监听左右面板 `collapsedProperty` 同步选中 / 清空，右侧 Git 默认收起时不亮。

## 2026-11-11 · M5 分支切换

- `GitService.switchBranch(root, branch, expectedBranch, dirtyConfirmed)` 仅切本地分支，执行前复检源分支与脏状态，
  不自动 stash / commit / force。UI 以控制器 `isBusy()` 阻止运行 / 审批 / 回放 / 取消未收尾时切换。
- 确认框去重、后台执行期间锁定操作，成功刷新树/Git，系统提示写入控制器 items，ACP 会话与文件页签保持。
  失败摘要在分支条下；GIT 日志记录请求 / 结果 / 耗时。
- Git porcelain 必须只解析 stdout，配置读取警告进入 stderr 时不能混入首行。
- HB-042：换行正文的 ScrollPane 要声明水平内容偏向并按传入宽度测高，否则窗口首显按单行高度裁掉尾行；
  只覆盖 computePrefHeight 而不声明 getContentBias 不够。
- 验证：154 项（0 失败 / 4 跳过），临时仓库 7 项，生产入口离屏 15 项、真窗口 16 项，三档缩放。

## 2026-11-12 · Git 设置与分支切换偏好

- 设置页 Git 分区：自动刷新开关、刷新间隔（2–300 秒）、Agent 任务中允许切换分支（默认关闭）。Workbench.saveGitSettings 用 `remember` 落盘后重建刷新定时器，手动 Refresh 始终可用。
- 分支切换是否阻止只看 `git.allowSwitchDuringAgentTask`：默认仍阻止运行中切换；开启后走确认框，不自动 stash / commit。
- 原型场景新增 `settings-git`；设置页四个分区共用 `foot(kind)`，页脚说明按分区取 key。

## 2026-11-15 · 空目录与日志列宽

- 工作区打开判定看**根目录是否存在**（`Workbench.hasOpenWorkspace`），不能看文件树 roots / 文件列表是否为空：
  空目录也是有效工作区，保留分支条与文件树，树内显示 `No files`，状态栏走正常 Ready / 分支信息，
  不回退 `No folder open` / `No project open`。只有根目录不存在或扫描失败才回落空态。
- 抽屉日志时间列固定 82px（与原型同值），完整显示 `HH:mm:ss.SSS`；11px 等宽下 12 个字符约需 73px，
  58px 会把时间压成 `15:00…`。新增 `WorkbenchLogLayoutTest` 用实际宽度对比首选宽度防止回归。

## 2026-11-15 · Logs 通道、Send 提示、会话选中、过滤菜单

- Logs 通道列**不固定宽度、不按全体行拉齐**：通道标签按自身文字宽度占位，消息起点自然错开，通道与消息只留 8px 间距；
  时间 / 级别仍固定（82 / 44）。原型同步把 `.log-line` 从 CSS Grid 改为 flex，否则 Grid 的 `auto` 列仍会按最长通道拉齐。
- 输入器空闲提示 `Ctrl+Enter to send · Enter for newline` 只放在 Send 的 `FTooltip`；操作栏不再显示空闲 hint，
  运行 / 恢复 / 失败状态说明保留，窄宽（<600）时省略的是状态说明。
- 会话列表**不自动选第一行**；选中态只跟随当前打开的会话页签与真实 session id。`SessionPane.setOnSessionIdChanged`
  在 id 回填时通知 `Workbench`，会话页签激活 / 列表刷新 / 页签关闭时统一同步；没有会话页签时清空。预览 fixture 的
  详情 id 与列表 id 不同，预览路径显式选中第一行。
- Logs 级别 / 通道过滤使用真实 `FPopover` 菜单（原型按钮 + `.popover`，不再用原生 `select`）；展开前重建选项与勾选态，
  选择后过滤已有行并同步计数，无匹配显示过滤空态，Clear 后显示无日志空态。

## 2026-11-15 · 页签栏空态、Git 状态配色与浮层高亮

- **没有页签时页签栏整条隐藏**（`FTabBar.emptyProperty` + `Workbench` 绑 `visible`/`managed`）：36px 空栏会让
  `No open tabs` 空态离顶 36px，用户明确要求去掉；回来入口仍是左栏标题行 `+`、空态主行动与文件树。
- **Git 状态在文件树里只用颜色，不再用字母徽标**：`FFileTree.Mark` 只保留样式后缀，行加 `f-tree-row-git-*`，
  `theme/base.css` 给 `.f-tree-name` 着色；规则必须排在 `.f-tree-row:selected .f-tree-name` 之后且同特异度，
  否则选中行的状态色会被主色压掉。Git 面板文件名同色，目录紧跟文件名（不能用 `HGrow` 把目录推到行尾）。
- **非仓库的 Git 面板只保留虚线状态卡片**：原型 §8.1 在 `norepo` 时隐藏 `.git-top` 与提交区，
  Java 侧必须同步隐藏，否则会出现「顶部写着 Not a Git repository、下面又一张卡片」的双份提示。
  Git 面板底部不再有只读说明（2026-11-27 删除 `fx-git-note`）。
- **浮层菜单不预选第一行**：原型 `.is-active` 只由键盘导航设置；`FPopover.show()` 里调 `activateFirst()`
  会让 Open folder 一展开就带底色。键盘上下 / Home / End 在无当前行时仍能正确落到第一行。

## 2026-11-15 · 窄浮层行宽与未跟踪目录

- **浮层菜单行的最小宽度必须小于卡片可用内容宽**：`FPopover` 卡片 180 = 1px 边框 ×2 + 5px 内边距 ×2 + **168 内容**。
  行最小宽取 170 时会向右溢出 2px，悬停底色右侧留白被吃掉，表现为「左右不对称」——只有 180 的窄浮层会踩到，
  360 的分支浮层和 248 的页签菜单看不出来。改行宽前先算 卡片宽 − 边框 − 内边距。
- **Git 状态要用 `--untracked-files=all`**：默认 `normal` 会把整个未跟踪目录压成一行 `?? dir/`，面板只能显示目录名、
  拿不到文件名（`fileName()` 为空、目录名落到 `.dir`），文件树也标不到具体文件。`GitPaths.parse` 仍要兜底去掉尾斜杠。

## 2026-11-15 · 工具活动动效

- **运行中的文字用明暗流光，等待类状态用呼吸，两者互斥**：`FTextShimmer` 每帧替换 `Labeled.textFill`
  为移动的 `LinearGradient`（高光只改明暗，亮字向白 / 暗字向黑，不引第二色相），停止时还原原色；`FPulse` 改透明度，
  周期 1.1s。两者都必须按 `scene != null && visible` 启停，否则节点被摘掉后动画还在后台跑。
- **动效明暗幅度只有一个真源 `FMotion.SHIFT = 0.3`**：流光高光 / 底带各偏移 30%，呼吸最暗 `1 - SHIFT = 0.70`
  由它推出。2026-11-16 用户反馈「流光色差太大、呼吸太暗」后统一，别再分别写 1.0 / 0.4 / 0.55。
- **`setTextFill` 会被 CSS 覆盖**：每次 CSS 重算都会把代码设的填充色冲回 `-fx-text-fill`。逐帧重设的动画可以接受
  （只闪一帧），但不要依赖一次 `setTextFill` 长期生效；需要长期覆盖时用覆盖层或改 CSS 真源。
- **取文字基色必须等样式落地**：行刚建好时 `Label.getTextFill()` 是默认黑，提前记录会做出一条黑色渐变
  （深色主题下整行发黑）。做法是第一帧再读，遇到默认黑先跳过并补一次 `applyCss()`，读不到就等下一帧。
- **思考态总行只放推理文本尾部**：不加 `Thinking · ` 前缀，也不在开头补 `…`（用户明确要求前后都不出现省略号）；
  状态由 sparkles + 呼吸表达。
- 会话级 `CONNECTING` / `CANCELLING` 也算等待：会话头状态点与短语整组呼吸，`RUNNING_TOOL` 不呼吸（交给分项流光）。
- **统一流光 = 统一坐标 + 统一基色（2026-11-20 修正）**：`FTextShimmer.unified(...)` 光有共享坐标空间还不够——
  每个目标各自取 CSS 文字色的话，`text-primary`（名称）与 `text-secondary`（参数）明暗基准不同，仍是两条光带。
  现在 unified 模式锁定一个 `unifiedBase`（第一个可见目标的文字色）并让所有目标共用同一组 Stop；跨度只算到
  最后一个**可见**目标（默认隐藏的 `hint` 不能拉长光带），不可见目标不染色，`layoutX` 变化立即重算。
  工具行 `FStatusRow` 的三个标签（name / argument / hint）同属一条光带。
- **别用「当前页忙」代表「全局忙」（2026-11-20）**：多会话页签下每个 `SessionController` 各管一页，
  `isBusy()` 只约束本页。会话列表打开回调里唯一合法的拦截是「当前页正在恢复**同一个**会话」
  （`Workbench.sameSession`）。换工作区也不许关页签：`switchWorkspace` 走 `SessionController.rebind(Path)` →
  `AcpSessionService.rebind(Path)`（`cwd` 改 `volatile`）只换目录，不动连接与 worker，否则会杀掉在跑的回合。

## 2026-11-16 · 多会话页签与工具行文案

- **会话页签可以并存**：`Workbench.sessionTabs` 按页签 id 保存 `SessionTab(pane, controller)`，首个 id 为
  `session`、后续 `session:2`…；`newSession()` 只追加页签，不再 `removeTab` 旧页签。每个页签独立
  `SessionController`，`activateTab` 同步 `sessionPane` / `sessionController`。`sessionTabBySession`
  保证同一会话只开一个页签（列表重复打开 = 聚焦）。关闭页签只释放本页；`close()` 要遍历全部控制器。
- **命令行分项：任务与命令分两段**：COMMAND 行标签是 `Ran`（`ui.chat.tool.command_ran`），
  行上优先显示任务：`rawInput.description` → tool title（去 `Run` / `Running` / `Executing` 前缀）→ 命令原文。
  title 等于命令、或以 `Stdout:` / `stderr:` / `Output:` / `Exit code` / ` ``` ` 开头、或含换行时，
  说明 Agent 把输出/错误塞进了 title，必须当作「没有描述」而不是显示出来（`ToolCallEntry.looksLikeOutput`）。
  有任务时命令原文进 `ToolActivity.command`，由 `FStatusRow.hint()` 以 `·` + 等宽弱色挂在行尾；
  行上已是命令时次级文本必须为空，不能把同一条命令显示两遍。命令同时保留在 detail 首行（无 `input` 前缀）。
- **目标路径是工作区根时显示根名**：`projectRoot.relativize(root)` 返回空串，必须在**相对化之后**判空并回退
  `rootName()`（如 `FableCode/`）。只靠相对化前的 input → title → name 兜底不够——那时值非空，不会触发回退，
  行上会只剩 `Read` / `Edit` 标签（2026-11-16 目录读取踩过）。见 `ToolCallEntry.relativize`。
- **用户气泡正文要垂直居中**：`.f-message-user .f-message-body` 用 `-fx-spacing:10`，
  `.f-message-user .f-message-paragraph` 设 `-fx-padding:0`。段落自带下边距会让单行消息上 10 / 下 20，
  看起来贴上沿；段间距必须交给容器 spacing。
- **文件预览必须虚拟化**：`CodeLinesView`（`ui.shell`）按固定行高 `ROW_HEIGHT = 19.4` 只建视口 ± 4 行，
  偏移由 `scroll.getVvalue() × (总高 − 视口高)` 算；不要退回「VBox 全量建行」或「3000 行上限 + 截断说明」。
  行号列宽按总行数位数算（`max(56, 28 + 7×位数 + 2)`），5 位以上不能被省略成 `…`；行内 `TextFlow`
  设 `minWidth = USE_PREF_SIZE` 保证不折行。行高只在 Java 里定义一次，CSS 不要再写 `min-height`。

## 2026-11-17 · 组件与项目解耦的边界（P0 已落地）

- **框架边界是「依赖方向」，不是目录**：可抽走的框架包 = `com.fableui.ui` 根 + `core` / `components` / `theme` /
  `layout` / `dialog` / `titlebar`（2026-11-18 起 `icon` 与消息 / 代码块 / 文件树 / 抽屉等应用件已下沉 `app`）；
  `ui.shell` / `ui.conversation` 是应用页面，可以依赖 `i18n` / `acp` / `git` 等。
  `UiFrameworkBoundaryTest`（源码扫描，不用 ArchUnit）守住两条：框架源码不得出现任何 `com.fablecode` 引用；
  框架代码不得出现 `"fablecode.*"` 系统属性字面量。新增框架包要同步进测试的 `FRAMEWORK_PACKAGES`。
- **组件取文案只走 `FxStrings`**：组件内禁止 `I18n.get(I18nKeys.*)`。`FxStrings.Keys` 的字符串值与
  `I18nKeys` 完全一致（`action.copy` / `ui.common.no_data` 等），`FxApp.startUi` 用 `FxStrings.set(I18n::get)`
  注入；未注入时用内置英文默认值。新增组件文案：先加 `Keys` + `DEFAULTS`，再把同 key 加进 `messages_en.properties`。
- **运行模式只走 `FxTestMode`**：框架不读 `fablecode.shot` 之类的应用参数；`FxApp` 解析命令行后
  `setOffscreen(true)`。独立测试也可 `-Dfableui.test.offscreen=true`。
- **主题只有两个入口**：`FxTheme.install(scene, theme)` / `theme.apply(scene)`，顺序固定
  tokens → typography → base → 主题覆盖。页面 CSS 由应用在主题之后追加；组件不再自己找样式表。
- **CSS 归属是可机检的**：`theme/base.css` 只允许 `f-*`，出现 `.fx-*` 即测试失败；页面类 / 场景尺寸
  （图标 13/14/15/16/20/24/28）全在 `pages/*.css`。移动规则时应用级测试要装对应页面样式表，
  不能只装主题——否则量到的尺寸会回落（2026-11-17 活动栏 20→16 踩过）。
- **组件测试统一用 `ui/testing/FxTestHarness`**：`startFx()` / `run()` / `call()` / `scene(...)`（自动装暗色主题）。
  不要在测试里复制 `Platform.startup` 与四条样式表路径；页面测试需要 `pages/*.css` 时自行追加。

## 2026-11-18 · Maven 多模块 + 包名中性化（P1 已落地）

- **两个模块与依赖方向**：`fableui`（可复用框架 + 主题资源，包名 `com.fableui.ui.*`：`FxWindow` + components / core / theme / layout / dialog / titlebar + `theme/*.css`）←
  `app`（应用层，包名 `com.fablecode.*`：入口 + ACP / Git / 会话 / 设置 / 日志 / 工作区 + `ui.shell` / `ui.conversation` + 应用专用组件 / 图标 / 页面样式 / i18n）。
  方向只能是 `app` → `fableui`；框架源码出现任何 `com.fablecode` 引用即失败（`UiFrameworkBoundaryTest` + Maven 依赖方向双重守卫）。
  第一轮的 `fableui-theme` 模块已于同日删除（主题 CSS 并入 `fableui`，`pages/*.css` 与 `icons/` 并入 `app`）。
- **版本与坐标**：子模块不写 `<version>`，继承父 POM；模块间依赖写 `${project.version}`。发布 / 打包仍以父 POM 的
  `0.1.0` 为准，改版本只改父 POM 一处。
- **构建命令**：根目录 `mvn -o clean test` / `mvn -o package` 即可（聚合构建）；只跑应用模块用 `-pl app -am`。
  同级模块在 reactor 内直接解析到 `target\classes`，**开发期不需要先 `install`**。
- **打包**：`package-portable.ps1` 先 `install` 再对 `app` 跑 `copy-dependencies`——只 `package` 时同级模块的 jar
  不在本地仓库，`--input` 目录会缺 `fableui*.jar`。应用 jar 在 `app\target\fablecode-0.1.0.jar`，
  便携版 `app\` 下是两个模块 jar（2026-11-18 实测 61.5 MB）。
- **资源加载**：框架主题 CSS 走 `/com/fableui/ui/theme/...`，应用页面 / 组件 CSS 走 `/com/fablecode/ui/...`，
  图标走 `/icons/...`，都是 classpath 绝对路径；i18n 的 `i18n.messages` 基名与 `app` 的 `i18n/` 资源目录不变。
- **组件归属判据**：认识产品语义（会话消息 / 代码块 / 错误重试 / 文件树 / 底部抽屉 / 图标资源）的组件留在 `app`；
  框架只收「换一个产品也能用」的通用件，并且**不内置图标集**（只接受调用方给的 `Node`，控件 chrome 用 `IconPaths` 本地画）。
- **CSS 分层与加载顺序**：框架 `theme/{tokens,typography,base,theme-dark,theme-light}.css` → 应用 `components/components.css`
  → 应用 `pages/*.css`。图标默认着色（`.f-icon-shape*`）必须留在框架 `base.css`：它是默认层，放到加载更晚的应用侧会压掉
  按钮 / 页签的状态色（2026-11-18 实测 631 像素变色）。
- **测试守卫**：框架侧 `CssIntegrityTest` / `ThemePaletteTest` 只查框架四层；应用侧 `AppCssGuardTest` 查 `components.css` +
  `pages/*.css`；应用测试的样式表 URL 统一走 `app/src/test/java/com/fablecode/ui/TestStylesheets.java`
  （`theme/` 前缀 → 框架资源根，其余 → 应用资源根）。
- **脚本 classpath**：`app\target\classes` + `app\target\<name>-classpath.txt`（`dependency:build-classpath` 的
  输出路径相对各模块 basedir，所以在 app 模块下生成）。不要再拼根目录 `target\classes`。
- **设计 token 前缀 = `-fx-fableui-*`（2026-11-18 第三轮）**：框架里不再出现 `fablecode` 字样（90 个 token、
  554 处框架 CSS + 350 处应用 CSS 引用一次性改完）。`fablecode.*` 系统属性与 `.fablecode` 数据目录属于应用
  产品，保持不动。`CssIntegrityTest` 的「引用必须有定义」是这类改名的兜底：漏改一个 token 会静默失效。
- **框架文案也别带产品名**：`FxLog` 兜底前缀 `[FableUI]`；CSS 头注释、`FTitleBar` / `FxWindow` /
  `FxThemeColors` 的 javadoc 用 FableUI 或中性表述。历史记录（`docs/AUDIT-*`、`docs/HARD-BUGS.md`）里的旧
  token 名不回写。

## 2026-11-18 · JavaFX 伪类参与特异性 + Git 面板可浏览 + 页签状态色

- **JavaFX 的 `:selected` / `:hover` 计入选择器特异性**（与浏览器不同）：`.f-tree-row:selected .f-tree-name`
  按 3 段算，会压掉 2 段的 `.f-tree-row-git-modified .f-tree-name`。2026-11-15 的记录写的是「同特异度」，
  实际实现按 2 段写，于是选中后状态色退回主文字色（HB-049）。正确写法是把行类重复一次：
  `.f-tree-row.f-tree-row-git-* .f-tree-name`；页签同理 `.f-tab .f-tab-label.fx-tab-git-*`。
  **别再用「父行只改底色，压不掉子节点颜色」这句话推结论**，要用 `getTextFill()` 实测。
- **状态色现在有四个落点**：文件树、右侧 Git 面板（字母 + 文件名）、文件页签标题。页签走框架通用属性
  `FTabItem.labelStyleClass(String)`（挂到 `.f-tab-label`，`FTabBar.TabView` 监听 / 卸载），Git 语义留在 app：
  `Workbench.gitMarks` + `applyGitMarks` 在预览初始化、工作区刷新、页签创建时同步 `fx-tab-git-{m,a,d,u}`。
- **右侧 Git 面板行从「纯只读」改成「无写操作但可浏览」**：单击选中（`selected` 伪类）、双击 / Enter 打开只读页签、
  方向键移焦点、`activateTab` 与左侧文件树同步选中；快照重建后按路径恢复选中。stage / commit 等写操作仍不提供。
  旧文档 §8.1「不响应点击 / 悬停 / 选中」已作废（DOC-REVISIONS 有记录）。
- **状态栏显示文件页签路径（2026-11-18 第七轮）**：文件页签激活时显示仓库内相对路径，修改时追加 ` · Modified`；Copy path 是状态栏右侧无底无边按钮（与 Drawer / Git 同款），复制绝对路径，非文件页签隐藏。第六轮「状态栏不显示文件路径」的决定已撤销：文件顶部 `file-crumb` 同轮删除，路径与 Modified 需要状态栏承载。
- **页签不显示状态点（2026-11-18 第八轮）**：`FTabItem.Status` / `statusProperty` 已删除，`FTabBar.TabView` 只渲染图标 + 标题 + 关闭；文件修改由状态栏 ` · Modified` 表达，运行 / 等待 / 失败由会话头表达。不要再往页签加圆点。
- **exe 默认读 `~/.fablecode`（2026-11-18 第九轮）**：`scripts/package-portable.ps1` 不再默认注入 `-Dfablecode.home=$ROOTDIR`；jpackage 产物与开发运行、CLI 一致，配置 / 数据都在 `user.home/.fablecode`。只有显式 `-ImageLocalData` 打包才把 `acp/`、`data/` 固定在映像目录。排查「exe 不读用户配置」先看 `app/FableCode.cfg` 的 `[JavaOptions]`。
- **`preview-ui.ps1` 新增 `-Force`**：透传 `-Dfablecode.shot.force=<selector>:<pseudo>`，交互态截图不用再手拼 java 命令。
  本机 maven 偶尔在 BUILD SUCCESS 后仍返回 1（PATH 里有失效项打印「系统找不到指定的路径」），脚本的
  `$LASTEXITCODE` 守卫会因此提前退出；需要出图时直接用 `app\target\ui-classpath.txt` 跑 `java`。
- **汇总行不再报 `Running`（2026-11-23 修订）**：`ToolSummary` 只输出分类计数，运行中不追加状态短语
  （总行扫光与底部活动行已经表达运行）；排队且没有运行工具时仍附 `Queued`。2026-11-18 第十轮的
  「固定 `Running`」已撤销；命令工具的底部活动短语同时由 `Running command` 收敛为 `Running...`。
- **空 `{}` / `[]` 不是参数（2026-11-18 第十轮）**：`AcpSessionService.summarizeInput` / `summarizeOutput` 用
  `isEmptyContainer` 过滤空对象 / 空数组；否则 `Edit {}` 与 detail `{}` 会占满工具组。
- **同文件连续编辑合并一行（2026-11-18 第十轮）**：`SessionController.canonicalToolId` 在当前展开工具段内按
  `ToolKind.EDIT + target` 复用既有 `ToolCallEntry`，新 toolCallId 记入 `toolAliases`；失败 / 取消行不吸收后续编辑，
  跨工具段不合并；已在渲染的 id 直接写回自己。合并行运行中沿用 `FStatusRow.shimmer`，`ToolCallEntry.reopen`
  在重新运行时重置耗时。
- **fetch 是独立工具分类（2026-11-18 第十一轮）**：`ToolKind.FETCH` 由协议 kind `fetch` 或明确 name
  `webfetch` / `fetch` / `fetch_url` / `web_fetch` 映射；行标签 `Fetch`，目标优先 `locations[].path` →
  `rawInput.url` → title，URL 原样显示；汇总 `fetched N resources`，运行状态 `Fetching resource`，
  不并入 Read / Search，也不参与同路径编辑合并。

## 2026-11-19 · 四处 UI 对齐与动效修复

- 四处修复已落地：① 详情浮层标题加 INFO 图标并把标题行左缘与详情键标签对齐（`FPopover.addTitle(String,Node)` / `SessionPane.rebuildDetails` / `.f-popover-title-row`）；② 无 detail 的工具行用 `FStatusRow.arrowSlot(boolean)` / `syncArrowSlot()` 预留 14px 空白箭头槽保证名称对齐，空白槽不画 chevron；③ `SessionPane.updateComposerPresentation()` 传 `animated = active`，等待审批 loader 也旋转；④ `FTextShimmer.unified(name, argument)` 让名称与参数共享渐变坐标空间，一条亮带连续扫过。
- **坑（测试写法）**：`IconPaths.create` 把 `.f-status-row-arrow` 加在内层 `Path`，显隐切换在外层 `Pane`；断言要看外层视口，不能 `lookup(".f-status-row-arrow")`。
- 验证基线更新：排除 `OpenCodeAcpLiveTest` 后两模块聚合 **348 项 / 0 失败 / 0 错误 / 0 跳过**（原 345/0）；`check-i18n.ps1` 通过；四张离屏截图 EXIT=0；`git diff --check` 干净。未覆盖：真窗口 / 人工交互、真实高 DPI、浅色主题校准。
- 提交状态：代码 + 文档两笔**本地提交**，完成后 `origin/master..master` = 6，**未 push**（推送须用户单独确认）。

## 2026-11-22 · 上下文计量、输入器加载与浮层滚动（当前状态）

- **上下文计量（2026-11-22）**：ACP `session/update` 的 `usage_update` 带 `used` / `size`（可选 `cost`）。`AcpSessionService` 转成 `Event.Usage`，`SessionController` 回填 `SessionPane.setContextUsage`；Send 左侧 14px 环 + `48.2k / 200k`，≥80% 切 warning，tooltip 给百分比。`size <= 0` 视为未上报：**整块隐藏，不显示 `Context…` 占位**（用户明确不想要无意义占位）；换 Agent / 新建会话清空。数字格式 <1k 原值、<100k 一位小数、≥100k 取整、≥1M 用 `M`。
- **输入器加载行（2026-11-22）**：`SessionPane.setComposerLoading(true)` 收起 Agent / 模型 / 权限芯片与上下文计量，只显示一行 `Loading <Agent> · agent, model and permissions…`，扫光复用 `FTextShimmer`；`Event.Models` 或失败结束，加载期间 Send 禁用。初始预加载与切换 Agent 开启。
- **浮层高度与滚动（2026-11-22）**：`FPopover` 卡片高度上限 = **窗口高度 60%** 与首选方向可用空间的较小值；超出进入内部 `FScrollPane`（仅纵向）。首个 `addTitle` 进 header 固定，列表中间的标题仍留在滚动区；靠近右缘改为右缘对齐锚点；展开滚到勾选行，键盘 ↑↓/Home/End 自动可见；`showAt` 同受上限约束。
- **坑（2026-11-22，HB-057）**：`ScrollPane` 算 pref 高度时向内容要高度**不传宽度**，`wrapText` 的模式脚注按单行 75px 量、实际两行 105px，短菜单也出滚动条。修法：按真实内容宽度直接量 `body.prefHeight(width)` / `header.prefHeight(width)`，显式设置滚动层 `min/pref/max`，短内容留 1px 余量。看到「只差一行 / 30px」先量 `content` 与 `viewport`，别先怀疑取整。
- 基线：`fableui` **70 项 / 0 失败**，`app` **290 项 / 0 失败 / 0 错误 / 0 跳过**；i18n 与 diff whitespace 通过。未覆盖：真窗口滚轮 / 键盘 / 三档缩放、浅色主题、真实 `usage_update` 时机与超长模型列表交互；分支浮层搜索与列表同处滚动区，长列表会滚出。

## 2026-11-23 · 图片附件 UI 收紧与预览窗口可缩放（当前状态）

- **输入器缩略图**：待发送条 `FImageThumb` 展示尺寸收紧为 `96×64`（历史用户消息里的 `160×100` 保持）；删除角标收紧高 14 / 图标 10 / padding 0 / 距缩略图边缘 2（BARE 变体同状态栏 Git 按钮）。
- **图片预览**：用户澄清「缩放」指**对话框本身**（窗口层），不是图片内容的滚轮缩放。实现为 `FxDialog.Size.WIDE` + `resizable(true)`（`minSize(360,260)` + `contentFill(true)`）+ 新 `FImagePreview`（按可用区域等比适应、不放大超过 100%）。
- **变更点**：`FxDialog` 新增 `minSize(double,double)` / `contentFill(boolean)`；删除了预览内的滚轮 / 按钮 / 双击切换缩放，对应的 i18n key（`ui.image.zoom_*`）与 `LucideIcon.MAXIMIZE` 字形一并删除。
- **验收**：app 相关用例（`FImagePreviewTest`、`SessionPaneImagePasteTest`）通过；离屏截图 `target/smoke/composer-images.png`、`image-preview.png`、`image-preview-dialog1.png`。真窗口人工拖拽缩放未覆盖。

## 2026-11-23 · macOS 试用 fat 包（试用形态）

- **构建入口**：`app/pom.xml` 的 `fat-jar` profile + 根 POM `pluginManagement` 的 `maven-shade-plugin` 3.6.0。单 jar 合并 app / fableui / JavaFX / Jackson，主类 `com.fablecode.App`，合并 `META-INF/services`，排除 `module-info.class` 与签名文件。`-Dfat.jar.name` 控产物名，`-Djavafx.platform` 选原生库。
- **命令**：`mvn -Pfat-jar -pl app -am -Djavafx.platform=mac-aarch64 -Dfat.jar.name=fablecode-0.1.0-mac-arm64 -DskipTests package`；Intel Mac 把平台换成 `mac`。
- **产物**：mac arm64 / x64 各约 12.3 MB，含 8 个 `.dylib`；`dist/FableCode-mac-0.1.0.zip` 另附说明、启动脚本（`uname -m` 选 jar）与 `acp.example.json`。`dist/` 被 gitignore。
- **验证**：同 profile 的 Windows fat 包真实启动 10 秒正常；mac 包只核对结构，未真机运行。目标机仍需 JDK 25；未签名 / 未公证；OpenCode 仍需单独安装。
- **坑**：aliyun 镜像缺 OpenJFX 的 Intel Mac 分类 jar，需用无镜像 settings 直连 Central（`-gs` + `-s` 同时覆盖全局 settings；只传 `-s` 不够）。

## 2026-11-23 · 工具行为什么会「静止也在扫光」（已修复）

- `FTextShimmer` 的染色只能发生在 `timeline` RUNNING 时；`layoutX` / 场景 / 可见性这类回调只负责 `sync()` 或坐标重算，不能无条件 `apply()`，否则完成 / 排队的静止工具行会被写入某一帧渐变（名称压在暗端，悬停重算才短暂「变亮」）。
- unified 模式的 `unifiedBase` 只是**光带颜色**，不是还原值；`originals` 必须按可见目标逐个记录，`restoreOriginals()` 才会把名称 / 参数 / 命令原文各自还原成自己的 CSS 色。详见 HB-058。


## 文件树五项性能改造（2026-11-26）
- `FFileTree`：顶层物化 + `pendingDirs` 按需建 `Item`；Item 懒 path / 懒 children；可见行前后缀 diff 增量刷新；`expandedSet` 替代全树遍历。
- `WorkspaceService.scanShallow` + `listDirectory`：首屏只扫顶层，展开目录由 `workspaceExecutor` 后台补扫；周期刷新只重扫已加载目录。
- `WorkspacePanelView`：3 种行图标共享 2x `WritableImage`（主题样式表变化时重建）。
- 新测试：`FFileTreeLazyTest`、`WorkspacePanelIconTest`、`WorkspaceServiceTest` 浅扫描 / 目录列举用例。
- **隐藏条目策略（2026-11-27）**：文件树跳过系统隐藏条目（Windows `hidden` 属性 / Unix 点号前缀，如 `.git`），但不按目录名剪枝——`target` / `node_modules` 等非隐藏目录仍展示。扫描入口统一走 `WorkspaceService.isHidden`（`Files.isHidden`，失败按可见），完整遍历对隐藏目录 `SKIP_SUBTREE`。
- **懒加载状态坑（2026-11-27，HB-076）**：「尚未扫描」不是「空目录」。`materialize()` 在 `pendingDirs` 没有条目且配置了目录加载器时必须走 `requestChildren()`，不能写空 `children`，否则后台结果会被 `installChildren()` 丢弃；`hasChildren()` 也要对未扫描目录保留可展开判断，否则二级目录连箭头都没有。深层展开恢复靠 `deferredExpanded` / `resolveDeferred()` 逐层推进。
