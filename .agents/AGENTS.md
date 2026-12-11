# FableCode · Agent 协作工作规则

> 本文是面向 **AI Agent（以及人类协作者）** 在本项目工作时必须遵守的**总入口规则**。编码细节规范见 [RULES.md](RULES.md)，文档地图见 [docs/README.md](../docs/README.md)，疑难问题排查记录见 [HARD-BUGS.md](../docs/HARD-BUGS.md)，当前任务见 [TODO.md](TODO.md)。

## 0. 进入项目先读什么

开始任何工作前，按顺序阅读（依赖关系在前）：

1. `docs/README.md` —— 文档地图与「一个事实只保留一处真源」的分工。
2. `docs/DESIGN.md` —— 架构、ACP、配置、日志、i18n、打包与服务契约。
3. `docs/UI_DESIGN.md` —— **界面规范唯一来源**；改任何 UI / 组件前必读。
4. `.mem/MEMORY.md` —— 项目长期记忆（环境、已定决策、踩过的坑）。
5. `docs/HANDOFF.md` —— **当前**交接状态（基线 / 最近完成 / 未验证项 / 下一步）。
6. `.agents/RULES.md` + 本文 —— 必须遵守的约束。
7. `.agents/TODO.md` —— **当前**可执行待办；历史在 `.agents/archive/`。
8. `docs/HARD-BUGS.md` —— **疑难问题排查记录**（类型 / 现象 / 排查过程 / 根因 / 解法 / 验证）。
   **修到「查很久才定位」或「第一版修错了」的问题，往这里加一条**；日常小改动不写。
   动手改原生 / 渲染 / 窗口相关代码前，先扫一遍对应类型，避免重走老路。

> 记忆可能滞后于真实状态；以 `docs/HANDOFF.md` 与仓库实际代码为准。历史审计、旧发布说明、
> 旧交接与旧待办在 `docs/archive/`、`.agents/archive/`、`.mem/archive/`，只作追溯，不作为实现依据。

## 1. 硬性约束（违反即失败）

- **用户可见文案禁止硬编码英文字面量**：必须通过 `I18n` 门面引用 `messages_en.properties` 中的 key（key 集中在 `I18nKeys`）。缺失 key 时显示 key 本身并记 `WARN`，不得出现空白按钮或 `!key!`。
- **敏感信息不得进入日志/配置/明文**：API Key、Bearer 头、`env` 值一律脱敏或不落盘；默认不记录用户消息内容。
- **不静默降级技术基线**：JDK 25 是基线；若需回退到 21，必须在 `pom.xml` 注明原因并写进发布说明。
- **不臆造 FableUI API**：使用组件前核对 `fableui/src/main/java` 真实存在的 API（能力映射见 `UI_DESIGN.md` §15）。
- **测试范围**：完成任务验证时，默认**只跑当轮修改过或新新增的功能对应的定向测试**；**不跑全量测试**。全量测试仅在用户明确要求时才执行。
- **不修改既有决策**：如需调整，先直接改 `docs/DESIGN.md` 对应章节，并在 `.mem/DOC-REVISIONS.md` 留一条（理由 / 权衡 / 日期），再改动代码。

## 2. 工作流

遵循「探查 → 约束 → 证据 → 执行 → 验证 → 交付」：

1. **探查**：读上述文档，确认当前里程碑与任务（`TODO.md`）。
2. **约束**：遵守 rules + 本文 + ADR；新增约束需成文。
3. **证据**：不靠"应该/大概"；涉及 FableUI、JDK、OpenCode ACP 的行为必须核对真实源码/输出。
4. **执行**：只改任务范围内代码；分层清晰（UI 不碰协议/文件/git，见 `docs/DESIGN.md` §2.1）。
5. **验证**：编译通过；跑测试时按 §1 铁律只跑当轮修改或新功能定向测试（默认不跑全量，除非用户明确要求）；界面改动要真窗跑一遍并截图。
6. **交付**：更新 `HANDOFF.md`、`.mem/` 每日文件、`TODO.md`，提交信息遵循规范。
   （2026-11-11 起不再维护 `CHANGELOG.md`：实现与影响范围记录在 `.mem/YYYY-MM-DD.md`。）

## 3. 文档维护纪律

