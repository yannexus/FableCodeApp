# FableCode · 当前任务清单

> 只放**当前可执行动作**；已完成流水不再逐条堆在这里。2026-11 及更早的 150+ 条历史核对记录见
> [archive/TODO-2026-11.md](archive/TODO-2026-11.md)。
>
> 状态：`[ ]` 待办 · `[~]` 进行中 · `[x]` 已完成。`[x]` 必须能指出实现文件或测试。
> 构建环境：Maven `D:\apache-maven\bin\mvn.cmd`，JDK 25 `D:\jdk-25`，Git `D:\Git\cmd\git.exe`。
>
> Git 基础操作盘点与补齐路线见 [docs/GIT_PLAN.md](../docs/GIT_PLAN.md)（2026-12-17）。

## 2026-12-31 — Agent 浮层勾选显示在 ACP 标记前（工作区未提交）

- [x] `PopoverItem` 内容列顺序改为图标、标题/描述、勾选、快捷键；Agent 浮层当前项显示为 `✓ ACP`，ACP 仍贴右对齐。
- [x] `docs/UI_DESIGN.md` 同步子节点顺序；`SessionPaneAgentTest` 增加勾选位于 ACP 之前的断言。
- [x] 验证：`SessionPaneAgentTest`、`PopoverItemDescriptionTest`、`FPopoverActiveItemTest` 通过；真机截图未做。

## 2026-12-30 — 分支比较右侧改为单页统一 diff（工作区未提交）

- [x] `BranchComparePane` 移除并排视图与 Split / Unified 切换，右侧始终使用 `DiffLinesView` 单页统一 diff（保留变更块导航、搜索高亮、忽略空白、更多上下文、任意 ref、文件菜单等全部能力）。
- [x] 删除 `SideBySideDiff` / `SideBySideDiffView` 及其测试、`UI_GIT_COMPARE_VIEW_SPLIT` / `UNIFIED` 文案、`fx-sbs-*` / `fx-compare-mode` 样式；`BranchComparePaneTest` 按单页行数与高亮行号更新。
- [x] 验证：`BranchComparePaneTest` 14 项、`I18nTest`、`AppCssGuardTest`、`WorkbenchGitGraphTest` 通过；`branch-compare` 预览截图确认单页 diff 排版。

## 2026-12-30 — 分支比较左栏交互修复（工作区未提交）

- [x] 左栏改为 `StackPane(sideScroll, sideHandle)`：4px 拖拽手柄贴面板右缘（`H_RESIZE` 光标、常态 1px 边框线、hover / 聚焦 / 拖动点亮、支持方向键与双击复位），滚动条贴右边框不再留空白带；手柄只压住 6px 滑块外侧 2px，余 4px 仍可拖滚动条。
- [x] 左栏开启横向滚动：`sideScroll.bothDirections().fitToWidth(false)`，`side` 内容按自然宽与视口宽取大值；文件路径与提交主题改单行不折行，超宽时出现横向滚动条并随 `hvalue` 滚动。
- [x] `FSplitter` 构造时设置节点光标（`H_RESIZE` / `V_RESIZE`），hover 即可显示调整宽度光标。
- [x] 测试：`BranchComparePaneTest.sidebarHandleTouchesEdgeAndSupportsHorizontalScroll` 覆盖手柄贴边 / 光标 / 拖拽、纵向滚动条贴边、横向滚动条与滚动位移；`FSplitterCursorTest` 补齐 hover 光标断言。
- [x] 修复拖拽不生效：按下后在场景级挂 `MOUSE_DRAGGED` / `MOUSE_RELEASED` 过滤器（松手 / 失焦清理），拖拽目标离开 4px 手柄仍持续改宽；去掉仅判断 `isPrimaryButtonDown` 的跳过条件；`sideWrap` 的 minWidth 与 prefWidth 同步为当前目标宽度，避免中央区被两侧面板压窄时 HBox 把侧栏缩回 200px 导致拖宽看不出变化。测试补拖拽目标变化、松手清理与窄中央区变宽断言。
- [x] 验证：全量 app + fableui 测试 1482 项通过（14 skipped）；`branch-compare` 离屏预览截图确认横向滚动条与贴边手柄；`BranchComparePaneTest`（含拖拽目标变化）通过；真机走查待做。

## 2026-12-30 — 分支比较页签第三阶段功能增强（工作区未提交）

- [x] 任意 ref 比较：`GitBranchOperations.compareBranches` 改为 `isValidRef` + `rev-parse --verify` 校验，支持本地分支 / 标签 / 提交 hash / HEAD；`BranchComparePane` 点击基准 / 目标标签弹出 `FPopover` ref 选择器（搜索 + 分支 / 标签 / 提交分组 + 当前项勾选），选中另一侧自动交换；`WorkbenchFileTabs` 注入分支、标签与最近 40 条提交列表。
- [x] diff 选项与视图模式：`GitReadOperations.readBranchDiff` 新增 `-w` 与 `--unified=N` 重载；顶部新增 Split / Unified 分段切换（复用 `DiffLinesView` 并补齐变更导航）、忽略空白与更多上下文开关；切模式不重读网络，切选项带参数重载当前文件。
- [x] 文件操作与搜索：diff 头新增复制路径按钮与搜索框（回车逐处定位、当前行高亮、无结果提示）；文件行右键菜单支持复制路径、打开 base / target 版本文件页签、打开本地工作区文件、与 target 分支比较本地工作区 diff；数据层新增 `readFileAtRef` / `readDiffAgainstRef` 与 `RefFileContent`。
- [x] 测试：`GitM5Test` 新增 tag / commit ref 比较、忽略空白与上下文行数、按 ref 读文件与工作区 diff；`BranchComparePaneTest` 新增 ref 选择与浮层、刷新参数、统一模式、搜索高亮、文件右键菜单与预览端到端，共 12 项；`DiffLinesView` 补齐变更导航 / 搜索高亮。
- [x] 验证：全量 app + fableui 测试 1480 项通过（14 skipped）；`scripts/check-i18n.ps1` 与 `branch-compare` 离屏预览截图通过；真机走查未做。

## 2026-12-30 — 分支比较页签第二阶段视觉与可读性打磨（工作区未提交）

- [x] 行内差异：`SideBySideDiff.inlineDiff` 按词 / 标点 / 单个 CJK 字符切分，先裁公共前后缀再 LCS，合并相邻同类型片段；`SideBySideDiffView` 修改行改为 `TextFlow` span 渲染，删除侧变化片段用危险色、新增侧用成功色，列宽测量仍用纯文本避免字重变化。
- [x] 侧栏与版式：顶部摘要拆为 ahead / behind 两个徽章；侧栏三组（两侧独有提交、变更文件）支持点击折叠并在刷新 / 交换后保持折叠状态；`FSplitter` 替换固定边框实现 200–440px 可拖拽侧栏宽度；hunk / note 文本使用占位色，分组头增加悬停反馈与旋转折叠箭头。
- [x] 测试：`SideBySideDiffTest` 新增行内差异（词级替换、纯插入、中文、相同文本）；`SideBySideDiffViewTest` 新增行内 span 着色断言与 TextFlow 跨段拖选复制断言（行号不入复制文本）；`BranchComparePaneTest` 新增徽章、分组折叠持久化与侧栏宽度边界用例。
- [x] 验证：全量 app + fableui 测试 1471 项通过（14 skipped）；`scripts/check-i18n.ps1`、`branch-compare` 离屏预览截图通过；长行自动换行未做（保留横向滚动与切文件复位）。
- [ ] 真机走查（行内差异颜色可读性、分组折叠、分隔条拖拽手感、窄窗口侧栏宽度）。

## 2026-12-30 — 分支比较页签第一阶段交互完善（工作区未提交）

- [x] 文件数据模型：`GitBranchCompare.changedFiles` 升级为 `ChangedFile(path, status, additions, deletions)`，`GitBranchOperations.compareBranches` 改用 `git diff --name-status -M` + `--numstat -M` 并复用 `GitOperationsBase.parseFileChanges`。
- [x] 加载与文件列表：`BranchComparePane` 增加请求序号竞态保护、切换文件滚动复位、加载 / 空 / 二进制 / 截断 / 失败内容区状态；侧栏文件行显示状态徽标与增删行数、分组计数，切换文件后自动滚入侧栏视口。
- [x] 顶部工具条与导航：分支标签、交换 base/target、刷新重载；`SideBySideDiff.changeStarts` + `SideBySideDiffView` 上一处 / 下一处差异跳转与位置计数（按钮按边界禁用）。
- [x] 提交入口：侧栏独有提交行可点击打开 `CommitDetailPane` 提交详情页签并支持短 hash 复制，详情内双击文件复用 `WorkbenchFileTabs.openCommitDiffTab(hash, path)` 提交内 diff 页签。
- [x] 样式 / i18n / 测试：`file.css` 更新 `fx-compare-*` 并新增 `fx-commit-detail-*`，`typography.css` 登记 `fx-compare-commit-hash`；新增 9 个 compare 文案键（两套 bundle + `I18nKeys`）；新增 `BranchComparePaneTest` 5 项、`SideBySideDiffTest` 变更块用例、`SideBySideDiffViewTest` 导航用例、`GitM5Test` 状态 / 行数用例。
- [x] 验证：全量 app + fableui 测试 1466 项通过（14 skipped）；`scripts/check-i18n.ps1` 通过；`branch-compare` 预览截图确认侧栏与右侧工具条排版。
- [ ] 真机走查（交换 / 刷新、上一处 / 下一处定位、提交详情页签、窄窗口长路径换行）。

## 2026-12-30 — Compare branches 改为主区域并排 diff 页签（`bb0cb83` 已提交）

- [x] 纯逻辑与数据层：新增 `SideBySideDiff`（unified diff 行按删除 / 新增配对对齐，多出一侧留空，hunk / 说明行横跨两列）；`GitReadOperations.readBranchDiff` / `GitService` / `WorkspaceService` 读取 `git diff base target -- path`。
- [x] UI：`BranchComparePane`（顶部分支摘要、左侧两侧独有提交与变更文件列表、右侧路径头 + 并排 diff）、`SideBySideDiffView`（固定行高虚拟化、行号 / 双列 / 分隔线、选区与复制）；`WorkbenchFileTabs.openBranchCompareTab("compare:base:target")`、`WorkbenchGitActions.requestCompareBranch` 由弹窗改为打开页签，移除旧弹窗辅助方法。
- [x] 样式 / i18n / 测试：`file.css` 增加 `fx-compare-*` / `fx-sbs-*`；新增 `ui.git.compare.tab` / `loading`，修正 `ui.git.compare.behind` 占位符 `{1}`→`{0}`；新增 `SideBySideDiffTest`、`SideBySideDiffViewTest`、`GitM5Test.readBranchDiffReadsSingleFileBetweenBranches`，更新 `WorkbenchGitDeleteDialogTest` 假宿主；预览新增 `branch-compare` 场景（`scripts/preview-ui.ps1`）。
- [x] 验证：定向测试通过，`scripts/check-i18n.ps1` 通过；离屏预览 `target\smoke\branch-compare.png` 确认双栏对齐与侧栏列表。
- [ ] 真机走查（分支菜单 Compare branches 打开页签、文件切换、滚动 / 选区复制、长行横向滚动）。

## 2026-12-30 — 文件树新建文件 / 文件夹（工作区未提交）

- [x] 数据层：`WorkspaceFileOps.create(root, targetDir, name, directory)`（校验目标目录与 `isValidName`，同名 `NAME_TAKEN` 不覆盖，分别 `Files.createFile` / `Files.createDirectory`）；`WorkspaceService.createPath` 委托并记日志、清目录缓存。
- [x] 菜单：`FFileTree` 新增 `setOnNewFile` / `setOnNewFolder`；行右键标题下固定 `New File…` / `New Folder…`（目录行=newTarget 该目录、文件行=父目录），空白处右键始终提供两项，有剪贴板时再加 `Paste`；`WorkspacePanelView` 回调接线。
- [x] 对话框：`Workbench.createWorkspaceEntry` 实时校验名称（空名 / 非法名禁用确认并提示），后台落盘，失败 error 通知，成功静默刷新、展开目标目录并选中新条目；新增 i18n 键（两份 bundle + `I18nKeys`）。
- [x] 测试：`WorkspaceFileOpsTest` 新建 / 冲突 / 服务委托；`FFileTreeInteractionTest` 各入口目标目录并更新空白菜单项数；`WorkbenchWorkspacePasteTest.createFileAndFolderEndToEnd`；`WorkspaceFileOpsTest`、`FFileTreeInteractionTest`、`FFileTreeCompactTest`、`WorkbenchWorkspacePasteTest`、`WorkspacePanelTest`、`I18nTest` 通过；`scripts/check-i18n.ps1` 通过。
- [ ] 真机走查（右键新建文件 / 文件夹、空白处根目录、重名错误提示、空目录显示与选中）。

## 2026-12-30 — 控制台复制快捷键不再把按键输入进终端（工作区未提交）

- [x] `TerminalCanvas` 复制识别扩展为 `Ctrl+Shift+C`、有选区 `Ctrl(+Alt/Shift)+C` / `Alt+C`、`Ctrl+Insert`、macOS `Cmd+C`；粘贴支持 `Ctrl+Shift+V`、`Ctrl+V`、`Cmd+V`、`Shift+Insert`。
- [x] 所有已在 `KEY_PRESSED` 消费的按键（快捷键、特殊键、Ctrl / Alt 控制字符）记录按键码，在抬起前吞掉一次或多次补发的 `KEY_TYPED`（`KEY_RELEASED` / 失焦 / 下一次其它按键清理），防止控制字符 / 字符漏进 PTY。
- [x] 有选区时 `Ctrl(+Shift/Alt)+R` 按复制处理，不再发送 `0x12`（`^R`）；无选区时 `Ctrl+R` 保持终端历史反向搜索；`Ctrl+Alt+字母` 直接吞掉，避免 PowerShell 将 `ESC+控制字符` 显示为字面量 `^Q` / `^R`。
- [x] 测试：`TerminalCanvasTest.copyShortcutsDoNotLeakKeysToTerminal` 覆盖复制快捷键不写字节、补发多次 typed 被吞、选区 Ctrl+R 复制、无选区 Ctrl+R 仍发 `0x12`、`Ctrl+Alt+Q/R` 零字节与 `Ctrl+Alt+C` 复制；`TerminalCanvasTest`、`TerminalConsoleViewTest`、`TerminalKeyEncoderTest` 通过。
- [ ] 真机走查（Windows ConPTY 下选区复制与 Ctrl+R / Ctrl+Alt 行为）。

## 2026-12-30 — 字体设置合并为单正文字体 + 中文微软雅黑回退（`a2ddbec` 已提交）

- [x] `AppSettings.Fonts` 简化为 `bodyFamily / bodySize / smoothing`，删除 mono 字段与旧 mono 常量；旧 `settings.json` 的 `monoFamily` / `monoSize` 忽略；`EditorFont` 继承正文族（含回退）。
- [x] `SessionFontStyles` 全部会话文本选择器统一使用正文字体族与字号，删除 MONO_SELECTORS；`FontCatalog.supportsCjk` + `SessionFontStyles.resolvedFamily` 对不含中文字形的字体族整体回退 `Microsoft YaHei`（无微软雅黑回退系统默认）；`EditorFontStyles` 空族名继承带同样回退的正文族。
- [x] Appearance 页删除 Code font / Code size 控件及四组 i18n 键；`FontCatalog` 列表仍保留 `JetBrains Mono` 供拉丁偏好选择（缺中文时自动回退微软雅黑）。
- [x] 回退上一版 CJK 拆段：删除 `CjkRuns`，`FMessageBody` / `FMessageTable` 行内代码恢复单个 `Text`，`components.css` 移除 `.f-message-inline-code-cjk` 与行内代码独立字号；`INLINE_CODE_LIFT` 改为 0，行内代码与正文共用基线。
- [x] 测试：`FontCatalogTest`（含 `nonCjkBodyFontFallsBackToMicrosoftYaHei`、`summaryActivityAndInlineCodeShareSingleBodyFont`）、`AppSettingsFontsTest`、`SettingsStoreTest`、`SettingsPagesTest`、`FilePaneTest`、`InlineCodeVerticalAlignTest`、`FMessageBodyListTest`、`FMessageTableTest`、`ConversationActivityTest`、`CssIntegrityTest`、`I18nTest` 通过。
- [ ] 真机走查（Appearance 页精简、会话正文 / 代码块 / 行内代码 / 状态行字体一致性、缺中文字体时回退微软雅黑）；全量测试未复跑。

## 2026-12-30 — SessionView 选区小间隙桥接（`58dfe7b` 已提交）

- [x] `FTextSelection` 新增可选 `bridgeGaps(maxGap)`：同一个宿主 Path 内，相邻选区带垂直间隙 ≤ 阈值且水平范围有交叠时补桥接矩形；桥接上下边界吸附设备像素并与原带重叠 1px，默认关闭。
- [x] `ConversationView` 选区启用 `bridgeGaps(12)`，桥接同一消息正文内段落 / 列表项 / 标题之间的窄空白；超过阈值的间距、水平错开的带和跨消息间距不桥接。
- [x] 测试：`FTextSelectionTest` 新增 `bridgesSmallVerticalGapBetweenOverlappingBands`、`doesNotBridgeLargeGapOrDisjointBands`、`conversationSelectionBridgesParagraphGaps`；`FTextSelectionTest` 26 项通过。
- [ ] 真机走查（SessionView 跨段落 / 列表 / 标题拖选观感）；全量测试未复跑。

## 2026-12-29 — 代码 / diff 多行选区带断裂修复（`1f6dd22` 已提交）

