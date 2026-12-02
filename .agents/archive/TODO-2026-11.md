# FableCode · 任务清单（TODO.md）

> 本文记「当前动作级待办」；阶段结论与交接细节以 `docs/HANDOFF.md` 为准（`docs/` 下没有独立的 ROADMAP 文件，历史上有过，已合并进本文）。  
> 完成任务后勾选，并同步 `docs/HANDOFF.md`、`.mem/` 当日记忆。
>
> **勾选规矩（2026-11-02 起强制）**：`[x]` 必须能指出**实现文件路径**。指不出来的一律写 `[ ]`。  
> 进度表骗人的代价比缺一条待办大得多：上一版把 11 个不存在的类勾成了完成，见下面的核对记录。
>
> **预览规矩（2026-11-02 起强制）**：Agent 预览 / 验收 UI **必须离屏渲染**——`-Dfablecode.shot=<png>`
> （可配 `-Dfablecode.preview=`、`-Dfablecode.shot.size=WxH`）走 `applyCss → layout → snapshot`，不显示窗口；
> 禁止抓屏（会被别的窗口遮挡、最小化返回 -32000、吸附改尺寸，曾经的「拍错窗口」就这么来的）。
> 需要看窗口层本身（系统按钮、EXTENDED 装饰）时才允许抓屏。

状态图例：`[ ]` 待办 · `[x]` 已完成 · `[~]` 进行中

## 2026-11-30 · 会话选区光标 + 拖选背景闪烁

- [x] 光标：`fableui/.../ui/components/FTextSelection.java` 的 `collect` / `collectFlow` / `labelRun` 给 `TextFlow`、`Text`、`Label`、`LabeledText` 统一设 `Cursor.TEXT`；`bindScene` / 无选区 `refresh()` 立即 `collectRuns()`。`app/.../ui/components/FMessageTable.java` 的 `Cell.box` 与 `FMessageBody.java` 的正文容器设 `Cursor.TEXT`；`TextFlow` / `Text` / `Label` / 表格 `Cell.box` / `FMessageBody` 打开 `pickOnBounds`。`fableui/.../ui/layout/FSplitter.java` 的 `finishDrag` 恢复场景光标原值（通常 `null`），不能恢复 `Cursor.DEFAULT` 压住节点光标。
- [x] 帧稳定：`FTextSelection.appendRange` 改为只写 `List<PathElement>`；`drawSelection` 用 `Map<Pane, List<PathElement>>` 拼整帧后逐宿主 `setAll`；记录 `drawnFrom / drawnTo` 复用同区间；`next` 与 `runs` 同时为空时保留上一帧；`collectRuns` 收集为空不再 `clear()`。
- [x] 测试：`app/.../FTextSelectionTest.java` 新增 `selectableTextUsesTextCursor` 与 `selectionFramesStayVisibleAcrossDragAndTransientRebuild`；全量 619 项通过；`FSplitterCursorTest` 2 项覆盖拖完分隔条后 `Scene.getCursor()==null` 与显式光标恢复。
- [ ] 真机验收：重启应用，在九列表格下方段落拖选确认光标为 `TEXT`、全程无闪 / 无漏画；真机 100 / 125 / 150% 缩放与浅色主题未覆盖。
- [ ] 提交：6 个文件（4 个源文件 + 2 个测试）仍为工作区修改，尚未提交 / 推送（HEAD `3f8bc7a`）。

## 2026-11-30 · 会话表格文字垂直居中 + 单字体 TextFlow 选区高亮

- [x] 设计先行：`docs/UI_DESIGN.md` §6.2 补「单元格外层 `StackPane` 承担 padding / 底色 / 边框、内层 `TextFlow` 只排版并由外层居中」与「所有选区共用一条顶边规则：顶边 = 行盒顶边 − 2px；单字体 TextFlow 与 Label 不截平」；`.mem/DOC-REVISIONS.md` 留档。
- [x] 表格容器：`app/.../ui/components/FMessageTable.java` 新增 `Cell`（`StackPane box` + `TextFlow flow`），`box` 承载样式 / padding / min-height 并 `setAlignment(CENTER)`，`flow.setMaxHeight(USE_PREF_SIZE)`；GridPane 改挂 `box`，表头 / 数据行 / 流式追加 / 删行 / 纯文本全部走 `Cell`。
- [x] 选区标准：`fableui/.../ui/components/FTextSelection.java` 收敛为与容器无关的唯一规则——顶边 = `rangeShape` 行盒顶边 − `BAND_TOP_INSET=2.0`，底边 = 行盒底边；不按 TextFlow / Label / 表格 / 代码块分别设 lift 常量。`collectFlow` 只用 `mixedCodeAndText(flow)` 判断是否需要截平；绘制顺序固定为 `clampBand` → `padBand`，先截平再统一上扩。`BAND_SLACK=2.5` 只用于判断混排行盒是否真被撑高，曲线 Path 原样保留。
- [x] 回归：`FMessageTableTest#shortCellStaysVerticallyCenteredInTallRow`（单行文字中心与 63px 单元格中心差 ≤1px）；`FTextSelectionTest#paragraphSelectionKeepsFullLineBox`、`#tableCellSelectionKeepsFullLineBox`（高亮不小于 `Text.rangeShape`，顶边高于文字 `2.0±0.6px`）、`#codeBlockSelectionLeavesTopGap`（顶边高于文字 `2.0±0.6px`）；`labelSelectionKeepsFullLabelLineBox` 与 `InlineCodeVerticalAlignTest` 继续通过；全量回归 618 项，0 失败 / 0 报错（5 项既有跳过）。
- [x] 离屏验收：`app/target/smoke/code-lift.png` / `table-lift.png` 目视代码首行与 `ChatPanel.java` 单元格的蓝底不再贴住文字上沿；实测代码与表格的蓝底顶边都高于文字排版顶边 2px。
- [ ] 真机走查：段落 / 标题 / 列表 / 表格 / 代码块 / 工具行与 detail / 审批 / 提问 / 系统提示 / 错误块 / 文件 chip 在 100 / 125 / 150% 缩放与浅色主题下的蓝底上下留白与垂直居中。
- [x] 追加（用户截图反馈）：代码正文 Label 蓝底顶边与文字顶边重合（gap=0）、表格仅 1px；最终收敛为与容器无关的统一顶边 2px，删除按容器的 3 / 2px 常量，并把“对称上下各 1px”从实现与文档中撤掉。
- [ ] 边界：表格单元格同时含正文 + 行内代码时仍按正文主字体截平（混排规则），需在真机确认这类单元格没有新的贴边观感。
## 2026-11-30 · Agent 活动分项 / detail 选中文字下沉

- [x] 定位：`FTextSelection.labelRun` 把每个 `Label` run 的 `bandHeight` 也设成 `Text("Xg")` 的字体单行高，`clampBand` 再从行盒左上角截平。13px 名称 Label 行盒 18px、单行高 16.5px，底部被削 1.5px；12px Consolas 的 detail 每行行盒 16px、单行高 12px，底部被削 4px，所以 detail 字脚直接贴住蓝底。
- [x] 修复：`fableui/.../ui/components/FTextSelection.java` 的 `labelRun` 传 `bandHeight=0`，Label 直接使用 `LabeledText.rangeShape` 的完整行盒；`clampBand` 只保留给 TextFlow 的混排行盒（行内代码撑高场景）。`Run.bandHeight` / `clampBand` 注释写明 0 的语义。
- [x] 回归：`app/.../ui/components/FTextSelectionTest.java` 新增 `labelSelectionKeepsFullLabelLineBox`，分别选中单行工具名与三行 detail，断言高亮高度不小于 `LabeledText` 行盒；`FTextSelectionTest` 12 项、`InlineCodeVerticalAlignTest` 通过。
- [ ] 真机走查：100 / 125 / 150% 缩放与浅色主题下，工具行名称 / detail 的蓝底上下留白；超长多行 detail 横向滚动时高亮是否仍跟随。
## 2026-11-30 · 消息正文支持 GFM 管道表格

- [x] 设计先行：`docs/UI_DESIGN.md` §6.2 补表格能力（对齐 / 转义 / ≤6 列铺满、>6 列内部横向滚动 / 表头底色 / 单元格进选区）；`design/ui-prototype.html` 与 `design-04-conversation.css` 加 `.md-table` 示例；`.mem/DOC-REVISIONS.md` 留档。
- [x] 解析：`app/.../ui/conversation/markdown/MarkdownBlock.java` 新增 `Table(header, rows, aligns)`；`MarkdownParser.java` 识别「表头行 + `---` 分隔行 + 数据行」，支持 `:---` / `:---:` / `---:`、`\|` 转义、行内代码里的 `|` 不分列，缺列补空 / 多列截断，无分隔行仍按段落。
- [x] 渲染：新增 `app/.../ui/components/FMessageTable.java`（`GridPane` + `TextFlow` 单元格），列宽按内容权重、首次布局后锁定。
- [x] 流式：`MarkdownRenderer.java` 尾块分支走 `FMessageBody.updateLastTable`；未成形的 `|` / `---` 不出块，表格只在收口或消息定稿时一次性挂出。
- [x] 选区：修复单元格首字符选不中——`TextFlow` 内 `Text` 的 `hitTest` 未扣内部 insets，命中前先减掉并夹到字符 0。
- [x] 回归：`MarkdownParserTest`（表格解析）、`FMessageTableTest`、`StreamingIncrementalRenderTest` 通过；离屏 `target/smoke/table-standard.png` 目视表头 / 对齐 / 行线。
- [ ] 真机走查：7 列以上横向滚动的实际观感、100 / 125 / 150% 缩放、浅色主题表头对比度。

## 2026-11-30 · Popover 宽度改为菜单行驱动 + 右键菜单去图标

- [x] 设计先行：`docs/UI_DESIGN.md` §4 补「自动宽度只量菜单行：图标 + 文案 + 快捷键 / 勾选，上限 360，标题单行省略，玻璃卡片不随每项取宽」；`.mem/DOC-REVISIONS.md` 留档。
- [x] 实现：`fableui/.../ui/components/FPopover.java` 自动宽度只量 `body`（`MAX_WIDTH = 360`，宽度按内容夹取），高度改 `body.prefHeight(width)`；去掉给每个条目按自身内容取宽的做法。
- [x] 菜单去图标：`app/.../ui/shell/SessionsPanelView.java` 与 `GitPanelView.java` 的右键菜单项传 `null` 图标，只留文案（`showAt` 路径同样适用）。
- [x] 回归：`FPopoverOverflowTest` / `PopoverItemDescriptionTest` / `PopoverItemActiveTest` 通过；`SessionContextMenuTest` 仍按「点击菜单项触发回调」验证。
- [ ] 真机走查：长文案菜单在窄窗口下的省略与截断、玻璃卡片底部不留裁切、`showAt` 贴边时的翻转。

## 2026-11-30 · 输入器键位重定：Ctrl+Enter 发送 / Enter 换行

- [x] 设计先行：`docs/UI_DESIGN.md` §6.3 / §11.3 改默认绑定（`chat.send` = Ctrl+Enter、`chat.newline` = Enter），`.mem/DOC-REVISIONS.md` 留档。
- [x] 键位源：`app/src/main/resources/key_set.json` 内置默认改 `chat.send` = `ENTER` + `CTRL`、`chat.newline` = `ENTER`；用户 `data/key_set.json` 覆盖逻辑不变（`app/.../settings/KeyBindings.java`）。
- [x] 换行修复：`app/.../ui/shell/SessionPane.java` 的 `onComposerEnterKey` 改用 `input.replaceSelection("\n")`（原来 insertText 会把光标弹到行首），并改为 `addEventFilter(KeyEvent.KEY_PRESSED, …)`，避免一次按键换两行；`onComposerPasteKey` 同样走 filter。
- [x] 回归：`KeyBindingsTest` / `SessionPaneKeyBindingsTest` / `FTextSelectionTest` 通过；连带把 5 个仍按旧键位断言的测试类改成 Ctrl+Enter + `fireEvent`（见下一节）。
- [ ] 真机走查：中文输入法组字中按 Enter 是否误换行、粘贴多行文本后的光标位置、macOS 上 Ctrl→Cmd 的表现。

## 2026-11-30 · 行内代码与正文的垂直居中

- [x] 定位：行内代码 12.5px 等宽 / 正文 14px 共用基线，墨迹高度差 3px 以上，共用基线必然「底部齐、中心不齐」。度量盒算出中线差 2.3px。
- [x] 修复：`app/.../ui/components/FMessageBody.java` 的 `appendInline` 对行内代码 `Text` 设 `translateY = -INLINE_CODE_LIFT(1.2)`；取 1.2 而非 2.3（离屏 A/B：0.8 偏低 / 1.6 偏高 / 1.2 居中），因为等宽字体可见墨迹比度量盒小。
- [x] 设计先行：`docs/UI_DESIGN.md` §6.2 新增「行内代码的垂直对齐」条，写清上抬量来源、为什么用 translateY（`baselineOffset` 只读；选区经 `localToScene` 映射会跟随）、换字体时要重测；`.mem/DOC-REVISIONS.md` 留档。
- [x] 回归：新增 `InlineCodeVerticalAlignTest`（颜色分离像素统计：代码墨迹不越出正文上下沿 + 重心差 ≤1.5px + 节点确实带抬升）；全量 FableUI 81 + app 529，0 失败。
- [x] 出图：`outputs/inline-code-centered.png`（3 倍放大）目视三行代码与中文中心重合。
- [ ] 真机走查：100 / 125 / 150% 缩放、浅色主题、长命令行（含 `/` `_` 下伸字符）的观感。
- [ ] 待确认：字号 / 字体栈若调整，1.2px 需重新 A/B（测试只守底线，不选最优）。

## 2026-11-30 · 列表序号折行 / 缩进不一致 + 输入器键位测试失配

- [x] 设计先行：`docs/UI_DESIGN.md` §6.2 补「列表排版」条——标记列 20px 右对齐 + 2px 间距（正文左缘 22）、`shrink=0`、嵌套按相对缩进每层 +20、4 层上限、列表正文 6px 下留白、流式尾部就地更新但标记 / 层级变化必须重建；`.mem/DOC-REVISIONS.md` 留档。
- [x] 标记列：`app/.../ui/components/FMessageBody.java` 的 `listItem(mark, depth, inlines)` 给标记 TextFlow 设 `minWidth=MARKER_COLUMN_WIDTH(20)` + `shrink=0` + 右对齐，圆点与 1–2 位序号的正文左缘统一在 22。
- [x] 嵌套层级：`MarkdownBlock.ListItem` 加 `depth`；`MarkdownParser.listDepth` 用缩进栈按相对缩进判定（2 / 4 空格都算一层，上限 4），段落 / 标题 / 表格 / 围栏重置栈。
- [x] 流式：`MarkdownRenderer.renderIncremental` 只比较「除尾块以外」的前缀（原来尾块也参与比较，每个分片都整表重建）；新增 `FMessageBody.updateLastListItem(mark, depth, inlines)`，标记或层级不符时返回 false 交回重建。
- [x] 样式：`components.css` 的 `.f-message-list-text` 改 6px 下留白；`f-message-bullet` 不再声明 `-fx-padding`（CSS 会压过 Java setter，嵌套缩进会失效）。
- [x] 回归：`MarkdownParserTest` 25 项、`FMessageBodyListTest` 3 项、`StreamingIncrementalRenderTest` 6 项；离屏 `outputs/list-layout-probe.png` 实测 16 行 contentX 全为 22/42/62，序号无折行。
- [x] 既有红灯：上一提交把键位改成 `addEventFilter`（默认 Ctrl+Enter 发送 / Enter 换行）后，`ConversationActivityTest` / `SessionControllerComposerQueueTest` / `SessionPaneComposerQueueTest` / `SessionPaneAgentUnavailableTest` / `SessionPaneFileAttachmentTest` / `SessionPaneImagePasteTest` 仍按旧键位断言或调 `getOnKeyPressed()`；按新默认键位 + `fireEvent` 修正，全量 15 项恢复。
- [ ] 真机走查：100 / 125 / 150% 缩放下列表标记列与嵌套阶梯；浅色主题下 `.f-message-bullet-mark` 对比度；≥10 项长列表滚动时的基线观感。
- [ ] 已知边界：三位数序号（≥100 项）仍会把 20px 标记列撑宽、正文随之右移；如需支持，按列表组内最宽标记动态定列宽。

## 2026-11-30 · 托盘通知回窗 + 状态栏后台任务提示

- [x] 设计先行：`docs/UI_DESIGN.md` §3 状态栏职责改为「系统后台任务提示」，§10.3 新增后台任务提示段（优先级 / 计数 / 空闲回退），§6 活动行与 §3 状态栏信息行同步去掉分支名；`.mem/DOC-REVISIONS.md` 留档。
- [x] 托盘：`DesktopNotifier` 常驻托盘 + `TrayIcon` ActionListener / 左键 MouseAdapter / 右键 Show·Exit；`FxApp.restoreWindow()` 回窗、`exitApp()` 退出；`Workbench.setWindowActions` 接线。
- [x] 状态栏：新增 `BackgroundTasks`（优先级 / 去重 / 计数 / 变化回调）；`Workbench.updateStatus` 任务优先、空闲回退上下文，删除分支文案；会话恢复 / Agent 启动由页签状态推导。
- [x] 接入：工作区扫描（仅 manual）、Git 同步 / 回滚删除、分支切换 begin/end；`SessionPane.setComposerLoading` 触发状态栏刷新。
- [x] i18n：`ui.status.task.*` + `ui.tray.show` / `ui.tray.exit`，两份 bundle 同步；`scripts/check-i18n.ps1` 通过。
- [x] 回归：新增 `BackgroundTasksTest` 6 项、`WorkbenchStatusTaskTest` 2 项；`WorkbenchGitChromeTest` 17 项通过。
- [ ] 真机走查：托盘气泡 / 图标单击回窗、右键 Show / Exit、最小化恢复；扫描 / Git / 分支切换 / 会话恢复的任务文案与计数；100 / 125 / 150% 缩放与浅色主题。

## 2026-11-29 · Jump to latest 命中区过大（吃掉右侧分隔条）

- [x] 定位：投影写在本节点 CSS 上，`dropshadow(18, offset 6)` 把 `boundsInLocal` 从 28×28 撑到 64×64；Region 命中判定走 bounds，所以图标四周多出一大圈可点区域，并盖住分隔条拖拽带。探针实测 `layoutBounds=28×28` / `boundsInLocal=64×64` / `contains(38,14)=true`。
- [x] 修复：`app/.../ui/conversation/ConversationView.java` 新增装饰层 `jumpShadow`（`mouseTransparent`、同位置同尺寸、pin 28×28），投影移到它身上；可见性统一走 `setJumpVisible(boolean)`；`app/src/main/resources/com/fablecode/ui/pages/conversation.css` 拆出 `.fx-jump-latest-shadow`。
- [x] 回归：新增 `JumpLatestHitAreaTest` 2 项（bounds 不得被投影撑大、圆外四向不命中、投影层鼠标穿透且同尺寸）；app 全量 499 项 0 失败。
- [ ] 真机走查：按钮在 100/125/150% 缩放下与滚动条不重叠、拖拽分隔条不再被吞事件、浅色主题下投影观感。
- [ ] 后续检查：其它挂在可交互节点上的 `-fx-effect`（页签、浮层、卡片）是否也存在同样的命中区放大问题。

## 2026-11-29 · Git 面板文件行右键：多选 + Rollback / Delete file

- [x] 语义确认（用户拍板）：已暂存 Rollback = 彻底丢弃；未跟踪只给 Delete file；两个动作都要确认并列文件名；Ctrl 加减 + Shift 范围多选。
- [x] 设计先行：`docs/UI_DESIGN.md` §8.1 从「只读 Git 面板」改为「Git 面板」，写清多选交互、右键按能力给项、Rollback 的两步顺序与已暂存新增文件的删除规则、阻断式确认；`docs/DESIGN.md` §3 第 8a 条补逐文件写操作边界（路径硬校验、不提供 stash / 逐文件 stage / 命令透传）；`.mem/DOC-REVISIONS.md` 留档。
- [x] 命令层：`app/.../git/GitService.java` 新增 `rollback(Path, List, List)` / `deleteUntracked`，`restore --staged` → `restore --worktree` → 删除已暂存新增文件；`existingRepoPaths` 硬校验仓库内路径。`WorkspaceService` 委托。
- [x] 面板：`GitPanelView` 多选（`LinkedHashSet` + 锚点 + primary）、右键 `FPopover` 菜单（`Open` / `Copy path` / `Rollback…` / `Delete file…`）、`selection()` / `selectAll()`、`setOnRollback` / `setOnDeleteUntracked`；`LucideIcon` 新增 `UNDO`。
- [x] 执行：`Workbench.requestRollback` / `requestDeleteUntracked` 分类 + `FxDialog` danger 确认 + `runDiscard` 后台执行，复用「Git 工具禁用」并发约束。
- [x] 回归：新增 `GitServiceRollbackTest` 6 项、`GitPanelSelectionTest` 5 项；全量 510 项 0 失败。
- [ ] 真机走查：菜单观感、确认弹窗长文件名折行、多选 + Shift 范围 + Ctrl+A 手感、回滚后文件页签内容是否同步刷新。
- [ ] 待确认：Git < 2.23 没有 `git restore`，当前只就地报错；是否需要回退到 `git checkout --`。
- [ ] 待确认：回滚后已打开的只读文件页签仍显示旧内容（未监听工作区变化重载），是否需要自动刷新。

## 2026-11-29 · 恢复后 Effort / 权限模式仍回旧值（HB-081）

- [x] 定位：`config_option_update` 通知先于 RPC 响应时，`selectMode` 的 `modeState != before` 让 `remember` 保持 false；`selectModel` 直接 return，二者都跳过 `rememberSelection`。
- [x] 修复：`selectMode` 用「最终当前值 == 请求值」判定成功并记录；`selectModel` 去掉引用相等的整段 return，只在状态未变时应用，但始终记录当前状态；`rememberSelection` 加 `session_selection_saved` 日志。
- [x] 回归：新增 `AcpSessionServiceTest#notificationFirstStillPersistsSessionSelection`；服务 + 选择/正文/设置/工具状态共 75 项通过。
- [x] 存储合并（用户确认）：删除 `selection.json` / `SessionSelectionStore`，选择并入 `data/sessions.json` 的 `SessionRecord.selection`；服务层改 `SessionSelectionMemory`，`Workbench` 用内存缓存 + 串行持久化线程写索引。
- [x] 索引回归：`SessionIndexTest#selectionRoundTripsWithoutTouchingMetadata`（选择往返、更新不动标题/时间）；服务/索引/正文/设置/工具/排序共 101 项通过。
- [ ] 真机验证：在新构建里重新切换一次 CodeBuddy 的模型 / 档位 / 权限模式，确认 `sessions.json` 的 `selection` 跟着变、关闭再恢复能回到该值。
- [ ] 后续：`sessions.json` 每条记录带选择列表，文件会从 ~20KB 涨到几百 KB；如需压缩，改成只存选中值、列表按需重新取。

## 2026-11-28 · 会话级选择记录（HB-080：恢复时模型 / Effort / 权限列表丢失）

- [x] 诊断先行：`AcpSessionService.logConfigOptionsShape` 在 `session/load` 前后各打一条 `config_options_shape`（每个配置项的 id / category / type / 选项数 / currentValue）。
- [x] 设计先行：`docs/DESIGN.md` §6.4 / §6.5 改为「选中值与列表按会话 id 记录，恢复以会话记录为准、Agent 声明为校验，settings 记忆降级为新建默认值与老数据兜底」；`.mem/DOC-REVISIONS.md` 留档；`docs/HARD-BUGS.md` HB-080。
- [x] 存储：新增 `app/.../session/SessionSelection.java` 与 `SessionSelectionStore.java`，落 `data/sessions/<sha256>.selection.json`；空记录不落盘，缺失 / 损坏 / 版本不符回退空记录。
- [x] 恢复：`applySessionSelection`（模型 → 档位 → 模式，逐个校验 Agent 仍声明）、`applySelectionFallback`（Agent 零声明时用会话列表兜底）、`applyRestoredSelection`（会话记录优先，缺失才用 settings 记忆）；`runRestore` 与 `ensureStarted` 恢复分支共用。
- [x] 回写：`rememberSelection` 在新建会话、`selectModel`、`selectThoughtLevel`、`selectMode` 成功后各调一次。
- [x] 回归：`AcpSessionServiceTest` 29 项（新增 2 条）、`SessionSelectionStoreTest` 4 项；全量 496 项 0 失败。
- [ ] 真机验证：CodeBuddy 改模型 / 改档位 / 改模式后关闭再恢复，三枚芯片是否回到该会话的值；对照日志 `config_options_shape` 确认 `items=0` 场景被兜底命中。
- [ ] 待确认：列表兜底会展示上次见到的选项，Agent 已下线的模型仍可能显示（选中失败就地报错）；是否需要给兜底列表打「可能过期」标记或定期清理。
- [ ] 后续：`selection.json` 不随会话删除清理，会话量大时需要与正文快照一起做回收。

## 2026-11-28 · Git 面板头部显示分支与同步计数

- [x] 设计先行：`docs/UI_DESIGN.md` §8.1 改为「头部左侧分支名 + 同步计数，右侧工具组」，同步按方向着色、数字大一档、工具缩到 24px；原型 HTML/CSS 同步；`.mem/DOC-REVISIONS.md` 留档。
- [x] 实现：`FSidePanel.leading()` 头部左侧槽；`GitPanelView.branchSummary()`、拆分的同步计数与配色；`Workbench` 提升到头部；`panels.css` / `typography.css` 同步。
- [x] 验证：新增 `WorkbenchGitChromeTest#branchSummarySitsInPanelHead`；Git / CSS / i18n 定向 22 项通过；离屏 100/125/150 出图确认无重叠。
- [ ] 真机走查：非零 ahead / behind 的橙/绿配色、窄面板分支省略与 tooltip、24px 工具的点击手感。

## 2026-11-28 · 恢复会话补回 effort / 权限模式；取消与恢复后工具扫光收口

