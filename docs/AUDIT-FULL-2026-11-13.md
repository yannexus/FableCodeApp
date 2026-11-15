# FableCode 全盘审查：样式、组件、Java 冗余、BUG 与性能

## 1. 基线、方法与结论

- 基线：`cf6d7d77cda1611d9b2d7db7ae4e79e892accd16`，`master`；开始审查时工作区干净。
- 范围：181 个生产 Java 文件、43 个组件源文件、12 张 JavaFX CSS（4,269 行）；扫描 HTML 原型脚本与测试，重点逐段复核 ACP、会话控制、工作台、日志、文件预览与共享组件的调用链。
- 方法：全仓静态索引、CSS 选择器/属性及同体规则扫描、Java 重复块/引用扫描、离屏 JavaFX 探针、内存 ACP 对端探针、完整测试。不是“181 个文件每行都人工验证”，未覆盖外部 Agent 的所有行为。
- 本次仅审查；没有修复业务代码，没有把审计待办扩散写入 TODO/HANDOFF/MEMORY。临时脚本和探针位于被忽略的 `target/`。
- 验证：`mvn -o test` **195 项、0 失败、0 错误、4 跳过**；i18n 静态检查、全部原型 JS 语法检查通过。
- 结论：存在需要先修的会话正确性与 UI 阻塞问题；不能用“测试全绿”判断生产流程已安全。样式并非到处重复同一选择器，主要问题是**同一职责多处维护、公共组件未被调用方采用、Java setter 被 CSS 静默覆盖**。

### 严重级别

- **P1**：可能错工作区、错会话、错终态、明显阻塞、控制语义失实，优先修。
- **P2**：可触发的功能/资源/性能缺陷，或有明确条件的风险。
- **P3**：维护债务、冗余和缺乏统一治理；不等于线上事故。
- **实测**：本轮临时探针复现；**代码确认**：确定的调用/状态路径；**风险**：触发条件或严重程度仍需真实压力/交互验证。

## 2. 优先修复：会话与并发正确性

### B01｜P1｜工作区路径没有传到 ACP 服务，Agent 可能操作错误目录【实测】

位置：`ui/shell/SessionController.java:133-143`；`acp/AcpSessionService.java:285-289, 653, 694`；`ui/shell/Workbench.java:1462-1485`。

控制器接受并保存 `projectRoot`，但创建服务时用 `new AcpSessionService(sink)`。这个构造器的 cwd 固定取 `AppPaths.projectRoot()`，即系统属性/进程目录，而非当前 Workbench 工作区。`switchWorkspace` 没有修改该系统属性，也不应该依赖全局属性修复对象上下文。

探针向控制器传 `D:\IdeaProjects\FableCode\target\other-workspace`，反射检查实际服务 cwd 为 `D:\IdeaProjects\FableCode`。这不只是标签错误：启动子进程、`session/new`、`session/load` 都使用错误 cwd；历史恢复也可能失败，工具目标相对化又使用另一个 root。

建议：生产服务构造器显式接收不可变 cwd；控制器传入当前工作区。覆盖启动恢复目录、切换 A→B→A、历史 cwd 与进程目录不同的集成测试。

### B02｜P1｜“New session”复用旧控制器与 ACP 会话，只清空可见内容【实测】

位置：`Workbench.java:622-624, 690-744`。

新建入口固定 id=`session`。已有页签时 `openSessionTab` 只改标题和空态，不重建/重置 `SessionController.items`、服务的 `sessionId`；之后发送会从旧 items 重建界面并继续旧上下文。运行中点击新建还会把 pane 改成 IDLE/空态，而控制器仍忙。

探针通过同一入口复用分支调用后，输出：`sameController=true retainedItems=1 ACP sessionId=old-session-id`。这是状态保留的确定证据；探针用反射布置会话，不声称已做真实 Agent 全流程。

建议：区分“聚焦已有会话”和“新建会话”；新建必须生成/绑定新的控制器与 ACP 上下文。若首期只支持单会话页签，先明确运行中拒绝新建并提示，空闲新建也要真正清空上下文，不要只改视图。

### B03｜P1｜取消后立刻重发，共享 cancelled 标记污染旧回合终态【实测】

位置：`AcpSessionService.java:373-407, 519-555`；`SessionController.java:278, 307-322, 635-660`。

`cancel()` 立刻发本地 Cancelled，但旧 prompt 仍在 worker 上等待。新 `send()` 在入队前把全服务 `cancelled` 改回 false。旧响应到达后 `runPrompt` 看到 false，错误发出 Completed；UI 将它当作新回合完成。

内存对端实测顺序：第一轮 prompt → cancel → Cancelled → send 第二轮 → 返回第一轮 `stopReason=cancelled` → **第二轮尚未响应却收到 `Completed(cancelled)`** → 第二轮正常 Completed。

