# FableCode 项目长期记忆

- **浮层展开期间换内容用 `refreshLayout()`，不要 `open()` 重开（2026-12-13）**：`open()` 已展开时是收起语义，逐键调用会闪；改完内容调 `refreshLayout()` 原地量高定位。`clear()` 会清掉当前高亮行（否则 Enter 触发已移除的行）；带修饰键的 Enter 不当作菜单确认，宿主可以用 Ctrl+Enter 做发送。非按钮触发的建议浮层用 `open(anchor, placement, false)`，否则用户点进输入框定位光标后，下一次输入会被「刚才按在锚点上」的记录吞掉。
- **ACP 命令列表是整表替换（2026-12-13）**：`session/update.available_commands_update` 每条都替换全部 `availableCommands`，空数组表示撤回；`input.hint` 可空。命令属于会话，换 Agent 或换会话必须清空并等新通知，不做本地缓存与合并。
- **ACP 通知先于请求响应落地（2026-12-13，真机踩坑）**：`session/update` 由读线程直接分发，而 `session/new` / `session/load` 的 `sessionId` 要等 worker 拿到响应后才写入。OpenCode 在响应后立刻发 `available_commands_update`，严格按 `sessionId` 过滤会把唯一一次命令列表丢掉（输入 `/` 永远没菜单）。会话级通知在 `sessionId` 尚未发布时应放行，其余仍按当前会话过滤；写回归测试时把通知写在响应之前。Node 探针（`acp-probe-new.js` / `acp-probe-load.js`）可直接验证 Agent 的真实通知时序。

