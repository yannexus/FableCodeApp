# FableCode 交接报告

## 会话选区光标 + 拖选背景闪烁（2026-11-30）

- 现象：用户上传九列表格 + 下方段落截图，指出可选区域的鼠标仍是箭头，红圈段落拖动选中时蓝色背景会闪、有时不出现。
- 光标修法：`FTextSelection` 在 `collect` / `collectFlow` / `labelRun` 给 `TextFlow`、流内 `Text`、`Label`、`LabeledText` 统一设 `Cursor.TEXT`；`bindScene(scene)` 与无选区时的 `refresh()` 立即 `collectRuns()`，内容首次出现就带光标，不等第一次点击；`FMessageTable.Cell` 外层 `StackPane` 也设 `TEXT`，覆盖单元格 padding。
- 补（用户第二次截图仍为箭头）：只设节点 `cursor` 不够。`FSplitter.finishDrag` 把 `Scene` 光标恢复成 `Cursor.DEFAULT`，场景级光标会压住所有子节点，之后整个应用只剩箭头；另外段落 `TextFlow` 宽度只到文字，行尾留白落到 `FMessageBody` 时原先没有文本光标。已修 `FSplitter` 恢复 `previousSceneCursor`（通常 `null`）、`FMessageBody` 设 `Cursor.TEXT` 兜底。新增 `FSplitterCursorTest` 2 项。
- 闪烁根因与修法：旧 `drawSelection` 每帧先 `getElements().clear()` 再逐 run `add`，连续拖动存在“已清空、尚未画完”的中间帧；同一区间反复重建 `Path`；流式重建时 `collectRuns` 收集为空会直接 `clear()`。现改为整帧缓冲——`appendRange` 只写 `List<PathElement>`，`drawSelection` 用 `Map<Pane, List<PathElement>>` 拼完整帧后逐宿主 `setAll` 原子替换；记录 `drawnFrom / drawnTo`，同区间直接复用；`next` 与 `runs` 同时为空（重建瞬态）时保留上一帧；收集为空不再清除选区。
- 验证：`FTextSelectionTest` 17 项（新增 `selectableTextUsesTextCursor`、`selectionFramesStayVisibleAcrossDragAndTransientRebuild`）、`FMessageTableTest` 4 项、`InlineCodeVerticalAlignTest` 1 项、`FSplitterCursorTest` 2 项通过；全量 `mvn -o -pl fableui,app -am test` 619 项（FableUI 83 / app 536），0 失败 / 0 报错 / 5 项既有跳过。
- 未覆盖：离屏测试能证明每一帧 Path 非空、光标已设，但不能复现真机合成器的“闪”这一视觉现象；需重启应用在真实九列表格 + 段落上验收。当前 6 个文件（4 个源文件 + 2 个测试）未提交，HEAD 仍为 `3f8bc7a`，未推送。
- 文档：`docs/UI_DESIGN.md` §6.2、`docs/HARD-BUGS.md` HB-085、`.agents/TODO.md`、`.mem/2026-11-30.md`、`.mem/DOC-REVISIONS.md`。

## 会话表格文字垂直居中 + 单字体 TextFlow 选区高亮（2026-11-30）

- 现象：用户指出表格文字偏上、选中背景偏下，表格内容没有在行内垂直居中；随后要求覆盖所有 session 渲染视图里的同类问题。
- 表格根因：`FMessageTable` 原先把 `TextFlow` 直接作为 `GridPane` 子节点，GridPane 默认 `fillHeight=true` 把它拉满整行，而 TextFlow 永远从顶部排版；`Valignment` 因节点已填满高度而不产生位移。离屏 63px 行内单行 TextFlow 被拉到 63px，文字从 y=6 开始。
- 表格修法：新增 `Cell`（`StackPane box` + `TextFlow flow`），`box` 承担 `f-message-table-cell` / 表头 / 最后一行样式、padding、min-height、底色与边框并 `setAlignment(CENTER)`；`flow` 只排版，`maxHeight=USE_PREF_SIZE`。GridPane 改挂 `box`，保持 `fillWidth/fillHeight=true`、`Hgrow ALWAYS`、`Valignment CENTER`；表头 / 数据行 / 流式追加 / 删行 / `plainText` / `update` 全部走 `Cell`。修复后 63px 行 `top=23.0 / bottom=23.5`，29–30px 行 `top=6 / bottom=7.5`。
- 选区根因：`TextFlow.getRangeShape` 只给排版行盒（表格 16.51px、段落 17.78px），单字体 `Text.rangeShape` 会上下各多约 1px 抗锯齿边（18.51 / 19.78px）；旧 `collectFlow` 对所有 TextFlow 都用 `fontLineHeight` 截平，单字体段也被削边。只有「正文 + 行内代码」混排行才需要截平。
- 选区修法：`collectFlow` 只用 `mixedCodeAndText(flow)` / `isInlineCode(Text)` 判断是否需要截平；所有 run 共用一条垂直规则——顶边 = 行盒顶边 − `BAND_TOP_INSET=2.0`，底边 = 行盒底边。绘制顺序固定为「`clampBand` 先截平、`padBand` 再统一上扩 2px」，不按 TextFlow / Label / 代码块分别设 lift 常量。`BAND_SLACK=2.5` 避免误裁混排行的抗锯齿余量；曲线 Path 原样保留。
- 全量排查：段落 / 标题 / 列表由通用 TextFlow 规则覆盖；代码块正文、工具行名称 / detail、系统提示、错误块、文件 chip、消息作者 / 时间都是 `Label`，`labelRun` 的 `bandHeight=0` 已覆盖；工具行、文件 chip、系统提示用 `HBox + CENTER_LEFT`；审批 / 提问结果行已有 `fillCrossAxis(false)`，副标题为空不占行；审批 `kv` / 头部是首行顶部对齐，未改动。表格是唯一被 GridPane `fillHeight` 拉伸的 TextFlow 容器。
- 验证：`FMessageTableTest` 4 项（新增 `shortCellStaysVerticallyCenteredInTallRow`）、`FTextSelectionTest` 15 项（新增 `paragraphSelectionKeepsFullLineBox` / `tableCellSelectionKeepsFullLineBox` / `codeBlockSelectionLeavesTopGap`）、`InlineCodeVerticalAlignTest` 1 项，共 20 项通过；全量回归 618 项，0 失败 / 0 报错（5 项既有跳过）。离屏 `app/target/smoke/code-lift.png` / `table-lift.png` 目视代码首行与 `ChatPanel.java` 单元格不再贴上沿；代码与表格的蓝底顶边都高于文字排版顶边 2px。
- 文档：`docs/UI_DESIGN.md` §6.2、`docs/HARD-BUGS.md` HB-083 / HB-084、`.agents/TODO.md`、`.mem/DOC-REVISIONS.md`、`.mem/2026-11-30.md`。
- 补充（同日二次反馈）：代码正文 `Label` 蓝底顶边与文字顶边原来完全重合、表格只有 1px；对称补边无效。最终收敛为与容器无关的统一标准：所有选区顶边统一上扩 2px，删除按容器的 3 / 2px 常量，撤掉上下对称补 1px。未覆盖：真机 100 / 125 / 150% 缩放与浅色主题；表格单元格同时含正文 + 行内代码时仍按混排规则截平，需真机确认。
## Agent 活动分项 / detail 选中文字下沉（2026-11-30）

- 现象：用户指出 Agent 活动分项（含展开的 detail）文字看起来仍靠下；鼠标选中时字脚与蓝色选区底边重合，从左往右选中尤其明显。
- 根因：`FTextSelection.labelRun` 对 `Label` 里的 `LabeledText` 复用 TextFlow 的 `bandHeight`（`Text("Xg")` 字体单行高），`clampBand` 从行盒左上角截平。Label 行盒不等于字体单行高：13px 名称 Label 行盒 18px / 单行高 16.5px，底部削 1.5px；12px Consolas 三行 detail 每行行盒 16px / 单行高 12px，底部削 4px，导致蓝底紧贴字脚、文字视觉下沉。
- 修法：`labelRun` 传 `bandHeight=0`，Label 直接使用 `LabeledText.rangeShape` 的完整行盒；`clampBand` 只保留给 TextFlow 的混排行盒（行内代码深下降撑高场景，HB-069 仍有效）。`Run.bandHeight` 与 `clampBand` 注释写明 0 的语义。
- 验证：`FTextSelectionTest` 新增 `labelSelectionKeepsFullLabelLineBox`，分别选中单行工具名与三行 detail，断言高亮高度不小于 `LabeledText` 行盒；`FTextSelectionTest` 12 项、`InlineCodeVerticalAlignTest` 通过。离屏量得修复前名称蓝底 17px / 文本行盒 18px，修复后蓝底 18px、字脚上下各 3px；detail 每行恢复 16px 行盒，不再每行削 4px。
- 文档：`docs/UI_DESIGN.md` §6.2；`.mem/DOC-REVISIONS.md`；`docs/HARD-BUGS.md` HB-082；`.agents/TODO.md`；`.mem/2026-11-30.md`。
- 未覆盖：真机 100 / 125 / 150% 缩放、浅色主题、超长多行 detail 横向滚动时的高亮跟随未走查。
## 行内代码与正文的垂直居中（2026-11-30）

- 现象：用户指出正文里的紫色行内代码（文件名、命令、`com.fableui.ui.*` 之类）看起来「只有底部对齐」，没有和中文处在同一条垂直中线上。
- 根因：行内代码 12.5px 等宽字体与正文 14px 共用**基线**。两种字体的可见墨迹高度差得多（正文墨迹约 11px、代码约 8px），共用基线就必然底部齐、中心不齐——视觉上就是「代码沉底」。字体度量盒差值是 2.3px（正文视觉中线在基线上方 5.33px、Consolas 12.5px 只有 3.03px）。
- 修法：`FMessageBody.appendInline` 给行内代码 `Text` 设 `translateY = -1.2`。**取 1.2 而不是度量盒算出的 2.3**：等宽字体的可见墨迹比度量盒小一圈，抬 2.3 会反过来显得上浮。用离屏 A/B 三档对照确定——0.8 偏低、1.6 偏高、1.2 与正文中心重合。
- 为什么用 `translateY`：`Text.baselineOffset` 是只读的（由字体度量算出），改不了；`translateY` 不参与行高、不影响折行，而选区高亮是从 `Text.rangeShape` 经 `localToScene` 映射的，会跟着一起移动，不会错位。
- 验证：新增 `InlineCodeVerticalAlignTest`——用颜色把两段墨迹分开（代码 #B9BCFF / 正文 #D9DBE1），分别求上下沿与重心，断言「代码墨迹不越出正文墨迹上下沿（容差 1.5px 留给 `/` `_`）+ 重心差不超 1.5px + 节点确实带 -1.2 抬升」。全量 **FableUI 81 + app 529，0 失败**；离屏 `outputs/inline-code-centered.png`（3 倍放大）目视三行代码与中文中心重合。
- 未覆盖：真机 100 / 125 / 150% 缩放与浅色主题未走查；若换字体栈或改字号，1.2px 需要重新比对（测试会守住底线但不会替你选最优值）。未提交 / 未推送。

## 列表序号折行与缩进不一致修复（2026-11-30）

- 现象：用户截图指出两处排版错误——① 部分有序列表的序号小数点被挤到下一行（如 `2` 与 `.` 分处两行）；② 部分圆点后正文缩进与其它项不一致。
- 根因：`FMessageBody.listItem` 里标记 TextFlow 与正文 TextFlow 都是 `shrink=1`，长正文把标记列压到接近 0 宽，`"2."` 被折成两行；标记列宽度随内容浮动，短行 / 长行、一位数 / 两位数序号的正文左缘各不相同。
- 修法：标记单独成列，`minWidth=20`、`shrink=0`、右对齐，与正文固定 2px 间距 → 圆点与 1–2 位序号的正文左缘统一在 22px（实测 16 行全部 contentX=22/42/62，两位数序号不再整体右移）。列宽取 20 而不是 18：`"10."` 在 14px 下约 20px，18 会让第 10 项起正文右移 2px，那正是「缩进不一致」的残留。
- 嵌套：`MarkdownBlock.ListItem` 增加 `depth`；`MarkdownParser.listDepth` 用缩进栈按「相对上一项」判定层级（2 空格与 4 空格都只算一层，上限 4），每层再加 20px；段落 / 标题 / 表格 / 围栏都会清空缩进栈。
- 顺带修掉的 bug：`MarkdownRenderer.renderIncremental` 原来把尾块也算进「已渲染前缀」比较，流式时尾段落 / 尾列表项一分片一变就退化成整表重建（节点全换、选区与滚动被重置）；改为只比较除尾块以外的前缀，并新增 `FMessageBody.updateLastListItem` 就地改正文——但**标记文案或层级变化时必须重建该行**，否则旧序号 / 旧缩进会留在行上。
- 顺带修掉的既有红灯：上一提交把输入器键位从 `setOnKeyPressed` 改成 `addEventFilter`（默认 Ctrl+Enter 发送 / Enter 换行）后，6 个测试类仍在按旧键位断言或直接调 `getOnKeyPressed()`，全量 15 项报错。按新默认键位更新测试（发送类改为 Ctrl+Enter，`getOnKeyPressed().handle(...)` 改为 `fireEvent`，让 filter 真正跑到）。
- 验证：`MarkdownParserTest` 25 项（新增嵌套 / 4 空格 / 段落重置 3 条）、`FMessageBodyListTest` 3 项（新增标记列与缩进断言）、`StreamingIncrementalRenderTest` 6 项（新增尾部增长就地更新、层级变化重建 2 条）；全量 **FableUI 81 + app 528，0 失败 / 0 错误**。离屏 `outputs/list-layout-probe.png` 目视 1–12 项序号未折行、各级缩进呈稳定阶梯。
- 未覆盖：真机 100 / 125 / 150% 缩放与浅色主题未走查；三相及以上序号（≥100 项）仍会把标记列撑宽，属已知边界。未提交 / 未推送。

## 消息正文支持 GFM 管道表格（2026-11-30）

- 根因：`MarkdownParser` 只有段落 / 标题 / 列表 / 围栏代码四种块，表格行被 `flushParagraph` 用空格拼成一段，看起来就是「表格没渲染」。
- 解析：新增 `MarkdownBlock.Table(header, rows, aligns)`；`MarkdownParser` 识别「表头行 + 分隔行」且列数一致才建表，支持 `:---` / `:---:` / `---:` 对齐、`\|` 转义、行内代码里的 `|` 不分列；数据行缺列补空、多列截断；没有分隔行时保持普通段落。流式中间态在分隔行到齐后才切换成表格。
- 渲染：新增 `FMessageTable`（`GridPane` + `TextFlow` 单元格），列数 ≤ 6 时按内容权重铺满正文宽，> 6 时表格内横向滚动（每列 96–240px）；表头 `fill` 底 + 次级色 600 字重，行间 1px `border-lighter`，外框 `border-light` + 6px 圆角；单元格用 `Text` 进入会话统一选区，不做表格 Copy 按钮。
- 流式：`FMessageBody.updateLastTable` + `MarkdownRenderer` 尾块分支就地更新文字 / 追加行；列宽在首次构造时锁定，追加行不左右抖动。
- 原型与文档：`design/ui-prototype.html` 标准会话加示例表格，`design-04-conversation.css` 加 `.md-table`；`docs/UI_DESIGN.md` §6.2 同步支持范围与规格；`PreviewFixtures.standard()` 加同一张示例表。
- 验证：`MarkdownParserTest` 19 项、`FMessageTableTest` 3 项、`StreamingIncrementalRenderTest` 2 项通过；`mvn -o -q -pl app -am -DskipTests compile` 通过；离屏 `target/smoke/table-standard.png`（1280×1200）目视表头 / 对齐 / 行线正常。
- 未覆盖：真机 100 / 125 / 150% 缩放、7 列以上横向滚动的实际观感、浅色主题未走查；未提交 / 未推送。

## 浮层自动宽度改为菜单行驱动 + 右键菜单去图标（2026-11-30）

- 宽度：`FPopover` 自动宽度改为只按菜单行（body）量，标题行不参与；上限 `MAX_WIDTH=360`，且不超过承载层可用宽度；标题超长单行省略。`PopoverItem` 首选宽度改为按图标 + 文字 + 快捷键 + 勾选计算（原先内容列宽度绑定到按钮自身，导致首选宽恒被最小宽 150 压住，浮层只能被标题撑宽）。
- 固定宽度不受影响：`width(...)`（输入器芯片 240 / 分支浮层 360 / 日志过滤跟触发器同宽）保持原样。
- 右键菜单：会话列表（`SessionsPanelView`）与 Git 面板（`GitPanelView`）的行图标全部去掉，传 `null`。
- 原型：`design/prototype/css/design-06-popovers.css` 给 `.popover` 加 `max-width:360px`、标题单行省略。
- 验证：`FPopoverAutoWidthTest`（新增 2 项）、`FPopoverActiveItemTest` 3 项、`FPopoverOverflowTest` 5 项、`PopoverItemDescriptionTest` 2 项通过；`mvn -pl app -am -DskipTests compile` 通过。
- 未覆盖：真窗口下各菜单的实际观感（长标题 / 长菜单行 / 多选右键菜单）与 100 / 125 / 150% 缩放未走查。未提交 / 未推送。

## 输入器换行光标修复 + 状态栏空闲兜底（2026-11-30）

- 换行：`SessionPane.onComposerEnterKey` 的换行分支由 `setText` 拼接改为 `input.replaceSelection("\n")`——`setText` 会把光标重置到 0（行首），`replaceSelection` 会替换选区并把光标放到插入文本之后。纯 Enter 又会命中 TextArea 默认换行行为导致「一次换两行」，因此发送 / 换行从 `setOnKeyPressed` 改为 `KEY_PRESSED` filter（先于默认行为执行并 consume）。
- 状态栏：`Workbench.updateStatus` 空闲回退补 `Ready`——无页签（有项目时）、文件预览缺失、会话有消息时不再写空串；无项目仍 `No project open`，空会话仍 `Ready · no messages yet`；后台任务仍优先。
- 验证：`SessionPaneKeyBindingsTest` 2 项（含新增光标断言 `he\nllo` / caret=3）、`WorkbenchStatusTaskTest` 2 项通过；未跑全量测试。
- 未覆盖：真机输入法 / 高 DPI 下的换行光标与状态栏显示未走查。未提交 / 未推送。

## 输入器默认键位重定：Ctrl+Enter 发送 / Enter 换行（2026-11-30）

- 需求：默认快捷键改为 `chat.send=CTRL+ENTER`，`chat.newline=ENTER`。
- 改动：`app/src/main/resources/key_set.json` 内置默认重定（`chat.send` = Enter + CTRL、`chat.newline` = 纯 Enter，即 Enter 换行 / Ctrl+Enter 发送）；`SessionPane` 相关注释、`PreviewFixtures` 预览文案、两份 i18n bundle、`design/` 原型文案同步。
- i18n：`ui.composer.hint_idle` / `ui.chat.composer_hint` 统一为 `Ctrl+Enter to send · Enter for newline`（Send tooltip 未被用户覆盖时走该 key，被覆盖时按生效绑定拼 `send.keyLabel() + " to send · " + newline.keyLabel() + " for newline"`）。
- 验证：`KeyBindingsTest` 7 项、`SessionPaneKeyBindingsTest` 2 项通过；`scripts/check-i18n.ps1` 通过；本次改动未跑全量测试（按项目规则只跑当轮定向测试）。
- 未覆盖 / 未验证：Shift+Enter 换行不再作为默认生效（用户可用 `data/key_set.json` 覆盖保留）；用户已有覆盖项不受内置默认影响。未提交 / 未推送。

## 托盘通知回窗 + 状态栏后台任务提示（2026-11-30）

- 需求：① 最小化后系统级通知气泡点击回不到应用；② 删除状态栏 Git 分支信息，改为显示系统后台任务提示。
- 托盘：`DesktopNotifier` 改为常驻托盘（生产入口 `Workbench.setWindowActions` → `start()`）；`TrayIcon` 注册 ActionListener + 左键 MouseAdapter，点击气泡 / 图标经 `Platform.runLater` 回调 `FxApp.restoreWindow()`（取消最小化 + show + toFront + requestFocus）；右键菜单 Show / Exit，Exit 走 `Platform.exit()`。`dispose()` 清理图标与菜单。
- 状态栏：新增 `BackgroundTasks`（仅 FX 线程）登记扫描 / Git 写操作 / 分支切换，按优先级取最高项、多任务追加 ` · N`；`Workbench.updateStatus` 任务优先、空闲回退文件路径 / 设置 / 无项目 / 空消息，**不再显示分支名**；会话恢复 / Agent 启动由页签 `CONNECTING + isRestoring` / `isComposerLoading` 推导。
- 接入：`refreshWorkspace`（仅 manual，避免 5 秒自动刷新闪烁）、`performGitOperation`、`runDiscard`、`performBranchSwitch`；`SessionPane.setComposerLoading` 补状态回调。
- i18n：`ui.status.task.*` + `ui.tray.show` / `ui.tray.exit`，两份 bundle 同步。
- 验证：`BackgroundTasksTest` 6 项、`WorkbenchStatusTaskTest` 2 项、`WorkbenchGitChromeTest` 17 项通过；`check-i18n.ps1` 通过；编译通过。
- 未覆盖：真机走查（托盘气泡 / 图标点击、右键 Show / Exit、最小化恢复；各任务文案与计数；三档缩放与浅色主题）。未提交 / 未推送。

## Jump to latest 命中区过大，吃掉右侧分隔条（2026-11-29）

- 现象：鼠标没落在圆形图标里也能触发 Jump to latest；图标右侧那片区域正是右栏分隔条的拖拽带，导致面板宽度拖不动。
- 根因：投影写在按钮自己的 CSS 上（`.fx-jump-latest` 的 `dropshadow(gaussian, …, 18, 0, 0, 6)`）。JavaFX 的 `boundsInLocal` **包含 effect**，而 Region 的命中判定走 bounds，于是 28×28 的按钮实际命中区是 **64×64**（x 从 -18 到 46）。探针实测：`layoutBounds=28×28`、`boundsInLocal=64×64`、`contains(38,14)=true`、`contains(14,34)=true`。
- 修法：投影挪到独立的装饰层 `jumpShadow`（`.fx-jump-latest-shadow`，`setMouseTransparent(true)`，同位置同尺寸，代码里 pin 死 28×28），按钮本身不再带 effect；可见性统一由 `setJumpVisible(boolean)` 同时切换两者，避免阴影留在原地而按钮已消失。
- 验证：新增 `JumpLatestHitAreaTest` 2 项——`boundsInLocal` 必须等于 `layoutBounds`、圆形外侧四个方向都不命中、圆心可点；投影层必须 `mouseTransparent` 且与按钮同尺寸。全量 app 499 项 0 失败（FableUI 79 项另算）。
- 教训：**JavaFX 里给可交互节点加 `-fx-effect` 会连带放大命中区**（Region 命中按 bounds 判）。需要投影时挂到 `mouseTransparent` 的兄弟节点，别挂在按钮上。未提交 / 未推送。

## Git 面板文件行右键：多选 + Rollback / Delete file（2026-11-29）

- 需求：Git 面板文件行加右键菜单，其中 Rollback 支持多选。
- 语义（用户拍板）：① 已暂存文件 Rollback = 彻底丢弃（连暂存一起退回 HEAD）；② 未跟踪文件不提供 Rollback，只给 Delete file；③ 两个动作都要确认弹窗并列出文件名；④ 多选用 Ctrl/Cmd 加减 + Shift 范围。
- 实现：
  - `GitService.rollback(directory, restorePaths, deletePaths)`：先 `git restore --staged --` 再 `git restore --worktree --`（顺序不能反，反了「已暂存修改」只会回到暂存版本）；已暂存新增文件取消暂存后删除。`existingRepoPaths` 硬校验路径必须落在仓库内，越界一律丢弃——删除不可逆，不信任调用方数据。`deleteUntracked` 复用同一方法；`WorkspaceService` 加两个委托。
  - `GitPanelView`：`selectedPath` 换成 `LinkedHashSet` + `anchorPath` + `primaryPath`；Ctrl/Cmd 加减、Shift 从锚点连选、Ctrl+A 全选、Shift+↑/↓ 扩展；双击只打开不改选择。右键菜单按能力给项（未跟踪只给 Delete、已跟踪只给 Rollback，多项带数量），不放禁用占位项。
  - `Workbench`：`requestRollback` / `requestDeleteUntracked` → `FxDialog` danger 确认（最多列 10 个文件名 + 计数）→ `runDiscard` 后台执行、期间禁用 Git 工具按钮、完成后重扫工作区；`gitSyncRunning` 时直接回 busy。
- 踩坑：`row.requestFocus()` 会**同步**触发 focus 监听里的选中，把 Ctrl 建好的多选改回单选。修法是 `selectingByPointer` 标志在 `requestFocus()` **之前**置位。
- 验证：新增 `GitServiceRollbackTest` 6 项（未暂存修改 / 已暂存修改 / 已暂存新增 / 删除文件 / 越界路径 / 空选择，真实 git 仓库）、`GitPanelSelectionTest` 5 项（多选、双击不破坏多选、右键按能力给项、多选计数、回调只收已跟踪）；全量 510 项 0 失败。
- 未覆盖：真机走查（右键菜单观感、确认弹窗文案与文件名折行、多选与 Shift 范围的手感）；`git restore` 需要 Git ≥ 2.23，更老版本会失败并就地报错（未做 `checkout --` 回退）。未提交 / 未推送。

## 选择记录已合并进 sessions.json + 通知先到漏记修复（2026-11-29，HB-081）

- 当前状态：`selection.json` / `SessionSelectionStore` 已删除，模型 / 思考强度 / 权限模式的选择与列表合并进 `data/sessions.json` 的 `SessionRecord.selection`。同时修复了「Agent 先发 `config_option_update` 通知、后回 RPC 响应时切换不被记录」的问题。
- 关键实现：
  - `SessionRecord` 增加 `selection` 与 `withSelection`；`SessionIndex` 的落盘格式增加 `selection`，新增 `updateSelection(id, selection)`（只改选择，不动标题 / 活动时间）。
  - 服务层改用 `SessionSelectionMemory` 接口（`find` / `remember`），生产实现由 `Workbench` 提供：内存 `ConcurrentHashMap` 立即生效，`persistenceExecutor` 串行写 `sessions.json`；首次活动创建记录时把内存里已有的选择补写进去。
  - `selectMode` 用「最终当前值 == 请求值」判定成功并记录；`selectModel` 去掉引用相等的整段 `return`，只在状态未变时应用旧响应，但始终记录当前状态。
- 验证：新增 `AcpSessionServiceTest#notificationFirstStillPersistsSessionSelection`、`SessionIndexTest#selectionRoundTripsWithoutTouchingMetadata`；服务 / 索引 / 正文 / 设置 / 工具状态 / 会话排序等共 101 项通过。
- 注意：旧版本留下的 `*.selection.json` 不再读取；需要在新构建里重新切一次模型/档位/模式，把值写进 `sessions.json`。
- 风险：`sessions.json` 每条记录多出选择列表（约 1.8KB × 200 条上限），文件从 ~20KB 增至几百 KB；仍在可接受范围，后续如需压缩可只存选中值、列表按需从 Agent 重新取。

## 会话级选择记录：模型 / Effort / 权限列表在恢复时不再丢（2026-11-28，HB-080）

- 现象：HB-079 的补写上线后仍不正常——恢复 CodeBuddy 历史会话时不是「值回到默认」，而是模型 / Effort / 权限三枚芯片的**列表整体为空**。
- 根因：补写只在「Agent 仍声明该项」时才生效（`modes().isEmpty()` / `levels().isEmpty()` 早退），所以记忆值救不了列表；Effort 记忆按「Agent + 模型」存，而模型本身没有记忆，模型一被重置，查表 key 就错；另外 per-Agent 记忆是「上次使用」语义，恢复会话 A 会拿到会话 B 的值。
- 实现：新增 `SessionSelection`（2026-11-29 起并入 `data/sessions.json` 的 `SessionRecord.selection`，`SessionSelectionStore` / 独立 `selection.json` 已删除）。`AcpSessionService` 新增 `applySessionSelection`（模型 → 档位 → 模式，各自要求 Agent 仍声明）、`applySelectionFallback`（Agent 零声明时用会话列表兜底）、`rememberSelection`（新建会话与三种切换成功后回写）；`applyRestoredSelection` 统一「会话记录优先、缺失才退回 settings 记忆」。`runRestore` 与 `ensureStarted` 的恢复分支共用这套规则。
- 诊断：`config_options_shape` 日志在 `session/load` 前后各打一条结构摘要（`id[category]:type=选项数@currentValue`），下次再出问题可直接看是哪一类被 Agent 省略。
- 验证：`AcpSessionServiceTest` 29 项（新增会话记录压过跨会话记忆、Agent 零声明时列表兜底）；全量 496 项 0 失败。
- 下一步：真机用 CodeBuddy 走一遍「改模型 / 改档位 / 改模式 → 关闭 → 重新打开」，确认三枚芯片都回到该会话的值，并检查日志里 `config_options_shape` 的 `items=0` 场景是否真被兜底命中。
- 风险：列表兜底展示的是上次见到的选项，Agent 若已下线某个模型，界面上仍可能看到它（选中会失败并就地报错）。

## Git 面板头部显示分支与同步计数（2026-11-28）

- 当前状态：右栏 Git 面板的分支名与 `落后↓ / 领先↑` 计数移到 40 高面板头部左侧，与右侧工具按钮同一行；内容区不再有独立的分支摘要行。同步数字按方向着色（落后 warning / 领先 success，0 淡化），12px 比 11px 箭头大一档；六个工具按钮为让位由 28 缩到 24px 纯图标，分支名过长省略并可 tooltip 看全名。
- 关键实现：`FSidePanel.leading()` 头部左侧槽（有内容时接管弹性空间）；`GitPanelView.branchSummary()` / 拆分的 `syncBehind` / `syncAhead` 与 `applySyncTone`；`Workbench` 把摘要提升到头部；`panels.css` / `typography.css` 与原型 HTML/CSS 同步。
- 验证：`WorkbenchGitChromeTest` 新增 `branchSummarySitsInPanelHead`（摘要在头部、同步可见、分支名有 tooltip）；Git / CSS / i18n 定向 22 项通过；离屏 `target/smoke/git-head-20261128/` 出图（100/125/150 与 24px 工具对照）确认无重叠。
- 下一步：真机确认非零 ahead / behind 的配色（预览 fixture 是 0/0，临时改成 3/2 出图已确认橙/绿）、窄面板分支省略与 tooltip。
- 风险：默认 288 宽下分支名只能省略显示；工具按钮缩小到 24px 与组件默认 28 不同。改动未提交 / 未推送。

## 恢复会话补回 effort / 权限模式；取消与恢复后工具扫光收口（2026-11-28）

- 当前状态：恢复历史会话时，`session/load` 之后按记忆补写思考强度（Agent + 模型）与权限模式（Agent）；部分 Agent（CodeBuddy）在 load 时把两者重置为默认值的问题已解决。回合被取消 / Stop，以及从本地快照恢复历史时，仍处于排队 / 运行 / 等待审批的工具统一收敛为 `CANCELLED`，工具行与汇总行的流光不再永久扫描。
- 关键实现：`AcpSessionService.runRestore` 调 `applyRememberedMode` / `applyRememberedEffort`（只在 Agent 仍声明且值不同时发一次 `session/set_config_option`）；新增 `ModeMemory` + `SettingsModeMemory`，`AppSettings.modes`（上限 32）、`selectMode` 成功后记录；`ToolCallEntry.cancelIfActive`、`SessionController.cancelActiveTools`、`SessionTranscriptStore` 读取时活跃态收敛。
- 验证：定向 70 项（`AcpSessionServiceTest` / `ToolCallEntryTest` / `SessionTranscriptStoreTest` / `SettingsStoreTest` / `SessionSnapshotTest`）+ 回归 51 项（会话恢复 / 队列 / 活动行 / 模式与 effort 选择 / i18n）通过。
- 下一步：真机验证 CodeBuddy 改档位 / 模式后关闭再恢复、Stop 后工具行停扫、含 RUNNING 工具的旧快照恢复；确认 OpenCode 的「记忆值覆盖 session 值」是否符合预期，必要时改成更细的判据。
- 风险：跨会话记忆是「上次使用」语义，不保存每个历史会话当时的档位；恢复会多发最多两次 `set_config_option`。改动未提交 / 未推送。

## 提问块去噪 + 等待文案省略号 + Git 完整路径 + 结果行居中（2026-11-27）