- [x] `FTextSelection` 新增 `bandRows(rowHeight, originY)`：固定行高视图按整行高度铺选区带，上下边界吸附设备像素网格，相邻选中行共用像素边界。
- [x] `CodeLinesView` / `DiffLinesView` 布局时按行高启用整行选区带；会话正文其余选区保持原样。
- [x] 新增 `FilePaneTest.multiLineSelectionBandsTouchWithoutVerticalGap`、`DiffPaneTest.multiLineSelectionBandsTouchWithoutVerticalGap`，更新选区带高度断言；`FilePaneTest`（26）、`DiffPaneTest`（12）通过。

## 2026-12-29 — 审查 04b95a1 P2/P3 修复（工作区未提交）

- [x] P2：确认 TextFlow 子 span 的 `translateY` 不参与选区带映射，无高低台阶；新增 `FilePaneTest.selectionBandStaysUniformWithOpticallyShiftedSpans` 锁定选区带顶/底一致并覆盖平移后的括号。
- [x] P2：`ToolGroupViewTest.thinkingViewportHeightMatchesExactThreeTextLines` 改用独立探针 Label 测行高，不再直接改写视口 Label 文本。
- [x] P3：`docs/HANDOFF.md` 基线更新到 `04b95a1`，§2.125 / §2.126 标已提交，删除重复旧 §2.124 并保留浮动浮层版本；本文件与 `.mem/2026-12-29.md` 同步提交状态。
- [ ] 真机走查；全量测试未复跑。

## 2026-12-29 — 思考视口整三行高度修复（`04b95a1` 已提交）

- [x] 思考滚动到位后顶部露出上一行下沿的根因：`reservedSummaryHeight` 预留 +2px，视口高度因此比三行字高多 2px。
- [x] `ToolGroupView.syncThinkingGeometry` 将思考行 / 视口高度固定为 `min(内容高度, summaryLineHeight × 3)`，底部目标偏移对齐行边界。
- [x] 新增 `ToolGroupViewTest.thinkingViewportHeightMatchesExactThreeTextLines`；`ToolGroupViewTest`、`ToolGroupMotionTest`、`ToolSummaryTest`、`ConversationActivityTest` 通过。

## 2026-12-29 — 文件页签代码行光学垂直居中修复（`04b95a1` 已提交）

- [x] `CodeLinesView` 增加 VISUAL bounds 探针，按当前字体测量主字体（`H`/`x` 中点）、中文、emoji 与数字行号的光学中心；布局后把 `TextFlow` 和行号分别平移到行高视觉中心，不再只居中字体度量盒。
- [x] CJK / 全角与 emoji / 杂项符号拆成独立 `Text` span 并按各自墨迹中心施加 `translateY` 修正；括号类高符号 `()[]{}` 单独对齐小写 x-height 墨迹中心；字体 / 字号 / 行高变化后重算并重绑行。
- [x] 新增 `FilePaneTest.rowOpticalCentersAlignTextFallbackGlyphsAndLineNumber`；`FilePaneTest`（24）、`LineNumberColumnTest`（2）、`DiffPaneTest`（11）、`I18nTest` 通过；`scripts/check-i18n.ps1` 通过。
- [ ] 真机走查（不同字体 / 缩放比例下代码、中文、emoji、行号观感）；全量测试未复跑。

## 2026-12-29 — 会话列表浮动搜索与键盘导航（`bc62724` 已提交）

- [x] 搜索浮层：`SessionsPanelView` 头部搜索按钮绑定 `FPopover` 浮动筛选浮层（单行搜索框 + 清空按钮），不参与列表布局、不遮挡列表高度；修复原 `StackPane` 中 `FFlex` 被拉满宿主高度导致盖住搜索结果的问题。
- [x] 过滤：标题 / Agent 名大小写不敏感子串匹配，含归档分组；首次输入自动展开归档、清空恢复搜索前展开态，归档计数只统计匹配行；无匹配显示 `No sessions match`，`hasSessions()` 仍按完整源列表判断。
- [x] 交互：点外部 / Esc 收起浮层但保留过滤并高亮头部搜索按钮，清空按钮清空过滤；列表聚焦后 ↑ / ↓ / Home / End 移动高亮并滚动可见，Enter 打开，Delete 删除确认，Esc 清多选；搜索框内 ↓ / ↑ / Enter 操作匹配行。
- [x] 文案与样式：新增 `ui.session.search*` 四键（两份 bundle）及 `.fx-session-search-panel` / `.fx-session-search-tool.filter-active` 等样式。
- [x] 测试：`SessionSearchTest`（4 项）、`SessionMultiSelectTest`（3）、`WorkbenchActivityBarTest`（9）、`WorkbenchSessionTabRestoreTest`（5）共 21 项通过；`scripts/check-i18n.ps1` 通过。
- [ ] 真机走查（搜索浮层位置与高度、过滤结果可见性、键盘导航、空态切换）；全量测试未复跑。

## 2026-12-29 — Agent 活动显示优化（方案 A，`912c77d` 已提交）

- [x] 底部活动行：运行工具显示 `动作 + 当前目标`（长目标保留尾部、上限 80 字符），`Waiting...` → `Preparing...`；行尾经过时间标签每秒刷新（`12s` / `1m 05s` / `1h 02m`），隐藏 / 离场停表，更新不重置扫光、不触发跟底。
- [x] 分项行：失败 / 取消状态词（`Failed` / `Cancelled`），命令 / 子代理或 ≥1 秒操作显示耗时，编辑 `+N -N` 优先；行尾元信息右对齐分组；`sameRow` 比较耗时。
- [x] 审查修复：当前工具与总行统一为“最后一个运行中工具”（纯排队显示 `Queued <目标>...`，等待审批带目标）；重新显示活动行时立即刷新耗时；长命令目标保留头部、路径保留尾部。
- [x] 定向回归：`ToolGroupViewTest`（10）、`ConversationActivityTest`（23）、`SessionActivityPhaseTest`（5）、`SessionSubagentStatusTest`（2）、`SessionChromeStatusTest`（2）、`I18nTest` 通过；`i18n` 检查通过。
- [x] 思考滚动稳定性：移除 4000 字符截头窗口、当前推理段保留完整文本，追加时不再每帧重排换行起点；滑动追加起点不早于当前偏移，消除先下跳再上滚；`ToolGroupViewTest.longThinkingKeepsFullTextAndScrollsMonotonically` 覆盖。
- [x] 思考流式性能（3+4）：`normalizeThinking` 单趟扫描、相同文本跳过刷新；按钮 / 无障碍文本改 300 字符短预览；`syncThinkingGeometry` 尺寸未变不重复 `requestLayout`；动画改固定速度连续追底（去掉 90ms / 520ms 限幅）。
- [ ] 真机走查（运行中底部目标 / 计时、等待审批、失败取消分项、长目标省略、长思考快速追加不抖动）；全量测试未复跑。

## 2026-12-29 — 审查 P1–P4 修复（`277717c` 已提交未推送）

- [x] **P1 滑动窗口滚动**：`ToolThinkingViewport` 识别缓冲截头后的滑动窗口（旧后缀 / 新前缀重叠提取新增片段），按新增片段高度计算滚动距离，超过 4000 字符后仍保持向上滚动动画；测试 `ToolGroupViewTest.slidingThinkingWindowStillAnimatesScroll`。
- [x] **P2 总行统一预留高度**：所有状态统一预留 3 行高度，普通活动摘要仍只显示单行并由省略号截断，思考态使用 3 行滚动视口，状态切换不再引起贴底跟随整页跳动；更新 `ToolGroupViewTest` 与 `docs/UI_DESIGN.md`。
- [x] **P3 文档状态同步**：`docs/HANDOFF.md` 基线更新到 `e1c3344` / 领先 5 个提交，§2.119 / §2.121 标为已提交，新增 §2.122；`.agents/TODO.md`、`.mem/2026-12-29.md` 同步。
- [x] **P4 小修**：思考原文保留段落换行；`ToolSummary.activeText` 截断避免切开代理对；`ToolGroupView` 类与高度注释同步。
- [x] 定向回归：`ToolGroupViewTest`（9）、`ToolGroupMotionTest`（5）、`ToolSummaryTest`（8）、`ConversationActivityTest`（22）、`ConversationToolSegmentTest`（3）、`I18nTest` 通过；`scripts/check-i18n.ps1` 通过。
- [x] 已提交 `277717c`（本地未推送）；全量测试、真机走查仍需进行。

## 2026-12-29 — 总行单行 / 思考滚动调整（`e1c3344` 已提交未推送；高度策略由上一节修订）

- [x] `ToolGroupView` 思考态改为固定 3 行 `ToolThinkingViewport` 滚动视口：追加文本平滑向上滚动到底部锚点，替换 / 尺寸变化对齐，清空 / 隐藏 / 离开场景停止动画。
- [x] 普通 Agent 活动总行固定单行：折叠换行与连续空白，超长省略；思考态之外不再多行显示。
- [x] `ToolSummary.normalizeTarget` 折叠目标换行 / 制表符；`components.css` 注释同步（高度仍由 Java 管理）。
- [x] 定向回归：`ToolGroupViewTest`、`ToolGroupMotionTest`、`ToolSummaryTest`、`ConversationActivityTest`、`SessionToolMergeTest`、`SessionActivityPhaseTest` 及 conversation 包共 116 项通过（0 失败 / 0 跳过）。
- [x] 已提交 `e1c3344`（本地未推送）；全量测试、真机走查仍未做。

## 2026-12-29 — 大型壳类拆分（`b3e25b5` 已提交未推送，待验收）

- [x] Git 层：`GitService` 拆为门面 + `GitOperationsBase` + 六个操作助手；`WorkbenchGitActions` 拆为门面 + `WorkbenchGitSupport` + 六个动作助手，公共与包内静态钩子保持委托。
- [x] `Workbench` 会话页签 / 列表索引 / 后台会话 / 重命名删除归档恢复移到 `WorkbenchSessions`；`AcpSessionService` / `ConversationView` / `SessionController` 按职责拆出单职责助手并保留旧入口委托。
- [x] `SessionPane` 拆出 `SessionQuoteStrip`（引用卡片与 Markdown 编解码）与 `SessionQueuePanel`（待发队列面板），保留公共方法与 CSS 节点结构。
- [x] 定向回归通过：Git / ACP / conversation / Workbench / SessionController / SessionPane 等 621 项，0 失败 / 6 跳过。
- [x] 文档同步：`docs/DESIGN.md`、`docs/HANDOFF.md`（§1、§2.120、§3）、`.mem/2026-12-29.md`、`.agents/TODO.md`。
- [ ] 全量测试、真机走查；等待用户确认后提交（不提前 commit / push）。

## 2026-12-29 — 审查 P1–P5 修复（`ab3b907` 已提交未推送）

- [x] P1 恢复页签兜底：`Workbench.showFileTab` 在无任何选中页签时兜底选中恢复的文件页签；测试 `WorkbenchSessionTabRestoreTest.startupWithOnlyFileTabsSelectsFallbackFileTab`。
- [x] P2 总行高度单一来源：移除 `.f-tool-summary` 三个高度声明，`ToolGroupView` 仅在字体 / 内边距导致预留高度变化时写 `min/pref/max`，不再逐帧设置内联样式；测试 `ToolGroupViewTest`。
- [x] 总行固定预留 3 行高度：任何状态（思考 / 工具 / 完成）统一预留，始终允许换行并裁切，状态切换与多行内容均不改变总行高度；测试 `ToolGroupViewTest.reservedSummaryHeightStaysFixedForMultilineToolContent`、`ConversationActivityTest`。
- [x] P3 批量删除取消保留选区：`SessionsPanelView.setOnDeleteMany` 返回布尔值，`Workbench` 在确认回调里 `clearMultiSelection()`；测试 `SessionMultiSelectTest.asyncDeleteKeepsSelectionUntilCallerClears`。
- [x] P4 旧长文件名快照路径：`SessionTranscriptStore.snapshotPath` 复用 `existingFile`；测试 `SessionTranscriptStoreTest.snapshotPathPrefersExistingLegacyFileUntilMigration`。
- [x] P5 文档同步：`docs/UI_DESIGN.md` 清理残留统计说明并补高度单一来源；同步 `docs/HANDOFF.md`、`.mem/2026-12-28.md`、`.mem/2026-12-29.md`。
- [ ] 真机验收 12-27–29 改动：会话列表 Ctrl / Shift 多选与批量删除（取消保留选区）、总行所有状态统一预留 3 行高度时贴底持续刷新 / 状态切换不抖动、思考超过 4000 字符仍滚动、普通活动摘要单行、恢复页签兜底与不抢占、旧长名快照复制路径。
- [ ] 真机验收用户消息 / Agent 显示名实时刷新与回合耗时、内存优化后长会话恢复与滚动、gzip 快照与旧长名迁移。

## 2026-12-24 — 文档基线同步与真机验收待办

- [x] 文档同步：`docs/HANDOFF.md`（§1 基线、§2.112–§2.114、§3–§5）、`docs/DESIGN.md`（§8.2 / §9.2 / §10）、`docs/UI_DESIGN.md`（§1 / §3.4 / §5.2 / §9.4 / §10）、`.mem/MEMORY.md`、`.mem/DOC-REVISIONS.md`、`.mem/2026-12-23.md`、`.mem/2026-12-24.md`。
- [x] 定向回归：fableui 7 + app 114 = 121 项 / 0 失败 / 0 错误 / 0 跳过（未复跑全量）。
- [ ] 真机验收日志系统新能力（§2.114）：日志抽屉行数跟随 `uiBufferLines`、状态后缀丢弃数 / 降级提示、JSONL 兜底、第三方 JUL 桥接、运行期清理不删活动文件、写入失败退避恢复、启动 / 退出日志。
- [ ] 真机验收文本编辑与保存（§2.112）：光标定位 / 折行 / IME、粘贴、撤销重做、`Ctrl/Cmd+S` 编码 / BOM / 换行保留、`*` 标记、未保存时不重载、保存失败保持脏状态；确认是否接受「关闭脏页签无确认」与「保存失败无通知」。
- [ ] 真机验收文件编辑器字体与输入框光标（§2.112）：100% / 125% / 150% 下行高 / 行号列宽 / 长行横滚；编辑器字体保存后即时生效；输入框光标连续输入与 IME 不漂移。
- [ ] 真机验收文件树紧凑目录链（§2.113）：折叠 / 展开、选中上移、右键 / 拖拽 / 剪贴板 / 重命名 / 删除作用对象、懒加载自动展开。
- [ ] 真机验收设置页精简与延迟创建（§2.113）：首开速度、切分区状态保留、Appearance 无预览后的可用性、页脚无说明后的排版。
- [ ] 分支去向：`log` 分支（含 `gitui` / `edit` 合并）验证后合入并推送 `master`（当前 `master` 落后 13 个提交）。

## 2026-12-17 — Git Rebase / 分支比较 / 忽略规则（GIT_PLAN M5）

- [x] 设计：`docs/DESIGN.md` §8.1.1 新增 8g；`docs/UI_DESIGN.md` 提交行菜单 / 分支比较 / 筛选条 / Reflog / hunk 操作说明更新。
- [x] 数据层：`MergeState.Operation` 增加 `REBASE` 并检测 rebase-merge / rebase-apply；`rebase`（校验本地分支或提交、要求 clean / 非 detached / 无进行中操作）、`compareBranches`（ahead / behind、两侧提交、两分支差异文件）、`createBranchAt`、`checkoutCommit`（detached）、`currentBranch`、`addToGitignore`（根锚定去重追加）、`readGitignore`、`saveGitignore`；Continue / Skip / Abort 支持 Rebase 分发；`WorkspaceService` 透传。
- [x] 界面层：提交行菜单增加 Copy short hash / Create branch here… / Checkout this commit (detached)…；分支行右键增加 Compare with current branch…；Git 面板横幅支持 REBASE 标题与 Continue / Skip / Abort；未跟踪文件右键增加 Add to .gitignore；更多菜单增加 Reflog… 与 Edit .gitignore…；Detached HEAD 时分支摘要显示提示；`WorkbenchGitActions` 新增对应对话框与后台流程；`Workbench` 接线。
- [x] 测试：新增 `GitM5Test` 7 项（rebase 成功 / 冲突 Continue / Skip / Abort / 脏与非法目标、分支比较、提交建分支 / detached 检出、gitignore 追加与保存）；更新 `GitGraphPaneTest`、`GitPanelMergeBannerTest`、`BranchSwitcherGroupsTest`、`WorkbenchGitChromeTest`、`WorkbenchGitActionsKeyedFailureTest`；全量测试通过（见 M6 小节）。
- [ ] 真机验收（与 M4 一起）：提交行菜单、分支比较对话框、Rebase 横幅、Detached HEAD 提示、.gitignore 对话框。

## 2026-12-17 — Git 提交图搜索 / Reflog / hunk 级操作（GIT_PLAN M6）

- [x] 设计：`docs/DESIGN.md` §8.1.1 新增 8h；`docs/UI_DESIGN.md` 补充筛选条、Reflog、diff hunk 右键菜单。
- [x] 数据层：`readHistory(directory, limit, pathFilter)` 按路径重读（拒绝绝对路径 / `..`）；`readReflog` 解析最近 100 条；`readHunks` 按单文件 staged / unstaged diff 拆 hunk；`performHunkAction` 用临时 patch + `git apply --cached|--reverse` 支持 Stage / Unstage / Discard；`WorkspaceService` 透传。
- [x] 界面层：`GitGraphPane` 顶部搜索框（主题 / 作者 / hash 客户端过滤）与路径过滤框（回车重读）；`WorkbenchGitActions.requestReflog` 弹窗支持在记录上创建分支或 Reset；`DiffLinesView` / `DiffPane` 行右键提供 Stage hunk / Unstage hunk / Discard hunk…（Discard danger 确认，仅工作区 diff 启用）；`Workbench` 接线。
- [x] 测试：新增 `GitM6Test` 3 项（路径过滤历史 / Reflog / 两个 hunk 分别 Stage / Unstage / Discard 且只影响目标 hunk）；`GitGraphPaneTest` 新增搜索过滤与路径过滤通知测试；i18n 中英 1042/1042 键集合一致无重复；全量 `mvn -o test` 通过（FableUI 127 + App 1065 = 1192 run / 0 fail / 0 error / 14 skipped）。
- [ ] 真机验收：搜索 / 路径过滤在窄面板下的布局、Reflog 对话框长列表、diff hunk 右键菜单与确认框、操作后 diff 页签刷新。