- 每个里程碑完成：更新 `docs/HANDOFF.md`、`.mem/MEMORY.md` 与当日文件、`.agents/TODO.md`。
- 每个技术决策落地：直接改 `docs/DESIGN.md` 或 `docs/UI_DESIGN.md` 对应章节（不写版本号、不追加修订记录），
  决策 / 理由 / 权衡 / 日期写进 `.mem/DOC-REVISIONS.md`。
- 修完疑难问题：在 `docs/HARD-BUGS.md` 追加一条（按六段格式）。
- **不再复制历史**：`HANDOFF.md` 只留当前基线、最近完成、未验证项和下一步；`TODO.md` 只留当前可执行项；
  旧流水进 `docs/archive/`、`.agents/archive/`、`.mem/archive/`，当前文档只链接归档。
- 不留下"仅存在于口头"的约定：任何约束都要落到某份文档里。

## 4. 跨会话记忆

- 重要进展、坑、结论写入 `.mem/MEMORY.md`；单日工作写 `.mem/YYYY-MM-DD.md`。
- 交接给下一个 Agent 时，`docs/HANDOFF.md` 必须准确反映"当前在哪、下一步做什么、已知阻塞"。

## 5. 其他

- 首期仅英文文案；不实现语言切换 UI。
- Agent 返回的文本、代码、命令、路径、分支名**不翻译**。
- 权限审批、分支切换、取消等系统提示通过 key + 参数渲染，日志只记 key 与参数。

## 6. 原型 → JavaFX 移植检查单（2026-11-08 建立，2026-11-09 补全）

> **本节必须随实践生长**：每新增一条 HB 或 D，回看一次——属于下表未覆盖的新类别就补进 §6.2 / §6.4，
> 否则至少在 §6.1 案例里加一行。第一版 §6 之后只往案例表补了「抽屉 / 图标」两行，根因类别与等价关系
> 没有随之扩展；HB-040、空态两轮居中、生产入口差异、D-020 都没进检查单，这正是下一轮返工的原因之一。

### 6.1 为什么多轮迁移一直有偏差：根因分类

**总判断**：不是「数值抄错」，而是把浏览器 / CSS 的完整语义**降维**成 JavaFX 里若干孤立数值 + 一张静态截图，
且没有建立「规格 → 实现 → 验证」逐条勾销的闭环。已有的 20 条偏差（D-001~D-020）与 9 条同类疑难
（HB-032~040）可归为七类：

| 类别 | 本质 | 代表案例 | 第一版 §6 为什么没拦住 |
|---|---|---|---|
| A 规格漏读 | 只抄声明，不读注释 / 不列规则清单 / 不查 `hidden` 节点 | 命中带留白 ≥9px（写在注释里）、`.check-result` 默认 `hidden`（D-020）、`margin:0 auto` 只修了垂直没修水平（空态修两轮） | 只提「注释也是规格」，没要求把该区域**所有规则与 DOM 节点列成清单** |
| B 平台等价缺失 | CSS 属性在 JavaFX 没有同名物，等价关系没建立 | `-fx-margin` 不存在（HB-040）、`flex:1`（空态）、`margin:0 auto`、`:active` 需手工置伪类（D-006）、`[hidden]` 要 visible+managed 双设、TextArea 内部三层底色（D-021） | 只散落记了 `flex:1` 与 `:active`，没有一张完整映射表（现补 §6.2） |
| C 状态与优先级 | 层叠 / 伪类 / 焦点 / 来源优先级 / 动效状态闸门没对齐 | 基类 `:hover` 边框漏出、CSS(AUTHOR) 压过 Java setter（HB-038 / HB-027）、`:focused` 与 hover 叠加导致「时有时无」、同一属性双声明（D-017 附带）、旧 RPC 响应覆盖已收到的 Agent 状态通知（HB-050）、静止工具行被流光染色（HB-058） | 有「变体显式覆盖」，但没覆盖「同一属性两处声明」与「焦点态干扰」；协议驱动控件还需验证响应 / 通知先后顺序 |
| D 布局职责错配 | 把布局引擎的活搬到 Java 手算，还把结果固化成约束 | 列宽写进 `minWidth` 正反馈（HB-035）、逐列 floor + 全量重设（HB-037 第一轮）、125% 像素吸附（HB-037 第二轮）、手算列线叠节点（HB-036） | 硬规则已覆盖，但**没要求先量 pref / width / outputScale 再改代码** |
| E 验证方法缺陷 | 只拍静态常态 / 只看 fixture / 基线混批 / 不量数据 | `lookupAll` 布局前 0 命中（HB-033）、`.root` 字号全站重绘（HB-032）、生产入口是空壳（用户从 `App.java` 启动才发现）、`target/after` 混两批图差点误判、行内代码选区行高测试未加载 CSS / 只断言高度不断言中心（HB-087） | 只写「出交互态图 + 三档缩放」，没写**验收入口清单、基线卫生、hidden 节点核对** |
| F 横向扩散缺失 | 一条原型规则被多页 / 多组件复用，只修一个调用点 | `.settings-foot` 三页共享（D-017 / D-018）、`LucideIcon` 影响全站图标（HB-039）、`FRows` 覆盖 6 类行（D-006） | 没有「改一处 → 扫全部调用点」这个动作 |
| G 流程闭环 | 经验沉淀滞后、完成判定过早 | 空态居中修两轮、列宽抖动修两轮、抽屉 / 状态栏 / 空态 / 横线均由用户先发现；HB-040 等新坑没回写、§6 类别长期不扩展 | 没有「用户报一条 → 回规格清单扫同族」与「宣布完成前自检」 |
| D / E 会话窗口化 | 皮肤子容器在控件布局返回后继续改写滚动位置 | 长会话滚轮、滑块跨 pulse 回弹（HB-097） | 要逐 pulse 测量可见行的场景位置与滑块抓点 |

