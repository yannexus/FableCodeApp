# FableCode 交接（当前状态）

> 只保留**当前基线、最近完成、未验证项和下一步**。2026-11 及更早的流水见
> [archive/HANDOFF-2026-11.md](archive/HANDOFF-2026-11.md)；逐日细节见 `.mem/YYYY-MM-DD.md`。
> 本文最后更新：2026-12-02。

## 1. 当前基线

- 仓库：`D:\IdeaProjects\FableCode`，分支 `master`，HEAD `7e733ee`
  （`修复页签按下反馈与关闭按钮命中`，2026-12-02）。
- 构建：`fableui`（可复用 JavaFX 框架，`com.fableui.ui.*`）+ `app`（应用层，`com.fablecode.*`），
  依赖方向 `app → fableui`；JDK 25，JavaFX 27.0.1，Maven 多模块。
- 测试：最近一次全量 `mvn -o -pl fableui,app -am test` 通过（**0 失败 / 0 错误 / 5 跳过**，2026-12-02 关闭按钮截断冒泡后）；定向 `FTabBarClosePressTest` 7 项、`FTabBarPressedStyleTest` 3 项、`FTextSelectionTest` 22 项、`FMessageBodyListTest` 3 项、`FMessageTableTest` 4 项均通过。
- 本机 PowerShell 7 下 `mvn`、`java`、`javap`、`git` 不一定在 `PATH`：
  Maven 用 `D:\apache-maven\bin\mvn.cmd`，JDK 用 `D:\jdk-25`，Git 用 `D:\Git\cmd\git.exe`。
- 设置页字体、滚动条皮肤、会话渲染等改动已进入 `643fe26`；文档整理 / 测试合并 / 文件树单击与右键菜单
  已进入 `95c9e4c`；页签关闭三轮修复已进入 `7e733ee`；当前工作区有 `tab-pressed` 第四轮与
  行内代码选区行高第五轮（6 个源码 / 测试文件 + 文档），尚未提交（见 §2.8 / §2.9 / §4）。

## 2. 最近完成（2026-12-01 至 2026-12-02）

### 2.1 Appearance 字体平滑开关

- `AppSettings.Fonts` 增加 `smoothing`（`GRAY` / `LCD`，默认 `LCD`），旧 `settings.json` 缺字段自动回默认。
- 设置页 `Appearance → Fonts → Font smoothing` 提供两档；`SessionFontStyles` 正式作用域生成全局 `*`
  规则，设置页预览只作用于 `.fx-font-preview *`，保存后才替换。
- 相关：`SessionFontStyles`、`SettingsPane`、`I18nKeys`、`messages*.properties`、`AppSettingsFontsTest`、
  `SettingsStoreTest`、`FontCatalogTest`。

### 2.2 Jump to latest 放大

- 28×28 → **36×36**，箭头 14 → 16，投影层 36×36，右下边距 14，CSS 圆角 18。
- `ConversationView.JUMP_BUTTON_SIZE / JUMP_ICON_SIZE` 为生产常量；`JumpLatestHitAreaTest` 与
  `ConversationActivityTest` 均改为引用常量。

### 2.3 滚动条滑块最小长度

- 新增 `FScrollBarSkin` 替换所有 `.scroll-bar` 默认皮肤：滑块下限 **40px**，短轨道最多占一半；
  省略两端箭头，保留轨道点击、拖动、方向键 / Home / End / PageUp / PageDown。
- `base.css` 的 `.scroll-bar` 设 `-fx-skin`，覆盖 `ScrollPane`、`ListView`、`TextArea`、`ComboBox`。
- 注意：**轨道点击目前是“直接跳到点击位置”**，与 JavaFX 原生分页不同；用户尚未确认是否保留。
- 相关：`FScrollBarSkin`、`base.css`、`FScrollBarSkinTest`（横 / 竖 2 项均通过）。

### 2.4 Manage agents 菜单

- Agent chip 浮层最后一项去掉前置图标，点击执行 `onManageAgents`，打开设置页 Agents 分区。
- 回调由 `Workbench.wireSessionPane` 注入；`SessionPane` 每次展开前重建菜单，避免捕获旧值。
- 相关：`SessionPane`、`Workbench`、`SessionPaneAgentTest`。

### 2.5 页签关闭按钮不再点亮整枚页签（2026-12-02 三次修复 + 第四轮）