建议：请求级 roundId/generation 与取消状态，终态最多一次；排队任务不能改变正在执行回合的状态。UI 也按轮次过滤旧事件。不能只加一个全局布尔补丁。

### B04｜P1｜无限等待 prompt 占用唯一 worker；取消不等于释放执行资源【实测排队；永久阻塞为条件风险】

位置：`AcpSessionService.java:230-234, 388-407, 519-535`；`AcpClient.java:256, 426`。

同一会话串行 prompt 是正确约束，但 worker 同步 `join()` 无截止请求，cancel 只通知 Agent。如果 Agent 不回响应、也不退出，后续 prompt/预加载/模型修改/restore 一直排队。探针确认第二轮在旧响应返回前不会发出。stdout EOF/close 能解开等待，不能把“活着不响应”误称已经兜底。

建议：先定义取消握手/宽限期，超出后关闭连接并重建；或请求 future 可按轮次本地取消，但必须隔离旧通知，禁止旧回合与新回合重叠操作仓库。**不要直接把单线程池换成多线程池并发 prompt**，那会造成更严重的上下文与工具写入竞态。

### B05｜P1｜启动/建会话期间持锁执行 RPC，UI 会等待同一把锁【实测】

位置：`AcpSessionService.java:630-675, 687-708`；读/取消/关闭：`:391, 448, 503`；`SessionController.java:322, 336-342`。

`ensureClient` 在 synchronized(lock) 内等待 initialize（30 秒），`ensureStarted` 内等待 session/new（60 秒）。UI Stop、关闭、`currentSessionId` 均需该锁；Started 的 UI 处理也会读 currentSessionId，恰逢 worker 已进入 session/new 时可卡住 FX 线程。

延迟 initialize 的探针确认：`CANCEL BLOCKED WHILE INITIALIZE WAITING=true`，回复握手/建会话后才返回。

建议：锁内只发布/交换状态；耗时 I/O 与 RPC 在锁外执行，以 generation 校验结果。取消/关闭不能等待握手完成；加“握手不响应时 Stop/关闭仍及时返回”测试。

### B06｜P1｜关闭会话/工作区时在 FX 线程同步等进程退出【代码确认】

位置：`Workbench.java:584-590, 716, 1482`；`SessionController.java:237-239`；`AcpSessionService.java:495-513`；`AcpClient.java:295-314`；`AcpProcessManager.java:110-130`。

页签关闭/工作区切换直接调用 close，最终等待进程 5 秒，再 destroy 等 2 秒，再强杀等 2 秒，stderr close 另有 join。连接关闭本身和等待进程退出应拆分；否则正常 UI 交互可冻结数秒，叠加 B05 更久。

建议：FX 线程先失效 generation、解除回调并摘节点；后台完成进程回收。退出流程允许有界等待，但普通关页签不能同步等待。

### B07｜P1｜权限档位只有视觉变化，行为承诺未接执行路径【代码确认】

位置：`SessionPane.java:445-451, 848-859`；`SessionController.java:510-567`；`messages_en.properties:428-434`。

`setPermissionMode` 只写字段和 updateComposer。全仓没有控制器读取 `permissionMode()`，也没有向 ACP 发送模式配置；权限请求仍统一展示审批。UI 却宣称 Plan 拒绝编辑/命令、Allow all 无需审批、Allow edits 自动放行。

影响：用户以为启用了只读保护或自动审批，但实际语义未落地；Plan 也无法限制不发权限请求的 Agent。

建议：明确客户端审批策略与 Agent 协议模式的边界。仅展示已实现/Agent 支持的能力；不支持时禁用并说明，不能留下看似有效的安全控制。策略不能通过协议提供之外的 optionId 伪造批准。

### B08｜P1｜允许任务中切分支时，系统提示整表重建会丢流式缓存/工具引用【代码确认】

位置：`SessionController.java:168-185`；`Workbench.java:1633-1657`；`ConversationView.java:478-505, 628`。

设置显式允许运行中切分支后，成功/失败回调 `branchSwitched/branchSwitchFailed` 追加 note 后 `pane.setItems(items)`。当前流式正文尚未定稿进入 items，setItems 又 resetStreaming：已显示正文被删除；活动工具组视图也被重建/引用清空，与控制器 toolSegmentOpen 状态脱节。

建议：系统通知通过 appendItem 增量插入，保持当前流式节点/工具段；如需持久源一致性，先定义“实时条目 + 已定稿条目”的统一模型。增加运行中分支成功/失败两条回归。

## 3. BUG、资源与性能

### B09｜P2｜每个输出事件排一个 FX 任务，日志还额外排两次布局【代码确认；压力上限待测】

