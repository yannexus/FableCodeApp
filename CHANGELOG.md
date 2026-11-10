# 变更记录

## 2026-11-10 · 补：HTML 原型浮层状态归零（同步收尾）

- 上一轮同步后复查，原型里还剩 3 处**绕过 `Popover` 组件**直接写 `hidden = true`：
  `01-conversation.js`（进入 running / waiting 时收起 agent / model 面板）、
  `04-tabs.js`（切换会话页签时收起详情面板）。面板虽然看不见，但 `aria-expanded`、
  `.is-active` 当前行、组件 `active` 指针与 `ResizeObserver` 都留在展开态，
  场景级键盘导航还会点到已经隐藏的菜单行。
- 三处改走 `Popover.hide(...)`；`00-core.js` 的 `close()` 改为**幂等**（不再因面板已 hidden 就提前返回），
  `hide()` 增加「尚未 attach」的兜底。位置 / 方向 / 开关逻辑至此**只剩组件里一套**，
  与 Java 侧 `FPopover.hide()` 的单一状态真源一致。
- 验收（无头 Edge + CDP）：原 25 条断言全过，新增 4 条状态归零断言也全过——
  运行中禁用芯片后面板隐藏且 `aria-expanded=false` / 无 `.is-active` / `isOpen=false`、
  Enter 不再选中隐藏菜单行、切换页签收起详情面板、`closeAll()` 能清理外部隐藏写入；
  全流程零 JS 异常。`Popover.version` 升到 4 作为无缓存重载哨兵。
- 文档：`UI_DESIGN.md` §4.4 原型同步段补「收起只走组件 API」的约束。

## 2026-11-10 · 同步 HTML 原型（浮层组件化 / 弹窗子窗口 / 按下态）

- **背景**：本轮 Java 侧连续改判了弹窗与浮层形态，而 `design/ui-prototype.html` 是视觉基线，
  还停留在「场景内卡片弹窗 + 每个浮层各写一套开关」的旧版，基线本身已过时。
- **浮层**：新增 `design/prototype/js/00-core.js` 的 `Popover` 组件（对应 `FPopover`）——
  `attach(trigger, pop, {placement, group, beforeShow})`、唯一 `place()`（左缘对齐 + 4px + 翻面夹窗）、
  再点收起、点外部 / Esc 关闭、`.is-active` 当前行 + 场景级键盘导航、`ResizeObserver` 跟随锚点。
  迁移三个芯片（ABOVE / composer 互斥）、项目与分支浮层、Details、页签「更多」菜单与右键菜单；
  `06/03/04-conversation/03-shell` 的硬编码 `bottom:32px / left / top` 全部删除，
  位置只剩组件里一套。移除 DOM 依赖：面板统一挂到窗口根节点（fixed），不再受各自祖先 overflow 影响。
- **弹窗**：两个 `.modal` 加 40px 窗口标题栏（标题 + 仅关闭按钮），`.m-title` 从正文移走，
  head 只留语义图标 + 副标题；遮罩改为相对 `.app` 的 `top:40px`，只压暗内容区、不盖主窗口标题栏；
  标题栏可拖动（pointer 事件 + transform）、窗口可 `resize`、高上限 `86vh`、操作行 sticky。
  新增 `?view=main|dialog` 复现 Java 侧「主图 + `-dialog1.png`」两张评审图。
- **按下态**：`01-tokens.css` 补 `--warning-soft-strong`（18%）；`09-buttons.css` 把
  `.btn-project / .btn-branch / .btn-details / .btn-log / .btn-dtab` 的 `--b-bg-a` 从 `transparent`
  改为 `--sunken`，`.btn-jump` 从 `--warning-faint` 改为 `--warning-soft-strong`，与 Java 侧取值一致。
- **验证**（无头 Edge + CDP，`target/smoke/proto-check.mjs`，不入库）：真实点击量到
  `间距 4.0 / 左缘偏差 0` 且连开 3 轮稳定；再点收起、三次重开、同组互斥、无时间窗依赖、
  Esc、`.is-active` 且不抢焦点、Details 下弹 4.0；弹窗标题栏 / 只留关闭按钮 / 标题只出现一次 /
  压暗不盖标题栏 / `view=main` 主图；全流程零 JS 异常。
  **两个原型专属坑**：① `offsetWidth/Height` 是整数，量卡片要用 `getBoundingClientRect()`，
  否则间距 4→4.5；② `[hidden]` 刚摘掉时几何可能还是 0×0，必须强制同步布局并连着两帧校正，
  否则卡片被夹到窗口底部。③ `file://` 子资源会走内存缓存，验收脚本加版本哨兵 + 忽略缓存重载。

## 2026-11-10 · 浮层改成场景内浮层（不再用 Popup 窗口）

- **现象**：上一版把切换收进组件、也去掉了抢焦点，但用户手测仍关不掉。
- **复现**（`target/smoke/RealClickProbe`，真实鼠标）：浮层打开后点芯片，
  **主场景和浮层场景都收不到事件**，按钮 action 计数停在 1 —— 事件在系统层就没进来。
- **根因（两处叠加，都是「可命中区域」比视觉大）**：
  1. `Popup` 是独立窗口，窗口比卡片大一圈（阴影留白 32px + effect 溢出 17px，实测窗口 286×395 / 卡片 240×346），
     底部那段透明区正好压在芯片上（芯片顶边 656、卡片底 652、窗口底 ~685），点击落在透明区被窗口吃掉；
  2. 即便改成场景内，`DropShadow` 也会**放大节点的可命中区域**（卡片 346 高、可命中区 379 高），
     阴影照样罩住芯片 —— 实测改为场景内后第一次复测，点击目标仍是我们自己的 `VBox`。
  验证方法：把窗口整体上移 44px 让开芯片后，真实点击立刻恢复 `true→false→true`（action 1→2→3）。
- **改法**：
  - `FPopover` 从 `Popup` 改成 `StackPane`：展开时挂到窗口根节点（`managed=false` + `relocate`），
    收起摘掉；`isShowing()` 自己维护。**不再有第二个 OS 窗口**，窗口层的点击吞并、焦点、层级问题一次性消失。
  - 阴影拆成独立一层 `.f-popover-shadow`（`mouseTransparent`），卡片本身不挂 effect，可命中区域 == 视觉边界。
  - 位置一次算准：卡片左缘对齐锚点、纵向 4px，放不下翻面并夹进窗口；首帧文本排版未定稿 → 下一帧再摆一次。
- **验证**：真实鼠标连点三次 `showing=true→false→true`、action `1→2→3`、间距恒 **4.0**；
  行为探针（3 轮打开 / 二次关 / 三次开 / 互斥 / 700ms 慢点击 / Details 下弹 4.0 / Esc 关闭）全过；
  `mvn -o test` 124 通过；25 张场景图逐像素零差异。
- **文档**：`UI_DESIGN.md` §4.4 改为「场景内浮层 + 阴影独立层」，并补「窗口层行为必须用真实鼠标验」的验收口径。

- **补：跟随锚点**。改成场景内节点后，位置只在展开那一刻算一次——窗口缩放、输入器长高把芯片顶上去、
  侧栏折叠都会让卡片脱离锚点（`Popup` 时代窗口坐标同样是死的，只是没人注意）。展开期间挂
  `anchor.localToSceneTransformProperty()` 与承载层 `layoutBounds` 两个监听重摆，收起即摘。
  实测窗口 680→760、芯片屏幕 y 656→736，间距仍 4.0；真实点击 1→2→3 与行为探针全部无回归。

## 2026-11-10 · 浮层改「不抢焦点」，修真实鼠标下二次点击失效

- **现象**：上一次改动后，合成事件测试全过，但真实鼠标点 agent / model / perm 芯片仍关不掉面板。
- **复现**（`target/smoke/RealClickProbe`，Robot 真实点击）：
  `点击后 1: showing=true action次数=1 popupFocused=true` → `点击后 2: showing=true action次数=1`：
  第二次点击**根本没进程序**（action 计数不增），所以不是切换逻辑的问题。
- **根因**：`focusFirst()` 对浮层第一行 `requestFocus()`，浮层窗口因此成为活动窗口；
  Windows 会把之后发往主窗口的点击判给这个 popup，而组件已经 `setAutoHide(false)`，
  没人再处理这些点击 → 触发按钮收不到 action，面板看起来「点不掉」。
  合成事件是直接派发到节点的，绕过了窗口层，所以测不出来——这是上一轮「自测通过、实机失败」的原因。
- **改法**：
  - 删掉 `focusFirst()`，浮层窗口不再请求焦点（`card.setFocusTraversable(false)`）；
  - 当前行高亮改用 `:active-item` 伪类（`base.css` 里与 `:focused` 同一套配色），观感不变；
  - 键盘导航（Esc / ↑↓ / Home / End，浮层有焦点时还有 Enter / 空格）改挂**锚点场景**的
    `KEY_PRESSED` 过滤器，不再依赖浮层焦点。
- **验证**：Robot 真实点击三次 `showing=true → false → true`、action 计数 1 → 2 → 3、
  第二次点击后 `popupFocused=false`；行为探针 3 轮间距仍恒 4.0、互斥 / 慢点击 / 下弹全部通过；
  `mvn -o test` 124 通过；25 张场景图逐像素零差异。
- **文档**：`UI_DESIGN.md` §4.4 增「浮层绝不抢窗口焦点」及其实测理由。

## 2026-11-10 · FPopover 收敛为「按钮 + 面板」组件，修间距漂移与二次点击

- **背景**：用户报两处回归——① 权限浮层离芯片的间距时大时小；② 三个芯片「再点一次」关不掉。
- **根因 1（间距）**：`showAbove` 只在 show 的**同一帧**按实测卡片对齐一次，而首帧卡片高度还没定稿
  （真实工作台里首次量到 374，定稿 346，样式表 + 文本排版要等一个脉冲），误差 28px 被永久留在间距里。
  实测：首次打开 `gap=4 → +1 帧 32`，后续打开都正常 → 用户看到的就是「时大时小」。
- **根因 2（开关）**：`showAbove` 的 `if (isShowing()) { hide(); return; }` 分支**不消费**按下记录，
  残留记录让 300ms 内的下一次点击被误判成「关闭」→ 第三次点打不开；同时 `trackOutsidePress` 用
  `isShowing()` 守卫，若 `Popup.autoHide` 在按下阶段先收起浮层，记录就丢了 → 随后重新打开（点不关）；
  判定还依赖 300ms 时间窗，慢点击必失效。
- **改法：把「触发按钮 + 面板」整合成一个组件**：新增 `FPopover.attach(Node, Placement)`，
  方向 `Placement.ABOVE / BELOW` 在绑定时固定；`onBeforeShow(Runnable)` 在展开前重建内容；
  `group(name)` 让同组浮层互斥。调用点不再写 `setOnAction`、不再判断 `isShowing()`、不再手算坐标。
- **位置只有一套实现**：`open()` → `place()`，卡片左缘对齐锚点左缘、纵向 4px，首选侧放不下翻另一侧再夹屏；
  show 之后按实测几何对齐**两次**（同步 + 下一帧），期间 `opacity 0→1` 遮住跳动。
- **开关自己接管**：`setAutoHide(false)`，场景 `MOUSE_PRESSED` 过滤器负责收起并记下「这一下按的是不是
  当前面板的锚点」，触发按钮的 action 随后到达并消费记录；浮层没开时的任何按下都会清掉残留。
  去掉 300ms 时间窗（按住 700ms 再松手实测仍能关闭）。
- **迁移**：`SessionPane`（三个芯片 + Details）、`FSelect`、页签「更多」菜单、Git 分支条全部改用 `attach`；
  FSelect 自己的 `toggle()` 里的 `isShowing()` 分支删除。
- **验证**：真实 Workbench 探针（`target/smoke/PopBehaviorProbe`，不入库）连开 3 轮：打开当帧 / +1 帧 /
  +250ms 间距恒为 **4.0**；二次点击关闭、三次点击重新打开；打开 perm 后点 agent → perm 自动收起、
  agent 间距 4.0；按住 700ms 慢点击关闭；Details 向下弹间距 4.0 且可切换。
  `mvn -o test` **124 通过 / 4 跳过**；24 场景重拍 **25/25 与上一轮逐像素一致**（浮层不在静态场景里）。
- **文档**：`UI_DESIGN.md` §4.4 改写为「浮层 = 触发按钮 + 面板」的组件约定（位置、两帧校正、接管 autoHide、分组）；
  §6.3、§8.2 改为 `attach` 表述。

## 2026-11-10 · 按下态回归修正 + 浮层统一「再点一次收起」

- **背景**：① 用户反馈所有按钮的鼠标状态色不正常、尤其是按下态；② 要求全站浮层都能再点触发按钮关闭。
- **按下态（根因两条）**：
  1. 深色主题的 `-fx-fablex-surface-pressed` 是 `#2E313A`，比悬停 `#2A2D35` **更亮**——按下反而「浮起来」。
     按原型 `.btn:active{background:var(--sunken)}` 改成 `#121317`，`-fx-fablex-title-button-pressed` 同档。
     影响面：`FButton` 全部变体、`FIconButton`、`FTitleBarButton`、`FSegmentedControl`、`FSelectTrigger`、`FNavItem`。
  2. 输入器芯片 / 会话头 Details / 标题栏项目切换 / 分支条 / 审批跳转胶囊的 `:hover` 写在 `pages/*.css`，
     按下规则只在 `base.css` —— 同特异性（类 + 伪类）下后加载的悬停把按下压掉，**按下去和悬停一个色**。
     按下态按既有约定补进 `pages/interactions.css`（最后加载）。补充 `-fx-fablex-warning-soft-strong`（18%）作为胶囊按下档。
     `.f-tab-close` 补 `:pressed`（原来被自己的 `:hover` 盖住）。
- **浮层**：「再点一次触发按钮收起」下沉到 `FPopover.show(Node)` / `showAbove(Node)`——组件记住「这次 show 之前
  那一下按在哪个节点上」，按的是同一个锚点就只关闭、不重开；换锚点则正常展开。删掉上一轮临时加的 `toggleAbove`，
  `SessionPane` 三个芯片改回 `showAbove`。`Workbench.showTabMenu` 每次 `new FPopover()` 改成复用实例
  （否则新实例不认识「自己刚被关掉」），`FSelect` / 分支条 / Details 原本就复用实例，无需改动。