- [x] 设计先行：`docs/DESIGN.md` §6.4 / §6.5 改为「恢复时按记忆补写权限模式与思考强度」；`docs/UI_DESIGN.md` §7.3.1 同步、§6.2 补「取消 / 快照恢复时活跃工具收敛为取消」；`.mem/DOC-REVISIONS.md` 两条留档。
- [x] 恢复 effort：`AcpSessionService.runRestore` 在 `session/load` 后调用 `applyRememberedEffort`；取消「仅 session/new」限制，值相同不发 RPC。`EffortMemory` javadoc 同步。
- [x] 恢复权限模式：新增 `ModeMemory` / `SettingsModeMemory`；`AppSettings` 增加 `modes`（上限 32）与 `withMode` / `modeFor`；`selectMode` 成功记录；`runRestore` 调 `applyRememberedMode`。
- [x] 扫光收口：`ToolCallEntry.cancelIfActive`；`SessionController.cancelActiveTools` 在 `finish()` 取消分支与 `stop()` 的 `pendingTerminal` 分支调用；`SessionTranscriptStore` 读取时把活跃工具收敛为 `CANCELLED`。
- [x] 验证：新增 `AcpSessionServiceTest#restoresRememberedModeAndThoughtLevelOnLoad`、`SettingsStoreTest#modeMemoryRoundTripsAndReplacesSameAgent`、`ToolCallEntryTest#cancelIfActiveStopsRunningTool`、`SessionTranscriptStoreTest#convertsActiveToolToCancelledOnLoad`；定向 70 项 + 回归 51 项通过。
- [ ] 真机走查：CodeBuddy 改 effort / 权限模式后关闭再恢复；Stop 运行中会话后工具行停扫；恢复含 RUNNING 工具的旧快照；浅色主题与三档缩放。
- [ ] 待确认：OpenCode 恢复时若记忆值与该 session 的档位不同，会补写记忆值——是否需要「会话内值优先、只在 Agent 返回默认值时补写」的更细判据。

## 2026-11-27 · 提问块去噪 / 等待文案省略号 / Git 完整路径 / 结果行居中

- [x] 设计先行：`docs/UI_DESIGN.md` §7.1 / §7.4 改为「提问正文只逐字段渲染、结果行垂直居中且空副标题不占行」；§8.1 改为「文件名 + 完整目录路径」；`design/ui-prototype.html` 的 `.git-file .dir` 同步完整路径；`.mem/DOC-REVISIONS.md` 两条留档。
- [x] 提问块：`QuestionView.body()` 删除整体 `request.question()` 文案，只渲染字段（Agent 的 elicitation message 常为 `Questions` 之类冗余标签）。
- [x] 结果行居中：`QuestionView.result()` / `ApprovalView.result()` 副标题为空时不创建 Label（空 Label 仍有行高）；结果行 `FFlex` 加 `fillCrossAxis(false)`，让标题按自身高度垂直居中（默认交叉轴拉伸会填满子节点、抵消 `align(CENTER)`）。
- [x] 等待文案：`ui.agent.status.waiting_question` / `ui.session.waiting_question` / `ui.chat.composer_question` 两份 bundle 统一改为 `Waiting for your answer…`。
- [x] Git 路径：`WorkbenchModel.GitChange.directory()` 返回相对仓库根的完整父目录（原为最后一级目录）；`GitPanelView` 行挂完整路径 tooltip。
- [x] 回归：`QuestionViewTest` 新增 2 项（提问文案不渲染、空副标题时标题垂直居中）；新增 `GitChangeTest`（完整路径、根目录文件空串）；`ConversationActivityTest` / `WorkspaceModelMapperTest` / `WorkbenchGitChromeTest` / `I18nTest` / `SessionChromeStatusTest` / `SessionActivityPhaseTest` 通过。
- [ ] 真机走查：真实 question 工具（elicitation / CodeBuddy）看提问块与结果行；审批结果行单行 / 双行两种；Git 面板长路径横向滚动与 tooltip；100 / 125 / 150% 缩放与浅色主题。

## 2026-11-27 · 历史会话 Agent 不可用 + Shell runner 纳入 Save

- [x] 设计先行：`docs/UI_DESIGN.md` §6.3 新增「历史会话的 Agent 已被删除 / 禁用」、§9.2 改 Command runner 为草稿语义；`docs/DESIGN.md` §6.3 / §9.2 同步；`.mem/DOC-REVISIONS.md` 两份文档各留一条（理由 / 权衡 / 日期）。
- [x] 恢复：`Workbench.agentIdOf()` 只认仍启用的 Agent；历史打开时记录名非空但解析不到 id → `SessionController.restoreUnavailable()`（不建 `session/load`，只展示本地快照，无快照直接落 IDLE；`agentSelectionRequired` 丢弃构造期预加载事件并拦住 `send` / `enqueue`）。
- [x] 展示与解除：`SessionPane.markAgentUnavailable()` / `clearAgentUnavailable()`——芯片 / Details 显示 `Agent unavailable`，占位 `Select an agent to continue…`，Send / Queue 禁用；`setAgents` 不再自动填第一个 Agent，用户手选后解除。左栏列表由 `Workbench.sessionAgentLabel()` 同样映射，不改索引原值。
- [x] runner：`SettingsPane.stageCommandRunner()`（Browse / Clear）只改草稿；`Save changes` 在 Agent 保存成功后 `persistCommandRunner()` 落盘，失败分区报错并保留未保存；`Cancel` 回滚到 `savedCommandRunner`；未保存状态按 Agent 草稿 + runner 值重算。
- [x] i18n：新增 `ui.session.agent_unavailable`、`ui.chat.placeholder_agent_unavailable`（`I18nKeys` + 两份 `messages*.properties`）。
- [x] 测试：新增 `SessionPaneAgentUnavailableTest`（2 项）、`SettingsPaneCommandRunnerTest`（2 项）；连同键位 13 项、会话 / 工作台 / i18n 回归 51 项全部通过。
- [ ] 真机走查：删除 / 禁用 Agent 后打开该历史会话（有快照 / 无快照两种）→ 芯片与列表显示 `Agent unavailable`、Send 禁用；手选新 Agent 后恢复正常发送；设置页 Browse / Clear → Save / Cancel 与落盘失败提示；100 / 125 / 150% 缩放与浅色主题。

## 2026-11-27 · 启动即空态 + 预加载恢复 + 删除 Agent 清芯片

- [x] 设计先行：`docs/DESIGN.md` §6.3「会话连接与预加载」、`docs/UI_DESIGN.md` §3.4 空态行 / §6.3 加载态触发；`.mem/DOC-REVISIONS.md` 两份文档各留一条（并标注被取代的上一版条目）。
- [x] 启动：`Workbench` 启动分支删除自动 `openSessionTab(...)`，改 `activateTab(null)` → `emptyPane()`（`No open tabs` + `New session` / `Open <file>`）；页签栏空态隐藏。
- [x] 预加载恢复：`SessionController` 构造器恢复 `prepareAgent("")`（有工作区 + Agent 名非空才触发）；恢复历史会话仍 `ensureClient(false)`、不发 Started。
- [x] 删除 Agent 清芯片：`Workbench.applyAgentConfig` 按页签核对当前 Agent（新增 `SessionController.agentId()` + `AcpSessionService.currentAgentId()`）；Agent 已删除 / 禁用 → `pane.setAgentName(新默认)`，未在回合中则 `controller.selectAgent(新默认 id)` 重新预加载，回合中只 `pane.clearAgentConfig()`（新增）。
- [x] 测试：新增 `WorkbenchStartupEmptyTest`、`SessionPaneAgentConfigTest`；`WorkbenchWorkspaceSwitchTest` 两处改为显式 `newSession()`；定向 225 项全部通过。
- [ ] 真机走查：启动空态观感（图标 / 文案 / New session 入口）；点 New session 后 Loading 流光 → 芯片回填；真实删除当前 Agent 后输入器芯片是否立刻清空、之后再发送是否用新 Agent 建会话；100 / 125 / 150% 缩放与浅色主题。

## 2026-11-27 · 空会话页懒连接 + i18n 历史遗留清理

- [x] i18n：`Workbench.java` 的 `composer-queue` 预览夹具硬编码文案改走新键 `ui.preview.composer_queue_text`（`I18nKeys` + 两份 `messages*.properties`，`# ---- Preview scenes ----` 分组）；`check-i18n.ps1` 恢复通过。
- [x] 懒连接：`SessionController` 构造器删除 `prepareAgent("")` 预加载块——空会话页（启动自动开 / 手动新建）不再构造期握手拉起 Agent 子进程；连接按需建立（首次发送 / 切换 Agent / 恢复历史会话）。
- [x] 连带修复：`AcpSessionService.runRestore` 改 `ensureClient(false)`——恢复路径内懒启动客户端不发 `Started`（避免带空 sessionId 在快照先渲染完时清掉页签会话 id，HB-067 变体）；连接身份由 `HistoryLoaded` 承担。
- [x] 测试更新：`AcpSessionServiceTest` 三处断言按新契约更新（`restoreReplaysHistory` / `restoreWithoutCapabilityFails` / `sendDuringRestoreQueuesUntilHistoryLoaded`：恢复不再发 Started）；定向 105 项全部通过；`check-i18n.ps1` 通过。
- [ ] 真机走查：启动后进程树里只有打开的会话才有 opencode.exe；空页签发首条消息后模型 / 思考强度 / 模式芯片回填；双击历史会话恢复正常且列表行状态不回退；100 / 125 / 150% 缩放与浅色主题。

## 2026-11-27 · Agent 启动拆壳 + 命令行解释器设置

- [x] 设计先行：`docs/DESIGN.md` §6.3 增加「Agent 子进程启动解析」条目、§9.2 增加 `settings.json.commandRunner`；`docs/UI_DESIGN.md` §9.2 增加设置页「Command runner」分区规格；`.mem/DOC-REVISIONS.md` 两份文档各留一条（理由 / 权衡 / 日期）。
- [x] 拆壳：`app/.../runtime/PlatformCommandResolver.java` 命中 Windows `.cmd` / `.bat` 时解析 npm shim 的 exe 目标（展开 `%~dp0` / `%dp0%`、校验存在），直接执行 exe；拆不出回退 `cmd.exe /d /c`。
- [x] runner：`AppSettings` 增顶层 `commandRunner`（`withCommandRunner` + 各 `withX` 透传）；`AcpLaunchSpec` 增 `commandRunner`；`AcpProcessManager.start` 传给解析器；`AcpClient.launch` 增带 runner 重载；`AcpSessionService` 增带 `Supplier<String>` 生产构造；`SessionController` 注入 `SettingsRuntime.current().commandRunner()`。
- [x] 解释器分派：按文件名推断类型（pwsh / powershell → `-NoProfile -File` + 同名 `.ps1` 壳；cmd 类 → `/d /c`；POSIX shell → 同名无扩展名 sh 壳）；批处理只有 `cmd.exe` 能解释，无对应壳时回退 `cmd.exe`。
- [x] 设置页：`SettingsPane` Agents 页新增「Command runner」分区（只读路径框 + `Browse...` 文件选择框 + `Clear`），~~选中即落盘、失败就地报错~~（已由同日「历史会话 Agent 不可用 + Shell runner 纳入 Save」改为草稿 + Save changes 语义）；`Workbench.saveCommandRunner` 走 `SettingsRuntime.remember`。
- [x] i18n：`I18nKeys` 新增 9 个 `ui.settings.agents.runner*` 键，两份 `messages*.properties` 同步。
- [x] 回归：`PlatformCommandResolverTest` 由 1 项增至 8 项；`SettingsStoreTest` 增 1 项往返断言；定向 37 项（resolver / settings / i18n / css）通过。
- [x] 真机探针：本机 npm 版 opencode 的解析结果由 `cmd.exe /d /c opencode.cmd acp` 变为 `opencode.exe acp`，cmd.exe 中间进程消失。
- [ ] 真机走查：设置页选 `pwsh.exe` → 保存 → 重启后新建会话，确认进程树里没有 cmd.exe；`Clear` 后回退平台默认；落盘失败提示。
- [x] 后续：`check-i18n.ps1` 报的历史遗留硬编码（`Workbench.java` 的 `composer-queue` 预览夹具文案，由 `7f3b24f` 引入）已修——改走 `ui.preview.composer_queue_text`，见「空会话页懒连接 + i18n 历史遗留清理」一节。
- [ ] 后续：runner 目前只作用于 Agent 子进程启动；若要覆盖其它 shell 场景（如 Git 自定义命令）需另开条目。

## 2026-11-27 · Git 面板去掉标题 + 操作期间禁用工具

- [x] 设计先行：`docs/UI_DESIGN.md` §8.1 明确「右栏不设标题行，头部只留工具按钮组」与「任一 Git 操作执行期间全部工具按钮禁用」；§16.3 走查表同步；`.mem/DOC-REVISIONS.md` 留档。
- [x] 实现：`app/.../ui/shell/Workbench.java` 删除 `rightPanel.setTitle(...)`，六个 Git 工具按钮提为字段（`gitFetchTool` / `gitPullTool` / `gitMergeTool` / `gitCommitTool` / `gitPushTool` / `gitRefreshTool`），新增 `setGitToolsDisabled(boolean)`，`performGitOperation` 在提交后台任务前禁用、完成回调里恢复；`I18nKeys.GIT_TITLE` 与两份 `messages*.properties` 的 `git.title` 一并删除。
- [x] 回归：`WorkbenchGitChromeTest` 16 项通过（新增「右栏无标题但工具组仍在」「Git 操作进行中全部工具禁用、结束后恢复」）；`mvn -o -pl app -am test` 全量 0 失败 / 0 错误。
- [ ] 真机走查：真实仓库点 Fetch / Pull / Merge / Commit / Push，禁用态与恢复态的视觉、右栏头部是否只剩按钮组、面板在 240px 窄宽度下的工具按钮排布。
- [ ] 后续：面板内的 Commit 按钮由 `GitPanelView.setBusy` 单独管，与头部工具按钮的禁用态是两套；若要统一成一套，需把 `setBusy` 收敛到工具组禁用逻辑里。

## 2026-11-27 · 会话列表状态实时推导（HB-077）

- [x] 设计先行：`docs/UI_DESIGN.md` §6.4 增加「列表行状态由当前会话页实时推导，双击不得沿用行缓存，关页签立即 Ready」；`.mem/DOC-REVISIONS.md` 留档。
- [x] 实现：`SessionsPanelView.SessionRow` 保存最新快照并同步 `updateState`；`Workbench` 入队即按 `stateOf` 落状态、flush 不再依赖记录 / 映射；`SessionPane.setRestoring` 触发 meta；双击前校正行、新页签用 `stateOf` 初始化；关页签立即回落。
- [x] 回归：`WorkbenchSessionSyncTest` 7 项（新增双击使用最新状态、只改状态、restoring 触发 meta）、`SessionRestoreStateTest` 3、`ConversationActivityTest` 21、`SessionActivityPhaseTest` 3，共 34 项通过。
- [ ] 真机压测：连续「列表双击打开 → 完成 → 关闭 → 再双击」、恢复中途关闭页签、已离开会话面板再回来；偶发问题需多轮观察。
- [ ] 若仍复现：在 `session_list_refreshed` 旁补一条行状态打点（id / pane state / restoring / row state），确认是同步未达还是页签 state 本身未归位。

## 2026-11-27 · 会话结束活动行保留固定槽位（方案 A）

- [x] 设计先行：`docs/DESIGN.md` §8.3 增加「底部活动行固定占 20px 行高，READY / FAILED 只隐藏文本、停止扫光，不摘节点」；`docs/UI_DESIGN.md` §6.1 把「完成、取消确认、失败后移除」改为「隐藏但保留槽位」；`.mem/DOC-REVISIONS.md` 留档理由与权衡。
- [x] 实现：`app/src/main/java/com/fablecode/ui/conversation/ConversationView.java` 的 `setActivity` 空文案分支不再 `remove(activityRow)` / `managed=false`，只隐藏并确保回到消息列；`showEmpty` 摘行但保持 managed；`attachThread` / `leaveEmptyState` / `setItems` / `setContent` 统一补回末尾，历史回放冻结结束时也保留槽位。隐藏分支不再触发 `contentArrived`。
- [x] 回归：`ConversationActivityTest` 21 项、`SessionActivityPhaseTest` 3 项通过；新增 `endingActivityKeepsSlotHeightAndScrollPosition` 断言隐藏前后 `.fx-thread` 高度与滚动 vvalue 不变，并改写原先依赖「节点消失 / 子节点减少」的 4 条断言。
- [ ] 真窗人工走查：长会话贴底结束、已离开底部时结束、历史回放结束后补槽；100 / 125 / 150% 缩放与浅色主题。本轮仅离屏布局回归，未抓图。
- [ ] 后续：若用户不接受结束后最后一条消息与输入器之间的空槽，可再评估「活动行外置为固定状态栏」（方案 B，改动面更大），当前按用户选择的方案 A 保留槽位。

## 2026-11-27 · 文件树跳过系统隐藏条目

- [x] 设计先行：`docs/DESIGN.md` §9.2 扫描策略改为「跳过系统隐藏条目（Windows `hidden` 属性 / Unix 点号前缀），其余不按名称 / 深度剪枝」；`docs/UI_DESIGN.md` §6.1 同步；`.mem/DOC-REVISIONS.md` 留档。
- [x] 实现：`app/.../workspace/WorkspaceService.java` 的 `scan` / `scanShallow` / `listDirectory` 统一用 `Files.isHidden` 过滤；隐藏目录在完整遍历中 `SKIP_SUBTREE`，根目录本身不过滤，`target` / `node_modules` 等非隐藏目录仍展示。
- [x] 回归：`WorkspaceServiceTest` 10 项通过（隐藏目录 / 隐藏文件不进 `scan` / `scanShallow` / `listDirectory`，`target` 仍返回，隐藏目录本身不可列举）。
- [ ] 真机验证：真实仓库确认 `.git` 不再出现、`target` / `node_modules` 仍在；Windows 上被手动设为隐藏的普通文件 / 目录也被过滤；切换工作区与周期刷新正常。

## 2026-11-27 · 文件树浅扫描回归修复（HB-076）

- [x] 复现：`FFileTreeLazyTest` 新增两条探针——深层展开路径恢复后缺 `App.class`、二级目录展开后子项不出现。
- [x] 根因：`FFileTree.materialize()` 把浅扫描下 `pendingDirs` 没有条目的深层目录当成空目录，建空 `children` 后后台扫描结果被 `installChildren()` 丢弃；`Item.hasChildren()` 在无索引时返回 false，二级目录失去展开入口。
- [x] 修复：`app/.../ui/components/FFileTree.java` 中 `materialize()` 对「有加载器且未加载」的目录改走 `requestChildren()`；`hasChildren()` 对未扫描目录保留可展开判断。
- [x] 回归：`FFileTreeLazyTest` 5 项（含刷新重建后深层行不丢）；`FFileTreeBatchTest` / `WorkspacePanelViewTest` / `WorkspaceModelMapperTest` / `WorkspaceServiceTest` 合计 24 项通过。
- [ ] 真机验证：真实仓库展开 `target` 等大目录、二级 / 三级目录逐层展开、周期刷新（Git 状态变化触发重建）后深层展开态是否保留；100 / 125 / 150% 缩放。
- [ ] 后续：`applyLoadedChildren()` 用 `HashMap` 迭代顺序回填深层目录时，父目录若晚于子目录会先丢弃子目录结果（展开态会由 deferred 重载兜底，但可改成按路径深度排序，减少一次重复扫描）。

## 2026-11-27 · 选区键位纳入 key_set.json（chat 键位第二刀）

- [x] 设计先行：`docs/DESIGN.md` §9.3 动作列表补 `chat.cancel_selection` / `chat.copy_selection`，明确 `FTextSelection.KeyMatcher` 按动作 id 询问绑定、框架不依赖 `com.fablecode`；`docs/UI_DESIGN.md` §6.3 / §11.3 同步；`.mem/DOC-REVISIONS.md` 留档。
- [x] 框架：`fableui/.../FTextSelection.java` 新增动作 id 常量与 `KeyMatcher` 回调，`onKeyPressed` 改按绑定判定取消 / 复制；未注入时默认行为与内置 JSON 一致（Esc / Ctrl+C，严格修饰要求）。
- [x] 应用：`KeyBinding.Action` 补两个动作，`/key_set.json` 内置两条默认；`KeyBindings.matches(actionId, ...)` 供回调使用；`ConversationView.setKeyMatcher` + `SessionPane.setKeyBindings` 把配置注入选区。
- [x] 回归：`KeyBindingsTest` 7 项（含 id 与框架常量一致、按 id 匹配及覆盖）、`FTextSelectionTest` 10 项（含改绑后 Esc / Ctrl+C 失效、新绑定生效）、`SessionPaneKeyBindingsTest` 2 项，全部通过；编译通过。
- [ ] 真机验证：用户 `data/key_set.json` 改绑后，会话选区的取消 / 复制是否随配置生效；右键菜单打开时的两段式取消；浅色主题与 100 / 125 / 150% 缩放。
- [ ] 后续切片：其它面板的 Enter / Space / 方向键（文件树 / Git / 分支切换 / 标题栏）仍写死在代码里，未纳入 key_set.json。

## 2026-11-26 · 标题栏分支返工 + 扫光统一 + 活动行去边框

用户实测四条视觉问题，均已修：

1. **分支按钮没垂直居中**：宿主原来是 `VBox`（子节点只会从顶部排），在标题栏 HBox 拉满高度后按钮停在顶部。`BranchSwitcherView` 改为 `StackPane` + `setAlignment(CENTER)`，按钮在 28 高盒内真正居中。
2. **分支按钮有边框**：之前 `.fx-title-branch` 样式块根本没写进 `panels.css`（只有 `.fx-branch-bar` 的边框在生效）。补齐 `.fx-title-branch`：`background/border` 全透明、`border-width: 0`、圆角 4，仅 hover / pressed 给 fill，与工作区工具按钮一致。
3. **文件树 Loading 没有扫光**：原 `FShimmerLine` 的扫光条是 `unmanaged` 的 `Region`，不参与 StackPane 布局，宽高始终 0，所以只看到文字。现在整块改为「一行文字 + `FTextShimmer`」——与工具活动行 / 输入器同一套文字渐变流光；占位可见时才激活。
4. **扫光 / 呼吸与原型差异**：原型 `toolShimmer` 是 `linear-gradient(dim, peak, dim)` + `background-size:200%` 的宽带扫光（1 s），Java 侧 `FTextShimmer` 却是 46%–54% 的细亮线。探针实测 12 行流光（含旧的 2× `REPEAT` 写法）帧间隔 p95 16.6 ms、最长 17 ms，没有掉帧——“卡”是视觉顿挫而不是帧率。最终定为 2× 文字宽软渐变（Stop 0/0.34/0.5/0.66/1）、`NO_CYCLE`、1.2 s：高光中心从文字左侧外走到右侧外，没有平台也没有接缝；文件树占位复用同一套。明暗幅度仍是 `FMotion.SHIFT` 30%（与原型 `--motion-opacity:.7` 一致），呼吸 `FPulse` 本身已是 1.1 s ↔ 0.70，无需改。
5. **Agent 活动分项上下横线 / 行距**：`.fx-tool-rows` 的上下边框与每行 `.f-status-row` 的底边线全部清掉（后者用同节点选择器 `.fx-tool-row` 覆盖 base.css），行高从 34 收到 30。

验证：`Workspace* / Workbench* / FFileTree*` 与 `FTextShimmerTest` 全绿。

## 2026-11-26 · 文件树默认折叠 / 记忆 + 标题栏分支切换（四条指令）

用户一次给出四条要求，均已落地（未提交）：

1. **FX 线程审计**：FX Application Thread 就是 UI 主线程。启动期仍跑在 FX 上的有：`Workbench` 构造（约 520 ms：控件装配、ACP 目录读取、`SessionIndex` 载入 67 条、`openSessionTab`）、首帧 `applyCss + layout`（约 380 ms，窗口显示前）、`applyWorkspace → WorkspacePanelView.setWorkspace`。目录扫描与 `git status` **本来就在** `workspaceExecutor` 后台线程（约 0.6 s），不需要再改异步；启动流光卡顿的真因是 `FFileTree` 批处理计数失效导致中间态重复渲染（HB-075，1967 → 139 ms）。
2. **删除一键展开**：面板工具栏只剩「折叠全部」（`LucideIcon.Glyph.COLLAPSE_ALL`），树已全折叠时按钮禁用；`UI_PANEL_EXPAND_ALL` key 与两条 bundle 文案一并删除（`WorkspacePanelView.toggleExpandAll()` 已不存在，预览用 `expandAll()` 保留）。
3. **默认全折叠 + 记忆**：打开项目时树全折叠；展开目录、选中文件、打开的文件页签与激活页签按工作区存 `data/workspace.json`（`WorkspaceTreeStateStore`，最多 10 个工作区，原子写、损坏降级空表），下次启动恢复。恢复只重开仍存在于快照里的文件页签，不恢复会话页签；状态变化 500 ms 节流写盘，切工作区 / 退出前同步 flush。
4. **分支切换挪到标题栏**：新增 `BranchSwitcherView`（`fx-title-branch`，高 28），放在 `titleBarContent()` 的项目按钮之后；左侧 `WorkspacePanelView` 只剩文件树。非仓库时按钮隐藏不占位；失败摘要改按钮 tooltip + danger 态 + 浮层底部警告行（标题栏放不下多行）。

验证：`mvn -o -q -pl app -am -Dtest=WorkspacePanelViewTest,WorkbenchActivityBarTest,FFileTreeBatchTest,WorkspaceRefreshGateTest,WorkbenchWorkspaceSwitchTest,WorkbenchWorkspaceStateTest,WorkspaceTreeStateStoreTest -Dsurefire.failIfNoSpecifiedTests=false test` 全通过（13 + 3 项）。

5. **加载占位**：首次扫描还没有快照时，左栏用一行 `Loading…` 扫光（`FShimmerLine`，约 1.2 s 循环）代替空白树，`applyWorkspace` 或扫描失败收尾时收起；状态文件同时改名 `data/workspace.json`。

待办：真机冷启动确认恢复与标题栏观感（125% / 150% 缩放）。

## 2026-11-26 · 启动时 chat 区流光卡顿（文件树嵌套批量，HB-075）

- [x] 定位：`WorkspaceService.scan` 已在后台 `workspaceExecutor` 执行（6287 文件 / 572 目录约 0.6s），回 FX 线程的只有 `applyWorkspace` → `WorkspacePanelView.setWorkspace`；离屏探针量得 `setWorkspace` = 1967ms，而最终可见行仅 169。
- [x] 修复：`app/src/main/java/com/fablecode/ui/components/FFileTree.java` 的 `batching` 布尔改为 `batchDepth` 计数（`batch()` 进出 ±1、回 0 才 `refresh()`），`addFiles()` / `addFolders()` 复用 `batch(...)`，不再内层清零。
- [x] 回归：新增 `app/src/test/java/com/fablecode/ui/components/FFileTreeBatchTest.java`（嵌套批量内不渲染、结束后一次渲染）。
- [x] 定向验证：`FFileTreeBatchTest,WorkspacePanelViewTest,WorkspaceModelMapperTest` 7 项通过；同数据复测 `setWorkspace` 1967ms → 139ms。
- [x] 文档：`docs/HARD-BUGS.md` 新增 HB-075；`docs/HANDOFF.md`、`.mem/MEMORY.md`、`.mem/2026-11-26.md` 同步。
- [ ] 真机验证：冷启动看 chat 区流光是否还有可感知停顿（探针只量得到 FX 侧耗时，覆盖不了真实窗口的首次样式 / 布局）。
- [ ] 待定：是否把文件树模型构建移到后台线程（现构建 + 一次渲染约 139ms 仍在 FX）；可见行有界，收益有限，先不动。