位置：`SessionController.java:136`；`Workbench.java:2332-2374`；`AcpConnection.java:307-308`。

文本/推理/工具/stderr 各自 Platform.runLater；每条 ACP 通知还记录 INFO，再触发日志监听的 runLater。Logs Follow 每条又排布局和补帧，**200 行上限只约束节点，不约束 FX 队列积压**。隐藏抽屉也处理日志。

建议：后台线程用有界待显示缓冲，FX 每脉冲批量消费；相邻文本合并、同工具只保留最新状态、单次调度和单次跟底，保留事件边界。日志显示拥塞可丢低优先级 UI 更新但不能影响协议终态；给队列长度和延迟压力测试。

### B10｜P2｜每个文本 chunk 从头解析并重建全文，累计二次工作量【实测】

位置：`ConversationView.java:549-562`；`MarkdownRenderer.java:45-55`。

每次 chunk 追加后 body.clear + parse 全部 StringBuilder + 重建所有块。N 个等长 chunk 总解析量约 O(N²)，代码块和布局也反复分配。8,250 字符/150 次 chunk 离屏探针 FX 同步耗时约 **714–1,033ms**，还未包含正常脉冲绘制。此数字是本机示例，不是通用性能承诺。

建议：先合并 chunk 限制 UI 刷新频率；稳定 Markdown 块复用，只重渲染未闭合尾部；解析可在后台按版本做，JavaFX 节点必须仍在 FX 创建/更新。

### B11｜P2｜每次工具状态更新重建整个组，收起状态也构建全部详情【代码确认】

位置：`SessionController.java:412-425`；`ToolGroupView.java:97-122`；`FStatusRow.java:326-333`。

任一工具变化都会 snapshot 全组、clear rows、为所有工具重新创建行、tooltip、详情 Label/ScrollPane 和 loader。总组收起时也照做。保留 Boolean 展开状态不代表节点复用；详情滚动位置、选区及动画连续性仍丢失。

建议：toolCallId → 行缓存，只有变化行更新；默认收起时只维护模型/统计，展开再懒建详情。ToolSummary 的重复遍历也可随后优化，不需要先上多线程。

### B12｜P2｜文件读取与全量着色都在 FX；512KB 限制不能防大量短行【实测】

位置：`Workbench.java:752-798`；`WorkspaceService.java:150-185`；`FilePane.java:136-166`。

双击文件在 FX 同步读盘，然后每行新建 HBox、Label、TextFlow、Text。文件字节上限 512KB，若全是换行仍可创建数十万行。探针 **20KB/20,001 行**仅 setFile 构建约 **508–552ms**，尚未 CSS/布局绘制；UI 可明显卡顿，网络盘更糟。

建议：后台读文件/分词并拒绝过期结果；虚拟化行视图，限制可渲染行数/字符数；不要在后台操作现有 JavaFX 节点。

### B13｜P2｜FPopover 常驻 Scene 事件过滤器无释放，关闭会话后可能被场景强引用【代码确认】

位置：`FPopover.java:115-119, 527-535, 849-873`；`SessionPane.java:118, 212-218`。

show 时向 Scene 注册捕获 this 的两个 handler。hide 只 stopFollow 和 detach，不 remove scene filters；只有再次在另一个 Scene show 才移除旧 Scene 监听。无 dispose/close，触发器摘下也没处理。WeakReference GROUPS 不能解决 Scene → handler → popover → trigger → pane 的强引用链。

建议：区分“收起保留同次点击语义”和“宿主永久销毁”；提供 dispose，解除 Scene filters、trigger handler、引用和组注册；宿主移出场景/关闭时调用。不要简单每次 hide 删除过滤器破坏已修的点击开关语义。增加反复开关会话后的引用/监听计数测试。

### B14｜P2｜工具跨正文的迟到更新会被当作新工具组，旧组状态永久停留【代码确认路径，需真实并行工具复验】

位置：`SessionController.java:344-349, 412-425, 491-504`。

任何 TextChunk 都 closeToolSegment 并清空 toolCalls；若同一 toolCallId 之后仍发状态/结果，computeIfAbsent 重建 entry、新建工具段。旧组可能仍显示 Running，调用被重复计数，丢失旧入参/开始时间。

建议：全回合按 toolCallId 保存模型和原组归属；关闭“连续段”仅停止把新调用追加进去，不丢弃已存在调用的更新路由。新增“工具 Running → 正文 → 同工具 Completed”事件序列测试。

### B15｜P2｜Activity/Output 跟底仍直接同步 setVvalue，未覆盖布局调整【代码确认；待独立交互复现】

位置：`Workbench.java:2119-2131, 2167-2191`。