- 需求：① 行内提问块不再显示多余的 `Questions` 标签；② 底部活动行 `Waiting for your answer` 补省略号；③ Git 面板文件行显示完整目录路径；④ 审批 / 提问结果行文字垂直居中。
- 提问块：`QuestionView.body()` 删除整体 `request.question()`，只逐字段渲染（Agent 的 elicitation message 常与字段标题重复）。
- 结果行：副标题为空时不创建空 Label；结果行 `FFlex` 加 `fillCrossAxis(false)`（默认交叉轴拉伸会填满子节点、抵消 `align(CENTER)`），单行标题按自身高度居中。`QuestionView.result()` 与 `ApprovalView.result()` 同步。
- 等待文案：三个 `Waiting for your answer` key（活动行 / 会话列表 / 输入器）两份 bundle 统一加 `…`。
- Git 路径：`GitChange.directory()` 返回相对仓库根的完整父目录；`GitPanelView` 行挂完整路径 tooltip；原型 `.git-file .dir` 同步。
- 验证：`QuestionViewTest` 新增 2 项、新增 `GitChangeTest` 2 项；`ConversationActivityTest` / `WorkspaceModelMapperTest` / `WorkbenchGitChromeTest` / `I18nTest` / `SessionChromeStatusTest` / `SessionActivityPhaseTest` 全部通过。
- 未覆盖：真机走查（真实 question 工具、审批结果单行 / 双行、Git 长路径横向滚动与 tooltip）；浅色主题与三档缩放未验。未提交 / 未推送。

## 历史会话 Agent 不可用 + Shell runner 纳入 Save（2026-11-27）

- 需求：① 历史 session 使用的 Agent 被删除 / 禁用后，恢复时仍显示旧 Agent 名造成歧义；② 设置页 Shell runner 选中即落盘，不点 Save changes，与同页其它设置不一致。用户确认：显示 `Agent unavailable` 并要求手选；runner 改为跟 Save changes 一致。
- Agent 不可用：`Workbench.agentIdOf()` 只认仍启用的 Agent；恢复时解析不到 id 则调 `SessionController.restoreUnavailable()`——不建 `session/load`，只走本地快照展示（无快照直接落 IDLE），`agentSelectionRequired` 丢弃构造期预加载事件并拦住发送。`SessionPane` 新增 `markAgentUnavailable()` / `clearAgentUnavailable()`：芯片 / Details 显示 `Agent unavailable`，输入框占位 `Select an agent to continue…`，Send / Queue 禁用；用户手选当前 Agent 后恢复。左栏列表由 `sessionAgentLabel()` 同样映射为 `Agent unavailable`。
- runner：`SettingsPane.stageCommandRunner()` 只改草稿并点亮 unsaved；`Save changes` 在 Agent 配置保存成功后 `persistCommandRunner()` 落盘，失败显示分区错误并保留可重试；`Cancel` 回滚到 `savedCommandRunner`。未保存状态按 Agent 草稿 + runner 实际值重算。
- 验证：新增 `SessionPaneAgentUnavailableTest` 2 项、`SettingsPaneCommandRunnerTest` 2 项；连同键位测试 13 项及会话 / 工作台 / i18n 回归 51 项全部通过。
- 未覆盖：真机走查（删除 Agent 后恢复、无本地快照、手选新 Agent；设置页 Browse / Clear / Save / Cancel 与失败提示）；浅色主题与三档缩放未验。未提交 / 未推送。

## 启动即空态 + 预加载恢复 + 删除 Agent 清芯片（2026-11-27）

- 背景：上一轮「空会话页懒连接」把模型 / 思考强度 / 权限列表一并搞没了（输入器只剩 Agent 芯片），用户不接受；同时发现删除 Agent 后旧 Agent 的模型 / 权限 / 思考强度仍挂在输入器上。
- 结论（用户拍板）：**恢复页签预加载 + 启动不自动开空页签**——真正该消灭的是「启动即有一个闲置空页签白占进程」，不是预加载本身。
- 启动：`Workbench` 启动分支删除 `openSessionTab(...)`，改调 `activateTab(null)` → 中央区渲染 `emptyPane()`（`No open tabs` 空态 + `New session` / `Open <file>` 两个真实入口），页签栏整条隐藏。用户点空态主行动、左栏 `+` 或从列表双击打开会话时才建页签。
- 预加载：`SessionController` 构造器的 `prepareAgent("")` 恢复（有工作区 + Agent 名非空才触发），任何真实页签一出现就带完整芯片；恢复历史会话仍在 `restore` 路径内懒启动且**不发 `Started`**（保留上一轮的 HB-067 变体修复）。
- 删除 Agent 清芯片：`Workbench.applyAgentConfig` 改为逐个页签核对——控制器当前 Agent id（新增 `SessionController.agentId()` → `AcpSessionService.currentAgentId()`）已不在启用列表时，`pane.setAgentName(新默认)`；未在回合中 → `controller.selectAgent(新默认 id)`（内部清芯片 + 置加载态 + 重新预加载 + 退役旧子进程）；回合进行中 → 只 `pane.clearAgentConfig()`（新增，清模型 / 思考强度 / 模式 / 上下文，不打断在跑的 turn）。不再无条件把所有页签的 Agent 名重置成全局默认。
- 验证：定向 **225 项全部通过**（Workbench* / Session* / AcpSessionService / resolver / settings / i18n / css / Markdown / Conversation* / ToolGroup / ToolSummary）；新增 `WorkbenchStartupEmptyTest`（启动无页签 + 空态可见 + 新建后出现）、`SessionPaneAgentConfigTest`（`clearAgentConfig` 后旧模型名回落占位、思考强度 / 模式 / 上下文隐藏）；`WorkbenchWorkspaceSwitchTest` 两处改为显式 `newSession()`（启动不再自动开页签）。
- 未覆盖：真机走查（启动空态观感、新建会话后芯片回填、真实删除 Agent 后输入器是否干净）未做；浅色主题与三档缩放未验。未提交 / 未推送。

## 空会话页懒连接 + i18n 历史遗留清理（2026-11-27）

- 需求：① `check-i18n.ps1` 仍报的硬编码要修掉；② 启动时的空「New session」页签不要 eager 拉起 Agent 子进程（闲置页签不该占一个常驻 opencode.exe）。
- i18n：`Workbench` 的 `composer-queue` 预览夹具文案（`7f3b24f` 引入）改走新键 `ui.preview.composer_queue_text`（`I18nKeys.UI_PREVIEW_COMPOSER_QUEUE_TEXT`，两份 bundle 同步，加 `# ---- Preview scenes ----` 分组）；`check-i18n.ps1` 恢复通过。
- 懒连接：`SessionController` 构造器删除 `prepareAgent("")` 预加载块（原「有真实工作区与启用 Agent 就后台握手建空会话取模型」）——启动自动开的「New session」页签与手动新建的空页签都不再构造期握手。连接按需建立：首次发送（`runPrompt → ensureStarted`）、切换 Agent（`prepareAgent`，保留）、恢复历史会话（`restore → session/load`）。首个回合结束前模型 / 思考强度 / 模式芯片暂缺（只显示 Agent 芯片 + Send），首个 `Models` 事件到达后回填。
- 连带修复：恢复路径原先靠「预加载抢先建连」才没发 `Started`；懒启动后 `Started` 会带空 sessionId 在本地快照先渲染完（`restoring` 已归 false）时到达，把页签会话 id 清掉（HB-067 变体，且大概率发生）。`AcpSessionService.runRestore` 改 `ensureClient(false)`——恢复不发 `Started`，连接身份由 `HistoryLoaded` 承担、模型能力由 `Models` 承担；服务层测试断言同步更新。
- 附带收益：从列表打开历史会话不再先建一个「丢弃的空会话」再 `session/load`（原预加载会先 `session/new` 一次）。
- 验证：`check-i18n.ps1` 通过；定向 **105 项全部通过**（AcpSessionServiceTest 26 / SessionRestoreStateTest 3 / 会话相关 UI 测试 41 / resolver 8 / settings 15 / i18n 5 / css 9 / fableui CssIntegrity 4）。`restoreReplaysHistory` / `restoreWithoutCapabilityFails` / `sendDuringRestoreQueuesUntilHistoryLoaded` 三处断言按新契约更新（恢复不再发 Started）。
- 未覆盖：真机走查（启动后进程树里只有打开的会话才有 opencode.exe；空页签发首条消息后芯片回填；双击历史会话恢复正常）未做；浅色主题与三档缩放未验。未提交 / 未推送。

## Agent 启动拆壳 + 命令行解释器设置（2026-11-27）

- 需求：用户发现启动会话时 Agent 侧多出 `cmd.exe`（Windows 自带旧 cmd）中间进程，希望不再有 cmd，并增加一个设置指定命令行工具（如 PowerShell 7），不设置则用平台默认命令行。
- 实现（拆壳）：`PlatformCommandResolver.resolve` 命中 Windows `.cmd` / `.bat` 批处理壳时先拆壳——npm 的 cmd shim 末尾一行调用真正的 exe，展开 `%~dp0` / `%dp0%` 后校验文件存在，**直接执行该 exe**，不再经过 `cmd.exe`。拆不出 exe（壳里跑 `node script.js` 之类）才回退原 `cmd.exe /d /c` 包装。
- 实现（runner）：新增 `settings.json` 顶层 `commandRunner`（本机命令行解释器路径，空 = 平台默认）。解释器类型按文件名推断：PowerShell（`pwsh` / `powershell`）→ 批处理改用同名 `.ps1` 壳并以 `-NoProfile -File` 执行；cmd 类 → `/d /c`；POSIX shell（`bash` / `zsh` …）→ 同名无扩展名 sh 壳。**批处理只有 `cmd.exe` 能解释**，找不到对应壳时回退 `cmd.exe`。设置页 Agents 分区新增「Command runner」分区：只读路径框 + `Browse...`（文件选择框，过滤 `*.exe / *.cmd / *.bat / *.com`）+ `Clear`，选中即落盘、失败就地报错，无未保存态。
- 接线：`AcpLaunchSpec` 承载 `commandRunner` → `AcpProcessManager.start` 传给 `PlatformCommandResolver.resolve`；`AcpClient.launch` 新增带 runner 的重载；`AcpSessionService` 新增带 `Supplier<String>` 的生产构造，`SessionController` 注入 `SettingsRuntime.current().commandRunner()`（读取时机为每次新建 Agent 子进程，已在跑的回合不受影响）。
- 验证：`PlatformCommandResolverTest` 8 项（拆壳成功 / 拆不出回退 / 绝对 exe 直通 / pwsh / cmd / POSIX runner / POSIX 无 sh 壳回退 / 原有 cmd 包装不变）+ `SettingsStoreTest` 15 项 + `I18nTest` 5 项 + `CssIntegrityTest` 4 项 + `AppCssGuardTest` 5 项 = 37 项通过。**真机探针**：本机 `opencode`（npm 装在 `D:\nodejs\node_global`，壳 `opencode.cmd` 转发到 `node_modules\@opencode\cli\bin\opencode.exe`）解析结果由 `cmd.exe /d /c opencode.cmd acp` 变为 `opencode.exe acp`，**cmd.exe 中间进程消失**。
- 未覆盖：真机设置页走查未做（文件选择框、Clear、落盘失败提示三态）；浅色主题与 100 / 125 / 150% 缩放未验；非 Windows 平台行为未验（当前维持直接执行、不套 shell）；`check-i18n.ps1` 仍报一处**历史遗留**硬编码（`Workbench.java` 的 `composer-queue` 预览夹具文案，由 `7f3b24f` 引入），与本次改动无关，未修。未提交 / 未推送。

## Git 面板去掉标题 + 操作期间禁用工具（2026-11-27）

- 需求：右栏 Git 面板取消 `Source control` 标题；Git 面板头部的小工具，在其自身命令 / 任务正进行时应处于不可用状态。
- 实现：`Workbench.initActivityBars` 不再 `rightPanel.setTitle(...)`，头部只留工具按钮组；六个 Git 工具按钮（Fetch / Pull / Merge / Commit / Push / Refresh）提为字段，新增 `setGitToolsDisabled(boolean)`。`performGitOperation` 在 `gitSyncRunning = true` 之后、提交后台任务之前同步禁用全部工具按钮，后台回调（成功与失败都走）里恢复。`I18nKeys.GIT_TITLE` 与两份 `messages*.properties` 的 `git.title` 一并删除（无其它引用）。
- 验证：`WorkbenchGitChromeTest` 16 项通过，含新增两条——「右栏标题为空但工具组仍有 6 个按钮」「Git 操作进行中 6 个按钮全部禁用、结束后全部恢复」；`mvn -o -pl app -am test` 全量 0 失败 / 0 错误。
- 未覆盖：真机走查未做（真实仓库点各工具看禁用态、窄面板下按钮排布）；面板内 Commit 按钮仍由 `GitPanelView.setBusy` 单独管，与头部工具是两套禁用逻辑。未提交 / 未推送。

## 会话列表状态实时推导（2026-11-27，HB-077）

- 现象：从会话列表双击打开历史会话，主区域已回放完成并 Ready，左栏该行偶尔仍停在 Connecting；不是每次复现。
- 修复：`SessionRow` 增加最新 `current` 快照，单击 / 双击 / 右键都读它；`SessionsPanelView.updateState` 只改状态并同步快照。`Workbench.queueSessionRowSync` 入队时立即按 `stateOf` 落行，`flushSessionRowSync` 先独立落状态再补索引元数据，不再因记录或映射缺失跳过。`SessionPane.setRestoring` 真变触发 meta；双击打开前先校正行状态、新页签用 `stateOf` 初始化；关闭页签立即把该行回落 Ready。详见 `docs/HARD-BUGS.md` HB-077。
- 验证：`WorkbenchSessionSyncTest` 7、`SessionRestoreStateTest` 3、`ConversationActivityTest` 21、`SessionActivityPhaseTest` 3，共 34 项通过。
- 未覆盖：偶发时序无法单测强制复现；真机连续「打开 / 关闭 / 双击」压测未做，未截图。未提交 / 未推送。

## 会话结束活动行保留固定槽位（2026-11-27，方案 A）

- 当前状态：会话进入 IDLE / FAILED 时，底部活动行只隐藏文字并停止扫光，节点不再从消息列摘除；20px 槽位继续参与 `VBox` 布局，消息列高度和贴底滚动位置在结束时保持不变，消除「会话结束整个内容区抖一下」。
- 实现：`ConversationView.setActivity` 将活动行恒为 `managed=true`，空文案时只 `visible=false` 并从浮层搬回消息列；隐藏不再触发 `contentArrived` / 跟底。`showEmpty` 摘行但保持 managed；`attachThread` / `leaveEmptyState` / `setItems` / `setContent` 负责把空槽位补回末尾，历史回放冻结结束后也不会少一行。
- 验证：`ConversationActivityTest` 21 项、`SessionActivityPhaseTest` 3 项通过；新增回归断言「隐藏前后 `.fx-thread` 高度一致、滚动 vvalue 不变」，并改写原先「隐藏后节点消失 / 子节点数减少」的断言。文档 `docs/DESIGN.md` §8.3、`docs/UI_DESIGN.md` §6.1、`.mem/DOC-REVISIONS.md`、`.mem/2026-11-27.md`、`.agents/TODO.md`、`.mem/MEMORY.md` 已同步。
- 下一步：真窗口人工走查长会话贴底结束、已离开底部时结束、历史回放结束三种场景；本轮未抓图 / 未截图。
- 状态：未提交 / 未推送。

## 文件树跳过系统隐藏条目（2026-11-27）

- 当前状态：文件树不再展示系统隐藏条目。Windows 上 `.git`（带 `hidden` 属性）不再出现；Unix / macOS 上点号前缀条目同样过滤。`target`、`node_modules` 等非隐藏目录仍按原设计展示，不引入固定忽略名单。
- 实现：`WorkspaceService` 新增 `isHidden(Path)`（`Files.isHidden`，读取失败按可见处理）；`scan` 对隐藏目录 `SKIP_SUBTREE`、隐藏文件跳过，根目录本身不过滤；`scanShallow` / `listDirectory` 逐条过滤，`listDirectory` 对隐藏目录本身返回空。
- 验证：`WorkspaceServiceTest` 10 项通过（完整 / 浅 / 按需扫描都过滤隐藏条目，`target` 仍返回）。文档 `docs/DESIGN.md` §9.2、`docs/UI_DESIGN.md` §6.1、`.mem/DOC-REVISIONS.md`、`.mem/2026-11-27.md`、`.agents/TODO.md` 已同步。
- 下一步：真机确认真实仓库的 `.git` 消失、`target` / `node_modules` 保留、手动隐藏的普通文件 / 目录也被过滤。
- 状态：未提交 / 未推送。

## 文件树浅扫描回归修复：深层目录不再被当成空目录（2026-11-27，HB-076）

- 当前状态：昨天文件树「浅扫描 + 目录按需加载」优化引入的回归已修复。顶层目录展开正常，二级 / 三级目录重新有展开箭头，记忆中的深层展开路径会在目录逐层扫描完成后恢复；周期刷新重建整棵树后也不会再丢深层内容。
- 根因：浅扫描下 `pendingDirs` 只有顶层索引，`FFileTree.materialize()` 把 `pending == null` 当成「空目录」直接写空 `children`，随后后台 `installChildren()` 因 `children != null` 丢弃扫描结果；`Item.hasChildren()` 在无索引时返回 false，二级目录连展开入口都没有。
- 实现：`materialize()` 在配置了目录加载器且目录未加载时改走 `requestChildren()`；`hasChildren()` 对「尚未扫描但有加载器」的目录返回 true。深层恢复继续复用 `deferredExpanded` / `resolveDeferred()` 逐层推进。
- 验证：`FFileTreeLazyTest` 由 2 项增至 5 项（深层展开恢复 / 二级目录可展开 / 刷新重建后深层行不丢）；连同 `FFileTreeBatchTest`、`WorkspacePanelViewTest`、`WorkspaceModelMapperTest`、`WorkspaceServiceTest` 共 24 项通过。文档 `docs/HARD-BUGS.md` 新增 HB-076，`.mem/2026-11-27.md`、`.agents/TODO.md` 已同步。
- 下一步：真机验证大仓库（`target` 等）逐层展开、Git 状态变化触发的周期刷新后深层展开态、三档缩放；后续可把 `applyLoadedChildren()` 的回填顺序按路径深度排序，减少父目录晚到导致的重复扫描。
- 状态：本轮文件树修复未提交 / 未推送；上一轮选区键位改动已提交为 `b89946b`，尚未推送（`master` ahead 1）。

## 选区键位纳入 key_set.json（2026-11-27，chat 键位第二刀）

- 当前状态：会话正文选区的「取消选区 / 复制」已与输入器共用同一份 `key_set.json`，动作 id 为 `chat.cancel_selection`（默认 Esc）与 `chat.copy_selection`（默认 Ctrl/Cmd+C）。内置默认在 classpath 资源 `/key_set.json`，用户覆盖在 `<appRoot>/data/key_set.json`。
- 实现：`fableui` 的 `FTextSelection` 只按动作 id 通过 `KeyMatcher` 回调询问绑定（`KeyBindings::matches` 注入），不依赖 `com.fablecode`；未注入时框架默认行为与内置 JSON 一致。`SessionPane.setKeyBindings` 在注入输入器绑定的同时把 matcher 传给 `ConversationView`。
- 验证：定向 `KeyBindingsTest`（7）+ `FTextSelectionTest`（10）+ `SessionPaneKeyBindingsTest`（2）共 20 项通过；编译通过。文档 `docs/DESIGN.md` §9.3、`docs/UI_DESIGN.md` §6.3 / §11.3、`.mem/DOC-REVISIONS.md`、`.agents/TODO.md`、`.mem/2026-11-27.md` 已同步。
- 下一步：真机改 `data/key_set.json` 验证取消 / 复制随配置生效（含右键菜单两段式取消、三档缩放与浅色主题）；其它面板（文件树 / Git / 分支切换 / 标题栏）的 Enter / Space / 方向键仍写死，按用户后续指令切片迁移。
- 未提交 / 未推送。

## 启动瞬间 chat 区流光卡顿：文件树嵌套批量放开了刷新（2026-11-26，HB-075）

- 需求：用户反馈启动瞬间 chat 区「加载 agent / model / 权限 / effort」那行流光卡顿，怀疑文件树加载阻塞 FX 线程，问是否要改成异步加载。
- 勘察：`WorkspaceService.scan` 本来就在单线程 `workspaceExecutor` 后台跑（本机仓库 6287 文件 / 572 目录约 0.6s），回 FX 线程的只有 `applyWorkspace` → `WorkspacePanelView.setWorkspace`；`FFileTree` 也只渲染展开节点、顶层展开后行数有界（169 行）。
- 定位：离屏探针同一数据量 `setWorkspace` = **1967ms**，与 169 行的可见工作量完全不匹配 → 顺读发现 `batching` 是布尔开关，`addFiles` / `addFolders` 内层 `finally` 无条件清零，把外层 `batch(...)` 的保护拆掉；中途 `sort()` / `expandTopLevel()` 每次 `refresh()` 都真的渲染，而 `addFolder` 把每个目录标成展开，中间态是「上千目录全展开」。
- 修复：`FFileTree` 的 `batching` → `batchDepth` 计数（`batch()` 进出 ±1、回 0 才 `refresh()`，`refresh()` 判 `batchDepth > 0`），`addFiles()` / `addFolders()` 复用 `batch(...)`；`setWorkspace` 全程零渲染，结束时只建一次可见行。
- 验证：新增 `FFileTreeBatchTest`（嵌套批量内 `visibleRowCount()` 恒为 0、结束后一次渲染）；定向 `FFileTreeBatchTest,WorkspacePanelViewTest,WorkspaceModelMapperTest` 7 项通过；同数据复测 `setWorkspace` **1967ms → 139ms**（余下首轮 `applyCss` / `layout` 属首帧样式与布局成本）。
- 结论：不需要把文件树改成「异步加载」——扫描早已异步，问题在 FX 侧被重复触发的中间态渲染。剩余 139ms 里的模型构建可再挪后台，但可见行有界、收益有限，先不动。
- 文档：`docs/HARD-BUGS.md` 新增 HB-075；`docs/HANDOFF.md`、`.agents/TODO.md`、`.mem/MEMORY.md`、`.mem/2026-11-26.md` 同步。未提交 / 未推送。
- 待真机确认：冷启动（含首帧样式 / 布局）流光是否还有可感知停顿。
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

## 会话视图渲染审查与修复（2026-11-26，HB-071 / HB-072 / HB-073）

- 需求：用户要求审查会话视图（session view）渲染是否还有 bug，看过结论后直接「直接修」。
- 审查方法：一次性 JUnit 探针在 JavaFX 线程按真实调用顺序驱动视图（不靠读码猜测），复现三条后删除探针，git 保持 clean。
- 命中：① P1 实时工具段收尾后收不到迟到更新（探针 `PROBE3 updateToolMessage=false`），行内停在 Running、流光不停；② P2a 无序列表项的缩进续行被拆成独立段落；③ P2b 围栏代码块首行为空行时被吞。
- 修复：`ConversationView` 新增 `bindToolSegment(ChatMessage)` 把实时段节点登记进 `toolGroups`；`SessionController.closeToolSegment()` 重排为「构造消息 → bind → `endToolSegment()` → 插回 `items`」；`MarkdownParser` 用 `boolean listContinuation` 取代 `orderedCounter`、`readFence()` 用 `boolean firstLine` 取代长度判据。
- 顺带清理（同一类视图状态复位缺口）：`endStreaming()` 删空 `if` 并清 `streamingBlocks`；`showEmpty()` / `leaveEmptyState()` 补 `questionNode = null`；`setContent()` 补 `toolGroups.clear()` + `questionNode = null`；`resolveApproval` / `resolveQuestion` 在另一类请求仍在等用户时保留其等待态。
- 并发修正（HB-074）：`enqueueEvent` 在 ACP 回调线程读 FX 线程写的标记，把 `localHistoryRestored` / `sending` / `closed` 改 `volatile`，丢弃条件收窄为「已展示本地历史 + 无在途提示词」，既消除可见性缺陷，又不会误丢实时首段；长回放不逐条入队的优化保留。
- 验证：`MarkdownParserTest`（13 项，含 3 条新增）、`ConversationToolSegmentTest`（3 项，含 1 条新增）与 `ConversationHistoryReplayTest`、`ConversationActivityTest`、`ToolGroupMotionTest`、`SessionChromeStatusTest`（共 28 项）全部通过；本机 mvn 偶发 exit 1 但 surefire 报告 0 失败（已知行为）。
- 文档：`docs/HARD-BUGS.md` 新增 HB-071 / HB-072 / HB-073；`docs/HANDOFF.md`、`.mem/MEMORY.md`、`.mem/2026-11-26.md`、`.agents/TODO.md` 同步。未提交 / 未推送。
- 待真机确认：子代理在正文之后收尾时行内状态与流光是否随即停；含多行列表项、以空行开头代码块的真实消息渲染。

## 列表圆点与正文同基线（2026-11-26，HB-070）

- 现象：用户截图里列表项前的 `•` 看起来没和后面的文字在同一基线上。
- 定位：`Label` 里的 `•` 行高 19 / 基线 15，正文 span 行高 17.78 / 基线 14.21875；单独 `Text("•")` 用 System 14 也触发符号字体回退得到 19 / 15，而 `Text("·")` / `Text("X")` 是 17.78 / 14.21875；把 `•` 放进 `TextFlow` 后 span 与正文同度量。两者都从行顶布局，基线差约 0.78px。
- 结论：`FMessageBody.listItem` 用独立 `Label` 承载标记，绕过了文本布局的统一基线对齐；浏览器列表 marker 不会出现这种错位。
- 修复：标记改为独立 `TextFlow` 里的 `Text`（保留 8px gap / 20px 左缩进），标记 `Text` 与 `TextFlow` 都挂 `f-selection-ignore`；`components.css` 的 `.f-message-bullet-mark` 改 `-fx-fill`（纯 `Text` 不认 `-fx-text-fill`，否则圆点不可见）。
- 验证：新增 `FMessageBodyListTest`（基线 / 顶部对齐、圆点不进选区）；离屏 `target/smoke/bullet-align.png` 圆点像素 33..36、文字 28..41，中心同为 34.5；定向 12 类测试全部通过。
- 文档：先改 `docs/UI_DESIGN.md` §6.2，`.mem/DOC-REVISIONS.md` 留档，`docs/HARD-BUGS.md` 新增 HB-070。
- 待真机确认：用户截图场景在真实窗口与 100 / 125 / 150% 缩放下的圆点基线；有序列表序号与多行列表项。

## 选区高亮垂直居中（2026-11-26，HB-069）

- 现象：用户反馈少量文字的列表项选中后，文字贴着蓝底上缘、下方留白明显，看着没有垂直居中；长段落 / 纯文本行正常。
- 定位：离屏探针量得纯文本行蓝底 26..43、字形 28..41（上下各 2px，居中）；行首换成行内代码 `` `9b7ed7a` `` 后行盒从 17.78px 变为 19.92px、基线仍 14.22，字形不变、蓝底变 26..45（上 2 / 下 4）。单独量字体：正文 System 14 单行高 17.78 / 基线 14.22，Consolas 12.5 单行高 12.5 / 基线 9.28；`TextFlow` 行盒取所有 span 的最大上升 + 最大下降，行内代码把下降撑到约 5.7。
- 结论：内容排版正常（行盒必须由最深下降字体决定），问题在选区高亮直接拿布局行盒当视觉蓝底边界。
- 修复：`fableui/.../FTextSelection.java` 按正文主字体行高截断高亮矩形（参考字体 = 字号最大的 span，用独立 `Text` 探针量单行高并缓存；`clampBand` 只截直线矩形，曲线原样）；不改文字填充、字号、内容行高。
- 文档：先改 `docs/DESIGN.md` §8.2、`docs/UI_DESIGN.md` §6.2，`.mem/DOC-REVISIONS.md` 留档；`docs/HARD-BUGS.md` 新增 HB-069。
- 验证：`FTextSelectionTest.inlineCodeKeepsHighlightCenteredOnBodyText` 断言高亮高度 = 正文字体单行高（17.78，修复前 19.92）；离屏 `target/smoke/selection-align.png` 放大确认整行选中时上下各约 2px；定向 11 类测试全部通过。
- 待真机确认：用户原截图场景在真实窗口与 100 / 125 / 150% 缩放下的观感；相邻行一行含代码、一行不含时约 2px 高亮间隙是否可接受。

## 会话内容文本选中（框选 / 复制 / 右键菜单）收尾（2026-11-26）

- 需求：会话内容要能跨消息、跨段落、代码块、工具行、系统提示、审批 / 提问 / 错误块连续框选；高亮为蓝底画在文字下方且不改字色；`Ctrl/Cmd+C`、右键 `Copy` / `Add to chat input`、`Esc` 取消；作者名 / 时间、代码语言与 Copy、徽标、状态耗时、活动行、列表圆点等装饰不参与选区与复制。
- 实现：`fableui/.../components/FTextSelection.java` 在消息列根节点收集已布局 `Text` / `Label`，维护全局字符偏移，按字符命中生成选区；高亮 `Path` 插入每个文本宿主 `Pane` 的首子节点（`setManaged(false)`，画在文字下方），颜色取 `-fx-fableui-text-selection-background`（兜底 `rgb(123,127,246,0.32)`）；`TextFlow` 内子文本用 `getRangeShape(flowStart+from, flowStart+to, false)` 取形，避免跨行错位；装饰节点统一标 `f-selection-ignore`。拖动超过 3px 才进入选区，拖后抑制一次点击，单击保留工具行展开 / 选项选择；流式更新只 `refresh()` 高亮，重建 / 切换会话 `clear()`。
- 接线：`ConversationView` 安装唯一选区并在流式 / 工具 / 审批 / 提问更新时刷新；`SessionPane.appendSelectionToComposer` 承接「添加到输入框」（已有内容空一行分隔）；`FCodeBlock` 与 `FStatusRow` 的详情正文各包一层 `StackPane`，避免滚动容器底色盖住高亮层。
- 文档：先改 `docs/DESIGN.md` §8.2、`docs/UI_DESIGN.md` §6.2，并在 `.mem/DOC-REVISIONS.md` 留档。
- 验证：`FTextSelectionTest` 8 项全部通过（含跨块复制、装饰排除、拖后点击抑制、右键菜单、会话视图共享与重建清空）；相关定向 `ConversationActivityTest`、`ConversationToolSegmentTest`、`ConversationHistoryReplayTest`、`StreamingIncrementalRenderTest`、`I18nTest`、`CssIntegrityTest`、`AppCssGuardTest`、`QuestionViewTest`、`ToolGroupViewTest`、`SessionPaneFileAttachmentTest` 通过；删除一次性探针测试；离屏 `target/smoke/selection-final.png` 确认长气泡三行与助手一行都连续有蓝底、字色不变。
- 待真机确认：真实窗口跨多条消息拖动、滚动中选区、系统剪贴板复制、右键菜单两项、`Esc`、浅色主题与 100 / 125 / 150% 缩放。

## 会话快照实时写入 + 应用内通知 / 桌面提醒（2026-11-26）