## 2026-11-26 · 会话视图渲染审查与修复（HB-071 / HB-072 / HB-073）

- [x] 审查：一次性 JUnit 探针复现三条（实时工具段迟到更新 `updateToolMessage=false`、无序列表续行被拆段、围栏首行空行被吞），探针已删除，git clean。
- [x] 修复（实时工具段）：`app/src/main/java/com/fablecode/ui/conversation/ConversationView.java` 新增 `bindToolSegment(ChatMessage)` 登记实时段节点；`app/src/main/java/com/fablecode/ui/shell/SessionController.java` 的 `closeToolSegment()` 先绑定再 `endToolSegment()`，最后插回 `items`。
- [x] 修复（视图状态复位）：`ConversationView.endStreaming()` 删空 `if` 并清 `streamingBlocks`；`showEmpty()` / `leaveEmptyState()` 补 `questionNode = null`；`setContent()` 补 `toolGroups.clear()` + `questionNode = null`。
- [x] 修复（等待态保持）：`SessionController.resolveApproval` / `resolveQuestion` 在另一类请求仍等待时保留 `WAITING_QUESTION` / `WAITING`，不再无条件落 RUNNING / IDLE。
- [x] 修复（Markdown 解析）：`app/src/main/java/com/fablecode/ui/conversation/markdown/MarkdownParser.java` 用 `boolean listContinuation` 取代 `orderedCounter`；`readFence()` 用 `boolean firstLine` 取代 `code.length() > 0`。
- [x] 回归：`app/src/test/java/com/fablecode/ui/conversation/markdown/MarkdownParserTest.java` 新增 3 项（无序续行并入、空行打断续行、围栏首行空行保留）；`app/src/test/java/com/fablecode/ui/conversation/ConversationToolSegmentTest.java` 新增 `realtimeToolSegmentAcceptsLateUpdate`。
- [x] 定向验证：`MarkdownParserTest,ConversationToolSegmentTest` 16 项、`ConversationHistoryReplayTest,ConversationActivityTest,ToolGroupMotionTest,SessionChromeStatusTest` 28 项全部通过。
- [x] 文档：`docs/HARD-BUGS.md` 新增 HB-071 / HB-072 / HB-073；`docs/HANDOFF.md`、`.mem/MEMORY.md`、`.mem/2026-11-26.md` 同步。
- [x] 并发修正：`app/src/main/java/com/fablecode/ui/shell/SessionController.java` 的 `localHistoryRestored` / `sending` / `closed` 改 `volatile`，`enqueueEvent` 丢弃条件收窄为 `localHistoryRestored && !sending && isDiscardedReplay(event)`，并在注释里固化时序前提（HB-074）。
- [ ] 真机验证：子代理在正文之后收尾时行内状态与流光是否随即停；多行列表项与以空行开头代码块的真实消息渲染。

## 2026-11-26 · 列表圆点与正文同基线（HB-070）

- [x] 定位：`app/src/main/java/com/fablecode/ui/components/FMessageBody.java` 的 `listItem` 用 `Label` 承载 `•`；探针量得 `Label` 里 `•` 行高 19 / 基线 15，正文 17.78 / 14.21875，相差约 0.78px；单独 `Text("•")` 也触发符号字体回退，但放进 `TextFlow` 后 span 与正文同度量。
- [x] 修复：标记改为独立 `TextFlow` 承载 `Text`（保留 8px gap 与 20px 左缩进），标记与 `TextFlow` 都挂 `f-selection-ignore` 不进选区 / 复制；`app/src/main/resources/com/fablecode/ui/components/components.css` 的 `.f-message-bullet-mark` 用 `-fx-fill`（`Text` 不认 `-fx-text-fill`）。
- [x] 回归：新增 `app/src/test/java/com/fablecode/ui/components/FMessageBodyListTest.java`（基线 / 顶部对齐、圆点不进选区）；离屏 `target/smoke/bullet-align.png` 圆点像素 33..36、文字 28..41，中心同为 34.5。
- [x] 文档：先改 `docs/UI_DESIGN.md` §6.2，`.mem/DOC-REVISIONS.md` 留档，`docs/HARD-BUGS.md` 新增 HB-070。
- [x] 定向验证：`FMessageBodyListTest`、`FTextSelectionTest` 及会话 / i18n / CSS 相关定向测试全部通过。
- [ ] 真机验证：用户截图场景在真实窗口与 100 / 125 / 150% 缩放下复看圆点与文字的基线；有序列表序号 `1.` 与多行列表项一并核对。

## 2026-11-26 · 选区高亮垂直居中（HB-069）

- [x] 定位：`fableui/src/main/java/com/fableui/ui/components/FTextSelection.java` 的高亮直接照抄 `TextFlow.getRangeShape` 的整行行盒；行内代码的 Consolas 12.5 下降更深，把 14px 正文行盒从 17.78px 撑到 19.92px，字形仍是 28..41、蓝底变成 26..45（上 2 / 下 4），文字看着偏上；纯文本行上下各 2px，正常。
- [x] 修复：同文件新增字体参考行高缓存（`FONT_LINE_HEIGHTS` / `fontLineHeight` / `bandFont`），绘制时 `clampBand` 按正文字体的单行高度把直线高亮矩形从左上角截平；曲线 / 弧线原样保留，内容布局与文字样式不变。
- [x] 回归：`app/src/test/java/com/fablecode/ui/components/FTextSelectionTest.java` 新增 `inlineCodeKeepsHighlightCenteredOnBodyText`，断言高亮高度等于正文字体单行高度（17.78，修复前 19.92）；离屏 `target/smoke/selection-align.png` 放大确认整行选中时上下各约 2px。
- [x] 文档：先改 `docs/DESIGN.md` §8.2、`docs/UI_DESIGN.md` §6.2，`.mem/DOC-REVISIONS.md` 留档，`docs/HARD-BUGS.md` 新增 HB-069。
- [x] 定向验证：`FTextSelectionTest` 及会话 / i18n / CSS 相关定向测试全部通过。
- [ ] 真机验证：用户原截图场景（agent 回复里的 markdown 列表 + 行内代码）在真实窗口与 100 / 125 / 150% 缩放下复看；相邻行一行含代码、一行不含时高亮约 2px 间隙是否可接受。

## 2026-11-26 · 会话内容文本选中（框选 / 复制 / 右键菜单）收尾

- [x] 选区核心：`fableui/src/main/java/com/fableui/ui/components/FTextSelection.java` 收集整个消息列里已布局的 `Text` / `Label`，按全局字符偏移命中，跨消息 / 段落 / 代码块 / 工具行 / 系统提示 / 审批 / 提问 / 错误块连续选择；高亮用 `Path` 图层插到每个文本宿主 `Pane` 首子节点（不参与布局、画在文字下方），颜色取 `-fx-fableui-text-selection-background`；`TextFlow` 子文本用 `getRangeShape(flowStart+from, flowStart+to, false)` 逐段取形；`Ctrl/Cmd+C`、右键 `Copy` / `Add to chat input`、`Esc` 取消；拖动阈值 3px，拖后抑制一次点击；装饰节点标 `f-selection-ignore` 不参与选区与复制。
- [x] 接线：`app/src/main/java/com/fablecode/ui/conversation/ConversationView.java` 在消息列安装唯一选区并在流式 / 工具 / 审批 / 提问更新时 `refresh()`、重建时 `clear()`；`app/src/main/java/com/fablecode/ui/shell/SessionPane.java` 的 `appendSelectionToComposer` 承接「添加到输入框」（已有内容空一行分隔）；`app/src/main/java/com/fablecode/ui/components/FCodeBlock.java` 与 `fableui/src/main/java/com/fableui/ui/components/FStatusRow.java` 各包一层 `StackPane` 宿主，避免滚动容器底色盖住高亮层。
- [x] 测试：`app/src/test/java/com/fablecode/ui/components/FTextSelectionTest.java` 8 项（跨块复制 / 装饰排除 / 拖后点击抑制 / 单击保留 / 按钮不清选区 / 右键菜单 / 会话视图共享与重建清空 / Esc / 文字色不变）；高亮图层断言改为 `Path` 且尺寸 > 0，与实现一致。
- [x] 清理临时探针：删除 `SelectionProbeTest` / `PathRenderProbeTest` / `PulseSelectionProbeTest`，不在测试集保留一次性截图探针。
- [x] 换行回归：离屏 `target/smoke/selection-final.png` 确认长用户气泡折成三行、助手回复一行都连续有蓝底，文字颜色 / 字号 / 字重不变。
- [x] 定向验证：`FTextSelectionTest`、`ConversationActivityTest`、`ConversationToolSegmentTest`、`ConversationHistoryReplayTest`、`StreamingIncrementalRenderTest`、`I18nTest`、`CssIntegrityTest`、`AppCssGuardTest`、`QuestionViewTest`、`ToolGroupViewTest`、`SessionPaneFileAttachmentTest` 通过。
- [ ] 真机验证：真实窗口里跨多条消息拖动、滚轮滚动中的选区、`Ctrl/Cmd+C` 到系统剪贴板、右键菜单两项、`Esc`、浅色主题与 100 / 125 / 150% 缩放；`Add to chat input` 与输入框既有内容的空行分隔。

## 2026-11-26 · 会话快照实时写入 + 应用内通知 / 桌面提醒

- [x] 快照实时性：`app/src/main/java/com/fablecode/ui/conversation/ConversationView.java` 新增 `streamingMarkdown()`；`app/src/main/java/com/fablecode/ui/shell/SessionController.java` 新增 `snapshotItems()`（进行中的正文 / 未收尾工具段入快照）、`saveTranscriptThrottled()`（约 1 秒节流 + 尾段补写）、待写快照合并（`pendingTranscript` / `transcriptWriteScheduled`）与 `flushTranscript()`（退出最多等 2 秒）；`app/src/test/java/com/fablecode/ui/shell/SessionSnapshotTest.java` 2 项回归。
- [x] 框架通知：`fableui/src/main/java/com/fableui/ui/components/FNotice.java`、`FNoticeCenter.java`（语义档位、堆叠上限 4、自动消失、错误常驻、悬停暂停、`DesktopSink` 按窗口可见性触发）；`fableui/src/main/resources/com/fableui/ui/theme/base.css` 新增 `.f-notice-*`（只用 token）；`fableui/src/test/java/com/fableui/ui/components/FNoticeCenterTest.java` 3 项。
- [x] 应用接线：`app/src/main/java/com/fablecode/ui/notify/DesktopNotifier.java`（AWT `SystemTray` / `TrayIcon`，懒安装、守护线程、静默降级）；`app/src/main/java/com/fablecode/ui/shell/Workbench.java` 右下角通知层、`onSessionNotice`、Git 成功 / 失败通知、`close()` 释放；`SessionController` 的 `NoticeKind` + `setOnNotice` 接入回合完成 / 等待审批 / 等待提问 / 失败。
- [x] i18n：`app/src/main/java/com/fablecode/i18n/I18nKeys.java`、`app/src/main/resources/i18n/messages.properties`、`messages_en.properties` 新增 `ui.notice.*` 与 `ui.git.commit.ok` / `ui.git.push.ok`。
- [x] 文档 / 预览：`docs/DESIGN.md` §4/§6.3/§8.7、`docs/UI_DESIGN.md` §10.4、`.mem/DOC-REVISIONS.md`；`Workbench` 新增 `notices` 预览场景，`scripts/preview-ui.ps1` 加入场景与等待参数；离屏 `target/smoke/notices-20261126/notices-clamp.png`、`notices-clamp-125.png`、`notices-clamp-hover.png`。
- [x] 定向验证：编译通过；`FNoticeCenterTest`、`CssIntegrityTest`、`I18nTest`、`SessionTranscriptStoreTest`、`WorkbenchGitChromeTest`、`SessionSnapshotTest` 通过。
- [ ] 真机验证：最小化 / 失焦时托盘气泡、系统关闭通知时的降级、错误通知常驻、浅色主题、强杀进程后的恢复内容；改动未提交 / 未推送。

## 2026-11-25 · 用户实测返工：问号图标 + 恢复会话 agent 重置 + 列表排序 + AOT 停用 + 状态配色 / 子代理 + 恢复状态 Connecting + Git commit/push

- [x] 问号图标：`app/src/main/java/com/fablecode/ui/icon/LucideIcon.java` 的 `QUESTION` 改回标准 Lucide `circle-help`（旧 markup 手抄错，渲染像硬币）；`app/src/test/java/com/fablecode/ui/icon/LucideIconTest.java` 新增 `questionGlyphIsCircleHelp`；离屏 `target/smoke/question-icon-20261125/question-100.png` 确认。
- [x] 恢复会话 agent 重置（HB-064）：`app/src/main/java/com/fablecode/ui/shell/Workbench.java` 的 `flushSessionRowSync` 改为取索引记录的标题 / agent（只从页签取实时状态）；`app/src/main/java/com/fablecode/ui/shell/SessionController.java` 的 `restore` 增加记录 Agent 显示名参数，恢复期芯片 / 索引不被默认 Started 覆盖，用户换 Agent / 新提示词时解除；`app/src/test/java/com/fablecode/ui/shell/SessionRestoreStateTest.java` 新增回归断言。
- [x] 会话列表按最新时间实时排序（HB-065）：`app/src/main/java/com/fablecode/ui/shell/Workbench.java` 新增 `orderSessionIds`（按 `updatedAt` 倒序，promote 仅同时间戳兜底），`applySessionRecords` 不再冻结顺序，`onSessionActivity` 把写入返回的记录先写进缓存；`app/src/main/java/com/fablecode/ui/shell/SessionController.java` 在 `send` 开始时即上报活动，`fail()` 对恢复失败不写索引 / 不置顶；`app/src/test/java/com/fablecode/ui/shell/WorkbenchSessionOrderTest.java` 新增 3 项。设计决策先改 `docs/UI_DESIGN.md` §6.3 并在 `.mem/DOC-REVISIONS.md` 留档。
- [x] 打包 AOT 停用：`scripts/package-portable.ps1` AOT 段整段块注释保留备查，说明 / 输出同步更新；`PowerShell Parser::ParseFile` 语法检查通过；保留用户对该脚本的其它改动。
- [x] 状态配色：`app/src/main/resources/com/fablecode/ui/pages/conversation.css` / `panels.css` 改运行中绿、Ready 灰；`app/src/main/java/com/fablecode/ui/shell/SessionPane.java` 的 Agent 名保持默认灰（运行中着色尝试已由 `7fc70d9` 撤回，状态只由圆点表达）；原型 `design-03-shell.css` / `design-04-conversation.css` / `design-01-conversation.js` 同步；`WorkbenchSessionSyncTest` 新增计算色断言，离屏 `target/smoke/status-colors-20261125/{running,ready}.png` 确认。
- [x] 子代理未结束保持 Running（HB-066）：`app/src/main/java/com/fablecode/ui/shell/SessionController.java` 用 `ToolState.isActive()` 判定活跃工具，回合终态仍有活跃工具则保持 Running，最后终态再落 Ready；迟到更新提回运行，显式 Stop 立即落 Ready；`app/src/test/java/com/fablecode/ui/shell/SessionSubagentStatusTest.java` 新增 2 项。设计决策先改 `docs/UI_DESIGN.md` §4/§6.4 + `.mem/DOC-REVISIONS.md`。
- [x] 恢复状态 Connecting（HB-067）：`WorkbenchModel.SessionState` 新增 `CONNECTING`（新 i18n key `ui.session.connecting`，等待黄），`SessionPane` 各分支同步；`SessionController.restore` 改用 CONNECTING、`onEvent(Started)` 恢复期不再清空会话 id，`Workbench.stateOf` 防御映射；`SessionRestoreStateTest` / `WorkbenchSessionSyncTest` 各补 1 项。设计决策先改 `docs/UI_DESIGN.md` §6.4 + `.mem/DOC-REVISIONS.md`。
- [x] Git commit / push + 无遮罩（HB-068）：`app/src/main/java/com/fablecode/git/GitService.java` 新增 `commit`（自动 add -A + commit -m）与 `push`（先解析 `@{upstream}` 再推送），`WorkspaceService` 委托；`app/src/main/java/com/fablecode/ui/shell/GitPanelView.java` 新增内联提交信息框 / Commit 按钮 / 就地错误行；`Workbench.java` 工具栏扩为 6 入口，去掉 `setDisable` 与失败模态 dim，仅保留去重闸门；LucideIcon 新增 `ARROW_UP_TO_LINE`。设计决策先改 `docs/DESIGN.md` §1.2 与 `docs/UI_DESIGN.md` §8.1/§16 + `.mem/DOC-REVISIONS.md`，原型 / i18n / PreviewFixtures 的只读说明同步。
- [x] 文档同步：把「Agent 名运行中着色」改为「保持默认灰，状态只由圆点表达」，README 的 AOT 描述改为「脚本已注释、暂不启用」；Git 面板 fetch/pull 图标互换（fetch=下行箭头、pull=下行到基线）。
- [x] 定向验证：上述各轮定向测试均通过（最新一轮 36 项 + `check-i18n.ps1` + `node --check`）；文档 `docs/HANDOFF.md`、`docs/HARD-BUGS.md`（HB-064/065/066/067/068）、`.mem/2026-11-25.md` 同步。前四轮已提交 `5e45215`、`3582a93`；后续改动未提交 / 未推送。
- [ ] 真机验证：重启后恢复多 Agent 会话，确认列表行 / 芯片 / `sessions.json` 三处都保留原 Agent；长会话回合开始即置顶；子代理运行中状态保持绿色；question 问号在真窗口与浅色主题下正常；打包实跑（无 AOT）待确认。

## 2026-11-25 · QuestionView radio 化 + 多 Agent 提问适配

- [x] UI：`app/src/main/java/com/fablecode/ui/conversation/QuestionView.java` 选项由 `FButton` 改为 `FRadioDot` + 文案整行可点（单选互斥、多选多亮，保留 minItems / 自定义答案 / 实时解禁）；`app/src/main/resources/com/fablecode/ui/pages/conversation.css` 新增 `fx-question-*`；`app/src/test/java/com/fablecode/ui/conversation/QuestionViewTest.java` 补 radio 结构与互斥断言。
- [x] 抽象：`app/src/main/java/com/fablecode/acp/QuestionCodec.java`、`OpenCodeQuestionCodec.java`、`CodeBuddyQuestionCodec.java`（按报文形状探测 `QuestionCodec.forPayload`）；`app/src/test/java/com/fablecode/acp/QuestionCodecTest.java`。
- [x] CodeBuddy 原生支持：`app/src/main/java/com/fablecode/acp/AcpClient.java` 新增 `resolveInterruption`；`app/src/main/java/com/fablecode/acp/AcpPermissionDecision.java` 携带 `CodeBuddyFollowUp`；`app/src/main/java/com/fablecode/acp/AcpSessionService.java` 识别 Code Mode 包装下的 `rawInput.toolName=="AskUserQuestion"` + `rawInput.params.questions` 转 `Event.QuestionAsked`；`AcpClient.resolvePermission` **先**发 `_codebuddy.ai/resolveInterruption`（含 answers）**再**回权限（HB-062），取消 deny 不带 answers；`app/src/test/java/com/fablecode/acp/CodeBuddyQuestionFlowTest.java`。
- [x] 规格 / 原型：`docs/UI_DESIGN.md` §7.4 / §8、`docs/DESIGN.md` §8.3、`docs/HANDOFF.md`、`design/ui-prototype.html`、`design-02-approval.js`、`design-07-modal.css` 同步 radio 与多 Agent 说明。
- [x] 验证：`mvn -o -pl app -am test-compile` 通过；`mvn -o -pl app -am "-Dtest=!OpenCodeAcpLiveTest" test` 353 项 / 0 失败；`check-i18n.ps1`、全部 prototype JS 的 `node --check`、`git diff --check` 通过；离屏 `target/smoke/question-radio-20261125/question-100.png` 确认 radio 圆点。
- [x] 启动环境适配（HB-063）：`app/src/main/java/com/fablecode/acp/AcpClient.java` `environmentFor()` 启动 CodeBuddy 时默认注入 `CODEBUDDY_DEFER_TOOL_LOADING=false`（用户 env 可覆盖），避免 `AskUserQuestion` 被 `DeferExecuteTool` 包装导致 answers 被丢弃；`app/src/test/java/com/fablecode/acp/AcpLaunchEnvironmentTest.java` 3 项。
- [ ] 真机验证：重新打包重启后，OpenCode 触发 question 看 radio 并可作答（回归）；CodeBuddy 会话触发 `AskUserQuestion`，看 question UI 而非审批块、作答后 ACP 日志出现 `_codebuddy.ai/resolveInterruption` 且 CodeBuddy 日志出现 `approving toolName=AskUserQuestion` / `forwarding Ask answers keys=`，Agent 收到答案继续；取消路径同理。改动未提交 / 未推送。

## 2026-11-24 · 思考强度选择（Effort）

- [x] 数据模型：`app/src/main/java/com/fablecode/session/SessionThoughtLevel.java`；`app/src/main/java/com/fablecode/acp/AcpThoughtLevelState.java`（`category=thought_level` 优先，缺 category 时兼容 `id=effort`，分组展开、值与名称保留 Agent 原文）。
- [x] 服务：`app/src/main/java/com/fablecode/acp/AcpSessionService.java` 新增 `thoughtLevelState`、`selectThoughtLevel`、`Event.EffortChangeFailed`；`Event.Models` 扩展思考强度字段并保留旧构造；`applyConfigOptions` 统一替换模型 / 思考强度 / 模式。
- [x] 记忆：`app/src/main/java/com/fablecode/acp/EffortMemory.java` 接口；`AppSettings.efforts` + `withEffort` / `effortFor` / 上限 64；`SessionController.SettingsEffortMemory` 写入 `settings.json`；只在 `session/new` 与模型切换后补写，`session/load` 以 Agent 为准，失败只记 WARN。
- [x] UI：`app/src/main/java/com/fablecode/ui/shell/SessionPane.java` 新增 `fx-effort-chip` / `fx-effort-pop`、`setThoughtLevels`、`selectThoughtLevel`、确认前禁用芯片与 Send、Agent 切换清空；顺序 `Agent · Model · Effort · Mode · Context · Send`。
- [x] i18n：`I18nKeys` + `messages.properties` / `messages_en.properties` 新增 `ui.composer.effort_title` / `ui.composer.effort_foot` / `ui.chat.effort_change_failed`。
- [x] 规格 / 原型：`docs/DESIGN.md` §6.5、`docs/UI_DESIGN.md` §6.3 / §7.3.1、`.mem/DOC-REVISIONS.md`；`design/ui-prototype.html`、`design-06-agent-picker.js`、`design-01-conversation.js`、`design-04-conversation.css` 同步。
- [x] 预览：`app/src/main/java/com/fablecode/ui/shell/PreviewFixtures.java` 新增 `thoughtLevels()` / `currentThoughtLevel()`；`Workbench.java` 新增 `effort-picker` 场景。
- [x] 定向测试：`AcpSessionServiceTest` 26 项、`SessionEffortPickerTest` 2 项、`SettingsStoreTest` 13 项、`I18nTest` 5 项全部通过；`check-i18n.ps1` 与 `node --check` 通过；离屏 `target/smoke/effort-20261124/effort-100/125/150.png`。
- [ ] 真窗口人工走查：模型切换后的档位替换 / 移除、新会话补写、失败回退；浅色主题。改动未提交 / 未推送。

## 2026-11-24 · session 中 question 工具（ACP elicitation）

- [x] ACP：`app/src/main/java/com/fablecode/acp/AcpElicitationRequest.java`、`AcpQuestionAnswer.java`、`AcpQuestionHandler.java`；`AcpClient` 声明 `elicitation.form={}`（空对象，HB-061；布尔 true 会被 SDK 吞成未声明），处理 `elicitation/create` 并回传 accept / decline，取消与关闭唤醒等待者；测试 `app/src/test/java/com/fablecode/acp/AcpQuestionFlowTest.java`。
- [x] 服务：`app/src/main/java/com/fablecode/acp/AcpSessionService.java` 新增 `Event.QuestionAsked`、`answerQuestion` / `cancelQuestion`、schema→字段解析（选项 / 自定义 / minItems）、提问等待线程与批量取消。
- [x] 模型 / UI：`app/src/main/java/com/fablecode/ui/conversation/` 新增 `QuestionField/QuestionOption/QuestionRequest/QuestionResult/QuestionView`（复用 `fx-approval-*` 样式），`ConversationItem` / `ConversationView` / `SessionPane` / `SessionController` 接入作答 / 取消 / 跳转；`WorkbenchModel` 新增 `WAITING_QUESTION` 生命周期与活动阶段；`LucideIcon` 新增 `QUESTION`。
- [x] 持久化：`app/src/main/java/com/fablecode/session/SessionTranscriptStore.java` 保存提问结果，重启后未决提问按已取消行保留。
- [x] i18n：`I18nKeys` 与 `messages*.properties` 新增 `ui.question.*` / `ui.agent.status.waiting_question` / `ui.session.waiting_question` / `ui.chat.composer_question`。
- [x] 规格 / 原型：`docs/DESIGN.md` §8.3、`docs/UI_DESIGN.md` §7.4；`design/ui-prototype.html` 新增 Inline question 场景，`design-00/01/02/08` 脚本与 `design-07-modal.css` 同步。
- [x] 验证：`mvn compile` 与定向测试（question / i18n / permission / session service / transcript / conversation / approval）通过；`check-i18n.ps1` / `node --check` / `git diff --check` 通过；`workbench` 新增 `question` 离屏预览场景，截图 `target/smoke/question-20261124/`。
- [x] 返工 ① 必填解析：`app/src/main/java/com/fablecode/acp/AcpSessionService.java` `parseQuestionFields` 改读 schema 根级 `required` 数组（兼容字段布尔旧形态）；真实 OpenCode `opencode.exe` 的 `requestedSchema` 构造代码确认 `required` 在根节点。
- [x] 返工 ② Answer 解禁：`app/src/main/java/com/fablecode/ui/conversation/QuestionView.java` 持有 `answerButton`，选项切换 / 自定义输入实时 `refreshAnswer()`；多选按「已选 + 自定义算一项」对照 `max(1,minItems)`。
- [x] 返工 ③ 自定义答案：`QuestionView.collectAnswer()` 同时回传 `key` 与 `key_custom`；`QuestionOption` 增加 `description`，字段说明正文、选项说明 tooltip；排队数改由 `AcpClient.pendingQuestionCount` 统计。
- [x] 返工 ④ 自由文本键：无选项字段没有 `_custom` 派生键（`opencode.exe` 的 `qs(e)=multiselect || options!==undefined` 只在有选项时生成派生键），`QuestionView.collectAnswer()` 现在把自由文本写到字段键本身，多选自由文本按单元素数组回传。
- [x] 回归测试：新增 `app/src/test/java/com/fablecode/ui/conversation/QuestionViewTest.java` 7 项；`AcpQuestionFlowTest` 增至 7 项（根级 required + 旧布尔形态）；定向 `AcpQuestionFlowTest,QuestionViewTest,AcpSessionServiceTest,SessionTranscriptStoreTest,ConversationActivityTest,ApprovalModelTest,I18nTest` 全通过。
- [x] 文档补齐：`.mem/DOC-REVISIONS.md` 补 UI_DESIGN / DESIGN 两条 2026-11-24；`docs/HARD-BUGS.md` 新增 HB-059 / HB-060；`docs/DESIGN.md` §8.3、`docs/UI_DESIGN.md` §7.4、`docs/HANDOFF.md`、`.mem/MEMORY.md`、`.mem/2026-11-24.md` 同步。
- [x] 全量测试：`mvn -o test`（fableui + app）340 项通过 / 4 项跳过（`OpenCodeAcpLiveTest` 需真实 Agent 环境）；`question` 场景离屏回归截图 `target/smoke/question-fix-20261124/question-100/125/150.png`。
- [x] 返工 ⑤ 能力声明形状（HB-061）：`AcpClient.initialize()` 的 `elicitation.form` 由布尔 `true` 改为空对象 `{}`；`AcpQuestionFlowTest.advertisesFormElicitationCapability` 改断言 `isObject()`。用 `@agentclientprotocol/sdk@1.6.0` 的 `zClientCapabilities.parse()` 实测：`true → {}`（未声明）、`{} → {"form":{}}`（已声明）。`AcpQuestionFlowTest` 7 项 + `AcpSessionServiceTest` 26 项通过。
- [ ] 真窗口人工走查：选项点击（已验：MySQL 点选 → accepted=true）；自定义答案（含与选项同时提交）/ 取消 / 重启历史 / 浅色主题待验。本轮改动未提交 / 未推送。
- [x] 重新打包重启后真机复验 question UI（HB-061）：触发 question 后 ACP 日志出现 `incoming_request method=elicitation/create` → `question_prompt fields=1` → 用户点选 → `question_answer accepted=true`，OpenCode 收到答案继续回合。`FABLECODE_LIVE_QUESTION=true` 自动测试仍受本地代理 `127.0.0.1:3425` 不可用影响未跑完，但手工触发已证明链路可用。