## 2026-12-17 — Git 历史救援：Revert / Cherry-pick / Reset（GIT_PLAN M4）

- [x] 设计先行：`docs/DESIGN.md` §8.1.1 新增第 8f 条；`docs/UI_DESIGN.md` §8.1 合并横幅泛化为 MERGE / REVERT / CHERRY_PICK 通用进行中横幅（Cherry-pick 增加 Skip），§8.4 提交行右键菜单新增 Cherry-pick / Revert / Reset；`.mem/DOC-REVISIONS.md` 记录。
- [x] 数据层：`GitService.MergeState` 增加 `Operation`（NONE / MERGE / REVERT / CHERRY_PICK）并识别 `MERGE_HEAD` / `REVERT_HEAD` / `CHERRY_PICK_HEAD`；新增 `revertCommit`、`cherryPick`（多提交按传入旧→新）、`resetTo`（仅 soft / mixed / hard）、`continueOperation`、`skipOperation`，`abortMerge` 按操作类型分发；提交 hash 经 `resolveCommitHash` 校验防 ref 注入；`WorkspaceService` 透传。
- [x] 界面层：`GitPanelView` 按操作类型切换横幅标题 / Continue / Abort 文案，Cherry-pick 显示 Skip（冲突时禁用）；`GraphLinesView` 支持 Ctrl / Cmd 多选并按旧→新收集 Cherry-pick 目标，提交行菜单新增 Cherry-pick / Revert… / Reset…；`GitGraphPane` / `WorkbenchModel.GitSnapshot`（保留兼容构造）同步。
- [x] 接线：`WorkbenchGitActions` 新增 `requestCherryPick` / `requestRevert` / `requestReset`（三模式说明，Hard danger 确认并列出会被丢弃的未提交已跟踪文件）/ `requestSkipOperation` / `performHistoryWrite`；`performMergeAction` 泛化 Continue / Skip / Abort 成功文案；`Workbench` 注册提交行回调与 Skip 回调。
- [x] 测试：新增 `GitHistoryRescueTest` 10 项（revert 成功 / 冲突 Continue 与 Abort / 拒绝脏工作区与非法 hash；cherry-pick 单 / 多提交顺序 / 冲突 Continue 与 Skip / Abort 与操作锁；reset 三模式对 HEAD / 暂存区 / 工作区影响与 hard 保留未跟踪文件；非法 mode / hash；MERGE 兼容）；`GitGraphPaneTest` 29 项（菜单扩为 5 项并覆盖回调、Ctrl 多选旧→新顺序）；`GitPanelMergeBannerTest` 9 项（REVERT / CHERRY 文案、Skip 显隐与禁用、旧 9 参兼容）；`WorkbenchGitActionsKeyedFailureTest` 7 项。
- [x] 文案与回归：中英资源 977/977 键集合一致且无重复，`I18nKeys` 常量均有对应条目（`check-i18n.ps1` 仅命中既有 `Workbench.java:3556` 硬编码预览文本）；全量 `mvn -o test` 通过（FableUI 127 + App 1052 = 1179 run / 0 fail / 0 error / 14 skipped）。
- [ ] 真机验收：提交行右键菜单与 Ctrl 多选；Revert / Cherry-pick / Reset 对话框；Hard 风险文件列表；MERGE / REVERT / CHERRY_PICK 三类横幅与 Skip 在窄面板 + 100% / 125% / 150% 缩放下的排布。

## 2026-12-17 — Git 远端 / upstream 与提交身份（GIT_PLAN M3）

- [x] 设计先行：`docs/DESIGN.md` §8.1.1 第 8 / 8e 条与非目标列表同步；`docs/UI_DESIGN.md` §8.1 增加头部 More 菜单与远端对话框，Settings > Git 增加 Commit identity 区；`.mem/DOC-REVISIONS.md` 记录。
- [x] 数据层：新增 `GitRemote` / `GitIdentity` 记录；`GitService` 提供 `listRemoteDetails` / `addRemote` / `setRemoteUrl` / `renameRemote` / `removeRemote`、`fetchRemote` / `pullFrom` / `pushTo`（`setUpstream` 与只走 `--force-with-lease` 的强推）/ `setUpstream`、`readIdentity` / `saveIdentity`（Global / Local，空白清除）；`WorkspaceService` 全量透传并暴露 `isRepository`。
- [x] 界面与接线：`Workbench` Git 头部新增 More 工具按钮与菜单（Manage remotes… / Fetch from… / Pull from… / Push to… / Force push with lease… / Set upstream…）；`WorkbenchGitActions` 新增远端管理列表与 Add / Edit URL / Rename / Remove（danger）、指定远端同步 / upstream 对话框与后台任务，失败映射专用 key；`SettingsGitPage` 增加 Commit identity 区（生效值、Global / Local 字段、非仓库禁用 Local、保存回调），`SettingsPane` / `Workbench` 接入读写与保存。
- [x] 测试：`GitRemoteConfigTest` 7 项（远端 CRUD / 校验、fetch / pull / push 指定远端、upstream、stale lease 拒绝强推、Local 身份读写与清除）；`WorkbenchGitChromeTest` 17 项（新增 More 菜单用例并更新工具数）、`SettingsPagesTest` 9 项（身份区回填 / 保存 / 禁用）、`WorkbenchGitActionsKeyedFailureTest` 6 项（远端 / upstream key 映射）。
- [x] 文案与回归：`I18nKeys` 与中英资源 915/915 键一致（`check-i18n.ps1` 仅命中既有 `Workbench.java:3552` 预览硬编码）；全量 `mvn -o test` 1037 run / 0 fail / 0 error / 14 skipped 通过。
- [ ] 真机验收：More 菜单在窄面板下不溢出；Manage remotes 增删改查与 danger 确认；指定远端 Fetch / Pull / Push、Set upstream 与 Force push with lease 的真实仓库流程；Settings > Git 身份区保存 Global / Local、Local 在非仓库时禁用。

## 2026-12-17 — Git Stash 与 Tag（GIT_PLAN M2）

- [x] 设计先行：更新 `docs/DESIGN.md` §8.1.1 第 8 / 8d 条与非目标列表，`docs/UI_DESIGN.md` §8.1–§8.4 同步，`.mem/DOC-REVISIONS.md` 记录理由与权衡。
- [x] 数据层：`GitStash` / `GitTag` 记录与 `GitStatus` 附带列表；`GitService` 新增 `stashPush` / `listStashes` / `stashApply` / `stashPop` / `stashDrop` 与 `listTags` / `createTag` / `deleteTag` / `pushTag` / `deleteRemoteTag`；`WorkspaceService` 全量透传；stash 引用只接受 `stash@{N}`，tag 名与远端名严格校验。
- [x] 界面层：`GitPanelView` 增加 Stashes / Tags 分组（行菜单 + 更多按钮）与提交区 `Stash changes…` 入口；`BranchSwitcherView` 与 `GraphLinesView` / `GitGraphPane` 增加 `Create tag…`；分支切换确认框脏工作区新增 `Stash & switch`；`LucideIcon.TAG` 与 `panels.css` 样式。
- [x] 接线：`WorkbenchGitActions` 新增 `requestStash` / `performStashApply` / `performStashPop` / `requestStashDrop` / `requestCreateTag` / `requestDeleteTag` / `requestPushTag` / `requestDeleteRemoteTag` 与 `performCheckout(..., stashFirst)`；`Workbench` 注册全部回调；`gitKeyedFailure` 覆盖 stash / tag key。
- [x] 测试：`GitStashTest` 11 项、`GitTagTest` 12 项、`GitPanelStashTagTest` 4 项、`BranchSwitcherGroupsTest` 6 项、`WorkbenchGitActionsKeyedFailureTest` 5 项、`GitGraphPaneTest` 28 项；全量 `mvn -o test` 1027 run / 0 fail / 0 error / 14 skipped 通过。
- [x] 文案：新增中英 stash / tag / 状态栏任务 key，两份资源文件与 `I18nKeys` 一致。
- [ ] 真机验收：Stashes / Tags 分组与行尾更多按钮在窄面板与 125% / 150% 缩放下不溢出；真实仓库里保存 / Apply / Pop / Drop 后列表与选中保持；「Stash & switch」完整流程；提交行 / 分支行创建轻量 / 附注 tag，推送与删除远端 tag 的确认框与远端选择。

## 2026-12-17 — Git 暂存区与提交增强（GIT_PLAN M1）

- [x] 设计先行：更新 `docs/DESIGN.md` §8.1.1 第 8a 条与首期非目标列表，`.mem/DOC-REVISIONS.md` 记录理由与权衡。
- [x] 数据层：`GitService` 新增 `stage` / `stageAll` / `unstage` / `unstageAll` / `amend` / `undoLastCommit` / `lastCommitMessage`；`commit` 改为只提交暂存区，提交前检查空信息 / 冲突 / 暂存区为空 / 身份 / `diff --cached --check` 空白错误；`SyncResult` 增加 `messageKey`（两参构造兼容旧调用）。无 HEAD 时取消暂存回退 `git rm --cached`，根提交撤销用 `update-ref -d HEAD`；冲突文件在服务侧一律排除出 Stage / Unstage。
- [x] 界面层：`GitPanelView` 文件右键菜单增加 Stage / Unstage（多选带计数），分组标题增加 Stage all / Unstage all（冲突行不提供也不收集）；提交信息改多行 `FTextArea`（Ctrl/Cmd+Enter 提交），标题行增加更多菜单（Amend last commit… / Undo last commit…），下方提示「Only staged changes are committed」。
- [x] 接线：`WorkbenchGitActions` 新增 `performStage` / `performUnstage` / `requestAmendLastCommit`（预填最近提交信息 + 可选并入暂存改动的确认式编辑窗）/ `requestUndoLastCommit`（确认后 soft 回退）；`performGitOperation("commit")` 前置拦截空暂存 / 冲突并映射专用失败提示；`Workbench` 注册新回调。
- [x] 测试：`GitStageCommitTest` 23 项（暂存 / 取消暂存 / 冲突排除 / 越界路径 / 只提交暂存区 / 多行信息 / 控制字符 / 空白 / 冲突 / 身份 / Amend / 撤销含根提交 / 最近提交信息）；`GitPanelSelectionTest` 增加菜单、分组动作、提交菜单与多行信息 5 项；`WorkbenchGitChromeTest` 提交区测试改多行输入框；`WorkbenchGitActionsKeyedFailureTest` 4 项。
- [x] 文案：新增 40 余条中英 key（`messages.properties` / `messages_en.properties` 一致，`I18nKeys` 无遗漏）。
- [ ] 真机验收：面板拖窄 / 125% / 150% 下多行提交框、提交区更多菜单与分组动作按钮的排布；真实仓库里 Stage / Unstage / Amend / Undo 的刷新与选中保持。

## 2026-12-14 — JavaFX 首帧露白 = JDK-8392595（只登记，等 27.0.2）

- [x] 定性：JDK-8392595「Window with dark background flashes white when opened」，Affects `jfx27`、
  Fix Version `jfx28 b11`，回填单 **JDK-8393421 → jfx27.0.2**；修法是「第一条 `WM_PAINT` 之前由
  toolkit 擦一次背景」。与 HB-003 是同一件事（详见 HB-003「根因已被上游确认并修掉」段）。
- [x] 本项目实证（JDK 25.0.4.1，`%TEMP%\flashprobe` 探针）：27.0.1 亮度 `55→89→152→192→255` 后
  才是首帧 `101014`，白阶段 30~70ms、区域像素 100% 纯白，4 跑 3 复现；28-ea+12 从桌面 221 单调降到
  深色，无白阶段，5 跑 0 复现。420×300 小窗同样复现 → 主窗与每个 `FxDialog` 都在命中面。
- [x] 版本核对：Central 上 27.x 只有 `27.0.1` / `27.0.1.1`（后者是 Java4Shell CVE 的安全重建），
  **没有 27.0.2**；`latest` 为 `28-ea+12`。
- [x] 决策（用户选 B）：不改代码、不做应用侧兜底，只登记根因与出路线索，等上游发布后升级。
- [ ] 跟进：`javafx.version` 出 **27.0.2** 后升级，用同一探针复测主窗与 `FxDialog` 首帧无白，
  再跑全量 `mvn -o test`；若 27.0.2 长期不出，再评估「用 28-ea 验证 + 等 28 GA」这条线。
- [ ] （可选，已被否决过一轮）EXTENDED 下 `opacity=0` → 首帧后显形是否真能消白：需要一次可信采样
  （窗口矩形内、且桌面底色不能是白的），未做。

## 2026-12-15 — 会话整理 / 客户端代读 / 代码块着色

- [x] 会话整理：`SessionRecord` 加 `customTitle` / `archived`（七参构造兼容旧调用），`SessionIndex` 加 `rename` / `setArchived` / `delete`；`touched()` 不再覆盖手工标题；重命名不顶列表顺序。
- [x] 列表 UI：会话行右键菜单四到五项（Copy path / Rename / Archive|Unarchive / Delete），复用 `FPopover`；归档行收进底部 `Archived · N` 分组，默认折叠、点分组头展开，行文字压暗。
- [x] 删除闭环：确认框（DANGER + 垃圾桶图标）→ 先关页签（关闭会回写快照）→ 后台删索引与快照 → 重建列表；不动附件（内容寻址、可能共用）。
- [x] 文案 11 条（中英同步）+ `LucideIcon.ARCHIVE`；测试 `SessionIndexTest` +5、`SessionTranscriptStoreTest` +1、`SessionContextMenuTest` 重写 3 项。
- [x] 客户端 `fs/read_text_file`：`AcpFileReader`（只读、`toRealPath` 后限会话 cwd、4 MB、拒二进制、支持 line/limit），`AcpClient` 声明 `fs.readTextFile=true`、按 `session/new|load` 登记 cwd、专用线程执行；越界 / 非法统一 `-32602`。
- [x] 附件联动：doubao 不再整体禁用文件引用，改为 `requiresCwdOnlyFileReferences()`，工作区外文件在 `addPaths` 阶段就拒绝并说明（`ui.file.cwd_only`）。
- [x] 测试：`AcpFileReaderTest` 8、`AcpFileReadFlowTest` 4（含 initialize 能力断言），`AcpInitializeResultTest` 改为「可发文件 + 限工作目录」。
- [x] 代码块着色：`SyntaxHighlighter`（注释 / 字符串 / 关键字 / 数字，按围栏语言档，未知语言不猜注释），`FCodeBlock` 正文改 `TextFlow`，短块同步、>8 KB 走 120ms 节流；颜色取 `-fx-fableui-syntax-*`。
- [x] 测试：`SyntaxHighlighterTest` 7、`FCodeBlockTest` 3，`FTextSelectionTest` 两处取正文节点改为 `TextFlow` 首个子节点后仍全绿。
- [x] 全量 `mvn -o test`：**fableui 121 + app 783（合计 904）/ 0 失败 / 0 错误 / 6 跳过**；离屏 `standard` 场景核对代码块着色。
- [ ] 真机验收：右键菜单在真实会话列表上的位置与键盘可达、归档分组展开后的滚动、重命名后下一轮不被提示词覆盖、删除运行中会话时的页签关闭。
- [ ] 真机验收：doubao 会话里发工作区内文件能读、工作区外文件在添加阶段被拦；OpenCode 不受影响。

## 2026-12-14 — 附件能力按 Agent 收紧（doubao 提前说明）

- [x] 探针复现：`doubao --acp` 的 `promptCapabilities` 为空（图片 `-32602 Unsupported prompt content: image`）；`file:` URI 必须落在会话 cwd 内；附件内容要客户端 `fs/read_text_file` 代读（未实现 → `-32602 File references on this host require client fs/read_text_file support.`）。
- [x] `AcpInitializeResult.supportsFileReferences()`（doubao 判 false）+ `AcpSessionService` 透出 + `SessionController` 在 `Started` / `Models` 回填。
- [x] `SessionPane`：回形针禁用 + 原因 tooltip、拖拽层改说明且不接收 COPY、`addPaths` 整批拒绝并提示；图片与文件都不可用时不再降级成文件引用。
- [x] 兜底：`promptFailureKey` 把三种附件 `-32602` 措辞映射成可读摘要，原文留在 native detail。
- [x] 文案 5 条（中英同步）；测试 `AcpInitializeResultTest` 3 + `SessionPaneAttachmentSupportTest` 1；全量 fableui 121 + app 752 = 873 / 0 失败 / 5 跳过；`check-i18n` 通过。
- [ ] 真机验收：doubao 会话里回形针不再置灰；工作区外文件由 `ui.file.cwd_only` 拦在添加阶段（2026-12-15 起文件引用已放开，见上节）。

## 2026-12-14 — Git 提交图布局放宽（行留白 + 时间列独立 + 头部去重）