- 需求：① 流式内容不能只在回合结束落盘，强杀 / 崩溃后不能丢掉整轮正文；② 新增右下角应用内通知，并在窗口最小化 / 失焦时同步弹桌面通知。
- 快照（`SessionController` / `ConversationView`）：`ConversationView.streamingMarkdown()` 提供不打断流式的正文快照；`SessionController` 新增 `snapshotItems()`，把进行中的流式正文按普通助手消息（无流式光标）或未收尾工具段（插回 `toolSegmentIndex`）并入快照。流式 chunk / 工具更新走 `saveTranscriptThrottled()`：距上次满 1 秒立即写，否则在最后一次分片后 1 秒补写；写线程用 `pendingTranscript` + `transcriptWriteScheduled` 合并为「只写最新一份」；`close()` 先停定时器，再 `flushTranscript()` 用空任务屏障最多等 2 秒，超时只记 WARN。快照 JSON 格式未变。
- 框架（`fableui`）：新增 `FNotice`（340 宽、语义标记 i / ✓ / ! / ×、可选 `icon(Node)`、关闭回调、正文最多 3 行、超出按词边界追加 `…`，tooltip / 无障碍文本保留全文）与 `FNoticeCenter`（右下角堆叠、最多 4 条、info / success 4 秒、warning 6 秒、error 常驻、悬停暂停、淡入淡出、`DesktopSink` 只在窗口缺席 / 未显示 / 最小化 / 失焦时调用）。只接收已本地化字符串，不依赖 `com.fablecode`。`base.css` 新增 `.f-notice-*`，全部引用 token。
- 应用：`com.fablecode.ui.notify.DesktopNotifier` 用 JDK AWT `SystemTray` + `TrayIcon.displayMessage`，图标代码生成，懒安装 + 守护线程 + 不可用时静默降级；`Workbench` 在根 StackPane 上叠右下角通知层（右 16 / 底 32），`close()` 释放通知与托盘。`SessionController` 新增 `NoticeKind`（回合完成 / 等待审批 / 等待提问 / 失败）与 `setOnNotice`，`Workbench.onSessionNotice` 映射文案；Git fetch / pull / merge / commit / push 的成功 / 失败也发通知。
- i18n：新增 `ui.notice.*` 与补上 `ui.git.commit.ok` / `ui.git.push.ok`，两份 bundle 同步；无硬编码文案。
- 文档 / 预览：决策先改 `docs/DESIGN.md` §4/§6.3/§8.7、`docs/UI_DESIGN.md` §10.4，并在 `.mem/DOC-REVISIONS.md` 留档；`scripts/preview-ui.ps1` 新增 `notices` 场景（预览不接系统托盘）。
- 验证：`mvn -pl fableui,app -am -DskipTests compile` 通过；定向 `FNoticeCenterTest`（4 项，含长正文三行截断）、`CssIntegrityTest`、`I18nTest`、`SessionTranscriptStoreTest`、`WorkbenchGitChromeTest`、新增 `SessionSnapshotTest`（2 项：流式正文 / 开着的工具段进入快照）全部通过；`check-i18n.ps1` 通过；离屏 `target/smoke/notices-20261126/notices-clamp.png`、`notices-clamp-125.png` 与 `notices-clamp-hover.png` 确认右下角堆叠、三行截断、语义标记与关闭按钮。未提交 / 未推送。
- 待真机确认：窗口最小化 / 失焦时系统托盘气泡是否出现且不重复、错误通知不自动消失、浅色主题下的通知配色、强杀进程后恢复内容；系统关闭托盘通知时只保留应用内通知。

## 用户实测返工：Git commit / push + 无遮罩（2026-11-25，HB-068）

- 需求：Git 面板补齐 Commit / Push；fetch / pull / merge / commit / push 期间不要遮罩层。
- 服务：`GitService.commit` 显式 `git add -A` 再 `git commit -m`（面板无逐文件 stage），信息非空且不含控制符；`GitService.push` 先 `rev-parse @{upstream}` 解析成 `<remote>/<branch>` 再推送（`git push @{upstream}` 实测会被当成仓库名而失败）；所有同步命令设 `GIT_TERMINAL_PROMPT=0` 防止凭据提示挂起。`WorkspaceService` 增加同名委托。
- UI：Git 面板底部新增内联「Commit message」输入框 + Commit 按钮，错误就地显示在 `fx-git-error` 行；工具栏 6 个入口（fetch / pull / merge / commit / push / refresh），commit 图标 `GIT_COMMIT`、push 新增 `ARROW_UP_TO_LINE`。去掉 `setDisable(true/false)` 与失败模态框 + dim，只保留 `gitSyncRunning` 去重闸门；提交成功后清空输入框。
- 文档：决策先改 `docs/DESIGN.md` §1.2、`docs/UI_DESIGN.md` §8.1/§16、`.mem/DOC-REVISIONS.md`，并同步只读说明（properties / 原型 / PreviewFixtures）。
- 验证：`GitSyncTest` 新增 commit / 空信息拒绝 / push 三项；`WorkbenchGitChromeTest` 更新为 6 入口并断言无遮罩、无整窗禁用；定向 36 项 + `check-i18n.ps1` + `node --check` 通过；离屏 `target/smoke/git-commit-push-20261125/git.png` 确认面板布局。真机提交 / 推送待用户确认。改动未提交 / 未推送。

## 用户实测返工：恢复会话列表状态 Connecting + 结束后归位（2026-11-25，HB-067）

- 现象：从列表恢复会话时列表行显示 `Running`，恢复完成后没有 Agent 在运行却仍停在 `Running`。
- 根因：恢复路径把「连接中」映射为 `RUNNING`；且 `ensureClient` 的 `Started` 早于 `session/load` 回填 id，空 id 清空了 pane id、摘掉页签映射，最终 `IDLE` 的就地同步被丢弃。
- 修复：`WorkbenchModel.SessionState` 新增 `CONNECTING`（`ui.session.connecting=Connecting`，等待黄），`SessionPane` 的 composer / 状态点 / 占位 / 芯片门禁同步；`SessionController.restore` 改用 `CONNECTING`，`Workbench.stateOf` 防御性映射；`onEvent(Started)` 仅在 id 非空时改 pane id，恢复期不再清空。设计决策先改 `docs/UI_DESIGN.md` §6.4 并在 `.mem/DOC-REVISIONS.md` 留档。
- 验证：`SessionRestoreStateTest`、`WorkbenchSessionSyncTest` 各新增 1 项；定向 34 项 + `check-i18n.ps1` 通过。真机恢复待用户确认。改动未提交 / 未推送。

## 当前 HEAD：工作区 / 正文 / Git 同步 + Agent 名配色回退（2026-11-25）

- 当前 HEAD 为 `7fc70d9`（工作区干净），在 `3582a93` 之后还有三笔提交：
  - `99ee52c`：工作区面板支持打开目录、文件树全部折叠 / 展开（`FFileTree`、`WorkspacePanelView`、`Workbench`）。
  - `1f9e991`：工作区目录在资源管理器打开；消息正文去底色并支持框选复制（`FMessageBody`、`components.css`、i18n）。
  - `7fc70d9`：Agent 名保持默认灰，撤回 `3582a93` 的运行中着色，运行态只由状态点表达；新增手动 Git fetch / pull / merge（`GitService`、`Workbench`、i18n、`GitSyncTest`）。
- 文档同步（本轮，仅改文档）：`docs/UI_DESIGN.md` §4/§6.4、本文件、`.mem/DOC-REVISIONS.md`、`.mem/2026-11-25.md`、`.agents/TODO.md` 中「Agent 名运行中着色」的表述改为「保持默认灰、状态只由圆点表达」；`README.md` 的「打包自动生成 AOT 缓存」改为「脚本中已注释、暂不启用」。代码行为未改动。

## 用户实测返工：状态配色 + 子代理未结束保持 Running（2026-11-25，HB-066）

- 需求：① session 列表与会话头的 Agent 状态颜色（文字 + 状态点）改为运行中绿色、Ready 灰色；② 子代理任务未完成前，会话状态不应结束，保持 Running。
- 配色：`conversation.css` 的 `.fx-session-dot-busy` 改绿、`-ready` 改灰，`panels.css` 的 `.fx-session-row-state-run` 改绿并显式给 `-idle` 灰；会话头 Agent 名保持默认灰（运行态只由状态点表达；中途尝试过的运行中着色已由 `7fc70d9` 撤回）；原型 CSS / JS 同步（`.dot.wait` 保留黄色，避免等待态被误染绿）。设计决策先改 `docs/UI_DESIGN.md` §4 状态色与 §6.4，并在 `.mem/DOC-REVISIONS.md` 留档。
- 子代理（HB-066）：`SessionController` 用 `ToolState.isActive()` 扫描所有工具；`finish()` 在仍有活跃工具（含 QUEUED / WAITING_APPROVAL）且非用户取消时保持 Running，等最后终态再落 Ready；迟到工具更新重新进入等收尾状态；显式 Stop 立即落 Ready 且屏蔽迟到更新。涉及 `syncActivity()` / `onToolUpdated()` / `finish()` / `resolveApproval()` / `resolveQuestion()` / `isBusy()` / `send()` / `stop()`。
- 验证：`SessionSubagentStatusTest` 2 项 + `WorkbenchSessionSyncTest` 新增配色断言；定向 30 项通过；离屏 `target/smoke/status-colors-20261125/running.png` 与 `ready.png` 确认会话头绿 / 灰。真机子代理场景待用户确认。改动未提交 / 未推送。

## 用户实测返工：会话列表按最新时间实时排序 + 打包 AOT 停用（2026-11-25，HB-065）

- 需求：① 注释掉打包脚本里的 AOT 部分（暂不需要）；② 会话列表应按最新对话时间实时调整次序，现状有次序不动的情况。
- 打包：`scripts/package-portable.ps1` 的 AOT 生成段（训练 / 写 cfg / exe 验证）整段用块注释停用，头部说明与末尾输出同步改为「未启用（脚本中已注释）」；`-NoAot` 保留仅为兼容旧调用。PowerShell 语法检查通过；用户此前对该脚本的其它改动（旧 dist 清理、阶段进度输出）保持不动。
- 排序（HB-065）：`Workbench.applySessionRecords` 不再冻结首次加载顺序，改为 `orderSessionIds(records, promoteId)` 从 `updatedAt` 倒序重建（promote 仅作同时间戳兜底）；`onSessionActivity` 把 `SessionIndex.record` 返回的记录先写进 `sessionRecords`，就地同步立刻拿到最新值；`SessionController.send` 在回合开始时即 `emitActivity`（后续回合无 Started，只在结束写会长时间不动），`fail()` 对恢复失败不写索引 / 不置顶。设计决策已先在 `docs/UI_DESIGN.md` §6.3 修订，并在 `.mem/DOC-REVISIONS.md` 留档。
- 验证：新增 `WorkbenchSessionOrderTest` 3 项；定向 `WorkbenchSessionOrderTest,WorkbenchSessionSyncTest,WorkbenchSessionSelectionTest,SessionRestoreStateTest,SessionIndexTest` 22 项通过。真机长会话回合中即时置顶、打包实跑待用户确认。改动未提交 / 未推送。

## 用户实测返工：恢复会话时 Agent 被重置为 codex（2026-11-25，HB-064）

- 现象：从会话列表双击恢复历史会话，列表行的 Agent 在恢复过程中被改成默认 `codex`，原 Agent 要等到下一次真实回合写索引后才回来。
- 根因：`49d5ec1` 的就地同步链 `Workbench.flushSessionRowSync` 取 `pane.agentName()` 作为行 Agent；恢复期芯片还是 `currentAgentName()`（默认 Agent），且客户端已预加载时 `Started` 不发，同步就把 codex 写进行。同一瞬态值还能经 `fail()` → `emitActivity` 写进 `sessions.json`。
- 修复：`Workbench.flushSessionRowSync` 标题 / agent 都取索引记录（只从页签取实时状态）；`SessionController.restore` 增加第三个参数「记录里的 Agent 显示名」，进入 RUNNING 前切好芯片并记入 `restoredAgentName`，恢复期 `Started` 不覆盖它，用户主动换 Agent / 发新提示词后解除固定。`Workbench` 调用点同步传入 `record.agent()`。
- 验证：`SessionRestoreStateTest.restoreKeepsRecordedAgentAgainstDefaultStarted` + 定向 `LucideIconTest,QuestionViewTest,SessionRestoreStateTest,WorkbenchSessionSyncTest` 通过。真机恢复多 Agent 会话待用户重启确认。改动未提交 / 未推送。

## 用户实测返工：QuestionView 问号图标（2026-11-25）

- 现象：用户截图反馈 question 块头部的「？」图标明显不对——渲染成一枚带螺纹的硬币，而不是问号。
- 根因：`LucideIcon.Glyph.QUESTION` 在 a234db8 引入时手抄错了 Lucide `circle-help` 的路径：把 `M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3` 误拆成「左上角一个点 `M9.09 10h.01` + 一条大弧 `M9 10a5 5 0 0 1 5 5c0 1.38 1.19 2.54 3 3`」。`fx-approval-icon-shape` 给金色描边，形状错误就格外显眼。
- 修复：`app/src/main/java/com/fablecode/ui/icon/LucideIcon.java` 改回标准 Lucide `circle-help` 三段 markup；`app/src/test/java/com/fablecode/ui/icon/LucideIconTest.java` 新增 `questionGlyphIsCircleHelp` 钉住路径防回归。
- 验证：定向 `LucideIconTest,QuestionViewTest` 通过；离屏 `target/smoke/question-icon-20261125/question-100.png`（1280×820）确认问号形状正常。未跑全量、未做真窗人工走查 / 浅色主题。改动未提交 / 未推送。

## QuestionView radio 化 + 多 Agent 提问适配（2026-11-25）

- 需求：用户反馈 question 选项不是期望的 radio 样式；并要求原生支持 CodeBuddy `AskUserQuestion`，不依赖 `CODEBUDDY_ENABLE_ASK_USER_FOR_STRUCTURED_INPUT` + `AskUserForStructuredInput` 配置路径。
- 数据 / 服务：新增 `QuestionCodec` 策略接口 + `OpenCodeQuestionCodec`（迁入原 `parseQuestionFields`）+ `CodeBuddyQuestionCodec`（解析 `toolCall.rawInput.questions[]`，`q_N` 字段键、答案映射回问题原文）；`QuestionCodec.forPayload` 按形状探测。CodeBuddy 的提问借 `session/request_permission` 到达，`awaitPermission` 先经 `awaitCodeBuddyQuestion` 识别（依据 `_meta["codebuddy.ai/toolName"]=="AskUserQuestion"` 或 `rawInput.questions` 形状），转 `Event.QuestionAsked` 走 `QuestionView`。答案不能靠 permission 的 optionId 回传（只认 allow/reject 等），故 `AcpPermissionDecision` 携带 `CodeBuddyFollowUp`：由 `AcpClient.resolvePermission` **先**发扩展方法 `_codebuddy.ai/resolveInterruption`（含 answers），**再**回权限 allow/reject（HB-062：顺序颠倒会让 CodeBuddy 先清空 interruption、丢弃答案）；取消发 deny 且不带 answers。识别兼容 Code Mode 包装（`rawInput.toolName` + `rawInput.params.questions`）。识别失败回退常规审批块。HB-063：`AcpClient.environmentFor()` 启动 CodeBuddy 时默认注入 `CODEBUDDY_DEFER_TOOL_LOADING=false`（用户 profile.env 可覆盖），避免 `AskUserQuestion` 被 `DeferExecuteTool` 包装后 answers 被丢弃；新增 `AcpLaunchEnvironmentTest` 3 项。
- UI：选项由 `FButton` 主色按钮改为 `FRadioDot` + 文案的整行可点（单选互斥、多选多亮），保留 minItems / 自定义答案 / 实时解禁；CSS 新增 `fx-question-*`。规格 / 原型（UI_DESIGN §8、DESIGN §8.3、HTML 原型 + design-02/07）同步。
- 验证：`mvn -o -pl app -am test-compile` 编译通过；`mvn -o -pl app -am "-Dtest=!OpenCodeAcpLiveTest" test` **353 项 / 0 失败 / 0 错误**（含新增 `QuestionCodecTest`、`CodeBuddyQuestionFlowTest` 与 `QuestionViewTest` radio 断言）；`check-i18n.ps1`、全部 prototype JS 的 `node --check`、`git diff --check` 通过；离屏 `target/smoke/question-radio-20261125/question-100.png` 确认选项已改为 radio 圆点。真机 CodeBuddy `AskUserQuestion` + `_codebuddy.ai/resolveInterruption` 往返待用户重启后验证。改动未提交 / 未推送。

## 思考强度选择（Effort，2026-11-24）

- 需求：模型思考强度此前没有实现。OpenCode 在 `session/new` 的 `configOptions` 中按当前模型声明 `category=thought_level` 的 select（真实值 `low` / `high` / `max` / `default`，外加 `id=effort`），客户端需要展示并允许切换。探针还确认：OpenCode **不会**在模型切换或新会话时记住用户档位，切回旧模型会回到 `default`，所以偏好必须由客户端保存。
- 数据 / 服务：`SessionThoughtLevel` + `AcpThoughtLevelState` 解析 `thought_level`（缺 category 时兼容 `id=effort`），分组展开、值与名称保留 Agent 原文；`Event.Models` 扩展为 `(models, current, thoughtLevels, currentThoughtLevel, modes, currentMode)`，保留旧 2 参 / 4 参构造。`selectThoughtLevel(value)` 只接受声明值，走 `session/set_config_option`，确认前不改当前值；失败发 `Event.EffortChangeFailed` 并保留最后确认值。`AcpSessionService` 把 `session/new`、`session/load`、模型切换、`config_option_update` 的配置解析收敛到 `applyConfigOptions`，避免三组状态各自更新。
- 记忆：新增 `EffortMemory`（按 Agent 配置 id + 模型），生产实现落在 `SessionController.SettingsEffortMemory`，写入 `AppSettings.efforts`（`settings.json`，上限 64，同键只留最新）。只在 `session/new` 与模型切换后补写；`session/load` 以 Agent 返回值为准；补写失败只记 WARN，不阻断会话创建。
- UI：`SessionPane` 新增独立 `fx-effort-chip` / `fx-effort-pop`，顺序 `Agent · Model · Effort · Mode · Context · Send`；未声明时 `visible=false + managed=false`，未知当前值原样显示；确认前禁用芯片与 Send，失败恢复可操作并插入系统错误行。切换 Agent 清空旧档位。i18n 新增 `ui.composer.effort_title` / `ui.composer.effort_foot` / `ui.chat.effort_change_failed`，两份资源同步。
- 规格 / 原型：`docs/DESIGN.md` §6.5 + §6.4 的配置替换说明；`docs/UI_DESIGN.md` §6.3（芯片顺序、加载态）与 §7.3.1；`.mem/DOC-REVISIONS.md` 两条。原型 `design/ui-prototype.html` 增加 Effort 芯片 / 浮层，`design-06-agent-picker.js`、`design-01-conversation.js`、`design-04-conversation.css` 同步；预览新增 `effort-picker` 场景与 `PreviewFixtures.thoughtLevels()`。
- 验证：定向 `AcpSessionServiceTest`（26 项，含解析 / 切换 / 失败 / 新会话与模型切换补写）、`SessionEffortPickerTest`（2 项）、`SettingsStoreTest`（13 项，含记忆往返与上限）、`I18nTest`（5 项）全部通过；`check-i18n.ps1`、`node --check` 通过；`effort-picker` 离屏截图 `target/smoke/effort-20261124/effort-100/125/150.png` 确认芯片顺序、浮层标题 / 勾选 / 脚注与三档缩放。未跑全量测试，未做真窗口人工走查与浅色主题。改动未提交、未推送，等待用户确认。

## question 工具返工（2026-11-24）

- 背景：上一轮 `question` 工具只做了协议往返和离屏 fixture，协议测试把 schema 写成「每字段 `required: true`」，与 OpenCode 真实报文不符；`acp-2026-11-24.log` 中没有任何 `elicitation/create`，说明没有真正端到端触发过。代码复核发现三个实际缺陷。
- ① 必填解析：JSON Schema 的 `required` 在根节点且为数组（OpenCode `opencode.exe` 构造 `requestedSchema` 时写 `required: f.filter(E=>E.required).map(E=>E.key)`），旧代码读 `property.path("required").asBoolean(false)`，永远 false，导致必填 / `minItems` 全部失效。`AcpSessionService.parseQuestionFields` 改为先读根级数组，字段布尔值仅作兼容后备。
- ② Answer 解禁：`QuestionView` 的 `answer.setDisable(!isComplete())` 只在构造时执行一次，选中选项 / 输入自定义文本后不会重算。现在持有 `answerButton`，选项切换、自定义文本变化都调用 `refreshAnswer()`；多选按「已选数量 + 自定义算一项」对照 `max(1,minItems)`。
- ③ 自定义答案：`collectAnswer()` 旧逻辑是「有选项就丢掉自定义 / 有自定义就丢掉选项」，与 OpenCode 的合并语义相反（单选 custom 覆盖选项，多选 custom 追加到数组）。现在同时写入 `key` 与 `key_custom`。
- ④ 自由文本键：无选项的自由文本字段没有 `_custom` 派生键，旧 `collectAnswer()` 却把文本写到 `<key>_custom`，Agent 拿不到 `key`。现在无选项字段写 `key`，只有「有选项 + 允许自定义」才写 `<key>_custom`；多选自由文本按单元素数组回传。
- 附带：`QuestionOption` 增加 `description`，字段说明渲染为正文、选项说明挂 tooltip；提问排队数改由 `AcpClient.pendingQuestionCount` 统计；`SessionController.answerQuestion` 检查服务层返回值，已取消时显示 `Cancelled` 而不是 `Answered`。
- 验证：新增 `QuestionViewTest` 7 项（必填单选 / 必填自由文本 / 自由文本回传到字段键 / 选项 + 自定义同时回传 / 多选自定义追加 / 多选 minItems / 可选多选 minItems）；`AcpQuestionFlowTest` 增至 7 项，改用根级 `required` 并覆盖旧布尔形态；定向测试 `AcpQuestionFlowTest,QuestionViewTest,AcpSessionServiceTest,SessionTranscriptStoreTest,ConversationActivityTest,ApprovalModelTest,I18nTest` 全部通过。全量 `mvn -o test`（fableui + app）340 项通过 / 4 项跳过（`OpenCodeAcpLiveTest` 需真实 Agent 环境）。`question` 场景离屏回归截图 `target/smoke/question-fix-20261124/question-100/125/150.png`（1424 / 1780 / 2136 宽）。未做真实 OpenCode question 端到端触发、真窗口人工走查与浅色主题。
- 文档补齐：`.mem/DOC-REVISIONS.md` 补 UI_DESIGN §7.4 与 DESIGN §8.3 的 2026-11-24 两条（首版 + 返工）；`docs/HARD-BUGS.md` 新增 HB-059；`docs/DESIGN.md` / `docs/UI_DESIGN.md` / `.mem/MEMORY.md` / `.mem/2026-11-24.md` / `.agents/TODO.md` 同步。

## session 中 question 工具（ACP elicitation，2026-11-24）

- 需求：OpenCode 的 `question` 工具在 FableCode 会话里完全没有呈现——Agent 在 `initialize` 阶段没有看到客户端的 `elicitation.form` 能力，发起 `elicitation/create` 后收到 METHOD_NOT_FOUND，最终按「无法展示」取消提问。本次把「Agent 向用户提问」作为独立于权限审批的往返接入会话流。
- 协议：`AcpClient.initialize()` 在 `clientCapabilities` 里声明 `elicitation:{form:{}}`（空对象，HB-061；布尔 true 会被 ACP SDK 1.6.0 反序列化成未声明）；新增处理 Agent→客户端 JSON-RPC request `elicitation/create`（`mode=form` / `sessionId` / `message` / `requestedSchema` / 可选 `toolCallId`）。回答回传 `{"action":"accept","content":{...}}`；取消 / 会话取消 / 关闭回传非 accept 动作（Agent 据此取消 ask）。请求进入独立 `fablecode-acp-question` 线程，不占协议读线程。
- 服务层：`AcpSessionService` 新增 `Event.QuestionAsked`，把表单 schema 解析为 UI 字段（选项 / 自定义 `_custom` 派生键 / 多选 `minItems`），阻塞等待 `answerQuestion(requestId, content)` / `cancelQuestion(requestId)`；取消与关闭批量唤醒等待者；记录最后一次工具名用于提问块的工具上下文。
- UI：`ConversationItem` 扩展 `QuestionRequest` / `QuestionResult`，行内问题块与收起结果行复用 `fx-approval-*` 视觉（`QuestionView`，新增 `QUESTION` 图标）。字段选项按钮支持单选 / 多选，自定义答案框对应 `_custom` 键；必填未作答时 Answer 禁用。`WorkbenchModel` 新增 `WAITING_QUESTION` 生命周期 / 活动阶段，输入器、页签与状态文案区分「等审批」与「等回答」；会话头提供 Review question 跳转。`SessionTranscriptStore` 保存提问结果，重启后未决提问按「已取消」保留一行事实。
- 规格 / 原型：`docs/DESIGN.md` §8.3、`docs/UI_DESIGN.md` §7；原型 `design/ui-prototype.html` 增加 Inline question 场景，`design-00/01/02/08` 脚本与 `design-07-modal.css` 同步。
- 验证：新增 `AcpQuestionFlowTest`（能力声明、回答回传、取消回传、参数校验、schema 解析）；`AcpSessionServiceTest` 客户端工厂改六参；`workbench` 新增离屏预览场景 `question`（`PreviewFixtures.question()` + `scripts/preview-ui.ps1`）；定向测试 `AcpQuestionFlowTest,I18nTest,AcpPermissionFlowTest,AcpSessionServiceTest,SessionTranscriptStoreTest,ConversationActivityTest,ApprovalModelTest` 通过，`mvn compile`、`check-i18n.ps1`、`node --check`、`git diff --check` 通过；离屏截图 `target/smoke/question-20261124/question-100/125/150.png`（1424/1780/2136 宽）与审批回归图 `permission-100.png`。未跑全量 / 真窗人工走查 / 浅色主题，未提交，等待用户确认。**上节的 required / Answer / 自定义答案缺陷与返工见本文顶部「question 工具返工」。**

## 输入器文件附件（2026-11-23）

- 需求：输入框支持添加文件；范围确认为回形针按钮 + 拖拽 + 剪贴板文件粘贴，文件只发 ACP `resource_link` 引用，所有普通文件都收（图片走现有图片链路、目录拒绝），单条最多 8 个；Agent 不支持图片时图片文件降级为文件引用。
- 协议：`resource_link` 属 ACP baseline，不做能力门控；发送顺序固定 `text` → `image` → `resource_link`。文件块只带 `uri` / `name` / 可选 `mimeType` / `size` / 工作区相对路径 `title`，不复制、不内嵌内容。
- 实现：`app/src/main/java/com/fablecode/attachment/FileAttachment.java` + `FileAttachments.java`（目录拒绝、规范化路径去重、上限 8、剪贴板文件列表），`ClipboardImages` 增加 `isImageFile` / `fromPath` 复用图片缩放编码。`SessionPane` 统一附件条（图片在前、文件 chip 在后）、回形针按钮、拖拽覆盖层与文件粘贴；`FFileChip` 高 26、文件名最大 160、14px BARE 删除角标。`ComposerPayload` / `ChatMessage` 扩展 files，`ConversationView` 在正文前渲染附件；`SessionTranscriptStore` 只存路径与元数据，恢复时按存在性显示 `File unavailable`。
- 发送前再次校验文件存在性并剔除已消失项；空文本但有文件可发送，会话标题显示 `1 file` / `N files`。
- 规格 / 原型：`docs/UI_DESIGN.md` §6.1 / §6.3、`docs/DESIGN.md` §6.3；`design/ui-prototype.html`、`design-04-conversation.css`、`design-01-conversation.js` 同步附件按钮、chip 与拖拽覆盖层。
- 验证：新增 6 组测试；全量排除 `OpenCodeAcpLiveTest` 后 **318 项 / 0 失败 / 0 错误 / 0 跳过**；`check-i18n.ps1`、`node --check` 通过；离屏 `target/smoke/composer-files-20261123/files-100/125/150.png` 与 `drop-100/125/150.png`。
- 未覆盖：真窗口人工走查三个入口、超大文件、工作区外文件、删除后发送、浅色主题与真实高 DPI；改动尚未提交，等待用户确认。

## 工具汇总去 `Running` + 底部短语收敛（2026-11-23）

- 用户反馈：Agent 活动总行在运行中显示 `ran 1 command, edited 1 file, used 1 tool · Running`，与底部活动行重复；底部 `Running command` 读起来像「正在运行的命令」，要改成 `Running...`。
- 改动：`app/src/main/java/com/fablecode/ui/conversation/ToolSummary.java` 不再追加运行后缀，只保留分类计数与失败 / 取消计数；排队且同组没有运行工具时仍附 `Queued`。`ui.agent.status.running_command` 在 `messages_en.properties` / `messages.properties` 中改为 `Running...`，底部活动行与标题栏共用同一短语（编辑 / 读取仍为 `Editing file` / `Reading file`）。
- 原型同步：`design/prototype/js/design-00-core.js` 的 `running` / `jump` 场景 `tool` 改为 `Running...`；`design-01-conversation.js` 的汇总行在 `running_tool` 时只输出计数。规格 `docs/UI_DESIGN.md` §6.1 / §6.2 / §6.3 同步。
- 测试：`ToolSummaryTest`（运行 / 完成同为纯计数，运行 + 排队不补 `Queued`）、`ConversationActivityTest` 运行态总行断言更新；`SessionChromeStatusTest` 改用 i18n key。
- 验证：全量排除 `OpenCodeAcpLiveTest` 后 **304 项 / 0 失败 / 0 错误 / 0 跳过，BUILD SUCCESS**；`check-i18n.ps1` 通过；`node --check` 两份原型 JS 通过；离屏 `target/smoke/summary-status-20261123/running-100/125/150.png` 确认总行无 `.Running`、底部与标题栏为 `Running...`。
- 未覆盖：真窗口人工扫光 / 悬停走查、浅色主题、真实高 DPI。

## 静止工具行被流光染色（2026-11-23）

- 用户反馈：Agent 活动分项里的命令标签颜色奇怪——悬停时名称变成更亮的「着重色」，后面参数 / 命令原文不跟着变，移开鼠标也不恢复。
- 根因（HB-058）：HB-056 为「布局变化立刻重算光带」在 `FTextShimmer` unified 模式挂了 `layoutX` 监听，监听无条件调 `apply()`；已完成 / 排队的工具行虽然 `shimmer(false)`，但布局照常发生，于是被写入某一帧渐变。名称落在光带暗端（比 `text-primary` 暗一档），悬停触发样式重算还原三个目标，视觉上只有名称变亮。停止路径另有缺陷：unified 只记录共享基色来源的那一个目标，`restoreOriginals()` 只还原它，其余目标卡在最后一帧渐变。
- 修复：`layoutX` 监听仅在 `timeline` RUNNING 时重画；unified 分支对所有可见目标 `baseOf(...)` 记录各自 CSS 文字色，停止时逐目标还原（共享基色仍只用于光带 Stop）。
- 验证：`FTextShimmerTest` 新增 `inactiveUnifiedShimmerNeverTintsOnLayout` / `stoppingShimmerRestoresEveryTarget`；全量排除 `OpenCodeAcpLiveTest` 后 304 项 / 0 失败 / 0 错误 / 0 跳过；离屏图 `target/smoke/shimmer-fix-20261123/probe-groups-100/125/150.png`（展开的完成 / 运行工具组）、`after-running-100.png`。
- 未覆盖：真窗口悬停 / 完成态人工走查、浅色主题、真实高 DPI。

## 图片附件尺寸收紧 + 预览窗口可缩放（2026-11-23）

- 用户反馈：① 输入器图片缩略图太大、关闭按钮太大；② 图片预览窗口要支持缩放。
- 修复：输入器待发送条缩略图收紧 `120×80` → `96×64`（历史消息里的 `160×100` 保持不变）；删除角标收紧
  高 18 → 14、图标 13 → 10、padding 清零、距缩略图边缘 2，BARE 变体与状态栏 Git 按钮一致。
  预览：新增 `FImagePreview`（`app/src/main/java/com/fablecode/ui/components/`），预览弹窗
  `FxDialog.Size.WIDE` + `resizable(true)`（`minSize(360, 260)` + `contentFill(true)`）。
  `FImagePreview` 按可用区域等比适应且**不放大超过 100%**；缩放全部由窗口层承担（拖拽边缘 / 不放大）。
  - 文件名信息：从正文头部副标题（`attachment.name()`）移出，改挂到 title bar 中部
    （`FTitleBar.setCenterContent(Pane)`）；`FxDialog` 副标题传 `null`（不显示文件名行）。
  删除按钮加 2px 边距，避免紧贴边框。
- 验收：截图 `target/smoke/composer-images.png`、`image-preview.png`、`image-preview-dialog1.png`；
  单图不放大、缩略图尺寸断言 `96×64` / 删除角标存在、预览弹窗可缩放 + 内容撑满（`FImagePreviewTest`）
  均通过；`mvn -o test` 相关用例通过；`check-i18n.ps1`、`git diff --check` 待跑。
- 未覆盖：真窗口人工拖拽缩放、真实粘贴截图、高 DPI。
- 配套完善：`FxDialog` 新增 `modal(boolean)`（默认 true，modal 下不显示最小化）；`resizable(true)` 现自动显示标题栏最大化 / 还原按钮（`FTitleBar` 可见性联动），固定尺寸对话框不显示。新增 `FxDialogTest` 两项回归（`resizableTogglesMaximizeButtonVisibility`、`modalTogglesMinimizeVisibility`）。
- 本轮补充：`FImageThumb.showPreview` 把文件名从 dialog 副标题移到 title bar 中部（`FTitleBar.setCenterContent`），正文不再显示文件名行；截图 `target/smoke/image-preview-dialog1.png` 随之重出。

## macOS 试用 fat 包（2026-11-23）