## 2026-11-23 · 输入器文件附件

- [x] 文件模型与校验：`app/src/main/java/com/fablecode/attachment/FileAttachment.java`（`MAX_FILES=8`、工作区相对路径、丢失占位、`file:` URI）、`FileAttachments.java`（目录拒绝、规范化路径去重、数量上限、剪贴板文件列表）；`ClipboardImages.isImageFile/fromPath` 让图片文件复用现有图片链路。
- [x] 输入器入口：`app/src/main/java/com/fablecode/ui/shell/SessionPane.java` 回形针按钮（`FileChooser` 多选）、拖拽覆盖层（`fx-composer-drop`）、`Ctrl/Cmd+V` 文件列表粘贴；统一附件条 `fx-composer-attachments`，图片在前、文件 chip 在后。
- [x] 文件 chip：`app/src/main/java/com/fablecode/ui/components/FFileChip.java`（高 26、13px `FILE` 图标、文件名最大 160 + tooltip、大小、14px BARE 删除角标）；历史消息复用同一组件且不显示删除角标。
- [x] ACP：`AcpClient.prompt()` 新增 files 重载，发送顺序 `text` → `image` → `resource_link`；`AcpSessionService` 透传；`resource_link` 属 baseline，不做能力门控。Agent 不支持 image 时图片文件降级为文件引用。
- [x] 载荷与展示：`ComposerPayload` 扩展 files；`ChatMessage` 增加 files（保留旧构造）；`ConversationView` 在正文前依次渲染图片与文件；空文本但有文件可发送，`files_only` 作为会话标题。
- [x] 持久化：`SessionTranscriptStore` 增加 `StoredFile`（路径 + 名称 + MIME + 大小 + 展示路径 + insideWorkspace），恢复时只校验存在性，不复制内容。
- [x] i18n / CSS / 图标：`I18nKeys` + 中英资源新增 `ui.file.*` / `ui.chat.files_only` / `ui.image.read_failed`；`shell.css` 增加附件条、chip、拖拽覆盖层与附件按钮样式；`LucideIcon` 新增 `PAPERCLIP`。
- [x] 规格同步：`docs/UI_DESIGN.md` §6.1 / §6.3、`docs/DESIGN.md` §6.3。
- [x] 测试：`FileAttachmentTest`、`FileAttachmentsTest`、`ComposerPayloadFileTest`、`AcpPromptFileTest`、`SessionPaneFileAttachmentTest`、`SessionTranscriptStoreAttachmentTest`。
- [x] 验证：全量排除 `OpenCodeAcpLiveTest` 后 318 项 / 0 失败；`check-i18n.ps1`、`node --check` 通过；离屏场景 `composer-files` / `composer-drop`。
- [ ] 真窗口人工走查：按钮 / 拖拽 / 剪贴板三个入口、超大文件、工作区外文件、删除后发送、100 / 125 / 150 与浅色主题。

## 2026-11-23 · 输入器运行状态文案删除

- [x] 删除输入框运行状态文案：`app/src/main/java/com/fablecode/ui/shell/SessionPane.java` 中 `updateComposerPresentation` 的 `case RUNNING` 输出清空（`ui.chat.composer_running` = `Task running · Stop to cancel` 不再进入操作栏）；运行中改由底部活动行与 Stop 按钮表达。规格 `docs/UI_DESIGN.md` §6.3 同步。

## 2026-11-23 · 运行中工具状态短语与 WRITE

- [x] 运行中工具状态短语收敛：`app/src/main/java/com/fablecode/ui/shell/SessionController.java` `toolStatusText` 输出 `Editing...` / `Writing...` / `Running...` / `Reading...` / `Fetching...`（`ui.agent.status.*`）；`ui.agent.status.running_tool` 由 `Running {0}` 改为 `Running...`。
- [x] 新增新建文件状态 `WRITE`：`app/src/main/java/com/fablecode/ui/conversation/ToolKind.java` 新增 `WRITE("ui.chat.tool.write")`，`ToolCallEntry.kindOf` 把 write / write_file 映射到 WRITE；新增 `ui.agent.status.writing` / `ui.chat.tool.write` / `ui.tools.summary.write`（`wrote N files`）。
- [x] 规格同步：`docs/UI_DESIGN.md` §6.1 / §6.3 状态短语清单。

## 2026-11-23 · 标题栏状态字样删除

- [x] 删除标题栏「Agent · 状态」字样：`app/src/main/java/com/fablecode/ui/shell/Workbench.java` `updateTitleBar` 会话项不再渲染 `pane.metaText()`（置空）；`SessionPane.metaText()` 随之移除。标题栏保留 dot 状态点 + session title，不再展示 `Agent · Ready` 类文案。
- [x] 规格同步：`docs/UI_DESIGN.md` 标题栏相关条目。

## 2026-11-23 · 底部思考文案改为 Thinking...

- [x] 思考阶段底部活动行文案：`app/src/main/java/com/fablecode/ui/shell/SessionPane.java` `stateText()` 的 `WORKING` 分支改用 `I18nKeys.UI_AGENT_STATUS_THINKING`（`Thinking...`），不再用 `Working...`；底部活动行与 Agent 活动同源（`setAgentActivity` → `stateText` → `conversation.setActivity`），不存在第二份文案。
- [x] 清理失效 key：删除 `I18nKeys.UI_CHAT_ACTIVITY_WORKING` 与两份 properties 的 `ui.chat.activity.working`；`ConversationActivityTest` / `SessionChromeStatusTest` 断言改用 thinking key。
- [x] 原型 / 规格同步：`design/prototype/js/design-01-conversation.js` 的 `thinking` 标签改为 `Thinking...`；`docs/UI_DESIGN.md` 底部活动行条目同步。
- [x] 验证：`ConversationActivityTest` 18 项、`SessionChromeStatusTest` 2 项通过；`check-i18n.ps1`、`node --check` 通过；新增离屏场景 `activity-thinking`（`Workbench.SceneSpec` + `scripts/preview-ui.ps1`），截图 `target/smoke/thinking-20261123/thinking-100/125/150.png` 确认底部为 `Thinking...`。

## 2026-11-23 · 底部状态细分（方案 1）

- [x] 流式阶段细分：`app/src/main/java/com/fablecode/ui/shell/SessionController.java` 新增 `StreamPhase`（NONE / THOUGHT / TEXT）与 `workingPhrase(...)`；发送时 `Waiting...`、推理段 `Thinking...`、正文段 `Responding...`，按段切换而非逐 chunk，避免抖动；`resetToolModel()` 重置阶段。
- [x] `SessionPane.stateText()` 的 `WORKING` 分支改为尊重传入短语，无短语才回落 `Thinking...`（零枚举改动）。
- [x] 工具类别补全：`toolStatusText` 增加 `SEARCH → Searching...`、`SUBAGENT → Running subagent...`；新增 i18n `ui.agent.status.waiting / responding / searching / subagent`（中英两份）。
- [x] 死 key 清理：删除 `I18nKeys.UI_SESSION_WORKING` 与两份 properties 的 `ui.session.working`。
- [x] 测试：新增 `app/src/test/java/com/fablecode/ui/shell/SessionActivityPhaseTest.java`（阶段映射 / WORKING 短语渲染 / 8 类工具短语）；`ConversationActivityTest` 断言改为「行文案恒等于状态文案」。
- [x] 原型 / 规格：`design/prototype/js/design-01-conversation.js` 补 waiting / responding 标签；`docs/UI_DESIGN.md` 活动行条目改写为按流式阶段细分。
- [x] 验证：`SessionActivityPhaseTest` 3 项、`ConversationActivityTest` 18 项、`SessionChromeStatusTest` / `SessionToolMergeTest` / `ToolSummaryTest` / `ToolCallEntryTest` / `SessionRestoreStateTest` 全通过；`check-i18n.ps1`、`node --check` 通过；离屏 `target/smoke/activity-phases-20261123/waiting-100.png`、`responding-100.png`。
- [x] 死 key 批量清理：删除 `I18nKeys` 中 109 个无引用常量（98 + 边界精确匹配后追加 11）及中英两份 properties 对应行；常量 491 → 382，properties key 两侧各 380 且完全一致；复扫死 key = 0、孤儿 key = 0、常量指向缺失 key = 0。扫描脚本用边界匹配，避免 `ui.chat.copy` 被 `ui.chat.copied` 之类前缀掩护而漏判。
- [ ] 真窗口走查：真实回合里 Waiting → Thinking → Responding → 工具短语的切换节奏与防抖效果。

## 2026-11-23 · 工具汇总与底部短语

- [x] 总行去掉运行后缀：`app/src/main/java/com/fablecode/ui/conversation/ToolSummary.java` 运行中只输出分类计数；排队且无运行工具时保留 `Queued`，失败 / 取消计数不变。
- [x] 底部短语收敛：`ui.agent.status.running_command` 改为 `Running...`（`app/src/main/resources/i18n/messages_en.properties` / `messages.properties`），标题栏与底部活动行共用。
- [x] 原型 / 规格同步：`design/prototype/js/design-00-core.js`、`design-01-conversation.js`、`docs/UI_DESIGN.md` §6.1 / §6.2 / §6.3。
- [x] 测试：`ToolSummaryTest` / `ConversationActivityTest` 更新运行态断言；`SessionChromeStatusTest` 改用 i18n key。
- [x] 验证：全量排除 `OpenCodeAcpLiveTest` 后 304 项 / 0 失败 / 0 错误 / 0 跳过；`check-i18n.ps1`、`node --check` 通过；离屏 `target/smoke/summary-status-20261123/running-100/125/150.png`。
- [ ] 真窗口人工走查（100 / 125 / 150）、浅色主题。

## 2026-11-23 · 静止工具行被流光染色

- [x] 根因与修复：`fableui/src/main/java/com/fableui/ui/components/FTextShimmer.java` —— `layoutX` 监听仅在 `timeline` RUNNING 时重画，未激活的完成 / 排队行不再被写入某一帧渐变；unified 分支在锁基色前对每个可见目标记录各自 CSS 文字色，`restoreOriginals()` 逐目标还原（HB-058）。
- [x] 回归：`fableui/src/test/java/com/fableui/ui/components/FTextShimmerTest.java` 新增 `inactiveUnifiedShimmerNeverTintsOnLayout` / `stoppingShimmerRestoresEveryTarget`（该类 6 项通过）。
- [x] 验证：全量排除 `OpenCodeAcpLiveTest` 后 304 项 / 0 失败 / 0 错误 / 0 跳过；离屏图 `target/smoke/shimmer-fix-20261123/probe-groups-100/125/150.png` 与 `after-running-100.png`。
- [ ] 真窗口人工悬停 / 完成态走查（100 / 125 / 150 三档）与浅色主题。

## 2026-11-23 · 输入器剪贴板图片附件

- [x] ACP 能力探测：`AcpInitializeResult.supportsImagePrompt()` 读 `promptCapabilities.image`；服务在 Started / Models 时把能力同步到 `SessionPane`，不支持时忽略粘贴并给 i18n 提示（不新增事件，避免打乱现有事件序列）。实测本机 opencode v2.3.2 返回 `image=true`。
- [x] 剪贴板：`Ctrl/Cmd+V` 有图片则拦截，图片优先、不粘同剪贴板文本；缩放长边 ≤2048，PNG 优先、超 2MB 退 JPEG，单条 ≤4 张（不引入 `javafx-swing`）。
- [x] 发送：文本为空但有图片仍可发送；`AcpClient.prompt()` 构造 text + image ContentBlock，`data` 为 base64。
- [x] 展示 / 持久化：待发送缩略图可删除；已发送图片在用户消息正文之前；图片写 `data/attachments/`（内容摘要命名），会话快照只存引用，日志不记 base64。
- [x] 验证：`ClipboardImagesTest`、`AcpPromptImageTest`、`SessionPaneImagePasteTest`、`SessionTranscriptStoreAttachmentTest`；全量测试见当日 `.mem`。
- [x] 用户复测三项修正：剪贴板读取优先 AWT `imageFlavor`（截图工具 DIB 最可靠），JavaFX `Clipboard.getImage()` 作 fallback，避免缩略图发黑；缩略图删除按钮改 BARE 变体（同状态栏 Git 按钮，无边无底）；双击缩略图（待发送与历史消息）打开只读大图预览。缩略图尺寸 120×80 → **96×64**（输入器），历史消息的 160×100 保持不变。
- [x] 预览窗口可缩放：预览弹窗 `FxDialog.Size.WIDE` 改 `resizable(true)` + `contentFill(true)`，`FImagePreview` 按可用区域等比适应不放大超 100%；缩放由窗口层承担。
- [ ] 真窗口人工走查：真实截图粘贴、多图 / 超大图、无图片能力 Agent 的提示观感。
- [ ] 后续可选：ACP `resource` / `embeddedContext` 内嵌文件内容（当前只发 `resource_link`）。

## 2026-11-23 · macOS 试用 fat 包

- [x] 根 `pom.xml` 的 `pluginManagement` 增加 `maven-shade-plugin` 3.6.0；`app/pom.xml` 新增 `fat-jar` profile：`ServicesResourceTransformer` + `ManifestResourceTransformer`（`com.fablecode.App`），过滤 `module-info.class` / 签名文件，`-Dfat.jar.name` 控制产物名，`-Djavafx.platform` 选择原生库。
- [x] 交叉打包：`fablecode-0.1.0-mac-arm64.jar` / `fablecode-0.1.0-mac-x64.jar`（各约 12.3 MB，内含 JavaFX `.dylib`）；`dist/FableCode-mac-0.1.0/` 附 `README-mac.md`、`start-mac.command`、`acp.example.json`，压缩为 `dist/FableCode-mac-0.1.0.zip`。
- [x] 同配置 Windows fat 包真实启动验证通过（10 秒仍运行，`~/.fablecode` settings 正常；有 classpath JavaFX / native-access 警告但不影响启动）。
- [ ] Mac 真机走查：启动、EXTENDED 标题栏与红绿灯按钮、字体 / 中文回退、高 DPI；需目标机 JDK 25。
- [ ] 可选：在 Mac 上补 jpackage 安装器或内嵌精简 JRE，去掉「先装 JDK 25」的门槛。

## 2026-11-22 · 上下文计量 / 输入器加载态 / 浮层滚动

- [x] 设置 About 的 Language 行：`app/src/main/java/com/fablecode/ui/shell/SettingsPane.java` 改用 `FKeyValueList.add(...)`，值走 `f-key-value-value` / `text-secondary`；删除 `Read-only` 徽标与 `I18nKeys.UI_SETTINGS_ABOUT_READONLY` / 两份 properties 中的 `ui.settings.about.readonly`。
- [x] 会话头左留白：`app/src/main/resources/com/fablecode/ui/pages/conversation.css` `.fx-session-head` 左内边距 24→8；原型 `design/prototype/css/design-04-conversation.css` / `design-08-settings.css` 同步。
- [x] 上下文计量：`app/src/main/java/com/fablecode/acp/AcpSessionService.java` 解析 `usage_update` 并发布 `Event.Usage`；`SessionController` 回填 `SessionPane.setContextUsage(...)`；Send 左侧 14px 进度环 + `used / size`，≥80% warning，未上报隐藏，换 Agent 清空。
- [x] 输入器加载态：`SessionPane.setComposerLoading(boolean)` + `.fx-composer-loading` 一行文字，复用 `FTextShimmer`；Agent / 模型 / 权限 / 上下文整体收起，Send 禁用，`Event.Models` 或失败结束；`SessionController` 初始预加载 / 切换 Agent 开启。
- [x] 浮层高度与滚动：`fableui/src/main/java/com/fableui/ui/components/FPopover.java` 高度上限窗口 60%、内部 `FScrollPane`、首个标题固定 header、翻转 / 右缘对齐、勾选行与键盘高亮自动可见；`showAt(...)` 同样受限。
- [x] 短菜单误滚动：按内容真实宽度量 `body.prefHeight(width)` 并显式设置滚动层尺寸，短内容留 1px 余量；回归 `fableui/src/test/java/com/fableui/ui/components/FPopoverOverflowTest.java` 新增 `shortMenusDoNotShowScrollBars`（HB-057）。
- [x] 预览场景：`model-long-list`（40 个模型 + 自动定位）与 `mode-picker`（短菜单无滚动条），`scripts/preview-ui.ps1` 对需要等一帧的场景传 `-Dfablecode.shot.wait`。
- [x] 文档：HANDOFF / UI_DESIGN / DESIGN / HARD-BUGS HB-057 / MEMORY / DOC-REVISIONS / 当日日志 / 本清单已同步。
- [x] 验证（最后一次性，收尾轮未重跑）：`fableui` 70 项 / 0 失败；`app` 290 项 / 0 失败 / 0 错误 / 0 跳过；`check-i18n.ps1`、`git diff --check` 通过；离屏图 `context-no-pending-crop.png` / `composer-loading.png` / `model-long-list-3.png` / `mode-picker.png`。
- [ ] 真窗口人工走查：模型 / 模式浮层的滚轮、键盘导航、滚动条显隐，以及光标在浮层外时的关闭行为。
- [ ] 100% / 125% / 150% 三档缩放下的浮层高度与滚动条。
- [ ] 浅色主题校准（本轮仅暗色离屏证据）。
- [ ] 真实 OpenCode 的 `usage_update` 时机（是否首回合结束才发）与超长模型列表的实际交互。

## 2026-11-20 · 会话列表并行打开 + 流光统一

- [x] 打开会话不再被「其它页签在跑」挡住：`app/src/main/java/com/fablecode/ui/shell/Workbench.java` 新增 `sameSession(...)`，`sessionsView.setOnOpen` 只拦「当前页正在恢复 / 发送同一个会话」。
- [x] 切工作区不再杀掉在跑的回合：`Workbench.switchWorkspace` 去掉 `tabBar.closeAll()`，改为逐个 `SessionController.rebind(next)`；`sessionTabs` 为空时才补开空会话。
- [x] 换工作区只换目录：`app/src/main/java/com/fablecode/ui/shell/SessionController.java` 新增 `rebind(Path)` / `sessionId()`；`app/src/main/java/com/fablecode/acp/AcpSessionService.java` 的 `cwd` 改 `volatile` 并加 `rebind(Path)`，不动连接与 worker。
- [x] 流光统一基色：`fableui/src/main/java/com/fableui/ui/components/FTextShimmer.java` 新增 `unifiedBase` + `unifiedStops(...)`，unified 模式所有目标共用同一组 Stop；跨度只算到最后一个可见目标，隐藏目标不染色；`layoutX` 变化立即重算。
- [x] 名称 / 参数 / 命令原文同一条光带：`fableui/src/main/java/com/fableui/ui/components/FStatusRow.java` 改 `FTextShimmer.unified(name, argument, hint)`。
- [x] 回归：`fableui/src/test/java/com/fableui/ui/components/FTextShimmerTest.java`（补 Stop / 跨度 / 高光断言 + `hiddenTargetDoesNotStretchUnifiedBand`）、新增 `app/src/test/java/com/fablecode/ui/shell/WorkbenchWorkspaceSwitchTest.java`。
- [x] 验证与文档：`mvn -o -q test '-Dtest=!OpenCodeAcpLiveTest'` 聚合 **350 项 / 0 失败 / 0 错误 / 0 跳过**；`check-i18n.ps1` EXIT=0；`preview-ui.ps1 -Scenario running/standard` 离屏出图已目视确认；HANDOFF / MEMORY / DOC-REVISIONS / 当日日志已同步。
- [x] 启动脚本兼容：`scripts/*.ps1` 统一补 UTF-8 BOM（PowerShell 5.1 按 GBK 解析中文报 `Unexpected token`）；`run-app` / `run-ui` / `preview-ui` 排除本地仓库旧 `fableui` jar，改挂 `fableui\target\classes`。
- [ ] 真窗口人工走查：一边跑 Agent 一边双击打开另一个会话，确认当前回合不中断、页签可并行。
- [ ] 真窗口人工走查：切换工作区时正在跑的回合是否真的跑完（本次只保证不解绑控制器，未在真实 Agent 上验证）。
- [ ] 浅色主题下工具行光带观感（统一基色来自 name 的 `text-primary`，浅色主题下比原先按各自基色更亮一档）。

## 2026-11-19 · 会话详情视觉微调

- [x] 标题 INFO 图标放大：`app/src/main/java/com/fablecode/ui/shell/SessionPane.java` `rebuildDetails` 的 `LucideIcon.create(..., INFO, 12, ...)` → 14（12px 有效描边 0.875px 亚像素发虚，14px 约 1.02px）；沿用同文件 `SETTINGS, 14` 浮层图标惯例。
- [x] 详情键值间距统一：`SessionPane.detailsRow` 删 `keyLabel.setMinWidth(92)`、`FFlex.row().gap(10)` → `gap(8)`，值紧贴标签、各行间距一致；键 / 值样式类与 grow 不变。
- [x] 原型同步：`design/prototype/css/design-07-modal.css` 加 `.session-details-pop .kv{gap:8px}` / `.session-details-pop .kv .k{width:auto}`，通用 `.kv .k{width:92px}` 保留给其它 KV 列表；其余原型文件未改。
- [x] 验证与文档：`mvn -o -q test '-Dtest=!OpenCodeAcpLiveTest'` EXIT=0，聚合（排除 live）**348 项 / 0 失败 / 0 错误 / 0 跳过**；`check-i18n.ps1`、`git diff --check` 通过；HANDOFF / UI_DESIGN / MEMORY / DOC-REVISIONS / 当日日志已同步。浮层在 `-Dfablecode.shot` 不渲染，未新增截图。
- [ ] 真窗口 / 人工交互走查：浮层标题图标清晰度与详情行间距。

## 2026-11-19 · 四处 UI 对齐与动效修复

- [x] 详情浮层标题：`fableui/src/main/java/com/fableui/ui/components/FPopover.java` 新增 `addTitle(String,Node)` 重载；`app/src/main/java/com/fablecode/ui/shell/SessionPane.java` `rebuildDetails` 加 INFO 图标；`fableui/src/main/resources/com/fableui/ui/theme/base.css` `.f-popover-title-row` 与 `app/src/main/resources/com/fablecode/ui/pages/conversation.css` `.fx-session-details-title-icon`；`fableui/src/test/java/com/fableui/ui/components/FPopoverActiveItemTest.java` 覆盖。
- [x] 工具行箭头槽：`fableui/src/main/java/com/fableui/ui/components/FStatusRow.java` 新增 `arrowSlot(boolean)` / `syncArrowSlot()` 预留 14px 空槽，空槽不画 chevron；`app/src/main/java/com/fablecode/ui/conversation/ToolGroupView.java` `buildRow` 链 `.arrowSlot(true)`；`app/src/test/java/com/fablecode/ui/conversation/ToolGroupViewTest.java` 新增 `rowsReserveArrowSlotWithoutDetail`。注意 `IconPaths.create` 把 `.f-status-row-arrow` 加在内层 `Path`、显隐在外层 `Pane`，断言查外层视口。
- [x] 等待审批 loader 旋转：`SessionPane.java` `updateComposerPresentation()` 传 `animated = active`；`app/src/main/java/com/fablecode/ui/conversation/ConversationView.java` 注释同步；`app/src/test/java/com/fablecode/ui/conversation/ConversationActivityTest.java:165` 改 `assertTrue`。
- [x] 工具行连续扫光：`fableui/src/main/java/com/fableui/ui/components/FTextShimmer.java` 新增 `unified(...)` 与包内钩子 `gradientStart(int)`，`FStatusRow.java` 改用 `unified(name, argument)`；`fableui/src/test/java/com/fableui/ui/components/FTextShimmerTest.java` 新增 `unifiedGradientSharesOneCoordinateSpace`；单目标（汇总行）不变。
- [x] 验证与文档：`mvn -o -q test '-Dtest=!OpenCodeAcpLiveTest'` EXIT=0，排除 live 后 **348 项 / 0 失败 / 0 错误 / 0 跳过**；`check-i18n.ps1`、`preview-ui.ps1` 四张离屏截图、`git diff --check` 均通过；HANDOFF / UI_DESIGN / AUDIT 补记 / MEMORY / DOC-REVISIONS / 当日日志已同步。
- [ ] 真窗口 / 人工交互走查：活动行旋转、浮层标题对齐、箭头槽观感、扫光连续性。
- [ ] 真实高 DPI 显示器验证（离屏截图是 snapshot scale）。
- [ ] 浅色主题校准（本轮仅暗色离屏证据）。