这两处仍用 vvalue 变化直接改 following，追加后立即 setVvalue(1)。同类会话问题 HB-044 只修在 ConversationView，没有向抽屉传播。内容首次溢出、长行换行后可能停在旧底部并被自动修正误关跟随。

建议：抽取共享的滚动跟随策略（保持 Logs 的手动 Follow 语义与聊天/Activity 的上滚暂停语义可配置），针对每个入口测，而不是复制第三份“两次 runLater”。

### B16｜P2｜索引、设置落盘以及日志重建在 FX 同步执行【代码确认；磁盘速度相关】

位置：`Workbench.java:1868-1892, 1930-1971`；`SessionIndex.java:103-164`；`SettingsRuntime.java:61-67`；`LogSystem.java:48-79`；`AsyncLogWriter.java:228-247`。

会话活动 record 内 load+save，刷新列表又 load；配置保存/备份也同步。保存日志配置还在调用线程关闭旧 writer，join 最多 5+1 秒，之后仍可能同步排空队列和刷盘。小文件同步写是明确的既有选择，不是单凭调用就断言所有机器必卡；但日志重配置的等待路径应拆出。

建议：序列化持久化任务到后台，保留原子写与版本冲突保护；UI 状态不要乐观显示已保存。日志配置热切换异步执行，单线程写盘本身是合理设计。

### B17｜P2｜Git 路径解析重复且未解码 porcelain 引号转义【代码确认】

位置：`GitService.java:44-47`；`WorkspaceService.java:278-279, 316-327`；`WorkspaceModelMapper.java:73-74, 118-129`。

两份 pathOf 几乎逐字相同：trim、按 ` -> ` 截断、去首尾双引号、反斜线换 `/`。默认 git 会把中文等路径输出为 C 风格八进制转义；当前代码没有解码，反而把转义反斜线替换成目录分隔符。路径含前后空格或字面 ` -> ` 也会被误处理。文件树标记与 Git 列表/打开目标不一致。

建议：在 Git 层统一解析 `--porcelain=v1 -z` 的 NUL 分隔记录，产出结构化 GitChange，UI 不再二次解析原始行。测试中文、制表符、换行、引号、重命名和合法含箭头文件名。

### B18｜P2｜可用 Copy path/Open 按钮未绑定动作【代码确认】

位置：`FilePane.java:74-79`；`SettingsPane.java:725-729`。

FilePane 的 Copy path 无 setOnAction；Logging 的 Copy path/Open 由 mini 工厂生成，也没绑定动作。界面可点击却无结果。与明确禁用的 Export 占位不一样。

建议：统一文件/目录动作服务与剪贴板 helper，并在未实现时禁用说明；增加按钮动作断言，不以截图存在按钮作为验收。

### B19｜P2｜工作区单线程扫描不可协作取消，会阻塞切换/手动刷新【代码确认；网络/目录规模相关】

位置：`Workbench.java:254-258, 1644, 2021`；`WorkspaceService.java:102-138`。

单线程可避免同时写/扫仓库，这是合理的；但扫描任务在 Git 状态、目录遍历、分支查询全部结束前占用 worker。目录遍历没有 interrupt/generation 检查，MAX_FILES 只计文件，很多空目录或慢盘仍可遍历很久。门禁过滤旧结果但不终止旧工作，新工作区扫描或 git switch 在它后面排队。

建议：扫描阶段分离并协作取消；版本失效及时停止目录遍历；只读扫描可在有界池中跑最新请求，写操作仍按仓库串行，不能无条件并发 switch 与 scan。

### B20｜P2｜日志列宽策略与规范不符【已收敛】

位置：`Workbench.java:2390-2414`；`pages/drawer.css:94-115`。

每条独立 HBox 的时间/级别/通道只 setMinWidth(USE_PREF_SIZE)，没有按全体可见行统一列宽。INFO/WARN/ERROR、app/acp/agent-stderr 长度不一，后续消息起点逐行漂移。

建议：共享列宽模型（只在可见数据变化时算）、GridPane 或虚拟化列布局；避免每条日志布局重新全表测量。

2026-11-15 复查：按用户反馈取消「通道整列对齐」——通道列改为按自身文字宽度占位，消息起点自然错开；时间 / 级别仍固定，因此不再需要共享列宽模型。

## 4. CSS 与组件治理

### C01｜P2｜FToolbar 密度 API 被 CSS 覆盖，COMPACT 实际仍 8px【实测】

位置：`FToolbar.java:29-43, 76-90`；`theme/base.css:1282-1296`。

Java density COMPACT 指定 gap=4，CSS 对 toolbar/left/right 一律 spacing=8，没有 compact override。探针 applyCss 后：`requested=COMPACT outerGap=8.0 leftGap=8.0`。目前该组件无生产外部调用，因此当前影响为公共 API 缺陷，而非声称现有某工具条已错位。