**「一轮又一轮」的直接机制**：每轮只修用户指出的那一个现象（点状修复），验收只证明「改了 / 变了」，
没证明「等于原型」；于是同一条规则里没被这一轮碰到的轴、状态、页面、DPI，必然在下一轮被用户发现。
空态（垂直 → 水平）、抖动（算法 → 高 DPI）、横线（位置 → 三页共享）都是这个模式。
用户反复说「还是有抖动」「还是没有居中」「抽屉也无法上下调整」，本质是在提醒：**回到规格清单，别沿着上一版思路继续调数值**。

### 6.2 原型 CSS → JavaFX 等价映射表

> 迁移一个区域前，把该区域用到的每一行原型 CSS 在下表里找到落点；
> **没有落点的先停下来设计，不要用近似数值糊过去**（近似数值就是下一轮偏差的种子）。

| 原型声明 | JavaFX 等价 | 漏做 / 做错的症状 | 案例 |
|---|---|---|---|
| `margin-top/bottom` | 父容器布局约束 `VBox.setMargin` / `HBox.setMargin`；**没有 `-fx-margin`** | 线 / 块贴住上一个兄弟 | HB-040 |
| `padding` | `-fx-padding`（在 border **内侧**） | 拿它顶 margin：带 border 的节点不下移，只有内容被推远 | HB-040 / HB-022 |
| `border` | `-fx-border-*`；border 属于 insets，子节点自动排在其内 | 再叠 1px padding 会露出窗口底色缝 | HB-035（表格缝隙） |
| `background: transparent`（输入控件放在带底色外壳内） | 同时覆盖节点自身 `-fx-control-inner-background` 与内部三层 `.scroll-pane` / `.viewport` / `.content`；三层规则特异性更高，漏了就露出 sunken | 输入区比外壳暗一档 | D-021 |
| `:focus-within` | JavaFX 无此伪类，监听子节点 `focusedProperty()` 给外壳手工置同名伪类 | 聚焦时外框无反馈 | D-021 |
| 浮层 `position:absolute` + 固定 `left` | 定位基准是最近的 positioned 祖先；多个锚点共用容器时按锚点 `offsetLeft` 动态对齐，别用固定值 | 第三个芯片的浮层停在容器最左边 | 2026-11-09 |
| `.pop-item` 两行版式（标题 + 描述） | `PopoverItem.description(...)`：可换行 Label 由 FFlex 分配文字列宽度，组件声明水平内容偏向，父布局先定宽再测高；不固定扣除未显示的图标 / 勾选空间 | 描述提前换行 / 裁字 / 相邻行重叠 | D-022、HB-051（已收敛） |
| 浮层底部分隔线 + 脚注 | `addSeparator()` 与脚注的 `border-top` 二选一；两者都画就多一条线。共用组件时统一宽度与线数 | 某个浮层底部双线、三个浮层宽窄不一 | 2026-11-09 |
| 控件尾部的 chevron / 图标 | 用 `LucideIcon` 作 graphic（含尺寸与描边色），不要用文本字符 `‹` / `>` 冒充；`GRAPHIC_ONLY` 时记得补 `setAccessibleText` | 箭头方向与形状都不对、无障碍文本丢失 | 2026-11-09 |
| `margin: 0 auto` | 外层 `StackPane` + `Pos.TOP_CENTER`（ScrollPane 内容一律靠左上） | 宽窗口下整列贴左、与输入器不同轴 | 空态第二轮 |
| `flex: 1` | 优先 `FFlex.setGrow(node, 1)`；旧容器等价写法是 `vgrow=ALWAYS` + `maxHeight=MAX` + 容器 `fitToHeight(true)` | 节点贴顶、不参与剩余高度 | 空态第一轮 / 2026-11-18 |
| 有限宽度下自动换行与窗口测高 | 滚动容器声明 `getContentBias()=HORIZONTAL`，按传入宽度计算正文 `prefHeight(width)`；仅覆盖测高但不声明偏向仍可能收到 `-1` | 首显按单行高度量窗口，末行被视口裁掉并出现无必要的滚动条 | HB-042 |
| `display:flex; gap` | `FFlex.gap(...)`（CSS `-fx-spacing` 同一通道）；旧容器用 HBox / VBox + `-fx-spacing`（**只在一处声明**） | Java 构造器与 CSS 双声明，实际值靠优先级决定 | D-017 附带 / 2026-11-18 |
| `justify-content` | `FFlex.justify(START / CENTER / END / SPACE_BETWEEN / SPACE_AROUND / SPACE_EVENLY)`；旧 HBox 用 `setAlignment(Pos.*)` 的 hpos | 剩余空间分配错、尾部控件被推错位置 | 2026-11-18 |
| `align-items:center` | `FFlex.align(Align.CENTER)`（逐子节点可 `setAlignSelf`），但 `FFlex` 默认 `fillCrossAxis=true`（等价 `fillHeight`），子节点被拉伸填满时对齐不生效，需 `.fillCrossAxis(false)`；旧容器用 `setAlignment(Pos.CENTER_LEFT / CENTER)` | 行内高低不齐；文字贴行上半部（结果行单行标题踩过） | 2026-11-18 / 2026-11-27 |
| flex 中的空白占位 | `FFlex.spacer()`（同时设置 HBox / VBox grow，便于渐进迁移） | 手写 `Region` + `setHgrow` 重复、漏设 grow | 2026-11-18 |
| `flex-wrap: wrap` | `FWrapRow`：`gap` / `lineGap`、行内 grow / shrink、justify / align；行高取该行最高子节点 | 手写 FlowPane 无法按权重伸缩；行高算错导致下一行重叠 | 2026-11-18 |
| `display:grid` + 权重列 | `FGrid`：固定列数 + `columnWeights`、`-fx-hgap` / `-fx-vgap`、跨行 / 跨列、单元格 `Pos` 对齐 / fill | 用 GridPane 百分比列 + 手写 grow，列宽/行高与跨行列不一致 | 2026-11-18 |
| 简单垂直堆叠 / 组件根 | 继续用 VBox；只有需要 grow / shrink / 逐子节点对齐时才换 `FFlex.column` | 为迁移而迁移，增加 API 面积却不改变行为 | 2026-11-18 |
| 浏览器 flex 测量 | `FFlex` 在测量 / 分配阶段就 `snapSizeX/Y`、`snapSpaceX/Y`；交叉轴负偏移不要夹成 0 | 整体 1px 偏移、按钮 / 文字下移 3px | HB-047 |
| `text-align:center`（空态 / 说明块） | Label `setTextAlignment(TextAlignment.CENTER)` + `setAlignment(Pos.CENTER)`（CSS：`-fx-text-alignment` + `-fx-alignment`） | 只居中整块时，限宽折行的第二行仍左对齐；窗口变窄才暴露 | 2026-11-13 首屏（左栏 / 会话 / 无页签 / 设置空态） |
| `overflow:hidden` + `border-radius` | 末行 `background-radius` 收圆角或 `setClip`；表格外框靠容器 | 选中行底色把外框圆角盖成直角 | HB-035 |
| `overflow-x:auto` + `min-width:max-content` | `FScrollPane(fitToWidth=false)` + 行 `minWidth=USE_PREF_SIZE` | 长文件名被省略、分组标题悬停底色不满宽 | D-014 / D-015 |
| `white-space:nowrap; text-overflow:ellipsis` | Label `minWidth=0` + `maxWidth=MAX` + 省略 + tooltip | 文字撑破单元格 / 截断无提示 | D-004 |
| 文本选区高亮带（原型 `::selection`） | `FTextSelection` 固定带高 + `bandInkAligned()`：先按行盒居中，再上移半段行距；含 CJK / emoji 再让出回退字形的上升 | 文字贴在选区块顶端、下方多 3～4px，中文贴上沿 | HB-099 |
| 中英混排的视觉重心 | 代码正文字体选行盒 ≥1.2em 的等宽字体（JBM），回退 Consolas 时补回退字形上升；不要用 `TextFlow` 基线解释 | 中文看起来比英文高一截，但两个 span 基线相同 | HB-100 |
| `min-width: 0`（弹性列） | `center.setMinWidth(0)` 只代表「可以被分配得更窄」，内容真实下限仍由内部控件 `minWidth` 决定；预算必须用它，别写经验数值 | 右栏展开后中央区没压缩、输入器顶到右栏下面 | HB-101 |
| 列表重建（原型 diff / 虚拟滚动） | 用原地同步（移除多余 + 正确顺序搬移），不要 `setAll()` 整体替换；`setAll` 会先清空，挂载在行上的动画 / 监听会重启 | 底部状态行扫光跳回起点，像闪一下 | HB-102 |
| `table-layout:fixed` + `<colgroup>` | 权重列 + 按设备像素栅格分配（`floor(contentWidth * outputScale)`） | 无限变宽、拖动时后续列抖动 | HB-035 / HB-037 |
| `:hover / :active / :focused` | `:hover` 自动；行不是 ButtonBase，`:pressed` 用 `FRows.install` 手工置位；伪类不计入特异性 | 按下无反馈、变体漏覆盖基类、焦点态干扰 hover | D-006 / HB-007 / HB-029 |
| `[hidden]` / `display:none` | `setVisible(false)` **且** `setManaged(false)`（只设 visible 仍占位） | 隐藏块留空白；默认 hidden 的节点整条缺失却看不出来 | D-020 |
| `position:sticky/fixed`、`transform`、`transition` | **无直接等价**，需分层 / 覆盖层 / 动画重新设计 | 用 translate + 近似偏移凑，后续必然错位 | HB-025 |
| CSS 变量 / token | `-fx-fableui-*` 只在 `tokens.css` 定值，`base.css` 只引用 | 组件里出现色值字面量 | HB-021 |
| `父容器:disabled .label`（禁用态后代规则） | 伪类挂到节点自身（`.f-field-label:disabled`）；`:disabled` 会向下传播到每个后代 | 命中子树后该子树里 `TextInputControl` 的 `-fx-text-fill` / `-fx-prompt-text-fill` 全部失效：深色主题下输入文字变黑，底框与内边距仍正常 | HB-046 |

