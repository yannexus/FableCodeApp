# FableCode 交接（当前状态）

> 只保留**当前基线、最近完成、未验证项和下一步**。2026-11 及更早的流水见
> [archive/HANDOFF-2026-11.md](archive/HANDOFF-2026-11.md)；逐日细节见 `.mem/YYYY-MM-DD.md`。
> 本文最后更新：2026-12-02。

## 1. 当前基线

- 仓库：`D:\IdeaProjects\FableCode`，分支 `master`，HEAD `95c9e4c`
  （`整理文档与测试，收敛设计真源`，2026-12-02）。
- 构建：`fableui`（可复用 JavaFX 框架，`com.fableui.ui.*`）+ `app`（应用层，`com.fablecode.*`），
  依赖方向 `app → fableui`；JDK 25，JavaFX 27.0.1，Maven 多模块。
- 测试：最近一次全量 `mvn -o -pl fableui,app -am test` 通过（**0 失败 / 0 错误 / 5 跳过**，2026-12-02 关闭按钮截断冒泡后）；定向 `FTabBarClosePressTest` 7 项、`FTabBarPressedStyleTest` 2 项通过。
- 本机 PowerShell 7 下 `mvn`、`java`、`javap`、`git` 不一定在 `PATH`：
  Maven 用 `D:\apache-maven\bin\mvn.cmd`，JDK 用 `D:\jdk-25`，Git 用 `D:\Git\cmd\git.exe`。
- 设置页字体、滚动条皮肤、会话渲染等改动已进入 `643fe26`；文档整理 / 测试合并 / 文件树单击与右键菜单
  已进入 `95c9e4c`；当前工作区只剩页签关闭三次修复与对应文档同步，尚未提交（见 §4）。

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

### 2.5 页签关闭按钮不再点亮整枚页签（2026-12-02 三次修复）

- 首次修复只用 `event.getTarget()` / `pickResult` 判断关闭子树，真实鼠标经按钮皮肤重定向后仍会漏。
- 第二次增加 `closePressActive` 与 `closeShown()` 几何兜底后，真窗口仍复现：根因是页签同时挂了通用
  `FRows`，应用层 `.f-row:pressed` 会把整枚页签刷成 `--sunken`；而 `FRows` 和页签自己的
  `setOnMousePressed` 是两套独立判断，关闭按钮的真实事件链只要漏一次，就会同时出现 X 按下和页签按下。
- 最终修复：页签不再走 `FRows`，不挂 `f-row`；pressed 只在页签自己的“非关闭手势”分支点亮，
  从源头切断 `.f-row:pressed` 的整行 sunken。页签正文的按下反馈改由应用层 `.f-tab:pressed`
  单独提供，并**必须同时写 `-fx-background-insets: 0`**：否则激活页签的 `0 0 34 0` 顶部线 insets
  会继续生效，按下色只画在顶部 2px，正文看起来“没有鼠标效果”。
- 按下判定先用几何命中区：按在 X 槽位（18px 视觉盒外扩 4px）永远不点亮整枚页签，再叠加
  `closePressActive`、`close.isPressed()`、target / pickResult，避免事件链时序导致正文误亮。
- 关闭按钮命中区在 18px 视觉盒外扩 4px：真实鼠标常落在 X 边缘 1–4px 外，此时事件 target 是页签，
  按钮 action 不会触发；按下判定为关闭手势、抬起仍在命中区时补一次 `removeTab`，避免“只吞按下不关闭”。
- 最后一道保险：close 的 `MOUSE_PRESSED` 冒泡阶段 `consume()`，阻止事件到达 TabView 的整枚页签
  pressed；这会截断 `FButton` 自身 action，所以 close 另装 `MOUSE_RELEASED`，用 `closePressed`
  标记补 `removeTab`，并由 `MOUSE_EXITED` 清理标记。真窗口验证：按住 X 页签保持正常激活态，
  松开后页签正常关闭。
- 悬停刚触发、关闭按钮 `mouseTransparent` 尚未复位的帧也覆盖；关闭按钮自身 hover 也接显隐监听，
  避免 X 在指针下消失。
- 回归：`FTabBarClosePressTest` 7 项（pickResult 重定向 / 关闭按钮几何 / 淡入竞态 / 隐藏槽位 /
  X 边缘 2px 按下与抬起关闭 / 页签正文仍正常 pressed / 关闭按钮按下不亮页签且抬起关闭）；
  `FTabBarPressedStyleTest` 2 项断言激活与非激活页签的 pressed 背景都是 `#121317` 且 insets 全为 0，通过。

### 2.6 列表标记与正文间距（2026-12-02，未提交）

- `FMessageBody.MARKER_GAP` 从 2 → 2.5；顶层正文左缘 22 → 22.5，嵌套第二层 42 → 42.5。
- `docs/UI_DESIGN.md` §6.2 与 `FMessageBodyListTest` 的期望值已同步；决策记录见 `.mem/DOC-REVISIONS.md`。

### 2.7 文件树单击与右键菜单（2026-12-02，未提交）

- `FFileTree` 行点击只接受主键 `clickCount == 1`：文件单击即 `onOpen`，目录单击即展开 / 收起；
  双击第二下被忽略，避免重复打开。Enter / Space 行为不变。
- 右键先选中目标行，再按屏幕坐标弹 `FPopover`：文件行有 `Open in Explorer` 与
  `Add to current conversation`，目录行只有前者。
- `WorkspacePanelView` 透传两个回调；`Workbench` 用 `FileActions.reveal` 打开资源管理器，
  附件则切到当前会话页后调用 `SessionPane.attachFiles(List<Path>)`，复用输入器的校验、图片分流、
  `FileAttachment.MAX_FILES = 8` 上限与去重。
- 回归：`FFileTreeInteractionTest` 覆盖单击打开 / 单击展开 / 文件右键菜单回调。

## 3. 当前未验证 / 风险

- **真窗口手感未走查**：滚动条拖动、轨道点击、滚轮、窄窗口；页签关闭真实点击；字体平滑在
  100 / 125 / 150% 与浅色主题下的观感。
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

1. 提交本轮页签关闭三次修复与文档同步（工作树 8 个文件，全量通过，诊断代码已清理）。
2. 真窗口验收页签关闭、滚动条、Manage agents、字体平滑；确认轨道点击语义。
3. 继续真机验收文件树单击 / 右键菜单与附件 chip（代码已随 `95c9e4c` 提交）。
4. 仍未提交的长期项：LICENSE 占位、便携版手工验收、Mac 真机走查。

## 5. 常用入口

- 规范：`docs/README.md`、`docs/DESIGN.md`、`docs/UI_DESIGN.md`。
- 排查：`docs/HARD-BUGS.md`（HB-001–HB-085）。
- 当前待办：`.agents/TODO.md`；历史待办：`.agents/archive/TODO-2026-11.md`。
- 决策：`.mem/DOC-REVISIONS.md`；2026-11 历史：`.mem/archive/DOC-REVISIONS-2026-11.md`。
- 每日流水：`.mem/2026-12-01.md`、`.mem/2026-12-02.md`。