- [x] 列表：行高 34→38、图形列留白 10→12、图形与文字间距 8→10、行右留白 10→12、胶囊间距 4→5 / 最大宽 96；主题 12.5→13px。
- [x] 时间列（方案 B）：从第二行的胶囊旁边独立到行尾，垂直居中、最小宽 34、右对齐、10.5px placeholder 色；本年 `MM-dd`、跨年 `yy-MM-dd`，完整 `yyyy-MM-dd HH:mm` 挂自己的 tooltip（`Label.setTooltip`，JavaFX 27 下 `Tooltip.install` 不写 Control 的该属性）。
- [x] 胶囊自适应：隐藏 `Text` 探针（`.fx-graph-measure-chip`）实测量宽，按「视口宽 − 图形列 − 时间列 − 两侧留白」贪心放，放不下折 `+N` 并预留 `+N` 位；视口宽变化（>0.5）时重建可见行。
- [x] 列表不做横向滚动：`fitToWidth(true).verticalOnly()` + 主题单行省略（全文进行 tooltip）——时间列钉右缘与列表横滚互斥（横滚会压字，不钉住则整列时间被推出视口，两条都截图验证过）。
- [x] 详情：内边距放宽到 12/14/16/14，文件名与父目录不省略、`+N/-N` 靠弹性留白右对齐；内容宽 `min(1400, max(视口宽, 最宽文件行))`，长路径出横向条；正文 `maxWidth` 绑视口宽，仍在视口内折行。
- [x] 技术点：测宽探针必须随行节点留在 `children` 里，否则被 `setAll` 挤出场景图、字体取不到。
- [x] 头部去重：详情正文不再自带头部行（删返回 / 短 hash `Label` / 复制与 `onBack`、`hashText()`），返回与复制统一上移到面板头部——`leading` = `back` + 摘要，`copy` 进右侧工具组排在刷新前，`setDetailMode` 切显示 / 隐藏，两个态共用一条头部。
- [x] 测试：`GitGraphPaneTest` 21（新增「返回与复制只在详情态出现在头部」；断言从 `hashText()` 换成 `statusText()` + `.fx-graph-detail-hash` 不存在）、`WorkbenchGitGraphTest` 2（断言 `.fx-graph-detail-back` 可见）；全量 fableui 121 + app 748 = 869 / 0 失败 / 0 错误 / 5 跳过；`check-i18n` 通过。
- [x] 预览：重出 `target\smoke\git-graph.png`、`git-graph-detail.png` 并裁头部核对（左端返回箭头 + 短 hash、右端复制 + 刷新）。
- [ ] 真机验收：240 / 288 / 400 三档下主题省略的长度是否可接受（时间列占掉 44px）；浅色主题与 125% / 150% 缩放下时间列对齐。
- [x] 已提交并 push（2026-12-14）：`GraphLinesView` / `GitGraphPane` / `CommitDetailView` / `Workbench` / `file.css` / `typography.css` / `GitGraphPaneTest` / `WorkbenchGitGraphTest` + 文档。

## 2026-12-14 — JavaFX 崩溃：独立复现包（Oracle 索要）

- [x] 机制核准（并纠正过一版错误说法）：`PrismFontFactory.createFont` 恒传 `wantComp=true`，复合字体是常态 → `renderShape` 在 CJK / emoji / 控制符出现时反复进入，**进不进去不是差别**；真正的条件是内部某个 run `glyphCount > 0` 且 `glyphOffsets == NULL`。
- [x] 产出 `docs/javafx-repro/`：`Repro.java`（按 `FStatusRow.detail(String)` 原样搭节点 + CSS 字体 + `prefHeight` 查询；`--matrix` / `--session` / `--file`，渲染前落 `current-case.txt` + `repro.log`，`--start` 二分）、`run-repro.ps1`（定位 JDK 与 JavaFX jar、编译、退出码非 0 打印最后用例）、`README.md`、`oracle-reply.md`（英文回信草稿）。
- [x] 本机验证：矩阵 110 例 + 真实会话 2776 条唯一字符串全部通过、无崩溃（JDK 25.0.4.1 / JavaFX 27.0.1）。
- [x] 独立 GUI 复现器结论（HB-105）：带界面、真实 `Stage` + `AnimationTimer`、内置字体与 GC 压力，
  50–60 秒 0 崩溃；同机成品 3/3 必崩（pc RVA `0x7518`、`reading 0x0`）→ 改「在成品上抓」（`a546bd7`）。
- [ ] 到崩溃那台机器（i5-13600KF / Win11 26100 / JDK 25 GA）跑 `run-repro.ps1`，抓出肇事字符串，补进 bug 报告。
- [ ] 可选：给 `javafx_font.dll` 打 NULL 判空补丁，用同一语料验证崩溃消失。

## 2026-12-14 — Git 提交图 P2（提交详情 + 提交内 diff）

- [x] 形态：面板改两态（不分栏）——双击 / Enter 进 `CommitDetailView`（整块替换列表），返回 / Esc 回列表并恢复原选中行与提交数摘要；刷新一律回列表。
- [x] 数据：`GitService.readCommitDetail` = `show -s --format=%B` + `show --format= --name-status -M` + `show --format= --numstat -M`；`--name-status` 与 `--numstat` 不能合并（后者被覆盖），分两次跑再按下标对齐；重命名取新路径、二进制按 -1、文件数上限 400。
- [x] 安全：hash 过 `[0-9a-fA-F]{4,40}` 白名单再进 argv。
- [x] 提交内 diff：`readCommitDiff` 跑 `show --format= <hash> -- <path>`，复用二进制 / 40 万字符截断（`toDiffResult`）。
- [x] 页签：`commit:<hash>:<path>`，标题「文件名 · 短hash」；不登记 `diffPanes`（提交不可变）；`DiffPane.setEmptyMessage` 换掉「工作区没有改动」。
- [x] 交互：行右键「Copy full hash」、详情头部复制按钮 + 全 hash tooltip、变更文件行双击开 diff、0 行数不显示。
- [x] 样式：`pages/file.css` 的 `.fx-graph-detail-*`（状态字母复用 `.fx-git-status-*`）；hash / 计数进 `typography.css` 等宽栈。
- [x] 测试：`CommitDetailTest` 8、`GitGraphPaneTest` +5、`WorkbenchGitGraphTest` +1；全量 fableui 121 + app 740 = 861 / 0 失败 / 0 错误 / 5 跳过；`check-i18n` 通过。
- [x] 预览：`git-graph-detail` 场景 + `PreviewFixtures.commitDetail`；`target\smoke\git-graph-detail.png`。
- [x] 已提交（2026-12-14，与 §2.62 复现包同一提交）并 push。
- [ ] 真机验收（P2）：提交正文多行 / 超长主题折行、240 与 400 两档宽度、重命名与二进制行、`commit:` diff 页签与 Esc 返回。
- [ ] P3：搜索与路径过滤、`--all` 之外的 ref 选择、图形列横向滚动、详情里文件级键盘导航。

## 2026-12-14 — 提交图接入 5 秒轮询（静默刷新）

- [x] 接线：`refreshWorkspace(manual)` 里 `if (manual) reloadGraph()` 改成 `reloadGraph(manual)`；面板没开时 `reloadGraph` 第一行就返回，不开面板不多跑命令。
- [x] 静默模式：不写「加载中」；正在看提交详情时不刷（不把人拽回列表）；内容没变直接 return。
- [x] 去重：新增 `Workbench.sameHistory(a, b)`，比状态 / 截断 / 错误文案 / 逐条 hash。
- [x] 选中行：`GitGraphPane.setHistory(snapshot, keepSelection)`；静默刷新按 hash 找回选中行并 `scrollTo`，提交消失才退回第一行；手动刷新仍回第一行。
- [x] 并发：`graphLoading` 门禁，上一拍没读完跳过这一拍（手动也走同一道门）。
- [x] 测试：`GitGraphPaneTest` +1、`WorkbenchGitGraphTest` +1；全量 fableui 121 + app 754 = 875 / 0 失败 / 0 错误 / 5 跳过；`check-i18n` 通过。
- [ ] 真机验收：提交一条后 5 秒内图自己多一行且选中行不跳；详情态不被打断；大仓库轮询耗时；面板收起后不再跑 `git log`。
- [x] 已提交（2026-12-14），尚未 push。

## 2026-12-14 — Git 提交图 P1（右栏独立面板）

- [x] 落点：右活动栏第二项（`Commit history`），与 Git 变更面板同级切换（`Workbench.showRightPanel` + `syncRightBarSelection`）；同一项再点收起，点另一项换内容。中途否决「中心页签」方案。
- [x] 数据：`GitService.readHistory` 跑 `git -c core.quotePath=false log --all --date-order -n 300 -z --pretty=format:…`（字段 `0x1F`、记录 `0x00`、超时 10s）；`GitHistory.parse` 容错 BOM / 尾 NUL / 脏记录 / `grafted` 伪参考；refs 分 HEAD / LOCAL / REMOTE / TAG。
- [x] 状态：非仓库 → `NO_REPO`，「还没有任何提交」→ 空 `OK`，其余 → `ERROR`；`truncated` 按取满上限判断，摘要显示 `300+ commits`。
- [x] 布局：`CommitGraph.layout` 纯函数，不解析 ASCII 图——行顶泳道快照、分支尖端最右开新泳道并取空闲色、第一个父提交原位继承、其余父提交右开、窗口外或已画的父提交跳过；跨泳道 S 形三次曲线，合并提交空心环；行内 y 归一化为 0 / 0.5 / 1。
- [x] 面板：`GraphLinesView` 行高 38 两行式（主题 + 胶囊/日期；§2.64 从 34 放宽），288 宽不放作者列（进 tooltip），胶囊按可用宽度折 `+N`（§2.64 起自适应），图形列 `24 + 泳道数 × 12`，只物化视口 ±4 行，方向键 / Home / End / 翻页导航。
- [x] 刷新：手动刷新 / 切工作区 / 切到面板才读历史，5 秒轮询不跑 `git log`（**已改**：轮询也刷，走静默模式，见 2026-12-14「提交图接入 5 秒轮询」）；回调校验面板仍打开、根目录未换、仍是图面板；失败保留旧图并提示「旧数据」。
- [x] 样式：`tokens.css` 新增 `-fx-fableui-graph-1..8`（别名到已有语义 / 语法色，不新增色相）；`pages/file.css` 的行 / 胶囊 / 泳道 / 节点 / 曲线（曲线在泳道规则之后关 `fill`）。
- [x] 测试：`GitHistoryTest` 7、`CommitGraphTest` 9、`GitGraphPaneTest` 8、`WorkbenchGitGraphTest` 1；全量 fableui 121 + app 726 = 847 / 0 失败 / 0 错误 / 5 跳过；`check-i18n` 通过。
- [x] 预览：`PreviewFixtures.gitHistory()` + `PreviewScene.graph` + `Workbench` 的 `git-graph` 场景 + `preview-ui.ps1` 白名单；`target\smoke\git-graph.png`（13 条提交 / 3 泳道 / 4 次合并）。
- [x] 顺手修：`scripts/_jvm-quiet.ps1` 的 `java -version` 探测与 `preview-ui.ps1` 的 mvn / java 调用在 `Stop` 语义下把 stderr 当终止错误（探测恒失败、脚本不出图），改局部 `Continue`。
- [x] 已提交（2026-12-14，24 files）并 push（`2002733`，与 `origin/master` 同步）。
- [ ] 真机验收：多分支仓库泳道连贯性、右栏 240 / 288 / 400 三档宽度、刷新与切工作区时机、浅色主题与 125% / 150% 缩放。
- [x] P2（待确认）已落地：提交详情 / 提交内 diff / 右键复制 hash（见上节）；搜索与路径过滤、ref 选择留到 P3。

## 2026-12-14 — 文件 / diff 页签横向滚动

- [x] 策略：`FilePane` / `DiffPane` 从 `verticalOnly().fitToWidth(true)` 改为 `bothDirections().fitToWidth(false)`；`FScrollPane` 新增 `bothDirections()`（横纵都 `AS_NEEDED`）。
- [x] 内容宽：`CodeLinesView` / `DiffLinesView` 新增 `computePrefWidth` = `max(行号列 + 最宽一行, 视口宽)`；宽出视口出横条，窄于视口仍撑满。
- [x] 测量：新增 `LineWidths`（按显示列宽挑 8 个候选行，再用真实字体精确量），候选下标在装载内容时算一次，不逐行测量。
- [x] 时机：测量放在 `computePrefWidth` 而不是 `layoutChildren`——javafx-graphics 27 的 `Parent.requestParentLayout` 在父节点 `performingLayout` 时丢弃请求，布局期间补的 `requestLayout()` 到不了 `ScrollPaneSkin`。
- [x] 字体：隐藏探针 `.fx-code-measure` / `.fx-diff-measure`（不可见 + `managed=false` + `f-selection-ignore`），首帧布局前就能拿到 CSS 行字体；刻意不复用 `.fx-code-line-text` / `.fx-diff-text`，避免被 `lookupAll` 的选区 / 复制当成一行。
- [x] 测试：`FilePaneTest` +3、`DiffPaneTest` +3；全量 fableui 121 + app 701 = 822 / 0 失败 / 0 错误 / 5 跳过；`check-i18n` 通过。
- [x] 真机复验（2026-12-14 用户确认通过）：打开长行文件（>200 列）看横条出现、拖横条到最右看到行尾、短文件无横条且行底色铺满；diff 页签同样走一遍；主题切换 / 改字号后宽度仍正确。
- [x] 已提交（2026-12-14，与「会话按工作区归属」同一提交），尚未 push。

## 2026-12-14 — 会话按工作区归属

- [x] 过滤：`Workbench.refreshSessionList` 后台读盘后按 `cwd` 过滤（`sessionsOfWorkspace`），只留当前工作区的记录；路径统一 `toAbsolutePath().normalize()`，Windows 大小写不敏感。
- [x] 切换：`switchWorkspace` 换根后立即重算列表；工作区根在发起刷新时捕获，避免读盘与应用跨工作区串味。
- [x] 无工作区：只显示 `cwd` 为空的旧记录；有工作区时空 `cwd` 记录不进列表。
- [x] 旧记录补目录：`SessionRecord.adoptCwd` + `SessionIndex.record`，空 cwd 在第一次真实活动时补上；已有 cwd 不被覆盖。
- [x] 页签：`SessionTab` 记创建时的工作区；`switchWorkspace` 调 `closeForeignSessionTabs` 关掉别的项目的会话页签，走关闭回调 → `close()` 结束 Agent 进程（任务直接 kill）。
- [x] 例外：没有工作区时建的空页签（`workspace` 为空串）不算别的项目，切过去后绑定新目录继续用。
- [x] 测试：`WorkbenchSessionWorkspaceTest` 6、`WorkbenchSessionScopeUiTest` 1、`SessionIndexTest` +2，`WorkbenchWorkspaceSwitchTest` 的 keep 用例改写为 `switchingWorkspaceClosesForeignSessionTabs`；全量 fableui 121 + app 695 = 816 / 0 失败 / 0 错误 / 5 跳过。
- [x] 真机复验（2026-12-14 用户确认通过）：A 里跑一个回合，切到 B —— A 的页签消失、进程结束（任务管理器里没有残留 Agent）；两个项目来回切，列表只剩当前项目的会话。
- [x] 已提交（2026-12-14，与「文件 / diff 页签横向滚动」同一提交），尚未 push。

## 2026-12-14 — 文件树拖文件到输入器 + 页签溢出入口

- [x] 拖拽来源：`FFileTree` 只给文件行挂 `setOnDragDetected`（`TransferMode.COPY`、`putFiles` + `putString`、透明底行快照当拖拽影像）；目录行不启拖。
- [x] 路径解析：新增 `FFileTree.setPathResolver`，`Workbench` 注入 `resolveWorkspacePath`；解析失败不发起拖拽，不拿错路径喂附件链路。
- [x] 落点：沿用 `SessionPane.configureDropTarget`（`hasFiles()` → `addPaths` → `attachFiles`：目录拒绝、去重、图片分流、上限），没有第二套校验。
- [x] 页签溢出：`FTabBar` 两端加 26px 翻页箭头（`managed=false`、绝对定位、压在页签上），只在「内容宽 > 视口宽」且该方向还有被裁页签时出现，点一次翻 0.85 屏；装得下时两个一起消失。
- [x] 滚轮：`handleWheel` 补触控板横向增量（取 `deltaX` / `deltaY` 绝对值大的那个），竖向滚轮仍映射为横向。
- [x] 文案 / 样式：`FxStrings` 新增 `ui.tab.scroll_left` / `ui.tab.scroll_right`（`I18nKeys` + 两份 bundle 同步）；`base.css` 加 `.f-tab-overflow*`。
- [x] 测试：`FTabBarOverflowTest` 7、`FFileTreeDragTest` 7；全量 fableui 121 + app 686 = 807 / 0 失败 / 0 错误 / 5 跳过；`check-i18n` 通过。
- [x] 真机复验（2026-12-14 用户确认通过）：从文件树把 .java / .png 拖到输入器（附件出现、图片走图片分流）、拖到输入框外部无副作用、目录行拖不动；开 20+ 页签后箭头出现、点箭头翻页、滚到头箭头消失、窗口拉宽后箭头消失；125% / 150% 缩放下箭头命中区与图标清晰度。
- [x] 已提交（2026-12-14），尚未 push。

## 2026-12-14 — 输入框右键菜单统一

- [x] 框架：新增 `FTextInputMenu`；`FTextField` / `FTextArea` 构造时装 `CONTEXT_MENU_REQUESTED` 过滤器并消费事件，JavaFX 原生 `ContextMenu` 不再弹。
- [x] 菜单：共享 `FPopover`，五项固定「复制 / 粘贴 / 撤销 / 全选 / 删除」；`FxStrings` 新增 `action.paste` / `action.undo` / `action.select_all` / `action.delete`，两份 bundle 与 `I18nKeys` 同步。
- [x] 状态：复制 / 删除看选区，粘贴看可编辑 + 剪贴板文本，撤销 / 全选看可编辑 + 非空；不可用行置灰不隐藏。
- [x] 焦点：聚焦引发的全文全选按 anchor / caret 还原，`showAt` 触发布局后再还原一次。
- [x] 测试：`FTextInputMenuTest` 7 项；全量 fableui 114 + app 679 = 793 / 0 失败 / 0 错误 / 5 跳过。
- [x] 真机复验（2026-12-14 用户确认通过）：会话输入器、Git 提交信息框、设置页、Agent 编辑弹窗的右键五项与置灰；125% / 150% 缩放下的浮层位置。
- [x] 已提交（2026-12-14），尚未 push。