### 6.3 移植时最容易漏的八件事

1. **注释也是规格**：原型 CSS 的注释写着约束（命中带留在面板自己这一侧、面板内缘留白 ≥9px、
   行悬停按容器底色分层），只抄声明不读注释，一定会做错位置。
2. **几何归属**：`table-layout:fixed` + `<colgroup>` + `overflow:hidden` 是布局引擎在干活；
   换成 `HBox` 手算列宽时，「不溢出、按栅格取整、裁剪圆角」这三件事必须逐条补上。
   `flex:1` 也不是白给的：JavaFX 里等价写法是「子节点 `vgrow=ALWAYS` + `maxHeight=MAX` +
   容器 `fitToHeight(true)`」，只把节点塞进 VBox 会让它贴在顶部（空态居中就是这么丢的）；
   水平方向的 `margin:0 auto` 同理，ScrollPane 不会替你居中。
3. **状态覆盖**：原型的 `.btn` 基类在 `:hover` 里设边框，`.btn-status` 只改背景——这在 CSS 里成立，
   在 JavaFX CSS 里同样成立；变体漏写一个属性就会被基类「漏」出来。同一属性也别在 Java 和 CSS 各写一遍。
4. **像素栅格**：JavaFX 会把 Region 尺寸吸附到 `1 / outputScale` 的整数倍（125% 屏是 0.8px）。
   按 1px 算出来的宽高在真机上会被二次吸附，出现累积误差、溢出与抖动。