## 2026-11-19 · 恢复收尾轮：活动行浮层 + ACP 通知日志聚合

- [x] 活动行浮层：`ConversationView.java` 新增 `activityOverlay`（底部居中、限宽 840），冻结期 `setActivity` / `detachThread` / `attachThread` 让 Connecting 行落在视口底部、动画启停认浮层父节点；`conversation.css` 加 `.fx-conversation-activity-overlay`。
- [x] restore 顺序：`SessionController.java` 先 `setItems` + `beginHistoryReplay()` 再切状态，恢复首帧不把 Connecting 挂到未重建的消息列顶部。
- [x] 通知聚合：新增 `NotificationLogAggregator.java`（按方法 1 秒窗口聚合 count），`AcpConnection.java` 读线程 `record` + `flush`（响应 / 退出结算）。
- [x] 回归：`NotificationLogAggregatorTest` 5 项 + 全量排除 live 后 345 项 / 0 失败；代码与测试在 `59baec2` / `45bea2a`，本轮补文档 + HB-054。
- [ ] 真窗口人工走查：恢复瞬间 Connecting 位置 / 圆圈旋转；日志量下降定量对比。

## 2026-11-19 · JDK 25 AOT 缓存接入便携版

- [x] 打包脚本：`scripts/package-portable.ps1` 末尾用本轮 runtime + cfg classpath 离屏训练生成 `FableCode.aot`（45.3 MB），并把 AOT 选项写进 `FableCode.cfg`；`-NoAot` 可关，缓存每次打包重生成。
- [x] 兜底断言：打包时用 exe 离屏启动，`-Xlog:aot` 必须报告 `Using AOT-linked classes: true`，否则打包失败。
- [x] 验证：`-Clean` 重打包成功，产物 106.9 MB；启动中位数 4045 → 2654 ms（约 34%）；测试 345 项通过；HANDOFF / 当日记忆已同步。
- [ ] 后续：真窗口冷启动人工计时；恢复 / 权限往返路径的 AOT 类覆盖量化。

## 2026-11-19 · 恢复末尾再次卡死：抽屉日志 / stderr 洪泛（第三轮）

- [x] 日志闸门：`Workbench.java` 增加 `logUiVisible`（FX 线程写、日志线程只读）；Logs 抽屉收起或不在该页签时实时日志只进环形缓冲，不再逐条排 `Platform.runLater`。
- [x] 打开时重建：`Workbench.refreshLogRows()` 在打开 Logs 时按环形缓冲整表重建一次；预览 fixture 不参与重建。
- [x] 可见时节流：抽屉可见时 100ms 合并一次，队列只留最新 200 条，一批日志只做一次过滤与滚动。
- [x] stderr 闸门：`Workbench.onAgentStderr` 在 Output 抽屉收起或未建节点时只进 `pendingOutputLines`（上限 2000 行），打开时一次补齐并只滚动一次；`syncDrawerUi()` 统一处理两个页签的可见性切换。
- [x] 回归：`WorkbenchLogStreamTest` 两条 + 既有 `WorkbenchLogFilterTest` / `WorkbenchLogLayoutTest`；全量排除 live 后 340 项 / 0 失败。
- [ ] 真窗口人工走查：长会话恢复的滚动、恢复期输入排队、恢复失败提示、Working/Ready 状态、恢复末尾是否仍有停顿（沙箱无本地快照 / OpenCode 环境）。

## 2026-11-19 · 恢复会话滚动与后半段卡死（第二轮）

- [x] 渲染冻结：`ConversationView.java` 渐进渲染期间 `managed=false + visible=false`；批次由 `AnimationTimer` 每帧一批（8ms + 24 行预算），完成后一次恢复并 `stickToBottomNow()` 停在底部。
- [x] 收尾解耦：`SessionController.java` 本地快照渲染完成即结束恢复态；`HistoryLoaded` 在本地历史路径不再 `finish()` 重建，消除内容可见后的卡死。
- [x] 焦点回滚：恢复收尾调用 `SessionPane.focusInput()`，阻止 `Scene.focusInitial` 把焦点交给历史节点、ScrollPane 随后滚到顶部（恢复末尾"跳来跳去"的真正来源）。
- [x] Working 误报：`SessionController.onEvent(Started)` 仅在 `sending` 为 true 时切 Thinking 并记录活动，握手晚于本地渲染时保持 Ready。
- [x] 恢复期发送排队：`AcpSessionService.java` 新增 `Round.restore`，`finishRound` 不提前释放恢复回合，`markWorkerDone` 启动排队提示词；失败撤销排队并保留目标会话。
- [x] 回归与证据：`ConversationHistoryReplayTest` / `SessionRestoreStateTest` / `AcpSessionServiceTest` 新增用例；探针 233 条最大停顿 417 → 约 110 ms，1500 条 1990 → 约 92 ms，含 578 个工具行约 111 ms；全量排除 live 后 338 项 / 0 失败。
- 真窗口走查已并入上方第三轮条目。

## 2026-11-19 · 长历史会话恢复卡顿优化

- [x] 回放批处理：`ConversationView.beginHistoryReplay()` 期间只累积正文 / 工具快照；`SessionController` 跳过逐事件节点、工具行、滚底与活动状态刷新。
- [x] 渐进渲染：`HistoryLoaded` 后按 8ms 预算分批挂节点，批次之间不主动 `applyCss + layout`，全部完成后一次性滚底；连接活动行在渲染期间保持旋转。
- [x] 本地优先：新增 `SessionTranscriptStore`，快照写入 `data/sessions/<sha256>.json`，恢复时先展示本地历史，ACP `session/load` 只恢复连接；无快照时回放后补写。
- [x] 第二轮停顿定位：FX 单脉冲按 256 条排空事件实测 336 ms；改为 6ms 时间预算；快照 JSON 解析移出 FX 线程；本地命中后回放事件在入队处丢弃。
- [x] 工具合并降本：`ToolActivity` 按调用缓存、`toolCallId → 工具段` 建索引、非编辑工具跳过同路径合并探测；`WorkbenchRestoreProbe` ACP 路径最大停顿 485 → 202 ms。
- [x] 历史时间：本地快照保存用户消息与 Agent 首分片已有的 `HH:mm`，恢复后继续显示；ACP 回放无 time/date 时仍留空，不伪造。
- [x] 证据与回归：`HistoryRestoreBenchProbe` 3541 ms → 378 ms；新增 `SessionTranscriptStoreTest`；定向 32 项通过。
- [ ] 真窗口人工走查：长会话恢复后的滚动、页签切换与工具段展开。

## 2026-11-19 · 先修复模式条目描述换行，再确认移除

- [x] `fableui/src/main/java/com/fableui/ui/components/PopoverItem.java` 移除固定侧边扣宽，采用 Button + FFlex.row + 换行 Label，声明水平内容偏向；`PopoverItemDescriptionTest.java` 验证无图标、可选侧边内容与 180 / 240 / 336px 宽度，完整高度及不重叠。
- [x] `SessionPane.java`、i18n 与 HTML 原型恢复浮层通用脚注，保留每项描述与已移除的条目图标状态；全量排除 live 后 328 项通过，i18n / diff 检查通过，三档缩放离屏 hover 图在 `target/smoke/mode-wrap-20261119/after/`。
- [x] 用户确认换行效果后移除每个 item 的描述；保留 popover 底部通用文案。模式选择回归确认列表仅含标题 / 勾选和脚注。

## 2026-11-19 · Chat 输入框下方模式列表对应 Agent（第十二轮）

- [x] 首次截图追改：`SessionPane.java` 及调用方统一 mode 命名，删除条目图标与旧档位样式 / i18n；原型与 `scripts/preview-ui.ps1` 改用 `mode-build` / `mode-plan`。此前误删的通用脚注已在后续换行修复中恢复；首轮定向 3 项与离屏图证据保留在 `target/smoke/mode-cleanup-20261119/`。
- [x] 按用户澄清收口到输入器下方的选择器；取消原固定四档与 `PermissionPolicy` 映射：`app/src/main/java/com/fablecode/ui/shell/SessionPane.java`、`SessionController.java`。默认客户端 ASK，选择真实 Agent 模式才发送 RPC。
- [x] 模式数据与切换：`app/src/main/java/com/fablecode/acp/AcpModeState.java`、`AcpClient.java`、`AcpSessionService.java` 优先 configOptions，兼容 legacy modes；新建 / 历史加载 / 通知更新同步列表与当前值，失败回填，通知优先于旧响应。
- [x] 原型 / 预览同步：`design/ui-prototype.html`、`design/prototype/js/design-06-agent-picker.js`、`app/src/main/java/com/fablecode/ui/shell/PreviewFixtures.java` 仅用 Build / Plan 示例，生产不注入 fixture。
- [x] 回归：`AcpModeStateTest.java`、`AcpSessionServiceTest.java`、`SessionModePickerTest.java` 覆盖任意 ID / 名称、两种切换 RPC、通知优先、失败、历史回填、菜单点击与禁用 / 隐藏。全量排除 live 后 326 项 / 0 失败，i18n 扫描通过。
- [x] 真实 OpenCode：`OpenCodeAcpLiveTest.initializesAndCreatesSession` 握手 + 建会话 + Build → Plan → Build 通过，不发送提示词；证据 `app/target/test-logs/acp-live/session-modes.json`。离屏 100% / 125% / 150% hover、Build 与生产空态图在 `target/smoke/modes-20261119/`。
- [ ] 后续：真窗口人工交互走查、浅色主题；本轮未验证模型提示词 / 工具权限往返。

历史的 `session/list_permissions` / `session/clear_permission` 是 Chump 扩展，官方 ACP v2 schema 未定义，撤销误记的标准协议待办。本轮不升级 ACP v2、不实现 sticky 清单。

## 2026-11-18 · Fetch 工具分类（第十一轮）

- [x] 枚举与映射：`app/src/main/java/com/fablecode/ui/conversation/ToolKind.java` 新增 `FETCH`；`app/src/main/java/com/fablecode/ui/shell/ToolCallEntry.java` 映射协议 kind `fetch` 与明确 name `webfetch` / `fetch` / `fetch_url` / `web_fetch`。
- [x] 汇总与状态：`ToolSummary` 输出 `fetched N resources`；`SessionController.toolStatusText` 对 FETCH 返回 `Fetching resource`。
- [x] 文案：`I18nKeys` 新增 `UI_CHAT_TOOL_FETCH` / `UI_TOOLS_SUMMARY_FETCH` / `UI_AGENT_STATUS_FETCHING`，两份 `messages*.properties` 同步。
- [x] 原型同步：`design/prototype/js/design-01-conversation.js` 的 `toolGroupCounts` 增加 Fetch 计数项。
- [x] 测试：`ToolCallEntryTest` 覆盖协议 `fetch` 与迟到 `webfetch`；`ToolSummaryTest` 覆盖 `fetched 1 resource`；`SessionToolMergeTest` 覆盖 FETCH 不参与编辑合并。
- [x] 验证：目标 28 项 / 0 失败；全量排除 `OpenCodeAcpLiveTest` 后 316 项 / 0 失败；`mvn -o -DskipTests package` 成功；`check-i18n.ps1` 通过。
- [ ] 后续：真实 OpenCode `webfetch` 回合回放；真窗口人工走查。

## 2026-11-18 · 工具行去重与汇总文案（第十轮）

- [x] 汇总后缀改为 `Running`：`app/src/main/java/com/fablecode/ui/conversation/ToolSummary.java` 固定用 `UI_CHAT_TOOL_STATUS_RUNNING`，不再复用 `Running command` / `Editing file` / `Reading file`。
- [x] 空容器不渲染：`app/src/main/java/com/fablecode/acp/AcpSessionService.java` 新增 `isEmptyContainer`，`rawInput` / `rawOutput` 为 `{}` / `[]` 时参数与详情留空。
- [x] 同文件连续编辑合并：`app/src/main/java/com/fablecode/ui/shell/SessionController.java` 新增 `toolAliases` / `canonicalToolId` / `mergeTargetIndex`；同组同路径编辑复用一行，失败 / 取消行不吸收，跨组不合并。
- [x] 合并行耗时重置：`app/src/main/java/com/fablecode/ui/shell/ToolCallEntry.java` 的 `reopen()` 在重新运行时重置起止时间。
- [x] 原型同步：`design/prototype/js/design-01-conversation.js` 汇总行固定 `Running`。
- [x] 验证：目标 51 项 / 0 失败；全量排除 `OpenCodeAcpLiveTest` 后 315 项 / 0 失败；`check-i18n.ps1` 通过；离屏 `target/smoke/r10-running.png` 正常。
- [ ] 后续：真窗口人工走查；在有 OpenCode 环境时复验 `OpenCodeAcpLiveTest`。

## 2026-11-18 · exe 默认读取 ~/.fablecode（第九轮）

- [x] 定位根因：`scripts/package-portable.ps1` 无条件注入 `--java-options -Dfablecode.home=$ROOTDIR`，覆盖了 `AppPaths.appRoot()` 的默认 `user.home/.fablecode`。
- [x] 修正打包脚本：默认不写 `fablecode.home`；新增 `-ImageLocalData` 开关，仅显式要求数据随映像时才注入 `$ROOTDIR`。
- [x] 同步文档：`README.md`、`docs/DESIGN.md`、`docs/UI_DESIGN.md`、`docs/RELEASE-0.1.0.md`、`docs/HANDOFF.md`。
- [x] 重新打包并验证：`dist/FableCode/app/FableCode.cfg` 无 `fablecode.home`；离屏启动 exe 后日志与 `acp.json` 均来自 `~/.fablecode`，映像根目录未创建 `acp/`、`data/`；退出码 0。
- [ ] 后续：真窗口人工走查；确认旧 `target/dist-backup-20261118-154143/FableCode/` 是否可删除。

## 2026-11-18 · 页签状态点移除（第八轮）

- [x] 移除页签状态点 API：`fableui/src/main/java/com/fableui/ui/components/FTabItem.java` 删除 `Status` 枚举、`status` 属性与 `statusProperty` / `status()` / `status(...)`。
- [x] 移除页签圆点渲染：`fableui/src/main/java/com/fableui/ui/components/FTabBar.java` 删除 `dot` 节点、呼吸动画、状态监听与 `updateStatus()`，页签只保留图标 + 标题 + 关闭。
- [x] 清理样式与 app 调用：`fableui/src/main/resources/com/fableui/ui/theme/base.css` 删除 `.f-tab-dot*`；`Workbench.openFileTab` 不再设置 `Status.MOD`。
- [x] 原型同步：`design/prototype/js/design-04-tabs.js` 删除 `tabDot()`，`design-03-shell.css` 删除 `.tab-dot*` 与 `@keyframes tabpulse`。
- [x] 验证：`WorkbenchGitChromeTest` 9 项 / 0 失败；全量排除 `OpenCodeAcpLiveTest` 后 308 项 / 0 失败；离屏 `target/smoke/r8-no-tab-dot.png` 确认无圆点。
- [ ] 后续：真窗口人工走查。

## 2026-11-18 · 文件页头部移除与状态栏路径恢复（第七轮）

- [x] 删除文件页顶部 `file-crumb` 栏：`app/src/main/java/com/fablecode/ui/shell/FilePane.java` 只保留 `CodeLinesView` / `FScrollPane`，移除面包屑、文件图标、Modified 徽标、语言编码与头部 Copy path；`absolutePath()` 改为 public。
- [x] 状态栏恢复文件路径：`app/src/main/java/com/fablecode/ui/shell/Workbench.java` 的 `updateStatus()` 文件分支显示仓库内相对路径，修改时追加 ` · Modified`。
- [x] Copy path 改为状态栏无底无边按钮：`Workbench.initStatusBar()` 新增 `.fx-status-copy`（`FButton.Variant.BARE` + `.fx-status-btn`），仅文件页签可见，动作复制当前绝对路径。
- [x] 清理样式与文案：`app/src/main/resources/com/fablecode/ui/pages/file.css` 删除 crumb / copy 规则；删除 `I18nKeys.UI_FILE_META` 与 `ui.file.meta`。
- [x] 原型同步：`design/ui-prototype.html`、`design/prototype/css/design-03-shell.css`、`design/prototype/js/design-04-tabs.js` 删除文件页头部，Copy path 移入状态栏。
- [x] 验证：`WorkbenchGitChromeTest` 8 项 / 0 失败；全量排除 `OpenCodeAcpLiveTest` 后 307 项 / 0 失败；`mvn -o -DskipTests package` 成功；`check-i18n.ps1` 通过；离屏 100% / 125% / 150% 与 Copy path hover / pressed 图正常。
- [ ] 后续：真窗口人工走查；在有 OpenCode 环境时复验 `OpenCodeAcpLiveTest`。

## 2026-11-18 · Git 状态色 / 页签颜色 / Git 面板交互 / 状态栏路径

- [x] 文件树 hover / 选中不再改掉 Git 状态色：`app/src/main/resources/com/fablecode/ui/components/components.css` 把选择器提到 `.f-tree-row.f-tree-row-git-* .f-tree-name`（JavaFX 的 `:selected` 参与特异性，原来的 2 段选择器会被 3 段的选中规则压掉）。
- [x] 底部状态栏不再拼文件路径：`Workbench.updateStatus()` 的文件页签分支只写 `STATUS_READY`。（同日第七轮撤销，恢复路径显示）
- [x] 右侧 Git 面板文件行可交互：`app/src/main/java/com/fablecode/ui/shell/GitPanelView.java` 单击选中、双击 / Enter 打开、方向键移焦点、快照重建后恢复选中；`panels.css` 给 hover / selected 底色；`Workbench.initPanels` 接 `setOnOpen(this::openFileTab)` 并在 `activateTab` 同步 `select(path)`。
- [x] 文件页签标题按 Git 状态着色：`FTabItem.labelStyleClass` + `FTabBar.TabView.updateLabelStyle`，app 侧 `Workbench.gitMarks / applyGitMarks / tabGitStyle` 映射 `fx-tab-git-{m,a,d,u}`，`panels.css` 定义颜色。
- [x] 回归测试：`app/src/test/java/com/fablecode/ui/shell/WorkbenchGitChromeTest.java` 新增 4 项（树状态色抗 hover / selected、Git 行 hover + 单击选中 + 双击打开、页签与树同色、文件页签状态栏为 Ready），目标用例 7 项 / 0 失败；全量 61 类 / 311 项 / 0 失败 / 4 跳过。
- [x] POM 版本收敛（同日另一条）：根 POM 为版本真源，`fableui/pom.xml` / `app/pom.xml` 删掉 JavaFX / Jackson / JUnit 的 `<version>`，保留直接依赖声明。
- [x] `scripts/preview-ui.ps1` 新增 `-Force`（透传 `-Dfablecode.shot.force`），已出 `target/smoke/r6-tree-hover.png` / `r6-tree-selected.png` / `r6-git-hover.png` / `r6-git-selected.png` / `r6-tabs.png`（1280×820）。
- [ ] 后续：真窗口 hover 与 125% / 150% 人工走查；本机 maven 偶发在 BUILD SUCCESS 后返回 1，`preview-ui.ps1` 的退出码守卫会提前结束，需判断是否改成检查 classpath 文件 / 解析构建结果。

## 2026-11-18 · FWrapRow + FGrid + 第二批 HBox / VBox 迁移

- [x] 新增 `fableui/src/main/java/com/fableui/ui/layout/FWrapRow.java`：按可用宽度断行、行内 grow / shrink、`gap` / `lineGap`、行内 justify / align / alignSelf、行高取最高子节点；CSS `-fx-spacing` / `-fx-line-spacing`。
- [x] 新增 `fableui/src/main/java/com/fableui/ui/layout/FGrid.java`：固定列数、`columnWeights`、`-fx-hgap` / `-fx-vgap`、跨行 / 跨列、行高自动、单元格 `Pos` 对齐与 fillWidth / fillHeight。
- [x] 抽出包内 `FlexMath`：夹取、按权重分配、交叉轴偏移；`FFlex` / `FWrapRow` / `FGrid` 共用。
- [x] 第二批迁移：`FErrorBlock` 动作行、`FMessageBody` 列表行、`ConversationView` 活动行、`SessionsPanelView` 元信息行、`WorkspacePanelView` 分支条 / 搜索行 / 分支项、`AgentEditDialog` 命令 / 启用 / 环境变量行与 ID+名称两列表单、`SessionPane` 状态组 / 芯片 / 详情行、`Workbench` 空态动作 / 分支对比 / 日志工具条 / 日志行、`SettingsPane` 工具栏 / 检查结果 / 只读横幅 / 轮转 / 间隔 / 语言 / 页脚 / 配置行 / 预览表单、`FilePane` 面包屑路径。
- [x] 保留例外：`FMessage` 头部（基线对齐）、`FFileTree` 行（树键盘 / 横向滚动）、`FDrawer.tools()`（公共 API 返回 HBox）、`CodeLinesView` 行（虚拟化）；其余 VBox 为组件根或简单垂直堆叠，继续用 VBox。
- [x] 验证：`fableui` 60 项（FFlex 17 + FWrapRow 9 + FGrid 9 + 其它 25）、应用 242 项（排除 live）/ 0 失败；`standard` / `git` 1280×820 与基线 **0 diff**；`settings-invalid` 弹窗 ID / 名称两列并排，125% 正常；`check-i18n.ps1` 通过。
- [ ] 后续：真窗口与 125% / 150% 人工交互走查；把剩余简单 VBox 是否迁移到 FFlex.column 作为样式统一议题再评估。

## 2026-11-18 · FableUI FFlex 弹性布局 + FableCode 迁移

- [x] 新增 `fableui/src/main/java/com/fableui/ui/layout/FFlex.java`：row / column、gap、grow / shrink 权重、justify / align、`-fx-spacing` CSS、`spacer()`。
- [x] 新增 `fableui/src/main/java/com/fableui/ui/layout/package-info.java`；公共 API 中文 javadoc，明确非目标（不实现完整 CSS Flexbox）。
- [x] 新增 `fableui/src/test/java/com/fableui/ui/layout/FFlexTest.java` 17 项：pref / min、grow / shrink、max 夹取、justify / align、CSS spacing、spacer、重复布局稳定、换行文本测高、与 HBox / VBox 几何等价（含交叉轴溢出）。
- [x] FableCode 迁移：`Workbench` 主布局与标题栏、`SessionPane` 状态头 / 输入器、`GitPanelView` 顶栏 / 分组 / 文件行、`ApprovalView` 头部 / 正文 / 底部、`SettingsPane` 设置行、`FilePane` 面包屑、`FCodeBlock` 头部、`FDrawer` 头部。
- [x] 删除迁移节点在页面 CSS 中的 `-fx-spacing` / `-fx-alignment`，保持单一来源（Java）。
- [x] 验证：`mvn -o test`（排除 live）**242 项 / 0 失败**；`standard` / `git` 1280×820 与基线**逐像素一致（0 diff）**；125% / 150% 出图正常。
- [x] 后续：`FWrapRow`（P2）、`FGrid`（P4）、其余 HBox / VBox 调用点按场景迁移（见本节上方「FWrapRow + FGrid + 第二批 HBox / VBox 迁移」）。

## 2026-11-18 · token 命名空间中性化（第三轮）

- [x] CSS token 前缀 `-fx-fablecode-*` → `-fx-fableui-*`（90 个 token，框架 554 处 + 应用 350 处引用）。
- [x] 内部探针样式类 `f-fablecode-color-probe` → `f-fableui-color-probe`（`fableui/src/main/java/com/fableui/ui/theme/FxThemeColors.java`）。
- [x] Java 字符串字面量同步：`FxThemeColors` 50 处、`FButton` 2、`FPopover` 1、`FTabBar` 1、`FIcon` 1、测试 6 处（含 `FButtonHeightTest` 的 `setStyle`）。
- [x] 框架文案去产品名：`FxLog` 兜底前缀 `[FableUI]`，`base.css` / `tokens.css` / `typography.css` / `theme-dark.css` 头注释、`FTitleBar` / `FxWindow` / `FxThemeColors` javadoc。
- [x] 保留应用侧命名：`fablecode.home` / `fablecode.project` / `fablecode.preview` / `fablecode.shot*` 与 `.fablecode` 数据目录属于 FableCode 产品，不改。
- [x] 验证：`mvn clean test` **272 项 / 0 失败 / 0 错误 / 4 跳过**；`check-i18n.ps1` 通过；离屏 `standard` / `git` 与改名前 **SHA256 逐字节一致**。
- [ ] P1 续：公开 API 收敛（`package-info.java`、`@internal` 标注返回的内部节点、javadoc）与 SemVer / changelog。

## 2026-11-18 · 组件归属收敛 + 包名中性化 + 主题模块合并（第二轮）