## 2026-12-14 — CodeBuddy 中文提示词乱码 / Parse error（HB-104）

- [x] 根因：`codebuddy.cmd` 转发的是无扩展名的 `…\codebuddy-code\bin\codebuddy`，`PROG_SCRIPT` 只认 `.js/.cjs/.mjs` → 拆壳失败 → 落到 `pwsh -File codebuddy.ps1`，`$input |` 按系统代码页（无控制台进程为 gb2312）解码 stdin，UTF-8 被当 GBK 重编码。
- [x] 修：`PlatformCommandResolver.PROG_SCRIPT` 改为「`"%_prog%"` 后的目标，带引号/不带引号都取，不限后缀」；目标存在即拆成 `node.exe <bin/codebuddy> --acp`。
- [x] 测试：`PlatformCommandResolverTest` 新增「无扩展名 bin 目标拆壳」（runner 传 pwsh、断言首元素不是 pwsh）与「转发目标缺失仍回退解释器」；全量 fableui 107 + app 679 = 786 / 0 失败。
- [x] 真机（命令行侧）：`resolve("codebuddy", ["--acp"], pwsh)` → `[node.exe, …\bin\codebuddy, --acp]`；直连该命令发中文，codebuddy transcript 记录为正确中文。
- [x] 真机复验（FableCode 内，2026-12-14 用户确认通过）：重开 codebuddy 会话发中文，`process_started` 的 `resolved=` 不含 `pwsh`，transcript 无 `鐔熸倝…` 类乱码、不再出现 `-32700`。
- [x] 已提交（2026-12-14），尚未 push。

## 2026-12-13 — 输入器斜杠命令建议

- [x] 协议：`AcpSessionService.SessionCommand` + `Event.Commands`；`available_commands_update` 按当前会话过滤、整表替换，空数组清空。
- [x] 界面：草稿为 `/` 开头、无空白、光标在末尾的单个 token 时在输入器上方展开 380 宽 `FPopover`；前缀过滤、保持 Agent 顺序、无匹配收起。
- [x] 选中：点击或 ↑↓ + Enter / Space 插入 `/name ` 并保留焦点；没有高亮行时 Enter 仍换行，Ctrl+Enter 仍发送。
- [x] 状态：Esc / 点输入器收起菜单但保留草稿；换 Agent / Agent 不可用 / 空列表立即清空建议。
- [x] 框架：`FPopover.refreshLayout()` 原地重排、`clear()` 清高亮、带修饰键 Enter 放行；非按钮触发用 `open(..., false)`。
- [x] 测试：`AcpSessionServiceTest` 36、`SessionComposerCommandMenuTest` 4、`FPopoverActiveItemTest` 5；定向 fableui 12 + app 40 全绿。
- [x] 真机问题修复：Node 直连 `opencode acp` 证实 `session/new` / `session/load` 之后会发 `available_commands_update`；原实现因 `sessionId` 尚未由 worker 发布而把通知丢掉。命令通知在空会话 id 窗口放行，新增竞态回归测试。
- [x] 位置修正（用户真机反馈）：锚定可见的 `.fx-composer`，默认贴下方、下方放不下自动翻上方，左缘与输入器边框对齐；测试补左缘对齐与翻上断言。
- [ ] 真机复验：100% / 125% / 150% 浮层位置与宽度、接真实 Agent 的命令列表与发送行为、中文输入法组合输入、真实鼠标点选。
- [x] 已提交 `e29a1de`「实现 available_commands 功能」（2026-12-13，含协议 / 界面 / 框架与两组回归测试）。

## 2026-12-11 — 最小窗口下 Send 不被长模型名顶出去

- [x] 只放开模型芯片（`minWidth 88` + `shrink 1`），标签 `CENTER_ELLIPSIS` 保留版本号后缀，完整 id 进 tooltip。
- [x] Agent / 思考强度 / 模式芯片与附件 / 发送 / 队列 / 停止继续 `USE_PREF_SIZE`，任何宽度都不省略。
- [x] `realChipsStayInsideCenter` 增加 944 档与「Send 距输入器右缘 ≥ 8」断言；五档 33px，全量 105 + 669。
- [x] 真机验收（2026-12-13 用户人工确认）：被省略的模型名一眼能认，中间省略保留到版本号。

## 2026-12-11 — HB-101 / HB-102 复发再修

- [x] HB-101：`SessionPane` / 会话头 / `composerWrap` / `composer` / 操作栏 `setMinWidth(0)`，最小宽不再由子树 651 向上传。
- [x] 紧凑阈值 540/560 → 660/690（高于常规最小 651，短空档不抖动）；`CENTER_FLOOR` 400 → 552（实测紧凑最小 545 + 7）。
- [x] `clampPanelWidths` 的「可用宽 < 900 直接返回」改为 < 200，944/946 窄窗同样先压面板再收右栏。
- [x] HB-102：`FTextShimmer` 在 `textFill` 被样式重算写成纯色的同一回调里重画渐变，`sync()` 不再重置相位。
- [x] 测试：`WorkbenchNarrowWindowTest.realChipsStayInsideCenter`（五档）、`FTextShimmerTest.runningBandSurvivesStyleRecalculation`；全量 105 + 671。
- [x] 真机验收（2026-12-13 用户人工确认）：拖分隔条到 552 时操作栏仍留 3～8px 余量；长回合里流光完全无闪。

## 2026-12-11 — 状态栏后台任务指示与左右对齐

- [x] 新增 `LucideIcon.Glyph.LOADER_CIRCLE`（Lucide `loader-circle`）：八辐条 `LOADER` 在 24px 状态栏上旋转显糊。
- [x] `FStatusBar.setLeading()` 提供左侧前导槽；`StatusTaskIndicator` 负责 12px 环、1.1s/圈线性旋转、120ms 淡入，只在进行中且已挂载可见时转。
- [x] `Workbench.updateStatus()` 用已算好的 `taskKey` 驱动指示器，会话恢复 / Agent 启动同路径。
- [x] 左右墨迹对齐：状态栏右内边距 8 → 5（按钮自带 7），空闲收起 18px 图标占位，文字回到 x=12；两态墨迹 12.8 / 13.1。
- [x] 测试：`WorkbenchStatusTaskTest.statusTaskIndicatorSpinsOnlyWhileBusy`（旋转启停 + 占位增删 + 左右墨迹各约 12）；定向 26 项通过。
- [ ] 真机验收：三档 DPI 下环的粗细与旋转观感、任务密集切换时文字收放（18px）是否刺眼。

## 2026-12-11 — Logs 抽屉文本选择

- [x] 日志行装 `FTextSelection`：跨行拖选、`Ctrl+C` / 右键复制、越界自动滚动；复制按行拼成「时间 级别 [通道] 消息」。
- [x] `applyLogFilter()` 只改 `LogEntry` 行可见性（选区高亮层 `managed=false`，不能被设成 managed）；空态按真实日志行数判断。
- [x] 清空 / 整表重建 / 实时淘汰最老行时收掉选区；`Workbench` 注入 `KeyBindings.load()`，抽屉未建时先存匹配器。
- [x] 测试：`WorkbenchLogsViewTest.dragSelectsLogLines`（两行拖选、从时间列起、不含工具条）。
- [ ] 真机验收：200 行满窗时拖选跨屏、Follow 打开流式追加中选区表现。

## 2026-12-11 — 中央区压缩与活动行闪动（HB-101 / HB-102）

- [x] 输入器窄宽紧凑模式：宽 < 540 进入、> 560 退出，芯片去 chevron、间距 8→4、隐藏上下文环，操作栏最小宽 478～520 → 约 384。
- [x] 面板预算中央硬底 320 → `CENTER_FLOOR = 400`，`clampPanelWidths()` 按真实预算逐级压面板，最后收起右栏，不再依赖恒为 548 的 `minWidth(-1)`。
- [x] `ConversationView` 用 `syncChildren()` 原地同步消息列，窗口重建不再摘下活动行，`FTextShimmer` 不重启。
- [x] 测试：`WorkbenchNarrowWindowTest.rightPanelCompressesCenterWithoutOverflow` 三档、`ConversationActivityTest.activityRowStaysMountedAcrossWindowRebuild`；全量 104 + 666 通过。
- [x] 真机验收（2026-12-13 用户人工确认）：右栏展开 / 拖宽、三档 DPI 下输入器紧凑切换与活动行扫光连续。

## 2026-12-11 — 文件页 / diff 页文本选择

- [x] 文件页与 diff 页复用 `FTextSelection`：正文可拖选、`Ctrl+C` / 右键复制；行号、diff 标记与提示条不进入选区。
- [x] 行视图改 `Pane` 并按行号维护子节点顺序；拖选时钉住已物化行（上限 500），滚动补行选区不断。
- [x] 行盒 `CENTER_LEFT` + `fillHeight(false)`（`TextFlow` 可拉伸），hover / 增删底色下文字垂直居中。
- [x] 选区高亮带 `bandInkAligned()`：按字形墨迹而非 `TextFlow` 行盒居中；紧凑字体（Consolas）下中文 / emoji 行再按回退字形上升补 0.07em、带高补 0.08em。
- [x] 文件页代码正文与行号优先 `JetBrains Mono`（行盒 1.32em，中英视觉尺度接近），未安装回退 Consolas；混排探针 6 行对比，三档选区上下余量 2～3px。
- [x] 测试：`FilePaneTest` / `DiffPaneTest` 新增 6 项，相关 41 项全绿；三档离屏出图确认。
- [ ] 真机用物理鼠标验收：跨屏拖选自动滚动、Ctrl+C / 右键 Copy、行号不会被选中。

## 2026-12-11 — 长会话滚动（HB-097）

- [ ] 用物理鼠标在实际长会话验收连续滚轮、滑块拖动与流式输出停驻的手感。三档 DPI 的显示窗口合成事件验证见 `docs/HARD-BUGS.md` HB-097。

## 2026-12-11 — Logs 目录入口与 Agents Open

- [x] Logs 抽屉打开目录按钮接上 `FileActions.reveal(AppPaths.logsDirectory())`，图标改为 `EXTERNAL`，删除禁用导出占位。
- [x] Agents 路径行删除 User file 徽标；Open 打开 `acp.json`，失败退回所在目录，只读仍是 Copy path。
- [x] 测试：`WorkbenchLogsViewTest` / `SettingsAgentsPageTest` 2 项；相关设置、Logs 与工作台定向 20 项全绿。
- [ ] 真机点击 Logs 打开目录与 Agents Open，确认系统文件管理器 / 默认编辑器正常拉起。

## 2026-12-11 — 恢复长会话空指针（HB-098）

- [x] 根因：`ScrollPaneSkin.dispose()` 不摘宿主的 bounds 弱监听，也不把宿主移出内部 `viewContent`；恢复时原生 → 窗口化切换后旧皮肤仍响应布局。
- [x] `ConversationView.updateScrollSkin()` 切换前先 `setContent(null)` 解绑，再 dispose / 重挂 / 安装 `VirtualSkin`。
- [x] 测试：`ConversationSkinSwapTest` 1 项，覆盖空态附加 → 长历史 → 短列表 → 再展开。
- [ ] 真机同时恢复多个长会话，确认 `error.log` 不再出现 `ScrollPaneSkin` 空指针。

## 2026-12-10 — 豆包权限 chip 选中后消失、选择记不住（HB-095）

- [x] 现象：`doubao` 会话选中权限后 chip 自动消失；权限不生效，恢复会话回默认档。
- [x] 根因：豆包权限档只在 `session/new` 的旧版 `modes` 里声明一次，之后每次改模型 / 思考强度 / 权限的 `config_option_update` 都不带它；`onUpdate` 按完整替换把它们当「撤销声明」清空。
- [x] `AcpSessionService.keepDeclaredModes`：增量更新解析不出模式时保留旧列表（仅限 `configId` 为空的旧版声明；`category=mode` 类 Agent 发空列表仍清空）。
- [x] `applyConfigOptions(options, legacyModes, keepModes)`：`session/new` / `session/load` 传 `false`。
- [x] `restoreLegacyMode`：旧版档恢复走 `session/set_mode`，放在 `applyConfigOptions` 之后（`runRestore` + `ensureStarted` 恢复分支）。
- [x] 测试：`AcpSessionServiceTest` 34（新增 2 项）、`AcpModeStateTest` 6 全绿。
- [ ] 真机：选档 → 改模型 → 再选档，chip 始终在；重启应用恢复会话后仍是所选档。

## 2026-12-10 — 豆包 ACP 第二轮中文提示词 Parse error：拆开 npm 变量壳（HB-094）

- [x] 现象：配 `commandRunner=pwsh.exe` 时，`doubao --acp` 第一轮 `hi~` 正常，第二轮中文提示词 2–5ms 收到 `-32700 Parse error`，界面停在运行中。
- [x] 根因：`doubao.cmd` 用 `SET "_prog=…"` + `"%_prog%" "…run.cjs"` 转发，旧拆壳只认行首 exe → 落到 `pwsh -File doubao.ps1`；`$input |` 管道按系统 ANSI 代码页（GBK）解码 stdin，UTF-8 中文被重编码后吃掉收尾引号，报文变非法 JSON。
- [x] `PlatformCommandResolver`：解析 `_prog`（本地 node.exe → PATH node）与转发脚本，直接起 `node.exe run.cjs …`；`process_started` 日志补 `resolved=[…]`。
- [x] 客户端兜底：无 id 的 `error` 让待处理请求以该错误码失败（不再永久等待）；`session/prompt` 仅在 `-32700` 且本轮尚无 `session/update` 时重发一次；写报文合并成单次 `write`。
- [x] 测试：`PlatformCommandResolverTest` 10、`AcpConnectionTest` 7、`AcpSessionServiceTest` 32 等定向 78 项全绿；真机同一连接 `hi~` / `先熟悉项目` / `time?` 三轮全成功（修复前中文第二轮 3/3 失败）。
- [ ] 真机确认 `process_started … resolved=` 不再出现 `pwsh`，并再走查一次中文多轮对话。

## 2026-12-10 — 长会话滚轮翻页弹跳：失效锚点三道闸（HB-093）

- [x] 根因：`refreshWindow()` 换子节点后，`rememberOffset()` 记的行索引仍是旧几何；`applyAnchorOffset()` 按新 `rowTop(index)` 写 `vvalue`，把刚滚出的一格反向拽回，皮肤二次换算放大成整段跳页。
- [x] `ConversationView.applyAnchorOffset()`：目标与当前像素偏离 >1500px 直接清空锚点；同一锚点行相邻两帧顶部跳变 >64px 且像素几乎没动判旧几何；滚轮手势中最多允许 64px 逆向修正。
- [x] 回归：`WheelScrollPagingTest.longHistoryWheelNotchNeverMovesBackwards`（520 条混合高度历史连续 40 格上滚不反向）；未修复代码第 2 格即失败（49,393 -> 49,420）。
- [x] 真实快照：`2c451c2f-987c-4f22-ab1e-9350debfd945`（520 条）连续 50 格上滚，偏移全部单调向前，多数为 -53px，无反向。
- [x] 全量：fableui 104 + app 641 = 745 项 / 0 失败 / 6 跳过；便携包已重新生成到 `dist\FableCode`。
- [ ] 真机走查：长会话滚轮 / 触控板连续上翻、125% / 150% 缩放下的手感。

## 2026-12-09 — 滚动空白：删除手势冻结 + 占位块高度同步（HB-093）

- [x] 日志实锤一：`content=752 viewport=752 model=99,766` 时上滚，`freezeContentHeight()` 把 752 冻结成整段历史的高度，滚动范围错到天外。
- [x] 日志实锤二（只修冻结后仍空白）：`content=82,777 model=82,543`、`anchor=518` 出现 223 次——占位块高度没跟上实测行高，VBox 比子节点高出一块空带，锚点退到「最后一行」。
- [x] 删除内容高度冻结（`freezeContentHeight` / 两个 release / `isContentHeightFrozen` / 300ms 定时器）；内容高度始终跟随模型，位置只靠行锚点。
- [x] 新增 `syncGapHeights()`：`measureMaterialized()` 标记 `modelDirty`，`afterLayout` 重算所有占位块高度（只改高度、不重建节点）。
- [x] 测试：`ConversationScrollFreezeTest` 重写为 `ConversationScrollHeightTest`（3 项）；新增 `measuredRowsKeepGapHeightsInSync`（关掉同步第一步就失败：24,320 vs 23,708）；全量 fableui 104 + app 640 = 744 项 / 0 失败 / 0 错误 / 5 跳过。
- [ ] 真机复测：同一段长会话滚动，确认日志里不再出现 `BLANK` / `anchor=最后一行`。

## 2026-12-09 — 滚动空白兜底 + 滚动诊断开关（HB-093 追加）

- [x] 恢复 `~/.fablecode/scroll-trace.on` 文件开关（每次调用重新判断，写同目录 `scroll-trace.log`；`-Dfablecode.scroll.trace.dir` 可改目录）；测试进程默认不写用户目录。
- [x] `viewportShowsNoRow()` 改按 `.viewport` 场景矩形判断；`repairBlankViewport()` 在 `afterLayout` 把视口下的占位块行补进窗口（与模型窗口取并集），一帧内消灭空白。
- [x] `computeWindow()` 增加 `coverViewport()` 第一道保险；`describeGapsUnderViewport()` / `describeWindow()` 等诊断输出。
- [x] 测试：新增 `ScrollTraceTest`（开关文件 → 日志闭环）与 `ConversationWindowingTest.wheelScrollKeepsViewportFilled`（40 步滚轮下翻无空白）；全量 fableui 104 + app 638 = 742 项 / 0 失败 / 0 错误 / 5 跳过。
- [ ] 真机复现：按 `scroll-trace.log` 的 `BLANK` / `BLANK repaired` 行复核是否还有空白；确认修复是否只是兜底（理想是没有 `BLANK` 行）。