- **虚拟化视图接 `FTextSelection` 的两个前提（2026-12-11）**：①子节点顺序必须与视觉顺序一致（`collectRuns` 按场景图顺序拼接复制文本，向上滚动补的行不能追加到末尾）；②有选区时要钉住已物化的行，否则窗口一移动就回收了选区起点节点，`remapAnchor` 只能清选区。文件页 / diff 页的上限是 500 行，超过后停止扩大钉住集合。装饰列（行号、`+`/`-` 标记）挂 `IGNORE_CLASS`。
- **会话皮肤切换必须先解绑原生皮肤的内容监听（2026-12-11，HB-098）**。`ScrollPaneSkin.dispose()` 不会摘掉内容节点上的 bounds 弱监听，也不会把内容从内部 `viewContent` 移除。原生 → 窗口化前必须 `setContent(null)` 让旧皮肤自己解绑，再 dispose 和重挂；否则恢复长会话时会连续空指针。
- **长会话滚动以专用视口的行坐标为准（2026-12-11，HB-097）**。测高、物化、摆放和滚动条投影在同一次布局提交。回归要观察每个 pulse 的可见消息与鼠标抓点，最终的 `vvalue × scrollable` 无法说明中间帧有没有回弹。下面 12-09 的占位块与原生皮肤结论是历史实现。
- **不再冻结会话内容高度（2026-12-09 定案，HB-093）**：滚轮上翻时钉住消息列 min/pref/max 的机制已删除——它会取到过渡帧的视口高度（日志 `content=752 model=99,766`）、在窗口重建后留下空带并把可拉伸的行拉高（实测行高被写脏），三次引发回归。现在内容高度始终跟随模型，位置只靠行锚点（按节点实际几何、以布局前可滚动高度为分母写入）。**行高实测后必须 `syncGapHeights()`** 把占位块高度重算（`modelDirty` → `afterLayout`），否则「内容总高 = 模型高度」不成立，锚点会退到「最后一行」。`~/.fablecode/scroll-trace.on` → `scroll-trace.log` 是排查入口。
- **滚动空白的兜底与诊断开关（2026-12-09）**：`~/.fablecode/scroll-trace.on` 存在即把会话滚动轨迹追加到同目录 `scroll-trace.log`（每次调用重新判断；`-Dfablecode.scroll.trace.dir` 可改目录；surefire 测试进程默认不写用户目录）。空白判定用 `.viewport` 的场景矩形（`viewportShowsNoRow`），`afterLayout` 里 `repairBlankViewport()` 把视口压到的占位块行补物化；`computeWindow` 里另有 `coverViewport`。注意：**不能**用「视口顶边 − 消息列顶边」当窗口偏移——`computeWindow` 常在 vvalue 变化的瞬间调用，皮肤还没移动内容，量到的是旧位置（实测窗口会挑到 1500px 外）。
- **会话窗口化的行几何只有一套（2026-12-09，HB-093）**：`ConversationView` 的「行顶」「视口落在哪一行」「锚点」必须全部按 `thread` 实际子节点几何算——行节点读 `boundsInParent`，占位块（`makeGap` 用 `userData` 记 `[from,to)`）内部按模型高度累加（块高同一套模型，严格同构）。锚点只在目标像素与当前像素差 >24px 时写 `vvalue`，且写入必须以「本次布局开始前的可滚动高度」为分母：`ScrollPaneSkin` 在内容变高后会用上一轮高度把 `vvalue` 换算成像素再改写，用新高度写会被二次换算挪 13~18px。不要在皮肤布局前 resize 内容（已删 `settleWindowGeometry`）。`onScroll` 用「内容高度刚变 + 新旧像素差 ≤24px」识别皮肤换算，别再用时间窗。
- **巨类只按职责拆，不按行数拆（2026-12-04）**：`Workbench` / `SettingsPane` / `SessionPane` / `SessionController` / `AcpSessionService` 是多职责壳类，按预览场景、设置分区、日志抽屉、Git 操作、事件泵、工具模型、选择/权限/提问分阶段拆；`FTabBar` / `FPopover` / `FTextSelection` 是单一机制，拆开只增加跳转成本。测试使用的包内钩子（`Workbench.logUiLive` / `acceptLogEvent` / `syncSessionTabTitle` / `workspaceRoot` 等）必须保留为委托门面。统计行数用 `(Get-Content file).Count`；`Measure-Object -Line` 会漏掉空行，导致报小数百行。
- **状态栏是推送式，页签内部状态必须显式回调（2026-12-04）**：`Workbench.updateStatus()` 只在页签选中、后台任务变化、会话 `setState` 时运行；任何「不改页签但改变当前上下文」的交互（如设置页左栏切分区）都要自己触发刷新，否则左侧文案停在旧值。文件页签的 ` · Modified` 必须与标题颜色同源读实时 `gitMarks`，不能读打开时的 `FilePreview.modified` 快照。工作区扫描失败分支也不要直接写死 `No project open`，统一交给 `updateStatus` 按当前页签推导。
- **滚动条位置只由容器与 padding 归属决定（2026-12-03）**：`ScrollPaneSkin` 把纵向滚动条画在 `ScrollPane` 的**内边距之外**——`ScrollPane` 的 padding 只推内容，条本身不动；而外层容器的 padding 会把整条 ScrollPane（含滚动条）往里推。所以想让滚动条贴住卡片/面板内缘，内边距必须加在 ScrollPane 的内容层（如 `.f-popover-body`）而不是卡片（`.f-popover`）上。浮层曾因卡片留 5px 导致滑块离右边框 7px（125% 下 9 物理像素）；改法后滑块自身内缩 2px，与原型 `::-webkit-scrollbar-thumb{border:2px solid transparent}` 一致。注意：把 padding 加到 ScrollPane 上会挤掉视口高度（`FPopoverOverflowTest.shortMenusDoNotShowScrollBars` 会报 content > viewport），因为纵向尺寸预算把 insets 既算进高度又算进 chrome。
- **JDK 25 启动告警的两个开关（2026-12-03）**：`WARNING: A restricted method in java.lang.System has been called`（jansi / JNA 的 `System::load`）由 `--enable-native-access=ALL-UNNAMED` 消除；`sun.misc.Unsafe` 的 terminally deprecated 告警由 `--sun-misc-unsafe-memory-access=allow`（JDK 24+）消除。用 `--module-path` 启 JavaFX 时要写 `ALL-UNNAMED,javafx.graphics`，漏掉 `javafx.graphics` 盖不住 JavaFX 自己的原生加载，而对非模块化 JVM 写上它又会得到 `Unknown module` 告警。脚本统一走 `scripts/_jvm-quiet.ps1`：`Enable-FableQuietMaven` 追加 `MAVEN_OPTS`（Maven 自己的 jansi / guava 才是刷屏来源），`Get-FableQuietJvmOptions` 生成应用侧参数，且按 `java -version` 主版本决定传不传，老 JDK 上不传未知参数。
- **会话滚动成本由节点总数决定，不能靠按节点缓存（2026-12-05）**：消息列是普通 `VBox`，历史全量常驻；滚动时整窗变脏，Prism 对整棵子树关闭预裁剪（`NGNode.doRender` 的 `setHasPreCullingBits(false)`），每帧遍历并绘制全部历史节点。曾给每条消息开 `cache=true + CacheHint.SPEED`，单张纹理 125% 下约 2.5MB，200 条约 500MB，逼近默认 `prism.maxvram=512MB`；超限后每帧 `CacheFilter rebuilding` = 消息条数，300 条从约 43ms 恶化到 133–177ms。已移除该缓存；根治要窗口化（只保留视口附近节点）。诊断用 `-Dprism.maxvram=2g -Dprism.targetvram=1g` 区分「纹理池」与「栅格化」瓶颈。
- **离屏纹理上没有 LCD 平滑（2026-12-03）**：`ScrollPane` 的默认皮肤会给 `.viewport` 开 `cache=true`，内容先画进带 alpha 的离屏纹理再合成；Prism 在离屏纹理上**不做 LCD 子像素平滑**，所以即使 `-fx-font-smoothing-type: lcd` 生效、`Text.getFontSmoothingType()==LCD`，浮层里的文字在屏幕上仍是灰阶（发虚）。`FPopover` 用 `uncacheViewport()` 关掉视口缓存（皮肤替换与 show 各一次）。判断方法：屏幕抓取文字像素的通道差 max−min，缓存开约 12、关掉约 38（普通 Label 约 41）。同类风险：任何给可交互/文字容器加 `cache` 或 `-fx-effect` 的地方，都可能把文字推进离屏纹理。
- **非整数 DPI 下小图标优先矢量（2026-12-04）**：本机 `Screen.getOutputScaleX()==1.25`，16px 位图在标题栏被 Prism 线性插值成 20 物理像素；`ImageView.smooth=true` 只会更糊，`false` 出锯齿。品牌标记改为同一份 `design/brand/fablecode-f-block-squircle.svg` 经 `FIconRegistry` 生成的 `SVGPath` 节点，任意缩放清晰；固定 16×16 的 `Pane` 视口防止 `Group` 按内容包围盒占位。排查图标发糊先看实际输出缩放；打包 exe 的图标正确但任务管理器/任务栏仍显示 Java 默认图标，多半是 Windows 图标缓存，重启资源管理器即可，不要误改 jpackage `--icon`。
- **字体平滑是全局渲染属性（2026-12-01）**：`-fx-font-smoothing-type` 不继承，必须落在 `*` 选择器；`Text` 默认 `GRAY`。设置页 `Appearance → Font smoothing` 的 `Gray / LCD` 存 `AppSettings.Fonts.smoothing`（默认 LCD），预览只生成 `.fx-font-preview *`，保存后才替换正式会话样式。`shell.css` 的静态 `*` LCD 只作运行期样式加载前的兜底。
- **滚动条最小滑块（2026-12-01）**：JavaFX `ScrollBarSkin.minThumbLength()` 包私有且默认 `1.5 × 宽度`，10px 条只有 15px；`FScrollBarSkin` 全局替换 `.scroll-bar`，下限 40px、短轨道取一半，省略两端箭头，保留轨道点击 / 拖动 / 键盘。轨道点击目前直接跳到点击位置，不是原生分页。
- **页签 pressed 事件冒泡（2026-12-01）**：`FRows.install` 在行根节点监听 `MOUSE_PRESSED`，关闭按钮的事件会冒泡到页签，导致整枚页签置 `:pressed`。`FRows.install(node, predicate)` 的过滤器只决定整行是否进入 pressed，不 consume 事件；`FTabBar.TabView` 用 `!isInside(target, close)` 排除关闭子树。
- **Manage agents 必须接真实回调（2026-12-01）**：Agent chip 浮层每次展开前重建，菜单项动作用 `() -> onManageAgents.run()` 读取当前注入值，不能在构造期捕获空实现；入口打开设置页 `Agents` 分区，图标槽保持隐藏。
- **Jump to latest（2026-12-01 更新）**：36×36 纯图标按钮，停在滚动条一侧、离开消息列文字区域；「已到底」按像素余量 ≤2px 判定，不用固定 vvalue 比例，位置到底会自动恢复跟底并收起按钮；未读文字只进 tooltip / 无障碍名。投影挂在 `mouseTransparent` 兄弟节点，避免 `-fx-effect` 扩大命中区。
- **历史会话 Agent 不可用（2026-11-27）**：`SessionRecord` 只存 Agent 显示名。恢复时会话记录里的 Agent 已被删除 / 禁用（`Workbench.agentIdOf` 只认仍启用的 Agent）时，**不静默回落到默认 Agent**——ACP 会话与 Agent 绑定，换 Agent 无法复用旧上下文。改为 `SessionController.restoreUnavailable()`：不建 `session/load`，只加载本地快照（无快照直接落 IDLE），`agentSelectionRequired` 丢弃构造期预加载事件并拦住 Send / Queue；芯片 / Details / 会话列表统一显示 `Agent unavailable`（列表由 `sessionAgentLabel()` 映射，写回索引仍是原值），占位 `Select an agent to continue…`，用户手选当前启用 Agent 后解除（等于开新会话）。
- **Shell runner 纳入 Settings 草稿（2026-11-27）**：设置页 `Shell runner` 的 `Browse...` / `Clear` 只改草稿并点亮 unsaved（`stageCommandRunner`），`Save changes` 才在 Agent 配置保存成功后 `persistCommandRunner()` 落盘，失败在分区下方就地报错并保留未保存状态可重试；`Cancel` / `revertDraft()` 回滚到 `savedCommandRunner`。未保存状态按 Agent 草稿 + runner 实际值一起重算，改回已保存值不会误点亮 Save。
- **首次无工作区选目录后会话不可用（2026-11-26，已修复）**：无工作区时创建的会话页没有 `SessionController`，切目录只 rebind 已有 controller，导致页签永久 `No folder open`。修法是抽 `attachSessionController()`，切工作区时给无 controller 的空页签补建并置 workspaceReady；同时把上次工作区从 `settings.json` 迁到 `data/workspace.json` 第一项，启动逐条跳过失效目录。
- **行内代码与正文的中线对齐（2026-11-30）**：正文 14px / 行内代码 12.5px 等宽共用基线时，墨迹高度差让代码看起来「只有底部对齐」。修法是给代码 `Text` 设 `translateY = -1.2`（`INLINE_CODE_LIFT`）。**不要用字体度量盒算差值**：度量盒给出 2.3px，但等宽字体可见墨迹比盒子小一圈，抬 2.3 反而上浮；1.2 是离屏 A/B 实测值（0.8 偏低 / 1.6 偏高）。`Text.baselineOffset` 只读，改不了；`translateY` 不参与行高，选区从 `rangeShape` 经 `localToScene` 映射会跟着移动。
- **列表标记列必须定宽（2026-11-30，2026-12-02 间距 2.5）**：`FMessageBody.listItem` 的标记 TextFlow 与正文原本都是 `shrink=1`，长正文把标记压到 0 宽 → `"2."` 折成两行、正文左缘随内容浮动。修法是标记单独成列：`minWidth=20` + `FFlex.setShrink(markFlow, 0)` + 右对齐，与正文固定 2.5px，正文左缘恒 22.5。列宽必须按**两位数**取（`"10."` 在 14px 下约 20px），否则第 10 项起整体右移 2px。嵌套层级放 `MarkdownBlock.ListItem.depth`，用缩进栈按相对缩进判定，段落 / 标题 / 表格 / 围栏要清栈。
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
- **输入器消息队列（2026-11-26，2026-11-27 补）**：运行 / 等待审批 / 等待提问时可把下一条放进 `SessionController.ComposerQueue`（内存上限 10，先进先出）；正常回合结束自动发队首，Stop / 失败暂停并保留，点 `Send queue` 或手动发一条成功后恢复；点队列条目取回输入框编辑（用户拍板），队列不写消息流 / 快照，切工作区与关会话清空。2026-11-27：运行态 Queue 始终可见，无草稿时禁用；队列行尾 ⚡ 立即发送 = 先取消当前回合，`forcedPayload` 在协议终态回调里优先启动该条，其余队列保留原顺序。队列消息与工具汇总 / 分项行不再挂 tooltip。
- 动效真源（2026-11-26）：扫光 = `FTextShimmer`（2× 文字宽软渐变，1.2 s，NO_CYCLE，无接缝）；呼吸 = `FPulse`（1.1 s ↔ 0.70）；分支按钮在标题栏用 StackPane 居中、无边框。
- 标题栏两枚胶囊同规格（2026-11-26）：项目 / 分支都锁 28 高，13px 主文字色，图标与箭头 16，内边距 0 8 0 6，间距 6，无边框、hover 才给 fill；「折叠全部」跟随树状态实时启停。
- **Agent 启动解析（2026-11-27）**：Windows 下命中 `.cmd` / `.bat` 批处理壳时**先拆壳**——npm 的 cmd shim 末尾一行调用真正的 exe，展开 `%~dp0` / `%dp0%` 校验存在后直接执行该 exe，**不再经过 cmd.exe**；拆不出 exe 才回退 `cmd.exe /d /c`。`settings.json` 顶层 `commandRunner`（本机解释器路径，空 = 平台默认）只在拆壳失败时生效：PowerShell → 同名 `.ps1` 壳 + `-NoProfile -File`；cmd 类 → `/d /c`；POSIX shell → 同名无扩展名 sh 壳；**批处理只有 cmd.exe 能解释**，没有对应壳就回退 cmd.exe。其它平台直接执行、不套 shell。
- **启动即空态 + 页签预加载（2026-11-27，两轮结论）**：启动**不自动创建会话页签**（空页签会常驻一个 Agent 子进程），中央区走 `No open tabs` 空态（`New session` 主行动）；任何真实会话页签（`+` / 空态 / 恢复）在构造期**预加载** `prepareAgent` 取模型 / 思考强度 / 模式，芯片一出现就完整。恢复历史会话在 `restore` 路径内懒启动且**不发 `Started`**（避免带空 sessionId 在快照先渲染完时清掉页签会话 id）。Agent 配置变更删除 / 禁用当前 Agent 时报 `clearAgentConfig()` 清空旧芯片，未在回合中时按新 Agent 重新预加载。
- 文件树默认折叠 + 按工作区记忆（2026-11-26）：状态存 `data/workspace.json`，工具栏只留「折叠全部」；分支切换按钮移到标题栏项目名之后（高 28）。
> 维护约定：本文件只保存稳定的跨会话事实与已拍板决策，就地更新并保持精简；逐日操作流水写入同目录的 `YYYY-MM-DD.md`。超过 30 天的流水按主题蒸馏进本文件后移入 `archive/`。
> 文档修订约定（用户 2026-11-08 指令）：`docs/DESIGN.md` 与 `docs/UI_DESIGN.md` **不设版本号、不写修订历史**，要改就直接改正文；文档本身的变更历史写 `DOC-REVISIONS.md`（迁出前的旧修订链也留在那里），当日实现流水仍写 `YYYY-MM-DD.md`。
> 2026-11-11 起 `CHANGELOG.md` 已删除（用户指令）：实现 / 验证流水与影响范围一律写 `.mem/YYYY-MM-DD.md`。
> 目录名说明：FableCode 使用仓库根 `.mem/`（用户 2026-10-25 指令）；兄弟项目 FableUI 用的是 `.memory/`，两者不通用。