- 需求：用 Maven 打一个可运行 fat jar，发给朋友在 Mac 上试用。
- 构建：根 POM 集中管理 `maven-shade-plugin` 3.6.0；`app/pom.xml` 新增 `fat-jar` profile（单 jar 合并 app / fableui / JavaFX / Jackson，`Main-Class=com.fablecode.App`，排除 `module-info.class` 与签名文件，合并 `META-INF/services`）。命令：`mvn -Pfat-jar -Djavafx.platform=mac-aarch64 -Dfat.jar.name=fablecode-0.1.0-mac-arm64 -DskipTests package`，Intel 用 `-Djavafx.platform=mac`。
- 产物：`app/target/fablecode-0.1.0-mac-arm64.jar` / `-mac-x64.jar`（各约 12.3 MB，内含 `libglass.dylib`、`libprism_mtl.dylib` 等 8 个原生库）；`dist/FableCode-mac-0.1.0/` 内含两份 jar、`README-mac.md`、按 `uname -m` 选 jar 的 `start-mac.command`、`acp.example.json`，并已压成 `dist/FableCode-mac-0.1.0.zip`（22.3 MB，gitignored）。
- 验证：同 profile 用 `-Djavafx.platform=win` 打出的 Windows fat 包真实启动 10 秒未退出，settings 正常加载；mac 包只做结构核对（主类、8 个 `.dylib`、无 `.dll` / `module-info`），**未在 Mac 真机运行**。
- 限制：fat 包不含 JDK，目标机需 JDK 25；未签名 / 未公证，首次启动需右键打开或 `xattr -dr com.apple.quarantine`；OpenCode CLI 仍需自行安装并在设置页添加 Agent（或复制 `acp.example.json` 到 `~/.fablecode/acp/`）。
- 构建备注：OpenJFX 的 Intel Mac 分类 jar 在 aliyun 镜像缺失，打包时用临时 settings 直连 Maven Central（`-gs` + `-s` 同时覆盖全局镜像）；arm64 分类 jar 可走原镜像。

## 文档校正：文件预览虚拟化状态（2026-11-23）

- 文件预览虚拟化实际已在 2026-11-16 落地（`app/src/main/java/com/fablecode/ui/shell/CodeLinesView.java` + `FilePane.java`），但 `.mem/MEMORY.md` 的阶段 B「剩余项」与 `.agents/TODO.md` 的 2026-11-13 段落仍标为未完成，本轮只改文档：删掉 MEMORY 的滞后表述，TODO 条目改为 `[x]` 并指向实现文件。
- 未改代码、未跑测试。虚拟化范围仍限于行节点（整份文件一次性读入内存，行节点滚动时重建而非复用）；真窗口滚动惯性、高 DPI、超长单行裁切的人工走查仍未做。

## 上下文计量 / 输入器加载态 / 浮层滚动（2026-11-22）

- 用户连续四轮反馈并已全部落地：① Settings/About 的 Language 行颜色与 Read-only 徽标；② 会话头 Agent 状态离左缘太远；③ 输入器缺少上下文用量，四个组件加载时没有统一反馈；④ 模型浮层高出屏幕、短菜单却出现滚动条。

- ① 设置 About：Language 值改用 `FKeyValueList.add(...)`（`f-key-value-value` → `text-secondary`），与 Version / Runtime 等行一致；删除 `Read-only` 徽标与 `UI_SETTINGS_ABOUT_READONLY` / `ui.settings.about.readonly`。会话头 `.fx-session-head` 左内边距由 24 改为 8（原型 `design-04` / `design-08` 同步）。

- ② 上下文计量：`AcpSessionService` 解析 ACP `usage_update`（`used` / `size`，忽略 `cost`）并发布 `Event.Usage`；`SessionController` 回填 `SessionPane.setContextUsage(...)`。Send 左侧显示 14px 进度环 + `48.2k / 200k`，占用 ≥80% 切 warning；tooltip / 无障碍文案给百分比。Agent 未上报时整块隐藏（不显示 `Context…` 占位），换 Agent 清空旧值。

- ③ 输入器加载态：`SessionPane.setComposerLoading(true)` 时 Agent / 模型 / 权限芯片与上下文计量整体收起，改为一行 `Loading <Agent> · agent, model and permissions…`（`FTextShimmer` 复用活动行扫光），Send 禁用；`Event.Models` 回填后结束，失败立即恢复芯片。`SessionController` 在初始预加载与切换 Agent 时开启。新增预览 `composer-loading`。

- ④ 浮层高度与滚动：`FPopover` 卡片高度上限为窗口高度 60%，首选方向装不下时翻到空间更大的一侧；超出部分进入内部 `FScrollPane`（仅纵向）。首个标题固定在 header，不随列表滚动；靠近右缘时改为右缘对齐锚点。展开时滚到当前勾选行，键盘 ↑↓ / Home / End 把高亮行滚进视口；`showAt(...)` 右键菜单同样受上限约束。新增预览 `model-long-list`（40 个模型）与 `mode-picker`（短菜单无滚动条）。

- ⑤ 短菜单误滚动（本轮返工修复）：`ScrollPane` 计算 pref 高度时不向内容传宽度，带 `wrapText` 的模式说明按单行 75px 测量、实际两行 105px，视口少 30px → 两条选项也出现滚动条。修复为按内容真实宽度量 `body.prefHeight(width)` 并显式设置滚动层 `min / pref / max`；短内容留 1px 余量，长内容才滚动。回归 `FPopoverOverflowTest.shortMenusDoNotShowScrollBars` 覆盖，证据见 HB-057。

- 验证（最后一次性验证，本轮收尾未重跑）：`fableui` 70 项 / 0 失败；`app` 290 项 / 0 失败 / 0 错误 / 0 跳过；`check-i18n.ps1`、`git diff --check` 通过。离屏证据：`target/smoke/context-no-pending-crop.png`、`composer-loading.png`、`model-long-list-3.png`、`mode-picker.png`、`about-after.png`、`session-head-after.png`。
- 未覆盖：真实窗口人工走查（滚动 / 键盘 / 不同 DPI）、100 / 125 / 150 三档、浅色主题、真实 OpenCode 的 `usage_update` 时机与长模型列表交互；分支浮层的搜索框目前与列表同处滚动区，长列表时搜索会随列表滚出（UI_DESIGN §8.2 已按实际行为修订）。

## 会话列表并行打开 + 流光统一（2026-11-20）

- 用户提出两点并先要分析：① Agent working 时无法从会话列表打开另一个会话；② 工具行扫光的「前面标签」与「后面内容」仍各扫各的。分析确认后同轮落地修复。

- ① 会话列表无法切换（两处独立根因）
  - **静默拦截**：`Workbench.initPanels()` 的 `sessionsView.setOnOpen` 命中 `sessionController.isBusy()`（= `sending || restoring`）时直接 `tabBar.select(active); return;`，无提示无日志。它查的是**当前激活页签**的控制器，所以别的页签在跑并不阻塞；被拦的是「当前页在跑时打开任意会话」。
  - **破坏性路径**：目标会话 `record.cwd` 与 `projectRoot` 不同时先调 `switchWorkspace(cwd)`，旧实现无条件 `tabBar.closeAll()` → `onTabCloseRequested` → `controller.close()`（`closed = true` + `service.close()`），把所有正在跑的回合一起杀掉，且 `switchWorkspace` 没有 busy 守卫。
  - 修复：新增 `Workbench.sameSession(controller, sessionId)`，拦截收窄为「当前页正在恢复 / 发送**同一个**会话」；`switchWorkspace` 保留页签，改为逐个 `SessionController.rebind(next)` 只换后续会话 cwd，`sessionTabs` 为空时才补开空会话。
  - 配套：`SessionController.rebind(Path)` + `sessionId()`；`AcpSessionService.cwd` 由 `final` 改 `volatile` 并新增 `rebind(Path)`——只换目录，不动连接与串行 worker，在跑的回合按旧目录收尾。`close()` 注释改为「只有页签真的关掉才调」。

- ② 扫光不统一
  - 根因：11-19 的 `FTextShimmer.unified(...)` 只统一了渐变**坐标系**，`baseOf()` 仍按目标各自取基色；`.f-status-row-name` 用 `-fx-fableui-text-primary`、`.f-status-row-argument` 用 `-fx-fableui-text-secondary`，`dimOf/peakOf` 各按自己 base 推导，明暗基准不同 → 仍是两条光带。行尾 `hint`（命令原文）根本不在光带内。
  - 修复：unified 模式新增 `unifiedBase`（取第一个可见目标已解析文字色并锁定），所有目标共用 `unifiedStops(peak, dim)`；跨度 `band` 只算到最后一个**可见**目标（默认隐藏的 `hint` 不拉长光带），不可见目标不染色；`restoreOriginals()` 同时清空 `unifiedBase`；unified 模式监听 `layoutX` 立即重算，布局变化不再滞后一帧。`FStatusRow` 改为 `FTextShimmer.unified(name, argument, hint)`。
  - 探针实测（900×120 离屏）：三个 Label 的 Stop 完全一致（`0x707070` 底带 / `0x242424` 高光），跨度 393 / 393 / 393，起点差 −118 / −110 与 `localToScene` 偏移吻合 → 一条连续光带。

- 验证：全量 `mvn -o -q test '-Dtest=!OpenCodeAcpLiveTest'` 聚合 **Tests=350 Failures=0 Errors=0 Skipped=0**（基线 348）；`check-i18n.ps1` EXIT=0；`preview-ui.ps1 -Scenario running/standard -Shot …` 均 EXIT=0 并已目视确认。
- 新增回归：`FTextShimmerTest.unifiedGradientSharesOneCoordinateSpace` 补断言「两目标 Stop 相同 / 跨度相同 / 高光 = `peakOf(unifiedBasePaint())`」（旧实现按各自 base 算，原测试测不出）；新增 `hiddenTargetDoesNotStretchUnifiedBand`、`WorkbenchWorkspaceSwitchTest.switchingWorkspaceKeepsSessionTabs`。
- 未覆盖：真窗口人工走查（并行打开多会话手感、切工作区时在跑回合是否真的不中断）、浅色主题光带观感、真实高 DPI。

## 启动脚本兼容修复（2026-11-20）

- 现象：Windows PowerShell 5.1 直接运行 `scripts/run-app.ps1` 报 `Unexpected token '鍚姩'`；脚本按 GBK 解析 UTF-8 中文，首个中文字符串即语法错误。
- 修复：`scripts/` 下 8 个 `.ps1` 统一补 UTF-8 BOM，使 5.1 与 7.x 都按 UTF-8 读取；`run-app.ps1` / `run-ui.ps1` / `preview-ui.ps1` 的 classpath 排除本地仓库里的旧 `fableui` jar，改挂 reactor 的 `fableui\target\classes`（`run-app.ps1` 另校验目录存在），避免组件签名变更后 `NoSuchMethodError`。
- 验证：PowerShell 5.1 解析 8 个脚本通过；`run-app.ps1 -NoBuild` 正常拉起进程；`preview-ui.ps1 -Scenario standard -Shot …` EXIT=0 出图；`mvn compile` EXIT=0。

## 四处 UI 对齐与动效修复（2026-11-19）

- 四处修复均已实现并完成全量验证，本轮只补交接文档；改动涉及 12 个文件（生产源 / CSS / 测试），分两笔本地提交、未推送。
- ① 会话详情浮层标题：`FPopover.addTitle(String,Node)` 新增重载；`SessionPane.rebuildDetails` 用带 INFO 图标的标题行；`base.css` `.f-popover-title-row` 把标题行左缘与详情键标签对齐（此前标题 8px、行 2px，差 6px）；`conversation.css` 新增 `.fx-session-details-title-icon`，`FPopoverActiveItemTest` 覆盖。**同日后续微调**：标题 INFO 图标 12→14px（`LucideIcon.create` 把 1.75 描边烘进 24 栅格的 Scale，12px 有效描边仅 0.875px 亚像素而发虚，14px 约 1.02px）；详情行去掉固定 92px 键列、间距 10→8，值紧贴标签且间距统一；原型 `design/prototype/css/design-07-modal.css` 以 `.session-details-pop` 作用域覆盖（通用 `.kv .k{width:92px}` 保留给审批正文等其它 KV 列表）。
- ② 工具活动行 14px 箭头槽：`FStatusRow.arrowSlot(boolean)` / `syncArrowSlot()` 为无 detail 行预留空白箭头位，使名称标签与有真实 chevron 的行左缘对齐，空白槽不画箭头（不误导成可点却无功能的箭头）；`ToolGroupView.buildRow` 链 `.arrowSlot(true)`。新增 `ToolGroupViewTest.rowsReserveArrowSlotWithoutDetail`。**踩坑（耗一轮迭代）**：`IconPaths.create` 把 `.f-status-row-arrow` 加在内层 `Path` 上，而显隐切换在外层 `Pane`；测试必须检查外层视口，不能用 `lookup(".f-status-row-arrow")` 判断显隐。
- ③ 等待审批 loader 旋转：`SessionPane.updateComposerPresentation()` 改为传 `animated = active`，活动行可见期间（含 WAITING_APPROVAL）LOADER 持续旋转，不再冻结；`ConversationView` 字段 / javadoc 同步，`ConversationActivityTest:165` 改为 `assertTrue`。
- ④ 工具行连续扫光：`FTextShimmer.unified(...)` 让名称标签与参数文本共享同一渐变坐标空间（偏移用 `localToScene` 计算，失败回退累计跨度），一条亮带连续扫过两者，取代两次独立扫光；`FStatusRow` 改用 `FTextShimmer.unified(name, argument)`。新增 `unifiedGradientSharesOneCoordinateSpace` 与包内钩子 `gradientStart(int)`；单目标（汇总行）扫光不变。
- 验证：`mvn -o -q test '-Dtest=!OpenCodeAcpLiveTest'` → EXIT=0；排除 `OpenCodeAcpLiveTest` 后两模块聚合 surefire **Tests=348 Failures=0 Errors=0 Skipped=0**（基线 345/0）；`scripts/check-i18n.ps1` → `i18n static scan passed`，EXIT=0；`scripts/preview-ui.ps1` 离屏截图 `running-100.png`（1424x892）、`running-125.png`（1780x1115）、`running-150.png`（2136x1338）、`permission-100.png`（1424x892），均 EXIT=0；`git diff --check` 干净。
- 未覆盖：真窗口 / 人工交互走查、真实高 DPI 显示器、浅色主题校准。

## JDK 25 AOT 缓存接入便携版（2026-11-19）

- 需求：缩短 jpackage 产物 exe 的启动时间；用户拍板直接做 AOT（Project Leyden），先不做 AppCDS 试水。
- 实现：`scripts/package-portable.ps1` 在 jpackage 生成 app-image 之后，用**本轮 runtime 的 java** + 从 `FableCode.cfg` 读出的**真实 classpath** 离屏训练一次生产入口（`-Dfablecode.shot` 跑完自动退出），生成 `app/FableCode.aot`（45.3 MB），再把 `-XX:+UnlockExperimentalVMOptions` 与 `-XX:AOTCache=$APPDIR\FableCode.aot` 写进 cfg 的 `[JavaOptions]`；最后用 exe 离屏启动并断言 `-Xlog:aot` 报告 `Using AOT-linked classes: true`，否则打包失败。
- 可维护性：缓存与本轮 runtime + classpath 强绑定，每次打包都会重新生成；`-NoAot` 可关闭（减小体积 / 排查启动问题）。过期缓存不会被静默使用——启动断言会兜底报错。
- 验证：`package-portable.ps1 -Clean` 通过，产物 106.9 MB（此前 61.5 MB）。新产物 exe 离屏启动 5 次中位数 **4045 ms → 2654 ms（约 34% 提速）**，早期实验批次约 41%。`mvn -o test '-Dtest=!OpenCodeAcpLiveTest'` 345 项仍全部通过（本轮无 Java 改动）。
- 未覆盖：真窗口冷启动人工计时；AOT 对本地历史恢复 / 权限往返路径的类覆盖尚未单独量化；浅色主题与高 DPI 未覆盖。
- 代价：映像增大约 45 MB；每次改 jar 必须重打包，否则缓存过期（已有启动断言兜底）。

## 恢复瞬间活动行错位 / 圆圈停转 + ACP 通知日志刷屏（2026-11-19 收尾轮）

- 用户复测（前几轮卡顿已解决后）：① 双击恢复瞬间会话区 "Connecting…" 加载状态位置不对（出现在左上角而非消息流末尾），前面的圆圈不转；② 截图显示 ACP 刷出大量完全相同的 `notification_received method=session/update` 日志。
- 问题一（活动行）：`SessionController.restore` 旧顺序先 `setState(RUNNING)` 把活动行挂到尚未重建的消息列顶部（左上角）；渐进渲染冻结消息列时活动行的父节点 / 动画启停判断只认 `thread`，被摘下后停转。`ConversationView` 新增 `activityOverlay` 视口底部浮层（`Pos.BOTTOM_CENTER` + 底margin 16、CSS `.fx-conversation-activity-overlay` 限宽 840 / 左右内边距 24），冻结条件改为 `threadDetached || historyReplayBatch`，活动行走浮层不进滚动内容；`detachThread` / `attachThread` / `showActivityOverlay` 与动画启停同步改认浮层父节点。`restore` 调整为先 `setItems` + `beginHistoryReplay()` 再 `setState` / `setAgentActivity(CONNECTING)`，从第一帧就落在底部浮层。
- 问题二（通知日志）：新增 `com.fablecode.acp.NotificationLogAggregator`，按方法以 1 秒窗口聚合——同窗口重复通知只输出一行 `count=N window_ms=M`（单条沿用原 `notification_received method=` 格式），方法切换 / 请求响应到达 / 连接结束立即结算剩余窗口。`AcpConnection` 读线程 `handleNotification` 用 `record`、`handleResponse` 与 `readLoop` finally 用 `flush`，不做同步。
- 验证：新增 `NotificationLogAggregatorTest` 5 项（重复折叠 / 单条原格式 / 窗口边界 / 方法切换结算 / 空闲新窗口）；全量排除 live 后 **345 项 / 0 失败**（5 个相关类全绿：NotificationLogAggregatorTest 5、ConversationActivityTest 18、ConversationHistoryReplayTest 3、SessionRestoreStateTest 1、AcpConnectionTest 6）；HB-054 已记录。
- 未覆盖：真窗口里 Connecting 位置与圆圈旋转的人工走查；通知聚合的日志量下降未做定量对比（仅逻辑回归）。代码实现与测试已在 `59baec2`（代码）/ `45bea2a`（测试）提交，本轮仅补交接文档。

## 恢复末尾再次卡死：抽屉日志 / stderr 洪泛（2026-11-19 第三轮）

- 用户复测：双击恢复后聊天记录很快可见，随后又卡住；时好时坏，和会话规模相关。
- 定位一：`session/load` 后台回放期间，每条 `session/update` 通知都会写一条 ACP 日志（`AcpConnection` 的 `notification_received`）。日志监听器在日志线程同步回调 `Workbench.onLogEvent`，旧实现为每条日志排一个 `Platform.runLater`，在 FX 线程建行、裁到 200 行、全量过滤并两次布局滚动。实测会话有 1457 条回放更新，即约 1500 次完整过滤 + 布局，全部发生在内容已可见之后——而 Logs 抽屉其实默认收起。
- 定位二：Agent stderr 每来一行，`Workbench.onAgentStderr` 就建一个 Label 并对整个 Output 抽屉跑 `applyCss + layout`（`scrollToTail`），收起时同样照建，行数越多单次布局越贵。
- 修复：抽屉两个页签都按「是否可见」闸门——Logs 隐藏时日志只进环形缓冲，打开时按缓冲整表重建；可见时 100ms 节流合并、只留最新 200 条、一批只做一次过滤与滚动。Output 隐藏或未建节点时 stderr 只进缓冲（上限 2000 行），打开时一次补齐、只滚动一次。`collapsedProperty` 与页签切换统一走 `syncDrawerUi()`；预览 fixture 不参与重建。
- 验证：新增 `WorkbenchLogStreamTest` 两条；全量排除 live 后 340 项（FableUI 62 + 应用 278）/ 0 失败；`scripts/check-i18n.ps1` 与 `git diff --check` 通过；HB-053 已记录。
- 未覆盖：真实窗口长会话人工走查（沙箱无本地会话快照与 OpenCode 环境）。本轮未提交、未推送。

## 恢复会话滚动与后半段卡死（2026-11-19 第二轮）

- 用户复测三点：恢复时滚动条来回移动；本地历史已全部可见后仍卡住（阻塞 FX 线程）；恢复完成后无故进入 Working、Send 不可用。
- 渲染侧：`setItemsProgressive` 期间消息列 `managed=false + visible=false`（仍留在场景中），批次改由 `AnimationTimer` 每帧只处理一批，并加行数预算（工具多的消息按实际行数计），全部条目挂完后一次性恢复布局并 `stickToBottomNow()` 直接停在底部。
- 收尾侧：本地快照渲染完成即结束恢复态（`restoring=false`），不再等 `session/load`；`HistoryLoaded` 在本地历史路径只收尾连接，不再走 `finish()` 的整表重建。
- 焦点侧：消息列重建后焦点节点被移除，`Scene.focusInitial` 会选中历史里第一个可聚焦节点并让 ScrollPane 把它滚进视口（表现为恢复末尾跳到顶部、丢失跟底）。恢复收尾改为 `pane.focusInput()` 把焦点交给输入框。
- 状态侧：`Started` 只表示握手成功；旧代码在 `restoring=false` 时直接切 Thinking，握手晚于本地渲染时就会一直显示 Working。现在仅当 `sending` 为 true 时才切 Thinking 并记录会话活动。
- 服务侧：恢复回合新增 `Round.restore`；恢复期间用户发送改为排队，`HistoryLoaded` 不再提前清空 `activeRound`，由 `markWorkerDone` 统一启动排队提示词；恢复失败撤销排队并保留目标会话；渲染期间失败只追加错误块，不覆盖本地历史与 FAILED 状态。
- 证据：离屏 `target/smoke/ProgressiveRenderProbe.java`：233 条消息单帧最大停顿 417 → 约 110 ms（总约 1.1 s），1500 条 1990 → 约 92 ms（总约 6.4 s），含 578 个工具行的混合场景约 111 ms；最终 `vvalue=1.0`，焦点交给输入框后不再回滚。
- 验证：`mvn -o test '-Dtest=!OpenCodeAcpLiveTest'` 338 项（FableUI 62 + 应用 276）/ 0 失败；`scripts/check-i18n.ps1` 与 `git diff --check` 通过；HB-052 已记录。
- 未覆盖：真实窗口长会话人工走查（沙箱无本地会话快照与 OpenCode 环境）；1500 条以上超长会话渲染约 6 秒，进一步优化需要虚拟列表。

## 长历史会话恢复卡顿优化（2026-11-19）

- 现象：从会话列表恢复长会话（`ses_e1261b316ffeGh2XZ3O21Unh1Q`，实测 1457 个回放更新）时界面卡顿，偶发卡死。
- 根因有三层：`session/load` 回放期间每个文本 / 工具更新都立即进 JavaFX；收尾一次性创建整棵消息树；渐进渲染时每个批次都主动 `applyCss + layout`，历史越长单批布局越贵，后半段再次锁住 FX 线程。
- 修复：回放期间只累积消息模型与工具快照；`HistoryLoaded` 后按 8ms 时间预算分批挂节点，批次之间只排下一个 FX 脉冲、不强制布局，全部完成后才滚底并恢复输入器。
- 第二轮补充：快照 JSON 解析移到专用后台线程；本地历史命中后回放入队在源线程直接丢弃；FX 排空事件改为 6ms 时间预算；工具展示模型按调用缓存、`toolCallId → 工具段` 建索引、非编辑工具跳过同路径合并探测。
- 本地优先：新增 `SessionTranscriptStore`，会话正文快照写入 `data/sessions/<sha256>.json`（同目录临时文件 + 原子替换）。恢复时先分批展示本地历史，ACP `session/load` 只负责恢复连接；没有快照的旧会话才走 ACP 回放，并在定稿后补写本地快照。
- 时间：快照保存用户消息与 Agent 正文首分片已有的 `HH:mm`，恢复后继续显示；ACP 回放报文没有 time / date 字段，旧会话仅靠回放时仍留空，不用回放时刻伪造。
- 基准与回归：`HistoryRestoreBenchProbe` 同批事件 3541 ms → 378 ms；`WorkbenchRestoreProbe` 真实 233 条消息的 ACP 回放路径单帧最大停顿 485 ms → 202 ms，本地快照路径恢复期间单帧约 80–200 ms；定向 `SessionTranscriptStoreTest`、`ConversationHistoryReplayTest`、`ConversationActivityTest`、`SessionToolMergeTest`、`SessionEventCoalescingTest` 共 32 项通过，排除 live 的全量回归 272 项通过。
- 未覆盖：真窗口长会话人工走查；`OpenCodeAcpLiveTest` 在沙箱内仍因 OpenCode 日志 `EPERM` 失败（与本轮改动无关）。本轮未提交、未推送。

## 模式描述换行修复与条目描述移除（2026-11-19）

- 纠正需求：用户要在确认换行修复后再移除每个 item 的描述，浮层底部通用说明应保留。现已恢复 `ui.chat.mode_foot` 与 HTML 原型脚注；条目图标继续隐藏，模式条目只显示名称与选中勾。
- 根因是 `PopoverItem` 固定扣除 48px，240px 浮层的文字列 212px 只用到 164px；改为 Button 外壳 + `FFlex.row` 内部布局 + 可换行 Label，并声明水平内容偏向，父布局先分配宽度再测高。侧边图标 / 快捷键 / 勾选按实际显示占位，正文列伸缩；未重写 Button 的动作 / 键盘 / 无障碍行为（HB-051）。
- 验证：`mvn -o test '-Dtest=!OpenCodeAcpLiveTest'` 328 项（FableUI 62 + 应用 266）通过，日志 `target/popover-wrap-full-test.log`；新增 `PopoverItemDescriptionTest` 覆盖通用组件的宽度 / 高度 / 动态侧边内容 / 窄浮层，模式选择器回归确认条目描述已隐藏且脚注存在。i18n / diff 检查通过。
- 离屏同批对照 `target/smoke/mode-wrap-20261119/{before,after}/` 已查看 after 的 100% / 125% / 150% Auto hover，长描述正常使用右侧空间，通用脚注已恢复。未显示真实窗口、未重新运行真实 Agent；未提交 / 未推送。

## Chat 输入器模式对应 Agent（2026-11-19 第十二轮）

- 用户澄清：指 Chat 输入框下面的权限列表未对应 Agent，不是逐次审批或 sticky 权限清单。原 `SessionPane.PermissionMode` 固定四档只写本地 `PermissionPolicy`，现已删除该映射，客户端默认 ASK。
- `AcpModeState` / `SessionMode`：优先解析 configOptions 的 mode 类别，兼容未分类的明确 id=mode 与旧版 modes；配置 ID、值、名称、说明均取 Agent 原文，支持分组选项，无模式则隐藏控件且不占位。
- `AcpClient` 保留新建 / 加载返回的 modes，增加 legacy `session/set_mode`；`AcpSessionService.selectMode` 使用实际配置 ID / 模式 ID，串行 RPC，确认后回填完整模型与模式配置，失败保留最后确认值。支持 config_option_update / current_mode_update，切换 Agent 清空旧数据。
- 实测发现 OpenCode 的切换响应可能仍含旧模式，随后 config_option_update 才报告新值；服务层保留请求期间收到的通知，防止 worker 的旧响应覆盖通知（HB-050）。
- `SessionPane` 只发选择意图，等待期间保留确认勾选并禁用模式 / Send；失败追加 i18n 错误提示。JavaFX 与 HTML 原型均使用 Agent mode；Build / Plan 仅用于预览 fixture。
- 首次截图追改：统一 `modeChip` / `modePopover` / `setSessionModes` 与 `ui.chat.mode_picker` 命名，删除固定权限档位遗留样式；取消条目图标，芯片保留中性锁图标。此前误删的通用脚注已在后续换行修复中恢复。预览场景改为 `mode-build` / `mode-plan`。
- 追改验证：`SessionModePickerTest` + `SessionComposerWorkspaceTest` 共 3 项通过，覆盖图标隐藏且不占位、原始描述、浮层无脚注、点击 / 确认 / 禁用 / 隐藏；i18n / diff 检查通过。`target/smoke/mode-cleanup-20261119/popover-hover-{1.0,1.25,1.5}.png` 已离屏核对七项长描述与 hover；示例数据仅在 `target/ModePopoverProbe.java`，未加入生产代码。
- 验证：`mvn -o test '-Dtest=!OpenCodeAcpLiveTest'` **FableUI 60 + 应用 266 = 326 项 / 0 失败**；`OpenCodeAcpLiveTest#initializesAndCreatesSession` **1 项通过**，真实 Build → Plan → Build，不发送模型提示词；`scripts/check-i18n.ps1` / `git diff --check` 通过。
- 证据：`target/mode-full-test.log`、`target/mode-live-test.log`、`app/target/test-logs/acp-live/session-modes.json`；离屏 `target/smoke/modes-20261119/` 含 Build、Plan hover 三档缩放、生产无 Agent 空态。未覆盖：浅色主题 / 真窗口人工交互 / 模型提示词与工具审批。本轮未提交、未推送。
- 纠正历史：官方 ACP v2 未定义 list_permissions / clear_permission，本轮不做协议升级或 sticky 权限管理；此前误入逐次审批的额外代码已撤回。

## Fetch 工具分类（2026-11-18 第十一轮）

- 需求：`ToolKind` 增加 fetch，并接入实际映射、汇总与状态文案。
- `app/src/main/java/com/fablecode/ui/conversation/ToolKind.java`：新增 `FETCH("ui.chat.tool.fetch")`，位于 `SEARCH` 与 `SUBAGENT` 之间。
- `app/src/main/java/com/fablecode/ui/shell/ToolCallEntry.java`：`kindOf` 增加协议 kind `fetch`，以及明确 name `webfetch` / `fetch` / `fetch_url` / `web_fetch`；OpenCode 的 `webfetch` 不再落到 `Tool`。目标仍走 `locations[].path` → `rawInput.url` → title 回退，URL 原样展示。
- `app/src/main/java/com/fablecode/ui/conversation/ToolSummary.java`：固定顺序加入 `FETCH`（Search 之后），输出 `fetched N resources`。
- `app/src/main/java/com/fablecode/ui/shell/SessionController.java`：`toolStatusText` 显式 `FETCH → Fetching resource`，不再走通用 `Running Tool`。
- i18n：`I18nKeys` 新增 `UI_CHAT_TOOL_FETCH` / `UI_TOOLS_SUMMARY_FETCH` / `UI_AGENT_STATUS_FETCHING`；两份 `messages*.properties` 同步 `Fetch` / `fetched {0} ...` / `Fetching resource`。
- 原型：`design/prototype/js/design-01-conversation.js` 的 `toolGroupCounts` 增加 `['Fetch', 'fetched', 'resource']`。
- 测试：`ToolCallEntryTest` 新增协议 `fetch` + URL 目标、迟到 `webfetch` name 两项；`ToolSummaryTest` 断言 `fetched 1 resource`；`SessionToolMergeTest` 断言 `FETCH` 不与同路径 `EDIT` 合并。
- 验证：目标 28 项 / 0 失败；全量排除 `OpenCodeAcpLiveTest` 后 FableUI 60 + 应用 256 = **316 项 / 0 失败**；`mvn -o -DskipTests package` 成功；`check-i18n.ps1` 通过。
- 未做：真实 OpenCode `webfetch` 回合回放 / 真窗口人工走查；改动**未提交**，等用户确认。

## 工具行去重与汇总文案（2026-11-18 第十轮）

- 需求：① 汇总行 `Ran ... · Running command` 与底部活动行重复，后缀改为 `Running`；② `Edit {}` 与空 detail 来自空 `rawInput`；③ 同一文件连续编辑刷出几十行，合并为一行并保留运行扫光。
- `app/src/main/java/com/fablecode/ui/conversation/ToolSummary.java`：运行后缀固定 `UI_CHAT_TOOL_STATUS_RUNNING`，不再按 kind 复用 `Running command` / `Editing file` / `Reading file`；具体短语只留在会话头与底部活动行。
- `app/src/main/java/com/fablecode/acp/AcpSessionService.java`：新增 `isEmptyContainer`，`summarizeInput` / `summarizeOutput` 对 `{}` / `[]` 返回空串，`Edit` 行不再出现 `{}` 参数与详情。
- `app/src/main/java/com/fablecode/ui/shell/SessionController.java`：新增 `toolAliases` 与 `canonicalToolId`；当前展开工具段内按 `ToolKind.EDIT + target` 复用既有 `ToolCallEntry`，新 toolCallId 记成别名；`mergeTargetIndex` 不合并失败 / 取消行，跨工具段不合并；`onToolUpdated` 改为包内可见供回归测试驱动。
- `app/src/main/java/com/fablecode/ui/shell/ToolCallEntry.java`：`reopen()` 在重新进入排队 / 运行且上一轮已结束时重置 `startedAt` / `endedAt`，合并行的耗时按本轮计算。
- 原型：`design/prototype/js/design-01-conversation.js` 汇总行运行后缀固定 `Running`。
- 测试：`ToolSummaryTest` / `ConversationActivityTest` 断言 `· Running`；`AcpToolCallParseTest` 新增空容器用例；`ToolCallEntryTest` 新增重新运行耗时用例；新增 `SessionToolMergeTest`（4 个纯逻辑 + 1 个 FX 集成，驱动 `SessionController` 三次同文件编辑后只渲染 1 行）。
- 验证：目标用例 51 项 / 0 失败；全量排除 `OpenCodeAcpLiveTest` 后 FableUI 60 + 应用 255 = **315 项 / 0 失败**；`check-i18n.ps1` 通过；离屏 `target/smoke/r10-running.png`（1280×820）确认汇总行 `ran 1 command, edited 1 file, used 1 tool · Running`，底部仍 `Running command`。
- 未做：真窗口人工走查；`OpenCodeAcpLiveTest` 仍需在有 OpenCode 环境复验。改动**未提交**，等用户确认。