- [x] 应用专用组件下沉 `app`：`FCodeBlock` / `FMessage` / `FMessageBody` / `FErrorBlock` / `FDrawer` / `FFileTree` / `FileActions` / `FIcon` → `app/src/main/java/com/fablecode/ui/components/`。
- [x] 图标包整体下沉：`LucideIcon` / `FIconRegistry` / `SvgParser` / `SvgNodeBuilder` / `SvgSpec` / `UnsupportedSvgException` → `app/src/main/java/com/fablecode/ui/icon/`，`icons/` → `app/src/main/resources/icons/`。
- [x] 删除未使用组件：`FCallout` / `FColumnRow` / `FGroupHeader`（当时 0 引用）；`FieldMessageLine` 保留（`FField` 包内私有助手）。
- [x] 框架图标去依赖：`FButton` 删除 `iconOnly(String)`；`FTabBar` 关闭叉与 `FStatusRow` 箭头改用 `IconPaths` 本地绘制（`fableui/src/main/java/com/fableui/ui/components/IconPaths.java`）。
- [x] CSS 拆分：应用组件规则 → `app/src/main/resources/com/fablecode/ui/components/components.css`，`FxApp` 加载顺序 主题 → 组件 → 页面；图标默认着色层保留在框架 `base.css`（`fableui/src/main/resources/com/fableui/ui/theme/base.css`）。
- [x] 包名中性化：`com.fablecode.ui.*` → `com.fableui.ui.*`，主题资源路径 `/com/fableui/ui/theme/`；框架源码 0 处 `com.fablecode` 引用。
- [x] 删除 `fableui-theme` 模块：`theme/*.css` 并入 `fableui`，`pages/*.css` 与 `icons/` 并入 `app`；聚合只剩 `fableui` + `app`，便携版 `app\` 两个 jar。
- [x] 守卫拆分：`UiFrameworkBoundaryTest` 收紧为「框架不得出现任何 `com.fablecode` 引用」；新增 `app/src/test/java/com/fablecode/ui/AppCssGuardTest.java` 守应用侧 CSS，测试样式表统一走 `TestStylesheets`。
- [x] 验证：`mvn clean test` **272 项 / 0 失败 / 0 错误 / 4 跳过**；`check-i18n.ps1` 通过；离屏 `standard` / `git` 与基线逐像素比对仅页签关闭叉 40 像素亚像素 AA 差异；`package-portable.ps1 -Clean` 通过（61.5 MB、两个模块 jar）。
- [x] P1 续：token 前缀中性化（`-fx-fablecode-*` → `-fx-fableui-*`，第三轮完成，见上节）。
- [ ] P1 续：公开 API 收敛（`package-info.java`、`@internal` 标注返回的内部节点、javadoc）与 SemVer / changelog。

## 2026-11-18 · Maven 多模块拆分 P1（第一轮，形态已被上节取代）

- [x] 聚合 POM + 模块边界：`pom.xml`（`packaging=pom`，版本集中管理）。第一轮模块为 `fableui-theme` / `fableui` / `app`，第二轮已合并为 `fableui` + `app`。
- [x] `fableui/pom.xml`：框架模块（第一轮含 `icon`，第二轮已下沉）。
- [x] `app/pom.xml`：应用层，入口 + 服务包 + `ui.shell` / `ui.conversation` 与 `i18n/messages*.properties`；jar 输出 `app/target/fablecode-0.1.0.jar`。
- [x] 脚本改多模块：`run-app.ps1` / `run-ui.ps1` / `run-cli.ps1` / `preview-ui.ps1` 走 `-pl app -am`；`package-portable.ps1` 先 `install` 再 `copy-dependencies`；`check-i18n.ps1` 扫 app + fableui；`preview-ui.ps1` 新增 `-Shot` / `-Size` / `-Scale`。
- [x] 验证：`mvn clean test` **267 项 / 0 失败 / 0 错误 / 4 跳过**；离屏 `p1-standard.png` / `p1-git.png`；`package-portable.ps1 -Clean` 通过（61.5 MB）。
- [x] P1 续：包名中性化（第二轮完成，见上节）。
- [ ] P1 续：公开 API 收敛（`package-info.java`、`@internal` 标注返回的内部节点、javadoc）与 SemVer / changelog。

## 2026-11-17 · 组件与项目解耦 P0（框架边界）

- [x] 文案反转：`ui/core/FxStrings` + 六个组件 / 对话框改用 `FxStrings`，`FxApp` 注入 `I18n::get`（`fableui/src/main/java/com/fableui/ui/core/FxStrings.java`）。
- [x] 运行模式反转：`ui/core/FxTestMode`；`FxDialog` 删除 `SHOT_MODE`，`FxApp` 翻译 `-Dfablecode.shot`（`fableui/src/main/java/com/fableui/ui/core/FxTestMode.java`）。
- [x] 主题入口统一：`FxTheme.apply(Scene)` / `install(Scene, FxTheme)`，`FxWindow` 删除本地样式表清单（`fableui/src/main/java/com/fableui/ui/theme/FxTheme.java`）。
- [x] 样式归属：`theme/base.css` 删除 33 条 `.fx-*`，落到五个页面 CSS；`CssIntegrityTest` 增加「base.css 无 `.fx-*`」断言。
- [x] 边界守卫：`UiFrameworkBoundaryTest` 源码扫描框架包依赖与 `fablecode.*` 属性（`fableui/src/test/java/com/fableui/ui/testing/UiFrameworkBoundaryTest.java`）。
- [x] 测试基座：`FxTestHarness`（启动 / 线程 / 装主题场景），六个组件测试已迁移（`fableui/src/test/java/com/fableui/ui/testing/FxTestHarness.java`）。
- [x] 验证：全量 **267 项 / 0 失败 / 0 错误 / 4 跳过**；`check-i18n.ps1` 通过；离屏 `p0-git.png` / `p0-branch.png`。
- [x] P1：Maven 多模块拆分（`fableui` + `fableui-theme` + app）已完成（2026-11-18，见上节）。
- [ ] P1：公开 API 收敛（`package-info.java`、`@internal` 标注返回的内部节点、javadoc）与 SemVer / changelog。
- [ ] 真窗口与 125% / 150% 高 DPI 人工走查（本轮未做，沿用遗留）。

## 2026-11-16 · 配置与日志默认落到 ~/.fablecode、移除内置 Agent 模板

- [x] `runtime/AppPaths`：默认根目录 `user.home/.fablecode`，`-Dfablecode.home` 可覆盖且优先级最高（脚本隔离 / 便携版依赖）；新增 `ensureAppRoot()` 首次运行只建 `acp/`、`data/`、`data/logs/` 空目录，`SettingsRuntime.initialize()` / `FableCodeCli` 启动时调用。
- [x] `agent/AcpConfigRepository`：删除 `src/main/resources/acp.default.json`，`loadBuiltin()` 返回空配置；`acp.json` 缺失/非法只记 WARN、不抛异常、不写盘；GUI 异常兜底同步改空配置。
- [x] 数据迁移 21→21 文件一致，补入遗漏的 `settings.json.bak`（复制到 `<user.home>/.fablecode/data/`，哈希一致，仓库原文件保留）；仓库 `acp/`、`data/` 仅为迁移来源备份（gitignored），程序不再读取。
- [x] 文档同步（README / DESIGN / HANDOFF / UI_DESIGN / RELEASE / .mem / 四个脚本注释），`check-i18n.ps1` 通过；代码提交 `3249ce0`，仅本地、未 push；`mvn -o -q test` 256 项 / 0 失败 / 0 错误 / 4 跳过。
- [ ] 真窗口与高 DPI 人工走查（本轮未做，沿用遗留）。

## 2026-11-16 · 代码块与后续正文的外部间距

- [x] `FMessageBody.appendBlock` 在代码块后追加正文、标题、列表或工具块时设置 12px 外部下间距；末尾代码块不增加空白。
- [x] 增加 `ConversationActivityTest.codeBlockSeparatesFollowingMessageBlock`，验证实际布局间距为 12px，并覆盖末尾代码块不留额外空白。
- [x] 横向核对文件预览、日志/Output、工具详情，未发现同一 `FMessageBody` 间距根因，不修改其他视图。
- [x] 全量测试 **250 项 / 0 失败 / 4 跳过**；离屏截图 `target/shots/code-following-text.png`。
- [ ] 真窗口与 125% / 150% 高 DPI 人工走查。

## 2026-11-16 · 工具行目标为工作区根时显示根名

- [x] `ToolCallEntry.relativize` 相对化后判空，回退 `rootName()`（`FableCode/`），修复目录读取行上空白。
- [x] 回归：`ToolCallEntryTest.directoryReadAtProjectRootShowsRootName`。
- [ ] 真窗口确认根目录读取、根目录搜索两类调用的行文案。

## 2026-11-16 · 命令分项同时显示任务与命令

- [x] `ToolCallEntry` 拆分任务与命令：`commandTask()` / `commandText()` / `commandHint()`，输出型标题按无描述处理（`looksLikeOutput`）。
- [x] `ToolActivity` 增加 `command`；`ToolGroupView` 用 `FStatusRow.hint()` 把命令挂在行尾，`sameRow` 一并比较。
- [x] `FStatusRow` 参数与命令同盒居中，`·` 分隔，命令等宽 11.5px 弱色、超长省略并带 tooltip。
- [x] 回归：`ToolCallEntryTest` 3 项 + `ToolGroupViewTest.rowShowsCommandHintBesideTask`；全量 **248 项 / 0 失败 / 4 跳过**。
- [x] 离屏：`target/shots/bubble-ran-{dark,light}.png`；原型 `.ttask` / `.targ.tcmd` 同步。
- [ ] 真窗口 + 高 DPI 走查：长任务 + 长命令并存时的省略比例与 tooltip。

## 2026-11-16 · 文件预览虚拟化

- [x] 行视图虚拟化：固定行高 19.4，按 `vvalue` 只建视口 ± 4 行，滚动时增删（`ui/shell/CodeLinesView.java`、`FilePane`）。
- [x] 取消 3000 行上限与截断说明（删 `MAX_RENDERED_LINES`、`ui.file.lines_truncated`、`.fx-code-truncated`）。
- [x] 行号列宽按总行数位数计算（5 位以上不再省略成 `…`），单行不换行、超宽由视口裁切。
- [x] 回归：`FilePaneTest` 三项（5 万行只渲染窗口、滚到底看到第 50000 行、小文件逐行）；全量 **244 项 / 0 失败 / 4 跳过**。
- [x] 离屏：`target/shots/file-virtual-{top,bottom}.png`。
- [ ] 真窗口 + 高 DPI 走查：超长文件滚动惯性、长行裁切与 5/6 位行号对齐。

## 2026-11-16 · 命令分项回退命令、detail 去标签、用户气泡居中

- [x] 命令分项 `Ran` 后恢复命令显示：description → title（去 `Run` 前缀）→ 命令原文（`ToolCallEntry.target`）。中途试过通用短语 `a shell command`，因 ACP 普遍没有 description 导致整列同文案，同日回退。
- [x] 展开 detail 的首行去掉 `input` / `argument` 标签，直接显示命令或参数原文（`ToolCallEntry.details`）。
- [x] 用户气泡单行正文上下居中：`-fx-spacing:10` + 段落 `-fx-padding:0`，让最后一段不再多留下边距（`theme/base.css`）。
- [x] 回归与离屏验证：`ToolCallEntryTest`、`ConversationActivityTest.userBubbleCentersSingleLineText`；截图 `target/shots/bubble-ran-{dark,light}.png`。全量 **242 项 / 53 个类 / 0 失败 / 4 跳过**。
- [x] 原型同步：`ui-prototype.html` 工具行改回 `Ran mvn -q -DskipTests compile`，detail 首行去 `input` 标签。
- [ ] 真窗口确认 `Ran` 行命令截断与 tooltip、详情命令的观感。

## 2026-11-16 · 多会话页签与命令行「Ran」描述

- [x] New session 改为追加会话页签，不再关闭已打开的会话页签（`Workbench.sessionTabs`、`nextSessionTabId`、`openSessionTab`）。
- [x] 每个会话页签独立 `SessionController`；激活页签同步标题栏 / 状态栏 / 控制器，关闭只释放本页；列表打开同一会话只聚焦（`sessionTabBySession`）。
- [x] 列表运行态扫描全部已打开页签；Output 抽屉只在首个会话页签时创建，后续会话共用输出（`Workbench.stateOf`、`wireSessionPane`）。
- [x] 命令分项改为 `Ran` + Agent 任务描述；命令原文同时保留在 detail（`ToolCallState.description`、`ToolCallEntry.commandTitle`、`ui.chat.tool.command_ran`）。
- [x] 回归与离屏验证：`WorkbenchActivityBarTest`、`ToolCallEntryTest`、`AcpToolCallParseTest`；截图 `target/shots/multi-session-tabs.png`、`tool-ran-row.png`。
- [ ] 真窗口验证多个会话页签并行运行、关闭当前页签后的列表选中回退，以及高 DPI 下的页签宽度。
- [ ] 便携版重打包后确认多会话页签与 `Ran` 行。

## 2026-11-16 · 动效明暗统一

- [x] 新增 `FMotion.SHIFT = 0.3` / `MIN_OPACITY = 0.70`，流光与呼吸共用同一幅度（`FMotion`、`FTextShimmer`、`FPulse`）。
- [x] 流光高光 / 底带从 100% / 40% 降到各 30%，不再打到纯白或纯黑；呼吸最暗从 0.55 提到 0.70。
- [x] 原型同步 `--motion-peak` / `--motion-dim` / `--motion-opacity`，`FTextShimmerTest.toneIsUnifiedWithPulse` 锁定数值。
- [ ] 真窗口确认两项动效并排时的观感与 125% / 150% 高 DPI 下的文字渐变。

## 2026-11-15 · 工具活动动效

- [x] 运行中的总行与分项做文字明暗流光（`FTextShimmer`：每帧移动的 `LinearGradient`，高光只改明暗，亮字向白 / 暗字向黑）。
- [x] 思考 / 排队 / 等待审批做成整行呼吸，周期 1.1s（`FPulse`）；会话头 `CONNECTING` / `CANCELLING` 一同呼吸（`SessionPane.statusGroup`）。
- [x] 思考态总行只显示推理尾部，去掉 `Thinking` 前缀与前后省略号；删除 `ui.tools.summary.thinking`。
- [x] 原型同步文字渐变（`background-clip:text`）、1.1s 呼吸与 `prefers-reduced-motion`；移除 `FShimmerPane` 覆盖层实现。
- [x] 修复分项文字发黑：基色改为第一帧记录，默认黑先跳过并补 `applyCss()`（`FTextShimmer`、`FTextShimmerTest`）。
- [x] 新增 `ToolGroupMotionTest` / `SessionPaneStatusPulseTest`；全量 **238 项 / 53 个测试类 / 0 失败 / 4 跳过**。
- [ ] 真窗口走查扫光速度与 1.1s 呼吸节奏，以及 125% / 150% 高 DPI 下的文字渐变。
- [ ] 重新执行 `scripts/package-portable.ps1` 后确认 `dist/FableCode` exe 中的动效。

## 2026-11-15 · 浮层行宽与 Git 未跟踪目录

- [x] 日志级别 / 通道浮层的行最小宽度 170 → 150，行宽回到卡片内容区 168，悬停底色左右留白对称（`PopoverItem`、`FPopoverActiveItemTest`）。
- [x] `git status` 增加 `--untracked-files=all`，未跟踪目录逐文件列出；`GitPaths.parse` 去掉尾斜杠（`GitService.readStatus`、`GitPaths`）。
- [x] 新增 `GitReadStatusTest.listsFilesInsideUntrackedDirectory` 与 `GitPathsTest` 尾斜杠用例；全量 **231 项 / 50 个测试类 / 0 失败 / 0 错误 / 4 跳过**。
- [ ] 真窗口走查日志过滤浮层在 100% / 125% / 150% 下的留白，以及包含未跟踪目录的仓库在 Git 面板 / 文件树的标记。
- [ ] 重新执行 `scripts/package-portable.ps1` 后确认 `dist/FableCode` exe 中的两项修补。

## 2026-11-15 · 页签栏空态、Git 状态配色与面板细节

- [x] 没有页签时整条页签栏隐藏且不占位；重新打开页签后恢复（`FTabBar.emptyProperty`、`Workbench.buildCenter`、`WorkbenchTabBarVisibilityTest`）。
- [x] 文件树用文件名颜色表示 Git 状态，删除 `M/A/U` 字母徽标（`FFileTree.buildRow`、`theme/base.css`）。
- [x] Git 面板文件名按状态着色，目录紧跟文件名（`GitPanelView.fileRow`、`pages/panels.css`）。
- [x] Git 分组箭头可折叠并随状态旋转 -90°（`GitPanelView.addGroup`）。
- [x] 非仓库时隐藏分支摘要与只读说明，只显示虚线状态卡片（`GitPanelView.setSnapshot`、`gitState`、`pages/panels.css`）。
- [x] 浮层菜单展开不再预选第一行，键盘导航才出现高亮（`FPopover.show`、`FPopoverActiveItemTest`）。
- [x] 新增 `WorkbenchTabBarVisibilityTest` / `WorkbenchGitChromeTest` / `FPopoverActiveItemTest`；全量 **228 项 / 50 个测试类 / 0 失败 / 0 错误 / 4 跳过**。
- [ ] 真窗口走查：关闭全部页签后空态贴顶、Git 分组折叠、非仓库卡片，以及 125% / 150% 高 DPI。
- [ ] 重新执行 `scripts/package-portable.ps1` 后确认 `dist/FableCode` exe 中的五项修补。

## 2026-11-15 · 四项 UI 修补：Logs 通道、Send 提示、会话选中、过滤菜单

- [x] Logs 通道列按自身文字宽度占位，取消固定通道列与消息起点对齐；时间 / 级别仍固定（`Workbench.logRow`、`pages/drawer.css`、原型 `04-conversation.css`）。
- [x] 输入器空闲快捷键说明移到 Send tooltip，操作栏只保留状态提示（`SessionPane`、`SessionComposerWorkspaceTest`）。
- [x] 会话列表不再自动选中第一行；选中态跟随会话页签和真实 session id，关闭页签 / 无 id 时清空（`SessionsPanelView`、`SessionPane.setOnSessionIdChanged`、`Workbench`）。
- [x] Logs 级别 / 通道过滤接 `FPopover` 菜单，选择后过滤并同步计数；无匹配显示过滤空态（`Workbench.buildLogsPane`、`WorkbenchLogFilterTest`、原型 `04-shell.js`）。
- [x] 新增 `WorkbenchSessionSelectionTest`、`WorkbenchLogFilterTest`；全量 **223 项 / 47 个测试类 / 0 失败 / 0 错误 / 4 跳过**。
- [ ] 真窗口走查四项交互（含 Send tooltip、过滤菜单勾选 / 空态、关闭会话页签后的列表选中），以及 125% / 150% 高 DPI。
- [ ] 重新执行 `scripts/package-portable.ps1` 后确认 `dist/FableCode` exe 中的四项修补。

## 2026-11-15 · 空目录工作区与日志时间列

- [x] 空目录按已打开工作区处理：保留分支条 / 文件树 `No files`，状态栏不再 `No project open`（`Workbench.hasOpenWorkspace`、`Workbench.applyWorkspace`）。
- [x] 日志时间列 58 → 82，完整显示 `HH:mm:ss.SSS`（`Workbench.LOG_TIME_WIDTH`）。
- [x] 新增 `WorkbenchWorkspaceStateTest` / `WorkbenchLogLayoutTest`；全量 **218 项 / 45 个测试类 / 0 失败 / 0 错误 / 4 跳过**。
- [ ] 真窗口走查空目录切换、空目录下新建文件后的刷新，以及 125% / 150% 高 DPI 的日志时间列。
- [ ] 重新执行 `scripts/package-portable.ps1` 后确认 `dist/FableCode` exe 中的空目录与 Logs 时间列。

## 2026-11-13 · 页签工具收口与活动栏选中态

- [x] 删除页签栏右侧 `⋯` / `+` 常驻按钮、页签管理浮层与相关 i18n key；右键页签动作菜单保留（`Workbench.buildCenter`、`showTabContextMenu`、`I18nKeys`）。
- [x] 新建会话入口移到 Agent sessions 面板标题行 `+`（`Workbench.setPanelTools`）。
- [x] `FActivityBar.add` 不再自动选中第一项；左右面板收起 / 展开时同步清空 / 恢复选中，右侧 Git 默认收起不再亮（`FActivityBar`、`Workbench.initActivityBars`）。
- [x] 原型同步：删除 `tabbar-tools` / `tabMore` / `tabNewSession`，右键菜单补 New agent session，清理死样式（`design/ui-prototype.html`、`design/prototype/js/04-tabs.js`、`design/prototype/css/03-shell.css`）。
- [x] 新增 `WorkbenchActivityBarTest`；全量 **216 项 / 43 个测试类 / 0 失败 / 4 跳过**。
- [ ] 真窗口走查页签右键菜单、左侧 `+` 新建会话、Git 图标开合与状态栏 Git 按钮的联动。
- [ ] 重新执行 `scripts/package-portable.ps1` 后确认 `dist/FableCode` exe 中的页签栏与 Git 图标。

## 2026-11-13 · DANGER 实心与页签右键菜单

- [x] `DANGER` 改为实心危险色（`base.css`、`tokens.css`、`theme-dark/light.css`、原型 09-buttons）。
- [x] 页签右键菜单复用 `FPopover`，Close / Close others / Close all / New session（`Workbench.showTabContextMenu`）。
- [ ] 真窗口核对实心 Danger 在深浅主题的观感，以及右键菜单在边缘页签上的定位。

## 2026-11-13 · 抽屉与状态收口

- [x] 删除抽屉 Activity 页签与工具活动列表，抽屉只留 Output / Logs，入口改名 Drawer（`Workbench`、`SessionController`、原型）。
- [x] 会话页签 / 标题 / 活动行统一使用 Working；状态栏不再显示 Agent 状态与活动（`SessionPane.stateText`、`Workbench.updateStatus`）。
- [ ] 真窗口走查抽屉切换、状态栏文案与运行中页签状态。

## 2026-11-13 · 对话框缩放与消息框

- [x] `FxDialog.resizable(boolean)`，默认不可缩放（`FxDialog`、`FxDialogTest`）。
- [x] 新增 `FMessageBox` 消息框组件，设置页删除 ACP 配置确认框迁移（`ui/dialog/FMessageBox`、`SettingsPane.deleteAgent`）。
- [ ] 人工走查删除确认框的 DANGER 观感与 Esc / 关闭键回落取消。

## 2026-11-13 · 全盘审查 P1/P2 修复

- [x] 会话正确性：cwd 显式传入、New session 真正重建、请求级取消与强制终止、锁外握手、异步回收、权限档位接真实审批策略、分支提示增量插入（`AcpSessionService`、`SessionController`、`Workbench`、`SessionPane`）。
- [x] 高频路径：事件串行缓冲 + 相邻增量合并（`SessionController.coalesceNext`）；工具组收起不建行、展开补建、只重建变化行（`ToolGroupView`）。
- [x] 生命周期与一致性：`FPopover.dispose` / `SessionPane.dispose`、`Workbench.scrollToTail`、`GitPaths` 统一路径解析、`FileActions` 接 Copy path/Open、日志固定列宽、FToolbar 尺寸归 Java、Tooltip 统一 FTooltip、设置导航 hover 不压 pressed、FStatusRow 键盘展开。
- [x] 207 项测试 / 0 失败 / 4 跳过；i18n、diff、原型 JS 检查通过。
- [x] B12 文件预览改为后台读取 + 3000 行渲染上限（`Workbench.openFileTab`、`FilePane`、`FilePaneTest`）。
- [x] B14 工具段归属与跨正文回写（`SessionController.ToolSegment`、`ConversationView.updateToolMessage`、`ConversationToolSegmentTest`）。
- [x] B16 会话索引 / 日志热切换移出 FX（`Workbench.persistenceExecutor`、`SettingsRuntime.saveAsync`）。
- [x] B19 工作区扫描支持协作取消（`WorkspaceService.scan(root, cancelled)`、`WorkspaceRefreshGate` 票据校验）。
- [x] J04/J05 输入器展示去重、会话列表运行态与 About 真实值。
- [x] C04 尺寸单一来源；C03/C05 决策为保留现状（见 `.mem/DOC-REVISIONS.md`）。
- [x] 文件预览真正虚拟化（滚动时按需建行），替代 3000 行硬上限：2026-11-16 由 `app/src/main/java/com/fablecode/ui/shell/CodeLinesView.java` + `FilePane.java` 完成（固定行高 19.4，只建视口 ± 4 行），`FilePaneTest` 三项覆盖。
- [ ] 真实 Agent 忽略 cancel、真实并行工具、真实高 DPI 与人工交互走查。

## 2026-11-13 · Working、回答时间与自动跟底

- [x] 底部活动行 THINKING 阶段显示 Working；Agent 正文首字时间贯穿流式和定稿重建，历史缺时间不伪造。
- [x] 修复 ScrollPaneSkin 内容 resize 的 vvalue 修正误关跟底；主动发送恢复沉底，用户上滚仍暂停；195 项测试通过（4 跳过）。
- [ ] 真实 Agent 连续输出 / 工具 / 多行草稿输入时人工复验跟底和回答时间。


## 2026-11-13 · 工具组总行思考 / 统计交替

- [x] 接通 `agent_thought_chunk` → `ThoughtChunk`；`ToolGroupView` 总行在无运行工具时显示推理尾部，有工具时显示统计，图标在 Lucide sparkles 与 4×8 箭头之间切换（`AcpSessionService`、`ToolGroupView`、`SessionController`）。
- [x] 正文 / 工具 / 审批 / 取消 / 终态清理思考；历史恢复不回放；底部活动行保持显示。
- [ ] 用真实 OpenCode 思考模型跑一轮含多段推理与工具交替的回合，核对 sparkles 切换频率、长推理可读性与性能。

## 2026-11-13 · 恢复会话与长请求超时

- [x] 历史恢复期间输入器显示禁用 Send、隐藏 Stop，Enter 与点击均不能发送；`HistoryLoaded` / `fail` 清除状态（`SessionPane.setRestoring`、`SessionController.restore/finish/fail`）。
- [x] `session/prompt` 去掉固定 180s 截止，新增 `AcpTimeouts.NO_TIMEOUT` 与零超时请求测试；连接关闭 / 取消仍是唯一终止路径（`AcpRequestManager`、`AcpClient.prompt`、`AcpConnectionTest`）。
- [ ] 用真实超过 3 分钟的 Agent 回合复验不再出现假 Failed，并核对 Stop 取消后下一轮不被旧请求堵塞。

## 2026-11-13 · 按钮组件统一

- [x] `FButton.iconOnly` 承接纯图标模式、18/28/36 方形档、active、tooltip；删除 `FIconButton.java`，活动栏/页签/工具栏/审批/Logs 全部迁移。
- [x] 文字与图标模式样式/尺寸隔离，页签关闭补可访问名称；185 项测试无失败，深浅主题状态图、真鼠标/Space/活动栏选择通过。
- [ ] 人工逐一核对完整按钮入口及真实显示器 DPI；本轮未做像素级 before/after。

## 2026-11-13 · 工具摘要单行

- [x] `FStatusRow.argument()` 折叠显式换行/tab，仅摘要单行省略，detail 保留原始多行；`ToolGroupView` 总行单行。
- [x] 移除总行 focus 边框及 `ToolCallEntry.details` 自动 title 元数据行；HTML 同步。184 项测试无失败、深浅主题重拍和真鼠标/键盘探针通过。

## 2026-11-13 · 工具组汇总

- [x] `ToolGroupView` 连续工具默认收起、总行支持鼠标/键盘展开；`ToolSummary` 从首次调用起实时分类计数，并附当前操作，不等最后显示。
- [x] `ConversationView` 历史和流式工具路径共用组控件，纯工具组无额外 Agent 标题；增量保留总组/子项展开。
- [x] detail 外间距上 8/下 10；原型同步；182 项测试无失败，深浅主题缩放离屏、真实鼠标与 Space 探针通过。
- [ ] 真实 Agent 工具/正文/审批混合事件端到端人工验收。

## 2026-11-13 · 固定工具标签与错误动作

- [x] `FErrorBlock` 底部动作右对齐，HTML `.e-foot` 同步。
- [x] `ToolCallEntry` 用固定类别标签，禁止 title 进入工具标签及 Running 状态；title 保留脱敏详情。`ToolKind` 增加 Search/Subagent，子代理 loader 按类别判断。
- [x] 审计标题/后补 name/动作布局回归，177 项测试无失败；深浅主题缩放离屏及自动真窗布局探针通过。
- [ ] 真实 Agent 搜索/子代理连续事件人工检查。

## 2026-11-12 · 会话流活动状态

- [x] `ConversationView.setActivity` + `SessionPane.updateComposer` 在消息流末尾显示同源活动短语，替代竖线光标；首字前无空 Agent 消息；完成/失败移除，不落历史。
- [x] HTML 原型同步；`ConversationActivityTest` 覆盖排序、阶段变化、流式与上滚不抢位置；深浅主题缩放离屏图、自动真窗生命周期探针通过。
- [ ] 真实 Agent 连续工具/审批/取消事件人工验收，真实高 DPI 显示器检查。

## 2026-11-12 · 工具行精简与展开保持

- [x] `ToolCallEntry.target()` 修复 COMMAND 被 cwd 遮盖后相对化为空；真实 OpenCode 历史回放核对字段，解析/合并回归与离屏参数 Label 验证通过（170 项测试）。
- [ ] Run/Ran 名称随执行状态更新（当前仍为类型默认名称 Run，前次交付说明误报完成）。

- [x] 工具行只保留标题 + 参数，移除 svg 图标、状态与耗时；JavaFX 与原型同步。
- [x] 工具段重建时按序号 + 标题 + 参数恢复用户展开的详情，新增工具行不再自动收起。
- [x] `updateToolSegment` 重建后触发跟底，工具行增加 / 正文增长时继续沉底。
- [x] 工具参数回退到 rawInput（command / description / prompt），subagent 不重复标题、Run 不空白；subagent 运行中行尾显示 loader。
- [ ] 真实工具连续更新与手动展开状态的真窗口走查。

## 2026-11-12 · 会话区自动跟底

- [x] `setItems` 重建后直接滚到最新，不再先置 `vvalue=0` 导致 following 误判。
- [x] `scrollToBottom()` 等布局完成再置底并补一帧，流式 chunk 合并排队；用户上滚仍暂停跟底。
- [ ] 真实 Agent 连续流式输出 / Send 后新消息的真窗口滚动走查。

## 2026-11-12 · Logs Follow 与错误块简化

- [x] Follow 改为纯手动开关：不再由滚动自动关闭，只有再次点击才取消；开启时始终跟随最新日志。
- [x] Follow 图标移到工具条右侧（计数之后、Clear 之前）；追加日志 / Send / 切页签均不取消选中。
- [x] 追加日志等下一帧布局后滚底，打开 Logs 页签时补一次滚底。
- [x] 错误块改为摘要 → 原生错误正文 → 动作行；删除技术详情折叠区、Show details / Copy 与「Messages above are kept…」通用影响句，原型与 JavaFX 同步。
- [ ] 真实 Agent 错误响应下滚动跟随（连续日志）与错误块真窗口走查。

## 2026-11-12 · 日志原生详情与 Agent 状态短语

- [x] 失败日志消息带 `detail=<原生错误>`（prompt / load / unexpected / start），Logs 抽屉与文件一致可见。
- [x] `LogModelMapper` 展示前脱敏，新增 `rowsRedactSensitiveValues` 防内存日志明文。
- [x] 状态改为按全部工具同步：`Running command` / `Editing file` / `Reading file`，未知工具 `Running <name>`；文案不再出现 `Running Run`。
- [x] 流式文本、单工具完成、审批等待、取消期间不再错误改写状态短语；原型 `running` / `jump` 同步。
- [x] 日志行时间 / 级别 / 通道固定列，消息列自动换行；时间不再被压成省略号，首次打开滚到最新一条，原型 `.log-line` 同步。
- [ ] 真实 Agent 连续工具（命令 → 编辑 → 读取）的状态切换与取消真窗口走查。

## 2026-11-12 · Agent 请求失败：原生详情与可重试

- [x] `Event.Failed` 带 `detail`：协议错误拼 `code=<n> <原生 message>`，启动 / 传输失败取 cause；UI 脱敏 + 限长 2000 后写入错误块技术详情。
- [x] `FAILED` 状态输入器保持可编辑，Send / Enter 可重发；提示与占位符改为重试语义；原型 `failed` 场景同步。
- [x] 新增 `promptErrorCarriesNativeDetail`；完整测试 165 项、0 失败、4 跳过。
- [ ] 真实 Agent 错误响应（无效模型 / 权限拒绝）下的错误块与重试真窗口走查。

## 2026-11-12 · 原型同步与按钮焦点移除

- [x] 原型补分支条失败摘要与 `branch-error` 场景；非 Git 仓库时同步隐藏分支条；分支浮层补 ↑/↓、Enter/Space、Esc 与搜索框 ↓ 进入列表的键盘操作。
- [x] 原型 Logs 的 Follow 改为手动图标按钮（开启强调色、不自动取消），计数改为 `<n> lines`；状态栏 / 会话头接 AgentActivity 七态文案，`running` / `jump` 场景显示 `Running Edit`。
- [x] JavaFX 与原型移除所有按钮类组件的焦点效果：`.f-button` / `.f-icon-button` / BARE 的 focused 描边删除并置透明焦点色；原型 `button:focus(-visible)` 统一 `outline:none`，输入框与可聚焦行保留。
- [x] 验证：完整测试 164 项、0 失败、4 跳过；`check-i18n.ps1` 与五个 JS 的 `node --check` 通过；Edge headless 出 `running` / `branch-error` / `git-norepo` / `failed` 四场景图。
- [x] JavaFX `SceneSpec` 补 `notes` 与 `branch-error` 预览场景，`PreviewFixtures.notes()` 复用真实 i18n key；`preview-ui.ps1` 场景白名单同步，`settings-agents` 别名落地。
- [ ] `project`（项目菜单展开）与 `small`（小窗）的预览入口；前者需 `FPopover` 预览打开能力，后者用 `-Dfablecode.shot.size`。
- [ ] 真实键盘 Tab 焦点走查（按钮无框后确认输入框 / 行仍可定位）与浅色主题走查。

## 2026-11-12 · D-020 Check command 结果行

- [x] `SettingsPane` 工具栏下新增内联结果行：命中绿色对勾 + `Found at <path>`，未命中危险色 + `<command> was not found on PATH.`，空命令提示先输入；不再弹结果窗。
- [x] 切换表格选中行收起结果；`settings.css` 新增 `.fx-check-result-text/icon` 与 ok/fail 变体；`check_empty` 中英同步。
- [x] 原型补 `settings-check-ok` / `settings-check-fail` 场景；`00-core.js`、`05-settings.js`、场景按钮同步。
- [x] 验证：完整测试 163 项、0 失败、4 跳过；两场景 1440×900 离屏图；`CheckResultProbe` 10 项通过。
- [ ] 真实鼠标点击、浅色主题与高 DPI 下的结果行人工走查。

## 2026-11-12 · Git 设置分区

- [x] `SettingsPane` 新增 Git 分区（Agents / Logging / Git / About）：`enabled`、`statusRefreshIntervalSec`（2–300 秒，关闭自动刷新时禁用输入）、`allowSwitchDuringAgentTask`（默认关闭）；保存失败保留未保存状态并显示页脚错误。
- [x] `Workbench.saveGitSettings` 落盘后立即重建刷新定时器；`requestBranchSwitch` / `performBranchSwitch` 按偏好决定 Agent 任务运行中是否允许切换分支。
- [x] 原型 `design/ui-prototype.html` 新增 `settings-git` 场景与导航项；`05-settings.js` 补齐脏标记 / 保存 / 取消；`00-core.js` 场景表与 `scripts/preview-ui.ps1` 同步。
- [x] i18n 中英两份与 `I18nKeys` 同步；`docs/UI_DESIGN.md` §9、`docs/HANDOFF.md`、`.mem/DOC-REVISIONS.md` 更新。
- [x] 验证：完整测试 163 项、0 失败、4 跳过；`settings-git` 1440×900 离屏截图；JS 语法检查通过。
- [ ] 真窗口修改偏好后的即时生效、关闭自动刷新长时观察、Agent 运行中切换分支的人工专项验收。

## 2026-11-12 · 历史会话选中色覆盖 hover 修复

- [x] `interactions.css` 在最后加载层显式覆盖 `.fx-session-row-active:hover`、pressed 及组合态；JavaFX 伪类不参与特异性，选中项在双击 / 鼠标悬停期间始终保持 accent-soft。
- [x] 完整测试 163 项、0 失败、4 跳过；`git diff --check` 通过。

## 2026-11-12 · 历史会话选中态与顺序修复

- [x] `SessionsPanelView.setSessions` 重建行后无条件恢复 `activeId`，选中项不再被 hover 覆盖；已删除的选中项才清空。
- [x] `SessionController` 区分历史回放与真实活动：restore 的 Started / HistoryLoaded 不更新会话索引时间，不触发置顶；真实新一轮活动仍正常置顶。
- [x] 完整测试 163 项、0 失败、4 跳过；`git diff --check` 通过。未人工双击历史会话专项走查。

## 2026-11-12 · 会话 / 文件树双击与抽屉布局

- [x] 历史会话单击只选中，双击打开；列表普通刷新保持已有顺序，仅最新会话活动置顶；原型同步。
- [x] 文件夹单击只选中，双击展开 / 收起；文件单击只选中、双击或 Enter / Space 打开；原型树交互同步。
- [x] 抽屉只在 `paneHost` 内增高，给 `session-head` / 消息区保留空间，tabbar 固定不被上移遮挡；上缘保持 10px 安全距离。
- [x] 验证：完整测试 162 项、0 失败、4 跳过；JS / diff 检查通过。未人工双击和拖动抽屉专项走查。

## 2026-11-12 · 历史会话与 Activity 抽屉交互

- [x] 历史会话列表移除 `FRows` pressed 底色，与文件树统一为 hover / selected；`interactions.css` 与原型同步覆盖 pressed 组合态。
- [x] Activity 抽屉高度上限改为中央区顶部下方 10px，不再使用中央区 35% 上限；组件硬上限提高到 1000，窗口高度变化仍动态夹取。
- [x] 验证：完整测试 162 项、0 失败、4 跳过；JS / diff 检查通过。未新增截图，尚未人工拖动抽屉到顶部走查。

## 2026-11-11 · 历史恢复残留空态

- [x] `ConversationView.leaveEmptyState`：增量用户 / Agent / 工具 / 审批入口先移除空态；`SessionPane.showEmpty` 同步 emptyThread。
- [x] `Workbench` 历史列表先检查 controller busy，再重置页面，防止连续点击将空态重新塞进正在回放的正文。
- [x] 完整测试 162 项、0 失败、4 跳过；`EmptyRestoreProbe` 覆盖 No tabs / 空会话、用户 / Agent / 工具首条回放共 12 项。未重新跑真实 Agent 历史恢复与人工连续点击。

## 2026-11-11 · 文件树取消 pressed 背景

- [x] `FFileTree` 移除 `FRows.install`，文件 / 目录行仅保留 hover 与选中背景；原型 `10-interactions.css` 移除树 active，`UI_DESIGN.md` 明确例外。
- [x] 验证：完整测试 162 项、0 失败、4 跳过；背景状态探针 13 项、三档离屏截图；真窗口事件回归 10 项（单击 / 双击 / Enter / 关闭重开）。人工鼠标按住移出未覆盖。

## 2026-11-11 · 陈旧交互缺陷修复

- [x] 启动 / 切换 Agent 后预加载真实模型：`AcpSessionService.prepareAgent` + `SessionController`；
  切换立即清旧模型，版本过滤旧结果，空会话不进历史索引；`AcpClient.setConfigOption` 接真实模型写回。
- [x] 文件单击选择、双击 / Enter / Space 打开：`FFileTree.setOnOpen` 与 `WorkspacePanelView`，原型 `04-tabs.js` 同步。
- [x] 页签关闭清缓存、同步树 / 活动栏且可重开：`Workbench`；`FActivityBar` 当前项重复点击也派发动作。
- [x] 验证：完整测试 158 项、0 失败、4 跳过；离屏 / 真窗口控件探针各 10 项；
  三档 snapshot；真实 OpenCode 18 个模型及 set_config_option 成功，无提示词调用；i18n / JS 语法 / diff 检查通过。
- [ ] 多个真实 Agent 快速交替选择的端到端验收、人工逐键与真实鼠标双击走查（本轮控件事件由探针派发）。

## 2026-11-11 · 阶段 B：流式追底 / Jump to latest

- [x] 原型先行：`design/ui-prototype.html` 补 `jump` 场景与 `.btn-jump-latest`，
  消息区外包 `.chat-body` 作定位上下文（胶囊停在输入器上方）；
  `01-conversation.js` 用同一套 `setJumpState` / 滚动监听 / 点击回底，`08-scenes.js` 还原上滚位置与未读数
- [x] `ConversationView` 状态机：用户上滚暂停跟底（`following`）、新内容只累计 `unread`、不抢滚动位置；
  点胶囊 `scrollToLatest()` 回底并清零；程序化滚动用 `programmaticScroll` 哨兵避免把「滚到底」误判成用户上滚
- [x] 流式消息按一条计未读（`beginStreaming` 计、`appendStreamingChunk` 不计），
  上滚期间内容高度变化时按像素偏移保持阅读位置
- [x] 胶囊 `pages/conversation.css` `.fx-jump-latest`：常态 / 悬停 / 按下全部继承 `.f-button`，只写几何
  （28 高、14 圆角、12 内边距、13 图标、`0 6 18` 阴影）；i18n 新增 `conversation.jump_latest` /
  `conversation.jump_latest.count`（中英两份 + `I18nKeys`）
- [x] 预览场景：`Workbench` 新增 `jump`（running + 2 条未读），`ConversationView.previewJump` 只用于出图，
  不参与生产滚动逻辑
- [x] 验证：`target/smoke/JumpProbe.java`（不入库）15 项断言全过——底部隐藏 / 上滚出现 / 新内容不抢像素位置 /
  未读累计 1、2 / 点击回底并隐藏 / 回底后继续跟底 / 手动回底恢复跟底并清零未读；
  `mvn -o test` 124 项通过、4 跳过；
  `check-i18n.ps1` 通过；25 个预览场景（含新增 `jump`）离屏出图
- [ ] 真窗口滚动 / 触控板惯性滚动验收（离屏只验状态机与像素位置）
- [x] 历史会话正文恢复（D-016，2026-11-11）：接 ACP `session/load`，回放用户 / 文本 / 工具行并续聊

## 2026-11-10 · 阶段 B 第 4 项：设置页读写（acp.json 落盘）

- [x] `AcpConfigRepository.save(file, config, expectedModifiedAt)`：校验（id 形态 / 唯一、command 必填、
  args 长度、默认项存在）→ mtime 冲突检测（`AcpConfigConflictException`）→ 同目录 `.tmp` + `ATOMIC_MOVE`
  （不支持时退化普通替换）→ 覆盖前写 `acp.json.bak`；另加 `isWritable` / `lastModified`
- [x] `ui/shell/AgentCatalog`：profile ↔ 表格行双向映射；回写只改 displayName / enabled / defaultAgent，
  command / args / env 原样保留（Endpoint 是展示串，不反解）
- [x] `SettingsPane` 接线：Enabled 开关与 Default 单选可交互并置脏；Save 走 `AgentSaver` 回调；
  失败保留草稿 + 页脚错误（`.fx-settings-error`）；mtime 冲突弹 Overwrite / Reload / Cancel（默认 Cancel）；
  Cancel 回到上次保存；页头 Reload 重读磁盘；只读态禁用开关与单选
- [x] `Workbench.saveAgentConfig` / `reloadAgentConfig`：保存后刷新 Agent 目录、默认 Agent 与已打开会话页的
  选择器；`AcpConfigRepository.isWritable` 为假时直接 readonly
- [x] 单测 11 项（`AcpConfigRepositoryTest` 新增 7：首次保存 / `.bak` / 冲突 / 跳过冲突 / 校验 / 可写判断；
  `AgentCatalogTest` 4）；`mvn -o test` 102 项通过、4 跳过；`check-i18n.ps1` 通过
- [x] 探针端到端验证（`target/smoke/SettingsSaveProbe.java`，不入库）：切开关→脏→保存落盘（qwen.enabled=true）；
  外部改 mtime→保存不写盘、保留草稿、弹窗出现；点 Default 单选→保存后 defaultAgent=qwen
- [x] 24 场景回归：只有 `settings-readonly` 差 448px（Default 单选在只读态变淡，原型 `.agent-table.is-locked
  .radio-dot{opacity:.55}` 本来就是这么画的，JavaFX 之前漏了）
- [x] 流式追底 / Jump to latest（2026-11-11 落地，见文首当日条目）

## 2026-11-10 · 会话索引（生产会话列表接真实历史）

- [x] `session/SessionIndex`：`data/sessions.json` 只存 id / 标题 / Agent / cwd / createdAt / updatedAt，
  **不存对话正文**（正文由 `SessionTranscriptStore` 写入 `data/sessions/`）；同目录 `.tmp` + `ATOMIC_MOVE`；
  缺失或损坏回退空表并记日志；上限 200 条、按最近活动倒序
- [x] `session/SessionRecord`：标题取提示词首个非空行、截断 80 字；`touched` 只换标题 / Agent / 时间，
  `createdAt` 不动
- [x] `session/SessionTimeFormat`：Now / Nm ago / Nh ago / Yesterday / MM-dd（跨年补年份），纯函数
- [x] `SessionController.setOnSessionActivity`：`Started` 上报（带提示词）+ 每轮收尾上报（只刷时间）；
  会话 id 还没拿到时静默跳过
- [x] `Workbench`：生产启动装载索引、每次活动后刷新左栏；预览路径不碰索引
- [x] 单测 13 项（`SessionIndexTest` 9、`SessionTimeFormatTest` 4）；`mvn -o test` 124 项通过、4 跳过
- [x] 探针（`target/smoke/SessionsProbe.java`，不入库）：预置 3 条索引启动真实 `Workbench`，切到会话面板出图——
  标题 / Agent / Now·3h ago·Yesterday / Ready 全部正确
- [x] **点历史行恢复对话**（2026-11-11）：`AcpClient.loadSession` + `AcpSessionService.restore`；
  能力不满足 / cwd 不一致时给出失败块；顶部 D-016 已收敛
- [ ] 列表行状态固定 `Ready`：历史条目没有实时运行态

## 2026-11-10 · 阶段 B 第 4 项补齐：Agent 增删改弹窗

- [x] `AgentEditDialog`：id / displayName / command（带 `Check command`）/ args（每行一个）/ env（键值行 + Add variable）/
  enabled；id + displayName 用 50/50 网格；校验在点主行动时跑，错误挂字段下方且保留输入、不关弹窗
- [x] `AgentCommandResolver`：只在 PATH / PATHEXT 上找文件，**不执行**；纯函数，4 项单测
- [x] 设置页改持 `AcpConfig` 草稿（表格是投影）：开关 / 单选 / 增删改直接改草稿；`Delete` 走确认弹窗，
  删默认项回退到第一个启用项；改 id 时默认项跟着改；`AgentSaver` 改签名为 `save(AcpConfig, overwrite)`，
  `reloadAgentConfig` 返回 `AcpConfig`；工具栏 Add / Edit / Delete / Set as default / Check 全部接线
- [x] `AgentCatalog` 去掉 `withEdits`（只在「行 → profile」单向合并时才需要，现在草稿本身就是配置），
  改提供 `profiles()` / `rowsOf(...)`；`PreviewFixtures.agentsConfig()` 保证端点文本逐字符不变
- [x] 校验与仓库共用一套规则：`AcpConfigRepository.isValidId` / `argMaxLength` 对界面暴露，
  避免「界面放过、落盘炸」
- [x] 单测 +8（`AgentEditDialogTest` 4、`AgentCommandResolverTest` 4），`AgentCatalogTest` 6 项；
  `mvn -o test` 110 项通过、4 跳过；`check-i18n.ps1` 通过
- [x] 端到端探针（`target/smoke/AgentCrudProbe.java`，不入库）：新增落盘 3 条（含 args / env）、改 id + 改名后
  command / args / env 原样保留、重名被拦且弹窗不关、`Check command` 命中真实路径、删除后默认项回退、删空切空态
- [x] 24 场景回归：相对上一版逐像素 **24/24 完全一致**（预览 fixture 改配置后端点文本逐字符相同）
- [ ] 弹窗的 `transport` 分段 / HTTP 组 / Protocol 下拉 / Test connection：`AgentProfile` 没有对应字段，
  登记为偏差 D-015，等配置模型支持再做

## 2026-11-10 · 阶段 B 第 3 项：真实数据源（含回归修复）

- [x] `workspace/WorkspaceService`（目录扫描 / 只读文件 / 忽略构建目录 / 路径穿越防护）、
  `WorkspaceSnapshot` / `WorkspaceFile` / `FileContent`；`GitService` 加 ahead/behind 与 `listBranches`
- [x] `ui/shell/WorkspaceModelMapper` / `LogModelMapper`：服务结果 → 文件树 / 分支 / Git 快照 / 日志行
- [x] `Workbench.initProduction()` / `refreshWorkspace()` / `applyWorkspace()`：后台线程扫描 + `Platform.runLater`
  回填，`workspaceToken` 丢弃过期结果，`close()` 关掉后台线程
- [x] Settings Agents 表、输入器 Agent 选择器改读 `~/.fablecode/acp/acp.json`（可被 `-Dfablecode.home` 覆盖；缺失/非法时为空，不再回退内置模板），删掉组件里的硬编码
  Agent / 模型默认值；标题栏项目名、只读横幅路径、状态栏分支改真实值
- [x] 文件页签读真实文件、Logs 抽屉读 `LogSystem.ringBuffer()`；`AppPaths.projectRoot()` 支持
  `-Dfablecode.project` 覆盖，会话服务与工作区共用同一项目根
- [x] 单测 15 项（`WorkspaceServiceTest` / `WorkspaceModelMapperTest` / `LogModelMapperTest`）；
  `mvn -o test` 92 项通过、4 跳过；`check-i18n.ps1` 通过
- [x] 24 个预览场景与改动前逐像素 24/24 一致；`FxApp` 加 `-Dfablecode.shot.wait` 供生产态截图等后台回填
- [x] 用户反馈的两处回归修复：`PopoverItem` 单行标题垂直居中（上下留白 0/12 → 6/6）；
  Agent / 模型芯片改常显 + 占位文案，新建会话页签重新注入真实 Agent 目录并重挂 `SessionController`
- [ ] **会话索引未接**：生产会话列表仍是空态（本轮没有做会话持久化，不勾这项）
- [x] 设置页 `acp/acp.json` 原子写入 + `.bak` + mtime 冲突检测（2026-11-10，见上一条）
- [x] 流式追底 / Jump to latest（2026-11-11 落地，见文首当日条目）

## 2026-11-10 · 阶段 B 第 2 项：权限往返

- [x] `AcpSessionService.ClientFactory` 传入 `AcpPermissionHandler`；`AcpClient` 权限线程调用服务处理器
- [x] 新增 `Event.PermissionRequested`（requestId / toolName / target / requestText / options / pendingCount）与 `PermissionOption`
- [x] 服务侧阻塞等待 UI 决定：`decidePermission` / `cancelPermission`；取消、关闭批量唤醒，避免权限线程永久占住
- [x] `describePermission` 只取 `title / kind / locations / rawInput` 结构化字段，请求原文截断 2000 字，不倾倒整棵 JSON
- [x] `SessionController`：审批块追加不重建流式消息；决定后换成结果行；Stop / 失败 / 完成时未决审批按 cancelled 收尾
- [x] 协议 kind → `ApprovalOptionKind`；自定义选项保留原文与中性结果
- [x] 单测 3 项：selected 回传 / cancelled 回传 / 取消唤醒权限线程；`mvn -o test` 77 项通过、4 跳过
- [x] 顺手修正：`SessionPane` 模型芯片默认 fixture 数据泄漏到生产（默认改为空，预览由 `PreviewFixtures` 注入）
- [ ] 真机 OpenCode 权限往返验收（需模型密钥，未跑）

## 2026-11-09 · PopoverItem 统一三个浮层

- [x] 新建 `PopoverItem`（图标 / 标题 / 可选描述 / 快捷键 / 勾选，两行版式），删除 `FMenuItem`
- [x] `FPopover` / `FSelect` / CSS `.f-menu-item*` → `.f-popover-item*` 全部替换，三个浮层条目统一
- [x] 权限档位接两行描述，D-022 收敛（HANDOFF 改「已收敛」）
- [x] 真窗口出图确认四档位不重叠、74 项测试、24 场景零差异、无残留

## 2026-11-09 · 芯片箭头对齐原型

- [x] 三个 chip 统一 `ContentDisplay.GRAPHIC_ONLY` + `chipContent`（文字 + chevron-down 13px）
- [x] 去掉文本 `‹`；权限芯片保留前置图标；新增 `.fx-chip-label` / `.fx-chip-chevron` 样式
- [x] 补 `setAccessibleText`；放大图 / 1424 / 960 / 74 项测试 / 24 场景回归

## 2026-11-09 · 芯片换序与浮层统一

- [x] 操作栏顺序 Agent / Model / Permission（原型 HTML + Java HBox）
- [x] 三个浮层按各自 chip 的 offsetLeft 动态对齐（避免换序后偏到最左边）
- [x] model 浮层去掉多余 separator，三个浮层各保留一条线
- [x] 三个浮层统一 width(240)；真窗口出图确认同宽、单线
- [x] 1424 / 960 出图、74 项测试、node --check

## 2026-11-09 · 完成两项待办 + 浮层验收

- [x] `AcpSessionService` 解析 `configOptions` 模型项 → `Models` 事件 → `SessionController` 调 `setModelOptions`
- [x] 真窗口 `PopupProbe` 出三张浮层图（`target/popup-*.png`），确认标题 / 选项 / 勾选 / 脚注
- [x] 修 agent 浮层缺勾选、三个浮层被长脚注撑宽、权限档位缺图标
- [x] **D-022**：权限档位浮层补两行版式（`PopoverItem` 已支持，标题 + 说明完整显示）

## 2026-11-09 · modelPop 错位与 FChip 清理

- [x] 原型浮层按 `modelChip.offsetLeft` 动态对齐（Edge headless 展开态截图验证）
- [x] 删除零引用 `FChip.java`（用户删除）+ `base.css` 的 `.f-chip*` 死样式；文档组件计数 46 → 45
- [x] 口径统一：芯片 = 原型 `.btn.btn-chip` / JavaFX `FButton(MINI)` + `.fx-chip-button` + `FPopover`
- [x] `mvn -o test` 72 项；Java 侧 24 场景零差异

## 2026-11-09 · 会话级模型选择（复用芯片组件）

- [x] 改 `UI_DESIGN.md §6` 解除「不实现模型切换」，`DOC-REVISIONS.md` 留一条
- [x] 原型先行：`ui-prototype.html` 加 `#modelChip` / `#modelPop`，CSS + 4 个 JS 补齐互斥 / 禁用 / 收起 / 关闭
- [x] `SessionPane` 加第三个同款 `FButton(MINI)` + `FPopover`，`setModelOptions(List)` 留 configOptions 接口
- [x] i18n 2 个 key；`.fx-model-foot` 复用脚注样式
- [x] 24 场景 + 960 宽验收（差异只在芯片带）、`node --check`、`mvn -o test` 72 项
- [x] 服务层透出 `session/new` 的 `configOptions` 并调用 `setModelOptions`（Models 事件 + 5 项单测）
- [x] 真窗口验收三个浮层内容（PopupProbe 出图，验完删除）；顺带修勾选 / 宽度 / 图标