- 首次修复只用 `event.getTarget()` / `pickResult` 判断关闭子树，真实鼠标经按钮皮肤重定向后仍会漏。
- 第二次增加 `closePressActive` 与 `closeShown()` 几何兜底后，真窗口仍复现：根因是页签同时挂了通用
  `FRows`，应用层 `.f-row:pressed` 会把整枚页签刷成 `--sunken`；而 `FRows` 和页签自己的
  `setOnMousePressed` 是两套独立判断，关闭按钮的真实事件链只要漏一次，就会同时出现 X 按下和页签按下。
- 第三次修复：页签不再走 `FRows`，不挂 `f-row`；页签正文的按下反馈改由应用层选择器单独提供，
  并**必须同时写 `-fx-background-insets: 0`**：否则激活页签的 `0 0 34 0` 顶部线 insets
  会继续生效，按下色只画在顶部 2px，正文看起来“没有鼠标效果”。
- 按下判定先用几何命中区：按在 X 槽位（18px 视觉盒外扩 4px）永远不点亮整枚页签，再叠加
  `closePressActive`、`close.isPressed()`、target / pickResult，避免事件链时序导致正文误亮。
- 关闭按钮命中区在 18px 视觉盒外扩 4px：真实鼠标常落在 X 边缘 1–4px 外，此时事件 target 是页签，
  按钮 action 不会触发；按下判定为关闭手势、抬起仍在命中区时补一次 `removeTab`，避免“只吞按下不关闭”。
- 第四轮（**当前未提交**）：第三次的 `consume()` 并不能阻止整枚页签变色的真正原因，是 JavaFX 内置
  `:pressed` 会在主键按下时由 `Node.preprocessMouseEvent` 自动沿父链置位，且不看 `consume()`。
  页签正文按下改用自定义 `:tab-pressed`（`FTabBar.TAB_PRESSED` + `.f-tab:tab-pressed`），
  关闭按钮继续用自身 `:pressed`。详见 `docs/HARD-BUGS.md` HB-086。
- 回归：`FTabBarClosePressTest` 7 项（pickResult 重定向 / 关闭按钮几何 / 淡入竞态 / 隐藏槽位 /
  X 边缘 2px 按下与抬起关闭 / 页签正文仍正常 `tab-pressed` / 关闭按钮按下不亮页签且抬起关闭）；
  `FTabBarPressedStyleTest` 3 项断言激活与非激活页签的按下背景都是 `#121317`、insets 全为 0，
  以及真实主键按 X 后页签背景不含 sunken，通过。

### 2.6 列表标记与正文间距

- `FMessageBody.MARKER_GAP` 从 2 → 2.5；顶层正文左缘 22 → 22.5，嵌套第二层 42 → 42.5。
- `docs/UI_DESIGN.md` §6.2 与 `FMessageBodyListTest` 的期望值已同步；决策记录见 `.mem/DOC-REVISIONS.md`。

### 2.7 文件树单击与右键菜单

- `FFileTree` 行点击只接受主键 `clickCount == 1`：文件单击即 `onOpen`，目录单击即展开 / 收起；
  双击第二下被忽略，避免重复打开。Enter / Space 行为不变。
- 右键先选中目标行，再按屏幕坐标弹 `FPopover`：文件行有 `Open in Explorer` 与
  `Add to current conversation`，目录行只有前者。
- `WorkspacePanelView` 透传两个回调；`Workbench` 用 `FileActions.reveal` 打开资源管理器，
  附件则切到当前会话页后调用 `SessionPane.attachFiles(List<Path>)`，复用输入器的校验、图片分流、
  `FileAttachment.MAX_FILES = 8` 上限与去重。
- 回归：`FFileTreeInteractionTest` 覆盖单击打开 / 单击展开 / 文件右键菜单回调。

### 2.8 页签关闭按下反馈隔离（2026-12-02 第四轮，未提交）

- 用户反馈：按住 X 时整枚页签仍有按下底色，要求按下效果只对关闭按钮生效。
- 根因见 §2.5 第四轮与 HB-086：Node 的内置 `:pressed` 会自动沿祖先传播，`consume()` 拦不住。
- 改动：`FTabBar.TAB_PRESSED` 改为自定义 `tab-pressed`；`interactions.css` 选择器改为
  `.f-tab:tab-pressed`；关闭按钮保留自身 `:pressed`。