## 2026-12-09 — 拖动滚动条 / 首次打开空白：窗口化改按实际几何（HB-093）

- [x] `ConversationView.makeGap()` 用 `userData` 记录占位块覆盖的行区间；新增 `rowTop(index)` / `rowIndexAt(offset)` 按 `thread` 实际子节点几何定位（行节点读 `boundsInParent`，块内按模型高度累加），未布局时退回模型坐标。
- [x] `rememberOffset()` 改用 `rowIndexAt` 取锚点；`applyAnchorOffset(basisScrollable)` 以「本次布局开始前的可滚动高度」为分母写 `vvalue`，抵消皮肤随后的比例换算。
- [x] 锚点行位置变化 ≤24px（`ANCHOR_DRIFT_TOLERANCE_PX`）时不写 `vvalue`；没写就回落到 `restoreVvalueAfterLayout` 的比例保位。
- [x] 删除 `settleWindowGeometry()`；锚点所需行几何改在 `layoutChildren` 内单独 `thread.layout()` 取得（只排位置、不 resize）。
- [x] `onScroll(oldValue, value)` 用「内容高度刚变 + 新旧像素差 ≤24px」识别皮肤比例换算（替换 200ms 时间窗与 `lastPixelOffsetPx` / `keepsContentGrowOffset()`）；`setFollowing(true)` 时清空锚点。
- [x] 测试：`ConversationWindowingTest` 7（含 `scrollbarJumpKeepsViewportFilled` / `initialOpenShowsContent`）、`ConversationActivityTest` 21、`WheelScrollSmoothnessTest` 2、`WheelScrollPagingTest` 1、`ConversationScrollFreezeTest` 2 全绿；全量 fableui 104 + app 636 = 740 项 / 0 失败 / 0 错误 / 5 跳过（连跑两次一致）。
- [ ] 真机走查：长会话拖动滚动条翻页、首次打开长会话；125% / 150% 与高 DPI 行高差异。

## 2026-12-09 — 内容增长保护误吞用户滚动（`eb76fee` 回归）

- [x] `ConversationView` 新增 `lastPixelOffsetPx`：布局结束 / `vvalue` 变化后记录真实像素偏移。
- [x] `keepsContentGrowOffset()`：只有当前 `pixelOffset()` 仍等于上一次布局后的偏移（容差 4px）才把变化当成皮肤比例修正；用户 `setVvalue` / 滚动条 / 滚轮明显偏离时按真实滚动处理。
- [x] `ConversationWindowingTest.longHistoryAtTop` 夹具先发滚轮上翻再 `setVvalue(0)`；`activityUpdateDoesNotPullReaderToBottom` 改断言像素偏移不变（内容高度变化时比例本就会变）。
- [x] 测试：`ConversationActivityTest` 21 + `ConversationWindowingTest` 5 + `ConversationScrollFreezeTest` 2 + `WheelScrollSmoothnessTest` 2 + `WheelScrollPagingTest` 1 全绿；全量 fableui 104 + app 634 = 738 项 / 0 失败 / 0 错误 / 5 跳过。
- [ ] 真机走查：滚轮 / 触控板连续滚动时恰好遇到内容增长的组合；125% / 150%。
- [ ] 提交待确认。

## 2026-12-09 — 修复滚动冻结引入的内容不出现 / 底部空白

- [x] `PauseTransition`（300ms）在滚轮停止后主动解冻内容高度，不再只依赖 `afterLayout` 的布局脉冲。
- [x] `setItems` / 空态 / 自定义内容 / 恢复历史时显式 `releaseContentHeightFreeze()`，避免旧高度残留到新会话。
- [x] 解冻时 `maxHeight` 恢复 `USE_PREF_SIZE`，消息列不被拉满视口。
- [x] 内容刚变高 200ms 内，皮肤的比例修正不再被当成「用户离开底部」。
- [x] 测试：新增 `ConversationScrollFreezeTest` 2 项；会话 / 流式相关 8 个测试类全绿。
- [ ] 真机走查：上滚后立刻让 Agent 继续输出的组合；125% / 150%。

## 2026-12-08 — 滚轮上翻偶发短暂跳动

- [x] `estimateHeight` 按实测行高校准（单行 ≈39px、12 段长消息 ≈215px），把物化瞬间的内容总高突变压到十几像素。
- [x] 新增 `settleWindowGeometry()`：窗口重建后 `applyCss + prefHeight` 预量新行，同一帧按行锚点落位（不跑 layout，避免皮肤比例修正叠加）。
- [x] `measureMaterialized()` 抽出复用，`afterLayout` 先量再补偿兜底。
- [x] 测试：`WheelScrollSmoothnessTest`（纯文本 + 代码块，逐格 sceneY 位移偏离 ≤20px）；
- [x] `estimateHeight` 对代码围栏内的行按 18.5px/行 估（代码块估低同样会跳，实测首格 328px）。`WheelScrollPagingTest` / `Conversation*` / `StreamingIncrementalRenderTest` / `FTextSelectionTest` 全绿。
- [ ] 真机走查：滚轮 / 触控板 / 拖动条手感；图片等高度不可预估的行；125% / 150%。
- [ ] 真机复现弹跳：新建 `~/.fablecode/scroll-trace.on` 后滚动，把 `~/.fablecode/scroll-trace.log` 发回分析（`ConversationView.trace` 临时诊断）。
- [x] 实机定位并修复：只保留一处 `vvalue` 写入、锚点用节点实际位置、重建后真布局取实测高度、手势期间冻结内容高度；实机日志同锚点相邻帧跳变 >120px 仅 1 次，用户确认手感正常。
- [x] 已提交：`b75b8ee`（2026-12-09，未 push）。

## 2026-12-08 — 标题栏系统按钮被撑出窗口

- [x] `Workbench.clampPanelWidths()` 预算改用场景宽度，并监听 `scene.widthProperty()`（root 宽度被撑到最小宽后不再变化）。
- [x] 收窄到预算仍放不下时，按 `minWidth(-1)` 把右栏、左栏依次压到最小宽，最后才折叠右栏。
- [x] `center.setMinWidth(0)`：最小窗口下打开右栏时让会话列变窄，而不是折叠用户刚打开的右栏。
- [x] `FxWindow` 兜底：`titleBar.maxWidth` 绑定场景宽度，内容溢出时系统按钮仍留在窗口内。
- [x] 测试：新增 `WorkbenchNarrowWindowTest`（944 场景 + 右栏展开 → 标题栏 944、按钮在场景内、右栏保持展开）；`Workbench*Test` / `WorkspacePanelTest` / `FTitleBarCenterContentTest` 全绿。
- [ ] 真机走查：连续拖拽、125% / 150%、多显示器 DPI 切换。
- [x] 已提交：`ac08084`（2026-12-09，未 push）。

## 2026-12-08 · 会话滚轮翻页被布局还原吞掉

- [x] `ConversationView` 挂 `ScrollEvent` 过滤器记「用户滚动 / 往上翻」时间戳，下翻立即清空「往上翻」语义。
- [x] `afterLayout` 在「刚滚过轮」的那一帧按「行索引 + 行内偏移」校正 `vvalue`；程序化跳转 / 直接设 `vvalue` 不干预。
- [x] `onScroll` / `updateJump` 的「贴底即恢复跟底」在刚上翻的时间窗内跳过，避免皮肤把 `vvalue` 夹到底部时被当成用户回底。
- [x] 测试：`WheelScrollPagingTest`（每格不得重新贴底、不得连续两格无位移、15 格净位移 > 600px、下滚回底恢复跟底）；`ConversationActivityTest` 21 + `ConversationWindowingTest` 5 全绿；`app` 模块 629 项仅剩 2 项 HEAD 上同样失败的剪贴板用例。
- [ ] 真机走查：长历史滚轮 / 触控板 / 拖动滚动条的手感；行高估计误差大时的零散格位移。
- [x] 已提交（2026-12-09，本轮 HEAD）；未推送。

## 2026-12-08 · doubao --acp 权限列表为空（模式解析回退）

- [x] `AcpModeState.parse`：`configOptions` 里有 `category=mode` / `id=mode` 的 select 时以它为准；一个都没有时不再直接返回空，回退解析旧版 `modes.availableModes` + `currentModeId`（`configId` 为空，切换走 `session/set_mode`）。
- [x] 不猜模式：`_permissions` 这类无 `category` 的权限策略项仍不当成 mode，避免与旧版 `modes` 两套并存打架。
- [x] 测试：`AcpModeStateTest` 6 项——新增 `emptyConfigOptionsFallBackToLegacyModes`、`doubaoPermissionsFromLegacyModes`（doubao 真实 payload），`configOptionsTakePrecedenceOverLegacyModes` 改为断言 configOptions 有 mode 时以它为准；连同 `AcpSessionServiceTest` 30 + `SessionModePickerTest` 2 = 38 项全绿。
- [ ] 真机走查：接 `doubao --acp` 后芯片是否显示 default / auto / bypass_permissions / plan，切换是否落到 `session/set_mode`；其他 Agent 混合形态。
- [x] 已提交（2026-12-08，本轮 HEAD）。

## 2026-12-08 · 目录列举按 mtime 缓存

- [x] `WorkspaceService.listDirectory` 先读目录 mtime，命中 `DirectoryListingCache` 直接返回；未命中再遍历并回存。
- [x] 新鲜度守卫：mtime 落在最近 2 秒内的目录不信任缓存（FAT / 网络盘 mtime 粒度），每次重新列举；切换项目根时清空缓存。
- [x] 测试：新增 `WorkspaceDirectoryCacheTest` 5 项（命中、mtime 未变返回缓存、mtime 变化重新列举、刚改过不吃缓存、切根清空）；连同 `WorkspaceServiceTest` 10 项 = 15 项全绿。
- [ ] 真机走查：50+ 目录 5 秒刷新的命中率与手感；网络盘 / FAT 设备未实测；缓存条目数无上限。
- [x] 与上一条「文件树周期刷新合并回填」同批提交（2026-12-08）。

## 2026-12-08 · 修复拖选松手后选区消失 / 自动滚动停不下来

- [x] `ConversationView.selectionPinBlock` 生效条件从「正在拖动」扩到「正在拖动或已有选区」，松手后继续钉住已物化行，避免第一次布局把跨屏选区连同高亮一起回收。
- [x] `rebuildChildren` 只在目标窗口真的回收已物化行（`evictsMaterialized`）时清选区，不再「窗口一重建就清」。
- [x] `FTextSelection` 增加场景级 `MOUSE_RELEASED` 过滤器，松开事件没落到消息列节点时也能结束拖选、停自动滚动。
- [x] 测试：`ConversationWindowingTest#dragSelectionPinsRowsWhileScrolling` 增加「松手后追加消息重建窗口，选区仍在」（不修时 `anchor=-1 focus=-1` 失败）；新增 `FTextSelectionAutoScrollTest#releaseOutsideContentEndsDrag`；定向 63 项全绿（`FTextSelectionAutoScrollTest` 6 + `FTextSelectionTest` 23 + `ConversationWindowingTest` 3 + `ConversationActivityTest` 21 + `ConversationHistoryReplayTest` 4 + `StreamingIncrementalRenderTest` 6）。
- [ ] 真机走查：长历史松手后高亮保留与翻页手感；应用窗口失焦、在应用外松开时 OS 可能不派发 release；125% / 150% 未走查。
- [x] 已提交：`6b5cb79`（2026-12-08，未 push）。

## 2026-12-08 · 文件树周期刷新合并回填

- [x] `FFileTree` 新增 `setChildren(Map<String, List<DirEntry>>)`：多个已加载目录一起替换，只刷新一次可见行；`setChildren(String, ...)` 复用同一实现。
- [x] 内容未变跳过：扫描结果与当前子项同名 / 同类型 / 同顺序时不重建节点、不 `refresh()`；`Workbench.applyLoadedChildren` 改走批量入口。
- [x] 测试：`FFileTreeLazyTest` 新增 2 项（内容一致刷新计数 0、两目录批量只刷 1 次）；连同 `FFileTreeLazyTest` 7 + `FFileTreeBatchTest` 1 + `FFileTreeInteractionTest` 3 + `WorkspacePanelTest` 4 + `WorkspaceRefreshGateTest` 4 = 19 项全绿。
- [ ] 真机走查：展开 50+ 目录时 5 秒周期刷新手感；目录 mtime 预检已补（见下一条），仍可评估文件监听。
- [x] 与下一条「目录 mtime 缓存」同批提交（2026-12-08）。

## 2026-12-08 · 拖选自动滚动

- [x] 框架层：`FTextSelection.autoScroll(ScrollPane)` + `isDragging()`；拖动越过视口边缘时用 `AnimationTimer` 每帧滚动（48px 内 180→1200 px/s，单帧上限 50ms），并把选区终点跟到最近可见文字。
- [x] 停止条件：指针回到视口内 / 松开鼠标 / 选区被清除；鼠标停住不动也能继续滚。
- [x] 窗口化配合：`ConversationView.pinSelectionRows` 在拖选期间钉住视口那一块已物化行；`rebuildChildren` 只在确实回收已物化行时清选区；起点以文本节点为锚点重算偏移（`remapAnchor`）。
- [x] 降级：钉住块超过 200 行、或块内因窗口跳变出现未物化空洞时退回窗口内可选并清空选区；固定物化的实时尾部 / 待处理行远在下方不算空洞。
- [x] 测试：fableui `FTextSelectionAutoScrollTest` 5 项 + `ConversationWindowingTest` 新增 1 项；连同选区 / 回放 / 流式 / 活动 / 列表 / 表格定向共 69 项全绿。
- [ ] 真机走查：长历史越过视口拖选的速度与跟手；125% / 150%；滚轮 + 拖动同时进行时的降级手感。
- [x] 已提交：`fa9a312`（2026-12-08，已同步 `origin/master`）。

## 2026-12-08 · 流式 Markdown 增量解析

- [x] 实现：新增 `MarkdownStreamParser`，按行累积，在「空行之后的下一行」切出稳定前缀；切点要求不在围栏内、最后一个非空行不含 `|`，并保存 / 恢复列表缩进栈。前缀用非流式规则解析一次并缓存，只有尾部逐片重解析。
- [x] 解析器拆分：`MarkdownParser.parseLines(lines, from, to, streaming, initialIndents)`；表格识别 / 围栏读取 / 候选表扫描都限制在区间内，`parse` 变为整篇调用。`MarkdownRenderer` 新增接收 `MarkdownStreamParser` 的 `renderIncremental`，与字符串版共用节点对账。
- [x] 接入：`ConversationView` 持有 `MarkdownStreamParser`；`appendStreamingChunk` 追加后增量渲染，`endStreaming` 用 `streaming=false` 定稿，`resetStreaming` / `endStreaming` 复位。
- [x] 测试：新增 `MarkdownStreamParserTest` 5 项（单字符 / 1–13 字符逐片喂入、固定种子随机行序列、前缀对象复用、跨空行嵌套列表层级），每一步与全文解析逐块比较；定向 `MarkdownStreamParserTest` 5 + `MarkdownParserTest` 25 + `StreamingIncrementalRenderTest` 6 = 36 项全绿。
- [x] 实测：`target/smoke/MarkdownIncrementalPerf`（纯解析）6401 行 / 90 KB、24 字符分片，1821ms → 31.5ms（约 58×）；4 字符分片 16137ms → 246ms（约 66×）。
- [ ] 真机走查：长回复流式输出、以表格 / 围栏结尾、125% / 150%；确认表格仍只在收口后挂出。
- [x] 已提交：`a1ccfed`（含无选区刷新优化与文档同步）。

## 2026-12-08 · 无选区流式刷新不再扫描文本树

- [x] 实现：`FTextSelection.refresh()` 无选区时直接返回，不再 `collectRuns()`；TEXT 光标改到文本节点创建时设置（`FMessageBody` 段落 / 标题 / 列表正文 / 行内 `Text`；表格单元格原本已设）。
- [x] 结构补收：`thread` 根节点已是 `Cursor.TEXT`，场景挂载 / 子节点变化仍会 `collectRuns()` 补显式光标；按下 / 拖选时 `hit()` 按需收集，不影响命中与复制。
- [x] 测试：新增 `FTextSelectionTest#refreshWithoutSelectionDoesNotScanTextTree`（用重写 `localToScene(Bounds)` 的 `TextFlow` 计数），无选区 `refresh()` 为 0、有选区 > 0 且拖选 / 复制正常；`FTextSelectionTest` 23 + `StreamingIncrementalRenderTest` 6 + `ConversationWindowingTest` 2 = 31 项全绿。
- [ ] 真机走查：长文本流式更新时光标与已存在选区的高亮跟随；125% / 150%。
- [x] 已随 `a1ccfed` 提交。

## 2026-12-07 · 会话消息列窗口化（性能根治）