## 2026-11-09 · 阶段 B 第 1 项：会话服务接线

- [x] `acp/AcpSessionService.java`：懒启动 ACP（配置加载 → launch → initialize → session/new）、
  后台 `prompt()`、`session/update` 事件化、取消与关闭；权限仍用 `denyAll()`（第 2 项再接）
- [x] `ui/shell/SessionController.java`：`Platform.runLater` 把服务事件写回 `SessionPane`，维护 `ConversationItem` 列表
- [x] `ConversationView` 流式增量 API（只重渲染末条消息，不重建整棵会话树）
- [x] `Workbench` 只在生产路径挂 controller；`FxApp.stop()` 关闭服务；预览 24 场景逐像素零回归
- [x] `AcpSessionServiceTest` 3 项（完整往返 / 取消单一终态 / 无 Agent 失败）；`mvn -o test` 72 项通过
- [x] 交互态验收：流式进行中（Stop / Working / 光标）、完成态、失败态三张离屏图；验收钩子已删除
- [x] 阶段 B 后续：流式追底与 Jump to latest（2026-11-11 落地，见文首当日条目；
  真实数据源 / 设置页读写 / 会话索引已于 2026-11-10 落地）

## 2026-11-09 · Settings 底部横线对齐原型

- [x] `SettingsPane` 三处 foot 补 `VBox.setMargin(16,0,0,0)`（Agents / Logging / About，D-017 / D-018）
- [x] readonly 横幅补 10px（D-019）；`foot()` 去掉 `HBox(8)` 双声明（CSS `-fx-spacing:10` 为唯一真源）
- [x] 逐像素验收：横线 y 452→468、foot 带平移 `DIFF 0`、7 场景 + 960 / 125% / 150%、`mvn -o test` 69 项
- [x] 文档：HANDOFF D-017~D-020、CHANGELOG、HARD-BUGS HB-040、.mem 当日流水与 MEMORY
- [x] 补全 `.agents/AGENTS.md` §6：七类根因、CSS→JavaFX 等价映射表、验收矩阵、迁移工作流（`RULES.md` §9 / `.mem/MEMORY.md` 同步）
- [x] **Check command 结果行（D-020）**：`SettingsPane.agentCheckResult` 内联显示命中 / 未命中 / 空命令结果，切换选中行收起；`settings.css` 补 `.fx-check-result-*`；原型 `settings-check-ok/fail` 场景与 `check_empty` key 同步（2026-11-12）。