> 2026-11 的逐日主题记录、历史快照与 Swing 期记录已移至
> [archive/MEMORY-2026-11.md](archive/MEMORY-2026-11.md)；本文件只留跨会话仍有效的结论。


## 项目定位

- **FableCode**：Windows 桌面「编程 Agent 工作台」。自身只做 GUI + ACP 客户端 + 权限审批 + 配置/日志/i18n/便携打包；**不自研 Agent Runtime**，模型调用、代码分析、工具执行全部交给本机 CLI 子进程（首期 OpenCode）。
- **权威设计文档**：`docs/DESIGN.md`（由原 `docs/fablecode开发文档.md` 拆分而来；动工前先读对应章节）。文档与代码冲突时以文档为准并同步修正，**不确定的改动先问用户**。
- **UI 权威顺序（2026-10-27 起）**：`docs/UI_DESIGN.md`（规则层，唯一 UI 规格）→ `design/ui-prototype.html`（基线层，实现视觉基线）→ 现有代码。冲突时先修文档、再改原型、最后改 Java；`DESIGN.md` 的 UI 章节只是服务契约与背景。偏差只能走 `UI_DESIGN.md` §16.4 登记（表在 `.mem/DOC-REVISIONS.md`），未登记即缺陷。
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
- **文件树周期刷新（2026-12-08）**：定时刷新回填已加载目录必须走 `FFileTree.setChildren(Map)`，多个目录合并成一次 `refresh()`；单目录入口也复用 `replaceChildren`，内容同名 / 同类型 / 同顺序时直接跳过，不能逐目录 `setChildren` 让 FX 线程重复扁平化可见行。后台扫描仍每 5 秒重扫已加载目录，只是内容未变时不再重建行。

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
- 本仓库已是 git 仓库：远端 `origin` = `https://gitee.com/qsyan/FableCode.git`（**私有**）；历史默认分支为 `master`（2026-11-13 核对时本地与远端都只有 `master`），**2026-12-24 当前工作分支为 `log`（HEAD `3b0fbb3`，与 `origin/log` 同步；`master` 停在 `cc20f14`，落后 13 个提交）**。`.idea/`、`target/` 不入库；`docs/`、`.mem/`、`.agents/` 入库。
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