- [x] 设计：`thread` 保留 `VBox`，新增 `Row` 模型（条目 / 节点 / 实测或估算高度 / pinned）；只物化「视口可见 + 上下各 6 行 + 实时尾部行」，窗口外折叠成透明占位 `Region`；少于 24 行、空态、`setContent` 不窗口化。
- [x] 实现：`app/.../ui/conversation/ConversationView.java` 新增 `rows` / `materialized`（`BitSet`）/ `refreshWindow` / `computeWindow` / `makeGap` / `materializeAll` / `rebuildChildren` / `ensureNode` / `evictRow` / `reconcileHeights` / `estimateHeight` / `Row`；`appendItem` / `resolve*` / `setItems` / `setItemsProgressive` / `setContent` / 流式 / 工具段全部改为行感知。
- [x] 高度：首次进入视口实测并缓存，未测过的用估算；窗口重建后先保住 `vvalue`，再由 post-layout 对账按锚点行像素差补偿（`restoreVvalueAfterLayout` / `scrollLayingOut`）。
- [x] 实时尾部：流式消息、工具段、未决审批 / 提问按节点身份 + 类型固定物化，审批 / 提问跳转不落空；回收行时移除 `toolGroups` 映射。
- [x] 选区：窗口重建前 `selection.clear()`；跨消息选区降级为「窗口内可选」（已确认折中）。
- [x] 回放：渐进渲染从「逐批建全部节点」改为「只装模型 + 物化窗口」，收尾一次性置底并补末尾窗口。
- [x] 测试：`ConversationHistoryReplayTest` 按新契约改写（40 / 60 条不全量物化 + 200 条滚动窗口上界），新增 `ConversationWindowingTest` 2 项（视口外审批 / 流式仍挂载、原位替换与跟底后仍只物化一窗）。
- [x] 实测：`target/smoke/ScrollPerf` 300 / 600 / 2000 / 5000 条均约 4.5ms、`over33=0`，场景常驻节点约 820；改造前 300 条 43ms、600 条 54ms 且随条数线性增长。
- [ ] 真机走查：125% / 150% 下滚轮、拖动滚动条、触控板手势；首次跨段跳转约 30–40ms 建窗脉冲；跨消息选区降级观感。
- [x] 已随 `b5a3378` 提交。

## 2026-12-05 · 应用图标换成 block squircle

- [x] 资产：`design/brand/fablecode-f-block-squircle.svg`（新几何：紫底 squircle + 白色块状 F + 右下短横，3 条 path），删除旧 `fablecode-f-italic.svg`；运行时资源同名同步，`AppIcon.BRAND_SVG` 改名。
- [x] 位图：按 96% 填充率在最外层补 `scale(1.1852)`，用 `AppIcon.brandMark(size)` 重新生成 16 / 24 / 32 / 48 / 64 / 128 / 256 PNG 与 `fablecode.ico`（7 项，256 记 0）。
- [x] 测试：`AppIconTest` 3 项、`BrandMarkTest` 1 项全绿；ICO 目录 / 七档尺寸 / 三条固定色路径通过。
- [ ] 真机走查：任务栏 / 托盘 16px 目视、深浅任务栏对比、125% / 150% 标题栏标记；Windows 图标缓存（必要时重启资源管理器）。
- [ ] 便携包重建：`scripts/package-portable.ps1` 重新打包并确认 exe 资源图标。

## 2026-12-04 · Git 只读 diff 页签

- [x] 数据：`app/.../git/GitService.java` 新增 `readDiff`（`diff --no-color --no-ext-diff --unified=3 HEAD -- <path>`，10s 超时、40 万字符截断、二进制标记、无 HEAD 降级）；`WorkspaceService.readDiff` 代理。
- [x] 解析：`app/.../git/DiffText.java`（hunk / 上下文 / 增删 / 无换行 + 双行号；`addedFile` 合成未跟踪文件），`DiffTextTest` 8 项。
- [x] 视图：`app/.../ui/shell/DiffLinesView.java`（虚拟化、双行号、增删配色）+ `DiffPane.java`（空 / 二进制 / 截断 / 失败提示）；`file.css` 与 `tokens.css` 补样式和 `success-soft/faint`。
- [x] 入口：Git 面板双击开 diff、右键 `Open diff`（`Open` 保留）；`Workbench` 加 `diff:` 页签、Git 刷新重载、关闭释放；`LucideIcon` 加 `FILE_DIFF`。
- [x] 行号列：两个视图改为「固定宽度列 + 右对齐 `Text`」（列宽 = 位数 × 8px + 留白），修复省略号与空白列塌陷；`LineNumberColumnTest` 2 项断言同列等宽、不裁字、无省略。
- [x] 测试：`GitDiffTest` 6（真实仓库）、`DiffPaneTest` 6、`LineNumberColumnTest` 2、`GitPanelSelectionTest` 5、`WorkbenchGitChromeTest` 17 等定向全绿；`check-i18n` 通过。
- [ ] **未做：stage / unstage 与行级操作、双栏 side-by-side、hunk 折叠**（本轮按用户要求限定为「只看工作区改动、只读」）。
## 2026-12-04 · 应用图标换成 squircle 版（2026-12-05 已被 block squircle 取代，见上一条）

- [x] 资产：`design/brand/fablecode-f-italic.svg` 与 `app/src/main/resources/com/fablecode/ui/brand/fablecode-f-italic.svg` 换成新稿（紫底 squircle + 白 F + 右下短横，3 条 path）。
- [x] 位图：用 `AppIcon.brandMark(size)` 矢量快照重新生成 16 / 24 / 32 / 48 / 64 / 128 / 256 七档 PNG 与 `fablecode.ico`（7 项，256 记 0）。
- [x] 尺寸对齐：SVG 外层加 `scale(1.1852)`，内容占画布 96%（比旧稿更满）；七档 bbox 实测 64→62、256→246，16 / 32 因抗锯齿铺满。
- [x] 测试：`BrandMarkTest` 固定色 path 数 2 → 3；`AppIconTest` + `BrandMarkTest` 4 项全绿。
- [ ] 真机走查：任务栏 / 托盘 16px 目视、深浅任务栏对比、125% / 150% 标题栏标记；确认 Windows 图标缓存已刷新（必要时重启资源管理器）。

## 2026-12-04 · 工具展示文本剥离 ANSI 与控制字符

- [x] 背景定位：两份 `hs_err_pid*.log` 同一崩溃点 `javafx_font.dll` RVA 0x7518（`JFXTextRendererGetGlyphOffsets` 未判空）；会话 `2431…` 的 106 条工具详情含 869 个 U+001B。
- [x] 新增 `app/.../text/AnsiText.java`：CSI / OSC / DCS / 两字节转义整段移除，CRLF → LF，其余 C0 / DEL / C1 丢弃，换行与制表符保留，残段丢到末尾。
- [x] 接入：`app/.../ui/shell/ToolCallEntry.java` 的 `merge` 清洗 title / description / name / location / input / output / contentLines，清洗后为空的字段不覆盖旧值。
- [x] 测试：新增 `AnsiTextTest` 12 项、`ToolCallEntryTest` 增 1 项、`ToolCallEntryTest#multilineInputIsPreservedInDetailsWithoutTitleMetadata` 改为断言 CRLF 归一；工具相关定向 27 项全绿。
- [ ] 真机走查：展开含命令输出的工具行，确认 ANSI 残码消失、多行正常；崩溃机器上是否还复现需继续观察。
- [ ] **未修：JavaFX 原生缺陷**。`JFXTextRendererGetGlyphOffsets`（及同族的 `GetGlyphIndices` / `GetGlyphAdvances` / `GetClusterMap`）缺判空，在 jfx21u/24u/25u/master 一直存在；根治需打补丁自建 `javafx_font.dll`（本机无 VS C++ 工具链）或等上游修复。上游报告草稿已写：`docs/bug-report-javafx-glyph-offsets.md`（JBS 无自助注册，走 `bugreport.java.com`）；提交前需按草稿文末处理 hs_err 里的用户名 / 路径。

## 2026-12-04 · 性能放大器：流光 30fps + 设置页只挂当前分区

- [x] 流光：`fableui/.../FTextShimmer.java` 由 `Timeline` 改为 `AnimationTimer`，按 `STEP_NANOS=33ms` 节流推进；`running` 标志替代 `timeline.getStatus()`，统一模式 `layoutX` 监听改读它；`startNanos` / `lastStep` 提到外层、重播时重置。
- [x] 设置页：`app/.../ui/shell/SettingsPane.java` 新增私有 `content` 与 `pageFor(name)`，`showPane` 只挂当前分区（五页对象仍全部构造，回填 / 草稿不变）。
- [x] 测试：新增 `SettingsPanePaneAttachmentTest` 1（只挂一页 / 切页换节点 / 切回复用同一页）；`FTextShimmerTest` 6、`FTabBarClosePressTest` 7、`CssIntegrityTest` 4、`SettingsPagesTest` 6、`WorkbenchSettingsStatusTest` 1、`WorkbenchGitChromeTest` 17、`WorkbenchActivityBarTest` 6、`SessionChromeStatusTest` 2，合计 50 项全绿。
- [ ] 真机走查：扫光 30fps 是否有顿挫；设置页首次打开耗时（预计明显下降，未实测）；100 / 125 / 150% 与浅色主题。
- [x] 会话滚动按节点缓存（替代完全虚拟化）——**2026-12-05 已移除**：`ConversationView` 删掉 `scrollCacheIdle` / `scrollCaching` / `cacheWhileScrolling()` / `releaseScrollCache()` 与 `CacheHint` 导入，删除 `ConversationScrollCacheTest`。长会话里每条消息一张全尺寸纹理，200 条约 500MB 逼近 Prism 默认 `maxvram=512MB`，超出后每帧 `CacheFilter rebuilding` = 消息条数，300 条消息约 43ms → 133–177ms；详见 `docs/HANDOFF.md` §2.24。
- [ ] 真机走查：长会话滚动帧率（125% / 150%）；移除缓存后文字应始终清晰，不再有「停手 160ms 后恢复」的过渡。
- [x] **会话区窗口化：2026-12-07 已完成**（见 `.agents/TODO.md` 顶部与 `docs/HANDOFF.md` §2.25）：视口 + 上下 6 行 + 实时尾部行物化，窗口外用占位块撑高；跨消息选区降级为窗口内可选；历史回放只装模型 + 物化窗口；流式 / 工具段 / 审批提问固定物化。实测 300 / 600 / 2000 / 5000 条均约 4.5ms（改造前 300 条 43ms、600 条 54ms）。

## 2026-12-04 · 面板滚动视口关闭缓存（性能）

- [x] 设计先行：`docs/UI_DESIGN.md` §4.3「面板滚动视口默认不缓存」、`docs/DESIGN.md` §8.1「滚动容器渲染」、`.mem/DOC-REVISIONS.md` 留档（含实测数据与权衡）。
- [x] 框架：`fableui/.../FScrollPane.java` 新增 `disableViewportCache(ScrollPane)`（`cache=false` + `CacheHint.DEFAULT`，监听 `skinProperty` 在皮肤替换后重关），构造器直接调用。
- [x] 原生 ScrollPane 接入：`fableui/.../FTabBar.java` 的 `scroll`、`app/.../SessionPane.java` 的 `queueScroll`。
- [x] 测试：新增 `fableui/src/test/java/com/fableui/ui/components/FScrollPaneViewportCacheTest.java` 3 项（首次建皮肤 / 皮肤替换 / 原生接入均不得缓存）；连同 `PopoverTextSmoothingTest` 1、`FTabBarClosePressTest` 7、`FTabBarPressedStyleTest` 3、`CssIntegrityTest` 4、`UiFrameworkBoundaryTest` 2，合计 20 项全绿；主代码编译通过。
- [ ] 真机走查：文件树 hover、会话长文本滚动、页签横向滚动、会话队列的跟手程度；100 / 125 / 150% 与浅色主题下文字观感；家里独显机器对比。
- [ ] 后续：若某些面板仍需整视口位图（例如祖先动画复用纹理），不要在面板级开口子，先确认场景再议。

## 2026-12-04 · 大型壳类拆分（第三阶段续：Workbench Git 写操作）

- [x] 新增 `WorkbenchGitActions`（626 行）：分支切换、fetch / pull / merge / commit / push、回滚 /
  删除未跟踪；`Host` 接口注入工作区快照、面板、覆盖层、任务中心、执行器、Git 服务与通知；
  分支确认框与三个进行中标志由控制器自持。
- [x] `Workbench` 3892 → 3531 行；`initPanels` 的接线与 `close()` 改调控制器；工作区切换 / 自动刷新
  的门禁改读 `gitActions.branchSwitching()`；`setGitToolsDisabled` 留在 `Workbench` 由 `Host` 回调。
- [x] 验证：主代码编译通过；定向 `WorkbenchGitChromeTest` 17、`WorkbenchLogTest` 5、
  `WorkbenchSettingsStatusTest` 1、`WorkbenchActivityBarTest` 6、`WorkbenchStartupEmptyTest` 1、
  `WorkbenchWorkspaceSwitchTest` 3、`SettingsPagesTest` 6，合计 39 项全绿；`git` / `git-clean` /
  `branch-error` 场景 1440×900 离屏截图无布局变化。
- [ ] 未覆盖：真窗口分支切换 / 冲突确认 / 回滚删除；高 DPI 三档缩放；本轮未复跑全量。
- [ ] 下一块：`SessionPane` 输入器 / 附件、`SessionController` 事件泵 / 工具模型 / 快照。

## 2026-12-04 · 大型壳类拆分（第三阶段：Workbench 日志抽屉）

- [x] 新增 `WorkbenchLogsView`（588 行）：级别 / 通道过滤、`FPopover` 选项重建、200 行进 UI 上限、
  100ms 合并窗口、监听器注册 / 注销、预览 fixture / 生产环形缓冲、跟底两帧补滚。
- [x] `Workbench` 4356 → 3892 行；`initDrawer` / `fillDrawer` 改 `logsView.build(...)`，
  `syncDrawerUi` 改 `logsView.setVisible(...)`，`close()` 改 `logsView.close()`；
  `acceptLogEvent` / `logUiLive` / `pendingLogEventCount` 保留为委托，`WorkbenchLogTest` 未改。
- [x] 回归：定向 `WorkbenchLogTest` 5、`WorkbenchGitChromeTest` 17、`WorkbenchSettingsStatusTest` 1、
  `WorkbenchActivityBarTest` 6、`WorkbenchStartupEmptyTest` 1、`WorkbenchWorkspaceSwitchTest` 3，
  合计 33 项全绿；`failed` / `git` 场景 1440×900 离屏截图日志抽屉无布局变化。
- [ ] 未覆盖：真窗口日志滚动 / Follow 交互；高 DPI 三档缩放；本轮未复跑全量。
- [ ] 下一块：Git 操作拆分（右栏 fetch / pull / merge / commit / push、分支切换、回滚 / 删除未跟踪）。

## 2026-12-04 · 大型壳类拆分（第二阶段：设置页五个分区）

- [x] 新增 `SettingsFooter`（未保存 / 错误 / Cancel / Save / 脚注）与
  `SettingsLoggingPage` / `SettingsGitPage` / `SettingsAboutPage` / `SettingsAppearancePage` /
  `SettingsAgentsPage` 五个分区页；`SettingsChrome` 补 `parseInt`（非法数字回退当前值）。
- [x] `SettingsPane` 改为导航 + 分区显隐 + 委托门面，2300 → 404 行；五个分区页合计 1915 行（含 Javadoc；
  另有 `SettingsFooter` 116 行复用）。
  `setLogging*` / `setGit*` / `setFonts*` / `setAgentSaver` / `setAgentReloader` / `setConfigWritable` /
  `setCommandRunner*` / `stageCommandRunner` / `saveAgents` / `revertDraft` / `setAgentsState` /
  `agentsState` / `showAgentEditInvalid` 全部保留为委托，`Workbench` 与既有测试调用点不变。
- [x] Appearance 切回分区时 `onShown()` 重算预览；Agents 的只读 / 空态 / 校验 / 冲突弹窗与 Shell runner
  草稿仍由 `SettingsAgentsPage` 自持。
- [x] 回归：新增 `app/.../ui/shell/SettingsPagesTest.java` 6 项（Git 保存 / Cancel / 越界夹取；
  Logging 保存与非法数字回退、保存失败保留草稿；Appearance 校验与保存失败）。
- [x] 验证：主代码编译通过；9 个定向测试类 43 项全绿；`settings-agents` / `settings-logging` /
  `settings-git` / `settings-appearance` / `settings-about` 五张离屏截图布局与拆分前一致。
- [ ] 未覆盖：真窗口逐分区点击与保存、只读 / 冲突弹窗实机走查、高 DPI 三档缩放；本轮未复跑全量。

## 2026-12-04 · 大型壳类拆分（第一阶段）

- [x] 基线（含空行）：`Workbench` 4546、`SettingsPane` 2300、`SessionPane` 2489、`SessionController` 2230、
  `AcpSessionService` 2735。`Measure-Object -Line` 会少算空行，别用它报数。
- [x] 约定：按职责分阶段拆；`FTabBar` / `FPopover` / `FTextSelection` 这类单一机制类不拆；测试使用的包内钩子
  保留为委托门面。已写入 `docs/DESIGN.md` 与 `.mem/DOC-REVISIONS.md`。
- [x] 第一阶段（纯搬运）：
  - `PreviewScene`：把 `Workbench` 内嵌的 `SceneSpec` + 场景名解析（约 190 行）移到包内 record；
    预览场景仍复用 `Workbench.PANEL_*` / `DRAWER_*` 常量，不自造 id。`Workbench` 4546 → 4356。
  - `SettingsChrome`：把 `heading` / `configRow` / `section` / `setRow` / `unit` / `mini` 六个静态排版助手
    移到包内工具类，五个分区页统一调用。`SettingsPane` 2300 → 2213。
- [x] 验证：主代码编译通过；定向 `WorkbenchSettingsStatusTest` 1、`WorkbenchGitChromeTest` 17、
  `WorkbenchActivityBarTest` 6、`WorkbenchWorkspaceSwitchTest` 3、`WorkbenchStartupEmptyTest` 1、
  `WorkbenchLogTest` 5、`SettingsPaneCommandRunnerTest` 2、`SessionChromeStatusTest` 2、
  `WorkbenchSessionSelectionTest` 3、`WorkbenchTabBarVisibilityTest` 1、`WorkbenchWorkspaceStateTest` 1、
  `WorkbenchStatusTaskTest` 2，全部通过。`settings-appearance` 离屏截图无布局变化。