- **验证**：全站扫描探针 `PressStateScan`（不入库）遍历 `standard / settings-agents / permission / drawer`
  四个场景共 203+203+190+203 个可悬停控件，强制 `:hover` 与 `:pressed` 后比对底色：
  **「按下变亮」归零**，剩下的「无按下反馈」只有滚动条滑块（54）与面板 / 抽屉拖拽带（12），都不是按钮。
  浮层切换探针 6 条断言全过（同芯片再点关闭、换锚点正常开、`show` 与 `showAbove` 行为一致）；
  24 场景（含 `settings-invalid-dialog1`）逐像素 **25/25 与上一轮完全一致**（静态图不含按下态，符合预期）。
  强制按下态出图用于目视：芯片按下 `#121317`、边框 `--border-strong`、文字升主文字色。
- **文档**：`UI_DESIGN.md` §4.4 补「按下统一比悬停深一档 / 页面级悬停必须配按下 / 浮层切换属组件行为」；
  §6.3、§8.2 各补一句「再点一次收起」。

## 2026-11-10 · 弹窗改成真实的模态子窗口（删掉 FModal）

- **背景**：上一版把弹窗画成场景内的卡片，再自己拼一条标题栏（`FModalTitleBar`）来实现「像窗口」。它拖不出主窗口、
  没有自己的焦点与生命周期——用户在设置页想把编辑弹窗挪开看底下的表格时立刻露馅。要求是「真的 `FxWindow` 子窗口」。
- **新增 `com.fablecode.ui.dialog.FxDialog`**：`Stage` + `initOwner` + `WINDOW_MODAL` + `StageStyle.EXTENDED`，
  壳直接复用 `FxWindow.attach`（标题栏就是 `FTitleBar`，拖动 / 关闭 / Alt+F4 由 `HeaderBar` 原生处理）。
  只保留关闭按钮（隐藏最小化 / 最大化）；可调整大小，最小宽 = 初始宽，高上限 = 屏可视高 86%，超出正文滚动。
- **尺寸坑（实测）**：`stage.sizeToScene()` 在 show 之前是**空操作**（会把宽高设成 `NaN`），
  所以尺寸要在 show 前自己算：内容宽 + EXTENDED 隐形边框（左右 8、上下 4，与 `FxApp` 的场景换算一致）。
- **压暗**：打开期间给 `Workbench.overlay` 加 `.f-dialog-dim`（内容区压暗、标题栏不压），关闭即摘掉；
  输入拦截本身由系统模态负责，压暗层 `mouseTransparent`，不靠它挡点击。
- **样式继承**：子窗口 `setAll(owner.getScene().getStylesheets())` —— 4 张主题 + 7 张页面，只拷主题表单排版全丢。
- **迁移**：`AgentEditDialog` 与设置页三处确认框（删除 / Check command / 保存冲突）+ 预览用校验态弹窗全部换成 `FxDialog`；
  **删除** `FModal`（584 行）、`FModalTitleBar`（228 行）与 `base.css` 的 `.f-modal*`（含上一版自绘标题栏），
  新增 `.f-dialog*`。`Workbench.overlay` 从「弹窗宿主」降级为纯压暗层。
- **验收改动**：`-Dfablecode.shot` 是离屏渲染，子窗口不在主场景里。该模式下 `FxDialog` 不上屏、只排版，
  由 `FxApp` 追加渲染 `<name>-dialog1.png`，主图仍带压暗——`settings-invalid` 从此是**两张图**。
- **验证**：`mvn -o test` **124 通过 / 4 跳过**；24 场景重拍后 23 个逐像素完全一致，
  `settings-invalid` 差异 bbox 恰为原弹窗卡片 (432,239)-(992,693)，其余像素 0 变化；
  探针 `target/smoke/DialogProbe.java`（不入库）量到 owner / `WINDOW_MODAL` / `EXTENDED` / 居中偏移 0,0 /
  标题栏 40 / 压暗开与关的像素差（(23,24,28) → (13,14,18)）/ × 与 Esc 双向关闭链路。
- **文档**：`UI_DESIGN.md` §9.2.1 整节重写（弹窗形态从「场景内整体面板」改为「真实 owned 模态子窗口」）。

## 2026-11-10 · 会话索引：左栏会话列表接真实历史

- **背景**：生产环境的左栏会话列表一直是空态——会话只活在页签里，关掉就再也找不回来。
- **索引**（`com.fablecode.session`）：`data/sessions.json` 只存 `id / title / agent / cwd / createdAt / updatedAt`，
  **不存对话正文**——正文归 Agent 侧，FableCode 再存一份就会和 Agent 的上下文分叉。
  写入用同目录 `.tmp` + `ATOMIC_MOVE`；文件缺失或损坏一律回退空表并记一条日志（索引坏了不该让界面起不来，
  下一次活动会用有效内容覆盖）；上限 200 条，按最近活动倒序，超出丢最久未动的。
  写入发生在会话开始与每轮收尾（一天几十次、文件 ≤ 20KB），因此同步写，不排线程池。
- **标题**：取首条提示词的首个非空行，截断到 80 字（多行需求 / 堆栈直接贴进来不会把列表撑爆）。
- **时间**：`SessionTimeFormat` 相对格式 `Now` / `Nm ago` / `Nh ago` / `Yesterday` / `MM-dd`（跨年补年份），
  纯函数、按系统时区格式化。
- **接线**：`SessionController` 在 `Started`（带提示词）与每轮收尾（只刷时间）上报 `SessionActivity`；
  `Workbench` 在生产启动时装载索引、每次活动后刷新左栏；预览路径不碰索引（24 场景仍走 fixture）。
- **i18n**：新增 5 个 key（时间三档 + Yesterday + 占位标题），中英双份。
- **验证**：`mvn -o test` **124 通过 / 4 跳过**（新增 `SessionIndexTest` 9、`SessionTimeFormatTest` 4）；
  `check-i18n.ps1` 通过；24 个评审场景逐像素 **24/24 完全一致**；探针 `target/smoke/SessionsProbe.java`
  （不入库）预置 3 条索引启动真实 `Workbench`，切到会话面板截图确认标题 / Agent / `Now`·`3h ago`·`Yesterday` /
  `Ready` 全部正确。
- **未做（如实登记）**：点历史行只打开一个**新**会话页签（沿用标题与 Agent），不恢复对话——
  `AcpClient` 只有 `session/new` / `prompt` / `cancel`，没有 `session/load`。登记为 HANDOFF **D-016**。
  列表行状态固定 `Ready`：历史条目没有实时运行态。
- **文档**：`UI_DESIGN.md` §5.3 补实现落点与范围；`HANDOFF.md` 增 D-016、补能力表行、更新测试数；
  `.agents/TODO.md` 勾掉会话列表数据源。

## 2026-11-10 · Agent 增删改弹窗：设置页从「只能拨开关」到「能维护目录」

- **背景**：上一版把 Save 接到了 `acp.json`，但工具栏的 Add / Edit / Delete 仍是视觉态——连新增一个 Agent 都做不到，
  改 id、改 command、加环境变量只能手改文件。
- **草稿模型换代**：设置页不再持「表格行 + enabled 草稿表」，改持一份 `AcpConfig`，表格行只是它的投影
  （`AgentCatalog.rowsOf`）。开关 / Default 单选 / 增删改都直接改配置，保存时整份交给仓库——
  这样新增条目才能带上 command / args / env，而 Endpoint 仍然是展示串、永远不反解。
  随之删掉 `AgentCatalog.withEdits`（合并方向反了），`AgentSaver` 改签名 `save(AcpConfig, overwrite)`。
- **`AgentEditDialog`（新）**：id / displayName / command（带 `Check command`）/ args（每行一个，不按空格拆）/
  env（KEY / Value / Remove + Add variable）/ enabled。id + displayName 用 50/50 网格（`FModal` 内容区上限 420px，
  单列会顶出滚动条把 Enabled 挤到折线以下）。校验在点主行动时跑：必填、`isValidId`、id 唯一，
  错误挂字段下方、保留输入、不关弹窗。
- **`AgentCommandResolver`（新）**：在 `PATH` / `PATHEXT` 上找可执行文件，**只查不执行**——配置里的 command 是用户输入，
  不能当执行入口。纯函数，4 项单测。
- **校验单一真源**：`AcpConfigRepository` 暴露 `isValidId` / `argMaxLength`，界面与落盘用同一套正则与上限，
  不会出现「界面放过、仓库打回」。
- **删除与改 id 的连带规则**：删掉的正好是默认项 → 回退到第一个启用项（全禁用则取第一个）；改 id 时默认项跟着改；
  删到空 → 切空态；所有改动仍需 `Save` 才落盘。
- **预览零变化**：`PreviewFixtures.agentsConfig()` 把原来的行改成 profile，端点文本按 `command + args` 逐字符还原
  （`opencode` + `[acp]` → `opencode acp`），24 个评审场景逐像素 **24/24 完全一致**。
- **验证**：`mvn -o test` **110 通过 / 4 跳过**（新增 `AgentEditDialogTest` 4、`AgentCommandResolverTest` 4、
  `AgentCatalogTest` 扩到 6）；`check-i18n.ps1` 通过；端到端探针 `target/smoke/AgentCrudProbe.java`（不入库）
  跑通新增落盘（含 args / env）、改 id + 改名后 command / args / env 原样保留、重名被拦且弹窗不关、
  `Check command` 命中真实路径、删除回退默认项、删空切空态。
- **文档**：`UI_DESIGN.md` §9.2 补弹窗实现落点与范围收窄、§9.3 改写「尚未接线」；`HANDOFF.md` 增 **D-015**
  （transport / HTTP 组 / Protocol / Test connection 未实现，因 `AgentProfile` 无对应字段）、更新测试数与能力表；
  `.agents/TODO.md` 勾掉弹窗项并列出偏差。

## 2026-11-10 · 阶段 B 第 4 项：设置页读写（acp.json 落盘）

- **保存链路**：`AcpConfigRepository.save(file, config, expectedModifiedAt)` —— 校验（id 形态 / 唯一、command 必填、
  args ≤512、默认项必须存在）→ 与加载时记下的 mtime 比对，不一致抛 `AcpConfigConflictException` 且**不写盘** →
  同目录写 `acp.json.tmp` 后 `ATOMIC_MOVE` 替换（不支持原子移动时退化普通替换）→ 覆盖前把旧文件复制成
  `acp.json.bak`，返回新 mtime。另加 `isWritable`（沿父链找已存在目录）/ `lastModified`。
- **目录映射**：新增 `ui/shell/AgentCatalog`，把 `Workbench.loadAgentCatalog` 里的 profile→行 映射搬出来，
  并提供 `withEdits(rows, defaultId)`：**只回写 displayName / enabled / defaultAgent**，
  command / args / env 原样保留——表格的 Endpoint 是 `command + args` 的展示串，反解会在含空格路径上出错。
- **设置页**：Enabled 开关与 Default 单选钮可交互（`FRadioDot.clickable/onSelected`）并置脏；Save 走
  `AgentSaver` 回调（`SAVED` / `CONFLICT` / `FAILED`）；失败保留草稿并在页脚显示危险色原因（新增
  `.fx-settings-error`）；冲突弹 Overwrite / Reload / Cancel（默认 Cancel，覆盖是中性按钮不是主按钮）；
  Cancel 回到上次保存；页头 `Reload` 重读磁盘；只读态禁用开关与单选（原型 `.is-locked .radio-dot{opacity:.55}` 早就画了，之前漏实现）。
- **Workbench**：`saveAgentConfig` 成功后刷新 Agent 目录 / 默认 Agent / 已打开会话页的 Agent 选择器；
  `AcpConfigRepository.isWritable` 为假时直接进只读态（放在 `setAgentsState` 之后，避免被场景状态覆盖）。
- **i18n**：新增 5 个 key（`save_failed` / `conflict_title` / `conflict_body` / `overwrite` / `reload_failed`），
  两份 properties 同步；`check-i18n.ps1` 通过。
- **验证**：`mvn -o test` **102 通过 / 4 跳过**（`AcpConfigRepositoryTest` +7、`AgentCatalogTest` +4）；
  探针端到端跑通「切开关 → 脏 → 保存落盘」「外部改 mtime → 不写盘 + 保留草稿 + 弹窗」「点 Default → 保存后
  defaultAgent=qwen」；24 个评审场景重跑，只有 `settings-readonly` 差 448px（只读态单选变淡，属补齐原型）。
- **未做**：新增 / 编辑 / 删除 Agent 的弹窗仍是视觉态（`showAgentEditInvalid` 只覆盖校验演示），
  表格暂只能改 name / enabled / default；产物不落 `settings.json`（最近工作区 / UI 状态仍无持久化）。

## 2026-11-10 · 左栏滚动条贴边 + 命中带收窄 + 侧栏统一 canvas

- **问题**：左栏纵向滚动条与面板边框之间有一条 10px 空白带，而右侧/中央区的滚动条是贴着边框的
  （滑块到边框 2px）——两侧位置不一致；同时左栏底色仍是 surface，与已改 canvas 的右栏不一致。
- **根因**：上一版为了避开 9px 宽度拖拽命中带，让滚动容器右让 10px。方向错了：滚动条本身画在
  `padding` 之外，位置只由容器宽度决定，**该让位的是命中带，不是滚动条**。
- **原型**（`design/prototype/css/03-shell.css`）：`.tree` / `.session-list` 回到原来的内边距、
  滚动条贴面板内缘；`.panel.left .panel-resizer{width:4px}` —— 4px 只压住 6px 滑块的外侧 2px，
  余下 4px 仍能拖动滚动条（9px 会把滑块整条盖住，点滚动条变成拖面板）。`.panel` 底色改 `var(--canvas)`。