建议：布局尺寸以 Java 为唯一来源就移除对应 CSS spacing；或全改密度样式真源，不要双写。此类问题需要行为测试，不是只 grep 重复选择器。

### C02｜P2｜FTooltip 没进入生产调用，统一 tooltip 样式形同虚设【实测】

位置：`FTooltip.java:31-37`；`FButton.java:284-289`；`FStatusRow.java:228`；`ToolGroupView.java:178-186`；`base.css:2291`。

组件和页面直接 new Tooltip；`.f-tooltip` 仅由 FTooltip 构造器挂载，而后者没有生产外部引用。探针确认按钮 tooltip 类只有 `tooltip`，FTooltip 才有 `tooltip f-tooltip`，延迟/换行也不统一。

建议：统一 Tooltip 工厂；若坚持 native Tooltip，就将共享规则覆盖 `.tooltip` 并统一时序 API。思考全文 tooltip 需明确宽高/换行边界。

### C03｜P3｜共享组件与页面平行实现，已有可量化重复【代码确认】

- `SettingsPane.setRow:1344-1371` 与 `FFieldRow` 都做左标签/说明+右控件；页面未使用 FFieldRow。
- `SettingsPane.foot:825-872` 与 `FFooterBar` 维护同类 footer；`settings.css:201` 和 `base.css:1300` 的样式体相同（边线、padding、spacing、alignment）。
- `settings.css:37-45` 重写 `.f-nav-item:hover/:on`，与 base 的一部分声明重复；正常变体调整尺寸可保留，不应把状态样式复制过去。
- 扫描发现 FColumnRow、FFieldRow、FFooterBar、FGroupHeader、FToolbar、FTooltip 无其他生产 Java 文件引用（不含其自身示例）。这不是直接删除许可，要区分备用组件与绕过组件另造实现。

建议：先决定组件是否为生产标准；选择采用后删除页面重复壳，否则移除不用的备用 API 和 CSS。不要仅为“复用率”硬把结构不兼容的页面塞进现有组件。

### C04｜P3｜尺寸/间距双真源并不限于 toolbar【代码确认】

例：FField Java spacing=5 / CSS `.f-field` spacing=5；FMessage Java spacing=8 / CSS 同为8；FStatusBar 12/12；FNavList 2/2；FTabStrip Java固定高与CSS min/pref/max高重复；FCodeBlock copy 的 Java 22px 又与 `.f-button-mini` 高度档存在来源竞争。

目前相同值不等于可见 BUG，但改一侧时另一侧可能静默压回。建议建立“结构尺寸归 Java、绘制归 CSS”的单一表，统一清理，不采用今天删除 Java、明天删除 CSS 的点状修法。

### C05｜P3｜页面交互样式与集中 interactions.css 职责不一致【代码确认】

位置：`pages/interactions.css:1-14, 45-68` 与 conversation/settings/panels/shell 中 hover 规则。

当前明确采用页面 hover + 最后加载 interactions pressed；AGENTS 又要求交互归组件而非页面。17 个页面交互选择器分散在各页，选中/hover/pressed 通过追加组合选择器维持。并非现在所有状态都错，但已形成依赖加载顺序的脆弱契约。

建议：统一一套职责：基础组件负责完整状态；页面只挂语义变体 class；集中层只保留跨组件策略，不能发展成所有回归的末尾补丁仓库。为 selected+hover+pressed+disabled+focused 建矩阵。

### C06｜P3｜局部硬编码绘制与模板分散【代码确认】

- `FTabBar.java:555` 拖动阴影 `Color.rgb(0,0,0,0.35)`，而 FPopover 使用 `-fx-fablex-drag-shadow`。
- 总行自定义 SVGPath 箭头与分项 Lucide 是用户明确要求的不同尺寸，**不是应该强制统一的缺陷**；但路径还在 HTML mask 再维护一份，应加几何回归。
- typography 明确允许组件使用档位数值，所以本次**不把所有 12px 当违规**；font-family 集中测试已有效。建议新代码优先角色类，而非全站改字引入视觉回归。

### C07｜P2｜FStatusRow 安装按下态的分支永不执行，且详情行无键盘展开【代码确认】

位置：`FStatusRow.java:167-175, 384-398`。

构造器检查 expandable 时默认永远 false，FRows.install 不会调用；之后 detail/setExpandable 也未补装。可点击详情行仅 MouseClicked，未过滤主键，也没有 focusTraversable/Enter/Space 入口（总组 Button 有，不代表子行有）。

建议：在可展开状态变化时启用/禁用交互，使用组件统一的键盘/鼠标规则；补右键不能切换、Space/Enter 可展开、禁用不响应测试。