- [x] 第二阶段：拆 `SettingsPane` 的五个分区页，页面级回归见上一条「第二阶段：设置页五个分区」。
- [x] 第三阶段：拆 `Workbench` 的日志抽屉与 Git 操作（日志抽屉 → `WorkbenchLogsView`，
  Git 写操作 → `WorkbenchGitActions`，见上两条）。
- [ ] 第四阶段：拆 `SessionPane` 输入器 / 附件、`SessionController` 事件泵 / 工具模型 / 快照。
- [ ] 最后：`AcpSessionService` 的选择 / 权限 / 提问 / 工具映射（高风险，需真实 ACP 冒烟）。
- [ ] 未覆盖：本轮未跑全量；未做真窗口逐场景截图；`PreviewScene` 目前只被 `Workbench` 使用，
  后续可把 `applyScene` 一并抽出（需要 host 接口）。

## 2026-12-04 · 状态栏左侧上下文跟随

- [x] 定位：`updateStatus()` 只在页签选中 / 后台任务 / 会话状态变化时被调用；设置页左栏切分区不改页签，
  没有回调，状态栏停在旧分区。文件页签的 ` · Modified` 读 `FilePreview.modified` 快照，与页签标题颜色
  用的实时 `gitMarks` 不同源，打开后不会更新。
- [x] 修复：`SettingsPane.setOnPaneChanged`（`showPane` 实际切分区后触发）+ `Workbench` 注入
  `updateStatus`；文件页签 `Modified` 改查实时 `gitMarks`；`updateStatus` 补未知页签兜底；
  工作区扫描失败分支改走 `updateStatus`，不再写死 `No project open`。
- [x] 健壮性：`showPane` 对未知 / 空分区 id 统一落到 About，`paneLabel()` 不会再拿到 null；
  导航回调不再重复写 `pane` 字段。
- [x] 回归：新增 `app/.../ui/shell/WorkbenchSettingsStatusTest.java`（点击导航切 Logging / Appearance /
  About，断言 `Settings · 分区`）；把回调注入注释掉时测试按预期失败
  （`expected: <Settings · Logging> but was: <Settings · Agents>`）。
- [x] 文档：`docs/UI_DESIGN.md` 状态栏两行、`docs/HANDOFF.md` §1 / §2.13 / §3、`.mem/DOC-REVISIONS.md`、
  `.mem/2026-12-04.md`。
- [x] 定向验证：`WorkbenchSettingsStatusTest` 1、`WorkbenchGitChromeTest` 17、`WorkbenchStatusTaskTest` 2、
  `WorkbenchActivityBarTest` 6、`WorkbenchWorkspaceStateTest` 1，全部通过。
- [ ] 未覆盖：真窗口点击设置导航；后台任务与设置分区同时变化的文案回退；Agent / 外部改动后
  ` · Modified` 随 Git 刷新的实机观察；本轮未复跑全量。

## 2026-12-03 · 浮层滚动条离右边框过远

- [x] 定位：`.f-popover` 自身 5px 内边距 + `ScrollPaneSkin` 把滚动条画在 `ScrollPane` 内边距之外 → 整条滚动条被推进去 5px，滑块再内缩 2px，合计 7px（125% 下约 9 物理像素）。
- [x] 修复（纯 CSS）：`.f-popover` padding 归零；5px 移到 `.f-popover-header`（`5 5 0 5`）与 `.f-popover-body`（`5`）；内容左缘仍为 1+5+8。
- [x] 回归：新增 `fableui/.../PopoverScrollbarInsetTest.java`（滑块右缘距卡片内缘 ≤1px）；把 padding 改回 5 时该测试报 `gap=5.0` 失败。
- [x] 验证：fableui 95 + app 560 全绿；`preview-ui -Scenario model-long-list` 在 100% / 125% 出图，滑块右缘距内缘 3px / 4px（改前 7px / 9px）。
- [x] 文档：`docs/UI_DESIGN.md` 新增「滚动条贴卡片内缘」、`docs/HANDOFF.md` §2.12 与 §1 计数、`.mem/DOC-REVISIONS.md`、`.mem/MEMORY.md`、`.mem/2026-12-03.md`。
- [ ] 未覆盖：160% 及以上缩放未验；真机未逐屏目视。

## 2026-12-03 · 脚本 JVM 告警（jansi 原生访问 / guava Unsafe）

- [x] 定位：两段 WARNING 都来自 Maven 自己的 JVM（`D:\apache-maven\lib\jansi-2.4.1.jar` 的 `System::load`、`guava-33.2.1-jre.jar` 的 `sun.misc.Unsafe::objectFieldOffset`），不是业务代码。
- [x] 新增 `scripts/_jvm-quiet.ps1`：按 JDK 版本给参数（≥17 `--enable-native-access`，≥24 `--sun-misc-unsafe-memory-access=allow`），并追加进 `MAVEN_OPTS`（保留用户已有值）。
- [x] 六个脚本接入：`run-ui` / `run-app` / `run-cli` / `preview-ui` / `fx-smoke` dot-source 后调 `Enable-FableQuietMaven`，`java` 启动改用 `Get-FableQuietJvmOptions`；`package-portable` 只加 Maven 侧。
- [x] 验证：不设 `MAVEN_OPTS` 时 `mvn -q` 稳定复现两段 WARNING，设置后清零；`preview-ui -Shot` 出图正常无 WARNING；8 个脚本语法解析通过。
- [x] 文档：`docs/HANDOFF.md` §2.11、`.mem/DOC-REVISIONS.md`、`.mem/2026-12-03.md`。
- [ ] 未覆盖：`package-portable` 打出的发行包运行时未加 `--sun-misc-unsafe-memory-access=allow`（当前运行时不带 guava，未见告警）；`fx-smoke` 因 `target\smoke\FxSmoke.java` 缺失未实跑。

## 2026-12-03 · 浮层文字发虚（视口缓存导致灰阶平滑）

- [x] 定位：节点 `FontSmoothingType` 已是 `LCD`、全局 CSS 也声明了 `-fx-font-smoothing-type: lcd`，但屏幕像素没有彩边——`FPopover` 内部 `ScrollPane` 默认皮肤给 `.viewport` 开了 `cache=true`，内容先画进带 alpha 的离屏纹理，Prism 在离屏纹理上不做 LCD 子像素平滑。
- [x] 证据：同一字体只切换视口缓存（屏幕抓取文字像素通道差 max−min）——普通 Label 对照 `40.9 / 93`、浮层缓存开 `11.8 / 14`、缓存关 `38.4 / 97`；去掉卡片 `DropShadow` 无改善，排除阴影。
- [x] 修复：`fableui/.../ui/components/FPopover.java` 新增 `uncacheViewport()`（`setCache(false)` + `CacheHint.DEFAULT`），皮肤替换与显示时各调一次。
- [x] 回归：新增 `fableui/.../ui/components/PopoverTextSmoothingTest.java`（显示后 `.viewport` 不缓存 + 菜单文字 LCD）；把修复临时改成空操作时该测试立即失败。诊断探针（`FxApp` 的 `fablecode.probe.popover` 与像素探针测试）已删除。
- [x] 设计先行：`docs/UI_DESIGN.md` §4.3 补「浮层文字必须真正走 LCD 平滑」；`docs/HANDOFF.md` §2.10 与 §1 复跑计数同步；`.mem/DOC-REVISIONS.md` 留档。
- [ ] 真机走查：125% / 150% 缩放逐屏目视浮层文字锐度、浅色主题；Appearance 选 Gray 时应回到灰阶（预期，未逐项验）。

## 2026-12-02 · 行内代码选区行垂直居中（第五轮，已修复）

- [x] `FTextSelection` 高亮带改为固定高度 `字体行高 + 2`，并在原行盒里**垂直居中**：
  `clampBand` 以行盒中心为基准上下均分，不再从顶边单方向截平 / 扩边；删除 `BAND_SLACK`、
  `BAND_TOP_INSET`、`mixedCodeAndText`、`isInlineCode` 与 `padBand`。`Label` 的 `LabeledText`
  保留完整行盒，避免代码块被按字体行高削短。
- [x] `FTextSelectionTest` 新增 `assertBandCenteredOnText`：断言高亮带中心 == `rangeShape` 行盒中心；
  `inlineCodeKeepsHighlightCenteredOnBodyText` 加载真实主题 / 组件 / 页面 CSS，断言带高为正文行高 + 2、
  中心与行盒中心一致。定向 `FTextSelectionTest` 22 项、`FMessageBodyListTest` 3 项、`FMessageTableTest` 4 项通过。
- [x] 全量 `mvn -o -pl fableui,app -am test`：560 项 / 0 失败 / 0 错误 / 5 跳过。
- [x] 删除临时探针 `SelectionBandProbeTest`；修复 `d7ed56f` 遗留的编译错误（常量已删但引用仍在），
  主代码 `mvn -o -pl fableui,app -am -DskipTests compile` 通过。
- [x] 文档：`docs/HARD-BUGS.md` HB-087、`docs/HANDOFF.md`、`.mem/2026-12-02.md`、
  `.mem/DOC-REVISIONS.md`、`.agents/AGENTS.md` §6.1 案例。

## 2026-12-02 · 页签关闭按下反馈隔离（第四轮）

- [x] 页签正文按下改用自定义 `tab-pressed`：JavaFX 在每次主键按下时会把内置 `:pressed` 从 target
  逐级传播给所有祖先，且不检查 `consume()`；原 `.f-tab:pressed` 因此按 X 时也会点亮整枚页签。
  `FTabBar.TAB_PRESSED`、`interactions.css`、`FTabBarClosePressTest`、`FTabBarPressedStyleTest` 同步。
- [x] 新增回归 `closePressDoesNotPaintTabSunken`：用 `primaryButtonDown=true` 的真实事件按关闭按钮，
  断言页签背景不等于 sunken `#121317` 且不带 `tab-pressed`；临时改回 `.f-tab:pressed` 时失败（`0x121317ff`），
  新选择器下通过。旧测试的合成事件把该参数设成 false，正是之前漏测的原因。
- [x] 定向测试：`FTabBarClosePressTest` 7 项、`FTabBarPressedStyleTest` 3 项通过。
- [x] 文档：`docs/HARD-BUGS.md` HB-086、`docs/HANDOFF.md` §2.5 / §2.8、`.mem/2026-12-02.md`、
  `.mem/DOC-REVISIONS.md`、`.mem/MEMORY.md` 已知坑。

## 2026-12-02 · 文档与测试整理

- [x] 文档归档：`docs/archive/`、`.agents/archive/`、`.mem/archive/`；当前 `HANDOFF.md` /
  `TODO.md` / `DOC-REVISIONS.md` 收窄为当前状态，历史移入归档。
- [x] 文档索引：`docs/README.md`、`docs/archive/README.md`；更新 `README.md`、`.agents/AGENTS.md` 导航。
- [x] 删除 `docs/DESIGN.md` 的过期 Swing §4 与 §16.5，修正 §8 / §17 的 Swing 表述。
- [x] 修正 `docs/UI_DESIGN.md` 设置章节目录：`9.2.1` → `9.3` → `9.3.1` → `9.4`。
- [x] 合并重复测试类（9 → 4 个类，17 个用例不变）：
  - `WorkbenchLogFilterTest` + `WorkbenchLogLayoutTest` + `WorkbenchLogStreamTest` → `WorkbenchLogTest`；
  - `SessionPaneAgentConfigTest` + `SessionPaneAgentUnavailableTest` → `SessionPaneAgentTest`；
  - `SessionComposerContextTest` + `SessionComposerWorkspaceTest` → `SessionComposerTest`；
  - `WorkspacePanelIconTest` + `WorkspacePanelViewTest` → `WorkspacePanelTest`。
- [x] 整理后跑全量：`& 'D:\apache-maven\bin\mvn.cmd' -o -pl fableui,app -am test`。

## 2026-12-01 · 五项 UI 修复（已提交 `643fe26`）

- [x] Appearance 增加 `Gray / LCD` 字体平滑开关：`AppSettings.Fonts.smoothing`、`SessionFontStyles`、
  `SettingsPane`；旧 `settings.json` 缺字段回 LCD。
- [x] Jump to latest 28×28 → 36×36：`ConversationView.JUMP_BUTTON_SIZE / JUMP_ICON_SIZE`、
  `conversation.css`；`JumpLatestHitAreaTest` 引用常量。
- [x] 滚动条滑块最小 40px：`FScrollBarSkin`、`base.css`；`FScrollBarSkinTest` 横 / 竖均通过。
- [x] Manage agents 去图标并打开设置 Agents：`SessionPane.onManageAgents`、`Workbench.wireSessionPane`；
  `SessionPaneAgentTest` 覆盖。
- [x] 页签关闭不再点亮整枚页签：`FTabBar.TabView` 不挂 `FRows`，pressed 只走页签自己的非关闭分支；
  `FTabBarClosePressTest` 覆盖。
- [x] 全量测试：554 项 / 0 失败 / 0 错误 / 5 跳过（2026-12-02 整理后）。

## 2026-12-30 · 新分支推送每次手动设置远端（工作区未提交）

- [x] 取消无 upstream 时已有 `origin` 自动直推，以及发布对话框沿用 master / main 的远端与已存凭据。
- [x] 发布对话框每次显示空白 URL 输入框；HTTP(S) 远端必填用户名 + 密码 / 令牌；相同 URL 复用已有远端，不同 URL 新增唯一命名远端，不改 master `origin`。
- [x] 测试：`GitPublishBranchTest` 新增 `ensureRemoteForUrl` 两用例，`GitPublishBranchTest` / `I18nTest` 通过；真机走查待做。

## 2026-12-30 · 控制台复制与修饰键防泄漏（`463dd0a` 已提交）

- [x] `TerminalCanvas` 复制 / 粘贴快捷键扩展与 `suppressedTypedCode` 吞掉补发 `KEY_TYPED`；有选区 `Ctrl+R` 复制，`Ctrl+Alt+字母` 吞掉。
- [x] 根因补修：单独按 Ctrl / Alt / Shift / Meta / AltGr 不再产生终端输入（`KeyCode.isModifierKey()` 直接消费，`modifierChar` 拒绝修饰键与控制字符回退，修复按 Ctrl 输出 `^Q`、按 Alt 输出 `^R`）。
- [x] 测试：`TerminalCanvasTest.copyShortcutsDoNotLeakKeysToTerminal` 覆盖复制快捷键、修饰键零字节；`TerminalCanvasTest`、`TerminalConsoleViewTest`、`TerminalKeyEncoderTest` 通过；真机走查待做。

## 2026-12-02 · 三项交互修复（已随 `95c9e4c` / `7e733ee` 提交）

- [x] 页签关闭按钮三次修复：去掉页签的通用 `FRows` / `f-row`，pressed 只走页签自己的非关闭分支；
  正文按下反馈由应用层 `.f-tab:pressed` 单独提供，**必须重置 `-fx-background-insets: 0`**，否则激活页签的
  `0 0 34 0` 顶部线 insets 会让按下色只落在顶部 2px、正文看起来没有反馈；关闭命中区外扩 4px，
  抬手在命中区补 `removeTab`；按下时几何命中区先行，X 槽位永远不点亮正文；close 的
  `MOUSE_PRESSED` 冒泡阶段 `consume()` 阻断 TabView 的选中 / 拖动分支（**不能**阻断 Node 自动传播的内置
  `:pressed`，见 HB-086）；close 自己的 `MOUSE_RELEASED` 用 `closePressed` 补关闭；
  `FTabBarClosePressTest` 7 项通过。
- [x] 文件树双击改单击：文件单击打开页签、目录单击展开 / 收起，双击第二下忽略；
  `FFileTreeInteractionTest` 两项通过。
- [x] 文件树右键菜单：`Open in Explorer`（文件 / 目录）、`Add to current conversation`（仅文件）；
  `Workbench` 接线 `FileActions.reveal` 与 `SessionPane.attachFiles`；菜单回调测试通过。
- [x] 全量测试：通过，0 失败 / 0 错误 / 5 跳过（2026-12-02 关闭按钮截断冒泡后）。

## 待验收 / 待决策

- [ ] **滚动条轨道点击语义**：当前“直接跳到点击位置”，JavaFX 原生是分页；确认是否改回。
- [ ] 真窗口走查：滚动条拖动 / 轨道点击 / 滚轮 / 窄窗；Manage agents 跳转；页签关闭第四轮需真窗口复验
  （按住 X 时只有 X 变色、页签保持原背景，松开正常关闭）。
- [ ] 文件树真机走查：单击打开 / 展开、右键两项动作、附件 chip；确认“打开资源管理器”是否需要
  精确选中文件（当前 `FileActions.reveal` 只打开父目录）。
- [ ] 字体平滑：真窗口 100 / 125 / 150% 缩放与浅色主题；Gray 与 LCD 的彩边 / 锐度取舍。
- [ ] 旧 `settings.json` 未知 `smoothing` 字符串的容错测试（当前 Jackson 会回退整份默认值）。
- [ ] 真窗口拖选含行内代码的列表 / 段落，确认蓝底上下留白一致（离屏探针已通过，仍需肉眼复验）。

## 长期项

- [ ] LICENSE 仍为占位，需选定协议并替换。
- [ ] 便携版手工验收：选文件夹后扫描 / 发送 / 恢复；全新无 JDK 虚拟机复验；只读目录降级。
- [ ] macOS 真机走查：启动、EXTENDED 标题栏、字体回退、高 DPI；可选 jpackage 安装器。
- [ ] 真实 OpenCode / CodeBuddy 的长时间会话恢复、提问与子代理状态回归。
- [ ] 真实高 DPI 与浅色主题下的全站视觉校准（当前多数证据来自暗色离屏截图）。

## 历史

- 2026-11 待办流水与逐项核对：[`archive/TODO-2026-11.md`](archive/TODO-2026-11.md)。
- 当前交接：[`../docs/HANDOFF.md`](../docs/HANDOFF.md)。