5. **验证矩阵**：离屏截图只跑一次布局、不经过脉冲，拍不到 hover / pressed / 拖动 / 滚动条反馈；
   100% 截图也拍不到高 DPI 吸附问题（三档缩放与真窗口验证见 §6.4）。
6. **隐藏节点与「缺失」**：对照原型 DOM **逐个节点核「有没有」**，而不是看图像像不像。
   `[hidden]` 节点、空态、默认 disabled、结果行、不可见图标在静态常态图里全是「零差异」——
   图标不可见但仍占 15px（HB-039）、`.check-result` 整条缺失（D-020）都是用户先发现的。
7. **共享规则 / 共享组件的横向扩散**：原型一条 `.settings-foot` 被三页复用，一个 `LucideIcon` 被全站复用。
   改一个调用点后必须 `grep` 出全部调用点逐个确认；漏一个就是下一轮返工。
8. **验收入口与基线卫生**：离屏截图全在 `-Dfablecode.preview=<scene>` 的 fixture 场景下拍，
   而生产入口（`preview` 为空）走的是另一条空数据分支——用户从 `App.java` 启动看到空壳才发现差异。
   每轮对比的 before / after 必须**整批重拍**、目录带轮次，不复用上一轮残留图（11-08 混批差点误判）。

### 6.4 硬规则