### C08｜P2｜设置导航 hover 覆盖基础 pressed，按下没有更深反馈【实测】

位置：`pages/settings.css:37-40`；`theme/base.css:1243-1252`；`pages/interactions.css`。

页面 `.fx-settings-nav .f-nav-item:hover` 比组件 `.f-nav-item:pressed` 多一个类的特异性，后者即使是 pressed 也压不过页面 hover；集中 interactions 又没有导航覆盖。按正式顺序加载CSS并同时置 hover+pressed，探针输出 `SETTINGS NAV hover==pressed=true`。

建议：删除页面复制的状态绘制，统一让组件管hover/pressed/selected；确需变体则把完整状态矩阵放同一职责层。不是再往最后补一条选择器就认为治理完成。

## 5. Java 冗余、模型与结构

### J01｜P3｜旧流式 caret 与 streaming 模型字段已经失去生产用途

位置：`ChatMessage.java:18-21, 64-86`；`FMessageBody.java:46-47, 234-246`；`base.css:1413`；`ConversationView.java:573`。

全生产调用只有 streaming(false)，没有开启；ChatMessage.streaming 渲染未读取。光标、状态字段、withMarkdown/withTools 等旧接口增加概念负担。建议先查外部 API/测试依赖再删除；不为每个“暂未调用”方法单独加抽象层。

### J02｜P3｜Git pathOf 重复已经复制出同一个 BUG

详见 B17。这里应消除协议解析的重复真源，而不是只把两个方法提到 UI 工具类；结构化模型应由 Git 层提供。

### J03｜P3｜Workbench/SettingsPane/SessionPane 职责集中，fixture 与生产混排

规模：Workbench 2,620 行，SettingsPane 1,559 行，SessionPane 1,091 行；FPopover 929 行、FTabBar 1,219 行。

行数不是 BUG，但 Workbench 同时负责 UI 构建、持久化、Agent 目录、会话恢复、Git 调度、日志事件、滚动、窗口布局、fixture；共享字段造成“new session只改pane不改controller”这类失配。SettingsPane 还内置单独的 invalid 编辑弹窗 fixture，与生产 AgentEditDialog 另造表单。

建议按状态所有权拆：SessionHost（pane/controller/service绑定）、WorkspaceCoordinator、DrawerLogPresenter、Settings persistence adapter；fixture 只负责喂模型，避免构造第二份生产 UI。不是为了拆文件把同一共享状态传十个类。

### J04｜P3｜每次状态/输入变动重建芯片 graphic 与 tooltip

位置：`SessionPane.java:358, 490-566`；`ToolGroupView.java:178-186`。

input.textProperty 每键调用 updateComposer；该方法还重建 Agent/模型/权限 HBox、Label、Lucide 节点并重新设置活动状态。工具每个 chunk 的 syncActivity 也触发同样逻辑。建议发送可用性更新与状态展示分离，文本/图标对象缓存，值没变化不重建；这是 B09/B10 高频路径的额外放大器。

### J05｜P2｜列表运行状态与 About 信息仍使用非真实值

位置：`Workbench.refreshSessionList:1900-1910` 固定 SessionState.IDLE；`SettingsPane.buildAbout:773-777` 固定 Java 25.0.1/Adoptium、Windows 11/x86_64。

会话列表无法准确表示活跃会话运行态；About 在不同 runtime/平台显示错误信息。建议按活跃 sessionId 合并状态、相对时间定期轻量刷新；About 从实际 JVM/系统读取，不改 JDK25 编译基线。

## 6. 不应误判/盲改的点

1. 同一 ACP 会话顺序执行 prompt、权限逐条展示、日志单线程顺序落盘都有合理依据；不因“看到 singleThread”就换并发池。问题在无期限阻塞、长锁、取消与关闭不释放，以及无界队列。
2. Git stdout/stderr 已用虚拟线程同时排空，并有命令超时，不再重复报告旧的 waitFor 管道互等问题。
3. WorkspaceRefreshGate 的失效结果过滤、手动请求合并已存在；本轮 B19 针对的是仍在执行的旧任务，不是混淆“旧结果回填”。
4. 会话活动行的空态清理、父节点/场景摘下停转、LINEAR 与最新跟底保护已有测试，不能重复报旧 A-1/A-2 已修项。
5. CSS 同一属性只发现一组直接重复声明 `.f-toolbar-right` alignment（共享组 center-left 再单独 center-right）；这是正常的基础+专用覆盖，**不算缺陷数量**。跨选择器同体的文字色/字号也可能只是正常语义不同，不能全部机械合并。
6. 命名 `Color.TRANSPARENT`、SVG 原始数据的 Color.web、诊断缺失色等不与任意业务硬编码同等处理。
7. 原型是验收基线，但不替代生产调用链；fixture有时间/按钮/权限样式不等于实际行为已接通。