- 回归：`FTabBarPressedStyleTest#closePressDoesNotPaintTabSunken`（真实 `primaryButtonDown=true`），
  以及原 2 项按下底色用例，共 3 项通过；`FTabBarClosePressTest` 7 项通过。

### 2.9 行内代码选中行垂直居中（2026-12-02 第五轮，未提交）

- 用户反馈：会话内容拖选时仍有个别行文字没有落在蓝色选区背景的垂直中间。
- 根因：混排行盒被 Consolas 12.5 的行内代码撑高约 2.14px，而 `FTextSelection.BAND_SLACK` 仍是
  2.5，`clampBand` 判定“未超出正常抗锯齿余量”，于是高亮带比纯文字行多出一截下方留白。
  纯文字行带高 `19.78px`（正文行高 17.78 + 顶部内缩 2），混排行 `21.92px`。
- 修复：`BAND_SLACK` 2.5 → 0.5，仍只截「正文 + 行内代码」混排 TextFlow；混排行与纯文字行统一为
  `正文行高 + 2px`。详见 `docs/HARD-BUGS.md` HB-087。
- 回归：`FTextSelectionTest#inlineCodeKeepsHighlightCenteredOnBodyText` 改为加载真实主题 / 组件 /
  页面 CSS，修复前失败（期望 `19.7802734375`，实际 `21.91650390625`），修复后通过；
  `FTextSelectionTest` 22 项、`FMessageBodyListTest` 3 项、`FMessageTableTest` 4 项通过。

## 3. 当前未验证 / 风险

- **真窗口手感未走查**：滚动条拖动、轨道点击、滚轮、窄窗口；页签关闭真实点击（第四轮只做了离屏 /
  事件级验证，需再按一次确认 X 上只有 X 变色）；行内代码选区行高只在离屏探针 + 事件级测试中验证，
  需真窗口拖选扫一眼；字体平滑在 100 / 125 / 150% 与浅色主题下的观感。
- **页签按下态是自定义伪类**：离屏截图 `-Dfablecode.shot.force` 需写 `.f-tab:tab-pressed`；
  `.f-tab:pressed` 已不再匹配（历史截图指令只作追溯）。
- **文件树新交互未真机验收**：单击打开 / 展开、右键菜单、`Open in Explorer`（文件当前打开父目录，
  不是 Explorer 的“选中文件”语义）、`Add to current conversation` 的附件 chip 与切页签效果。
- **滚动条轨道点击语义**：当前直接跳转，原生 JavaFX 为分页；需用户确认后再决定是否改回。
- **旧 `settings.json` 容错**：缺 `smoothing` 已验证回 LCD；未知枚举字符串会让 Jackson 回退整份设置，
  尚未补容错测试。
- **FScrollBarSkin 监听**：`value` 监听随 `dispose` 摘除；其余 min / max / visible / orientation 监听
  只 requestLayout，不持有皮肤，暂未清理。
- **文档 / 测试整理**：历史交接、待办、审计已移入归档，重复测试类已合并，已随 `95c9e4c` 提交。
- `docs/UI_DESIGN.md`、`docs/DESIGN.md` 的旧 Swing 实现段已删除；剩余 Swing 字样只用于
  “不要照搬 Swing”的对照说明。

## 4. 下一步

1. 提交本轮 `tab-pressed` 与行内代码选区修复 + 文档同步（工作树 6 个源码 / 测试文件 + 文档，定向测试通过）。
2. 真窗口验收页签关闭：按住 X 时只有 X 按下、页签保持原背景；松开正常关闭。真窗口拖选含行内代码的列表行，
   确认蓝底上下留白一致。再走滚动条、Manage agents、字体平滑；确认轨道点击语义。
3. 继续真机验收文件树单击 / 右键菜单与附件 chip（代码已随 `95c9e4c` 提交）。
4. 仍未提交的长期项：LICENSE 占位、便携版手工验收、Mac 真机走查。

## 5. 常用入口

- 规范：`docs/README.md`、`docs/DESIGN.md`、`docs/UI_DESIGN.md`。
- 排查：`docs/HARD-BUGS.md`（HB-001–HB-087）。
- 当前待办：`.agents/TODO.md`；历史待办：`.agents/archive/TODO-2026-11.md`。
- 决策：`.mem/DOC-REVISIONS.md`；2026-11 历史：`.mem/archive/DOC-REVISIONS-2026-11.md`。
- 每日流水：`.mem/2026-12-01.md`、`.mem/2026-12-02.md`。