**几何 / 布局**

- 能用布局容器（HBox / VBox / GridPane / 约束绑定）表达的几何**不要手算**；
  必须手算时：宽度只由父容器驱动（`minWidth=0`、`maxWidth=MAX`），**不得把计算结果写进 `min`**，
  按 `1 / outputScale` 取整，一次只改受影响的列 / 行。
- 分隔线、强调线、选中边**改现有节点的 border / background**，不新增节点叠画；
  **带 border 的节点要整体位移时用父容器 `setMargin`，不要加 `-fx-padding`**（HB-040）。
- 结构尺寸（面板宽、抽屉高、行高、页签高）放 Java 常量；纯绘制尺寸（内边距、圆角、1px 线）放 CSS，
  同一属性**只能有一处声明**：CSS 的尺寸会静默压过 Java setter（AUTHOR > USER），两边都写必然出现「拖不动」；
  `gap` / `-fx-spacing` 之类容器属性同理，Java 构造器写了就不再写进 CSS。
- 页面样式只写栅格与区块排布；可点击节点的 hover / pressed / focus 属于组件，不写进 `pages/`。
- 隐藏节点必须 `visible=false` + `managed=false` 成对设置；默认隐藏的节点也要有对应实现，
  不能因为静态图看不见就整个省掉（结果行、空态、只读横幅、未保存提示）。

**状态 / 默认值**

- 组件变体必须显式覆盖基类的 `border` / `background` / `text-fill` 三类属性，不能只覆盖「看起来相关」的。
- 组件给节点挂样式类时必须有兜底：类没被定义时也要有可用的默认外观（图标尤其容易「静默消失」）。
- 活动栏 / 开关型图标**不因「它是第一项」自动选中**；选中态必须跟随真实面板开合，面板收起时同步清空（`FActivityBar`、`Workbench`）。
- 动效（扫光 / 呼吸 / 旋转）只在自身**运行状态**下改绘制属性；布局、场景、可见性等非动画回调不得绕过 `active` 闸门直接染色。给多目标共享一个光带颜色时，还原值仍要按目标逐个记录（HB-058）。
- 循环动画（旋转 / 脉冲）除了业务 `active`，还要按 `isVisible()` 与 `getScene() != null` 双重门控，离屏或隐藏即 `stop()` 并复位起始姿态（`StatusTaskIndicator`）。JavaFX 不支持 CSS 动画，动效一律用 `Transition` 实现。
- 边缘对齐按**墨迹**算，不按盒子的 padding 算：容器内边距 + 控件自带内边距要一起加起来接近目标值（状态栏左 12 / 右 5+7）。
- 样式表拥有 `-fx-text-fill`、`-fx-background-color` 这类属性：程序化写入会被**任何一次样式重算**覆盖回样式表值。做渐变 / 变色动画要么监听被冲掉后立刻补写（`FTextShimmer`），要么别用这些属性。
- 让一个子树可压缩，`setMinWidth(0)` 要设在**真正把最小宽往上算的那一层**（`Region.minWidth` 是子树最大值的传递）；只设外层容器，内层仍会把最小宽顶回去，布局表现为「中央区不缩、内容压到旁边的面板下面」。
- 长度不可控的文案（模型 id、路径、URL）不能参与撑宽：要么单独可缩 + 省略 + tooltip，要么换行；靠抬高容器硬底兜任意长度的文本，一定会被更长的字符串打穿。动作按钮永远 `USE_PREF_SIZE`，宁可省略展示值也不让按钮离开容器。为了留住动画槽而让常驻占位把文字推离边缘，属于「对齐错了换一点抖动」的坏交易。