## 7. 修复顺序与验收建议

### 第一批：会话正确性（优先于大范围 CSS 重构）

B01 cwd → B02 新建/复用分离 → B03 请求级轮次 → B04/B05/B06 无长锁、可取消、异步回收 → B07 权限真实语义 → B08 增量系统通知。

必须补的自动化：不同 cwd、New session 上下文隔离、cancel立即resend、延迟initialize/session-new时UI可操作、忽略cancel的Agent、关页签后迟到事件、运行中分支提示不丢正文。

### 第二批：高频路径与资源

B09 批量派发 → B10 Markdown尾块/节流 → B11 工具行复用 → B12 文件虚拟化 → B13 popover dispose → B14 跨正文更新路由 → B15/B16 抽屉/持久化。

测量：100/1,000事件每秒突发、FX任务延迟、长会话节点数、GC/分配率；20k行预览、反复开关100个会话后实例数。不能仅凭单次毫秒数选线程池大小。

### 第三批：组件单一真源

C01/C02/C07 先修可测的 API/交互问题，再 C03-C06/J01-J05。保留视觉基线，以区域渐进迁移，不一次性重写4,269行CSS。

验收矩阵：深/浅主题、100/125/150%、常态/hover/pressed/focus/disabled/selected组合、生产入口、抽屉与弹窗；原型与JavaFX同步。真实鼠标/键盘、真实DPI显示器和真实Agent需另行人工验证。

## 8. 本轮证据与限制

临时文件（均在 target，不入库）：
- `audit-css-results.txt`、`audit-java-results.txt`、`audit-thread-index.txt`：候选索引，不等于全部都是缺陷。
- `smoke/AuditAcpProbe.java`：取消后重发旧终态与排队。
- `smoke/AuditLockProbe.java`：握手等待期间取消取锁阻塞。
- `smoke/AuditUiProbe.java`：toolbar密度失效、tooltip类、流式/文件构建耗时、控制器cwd。
- `smoke/AuditNewSessionProbe.java`：现有页签的新建入口保留旧控制器/items/sessionId。
- `full-audit-tests.log`：195项全量测试。

限制：未做JFR长时剖析、堆转储、外部Agent实测、真实高DPI/鼠标键盘全场景走查；部分发现为静态路径而非实际事故。外部依赖与原生窗口未做专项安全审计。本报告不是声称不存在其他BUG。

## 9. 修复状态（2026-11-13 续修）

> 本节只登记“哪些结论已落到代码、用什么证据”，不改写上文原始记录与行号；未列出的项仍按原文处理。