## 日志子系统事实（M1-2，2026-10-26；2026-12-24 增补）

- 入口：`LogSystem.initialize(LogConfig)` 装配 JUL logger + 通道 Handler + `AsyncLogWriter`；退出调用 `LogSystem.shutdown()`（先等队列写空，`awaitIdle(1500ms)` 用于异常退出前）。
- 通道：`APP` / `ACP` / `AGENT_STDERR` / `PROCESS` / `GIT` / `ERROR`；WARN 及以上同时写 `error.log`。
- 文件：`app-YYYY-MM-DD.log`、`acp-YYYY-MM-DD.log`、`agent-stderr-YYYY-MM-DD.log`、`process-YYYY-MM-DD.log`、`git-YYYY-MM-DD.log`、`error.log`。
- 异步（2026-12-24 修订）：有界 `ArrayBlockingQueue`（默认 8192）+ 单 `fablecode-log-writer` 线程；低级别队列满时丢弃并计数；**WARN/ERROR 主队列满时投递独立紧急队列（容量 1024，线程 `fablecode-log-fallback`），不再阻塞调用线程**；紧急队列也满才由调用线程直写 `ERROR`，再失败写环形缓冲。`close()` 用 `closed` + `offerLock` 保证关闭窗口不丢已入队日志。抽屉状态后缀显示丢弃数与磁盘降级标记。
- 结构化上下文（2026-12-24）：`LogContext`（ThreadLocal 作用域，可嵌套 open/close，可更新字段）携带 `sessionId / agentId / requestId`；文本行尾追加 `[session=… agent=… request=…]`，JSONL 加同名字段。`AcpSessionService.Round` 自带递增 `requestId`（`r1`…）。
- 脱敏（2026-12-24 扩展）：键值（`api_key` / `apikey` / `token` / `secret` / `password` / `authorization` / `cookie` / `set-cookie` / `session_id` / `csrf`）、`Bearer` **与 `Basic`**、`sk-`/`ghp_`/`gho_`/`xoxb-` 前缀、独立 JWT（`eyJ…`）、PEM 私钥块（替换为 `****PRIVATE_KEY****`）、URL `scheme://user:password@host`（保留用户名）；作用于消息、异常堆栈、写文件与诊断导出两条路径。
- 轮转与清理：按日切分、单文件 8 MB、最多 5 个滚动文件、保留 7 天、目录总量 50 MB；stderr 单独 20 MB 上限。**运行期每 60 秒**在 writer 线程内调用 `LogStorageCleaner`，清理时传入各通道活动文件集合（`ChannelFileWriter.activeFile()`），不删正在写入的文件；先按保留期删过期，再超总量按最旧 mtime 删。`ChannelFileWriter` 写失败后按 1s → 30s 指数退避，退避到期下次写入自动尝试重新打开恢复（不写恢复标记）。
- 格式：默认单行文本；`logging.jsonLines=true` 输出 JSON Lines，序列化失败用内置单行 JSON 兜底（`log_error=serialization_failed`、`log_error_type`），不退回文本破坏 JSONL。
- 第三方日志：`ThirdPartyLogBridge` 启动时替换 JUL 根 `ConsoleHandler`，非 `fablecode.*` 记录映射为 `third_party_log` 转发到 `APP` 通道（保留异常栈）。
- 测试：`LogRedactorTest`、`LogSystemTest`、`ChannelFileWriterTest`、`LogFormatterTest`、`LogStorageCleanerTest`、`LogModelMapperTest`、`SettingsPagesTest`；ACP 实测会断言日志真实落盘到 `target/test-logs/acp-live/`。