## exe 默认读取 ~/.fablecode（2026-11-18 第九轮）

- 现象：jpackage 产出的 `FableCode.exe` 把配置 / 数据写在映像根目录，而不是 `~/.fablecode`。
- 根因：`scripts/package-portable.ps1` 无条件给 jpackage 注入 `--java-options -Dfablecode.home=$ROOTDIR`；`AppPaths.appRoot()` 本身默认就是 `user.home/.fablecode`，被该覆盖参数抢先。
- 修正：打包脚本默认不再注入 `-Dfablecode.home`；新增 `-ImageLocalData` 开关，只有显式要求「数据随映像」时才注入 `$ROOTDIR`。
- 文档：`README.md`、`docs/DESIGN.md` §9 / §11、`docs/UI_DESIGN.md` 设置页、`docs/RELEASE-0.1.0.md` 同步。
- 验证：重新生成 `dist/FableCode`（61.6 MB）；`app/FableCode.cfg` 只剩 `jpackage.app-version` / `file.encoding` / `--enable-native-access`，无 `fablecode.home`；离屏启动 exe 后日志写入 `C:\Users\Administrator\.fablecode\data\logs`，`acp_config_loaded path=...\.fablecode\acp\acp.json agents=3`，映像根目录未创建 `acp/`、`data/`；退出码 0。
- 备份：旧产物已移到 `target/dist-backup-20261118-154143/FableCode/`（含旧 `data/settings.json` 与日志）。
- 未做：真窗口人工走查；改动**未提交**，等用户确认。

## 页签状态点移除（2026-11-18 第八轮）

- 需求：取消页签标题前的 dot 状态点。
- 框架：`FTabItem` 删除 `Status` 枚举与 `statusProperty` / `status()` / `status(...)`；`FTabBar.TabView` 删除 `dot` 节点、呼吸动画、状态监听与 `updateStatus()`，页签子节点改为图标 + 标题 + 关闭。
- 样式：`fableui/src/main/resources/com/fableui/ui/theme/base.css` 删除全部 `.f-tab-dot*` 规则。
- app：`Workbench.openFileTab` 不再给已修改文件设置 `Status.MOD`；修改状态仍由状态栏 ` · Modified` 表达。
- 原型：`design/prototype/js/design-04-tabs.js` 删除 `tabDot()` 与渲染调用，`design-03-shell.css` 删除 `.tab-dot*` 与 `@keyframes tabpulse`。
- 文档：`docs/UI_DESIGN.md` §3.4 状态点行改为「2026-11-18 取消」，§4.1 / §9 / §13 去掉状态点表述；`.mem/DOC-REVISIONS.md` 记录理由与权衡。
- 验证：`WorkbenchGitChromeTest` 9 项 / 0 失败（新增 `.f-tab-dot` 不存在断言）；全量排除 `OpenCodeAcpLiveTest` 后 FableUI 60 + 应用 248 = **308 项 / 0 失败**；离屏 `target/smoke/r8-no-tab-dot.png` 确认四个页签标题前均无圆点。
- 未做：真窗口人工走查；改动**未提交**，等用户确认。

## 文件页头部移除与状态栏路径恢复（2026-11-18 第七轮）

- 需求：取消文件打开后的 `file-crumb` 栏，相关信息回到状态栏；恢复此前删除的文件路径显示；`Copy path` 改成与 Drawer / Git 相同的无底无边按钮。
- `FilePane` 删除面包屑、文件图标、`Modified` 徽标、语言 / 编码与头部 Copy path，只保留虚拟化代码滚动区；`absolutePath()` 改为 public 供状态栏复制使用，`root` 仍由 `setRoot()` 注入。
- `Workbench.initStatusBar()` 新增 `statusCopyPath`（`FButton.Variant.BARE` + `.fx-status-btn` + `.fx-status-copy`），排在 Drawer / Git 左侧，默认 `visible=false` + `managed=false`；`updateStatus()` 在文件页签显示 `仓库内相对路径`，修改过的文件追加 ` · Modified`，非文件页签隐藏按钮。按钮动作读取当前 `FilePane.absolutePath()` 交给 `FileActions.copy()`。
- 样式：删除 `file.css` 中全部 `.fx-file-crumb*` / `.fx-file-meta` / `.fx-file-copy*` 规则；Copy path 直接复用 `.fx-status-btn` 与 `.fx-status-icon`，高度 20、字号 11.5、图标 13，与状态栏其它按钮一致。
- 文案：删除不再使用的 `I18nKeys.UI_FILE_META` 及两份 `messages*.properties` 中的 `ui.file.meta`。
- 原型同步：`design/ui-prototype.html` 删除 `.file-crumb`，把 `#fileCopyPath` 移入 `footer.statusbar` 并改用 `btn-status`；`design-03-shell.css` 删除 crumb 规则；`design-04-tabs.js` 删除面包屑 / 语言渲染，文件页签显示 Copy path，会话 / 设置 / 空态隐藏。
- 文档：`docs/UI_DESIGN.md` §2 恢复「文件页签仓库内路径与修改标记」职责，§3.4 改为无顶部头部并新增状态栏信息规则；`.mem/DOC-REVISIONS.md` 记录本次决策反转（理由 / 权衡 / 日期）。
- 验证：`WorkbenchGitChromeTest` 8 项 / 0 失败（新增文件页签路径 + Modified、Copy path 仅文件页签可见、打开 Git 行后状态栏同步）；全量排除既有 `OpenCodeAcpLiveTest` 后 **FableUI 60 + 应用 247 = 307 项 / 0 失败**；`mvn -o -DskipTests package` **BUILD SUCCESS**；`check-i18n.ps1` 通过；离屏 `target/smoke/r7-file-status.png`（1280×820）、`r7-file-status-125.png`、`r7-file-status-150.png`、`r7-file-status-copy-hover.png`、`r7-file-status-copy-pressed.png` 确认头部消失、路径与 Modified 在状态栏、Copy path 无底无边且高 DPI 正常。
- 未做：真窗口人工走查；`OpenCodeAcpLiveTest` 在当前沙箱仍因外部 CLI 连接关闭失败（与本轮无关）。改动**未提交**，等用户确认。

## Git 状态色 / 页签颜色 / Git 面板交互 / POM 版本收敛（2026-11-18 第六轮）

- 需求（用户原话从「2.」开始，没有第 1 条）：② 左侧文件树 hover 时 Git 状态色不能被改掉；③ 底部状态栏移除文件路径；④ 右侧 Git 面板文件行不能双击打开、且要有和左侧文件树一样的 hover / 选中效果；⑤ 页签文件名颜色与 Git 状态色一致。
- ② 根因是 JavaFX 的 `:selected` **计入选择器特异性**：`.f-tree-row-git-* .f-tree-name`（2 段）被 `.f-tree-row:selected .f-tree-name`（3 段）压掉，选中后状态色退回主文字色（HB-049）。`components.css` 改为 `.f-tree-row.f-tree-row-git-* .f-tree-name`，hover / selected / 叠加都不丢色。
- ③ `Workbench.updateStatus()` 的文件页签分支只写 `STATUS_READY`，不再拼 `path · Modified`；会话 / 设置分支不变。
- ④ `GitPanelView` 文件行可浏览：`selected` 伪类、单击选中并聚焦、双击 / Enter / Space 打开、上下键移焦点、快照重建后按路径恢复选中；`Workbench.initPanels` 接 `gitPanel.setOnOpen(this::openFileTab)`，`activateTab` 同步 `gitPanel.select(path)`。`panels.css` 给 hover `fill-lighter`、selected `accent-soft`。面板仍不提供 stage / commit 等写操作（说明文案不变）。
- ⑤ 框架加通用属性 `FTabItem.labelStyleClass(String)`（挂到 `.f-tab-label`，`FTabBar.TabView` 监听并在 dispose 时卸载）；app 侧 `Workbench.gitMarks / applyGitMarks / tabGitStyle` 映射 `fx-tab-git-{m,a,d,u}`，`panels.css` 用 `.f-tab .f-tab-label.fx-tab-git-*` 压过激活 / hover 标题色。「已修改」圆点保留，颜色是叠加信息。
- POM 版本收敛（同日另一条）：根 POM 的 `dependencyManagement` 是唯一版本真源，`fableui/pom.xml` / `app/pom.xml` 删掉 JavaFX / Jackson / JUnit 的 `<version>`，保留直接依赖声明（`fableui` 单独发布时父 POM 不传递，`app` 直接 import `javafx.*`）。
- 文档：`docs/UI_DESIGN.md` §2 / §3.4 / §4.1 / §8.1 更新；`.mem/DOC-REVISIONS.md` 记理由与特异性结论修正；`docs/HARD-BUGS.md` 新增 HB-049。
- 验证：`WorkbenchGitChromeTest` 新增 4 项，目标用例 **7 项 / 0 失败**；全量 `fableui` 60 + 应用 251 = **311 项 / 0 失败 / 0 错误 / 4 跳过**（应用侧用 `-Dtest=com.fablecode.**.*Test -pl app -am` 重跑，Surefire 仍以既有 fork 错误 `'other' has different root` 退出，报告本身干净）；`mvn -o -DskipTests package` **BUILD SUCCESS**；离屏 `target/smoke/r6-tree-hover.png`、`r6-tree-selected.png`、`r6-git-hover.png`、`r6-git-selected.png`、`r6-tabs.png`（1280×820，用新增的 `preview-ui.ps1 -Force` 传 `-Dfablecode.shot.force`）确认树状态色不丢、Git 行 hover / selected 有底色、页签与状态栏正确。
- 未做：真窗口 hover 与 125% / 150% 人工走查；`OpenCodeAcpLiveTest` 在当前沙箱仍因外部 CLI 连接关闭失败（与本轮无关）。改动**未提交**，等用户确认。

## FWrapRow + FGrid + 第二批 HBox / VBox 迁移（2026-11-18 第五轮）

- 需求：在 `FFlex` 之后继续做 P2 换行容器、P4 通用网格，并把 FableCode 剩余 HBox / VBox 调用点按场景迁移。
- 新增 `FWrapRow`（`fableui/src/main/java/com/fableui/ui/layout/FWrapRow.java`）：按可用宽度断行，行内 grow / shrink、`gap` / `lineGap`、justify / align / alignSelf；行高取该行最高子节点；CSS `-fx-spacing` / `-fx-line-spacing`。不支持 `flex-basis` 百分比、`order`、百分比 margin、基线、RTL、CSS `-fx-alignment`。
- 新增 `FGrid`（`fableui/src/main/java/com/fableui/ui/layout/FGrid.java`）：固定列数、`columnWeights`、`-fx-hgap` / `-fx-vgap`、跨行 / 跨列、行高自动、单元格 `Pos` 对齐、`fillWidth` / `fillHeight`。不支持行高权重、百分比列宽、基线、RTL。
- 抽出包内 `FlexMath`：`FFlex` / `FWrapRow` / `FGrid` 共用夹取、权重分配与交叉轴偏移；`FFlex` 同步改为测量阶段先分配宽度再测高，换行文本的 `prefHeight(width)` 与 HBox 一致。
- 第二批迁移：`FErrorBlock` 动作行、`FMessageBody` 列表行、`ConversationView` 活动行、`SessionsPanelView` 元信息行、`WorkspacePanelView` 分支条 / 搜索行 / 分支项、`AgentEditDialog` 命令 / 启用 / 环境变量行与 ID+名称两列表单、`SessionPane` 状态组 / 芯片 / 详情行、`Workbench` 空态动作 / 分支对比 / 日志工具条 / 日志行、`SettingsPane` 工具栏 / 检查结果 / 只读横幅 / 轮转 / 间隔 / 语言 / 页脚 / 配置行 / 预览表单、`FilePane` 面包屑路径。
- 保留例外：`FMessage` 头部（基线对齐）、`FFileTree` 行（树键盘 / 横向滚动）、`FDrawer.tools()`（公共 API 返回 HBox）、`CodeLinesView` 行（虚拟化）；其余 VBox 为组件根或简单垂直堆叠，继续用 VBox。
- 预览坑（HB-048）：`settings-invalid` 仍用旧的单列 VBox，ID / 名称上下堆叠，和真实 `AgentEditDialog` 的 FGrid 两列不一致；预览改为同一 FGrid 结构后恢复并排（560×417，125% 700×522）。
- 验证：`fableui` **60 项**（FFlex 17 + FWrapRow 9 + FGrid 9 + 其它 25）、应用 **242 项**（排除 live）/ 0 失败；`standard` / `git` 1280×820 **0 diff**；`settings-invalid` 弹窗 ID / 名称两列并排，125% 正常；`check-i18n.ps1` 通过。
- 未做：真窗口与 125% / 150% 人工交互走查；`OpenCodeAcpLiveTest` 在当前沙箱内仍因外部 CLI 连接关闭失败，需在有网络 / OpenCode 环境复验。

## FableUI FFlex 弹性布局 + FableCode 迁移（2026-11-18 第四轮）

- 需求：用户明确 `fableui` 要做成**通用 UI 框架**，不只服务 FableCode；先提供布局原语，再替换 FableCode 相关代码。
- 决策：不做完整 CSS Flexbox。新增 `FFlex`（row / column + gap + grow / shrink 权重 + justify / align + CSS `-fx-spacing`），明确不支持 `flex-basis` 百分比、`order`、百分比 margin、基线对齐、换行、RTL 与 CSS `-fx-alignment`；边界写进类 javadoc，避免「像 flex 但行为不一致」。
- 实现：`fableui/src/main/java/com/fableui/ui/layout/FFlex.java`；`spacing` 走 `FStyleableDouble`（代码 set 优先于 CSS）；测量与布局阶段都按设备像素吸附；交叉轴允许负偏移（子节点大于可用空间时与 HBox / VBox 一致）。
- 迁移：`Workbench` 主布局与标题栏、`SessionPane` 状态头 / 输入器、`GitPanelView` 顶栏 / 分组 / 文件行、`ApprovalView` 头部 / 正文 / 底部、`SettingsPane` 设置行、`FilePane` 面包屑、`FCodeBlock` 头部、`FDrawer` 头部；迁移节点的 `-fx-spacing` / `-fx-alignment` 从页面 CSS 删除，避免 Java / CSS 双声明。
- 关键坑（HB-047）：第一版只在 `resizeRelocate` 吸附，测量阶段用原始 pref，标题栏整体右移 1px；`crossOffset` 把负值夹成 0，`Details` 按钮（高 24、内容区 19）下移 3px。修正后 `standard` / `git` 与基线逐像素一致。
- 验证：`mvn -o test` 排除 `OpenCodeAcpLiveTest` 后 **242 项 / 0 失败**；`FFlexTest` 17 项；离屏 `standard` / `git`（1280×820）**0 diff**；125% / 150% 出图正常；`check-i18n.ps1` 未受影响。
- 未做：`FFlex` 换行（P2）、`FGrid`（P4）、其余 HBox / VBox 调用点全量迁移、真窗口与高 DPI 人工走查。`OpenCodeAcpLiveTest` 在当前沙箱内因外部 CLI 连接关闭失败，与本轮布局改动无关，需在有网络 / OpenCode 环境复验。

## token 命名空间中性化（2026-11-18 第三轮）

- 需求：用户指出「`fableui` 里仍有大量 `*-fablecode-*` 命名的样式，不是解耦了吗」，并明确框架将命名为 **FableUI**、不得与 FableCode 耦合。上一轮拍板「token 前缀本轮保持」的决定据此撤销。
- 范围：CSS token 前缀 `-fx-fablecode-*` → `-fx-fableui-*`（90 个 token），内部探针类 `f-fablecode-color-probe` → `f-fableui-color-probe`；框架内不再出现任何 `fablecode` 字样（`UiFrameworkBoundaryTest` 里作为「禁止项」出现的除外）。
- 影响面：框架 CSS 554 处引用、应用 CSS 350 处、Java 字符串字面量 61 处（`FxThemeColors` 50、`FButton` 2、`FPopover` 1、`FTabBar` 1、`FIcon` 1、测试 6）、文档 90 余处；框架内 `FableCode` 文案同步改为 `FableUI` / 中性表述（`FxLog` 兜底前缀 `[FableUI]`）。
- 保留：`fablecode.home` / `fablecode.project` / `fablecode.preview` / `fablecode.shot*` 等**应用系统属性**与 `.fablecode` 数据目录属于产品（FableCode），不是框架命名，未改。
- 验证：`mvn clean test` **272 项 / 0 失败 / 0 错误 / 4 跳过**；`check-i18n.ps1` 通过；离屏 `standard` / `git` 与改名前**逐字节一致**（SHA256 相同）；框架源码 `fablecode` 字样归零。
- 历史记录说明：`docs/AUDIT-*.md`、`docs/HARD-BUGS.md` 里保留当时的旧 token 名（属于事故 / 审查快照，不回写）。

## 组件归属收敛 + 包名中性化 + 主题模块合并（2026-11-18 第二轮）