## 2026-11-08 · JavaFX 侧对齐原型（本轮）

- [x] 样式分层：`fx-app.css` 拆成 `pages/*.css` + 新增 `typography.css` / `interactions.css`（`FxApp.PAGE_STYLESHEETS`）
- [x] 字号与字体收敛：等宽栈一处、字号 11 档白名单、`FButton` 去掉行内样式（`typography.css` / `FButton.java`）
- [x] `CssIntegrityTest`：token 引用、字体族位置、字号档位三条守卫
- [x] 语义 token 补齐 + 语法高亮独立色板（`theme/tokens.css`）
- [x] 行按下态 `FRows` + `pages/interactions.css`（D-006）
- [x] `FTable` 重写（列网格 / 可调列宽 / hover 1.5% / 选中）+ `SettingsPane` 迁移（D-001~D-005）
- [x] 文件树与 Git 面板横向滚动、文件树键盘导航（D-014 / D-015）
- [x] 删除状态栏 Logs 与设置页 Logging 工具条（D-012 / D-013）
- [x] 面板宽 / 抽屉高可拖动（D-010 / D-011）：`Workbench.wrapPanel` / `wrapPaneHost` 覆盖式 9px 命中带，不占布局
- [ ] 浅色主题按原型校准（原型只有深色，仍是旧蓝系配色）
- [ ] 会话内代码块语法高亮（阶段 A 遗留）

## 进度核对记录（2026-11-02）

**错因**：UI 从 Swing 迁到 JavaFX 时，旧 `ui` 包整体删除重做，但进度表沿用了「当时写完过」的勾选状态，  
于是一批 **Swing 期（或计划期）的类名**被当成 FX 期已完成。

**逐条核对结果**（用 `grep "class <名字>"` 在 `src/main/java` 全量搜过，以下 11 个类在 FX 代码里不存在）：

| TODO 曾勾成已完成                                                | 实际                                                                        |
| ---------------------------------------------------------- | ------------------------------------------------------------------------- |
| `MessageBlock` / `RichTextView` / `SystemNoteRow`          | 不存在；对应能力由 `ConversationView` + `FMessage`/`FMessageBody`/`FSystemNote` 承担 |
| `ToolActivityRow`                                          | 不存在；只有模型 `conversation/ToolActivity`，无视图                                  |
| `ComposerPanel`                                            | 不存在；输入器是 `Workbench.buildComposer()` 里的临时代码，只有排版                          |
| `DrawerPanel` / `ActivityPane` / `OutputPane` / `LogsPane` | 不存在；`FDrawer` 组件有，未挂到界面                                                   |
| `InlineApprovalBlock` / `ApprovalResultRow`                | 不存在；只有模型 `ApprovalRequest` / `ApprovalResult`                             |
| `ui/fixture` 包                                             | 不存在；预览数据在 `ui/shell/PreviewFixtures`                                      |
| 「依赖 FableUI 0.1.1」                                         | 已不成立；现为 JavaFX **27.0.1** + `release 25`                                  |

**同时确认属实**（保留原勾选）：M1 的 ACP / 日志 / i18n / 运行时全部在（见下方 M1 小节）；  
脚本 `run-app.ps1` / `run-ui.ps1` / `preview-ui.ps1` / `shot-window.ps1` / `check-i18n.ps1` 均在。

## 现状快照（2026-11-06，按文件核对）

**已经在跑的东西**：

| 能力                                        | 实现文件                                                             |
| ----------------------------------------- | ---------------------------------------------------------------- |
| 入口（JavaFX 27）                             | `App` → `FxApp`（`-Dfablecode.shot` 可导出场景图验收）                     |
| 窗口壳（EXTENDED + HeaderBar）                 | `ui/FxWindow` + `ui/titlebar/FTitleBar`、`FTitleBarButton`        |
| 工作台骨架（标题栏 / 双活动栏 / 左右面板 / 中央 / 状态栏）       | `ui/shell/Workbench`                                             |
| 面板空态（无目录 / 无会话 / 非 Git 仓库）                | `Workbench.panelEmpty(...)`                                      |
| 会话正文（消息 / 系统提示 / 错误块 / 审批块 / 工具行）          | `ui/conversation/ConversationView`、`ApprovalView`               |
| 输入器（Agent / 权限档位 / Send↔Stop / 快捷键提示）     | `ui/shell/SessionPane`                                           |
| 多页签（会话 / 文件 / 设置 + 空态）                   | `ui/shell/Workbench`、`FilePane`、`SettingsPane`                  |
| 左栏（文件树 / 会话列表 / 分支条 / 空态）               | `ui/shell/WorkspacePanelView`、`SessionsPanelView`               |
| 右栏 Git 面板（分支 / 变更分组 / clean / norepo）     | `ui/shell/GitPanelView`                                          |
| 设置页（Agents / Logging / About + 只读 / 脏 / 校验 / 空） | `ui/shell/SettingsPane`                                          |
| 底部抽屉（Activity / Output / Logs + 过滤 / Follow） | `Workbench`（`FDrawer`）                                          |
| Markdown（段落 / 标题 / 列表 / 围栏代码 / 行内代码 / 加粗） | `conversation/MarkdownRenderer` + `markdown/MarkdownParser`      |
| 代码块（语言 + Copy + 横向滚动）                     | `ui/components/FCodeBlock`                                       |
| 图标（Lucide 几何 + 主题色）                       | `ui/icon/LucideIcon`、`FIconRegistry`                             |
| 主题 token / 配色守卫                           | `ui/theme/*` + `ThemePaletteTest`                                |
| 预览数据                                      | `ui/shell/PreviewFixtures` + `WorkbenchModel`（`-Dfablecode.preview=`） |
| ACP 协议层 / 日志 / i18n / 运行时                 | `acp/*`、`logging/*`、`i18n/*`、`runtime/*`（M1，完整）                  |

**还没有的东西**：

界面侧（阶段 A 已完成，剩评审微调）：

- 会话内代码块语法高亮（文件页签已有着色，会话内仍单色）
- 真实窗口层验收（系统按钮 / EXTENDED 装饰）——只在必须时抓屏

逻辑侧（阶段 B，UI 评审后再接）：

- 会话服务接线（发消息、流式入正文、取消）
- 权限往返（行内审批块 → `AcpPermissionHandler`）
- 文件树 / 会话列表 / Git / 分支的真实数据源
- 设置页读写持久化
- [x] 流式追底 / 上滚暂停 / Jump to latest（2026-11-11 落地，见文首当日条目）
- 状态栏 `Logs` 按钮的真实行为

## 下一步执行顺序（**UI 先做齐，逻辑后接**）

> 用户 2026-11-02 定：先把界面做齐全（所有页面 / 面板 / 状态，对齐原型），**再**考虑真实功能接入。
> 理由：界面是评审对象，逻辑一接进来，改版成本会翻倍；而且没画完的状态最容易在接逻辑时被"顺手发明"。
> UI 阶段允许用**预览数据**（`ui/shell/PreviewFixtures`，只在 `-Dfablecode.preview=` 下加载），
> 但不许把预览数据接到生产路径（`UI_DESIGN.md` §12）。

### 阶段 A · 把 UI 做齐（已完成 2026-11-06）

按「原型里已有的场景」推进，每个都先用 `-Dfablecode.shot` 导出场景图并和原型并排核过再往下走：

1. [x] **抽屉（Activity / Output / Logs）**——`Workbench` 底部抽屉，Logs 含级别 / 通道过滤、Follow、计数、清除。
   折叠态按原型**完全隐藏**，入口是状态栏按钮。
2. [x] **行内审批块 + 审批结果行**（`ui/conversation/ApprovalView`；真实 `ApprovalRequest.options()`）。
3. [x] **工具活动行**（`ConversationView`：状态点、耗时、可展开详情）。
4. [x] **文件树 + 会话列表 + 分支条**（`WorkspacePanelView` / `SessionsPanelView`；分支浮层搜索）。
5. [x] **多页签**（`Workbench` 页签管理 + `FilePane`；空态 `emptyPane`）。
6. [x] **设置页**（`SettingsPane`：Agents / Logging / About + 编辑弹窗 + 只读/未保存/校验失败/空列表）。
7. [x] **输入器交互的视觉部分**（`SessionPane`：Enter/Shift+Enter 提示、Send↔Stop、Agent 选择器与权限档位芯片）；
   真实发送留到阶段 B。
8. [x] **Git 面板内容**（`GitPanelView`：分支 / Staged / Unstaged / Untracked / 干净 / 非仓库）。
9. [x] **场景全量复现 + UI 验收**：24 个场景已逐一离屏核对（1424×892）；
   960×640 与 125% / 150% 缩放也已核对（2026-11-06，`-Dfablecode.shot.size=960x640`、`-Dfablecode.shot.scale=`）。
   这一轮修掉三处 960 宽行内截断：输入器操作栏（Send 变「Se…」，`SessionPane`）、
   文件页签头部（Modified / Copy path 被削，`FilePane`）、设置页「说明 + 控件」行（分段控件变「E… W…」，`SettingsPane`）。
   仍待做的只有**真实窗口层**（系统按钮 / EXTENDED 装饰）验收，需要抓屏，按需再跑。

### 阶段 B · 接真实逻辑（UI 评审通过后）

1. [x] **会话服务接线**（2026-11-09 已落地）：`AcpClient` → 消息流（发送 / 流式追加 / 取消 / 失败态），输入器随状态切 Send/Stop。
2. [x] **权限往返**（2026-11-10 已落地）：行内审批块 → `AcpPermissionHandler`（批准 / 拒绝 / 取消 + 审计日志）。
3. [x] **文件树 / Git / 分支**接真实数据源（2026-11-10 已落地：`WorkspaceService`、`GitService`、后台扫描）；
   会话列表 / 会话索引同日落地（`SessionIndex`；2026-11-11 起支持 `session/load` 恢复续聊）。
4. [x] **设置页读写**（2026-11-10）：`acp/acp.json` 原子写入 + `.bak` + mtime 冲突检测 + 只读降级。
5. [x] **持久化**（2026-11-11）：`data/settings.json`（默认根目录 `~/.fablecode/data/`，可被 `-Dfablecode.home` 覆盖）存窗口几何 / 面板抽屉布局 / 上次工作区 / 日志偏好；
   `SettingsRuntime` 启动套用日志，设置页 Logging 保存后级别与缓冲即时生效；
   标题栏项目菜单 `Open folder…` 可切换工作区（关闭旧页签、用新 cwd 重开会话）。
   菜单同时列出最近 5 个工作区（原型 `project` 场景）。
6. [x] **流式细化**（2026-11-11）：追底 / 上滚暂停 / Jump to latest。

> 规则不变：**原型里没有的界面或状态，先补 `design/ui-prototype.html`（含 `#场景` 入口），确认后再写 Java**；  
> 空态 / 加载态 / 错误态同样算界面（`UI_DESIGN.md` §16.5 第 0 步）。

## 2026-11-02 全量 UI 校验（对照 design/ui-prototype.html）

> 结论：**外壳几何与配色已对齐，主体内容尚未接线**。

已对齐（实机 1440×900 采样）：标题栏 40 / 活动栏 48 / 左面板 256 / 右面板 288 / 页签栏 36 / 状态栏 24 /  
消息列与输入器 840 / 背景层级 `#17181C`·`#1C1D22`·`#23252C` / 主色 `#7B7FF6`。

- [x] **`FButton.Variant.BARE`（无底无边内联按钮）**：状态栏与代码块 `Copy`（原型 `.copy-btn`）用它。
  `BARE` 常态透明、悬停出 raised 底、按下 **sunken**、圆角 4、padding 0 7、**cursor hand**（显式，不靠继承）。
  **注意与已删的 `.btn-quiet` 区分**：内容区的次级行动仍用 `DEFAULT`。
- [x] **三列宽度分配（HB-031）**：左右面板固定宽（`FSidePanel` 的 min=pref=max），中央区弹性
  （`HGrow=ALWAYS` + `prefWidth=0`）。修掉「展开右栏 → 左栏 256→175、页签左移 72」的跳动。
  待做：接 `FSplitter` 时只放开面板 `max` 与拖动改 `pref`；空间不足时的「先收右、再收左」降级策略。
- [x] **状态栏三个 `.sb-btn`（`Workbench.statusButton`）**：Logs / Activity / Git，各带 13px Lucide 图标 +
  `-fx-graphic-text-gap: 5` + `FButton.Size.TINY`（20 / 11.5）+ `.on` 态（accent-soft 底 + accent-text 文字，
  由抽屉/右栏的 `collapsedProperty` 驱动）。右侧组间距 12、右内边距 8。**顺带删掉原型里没有的「JavaFX 27」标签**。
  字号只能靠尺寸档：`FButton.applySize` 用行内 style 写字号，CSS 盖不住（HB-027）；结构/图标/状态一起对表（HB-028）。
  再现两处：**鼠标点击不留边框**（`:focused` 透明 / 仅 `:focus-visible` 画，HB-029）、
  **按钮在 24 栏内严格居中 2/2**（顶部分隔线改背景层，border 会吃掉 1px 内容高度，HB-030）。

本轮已修：**内容区的**「无底无边」按钮已删（原型删了 `.btn-quiet`，组件侧同步删 `FButton.Variant.QUIET`；工具性内联按钮另立 `BARE` 变体，见下条）、组件内中文字面量走 i18n、  
演示假数据删除（改空态）、标题栏 38→40、活动栏指示条左右对称（HB-022）、图标几何对齐 Lucide（HB-024/025）、  
标题栏底线贯通（HB-026）、活动栏分隔线恢复（HB-023）。

## M1 · ACP 原型（已完成，2026-10-26；2026-11-02 复核仍在）

- [x] **M1-1** 不依赖 GUI 的 ACP 命令行原型（`acp/` + `runtime/FableCodeCli`）：`AcpProcessManager`、  
  `AcpStderrPump`、`AcpConnection`/`AcpClient`、`protocol/`、`AcpRequestManager`、`AcpPermissionHandler`
- [x] **M1-2** 文件日志：`app` / `acp` / `agent-stderr` / `process` 通道落盘（异步队列、脱敏、轮转）
- [x] **M1-3** i18n 门面（`I18n` / `I18nKeys` / 英文资源）
- [x] **M1-4** 从 `acp/acp.json` 加载 OpenCode 配置并完成一次 ACP 往返
- [x] **M1-5** 验收：初始化 / 会话创建 / 消息往返 / 权限 / 取消 / 异常 / 日志 / i18n / 配置来源 / 退出清理

> M1 是纯 Java 层，不受 UI 重做影响；`mvn -o test` 里 ACP 用例在无 `opencode` CLI 时自动跳过。

## M2 · JavaFX 工作台重建（进行中，见顶部现状快照）

### 已完成（每个都能指出文件）

- [x] 入口 `App` → `FxApp`（JavaFX 27.0.1 / release 25），`run-app.ps1` 可用
- [x] 窗口壳 `FxWindow`（EXTENDED + HeaderBar）、`FTitleBar` + `FTitleBarButton`
- [x] 工作台骨架 `ui/shell/Workbench`：双活动栏 / 左右面板 / 中央页签栏 / 状态栏；默认左开右收
- [x] 面板空态 `Workbench.panelEmpty`（无目录 / 无会话 / 非 Git 仓库）
- [x] 会话正文 `conversation/ConversationView`：消息 / 系统提示 / 错误块 + 限宽 840 + 滚动
- [x] Markdown `conversation/MarkdownRenderer`（段落 / 标题 / 列表 / 围栏代码 / 行内代码 / 加粗）
- [x] 主题 token、配色守卫 `ThemePaletteTest`、图标 `LucideIcon` + `FIconRegistry`
- [x] 预览入口 `-Dfablecode.preview=` 与验收用的 `-Dfablecode.shot=`（场景图导出）

### 待做（阶段 A · UI，按执行顺序）

- [x] **底部抽屉**（`Workbench.buildDrawer`）：`FDrawer` 已挂到中央区底部，Activity / Output / Logs 三页签
  （图标 clock / terminal / scroll）+ 折叠按钮；折叠态按原型**完全隐藏**，入口是状态栏 `Logs` 按钮。
  内容：三页签空态 + 预览数据（`-Dfablecode.preview=drawer` 或 `standard`），Logs 过滤 / Follow / 计数 / 清除已做。
- [x] 行内审批块 + 审批结果行 + 工具活动行（`ApprovalView` + `ConversationView`）
- [x] 文件树 / 会话列表 / 分支条（`WorkspacePanelView` / `SessionsPanelView`）
- [x] 多页签（`Workbench`）与代码文件页签（`FilePane`）
- [x] 设置页（`SettingsPane`：Agents / Logging / About + 编辑弹窗 + 四种设置状态）
- [x] Git 面板内容（`GitPanelView`：分支 / Staged / Unstaged / Untracked / 干净 / 非仓库）
- [x] 输入器交互的视觉部分（`SessionPane`：Send↔Stop 外观、Agent 选择器、权限档位芯片）
- [x] 场景全量复现与 UI 验收（24 场景 × 1424×892 / 960×640 / 125% / 150% 全部离屏核对；真实窗口层另计）

### 待做（阶段 B · 真实逻辑，UI 评审通过后再接）

- [x] 会话服务接线（发送、流式追加、取消、失败态；草稿隔离留后续）
- [x] 权限往返（行内审批 → `AcpPermissionHandler`）：`AcpSessionService` 权限处理器 + `SessionController` 结果行；
  取消 / 关闭会唤醒等待线程；单测 3 项
- [x] 文件树 / Git / 分支的真实数据源（`WorkspaceService` + `WorkspaceModelMapper`，生产后台扫描）
- [x] 会话列表的真实数据源（会话索引，2026-11-10；2026-11-11 起支持恢复续聊）
- [x] 设置页读写（`acp/acp.json` 原子写入 + `.bak` + 冲突检测；2026-11-10）
- [x] 流式追底 / 上滚暂停 / Jump to latest（2026-11-11）
- [x] 工具活动接真实数据（2026-11-11）：`tool_call` / `tool_call_update` → `ToolCallState` 事件 →
  `ToolCallEntry` 增量合并；会话流「文字 → 工具段 → 文字」分段；Activity 抽屉按 ID 原地刷新，
  Output 抽屉接脱敏 stderr（上限 2000 行）
- [ ] 状态栏 `Logs` 按钮行为与日志降级提示
- [x] Logs 抽屉实时追加 ring buffer 日志；支持 Follow / Clear（2026-11-12）
- [x] Agent 细粒度状态：Connecting / Thinking / Running tool / Waiting approval / Cancelling / Ready / Failed（2026-11-12）

## M3 · 审批与活动（UI 已完成，逻辑待接）

- [x] 行内权限审批块 + 审批结果行（`ApprovalView`；真实 `ApprovalRequest.options()`）
- [x] 活动列表（抽屉 Activity 页签，按工具 ID 原地更新）
- [x] 错误/通知展示组件：`FErrorBlock`（标题 + 影响 + 可选详情 + 动作区；已接进 `ConversationView` 的标题/影响两段）、
  `FSystemNote`（info / warn / error 三档，分支切换成功 / 风险 / 失败事件已接）
- [x] 权限批准/拒绝往返、取消处理、审计日志（`AcpSessionService` + `SessionController`，2026-11-10）

## M4 · 持久化、Git 面板与 Agent 配置 GUI（UI 骨架优先）

### UI

- [x] Agent 配置页面：列表、表单、启用/禁用、设为默认、只读降级提示（`SettingsPane`）
- [x] Git 面板：分支、暂存/未暂存分区、空工作区与错误态（`GitPanelView`）
- [x] 设置入口与设置页导航骨架（`SettingsPane`）

### 逻辑（UI 评审后）

- [x] 会话索引持久化（`data/sessions.json`，2026-11-10）
- [x] 日志偏好持久化（2026-11-11）
- [x] 上次工作区持久化 + 标题栏 `Open folder…` 切换（2026-11-11）
- [x] 最近工作区列表（原型 `project` 场景 + 菜单 Recent 分组；最多 5 个，无清空动作）
- [x] Git 大输出读取防阻塞：`GitService.readCommand` 并行排空 stdout / stderr；
  `GitReadStatusTest` 验证 1200 文件 / 1200 分支 / 非仓库；完整测试 157 项、4 跳过。
- [x] Git 自动刷新：`Workbench` 五秒 Timeline + `WorkspaceRefreshGate`，定时跳过在途扫描、手动合并一次补刷，目录版本 / close 过滤旧结果；共享快照只更新变化区域。
- [x] 树状态保留：`WorkspacePanelView.setFiles` + `FFileTree.captureViewState/restoreViewState`，不变不重建，变更保留展开 / 选择 / 滚动，切目录先清空。
- [x] 验证：`WorkspaceRefreshGateTest` 4 项；完整 162 项、0 失败、4 跳过；生产入口离屏 / 真窗口定时刷新探针各 6 项。
- [x] Git 刷新偏好接入 `AppSettings.Git`：`enabled` 控制定时器，`statusRefreshIntervalSec` 限制 2–300 秒并即时配置定时器；手动刷新仍可用。单测覆盖默认 / 落盘 / 限制。
- [ ] 人工大仓库性能、滚动位置及 Git 偏好修改后的真窗口走查。
- [ ] 设置页 Agent 配置读写（增删改 / 启用禁用 / 设默认 / 外部修改检测 / 只读降级）

## M5 · 分支快捷切换（UI 骨架优先）

### UI

- [x] 分支选择浮层：搜索、本地分支列表、当前分支高亮（`WorkspacePanelView`）
- [x] 切换确认框与失败摘要：`Workbench.requestBranchSwitch` / `WorkspacePanelView.showBranchError`（2026-11-11）
- [x] 分支名中间省略与 tooltip：`WorkspacePanelView` / `Workbench.branchCompareLabel`

### 逻辑（UI 评审后）

- [x] 分支切换与复检：`GitService.switchBranch` / `WorkspaceService`；`SessionController.isBusy` 阻止运行与取消未收尾时切换
- [x] 文件树 / Git 刷新与系统提示：`Workbench.performBranchSwitch` / `SessionController.branchSwitched`，不重建会话
- [x] `GIT` 请求 / 结果 / 耗时与阻止日志：`GitService` / `Workbench`
- [x] 验证：`GitBranchSwitchTest` 7 项；完整测试 154 项（0 失败 / 4 跳过），生产入口离屏探针 15 项、真窗口 16 项、三档缩放
- [ ] 后续走查：大量分支浮层滚动、完整人工键盘路径；浅色主题视觉仍待统一校准

## M6 · 便携版（后续）

- [x] JDK 25 的 app-image：`scripts/package-portable.ps1` → `dist/FableCode`（内嵌 25.0.4.1，jlink 裁剪后 61.5 MB）
- [x] 发布说明：`docs/RELEASE-0.1.0.md`（含首轮验收记录与已知限制）
- [x] 首轮验收：含空格路径启动、无外部 JDK、离屏出图、关窗后子进程退出、data 落在映像根（`-Dfablecode.home=$ROOTDIR` 覆盖默认 `~/.fablecode`，优先级最高）
- [x] jlink 裁剪运行时：10 个模块，整包从 134.7 MB 降到 61.5 MB，裁剪后回归通过
- [x] 便携版首次启动保持空工作区（不把安装目录当工作区），只禁用发送并提示打开文件夹
- [ ] 手工验证：便携版选文件夹后能正常扫描、发送与恢复历史会话
- [ ] 全新未安装 JDK 的 Windows 虚拟机复验
- [ ] 应用图标与代码签名（JavaFX 模块化部署另行评估）
- [ ] 只读目录降级与 `acp/` 首次创建的手工验收

## 其他 / 流程

- [x] `docs/HANDOFF.md` 已按 JavaFX 现状重写（2026-11-06）
- [ ] 选定 LICENSE 协议并替换占位文本
- [ ] 同步维护 README / DEVELOPMENT / HANDOFF / `.mem`

> 历史条目（FableUI 期，框架已移除，仅作追溯）：TD-001 按钮字号一致性、`FButtonUITest` 像素等价用例、  
> ADR-017 等结论针对 Swing 版 `FButtonUI`，对当前 JavaFX 侧不适用，不再列为待办。