## 文本编辑与文件树事实（2026-12-23–24）

- **文本文件编辑（2026-12-23）**：`CodeLinesView` 可编辑条件 = 非预览场景、非图片、非二进制、未截断；图片 / 二进制 / 截断与 diff 页签只读。编辑状态自持行数组 + 光标，每次修改压入快照（撤销栈上限 200），正文回到载入 / 保存基线时脏标记自动清除；点击放置光标（折行按视觉段）、Tab 插 2 空格、`Ctrl/Cmd+S` 走 `onSaveRequested`（不可编辑也消费按键但不写盘）。保存：`Workbench.saveFileTab` 后台调用 `WorkspaceService.saveTextFile(root, relativePath, content, encoding)`，按读取编码写回（UTF-8 BOM / UTF-16 LE / UTF-16 BE 保留 BOM，GBK 用 GB18030，其余 UTF-8），沿用原换行风格（CRLF/LF）与末尾换行。页签有未保存改动（标题追加 ` *`）时，磁盘扫描 / Git 刷新触发的重读一律跳过；保存失败保留脏状态不弹通知、关闭脏页签不弹确认（已知限制）。保存接口先用 `resolveRegularFile` 校验工作区内普通文件。
- **文件编辑器字体（2026-12-23）**：`AppSettings.EditorFont(family, size=12.5, lineHeight=1.55)` 独立于会话字体；`family` 空串继承会话等宽族；字号 8–24（0.5 步进）、行高 1.0–2.4（0.05 步进）。`EditorFontStyles.apply(scene, editor, sessionFonts)` 生成 `data/fonts/editor-font-*.css` 追加到 Scene 最后，选择器 `.fx-file-pane .fx-code-line-number / .fx-code-plain|comment|string|keyword|number`，保存后替换并 `applyCss + layout`；`CodeLinesView` 行高 / 字宽 / 行号列宽随字体度量重算。
- **输入框光标像素对齐（2026-12-23，FableUI）**：新增 `CaretPixelSnap`（按设备像素网格对齐、取整数物理像素宽），`FTextFieldSkin` / `FTextAreaSkin` / `FPasswordField` 接入，`base.css` 统一输入框内边距；修正量以基线计算，连续输入不累加漂移。`CodeLinesView` 光标采用同一策略。
- **文件树紧凑目录链（2026-12-24）**：顶层目录不参与合并；顶层以下连续单子目录链合并为一行（`/` 直接拼接），折叠时只占一行；`RowView.item` 是链尾真实目录、`chain` 记整条链，链中间目录在 `rowByItem` 中指向同一行，选中落在链中间自动上移到链尾；懒加载补出单子目录后若链首已展开则自动打开整条链；`allCollapsed()` 与差量刷新 `sameDisplayRow` 按整条链比对。
- **设置页（2026-12-23–24）**：`SettingsPane` 各分区页按需创建（首次打开只构造当前分区，回填值 / 回调暂存至创建时补齐，重复打开不换挂载节点）；`Appearance` 移除内嵌字体预览与页脚说明，仅保留 `Fonts` 与 `File editor` 两组 + 页脚动作行；About 的 `fx-settings-legal` 区块删除。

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
| 2026-12-07 | 会话消息列采用**窗口化**（视口 + 上下缓冲 + 实时尾部钉住），跨消息选区**降级为窗口内可选**；不再用按节点缓存或「只保留最近 N 条」替代 |
| 2026-12-08 | 流式 Markdown 采用**增量解析**：空行后切稳定前缀，只重解析未收口尾部；前缀不含可能被后文改写的表格 / 管道候选 |
| 2026-12-08 | 会话拖选采用**边缘自动滚动**：越界 48px 内 180→1200 px/s；拖选期间钉住视口连续块（上限 200），块内出现空洞 / 超限退回窗口内可选 |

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
- **行号列用固定宽度 + 右对齐 Text（2026-12-04）**：`CodeLinesView` / `DiffLinesView` 的行号列是「定宽 `StackPane` + 右对齐 `Text`」，列宽 = 位数 × 8px 上界 + 留白。别用两种做法：① 按「位数 × 7px」估算——12.5px 等宽字实际每字符约 7.1–7.5px，4 / 5 位就会顶破并触发 Label 省略号；② 把 Label 的 `minWidth` 锁 `USE_PREF_SIZE` 并补空格——Label 皮肤在布局阶段还没建好时 `prefWidth` 量出 0（列被压成 0），且文本排版会压缩成串空格（6 个只量出 3 个字符宽），空白列会塌陷。`LineNumberColumnTest` 断言同列等宽、不裁字、无省略。
- **Git diff 页签（2026-12-04）**：只读，展示**工作区（含已暂存）相对 HEAD** 的改动，判据是 git diff ... HEAD -- <path>（10s 超时、40 万字符截断、二进制只回标记）；仓库没有 HEAD 时降级为 --cached + 工作区两段。解析在 DiffText（纯函数，双行号），视图 DiffLinesView（虚拟化、增绿删红）+ DiffPane（空 / 二进制 / 截断 / 失败提示）；入口是 Git 面板双击与右键 Open diff，Open 仍开文件；未跟踪文件由 UI 合成「全部新增」；Git 刷新会重载已开的 diff 页签。不做 stage / unstage 与三态切换。
- **应用图标（2026-12-04，2026-12-05 换几何）**：品牌 SVG 源在 `design/brand/fablecode-f-block-squircle.svg`（squircle 版：`#6c5bff` 圆角方块 + 白色块状 F + 右下短横，3 条固定色 path）；运行时位图在 `app/src/main/resources/com/fablecode/ui/brand/`（16–256 七档 PNG + 同尺寸 ICO，由 `AppIcon.brandMark(size)` 矢量节点快照生成，不是位图放大）。窗口图标在 `FxApp` 于 `stage.show()` 前写入 `stage.getIcons()`；EXTENDED 标题栏没有系统图标位，`Workbench.titleBarContent()` 最左放 `AppIcon.brandMark(16)` 矢量标记（非位图，避免 125% 下发糊）；托盘由 `DesktopNotifier` 调 `AppIcon.trayImage()`；jpackage 由 `scripts/package-portable.ps1` 的 `--icon` 引用同一份 ICO。
- **历史恢复**：`session/load` 需 `agentCapabilities.loadSession` 且 `cwd` 与创建时一致；Agent 在响应前用 `session/update` 回放 `user_message_chunk` / `agent_message_chunk` / `tool_call(_update)`，响应后同一 `sessionId` 续聊。OpenCode 2.2 的 ACP id 来自 `session_v2`，旧 `session` 表 id 会 `session not found`。