- 需求（用户三条指令）：① 应用专用组件（`FCallout` / `FCodeBlock` / `FColumnRow` / `FDrawer` / `FErrorBlock` / `FGroupHeader` / `FIcon` / `FieldMessageLine` / `FileActions` 等）不具备框架通用性，不应留在 `fableui`；② `fableui` 包名改为 `com.fableui.*`；③ 删除 `fableui-theme`，并入 `fableui`。
- 拍板结果：`FCallout` / `FColumnRow` / `FGroupHeader` **直接删除**（当时 0 引用）；`FieldMessageLine` **不下沉**（`FField` 的包内私有助手，单独移出只能改成 public 或连 `FField` 一起移）；`FIcon` 与整个 `icon` 包（`LucideIcon` / `FIconRegistry` / `SvgParser` / `SvgNodeBuilder` / `SvgSpec` / `UnsupportedSvgException`）**整体下沉**；包根定为 `com.fableui.ui.*`；下沉组件在 app 保留 `com.fablecode.ui.components`；`pages/*.css` 留在 app；token 前缀当时按拍板保持，第三轮已改名 `-fx-fableui-*`。
- 组件下沉（11 个类 → `app/src/main/java/com/fablecode/ui/components/`）：`FCodeBlock`、`FMessage`、`FMessageBody`、`FErrorBlock`、`FDrawer`、`FFileTree`、`FileActions`、`FIcon`；图标包 6 个类 → `app/src/main/java/com/fablecode/ui/icon/`，`icons/` 资源同步迁到 app。框架保留 37 个通用件（表单 / 容器 / 页签 / 表格 / 浮层 / 状态 / 动效）。
- 框架图标去依赖：`FButton` 删除 `iconOnly(String)`（app 0 调用），`FTabBar` 默认关闭叉与 `FStatusRow` 展开箭头改用框架内 `IconPaths` 本地绘制（`fableui/.../components/IconPaths.java`）。框架从此只接受调用方给的 `Node`，不内置图标集。
- CSS 拆分：应用组件规则从 `theme/base.css` 拆到 `app/src/main/resources/com/fablecode/ui/components/components.css`（`.f-message-*` / `.f-code-*` / `.f-error-*` / `.f-drawer*` / `.f-tree-*` / `.f-tool-summary`），`FxApp` 加载顺序为 主题 → `components.css` → `pages/*.css`。图标默认着色（`.f-icon-shape*`）**必须留在框架 `base.css`**：它是所有图标形状的兜底默认层，下沉到加载更晚的应用侧会反过来压掉按钮 / 页签的状态色（实测 631 像素变色后定位）。
- 包名：`com.fablecode.ui.*` → `com.fableui.ui.*`（`FxWindow` 在 `com.fableui.ui`，其余为 `.components` / `.core` / `.theme` / `.layout` / `.dialog` / `.titlebar` / `.testing`）；主题资源路径 `/com/fablecode/ui/theme/` → `/com/fableui/ui/theme/`。应用侧 23 个文件改 import；下沉组件保持 `com.fablecode.ui.components.*` 不变。
- 模块：`fableui-theme` 删除（聚合只剩 `fableui` + `app`）；`theme/*.css` 进 `fableui`，`pages/*.css` 与 `icons/` 进 `app`；便携版 `app\` 只剩 `fablecode-0.1.0.jar` + `fableui-0.1.0.jar`。
- 守卫：`UiFrameworkBoundaryTest` 收紧为「框架源码不得出现任何 `com.fablecode` 引用」；框架侧 `CssIntegrityTest` / `ThemePaletteTest` 只查框架四层，新增 app 侧 `AppCssGuardTest` 查 `components.css` + `pages/*.css`（token / 字体族 / 字号阶梯 / 色值 / 页面类）。应用测试的样式表加载统一走 `app/src/test/java/com/fablecode/ui/TestStylesheets.java`（按 `theme/` 前缀切框架 / 应用资源根）。
- 验证：`mvn clean test` **272 项 / 0 失败 / 0 错误 / 4 跳过**（框架 25 + 应用 247）；`check-i18n.ps1` 通过；离屏 `standard` / `git`（1280×820）与拆分前基线逐像素比对，仅页签关闭叉有 **40 像素亚像素 AA 差异**（图标改由框架本地绘制，几何 / 颜色 / 尺寸一致，平均通道差 3/255）；`package-portable.ps1 -Clean` 通过，便携版 **61.5 MB**、`app\` 两个模块 jar。
- 提交：`c64d3e7`（组件下沉）、`0e386f4`（删 theme 模块）、`f85c5b7`（包名中性化），仅本地未推送。
- 未做：公开 API 收敛（`package-info` / `@internal` / javadoc）与 SemVer、真窗口与高 DPI 人工走查。

## Maven 多模块拆分 P1（2026-11-18 第一轮）

- 需求：`.agents/TODO.md` P1「Maven 多模块拆分（`fableui` + `fableui-theme` + app）」。按「能不能单独抽走」切，不按页面切；包名中性化、公开 API 收敛与 SemVer 不在本轮。
- 模块（第一轮形态，已被同日第二轮调整：`fableui-theme` 已删除、包名改为 `com.fableui.ui`、应用专用组件与图标已下沉 app）：`fableui-theme` 纯资源；`fableui` 框架；`app` 应用层。
- 依赖方向：`app` → `fableui` → `fableui-theme`，Maven 层面即物理隔离（框架编译期看不到应用包）。子模块版本继承父 POM，模块间引用写 `${project.version}`，不再各自写死 `0.1.0`；JavaFX / Jackson / JUnit 版本与插件版本仍由父 POM 集中管理。
- 资源：CSS 与图标随 `fableui-theme` 进 classpath，`FxThemeResources` / `FIconRegistry` 的绝对路径未变，运行期无感知；`i18n/messages*.properties` 留在 `app`，`i18n.messages` 基名不变。
- 脚本：`run-app` / `run-ui` / `preview-ui` / `run-cli` 改为 `-pl app -am`（reactor 把同级模块解析到 `target\classes`，不必先 `install`），classpath = `app\target\classes` + `app\target\*.txt`；`package-portable` 先 `install` 再对 app 跑 `copy-dependencies`（只 `package` 时同级 jar 拷不出来），应用 jar 位置变为 `app\target\fablecode-0.1.0.jar`；`check-i18n` 扫 `app` 与 `fableui` 两个源码根。
- 验证：`mvn clean test` **267 项 / 0 失败 / 0 错误 / 4 跳过**（与拆分前一致）；`check-i18n.ps1` 通过；离屏 `target/smoke/p1-git.png`（1280×820，主题与页面 CSS 均从 `fableui-theme` 加载）正常；`package-portable.ps1 -Clean` 通过，便携版 61.5 MB，`app\` 内含 `fablecode-0.1.0.jar` / `fableui-0.1.0.jar` / `fableui-theme-0.1.0.jar`。
- 未做：包名中性化（`com.fablecode.ui` 仍是应用坐标下的包名）、公开 API 收敛（`package-info` / `@internal` / javadoc）与 SemVer / changelog。

## 组件与项目解耦 P0：框架边界（2026-11-17）

- 需求：用户提出「组件与项目本身解耦」，拍板先做 P0。评估结论：组件内部已接近纯 JavaFX，真正的耦合在边界——文本、运行模式、样式归属与构建单元，不在组件实现。
- 文本：新增 `ui/core/FxStrings`（可替换 `Provider`、内置英文默认、`Keys` 常量）。`FCodeBlock` / `FFileTree` / `FSelect` / `FTabBar` / `FTable` / `FMessageBox` 共 11 处改用它；`FxApp.startUi` 里 `FxStrings.set(I18n::get)` 注入应用实现，组件不再 import `com.fablecode.i18n`。
- 运行模式：新增 `ui/core/FxTestMode`（`fableui.test.offscreen` 属性 + `setOffscreen` / `reset`）。`FxDialog` 删除 `SHOT_MODE`，五处判断改问 `FxTestMode.isOffscreen()`；`FxApp` 把 `-Dfablecode.shot` 翻译成该开关，应用参数不再进框架。
- 主题：`FxTheme` 新增 `apply(Scene)` / `install(Scene, FxTheme)`，顺序固定 tokens → typography → base → 主题覆盖；`FxWindow` 删除 `stylesheetsOf`，改调 `theme.apply(scene)`；页面 CSS 仍由 `FxApp` 在主题后追加。
- 样式归属：`theme/base.css` 删除 33 条 `.fx-*` 页面规则（图标尺寸 20 条、分支块 12 条、活动栏图标 1 条），落到 `pages/shell.css` / `conversation.css` / `file.css` / `drawer.css` / `panels.css`；`CssIntegrityTest` 新增「base.css 不得出现 `.fx-*`」。
- 守卫与基座：新增 `ui/testing/UiFrameworkBoundaryTest`（源码扫描替代 ArchUnit，框架包禁止依赖应用包与 `fablecode.*` 属性）与 `ui/testing/FxTestHarness`（启动 / 线程 / 装主题场景）；六个组件测试去掉重复的 `Platform.startup` 与样式表路径。
- 验证：`mvn -o -q test` **267 项 / 0 失败 / 0 错误 / 4 跳过**；`check-i18n.ps1` 通过；离屏图 `target/smoke/p0-git.png`、`target/smoke/p0-branch.png`，活动栏图标 20、分支块与日志区正常。未做真窗口与高 DPI 人工走查。
- 下一步（P1）：Maven 多模块拆分 2026-11-18 已完成（见本文顶部），余下包名中性化、公开 API 收敛与 SemVer。

## 配置与日志默认落到 ~/.fablecode、移除内置 Agent 模板（2026-11-16）

- 行为：应用根目录默认 `~/.fablecode`（`user.home` + `.fablecode`），`acp/acp.json`、`data/settings.json`、`data/sessions.json`、`data/sessions/`、`data/logs/` 都在其中；`-Dfablecode.home` 可显式覆盖且优先级最高，脚本隔离依赖此参数。便携版默认不再注入该参数，只有打包时加 `-ImageLocalData` 才用 `=$ROOTDIR` 把数据留在映像目录（2026-11-18 第九轮修正）。
- `src/main/resources/acp.default.json` 已删除，程序不再内置任何 Agent 配置；`acp.json` 缺失或非法时 Agent 列表为空、只记 WARN、不报错、不写盘；首次运行只创建 `~/.fablecode/{acp,data,data/logs,data/sessions}` 空目录，Agent 由用户在设置页手动添加。
- 仓库内现存的 `acp/`、`data/` 只是迁移来源备份（gitignored），程序不再读取。迁移核对 21→21 文件一致，并补入上一轮遗漏的 `settings.json.bak`（复制到 `user.home/.fablecode/data/`，SHA256 一致，仓库原文件保留）。
- 代码提交 `3249ce0`（`feat(config)`），仅本地、未 push；本轮只同步文档，不改 Java / 测试代码。
- 验证：`mvn -o -q test` 256 项 / 0 失败 / 0 错误 / 4 跳过；干净 HOME 离屏出图通过；缺 `acp.json` 时 WARN + 空列表；`check-i18n.ps1` 通过。未做真窗口与高 DPI 人工走查。

## 代码块与后续正文的外部间距（2026-11-16）

- 现象：Markdown 围栏代码块的下缘与代码块外紧接的下一行文字/工具块贴得过近；代码块内部行距和代码内容未作调整。
- 根因：`FMessageBody` 的块级子节点没有统一外部间距，段落的 10px 留白只属于段落自身；`FCodeBlock` 后追加段落、标题、列表或工具组时没有下间距。
- 修复：`FMessageBody.appendBlock` 统一处理所有块级追加；当新增块紧跟代码块时，通过 `VBox.setMargin(previous, new Insets(0, 0, 12, 0))` 增加原型 12px 间距。代码块位于消息末尾时不增加空白，因此不改变消息底部节奏。
- 横向检查：文件预览、日志/Output、工具详情使用各自的滚动和 detail 间距，不共享 `FMessageBody`，未作无关调整。
- 回归：`ConversationActivityTest.codeBlockSeparatesFollowingMessageBlock`；全量 **250 项 / 0 失败 / 4 跳过**。
- 离屏：`target/shots/code-following-text.png`（standard，代码块后接工具块）。未做真窗口与高 DPI 人工走查；改动未提交、未推送。

## 读取工作区根目录时行上空白（2026-11-16）

- 现象：`Read` 行只有标签，没有路径；详情里却是 `D:\IdeaProjects\FableCode` 与目录列表。
- 根因：该次调用的 `locations[0].path` 就是工作区根。`ToolCallEntry.relativize()` 对根自身返回空串
  （`projectRoot.relativize(root)` = `""`），而回退链（input → title → name）在相对化**之前**就判断完了，
  此时值非空，不会触发兜底，于是目标为空。
- 修复：相对化结果为空时改用根目录名 + `/`（`rootName()`，如 `FableCode/`）；拿不到根名时退回 `/`。
  同一坑（目录列举、在根搜索、编辑根目录）一并解决。
- 回归：`ToolCallEntryTest.directoryReadAtProjectRootShowsRootName`（目标 = 根目录名，详情仍保留绝对路径）。
  全量 **249 项 / 53 个类 / 0 失败 / 0 错误 / 4 跳过**。
- 真机验证：同一构造下 `target=[FableCode/]`，普通文件仍是 `README.md`。
- 未做真窗口走查；改动未提交、未推送。

## 命令类工具行同时显示任务与命令（2026-11-16）

- 背景：ACP 的 `tool_call` 只有 `title`，没有统一的 description；不同 Agent 把 `title` 填成任务描述、
  命令原文或命令输出三种东西（opencode 的 title 就是命令，回放 34 条无一条 description），
  所以行上「有时是任务、有时是命令」。
- `ToolCallEntry` 把两段拆开：
  - `commandTask()`：`rawInput.description` → `commandTitle()`（去 `Run` / `Running` / `Executing` 前缀）。
    标题等于命令原文，或以 `Stdout:` / `stderr:` / `Output:` / `Result:` / `Exit code` / `Exited with code` /
    ` ``` ` 开头，或含换行，一律视为「不是任务」返回空串（`looksLikeOutput`）。
  - `commandText()`：`rawInput` 的命令优先，缺失时用 title（title 本身可能就是命令）。
  - 行上目标：有任务用任务，否则用命令；有任务时命令进 `ToolActivity.command`。
- `ToolActivity` 增加 `command` 组件（保留 8 参构造，旧调用不变）；`ToolGroupView` 用
  `FStatusRow.hint()` 把命令挂在行尾，`sameRow` 一并比较，避免命令变化时漏刷新。
- `FStatusRow`：参数与次级文本放进同一个 `f-status-row-body`（居中、hgrow 给 body），
  中间 `·` 分隔点，命令等宽 11.5px、placeholder 色、超长省略并带 tooltip；无命令时整组隐藏，不影响其它行。
- 原型同步：`.ttask`（任务）+ `.targ.tcmd`（命令，`::before` 打点）。
- 回归：`ToolCallEntryTest` 新增 `commandRowKeepsTaskAndCommand`、`outputLikeTitleFallsBackToCommand`、
  `commandHintIsEmptyWhenRowShowsTheCommand`；`ToolGroupViewTest.rowShowsCommandHintBesideTask`。
  全量 **248 项 / 53 个类 / 0 失败 / 0 错误 / 4 跳过**。
- 离屏 `target/shots/bubble-ran-{dark,light}.png`：`Ran Compile the module to check the guard · mvn -q ...`。
- 未做真窗口与高 DPI 走查；改动未提交、未推送。

## 文件预览虚拟化（2026-11-16）

- 审查结论：文件预览此前是「最多渲染 3000 行 + 截断说明」（`FilePane.MAX_RENDERED_LINES`），
  大文件看不到尾部，也没有真正的虚拟化。
- 新增 `CodeLinesView`（`ui.shell`，`Region` 子类）替代原有一次性建行的 `VBox`：
  - 固定行高 `ROW_HEIGHT = 19.4`，总高与可见区间直接由行号算出，不逐行测量；
  - `layoutChildren()` 按 `ScrollPane.vvalue × (总高 − 视口高)` 求偏移，只建视口 ± 4 行；
    离开窗口的行节点直接移除，节点数恒定在 30 余个，与文件行数无关；
  - 行号列宽按总行数位数计算（`max(56, 28 + 7×位数 + 2)`），5 位以上不再被省略成 `…`；
  - 单行 `TextFlow` 设 `minWidth = USE_PREF_SIZE`，不换行，超宽由视口裁切；
  - 内容宽度改为 `fitToWidth(true)`，行底 hover 铺满视口。
- 删掉 3000 行上限、截断说明与 `ui.file.lines_truncated` 文案；末尾换行不再多造一个空行。
- 回归：`FilePaneTest` 改为三项——5 万行只渲染窗口内（<60 个行节点）、滚到底能看到第 50000 行且仍 <60 个节点、
  小文件逐行渲染。全量 **244 项 / 53 个类 / 0 失败 / 0 错误 / 4 跳过**。
- 离屏 `target/shots/file-virtual-{top,bottom}.png`（5 万行，顶部 1–29 行 / 底部 49968–50000 行）。
- 未做真窗口、高 DPI 与超长单行（横向裁切）的人工走查；改动未提交、未推送。

## 命令分项回退命令、detail 去标签、用户气泡居中（2026-11-16）

- **`Ran` 后的目标值**：真实 ACP 的 COMMAND 调用几乎都没有 `rawInput.description`（回放 34 条 tool_call、
  0 条带 description），`title` 通常就是命令原文。中途试过最后一级回退通用短语 `a shell command`，
  结果整列都是同一句话；用户当天要求恢复命令显示。最终定稿：description → `commandTitle()`
  （去 `Run` / `Running` / `Executing` 前缀，标题等于命令原文或只剩 `command` / `shell command` 时返回空串）
  → 命令原文（`input`，缺失用 `title`）。`ui.chat.tool.command_target` 与两份语言文件条目已删除。
- **detail 首行去标签**：`ToolCallEntry.details()` 不再拼 `input  ` 前缀，展开后第一行就是命令或参数原文；
  `title` 元数据行仍不追加。
- **用户气泡正文居中**：`.f-message-user .f-message-body` 增加 `-fx-spacing:10`，
  `.f-message-user .f-message-paragraph` 设 `-fx-padding:0`。此前每段自带下边距，单行消息上 10 / 下 20，
  视觉贴顶；现在上下 10/10 对称，多段间距由容器 spacing 负责（`theme/base.css`）。
- 原型同步：`ui-prototype.html` 工具行恢复 `Ran mvn -q -DskipTests compile`，detail 首行删掉
  `<span class="k">input</span>`。
- 回归：`ToolCallEntryTest`（命令回退、标题即命令、描述优先、detail 无前缀）、
  `ConversationActivityTest.userBubbleCentersSingleLineText`（内边距上下相等 + 气泡高 ≈ 2×padding + 文本高）。
  全量 **242 项 / 53 个类 / 0 失败 / 0 错误 / 4 跳过**。
- 离屏 `target/shots/bubble-ran-{dark,light}.png`（`BubbleProbe`）：行上 `Ran git status ...` /
  `Ran Compile the module...`，展开 detail 首行为原命令且无 `input` 标签；气泡内文字上下留白相等。
- 未做真窗口与高 DPI 走查；改动未提交、未推送。

## 多会话页签与命令行「Ran」描述（2026-11-16）

- **New session 不再关闭已打开的会话**：`Workbench` 从单会话页签改为多会话页签。首个页签 id 仍是
  `session`，之后依次 `session:2`、`session:3`…；`sessionTabs`（id → 页 / 控制器）保存每个页签，
  `sessionTabBySession` 让「同一会话只有一个页签」，列表再次打开只聚焦。
- 每个会话页签各自持有 `SessionController`（独立 ACP 子进程），新建页签不再关闭旧控制器；
  激活页签时同步 `sessionPane` / `sessionController`，标题栏、状态栏、分支切换、抽屉都跟随当前页签。
  关闭页签只释放该页自己的控制器与页面；关闭当前页签时列表选中回退到最后一个会话页签，
  没有会话页签才清空。`close()` 退出时逐个关闭全部控制器。
- 列表运行态 `stateOf` 改为扫描所有已打开会话页签；Output 抽屉只在首个会话页签时创建和清空，
  后续会话共用同一份 stderr 输出。
- **命令分项改为 `Ran` + 任务描述**：`ToolCallState` 新增 `description`（`rawInput.description` /
  `intent` / `summary`）；`ToolCallEntry` 对 `COMMAND` 使用 `ui.chat.tool.command_ran=Ran` 标签，
  目标列优先 description → title（去 `Run` / `Running` / `Executing` 前缀）→ 命令原文；命令原文同时保留在
  展开后的 detail。`Run` 标签仍用于运行态短语与会话头状态，不受影响。
- 回归：`WorkbenchActivityBarTest` 改为断言「新建后旧页签仍在 + 新页签被选中」；
  `ToolCallEntryTest` 新增 `commandRowShowsRanAndAgentDescription`、`commandRowFallsBackFromDescriptionToTitleThenCommand`；
  `AcpToolCallParseTest` 断言 `description` 解析。全量 **241 项 / 53 个类 / 0 失败 / 0 错误 / 4 跳过**。
- 离屏：`target/shots/multi-session-tabs.png`（两个 New session 页签并存）、
  `target/shots/tool-ran-row.png`（`Ran Build frontend to verify no errors`）。
- 未做真窗口多会话并行、高 DPI 与便携版重打包验收；改动未提交、未推送。

## 动效明暗统一：流光降反差、呼吸提亮（2026-11-16）

- 用户反馈：文字渐变流光色差太大（高光到纯白、底带压暗 40%），呼吸最暗 0.55 又太暗；两项并排一强一弱。
- 新增 `FMotion`（`components`，包内可见）：`SHIFT = 0.3` 为唯一明暗幅度，`MIN_OPACITY = 1 - SHIFT = 0.70`
  由它推出，保证两种动效的最暗点一致。
- `FTextShimmer`：删除 `PEAK_SHIFT = 1.0` / `TROUGH_SHIFT = 0.4`，高光与两侧底带各按 `FMotion.SHIFT`
  反向偏移（深色底文字 `#A2A6B0 → #BEC1C8 / #71747B`）；`peakOf` / `dimOf` 改为包内可见供回归断言。
- `FPulse`：最暗透明度 0.55 → 0.70；会话头 `CONNECTING` / `THINKING` / `WAITING_APPROVAL` /
  `CANCELLING` 的整组呼吸一并变亮，工具组思考态不再明显发灰。
- 原型同步：`01-tokens.css` 新增 `--motion-peak:#bec1c8` / `--motion-dim:#71747b` / `--motion-opacity:.7`，
  `04-conversation.css` 流光渐变改用这两个 token，呼吸关键帧改用 `--motion-opacity`。
- 回归：`FTextShimmerTest.toneIsUnifiedWithPulse` 锁定「同一幅度 + 峰值不再到纯白/纯黑 + `MIN_OPACITY = 1 - SHIFT`」。
- 离屏截图 `target/shots/motion-tone-{dark,light}-{0,1,2}.png`：基色 / 高光 / 底带 / 呼吸最暗同屏对比。
- 未做真窗口与 125% / 150% 高 DPI 人工走查；改动未提交、未推送。

## 工具活动动效：文字流光、等待呼吸、思考去文案（2026-11-15）

- 新增 `FTextShimmer`（`components`）：给 {@code Labeled} 的 {@code textFill} 每帧换一个移动的
  `LinearGradient`（1.0s 一轮），高光**只改明暗**——亮文字到纯白、暗文字到纯黑，非高光段压暗 / 提亮 40%，
  保证小字号下也看得出落差；渐变跨度按**文字宽度**计算（控件被 HGrow 拉满时不会把光带扫到空白上）。
  只改文字本身，不加覆盖层、不触发布局；激活时记录原填充色，停止 / 隐藏 / 摘场景即还原并停表。
- 新增 `FPulse`：目标节点透明度 1 ↔ 0.55、1.1s、自动往返；按场景 / 可见性启停，停止时恢复不透明。
- `ToolGroupView`：有 `RUNNING` 工具时总行文字流光；思考、`QUEUED`、`WAITING_APPROVAL` 时整行呼吸；
  完成 / 失败静止（运行优先于等待）。分项行同一规则：`FStatusRow.shimmer/pulse` 作用于名称与参数两个
  文本节点，行结构不变。
- `SessionPane`：会话头的状态点与短语包成 `statusGroup`，`CONNECTING` / `THINKING` /
  `WAITING_APPROVAL` / `CANCELLING` 时整组呼吸；`RUNNING_TOOL` 交给分项流光，`READY` / `FAILED` 静止。
- 思考态文案：总行只显示推理文本尾部，**不再加 `Thinking · ` 前缀，也不在开头补 `…`**；
  删除 `ui.tools.summary.thinking` 与 `I18nKeys.UI_TOOLS_SUMMARY_THINKING`。`tail()` 仍按单词边界截断。
- 原型同步：`04-conversation.css` 用 `background-clip:text` 做文字渐变（图标保持固定色），
  `toolPulse` 周期改 1.1s，保留 `prefers-reduced-motion` 降级；`01-conversation.js` 去前缀并切换
  `is-running` / `is-waiting`。`FShimmerPane` 与 `--shimmer` token 已移除。
- **分项文字发黑的修复**：行刚建好时还没跑样式，`getTextFill()` 返回 Label 默认黑，若此时记下基色，
  整行会被染成黑色（深色主题下几乎不可见）。改为**第一帧才记录**基色：遇到默认黑先跳过并主动补一次
  `applyCss()`，等样式落地后再记录；新增 `FTextShimmerTest` 断言基色不是默认黑。
- 新增 `ToolGroupMotionTest`（运行流光、排队 / 等待 / 思考呼吸、完成失败静止、摘场景即停）与
  `SessionPaneStatusPulseTest`（连接 / 思考 / 等待 / 取消呼吸，运行工具与空闲不呼吸）；
  `ConversationActivityTest` 改为断言无 `Thinking` 字样与省略号。
- 验证：全量 **238 项 / 53 个测试类 / 0 失败 / 0 错误 / 4 跳过**；`check-i18n.ps1`、`git diff --check`、
  `node --check 01-conversation.js` 通过；离屏复核 `target/smoke/text-shimmer-gray.png`（明暗流光、无彩色）、
  `target/smoke/shimmer-subagent.png`（分项文字正常可读，不再发黑）。
- 未做真窗口与 125% / 150% 高 DPI 验收，未重新打包 exe；本轮修改未提交、未推送。

## 浮层行宽溢出与 Git 未跟踪目录（2026-11-15）

- 日志级别 / 通道过滤浮层的悬停底色左右留白不对称：`PopoverItem` 的最小行宽是 170，而 `FPopover` 卡片宽 180
  扣掉 1px 边框 ×2 与 5px 内边距 ×2 后只有 168 可用，行比内容区宽 2px、向右撑出，右侧留白被吃掉。
  `PopoverItem.MIN_WIDTH` 降到 150，行宽回到 168，两侧留白各 5px。其它浮层（分支 360 / 页签菜单 248）
  内容宽足够，所以只有这个 180 的窄浮层暴露问题。`FPopoverActiveItemTest` 增加「行宽不得超过内容区」断言。
- Git 面板出现只有目录名、没有文件名的行（如 `components`）：`git status` 默认 `--untracked-files=normal`
  会把整个未跟踪目录压成一行 `?? dir/`，`fileName()` 取到最后一段为空、目录名落进 `.dir` 位置；文件树也因此
  标不到具体文件。`GitService.readStatus` 加 `--untracked-files=all` 逐文件列出，`GitPaths.parse` 兜底去掉
  尾斜杠。新增 `GitReadStatusTest.listsFilesInsideUntrackedDirectory` 与 `GitPathsTest` 的尾斜杠用例。
- 验证：全量 **231 项 / 50 个测试类 / 0 失败 / 0 错误 / 4 跳过**；`check-i18n.ps1`、`git diff --check` 通过；
  离屏复核 `target/smoke/log-channel-crop.png`（行宽与留白对称）。未做真窗口与 125% / 150% 高 DPI 验收；
  本轮修改未提交、未推送。

## 页签栏空态、Git 状态配色与面板细节（2026-11-15）

- 没有页签时整条页签栏隐藏：`FTabBar` 新增 `emptyProperty()`，`addTab` / `removeTabInternal` / `syncItemsFromChildren`
  统一刷新；`Workbench.buildCenter` 把 `visible` / `managed` 绑到 `emptyProperty().not()`。关掉最后一个页签后
  `No open tabs` 空态直接贴到中央区顶部，不再留 36px 空栏，也不再出现右端 `⋯` / `+` 残留工具区。
- 文件树不再显示 `M/A/U` 字母：`FFileTree.Mark` 只保留样式后缀，`buildRow` 给行加 `f-tree-row-git-*`，
  `theme/base.css` 按原型 `--git-status-*` 给 `.f-tree-name` 着色（M=warning、A=success、U=accent、D=中性灰）。
  规则排在 `.f-tree-row:selected .f-tree-name` 之后且同特异度，选中 / 悬停时状态色不丢失。
- Git 面板：文件名改为 `--text` 基色并按行状态着色（`.fx-git-file-{m,a,d,u}`）；文件名不再 `HGrow`，
  目录紧跟文件名（间距 8），行尾加空白 `Region` 吸收剩余宽度，取消两端对齐；分组标题点击后文件区隐藏、
  箭头旋转 -90°，并置 `:collapsed` 供测试识别。
- 非仓库状态对齐原型 §8.1：`GitPanelView` 在 `NO_REPO` 时隐藏 `fx-git-top` 与 `fx-git-note`，只保留
  居中虚线卡片（`Not a Git repository` + 说明）；`.fx-git-state` 补 `--border-strong` 虚线边框、圆角与居中排版。
- `FPopover.show()` 不再调用 `activateFirst()`：原型只有键盘导航才出现 `.is-active`，菜单展开时第一项不得
  自带底色；上下键 / Home / End 仍从“无当前行”开始定位，行为不变。
- 新增 `WorkbenchTabBarVisibilityTest`、`WorkbenchGitChromeTest`、`FPopoverActiveItemTest`；离屏复核
  `target/smoke/git-panel-colors.png`、`git-norepo-state.png`、`no-tabs.png`。
- 验证：Surefire 报告 **228 项 / 50 个测试类 / 0 失败 / 0 错误 / 4 跳过**；`check-i18n.ps1`、`git diff --check` 通过。
  当前环境 Maven 仍在写完全部报告后以 Surefire fork 启动错误退出（报告本身无失败），与上一轮同类；
  未做真窗口、125% / 150% 高 DPI 与重新打包 exe 验收。本轮修改未提交、未推送。

## 四项 UI 修补：Logs 通道间距、Send 提示、会话选中与过滤菜单（2026-11-15）

- Logs 通道列不再当固定列：`Workbench.logRow` 删除 `LOG_CHANNEL_WIDTH` 与通道 min/pref 宽度，通道按自身文字宽度占位；
  通道与消息只保留 HBox 的 8px 间距，消息起点自然错开。时间（82px）/ 级别（44px）仍固定；原型 `.log-line`
  同步从 grid 改为 flex，避免 CSS Grid 的 `auto` 列仍按全体行拉齐。
- 输入器空闲提示 `Enter to send · Shift+Enter for newline` 移到 Send 的 `FTooltip`，操作栏不再渲染空闲 hint；
  运行 / 恢复 / 失败等状态提示保留，宽度不足 600 时仍整条省略。
- 会话列表去掉 `SessionsPanelView.setSessions()` 自动选中第一行；`SessionPane` 新增 `setOnSessionIdChanged`，
  `Workbench` 在会话页签激活、真实 id 回填、列表刷新、页签关闭时同步 `sessionsView.select(...)`。没有会话页签时清空选中；
  预览 fixture 的详情 id 与列表 id 不同，预览路径显式选中第一行模拟当前会话。
- Logs 级别 / 通道过滤从占位按钮改为真实 `FPopover` 菜单：`Workbench.rebuildLogLevelMenu` / `rebuildLogChannelMenu`
  在展开前重建选项与勾选态，选择后过滤已有行并同步计数；无匹配显示 `No log entries match the current filter.`，
  Clear 后显示无日志空态。原型同步为按钮 + `.popover`（不再用原生 `select`），并补 `logLevelPop` / `logChannelPop`。
- 新增 `WorkbenchSessionSelectionTest`（列表不自动选中、关闭页签清空、id 回调）与 `WorkbenchLogFilterTest`
  （选择 `agent-stderr` 后只剩 1 行）；`WorkbenchLogLayoutTest` 增加通道自然宽度 / 消息起点错开断言；
  `SessionComposerWorkspaceTest` 增加空闲 hint 为空、Send tooltip 文本断言。
- 验证：Surefire 报告 **223 项 / 47 个测试类 / 0 失败 / 0 错误 / 4 跳过**；`check-i18n.ps1`、`git diff --check`、
  `node --check design/prototype/js/design-04-shell.js` 通过。离屏 `target/smoke/log-channel-natural.png`、
  `target/smoke/composer-tooltip.png` 目视通过。
- 当前环境 Maven 仍在写出完整报告后以 Surefire fork 启动错误退出（报告本身无失败），与上一轮同类；未做真窗口、
  125% / 150% 高 DPI 与重新打包 exe 验收。本轮修改未提交、未推送。

## 空目录工作区与日志时间列（2026-11-15）

- 用户反馈打开空文件夹仍显示 `No folder open`。根因是 `Workbench.showLeftPanel` 用文件树 roots 是否为空、
  `applyWorkspace` 用 `snapshot.files().isEmpty()` 判断工作区；空目录被误判为未打开。
- 修复：`Workbench.hasOpenWorkspace(Path, boolean)` 以真实根目录存在（`Files.isDirectory`）或预览 fixture 树非空为准，
  `showLeftPanel` 改用它。`applyWorkspace` 把扫描失败与空目录分开：`!snapshot.available()` 仍回落空态；
  `files.isEmpty()` 保留 `workspaceView`（分支条 + 树内 `No files`），状态栏走 `updateStatus()`，
  不再强制 `No project open`。
- 日志时间列 `LOG_TIME_WIDTH` 58 → 82（与原型一致）：`HH:mm:ss.SSS` 共 12 个等宽字符，11px 下约需 73px；
  58px 会把时间显示成 `15:00…`。
- 新增 `WorkbenchWorkspaceStateTest`（空目录 / 无目录 / 预览 fixture）与 `WorkbenchLogLayoutTest`
  （逐行断言时间 Label 实际宽度 ≥ 首选宽度）。
- 验证：全量 **218 项 / 45 个测试类 / 0 失败 / 0 错误 / 4 跳过**；离屏
  `target/smoke/empty-folder-workspace.png`、`target/smoke/log-time-full.png` 目视通过。
  未做真窗口、高 DPI 与 exe 重打包验收；本轮修改未提交、未推送。

## 页签工具收口与活动栏选中态（2026-11-13）

- 页签栏右侧的 `⋯` / `+` 常驻按钮与页签管理浮层已删除：`Workbench` 移除 `initTabTools` / `tabMenuPopover` / `rebuildTabMenu`，
  新建会话改由 Agent sessions 面板标题行 `+` 触发（`setPanelTools` 的 `firstAction`），右键页签动作菜单保留。
  `I18nKeys.UI_TAB_MORE` / `UI_TAB_LIST` 与两份 bundle 条目同步删除。
- `FActivityBar.add` 不再自动选中第一项；`Workbench.initActivityBars` 监听左右面板 `collapsedProperty`，收起清空、展开恢复。
  右侧 Git 面板默认收起时图标不再高亮；`syncingRightBar` 防止 `select(null)` 反向触发 toggle。
- 原型同步：删除 `tabbar-tools` / `#tabMore` / `#tabNewSession` 与更多菜单的打开页签列表；右键菜单改为
  Close / Close others / Close all / New agent session，清理 `.tabbar-tools` / `.tm-label` / `.tm-check` / `.tm-sub` / `.tm-list` 等死样式。
- 新增 `WorkbenchActivityBarTest`（2 项）：Git 图标随面板开合、会话面板 `+` 重建会话页签。
- 验证：全量 **216 项 / 43 个测试类 / 0 失败 / 0 错误 / 4 跳过**；离屏 `target/smoke/tabbar-no-tools.png`、
  `tabbar-git-open.png`、`tabbar-no-workspace.png` 目视通过。未做真窗口点击、高 DPI 与 exe 重打包验证；未提交、未推送。

## 便携版打包与首轮验收（2026-11-13）

- 便携版启动不再把安装目录当工作区：新增 `AppPaths.isPackaged()`（识别 `jpackage.app-version` / `app-path`），
  无 `-Dfablecode.project` 且无保存工作区时 `projectRoot = null`；标题栏项目按钮与文件树显示 `No folder open`，会话空态同步改为打开文件夹提示。
- 无工作区时不创建 `SessionController`（避免 ACP 用安装目录做 cwd）；`SessionPane.setWorkspaceReady(false)` 只禁用发送并提示，
  输入区保持常规外观与可编辑状态（borderless TextArea 的禁用底色会和 composer 外壳形成断层），
  选择文件夹后由 `switchWorkspace` 重建会话并恢复发送。历史会话双击时即使当前无工作区也会按其 cwd 切换。
- 新增 `SessionComposerWorkspaceTest`；`resolveStartupWorkspace` 的空工作区分支由离屏图（`target/portable-empty2.png`）验证。
- 新增 `scripts/package-portable.ps1`：`mvn package` → 复制 runtime 依赖到 `target/package` → `jlink` 裁剪 → `jpackage --type app-image --runtime-image`，产物 `dist/FableCode`（**61.5 MB**，内嵌 JDK 25.0.4.1 / 10 个模块）；脚本校验 JDK 25 与产物 `runtime/release`，`-Clean` 带重试清理旧 `dist` 与 runtime，`-FullRuntime` 可退回完整运行时排障。
- 启动配置写入 `-Dfablecode.home=$ROOTDIR`：覆盖默认根目录 `~/.fablecode`（优先级最高），`acp/` 与 `data/` 固定在便携目录内，不写注册表、不依赖启动工作目录；非便携运行时默认根目录为 `~/.fablecode`，仓库内 `acp/`、`data/` 仅为迁移来源备份（gitignored），程序不再读取；`--enable-native-access=ALL-UNNAMED` 按非模块化 classpath 写法。（2026-11-18 第九轮起默认不再写入，仅 `-ImageLocalData` 打包保留此行为。）
- 发布说明 `docs/RELEASE-0.1.0.md`；`docs/DESIGN.md` §11 的示例命令替换为实际脚本与参数说明。
- 验收（2026-11-13）：复制到含空格路径启动、清空 `JAVA_HOME`/PATH 后启动、离屏出图、无 CLI 生产模式、关闭窗口后本进程与本次 `opencode` 子进程退出、`data/` 落在映像根 —— 全部通过；日志 `java=25.0.4.1` 与产物 `JAVA_VERSION="25.0.4.1"` 一致。
- 未覆盖：全新无 JDK 虚拟机、只读目录降级、`acp/` 首次创建的手工走查；无签名与图标。JavaFX 仍为 classpath 分发。

## Git 面板同步标签配色（2026-11-13）

- 右栏 `git-top` 里的 `0↓ 61↑` 同步标签此前没有样式类，落到 JavaFX `Label` 默认深色文字，与原型 `.git-top .sync`（等宽 11px、`--text-3`）不一致。
- 新增 `.fx-git-sync`（`panels.css`：`-fx-text-fill: -fx-fableui-text-placeholder`、11px）并加入 `typography.css` 的等宽族清单。
- 验证：完整测试 **213 项 / 0 失败 / 0 错误 / 4 跳过**；i18n 与 `git diff --check` 通过。未做真窗口取色比对。

## DANGER 实心按钮与页签右键菜单（2026-11-13）

- `DANGER` 变体从「透明底 + 危险描边」改为与 `PRIMARY` 同结构的实心按钮：危险色填充 + 白字，hover / pressed 用新增的
  `-fx-fableui-color-danger-hover` / `-pressed`（深色提亮、浅色压深）。删除不再使用的 `danger-control-*` / `danger-soft-strong` token；
  原型 `.btn-stop` / `.btn-confirm-danger` 同步为实心。
- 页签右键菜单落地：复用 `FPopover`（不引入原生 `ContextMenu`），菜单为 Close / Close others / Close all / New session；
  锚点取右击的页签节点、按屏幕坐标定位。页签栏右侧的 `⋯` 与 `+` 常驻按钮已移除，新建会话改由 Agent sessions 面板标题行 `+` 承担。
- 验证：完整测试 **213 项 / 0 失败 / 0 错误 / 4 跳过 / 41 个测试类**；i18n、`git diff --check`、原型 JS 语法检查通过。
  未做真窗口目视（实心红的观感、右键菜单定位）走查。

## 抽屉去掉 Activity、状态文案统一与状态栏收口（2026-11-13）

- 抽屉删除 Activity 页签与工具活动列表：`Workbench` 移除活动行容器 / 缓存 / 滚动跟随与 `onToolActivity` 接线，`SessionController` 删除 `ToolActivityUpdate` 回调；抽屉只保留 Output / Logs，默认 Output。状态栏按钮改名 `Drawer`（新 key `ui.status.drawer`），预览场景的 `activity` 抽屉映射到 Output，原型同步删除 `#paneActivity`、`act-line` 样式与场景引用。
- 状态文案统一：`SessionPane.stateText()` 的 THINKING 改为 `Working...`，会话页签 / 标题 / 底部活动行共用同一份文案；`ConversationView` 不再单独判 THINKING。
- 状态栏不再显示 Agent 状态与活动：会话页签只保留工作区 / 分支信息（失败仍显示 ERROR 点与失败文案），等待审批与工具进度改由会话页签与活动行表达。
- 清理：删除 `fx-act-*`（页面 + typography）、`ui.activity.title/empty`、`ui.status.activity` 等死资源。
- 验证：完整测试 **213 项 / 0 失败 / 0 错误 / 4 跳过 / 41 个测试类**，i18n、`git diff --check`、原型 JS 语法检查通过；人工观感与真窗口未走查。

## 对话框缩放开关与消息框组件（2026-11-13）

- `FxDialog` 新增 `resizable(boolean)`（配 `isResizable()`），**默认不可缩放**：确认框 / 提示框拖拽只会破坏排版。
  需要拉伸的表单显式开启；此时才设置最小宽高，固定尺寸时不再设下限。
- 新增 `com.fablecode.ui.dialog.FMessageBox`：标题 + 正文 + 取消 / 确认两键，结果收敛为
  `CONFIRMED` / `CANCELLED`；标题栏关闭、Esc、程序化 `hide()` 都回落为取消，回调只跑一次。
- 设置页删除 Agent 配置的确认框改用 `FMessageBox`（DANGER + 红色 Delete 按钮），删除各页手写按钮与关闭回调的写法。
- 新增 `ui.common.ok` 文案；`docs/UI_DESIGN.md` §9.2.1 改为「默认固定尺寸 + 消息框统一走 FMessageBox」。
- 验证：完整测试 **213 项 / 0 失败 / 0 错误 / 4 跳过 / 41 个测试类**（新增 `FxDialogTest`），i18n 与 `git diff --check` 通过。

## 全盘审查剩余项修复（2026-11-13）

- 文件预览：磁盘读取移到虚拟线程，结果按工作区根校验；单页最多渲染 3000 行并显示截断说明，双击大文件不再一次性建几十万节点。
- 工具段归属：同一回合的 `toolCallId` 保留段归属，正文之后迟到的状态/结果回写原工具段，不再新建重复组；已关闭段通过 `ConversationView.updateToolMessage` 就地刷新。
- 持久化：会话索引的 record/load 走串行后台线程并只应用最新一次结果；日志热切换移到 `SettingsRuntime.saveAsync` 的后台线程，落盘结果仍同步返回。
- 工作区扫描：`WorkspaceService.scan(root, cancelled)` 在目录遍历与分支查询前检查票据有效性，切换工作区后旧扫描立即让位。
- 输入器：`updateComposer` 拆成「可用性」与「展示」两段，展示按状态签名去重，按键不再重建三个芯片；会话列表合并当前打开会话的运行态；About 从 JVM / 系统属性读取版本与平台。
- 组件治理：删除 `FToolbar` / `FField` / `FMessage` / `FStatusBar` / `FNavList` / `FTabStrip` 的同值 CSS 尺寸声明；`FFieldRow` / `FFooterBar` 决定不迁移（契约不同），理由记入 `.mem/DOC-REVISIONS.md`。
- 验证：完整测试 **211 项 / 0 失败 / 0 错误 / 4 跳过 / 40 个测试类**；i18n 与 `git diff --check` 通过。仍未做真实 Agent 忽略 cancel、真实并行工具、真实高 DPI 与人工走查。

## 全盘审查 P1/P2 修复（2026-11-13）

- 会话正确性：工作区 cwd 显式传入 `AcpSessionService`；`newSession()` 运行中只聚焦、空闲时真正重建控制器；取消采用请求级 `Round` + 2s 宽限 + 进程强制终止；握手/建会话 RPC 移出状态锁；`retire()` 改为异步回收，关页签不再等进程退出。
- 权限档位从纯视觉变为真实审批策略（ASK / EDITS / ALL / PLAN），自动放行和拒绝都只使用 Agent 提供的 `allow_*` / `reject_*` 选项，不伪造成新语义。
- 高频路径：`SessionController` 事件改为串行缓冲后一次排空，相邻正文/思考增量合并；`ToolGroupView` 收起不建行、展开补建、只重建变化的行。
- 其余：`FPopover.dispose()` 解除场景过滤器（页签关闭时调用）；抽屉跟底统一走布局后双帧；Git porcelain 路径统一由 `GitPaths` 按 UTF-8 解码并加 `core.quotePath=false`；Copy path / Open 接到 `FileActions`；日志固定列宽；FToolbar 尺寸回归 Java；Tooltip 统一 `FTooltip`；设置导航 hover 不再压过 pressed。
- 验证：完整测试 **207 项 / 0 失败 / 0 错误 / 4 跳过**，i18n、`git diff --check`、原型 JS 语法通过。B12 / B14 / B16 / B19 与 C03–C06 仍需独立改造，详见 `docs/AUDIT-FULL-2026-11-13.md` §9。
- 未提交、未推送；未做真实 Agent 忽略 cancel、真实并行工具、真实高 DPI 与人工交互走查。

## 底部 Working、Agent 时间与布局跟底修复（2026-11-13）

- 底部 THINKING 阶段单独显示 `Working...`，会话头与工具汇总行仍用 Thinking；HTML 原型同步。
- Agent 正文首个分片记录 HH:mm，后续分片、定稿及 items 重建沿用该时间；历史回放无原始时间则留空，不伪造。
- 修复内容 resize 时 ScrollPaneSkin 自动调整 vvalue 被误判成用户上滚：内容 resize 与滚动容器布局期间保护跟底意图，内容高度变化继续排队沉底；主动发送恢复跟底，用户主动上滚仍暂停。详见 HB-044。
- 全量测试 195 项、0 失败、4 跳过，补充延后 Markdown 布局 / 视口缩小与回答时间回归；真实 Agent 连续回合尚未人工复验。未提交、未推送。

## 工具组总行交替显示思考与工具统计（2026-11-13）

- 接通 ACP `agent_thought_chunk`：`AcpSessionService.Event.ThoughtChunk`，OpenCode 的 `session.reasoning.delta` / 历史 reasoning 均映射到该通知；此前 `onUpdate` 直接丢弃。
- `ToolGroupView` 总行增加双内容状态：没有运行 / 排队工具时显示 `Thinking · <推理尾部>`，有工具时优先显示分类统计；思考态图标由 4×8 箭头切换为 14px Lucide sparkles，结束后恢复箭头。文本折成单行、保留尾部、完整推理进 tooltip，不改变行高与展开状态。
- `SessionController` 在发送 / 工具事件 / 正文开始 / 审批 / 取消 / 终态清理推理；历史恢复期间忽略思考增量，不回放旧推理。底部活动行按用户要求保持显示。
- 验证：完整测试 193 项、0 失败、4 跳过；`ToolThinkingProbe` 深浅主题截图 `target/shots/tool-thinking-*.png` 断言 sparkles / 箭头切换与工具运行优先。原型新增 `thinking` 场景，UI_DESIGN §6.2 同步。
- 未用真实 OpenCode 慢推理回合人工验收；未做真实鼠标 / 高 DPI 走查。改动未提交、未推送。

## 恢复会话输入器与 session/prompt 超时（2026-11-13）

- 历史会话恢复期间不再显示 Stop：`SessionPane` 新增 `setRestoring`，`updateComposer` 保留 Send 位但禁用、隐藏 Stop，Enter / 点击都不能发送；提示与占位改为 Restoring session / Loading conversation。`HistoryLoaded` 与 `fail` 负责清除标记，回放结束恢复可发送。
- 根因排查（真实日志 `data/logs/acp-2026-11-13.log`）：`session/prompt` 固定 180s 截止后本地 future 失败，但 Agent 回合继续发送 `session/update`；UI 进入 Failed 后仍渲染后续正文，且响应到达时已无待处理请求，Completed 永远不会补发。详见 `docs/HARD-BUGS.md` HB-043。
- 修复：`session/prompt` 改为无截止时间（`AcpTimeouts.NO_TIMEOUT`，`AcpRequestManager` 对 `<=0` 不注册超时）；终止依赖显式取消或连接 / 子进程关闭。其它短请求超时不变。
- 新增 `zeroTimeoutKeepsRequestPendingUntilResponse` 与恢复输入器回归；完整测试 191 项、0 失败、4 跳过，`git diff --check` 通过。`target/smoke/RestoreComposerProbe.java` 深浅主题离屏图 `target/shots/restore-composer*.png` 验证 Send 可见禁用、Stop 隐藏。
- 未用真实慢回合（>3 分钟）重新验证无超时行为；未做真实鼠标 / 高 DPI 人工走查。改动未提交、未推送。

## 统一按钮组件（2026-11-13）

- 删除 `ui/components/FIconButton.java`，所有生产调用迁到 `FButton.iconOnly(Node/String, IconSize)`：活动栏、页签关闭、工具栏、审批复制、Logs 操作。清理两处无用 import 及组件示例；源码/资源中无旧类或旧样式引用。
- `FButton` 保留文字及图文模式，新增纯图标 18/28/36 三档、图标替换、active 常驻态、tooltip 链式接口；纯图标 tooltip 同步可访问名称，页签关闭补资源化 tooltip。文字尺寸/变体类与纯图标样式互斥，避免覆盖既有几何。
- CSS 改名为 `f-button-icon-only`，保留原交互色、圆角和禁用透明度，不显示 focus 框。HTML 原型外观无变更，无需调整其 DOM；UI_DESIGN 已同步统一组件约束。
- 全量 185 项、0 失败、4 跳过；i18n、diff 检查通过。`UnifiedButtonProbe` 深浅主题三档 snapshot 图及 normal/hover/pressed/active/focused/disabled 检查；Robot 鼠标/Space 切换 active、活动栏选择通过。running/permission/drawer 工作台离屏图在 `target/smoke/icon-merge-*.png`。
- `mvn clean` 因旧 smoke 临时 Git 对象无法删除失败；随后 `mvn -o test dependency:build-classpath` 完整重编译通过。初次 before 图被 clean 清理，未做像素级 before/after 对比。未人工逐一验证所有按钮、真实显示器 DPI。保留既有未提交工作及用户新增审计文档，未提交/未推送。

## 汇总无焦点描边、参数单行与移除 title 元数据（2026-11-13）

- 按用户反馈撤掉 `.f-tool-summary:focused` 强调色边框；保留鼠标、Enter/Space 操作。汇总亦限定单行，长文本 tooltip。
- `FStatusRow.argument()` 显式把换行/制表符折成空格，设置单行省略和原始参数 tooltip；Label 的 wrapText=false 本身不消除显式换行，这是此前多行溢出固定行高的原因。detail 原始输入仍保留多行，不改协议数据。
- `ToolCallEntry.details()` 移除上一轮人为添加的 title 元数据行；保留 input/结果/输出。标题仍可作为缺参数时的摘要回退，不再每个详情重复展示。
- 184 项测试、0 失败、4 跳过；回归覆盖 CRLF/LF/tab、detail 原文、focused+hover 边框透明。深浅主题三档 snapshot 图重拍，参数 Label 高 14px、工具行 34px、detail 上间距 8px；真鼠标/Space 探针通过。未验证真实 Agent 连续输出与真实 DPI 显示器。未提交/未推送。

## 连续工具组折叠与实时分类计数（2026-11-13）

- `ToolGroupView` 默认收起连续工具调用，不再为纯工具段额外显示 Agent 标题；点击/Enter/Space 展开，再逐行查看详情。正文/审批之间仍保持各组事件顺序。
- `ToolSummary` 从第一个 queued/running 调用开始显示分类计数（Ran/edited/read/searched/used），每次快照实时刷新，不等结束；运行时附当前操作，失败/取消另计。计数是调用次数，包含未结束调用，并非唯一文件数。增量更新不重置总组及子行展开，子行目标变化也保持展开。
- 工具详情外间距上 8px、下 10px；JavaFX VBox margin 与原型 margin 同步。总组支持窄屏换行、无障碍描述与键盘焦点。
- 全量 182 项、0 失败、4 跳过；新增摘要 4 项/工具组 1 项回归。`target/smoke/ToolGroupProbe.java` 深浅主题五态 snapshot 100/125/150% 截图 `group-*.png`，实测详情上间距 8px，Robot 真鼠标展开与 Space 收起通过。Edge 原型 running DOM 已显示分类计数 + 当前状态。
- 未做真实 Agent 连续工具/审批端到端人工验收、真实显示器三档 DPI 验证；缩放图是 snapshot scale。保留前轮修改，均未提交、未推送。

## 错误动作右对齐与固定工具标签（2026-11-13）

- `FErrorBlock.actions` 改为 CENTER_RIGHT，HTML `.error-block .e-foot` 同步右对齐；正文不移动。
- `ToolCallEntry` 不再使用自由 title/name 作标签，固定 Edit/Run/Read/Search/Subagent/Tool；协议 kind 优先，未知类别仅匹配明确 name，绝不从 title 猜测。后补 name 可重新映射；原 title 脱敏后放详情，参数回退仍可使用描述。状态短语复用固定标签，subagent loader 按类别判断。
- 新增 SEARCH/SUBAGENT 枚举及 i18n；`ToolCallEntryTest` 覆盖审计标题与后补 name，JavaFX 回归验证右对齐。全量 177 项、0 失败、4 跳过，i18n、diff 检查通过。
- `target/smoke/ToolLabelErrorProbe.java` 验证 Search / Running Search、按钮与动作容器右边界均为 861px；深浅主题 snapshot 100/125/150% 截图 `target/smoke/tool-label-error-*.png`，自动真窗布局通过。未获取本次截图的原始 ACP 报文，未做真实 Agent 连续搜索人工验收或真实高 DPI 验证。修改未提交、未推送。

## 会话流临时活动行（2026-11-12）

- `SessionPane.updateComposer()` 将现有 AgentActivity 文案同步到 `ConversationView.setActivity()`；会话末尾显示小号 Lucide loader + 状态文字，取代正文竖线光标。顶部与状态栏保留；等待审批现已改为旋转（2026-11-19 修订，见本文件顶部同日交接），Ready/Failed 移除。
- 首个流式 chunk 才创建助手消息，避免空 Agent；正文、工具、审批插在活动行前，临时状态不写历史，不计未读，不强拉上滚用户。HTML 原型与 UI_DESIGN §6.4 同步。
- 验证：全量 174 项、0 失败、4 跳过；新增 `ConversationActivityTest` 4 项覆盖首字前/流式/排序/状态收尾/上滚。深浅主题四态离屏截图各 100/125/150%（snapshot scale），`target/smoke/activity-*.png`；真窗口自动生命周期探针通过。Edge headless running 场景确认只有一条活动行。
- 未覆盖：真实 Agent 连续事件、人工逐项交互与真实高 DPI 显示器；真窗探针不等于人工验收。修改未提交、未推送。

## Run 参数空白修复（2026-11-12）

- 真实 OpenCode `session/load` 回放证实 shell 同时返回 `locations.path=cwd` 与 `rawInput.command`。原实现先选 cwd，再相对化成空串，遮住了命令。
- `ToolCallEntry.target()` 对 COMMAND 优先取脱敏 input，命令不再走路径相对化或反斜杠替换；后续只带 cwd/status 的更新仍保留原 command。
- 新增解析与增量合并回归；完整测试 170 项、0 失败、4 跳过。离屏探针 `target/smoke/CommandTargetProbe.java` 验证参数 Label 可见且宽 452px，截图 `target/smoke/command-target.png`。
- 真实历史回放已核对；新 prompt 验证被 OpenCode 免费额度限制阻断。尚未实现 Run/Ran 随执行状态变化的名称，不能把它记作已完成。修改未提交、未推送。

- **交接日期：** 2026-11-12（上一版 2026-11-11）
- **当前阶段：** **阶段 A（界面全量落地）已完成**；**阶段 B 进行中**——第 1 项「会话服务接线」2026-11-09 落地，
  第 2 项「权限往返」2026-11-10 接线（AcpClient 权限处理器 → 行内审批块 → 协议应答），
  第 3 项「真实数据源」2026-11-10 落地（Agent 配置 / 工作区 / Git / 文件 / 日志走真实来源），
  第 4 项「设置页读写」2026-11-10 落地（`acp.json` 原子保存 + `.bak` + mtime 冲突三选一 + 只读降级，
  含 Agent 的新增 / 编辑 / 删除弹窗与 Check command）；会话索引 2026-11-10 落地
  （`data/sessions.json`，列表接真实历史，2026-11-11 起支持 `session/load` 恢复续聊，见 D-016）；
  流式追底 / Jump to latest 2026-11-11 落地（用户上滚暂停跟底、未读累计、点胶囊回底，原型补 `jump` 场景）；
  工具活动接真实数据 2026-11-11 落地（`tool_call` / `tool_call_update` → 会话工具段 + Activity 抽屉，
  Output 抽屉接脱敏 Agent stderr）；用户偏好持久化 2026-11-11 落地（`data/settings.json`：
  窗口几何 / 面板抽屉布局 / 上次工作区 / 日志偏好，设置页 Logging 保存后级别与缓冲即时生效，
  标题栏项目菜单可切换工作区并列出最近 5 个）。
  原型 31 个场景中，除 `small`（改用 `-Dfablecode.shot.size=960x640`）与 `project`（项目菜单展开）外均可用 `-Dfablecode.preview` 复现，另有 `drawer`；
  `settings-invalid` 因弹窗改为真实子窗口，改为「主图 + `-dialog1.png`」两张；
  会话 / 文件 / 设置三类页签、审批块、工具活动行、抽屉、Git 面板、文件树 / 会话列表、输入器都是真实控件，
  **弹窗是真正的 owned 模态子窗口**（`ui/dialog/FxDialog`，标题栏 = `FTitleBar`，旧 `FModal` 已删除）；
  **浮层统一由 `ui/components/FPopover` 提供**——绑定触发按钮 + 展开方向（`Placement.ABOVE/BELOW`），
  是**场景内浮层而不是独立窗口**（阴影单独一层且 `mouseTransparent`，见 UI_DESIGN §4.4 的实测理由），
  再点按钮 / 点外部 / Esc 都能收起。
  HTML 原型已于 2026-11-10 同步上述三处改判（`prototype/js/design-00-core.js` 的 `Popover`、
  `07-modal.css` 的窗口标题栏、`09-buttons.css` 的按下档），`settings-invalid` 用
  `?view=main` / `?view=dialog` 两张图对应 Java 的主图 + `-dialog1.png`。
  **历史会话** 2026-11-11 起支持恢复续聊（ACP `session/load` 回放 + 同一 sessionId 继续提示）。
- **代码状态：** 可编译、可测试（2026-11-16 全量复核：`mvn -o test` **239 项 / 53 个测试类 / 0 失败 / 0 错误 / 4 项跳过**，跳过项为无 `opencode` CLI 时的 ACP 实时用例）。现状与待办以 `.agents/TODO.md` 为准，本文只写交接必需的事实。

> 界面规范 = `design/ui-prototype.html`（视觉基线）+ `docs/UI_DESIGN.md`（规则）；
> 服务契约 = `docs/DESIGN.md`；疑难问题 = `docs/HARD-BUGS.md`（六段式，含踩坑过程）。
> 历史流水在 `.mem/YYYY-MM-DD.md`，本文不复制。

## 2026-11-11 · M5 分支切换收尾

- `WorkspacePanelView` 的分支选择（鼠标 / 上下键 / Enter）接 `Workbench` 确认流程；同分支不执行。
- 干净且空闲时直接切换；未提交更改显示风险说明，运行中 / 审批中 / 历史回放中 / 取消尚未收尾时阻止切换；默认焦点 Cancel。
- `GitService.switchBranch` 执行前重新检查本地分支、源分支及脏状态；固定参数 `git switch --no-guess -- <branch>`，
  不自动 stash / commit / force。UI 去重并在执行期间禁用操作；服务串行执行，后台读取输出且有超时。
- 成功刷新树与 Git，在 `SessionController.items` 追加系统提示（下次发送不丢失），保留 ACP 会话与文件页签。
  失败在分支条下显示可翻译摘要与截断脱敏详情，至多 16K 字符的详细输出进 GIT 审计日志。
- `FxDialog` 修复换行内容首显测高（HB-042）；离屏 hide 同步释放压暗层。
- 验证：临时真实仓库单测 7 项；完整测试 154 项（0 失败 / 4 跳过）；生产入口离屏探针 15 项、真窗口 16 项，
  100% / 125% / 150% 布局与截图，设置编辑弹窗回归，i18n 与 diff 检查。
- 修改未提交、未推送。未覆盖：浅色主题视觉校准、大量分支浮层滚动、系统窗口拖动与键盘逐键人工走查。

## 2026-11-11 · 后续检查：Git 只读命令大输出

- `GitService.readCommand` 改为虚拟线程并行消费 stdout / stderr，避免先等待退出造成管道写满超时；
  错误输出不混入 porcelain，退出 / 超时 / 中断时清理进程与读取任务。
- `GitReadStatusTest` 新增 3 项：1200 个未跟踪文件、1200 个本地分支、非仓库诊断。
  完整 `mvn -o test`：157 项、0 失败、4 跳过。未改 UI，无新增视觉验收。
- 已核实手动刷新、暂存 / 未暂存分组、左右共享扫描快照已实现；下一步补 Git 自动刷新，
  注意刷新去重、过期结果、工作区切换与 close 清理，不要周期性重建文件树丢失展开状态。

## 2026-11-11 · 三项陈旧交互问题

- 模型：`SessionController` 在有工作区 / Agent 时调用 `prepareAgent`，后台握手 + 空会话取真实模型，
  切 Agent 清旧列表并按版本过滤过期预加载；无需先发消息，空会话不写历史索引。
  `SessionPane` 用户选模型接 `AcpClient.setConfigOption`，失败回填旧值；真实 OpenCode 返回 18 模型，写回成功。
- 文件树：选择与激活分离，单击 / 方向键只选；双击或 Enter / Space 打开，关闭后同一路径可重开。
  原型 `04-tabs.js` 与 `UI_DESIGN.md` 已同步。
- 页签：关闭统一清 panes / settingsPane / sessionPane / 控制器，忽略关闭后排队事件；
  激活与关闭同步树高亮 / 设置活动栏。活动栏重复点击仍触发动作，设置页复用先检查页签是否存在。
- 验证：158 项测试、0 失败、4 跳过；离屏 / 真窗口各 10 项控件探针、100 / 125 / 150% snapshot；
  i18n / JS / diff 检查通过。未覆盖多个真实 Agent 快速交替选择、人工鼠标双击与逐键走查、浅色主题。

## 2026-11-11 · Git 自动刷新

- `Workbench` 生产入口启动五秒 Timeline，预览不启动，close 停止。左右栏与手动刷新共用后台扫描链。
- `WorkspaceRefreshGate`：同时最多一个扫描，定时 tick 跳过、手动连点合并一次补刷；切目录使用版本而非只比路径（A→B→A 旧结果也失效）；关闭拒绝在途结果，异常也释放门禁。
- 快照完全一致直接返回；文件 / 分支 / Git 只更新变化部分，不周期性重建控件或覆盖运行 / 审批状态栏。
  文件列表变化时按路径恢复展开、选择与滚动；切工作区先清空，不把前项目状态带入。
- 验证：完整 162 项、0 失败、4 跳过；门禁单测 4 项；生产入口离屏 / 真窗口定时探针各 6 项（不变节点身份、新增 / 删除文件后折叠与选择、Git 快照、close 停表）。
- 未覆盖：人工大仓库性能、滚动位置专项走查；刷新间隔暂固定 5 秒，git 偏好尚未实现。无新增视觉组件，本轮未重拍全场景 / DPI 矩阵。

## 2026-11-11 · 文件树背景交互

- 按用户确认方案，`FFileTree` 文件 / 目录行移除 `FRows.install`，取消 pressed 独立底色；现有 hover / selected CSS 不改，选中优先。其他组件仍保留通用 pressed。
- 原型 `10-interactions.css` 移除文件树 active，`UI_DESIGN.md` 与 DOC-REVISIONS 同步例外。
- 验证：完整测试 162 项、0 失败、4 跳过；背景矩阵探针 13 项（文件 / 目录按住、移出、选中优先），100 / 125 / 150% 离屏 snapshot；真窗口事件回归 10 项。
- 未覆盖人工真实鼠标按住移出、浅色主题专项；修改未提交推送。

## 2026-11-11 · 历史恢复空态残留修复

- 截图反馈：No tabs / 空会话恢复历史时，Start a conversation 与历史消息同存。
- `ConversationView` 追踪 showingEmpty，所有增量正文入口统一 leaveEmptyState，覆盖用户 / Agent / 工具 / 审批；`SessionPane.showEmpty` 同步 emptyThread。
- `Workbench` 列表点击在改页面前检查 busy，避免连续点击先 showEmpty、随后 restore 被拒绝而留下占位。
- 完整 162 项、0 失败、4 跳过；临时 EmptyRestoreProbe 两入口共 12 项通过。未跑真实 Agent 恢复及人工连续点击 / 新截图，本轮未提交推送。

## 2026-11-12 · 历史会话与 Activity 抽屉交互

- 历史会话行移除 `FRows` pressed 底色，和文件树统一为 hover / selected；JavaFX / 原型规则均已同步。
- Activity 抽屉高度上限改为中央区顶部下方 10px，不再受 35% 限制；组件硬上限 1000，动态高度夹取与窗口变化保留。
- 完整测试 162 项、0 失败、4 跳过；未新增截图，未人工拖动抽屉专项走查。

## 2026-11-12 · 会话 / 文件树双击与抽屉布局

- 历史会话列表改为单击选择、双击打开；`sessionOrder` 保持普通索引刷新顺序，只有 `onSessionActivity` 传入活动 id 时置顶。
- 文件树文件夹改为单击选择、双击展开 / 收起；文件仍单击选择、双击或 Enter / Space 打开；原型同步。
- 抽屉高度上限按 `centerBox - tabbar - 200 - 10` 计算，只占 paneHost 下方空间，tabbar 不随拖动上移，session-head 不被覆盖。
- 完整测试 162 项、0 失败、4 跳过；JS / diff 检查通过。未人工双击及拖动抽屉专项走查。

## 2026-11-12 · Git 自动刷新配置化

- `AppSettings` 新增 `Git` 偏好（兼容旧 settings.json 缺失字段）：`enabled` 与 `statusRefreshIntervalSec`，间隔限制 2–300 秒，默认 5 秒。
- `Workbench` 自动刷新按偏好启动 / 停止并使用实际间隔；`enabled=false` 只停自动刷新，工具栏手动 Refresh 保留。
- 单测覆盖默认、落盘、间隔夹取；完整测试 163 项、0 失败、4 跳过。未覆盖设置 UI 编辑控件（当前没有 Git 设置分区）及真窗口修改偏好。

## 2026-11-12 · 历史会话选中态与顺序修复

- 修复列表重建后 active class 丢失：`SessionsPanelView.setSessions` 现在始终按 `activeId` 恢复选中态，当前 id 被删除时才清空。
- 修复双击历史会话置顶：`SessionController` 在 `restoring` 期间不为 Started / HistoryLoaded / finish 上报活动；恢复不会更新时间或改变列表顺序，真实 prompt 活动仍置顶。
- 完整测试 163 项、0 失败、4 跳过；未人工双击专项走查，未提交推送。

## 2026-11-12 · 工具行精简与展开保持

- 工具行只显示标题 + 参数，移除图标、状态点 / 状态文字与耗时；`FStatusRow.compact()` 收起这些列，原型同步删除 `.ti` / `.state` / `.dur`。
- 工具段重建时按「序号 + 标题 + 参数」恢复用户展开的详情；`updateToolSegment` 触发跟底，工具行增加或正文增长时不再停在旧位置。
- 参数回退：location → rawInput 摘要（含 description / prompt）→ 非重复标题 / name，subagent 不再重复标题，Run 不再空白；subagent 运行中行尾显示 12px loader。
- 验证：`running` 离屏图确认 `subagent Review workspace services` + loader、`Run mvn ...`；完整测试 168 项、0 失败、4 跳过。

## 2026-11-12 · 会话区自动跟底修复

- `setItems` 重建后不再把 `vvalue` 置 0；`scrollToBottom()` 等布局完成（`applyCss + layout`）再置底并补一帧，连续 chunk 合并排队。
- 修复 Send / 新消息后停在旧底部、following 被误判为 false 的问题；用户上滚仍暂停跟底并显示 Jump to latest。
- 验证：`long` 场景加 `-Dfablecode.shot.wait=800` 确认显示末尾工具行；完整测试 166 项、0 失败、4 跳过。

## 2026-11-12 · Logs Follow 与错误块简化

- Follow 改为纯手动开关：不再由 `vvalue` 自动关闭，只有再次点击才取消；开启时追加日志在布局后滚底，打开 Logs 页签也补一次滚底。
- Follow 图标位于工具条右侧（计数之后、Clear 之前）；原型同步为手动开关。
- 错误块改为「摘要 → 原生错误正文 → 动作行」，删除技术详情折叠区、Show details / Copy 与通用影响句；`ErrorNotice` 通过 `impactKey + impactArgs` 直接承载脱敏原生错误，原型与 JavaFX 同步。
- 验证：完整测试 166 项、0 失败、4 跳过；`check-i18n.ps1` 通过；`failed` 离屏图与原型图确认简化后的错误块与最新日志跟随。

## 2026-11-12 · 日志原生详情与状态短语

- 失败日志消息本身带 `detail=<原生错误>`：prompt / load / unexpected / start 四条路径统一走 `failureDetail`，落盘与 Logs 抽屉均可见；`LogModelMapper` 展示前补 `LogRedactor`，内存日志不再明文。
- Agent 状态按工具真实状态同步：有 RUNNING 工具显示 `Running command` / `Editing file` / `Reading file`，否则 `Thinking...`；流式文本与单个工具完成不会降级，等待审批 / 取消期间保持原短语。
- 日志行固定时间 / 级别 / 通道列，消息列自动换行、行高随内容增长；时间不再被压成省略号，首次打开滚到最新一条。原型 `.log-line` 与长错误示例同步。
- 验证：完整测试 166 项（新增 `rowsRedactSensitiveValues`）、0 失败、4 跳过；`check-i18n.ps1`、JS `node --check` 通过；`running` 离屏图确认 `Running command · mvn ...`，`failed` 日志图确认长行折行且时间完整。

## 2026-11-12 · Agent 请求失败：原生详情与可重试

- `AcpSessionService.Event.Failed` 增加 `detail`：协议错误带 `code=<n>` 与原生 message，启动 / 传输失败取 cause 消息；`SessionController` 脱敏并限长 2000 字后写入错误块技术详情，摘要仍走 i18n。
- `SessionState.FAILED` 下输入器恢复可编辑，Send 与 Enter 均可重发；提示改为 `Request failed · edit the message and retry`，红色状态点与错误块保留。原型 `failed` 场景同步为 `Prompt request failed` + Open logs。
- 验证：新增 `promptErrorCarriesNativeDetail`；完整测试 165 项、0 失败、4 跳过；`check-i18n.ps1` 与 JS `node --check` 通过。未用真实 Agent 制造错误响应走查。

## 2026-11-12 · 原型同步与按钮焦点移除

- 原型补齐此前只落在 JavaFX 的视觉：`branch-error` 场景与分支条失败摘要、非 Git 仓库隐藏分支条、分支浮层键盘导航（↑/↓、Enter/Space、Esc、搜索框 ↓ 进入列表）、Logs 的 Follow 图标按钮（开启强调色、仅再次点击关闭）与 `<n> lines` 计数、AgentActivity 七态状态文案（`running` / `jump` 场景显示 `Running Edit`，JavaFX 预览同步置 `RUNNING_TOOL`）。
- 按钮类组件取消焦点效果：JavaFX 删除 `.f-button:focused`、`.f-icon-button:focused`、`.f-button-bare:focused/:focus-visible` 的描边，并把按钮级 `-fx-focus-color` 置透明；原型 `button:focus(-visible)` 统一 `outline:none`。输入框、可聚焦行、浮层条目的焦点提示保留。
- 验证：五个改动 JS `node --check` 通过；Edge headless 出 `running` / `branch-error` / `git-norepo` / `failed` 四张 1440×900 图；完整测试 168 项、0 失败、4 跳过；`check-i18n.ps1` 通过。未做真实键盘 Tab / 浅色主题走查。

## 2026-11-12 · 系统提示 error 档与验收入口

- `FSystemNote` 补齐 info / warn / error 三档，`SystemNote` 的 ErrorSeverity.ERROR 映射危险色与 × 标记；分支切换风险 / 失败已接入真实会话提示。
- 修正 `scripts/preview-ui.ps1` 的场景参数解析，新增 `settings-check-ok` / `settings-check-fail` 可直接启动预览。
- i18n、原型 JS、diff 与完整测试均通过；本轮增加日志监听器实时推送、Logs Follow / Clear、AgentActivity 状态；测试 164 项、0 失败、4 跳过。

## 2026-11-12 · 历史会话选中色覆盖 hover 修复

- 补齐最后加载的 `interactions.css` 选中优先规则：`.fx-session-row-active:hover` / pressed / 组合态统一 accent-soft，解决双击期间 hover 色闪现或覆盖选中色。
- 完整测试 163 项、0 失败、4 跳过；未人工鼠标双击走查。

## 2026-11-12 · Git 设置分区

- `SettingsPane` 新增 `PANE_GIT`（Agents / Logging / Git / About）：Automatic refresh、Refresh interval（2–300 秒，关闭自动刷新时输入框禁用）、Allow branch switch during agent tasks（默认关闭）。
- `Workbench.saveGitSettings` 用 `SettingsRuntime.remember(...withGit(...))` 落盘后立即重建刷新定时器；`enabled=false` 只停自动刷新，手动 Refresh 保留。
- `requestBranchSwitch` / `performBranchSwitch` 读取 `git.allowSwitchDuringAgentTask`：默认仍阻止任务运行中切换，开启后确认框承担风险提示。
- 原型新增 `settings-git` 场景与 `05-settings.js` 脏标记 / 保存 / 取消交互；i18n 中英两份同步。
- 验证：完整测试 163 项、0 失败、4 跳过；`settings-git` 1440×900 离屏截图；JS 语法检查通过。未人工在真窗口修改偏好、未覆盖自动刷新关闭后的长时观察。

## 2026-11-12 · D-020 Check command 结果行

- `SettingsPane` 工具栏下方新增 `agentCheckResult`（图标 + 文案，默认 hidden/unmanaged），`checkSelectedCommand` 不再弹窗：命中显示绿色对勾 + `Found at <path>`，未命中显示危险色警示 + `<command> was not found on PATH.`，空命令提示先输入。
- 切换表格选中行立即收起结果，避免对应当前 Agent 的上一轮探测；`settings.css` 新增 `.fx-check-result-*` 四组颜色规则。
- 原型补 `settings-check-ok` / `settings-check-fail` 两个场景（`00-core.js` / `05-settings.js` / 场景按钮），`check_empty` key 中英同步。
- 验证：完整测试 163 项、0 失败、4 跳过；两场景 1440×900 离屏截图；临时 `CheckResultProbe` 10 项通过（结果行显示 / 收起 / 换选中行收起）。未做真实鼠标点击与浅色主题走查。

## 1. 当前状态

**能跑的**（每条都能指出文件）：

| 能力 | 实现 |
|---|---|
| 入口 / 窗口壳 | `App` → `FxApp` → `ui/FxWindow`（EXTENDED + HeaderBar） |
| 标题栏三枚系统按钮 | `ui/titlebar/FTitleBar` + `FTitleBarButton`（18 栅格 1px 方头图形，见 UI_DESIGN §11.1 例外） |
| 工作台骨架 | `ui/shell/Workbench`：双活动栏 44 / 左面板 256 / 右面板 288 / 页签栏 36 / 状态栏 24（活动栏与主窗 / 子窗关闭按钮同宽 44，宽度真源 `-fx-fableui-activity-width`） |
| 面板空态 | `Workbench.panelEmpty`（无目录 / 无会话 / 非 Git 仓库） |
| 会话正文 | `ui/conversation/ConversationView`（消息 / 系统提示 / 错误块 / 审批块 / 工具活动行，限宽 840 + 滚动）；流式追底：用户上滚暂停、未读累计、Jump to latest 回底（`following` / `unread` / `programmaticScroll`） |
| 审批块 | `ui/conversation/ApprovalView`：真实 `ApprovalRequest.options()`，未知选项按原文展示 |
| 输入器 | `ui/shell/SessionPane`：Agent / **模型选择** / 权限档位三个同款芯片、Send / Stop、快捷键提示、状态相关占位文案 |
| 页签 | `ui/shell/Workbench`：会话 / 文件 / 设置共用 `FTabBar`，支持关闭其它 / 关闭全部，最后一个页签关闭后进入空态 |
| 文件页签 | `ui/shell/FilePane`：只读代码、行号、语法着色；路径 / Modified / Copy path 由状态栏承载（`Workbench.updateStatus` + `.fx-status-copy`） |
| 设置页 | `ui/shell/SettingsPane`：Agents / Logging / About，normal / readonly / dirty / invalid / empty |
| 左栏 | `ui/shell/WorkspacePanelView`（文件树 + 分支条）、`SessionsPanelView`（会话列表 / 空态） |
| 右栏 | `ui/shell/GitPanelView`：分支同步计数、Staged / Unstaged / Untracked、clean / norepo、只读说明 |
| 抽屉 | `Workbench` 底部 Activity / Output / Logs，Logs 含级别 / 通道过滤与 Follow / Clear；生产路径 Activity 行按 `toolCallId` 原地刷新，Output 追加脱敏 stderr（上限 2000 行） |
| 预览场景 | `Workbench.SceneSpec` 覆盖原型全部 25 个场景 + 额外 `drawer` |
| 会话服务（阶段 B 第 1 项） | `acp/AcpSessionService`（懒启动 ACP、事件化）+ `ui/shell/SessionController`（JavaFX 线程适配）；
  生产入口支持发送 / 流式追加 / 取消 / 失败态，**预览场景不接生产路径** |
| 权限往返（阶段 B 第 2 项） | `AcpSessionService` 权限处理器 → `Event.PermissionRequested` → 行内审批块 →
  `decidePermission` / `cancelPermission` → `AcpClient` 回传 `selected` / `cancelled`；取消 / 关闭会唤醒等待线程 |
| 工具活动（阶段 B 第 5 项） | `AcpSessionService.Event.ToolUpdated`（`ToolCallState` 已解析字段）+ `ui/shell/ToolCallEntry`
  合并增量；`ConversationView.updateToolSegment` 把文字 / 工具 / 后续文字分成独立消息段，保持真实顺序；
  `Workbench` 的 Activity 行按 ID 就地刷新，Output 接 `Event.AgentStderr`（脱敏、截断） |
| 用户偏好（阶段 B 第 6 项） | `settings/AppSettings` + `SettingsStore`（容错加载、原子写 + `.bak`）+ `SettingsRuntime`
  （启动套用日志、保存后即时生效）；`data/settings.json` 存窗口几何 / 面板抽屉布局 / 上次工作区 / 日志偏好；
  退出保存，预览与截图路径不读不写。标题栏项目菜单（`.project-pop`）可 `Open folder…` 切换工作区，
  切换后关闭旧页签并用新 cwd 重开会话；菜单列出最近 5 个工作区（当前项勾选）。 |
| 真实数据源（阶段 B 第 3 项） | `workspace/WorkspaceService` + `ui/shell/WorkspaceModelMapper` / `LogModelMapper`；
  生产按 `AppPaths.projectRoot()` 后台扫描目录与 git，回填文件树 / 分支条 / Git 面板 / 状态栏；
  Agent 来自 `~/.fablecode/acp/acp.json`（缺失/非法时为空、仅记 WARN，不再回退内置模板），模型来自 ACP `configOptions`，日志来自 `LogSystem.ringBuffer()`；
  会话列表读 `data/sessions.json`（见下一行） |
| 会话索引 | `session/SessionIndex` 读写 `data/sessions.json`（只存 id / 标题 / Agent / cwd / 时间，不存正文）；
  写入时机是 `AcpSessionService` 的 `Started` 与每轮收尾；上限 200 条、损坏回退空表；
  时间为相对格式（`SessionTimeFormat`）。点击历史行优先读 `data/sessions/` 的本地快照并后台 `session/load` 恢复连接；
  快照缺失时才走 ACP 回放；cwd 不同会先切工作区（D-016 已收敛） |
| 设置页读写（阶段 B 第 4 项） | `AcpConfigRepository.save(file, config, expectedModifiedAt)`：校验 → mtime 冲突检测 →
  同目录 `.tmp` + `ATOMIC_MOVE` → 覆盖前写 `.bak`；`SettingsPane` 用 `AgentSaver` 回调，
  冲突弹 Overwrite / Reload / Cancel，目录不可写走只读态；映射在 `ui/shell/AgentCatalog`
  含增删改：设置页持 `AcpConfig` 草稿，`AgentEditDialog` 出 profile，删默认项自动回退。
  **弹窗只有 stdio 组**（见 D-015） |
| Markdown | `conversation/MarkdownRenderer` → `markdown/MarkdownParser`（段落/标题/列表/围栏代码/GFM 管道表格/行内代码/加粗）→ `FMessageTable` |
| 图标 | `ui/icon/LucideIcon`（几何照抄原型 sprite）+ `FIconRegistry` |
| 主题 | `ui/theme/*`（`tokens.css` 唯一来源）+ `ThemePaletteTest` 守卫 |
| ACP / 日志 / i18n / 运行时 | `acp/*`、`logging/*`、`i18n/*`、`runtime/*`（M1 完成，纯 Java 层，未受 UI 重做影响） |

**还不能用的**（按计划顺序：先把 UI 做齐，再接逻辑）：
UI 侧 —— 阶段 A 已完成，剩下的是评审反馈微调；
逻辑侧 —— 阶段 B 第 1 项「会话服务接线」2026-11-09 落地，第 2 项「权限往返」与
第 3 项「真实数据源」2026-11-10 落地（生产入口可用）、第 4 项「设置页读写」2026-11-10 落地、
会话索引 2026-11-10 落地（列表读 `data/sessions.json`，2026-11-11 起点击恢复对话）；
流式追底 / Jump to latest 2026-11-11 落地；工具活动接真实数据 2026-11-11 落地。清单与顺序见 `.agents/TODO.md`。

**验收工具**：
- **离屏渲染（唯一允许的预览方式）**：`java -Dfablecode.preview=<scene> -Dfablecode.shot=target/smoke/x.png ... com.fablecode.App`
  （可加 `-Dfablecode.home=<dir>` 覆盖默认根目录 `~/.fablecode`，优先级最高；`preview-ui.ps1` 用 `target\ui-home` 隔离）
  —— shot 模式**不显示窗口**，直接 `applyCss → layout → snapshot` 后退出（`FxApp.renderOffscreen`）；
  默认 1424×892，可加 `-Dfablecode.shot.size=960x640`；高 DPI 用 `-Dfablecode.shot.scale=1.25`（或 `1.5`）
  按缩放后的像素出图（布局仍是 CSS 像素，变的是栅格密度）。
  **生产态**要等后台工作区扫描回填才看得到真实文件树时，加 `-Dfablecode.shot.wait=1500`——只在 shot 模式生效，
  把出图排到延迟后的 JavaFX 事件里（不能在 UI 线程阻塞等 `Platform.runLater`），默认 0 保持同步出图。
  抓屏只在必须看窗口层（系统按钮 / EXTENDED 装饰）时用。
  —— 直接渲染场景后退出，拿到 CSS 像素，不受窗口叠放 / 最小化 / 吸附干扰。
- 抓屏（仅窗口层需要）：`scripts/shot-window.ps1 -Title FableCode -Out ...`（会被前台窗口遮挡，见 §9）。

## 2. 工程现状

| 路径 | 现状 |
|---|---|
| `pom.xml` | 聚合 POM `io.github.yannexus:fablecode:0.1.0`（`packaging=pom`），模块 `fableui` → `app`（两模块，`fableui-theme` 已于 2026-11-18 删除）；集中管理 `maven.compiler.release=25`、JavaFX **27.0.1**、`jackson-databind`、`junit-jupiter` 与插件版本。**没有 FableUI / Swing 依赖**。 |
| `fableui/` | 可复用 UI 框架，包名 `com.fableui.ui.*`：`FxWindow`、`components`（37 个通用 `F*`）、`theme`、`titlebar`、`layout`、`dialog`、`core`；自带主题资源 `com/fableui/ui/theme/{tokens,typography,base,theme-dark,theme-light}.css`。只能依赖 JavaFX，不得出现任何 `com.fablecode` 引用（`UiFrameworkBoundaryTest` 守）。框架不内置图标集，图标一律由调用方给 `Node`。 |
| `app/` | 应用层，包名 `com.fablecode.*`：入口（`App` / `FxApp`）、`acp`（含 `protocol` / `AcpSessionService`）/ `agent` / `git` / `i18n` / `logging` / `persistence` / `runtime` / `session` / `settings` / `workspace`、`ui.shell` / `ui.conversation`；应用专用组件在 `com.fablecode.ui.components`（`FMessage` / `FMessageBody` / `FCodeBlock` / `FErrorBlock` / `FDrawer` / `FFileTree` / `FIcon` / `FileActions`），图标资源层在 `com.fablecode.ui.icon`；`i18n/messages*.properties`、`com/fablecode/ui/pages/*.css`、`com/fablecode/ui/components/components.css`、`icons/` 都在本模块。应用 jar 输出为 `app/target/fablecode-0.1.0.jar`。 |
| 测试 | 59 个测试类、**272 项 / 4 项跳过**（ACP 实时用例在无 `opencode` CLI 时跳过）；框架测试在 `fableui/src/test`（`FxTestHarness` / `UiFrameworkBoundaryTest` / `CssIntegrityTest` / `ThemePaletteTest` / 组件），应用测试在 `app/src/test`（服务、映射器、页面行为、`AppCssGuardTest`）；样式表加载统一走 `TestStylesheets`。UI 验收仍靠离屏场景图导出 + 像素量取。 |
| `scripts/` | `run-app.ps1`（启动 GUI）、`run-ui.ps1`、`run-cli.ps1`、`preview-ui.ps1`、`shot-window.ps1`、`fx-smoke.ps1`（M1 遗留骨架，需自备 `target/smoke/FxSmoke.java`）、`check-i18n.ps1`（扫 app + fableui）、`package-portable.ps1`。 |
| 版本控制 | 分支 `master`，远端 `origin` = `https://gitee.com/qsyan/FableCode.git`（私有）。`target/`、`.idea/` 不入库；`docs/`、`.mem/` 入库。 |

## 3. 本机环境

- JDK 25（编译目标是它）、Maven 3.9+、系统 git、可选的 `opencode` CLI（`opencode acp --help` 验证）。
- **`mvn` 不在 PATH**，用 `D:/apache-maven/bin/mvn`（HB-010）；本地仓库路径以本机 `conf/settings.xml` 的 `localRepository` 为准。
- 运行 JavaFX 需要 `--enable-native-access=javafx.graphics`，否则控制台刷 restricted-method 警告。

## 4. 平台事实（JavaFX，写代码前必读）

这些是踩过坑之后写下来的，别凭 Swing/CSS 直觉：

1. **多层 `-fx-background-color` 的层序与 CSS 相反**：先声明先画（在底），后面的盖前面（HB-023）。
2. **`border` 属于 insets**：给固定宽度的容器加 1px border 会把内容宽度扣掉 1px（HB-022）。
3. **`layoutBounds` 不含节点自身的 transform**：带 `Scale` 的节点返回给外层，布局量到的尺寸 ≠ 肉眼尺寸（HB-015、HB-025）。
4. **`:pressed` 与 `:hover` 特异性相同**，伪类不计入特异性，按下规则必须写在悬停之后（HB-007）。
5. **`-fx-padding` 不接受 looked-up 值**，其余尺寸属性接受（HB-020）。
6. **子节点绘制在父节点的 background 与 border 之上**：不透明子节点会盖掉父级的 1px 线（HB-026）。
7. **颜色只有 CSS 一个来源**：`tokens.css` 定值、`base.css` 只引用 token；组件里出现 `new Color(...)` 或色值字面量就是缺陷（`ThemePaletteTest` 会拦住）。
   取值必须能在原型 CSS 里找到出处（HB-021 就是整包搬旧主题的反例）。
8. **窗口是 EXTENDED**：`stage.setWidth/Height` 是含边框尺寸，场景比窗口小一圈；标题栏用 JavaFX `HeaderBar`，不自绘。
9. **没有 i18n 框架**：全部文案走 `I18n` / `I18nKeys`（英文资源），组件里不许出现中文字面量。
10. **「祖先伪类 + 后代」选择器不要落在表单控件上**：`.f-field:disabled .f-field-label` 命中子树时，
    JavaFX 会漏掉其中 `TextInputControl` 的皮肤级属性（`-fx-text-fill` / `-fx-prompt-text-fill`），
    深色主题下输入文字变黑、底框却正常；`:disabled` 会向下传播，伪类写到标签自己身上即可（HB-046）。

## 5. 已拍板决策

| 日期 | 决策 | 影响 |
|---|---|---|
| 2026-10-25 | JSON 库选 **Jackson** | 统一 `ObjectMapper`，不再引 Gson |
| 2026-10-25 | 项目版本号 `0.1.0` | 与 `jpackage --app-version` 对齐 |
| 2026-10-26 | **UI 优先、逻辑后置**（ADR-013） | 先 UI 骨架 + 状态，评审过再接真实逻辑 |
| **2026-11-02** | **UI 迁移到 JavaFX 27，删除 Swing/FableUI 全部实现** | 组件前缀仍 `F*`，但**源码在本仓库**（`ui/components`），不要再去 `D:\IdeaProjects\FableUI` 找 |
| 2026-11-02 | **颜色来源改为 `ui/theme/*.css` 的 `-fx-fableui-*` token** | 取代 Swing 期的 `theme/fablecode-theme.css` + `--fc-*`；旧文件已无引用，可删 |
| 2026-11-02 | **标题栏三枚系统按钮不换 Lucide** | 保留 18 栅格 1px 方头图形，原型 sprite 反向对齐 Java（UI_DESIGN §11.1「唯一例外」） |
| 2026-11-02 | **UI 预览/验收必须离屏渲染**（`-Dfablecode.shot`，不显示窗口） | 抓屏只留给必须看真实窗口层的场合（UI_DESIGN §16.5 第 4 步、TODO 顶部规矩） |

## 6. 硬边界（违反即返工）

完整清单见 `.mem/MEMORY.md` 与 `docs/DESIGN.md` §2.1 / §12。最容易踩的五条：

1. **UI 层四不许**：不许解析 JSON-RPC、不许执行 git、不许直接读写 `acp/acp.json`、不许硬编码任何用户可见字符串。
2. **`acp/acp.json` 写入纪律**：启动只读、不写文件；首次运行只创建 `acp/`、`data/`、`data/logs/`、`data/sessions/` 空目录（`ensureAppRoot()`），首次保存才写 `acp.json`；原子写入 + 一份 `.bak`；保存前比 mtime 检测外部修改；不扫描目录。缺失/非法时列表为空、只记 WARN。
3. **日志不阻塞、不泄密**：UI / ACP 读线程零磁盘 IO，统一进有界队列由单 writer 落盘；写入前脱敏；只记 message key 与参数。
4. **Git 受控**：固定参数、禁拼接用户输入、必须超时、不在 UI 线程跑；切分支前检查未提交更改与运行中的任务。
5. **不许虚报进度**：进度表里的 `[x]` 必须能指出实现文件。2026-11-02 就是因为沿用了 Swing 期的勾选，
   把 11 个在 FX 代码里根本不存在的类记成完成（`MessageBlock` / `RichTextView` / `ComposerPanel` / `DrawerPanel` …），
   现已逐条核对更正，见 `.agents/TODO.md` 的「进度核对记录」。

## 7. 下一步执行顺序

见 `.agents/TODO.md`「下一步执行顺序」。**顺序是「UI 先做齐，逻辑后接」**（用户 2026-11-02 定）：

- **阶段 A（已完成，2026-11-06）**：抽屉 → 行内审批块/结果行/工具活动行 → 文件树·会话列表·分支条（预览数据）→
  多页签 → 设置页 → Git 面板内容 → 输入器交互的视觉部分 → 场景全量复现与 UI 验收（1440 场景已逐一离屏核对）。
- **阶段 B（进行中）**：
  - [x] 第 1 项**会话服务接线**（2026-11-09）：`AcpSessionService` + `SessionController`，
    生产入口发送 / 流式追加 / 取消 / 失败态；预览 24 场景逐像素零回归，服务层 3 项单测。
  - [x] 第 2 项**权限往返**（2026-11-10）：`AcpPermissionHandler` → `PermissionRequested` 事件 →
    行内审批块 → `decidePermission` / `cancelPermission` → 协议 `selected` / `cancelled`；
    取消与关闭会唤醒权限线程；服务层 3 项权限单测。
  - [x] 第 3 项**真实数据源**（2026-11-10）：Agent 配置 / 工作区目录 / Git / 分支 / 文件 / 日志
    全部走真实来源，生产用后台线程扫描；预览 24 场景逐像素零回归，新增 15 项服务与映射器单测。
  - [x] 第 4 项**设置页读写**（2026-11-10）：`AcpConfigRepository.save` 原子写 + `.bak` + mtime 冲突检测，
    设置页 Save / Reload / Cancel / 冲突三选一 / 只读降级全部接线；7 项仓库单测 + 6 项目录映射单测。
  - [x] 第 4 项补齐（2026-11-10）：**新增 / 编辑 / 删除**弹窗、工具栏五项全部接线；设置页改持
    `AcpConfig` 草稿，表格是它的投影。弹窗只实现 stdio 组（`AgentProfile` 没有 transport / baseUrl，
    HTTP 组与 Protocol 下拉登记为 D-015）。
  - [x] 会话索引（2026-11-10）：`data/sessions.json` 存 id / 标题 / Agent / cwd / 时间，`Started` 与每轮
    收尾时写入；列表显示相对时间。2026-11-11 起点击历史行用 `session/load` 恢复正文与工具行，并按记录 cwd / Agent 续聊。
  - [x] 流式追底 / Jump to latest（2026-11-11）：`ConversationView` 上滚暂停跟底、未读累计、
    点胶囊回底；原型补 `jump` 场景与 `.btn-jump-latest`；15 项行为探针 + 25 场景离屏出图。
  - [x] 工具活动接真实数据（2026-11-11）：`tool_call` / `tool_call_update` 经 `ToolCallState` 事件进入
    `ToolCallEntry` 增量合并；会话流按「文字 → 工具段 → 文字」分段保持顺序；Activity 抽屉按 ID 原地刷新，
    Output 接脱敏 stderr；`ToolState.CANCELLED` 与 rejected 文案补齐。
  - [x] 用户偏好持久化（2026-11-11）：`data/settings.json` 存窗口几何 / 面板抽屉布局 / 上次工作区 / 日志偏好；
    `SettingsRuntime` 启动套用日志、设置页保存后级别与缓冲即时生效；损坏文件回退默认值；9 项存储单测。
    标题栏项目菜单可 `Open folder…` 切换工作区（关闭旧页签、用新 cwd 重开会话），并列出最近 5 个工作区。

阶段 A 允许用预览数据（`ui/shell/PreviewFixtures`，只在 `-Dfablecode.preview=` 下加载），但不得接到生产路径（`UI_DESIGN.md` §12）。

**原型先行仍是硬规则**：原型里没有的界面或状态，先补 `design/ui-prototype.html`（含 `#场景` 入口），
确认后再写 Java；空态 / 加载态 / 错误态同样算界面。

## 8. 未决问题（需用户确认）

1. **抽屉折叠态**：原型 `.drawer.collapsed{display:none}`（完全隐藏，由状态栏 Activity 打开；Logs 为抽屉内页签）
   vs `UI_DESIGN.md` §16.3「折叠后仅剩 34 的标签条」——两者冲突，尚未定。
2. **`DESIGN.md` §9.2 的 `settings.json` 示例缺 3 个键**：`logging.maxPayloadLogKb`、`maxRollFiles`、`stderrMaxTotalMb`。
3. **`acp/` 目录在 jpackage 产物中的位置**：打包注入 / 手动复制 / 首次保存时创建，需实测后定。
4. **LICENSE 协议选型**：MIT / Apache-2.0 / GPL-3.0。
5. **代码块语法高亮**：文件页签已做基础着色（关键字 / 字符串 / 注释 / 数字）；会话内代码块仍是单色，是否首期补齐待定。

## 9. 风险与坑

- **JDK 版本必须与打包链路一致**：编译、jlink、jpackage 用同一个 JDK 25，混用会 `UnsupportedClassVersionError`。
- **子进程 stdout 只走协议**：任何调试输出混进 stdout 都会破坏 JSON-RPC 流；stderr 必须异步读，否则子进程会挂。
- **OpenCode 免费模型可能临时不可用**：`OpenCodeAcpLiveTest` 的提示词用例受外部服务波动影响，必要时跳过。
- **抓屏不可靠**：窗口被别的程序盖住时会拍到前台窗口；最小化时 `GetWindowRect` 返回 `-32000`；
  也可能拍到被吸附改变的尺寸（实测抓到过 974×1039）。**一律走离屏渲染**（`-Dfablecode.shot`）。
- **`.properties` 编码**：Java 9+ `ResourceBundle` 默认 UTF-8，不要回退到 `Properties.load(InputStream)` 的 ISO-8859-1 路径。
- **`MessageFormat` 单引号要双写**（`It''s`）。
- **`ui/components` 里 45 个组件有一半没被用过**：用之前先确认是否已在别处接线，不要因为「组件存在」就以为功能完成。

## 10. 交接检查清单（下一位接手先跑这五条）

1. `java -version` → 25；`D:/apache-maven/bin/mvn -v`（`mvn` 不在 PATH）。
2. `D:/apache-maven/bin/mvn -o test` → 应为 **102 项通过、4 项跳过**。
3. 跑一次场景导出，确认界面能起来（参数见 §1 的「验收工具」）。
4. 读 `.agents/TODO.md`（现状快照 + 下一步）与 `.mem/MEMORY.md`（硬边界）。
5. 动界面前读 `design/ui-prototype.html` + `docs/UI_DESIGN.md` §16（流程与验收），**不要凭视觉印象改像素**。

## 11. 相关文档与记忆索引

| 文件 | 内容 |
|---|---|
| `docs/UI_DESIGN.md` | 界面规范（结构 / 视觉 / 交互 / 组件 / 验收流程 §16） |
| `design/ui-prototype.html` | 视觉基线原型，`#场景名` 可直接打开 |
| `docs/DESIGN.md` | 服务契约（架构 / ACP / 配置 / 日志 / i18n） |
| `docs/HARD-BUGS.md` | 疑难问题六段式记录（HB-001 ~ HB-026） |
| `.agents/TODO.md` | 现状快照 + 待办顺序 + 进度核对记录 |
| `.agents/RULES.md` | 工程规约 |
| `.mem/MEMORY.md` | 长期事实：技术栈、决策、硬边界 |
| `.mem/YYYY-MM-DD.md` | 逐日流水（历史细节都在这里，本文不复制） |

## 12. 原型偏差登记（UI_DESIGN §16.4）

规则见 `UI_DESIGN.md` §16.4：**一个偏差一行、只增不删**，解决后状态改 `已收敛` 但保留行；
未登记的偏差在评审中按缺陷处理。`允许` 项（≤2 px 盒模型差、字体回退、系统阴影、100–160 ms 动画浮动）不入表。

| 编号 | 位置（模块 / 类） | 原型 | 实现 | 原因 | 影响 | 用户确认 | 状态 |
|---|---|---|---|---|---|---|---|
| D-001 | `pages/settings.css` 表格外框色 | `.agent-table-wrap` 1px `--border-strong` `#3A3D47` | `FTable` 改用 `-fx-fableui-border-strong` | 2026-11-08 表格重做（`FTable` 重写 + `SettingsPane` 迁移） | 外框与列线同色 | 无需确认 | 已收敛 |
| D-002 | `pages/settings.css` 表头底色 | `--raised` `#23252C`（`.agent-table th`） | `.f-table-head` 用 `-fx-fableui-fill` | 同上 | 表头比表体亮一档，层级恢复 | 无需确认 | 已收敛 |
| D-003 | `.f-table-cell-box` 列网格 | 每列右缘 1px `--border-strong` 竖线（末列无） | 每个单元格 `border-right` + 末列 `f-table-cell-last` | 同上；列宽由权重算成像素，天然对齐 | 列边界可见 | 无需确认 | 已收敛 |
| D-004 | `SettingsPane` 列宽 | 拖拽 / 方向键 ±2%（Shift 5%）/ 双击或 Home 复位，默认 24/14/38/12/12%，最小 8% | `FTable` 实现权重列 + 把手（`f-table-resizer`），`weights()` 暴露给测试 | 相邻两列重分配、两列之和恒定；不持久化 | 用户可按内容调列宽 | 无需确认 | 已收敛 |
| D-005 | `.f-table-row:hover` | `rgba(255,255,255,.015)` | 新增 token `-fx-fableui-fill-row-hover` = 1.5% | 表格行与侧栏行（3%）分级 | 悬停轻重与原型一致 | 无需确认 | 已收敛 |
| D-006 | 可点击行按下态 | `:active{background:var(--sunken)}`（`10-interactions.css`） | 新增 `FRows.install(...)` 维护 `:pressed`，`pages/interactions.css` 最后加载写 `.f-row:pressed` | 行不是 ButtonBase，伪类只能手工置位 | 页签 / 树行 / 会话行 / 分支 / 分组头 / 表格行按下有深色反馈 | 无需确认 | 已收敛 |
| D-007 | `tokens.css` 下拉悬停 / 按下 token | `.pop-item` / `.bp-item`：hover `var(--raised)`、active `var(--sunken)` | `fill` / `sunken` | v2.0 面板压到 `--surface` 后的对齐 | 与原型一致 | 无需确认 | 已收敛 |
| D-008 | `tokens.css` 语义浅底与描边 | 基色 + `-text` / `-soft` 12% / `-faint` 6% / `-border` 32%；危险控件 45/65/80% | 新增 `warning-faint` / `danger-faint`，`border` 统一 32%，危险按钮拆到 `danger-control-border*` | v2.6 角色拆分 | 提示块浅底与描边回到原型取值 | 无需确认 | 已收敛 |
| D-009 | `pages/file.css` 语法高亮 | `.tok-*` 独立调色板 `#a9d98a` / `#e8a07a` / `#c6a0ff` / `#707786` / `#d3d6de` | 新增 `-fx-fableui-syntax-*` 五个 token，`.fx-code-*` 只引用它们 | v2.6 明确语法高亮不复用语义色 | 代码着色与原型一致 | 无需确认 | 已收敛 |
| D-010 | 左右内容面板宽度 | 左 256（220–360）/ 右 288（240–400），内缘拖动、键盘 / 双击复位 | `FSidePanel` 改为 min/pref/max 三档 + `Workbench.wrapPanel` 覆盖式 9px 命中带（不占布局）；拖动只改 pref，方向键 ±16（Shift 48）、Home / 双击复位 | 动态上限 = 可用宽 − 另一侧宽 − 320，窄窗先收右再收左 | 可调宽；默认截图零位移 | 无需确认 | 已收敛 |
| D-011 | 辅助抽屉高度 | 200（140–320，且 ≤中央区 35%、消息区 ≥200） | `FDrawer` 改为 140 / 200 / 320 三档 + `Workbench.wrapPaneHost` 下缘命中带；上限 = min(320, 中央区 35%, 中央区−320) | 命中带留在抽屉外侧，避免压住 32px 标签条 | 可上下拉；折叠时命中带一起隐藏 | 无需确认 | 已收敛 |
| D-012 | 状态栏 Logs 入口 | 已删除；日志从 Activity 打开抽屉后切 Logs 页签 | `initStatusBar` 不再创建 Logs 按钮 | v2.7 去重 | 状态栏少一个重复入口 | 无需确认 | 已收敛 |
| D-013 | 设置 → Logging 的 Open log directory | 已删除；路径行保留 Copy path / Open | `buildLogging` 删除工具条 | 同上 | 设置页少一个重复入口 | 无需确认 | 已收敛 |
| D-014 | `FFileTree` 横向滚动 / 键盘导航 | 行 `min-width:max-content`，长文件名横向滚动；↑↓←→ / Home / End / Enter / Space | `FScrollPane` 关 `fitToWidth`、行最小宽取内容宽、行可聚焦并接树键位 | 行容器是 HBox，键盘选择模型需自行维护 | 长文件名可横拖；键盘可遍历与开合 | 无需确认 | 已收敛 |
| D-015 | `AgentEditDialog` 表单范围 | 公共字段 + `transport` 分段，`stdio` 组（command / args / env / protocol）与 `http` 组（baseUrl / model / headers / protocol / auth）两套 | 只实现公共字段 + `stdio` 组；不画 transport 分段、Protocol 下拉、HTTP 组、Test connection | `AgentProfile` 只有 `id / displayName / command / args / enabled / env`，没有 transport / baseUrl / model / protocol / auth 字段——画出来就是点了没作用的假控件 | 本机 CLI 类型的 Agent 可以完整增删改；远程 HTTP Agent 只能手改 `acp.json` | 待确认 | 打开 |
| D-016 | 会话列表点击行为 | 点会话 → 打开 / 聚焦会话页签，「页签关掉后点一下即可恢复」 | 列表读 `data/sessions.json` 的真实历史；点击用 `session/load` 回放正文 / 工具行，并续在同一会话上 | 2026-11-11 已接 `session/load`：先确认 `loadSession` 能力，cwd 不一致时先切工作区 | 历史会话可续聊 | 无需确认 | 已收敛 |
| D-015 | `GitPanelView` 横向滚动 / 文件行反馈 | `.git-scroll` 横向滚动，`.git-file` 无 hover / active | `body` 外包 `FScrollPane(fitToWidth=false)`，文件名不省略；删除 `.fx-git-file:hover` | v2.9 原型取消行反馈 | 长路径可横拖且不再像可点击 | 无需确认 | 已收敛 |
| D-016 | Git 状态色 | v2.11：M=warning-text、A=success-text、D=text-3、U=accent-text | `fx-git-status-{m,a,d,u}` 按此取值 | 上一轮只登记未回改 | U 由灰变强调色、D 由红变中性灰 | 无需确认 | 已收敛 |
| D-017 | `SettingsPane` Agents 页脚横线 | `.settings-foot{margin-top:16px;padding-top:14px;border-top:1px solid var(--border)}`（`08-settings.css:86`） | `buildAgents()` 补 `VBox.setMargin(agentsFoot, Insets(16,0,0,0))`；不能用 `-fx-padding` 顶替 | 2026-11-09 排查：JavaFX 无 `-fx-margin`，`page` 的 `-fx-spacing:0` 让横线紧贴 5 按钮行 | 横线下移 16px，落在按钮行与 Cancel/Save 之间 | 用户截图指出 | 已收敛 |
| D-018 | `SettingsPane` Logging / About 页脚 | 同一条 `.settings-foot` 共享规则（`ui-prototype.html:880` / `:928`） | `buildLogging()` / `buildAbout()` 各补 16px `VBox.setMargin` | 同 D-017，三页同根因；About 是独立 footer，不能写进 `foot()` | 两页横线位置与原型一致 | 无需确认 | 已收敛 |
| D-019 | `SettingsPane` 只读横幅 | `.readonly-banner{margin-top:10px}`（`08-settings.css:26`） | `buildAgents()` 补 `VBox.setMargin(readonlyBanner, Insets(10,0,0,0))` | 同上，仅 `settings-readonly` 态可见 | 横幅与配置行不再贴住 | 无需确认 | 已收敛 |
| D-020 | `SettingsPane` Check command 结果行 | `.check-result`（`ui-prototype.html:787`、`08-settings.css:106-109`）带 `.ok/.fail` 态 | `SettingsPane.agentCheckResult` + `showAgentCheckResult/hideAgentCheckResult`；原型补 `settings-check-ok/fail` 场景，JavaFX 加 `.fx-check-result-*` 样式与 `check_empty` key | 属功能缺失而非样式偏移；结果改为工具栏下方内联行，不再弹窗，切换选中行收起 | 常态隐藏不占布局；点 Check command 后就地显示绿色 / 危险色结果 | 无需确认 | 已收敛 |
| D-021 | 会话输入器 `.composer` | `textarea{background:transparent;padding:11px 12px 2px;font:14px/1.5}` + `.composer:focus-within{border-color:rgba(123,127,246,.55)}`（`04-conversation.css:112-122`） | `.f-text-area-borderless` 覆盖自身 `-fx-control-inner-background` 与内部三层 `.scroll-pane/.viewport/.content` 为透明；内边距改 `11 12 2 12`、字号 14px；`SessionPane` 监听输入框焦点手工置 `:focus-within` | 2026-11-09：`.f-text-area .content` 的 sunken 底色规则特异性高于 borderless 变体，输入区露出 `#121317`，比外壳 `#1C1D22` 暗一档 | 输入框整块回到 surface、聚焦时外框染主色；24 场景差异只落输入器区域 | 用户指出 | 已收敛 |
| D-022 | 会话 Agent 模式浮层 | `.mode-pop .pop-item` 标题 + 选中勾，无条目图标 / 条目描述，保留通用脚注 | 模式名称与状态随 Agent 实际模式更新 | Button + FFlex.row；通用描述能力保留在组件层，模式列表不传描述 | 条目布局与脚注符合确认结果 | 用户已确认 | 已收敛 |

> 2026-11-07 v2.9 说明：D-014 / D-015 都是「原型已支持横向滚动，JavaFX 仍压缩」的同一类差异。
> `FFileTree` 需要把行容器的最小宽度绑到视口（或改用可撑满的 HBox）后再关 `fitToWidth`，
> 否则 hover 背景只覆盖内容宽度；`GitPanelView` 需要把 `body` 包进横向 `ScrollPane`，
> 并同步删掉 `.fx-git-file:hover`。两条都可与 D-010 / D-011 的面板改造一起做。

> 2026-11-07 v2.7 说明：D-010 / D-011 需要把 `Workbench` 的 `HBox` 列改为 `FSplitterPanel`
> （或给 `FSidePanel` 接 `FSplitter` 并改 prefWidth），同时守住 §3.2 的 min/max 与抽屉 35% 上限；
> D-012 / D-013 只是删两个重复入口，回改成本低，可与下一轮一起做。

> 2026-11-07 v2.6 说明：D-008 / D-009 是语义色角色收敛产生的实现侧差异。文字角色已对齐
> （`text-success` `#4CC38A` / `text-danger` `#F0A0A0` / `text-warning` `#E5C07A` 与原型
> `--*-text` 同值），无需回改；浅底与描边需先把 token 拆成 `-faint` / `-border` / 控件描边三档，
> 再统一替换 `base.css` 的提示块与 `.f-button-danger`。

> 2026-11-07 说明：D-001 ~ D-006 都是「原型已改、JavaFX 未回改」的同一根因（表格与行状态），
> 按 §16.4 第 3 条，同类偏差已累计 6 条——下一轮应一次性重做 `SettingsPane` 的表格布局
> （`GridPane` + 列线 + 把手）与行节点基类（`ButtonBase` 或伪类），而不是继续逐条打补丁。