- **JavaFX**：撤掉 `.f-side-panel-left .fx-workspace-tree` / `.fx-sessions-view` 的右让 10px，
  文件树行 `Insets(0,12,0,…)`、`.fx-session-list` `4 8` 复原；`Workbench.wrapPanel` 的命中带按侧别取值
  （左 4 / 右 9），`.f-panel-resizer-right` 的 `-fx-background-insets` 随之改 `0 0 0 3` 保持 1px 视觉线贴边；
  `.f-side-panel` 底色由 `control-background`(#1C1D22) 改 `window-background`(#17181C)。
- **验证**：原型 CDP —— 槽位 `[293,303]`、滑块 `[295,301]`、命中带 `[299,303]`，滑块到边框 2px；
  生产态截图 —— 滑块 `x=295..300`、边框 `303`（间隙 2px），左栏底色 `(23,24,28)`；
  24 个评审场景重跑，左栏 305 行文字端点与原始基线**逐一相同**（只有底色、滑块宽度变化）；
  `mvn -o test` 92 通过 / 4 跳过。
- **文档**：`UI_DESIGN.md` §3.2（命中带左 4 / 右 9、滚动条贴边）、§4.1 背景层级表（canvas 含侧栏）、
  §4.3（滚动条唯一规格）；`docs/HARD-BUGS.md` **HB-041** 记下两次改判。

## 2026-11-10 · 回归修复：Agent 浮层文字不居中 + 两个输入器芯片消失

- **用户反馈**：Agent 选择面板里 `OpenCode` 文字不垂直居中；模型选择组件不见；新开会话后只剩权限档位。
- **根因 1（浮层）**：`PopoverItem` 为支持两行版式把标题放进 `VBox textBox`，而 `HBox.fillHeight`
  默认会把该 VBox 拉到整行高，VBox 又默认 `TOP_LEFT` 对齐，于是**单行**条目的标题贴在上沿。
  旧 `FMenuItem` 直接放 `Label`（自带垂直居中），换成两行组件后这一条退化没被发现。
  临时探针实测：修复前 `topPad=0 / bottomPad=12`（delta 12），改 `textBox` 单行 `CENTER_LEFT` 后
  `6 / 6`（delta 0）；`description()` 里两行版式显式改回 `TOP_LEFT`，权限档位外观不变。
- **根因 2（芯片）**：`SessionPane.updateComposer()` 在 `agentName` 为空 / `modelOptions` 为空时
  `setVisible(false)`；真实数据源接线后生产未连 ACP 就没有模型列表，于是模型芯片整枚消失。
  又因 `Workbench.openSessionTab()` 在**新建** `SessionPane` 时没有重新注入 Agent 目录、Agent 名，
  关闭全部页签再新建会话就只剩权限芯片；`SessionController` 还绑在旧 pane 上（Send / Stop / 审批会失效）。
- **修复**：两个芯片改为常显，用 `No agent`（已有）/ 新增 `No model`（`ui.composer.model_unknown`，
  两份 properties 同步）占位，**不编造名称**，连接后由真实列表覆盖；
  `openSessionTab` 的新建分支统一注入 `configuredAgents` / `currentAgentName()` / 工作目录并重挂 controller，
  `initProduction()` 里重复的三行注入删掉。
- **规格同步**：`docs/UI_DESIGN.md` §6.3 把「数据未到就隐藏芯片」改成「常显 + 占位」，
  修订理由记在 `.mem/DOC-REVISIONS.md`；与 §6.3 原有的「任何宽度下都完整显示」对齐。
  原型 `design/ui-prototype.html` 未改。
- **验证**：`mvn -o test` 92 通过 / 4 跳过；`check-i18n.ps1` 通过；
  24 个评审场景与修复前**逐像素 24/24 完全相同**（`standard` 对 08:52 基线也 diff 0）；
  生产态截图操作栏恢复 `OpenCode` / `No model` / `Allow file edits` 三枚芯片。

## 2026-11-10 · 阶段 B 第 3 项：真实数据源接线（收尾）

- **背景**：上一会话（IntelliJ / OpenCode 线程「项目整体复盘」）在写这批改动时因
  `provider.free-limit` 中断，留下 `Workbench.java` 5 处编译错误（缺 `currentAgentName()` /
  `refreshWorkspace()` / `initProduction()`，生产分支还留着旧的 4 参 `openSessionTab`），
  全程没跑过测试、没提交。本轮把断点接上并补完验证。
- **Agent / 模型去模拟化**：生产路径的 Settings Agents 表、输入器 Agent 选择器改从
  `AcpConfigRepository.loadFromAppRoot()`（`acp/acp.json`，缺失或非法回退内置模板）读取；
  模型列表只由 ACP `session/new` 的 `configOptions` 回填，未连接时隐藏。
  `SessionPane` 的硬编码 `OpenCode / Qwen Code / Claude Code` 与 `gpt-4o / claude-sonnet-4 / qwen-coder`
  默认值已删除；模拟列表只留在 `PreviewFixtures`，且仅 `-Dfablecode.preview=` 下加载。
  标题栏项目名、只读横幅路径、状态栏分支也都改成真实值。
- **工作区 / Git / 日志**：新增 `com.fablecode.workspace` 包（`WorkspaceService` 目录扫描 /
  只读文件读取 / 体积与深度上限 / 忽略构建目录 / 路径穿越防护）与 `ui/shell/WorkspaceModelMapper`、
  `LogModelMapper`；`GitService` 加 ahead/behind 与 `listBranches`。
  生产启动以 `AppPaths.projectRoot()`（`-Dfablecode.project` 可覆盖）为项目根，后台线程扫描后
  `Platform.runLater` 回填文件树、分支条、Git 面板、状态栏，`workspaceToken` 丢弃过期结果；
  文件页签读真实文件；Logs 抽屉读 `LogSystem.ringBuffer()`；`close()` 关掉后台线程。
- **边界（不虚报）**：**会话索引仍未接**——生产路径会话列表保持空态，设置页读写持久化、
  流式追底 / Jump to latest 也未做。这几项仍留在 `.agents/TODO.md`。
- **验收钩子**：`FxApp` 加 `-Dfablecode.shot.wait=<ms>`，仅离屏截图模式生效，把出图排到延迟后的
  JavaFX 事件里，用于等后台扫描回填；默认 0，不改变原有同步出图。
- **验证**：`mvn -o test` **92 项通过 / 4 跳过**（新增 `WorkspaceServiceTest` 7 项、
  `WorkspaceModelMapperTest` 5 项、`LogModelMapperTest` 3 项）；`check-i18n.ps1` 通过；
  24 个评审场景全部离屏出图，`standard` 与 08:52 基线逐像素 **diff 0**；
  生产态 `-Dfablecode.shot.wait=1500` 截图可见真实文件树 / `master` 分支 / Git 变更标记 /
  `OpenCode` Agent（左栏差异 18091 px，其余区域不变）。
- **影响范围**：`Workbench.java`、`FxApp.java`、上批新增的 `workspace/*` 与两个 mapper、
  `AppPaths`、`GitService`、`GitStatus`、`AcpSessionService`、`SessionPane`、`SessionController`、
  `SettingsPane`、`PreviewFixtures`、`FFileTree`、`ConversationView`、`I18nKeys` 与两份 properties；
  文档 `docs/HANDOFF.md`、`.agents/TODO.md`、`.mem/2026-11-10.md`。不动 `design/` 原型。

## 2026-11-10 · 阶段 B 第 2 项：权限往返接线

- **服务侧**：`AcpSessionService.ClientFactory` 增加 `AcpPermissionHandler` 参数；`AcpClient`
  在权限线程调用服务处理器。服务把协议请求转成 `Event.PermissionRequested`
  （requestId / toolName / target / requestText / options / pendingCount），随后阻塞等待 UI 决定。
- **决定回传**：新增 `decidePermission(requestId, optionId)` 与 `cancelPermission(requestId)`；
  `selected` / `cancelled` 由 `AcpClient` 按协议原样回传。取消整轮与关闭服务会批量唤醒等待者，
  避免单线程权限执行器被永久占住。
- **展示映射**：`describePermission` 只取 `title / kind / locations / rawInput` 的结构化字段
  （command / cmd / script / query、path / filePath / file / cwd），请求原文截断 2000 字，
  不把整棵 JSON 倒进界面；`rawInput` 不写日志。
- **UI**：`SessionController` 收到审批事件时先定稿当前流式消息，再在末尾追加审批块（不整表重建）；
  决定后原地替换成结果行。协议 kind → `ApprovalOptionKind`，自定义选项按原文展示；
  Stop / 失败 / 完成时未决审批统一按 cancelled 收尾。状态栏通过 `SessionPane.setOnStateChanged`
  跟随 Running / Waiting / Failed 更新，Waiting 带工具名。
- **审计**：服务记 `permission_prompt`（requestId / toolCallId / 选项数）与
  `permission_user_decision`（requestId / optionId），不记录命令或文件内容。
- **验证**：`AcpSessionServiceTest` 新增 3 项（selected 回传 / cancelled 回传 / 取消唤醒权限线程）；
  `mvn -o test` **77 项通过、4 跳过**；`check-i18n.ps1` 通过；预览 24 场景未改动。
- **顺手修正**：`SessionPane` 的模型芯片默认值原本硬编码 `gpt-4o` 等 fixture 数据，导致生产未连接时也显示假模型。
  现默认空列表（隐藏芯片），预览场景由 `PreviewFixtures.modelOptions()` 注入，原型观感不变。

## 2026-11-09 · PopoverItem 统一三个浮层并收敛 D-022

- **组件替换**：删 `FMenuItem`，新建 `ui/components/PopoverItem`（图标 + 标题 + 可选描述 + 快捷键 / 勾选）。
  单行 30 高；`description(...)` 切两行版式（原型 `.perm-pop .pop-item`）。
  `FPopover` / `FSelect` 全部改用 `PopoverItem`，CSS `.f-menu-item*` → `.f-popover-item*`，
  `typography.css` 同步。三个输入器浮层现在真正共用同一个条目组件。
- **D-022 收敛**：`PermissionMode` 加 `descKey`（复用已有的四个 i18n 描述文案），
  `rebuildPickers()` 给权限项接上两行描述。描述用 `Text` + `wrappingWidth` 绑 `content.prefWidth`：
  绑 `textBox.width` 会与 Text 的 prefWidth 循环把浮层撑到 459px；固定 48px 高度会裁掉第三行、
  让相邻档位重叠；最后改成高度自适应，四档位标题 + 描述完整、不重叠。
- **验证**：真窗口 `PopupProbe` 出图确认权限四档位完整、勾选与脚注都在，agent / model 仍单行；
  `mvn -o test` 74 项通过；24 场景逐像素零差异（浮层默认隐藏）；`node --check` 通过；
  无 `f-menu-*` / `FMenuItem` 残留，探针已删除。

## 2026-11-09 · 三个输入器芯片的箭头对齐原型

- **现象**：用户指出三个 chip 的箭头与原型不符。原型是 `<svg class="ic">` 的
  `#i-chevron-down`（13×13、`m6 9 6 6 6-6` 向下 V 形，`color:var(--text-3)`），
  Java 侧却用文本字符 `‹`（U+2039 左尖括号）拼在 `setText` 里，方向与形状都不对。
- **修复**：三个 chip 统一改为 `ContentDisplay.GRAPHIC_ONLY` + `chipContent(text, leading)`
  承载「可选前置图标 + 文字 + `LucideIcon.CHEVRON_DOWN`(13px)」；权限芯片保留左侧铅笔 / 锁图标。
  新增 `.fx-chip-label` / `.fx-chip-chevron` 样式（文字色随 hover 变化、箭头用 placeholder 描边）。
  graphic-only 后补 `setAccessibleText`，不退化无障碍文本。
- **验证**：芯片区域放大图确认三个箭头都是向下 V 形且一致、前置图标保留；1424 / 960 出图
  确认完整显示与 hint 降级；`mvn -o test` 74 项通过；24 场景差异只落芯片带、
  `tabs` / `settings` 零差异；`node --check` 通过。

## 2026-11-09 · 输入器芯片换序与三个浮层统一

- **换序**：按用户要求把操作栏改为 Agent / Model / Permission（原型 HTML + Java `HBox` 同步）。
  换序后 `permPop` 固定 `left:8px` 会像之前 `modelPop` 一样偏到最左边，遂把三个浮层统一改成
  按各自 chip 的 `offsetLeft` 动态对齐（`06-agent-picker.js`）。
- **model 多一条线**：`.fx-model-foot` 自带 `border-top`，Java 侧又调了 `addSeparator()`；
  去掉 separator，三个浮层各保留一条线（agent 是 separator，perm / model 是脚注 border-top）。
- **粗细统一**：Java 侧原为 240 / 336 / 240，perm 的 336 是原型给两行描述预留的，
  但 Java 侧 D-022 未实现两行，没有加宽理由 → 统一 `width(240)`。原型 `.perm-pop` 仍为 336（D-022）。
- **验证**：真窗口 `PopupProbe` 重拍三张浮层图（`target/popup2-*.png`）确认同宽、model 单线；
  Edge headless 原型图确认换序后 `permPop` 贴住第三位芯片；1424 / 960 出图确认顺序与 hint 降级；
  `mvn -o test` 74 项通过；24 场景差异只落芯片带、`tabs` / `settings` 零差异；`node --check` 通过。

## 2026-11-09 · 完成两项待办：configOptions 接线与浮层真窗口验收

- **configOptions 接线**：`AcpSessionService` 从 `session/new` 结果解析 configOptions 的模型项
  （数组 / 对象形状兼容，取 `options[].value` 与 `currentValue`），新增 `Models` 事件；
  `SessionController` 调 `SessionPane.setModelOptions(models, current)`，能力未声明时芯片隐藏。
  `AcpSessionServiceTest` 扩到 5 项，覆盖数组解析、缺失 / 空选项、事件序列。
- **真窗口验收**：临时 `PopupProbe`（真实 Stage + 反射取三个 `FPopover`）展开并 snapshot 浮层卡片，
  出图确认标题 / 选项 / 勾选 / 脚注。验收中发现并修掉三处缺陷：
  - agent 浮层缺当前项勾选 → 补 `.checked(...)`
  - 三个浮层被长脚注撑宽到 520px → 按原型设 `.width(240 / 336 / 240)`
  - 权限档位缺图标 → 补 `LucideIcon`（复用 `PermissionMode.glyph`）
  探针验证后删除，不入库；三张图留在 `target/popup-*.png`。
- **登记 D-022（打开）**：权限档位浮层仍是单行，`FMenuItem` 不支持原型的两行（标题 + 描述）版式，
  需自定义行或扩展组件；本轮未做，已写进 `AGENTS.md §6.2` 映射表。
- **验证**：`mvn -o test` **74 项通过、4 跳过**；24 场景逐像素零差异（浮层默认隐藏）。

## 2026-11-09 · 修正 modelPop 浮层错位，清理 FChip 死组件

- **现象**：原型里点 `modelChip`，浮层停在操作栏最左边（x≈438），而第三个芯片在 x≈690，偏约 250px。
  Edge headless 展开态截图确认。
- **根因**：`.popover` 是 `position:absolute`，定位上下文是 `.composer-bar`（`position:relative`）；
  三个浮层都写 `left:8px`，即相对操作栏左缘。前两个芯片靠左所以不明显，第三个离左缘远就明显错位。
- **修复**：`06-agent-picker.js` 在展开 `modelPop` 时按 `modelChip.offsetLeft` 动态设置 `left`，
  让浮层左缘对齐芯片；CSS 的 `left:8px` 保留作 JS 未执行时的兜底。重拍截图确认浮层贴着芯片上方、完整无裁切。
- **清理**：用户删除了零引用的 `ui/components/FChip.java`（与「输入器芯片」概念混淆）；
  同步删掉 `base.css` 里配套的 `.f-chip*` 死样式块，并把文档里的组件计数 46 → 45。
  **芯片统一口径**：原型 `.btn.btn-chip`，JavaFX `FButton(MINI)` + `.fx-chip-button` + `FPopover`，不再有 FChip。
- **验证**：`node --check` 通过；`mvn -o test` 72 项通过；Java 侧 24 场景逐像素零差异（本轮只改原型与 CSS）。

## 2026-11-09 · 新增会话级模型选择（复用输入器芯片）

- **决策变更**：`UI_DESIGN.md §6` 原本写「不实现的附件、模型切换、语音按钮不显示」，本轮按用户决定解除
  模型切换禁令；`DOC-REVISIONS.md` 留了一条（理由：ACP 已能拿到模型能力，UI 不该另造选择器）。
- **复用**：模型选择与 Agent 选择器、权限档位**共用同一套组件**——原型 `.btn.btn-chip`
  （`09-buttons.css:238` 注释明写三者共用），JavaFX `FButton(MINI)` + `.fx-chip-button` + `FPopover`；
  不引入 `FSelect`、不重构现有两个 picker。新增第三个 chip 与浮层，只是数据源不同。
- **原型先行**：`design/ui-prototype.html` 加 `#modelChip` / `#modelPop`，`04-conversation.css` 加
  `.model-pop`（与 `.agent-pop` 同款），`06-agent-picker.js` 加三浮层互斥与选中，
  `01-conversation.js` / `08-scenes.js` / `09-boot.js` 补齐运行中禁用、切场景收起、外部点击关闭。
- **Java**：`SessionPane` 加 `modelChip` / `modelPopover` / `modelOptions`，`setModelOptions(List)`
  留作服务层注入 `configOptions` 的接口；列表为空时芯片隐藏（§6 规则）；`conversation.css` 把
  `.fx-model-foot` 与 `.fx-perm-foot` 并列复用脚注样式；新增 2 个 i18n key。
- **验证**：24 场景与上一轮对比，差异只落 composer-bar 芯片带（高 23px），`tabs` / `settings` 零差异；
  1424 与 960 宽出图确认三个芯片同款、hint 按 600px 降级规则隐藏、Send 完整；`node --check` 四个 JS 通过；
  `mvn -o test` 72 项通过。
- **未做**：`FPopover` 是 Popup，离屏截图拍不到浮层内容（既有情况，agent/perm 浮层同理）；
  服务层尚未透出 `configOptions`，当前用原型同款占位模型列表，接口已留好。

## 2026-11-09 · 会话输入框背景色与焦点态对齐原型（D-021）

- **现象**：用户指出 chat 输入框背景色等 UI 区域仍与原型不符。像素取样：输入框**内部** `#121317`，
  外框 / 操作栏 `#1C1D22`，而原型 `.composer textarea{background:transparent}` 整块应是 surface `#1C1D22`。
- **根因**：`.f-text-area-borderless` 只把 TextArea 节点自身设成透明，但 `base.css` 里
  `.f-text-area > .scroll-pane / .viewport / .content` 被统一刷成 `-fx-fablex-sunken`，
  且选择器特异性更高（0,2,0 vs 0,1,0），borderless 变体没有例外规则。
- **修复**：borderless 变体同时覆盖自身 `-fx-control-inner-background` 与内部三层为 transparent；
  内边距按原型改 `11 12 2 12`、字号 14px；新增 `.fx-composer:focus-within`（JavaFX 无此伪类，
  由 `SessionPane` 监听 `input.focusedProperty()` 手工置位）让外框聚焦时染主色。
- **验证**：`Px` 量输入区 y=770~795 由 `#121317` → `#1C1D22`；focus 态外框 `#292B32` → `#52559C`；
  24 场景与修改前对比，差异 bbox 只落输入器 textarea 带（815×33），`tabs` / `settings` 等无输入器场景零差异；
  `mvn -o test` 72 项通过。

## 2026-11-09 · 阶段 B 第 1 项：会话服务接线

- **背景**：UI 阶段 A 已完成，但生产入口只能看不能用——`SessionPane` 的发送回调一直是空实现，
  `AcpClient`（M1 已完成）从未接到界面。按 `HANDOFF.md §7` 顺序开阶段 B 第 1 项。
- **服务层**：新增 `acp/AcpSessionService`（`DESIGN.md §5` 规划位）。UI 只认 `Event` 不认 JSON-RPC：
  懒启动（首次发送才加载配置 / 起子进程 / 握手 / 建会话）、单线程 worker 跑阻塞的 `prompt()`、
  `session/update` 转成 `TextChunk`，终态统一为 `Completed` / `Cancelled` / `Failed(messageKey)`。
  用户消息内容不进日志；权限仍用 `denyAll()` 安全默认。
- **UI 适配**：新增 `ui/shell/SessionController`，事件经 `Platform.runLater` 回 JavaFX 线程；
  `ConversationView` 加 `beginStreaming` / `appendStreamingChunk` / `endStreaming`，
  只重渲染末条消息正文，避免高频 chunk 重建整棵会话树。失败态给错误块 + Open logs 动作，且**不锁死输入器**以便重试。
- **隔离**：`Workbench` 只在 `preview.isBlank()`（生产路径）创建 controller；`FxApp.stop()` 退出时关闭服务。
  预览 fixture 不接生产路径，24 个场景逐像素零回归。
- **验证**：`AcpSessionServiceTest` 3 项（内存管道模拟 ACP 对端：完整往返 / 取消单一终态 / 无 Agent 失败）；
  `mvn -o test` **72 项通过、4 项跳过**；24 场景离屏回归与修改前逐像素一致；
  流式进行中 / 完成 / 失败三张交互态离屏图确认闭环（临时验收钩子已删除）。
- **未做**：权限往返、真实数据源、持久化、流式追底（阶段 B 后续项）；真实窗口拖动与 `opencode` 实机联调待用户确认。

## 2026-11-09 · Settings 底部横线位置对齐原型（D-017~D-019 / HB-040）

- **现象**：用户从应用截图指出 Agents 表格下方那条横线位置与原型不一致——它紧贴
  Add / Edit / Delete / Set as default / Check command 按钮行，而原型里线在按钮行下方 16px，
  是「表格操作区」与「保存操作区」之间的分隔线。
- **根因**：原型 `.settings-foot{margin-top:16px;padding-top:14px;border-top:1px solid var(--border)}`。
  JavaFX **没有 `-fx-margin`**，`page`（`.fx-settings-inner`）是 `-fx-spacing:0`，
  `buildAgents()` 又直接 `add(foot(true))`、没有给 `VBox.setMargin` → 按钮行底到横线间距 0，
  整条 foot 上移 16px。
- **修复**：三个调用点各补 `VBox.setMargin(foot, Insets(16,0,0,0))`（Agents / Logging / About），
  readonly 横幅补 10px；`foot()` 去掉 `new HBox(8, …)` 的双声明，让 CSS 的 `-fx-spacing:10` 成为唯一真源。
  **不能用 `-fx-padding:30` 顶替**：border 画在节点上边缘、padding 在 border 内侧，
  改 padding 只会让「线 → 内容」从 14px 变 30px，横线本身一格都不下移。
- **同区域其余差异**：`.check-result` 结果行完全缺失（功能类，登记 D-020「打开」，
  需原型先补结果态场景再接线，另立待办）；toolbar 的 12px 用 padding 而非 margin 属视觉等价，不改。
- **验证**：修改前后逐像素对比，横线 y 452 → 468（正好 +16），foot 带裁剪平移 `DIFF 0`，
  掩膜差异只落 foot 带；`standard` 零差异；7 个 settings 场景 + 960×640 / 125% / 150% 复核；
  `mvn -o test` 69 项通过、4 项跳过。
- **同日补全 Agent 移植经验**：`.agents/AGENTS.md` §6 从「表格返工 5 次复盘」扩成
  「七类根因分类 + CSS→JavaFX 等价映射表（15 条）+ 八件易漏事项 + 分组硬规则 + 迁移工作流 + 三阶段自检」，
  补进此前未沉淀的空态两轮居中、抖动两轮、生产入口差异、HB-040、`.check-result` 缺失等；
  `RULES.md` §9 与 `.mem/MEMORY.md` 指针同步。

## 2026-11-08 · 修复拖动列宽时后续列抖动（HB-037）

- **现象**：拖第一列时后面几列的文字与开关原地微抖。
- **根因**：每列各自 `floor`、末列吃余量（末列宽度随任意前列的取整 ±1px）；
  且拖动时对所有列重设 `prefWidth`，未受影响的列也被卷入重排。
- **修复**：列边界改为「累计宽度四舍五入」，末列边界固定为总宽；按列记录已应用宽度，未变化就跳过。
- **影响**：默认列宽分布变化 ≤1px（Endpoint / Default 边界右移 1px），属取整口径变化。
- **验证**：模拟拖动第 0 列，第 2/3/4 列宽度全程恒定；settings 五态仅该 1px 边界处有差异；69 项测试通过。

## 2026-11-08 · 修复列宽拖动时多出一条竖线（HB-036）

- **现象**：拖动 Agent 表格列宽时，列线左侧约 10px 处出现一条多余竖线。
- **根因**：强调线画在把手节点上，要经过对齐 / padding / translate / insets 四道换算，与真正的 1px 列线错位。
- **修复**：把手保持透明命中带；`:resizing` 改置在表头单元格上，直接染单元格右边框。
  表头内边距从单元格移到 `.f-table-head-label`，避免把手被 padding 推进来。
- **验证**：强制 `:resizing` 截图强调像素落在 x=606（与列线同一像素）；常态逐像素不变；69 项测试通过。

## 2026-11-08 · 修复表格无限自动变宽（HB-035）

- **现象**：Settings → Agents 表格会持续变宽，直到远超内容列宽。
- **根因**：`FTable` 用自身宽度算列宽，又把列宽写进单元格的 `minWidth`；
  设置页在 `ScrollPane(fitToWidth)` 里，内容最小宽度一变大会反过来撑宽表，下一轮再算更大的列宽——正反馈。
- **修复**：`FTable` 的 `minWidth=0` / `maxWidth=MAX`（宽度只由父容器驱动）；单元格只锁 `pref` / `max`，`min` 归 0。
- **验证**：settings 五态逐像素零差异；注入 `prefWidth=5000` 的极端场景下表宽仍是 788；
  `mvn -o test` 69 项通过。

## 2026-11-08 · 面板宽 / 抽屉高可拖动（D-010 / D-011）

- **命中带不占布局**：`Workbench.wrapPanel` 把面板包进 `StackPane`，9px 命中带贴内缘覆盖；
  `wrapPaneHost` 把抽屉命中带放在内容宿主下缘（对着输入器底部留白），不压抽屉自己的 32px 标签条。
  默认透明，只有 hover / 键盘聚焦 / 拖动时画 1px 强调线，24 个场景逐像素零差异。
- **三档尺寸**：`FSidePanel` 改为 min/pref/max = 220/256/360（右 240/288/400），`FDrawer` 改为 140/200/320；
  拖动只改 pref，方向键 ±16（Shift ±48），Home / 双击复位。
- **动态上限**：面板 = 可用宽 − 另一侧宽 − 320，窄窗先收右再收左；抽屉 = min(320, 中央区 35%, 中央区 − 320)。
- **坑**：宽度监听在首次布局会先报 0 / 很小的值，此时夹一次会把面板直接压到最小值且不再长回来——
  `clampPanelWidths` 在 `root.getWidth() < 900` 时直接返回（HB-034）。
- **验证**：`mvn -o test` 69 项通过；24 场景与上一轮逐像素一致（命中带默认不可见）；
  `-Dfablecode.shot.force=.f-panel-resizer:hover` 拍到 x=303 / 1088 的强调线，
  `.f-drawer-resizer:hover` 拍到抽屉上缘 1px 线。

## 2026-11-08 · JavaFX 侧对齐原型 + 组件/样式治理

- **背景**：原型在 11-06 ~ 11-08 做了 7 轮治理（按钮收敛、语义色角色、面板底色、表格重做、按下态、
  横向滚动、Git 状态色），JavaFX 侧只跟了两处 token 注释，其余全挂在 `HANDOFF.md` §12（D-001 ~ D-015）。
- **样式分层**：`fx-app.css`（1277 行）拆成 `pages/shell|conversation|file|panels|settings|drawer.css`，
  新增 `pages/interactions.css`（最后加载，承载按下态）与 `theme/typography.css`（字体与字号唯一来源）。
  删除 4 条无引用规则、2 条永不命中的活动栏图标规则、1 条空规则。
- **token 补齐**：`border-strong`（#3A3D47）、`fill-row-hover`（白 1.5%）、`warning/danger-faint`（6%）、
  提示块描边统一 32%、危险控件 45/65/80% 单列、语法高亮五色（`#c6a0ff/#a9d98a/#e8a07a/#707786/#d3d6de`）。
- **字号与字体**：等宽字体栈从 41 处收敛到 `typography.css` 一处；`typography.css` 声明 11 档字号，
  其余样式表只允许引用档位值（`CssIntegrityTest` 校验）。`FButton` 删掉 `setStyle("-fx-font-size")`，
  高度与字号改由 `.f-button-*` / `.f-type-*` 两个类承担（符合 RULES「禁止内联样式」）。
- **可点击行按下态（D-006）**：新增 `FRows.install(...)` 维护 `:pressed`，覆盖页签 / 文件树行 / 会话行 /
  分支条目 / Git 分组头 / 表格行；`pages/interactions.css` 的 `.f-row:pressed` 用 `sunken`。
  `FxApp` 加 `-Dfablecode.shot.force=<selector>:<pseudo>` 验收钩子，离屏截图能拍 pressed 态（实测 #121317）。
- **表格重做（D-001 ~ D-005）**：重写 `FTable` 为「权重列 + 列线 + 外框 + 可拖拽列宽」，默认 24/14/38/12/12、
  最小 8%、双击 / Home 复位、方向键 ±2%（Shift 5%）、行 hover 1.5%、选中行 accent-soft、单元格省略 + tooltip；
  `SettingsPane` 迁移到 `FTable`，删除 `.fx-agent-*` 手写列布局。
- **横向滚动与键盘（D-014 / D-015）**：文件树与 Git 面板改用 `FScrollPane(fitToWidth=false)`，
  文件名不省略、行最小宽取内容宽；文件树补 ↑↓←→ / Home / End / Enter / Space；Git 文件行删除 hover。
- **入口去重（D-012 / D-013）**：删状态栏 Logs 按钮与设置页 Logging 工具条。
- **未做**：D-010 / D-011（面板宽 / 抽屉高可拖动）仍打开——命中带必须做成面板内缘覆盖层，
  占 9px 布局会把整列平移，留待与抽屉上限一起改。
- **验证**：`mvn -o test` 69 项通过、4 项跳过（新增 `CssIntegrityTest` 3 项）；24 个场景离屏重出图，
  960×640 复核设置页与 Git 场景；`failed` / `settings-readonly` / `tabs` / 各 `permission` 的像素差异
  逐条落在预期 token 变化（提示块浅底、语法色、Git U/D 色、卡片描边）内。

## 2026-11-06 · 原型按钮类名收敛（UI_DESIGN v1.5）

- **改了什么**：`design/ui-prototype.html` 中 57 个 `<button>` 的类名统一为「`.btn` + 用途子类」；新增
  `design/prototype/css/09-buttons.css` 承载全部按钮规则，并从 `01..08` 摘除分散的旧按钮规则；同步
  `prototype/js/` 中动态生成的 className 与选择器。
- **为什么**：原型里 `tool-btn` / `act-btn` / `win-btn` / `mini` / `sb-btn` 等二十余套互不相干的按钮类，
  颜色、尺寸、状态各写各的，HTML 里也难以判断一个按钮属于哪一套。
- **不设档位类**：按评审意见取消 `.btn-sm` / `.btn-xs` / `.btn-danger` / `.btn-bare` 等尺寸 / 颜色档位；
  颜色与大小由各用途类在 CSS 里直接给出。`.btn-primary` 作为现有主操作类保留。
- **独立组件**：`.switch`、`.segmented button`、`.seg-choice button` 不纳入本次收敛；`.scene-btn` 属评审工具条，
  不是产品 UI。
- **视觉**：零变化。以 Edge 无头渲染 1440×900，对 7 个评审场景（standard / permission / settings /
  settings-invalid / failed / tabs / git）做改前改后截图逐字节比对，7/7 完全一致。
- **后续修复（同日）**：`09-buttons.css` 里 `.modal .btn:not(...)` 曾以高特异性直接写
  `background` / `color` / `border-color`，把弹窗内次要按钮从 `.btn` 状态机制里摘出去——`:active` 被完全压掉，
  `:hover` 被专用规则接管，`:not()` 排除清单还会误伤/漏排除。改为 `.modal :where(.btn)` **只提供 `--b-*` 变量**：
  特异性降到 (0,1,0)，`.btn-*` 子类自动优先，normal / hover / active / disabled 全部回归基类统一消费。
  `--b-bg:#2e313a` 保留，满足 §9.2.1「Cancel 必须有可见填充与描边」（`.btn` 默认底色与弹窗底色同为 `--raised`）。
  实测 Cancel 三态 `#2e313a → #383c46 → #121317`，弹窗内 `.btn-mini`(transparent) 与 `.btn-primary`(accent)
  不受影响；7 个默认场景截图逐字节一致。规则已写入 §4.1。
- **影响范围**：仅原型 HTML / CSS / JS 与 `docs/UI_DESIGN.md` §4.1、§4.3 的类名表述。JavaFX 实现不读取原型
  类名且视觉逐字节一致，**无需回改，无新增偏差**（§16.6 第 5 步已核）。
- **历史文档**：`docs/HARD-BUGS.md` 中的原型类名为收敛前名称，按该文首的对照说明查阅。

### 后续：零视觉结构治理（同日）

- 新增 `design/prototype/css/10-interactions.css`（最后加载）：`.session` / `.tab` / `.tree .row[data-file]` /
  `.tm-item` / `.pop-item` / `.bp-item` / `.perm-item` / `.nav-item` / `.agent-table tbody tr` / 可展开
  `.tool-line` 统一 `:active → var(--sunken)`，与按钮按下态同一约定。此前只有 `.pop-item` / `.tm-item`
  在 `06-popovers.css` 末尾有一条补了漏的补丁。
- `06-popovers.css` 重写：`.popover` 与 `.branch-pop`、`.pop-item` 与 `.bp-item` 的逐属性重复合并，
  取值逐字保留；删掉 3 处冗余 `[hidden]` 声明（`01-tokens.css` 的 `!important` 已覆盖）与末尾 `:active` 补丁。
- 合并补丁式追加：`.panel` / `.session` / `.session .s-title` / `.composer-bar` / `.perm-pop .pop-title`
  的二次定义并回原规则；删 3 个真死类 `.ic-20` / `.ro-flag` / `.agent-table .dim`。
- 复查：完全重复的选择器 6 组 → 1 组（剩下的 `.review-size` 是 `@media` 响应式覆盖，属正常）；
  CSS 规则 579 → 566。7 场景静态截图 6/7 逐字节一致，permission 仅 `span.tab-dot.wait` 呼吸动画噪声；
  CDP 强制伪类实测各可点击行 normal / hover / active 三态均正确。
- **本轮未做**（会改变视觉基线或牵动 JS，待确认）：两套 hover 底色 `var(--raised)` 与 `#2a2d35` 的合并、
  语义色 9 档透明度收敛、伪交互 div 补 `tabindex` 的键盘可达性。

### 后续：选中态类名统一（同日）

- **唯一选中态 `.on`**：`.active`（当前会话 / 页签 / 文件行 / 活动栏）、`.current`（分支浮层当前分支）、
  `.sel`（Agent 表格选中行）全部收编；`.open` 一词三义拆为 `.is-visible`（弹窗显示）、
  `.is-open-tab`（已在页签打开）、`.is-allow-all`（权限全放行），权限受限档位 `.guarded` → `.is-guarded`。
  取值逐字保留，只改类名。
- 改动覆盖 20 处 CSS 选择器、5 处 HTML 静态 class、约 30 处 JS `classList` / 模板字符串 / `querySelector`
  选择器，以及 `UI_DESIGN.md` §4.1、`HARD-BUGS.md` 历史对照说明、`09-buttons.css` 头注释。
- **踩坑**：`05-settings.js` 的 `selectedAgentRow()` 用的是选择器字符串 `'#agentRows tr.sel'`，不在
  `classList` 替换范围内，漏改后选中行找不到、工具栏按钮被判为「无选中项」而全部禁用。已补改。
  改类名时必须同时扫「类名字符串」和「选择器字符串」两类出现点。
- 验证：7 场景静态截图 6/7 逐字节一致（permission 仍为 `tab-dot` 呼吸动画噪声）；CDP 运行时确认
  `.tab.on` / `.session.on` / `.btn-act.on` / `#agentRows tr.on` / `.bp-item.on` 等全部生效，
  旧类名残留 0；打开弹窗得 `.modal-layer.is-visible`，切 `perm-open` 场景得 `.is-allow-all`。

### 类名对照（旧 → 新）

| 旧 | 新 |
|---|---|
| `btn` | `btn`（不变） |
| `btn btn-primary` | `btn btn-primary`（不变） |
| `btn btn-danger` | `btn btn-stop`；确认弹窗动态按钮 `btn btn-confirm-danger` |
| `btn pe-action` | `btn`（布局改由 `.panel-empty .btn` 承担） |
| `tool-btn` | `btn btn-tool` |
| `act-btn` / `act-btn active` | `btn btn-act` / `btn btn-act active` |
| `win-btn` / `win-btn close` | `btn btn-win` / `btn btn-win close` |
| `project-btn` | `btn btn-project` |
| `branch-bar` | `btn btn-branch` |
| `details` | `btn btn-details` |
| `approval-jump` | `btn btn-jump` |
| `copy-btn` | `btn btn-copy` |
| `sb-btn` | `btn btn-status` |
| `log-hint warn` | `btn btn-log warn` |
| `mini` / `mini copy` | `btn btn-mini` / `btn btn-mini copy` |
| `agent-chip` | `btn btn-chip` |
| `perm-chip guarded` | `btn btn-perm guarded` |
| `send-btn` | `btn btn-send` |
| `dtab` / `dtab on` | `btn btn-dtab` / `btn btn-dtab on` |
| `tclose`（JS 动态） | `btn btn-tclose` |
| `scene-btn`、`switch`、分段控件 button | 不改动 |

### 后续：可点击行 hover 底色合并（同日，UI_DESIGN v1.6）

- 3 处硬编码 `#2a2d35` → `var(--raised)`：`03-shell.css` 的 `.tm-item:hover`、
  `04-conversation.css` 的 `.perm-item:hover`、`06-popovers.css` 的 `.pop-item:hover, .bp-item:hover`。
  加上原本就用 `var(--raised)` 的 9 处，可点击行 hover 现在共用一个 token。
- **按钮 hover 不合并**：`09-buttons.css` 的 `--b-bg-h:#2a2d35` 保留。`.btn` 默认底就是
  `var(--raised)`，若 hover 同色则悬停完全无反馈；这一处是功能性提亮，不是配色不一致。
- 这是本系列里**第一次改变视觉基线**：4 类浮层 / 菜单行的 hover 由 `#2a2d35` 变 `#23252c`（暗一档）。
  静态截图不受影响（hover 态默认不显示），7 场景复验 6/7 逐字节一致，permission 仍为 `tab-dot` 动画噪声。
- **JavaFX 回改点（按 §16.6 第 5 步登记，本轮未改实现层）**：
  `src/main/resources/com/fablecode/ui/fx-app.css:925` 的 `.fx-branch-item:hover` 与
  `src/main/resources/com/fablecode/ui/theme/tokens.css:75-76` 的
  `-fx-fablex-dropdown-hover-background`（及引用原型 `.pop-item:hover #2a2d35` 的注释）
  应从 `-fx-fablex-fill-light`(#2A2D35) 改为 `-fx-fablex-fill`(#23252C)。
  `base.css` 里按钮 hover 对 `-fx-fablex-fill-light` 的使用保持不变。
- 表格行 / 代码行的白叠加 hover（`rgba(255,255,255,.015)` 与 `.02`）属第三套手法，本次未合并。

### 后续：mini / chip 状态色回归基类，perm 并入 chip（同日，UI_DESIGN v1.7）

- `.btn-mini`：删掉自设的 `--b-bg-h` / `--b-fg-h` / `--b-bd-h` / `--b-bg-a` / `--b-fg-a` / `--b-bd-a` / `--b-dis`，
  只保留常态外观（`transparent` 底 + `--text-2` 字 + `--border-strong` 边）与几何；
  hover / active / disabled 全部继承 `.btn` 基类（`#2a2d35` / `--sunken` / `.42`）。
- `.btn-perm` 与 `.btn-chip` 规则高度重合，已合并为**单一 `.btn-chip`**（Agent 选择与权限档位共用）。
  HTML 静态 class 与 `06-agent-picker.js` 动态 className 同步改名；`is-guarded` / `is-allow-all` 保留为档位修饰。
- `.btn-chip` 原有 `:hover:not(:disabled)` / `:active:not(:disabled)` 是**直接写属性**、绕过基类变量机制，
  已删除；改为只提供常态变量。`is-guarded` / `is-allow-all` 也从 `border-color` 属性改为 `--b-bd` 变量，
  避免高特异性压过 `:hover` 的状态色（与弹窗 `.modal .btn:not(...)` 同源问题）。
- 视觉影响：mini / chip 的 hover 由 `--raised` 变为基类 `#2a2d35`、hover 边框变 `#464a56`、disabled 由 .4/.45 变 .42；
  静态截图不受影响。文档 §4.1 已写入「小按钮不另设状态色」规则。

### 后续：chip 常态底色继承基类（同日，UI_DESIGN v1.8）

- 现象：`.btn-chip` 显式写了 `--b-bg:transparent`，视觉上却仍像有背景；删掉这一行反而正常。
- 实测（CDP computed style）：chip 常态 `background-color` 确实是 `rgba(0,0,0,0)`，`transparent` 生效。
  看起来有底来自三处叠加——`.btn` 基类的 `border:1px solid` 仍在、透明区透出父容器
  `.composer` 的 `--surface` `#1c1d22`、以及 hover 时继承基类 `--b-bg-h:#2a2d35` 突然出现实心底。
  不写该属性时继承 `var(--raised)` `#23252c`，常态与 hover 只差一档，视觉连续。
- 改动：删除 `.btn.btn-chip` 的 `--b-bg:transparent;`（仅此一处；`.btn-mini` 的 `--b-bg:transparent`
  当时保持不变、理由是它位于设置页 canvas 底上——**该判断已在 v2.2 撤销，mini 一并删除**）。
  `--b-fg` / `--b-bd` 与几何保留。
- 影响：chip 常态由透明变 `#23252c` 实心，**静态截图会变化**；hover / active / disabled 仍全部继承 `.btn`。
- 文档 §4.1 补「常态底色也不要显式写 transparent」的规则。

### 纠错：撤销 v1.6 的 hover 底色合并（同日，UI_DESIGN v1.9）

- **问题**：v1.6 把 `.tm-item` / `.perm-item` / `.pop-item` / `.bp-item` 的 hover 从 `#2a2d35`
  改成 `var(--raised)` #23252c。但 `.popover` / `.branch-pop` 的**底色本身就是 `var(--raised)`**，
  改完 hover 与容器完全同色，浮层/菜单行悬停反馈彻底消失。
- **根因**：误把「按容器底色分层」当成配色不一致。坐在 `--surface` / `--canvas` 上的行用 `--raised`
  是亮一档；坐在 `--raised` 浮层上的行必须再亮一档到 `#2a2d35`。两套值各自成立，不该合并。
- **改动**：3 处 hover 规则恢复 `#2a2d35`；`.row` / `.session` / `.tab` / `.nav-item` / `.segmented`
  等 9 处原本用 `var(--raised)` 的规则保持不变。§4.1 的错误规则改写为「按容器底色分层，不得合并」。
- **同时撤销 JavaFX 回改登记**：v1.6 里登记的 `fx-app.css:925 .fx-branch-item:hover` 与
  `theme/tokens.css:75-76 -fx-fablex-dropdown-hover-background` 从 `fill-light` 改为 `fill` 的任务**作废**——
  Java 侧 `-fx-fablex-fill-light` = #2A2D35 与恢复后的原型值一致，无需改动，也不产生偏差。
- 静态截图：hover 态默认不显示，7 场景与改前逐字节一致（permission 仍为 `tab-dot` 动画噪声）。

### 面板底色统一 --surface（同日，UI_DESIGN v2.0）

- 用户方案：根因不是两套 hover 色，而是 `.popover` / `.modal` 等面板底色太亮（`--raised` #23252c）。
  把面板压到 `--surface` #1c1d22 后，行 hover 用 `var(--raised)` 就自然是亮一档、可见，全站只需一个 hover 值。
- 面板底色 `var(--raised)` → `var(--surface)`：`06-popovers.css` 的 `.popover, .branch-pop`（连带
  `.tab-menu` / `.agent-pop` / `.perm-pop`）、`07-modal.css` 的 `.modal` 与 sticky `.modal-actions`。
  **不含**局部填充（行内 code、`.pending-chip`、`.a-res-ic.neutral`、`.badge.muted`、`.btn-send:disabled`）。
- 3 处行 hover `#2a2d35` → `var(--raised)`（`.tm-item` / `.perm-item` / `.pop-item, .bp-item`）；
  其余 9 处保持 `var(--raised)`。至此全部可点击行 hover 只有一个值；按钮 hover 仍为 `#2a2d35`
  （`.btn` 常态底即 `--raised`，需再亮一档），是唯一有理由的例外。
- 删除 `09-buttons.css` 的 `.modal :where(.btn)` 上下文提亮：弹窗底色变 `--surface` 后，
  Cancel 用 `.btn` 默认 `--raised` 已有可见填充，不需要 `#2e313a` 那套特殊值；§9.2.1 同步改写。
- `.seg-choice button:hover:not(.on)` 原本与 modal 底色同色、完全看不到反馈，现在自动可见，无需单独修。
- **JavaFX 一致性**：`theme-dark.css` 的 `-fx-fablex-title-background: #1C1D22` 与 `tokens.css` 的
  `-fx-fablex-background-overlay: -fx-fablex-title-background` 本就等于 `--surface`，面板底色这次是对齐实现层。
  仍有一处待回改：`theme/tokens.css:75-76 -fx-fablex-dropdown-hover-background` 与
  `fx-app.css:925 .fx-branch-item:hover` 用的是 `fill-light` #2A2D35，应改为 `fill` #23252C；
  `base.css` 中按钮 hover 对 `fill-light` 的使用保持不变。本轮未改 `src/main`。
- 静态截图：浮层 / 弹窗默认隐藏，7 场景与改前逐字节一致（permission 仍为 `tab-dot` 动画噪声）。

### 权限档位条目并入 .pop-item（同日，UI_DESIGN v2.1）

- 继 `.btn-perm` → `.btn-chip` 之后，删除第二个 perm 组件类 `.perm-item`：`#permPop` 里 4 个档位条目
  的 HTML 统一为 `class="pop-item"`（含 `.on` / `.danger` 修饰），CSS 与 `10-interactions.css` 的
  按下态、以及 `06-agent-picker.js` 的三处选择器 / `closest()` 同步改名。
- **保留两行版式**：`.pop-item` 基类是单行 30px 高，直接替换会裁掉描述行。改为由 `.perm-pop .pop-item`
  上下文覆盖 `align-items:flex-start; height:auto; padding:7px 8px`，并保留 `.pi-ic` / `.pi-main` /
  `.pi-t` / `.pi-d` / `.pi-check` 子元素规则与 `.danger.on` 危险选中态。取值逐字保留，视觉零变化。
- **perm 命名排查**：`.perm-item` / `.btn-perm` / `perm-chip` 作为类名已全部清零。仍存在的
  `.perm-pop`（浮层容器）、`.perm-foot`（脚注）有定义且有使用，不是孤儿；`permChip` / `permPop` /
  `permFoot` / `permMode` 以及场景 id `perm-open` / `perm-plan` 是 JS 变量名、DOM id 与场景数据字段，
  不是 CSS 类名，保留。文档 §4.1 的 `.perm-item` 引用同步改为 `.pop-item`。

### `.btn-mini` 常态底色继承基类（同日，UI_DESIGN v2.2）

- 用户要求：`.btn-mini` 不应改变默认背景颜色。删除 `.btn.btn-mini` 的 `--b-bg:transparent`，
  与 `.btn-chip`（v1.8）采用同一约定：只声明 `--b-fg` / `--b-bd` 与几何，常态底继承 `.btn` 的
  `var(--raised)` #23252c，鼠标三态继续全部继承基类。
- 撤销 v1.8 中「mini 位于 canvas 底上、情况不同所以保留 transparent」的判断：透明底同样会透出
  所在面板色并保留描边，hover 又跳到 #2a2d35 实心底，问题与 chip 完全一致。
- 影响：mini 常态由透明变 #23252c 实心，**静态截图会变化**（设置页、审批块、抽屉等含 mini 的场景），
  hover / active / disabled 取值不变。`09-buttons.css` 头注释、UI_DESIGN §4.1 的规则扩展为两个小按钮类共用。
- 未动 `src/main`；JavaFX 侧下拉 hover 回改点（`tokens.css:75-76`、`fx-app.css:925`）仍挂着。

### 修复 `.perm-pop .pop-item` 悬停文字色（同日，UI_DESIGN v2.3）

- **现象**：权限档位浮层 hover 一行时只有底色变，标题 / 描述文字颜色不变；普通 `.pop-item`
  hover 时文字从 `--text-2` 提到 `--text`，两者行为不一致（v2.1 合并类名后引入）。
- **根因**：两行版式的文字由子元素 `.pi-t` / `.pi-d` / `.pi-ic` 自设 `color`，父级
  `.pop-item:hover{color:var(--text)}` 的继承链被截断；且 `.perm-pop .pop-item` 还写了
  `color:var(--text)`，把父级常态色也钉死，连父级都没有 `--text-2 → --text` 的变化。
- **改动**（`04-conversation.css`）：删掉该上下文里无效的 `color:var(--text)`；新增
  `.perm-pop .pop-item:hover .pi-t{color:var(--text)}` 与 `.pi-d{color:var(--text-2)}`。
  图标保持不动（对齐 `.pop-item svg`）；`.on` / `.danger.on` 的标题与图标强调色特异性更高，不受影响。
- **实测**：未选中行 hover `pi-t 162,166,176 → 230,231,234`、`pi-d 113,117,127 → 162,166,176`；
  选中行 `.pi-t` 保持 `--text`、`.pi-d` 提亮；`danger.on` 标题 / 图标保持 `rgb(228,106,106)`。
- **视觉**：静态 7 场景 6 个逐字节一致（permission 的 32px 是 `tab-dot` 呼吸动画噪声）；
  只有浮层悬停态发生变化，属预期。
- **新发现、未改**：`.perm-pop .pop-item.danger.on{background:...}` 特异性 (0,4,0) 高于
  `10-interactions.css` 的按下态 (0,3,0)，危险选中档位按下时背景不变，仍缺按下反馈。

### 重做 Settings / Agents 表格：外框 + 列网格 + 列宽可调节（同日，UI_DESIGN v2.4）

- **改了什么**：
  - HTML：新增 `#agentTableWrap` 外层容器、`<colgroup>` 五列（24/14/38/12/12%）、表头
    `.th-label` 与前四列的 `.col-resizer`；引入新脚本 `prototype/js/10-table-columns.js`。
  - CSS（`08-settings.css`）：外框与竖向列线用 `--border-strong`，行线用 `--border`，
    表头底 `--raised`；`table-layout:fixed` + `border-collapse:separate`；单元格 ellipsis。
  - JS：拖拽 / 左右方向键 / 双击或 `Home` 复位，只在相邻两列间重新分配、两列之和恒定；
    截断单元格给原生 tooltip；空态 wrap 与 table 一起隐藏（`05-settings.js`）。
- **为什么**：旧表格只有外框与横线，列边界看不出来，列宽由内容自动分配且无法调整。
  `border-collapse:collapse` 下 `border-radius` 被忽略、table 的 `overflow:hidden` 也不生效，
  所以外框与圆角必须交给 wrap。
- **交互约定**：最小列宽 8%（约 67px @840），最后一列无把手；列宽**不持久化**，
  保证每次评审截图都从同一基线出发。
- **CDP 实测**：拖动首个把手 +60px → `24/14` 变 `30/8`（触底保护），总和 100%、表宽 790px 不变；
  双击 / `Home` 复位 `24/14/38/12/12`；方向键 ±2%、Shift ±5%；把手 hover 为
  `rgb(123,127,246)` 2px；拖窄后 `opencode` 截断为 `open…` 并给出 tooltip；
  空态 wrap / table 均 `display:none`。
- **过程中修掉一个层叠缺陷**：`.agent-table th:hover .col-resizer::after` 特异性 (0,3,2)
  高于 `.col-resizer:hover::after` (0,3,1)，把手强调色被压回 `--border-strong`；
  给三条强调态选择器都补上 `th` 后恢复 accent。
- **视觉**：本系列第三次改变视觉基线。`settings` / `settings-invalid` 按预期变化，
  其余 5 个场景逐字节一致（permission 的 32px 是 `tab-dot` 动画噪声）；
  另出图 `settings-empty` / `settings-readonly` / `settings-dirty` 确认无回归。
- **JavaFX 回改（§16.6 第 5 步，仅登记、未改 `src/main`）**：Java 侧 Agent 表格目前没有
  列分隔线与列宽调节，需补列分隔样式、默认列宽与拖拽把手；在此之前按 §16.4 登记为待回改偏差。
  此前登记的 `theme/tokens.css:75-76`、`fx-app.css:925` 下拉 hover 回改点仍然挂着。

## 2026-11-07 · 收口上一轮遗留的 4 个确定性缺陷 + 启用偏差登记（UI_DESIGN v2.5）

- **按下态补齐**：`10-interactions.css` 补 `.git-file`（Git 改动文件）/ `.act-line`（活动行）/
  `.log-line`（日志行）/ `.cl`（代码行）四条 `:active{background:var(--sunken)}`——这四类行都有 `:hover`
  却没有按下态，与「所有可点击行按下比悬停再深一档」的约定不一致。
- **危险选中行**：`.perm-pop .pop-item.danger.on` 特异性 (0,4,0)，压过通用的
  `.perm-pop .pop-item:active` (0,3,0)，v2.3 已记「缺按下反馈」。新增
  `.perm-pop .pop-item.danger.on:active{background:rgba(228,106,106,.16)}`：红调加深，而不是变回灰底，
  否则「全放行」的风险色会在按下瞬间消失。
- **分段控件**：`.segmented button:hover` → `:not(.on):hover`，选中段悬停保持强调底色。
  当前 `.on` 规则在后、同特异性已能压住，这属于显式化（防止后续调序时闪回 `--raised`），零视觉变化。
- **页签菜单层级**：`.tab-menu{z-index:45}` 原写在 `03-shell.css`，而该元素同时带 `.popover`
  （`06-popovers.css` 在本文件之后加载，`.popover{z-index:40}` 同特异性取胜），45 一直是死的。
  规则移到 `06-popovers.css` 的 `.popover` 之后，实测 `#tabMenu` computed z-index 40 → 45。
- **表格标记收拾**（`design/ui-prototype.html`）：`title` 改英文（原「拖动调节列宽 · 双击复位整表」，
  与全站英文文案不一致）；删掉无人引用的 `id="agentTableWrap"`；表头的
  `aria-valuemin="8"` / `aria-valuenow` 从 HTML 移除，改由 `js/10-table-columns.js` 首屏
  `syncAria()` 写入——`MIN = 8` 与 `<colgroup>` 成为唯一真源，不再有两处数字要对齐。
  `resetAll()` 里重复的 aria 写入合并进同一个 `syncAria()`。
- **偏差登记表启用**：`docs/HANDOFF.md` 新增 §12「原型偏差登记（UI_DESIGN §16.4）」，
  登记 JavaFX 侧 7 条：D-001 表格外框色、D-002 表头底色、D-003 列竖线缺失、D-004 列宽不可调、
  D-005 行 hover 白叠加 .03/.015、D-006 可点击行按下态未接、D-007 下拉 hover/按下 token（已收敛）。
- **JavaFX token 回改**（D-007，唯一动 `src/main` 的一处）：`tokens.css` 的
  `-fx-fablex-dropdown-hover-background` 由 `fill-light` `#2A2D35` 改为 `fill` `#23252C`、
  `-fx-fablex-dropdown-pressed-background` 由 `control-pressed-background` `#2E313A` 改为 `sunken` `#121317`；
  `fx-app.css` 的 `.fx-branch-item:hover` 同步改 `-fx-fablex-fill`，并注明行节点是 `HBox`、`:pressed`
  不会自动生效（按下态登记为 D-006）。`#2A2D35` 自此只属于 `.btn:hover`。
- **文档**：`UI_DESIGN.md` 升 3 处滞后——v2.4 版本行与「实现基线 v2.1 同步」、§4.1「09-buttons.css 必须最后加载」
  （实际最后是 `10-interactions.css`）、§9.2 列名 `Command` → `Endpoint`（表头固定、不随条目类型改名）；
  §15.2 / §15.3 里已删除的 `fablecode-theme.css` 标注为「随 Swing 实现删除」；§4.1 补按下态清单与两条例外。
- **视觉**：零变化。以「同一份原型、只回退本轮 4 处 CSS 改动」的对照组跑 7 个评审场景
  （standard / tabs / git / permission / settings / settings-invalid / failed），1440×900 逐像素比对
  7/7 差异 0 px（PNG 完全相同）。
- **影响范围**：原型 CSS / HTML / JS、`docs/UI_DESIGN.md`、`docs/HANDOFF.md`、`tokens.css`、`fx-app.css`。
  JavaFX 侧只改了两处 token 引用，无类名或结构变化。

## 2026-11-07 · 语义色收敛为角色 token（UI_DESIGN v2.6）

- **改了什么**：`01-tokens.css` 新增语义角色——每种语义保留一个基色 `--success` / `--warning` / `--danger`
  （只作实心填充与色相来源），另给 `-text` / `-soft` / `-faint` / `-border` 四个角色；`03` / `04` / `05` /
  `07` / `08` / `09` / `10` 共 7 个组件文件里的语义色字面量全部改为引用角色。危险按钮 45/65/80% 描边与
  全放行选中行 10/16% 底色保留为组件状态阶梯，但色相改从新增的 `rgb(var(--danger-rgb) / N%)` 取；
  窗口关闭按钮的两档红提为 `--close-btn-hover` / `--close-btn-active`，与 danger 语义脱钩。
- **为什么**：同一 semantic 在原型里散成 15 档 alpha、3 种警示文字色（`#d9a94e` / `#e5c07a` / `#e0c184`）、
  3 种危险文字色（`#e46a6a` / `#f0a0a0` / `#eeb0b0`）；`.note` 内部图标用 `#d9a94e`、正文用 `#e0c184`，
  同一组件出现两种黄。基色既当填充又当文字，换色时无法判断哪些位置该跟着变。收敛后组件 CSS 的语义色
  字面量为 0，alpha 降到 9 档（角色 6/12/32 + 危险控件 10/16/18/45/65/80）。
- **不变式**：状态色借用语义色，不另起第二套——实心点用基色（`#d9a94e`），状态文字用 `-text`（`#e5c07a`）；
  错误 / 删除 / 破坏性操作 / 权限全放行统一 `--danger-text` `#f0a0a0`。警告文字从 `#d9a94e` / `#e0c184`
  提亮到 `#e5c07a`，危险文字从 `#e46a6a` / `#eeb0b0` 统一到 `#f0a0a0`；在 `--surface` `#1c1d22` 上
  对比度分别为 9.74 / 8.20 / 7.60，均 ≥ AA。
- **视觉**：非零变化，均为预期色值收敛。Edge 无头 1440×900，10 个场景改前/改后截图逐像素比对：
  settings / settings-empty **0 px**；standard 672、tabs 266、git 1643、permission 6886、
  settings-invalid 32、failed 2544、settings-readonly 4207、settings-dirty 497。逐元素计算样式比对确认
  所有差异像素都落在语义属性发生变化的元素矩形内；个别场景的左侧活动栏图标边缘有 2 px ±1 通道取整噪声
  （本轮落在 git / failed，重跑位置漂移，计算样式无变化）。视觉上：提示块描边 28/30% → 32%，
  审批跳转胶囊底 8% → 6%、悬停 14% → 12%，日志 / 会话 / Git 状态文字提亮，只读横幅与 `.note` 正文
  从 `#e0c184` 改为 `#e5c07a`，必填星号从 `#e46a6a` 改为 `#f0a0a0`。
- **文档**：`UI_DESIGN.md` 升 v2.6（§4.1 角色表 + 状态色借用 + 组件阶梯 + 语法高亮独立调色板；
  实现约束改为「组件 CSS 不写语义色字面量」），原型头部同步 v2.6；`HANDOFF.md` §12 新增
  D-008（JavaFX 浅底 / 描边未拆角色）、D-009（语法高亮借用 `text-success` / `text-warning`）。
  JavaFX 仅改注释：`tokens.css` 旧 `.btn-danger` 引用、`theme-dark.css` 旧 `--fc-danger-text` 命名；
  文字 token 取值本就与原型 `--*-text` 同值，无需回改。`ThemePaletteTest` 3/3 通过。
- **影响范围**：原型 CSS / HTML 与两份文档；`src/main/resources` 仅注释。无类名、结构、布局变化。

## 2026-11-07 · 面板 / 抽屉可调尺寸 + 删除重复日志入口（UI_DESIGN v2.7）

- **左右面板宽度**：`leftPanel` / `rightPanel` 内缘各加一个 9px 命中带，拖动改宽度。范围按 §3.2：
  左 256（220–360）、右 288（240–400）；窄窗下动态上限为「工作台可用宽 − 另一侧宽 − 320」，
  不低于各自最小值。方向键 ±16（Shift ±48），Home / 双击复位。命中带默认透明，
  只在 hover / focus-visible / 拖动时显示 1px 强调线，所以默认截图不产生位移。
- **抽屉高度**：抽屉上缘同样加 9px 命中带，高 200（140–320），同时受中央区高度 35% 与
  「消息区 ≥200 + 输入器可见」约束。1440×900 下实测上限 263（35% 先到顶），140 为下限。
- **状态栏 Logs 入口**：删除 `#sbLogs` 按钮及其监听；日志仍可从状态栏 Activity 打开抽屉后切
  Logs 页签。顺手把 `#logWarn` 从死按钮接上 `setDrawer('logs')`——§10.3 早就要求降级提示可点。
- **Settings → Logging**：删除重复的 `Open log directory` 工具条，路径行保留 `Copy path` / `Open`；
  诊断导出仍在 Logs 抽屉。Agents 页共用的 `.settings-toolbar` 不变。
- **约束来源**：`UI_DESIGN.md` §3.2 原本已写范围，只是原型一直用固定宽高；本轮把规格落地。
  原型不写 localStorage（评审截图要可复现）；JavaFX 侧固定宽高与两个日志入口登记为
  D-010 ~ D-013（`FSidePanel` / `FDrawer` 还没接 `FSplitterPanel`）。
- **验证**：Edge 无头 1440×900，12 个场景改前/改后逐像素比对——settings-logging 18481 px
  （工具条删除后 footer 上移），其余 11 个场景 229–231 px，差异全部落在状态栏右侧 Logs 按钮区域；
  个别场景另有 2 px 活动栏图标 ±1 通道取整噪声（重跑位置漂移）。CDP 真实拖拽实测：左 360/220/复位 256、
  右 400/240、抽屉 263/140/复位 200、键盘右移 272；`#sbLogs` 与 logging 工具条均为 0 个。
  对比图在 `target/resize-shots/`。
- **影响范围**：`design/ui-prototype.html`、`03-shell.css`、`04-conversation.css`、`04-shell.js`、
  新增 `11-resizers.js`、两份文档。JavaFX 未改，偏差已登记。

## 2026-11-07 · 用户消息底色提到 raised（UI_DESIGN v2.8）

- **改了什么**：`.msg.user .msg-body` 的背景从 `--surface` `#1c1d22` 改为 `--raised` `#23252c`；
  用户气泡内的行内代码改回 `--surface`，避免和气泡同色消失。JavaFX 同步：
  `.f-message-user .f-message-body` 用 `-fx-fablex-fill`，`.f-message-user .f-message-inline-code`
  用 `-fx-fablex-control-background`；`FMessage` 注释同步。
- **为什么**：用户消息与画布同为 `--surface` 时只靠内边距区分，滚动长对话时角色边界偏弱；
  提到 `--raised` 后与 canvas `#17181c` 拉开一档，仍保持「轻底色、不包卡片」。
- **行内代码**：气泡变 raised 后代码块不能再共用 raised；用户气泡内单独下沉到 surface，
  与助手消息里的代码胶囊（raised on canvas）保持同一种「和背景差一档」的关系。
- **视觉**：Edge 无头 1440×900，取含用户消息的 6 个场景与 v2.7 截图比对——
  standard 48,479 px、git 46,002、failed 32,184、small 34,962，差异全部落在用户气泡矩形内；
  tabs / permission 各 2 px 活动栏图标取整噪声。计算样式：气泡 `rgb(35,37,44)`、
  气泡内代码 `rgb(28,29,34)`。截图在 `target/msg-shots/`。
- **文档**：`UI_DESIGN.md` 升 v2.8（§6.1 / §13 明确用户消息底色与行内代码取值），原型头部同步。
  JavaFX 已回改，无新增偏差。
- **影响范围**：原型 `04-conversation.css`、`base.css`、`FMessage.java` 注释、`docs/UI_DESIGN.md`、`CHANGELOG.md`。

## 2026-11-07 · 文件树交互与左右面板横向滚动（UI_DESIGN v2.9）

- **文件树**：`docs` / `scripts` 补真实子项并默认折叠，作为目录展开/折叠的可见示例；目录行点击切换，
  箭头用 `rotate(-90deg)` 表示折叠。行增加 `role=treeitem` / `aria-level` / `aria-expanded` /
  `aria-selected`，并补一套树键盘操作：↑/↓ 逐行、→ 展开或进入首个子级、← 折叠或回父级、
  Home/End 首尾、Enter/Space 打开文件或切换目录；焦点环 1px `--accent`。
  折叠只把后代行 `hidden`，不重建 DOM，缩进与行高不变。
- **横向滚动**：`.tree` 行与 `.git-file` 行改为 `min-width:max-content`，去掉文件名/目录的
  `text-overflow:ellipsis`；左栏由 `.tree`、右栏由新增 `.git-scroll` 出横向滚动条。
  Git 面板的 `.git-note` 留在滚动区外，仍固定在面板底部。补 `::-webkit-scrollbar-corner`
  透明底，避免双向滚动时右下角出现白块。
- **Git 只读行**：删除 `.git-file:hover`、`.git-file:active` 与 `10-interactions.css` 中的
  `.git-file:active`，行加 `cursor:default`；分组标题的折叠仍可点击。状态字母 / 文件名 / 目录只读。
- **文档**：`UI_DESIGN.md` 升 v2.9（§4.4 / §5.2 / §8.1），原型头部版本同步；JavaFX 侧横向滚动、
  树键盘与 Git 行 hover 未回改，登记 D-014 / D-015。
- **验证**：`node --check design/prototype/js/04-tabs.js` 通过；`mvn -q -DskipTests compile` 退出 0。
  Edge 无头 1440×900 生成 standard / git / tabs / small 截图。CDP 实测：docs 初始 `aria-expanded=false`
  且子项隐藏，点击后展开、再点收起；键盘 ArrowDown 落到 `src`、End 落到 `README.md`；
  左栏 220 px 时 tree `clientWidth=219 / scrollWidth=317`；右栏 240 px 时临时加长文件名后
  `.git-scroll` `239 / 445`，`.git-file` 计算 `min-width:max-content`，`.git-file:hover` 规则为 0 条，
  6 个 Git 行均无 `tabindex`。
- **影响范围**：`design/ui-prototype.html`、`01-tokens.css`、`03-shell.css`、`05-git-panel.css`、
  `10-interactions.css`、`04-tabs.js`、`docs/UI_DESIGN.md`、`docs/HANDOFF.md`、`CHANGELOG.md`。

## 2026-11-08 · 文件树 Git 状态改用文件名颜色（UI_DESIGN v2.10）

- **改了什么**：文件树删掉 3 个 `<span class="mark">M</span>` 徽标（及 `03-shell.css` 的
  `.row .mark` 规则），改为在文件名 `.nm` 本身用文字颜色表达 Git 状态；对应行加 `data-git="modified"`。
- **一一对应**：`01-tokens.css` 新增 `--git-status-modified`（M 已修改，warning）/ `--git-status-added`
  （A 新增，success）/ `--git-status-deleted`（D 删除，danger）/ `--git-status-untracked`
  （U 未跟踪，success，与新增同色）四个语义变量；右侧 `05-git-panel.css` 的 `.st.{m,a,d,u}`
  与文件树 `.tree .row[data-git=…] .nm` 共用这组变量，颜色严格一致。右侧面板只抽变量、视觉零变化。
- **着色文件**：逐个核对文件树与 Git 面板文件列表，仅给出现在 Git 面板的 4 个文件着色——
  `AcpClient.java` / `ChatPanel.java` / `FableCodeFrame.java` / `messages_en.properties`（均 M 已修改）；
  其余文件保持默认前景色（`--text-2`）。`FableCodeFrame.java` 在 Git 面板 Unstaged/M 但原本无 M 徽标，
  本轮补上以对齐「一一对应」。Staged / Unstaged / Untracked 是面板分组，不是每文件状态色，不另配色。
- **可读性 / 交互态**：状态色只声明在 `.nm` 上，父行 hover / focus-visible / `.on` / `.is-open-tab`
  改的是继承色，压不掉它；折叠箭头 `.tw`、文件图标 `.fi` 与缩进不受影响。`04-tabs.js` 无 M 徽标
  DOM 依赖，展开/折叠与键盘导航逻辑不动。
- **文档**：`UI_DESIGN.md` 升 v2.10（版本头、§4.1 状态色规则、§5.2 / §8.1、实现基线），
  原型头部版本同步。HANDOFF 的 D-014 / D-015 未提 M 标记 / 状态展示规则，不改；JavaFX 侧文件名
  状态着色未回改，如需登记可另起一条偏差。
- **验证**：`node --check design/prototype/js/*.js` 全通过；`git diff --check` 退出 0；
  `mvn -q -DskipTests compile` 退出 0。Edge 无头 1440×900（`#git` 场景）CDP 实测：
  `.row .mark` 数量 0；4 个着色文件名与 5 个 `.st.m` 字母同为 `rgb(229,192,122)`，
  `.st.u`（scratch.md）为 `rgb(76,195,138)`，未着色行保持 `rgb(162,166,176)`；
  强制 `:hover` / `:focus-visible` 与加 `.on` 后文件名色不变；`.tree` `overflow-x:auto`、
  行 `min-width:max-content`；docs 折叠 `false→true` 且子项显示、再点复原；
  ArrowDown 焦点 `fablecode→src`。截图 `target/v210-shots/git.png`。
- **影响范围**：`design/ui-prototype.html`、`01-tokens.css`、`03-shell.css`、`05-git-panel.css`、
  `docs/UI_DESIGN.md`、`CHANGELOG.md`（本轮不改 JS、不改 HANDOFF、不动右侧面板展示）。

## 2026-11-08 · 补齐 Git 状态陈列 + 左右文件名颜色一一对应 + 徽标垂直居中（UI_DESIGN v2.11）

- **前提**：原型是 UI 参考模版，要尽可能陈列各种 UI 状态，**不模拟一次真实 git 状态**。故删除态 D
  仍列入文件树、同一文件同现 Staged / Unstaged、各分组混放不同状态，都是刻意示例，不按真实仓库省略。
- **改了什么**：右侧 Git 面板**每行文件名**（`.fn`）也按状态着色——行加 `data-git`，`05-git-panel.css`
  用 `.git-file[data-git=…] .fn` 引用 `--git-status-*`，与文件树 `.tree .row[data-git] .nm` 共用同一组
  变量。上一轮只给文件树 `.nm` 和右侧 `.st` 徽标上色、方向不完整，本轮补齐。
- **状态陈列（双向一一对应）**：M / A / D / U 四种状态都有实例行与对应着色文件树条目。M 已修改
  `--git-status-modified` rgb(229,192,122)：AcpClient.java / ChatPanel.java / FableCodeFrame.java /
  messages_en.properties；A 新增 `--git-status-added` rgb(76,195,138)：AcpSession.java（acp 下新增）；
  D 删除 `--git-status-deleted` rgb(240,160,160)：LegacyTransport.java（acp 下，删除态仍陈列）；
  U 未跟踪 `--git-status-untracked` rgb(76,195,138，与 A 同色)：scratch.md（新增 `notes` 目录）。
  Staged(3) / Unstaged(4) / Untracked(1) 共 8 行，AcpClient.java 同现两组（§8.1 既定示例）。
- **`.st` 垂直居中**：根因不是缺 `align-items:center`（已有、box 偏差 0），而是无单位 `line-height:1.5`
  被 `.st`(11px) / `.fn`(12.5px) 各自字号重算成 16.5 / 18.75px，文字中心错位。修法：`05-git-panel.css`
  给 `.git-file` 固定 `line-height:18px`（按长度继承，三子元素共用同一行盒），显式 `flex:0 0 auto`，
  保留 `align-items:center` / `gap:8px` / `min-width:max-content`。
- **文档**：`UI_DESIGN.md` 升 v2.11（版本头、本次修订、§4.1 / §5.2 / §8.1、实现基线），原型头部同步。
  HANDOFF 的 D-014 / D-015 未提状态展示规则，不改；JavaFX 侧文件名状态着色未回改。
- **验证**：`node --check design/prototype/js/*.js` 全通过；`git diff --check` 退出 0；
  `mvn -q -DskipTests compile` 退出 0。Edge 无头 1440×900（`#git`）CDP 实测
  （`target/verify-v211.js`）：修前真实 v2.10 状态 6 行文字中心 Y 偏差 max **0.125 px**、
  修前同 8 行模拟（注入 `line-height:1.5`）0.125 px → 修后 8 行 **0 px**（box 偏差始终 0）；
  左右颜色：文件树 7 条着色 / 右侧 8 行 7 个唯一文件，`missingInTree=[]` / `missingInPanel=[]` /
  `mismatches=[]`，每行 `.st` 与 `.fn` 颜色一致；四种状态 RGB 如上；行高统一 `18px|18px|18px`、
  `flex-shrink:0` / `alignItems:center` / 重叠 `[]` / `.git-file:hover` 规则 0 条 / 无 tabindex；
  横向滚动 `.git-scroll` `clientWidth=287 / scrollWidth=568`、行 `min-width:max-content`；
  docs 折叠 `false→true` 且子项显示、再点复原；ArrowDown 焦点 `fablecode→src`；
  强制 `:hover` / `:focus-visible` 与加 `.on` 后文件树 `.nm`、面板 `.fn` 状态色均不变。
  截图 `target/v211-shots/git.png`、`git-panel.png`、`report.json`。
- **影响范围**：`design/ui-prototype.html`、`05-git-panel.css`、`docs/UI_DESIGN.md`、`CHANGELOG.md`
  （沿用 `01-tokens.css` / `03-shell.css` 的 v2.10 变量与文件树规则，不改 JS / HANDOFF / Java）。

## 2026-11-08 · U 独立色 / D 灰色系 / 删除态只在 Git 面板展示（UI_DESIGN v2.12）

- **前提**：工作区仍有前两轮（v2.10 + v2.11）未提交改动，全部保留，未 reset / checkout / 丢弃；本轮不提交、不 push。
- **U 独立色**：`01-tokens.css` 的 `--git-status-untracked` 由 `--success-text` #4cc38a（与 A 同色）改为
  既有 `--accent-text` #b9bcff（紫/蓝，此前已用于 `.btn-primary` / `.bp-item .cur`，但未用于 git 状态）。
  沿用语义 `-text` 角色而非 `--accent` 基色，符合 §4.1「文字不拿填充基色」；深色底上对比度约 9.4:1，
  与 A 绿 #4cc38a 三通道差 [109,7,117]，明显可区分。不新增 token、不散落硬编码色值。
- **D 灰色系**：`--git-status-deleted` 由 `--danger-text` #f0a0a0 改为 `--text-2` #a2a6b0 中性灰
  （R/G/B = 162/166/176，最大通道差 14，属灰；与 #f0a0a0 明显不同），在 `--surface` #1c1d22 上
  对比度 6.9:1 ≥ AA。变量保留，供右侧面板使用。
- **文件树不再显示 D**：`design/ui-prototype.html` 删去 `LegacyTransport.java`（`data-git="deleted"`）行，
  树内 `data-git="deleted"` 条目归零、树中不再出现 `LegacyTransport.java`；右侧 Git 面板 D 行
  （`.st.d` 与 `data-git="deleted"` 的 `.fn`）保留，否则无法展示 D 状态。`03-shell.css` 删掉已无实例的
  `.tree .row[data-git="deleted"] .nm` 规则。`04-tabs.js` 无 `LegacyTransport` / `data-git=deleted`
  依赖，未改动，键盘导航不受影响。
- **一一对应的收敛**：M / A / U 仍左右一一对应，D 仅右侧面板有。按用户明确要求执行，文档如实写明
  「删除态文件只在 Git 面板展示，文件树不显示」，不为凑一一对应把 D 加回树里。
- **保持**：`--git-status-modified` #e5c07a / `--git-status-added` #4cc38a 不变；`.st` 固定
  `line-height:18px` 与 `flex:0 0 auto`（`05-git-panel.css:18/20`）不动；左右面板横向滚动不压缩文件名、
  徽标垂直居中、文件树无 M 徽标、目录展开/折叠与键盘导航、右侧行只读无 hover、hover / focus / `.on`
  下着色不丢。`05-git-panel.css` 的 `.st.*` 与 `.git-file[data-git] .fn` 全部引用 `--git-status-*`，
  改变量即生效，本轮未改。
- **文档**：`UI_DESIGN.md` 升 v2.12（版本头、本次修订、实现基线、§4.1 / §5.2 / §8.1），原型头部版本同步。
  HANDOFF 的 D-014 / D-015 未涉及状态展示规则，不改；JavaFX 侧文件名状态着色仍未回改。
- **验证**：`node --check design/prototype/js/*.js` 全通过；`git diff --check` 退出 0；
  `mvn -q -DskipTests compile` 退出 0。Edge 无头 1440×900（`#git`）CDP 实测（`target/verify-v212.js`）：
  四态 RGB M rgb(229,192,122) / A rgb(76,195,138) / U rgb(185,188,255) / D rgb(162,166,176)；
  U≠A（通道差 [109,7,117]）；D 通道差 14、对比度 6.9:1、与 #f0a0a0 不同；树内 `deleted` 条目 0、
  `LegacyTransport.java` 0，右侧 D 行 1（`.st.d` 1）；M/A/U 6 对左右 color 逐一相同、每行 `.st` 与 `.fn`
  同色；8 行文字中心 Y 偏差 max 0 px、box 偏差 0 px、行高统一 `18px|18px|18px`、`flex-shrink:0`、
  `alignItems:center`、重叠 `[]`；`.git-scroll` `clientWidth=287 / scrollWidth=568` 可横滚、
  行 `min-width:max-content`、`.git-file:hover` 规则 0 条、无 tabindex；docs 折叠 `false→true` 且子项显示、
  再点复原；ArrowDown 焦点 `fablecode→src`、End 到 `notes/scratch.md`；强制 `:hover` / `:focus-visible`
  与加 `.on` 后文件树 `.nm`、面板 `.fn` / `.st` 状态色全部保持。截图 `target/v212-shots/git.png`、
  `git-panel.png`、`tree.png`、`report.json`。
- **影响范围**：`design/ui-prototype.html`、`01-tokens.css`、`03-shell.css`、`docs/UI_DESIGN.md`、`CHANGELOG.md`
  （不改 `05-git-panel.css` / JS / HANDOFF / Java）。

## 2026-11-08 · 修面板拖拽命中带跨接缝压住会话滚动条

- **缺陷**：左/右面板的 9px 宽度拖拽命中带向中央区一侧伸出（`.panel.right` `left:-9px`、
  `.panel.left` `right:-9px`），整条带子落在中央区里。中央区右缘正是 `.chat-scroll` 的 10px 纵向滚动条，
  实测 10 列里有 8 列被 `#rightResizer` 覆盖，点滚动条命中拖拽带——只能缩放面板，滚动条拖不动。
  同类问题：左命中带盖住第一个页签左缘 8px 与会话区左缘；页签栏 `+` 右缘 2px、抽屉页签按钮左缘 4px
  也在带子下面（`elementFromPoint` 实测）。
- **修法**：命中带改为贴在**面板自己这一侧的内缘**——`.panel.left .panel-resizer{right:0}`、
  `.panel.right .panel-resizer{left:0}`；宽度仍为 9px，仍不参与布局（默认截图不产生位移）。
  同时把「面板内缘留白 ≥ 9px」落成硬约束，让命中带只压空白：`.tree` 右内边距 6 → 10
  （`padding:2px 10px 12px 6px`，左内边距保持 6）、`.panel.left .panel-head` 右内边距 8 → 10、
  `.btn.btn-branch` 右外边距 8 → 10。1px 视觉强调线仍画在面板自己的边框上——定位上下文是面板
  padding box，故改为 `.panel.right .panel-resizer::after{left:-1px}` /
  `.panel.left .panel-resizer::after{right:-1px}`。抽屉上缘命中带维持外侧 `top:-9px`：它落在输入器
  底部留白上（发送按钮底边 651 < 带子顶边 668），移进抽屉反而会压住抽屉页签按钮的顶边。
- **文档**：`UI_DESIGN.md` §3.2 原型拖动写入命中带位置与留白约束（本次起文档不再记版本号，正文直接改）。
  HANDOFF 的 D-014 / D-015 是 JavaFX 侧缺口，与本缺陷无关，不改。
- **验证**：`target/verify-v213.js`（Edge 无头 1440×900 `#git`）14 项全通过：两条命中带都在自己面板内
  （左 `[294,303]` ∈ 面板 `[48,304]`、右 `[1105,1114]` ∈ `[1104,1392]`）；滚动条 10px 内 9 个采样列
  全部命中 `#chatScroll`（第 10 列是面板边框）；**在滚动条上按下并左拖 40px，右面板宽度 288 → 288
  不变**、body 无 `is-resizing-panel`；在命中带上拖 −30px，右面板 288 → 318、左面板 256 → 286
  仍可缩放；第一个页签左缘向内 1px 处命中 `.tab`；两条强调线分别落在 `[333,334]` / `[1074,1075]`，
  与面板边框重合。16 个评审场景前后截图像素比对（`target/v213-before` / `target/v213-after`：
  empty / failed / git / git-clean / git-norepo / long / no-project / no-sessions / permission /
  running / settings ×3 / small / standard / tabs）：差异**全部落在 x ≤ 294**，即左面板右缘窄条
  （文件树横向滚动条与长文件名裁剪边缘、标题行尾部按钮 2px），中央区与右侧面板 0 像素差异。
  截图 `target/v213-shots/`（`default.png`、`resizing-accent-line.png`、`report.json`、
  `zoom-left-seam.png`、`zoom-right-seam.png`）。
- **影响范围**：`design/prototype/css/03-shell.css`、`09-buttons.css`、`docs/UI_DESIGN.md`、
  `CHANGELOG.md`（不改 `design/ui-prototype.html` / JS / HANDOFF / Java）。

## 2026-11-08 · 设计文档去掉版本号与修订记录，历史迁到 `.mem/DOC-REVISIONS.md`

- **背景**：`docs/DESIGN.md` 与 `docs/UI_DESIGN.md` 长期把版本号 + 「本次修订 / 此前 X.Y」链写在文件头，
  两个文件正文因此各带一段只增不减的历史，改一次规格就要在正文里插一句「此前 X.Y」，越读越像归档。
  用户 2026-11-08 指令：**迁到 `.mem/`，以后文档直接改**。
- **迁移**：新建 `.mem/DOC-REVISIONS.md`——按文档分节，`此后变更` 记新条目（新的加在最上面），
  `迁移基线` 原文照搬迁出前的历史（`UI_DESIGN.md` v2.13 → 1.2 共 66 行、`DESIGN.md` 的「文档版本 0.9 /
  本次修订」两行），不拆条目、不改措辞、信息零丢失。三类记录分工写明：本文件 = 文档本身改了什么、
  `YYYY-MM-DD.md` = 当日实现流水、`CHANGELOG.md` = 面向实现的影响范围。
- **删改**：`UI_DESIGN.md` 删版本头与整条修订链（65 行）换成一行「修订记录」指针；同时清掉正文里
  12 处悬空版本戳（`（v2.12 同步）`、`（2026-11-02 定，HB-031；2026-11-07 v2.7 放开上限）`、
  `（v2.12 用户明确…）`、`### 3.4 中央区页签（2026-10-30 修订）`、`（v2.6）`、`（v2.4 重做）`、
  §5.2 / §8.1 的 `（v2.12）` 等），规则文字一条没动；§16.6 变更流程去掉「版本号 +0.1」与
  「文件头同步版本」两步，改为直接改正文 + 需要留痕写 `.mem/`。`DESIGN.md` 同样处理。
- **连带**：`design/ui-prototype.html` 头部 `Authority: docs/UI_DESIGN.md v2.13 (2026-11-08)` →
  `Authority: docs/UI_DESIGN.md`；`.agents/AGENTS.md` 两处「技术决策在 `docs/DESIGN.md` 追加记录」
  改为「直接改正文 + 决策写 `.mem/DOC-REVISIONS.md`」；`.mem/MEMORY.md` 维护约定与已拍板决策表各加一条。
- **验证**：`docs/UI_DESIGN.md` 一级、二级、三级标题共 **63 个一个不少**（仅 3.4 去掉日期戳）；
  `git diff` 逐 hunk 复核，全部为上述预期改动，无正文丢失；`.mem` 基线 66 行与迁出前原文逐行相同；
  全部文件保持 CRLF，`git diff --check` 无告警。
- **影响范围**：`docs/DESIGN.md`、`docs/UI_DESIGN.md`、`design/ui-prototype.html`（仅头注释）、
  `.mem/DOC-REVISIONS.md`（新增）、`.mem/MEMORY.md`、`.agents/AGENTS.md`、`CHANGELOG.md`
  （不改 CSS / JS / Java）。