- **doubao --acp 的模式声明（2026-12-08）**：`session/new` 同时返回 `modes`（default / auto / bypass_permissions / plan）与 `configOptions`（`_permissions` / `model` / `effort`，权限项无 `category`）。`AcpModeState.parse` 必须在 configOptions 找不到 mode 选项时回退 `modes.availableModes`（切换走 `session/set_mode`，doubao 返回 `{}` 表示成功），否则模式 / 权限列表为空；不要拿 `_permissions` 猜模式。
- **目录列举缓存（2026-12-08）**：`WorkspaceService.listDirectory` 按「绝对路径 + mtime」用 `DirectoryListingCache` 缓存名字列表，命中直接返回；mtime 在最近 2 秒内的目录不信任缓存（FAT / 网络盘 mtime 粒度可到 2 秒），切换项目根时 `trackRoot` 清空。只缓存列举结果，不缓存文件内容 / Git 状态；目录 mtime 不反映子文件内容变化，但列举只关心名字。

## 已知风险与坑

- **字节码/运行时必须同版本**：编译、jlink、jpackage 全用同一个 JDK 25，混用会 `UnsupportedClassVersionError`。
- **JDK 25 JNA 原生访问**：FableUI 经 JNA 加载系统库，启动参数必须带 `--enable-native-access=ALL-UNNAMED`（脚本、IDE VM options、jpackage `--java-options`），否则出现 restricted method 警告，未来 JDK 可能阻止。
- **子进程 stdout 只承载 ACP 协议**：任何日志/调试输出混进去都会破坏协议流；stderr 必须异步读，否则缓冲区写满导致子进程挂起。
- **子进程 stdin 也必须字节保真**（2026-12-10，HB-094）：ACP 报文经过任何 shell 都可能被重编码。npm 的 `.cmd` 壳有两种转发形态——行首 exe、`SET "_prog=…"` + `"%_prog%" "…run.cjs"`——都必须拆成可执行文件直接启动；否则用户配了 PowerShell runner 时会走 `pwsh -File *.ps1`，`$input |` 管道按系统 ANSI 代码页（简中 GBK）解码 stdin，非 ASCII 提示词被重编码后吃掉 JSON 收尾引号，对端回无 id 的 `-32700 Parse error`，表现为「第一轮正常、第二轮中文必挂」，而且客户端还会把它当无法识别的消息丢弃导致永久运行中。排查先看 `process_started` 的 `resolved=`。
- **`env` 不得存密钥**：GUI 要提示，日志只记键名不记值。
- **Windows 路径与空格**：进程启动参数按数组原样传递，禁止走 shell 二次解析。
- **`.properties` + `MessageFormat`**：单引号需双写（`It''s`），资源评审逐条检查；不得用 `Properties.load(InputStream)` 的 ISO-8859-1 老路径。
- **ACP 权限线程是单线程 executor**：`AcpPermissionHandler` 在权限线程阻塞等待用户决定。取消整轮 / 关闭服务时**必须**唤醒等待者（`AcpSessionService.cancelPendingPermissions`），否则线程永久卡住，下一次权限请求永远不执行；daemon 线程不阻止退出，问题很隐蔽（2026-11-10）。
- **JavaFX 内置 `:pressed` 会沿祖先自动传播**：主键按下时 `Node.preprocessMouseEvent` 从事件目标逐级向上对所有祖先 `setPressed(true)`，发生在派发之后且不检查 `consume()`；把 `:pressed` 当组件自定义按下态时，子按钮按下会连带点亮整个父容器（HB-086）。父容器要区分按下来源时用自定义伪类（如 `tab-pressed`）手工置位，别复用内置 `:pressed`；相关测试必须用 `primaryButtonDown=true` 的真实事件。
- **选区高亮带要同时定义高度与中心**：`FTextSelection` 统一取 `字体行高 + 2`，以 `rangeShape` 原始行盒中心为基准上下均分；不要再从行盒顶边单方向截平 / 内缩——行内代码撑高行盒后，顶边锚点会让文字在蓝底里偏下（HB-087）。Label 的 `LabeledText` 行盒已包含 Label 行距，保留完整行盒，不能按字体行高削短。几何测试必须加载生产 CSS，并从 `rangeShape` 路径元素自己算原始行盒；`Path` 默认描边会让 `getBoundsInLocal()` 大 1px。
- **会话列节点必须走 `ConversationView.Row` 模型**（2026-12-07）：`thread` 不再常驻全部历史，窗口外的行会被回收成占位块。任何新增的「直接 `thread.getChildren().add(...)`」或「按全局偏移定位节点」的代码都会在长会话里失效——流式消息、工具段、审批 / 提问这类需要原位更新的行必须登记 `always` 或按类型固定物化，否则窗口重建后指针会指向已移除的节点。跨消息选区随窗口重建清空（`FTextSelection` 锚点是全局文本偏移），这是已确认的折中，不要为了保选区把历史全量挂回场景。
- **皮肤比例修正与用户滚动按像素偏移区分**（2026-12-09，HB-092）：`ScrollPaneSkin` 在内容变高时按旧像素位置改写 `vvalue`（1 → 0.97），这个变化必须忽略；但只按「距内容变高 <200ms」判断会误吞同一窗口内的真实 `setVvalue`。判据是 `vvalue × (content − viewport)`：皮肤修正保持该偏移不变，用户滚动会明显偏离。用 `ConversationView.lastPixelOffsetPx`（布局结束 / `vvalue` 变化后记录）比较，容差 4px。测试里「直接 `setVvalue(0)`」与「内容从不溢出变溢出」的皮肤修正无法区分，夹具应先发一次滚轮事件走用户输入路径。
- **滚动帧耗时由场景图节点总数决定**（2026-12-05 起验证，2026-12-07 根治）：长会话卡顿的根因是历史全部常驻 + 滚动整窗变脏、Prism 关闭子树预裁剪；按节点缓存会打爆 512MB 纹理池。窗口化后 300 / 600 / 2000 / 5000 条均约 4.5ms。
- **无选区 `FTextSelection.refresh()` 不再扫描文本树**（2026-12-08）：流式每来一片都 `refresh()`，无选区时直接返回；新增文本节点必须自己设 `Cursor.TEXT`（`FMessageBody` 已覆盖段落 / 标题 / 列表 / 行内 Text，表格单元格在外层 `StackPane`），场景挂载 / 子节点变化仍会补收，按下 / 拖选时 `hit()` 按需收集。不要为了光标把全树 `collectRuns()` 塞回 `refresh()`。
- **拖选自动滚动要同时照顾窗口化**（2026-12-08）：`FTextSelection.autoScroll(ScrollPane)` 用 `AnimationTimer` 按越界距离滚 `vvalue`（180→1200 px/s，48px 内线性、单帧上限 50ms），每帧把终点跟到最近可见文字；指针回视口 / 松开 / 选区清除即停。窗口化下不能只靠「重建前 clear」——拖动期间 `ConversationView.pinSelectionRows` 把已物化行一起钉住并保持连续，`rebuildChildren` 只在真的回收已物化行时才清；anchor 必须存**文本节点 + 段内偏移**并每帧重算（上方补行会让全局偏移平移），只存数字偏移会漂到别的文字上。钉住上限 200 行 / 窗口跳变有空洞时退回窗口内可选，禁止为了选区把历史全量挂回场景。
- **流式 Markdown 只重解析未收口尾部**（2026-12-08）：`MarkdownStreamParser` 在空行之后切稳定前缀，前缀用 `streaming=false` 解析一次并缓存，只有尾部逐片重解析。切点必须不在围栏内、且最后一个非空行不含 `|`（否则后文可能把它重新识别成表格或被 `pendingTable` 吞掉）；空行**不清**列表缩进栈，所以切点要保存 / 恢复缩进栈。`MarkdownParser.parseLines(..., from, to, ..., initialIndents)` 的表 / 围栏扫描必须限制在区间内，`parse` 只是整篇调用它。实测 90 KB / 6401 行约 58×、226 KB / 16001 行约 62×（纯解析）。
- **JavaFX 27.0.1 的 DirectWrite 崩溃（2026-12-04）**：`javafx_font.dll` 的 `JFXTextRendererGetGlyphOffsets`（RVA 0x7518）对 DirectWrite 可能给出的 `glyphOffsets == NULL` 不判空，直接按 `glyphCount * 2` 逐个取偏移 → JVM 致命 `EXCEPTION_ACCESS_VIOLATION`（读地址 0），栈固定为 `LabeledSkinBase.computePrefHeight → PrismTextLayout → DWGlyphLayout.renderShape`。jfx21u/24u/25u/master 同函数一致，属上游长期缺陷，升级 JavaFX 无效；根治要打补丁自建 `javafx_font.dll`。应用侧只能减少控制字符进入排版：工具输出（尤其 PowerShell 的 SGR 颜色码）必须在 `ToolCallEntry.merge` 经 `AnsiText.strip` 清洗后再展示。
- **崩溃复现的真实条件（2026-12-14，纠正了一版错误说法）**：Windows 上 `PrismFontFactory.createFont` 恒传 `wantComp=true`，物理字体一律被 `PrismCompositeFontResource` 包一层，所以 `DWGlyphLayout.renderShape` 在 CJK / emoji / 控制符出现时反复进入——**进不进去不是差别**（曾误以为「CSS 字体族才复合、`setFont` 不复合」，错）。真正的条件是 DWrite 在 `IDWriteTextLayout::Draw` 里交回某个 run 时 `glyphCount > 0` 而 `glyphOffsets == NULL`。本机 110 个矩阵用例 + 2776 条真实会话字符串都不产生这种 run，所以仍需要那台机器抓文本。复现包在 `docs/javafx-repro/`（`Repro.java` 按 `FStatusRow.detail` 原样搭节点，渲染前落 `current-case.txt`）。
- **逻辑字体**（`Dialog` / `SansSerif`），不硬编码物理字体名；不为「恰好放下某段英文」写死像素宽度。