| 项 | 状态 | 落点与验证 |
|---|---|---|
| B01 工作区 cwd | **已修复** | `AcpSessionService(Consumer, Path)` + `SessionController` 显式传 `projectRoot`；未新增探针 |
| B02 New session 复用旧上下文 | **已修复** | `Workbench.newSession()`：运行中只聚焦，空闲时先关旧页签再新建控制器 |
| B03 取消后重发污染旧回合 | **已修复** | 请求级 `Round` + 单次终态；`AcpSessionServiceTest.cancelThenResendKeepsRoundEventsScoped` |
| B04 无限等待占用 worker | **已修复** | Stop 立即发布 `Cancelled`，2s 宽限后 `terminateNow()`；新 prompt 只排队一条 |
| B05 锁内 RPC | **已修复** | `ensureClient` / `ensureStarted` 的 RPC 都在锁外，结果按 `clientEpoch` 校验 |
| B06 关闭阻塞 FX | **已修复** | `retire()` = `abort()` + 虚拟线程 `close()`；`AcpClient.abort()` 不等待管线和进程退出 |
| B07 权限档位只有视觉 | **已修复** | 新增 `AcpSessionService.PermissionPolicy`（ASK/EDITS/ALL/PLAN）；`SessionPane.setOnPermissionModeChanged` 接到真实审批策略，只从协议选项里挑 `allow_*` / `reject_*`；`permissionPolicyAllAutoApproves` / `permissionPolicyPlanRejectsWrites` |
| B08 分支提示重建整表 | **已修复** | `appendSystemNote()` 改为 `pane.addItem()` 增量插入，不定稿流式段 |
| B09 每事件一个 FX 任务 | **已修复** | `SessionController` 串行缓冲 + 单次 `runLater` 排空，单脉冲上限 256 |
| B10 每个 chunk 重解析全文 | **已修复（节流）** | 排空时合并相邻 `TextChunk` / `ThoughtChunk`；`SessionEventCoalescingTest` 3 项 |
| B11 工具组整组重建 | **已修复** | 收起不建行、展开补建；只重建内容变化的行；`ToolGroupViewTest` |
| B12 文件读取/着色在 FX | **已修复（缓解）** | 读取移到虚拟线程并按工作区根校验结果；渲染上限 3000 行 + 截断说明（`FilePane.MAX_RENDERED_LINES`、`ui.file.lines_truncated`）；`FilePaneTest`。未做真正虚拟化 |
| B13 FPopover 场景过滤器泄漏 | **已修复** | `FPopover.dispose()` + `SessionPane.dispose()`；页签关闭/应用退出时调用 |
| B14 工具跨正文迟到更新 | **已修复** | 回合内保留 `toolCalls`，按 `toolCallId` 归属到工具段；已关闭段通过 `ConversationView.updateToolMessage` 就地回写；`ConversationToolSegmentTest` |
| B15 抽屉跟底未覆盖布局 | **已修复** | `Workbench.scrollToTail()`：布局后置底 + 次帧补一次，Activity / Output / Logs 共用 |
| B16 持久化在 FX 同步 | **已修复** | 会话索引 record/load 走串行后台线程（`persistenceExecutor`，只应用最新一次结果）；日志热切换移到 `SettingsRuntime.saveAsync` 的专用线程，落盘仍同步返回结果 |
| B17 Git 路径重复且不解码转义 | **已修复** | 新增 `GitPaths.parse`（UTF-8 字节解码、重命名、引号）；`git status` 增加 `-c core.quotePath=false`；`GitPathsTest` 5 项 |
| B18 Copy path / Open 未绑定 | **已修复** | 新增 `FileActions`（剪贴板 / 系统文件管理器）；文件页复制绝对路径，设置页 Logs 两键接动作，平台不支持时禁用 |
| B19 工作区扫描不可取消 | **已修复** | `WorkspaceService.scan(root, cancelled)` 在目录遍历与 git 分支查询前检查取消；`Workbench` 用票据有效性作为取消条件；`WorkspaceServiceTest.cancelledScanStopsCollectingFiles` |
| B20 日志列宽不齐 | **已修复** | 时间 / 级别固定（82 / 44），通道按自身文字宽度占位、消息列独占伸缩；2026-11-15 按用户反馈取消通道整列对齐，时间列完整显示 `HH:mm:ss.SSS` |
| C01 FToolbar 密度被 CSS 覆盖 | **已修复** | 删除 `.f-toolbar*` 的 `-fx-spacing` / `-fx-alignment`，结构尺寸归 Java |
| C02 FTooltip 未进生产 | **已修复** | `FButton` / `FTabBar` / `FTable` / `ToolGroupView` 统一改用 `FTooltip` |
| C03 组件与页面平行实现 | **已决策** | `FFieldRow` / `FFooterBar` 不迁移（布局契约不同），保留为备用组件；理由与权衡见 `.mem/DOC-REVISIONS.md` |
| C04 尺寸双真源 | **已修复** | 删除 `FToolbar` / `FField` / `FMessage` / `FStatusBar` / `FNavList` / `FTabStrip` 的同值 CSS 声明，结构尺寸归 Java；`FCodeBlock` 的 22px 死声明删除 |
| C05 交互样式职责 | **已决策** | 维持“组件管 hover/pressed/selected、页面只加语义变体”，设置页重复 `:hover` 已删除；不引入集中层补丁仓库 |
| C06 局部硬编码绘制 | **已核查** | `FTabBar` 拖动阴影已走 `-fx-fablex-drag-shadow`（R-7）；总行箭头尺寸是明确的产品要求，不作合并 |
| C07 FStatusRow 按下态/键盘 | **已修复** | 按下态在 `setExpandable(true)` 时补装；仅主键切换；Enter / Space 可展开，可展开行进入焦点链 |
| C08 设置导航 hover 压 pressed | **已修复** | 删除页面复制的 `:hover`，保留“无左侧指示条”的 `:on` 变体 |
| J01 caret / streaming 死代码 | **已修复** | 上一轮删除 `.f-message-caret`、`streaming()` 与测试断言 |
| J02 Git pathOf 重复 | **已修复** | 收敛到 `GitPaths`（见 B17） |
| J04 输入器每键重建芯片 | **已修复** | `SessionPane.updateComposer` 拆分可用性更新与展示重建，展示按状态签名去重 |
| J05 列表状态与 About 假数据 | **已修复** | 会话列表按当前打开会话合并运行态；About 从 JVM / 系统属性读取版本与平台 |

验证：`mvn -o test` **211 项 / 0 失败 / 0 错误 / 4 跳过 / 40 个测试类**；`check-i18n.ps1`、`git diff --check`、原型 JS 语法检查通过。仍未做真实 Agent 忽略 cancel、真实并行工具、真实高 DPI 与人工交互走查；C03/C05 为决策项，不产生代码改动。