**验收**

- 每个组件至少出一张 **hover / pressed / focus / 拖动中** 的截图（`-Dfablecode.shot.force=<selector>:<pseudo>`）；
  静态常态截图不算验证过交互。
- UI 验收同时看 **100% / 125% / 150%**；拖动、滚动、自适应必须在**真窗口**里试一遍。
- 每个区域至少核三类入口：**生产入口**（不带 preview）、**全部状态场景**
  （settings / settings-empty / settings-readonly / settings-dirty / settings-invalid / settings-logging / settings-about…）、
  **hidden / disabled / 结果态**。
- 修改前后基线同批重拍；用 `Px` 量坐标、`PngDiff` 看 bbox、`Crop` + `PngDiff` 证明「整体平移而非内部变化」，
  **不要只凭「看起来对了」宣布完成**。
- 出现「差 1–2px」「时有时无」「还是有…」先**量数据**（`localToScene` 坐标、pref、width、
  `getOutputScaleX`、DOM 节点清单），再改代码；改完把量到的证据写进 `HARD-BUGS.md`。

**流程**

- 迁移一个区域前，先把该区域原型 CSS 的**每条规则 + 每个 DOM 节点**列成清单，实现后逐条勾销；
  勾不掉的登记为 D-xxx，不要留「看着差不多」。
- 用户报一条偏差时，先回到清单把**同规则、同组件、同轴、同状态的其它项一起扫一遍**，再动手；
  禁止只修被指出的那一个点。
- 每新增一条 HB / D，回看本节：属于新类别就补进 §6.2 / §6.4，否则至少在 §6.1 案例里加一行。
- 交付前明确告诉用户**哪些没覆盖 / 没验证**（浅色主题、结果态、真窗口拖动等），不要只报通过项；
  修改默认不提交不推送，等用户确认。

### 6.5 迁移工作流：规格清单 → 逐条勾销

1. **列规格**：打开原型该区域的 HTML + CSS，把规则、节点、`hidden` / 状态态、注释里的约束列成表（§6.2 是索引）。
2. **定落点**：逐条写 JavaFX 等价物；没有等价的（sticky / transform / 过渡）单独设计，不用近似数值凑。
3. **实现 + 横向扩散**：改组件 / 共享规则后 `grep` 全部调用点，逐个确认（F 类）。
4. **验收矩阵**：生产入口 + 全状态场景 + 交互态（force）+ 100/125/150 + 真窗口拖动 / 滚动；
   before / after 同批重拍（E 类）。
5. **勾销与回写**：清单逐条打勾，剩余登记 D-xxx；新坑写 HB 并**回写本节**；交付时列出未覆盖项。

### 6.6 返工前先问自己

**迁移前**

- 这个区域的原型 CSS 规则与 DOM 节点我列全了吗？`hidden` 节点、注释里的约束、共享规则都在清单里吗？
- §6.2 里每条声明都有 JavaFX 落点吗？有没有「没有等价物却用近似数值凑」的？

**改之前**

- 这个效果在原型的 CSS 里是哪条规则给的？那条规则依赖的定位上下文 / 层叠顺序 / 盒模型，JavaFX 里等价物是什么？
- 我改的是「样式」还是「布局」？布局的数值应该由谁算——我，还是布局引擎？
- 这条规则会不会被更靠后的规则覆盖？我覆盖了基类的全部相关属性吗？
- 用户报的是**一个点**，这条规则还作用于哪些页面 / 组件 / 轴 / 状态？全部调用点列出来了吗？
- 我在用 padding 顶 margin 吗？带 border 的节点整体位移该用谁的 `setMargin`？

**宣布完成前**

- 静态图看不见的东西（hidden / disabled / 结果态 / 生产入口）我核过了吗？
- 我证明的是「改了」还是「等于原型」？有坐标 / bbox / 平移等价的定量证据吗？
- 用户说「还是不对」时，我是回到规格清单，还是沿着上一版思路继续调数值？
- 这一轮的新坑回写 §6.2 / §6.4 了吗？未覆盖项告诉用户了吗？
