# 疑难问题排查记录（HARD BUGS）

## HB-109 非最大化窗口分数缩放下标题栏按钮悬停露 1px 暗缝、移开后残留竖线

- **类型**：JavaFX 分数 DPI、Region CSS 背景绘制、增量重绘脏矩形。
- **现象**：用户确认问题机是 **2K 分辨率、125% 缩放**：非最大化窗口下关闭按钮悬停 / 按下时背景最右缘差 1px 铺不满，露出暗色缝隙；鼠标移开后最右一列残留红色竖线；最大化状态正常。
- **复现**：本机 1080p 无法直接改分辨率，用 `-Dglass.win.uiScale=1.25` 模拟 125% 缩放，临时探针 `FxWindow.attach(stage)` 建同款非最大化窗口并贴屏幕右缘，选使客户区逻辑宽带小数的物理窗口宽（如 `stage.setWidth(1201.6)` → 物理宽 1502px → scene 逻辑宽 `1188.8`、按钮最大 X = `1188.8`）。AWT 抓屏确认：悬停红色只到 x=1910，最右客户区像素 1911 为标题栏底色 `#1C1D22`；移开后的残留在本探针下没稳定复现，但同一机制可解释（另在 150% 下复现了 `scene=990.667` 的同类暗缝）。
- **根因**：按钮右边界超出客户区逻辑右缘约 0.67 逻辑像素；Region 的 CSS 背景按逻辑边界铺、并参与脏矩形计算，增量重绘会漏掉最右一列物理像素。对比实验：`scene.snapshot` 会全量重绘，快照里最后一列已是完整红色，随后再抓屏也变红，证实场景图本身绘制正确，问题在**增量脏矩形**。悬停进入时若背景几何有变化，脏区能覆盖到外扩部分；而按下态与悬停态 insets 相同时只换颜色，最右一列仍保留悬停旧色（暗缝变成旧色残影）。
- **解法**：只改 `fableui/.../theme/base.css`：给标题按钮的悬停 / 按下背景加右侧负 inset，让背景向右多铺 1–2 逻辑像素（超出窗口被场景裁掉）：`.f-title-button:hover` / `.f-title-button-close:hover` 用 `-fx-background-insets: 0 -1 0 0;`，`:pressed` 两态故意用 `0 -2 0 0`——两态背景边界不同，从 hover 切到 pressed 时才会触发 Region 重绘整个外扩区域，消除旧色残影。多出的 1–2px 落在相邻按钮空白边距或窗口右缘，不压图标。Java 侧无需改动（实验中尝试过子节点 `Rectangle` 背景，因同样受脏区限制且增加复杂度而回退）。
- **验证**：先在 125% 下用 `stage 1201.6`（scene 1188.8）复现原 CSS：悬停 / 按下红色只到 x=1910，最右客户区像素 1911 为 `#1C1D22` 暗缝；修复后同条件悬停最右像素为 `#C94A4A`、按下为 `#A83B3B`、移开后恢复 `#1C1D22`，无残留。再覆盖 125% 下多组带小数 scene 宽（1188.8 / 1289.6 / 1389.6 / 1489.6）以及 1.5 / 1.75 / 2.0 缩放的同类断言，全部通过；`mvn -q -pl fableui test` 全绿。最大化窗口不受影响。
- **教训**：JavaFX 在分数缩放下最右/最下 1px 的缺失不一定是「画不到」，`scene.snapshot()` 与屏幕抓屏对比即可区分「场景图绘制」和「增量脏区」；背景颜色切换想覆盖外扩边，必须让两态几何不同以触发布局/背景边界失效，仅改色会漏掉外扩列。

## HB-108 工具行详情「滚不动」+ 选区只能上下不能左右：纵向条被 NEVER 掉、自动滚动只认一层一轴

- **类型**：JavaFX `ScrollPaneSkin` 的滚动条策略副作用、嵌套滚动、拖选自动滚动的适用面。
- **现象**：用户报「agent 活动 detail 视图，鼠标选中的时候，无法上滑（翻页），也无法向左右移动选择」。
- **排查（读 JavaFX 27 源码，`javafx-controls-27.0.1-sources`）**：
  1. 详情是 `FScrollPane.of(host).horizontalOnly().fitToWidth(false)` + `setMaxHeight(140)`，而 `horizontalOnly()` 把 `vbarPolicy` 设成 `NEVER`；详情文本是多行（`String.join("\n", detailLines())`），高度远超 140。
  2. `ScrollPaneSkin.layoutChildren()` **无条件**调用 `updateVerticalSB()`，纵向条不可见时走 `else` 分支执行 `viewContent.setLayoutY(0)`——每次布局脉冲都把内容按回顶部。
  3. `viewRect` 的 `ScrollEvent.SCROLL` 处理器只看 `vsb.getVisibleAmount() < vsb.getMax()`（内容比视口高就成立）就 `vsb.setValue(...)` + `event.consume()`——它认为自己滚了，事件不再冒泡给会话列。
  4. 合起来：滚轮在详情上转，内层内容闪一下被按回原位，外层会话列又收不到事件，屏幕上什么都不动；140px 以下的输出永远看不见。
  5. 横向：`FTextSelection` 的 `autoScrollPane` 是**单个**容器（会话列），`updateAutoScroll()` / `stepAutoScroll()` 只比 `pointerSceneY` 与外层视口上下沿、只改 `vvalue`。指针移到详情左右边缘时既没有 `hvalue` 推进，也不认嵌套在文字下的内层容器，选区只能停在可见边缘。
- **解法**：
  - `FStatusRow.detail(String)` 改 `bothDirections()`，高度上限提到 `DETAIL_MAX_HEIGHT = 240`。纵向条一旦按需可见，`ScrollPaneSkin` 只在「确实滚动了」时 consume，到顶 / 到底的事件自动冒泡给会话列——嵌套边界透传不需要手写转发。
  - `FTextSelection` 改为「多层接力 + 双轴」：`scrollChainFor(run)` 从命中文本向上收集所有 `ScrollPane`（内层在前，`autoScroll()` 传的会话列兜底）；`scrollAxis()` 每层每轴按各自 `getViewportBounds()` 的 scene 矩形算越界并推进 `hvalue` / `vvalue`；`stepAutoScroll()` **每帧每轴只让一层滚**（内层还有余量就由它吃，到头才轮到外层），否则内外同时滚会让内容跳两倍；`hasScrollDemand()` 要求「某层该方向越界且未到端」，避免指针停着时空转节拍；`tickAutoScroll()` 滚动后先 `collectRuns()` + `remapAnchor()` 再 `updateFocusFromPointer()`，否则命中的还是滚动前的坐标。
- **验证**：`FTextSelectionAutoScrollTest` 6 → 8 项（新增「拖过内层右边缘滚 `hvalue` 且选区继续延伸」「指针同时越出内外两层时先滚内层、内层到底才接力外层」；后者在改前必红，因为旧实现只会滚外层且不滚内层）；新增 `FStatusRowDetailTest`（30 行输出：纵向条不能是 `NEVER`、高度封顶 240、内容高于视口、`setVvalue(1)` + 重新布局后内容仍上移而不是被按回顶部）。全量 `mvn -o test`：**fableui 124 + app 793（合计 917）/ 0 失败 / 0 错误 / 6 跳过**。
- **教训**：① `ScrollBarPolicy.NEVER` 不只是「不显示条」，它会连带把该轴的滚动能力废掉（内容被按回原位），要「能滚但不要条」不能靠这个策略；② 凡是「嵌套滚动 + 拖选自动滚动」的功能，自动滚动目标必须是**链条**而非单个容器，且必须规定同一轴上一帧只能有一层动，否则就是双倍位移；③ 命中 / 裁剪判断依赖缓存的包围盒，滚动后不重算就会把焦点定位到滚动前的位置——这类「看起来滚了但选区不跟」多半是这个原因。

## HB-107 滚动时文字 / 图形带「黑影」：布局阶段新建的行当帧还没套 CSS

- **类型**：JavaFX 脉冲顺序（CSS → 布局 → 渲染）、虚拟列表行回收、样式表解析时机。
- **现象**：`filepane`、`diffpane` 滚动时文字周围有黑影、像在抖；追加「快速拖 `GitGraphPane` 时图形也有黑影」。静止时完全看不到，只有滚动才出现；diff 页比代码页明显，因为增删行有浅色底，黑字反差最大。
- **排查**：三个视图（`CodeLinesView` / `DiffLinesView` / `GraphLinesView`）的 `layoutChildren()` 都是「滚出视口的行 `getChildren().remove()` 丢掉，视口边缘 `buildRow()` 新建整行」。临时探针在滚动后的当帧直接读节点属性：**新建的行 `Text.fill=0x000000ff`、`font=System 12.0`**，而已经套过 CSS 的行是 `0xd3d6deff`、`JetBrains Mono 12.5`。即新行按默认黑、默认字体被画了一帧，下一帧才变成主题色——这就是「黑影」。已排除的旁路：视口缓存开 / 关两态滚动帧耗时都约 13.3ms（被 vsync 锁住），不是性能；LCD 子像素平滑在离屏渲染与 150% 缩放下都复现不出，与 §2.10 那类「缓存导致灰阶发虚」不是同一问题。
- **根因**：JavaFX 一个 pulse 的顺序是 CSS → 布局 → 渲染。行节点在布局阶段才挂进场景图，这一次 pulse 的 CSS 阶段已经过去，所以新节点当帧没有任何样式：`Text` 用默认黑与默认字体，`Line` / `CubicCurve` 的描边、`Circle` 的填充也是默认黑（图形「黑影」同理）。只有滚动会重建行，因此静止时看不见。
- **解法（行节点池化，用户选定方案二）**：三类视图各引入 `Row`（内聚整行节点）与 `Deque<Row> pool`。`layoutChildren()` 先把滚出窗口的行回收进池，再 `takeRow()` 复用，只有池空才 `new Row()`；`bind(index)` 只改文本、几何与样式类，主题色 / 字体 / 描边沿用已经解析好的 CSS 结果。补充：凡样式类真的变了（token 的 `plain`↔`keyword`、diff 行的 `context`↔`add`、泳道色、新胶囊）都要补一次 `applyCss()`，否则复用行会用旧颜色画一帧。
- **补记（第一次修复后用户实测仍有一帧黑影）**：反馈是「filepane 刚开始拖动的时候还是会有黑影，后面就没了」。原因有两层——① 最初把 `applyCss()` 写在 `Row.bind()` 里，而那时行还没 `getChildren().setAll()` 挂进场景图；`Node.applyCss()` 对不在 `Scene` 里的节点是**空操作**，等于没补；② 拖动刚起步时视口只挪一行、顶部行还没滚出窗口，回收池是空的，底部那行只能新建——这一帧就按默认黑画出去；后面几帧池子有货、只改文本，于是「后面就没了」。解法是把补 CSS 挪到挂载之后：`bind()` 只置 `cssPending`，`layoutChildren()` 在 `syncChildren()` 之后对本次新增的行逐个 `applyPendingCss()`。
- **被否决的两条路**：① 建行后立刻 `applyCss()`（写错位置就是空操作，写对位置也仍要每帧新建整屏节点，成本与分配压力不变）；② 新行先 `setVisible(false)` 等下一帧，会露出空白、滚动时闪白。
- **验证**：`ScrollShadowTest` 5 项，只 `layout()` 不补 `applyCss()`（正好是「CSS 已跑、布局阶段补了行」那一刻），判定用默认值特征（`fill=黑` / `font=System 12.0` / 描边黑）而不是某个具体色：① 代码页第一次拖动（池空，正对用户复现场景）；② diff 页第一次拖动；③ 代码页滚到底；④ diff 页滚到底；⑤ 提交图滚到底；后三项还断言行节点身份集合有交集。第一版这 4 项有 3 项先红（量到 `0x000000ff` / 边缘描边 `0x000000ff`），挪到挂载后才转绿。全量 `mvn -o test`：**fableui 121 + app 790（合计 911）/ 0 失败 / 0 错误 / 6 跳过**。
- **教训**：JavaFX 里「布局阶段新建节点」必然要等下一次 pulse 才有样式；但 `Node.applyCss()` 只能对**已在 Scene 中**的节点生效，所以在 `layoutChildren()` 里补 CSS 必须放在把节点挂进场景图之后，否则看起来写了、其实是空操作——这一条比「记得补 applyCss」更容易踩。

## HB-106 DirectWrite 字形崩溃定位到「两个码位」：`U+03AA` + `U+1C7B` 必崩（HB-105 的收敛结论）

- **类型**：原生崩溃（`EXCEPTION_ACCESS_VIOLATION`）、字体回退、JavaFX 文本测量、最小复现。
- **现象**：独立 GUI 复现器（`docs/javafx-repro`）在崩溃机器上，用冻结会话快照做 `--session-detail` 全量扫描，扫到第 341 例（303 字符 / 6 行的一段 PowerShell 报错工具输出）时 JVM 直接死，`pc RVA 0x7518`、`reading address 0x0`、栈 `JFXTextRenderer.GetGlyphOffsets ← DWGlyphLayout.renderShape(+301) ← layout(+429)`，与成品崩溃完全同构。
- **排查（关键坑：用例编号会漂移）**：首次按 `-Start 341` 复跑三次都不崩，且 `current-case.txt` 变成了另一段 diff 文本——因为脚本默认取 `~/.fablecode/sessions` 里**最新的**快照，而用户会话一直在增长，`detailLines` 用例下标整体平移。改为把崩溃当次的 `5137f22e…json` 冻结成副本、显式传 `-Session`，`-Start 341` 立刻 3/3 必崩，文本也逐字对上。另一坑：`--matrix` 与 `--file` 同时给时，`--file` 的用例排在 113 个 matrix 用例之后，`-Start` 必须从 113 起；否则 `cases=114 start=114` 会得到 `DONE cases=0`，看起来像「文件用例没被装载」。
- **最小化（每行一个 `-Cases` 文件，`-Count 1` 各起新 JVM）**：原文 303 字符 2/2 崩 → 第 1 行（106 字符、全 ASCII）不崩 → 第 2 行（71 字符）单独 2/2 崩 → 把该行所有 `U+FFFD` 换成 `?` 仍 2/2 崩（替换字符无关）→ 取出该行的 9 个异体码位，单字符全不崩 → `U+03AA`+`U+02B6` 不崩、`U+1C7B`+`U+02B6` 不崩、**`U+03AA`+`U+1C7B` 5/5 崩**、顺序对调（`U+1C7B`+`U+03AA`）2/2 崩。旁证：`U+03AA`×3、`U+1C7B`×9、三个 Ol Chiki 连续字符、三个 emoji、68 个 `U+FFFD`、303 个 `a` 全部不崩。
- **根因**：与长度、行数、换行、`wrapText`、替换字符都无关，触发条件是**主字体（内存加载的 JetBrains Mono）缺字、且 DirectWrite 需经不同回退字面解析的特定码位对**（希腊 `U+03AA` + Ol Chiki `U+1C7B`）。此时 `DWGlyphLayout.renderShape` 在 100000×100000 的 `IDWriteTextLayout` 上按 run 调 `GetGlyphOffsets`，native 侧交回空偏移缓冲并被直接解引用。属 JDK/JFX 缺陷，产品代码无错。
- **解法**：定位到最小用例后，给 Oracle 的材料从「整段会话 + 成品复现步骤」收敛为「`cases/minimal-03AA-1C7B.txt` 两字符 + `run-repro.ps1` 一条命令 + hs_err」，无需外发任何产品源码，也无需 minidump。
- **对外交付（复现包）**：`run-repro.ps1` 改成**无参即复现**——不带 `-Mode` 且给了 `-Cases` 时按文件模式跑，什么模式都没给时回落到包内两字符用例；`make-bundle.ps1` 把两个源码、用例、应用字体、`dist\FableCode\app` 里的三个 OpenJFX 27.0.1 jar 组装成 `send\` 并压成 `javafx-glyphoffset-repro.zip`（8.4 MB，`send\` 与 zip 均 gitignore）。收件人只需 JDK 24+ 与 PowerShell 5.1/7，解压后一条命令约 2 s 必崩，脚本自行从 hs_err 提 `EXCEPTION_ACCESS_VIOLATION` / `GetGlyphOffsets` / `renderShape` 打印 `CRASH CONFIRMED` 并列出要回传的三个文件；非零退出但无 hs_err 时明确报「不是这个故障」（区分 OOM 假崩溃）。
- **JS 侧清理**：删掉脚本从不传入、文档也没写的 `--hold` / `--dump` / `--minlen`（`minLength` 改常量 `MIN_SESSION_STRING = 8`），同步 `Repro.java` 的选项 javadoc；删掉 4 份旧 hs_err 与 `out/`；`cases/original-341` 改为转义形式 `original-341.escaped.txt`，避免明文触发串进仓库、被任何面板渲染后反噬产品。
- **兼容 PowerShell 5.1 的三处**：`#requires -Version 7.0` 改 5.1；`Join-Path $root 'a\b' + "\x.exe"` 在 5.1 会把 `+` 当位置参数并抛 `ParameterBindingException`（看起来像脚本自身参数绑定失败），改为嵌套 `Join-Path`；`.ps1` 里不能留非 ASCII 字符（无 BOM 时 5.1 按 ANSI 读，注释里的破折号也会变乱码）。
- **验证**：`run-repro.ps1 -Mode matrix -Cases cases\minimal-03AA-1C7B.txt -Start 113 -Count 1`，5/5 必崩，每次 `pc RVA 0x7518`、读取 `0x0`，全程数秒内结束；同机同字体下 matrix 的 113 个合成用例（含 CJK/emoji/RTL/长行）0 崩。复现包侧：从**解压后的 zip** 里用 `powershell -NoProfile -ExecutionPolicy Bypass -File run-repro.ps1` 跑，2.0 s 崩、`out\hs_err_<pid>.log` 落盘；5.1 与 PowerShell 7 各验一遍结果一致。
- **教训**：① 崩溃复现器读「最新会话」这种活数据时，必须冻结快照，否则用例下标漂移会让「复跑不崩」变成假结论；② 最小化要按「结构 → 行 → 码位」逐层切，不要预设是长行/乱码/替换字符——本例三者全被排除，真凶是两个各自都不崩的码位组合；③ 验证「换环境能不能跑」时要打印被测文件的字节数/哈希：把 `send` 目录拷进已存在的目标目录会嵌套成 `send\send`，误跑旧副本会得出「5.1 不支持」的假结论；④ 复现器的控制台预览会把触发文本原样回显进任何渲染它的面板（本轮曾因此把成品喂崩），非 ASCII 默认转 `\uXXXX`；⑤ 这类调试脚手架本身也要及时提交——本目录曾被整目录删除，最后靠回收站 `$R…` 存储路径直拷才恢复，未提交的改动差点全丢。

- **补记（2026-12-15，复现包已交官方之后）**：把「两个码位」压到指令级，并纠正一处数字。
  - **反汇编定位**（`javafx_font.dll` 27.0.1+5，RVA 0x7400–0x7538）：run 记录 0x58 字节/条，`mov rdx,[rcx+r9+0x20]` 取第 i 条的 offsets 指针；拷贝数量 `esi = min(2 × glyphCount, 数组长度 − offset)`，循环体是 `movss xmm0,[rdx+rax*8]` / `movss xmm1,[rdx+rax*8+4]` 逐字形写入 Java `float[]`。整段**没有任何 `test rdx,rdx`**；取不到记录时还会 `mov edx,r8d`（=0）继续进循环，等于把「没有 offsets」当数组用。
  - **数字纠正**：`hs_err_pid9848.log` 的 `RSI=2` 不是「2 个字形」，而是 2 个 float = **1 个字形**（每个字形 2 个 float：advanceOffset / ascenderOffset）。配合 `RBX=0`（写 `offsets[0]`）与 `R10=0`（第 0 条 run 记录），现场是「**首个 run、1 个字形、offsets 指针为 NULL**」，第一条 `movss` 即读 `0x0`。对外描述以这个为准，别再写 2 个字形。
  - **NULL 的来源**：`DWRITE_GLYPH_RUN::glyphOffsets` 允许为 NULL（全零偏移可省略），`JFXTextRenderer` 原样存指针、`GetGlyphOffsets` 原样解引用。责任在 JavaFX 原生层，DirectWrite 只是行使契约；三份 dll（`25.0.5+1` / `27.0.1+5` / `28-ea+12`）在 0x7518 字节一致 ⇒ 升版不修。
  - **`renderShape` 的二次排版用的不是 Bundled 字体**：`DWFactory.getFontCollection()` 就是 `GetSystemFontCollection(false)`，`registerEmbeddedFont()` 只 `Analyze()` 判断类型、不注册；而 `renderShape()` 拿 family 名去系统集合 `CreateTextFormat`。查不到时 DirectWrite **静默换成系统默认字体**——实测把 family 填成 `No Such Family XYZ` 依旧 `format=ok`，run 全落 `Segoe UI`。⇒ 「代码字体 = JetBrains Mono · Bundled」的机器上，缺字形后的重排实际发生在系统默认字体里，字形来源与屏幕上显示的字体并不一致。
  - **字体子集差异（本机不崩的第一条原因）**：仓库 bundled ttf 只有 670 字形、希腊区仅 3 个字符，`U+03AA` 与 `U+1C7B` **都缺**；本机已安装的 JBM 有 1363 字形、希腊区 79 个、`U+03AA` 有真字形（探针给 glyph `0x0270`）。所以本机 `U+03AA` 直接被显示字体排掉，**根本进不了 `renderShape`**。
  - **run 切分由字体覆盖决定（同构重放实测）**：用 `CreateTextFormat + CreateTextLayout(100000×100000) + Draw` 复刻 `renderShape` 的 DirectWrite 半段，只打印字体名与字形 id：两个全字体都无的码点（`U+E123`+`U+E124`）→ 合成 **1 个 run、2 个字形、id 全 `0x0000`**；单个全缺码点 → 1 个 run、1 个字形；有覆盖的码点 → 各自被回退字体单独成 run（`U+03AA` 归 Segoe UI / YaHei / Segoe UI Symbol，`U+1C7B` 归 Nirmala UI）；符号字体（Marlett / Webdings / Segoe MDL2 Assets）→ 整段塌成 1 个 run；`U+200B` / `U+FEFF` → 1 个 **0 字形** run。⇒ 同一段文本在不同字体环境得到完全不同的 run 集合，`GetGlyphOffsets` 的调用序列随之改变，这是「换台机器就不崩」的结构性原因。
  - **本机为什么 0 崩（两条，缺一不可）**：① 字体覆盖不同（装了完整 JBM + Nirmala UI，run 被拆成单字形）；② 本机 dwrite 对**零偏移 run 恒返回显式零数组**——`.notdef` run、符号字体塌缩 run、单字形 run、emoji（Segoe UI Emoji）、零宽字符、组合符全测过，打印都是 `0.0 0.0`，一次 NULL 都没有。所以复现器在本机不是「做得不够」，是这条路在本机压根不存在。
  - **个案解释**：单个码位不崩——`U+03AA` 有回退字体接住、`U+1C7B` 单独成 1 字形 run，都不会产生「无 offsets 的 run」；重复同字符仍在同一 family 同一 run 且字形齐全；顺序无关——两个码位走同一条回退决策、同一段重排，交换先后不改变 run 归属与 offsets 来源。
  - **仍缺的一环**：那台机器的 DirectWrite 为什么对这条 run 省略 offsets（本机永远不给 NULL，无法本地取证）。补证手段：`docs/javafx-repro/probe/DWProbe.java`（独立 `probe/` 子目录，不进复现包，`run-repro.ps1` 的 `*.java` 通配不递归、不会编译它）。它在调用 `GetGlyphOffsets` **之前**先 `System.out.flush()` 打印 run 的字体家族 / 字形数 / 字形 id，所以在崩溃机上会先落盘致命 run 的描述再崩：`java -cp "probe\classes;<javafx-*-win.jar>" com.sun.javafx.font.directwrite.DWProbe -o "JetBrains Mono" 03AA,1C7B`。
  - **应用侧结论**：产品代码仍无错（原判成立），但两处「放大器」值得记：bundled 子集只有 670 字形（连希腊字母都只剩 3 个），任何非拉丁文本都会走 `renderShape`；而 `renderShape` 的 family 查询对 Bundled 字体天然打空、静默落到系统默认字体。彻底解法仍指望 JavaFX 补判空；缓解可选「换更完整的子集」或「该路径改走 Prism 侧字形」。

## HB-105 独立 GUI 复现器抓不到 DirectWrite 字形崩溃（改用成品抓取）

- **类型**：崩溃复现手段、JavaFX 真实窗口与脉冲、构建脚本编码、进程退出码识别。
- **背景**：JDK 官方要求可复现程序，而产品源码不便外发，于是目标是用纯 JavaFX 写一个**只重建节点结构**的带界面示例（`Label → StackPane → ScrollPane → VBox`，全部为工具行详情形状），取内置 JetBrains Mono 内存字体 + LCD + 长 CJK 行，挂真实 `Stage` 由 `AnimationTimer` 驱动滚动/展开/换字号/GC 压力。结果 50–60 秒 0 崩溃；同一台机器上成品 `dist\FableCode` 打开该会话滚一下就 **3/3 必崩**（pc RVA `0x7518`，`reading address 0x0`）。
- **本轮踩到的坑（逐条）**：
  1. `Application` 子类直接当 main class、JavaFX 走 classpath 时，JRE 报「缺少 JavaFX 运行时组件」，窗口根本起不来；必须另写一个不继承 `Application` 的启动类调 `Application.launch(...)`（与 jpackage 产物的启动方式一致）。
  2. 走启动类后 `GuiRepro.main()` 不再被调用，静态初始化（文本表、字号）全空，`index % texts.size()` 直接 `ArithmeticException: / by zero`；参数解析必须挪进 `Application.init()` + `getParameters().getRaw()`。
  3. PowerShell 5.1 的 `Set-Content -Encoding UTF8` 会写 BOM，`javac` 报「非法字符 '\ufeff'」并整文件失败；改文件必须走 `[System.IO.File]::WriteAllText($p, $text, UTF8Encoding($false))`。
  4. 虚拟视口版（200 行 × 4000 字符，`-Xmx768m`）跑出 `OutOfMemoryError: Java heap space`（FX 线程），进程退出码 `0xCFFFFFFF`，且 `-XX:ErrorFile` 不产出 hs_err——这种「假崩溃」极易与真正的 AV 混淆；判定必须看 hs_err 里有没有 `EXCEPTION_ACCESS_VIOLATION`。
  5. 通用结构补齐真实内置字体、LCD、字号切换、GC 压力、`resizeRelocate` 虚拟视口之后仍不触发，说明缺的不是某段文本或某张字体，而是产品自有视图在脉冲里的量高路径。
- **根因（当前结论）**：崩溃位于 `Scene.doLayoutPass → VirtualSkin.place → VBox.getAreaHeights → ScrollPaneSkin.computePrefHeight → LabeledSkinBase.computePrefHeight → Utils.computeTextHeight → PrismTextLayout.shape → DWGlyphLayout.renderShape(+301) → JFXTextRenderer.GetGlyphOffsets`，即**真实窗口脉冲里对产品自己的行做首选高度测量**时，DirectWrite 交回的字形偏移缓冲为空被直接解引用（`reading address 0x0`）。属 JDK/JFX 侧缺陷，不是产品代码错误。
- **解法（当前采用）**：不外发源码，改「在成品上抓」——用 `-Dfablecode.home` 把成品指向私有数据副本、把 `sessions.json` 裁到只剩该崩溃会话，点开并滚动两下，命中检测避免误点用户实例；产物为 hs_err + `-XX:+CreateCoredumpOnCrash` 的 minidump（当时的驱动脚本与日志放在 `crash-dumps/`，已随本轮清理删除，做法按上述步骤可重建）。
- **验证**：成品 3/3 复现，`elapsed` 分别 157.8 s / 20.6 s / 15.7 s，`pc` 与用户上报的两份完全同址；独立 GUI 复现器同环境 0/若干。（**后续**：复现器改为真实 `Stage` + 真实脉冲 + 展开手势后已在崩溃机器上复现成功，并最小化到两个码位，见 HB-106——本条「复现器抓不到」的前提已不成立。）
- **教训**：这类「窗口/脉冲内量高」的原生崩溃，脱窗（只有 `Scene`）或纯结构模仿都抓不到；要么真实窗口，要么直接抓成品。另外，判断「崩没崩」必须以 hs_err 的异常类型为准，进程非 0 退出码不等于目标崩溃。

## HB-104 CodeBuddy 中文提示词被读成乱码 / `-32700 Parse error`：无扩展名 npm shim 没拆壳（HB-094 同族复发）

- **类型**：命令行解释器包装、标准输入编码、npm cmd 壳的第三种转发形态。
- **现象**：新增 `codebuddy`（`codebuddy --acp`，模型 `hy4flash-free`）后，中文提示词被 Agent 当成乱码——codebuddy 自己的 transcript 里记的是 `鐔熸倝褰撳墠椤圭洰`，模型只能反推出「熟悉当前项目」再解释一句「你的消息是 UTF-8 被按 GBK 解码的乱码」；含字母的中文句（`在当前对话中发起question工具，我测试一下`）直接 `code=-32700 Parse error`，10:02–10:05 共 5 轮如此。纯 ASCII（`hi~` / `question`）一直正常。
- **排查**：`process-2026-12-14.log` 的 `process_started` 写着 `resolved=[D:\PowerShell\7\pwsh.exe, -NoProfile, -File, D:\nodejs\node_global\codebuddy.ps1, --acp]`。`codebuddy.cmd` 的转发行是 `endLocal & … & "%_prog%"  "%dp0%\node_modules\@tencent-ai\codebuddy-code\bin\codebuddy" %*`——目标是**无扩展名**的 bin 入口，而 `PROG_SCRIPT` 只匹配 `.js/.cjs/.mjs`，`unwrapBatchTarget` 判为「拆不开」，落到配置的 PowerShell runner。用假 agent 抓字节复现同一包装脚本、只换父进程：pwsh 作父进程时 `[Console]::InputEncoding=utf-8`，字节原样；Java `ProcessBuilder` 作父进程（等价 FableCode 这种无控制台的 GUI 进程）时 `InputEncoding=gb2312`，`熟悉当前项目` 的 `e7 86 9f e6 82 89 …` 变成 `e9 90 94 e7 86 b8 …`（`鐔熸倝褰撳墠椤圭洰`），与 transcript 逐字节一致。
- **根因**：与 HB-094 同一条链，只是 npm shim 的转发目标没带 `.js` 后缀所以没被识别。`codebuddy.ps1` 里 `$MyInvocation.ExpectingInput` 为真（stdin 是管道），走 `$input | & node …`：PowerShell 把 ACP 字节流当文本按系统代码页解码、再按 `$OutputEncoding` 重编码。GBK 双字节贪心解析还会把后面的 ASCII 字节（含 `"`）当尾字节吞掉，报文变成非法 JSON，对端直接丢包。
- **解法**：`PROG_SCRIPT` 从「`"%_prog%"` + 必带 `.js/.cjs/.mjs` 的目标」改为「`"%_prog%"` 后的目标，带引号或不带引号都取」，后缀不再参与判定；目标文件真实存在即拆成 `<node.exe> <bin/codebuddy> …` 直接起，ACP 报文不经过任何 shell。
- **验证**：`PlatformCommandResolverTest` 12 项（新增「无扩展名 bin 目标要拆壳」——runner 故意传 pwsh，断言首元素不是 pwsh；「转发目标不存在仍回退解释器」）；全量 `mvn -o test` **fableui 107 + app 679（合计 786）/ 0 失败 / 0 错误 / 5 跳过**。真机：`resolve("codebuddy", ["--acp"], pwsh)` → `[node.exe, …\bin\codebuddy, --acp]`；用该命令直连 codebuddy 发 `编码验证熟悉当前项目`，transcript 记下的就是正确中文。
- **教训**：npm shim 的转发目标不保证带 `.js` 后缀（`bin/` 入口常是首行 `#!/usr/bin/env node` 的无扩展名脚本）。判据应是「`%_prog%` 指向的解释器 + 真实存在的目标文件」，不能是文件后缀。

## HB-103 被窗口挤掉的右栏再也不回来（离屏预览三个 Git 场景全部出不了图）

- **类型**：布局预算、面板自动收起、离屏截图的可视尺寸。
- **现象**：`preview-ui.ps1 -Scenario git|git-clean|git-norepo` 出的图里没有 Git 面板，只有 44px 活动栏；排查时在 `clampPanelWidths` 里加临时日志，首帧就打印 `collapse right available=960.0 left=220.0 right=240.0 floor=552.0`。用户侧同一条代码路径：窗口在启动 / 拖窄时短暂低于预算，右栏被自动收起，宽度回来后保持收起，重启也复现「上次开着 Git 面板，这次没了」。
- **排查**：`clampPanelWidths()` 只有「收起」没有「恢复」，`setCollapsed(true)` 是一次性动作；同时 `availableWidth()` 优先取 `Scene` 宽度，而离屏截图是 `region.resize(1440)` 直接铺根节点、窗口从不上屏，`Scene` 永远停在构造时的 960，所以每次夹取都按 960 算预算（日志里 `root=1440.0 ... scene=960.0`）。
- **根因**：①自动收起没有记忆，无法与用户手动收起区分；②可用宽取错了源，离屏 / 无窗口场景拿的是过期场景宽。
- **解法**：`rightAutoCollapsed` 记录「只是被挤掉」，取消条件由用户手动开合（活动栏 / 状态栏 Git 按钮 / `applyLayout` 恢复布局 / 预览 fixture）负责清除；`clampPanelWidthsOnce()` 在预算重新够用时按 `rightWidthBeforeSqueeze` 还原宽度再展开，并用 `clampingPanels` 挡掉 `setCollapsed` 的监听重入。`availableWidth()` 改为「窗口 `isShowing()` 才取场景宽度，否则取自身宽度」。
- **验证**：`WorkbenchNarrowWindowTest.rightPanelComesBackWhenWindowWidensAgain`（944 收起 → 1440 自动恢复；用户手动收起后 944 → 1440 仍保持收起）、`WorkspacePanelTest.allCollapsedIgnoresHiddenExpansion`；全量 107 + 677 通过。
- **附带修复**：同一轮修「折叠全部」按钮长期亮着——`FFileTree.allCollapsed()` 原来只判断 `expandedSet.isEmpty()`，而收起上级目录时下级会保留展开态（再次展开即复原），明明一行都画不出来却仍算「有展开目录」。改为只统计**画面上可见**的展开目录（自身与所有上级都展开），空目录不算。
- **副产物**：`availableWidth()` 修正后，离屏截图不再按 960 夹面板，`git` 场景终于出得了 Git 面板（分支名被挤成 `featur...` 属 §8.1 的既定让位规则，完整名在 tooltip）。

## HB-102 会话底部活动行在内容变化时闪动：窗口重建把活动行摘下重挂

- **类型**：节点生命周期、`FTextShimmer`、长会话窗口化。
- **现象**：长会话在流式输出或工具更新时，底部 Agent 状态行偶尔闪一下——扫光跳回起点、文字短暂变回普通次级色。
- **排查**：`rebuildChildren()` 与 `materializeAll()` 用 `thread.getChildren().setAll(children)` 整体替换子节点；`setAll` 先清空再全部添加，活动行因此经历「摘下 → 挂回」。`activityRow` 的 `parentProperty` 监听器驱动 `FTextShimmer`，摘下时 `setActive(false)` 并 `restoreOriginals()`，重新挂上时动画以 `startNanos = -1` 从 0 重来。离屏探针：40 行窗口化会话追加一次流式片段，活动行被摘下/挂回 3 次（6 个 parent 事件）；10 行短会话 0 次。
- **根因**：重建用了「全量替换」语义，而不是按目标顺序做增量同步。
- **解法**：新增 `syncChildren()`：先移除不在目标列表里的节点，再按目标顺序把位置不对的节点搬到正确下标；已就位节点保持挂载，末尾活动行不再经历 `parent = null`。`materializeAll()` 与 `rebuildChildren()` 都改走这里。
- **验证**：`ConversationActivityTest.activityRowStaysMountedAcrossWindowRebuild` 用 40 行会话断言重建期间 parent 变化为 0、活动行仍在末尾且扫光在跑；会话测试 22 项、全量 104 + 666 通过。
- **复发（2026-12-11）**：用户报「底部活动行、Agent 总行的流光依然闪」。真正的闪不是挂载问题，而是**样式重算把渐变冲掉**：`-fx-text-fill` 是 CSS 拥有的属性，任何一次样式重算（流式追加节点、计数更新、悬停换样式）都会把动画写入的 `LinearGradient` 覆盖回纯色，下一帧 33ms 后才补回——每段流式内容闪一次。离屏验证：运行中 `LinearGradient` → `root.applyCss()` → `Color(0xe6e7ea)`。
- **再修**：`FTextShimmer` 监听每个目标的 `textFillProperty`，运行中一旦发现被写成纯色就**在同一个属性回调里**重画渐变（`applying` 重入保护），不再等到下一帧；同时取消 `sync()` 里对 `startNanos` 的重置，工具之间几帧的空档不会让光带跳回起点。
- **验证（复发）**：`FTextShimmerTest.runningBandSurvivesStyleRecalculation` 断言样式重算后两个目标仍是 `LinearGradient`；全量 105 + 671 通过。
- **人工验收（2026-12-13）**：用户在真窗口长回合中确认，流式输出与工具更新时底部活动行、Agent 总行的扫光连续，不再回跳起点或闪成纯色。

## HB-101 右栏展开后中央区不压缩，输入器被右栏盖住

- **类型**：布局预算、输入器最小宽度、`FFlex` 行布局。
- **现象**：窗口窄于约 1210px，或左右两栏同时展开时，会话区右侧被右栏盖住，看起来「中央区没有压缩」；窗口越窄盖得越多。
- **排查**：`buildCenter()` 给中央 VBox 设了 `setMinWidth(0)`，外层 `FFlex` 只按剩余空间分配；但中央内部 `SessionPane` 的输入器操作栏给四枚芯片、附件、发送都设了 `USE_PREF_SIZE`，真实最小宽约 478～520。`VBox` 按子节点最小宽布局并向右溢出，右栏在父节点顺序更靠后、绘制在上层，于是把溢出的会话盖住。面板预算这一侧也有两处盲区：`maxPanelWidth()` 写死中央硬底 320，`clampPanelWidths()` 又用 `Workbench.minWidth(-1)`（中央贡献 0）判断是否放得下，永远看不到真实下限。
- **探针**：1280 / 1100 / 960 三档、右栏展开 288：中央区实际 648 / 468 / 328，`paneHost` 最小宽 389（无 mode 芯片）～478（有），960 时向右溢出 61～150px。
- **解法**：①输入器加窄宽紧凑模式（`compact` 伪类，宽 < 540 进入、> 560 退出）：芯片去掉下拉箭头、行间距 8→4、隐藏上下文计量环，最小宽降到约 384；文字与功能不变。②面板预算改用 `CENTER_FLOOR = 400`（紧凑输入器 384 + 16 余量），并按「88 + 左右面板 + 400 > 可用宽」逐级压到面板最小宽，最后收起右栏。
- **验证**：`WorkbenchNarrowWindowTest.rightPanelCompressesCenterWithoutOverflow` 在 1280 / 1100 / 946 三档断言 `paneHost` 不宽于中央区、中央区不低于 396；`WorkbenchNarrowWindowTest` 2 项、全量 104 + 666 通过。
- **复发（2026-12-11）**：同一现象用户再次报告。离屏复现（带真实文案 OpenCode / gpt-5.1-codex / High / Build + 附件 + 发送）：中央区 648 / 568 / 468 / 400 时，`paneHost` 恒为 651、操作栏右侧溢出 3 / 83 / 183 / 251px。两条此前漏掉的根因：
  ①输入器的 `minWidth` 一路由子树最小宽（601 + 内边距 50 = 651）撑出来，VBox 只能按 651 摆放子节点；上一次的 `setMinWidth(0)` 只加在中央 VBox 上，会话页到输入器之间每层都把 651 传了回去。
  ②`compact` 阈值 540/560 低于常规最小宽 651：宽度落在 560～651 之间时既不进紧凑、也放不下常规，芯片静默溢出；而「紧凑后 ≈ 384」是拿短文案估的，真实文案紧凑后仍要 545。
- **再修**：`SessionPane` / 会话头 / `composerWrap` / `composer` / 操作栏全部 `setMinWidth(0)`，宽度先由外层分配，会话页再按实际宽度切紧凑；阈值改为 660 / 690（高于常规最小宽 651，留 30 回差）；`CENTER_FLOOR` 400 → **552**（紧凑 545 + 7 余量），面板预算与拖动上限同步用它，宁可先收面板也不裁控件；`clampPanelWidths` 的「可用宽 < 900 直接返回」改为 < 200，窄窗（944 / 946）同样先压面板再收起右栏。
- **验证（复发）**：`WorkbenchNarrowWindowTest.realChipsStayInsideCenter` 在 1280 / 1200 / 1150 / 1100 / 1000 五档断言输入器不超出中央区、操作栏子节点不超出操作栏（实测 0 / -3～-8px）；全量 105 + 671 通过。
- **三度复发（2026-12-11，最小窗口）**：用户在 944 内容宽下截图，模型名是 `person-deepseek-v4-1-flash-261017`（约 227px），Send 被顶出输入器右缘。原因是四枚芯片都锁了 `USE_PREF_SIZE`，而模型 id 是**无界文本**：任何固定的中央硬底都兜不住任意长度的模型名，硬底只会越抬越高。
- **再修**：只让模型芯片可缩（`minWidth = 88` + `FFlex.setShrink(1)`），标签 `CENTER_ELLIPSIS` 保留版本号后缀（见到的是 `person-de…sh-261017`），完整 id 进 tooltip；Agent / 思考强度 / 模式三枚芯片与附件 / 发送 / 队列 / 停止仍是 `USE_PREF_SIZE`，永远完整。
- **验证（三度）**：`realChipsStayInsideCenter` 改用真实长模型名与 `Allow all`，补 944 一档，并断言 Send 右缘距输入器右缘 ≥ 8px（实测五档均为 33px）；全量 105 + 669 通过。
- **人工验收（2026-12-13）**：用户在三档 DPI 真窗口中确认：拖分隔条到中央区 552 下限时操作栏仍有余量；944 内容宽下长模型名中间省略仍可辨认、Send 未被顶出；右栏展开 / 拖宽时输入器紧凑切换正常。

## HB-099 代码页选区底色比文字低 3～4px：TextFlow 行盒的行距全在基线下

- **类型**：JavaFX 文本排版、`TextFlow` 行盒、选区高亮几何。
- **现象**：文件页签拖动选中一行后，文字像贴在蓝色选区的顶端，下方多出 3～4px 空白；行盒已经 `CENTER_LEFT` + `fillHeight(false)`，hover 背景里的文字已经居中。
- **排查**：离屏探针把 `FilePane` 渲成 PNG，逐像素量蓝色带与字形范围。修复前（Consolas 12.5，行高 19.4）：带 30.5～45.0、字形 29～42，下方余量 3～4px，中文字形上沿还高出带顶约 1.5px。`TextFlow` 行盒 14.64px，而 `Text("Xg")` 的自身行高只有 12.5px；多出的 2.14px 行距全部落在基线下方，带子按行盒中心放就整体偏下。
- **根因**：`FTextSelection` 把高亮带居中到 `TextFlow#getRangeShape` 返回的行盒，行盒包含行距；字形墨迹并不占满行盒，底部行距让蓝色带看起来偏低。
- **解法**：`FTextSelection` 增加 `bandInkAligned()`：每行把带子再上移 `(行盒高 − 字体行高) / 2`；主字体行盒紧凑（≤1.1em，如 Consolas）且行内含 CJK / emoji 时，带顶再让出 0.07em、带高补 0.08em——JavaFX 只按主字体上报度量，查不到回退字的 ascent。只改绘制位置，不动文字、行高与复制内容；文件页 `CodeLinesView` 开启，会话与 diff 保持默认。
- **验证**：`FilePaneTest.selectionBandIsCenteredOnGlyphs` 改为断言带中心 = 行盒中心 − 半段行距；新增 `selectionBandCoversCjkGlyphs` 断言混排行带顶盖住中文字形。100% / 125% / 150% 探针：JetBrains Mono 下选区上下余量 2～3px；回退 Consolas 时 0.7～1.5px。


## HB-100 代码页中英混排中文字形偏上：Consolas 拉丁行盒只有 1.0em

- **类型**：字体配对、CJK 回退字形、`TextFlow` 视觉重心。
- **现象**：一行里同时有中文和英文时，中文看起来总比英文高一截，不在同一视觉中心；diff 页却没有这个感觉。
- **排查**：`TextFlow` 里中英两个 span 的基线完全相同（都是 9.283），不是基线错位。Consolas 12.5 的行盒正好 12.5px（1.0em），中文回退到系统黑体后墨迹约 12px，拉丁 caps 只有约 8.4px，视觉中心相差约 2px。对照 diff：`.fx-diff-text` 没有登记进 typography 的等宽字体表，正文实际用 System 12.5（行盒 15.9px），拉丁更大，和中文重心接近，所以显得“正常”，但 diff 正文其实已经不是等宽字体。
- **根因**：等宽字体 Consolas 的拉丁字形相对中文回退字体偏小；`TextFlow` 排版没有错，是字体搭配问题。
- **解法**：文件页代码正文与行号优先 `JetBrains Mono`（随包分发，行盒 1.32em，拉丁与中文的视觉尺度接近，仍然等宽）；未安装时回退 Consolas。行高仍 19.4，不改变虚拟化。`bandInkAligned()` 的回退让位只在主字体行盒 ≤1.1em 时启用，JBM 下不再额外上移。
- **验证**：离屏混排探针并排渲染 Consolas / System / JetBrains Mono / 下移中文四种方案；file 页 100% / 125% / 150% 探针选区上下余量 2～3px；`FilePaneTest` / `LineNumberColumnTest` 10 项通过。
## HB-098 恢复长会话时已 dispose 的 ScrollPaneSkin 仍收到内容布局事件

- **类型**：JavaFX 皮肤生命周期、长会话窗口化。
- **现象**：恢复部分长会话时 `error.log` 连续出现 `NullPointerException`，`ScrollPaneSkin$2.changed` 读取已置空的 `getSkinnable()`；同一时段还有 `ScrollPaneSkin$6.requestLayout` 的空指针。
- **排查**：恢复会话时视图先以空态挂进场景，原生 `ScrollPaneSkin` 已创建；历史到达后切到长会话皮肤。日志栈为 `VirtualSkin.layoutViewport → holder.resizeRelocate → ScrollPaneSkin$2.changed`，另有 `holder.setManaged → ScrollPaneSkin$6.requestLayout`。`ConversationSkinSwapTest` 在场景附加后切皮肤可稳定复现。
- **根因**：`ScrollPaneSkin.dispose()` 只断开自己的监听器，不摘掉消息列宿主上的 `layoutBounds` 弱监听，也不把宿主从内部 `viewContent` 移除。旧皮肤被 GC 前仍会响应宿主的尺寸 / managed 变化，而 `viewContent.requestLayout()` 直接读取已置空的 control。
- **解法**：切到长会话皮肤前先 `scroll.setContent(null)`，让仍在工作的原生皮肤解绑内容监听并摘掉宿主；再 dispose 旧皮肤、重新挂回宿主并安装 `VirtualSkin`。短会话反向切换不产生残留监听。
- **验证**：`ConversationSkinSwapTest` 覆盖空态附加 → 30 条 → 120 条 → 短列表 → 再展开，两个切换方向均无异常；滚动、恢复和会话相关 71 项定向测试全绿。Windows 100% / 125% / 150% 显示窗口按同样顺序跑探针，均使用预期皮肤、视口内可见 9 条消息、0 个未捕获异常。真机恢复的物理操作待人工确认。

## HB-097 长会话虚拟视口统一管理滚动位置

- **类型**：JavaFX 布局、窗口化、滚动输入。
- **现象**：滚轮一格会过冲并回弹。拖动滑块时，鼠标停住后滑块仍会移位，偶尔伴随视口空白。
- **排查**：在显示的窗口中加载 520 条长短混合消息，逐 pulse 测量同一可见行和滑块抓点，并记录 `vvalue` 写入栈。原实现中，40px 滚轮输入曾使可见行先移动 186px，再无输入移动 142px。拖动时测得抓点偏离 9.4px。
- **根因**：`ScrollPaneSkin` 的子容器在控件布局守卫退出后调整内容高度并改写 `vvalue`。输入时间窗把回写识别为新滚动，并再次改变窗口。占位块差额又使实际行位置偏离模型。
- **解法**：长会话视口使用同一份行前缀高度测量、定位和摆放，完成后发布滚动条。滚轮按像素移动，测高保持目标行和行内偏移。拖动使用按下时的几何映射，保持滑块抓点，松手保持阅读位置。短会话使用原生皮肤。
- **验证**：窗口化、滚轮、真实滑块事件、跟底、活动行、流式停驻与选区的定向测试通过。在 Windows 100% / 125% / 150% 的显示窗口注入合成鼠标事件，测得 40px 单格位移、0px 无输入位移、0px 滑块偏移和零空白 pulse。物理鼠标手感待人工验收。

## HB-096 长会话滚轮「抖一下 / 弹回原点」：事后 vvalue 补偿与皮肤的像素换算互相覆盖

- **类型**：JavaFX ScrollPane 几何（内容总高变化 + 皮肤按像素保持位置）
- **现象**：长会话里滚一格、拖滚动条，内容先跳一下再弹回原位；流式输出时滚动条偶尔差几像素贴不到底。
  前几轮用「行锚点 + 旧分母比例换算」写回 `vvalue`（HB-093 的三道闸），用户实测仍然跳。
- **根因**：
  1. 行高只能实测，估算很粗（代码块 / 长消息差几百像素），同一行二次实测还会得出不同值。
  2. 只要**视口上方**的行高度变了，其下所有内容整体挪位；皮肤在内容高度变化时按「像素位置不变」
     改写 `vvalue`，于是看到的是错位后的内容——「抖一下」。
  3. 布局结束后再按锚点 / 比例写 `vvalue`，和皮肤的换算互相覆盖（谁后写谁赢，下一帧又被改回去）
     ——「弹回原点」。所以补偿方向本身不成立，加多少道启发式守卫都没用。
- **解法（`ConversationView`，先结算、再布局）**：
  1. `layoutChildren()` 顺序固定 `reconcileHeights()` → `super.layoutChildren()` → 跟底时
     `setVvalue(getVmax())`；布局前视口上方几何已与上一帧一致，皮肤的换算落在同一处内容上，画面不动。
  2. `reconcileHeights()` 每趟都实测（`applyCss + layout + measureMaterialized`）——不实测则模型滞后，
     换出的行按旧估算撑占位块，总高当场缩短、视口被拽走；只把**视口上方**行的差额吃进上方占位块。
  3. 差额记成持久账 `aboveCompensation`：`makeGap()` 在窗口重建时会按模型重算占位块高度，一次性改写
     会被下一趟重建抹掉，正是「滚一格抖一下」的最后一环；`rebuildChildren()` 重建后继续扣。
  4. 视口下方差额不处理：不改上方高度，皮肤按像素保持位置画面即不动，总高与模型仍同构（滚动条长度如实）。
  5. 贴底自愈：`vvalue` 监听与 `holder` 高度监听里，跟底且非用户输入时立刻补 `vmax`——内容刚变高
     皮肤会把 `vvalue` 从 1 拉回几个像素，长会话里就是永远差一点贴不到底。
- **删除**：锚点族全部（`anchorIndex/anchorDelta`、`rememberOffset`、`rowTop`、`topOf`、
  `restoreVvalueAfterLayout`、`applyCompensation`、`heightCompensation`、`ANCHOR_DRIFT_TOLERANCE_PX`、
  `laidOutContentHeight`）与已死字段 `pendingFirstMeasure`、`restoring`。
- **验证**：`ConversationScrollAnchoringTest` 3（含此前失败的 `nonUserVvalueChangeKeepsFollowing`，贴底
  由 3px 残差归零）、`WheelScrollSmoothnessTest` 2、`ConversationWindowingTest` 9、
  `ConversationActivityTest` 21、`WheelScrollPagingTest` 2、`ConversationScrollHeightTest` 3 共 40 项全绿；
  全量 **fableui 104 + app 651（755 项）/ 0 失败 / 5 跳过**。`ScrollTraceTest` 自 `59d2f7d` 起因日志改名
  失败，日志行改回 `layout after …` 后恢复。
- **未验证**：真机 125% / 150% 下连续上翻、拖滚动条手感（含代码块密度极高的长会话）。

## HB-095 豆包权限 chip 选中后自动消失：增量 config_option_update 清掉旧版 modes

- **类型**：ACP 配置状态合并（旧版 `modes` 与 `configOptions` 两套声明）
- **现象**：`doubao` 会话里点权限 chip 选一档，选择后 chip 立刻消失；权限也不生效——再发提示词仍按默认
  `Always ask` 要审批，恢复历史会话同样回到默认档。
- **根因**：豆包的权限档只在 `session/new` 的 `modes`（default / auto / bypass_permissions / plan）里
  声明一次，`configOptions` 只有 `_permissions`(ask_always/ask_risky/always_allow)、`model`、`effort`，
  `_permissions` 没有 `category`、id 也不是 `mode`，`AcpModeState.parse(options, null)` 只能返回空。
  而 `config_option_update` **每次改模型 / 思考强度 / 权限都会重发**，`onUpdate` 把它当「完整替换」，
  「空列表 = Agent 撤回声明」的规则在旧版模式上直接把列表清空 → chip 隐藏、`mode` 记成空串。
- **证据**：真机 `acp-2026-12-10.log`：11:02:05 模型切换后 `session_selection_saved … mode=`（空）；
  11:14:52 `session/set_mode` 之后只到 2 条通知，没有对应的 `session_selection_saved`。
  探针（`node …/run.cjs --acp`）复刻：`set_mode auto` → `current_mode_update:auto` →
  `config_option_update`（`_permissions=ask_risky`，不带 modes）→ 响应 `{}`。
- **解法**：
  1. `AcpSessionService.keepDeclaredModes`：增量更新里解析不出模式时保留既有列表，但仅当它来自旧版
     `modes`（`configId` 为空）；`category=mode` 类 Agent 发空列表仍照旧清空。
  2. `applyConfigOptions(options, legacyModes, keepModes)`：`session/new` / `session/load` 传 false。
  3. `restoreLegacyMode`：旧版档恢复走 `session/set_mode`，且放在 `applyConfigOptions` 之后（加载结果
     回带的默认档会覆盖更早的切换通知）。
- **验证**：`AcpSessionServiceTest` 34（新增 2 项）、`AcpModeStateTest` 6 全绿。
- **教训**：`configOptions` 与旧版 `modes` 是两套并存声明，增量更新只能替换它自己携带的那一类；
  「没有携带」不等于「撤销声明」。

## HB-094 配了 PowerShell runner 后第二轮中文提示词必现 `-32700 Parse error`

- **类型**：命令行解释器包装 + 标准输入编码（npm cmd 壳未拆开）
- **现象**：`commandRunner` 设为 `pwsh.exe` 后接豆包 ACP，第一条提示词正常；第二条开始（含中文）在 `request_sent … session/prompt` 后 **2–5ms** 收到
  `{"jsonrpc":"2.0","id":null,"error":{"code":-32700,"message":"Parse error"}}`，该轮没有任何 `session/update`；自动重发仍报同样错误，界面停在运行中。ASCII 提示词正常。
- **根因**：`doubao` 解析到 npm 生成的 `doubao.cmd`，最后一行是
  `endLocal & … & "%_prog%" "%dp0%\node_modules\…\run.cjs" %*`。`unwrapBatchTarget` 只认行首 exe，拆不出变量里的 `_prog`，于是落到
  `pwsh -NoProfile -File doubao.ps1`。`doubao.ps1` 用 `$input | & node …` 转发，PowerShell 的管道读入**按系统 ANSI 代码页（简中为 GBK）解码**标准输入、再按 `$OutputEncoding` 重新编码：
  `先熟悉项目` 的 UTF-8 字节被当成 GBK 重新编码，末尾的 `?` 吃掉 JSON 字符串的收尾引号，报文变成非法 JSON；对端只回无 id 的 Parse error 并丢弃报文。用假 agent 抓字节复现：`e5 85 88 …` → `e9 8d 8f … 3f`（`?`），`JSON.parse` 报 `Bad control character in string literal`。
- **解法**：
  1. `PlatformCommandResolver.unwrapBatchTarget` 增加 npm 变量形态：解析 `SET "_prog=…"`（本地 `node.exe` 不存在时回退 PATH 上的 `node`）与 `"%_prog%" "…run.cjs"`，直接起 `node.exe run.cjs …`，不再经过任何 shell；
  2. `process_started` 日志补 `resolved=[…]`，下次能直接看到实际启动命令；
  3. 保留 `AcpConnection` 对无 id 协议错误 `failAll`、`session/prompt` 仅在「本轮尚无 `session/update`」时重发一次的兜底。
- **验证**：`PlatformCommandResolverTest` 10 项（新增两种 `_prog` 壳）；真机探针 `PlatformCommandResolver.resolve("doubao", ["--acp"], pwsh)` →
  `[D:\nodejs\node.exe, …\run.cjs, --acp]`；同一连接连续三轮（`hi~` / `先熟悉项目` / `time?`）全成功，修复前中文第二轮 3/3 失败、修复后 1/1 通过。
- **教训**：ACP 的标准输入必须字节保真，任何 shell（尤其 PowerShell 的 `$input` 管道）都不能夹在客户端与 Agent 之间；npm shim 的两种转发形态都要拆干净。

## HB-093 拖动滚动条翻页 / 首次打开长会话：视口整屏落在占位块上

- **类型**：虚拟列表窗口化 + 滚动位置补偿（坐标系不一致）
- **现象**：长会话里拖动滚动条翻页，视口整屏空白（只剩占位块），滚一下滚轮就恢复；刚打开会话时内容显示不全，同样滚一下才好。只在行高估算与实测差距大的会话（长段落、代码块）稳定复现。
- **根因**：同一次布局里存在三套坐标，差十几到几百像素：
  1. `computeWindow()` 用 `content bounds` 算视口偏移，却用「模型累加高度」挑行；
  2. `rowTop()` 在锚点行未被物化时从 0 开始累加，漏掉消息列 24px 上内边距；锚点行被窗口重建回收后尤其明显（锚点把调用方设置的位置挪了 13~18px）；
  3. `ScrollPaneSkin` 在内容变高后会拿「上一轮的可滚动高度」把 `vvalue` 换算成像素、再按新高度改写一次；在布局中提前写 `vvalue` 会被它二次换算，落点又偏十几像素。旧实现还在 `settleWindowGeometry()` 里抢在皮肤布局前 resize 内容，进一步让「旧高度」失真。
- **解法**（方案 A，单一几何坐标系）：
  1. `makeGap()` 用 `userData` 记下占位块覆盖的行区间 `[from,to)`；
  2. 新增 `rowTop(index)` / `rowIndexAt(offset)`：遍历 `thread` 的实际子节点，行节点读 `boundsInParent`，占位块内部按模型高度累加（块高由同一套模型生成，严格同构）；未布局时退回纯模型坐标；
  3. `rememberOffset()` 用 `rowIndexAt` 取锚点；`applyAnchorOffset(basisScrollable)` 用「本次布局开始前的可滚动高度」做分母写 `vvalue`，让皮肤随后的换算正好落到目标像素；
  4. 锚点只在目标像素与当前像素差 >24px 时写 `vvalue`；没写就回落到 `restoreVvalueAfterLayout` 的比例保位，调用方设置的位置不被悄悄挪走；
  5. 删除 `settleWindowGeometry()`；锚点需要的行几何改在布局内单独 `thread.layout()` 取得（只排位置、不 resize）；
  6. `onScroll` 用「内容高度刚变 + 新旧像素差 ≤24px」识别皮肤的比例换算（替换 200ms 时间窗与 `lastPixelOffsetPx`），跟底状态不再被误打断；回到跟底时清空锚点。
- **验证**：全量 `mvn -o -pl app -am test`：fableui 104 + app 636 = 740 项 / 0 失败 / 0 错误 / 5 跳过（连跑两次一致）。定向：`ConversationWindowingTest` 7（含新增 `scrollbarJumpKeepsViewportFilled`、`initialOpenShowsContent`）、`ConversationActivityTest` 21、`WheelScrollSmoothnessTest` 2、`WheelScrollPagingTest` 1、`ConversationScrollFreezeTest` 2 全绿。
- **教训**：窗口化列表里「行顶」「锚点」「窗口挑选」必须共用同一套几何；`ScrollPaneSkin` 的比例换算要用它的旧高度做基准，不能用自己的新换算去覆盖。行高实测的正常误差（<一行）不值得改写位置。
- **未覆盖**：真机拖滚动条 / 首次打开的手感、125% · 150% 缩放与高 DPI 行高差异。
- **追加（2026-12-09）**：用户复测仍有滚动空白。原因是窗口挑选与内容高度簿记在极端时机会同时偏掉，且此前的文件诊断开关在重构中丢失、只剩 `-Dfablecode.scroll.debug`。处理：
  1. 恢复 `~/.fablecode/scroll-trace.on` → 同目录 `scroll-trace.log` 的文件诊断（每帧 `v/content/viewport/model/offset/window/materialized`，空白另记 `BLANK` / `BLANK repaired`）；
  2. 新增按**场景坐标**的兜底：`viewportShowsNoRow()` 用 `.viewport` 的场景矩形判断视口是否只剩占位块，`repairBlankViewport()` 在 `afterLayout` 把视口压到的行补进窗口；`computeWindow()` 里另有 `coverViewport()`；
  3. 注意不能用「视口顶边 − 消息列顶边」当窗口偏移：`computeWindow` 常在 `vvalue` 变化的瞬间被调用，皮肤还没移动内容，量到的是旧位置（实测会把窗口挑到 1500px 外），场景坐标只能用于布局后的兜底。
- **真正根因（2026-12-09 用户两次复现日志）**：
  1. `freezeContentHeight()` 把「当时的 `thread.getHeight()`」当内容高度冻结，而会话刚打开 / 刚切换的那一帧消息列还停在**视口高度**（日志：`content=752 viewport=752 model=99,766`），冻结后整段历史被压成 752px，`vvalue × scrollable` 的滚动范围随之错到天外，视口必然落在占位块上。
  2. 只加前置条件后仍空白：`content=82,777 model=82,543`、`anchor=518` 出现 223 次——占位块是建的时候算好的一次性高度，行高实测让模型变高 / 变矮后没有同步，VBox 比子节点高出一块空带（多出的高度还会把可拉伸的行拉高、把实测行高写脏），锚点定位按实际几何找不到落点就退到「最后一行」，每帧把视口拽向底部。
  修法：**删除内容高度冻结**（三次引发回归，代价大于收益），内容高度始终跟随模型；新增 `syncGapHeights()` 在 `measureMaterialized()` 标记 `modelDirty` 后由 `afterLayout` 重算所有占位块高度（只改高度、不重建节点），保证「内容总高 = 模型高度」。验证：`measuredRowsKeepGapHeightsInSync` 在关掉同步时第一步就失败（24,320 vs 23,708）。
- **追加（2026-12-10）滚轮弹跳**：用户复测长会话里滚一格仍会「先动一下再弹回」，翻页被吞。根因是 `rememberOffset()` 在换子节点前记了行索引，`refreshWindow()` 之后同一索引已落到视口上方/下方很远，`applyAnchorOffset()` 仍按新的 `rowTop(index)+delta` 写 `vvalue`，把刚滚出的一格反向拽回；皮肤的二次比例换算会放大成整段跳页。修法：在锚点写入前加三道闸——目标与当前像素偏离超过 1500px 直接判失效；同一锚点行相邻两帧顶部跳变 >64px 且像素几乎没动，判旧几何并清空锚点；确实处于滚轮手势时，锚点最多允许 64px 的逆向修正，禁止把页面往滚轮反方向拽。三道闸只影响锚点写入，不动 `rememberOffset`、窗口挑选与占位块同步。回归：`WheelScrollPagingTest.longHistoryWheelNotchNeverMovesBackwards` 在未修复代码上第 2 格即失败（49,393 -> 49,420），修复后 520 条长历史连续 40 格上滚偏移单调；`WheelScrollSmoothnessTest.codeBlocksStaySmooth` 仍保持一格 20px 内。全量 fableui 104 + app 641 = 745 项 / 0 失败 / 6 跳过。

## HB-092 内容增长保护误吞用户滚动：窗口化 / 拖选测试前提被破坏

- **类型**：滚动补偿的副作用（HB-091 第 4 条引入的回归）
- **现象**：HB-091 上线后 `ConversationActivityTest` 5 项、`ConversationWindowingTest` 2 项报错；测试或滚动条直接 `setVvalue(...)` 后 `following` 仍为 true，下一次布局又把视口贴回底部，窗口化 / 拖选夹具拿不到「视口在顶部」的前提。
- **根因**：`contentGrowNanos` 只按「距内容变高是否 <200ms」判断皮肤修正，没有验证这次 `vvalue` 变化是否真的保持了旧像素位置。内容刚从不溢出变成溢出时旧偏移是 0，任何 `setVvalue(0)` 都会被误判成皮肤修正。
- **解法**：
  1. 新增 `lastPixelOffsetPx`：每次布局结束 / `vvalue` 变化后记录 `vvalue × scrollable`；
  2. `keepsContentGrowOffset()` 只在当前像素偏移与上一次布局后的偏移相差 ≤4px 时才认定为皮肤比例修正；
  3. 测试夹具 `longHistoryAtTop` 先发一次滚轮上翻再 `setVvalue(0)`，明确走用户滚动路径；`activityUpdateDoesNotPullReaderToBottom` 改断言像素偏移不变。
- **验证**：全量 `mvn -o -pl app -am test`：fableui 104 + app 634 = 738 项 / 0 失败 / 0 错误 / 5 跳过。
- **教训**：用「时间窗」识别皮肤修正不可靠，必须用「皮肤改写 vvalue 时保持像素偏移」这个不变量来判定；测试夹具也要区分「真实用户输入」与「直接改比例」。
- **未覆盖**：真机滚轮 / 触控板连续滚动时恰好遇到内容增长的组合；125% / 150%。

## HB-091 手势冻结内容高度后解冻失效：新内容不出现、底部贴死、Agent 状态行消失

- **类型**：滚动补偿的副作用（HB-090 修复引入的回归）
- **现象**：会话仍在输出，但新内容不出现、底部贴死、Agent 状态行不显示；进行中的会话底部出现空白；切换会话后高度残留。
- **根因**：HB-090 用「手势期间把 `thread` 的 min/pref/max 钉死」阻止皮肤改 `vvalue`，但解冻只挂在 `afterLayout`（Scene post-layout）；用户上滚后 Agent 恰好停止输出，场景不再产生帧，冻结永不解除 → 新消息与活动行都画在滚动范围之外。
- **解法**：
  1. `PauseTransition`（300ms）在滚轮停止后主动解冻，不依赖布局脉冲；`afterLayout` 仍保留一次兜底，重复调用无副作用；
  2. `setItems` / 空态 / 自定义内容 / 恢复历史显式 `releaseContentHeightFreeze()`；
  3. 解冻恢复 `maxHeight = USE_PREF_SIZE`（不是 `USE_COMPUTED_SIZE`），避免消息列被宿主拉满视口；
  4. 新增 `contentGrowNanos` 保护：内容刚变高 200ms 内，皮肤按旧像素位置改 `vvalue` 不算「用户离开底部」。
- **验证**：新增 `ConversationScrollFreezeTest` 2 项（无后续脉冲也能解冻、活动行在消息列内；替换内容清空冻结）；会话与流式相关 8 个测试类全绿。
- **教训**：任何「临时钉死布局」的优化都必须有不依赖帧循环的解除路径；只挂 post-layout 回调在「场景静止」时等于没有解除。
- **未覆盖**：真机「上滚后立刻继续输出」的组合；125%/150%。

## HB-090 滚轮上翻偶发弹跳（估算行高、锚点坐标系、多处补偿叠加）

- **类型**：布局（虚拟列表行高）+ 滚动位置补偿
- **现象**：长会话滚轮上翻，偶尔整段内容跳一下（几十到几百像素），随即回位。
- **排查过程**：
  1. 逐格打点发现跳动帧内容总高缩了 397px（长消息估 612、实测 215），`ScrollPaneSkin` 按比例改写 `vvalue`；
  2. 去掉时间窗后仍偶发：实机日志显示一次滚轮后 `vvalue` 被写入三次（皮肤 → 锚点 → 皮肤），互相覆盖；
  3. 再查发现锚点补偿用「模型累加高度」算目标，而实际布局按节点真实高度排，坐标系不一致；
  4. `holder.resize` 里还残留一处 `setVvalue(keep)`，同帧覆盖锚点结果。
- **根因**：三个独立问题叠加——估算误差、坐标系不一致、多处写 `vvalue`。
- **解决**：
  1. `estimateHeight` 按实测校准：普通行 7.5px/行、代码围栏内 18.5px/行；
  2. 重建窗口后真布局一次 `thread`（只排子树，不碰 ScrollPane），用实测高度回写模型；
  3. 锚点位置改取节点实际 `boundsInParent`（`rowTop`）；
  4. 只保留一处 `vvalue` 写入：`scroll.layoutChildren()` 内 `super` 之后按锚点落位；删除 `holder.resize` 与 `afterLayout` 里的补偿；
  5. 滚动手势期间冻结 `thread` 高度（min/pref/max），手势结束（250ms 无滚轮）解冻、重量一次并对齐。
- **验证**：`WheelScrollSmoothnessTest`（纯文本 + 代码块，逐格视觉偏离 ≤20px）；实机日志按「锚点行实际位置 − 视口偏移」统计，同一锚点相邻帧跳变 >120px 仅 1 次（连续两格滚轮），用户确认手感正常。
- **教训**：① 虚拟列表的估算高度会直接变成内容总高突变；② 补偿必须和皮肤用同一套几何（节点实际位置，不是模型累加）；③ 不要用 `vvalue` 反算像素偏差当指标——内容总高在两步之间会变，会得到假偏差（曾据此误判两次）。
- **未覆盖**：图片等高度不可预估的行；125%/150% 缩放下的手感。

## HB-089 窗口缩到较窄后标题栏三枚系统按钮永久消失（根节点最小宽超过窗口，标题栏被撑到窗口外）

- **类型**：布局（最小宽度传播）+ 窗口层（`StageStyle.EXTENDED` 自绘标题栏）
- **现象**：拖窄窗口后右上角三枚按钮一直不见，只有把窗口拉宽才回来；同时会话区右上"Details"等元素被窗口右缘切掉。用户描述"纯粹被遮挡，一直处于遮挡状态"。
- **排查过程**：
  1. 先怀疑是缩放瞬间的 `Scene` 宽度滞后（`stage.setWidth` 后 `scene.getWidth()` 落后一帧）——离屏探针确认有 1~数帧滞后，但 200ms 内会收敛，不能解释"一直"。
  2. 排除系统按钮 overlay：真实窗口里 `HeaderBar.getRightSystemInset()` = 0×0、`getSystemMinHeight()` = 0，没有 Glass overlay 抢位。
  3. 排除标题栏自身布局：窄到 320px 时关闭按钮仍在栏内；内容区也不会压住标题栏（高度 80px 时内容仍在 40px 之下）。
  4. 复现关键组合：**场景 944px（= 主窗口最小 960 减边框）+ 右栏展开** → `workbench.minWidth(-1)` = **1026**，根节点按最小宽度布局，标题栏被撑到 1026，关闭按钮落在 1026~1027（窗口只有 944）→ `clipped=true`，再布局也不恢复。
  5. 通用复现：`BorderPane` 里放一个 `minWidth=1200` 的中心区、场景 944 → 标题栏宽度也变成 1200（`bar.minWidth` 只有 30），说明**任何中心内容的最小宽度都会把标题栏一起撑宽**，跟 `HeaderBar` 无关。
- **根因**：窗口最小宽度（960）与「工作台布局最小宽度」没有联动。右栏展开时最小宽度 ≈1026（44 活动栏 + 256 左栏 + 9 分隔条 + 381 会话区 + 4 + 288 右栏 + 44），超过 944；`Region.resize` 会把标题栏也拉到这个宽度，超出窗口的部分被裁掉。而 `clampPanelWidths()` 用 `root.getWidth()` 做预算——溢出时这个值已经是 1026，永远算不出"超了"，面板不收缩，所以状态一直保持。
- **解法**：
  1. `Workbench.clampPanelWidths()` 改用场景宽度（窗口内容区）做预算，并监听 `scene.widthProperty()`（内容已被撑到最小宽时 `root.width` 不再变化，只靠它收不到通知）；
  2. 收窄到预算仍放不下时，按真实 `minWidth(-1)` 依次把右栏、左栏压到面板最小宽，最后才折叠右栏；
  3. `center.setMinWidth(0)`：中央会话区允许被压窄，避免"打开右栏立刻被折叠"的糟糕体验（实测 944px 时右栏保留在 280px）；
  4. 兜底：`FxWindow.attach` 把 `titleBar.maxWidth` 绑定到场景宽度——即使别的内容溢出，系统按钮也不会被推出窗口（实测中心区 `minWidth=1400` 时标题栏仍为 960）。
- **验证**：新增 `WorkbenchNarrowWindowTest`（场景 944 + 打开 Git 右栏 → 标题栏宽度 = 944、关闭按钮在场景内、右栏保持展开）；`Workbench*Test` 全量、`WorkspacePanelTest`、`FTitleBarCenterContentTest` 全绿。
- **教训**：自绘标题栏的系统按钮位置依赖"根节点宽度 == 窗口宽度"，而 `Region.resize` 会被子节点的最小宽度反向撑大；只要有一处最小宽度超过窗口，右上角就是第一个牺牲品。**窗口最小尺寸必须与布局最小宽度对齐，或用 `maxWidth` 把标题栏钉在场景宽度上**。
- **未覆盖**：真机连续拖拽 + 125%/150% 缩放走查；多显示器不同 DPI 之间拖动；左右两栏都放宽到上限时的排布观感。

## HB-088 拖选时会话区域抖动、向上跨页部分内容选不中（`BitSet.get(from,to)` 返回左移副本）

- **类型**：虚拟化窗口与选区钉住；把 `BitSet.get(from, to)` 当成“保留绝对下标的子集”。
- **现象**：首次打开会话（停在底部）一拖选，消息区域就上下抖动；向上跨页拖选时部分消息选不中、选区中途消失；松手后选区有时立刻消失、页面还会自己继续滚。
- **排查过程**：真窗口 + 合成事件探针（80~200 条消息，真实布局脉冲驱动 `AnimationTimer`）。
  - 底部拖选：修复前 `materialized` 从 21 跳到 42，顶部第 0 行被同时挂进场景，滚动位置随内容高度变化来回跳；
  - 向上拖选：拖到视口上方后第一帧 `dragging=false`、`sel=false`，`rebuildChildren` 打印 `pin={0..28} desired={0..27,33..61}`，选区被清空、自动滚动停表；
  - 给 `contiguousBlock` 加日志后确认：`seed=65 start=59 end=79`，但 `bits.get(59, 80)` 输出 `{0..20}`。`BitSet.get(from,to)` 的返回值是把 `from` 平移到 0 的相对副本，不是保留 59..79 的子集。
- **根因**：`fa9a312` 的 `contiguousBlock()` 用 `bits.get(start, end+1)` 生成钉住块，所有块都被左移成 `{0..长度-1}`。底部拖选时视图把「第 0 行起的一段」并进窗口，内容高度与滚动位置反复变化 → 抖动；向上拖选时始终把顶部旧行并回来、把钉住块末端行挤出窗口 → `rebuildChildren` 清空或截断选区。钉住块还以估算出的 `visibleFrom` 为种子，行高估算与真实布局不一致时会反复放弃 / 重新取块。
- **解法**：删除 `contiguousBlock` / `containsAll` 与「按可见行取连续块」的种子逻辑；`selectionPinBlock` 改为「选区存在期间已物化行的并集，只增不减」，上限 200 行，超限才退回窗口内可选。`rebuildChildren` 只在目标窗口回收已物化行时清选区；松手后钉住继续有效；`FTextSelection` 增加场景级 `MOUSE_RELEASED` 兜底。
- **验证**：新增 `ConversationWindowingTest#dragSelectionAtBottomKeepsWindowAnchored`（底部拖选后物化行数不增长、第 0 行不得回到场景）与 `#dragSelectionUpwardsKeepsSelectionContiguous`（向上逐帧滚动 10 次，拖选与选区都不能丢，起点消息仍在选区里）；真窗口探针修复后底部拖选 `materialized` 稳定在 21，向上滚动选区连续覆盖 1..55 且包含按下的消息。定向 `FTextSelectionAutoScrollTest` 6 + `FTextSelectionTest` 23 + `ConversationWindowingTest` 5 + `ConversationActivityTest` 21 + `ConversationHistoryReplayTest` 4 + `StreamingIncrementalRenderTest` 6 = 65 项全绿。
- **教训**：`BitSet.get(from,to)` 不是 subset 语义，返回的是左移副本；任何“看起来像切片”的集合 API 先用小探针确认下标基准。选区钉住不要依赖估算出来的可见行，用实际物化集合只增不减更稳；上限之外再降级。
- **未覆盖**：拖选期间用滚轮整页跳转时，窗口之间仍可能留下未物化空洞（本次只保证自动滚动的小步长路径连续）；真机长历史 / 125% / 150% 手感、应用失焦后在窗口外松开未走查。

## HB-087 会话拖选时含行内代码的行文字在蓝底里偏下（高亮带按行盒顶边裁切，没有垂直居中）

- **类型**：选区高亮带的垂直定位；把“行盒顶边 + 固定内缩”当成所有行的统一标准。
- **现象**：会话内容拖选时，正文里夹着行内代码的列表 / 段落，文字看起来没有落在蓝色选区背景的垂直中间，蓝底在文字下方多出一截；纯文字行正常。用户连续两轮反馈“仍有个别行没有垂直居中”。
- **排查过程**：离屏探针逐行打印 `TextFlow.getRangeShape()`、子 `Text` 的布局盒与高亮 `Path` 的包围盒。纯文字行：行盒 `17.78px`，高亮带 `19.78px`（行盒 + 顶部内缩 2）。混排行：行盒被 Consolas 12.5 撑到 `19.92px`，旧实现先按 `BAND_SLACK` 判断是否截平，再统一从顶边向上扩 2px；截平与扩边都锚在行盒顶边，文字基线被行内代码推低后，蓝底上下余量不再对称。4x 截图像素统计：旧混排行上/下墨迹余量约 `4.5 / 0px`，纯文字行约 `4.75 / 1.75px`，混排行明显“上紧下松”。
- **根因**：高亮带只有“高度”没有“中心”。旧逻辑把 `rangeShape` 的行盒顶边当作锚点，截平只改底边、`BAND_TOP_INSET` 只改顶边；行内代码改变行盒高度时，顶边固定、基线相对下移，任何单方向裁切都无法让文字回到蓝底中间。之前把 `BAND_SLACK` 从 2.5 降到 0.5 只是让混排行进入截平分支，没有解决锚点问题，所以用户仍能看到偏下。
- **解法**：`FTextSelection` 统一取 `BAND_PAD = 2.0`，`bandHeight(font) = 字体独占一行的行高 + 2`；`clampBand` 把每行直线子路径换成固定高度的矩形，**以原行盒中心为基准上下均分**（`top = lineMinY + (lineHeight - bandHeight) / 2`），不再从顶边单方向截平或扩边。TextFlow 用正文主字体行高；直接 `Text` 用自身字体行高；`Label` 的 `LabeledText` 行盒已包含 Label 自己的行距，保留完整行盒（传 0），避免代码块这类单字体 Label 被按字体行高削短。删除 `BAND_SLACK`、`BAND_TOP_INSET`、`mixedCodeAndText`、`isInlineCode` 与 `padBand`。
- **验证**：`FTextSelectionTest` 新增 / 改写 `assertBandCenteredOnText`：从 `Text.rangeShape` 取原始行盒，断言高亮带中心与行盒中心一致（容差 0.6px）、高度覆盖行盒；`inlineCodeKeepsHighlightCenteredOnBodyText` 加载真实主题 / 组件 / 页面 CSS，断言带高为正文行高 + 2、中心与 `TextFlow.getRangeShape` 行盒中心一致。4x 探针复测混排行上/下墨迹余量约 `2.5 / 2.25px`，纯文字行约 `3.75 / 2.75px`。定向 `FTextSelectionTest` 22 项、`FMessageBodyListTest` 3 项、`FMessageTableTest` 4 项通过；全量 `mvn -o -pl fableui,app -am test` 560 项 / 0 失败 / 0 错误 / 5 跳过。
- **教训**：凡是“统一行高”的视觉规则，都要同时定义高度和锚点。只改阈值 / 只改单边内缩，遇到另一种字体撑高行盒时会再次偏；测试应直接断言“带中心 == 行盒中心”，而不是只断言高度。另：`Path` 默认描边会让 `getBoundsInLocal()` 比几何大 1px，测试量原始行盒时必须用路径元素自己算包围盒或显式 `setStroke(null)`。

## HB-086 按页签关闭按钮时整枚页签仍被按下色点亮（JavaFX 会自动向上传播内置 :pressed）

- **类型**：伪类状态传播；把 JavaFX 内置 `:pressed` 当成组件自定义按下态使用。
- **现象**：页签关闭按钮已经修过三轮，真窗口按住 X 时整枚页签仍会刷成 sunken 按下色；关闭按钮自身也同时有按下反馈。用户要求按下效果只对关闭按钮生效，不能影响整个页签。
- **排查过程**：用 `primaryButtonDown=true` 的真实事件按 X，在 TabView 的 `setOnMousePressed` 打断点确认它没有执行（关闭按钮已 `consume()` 按下事件），但页签背景仍是 `#121317`。反编译 `javafx-graphics-27.0.1`：`Node.buildEventDispatchChain` 会给每个节点插入一个 preprocess 派发器；`Node.preprocessMouseEvent` 在 `MOUSE_PRESSED` 时从当前节点沿 `getParent()` 一路 `setPressed(event.isPrimaryButtonDown())`，这一步发生在本节点的派发链执行完之后，**不检查事件是否已被 consume**。因此 `.f-tab:pressed` 必然命中；在 TabView 里手动 `pseudoClassStateChanged(pressed, false)` 也会被随后的 preprocess 覆盖。旧测试的合成事件把 `primaryButtonDown` 设成了 false，所以一直没有复现。
- **根因**：页签正文按下态复用了 Node 的内置 `:pressed`。内置状态由平台自动维护并覆盖所有祖先，组件自己的“非关闭手势”判断无法阻止它；`consume()` 只能拦住 handler，拦不住平台的状态置位。
- **解法**：`FTabBar.TabView` 改用自定义伪类 `PseudoClass.getPseudoClass("tab-pressed")`（常量 `TAB_PRESSED`），只在页签自己的非关闭手势分支置位，release / exit 复位；应用层 `.f-tab:pressed` 改为 `.f-tab:tab-pressed`，保留 `-fx-background-insets: 0`。关闭按钮继续使用自己的内置 `:pressed`，正好满足“按下反馈只在 X 上”。按下事件仍 `consume()`，用于阻止页签选中 / 拖动分支，不再声称它能阻止整枚页签的按下态。
- **验证**：`FTabBarPressedStyleTest#closePressDoesNotPaintTabSunken` 用 `primaryButtonDown=true` 的事件按关闭按钮，断言页签背景不含 `#121317` 且伪类集合不含 `tab-pressed`；临时把 CSS 选择器改回 `.f-tab:pressed` 时该用例失败（实际 `0x121317ff`），确认能复现旧问题。定向 `FTabBarClosePressTest` 7 项、`FTabBarPressedStyleTest` 3 项通过。
- **教训**：组件需要的“按下态”不要直接复用 JavaFX 内置 `:pressed`——它属于 Node 的全局状态，会自动沿祖先传播；父容器要区分“按在我身上”与“按在我的子控件上”时，必须用自定义伪类或独立字段，并让测试使用真实的主键按下参数。合成事件把 `primaryButtonDown` 设成 false 会让整类回归测试静默失效。

## HB-085 会话可选文字仍是箭头光标，拖动选区的蓝色背景闪 / 偶尔不出现

- **类型**：可选区域缺少光标语义；选区高亮每帧先清空、再逐元素重建。
- **现象**：用户上传九列表格 + 下方段落截图，红圈段落拖选时鼠标仍是箭头；部分内容拖动选中时蓝底会闪，有时干脆不出现。
- **根因**：(1) 选区只收集 `Text` / `Label`，从未给可选节点设光标，JavaFX 默认箭头；(2) `drawSelection` 每帧先对全部图层 `getElements().clear()`，再逐个 run `add`，拖动连续事件下存在“已清空、尚未画完”的中间帧；(3) 同一字符区间在连续拖动事件里反复重建 `Path`；(4) 流式 / 重排瞬间 `collectRuns` 收集为空时直接 `clear()`，会把选区与背景整个摘掉；(5) `FMessageBody` 原先没有兜底 `TEXT`：段落 `TextFlow` 宽度只覆盖文字本身，行尾留白落到正文容器时仍取容器的箭头（`Region` 的 `pickOnBounds` 默认是 `true`，问题不在命中，而在父容器自身没有文本光标）；(6) `FSplitter` 拖完后把 `scene.setCursor` 恢复成 `Cursor.DEFAULT`，场景级光标会压住所有子节点，之后整个应用都只剩箭头。
- **解法**：`FTextSelection` 在 `collect` / `collectFlow` / `labelRun` 给 `TextFlow`、`Text`、`Label`、`LabeledText` 统一 `Cursor.TEXT`，`bindScene` 与无选区 `refresh()` 立即 `collectRuns()`；`FMessageTable.Cell` 给外层 `StackPane` 也设 `TEXT`，覆盖单元格 padding。（2026-12-08 更新：无选区 `refresh()` 改为直接返回、不再扫描；TEXT 光标改到文本节点创建时设置，见 `.mem/DOC-REVISIONS.md` 2026-12-08 条。）高亮改为整帧缓冲：`appendRange` 只写 `List<PathElement>`，`drawSelection` 用 `Map<Pane, List<PathElement>>` 拼完整帧后逐宿主 `setAll` 原子替换；记录 `drawnFrom / drawnTo`，同一区间直接复用；`next` 为空且 `runs` 也为空（流式重建瞬间）时保留上一帧；`collectRuns` 收集为空不再 `clear()`。`FMessageBody` 自身设 `Cursor.TEXT` 兜底段落之间与行尾留白；控件（代码 Copy、表格滚动条）保留自己的光标。另修 `FSplitter.finishDrag`：恢复 `previousSceneCursor`（通常为 `null`）而不是 `Cursor.DEFAULT`，把光标选择权交还给节点。
- **验证**：`FTextSelectionTest#selectableTextUsesTextCursor` 断言段落 `TextFlow`、内部 `Text`、表格单元格 `StackPane` 的 cursor 均为 `Cursor.TEXT`；`#selectionFramesStayVisibleAcrossDragAndTransientRebuild` 在窄段落逐段拖动并在临时清空 `TextFlow` 子节点后刷新，断言每个阶段都有非空高亮 Path；同一测试断言 `FMessageBody` 的 cursor 也是 `TEXT`，覆盖段落行尾留白。新增 `FSplitterCursorTest` 2 项：拖完分隔条后 `Scene.getCursor()` 必须为 `null`，若原本有显式光标则恢复原值、不能强制 `DEFAULT`。定向 4 类测试通过；全量 619 项、0 失败，详见 `docs/HANDOFF.md`。
- **补充根因（2026-12-01）**：滚动容器（表格横向滚动、代码块纵向滚动）里被裁掉的文字仍保留完整布局盒并参与 `hit()`。鼠标落在下方正文时，最近 run 可能是表格里已看不见的一行，`focus` 跳回 `anchor` 之前，选区退化成零宽 / 反向，背景就消失；鼠标再移动回来又重新出现。日志样本 `anchor=36162`，x 只移动 5px，`focus` 从 36222 突跳到 36138，即段落前约 24 字符的表格内容。
- **补充解法**：`hit()` 先剔除整个行盒都落在滚动容器 clip 之外的 run；`contains()` 再按鼠标点判断当前行是否在 clip 内。裁剪判断只认滚动容器与 `f-message-table` 的 clip，并跳过 `Label` 自身皮肤裁剪。排查中发现 `TextFlow` 子 span 的 `textNode.localToScene` 并不可靠（所有 span 都会落在单元格原点），改为用 `flow.getRangeShape` 的逐行矩形并集算真实包围盒，否则裁剪过滤对表格行完全失效。命中排序也改为先比纵向距离、再比横向距离：鼠标拖到段落行尾右侧留白时，不能因为上方表格的水平距离更近而把 `focus` 跳回表格。固定高度表格的真实复现用例抓到了这两个问题。
- **补充验证**：`legacyFixedHeightTableDoesNotStealParagraphBelow` 把九列表格高度压到 80px，复刻旧版固定高度渲染，表格下方正文拖到行尾时必须只选中正文、不能包含被裁的 `隐藏行`；`clippedTextCannotStealHitBelowScrollableBlock` 修复前失败、修复后通过；`paragraphAfterTableKeepsSelectionWhenPointerPassesLineEnd` 逐点扫段落宽度拖动，断言选区不跳进表格。新增嵌套滚动真实组件用例 `nestedScrollersKeepSelectionWorking`：外层会话 ScrollPane 内嵌代码块、表格、状态行 detail，三处都必须能按落点选中。该用例先抓到 `clip` 节点不在场景图里、`clip.localToScene/sceneToLocal` 不携带被裁节点位移，导致可见单元格被误判为裁掉；裁剪判断改用被裁节点自己的坐标系后通过。全量 626 项、0 失败（app 541 / FableUI 85，5 跳过），BUILD SUCCESS。
- **教训**：绘制层不能先销毁旧帧再重建新帧；所有“整帧替换”的 UI 状态都先拼后换。收集不到源数据往往只是重建中的瞬态，不能把它当成“用户取消选区”的信号。

## HB-084 单字体 TextFlow 的选区高亮被当成行内代码截平，蓝底削掉字脚

- **类型**：选区高亮带高度按「混排行内代码」处理，误伤了单字体 TextFlow。
- **现象**：表格数据单元格、普通段落选中时，文字看起来偏下或蓝底底边贴住字脚；表格 13px 数据行最明显。
- **排查过程**：离屏探针量得表格数据行 `Text.rangeShape` 高 **18.51px**，实际高亮只有 **16.51px**；普通段落 `Text.rangeShape` 高 **19.78px**，高亮 **17.78px**。同时 `TextFlow.getRangeShape` 只返回排版行盒（16.51 / 17.78）。旧 `collectFlow` 对所有 TextFlow 都用 `fontLineHeight(bandFont(flow))` 截平，于是单字体段也被削掉上下边；只有「正文 + 行内代码」混排行才真的需要截平（代码的深下降会把行盒撑高约 4px）。**追加（同日）**：用户反馈代码视图与表格行文字仍在蓝底上沿；实测代码正文 `Label` 的蓝底顶边与文字排版顶边完全重合（top gap=0），表格单元格只有 1px。对称上下各扩 1px 只把顶部间隙变成 1–2px，且继续加底部会加重“上沿贴字”，因此改为只向上抬。
- **根因**：把「TextFlow 含行内代码时需要截平」扩大成「所有 TextFlow 都截平」；Label 已按 HB-082 改成 `bandHeight=0`，TextFlow 这条路径没有同步区分单字体与混排。另有一层：JavaFX 行盒在字形下方留了更宽的下沉余量，选区若按行盒对称扩边，顶部仍然窄。
- **唯一标准**：所有 run 共用一条垂直规则——高亮顶边 = `rangeShape` 行盒顶边 − `BAND_TOP_INSET`（2px），底边 = 行盒底边；不按 TextFlow / Label / 表格 / 代码块分别设 lift 常量。只有「同一 TextFlow 含正文 + 行内代码」这一种内容需要按正文主字体行高截平，其余一律用原行盒。
- **解法**：`collectFlow` 只保留 `mixedCodeAndText(flow)` 一个内容判定；删除 `FLOW_BAND_LIFT` / `CODE_BAND_LIFT` 及 `Run.bandLift`，所有 run 在绘制时统一走 `clampBand(...)` → `padBand(BAND_TOP_INSET=2.0)`，顺序固定为先截平、再上扩，顶边统一上移 2px、底边不动。`BAND_SLACK=2.5` 只用于判断混排行盒是否真的被行内代码撑高；带曲线的 Path 原样保留。
- **验证**：`FTextSelectionTest#paragraphSelectionKeepsFullLineBox`、`#tableCellSelectionKeepsFullLineBox`、`#codeBlockSelectionLeavesTopGap` 分别选中普通段落、表格数据单元格和代码首行；表格与代码都断言顶边比文字排版顶边高 `2.0±0.6px`。`labelSelectionKeepsFullLabelLineBox` 与 `InlineCodeVerticalAlignTest` 继续通过；全量回归 618 项，0 失败。
- **教训**：这是第二轮返工暴露出的标准缺失：上一版按容器分别试 2 / 3px，问题只会从一个组件搬到另一个组件。选区几何必须收敛成一条与容器无关的规则；容器差异只允许影响「是否需要截平」，不允许影响「顶边留多少」。
- **后续（2026-12-02，HB-087）**：本节“顶边 = 行盒顶边 − 2px”的规则已被“固定高度 + 行盒中心对齐”取代；容器区分（单字体不截平）仍有效，但不再使用 `BAND_TOP_INSET` / `BAND_SLACK`。

## HB-083 表格单元格把 TextFlow 直接当 GridPane 子节点，短内容贴顶

- **类型**：GridPane 的 `fillHeight` 与 TextFlow 自身「从顶部排版」叠加。
- **现象**：同一表格行里内容少的单元格文字贴在上沿，看起来像整体偏上；行越高越明显，用户同时怀疑选中背景偏下。
- **排查过程**：离屏探针构造 63px 高数据行，单行单元格的 `TextFlow` 被 GridPane 拉到 **63px**，文字 bounds 仍从 y=6 开始、下方空 40 多 px；原代码虽然设置了 `GridPane.setValignment(flow, VPos.CENTER)`，但 GridPane 默认 `fillHeight=true`，子节点已被拉满，valignment 不再产生位移。根因是「文字排版容器」和「单元格容器」用了同一个节点。
- **根因**：`TextFlow` 只负责从顶向下的文字排版，不会在多余高度里垂直居中；`GridPane` 又把单元格子节点纵向拉满整行，两个行为叠加，内容少的格子必然贴顶。
- **解法**：`FMessageTable` 新增 `Cell`：外层 `StackPane box` 承载 `f-message-table-cell` / 表头 / 最后一行样式、padding、min-height、底色与边框，并 `setAlignment(CENTER)`；内层 `TextFlow flow` 只排版，`maxHeight=USE_PREF_SIZE`，不再被拉满。GridPane 添加 `cell.box`，保持 `fillWidth/fillHeight=true`、`Hgrow ALWAYS`、`Valignment CENTER`；表头 / 数据行 / 流式追加 / 删行 / 纯文本输出全部改走 `Cell`。
- **验证**：`FMessageTableTest#shortCellStaysVerticallyCenteredInTallRow` 用真实样式构造「单行 short + 三行长文本」行，断言单行文字中心与单元格中心差 ≤1px；离屏实测 63px 行内文字 `top=23.0 / bottom=23.5`（修复前 `top=6`）。
- **教训**：需要「背景 / 边框 / padding」和「文字排版」同时存在时，不要用同一个 Region 兼任；外层负责盒模型与对齐，内层只负责内容。GridPane / VBox 的 `fillHeight` 会静默覆盖 `Valignment`，凡是给单元格设了 `CENTER` 仍贴顶，先量一下子节点实际高度。

## HB-082 Agent 活动分项 / detail 的选中蓝底贴住字脚（Label 行盒被按字体单行高截平）

- **类型**：选区高亮几何与 Label 排版行盒不一致。
- **现象**：用户指出 Agent 活动分项（含展开的 detail）文字看起来靠下；鼠标框选时字脚与蓝色高亮底边重合，detail 多行最明显。
- **排查过程**：离屏渲染 `FStatusRow`（13px 名称 + 三行 12px Consolas detail）并用真实鼠标事件选中，逐像素量得：名称 Label 行盒 18px，`Text("Xg")` 单行高 16.51px，蓝底高 17px，字脚距底边仅 2px；detail 每行 `rangeShape` 行盒 16px，字体单行高 12px，`clampBand` 每行从顶部截到 12px，底部 4px 被削掉，所以字脚直接贴住蓝底。根因不在字体基线，而在高亮带高度。
- **根因**：`FTextSelection.labelRun` 把 `Label` 的 `LabeledText` 也当成 TextFlow 行处理，用字体单行高做 `bandHeight`；但 Label 没有混排 span，`rangeShape` 返回的已是完整行盒，再截平只会削掉底部。
- **解法**：`labelRun` 传 `bandHeight=0`，Label 直接使用 `LabeledText.rangeShape` 完整行盒；`clampBand` 只保留给 TextFlow（行内代码等深下降字体撑高行盒的场景，HB-069）。`Run.bandHeight` / `clampBand` 注释写明 0 表示 Label 不截平。
- **验证**：`FTextSelectionTest#labelSelectionKeepsFullLabelLineBox` 分别选中单行工具名与三行 detail，断言高亮高度不小于 `LabeledText` 行盒；`FTextSelectionTest` 12 项、`InlineCodeVerticalAlignTest` 通过。离屏复测名称蓝底由 17px 恢复为 18px（上下各 3px），detail 每行恢复 16px 行盒。
- **教训**：`TextFlow` 的行盒是「混排需要的最大上升 + 最大下降」，需要按正文主字体截平；`Label` 的 `LabeledText` 只有一种字体，行盒就是视觉行盒。同一条截平规则不能跨两种文本容器复用，先问清楚“这个行盒是谁算的”。
## HB-081 恢复后 Effort / 权限模式仍回旧值：通知先到导致用户切换没写进会话选择

- **现象**：HB-080 的会话级选择上线后，用户实测恢复 CodeBuddy 会话时 Effort / Permission Mode 仍不是该会话最后的选择；`selection.json` 里 `mode` 长期停在 `default`。
- **排查过程**：对照 `acp-2026-11-29.log`：恢复时 `session/load` 的 configOptions 正常（mode 7 项、effort 2 项），补写也成功（`thought_level@high`）；但用户之后切换配置时，日志里 `session/set_config_option` 之后先出现两条 `session/update`（`config_option_update`），再才是 RPC 响应。读 `selectMode` / `selectModel`：二者都用 **对象引用相等** 判断「状态有没有被别人改过」——`applyConfigOptions` 在通知里重建了 `modeState`，于是 `modeState != before` 成立，`selectMode` 的 `remember` 保持 false，`selectModel` 直接 `return`，两者都跳过了 `rememberSelection`。`selectThoughtLevel` 因为额外判断了「当前值 == 请求值」，所以档位能记住、模式和模型记不住。
- **根因**：把「通知先到」误判成「这次切换失败/过期」，用状态对象引用相等做成功判定；而成功与否应该看**最终当前值是否等于请求值**，不是看谁先改的状态。
- **解法**：`selectMode` 在状态锁内先按需应用响应，再用 `modeId.equals(modeState.current())` 判定成功并 `rememberSelection`；`selectModel` 去掉 `modeState != before` 的整段 `return`，只在状态未变时应用（防止旧响应覆盖新状态），无论如何都执行 `rememberSelection` 记录当前实际状态。`rememberSelection` 增加 `session_selection_saved` 日志（model / effort / mode）。
- **验证**：新增 `AcpSessionServiceTest#notificationFirstStillPersistsSessionSelection`：通知先落地、响应仍是旧值时，切换后的 mode / model 都必须出现在 selection 记录里，且模型切换不抹掉已记录的模式；`AcpSessionServiceTest` 30 项、选择/正文/设置/工具状态共 75 项通过。
- **后续（2026-11-29）**：按用户要求把选择从独立 `selection.json` 合并进 `sessions.json` 的 `SessionRecord.selection`，`SessionSelectionStore` 删除；服务层改用 `SessionSelectionMemory`，`Workbench` 用内存缓存 + 串行持久化线程写索引。
- **教训**：异步协议里「通知先到、响应后到」是常态；成功判定必须基于最终业务值，不能用内部状态对象的引用是否变化来推断失败。凡是「只在某个分支里记住」的逻辑，都要检查另一个分支是否也能到达。

## HB-080 恢复会话后模型 / Effort / 权限列表整体消失（不只是值回落）

- **现象**：HB-079 的补写上线后，用户实测仍不正常——恢复部分 Agent（CodeBuddy）的历史会话时，不是「值回到默认」，而是**列表本身变空**（模型芯片、Effort、Permission Mode 一起没了）。
- **根因**：HB-079 修的是「值」，而值的补写有两个硬前提，恰好都不成立：
  1. `applyRememberedMode` / `applyRememberedEffort` 的第一道 guard 是「列表为空就直接返回」（`AcpSessionService` 里 `mode.modes().isEmpty()`、`effort.levels().isEmpty()` 早退）。如果 Agent 在 `session/load` 里根本不声明该类配置项，补写逻辑连门都进不去——**记忆值救不了列表**。
  2. Effort 记忆的键是「Agent + 模型」，键里的模型取自 `session/load` 返回的 `currentValue`。模型一旦被重置为默认值，查表用的 key 就错了，档位静默丢失；而模型本身**压根没有记忆机制**（全包无 `ModelMemory` / `applyRememberedModel`），模型这条线完全靠 Agent 自己记得。
  另有一层语义错误：`settings.json` 的 per-Agent 记忆是「上次使用」，恢复会话 A 拿到的是会话 B 最后用的值——这不是恢复，是沿用最近偏好。
- **诊断**：`runRestore` 增 `config_options_shape` 日志，在 `session/load` 前后各打一条结构摘要（每个配置项的 `id[category]:type=选项数@currentValue`）。只记结构不记内容，能直接看出是哪一类被 Agent 省略。
- **解法**：把「这个会话当时用的是什么」落成本地记录（`SessionSelection`；2026-11-29 起并入 `data/sessions.json` 的 `SessionRecord.selection`，独立 `selection.json` 已删除）：
  - 存选中值 **和** 上次见到的三类列表；
  - 恢复时按 **模型 → 思考强度 → 权限模式** 顺序补写（模型切换会重建档位选项，顺序反了会把档位写进即将失效的表），每项都要求 Agent 仍声明该值；
  - 会话没有记录某类别时才退回 `settings.json` 的跨会话记忆（老数据兜底）；
  - Agent 完全不声明某类配置时用会话记录的列表兜底（`applySelectionFallback`），Agent 一旦给了列表就以 Agent 为准，不合并、不追加；
  - 新建会话 / 模型切换 / 档位切换 / 模式切换成功后都回写一次（`rememberSelection`）。
- **验证**：`AcpSessionServiceTest#sessionSelectionWinsOverCrossSessionMemory`（会话记录的值压过 settings 记忆：模型 a→b、档位 high 而非 max、模式一致不发 RPC）、`#fallsBackToStoredListsWhenAgentDeclaresNothing`（`configOptions:[]` 时三类列表与当前值全从会话记录恢复）；`SessionIndexTest#selectionRoundTripsWithoutTouchingMetadata`（2026-11-29 合并进索引后的往返与元数据不变）；全量 `mvn -o -pl app -am test` 496 项 0 失败。
- **教训**：「Agent 返回值为准」在 Agent 不返回任何东西时不是保守，是放弃。凡是 UI 必须显示的能力声明，都要能在 Agent 沉默时从本地恢复；但「选中值」属于会话状态、与 Agent 能力声明是两件事，不能用跨会话偏好替代。

## HB-079 恢复 CodeBuddy 会话后 Effort / Permission Mode 回落默认值

- **类型**：ACP 能力差异 + 过度信任 Agent 的 `session/load` 返回值。
- **现象**：部分 Agent（CodeBuddy）恢复历史会话后，Effort 芯片显示 `On (default)`、Permission Mode 回到 `Always Ask`；OpenCode 恢复正常。用户上次选择的档位 / 模式没有回来。
- **排查过程**：写临时探针直接抓 CodeBuddy `session/load` 的原始 `configOptions`：`thought_level.currentValue = "enabled"`、`mode.currentValue = "default"`，而 `settings.json` 里已有 `codebuddy|hy4std -> high` 的 effort 记忆。恢复路径的注释与代码都明确「以 Agent 返回值为准」，`applyRememberedEffort` 只在 `session/new` 调用；权限模式则完全没有本地记忆。结论：CodeBuddy 不持久化这两项，`load` 返回的是默认值而非用户上次选择。
- **根因**：恢复只信任 `load` 快照；ACP 只规定字段形状，不保证 Agent 会回填全部会话状态。对「有一种 Agent 会回填」的行为做了全量假设。
- **解法**：恢复路径在 Agent 仍声明该选项的前提下补写记忆值——思考强度沿用「Agent + 模型」记忆（`applyRememberedEffort` 改为新建 / 换模型 / 恢复都调用，值相同则跳过 RPC）；权限模式新增 `ModeMemory`（按 Agent 记忆，写 `settings.json` 的 `modes`，最多 32 条，`selectMode` 成功时记录），恢复时补写。失败只记 WARN。
- **验证**：`AcpSessionServiceTest#restoresRememberedModeAndThoughtLevelOnLoad`（load 后依次补写 mode / effort，最终 `Models` 为 `implement` + `max`）；`SettingsStoreTest#modeMemoryRoundTripsAndReplacesSameAgent`；定向 70 项通过。
- **教训**：对 Agent 返回值要区分「会话内真实值」和「默认值」；跨会话偏好需要客户端自己的记忆兜底，不能把「某 Agent 会回填」当成协议保证。

## HB-078 取消 / 恢复会话后工具行扫光停不下来

- **类型**：终态收口缺失 + 把持久化快照里的瞬时状态当成当前状态。
- **现象**：强行停止运行中的会话后，Agent 活动汇总行 / 工具分项的流光继续扫；从列表恢复一个已经不在运行的会话，工具行也一直扫。
- **排查过程**：先排除动画泄漏——`FTextShimmer` 在目标离开场景或隐藏时会 `timeline.stop()`。再查状态来源：`SessionController.finish()` 在取消分支只把会话落 READY，`toolCalls` 里仍是 `RUNNING` / `QUEUED`；`stop()` 在「协议已结束、子代理还在跑」的 `pendingTerminal` 分支同样只落 READY，不碰工具状态。快照侧 `StoredTool` 原样写入 / 读出 `state`，恢复后没有任何事件再补终态，于是 `ToolGroupView` 一直按 `RUNNING` 渲染。
- **根因**：工具行动效由 `ToolState` 驱动，但「回合结束」不等于「工具已到终态」；取消后协议不保证补发在途工具的终态，而快照又把活跃态当成可持久化状态读回。
- **解法**：① `ToolCallEntry.cancelIfActive()` 把活跃调用强制落到 `CANCELLED`；② `SessionController` 在取消收尾（`finish()` 的 `wasCancelling`）与 `stop()` 的 `pendingTerminal` 分支调用 `cancelActiveTools()`，同时刷新已定稿 / 打开中的工具段；③ `SessionTranscriptStore` 读取快照时把 `QUEUED` / `RUNNING` / `WAITING_APPROVAL` 收敛为 `CANCELLED`——快照是静止画面，恢复时不可能还有真正在跑的工具。
- **验证**：`ToolCallEntryTest#cancelIfActiveStopsRunningTool`；`SessionTranscriptStoreTest#convertsActiveToolToCancelledOnLoad`（RUNNING / QUEUED 都还原为 CANCELLED）；定向 70 项 + 回归 51 项通过。
- **教训**：动效状态必须有唯一真源，并在所有终态路径（正常完成 / 取消 / 恢复 / 关闭）收口；持久化快照只应保存终态，读回时按「静止画面」语义归一，不能相信残留的活跃态。

## HB-077 双击打开后主区域已 Ready，会话列表偶尔仍停在 Connecting

- **类型**：列表状态是「缓存快照 + 延迟尽力同步」，而不是当前会话页的实时投影；任一同步环节缺失都会留下旧状态。
- **现象**：从会话列表双击打开历史会话，主区域已经回放完成并回到 Ready，左栏该行偶尔仍显示 Connecting；不是每次复现，关掉页签重开或切面板后才恢复。
- **排查过程**：顺读三条链路发现三个独立的陈旧状态来源。① `SessionsPanelView.SessionRow` 在构造时捕获 `Session`，`update()` 只改标签，不改行节点持有的快照；双击回调继续把旧快照交给 `openSessionTab`，若旧快照是恢复期的 Connecting，就会把 Connecting 重新灌进新页签。② `queueSessionRowSync()` 只把 id 入队并等 150ms，`flushSessionRowSync()` 又要求 `sessionTabBySession` 映射存在且 `sessionRecords` 有记录，否则直接跳过并清空 pending；映射一旦被空 id / 关页签摘掉，或索引缓存暂时没有该条，最终 Idle 就再也落不到行上。`SessionPane.setRestoring()` 变化本身也不触发 meta，只有后续 `setState` 真变才补一次。③ 页签关闭只删映射，不刷新列表行，关闭时正在 Connecting / Running 的行会原样留着。
- **根因**：列表行状态被当成「由节流同步维护的副本」，而不是「从当前打开的会话页实时推导」；状态、索引记录、session id 映射三者被绑在同一条延迟链路里，任何一项缺失都会让旧的 Connecting 成为最终值。
- **解法**：① `SessionRow` 增加 `current` 快照，单击 / 双击 / 右键都读最新值；`updateState()` 同步改 `current` 的状态。② `SessionsPanelView.updateState(id, state)` 只改状态文字与颜色，不依赖标题 / Agent / 时间。③ `Workbench.queueSessionRowSync()` 在入队的同时立即按 `stateOf(id)` 落行；`flushSessionRowSync()` 先独立落状态，再按索引记录补标题 / Agent / 时间，记录或映射缺失不再阻断状态。④ `SessionPane.setRestoring()` 真变时触发 meta 回调。⑤ 双击打开时先按 `stateOf()` 校正行状态，新页签也用 `stateOf()` 而不是行快照初始化；关闭页签时先取 session id，移除页签后立即把该行状态回落为 `stateOf()`（无页签即 Ready）。
- **验证**：`WorkbenchSessionSyncTest` 7 项（新增 `sessionRowDoubleClickUsesLatestStateAfterInPlaceUpdate`、`updateState` 只改状态、`setRestoring` 触发 meta）、`SessionRestoreStateTest` 3 项、`ConversationActivityTest` 21 项、`SessionActivityPhaseTest` 3 项，共 34 项通过。偶发时序无法在单测里强制复现，回归覆盖的是三条陈旧来源的确定性入口。
- **教训**：列表状态不要把「实时状态」和「索引元数据」放进同一条延迟同步链；状态应始终能从当前页签同步推导并立即落行，索引只负责标题 / Agent / 时间。行节点缓存不可变快照时，任何会改变行为的字段都必须随就地更新一起替换。

## HB-076 浅扫描把未索引目录当成空目录，深层目录内容永久丢失

- **类型**：懒加载状态判定把「尚未扫描」与「扫描后为空」混为一谈；展开入口又按索引是否存在判断，两个缺口互相放大。
- **现象**：文件树能展开顶层目录（如 `target`），也能看到它的直接子目录，但二级目录（`package` / `runtime` / `classes` 等）没有展开箭头、双击无反应；重启后从记忆恢复的深层展开目录只剩目录名，内容一直不出现。内存占用确实比优化前低，所以问题不是「没扫描」，而是扫描结果被丢掉。
- **排查过程**：先看浅扫描链路：`WorkspaceService.scanShallow()` 只返回顶层，深层目录交给 `FFileTree.setDirectoryLoader()` 按展开补扫。用 `FFileTreeLazyTest` 加两条探针：① `setWorkspace(..., expanded=["target","target/classes"], lazy=true)` 后只渲染出 3 行（缺 `App.class`）；② 顶层加载完成后调用 `expanded("target/classes", true)` 仍只有 2 行。顺读 `FFileTree.materialize()`：浅扫描下深层目录在 `pendingDirs` 里没有条目（只有顶层有），代码 `pending == null` 时直接落到「建一个空 `children` 列表并标记已加载」；随后 `installChildren()` 看到 `item.children != null` 就把后台扫描结果整份丢弃。`ensurePath()` 恢复深层展开路径时又用 `materialize()` 逐段物化，于是父目录先被写成空目录，路径永远解析不到。另一个独立缺口：`Item.hasChildren()` 在 `pendingDirs` 没有条目时直接返回 `false`，二级目录因此没有箭头，双击 / Enter 的展开分支也进不去。
- **根因**：懒加载把「没有索引」当成了「空目录」。`materialize()` 的同步物化只适用于完整索引（`pendingDirs` 里有条目且已加载）；浅扫描下没有索引恰恰意味着「需要异步扫描」，不是「没有子项」。`hasChildren()` 同样把「索引不存在」当成「没有子项」，导致展开入口消失。
- **解法**：① `materialize()` 在 `directoryLoader` / `directoryExecutor` 已配置且 `pending == null || !pending.loaded` 时调用 `requestChildren(item)` 后直接返回，绝不伪造空 `children`；只有完整索引或没有加载器时才同步物化。② `Item.hasChildren()` 在 `pending == null` 且树配置了 `directoryLoader` 时返回 `true`，保留箭头与展开入口；扫描结果为空后 `installChildren()` 写入空列表，箭头自然消失。深层展开路径继续走原有 `deferredExpanded` + `resolveDeferred()`，每加载一层就重试下一层。
- **验证**：`FFileTreeLazyTest` 由 2 项增至 5 项：`restoresDeepExpandedPathsThroughLoader`（深层展开路径逐层恢复，4 行）、`secondLevelDirectoryStaysExpandable`（二级目录可继续展开）、`rebuildKeepsDeepExpandedRows`（周期刷新重建后仍恢复 3 行）；连同 `FFileTreeBatchTest` / `WorkspacePanelViewTest` / `WorkspaceModelMapperTest` / `WorkspaceServiceTest` 共 24 项通过。
- **教训**：懒加载里「未加载」必须是一个独立状态，不能和「加载后为空」共用 `children != null` 或 `pending == null` 这种二值判断；异步结果回来时要先确认目标节点仍处于「未加载」才写入，否则结果会被静默丢弃。同理，可展开性（箭头 / 键盘入口）应由「是否可能还有子项」决定，而不是「索引里有没有」。

## HB-075 嵌套批量把刷新抑制提前放开，启动时 FX 线程连渲上万行

- **类型**：批量刷新抑制用布尔标志（不支持嵌套）+ 中间态恰好是「全部目录展开」。
- **现象**：应用启动瞬间，chat 区「加载 agent / model / 权限 / effort」那一行流光明显卡顿、甚至停住一两秒；用户直觉是文件树加载把 FX 线程占了。
- **排查过程**：分两段打点。① `WorkspaceService.scan` 本来就在单线程 `workspaceExecutor` 后台执行（本机 `D:\IdeaProjects\FableCode`：6287 文件 / 572 目录，约 0.6s），回 FX 线程的只有 `applyWorkspace` → `WorkspacePanelView.setWorkspace`；② 离屏探针在同一数据上量 `setWorkspace` = **1967ms**，而 `visibleRowCount()` 最终只有 169 行——说明耗时不在「渲染可见行」，在「中途反复渲染被展开的整棵树」。顺读 `FFileTree`：`batch()` 把 `batching` 置 true，但 `addFiles()` / `addFolders()` 内部也各自 `batching = true; … finally batching = false;`，内层 finally 一执行，外层 `batch` 的保护就被拆掉；外层后续的 `sort()` / `expandTopLevel()`（`collapseAll()` 之后再逐个展开）每一次 `refresh()` 都真的渲染，而 `addFolder` 把每个目录都标成 `expanded = true`，此时中间态是「上千个目录全展开」。
- **根因**：抑制刷新是一个布尔开关而非嵌套计数。同一层 API 既提供给单次调用（`addFiles` 自带批处理），也被外层批量复用，内层 `finally` 无条件清零，导致外层批量中途放行刷新，而放行时刻的树正是最贵的形态。
- **解法**：`FFileTree` 把 `batching` 换成 `batchDepth` 计数：`batch()` 进入 +1、`finally` −1，只有回到 0 才 `refresh()`；`refresh()` 判据改 `batchDepth > 0`；`addFiles()` / `addFolders()` 改为复用 `batch(...)`，不再自己开关标志。于是 `setWorkspace` 的「清空 → 加文件 → 加目录 → 排序 → 只展开顶层」全程零渲染，结束时只建一次可见行。
- **验证**：新增 `FFileTreeBatchTest.nestedBatchRendersOnlyOnce`：外层 batch 里 `addFiles` / `addFolders` / `sort` / `collapseAll` 之后 `visibleRowCount()` 必须仍为 0，结束后一次渲染出最终树（200 文件 / 20 目录的样例）。定向 `FFileTreeBatchTest,WorkspacePanelViewTest,WorkspaceModelMapperTest` 7 项通过。同一探针同数据复测：`setWorkspace` **1967ms → 139ms**（文件树模型构建 + 末次渲染；另测得首轮 `applyCss` 266ms、`layout` 89ms 属首帧样式 / 布局成本，探针场景无样式表，仅供参考）。启动链路其余 FX 开销（`Workbench` 构造约 520ms、首帧 `applyCss + layout` 约 380ms）都发生在窗口显示前，不构成可见的流光停顿。
- **教训**：抑制类开关（批量、静音、事务、重入保护）一律用计数或栈支持嵌套，不要用布尔——内层 API 的 `finally` 会把外层保护拆掉，而失败时刻正是最贵的那一帧。性能问题必须打点：先量「最终可见工作量」和「耗时」是否匹配，不匹配就去找中途重复；本例最终 169 行却花了 2 秒，一眼就能看出是重复渲染而不是行数太多。

## HB-074 恢复时丢弃回放增量的判据跨线程读 FX 私有标记

- **类型**：跨线程共享可变状态缺可见性保证（非 `volatile` 布尔）+ 判据时序不严谨。
- **现象**：常规操作下不可见；理论后果两种：① 服务回调线程长期读到陈旧的 `true`，恢复结束后新回合的首批正文分片被当成回放丢掉（消息缺开头）；② 读到陈旧 `false`，回放增量继续入队，再被 FX 侧丢一次（只浪费队列）。
- **排查过程**：`SessionController.enqueueEvent` 运行在 ACP 回调线程，读 `localHistoryRestored`（只在 FX 线程写）与 `closed`（同样只在 FX 线程写，且都不是 `volatile`）决定是否丢弃回放增量；`isDiscardedReplay` 覆盖 TextChunk / ThoughtChunk / ToolUpdated / UserMessageChunk。读代码同时确认：写侧（`applyLocalSnapshot` / `HistoryLoaded` / `finish` / `fail`）全部在 FX 线程，但没有任何发布手段保证回调线程能看到。
- **根因**：把「界面已经展示了本地快照」这个 FX 线程状态直接当生产侧过滤条件，既没有可见性保证，也没有把「什么时候读才安全」写清楚。
- **解法**：`localHistoryRestored` / `sending` / `closed` 三个跨线程字段改 `volatile`；丢弃条件改为 `localHistoryRestored && !sending && isDiscardedReplay(event)`，并在注释里写明时序依据——实时回合的事件一定产生于 `sending = true` 之后，而过滤在每个事件产生之后才读标记，所以「已展示本地历史 + 无在途提示词」只可能是回放增量。这样长回放仍不逐条入队（保留原性能优化），又不会误丢实时输出。
- **验证**：`SessionActivityPhaseTest`(3) / `SessionChromeStatusTest`(2) / `SessionFrameDrainTest`(1) / `SessionRestoreStateTest`(3) / `SessionSnapshotTest`(2) / `SessionSubagentStatusTest`(2) / `SessionToolMergeTest`(5) 共 18 项通过；并发可见性无法在单测里稳定复现，未新增专门测试，改用注释固化时序前提。
- **教训**：跨线程共享的「UI 状态」必须显式声明可见性；凡是靠布尔标记过滤跨线程事件，都要能说清「读取发生在事件产生之后、写入发生在合法来源出现之前」，说不清就收窄判据（如再加 `!sending`）把不可证的时间窗关掉。

## HB-071 实时工具段收尾后，迟到更新回不到屏幕（行内一直停在 Running）

- **类型**：展示模型与视图节点缺登记（实时节点走了旁路渲染，没进 `toolGroups` 映射）。
- **现象**：一个工具行（尤其是子代理 / 长命令）在正文之后才到达终态；底部状态已经落 Ready，行内却还是 Running、流光不停，直到下一次整表重建（切会话 / 重开页签）才恢复。
- **排查过程**：一次性 JUnit 探针在 JavaFX 线程按真实顺序驱动 `updateToolSegment(RUNNING)` → `endToolSegment()` → `updateToolMessage(settled, COMPLETED)`，输出 `PROBE3 updateToolMessage=false`。顺读代码确认：`ConversationView.toolGroups` 只在 `renderMessage()` 里登记（历史 / 整表重建路径）；实时段由 `updateToolSegment()` 直接 `appendThread(new ToolGroupView())`，从不登记；`SessionController.closeToolSegment()` 事后才创建 `ChatMessage`，也没有任何绑定动作。于是 `refreshToolSegment()` 调 `updateToolMessage()` 时按 `null` 节点返回 `false`，更新被静默丢弃（只改了 `items` 里的模型）。
- **根因**：同一类工具行有两条渲染路径（整表渲染 / 实时增量），只有前者建立了「消息 → 节点」映射；收尾时没有把实时节点补登记，迟到更新便无处可写。返回 `false` 的设计本意是「没有节点就忽略、不重建整表」，正好把这个缺口吞成静默失败。
- **解法**：① `ConversationView` 新增 `bindToolSegment(ChatMessage)`，把当前实时段节点登记到 `toolGroups`（回放批处理 / 无段时安全跳过）；② `SessionController.closeToolSegment()` 重排为「构造消息 → `bindToolSegment` → `endToolSegment()` → 按 `toolSegmentIndex` 插回 `items`」，保证绑定的是收尾前那个节点；③ 顺带修四处同源的视图状态复位缺口：`endStreaming()` 清掉 `streamingBlocks`（删掉空 `if`，块表必须随正文一起清）、`showEmpty()` / `leaveEmptyState()` / `setContent()` 补 `questionNode = null`、`setContent()` 补 `toolGroups.clear()`，避免旧指针指向已摘下的节点；④ `resolveApproval` / `resolveQuestion` 收尾时若另一类请求仍在等用户，保留其等待态（`WAITING_QUESTION` / `WAITING`），不再无条件写 RUNNING / IDLE。
- **验证**：`ConversationToolSegmentTest.realtimeToolSegmentAcceptsLateUpdate` 断言「实时段 → bind → endToolSegment 之后 `updateToolMessage` 返回 true」；定向 `MarkdownParserTest,ConversationToolSegmentTest`（16 项）与 `ConversationHistoryReplayTest,ConversationActivityTest,ToolGroupMotionTest,SessionChromeStatusTest`（28 项）全通过。真机子代理收尾待用户确认。
- **教训**：只要同一类内容有「整表渲染」和「实时增量」两条路径，就必须在收尾处把两种路径的模型与节点对齐；`update*` 返回 `false` 这类「找不到就忽略」的约定要配一条回归测试，否则缺口永远静默。缓存指针（节点 / 块表 / 映射）在空态与整表替换时都要显式清，不能指望后续路径兜底。

## HB-072 无序列表项的缩进续行被拆成独立段落

- **类型**：解析判据用错维度（拿有序序号当「可续写」判据）。
- **现象**：Agent 输出的多行列表项（缩进续行）在会话里变成「列表项 + 紧随其后的普通段落」，缩进被 `strip()` 吃掉，看起来像列表被打断。
- **排查过程**：探针 `MarkdownParser.parse("- item one\n  continued line")` 得到 `[ListItem("item one"), Paragraph("continued line")]`；读代码发现续行合并条件写的是 `orderedCounter > 0`——只有有序列表才会把 `orderedCounter` 置真，无序列表项永远是 0，于是续行落进段落缓冲。
- **根因**：把「上一块是可续写的列表项」这件事编码成了一个只对有序列表成立的数值状态，漏掉了无序列表。
- **解法**：`parse()` 用 `boolean listContinuation` 取代 `orderedCounter`：围栏 / 空行 / 标题都置 false，无序与有序列表项行都置 true；续行条件改为 `last instanceof MarkdownBlock.ListItem item && listContinuation`。空行仍然打断续写，段落后文本不会被粘进上一项。
- **验证**：`MarkdownParserTest.unorderedListContinuationJoinsItem`（并入上一项）与 `blankLineEndsListContinuation`（空行后的文本另起段落）锁定两个方向；`MarkdownParserTest` 13 项全通过。
- **教训**：状态变量要按「语义」命名和取值（能不能续写），不要借用另一个维度的数值（第几个有序项）顺便表达；语义化的判据更难写错，也更容易被测试表达。

## HB-073 围栏代码块首行为空行时被吞掉

- **类型**：用长度代替位置做「首行」判据。
- **现象**：以空行开头的代码块（脚本、diff、YAML 常见）渲染后首行空行消失，代码整体上移一行。
- **排查过程**：探针 `MarkdownParser.parse("```\n\nx\n```")` 得到 `code = "x"`，期望 `"\nx"`；`readFence()` 用 `code.length() > 0` 判断「不是首行才补换行」，首行为空行时 `append` 之后长度仍是 0，第二行就不会补 `\n`。
- **根因**：把「已经写过一行」编码成「缓冲区非空」，空行让长度判据失效。
- **解法**：`readFence()` 改用 `boolean firstLine` 显式记录位置，`if (!firstLine) code.append('\n')` 后再 `firstLine = false`；首行为空行也原样保留。
- **验证**：`MarkdownParserTest.fencedBlockKeepsLeadingBlankLine` 断言 `code() == "\nx"`；同文件 13 项全通过。
- **教训**：判断「第几行 / 是否首项」只能用位置计数，不能用累积内容的长度——空行、空元素都会让长度判据失真。

## HB-070 列表圆点与正文不在同一基线上（Label 触发符号字体回退）

- **类型**：字体回退导致基线 / 行盒不一致 + CSS 属性用错对象。
- **现象**：会话列表项前的 `•` 看起来和后面的文字不在同一基线上，位置偏高 / 偏低一档。
- **排查过程**：离屏探针量得 `Label` 里的 `•` 行高 19、基线 15，正文 `TextFlow` 里的 span 行高 17.78、基线 14.21875；两者都从行顶开始布局，基线实际相差约 0.78px，圆点字形像素 34..37、文字 28..41（圆点中心比文字中心低约 1px）。单独量字形：`Text("•")` 用 System 14 得到 19 / 15，`Text("·")` 与 `Text("X")` 得到 17.78 / 14.21875，说明 `•` 触发了符号字体回退；但把 `•` 放进 `TextFlow` 后，该 span 的行高 / 基线变成 17.78 / 14.21875，与正文一致。
- **根因**：`FMessageBody.listItem` 用 `Label` 承载圆点，`Label` 的 `LabeledText` 对 `•` 用了回退字体；浏览器里的列表 marker 由正文文本布局统一对齐基线，Label 方案没有这个保证。
- **解法**：`FMessageBody.listItem` 改为每个标记单独一个 `TextFlow` 承载 `Text`（保留原 8px gap 与左缩进 20），标记 `Text` 与 `TextFlow` 都挂 `f-selection-ignore`，不参与选区 / 复制；`components.css` 的 `.f-message-bullet-mark` 改写 `-fx-fill`（`Text` 不认 `Label` 的 `-fx-text-fill`），否则圆点会变成不可见的默认色。
- **验证**：新增 `FMessageBodyListTest`（基线与顶部对齐断言、圆点不进选区）；离屏 `target/smoke/bullet-align.png` 放大后圆点像素 33..36、文字 28..41，中心同为 34.5；定向 12 类测试全部通过。
- **教训**：符号 / emoji 字形可能被 JavaFX 回退到另一套字体，行盒和基线与正文不同；需要同基线时让文本布局统一排版（放进 `TextFlow`），不要用独立 `Label`。另外 `Label` 的 `-fx-text-fill` 对纯 `Text` 无效，必须写 `-fx-fill`。

## HB-069 短行选中后文字在蓝底里偏上（行内代码撑高 TextFlow 行盒）

- **类型**：文本布局行盒与高亮几何不同步（字体下降差异）。
- **现象**：用户指出少量文字的列表项被选中后，文字贴着蓝底上缘，下方留白明显，看着没有垂直居中；长段落 / 纯文本行没有这个问题。
- **排查过程**：先用离屏探针复现：同一段 14px 正文，纯文本行盒 17.78px，截图量得字形像素 28..41、蓝底 26..43（上下各 2px，居中）；把行首换成 `` `9b7ed7a` `` 行内代码后，`TextFlow.getRangeShape` 返回的行盒变成 19.92px，基线仍是 14.22，字形仍是 28..41，蓝底变成 26..45（上 2px、下 4px）。单独量字体：正文 System 14 单行高 17.78 / 基线 14.22，Consolas 12.5 单行高 12.5 / 基线 9.28；`TextFlow` 取整行所有 span 的最大上升 + 最大下降，行内代码所在行的下降被撑到约 5.7，比正文的 3.56 多 2.14。
- **根因**：选区高亮直接照抄 `rangeShape` 的整行行盒。行盒是布局产物（必须由最深下降字体决定，行高不能变），但用它当视觉蓝底边界时，正文文字看起来就偏上——这是高亮几何问题，不是内容排版问题。
- **解法**：`FTextSelection` 收集每个 `TextFlow` 时取字号最大的 span 字体作为参考，用一次性 `Text("Xg")` 探针量出该字体单行高度并缓存；绘制高亮时把直线子路径按参考行高从左上角截平（`clampBand` / `appendClamped`），曲线 / 弧线原样保留。高亮层仍画在文字下方，不改文字填充、字号与内容行高。
- **验证**：新增 `FTextSelectionTest.inlineCodeKeepsHighlightCenteredOnBodyText` 断言高亮高度等于正文字体单行高度（17.78，修复前为 19.92）；离屏 `target/smoke/selection-align.png` 放大后确认整行选中时文字上下蓝底各约 2px；定向 `FTextSelectionTest` 等 11 类测试全部通过。
- **教训**：`TextFlow` 的行盒是「排版需要的高度」，不一定等于「视觉上该高亮的区域」；行内混排字体（等宽代码、深下降字形）会撑高整行，做覆盖层时必须区分这两者，不要直接拿布局盒当装饰盒。

## HB-068 Git 操作期间整窗被禁用 / 失败弹窗铺 dim，用户感觉有遮罩

- **类型**：全局 `setDisable` 副作用 + 模态弹窗遮罩。
- **现象**：fetch / pull / merge 执行时整个工作台灰掉、不可交互，失败时又弹带 dim 的对话框。
- **排查过程**：`Workbench.performGitSync` 在操作开始 `setDisable(true)`、结束 `setDisable(false)`；`Workbench extends StackPane`，JavaFX 的 `disabled` 会向整棵子树传播，标题栏、两个面板、页签、状态栏一起失效。失败提示 `showGitSyncDialog` 用 `dialog.show(overlay)`，`FxDialog` 给 overlay 加 `f-dialog-dim`。
- **根因**：把「防止重复触发」实现成了「禁用整个界面」，把「失败提示」实现成了带遮罩的模态框。
- **解法**：改为只挡重复触发的 `gitSyncRunning` 标志；Git 面板内联提交信息输入框与错误行，失败就地显示（`gitPanel.showSyncError`），执行期只禁用 Commit 按钮；去掉 `setDisable` 与 `FxDialog.show(overlay)` 路径。
- **验证**：`WorkbenchGitChromeTest.gitOperationShowsInlineErrorWithoutMask` 断言工作台未禁用、无 `.f-dialog-dim` 节点、错误行可见；定向 36 项通过。真机交互待用户确认。
- **教训**：去重闸门不要绑定整窗 `disable`；JavaFX 的 disabled 是子树传播，面板级 busy 只能用局部控件表达。错误提示优先就地行内，不为单次操作铺模态遮罩。

## HB-067 恢复会话时列表显示 Running，且恢复完成后仍卡在 Running

- **类型**：状态模型缺位（无 Connecting）+ Started 清空会话 id 导致就地同步断链。
- **现象**：从列表双击恢复历史会话，列表行立即显示 `Running`；回放结束后即使没有 Agent 在运行，行仍然停在 `Running`。
- **排查过程**：`SessionController.restore` 用 `setState(RUNNING)` 表示「恢复连接中」，`Workbench.stateOf()` 原样返回 pane 状态，列表自然写 Running；细粒度的 `AgentActivity.CONNECTING` 只作用于会话头 / 底部活动行，列表看不到。结束时 `finishRestoreView` / `finishLocalRestoreUi` 确实把 pane 置成 IDLE 并触发 `onSessionMetaChanged`，但链路上 `AcpSessionService.runRestore` 的 `ensureClient()` 在 `session/load` 回填 `sessionId` **之前**就发 `Started`，`SessionController.onEvent(Started)` 用空 id 调 `pane.setSessionId("")`，`onSessionIdChanged` 随即摘掉 `sessionTabBySession` 映射；`queueSessionRowSync` 要求 pane id 非空、`flushSessionRowSync` 要求映射存在，最终 IDLE 的同步被丢弃，行停在恢复开始时写下的状态。
- **根因**：把「连接中」错误地映射成「运行中」；且恢复期瞬态的空 Started 会破坏列表同步依赖的 id → 页签映射。
- **解法**：① `WorkbenchModel.SessionState` 新增 `CONNECTING`（文案 `ui.session.connecting=Connecting`，复用等待态黄色样式），`SessionPane` 的 composer / 状态点 / 占位 / 芯片门禁同步处理；② `SessionController.restore` 改用 `CONNECTING`，`Workbench.stateOf` 对「回放中但状态 RUNNING」防御性映射为 CONNECTING；③ `onEvent(Started)` 仅在 id 非空时改 pane id，恢复期空 id 不清空，保持页签映射与最终 IDLE 同步链路。
- **验证**：`SessionRestoreStateTest.restoreKeepsConnectingAndSessionIdThroughBlankStarted` + `WorkbenchSessionSyncTest.connectingRowUsesConnectingLabelAndWaitStyle`；定向 34 项、`check-i18n.ps1` 通过。真机恢复待用户确认。
- **教训**：协议握手事件可能早于会话 id 回填，恢复路径不能把「还没拿到 id」当成「清空 id」；列表状态必须与会话头状态使用同一套语义枚举，不能让细粒度活动状态只存在于视图层。

## HB-066 协议回合先结束，子代理仍在跑时会话却显示 Ready

- **类型**：状态机把「协议回合结束」当成「所有工作结束」/ 活跃工具判定过窄。
- **现象**：子代理 `task` 还没完成，会话已显示 Ready / Idle（列表状态文字与会话头状态点变灰），用户以为任务结束。
- **排查过程**：`AcpSessionService.runPrompt` 在 `client.prompt` 返回后即发 `Completed`；`SessionController.finish()` 无条件 `setAgentActivity(READY)` + `setState(IDLE)`，完全不查 `toolCalls`。`syncActivity()` 只认 `ToolState.RUNNING`，忽略 `QUEUED` / `WAITING_APPROVAL`（子代理常以这两种状态长期驻留），且从不把会话状态提回 RUNNING。迟到的 `in_progress` 更新最多让底部短语回来，`pane.state()` 仍是 IDLE，会话列表继续显示就绪。
- **根因**：结束条件只看协议回合，不看工具真实状态；`ToolState.isActive()` 已存在却没被使用。
- **解法**：`SessionController` 新增 `pendingTerminal` / `stoppedAfterTerminal`；`hasActiveTool()` 用 `ToolState.isActive()` 扫描全部调用；`finish()` 若仍有活跃工具且非用户取消则保持 Running 并等最后终态；`onToolUpdated` 对迟到的活跃更新重新进入「等收尾」、终态到达后 `settlePendingTerminal()` 落 Ready；`syncActivity()` 把活跃工具（含 QUEUED）映射到 RUNNING_TOOL 并先把状态切到 RUNNING；审批 / 提问解除、发送 / 切 Agent / 切工作区均按 `pendingTerminal` 拦截；显式 Stop 立即落 Ready 并屏蔽迟到更新。
- **验证**：新增 `SessionSubagentStatusTest` 2 项（回合结束但子代理在跑→保持 Running / 迟到 pending 更新→提回 Running，终态→Idle）；定向 `SessionSubagentStatusTest,SessionActivityPhaseTest,SessionToolMergeTest,SessionRestoreStateTest,ConversationActivityTest,WorkbenchSessionSyncTest` 通过。真机 OpenCode 子代理场景待用户确认。
- **教训**：协议终态 ≠ 工作终态；凡有嵌套 / 子任务的工具，UI 结束判定必须来自工具真实状态，且「活跃」要包含排队与等待态，不能只看 `RUNNING`。

## HB-065 会话列表顺序被首次加载冻结，后续对话「次序不动」

- **类型**：UI 状态缓存冻结真源 / 数据顺序与写入时机错位（2026-11-12 的顺序决策在 49d5ec1 就地同步后暴露）。
- **现象**：用户在同一会话继续对话后，会话列表行内容会更新，但顺序长时间不动；只有偶尔才置顶。
- **排查过程**：`Workbench.applySessionRecords` 的 `sessionOrder` 只在首次加载时用 `loaded.keySet()` 初始化，之后仅 `removeIf` 删除、`append` 新 id、以及单条 `promoteId → 0`；从不按 `SessionRecord.updatedAt` 重排，尽管 `SessionIndex.load()` 已按时间倒序返回。后续回合因 `AcpSessionService.ensureClient()` 复用已连接客户端而不发 `Started`，只在回合结束时 `finish()` 上报一次活动；回合期间 49d5ec1 的 `flushSessionRowSync` 只就地改行、不重排，且读的是只在全量刷新时才更新的 `sessionRecords` 缓存。于是时间已写进 `sessions.json`，UI 顺序却停在旧位置。
- **根因**：显示顺序保存在冻结的 `sessionOrder` 里，而不是每次从记录数据推导；活动上报又集中在回合结束，长时间回合里看不到变化。
- **解法**：① `Workbench.applySessionRecords` 改为用新的 `orderSessionIds(records, promoteId)` 从 `updatedAt` 倒序重建顺序，`promoteId` 只作同时间戳兜底；② `onSessionActivity` 把 `SessionIndex.record` 返回的记录先写进 `sessionRecords`，就地同步立刻拿到最新标题 / Agent / 时间（HB-064 的「真源取记录」不变）；③ `SessionController.send` 在设置 `lastPrompt` 后立即 `emitActivity`，让后续回合在开始时就写时间并置顶（新会话 id 未拿到时安全跳过）；④ `fail()` 捕获 `wasRestoring`，恢复失败不写索引 / 不置顶，保持历史回放语义。
- **验证**：新增 `WorkbenchSessionOrderTest` 3 项（乱序输入按时间排 / 旧会话再次对话移到最前 / 同时间戳 promote 且无效 id 忽略）；定向 `WorkbenchSessionOrderTest,WorkbenchSessionSyncTest,WorkbenchSessionSelectionTest,SessionRestoreStateTest,SessionIndexTest` 22 项通过。真机「长会话回合中即时置顶」待用户重启确认。
- **教训**：任何「缓存顺序」都必须能从真源重建；协议驱动的视图（页签 / 芯片）只能读，不能反向决定列表顺序或索引内容。活动上报时机决定了用户感知的「实时性」，只在回合结束写会让长回合看起来没反应。

## HB-064 从列表恢复会话把 session 行的 Agent 改成默认 codex

- **类型**：UI 就地同步读错真源 / 恢复期瞬态状态外泄（commit `49d5ec1` 引入）。
- **现象**：用户从左侧会话列表双击打开历史会话，恢复过程中该行的 Agent 被改成默认 `codex`；原来的 Agent 只在下一次真实回合写索引后才回来。
- **排查过程**：`49d5ec1` 新增就地同步链：`SessionPane.setOnSessionMetaChanged` → `Workbench.queueSessionRowSync` → `flushSessionRowSync` → `SessionsPanelView.update`。同步链在 `Workbench.java:2426` 取 `pane.agentName()`，但 `wireSessionPane` 在开页签时先把芯片设成 `currentAgentName()`（默认 codex），恢复期间 `AcpSessionService.ensureClient()` 在客户端已预加载时直接 return、不发 `Started`，于是芯片一直停在 codex；`SessionController.restore` 进入 RUNNING 触发同步，把 codex 写进行。同一瞬态值还会经 `fail()` → `emitActivity` → `SessionIndex.record` → `SessionRecord.touched` 落进 `sessions.json`，刷新列表后错误固化。
- **根因**：列表行与索引的真源应是 `SessionRecord.agent()`，不是页签的瞬态 `agentName()`；页签在恢复 / 预加载期间尚未同步到会话的真实 Agent，就地同步把它当成真值写回。
- **解法**：① `flushSessionRowSync` 标题与 agent 都取 `sessionRecords` 里的记录，只从页签取实时状态；真正的 Agent 切换仍由 `Started` 回写索引、再由 `refreshSessionList` 用记录刷新，不会丢。② `SessionController.restore` 增加第三个参数（记录里的 Agent 显示名），进入 RUNNING 前先把芯片切到它并记入 `restoredAgentName`；`Started` 在该字段非空时不覆盖芯片，用户主动换 Agent / 发新提示词时清空，恢复默认行为。
- **验证**：`SessionRestoreStateTest.restoreKeepsRecordedAgentAgainstDefaultStarted` 钉住“恢复期默认 Started 不改芯片”；定向 `LucideIconTest,QuestionViewTest,SessionRestoreStateTest,WorkbenchSessionSyncTest` 通过。真机恢复多 Agent 会话待用户重启确认（列表行、芯片、sessions.json 三处都保留原 Agent）。
- **教训**：就地同步只能从「产生的真源」取值；页签是协议驱动的瞬态视图，恢复 / 预加载 / 配置重载时会短暂停在默认值，任何反向写列表或持久化的路径都必须以索引记录为准。

## HB-063 CodeBuddy 延迟加载把 `AskUserQuestion` 包成 `DeferExecuteTool`，answers 仍被丢弃

- **类型**：厂商工具注册 / 交互工具包装（HB-062 之后的第二层根因）。
- **现象**：HB-062 的顺序修复生效后，真机日志出现 `activeInterruption=yes`，但 `handleResolveInterruption: approving toolName=DeferExecuteTool`，没有 `forwarding Ask answers keys=`，`doneAsk` 未触发；工具 7ms 执行完，模型当作已处理继续，答案仍丢失。
- **排查过程**：CodeBuddy 日志显示 `handleToolApproval: toolName=DeferExecuteTool, effectiveToolName=AskUserQuestion`。读 `codebuddy-headless.js` 的 `handleResolveInterruption`：`if ("AskUserQuestion" === em && ed) { doneAsk(eu, ef) }`，其中 `em = eA.rawItem.name`。因为交互工具被延迟加载（`DeferExecuteTool` 包装），`em` 是 `DeferExecuteTool`，条件不成立，answers 被静默丢弃；`interruptionService.approve` 只解除了权限阻塞。`isGlobalDeferLoadingEnabled()` 优先读 `process.env.CODEBUDDY_DEFER_TOOL_LOADING`，其次读 settings `deferToolLoading`，默认 true。
- **根因**：客户端无法改变 CodeBuddy 对 answers 的路由（它只认 `rawItem.name`，不看 `effectiveToolName`），但 FableCode 负责启动 Agent、控制环境变量。只要 defer 开着，无论先发后发 answers 都送不进去。
- **解法**：`AcpClient.environmentFor(profile)` 在启动 CodeBuddy 时默认注入 `CODEBUDDY_DEFER_TOOL_LOADING=false`（用户 profile.env 可显式覆盖），让 `AskUserQuestion` 以本名直接调用，使 `em === "AskUserQuestion"`、`doneAsk(answers)` 生效。保留 HB-062 的「先 resolveInterruption 再 permission」顺序。
- **验证**：新增 `AcpLaunchEnvironmentTest` 3 项（默认注入 / 用户值优先 / 其它 Agent 不受影响）+ `CodeBuddyQuestionFlowTest` 2 项 + 全量 356 项通过。真机待重启后确认日志出现 `approving toolName=AskUserQuestion` 与 `forwarding Ask answers keys=`。
- **教训**：工具链路问题要同时看「外层包装名」和「effective tool name」；客户端能控制的只有启动配置与调用顺序，厂商侧按名字硬路由的缺陷只能通过关闭包装绕过，必要时向厂商提 issue。

## HB-062 CodeBuddy `AskUserQuestion`：先回 permission 再发 answers，答案被丢弃

- **类型**：多 Agent 协议时序 / 厂商扩展方法（同类：HB-061 同一轮 question 工具缺陷）。
- **现象**：CodeBuddy 会话里 question UI 正常呈现、用户点选后 FableCode 日志显示 `request_sent _codebuddy.ai/resolveInterruption` + `response_matched success=true`，但 Agent 最终没有收到答案，仍按「提问跳过」继续。
- **排查过程**：先确认 UI 识别问题（见同日记录：`DeferExecuteTool` 包装下真名在 `rawInput.toolName`、questions 在 `rawInput.params.questions`），修好后 UI 正常。再看 CodeBuddy 自身日志 `~/.codebuddy/logs/2026-11-25/FableCode__*.log`：权限 allow 在 10:18:54.932 到达并 `[dequeue] ... clearing interruptionSubject`，我们的 resolveInterruption 在 10:18:54.943 才到达，于是 `[ACP Agent] handleResolveInterruption: session found, activeInterruption=no` → `No active interruption to resolve`，answers 被丢弃。读 `codebuddy-headless.js` 的 `handleResolveInterruption` 源码确认：它在命中活动 interruption 后自己调用 `askService.doneAsk(answers)` 再 `interruptionService.approve(...)`，即**扩展方法本身承担了批准权限的职责**。
- **根因**：按静态分析写了「先回 permission allow 解阻塞，再发 resolveInterruption」，实测顺序正好相反——permission 先回会让 CodeBuddy 立即清空 interruption，随后到达的 answers 失去承载对象。JSON-RPC 层的 `success=true` 只是「方法调用无错」，不代表答案被消费（`resolved:false` 藏在 result 体里）。
- **解法**：`AcpClient.resolvePermission()` 改为**先**发 `resolveInterruption`（带 answers），**再** `respondPermission`；`CodeBuddyQuestionFlowTest` 两条用例断言顺序同步反转；测试管道改为每个测试一个固定 reader 线程，避免 `PipedInputStream` 的「Read end dead」。
- **验证**：`CodeBuddyQuestionFlowTest` 2 项 + 全量 353 项通过（排除 live）；真机 CodeBuddy 会话期望在 10:xx 后出现 `[ACP Agent] handleResolveInterruption: forwarding Ask answers keys=...` 与 `doneAsk`，Agent 据此继续。
- **教训**：厂商私有 extMethod 的「返回成功」不等于语义生效，必须读对端日志/result 体确认；静态推断的调用顺序要用对端源码 + 真实日志双重验证，尤其是「谁负责清状态」这类时序。

## HB-061 表单提问能力声明成 `elicitation.form=true`：SDK 要求对象 `{}`，布尔被吞成未声明

- **类型**：协议能力协商 / ACP SDK 类型形状（同类：HB-059 同一轮 question 工具缺陷）。
- **现象**：FableCode 已在 `initialize` 声明 `elicitation.form=true`，但真实 OpenCode v2.3.2 对 `question` 工具的每次调用都立刻返回 `The question couldn't be shown to the user in this client...`，ACP 日志里零 `incoming_request`，`QuestionView` 完全没有机会显示。
- **排查过程**：先在应用日志里确认 `initialize` 确实发出 `clientCapabilities={elicitation={form=true}}`；再核对 OpenCode v2.3.2 的 `packages/cli/src/acp/elicitation.ts`：`requestedSchema()` 在第一条 `if (!capabilities.formElicitation) return undefined` 处放弃，随后 `cancelUnshown()` 回传上面那句 message（message 只在 `form.metadata.kind==="question"` 时附加，反证表单来源正确）。逐条排除其余条件（kind、凭据正则、`representable`）后，把 `@agentclientprotocol/sdk@1.6.0` 的 `zClientCapabilities` 单独跑了一遍：`{"elicitation":{"form":true}}` 解析成 `{"elicitation":{}}`，`{"elicitation":{"form":{}}}` 才解析成 `{"elicitation":{"form":{}}}`。查 schema 原文：`ElicitationCapabilities.form` 的类型是 `ElicitationFormCapabilities` **对象**，注释明写「Supplying `{}` explicitly advertises form support」；生成的 zod 是 `defaultOnError(zElicitationFormCapabilities.nullish(), () => undefined)`，布尔 `true` 解析失败被 catch 成 `undefined`，OpenCode 的 `formElicitation = elicitation?.form !== undefined && !== null` 自然为 false。
- **根因**：把 OpenCode 文档里简写的 `elicitation.form` 当成了布尔开关，而 ACP SDK 1.6.0 的 `ClientCapabilities.elicitation.form` 是对象类型，声明支持要传空对象 `{}`。布尔 `true` 在 Agent 端被反序列化为 `undefined`，等价于没声明，于是 `requestedSchema()` 直接放弃表单，`elicitation/create` 从未发出。HB-059 里「客户端声明 `elicitation.form=true`」的记录本身就是错的，且当时只跑离屏 fixture，真实 Agent 从未触发，缺陷被掩盖。
- **解法**：`AcpClient.initialize()` 改为 `clientCapabilities.elicitation.form = Map.of()`（空对象）；`AcpQuestionFlowTest.advertisesFormElicitationCapability` 从 `asBoolean` 改成 `isObject()`；同步修正 DESIGN / UI_DESIGN / MEMORY / HANDOFF / TODO / DOC-REVISIONS 中「`elicitation.form=true`」的表述。
- **验证**：`AcpQuestionFlowTest` 7 项 + `AcpSessionServiceTest` 26 项通过；用 SDK 1.6.0 的 `zClientCapabilities.parse()` 实测两种输入，确认 `{}` → `formElicitation=true`、`true` → `false`。重新打包重启后真机端到端通过：触发 question → `incoming_request method=elicitation/create` → `question_prompt requestId=q-1 fields=1` → 用户点选 → `question_answer accepted=true` → OpenCode 收到答案继续回合（`acp-2026-11-24.log` 17:33:44 / 17:35:11）。`FABLECODE_LIVE_QUESTION` 自动测试仍受本地代理 `127.0.0.1:3425` 不可用影响未完成，但手工触发已证明链路可用。
- **教训**：能力协商字段的**类型形状**必须按 SDK 的 schema/类型定义核对，不能照文档简写猜；`defaultOnError` 会把类型错误静默吞成「未声明」，这种协商失败在客户端日志里完全看不出来，只能用对端真实报文或 SDK 解析器验证。协议测试断言要检查**对端实际解析结果**，不能只断言自己发出去的字段值。

## HB-060 自由文本提问的答案写到 `<key>_custom`：无选项字段根本没有派生键

- **类型**：协议 → UI 映射 / 表单提交键（同类：HB-059 同一轮的行内提问块缺陷）。
- **现象**：无选项的自由文本提问（例如让用户填一个名字）能输入、也显示 `Answered`，但 Agent 收不到答案；会话记录里只有 `name_custom`，没有 `name`。
- **排查过程**：HB-059 修完后逐个字段核对 `collectAnswer()`，发现自由文本字段走的是「自定义答案」分支。对照本机 `opencode.exe`（v2.3.2）的 `requestedSchema` 生成代码：`qs(e)` 为 `e.type==="multiselect" || e.options!==undefined`，只有 `qs(e)` 为真且 `e.custom` 时才生成 `ea()` 派生字段 `<key>_custom`；`{type:"string"}` 且没有 `options` 的普通字段只有 `key` 本身。现有测试只断言「输入后 Answer 解禁」，没有断言提交内容，因此漏过。
- **根因**：`FieldUi` 用同一个「有自定义文本」状态同时表示两种语义——选项字段的自定义答案（键 `<key>_custom`）与无选项字段的自由文本（键 `key`），`collectAnswer()` 一律写 `_custom`。
- **解法**：`collectAnswer()` 只在「有选项 + 有文本」时写 `<key>_custom`；无选项自由文本写 `key`；多选自由文本按单元素数组写 `key`。`answered()` 的文本计数逻辑不变。`hasCustomAnswer()` 更名 `hasText()`，避免再次混淆语义。
- **验证**：`QuestionViewTest` 增至 7 项，新增「自由文本回传到字段键（且不含 `_custom`）」「多选自定义答案追加」「可选多选仍校验 minItems」；`AcpQuestionFlowTest` 7 项；定向与全量 `mvn -o test`（340 项通过 / 4 项跳过）均通过。
- **教训**：UI 测试不能只断言控件状态（禁用 / 解禁），必须断言**提交出去的 JSON 键与值**；同一个布尔状态承载两种协议语义时，命名要能区分「自由文本」与「派生自定义键」。

## HB-059 行内提问块无法正确作答：根级 required 被按字段布尔解析 + Answer 只在构造时解禁

- **类型**：协议 → UI 映射 / 表单校验（同类：HB-050 旧响应覆盖通知、HB-046 伪类命中子树）。
- **现象**：`question` 工具的行内提问块能显示，但必填字段空着也能提交；多选 `minItems` 不生效。把 required 修正后又会暴露第二个问题：必填单选题选中选项后 Answer 仍然禁用，题目永远提交不了。另有自定义答案与已选选项二选一、会被静默丢弃。
- **排查过程**：本轮测试全绿，但真实 OpenCode 从未触发过 `elicitation/create`（`acp-2026-11-24.log` 无记录），只拍了离屏 fixture。直接读本机 `opencode.exe`（v2.3.2）里生成 `requestedSchema` 的代码才看到真实形状：`return {type:"object", properties:…, required: f.filter(E=>E.required).map(E=>E.key)}`——`required` 在**根节点**，是数组；`minItems` 由 `e.required ? Math.max(e.minItems??0,1) : e.minItems` 生成。FableCode 解析的是 `property.path("required").asBoolean(false)`，所以永远 false。现有 `AcpQuestionFlowTest` 的 schema 也写成每字段 `required:true`，把错误形状固化进了测试。Answer 侧用临时离屏探针复现：必填单选题初始 disabled，点击选项后 `answer.isDisabled()` 仍为 true——`answer.setDisable(!isComplete())` 只在 `foot()` 构造时执行一次，`FieldUi.refresh()` 只改选项样式。
- **根因**：①把 JSON Schema 的根级 `required` 数组当成了字段布尔；②表单控件的可用状态没有订阅字段变化，校验只做了一次；③自定义答案的收集逻辑写成 `if 选项非空 … else if 自定义非空`，而 ACP / OpenCode 的语义是两者同时回传、由 Agent 合并（单选 custom 覆盖，多选 custom 追加）。
- **解法**：`AcpSessionService.parseQuestionFields` 先读根节点 `required` 数组建集合，字段布尔值仅作兼容后备；`QuestionView` 持有 `answerButton`，每次选项切换 / 自定义输入都调 `refreshAnswer()` 重算；`answered()` 对多选按「已选数量 + 自定义算一项」对照 `max(1,minItems)`，单选取自定义或选中值；`collectAnswer()` 同时写入 `key` 与 `key_custom`（自由文本键的后续修正见 HB-060）。顺带把字段说明渲染为正文、选项说明挂 tooltip，`QuestionOption` 增加 `description`；提问排队数改由 `AcpClient.pendingQuestionCount` 统计。
- **验证**：新增 `QuestionViewTest` 7 项（必填单选 / 必填自由文本 / 自由文本回传到字段键 / 选项 + 自定义同时回传 / 多选自定义追加 / 多选 minItems / 可选多选 minItems）；`AcpQuestionFlowTest` 增至 7 项，改用根级 `required` 并覆盖旧布尔形态；相关定向测试 `AcpQuestionFlowTest,QuestionViewTest,AcpSessionServiceTest,SessionTranscriptStoreTest,ConversationActivityTest,ApprovalModelTest,I18nTest` 全部通过；全量 `mvn -o test` 340 项通过 / 4 项跳过。未做真实 OpenCode 的 question 端到端触发，也未做真窗口 / 浅色主题走查。
- **教训**：协议测试要拿**真实 Agent 的原始报文**当夹具，不能照着实现反推 schema；「构造时算一次」的校验在任何可交互表单里都是 bug；多来源答案（选项 + 自定义）要先确认下游的合并语义，再决定是覆盖还是追加。

## HB-058 静止的工具行被流光染色：布局监听绕过 active，停止时又只还原一个目标

- **类型**：视觉 / 动效状态（同类：HB-056 统一流光基色、HB-049 选择器特异性、HB-046 伪类命中子树）。
- **现象**：已完成 / 排队的工具活动行（`Ran grep …`）颜色发灰，名称不像主文字色；鼠标悬停时名称突然变成更亮的「着重色」，后面的参数与命令原文没有跟着变，移开鼠标也不恢复。
- **排查过程**：用临时探针在同一套样式表下打印三个 Label 的 `textFill`。**未激活过流光**的完成行，`fresh` 已经是 `linear-gradient(from -680px 0 to 0 0, 0xA1A2A4 …, 0xEEEEF0 …)`；强制 `:hover` 并触发一次 `applyCss` 后变回 `0xE6E7EA`（name）/ `0xA2A6B0`（argument）/ `0x71757F`（hint）。说明静止行在布局阶段就被写入了某一帧的渐变：名称落在光带暗端（比主文字色暗一档），悬停的样式重算把三个目标一起还原，视觉上只有名称「亮了」。继续追踪 `FTextShimmer`：HB-056 为「布局变化立刻重算光带」在 unified 模式给每个目标挂了 `layoutXProperty` 监听，监听里无条件调 `apply()`；`apply()` 不检查 `active`，只要记录到基色就写 `textFill`。工具行创建时是 `shimmer(false)`，但布局必然发生。第二个独立缺陷在停止路径：unified 只把共享基色来源的那个目标存进 `originals`（`unifiedBase()` 取到第一个就返回），`restoreOriginals()` 只还原这一个，其余目标永久停在最后一帧渐变上；探针 `stopped` 一项里 name 已回到纯色、argument / hint 仍是 gradient。
- **根因**：① 动效的布局监听把「重算坐标」当成了「重新染色」，没有用 `timeline` 运行状态做闸门；② 共享光带基色（一个颜色）被误当成每个目标的还原值（应为各目标自己的 CSS 文字色）。
- **解法**：`FTextShimmer` 的 `layoutX` 监听只在 `timeline.getStatus() == RUNNING` 时调 `apply()`；`apply()` 的 unified 分支在取 `unifiedBase()` 前先对每个**可见**目标 `baseOf(...)`，逐个记录各自 CSS 文字色（共享基色只用于 `unifiedStops` 的 Stop），`restoreOriginals()` 因此能逐目标还原。
- **验证**：`FTextShimmerTest` 新增两项——`inactiveUnifiedShimmerNeverTintsOnLayout`（未激活 + 二次布局后三个目标仍是 `Color`，name / argument 颜色不同；再置 `:hover` 并 `applyCss`，断言两者颜色不变，证明悬停只改底色）、`stoppingShimmerRestoresEveryTarget`（运行后 `setActive(false)`，两个目标各自回到原 CSS 色；旧实现 argument 仍是 gradient）；该类 6 项 / 0 失败。全量排除 `OpenCodeAcpLiveTest` 后 **304 项 / 0 失败 / 0 错误 / 0 跳过**。离屏图：展开工具组 `target/smoke/shimmer-fix-20261123/probe-groups-100/125/150.png`（完成行名称主文字色、参数次级、命令原文占位色）与标准场景 `after-running-100.png`；未做真窗口悬停复测，浅色主题未重拍。
- **教训**：以「状态」为单位的动效要在**所有**入口检查状态，布局 / 尺寸回调这类非动画入口最容易漏；「共享一个光带颜色」不等于「共享一个还原值」，`restore` 必须按目标记录。HB-056 解决了视觉一致性，却把染色入口从「动画帧」扩到了「布局」，回归正是从这里进来的。

## HB-057 短菜单也出现滚动条：ScrollPane 预量高度不传宽度，换行内容被按单行算

- **类型**：布局测量 / 滚动容器（同类：HB-042 ScrollPane 未声明水平内容偏向、HB-051 PopoverItem 描述提前换行）。
- **现象**：权限 / 模式浮层只有 `Build`、`Plan` 两条选项，却出现垂直滚动条；长模型列表在高度上限内滚动是预期的，短菜单不应滚动。
- **排查过程**：第一版把原因归为「卡片高度被强制成量测值 + 布局取整少 1px」，加了 0.5px 容差后仍能复现。打印实测值才看清：`content=105.0`、`viewport=75.0`、`body.prefHeight(-1)=75.0`——差 30px 正好是一行，不是取整。继续查：`FPopover` 用 `card.prefHeight(width)` 间接量高度，卡片里是 `ScrollPane`；`ScrollPane` 计算自身 pref 高度时向内容要 pref 高度**不传宽度**，模式脚注 `wrapText` 在无宽度约束下按单行 75px 计算，实际布局宽度下折成两行 105px。随后卡片被压到这个偏小的量测值，视口真实少 30px，`AS_NEEDED` 就正确显示了滚动条。
- **根因**：带换行内容的滚动容器不能用「无宽度 pref」间接量高度；`ScrollPane.prefHeight` 不会替内容补宽度。量测值与真实布局宽度脱节后，视口与内容高度不再相等。
- **解法**：`FPopover` 不再用 `card.prefHeight` 估高度，改为按真实内容宽度直接量 `body.prefHeight(内容宽)` 与 `header.prefHeight(内容宽)`，把边框 / 内边距 / 固定标题计入 chrome；显式设置滚动层的 `min / pref / max` 高度。短内容额外留 1px 余量，只有内容真正超过「窗口高度 60%」上限时才进入滚动。`showAt(...)` 共用同一套尺寸计算。
- **验证**：新增 `FPopoverOverflowTest.shortMenusDoNotShowScrollBars`（两条选项 + 自动换行脚注，断言内容高度 ≤ 视口高度）；`mode-picker` 离屏预览 `target/smoke/mode-picker.png` 确认无滚动条；`model-long-list` 仍按预期滚动并定位到已选模型；`fableui` 70 项 / 0 失败、`app` 290 项 / 0 失败。未做真窗口滚轮与高 DPI 走查。
- **教训**：`ScrollPane` 的 pref 高度不等于内容高度；带 `wrapText` 的内容必须在**目标宽度**下量。出现「只差一行 / 30px」时先量 `content` 与 `viewport` 两个值，别先怀疑取整。

## HB-056 统一流光仍是两条光带：坐标系统一了，基色没统一

- **类型**：视觉 / 动效推导（同类：HB-049 选择器特异性、HB-046 伪类命中子树）。
- **现象**：工具活动行运行中扫光时，「前面标签」（`Ran` / `Edit`）与「后面内容」（参数、路径）各亮各的，交界处明暗对不上，看起来是两道独立扫光；11-19 已做过 `FTextShimmer.unified(...)` 改造，用户复测仍不统一。
- **排查过程**：`unified` 分支只统一了渐变**坐标空间**（`localToScene` 起点差 → `offset`），每个目标仍各自调 `baseOf(target)` 取自己 CSS 解析出的文字色再算 `dimOf/peakOf`。查 CSS：`.f-status-row-name` 是 `-fx-fableui-text-primary`（暗主题 `#E6E7EA`），`.f-status-row-argument` 是 `-fx-fableui-text-secondary`（`#A2A6B0`），`.f-status-row-hint` 更低一档。两种基色的 `getBrightness()` 都在 0.5 以上，各自向黑 / 向白偏移 30%，于是同一位置上的两个目标永远差一档亮度。另查出行尾 `hint`（命令原文）压根没进 `unified(...)` 的参数列表。原测试 `unifiedGradientSharesOneCoordinateSpace` 只断言「渐变起点差 = 场景横坐标差」，即便基色不同也会通过——测试绿、视觉错。
- **根因**：①基色按目标独立采集，明暗基准不同；②跨度 `total` 用 `Math.max` 吃掉了**隐藏**目标（默认 `hint` `visible=false`）的宽度，光带被拉长；③`hint` 未纳入统一光带。
- **解法**：`FTextShimmer` 新增 `unifiedBase`（取第一个可见目标已解析的文字色，锁定后不再变）与 `unifiedStops(peak, dim)`；unified 分支所有目标共用同一组 Stop，起止由统一的 `band` 与各自 `offset` 决定；`band` 只累计到最后一个**可见**目标，不可见目标既不计跨度也不染色；`restoreOriginals()` 一并清空 `unifiedBase`；unified 模式额外监听 `layoutX`，布局变化立即重算（原实现要等下一帧进度回调）。`FStatusRow` 改为 `FTextShimmer.unified(name, argument, hint)`。
- **验证**：`FTextShimmerTest` 追加「两目标 Stop 完全相同 / 跨度相同 / 高光 = `peakOf(unifiedBasePaint())`」与新增 `hiddenTargetDoesNotStretchUnifiedBand`；离屏探针（900×120，`FStatusRow.of("Running command").argument(...).hint(...)`，手动 pump 40 帧）实测三个 Label 的 Stop 全为 `0x707070` / `0x242424`，跨度均 393，起点差 −118 / −110 与 `localToScene` 偏移吻合。全量排除 live 后 350 项 / 0 失败。未在浅色主题与真实高 DPI 下人工走查；浅色主题下统一基色取 `text-primary`，参数文字会比原先按 `text-secondary` 推导更亮一档，需人工确认可接受。

## HB-055 会话列表打不开另一个会话：越权的 busy 守卫 + 切工作区关掉全部页签

- **类型**：交互门禁 / 生命周期（同类：HB-052 恢复时序、HB-043 页签关闭）。
- **现象**：Agent 正在 working（或恢复历史中）时，双击左侧会话列表的任意一行都没有反应；若那一行属于另一个工作区，还会顺带把当前正在跑的回合弄没。
- **排查过程**：`Workbench.initPanels()` 的 `sessionsView.setOnOpen` 第一道门是 `sessionController.isBusy()`（`sending || restoring`），命中就 `tabBar.select(active); return;`——静默返回，无提示、无日志。`sessionController` 是**当前激活页签**的控制器，所以「别的页签在跑」并不阻塞，被拦的是「当前页在跑时打开任何会话」，与用户「多会话应当并行」的预期直接冲突。第二道门更隐蔽：目标记录 `record.cwd` 与当前 `projectRoot` 不同时先调 `switchWorkspace(cwd)`，而旧实现固定走 `tabBar.closeAll()` → 每个页签触发 `onTabCloseRequested` → `controller.close()`（`closed = true`、`service.close()`），所有在跑的回合与历史一并销毁；`switchWorkspace` 自身没有 busy 守卫。
- **根因**：①门禁条件过宽，把「当前页忙」当成「全局忙」；②`switchWorkspace` 用「关页签再开新页签」实现换目录，副作用是终止所有会话控制器。
- **解法**：新增 `Workbench.sameSession(controller, sessionId)`，`onOpen` 只在「当前页正忙 **且** 目标就是同一会话」时拦住（重复 restore 本来也会被 `SessionController.restore` 的 `sending || restoring` 静默忽略）；`switchWorkspace` 去掉 `closeAll()`，改为逐个 `SessionController.rebind(next)`——新增 `SessionController.rebind(Path)` 转调 `AcpSessionService.rebind(Path)`，后者把 `cwd`（由 `final` 改 `volatile`）换成新目录，不动连接、不动串行 worker，在跑的回合按旧目录收尾；只有 `sessionTabs` 为空时才补开一个空会话，`SessionController.close()` 的 javadoc 明确「只有页签真的关掉才调」。
- **验证**：新增 `WorkbenchWorkspaceSwitchTest.switchingWorkspaceKeepsSessionTabs`（切工作区后 `session` 页签仍在且保持选中，旧实现会被 `closeAll()` 关掉）；全量排除 live 后 350 项 / 0 失败。未在真实 Agent 上验证「切工作区时正在跑的回合真正跑完」，也未做双会话并行的人工走查。测试踩坑：`@TempDir` 回收时被工作区监听 / 后台线程占用会 `FileSystemException`，改为手工建目录 + `workbench.close()` 后再删。

## HB-054 恢复瞬间 Connecting 行错位 / 停转 + ACP 通知日志刷屏

- **类型**：渲染时序 / 状态展示 + 事件洪泛（同类：HB-052 恢复渲染、HB-053 抽屉洪泛）。
- **现象**：会话恢复卡顿修好后用户复测两点：① 恢复瞬间会话区 "Connecting…" 出现在消息列左上角而非消息流末尾，前面的 loader 圆圈不转；② 截图里 ACP 通道刷出上千条完全相同的 `notification_received method=session/update` 日志。
- **排查过程**：活动行的父节点与动画启停判断只认消息列 `thread`；而 `SessionController.restore` 旧顺序先 `setState(RUNNING)` 把活动行挂到尚未重建的消息列（此时还是空态左上角），随后 `beginHistoryReplay()` 冻结消息列（`managed/visible=false`）时活动行被摘下，动画因父节点不匹配而停转。通知侧：`session/load` 回放期间每条 `session/update` 都经 `AcpConnection` 写一条 INFO 日志（HB-053 已从消费端做了抽屉闸门，但源头仍逐条产生）。
- **根因**：① 恢复时状态切换早于消息列重建，活动行挂错宿主；② 活动行的冻结分支没有独立宿主，动画启停绑死 `thread` 父节点；③ 通知日志按条产生，没有按方法聚合，回放洪泛时刷满日志抽屉与磁盘。
- **解法**：`ConversationView` 新增 `activityOverlay` 视口底部浮层（`.fx-conversation-activity-overlay`，限宽 840 / 左右 padding 24，`Pos.BOTTOM_CENTER` + 底 margin 16），冻结条件统一为 `threadDetached || historyReplayBatch`，`setActivity` / `detachThread` / `attachThread` / `showActivityOverlay` 与动画启停都认浮层父节点，活动行不进滚动内容（不产生滚动条）。`SessionController.restore` 改为先 `setItems` + `beginHistoryReplay()` 再 `setState` / `setAgentActivity(CONNECTING)`。通知侧新增 `NotificationLogAggregator`（按方法 1 秒窗口聚合，单条保留原格式、多条输出 `count=N window_ms=M`，方法切换 / 响应到达 / 连接结束立即结算），`AcpConnection` 读线程 `handleNotification` 调 `record`、`handleResponse` 与 `readLoop` finally 调 `flush`，单线程无锁。
- **验证**：新增 `NotificationLogAggregatorTest` 5 项（重复折叠 / 单条原格式 / 窗口边界 / 方法切换结算 / 空闲新窗口）；全量排除 live 后 345 项 / 0 失败，相关类 `NotificationLogAggregatorTest` / `ConversationActivityTest` / `ConversationHistoryReplayTest` / `SessionRestoreStateTest` / `AcpConnectionTest` 全绿。代码与测试已在 `59baec2` / `45bea2a` 提交。未做真窗口里 Connecting 位置 / 旋转的人工走查，通知日志量下降未做定量对比。

## HB-053 恢复末尾再次卡死：抽屉日志 / stderr 逐条刷新（回放事件洪泛）

- **类型**：性能 / 事件洪泛（同类：HB-052 恢复渲染、HB-033 布局前 lookup）。
- **现象**：本地快照渲染很快、聊天内容已经可见之后，界面又卡住数秒，点不动其它按钮；时好时坏，与会话长度相关。上一轮已移除收尾的整表重建，用户复测仍能重现。
- **排查过程**：恢复期间 `session/load` 在后台回放，`AcpConnection` 对每条通知都写一条 `notification_received method=session/update` 日志。`LogSystem` 的监听器在日志线程上同步回调 `Workbench.onLogEvent`；旧实现为每条日志排一个 `Platform.runLater`，在 FX 线程建一行节点、裁到 200 行，再跑一次 `applyLogFilter()`（遍历 200 行、两次 `setVisible/setManaged`）和 `scrollToLogsEnd()`（两次布局）。实测会话 1457 条回放更新，即约 1500 次完整过滤 + 布局，全部落在"聊天已可见"之后——而 Logs 抽屉默认是收起的。同一路径上还有第二个洪泛源：Agent stderr 每来一行就 `Workbench.onAgentStderr` 建一个 Label，并 `scrollToTail` 对整个 Output 抽屉跑 `applyCss + layout`；抽屉收起时节点仍然照建，行数越多单次布局越贵。
- **根因**：抽屉 UI 与产生速率没有解耦：两个页签在收起时都仍逐条刷新，可见时也没有节流。节点创建与过滤 / 布局成本随回放条数线性放大，正好压在恢复收尾之后，表现成"先好后卡、时好时坏"。
- **解法**：`Workbench` 增加 `logUiVisible` / `outputUiVisible` 两个闸门（`logUiVisible` 由 FX 线程写、日志线程只读）。Logs 抽屉收起或不在该页签时 `onLogEvent` 直接返回，日志只进环形缓冲；打开时 `refreshLogRows()` 按环形缓冲整表重建一次（预览场景仍用 fixture，不重建）。抽屉可见时按 100ms 节流合并，队列只保留最新 200 条，一批日志只做一次过滤与滚动。Output 抽屉收起或未建节点时 stderr 只进 `pendingOutputLines`（上限 2000 行），打开时一次补齐并只滚动一次。`collapsedProperty` 与页签切换统一走 `syncDrawerUi()`。
- **验证**：新增 `WorkbenchLogStreamTest` 两条（抽屉收起时投递日志不排队、stderr 只进缓冲不建节点）；`WorkbenchLogFilterTest` / `WorkbenchLogLayoutTest` 确认打开抽屉仍按环形缓冲重建、预览 fixture 不被清空；全量排除 live 后 340 项（62 + 278）/ 0 失败；i18n 与 diff whitespace 检查通过。未显示真实窗口，真机复测仍待用户。

## HB-052 长历史恢复"滚动跳来跳去 + 后半段卡死"：批次布局二次方成本、焦点回滚与收尾重复重建

- **类型**：渲染 / 生命周期时序 / 焦点与滚动（同类：HB-033 布局前 lookup 0 命中、首批恢复卡顿）。
- **现象**：从会话列表恢复长会话时，①滚动条随历史渲染来回移动；②聊天内容已全部可见后界面仍卡住不动，像是 `session/load` 协商阶段卡死；③恢复完成后莫名进入 Working，Send 不可用。前两轮改为草稿优先 / 本地快照后，用户复测仍能稳定重现。
- **排查过程**：恢复链路分两段——本地快照渲染（`setItemsProgressive`）与后台 `session/load`。第一段逐批 `applyCss + layout` 整棵已挂消息树，成本随已挂节点数线性增长，整体接近二次方；第二段 `HistoryLoaded` 才结束恢复态，`finish()` 又对同一份模型做一次全量重建，正好落在"内容已可见"之后。探针 `target/smoke/ProgressiveRenderProbe.java` 量到单帧最大停顿：全量重建 687 / 417 ms。第二轮复测又发现两个独立问题：①`vvalueProperty` 监听器 + 异常栈证明恢复收尾后 `Scene.focusInitial` 把焦点交给消息列里第一个可聚焦节点，`ScrollPaneSkin.scrollBoundsIntoView` 随即把视口滚到顶部，`onScroll` 因此把 `following` 置 false；②服务端 `Started`（握手完成）晚于本地历史渲染返回，而旧的 `Started` 分支只看 `restoring`，于是把已结束恢复的会话设为 Thinking（"Working…"），并写了一条空提示词的会话活动。
- **根因**：①逐批追加并布局，同时每批修正 vvalue，产生可见滚动过程；②恢复 UI 的解除条件绑在 ACP `session/load`，且 `finish()` 在本地快照路径也会整表重建；③恢复回合的 `HistoryLoaded` 走 `finishRound` 提前清空 `activeRound`，恢复期间排队的提示词永远不会启动；④消息列重建后焦点节点被移除，`focusInitial` + `scrollBoundsIntoView` 把视口滚回顶部；⑤`Started` 只表示连接成功，不能等同于提示词回合开始。
- **解法**：`setItemsProgressive` 期间消息列 `managed=false + visible=false`（仍留在场景里，CSS 随脉冲分摊），活动行暂作宿主浮层；批次改由 `AnimationTimer` 每帧只处理一批并带行数预算（工具多的消息按实际行数计），全部挂好后一次性恢复布局并 `stickToBottomNow()`。`SessionController` 本地快照渲染完成即结束恢复态（不等 ACP），`HistoryLoaded` 只收尾连接、不再重建；恢复期间发送按 `Round.restore` 排队，`finishRound` 不提前释放恢复回合，由 `markWorkerDone` 启动。收尾时 `pane.focusInput()` 把焦点交给输入框，阻止 `focusInitial` 选中历史节点；`Started` 仅在 `sending` 为 true 时切 Thinking 并记录活动。
- **验证**：探针 233 条消息单帧最大停顿 417 → 约 110 ms（总渲染约 1.1 s），1500 条 1990 → 约 92 ms（总约 6.4 s），含 578 个工具行的混合场景约 111 ms；最终 `vvalue=1.0`，焦点交给输入框后不再回滚。新增 `ConversationHistoryReplayTest.progressiveRenderAttachesOnceAtBottom`、`SessionRestoreStateTest.lateStartedDoesNotEnterWorkingState`，`AcpSessionServiceTest` 新增恢复期间排队发送 / 恢复失败撤销排队两条。全量排除 live 后 338 项（62 + 276）/ 0 失败；i18n 与 diff whitespace 检查通过。未显示真实窗口，长会话真机走查仍待用户复测。

## HB-051 PopoverItem 描述提前换行：固定侧边扣宽与缺失水平内容偏向

- **类型**：布局与几何 / 测量契约。
- **现象**：Chat 模式浮层的描述远离右边框就换行；移除条目图标后仍如此。此前仅检查文字完整，漏查了文字列宽度；用户要求先修复换行，确认后再移除每项描述，通用底部说明应保留。
- **排查过程**：组件测试复现 240px 浮层中文字列实际 212px，但 Text.wrappingWidth 仅 164px；180px 浮层为 152px 对 120px。替换为自动换行 Label 后宽度正确，但未声明水平内容偏向时行高仍按未换行高度测量；补齐内容偏向后窄宽与动态内容均通过。
- **根因**：描述固定扣除 48px（假定图标 / 勾选 / 间距都存在），并设最小换行宽度 120px；这些值与实际 managed 子节点不符。Button 外壳未向父布局声明描述高度依赖宽度，不能仅替换文字节点。
- **解法**：保留 Button 动作 / 键盘 / 无障碍语义，内部使用 FFlex.row，文字列 grow / shrink，图标 / 快捷键 / 勾选不压缩且隐藏时不占位；可换行 Label 使用分配的列宽，PopoverItem.getContentBias() 在描述显示时返回 HORIZONTAL。graphic 可用宽度扣除实际 insets，不再手写 16 / 48 / 120。恢复模式浮层通用脚注，暂不删除每项描述。
- **验证**：PopoverItemDescriptionTest 覆盖无侧边内容、图标 / 勾选 / 快捷键动态出现与移除、180 / 240 / 336px 改宽、描述高度及行不重叠；原实现失败，修复后通过。全量排除 live 后 328 项（62 + 266）通过；三档缩放 Auto hover 图在 target/smoke/mode-wrap-20261119/after/，同批 before 图在相邻目录。未显示真实窗口。

## HB-050 输入器模式切换后回跳：Agent 的旧 RPC 快照覆盖配置通知

- **类型**：协议状态映射 / 异步时序。
- **现象**：输入框底部原四档与 OpenCode 实际模式无关；接入实际模式后，Build → Plan 可切换，但恢复 Build 的 RPC 响应仍显示 Plan。
- **排查过程**：先核对官方模式协议，替换本地 PermissionPolicy 映射；内存协议测试通过后用真实 OpenCode 建会话，不发送提示词，记录模式字段。发现新建声明 Build / Plan，切换响应与通知的 currentValue 可能不同；仅信任 RPC 响应的 live 断言失败。
- **根因**：旧实现只改客户端策略；接入 RPC 的第一版又让 worker 无条件应用响应。reader 可能已收到 config_option_update 并发布新模式，随后 worker 才取得锁，把响应中的旧值覆盖回去。
- **解法**：保存发请求前的模式状态引用；请求期间若通知已替换状态，就不再用响应覆盖。未收到更新时使用完整响应，后到通知继续同步。旧版 current_mode_update 同样优先于请求的乐观回填；UI 只呈现服务层确认值。
- **验证**：`AcpSessionServiceTest.modeNotificationWinsOverStaleConfigResponse` 固定通知先到 / 旧响应后到；模式解析与 JavaFX 菜单点击 / 禁用 / 失败回填测试通过；全量 326 项通过，真实 OpenCode Build → Plan → Build 通过。模式字段证据 `app/target/test-logs/acp-live/session-modes.json`；未发送模型提示词。

## 2026-11-12 · Run 参数被 cwd 相对化清空

- **类型**：协议语义映射 / 验证缺失。
- **现象**：连续 shell 工具行仅显示 Run，命令参数一直空白，已有 input 回退修复仍无效。
- **排查过程**：先怀疑 rawInput 别名/嵌套结构并增加兼容逻辑；没有真实证据，随后撤回。用真实 OpenCode `session/load` 回放截图会话，发现每条 shell 同时带 locations.path=项目根目录、rawInput.command=具体命令。
- **根因**：target 优先 location，根目录 cwd 非空而阻断 input 回退；最后 relativize(cwd) 产生空字符串。旧测试只覆盖无 location 的命令，未覆盖真实协议中 cwd 与 command 并存。
- **解法**：COMMAND 优先原始输入摘要并脱敏，不把命令当路径相对化或统一反斜杠；其它文件工具仍按路径规则处理。
- **验证**：解析与累计合并回归覆盖 cwd+command 和后续 completed 更新；全量 170 项、0 失败、4 跳过；离屏参数 Label 452px、可见，截图 target/smoke/command-target.png。新 prompt 验收被上游额度限制阻断。


> 只收「查了很久才定位」或「第一版修错了」的问题。日常小改动不写。
> 每条固定六段：**类型 → 现象 → 排查过程 → 根因 → 解法 → 验证**。
> 排查过程故意保留走错的路 —— 记住别人在哪踩空，比记住正确答案更有用。
>
> **原型类名对照（2026-11-06 起）**：本文历史条目中的 `.sb-btn` / `.act-btn` / `.win-btn` 等为按钮类名收敛前的
> 原型类名，现分别对应 `.btn-status` / `.btn-act` / `.btn-win`（统一基类 `.btn`，见 `docs/UI_DESIGN.md` §4.1）。
> 历史条目保留原名以维持排查过程可追溯，不逐条改写。
> 另：选中态类名已于 2026-11-06 统一为 `.on`，历史条目中的 `.active` / `.current` / `.sel` 均对应现 `.on`。

## 类型索引

| 类型 | 含义 | 编号 |
|---|---|---|
| **原生互操作** | JNA / Win32 / 窗口过程相关的坑 | HB-001、HB-002 |
| **窗口与合成** | 窗口显示时序、帧、系统绘制行为 | HB-003、HB-005 |
| **测量与取证** | 探针本身不可信导致误判 | HB-004、HB-006 |
| **样式与主题** | CSS 层叠、token、渲染约定 | HB-007、HB-009、HB-020、HB-021、HB-023、HB-026、HB-027、HB-029 |
| **布局与几何** | 对齐、尺寸计算、容器伸缩行为 | HB-015、HB-017、HB-018、HB-022、HB-025、HB-030、HB-031 |
| **API 语义** | 官方 API 的行为和名字字面意思不一致 | HB-008、HB-013、HB-016、HB-019、HB-024、HB-028 |
| **构建与环境** | 工具链、PATH、进程生命周期 | HB-010、HB-011、HB-012 |
| **迁移与升级** | 依赖升级带来的破坏性改名 | HB-014 |

| 编号 | 一句话 | 类型 |
|---|---|---|
| HB-001 | JNA 方法名大小写不对，报「找不到指定的程序」 | 原生互操作 |
| HB-002 | `FillRect` 属 user32，声明进 Gdi32 后静默失效 | 原生互操作 |
| HB-003 | 窗口映射瞬间露出系统白底（上游 JDK-8392595，等 jfx 27.0.2） | 窗口与合成 |
| HB-004 | 采样区域算错却「有数据」，白查一轮 | 测量与取证 |
| HB-005 | `FindWindowW` 找不到 `EXTENDED` 窗口 | 窗口与合成 |
| HB-006 | `Robot` 采样率达不到设计值 | 测量与取证 |
| HB-007 | JavaFX 伪类不计入 CSS 特异性 | 样式与主题 |
| HB-008 | `HeaderBar` 内容节点默认不可拖 | API 语义 |
| HB-009 | unicode 字形当图标渲染成豆腐块 | 样式与主题 |
| HB-010 | `mvn` 不在 PATH | 构建与环境 |
| HB-011 | 硬编码 Maven 仓库路径失效 | 构建与环境 |
| HB-012 | `Start-Process` 子进程随 shell 结束被回收 | 构建与环境 |
| HB-013 | `ObservableList.replaceRange` 不是单事件批量替换 | API 语义 |
| HB-014 | JavaFX 27 把 `HeaderBar` 的静态方法全改了签名 | 迁移与升级 |
| HB-015 | 图标不居中、1px 描边发虚（`layoutBounds` 不含变换） | 布局与几何 |
| HB-016 | 图标栈：官方 SVG 被拒、大 viewBox 撑爆布局、CSS 洗掉颜色 | API 语义 |
| HB-017 | 浮层宽度塌陷成 70px；弹窗短内容被拉成整屏高 | 布局与几何 |
| HB-018 | 标题栏拖不动：中间空槽位撑满整条，吃掉了拖动区 | 布局与几何 |
| HB-019 | 最大化按钮点了没反应、也没有 Snap 菜单 | API 语义 |
| HB-020 | `-fx-padding` 不接受 looked-up 值（其余尺寸属性接受） | 样式与主题 |
| HB-021 | 迁移时整包复制旧主题，配色全错且没有任何报错 | 样式与主题 |
| HB-022 | 活动栏指示条左右粗细不一致：border 吃掉内容宽度 + 子节点抢布局 | 布局与几何 |
| HB-023 | 多层 `-fx-background-color` 的层序与 CSS 直觉相反，自绘分割线被底色盖掉 | 样式与主题 |
| HB-024 | `<line>` 的 x1/y1/x2/y2 全部没解析：属性正则的字符类不吃数字 | API 语义 |
| HB-025 | 图标恒定偏左上 2px：把 Scale 挂在返回节点上（HB-015 复发） | 布局与几何 |
| HB-026 | 子节点不透明背景盖住父节点 border，标题栏底线在系统按钮处断掉 | 样式与主题 |
| HB-027 | 行内 `setStyle` 盖住样式表：按钮尺寸档把字号写死，CSS 改不动 | 样式与主题 |
| HB-028 | 还原组件只抄了配色：`.sb-btn` 少图标/少按钮/少 `.on` 态 | API 语义 |
| HB-029 | `:focused` 当成了「鼠标焦点」：点一下按钮就多出一圈焦点边框 | 样式与主题 |
| HB-030 | 状态栏按钮看着没居中：border 又吃掉 1px，20 居中到 23 里变成「上 3 下 1」 | 布局与几何 |
| HB-031 | 展开右栏时左栏/页签跟着跳：中央区 pref 被撑大，HBox 按比例抢所有子项 | 布局与几何 |
| HB-045 | 取消后重发污染旧回合：零超时 prompt 占用串行 worker | ACP 协议时序 |
| HB-046 | 祖先伪类 + 后代选择器命中子树，同一字段里的输入文字变黑 | 样式与主题 |

---

## HB-001 JNA 方法名大小写不对，报「找不到指定的程序」

**类型**：原生互操作

**现象**：自写的 JNA 接口调用 `GetWindowLongPtr` 时抛
`UnsatisfiedLinkError: Error looking up function 'getWindowLongPtrW': 找不到指定的程序`。
系统明明是 Windows 11，函数当然存在。同一次运行里 `GetWindowRect` 也报同样的错。

**排查过程**：

1. 第一反应是「函数名写错了」——去微软文档核对，`GetWindowLongPtrW` 确实存在，签名也对。
2. 怀疑 32/64 位问题（`GetWindowLongPtr` 在 32 位上是宏），于是同时声明了
   `GetWindowLongPtrW` 和 `GetWindowLongW` 两个方法，按指针宽度选。**仍然报错**。
3. 关键一步：打印接口里方法的**声明名**，发现我写的是首字母小写的
   `getWindowLongPtrW(Pointer, int)`，而 JNA 是**按接口方法名逐字比对**
   （走 `GetProcAddress`），不会帮你做首字母大写转换，也不认 Java 的命名习惯。
4. 改成 `GetWindowLongPtrW` 后，所有 Win32 调用一次通过。

**根因**：JNA 的 `Library` 映射是「方法名 = 导出名」的字符串匹配，不做任何大小写或
驼峰转换。Java 命名规范（方法首字母小写）和 Win32 导出名（首字母大写）天然冲突，
手写接口时极容易顺手写错。

**解法**：接口方法名一律与 Win32 导出名**逐字一致**（含大小写），并在接口注释里写明这条规矩。

**验证**：`GetWindowLongPtrW` / `GetWindowRect` / `GetClientRect` / `ClientToScreen` /
`SendMessageW` 五个调用全部返回正常值；窗口样式位能读出来（`GWL_STYLE=0x16cf0000`）。

**教训**：这条错误信息（「找不到指定的程序」）极具误导性 —— 它听起来像「系统没这个函数」，
实际是「名字对不上」。以后见到 `UnsatisfiedLinkError: Error looking up function`，
**先怀疑名字，再怀疑环境**。

---

## HB-002 `FillRect` 属 user32，声明错 DLL 后补丁静默失效

**类型**：原生互操作

**现象**：不是用户报的，是排查别的问题时开了原生追踪日志，发现每次重绘都刷一条
`UnsatisfiedLinkError`。对应功能是「用主题色擦除窗口背景」（防缩放时露白底），
而这条补丁**从写下那天起就没生效过**。

**排查过程**：

1. 现象上完全看不出来 —— 异常被 `catch` 住后只写了一行 DEBUG 日志，正常日志级别下不可见。
2. 疑虑来自另一个线索：明明拦了 `WM_ERASEBKGND`，为什么拖拽缩放时还会闪一下白底？
3. 开 `-Dfablecode.native.trace=true` 后才看到异常：`FillRect` 找不到。
4. 核对 DLL 归属：`FillRect` / `FrameRect` / `DrawFocusRect` 都是 **user32.dll** 的导出，
   同族的 `FillBkground`…不，`FillRect` 不是 GDI 的 `PatBlt`；它一直在 user32 里。
   而我把它声明在了 `Win32Api.Gdi32` 接口下。

**根因**：两层。第一层是 DLL 归属写错。第二层更严重 —— **异常被吞掉**：
`eraseBackground` 用 `try/catch` 包住整个填充逻辑，失败只记 DEBUG，
于是「补丁存在、日志不报、功能没有」，这种状态可以维持几个月没人发现。

**解法**：

- 把 `FillRect` 移进 `Win32Api.User32`；
- `painted` 标志改为取 `FillRect` 的**真实返回值**（原来只要走到分支就置 true，
  即使填充失败也宣称「已擦」，把系统的默认擦除也挡掉了，问题更隐蔽）。

**验证**：`-Trace` 下不再出现该异常；缩放窗口时新暴露条带是主题色而不是白色。

**教训**：原生调用的返回值**必须检查**，捕获异常后至少要用可见级别记一次。
「catch 住 + 只打 DEBUG」等于给补丁判了死刑还不上报。

---

## HB-003 窗口映射瞬间露出系统白底

**类型**：窗口与合成

**现象**：启动时窗口先以系统默认外观（系统标题栏 + 白客户区）露面 40~75ms，再变成深色内容。
观感像「样式重新加载了一次」。

**排查过程**（这条走了最远，记录完整）：

1. 先怀疑场景没设底色 → `scene.setFill(深色)`。**无效**。
2. 逐帧采样发现白的来源不是场景：`scene.setFill` 改的是 Prism 画的第一帧，
   而白出现在**第一帧之前**。
3. 试了四条 Win32 官方手段，全部失败：
   - `DWMWA_CLOAK`（DWM 隐身）：语义正确，但**拿不到时机** —— `WINDOW_SHOWING` 事件里
     还解析不到 HWND，等能拿到时窗口已经可见。
   - cloak 后 uncloak（指望 DWM 重放过场）：**不重放**，一步到位。
   - `ShowWindow(SW_HIDE)` → `SW_SHOWNORMAL`（同 HWND）：同样一步到位。
   - 屏幕外起窗再移入：白闪为零，但移入只是 `SetWindowPos`，DWM 不播过场 → 硬切。
4. 由此得出关键结论：**DWM 的显示过场只在「新 HWND 的第一次显示」时播一次**。
   上面四条路的共同点是「先把真窗口藏起来，等画好再露」，藏就等于用掉了那次合成。
5. 出路不是「藏」，而是**让那一次合成发生时画面已经画好**：用一个屏幕外的 1×1 预热窗口
   先走一遍映射，把 Prism 的 D3D 设备、着色器、纹理上传全部焐热；真窗口再显示时首帧几乎
   立刻交付，而它的 HWND 仍是首次显示 → **过场照常播**。

**根因**：白来自 DWM 为窗口分配的初始表面，不是应用画的。任何「应用侧延时/填充色」手段
都追不回来，因为问题发生在应用能干预之前。

**解法**：托管显示 `FableCode.show(stage)` = `applyCss + layout` → 显示屏幕外 1×1 预热窗口 →
两个 `Platform.runLater` → 关预热窗口 → 真 `stage.show()`。兜底是 `attach()` 时置
`opacity=0` + 首帧后自绘淡入（只服务绕过托管 API 的调用方）。

**验证**：窗口区域逐帧扫 12 秒 / 510 帧，亮度峰值 34（之前映射时整块 r≈255）；
`blend` 中间帧存在，证明 DWM 过场仍在。

**教训**：**「预热」要预热渲染管线，不是预热自己的画面**。
`root.snapshot()` 预热对窗口首帧没有帮助 —— 它渲染到独立目标，焐不热窗口自己的交换链。

**2026-12-14 更新：根因已被上游确认并修掉（JDK-8392595）**

- 上游单子：**JDK-8392595「Window with dark background flashes white when opened」**
  （component `javafx` / `window-toolkit`，OS windows，Affects `jfx27`，Fix Version `jfx28 b11`，
  2026-09-17 建、2026-09-24 解决，label `jfx27u-fix-request` / `jfx27u-fix-yes`）。
  回填单 **JDK-8393421**，目标 **jfx27.0.2**。
- 上游给的修法正好印证本条的根因判断：**在收到第一条 `WM_PAINT` 之前由 toolkit 手动擦一次背景，
  之后停止**——也就是「让 DWM 第一次合成时画面已经画好」这条出路，只不过做在 toolkit 里而不是应用侧。
  上游同时记录了前史：JDK-8088179 曾用 scene fill 擦背景，因 JDK-8171852（resize 闪烁）被回退，
  与本条「`scene.setFill` 无效」的实测一致。
- 本项目实证（2026-12-14，JDK 25.0.4.1）：最小探针 `StageStyle.EXTENDED` + `#101014` root，
  `show()` 后每 ~3ms 采窗口内 200×120 区域的平均亮度与「纯白（>235）像素占比」：

  | JavaFX | 首帧（深色）前的亮度轨迹 | 纯白帧 |
  |---|---|---|
  | 27.0.1 | 55 → 89 → 152 → 192 → **255** → `101014` | 有，区域 100% 像素纯白，首帧前约 30~70ms |
  | 28-ea+12 | 221（桌面）→ 182 → 91 → `101014` | **无**，从未亮过桌面底色 |

  27.0.1 复现 3/4 次，28-ea+12 复现 0/5 次；同一探针、同一台机器，只换 JavaFX 版本。
  420×300 的小窗（`FxDialog` 量级）同样复现，所以命中面是**所有**深色 EXTENDED 窗口：
  `FxApp.startUi` 的主窗与每个 `FxDialog`（`FxDialog` 构造里 `new Stage()` → `FxWindow.attach`）。
- 版本现实：Maven Central 上 27.x 只有 `27.0.1` 与 `27.0.1.1`，**没有 27.0.2**；
  `27.0.1.1` 是 Java4Shell（CVE-2026-114938）的安全重建，不含本修复。`latest` 是 `28-ea+12`
  （实测已修，但 ea 版不上生产）。所以应用侧目前改不了、也升不了。
- 处置（2026-12-14 决定）：**不动代码，等 27.0.2 发布后升 `javafx.version` 并复测**。
  理由：唯一有效的方向是「首帧前擦背景」，那是 toolkit 内部的 HWND 过程（要重做 nativewin 层，
  该层已在 2026-11-02 随 Swing 实现整体删除）；EXTENDED 下旧预热窗口方案只剩「2 帧异常」，
  实测也确实是 1~2 帧；`opacity=0` 首帧后显形这条兜底未在 EXTENDED 下实证，暂不采纳。
  跟踪项记在 `.agents/TODO.md`。

**测量口径提醒**（配合 HB-004）：采样点必须落在窗口实际矩形内，且要先确认桌面背景本身不是白色，
否则「桌面白底」会被当成闪白。探针脚本：`%TEMP%\flashprobe\DarkFlashProbe.java` + `ab-region.ps1`。

---

## HB-004 采样区域算错却「有数据」，白查一轮

**类型**：测量与取证

**现象**：启动采样器跑完，CSV 里 60 行数据，每行都有 RGB 值，看起来一切正常。
但结论荒谬：顶条「异常帧」占满全程，主体几乎正常。

**排查过程**：

1. 先怀疑窗口位置算错 → 打印 `windowRect`，和预期一致（`200,120`）。
2. 怀疑配色 token 不对 → 核对 `#26282B`，正常。
3. 转折点：**把采样时看到的画面存成 PNG**。一看就明白 ——
   采样区域采到了 IDE 的深灰（`#1a1b1d`）和标题文字。
4. 两个独立原因：
   - 被测窗口没有 `setAlwaysOnTop(true)`，被 IDE 盖住了；
   - 顶条采样区从 x=20 开始，压住了左边距 12px 的标题文字，
     `#E5EAF3` 的浅色混进平均值，判定自然偏亮。

**根因**：采样器只输出「数字」，不输出「它到底看到了什么」。
数字永远有值，所以「采错」和「采对」在 CSV 层面长得一模一样。

**解法**：采样器增加**关键帧落盘**（在 120/260/600/1200ms 各存一张采样画面），
顶条采样区右移避开文字，被测窗口强制置顶。

**验证**：关键帧里能看到完整的被测窗口；顶条采样值稳定在 `#2b2d31`（目标 `#26282B`，
差 6/5/6，属于 DWM 着色误差）。

**教训**：**探针必须能自证**。凡是「像素/时序」类测量，都要留一张「我当时看到的画面」，
否则数据不可证伪。

---

## HB-005 `FindWindowW` 找不到 `EXTENDED` 窗口

**类型**：窗口与合成

**现象**：截图脚本按标题找窗口，一直报「找不到窗口」。但用 `EnumWindows` 遍历时，
那个窗口明明在列表里，标题也完全一致。

**排查过程**：

1. 先怀疑标题有隐藏字符 → 打印 `GetWindowTextW` 的返回值，与预期逐字节一致。
2. 用 `EnumWindows` 枚举所有可见窗口，按标题精确比对 → **找到了**。
3. 对比两种方式的差异：`FindWindowW(null, title)` 走的是系统内部的窗口索引，
   而 `EXTENDED` 窗口的注册类名是 `GlassWndClass-GlassWindowClass-2`，
   在小写 class 名与空 class 名的组合下匹配不到（同类现象在部分 JavaFX 窗口上可复现）。

**根因**：`FindWindow` 依赖系统维护的查找表，对新式窗口类不完全可靠；
`EnumWindows` 是暴力遍历，只要窗口存在就一定能拿到。

**解法**：所有按标题定位窗口的脚本改成 `EnumWindows` + 标题精确比对。

**验证**：截图脚本能稳定定位 `EXTENDED` 窗口（`rect=240,44 1440x900`）。

**教训**：定位窗口这种基础操作，**用笨办法（枚举）比用聪明办法（索引）可靠**。

---

## HB-006 `Robot` 采样率达不到设计值

**类型**：测量与取证

**现象**：设计上要每 6ms 采一帧（够分辨 60ms 的淡入），实测间隔却是 28ms，
60ms 的过场只能采到 1~2 个点，无法区分「有渐变」和「两帧跳变」。

**排查过程**：

1. 第一版对三块区域各调一次 `Robot.createScreenCapture`，单轮 36ms。
2. 改为**一次抓整窗（976×648）+ 从中取三块子区域**，降到 28ms。
3. 再优化像素遍历：逐点 `getRGB` → 一次 `getRGB(0,0,w,h,...)` 批量取再步进，**仍是 28ms**。
4. 结论：瓶颈在 `createScreenCapture` 本身（约 20ms），不在遍历。

**根因**：AWT `Robot` 抓屏走的是整屏拷贝，单次成本与区域大小弱相关、与屏幕分辨率强相关。
在 1920×1080 上就是 20ms 量级，**6ms 的采样率物理上做不到**。

**解法**：接受 28ms，并在报告里写明这是硬限制；组间**相对比较**仍然有效，
绝对值（比如「异常持续了多少毫秒」）标注误差范围。

**验证**：实测 `dt=28.2ms` 稳定复现；同一变体三次运行的指标一致，说明采样噪声可控。

**教训**：**先量工具的成本，再定指标**。设计 6ms 采样之前，应该先写一行代码测一下
单次抓屏要多久。

---

## HB-007 JavaFX 伪类不计入 CSS 特异性

**类型**：样式与主题

**现象**：按住关闭按钮，底色只有悬停色、没有更深的按下色；反过来「按住并拖出按钮」，
反而看到了按下色。用户描述是「hover 迟到了」。

**排查过程**：

1. 先查规则顺序，以为是后写的覆盖前面的 → 调顺序，**无效**。
2. 打印按下瞬间的 `getBackground()` 解析值，发现一直是悬停红 `#D9453F`。
3. 对比两条选择器的特异性：
   `.f-title-button-close.f-title-button-hover`（2 个类）vs
   `.f-title-button-close:pressed`（1 个类 + 1 个伪类）。
4. 关键认知：**JavaFX 的 CSS 层叠里伪类不计入特异性**，
   所以 2 个类 > 1 个类 + 伪类，按下规则永远轮不上。
5. 另一个坑：同特异性时是**先出现的规则赢**（与浏览器的「后者胜」相反），
   所以光靠顺序也调不动。

**根因**：JavaFX 的特异性算法与 Web CSS 不同：伪类权重为 0，且同权重时先声明者优先。

**解法**：按下态改用**样式类**（`f-title-button-down`）而不是伪类，并让选择器比悬停多带一个类：
`.f-title-button.f-title-button-down`（2 类）、
`.f-title-button.f-title-button-close.f-title-button-down`（3 类）压过悬停的 2 类。

**验证**：新增 `TitleButtonStateCssTest`，挂真样式表读 `getBackground()` 的解析值，
断言三态两两不同、关闭按钮按下 = `close-pressed`。改坏即红。

**教训**：**颜色结论读解析值，不要看截图深浅**；断言要抓「解析后的值」而不是「看起来对不对」。

---

## HB-008 `HeaderBar` 的内容节点默认不可拖

**类型**：API 语义

**现象**：标题栏里放了个业务按钮，结果**整条标题栏都拖不动窗口**了 —— 更准确地说，
按住那个按钮所在的区域不动，按在空白处才拖得动。

**排查过程**：

1. 第一反应是「按钮吞了鼠标事件」→ 给按钮加事件过滤器转发，没有效果。
2. 读 `HeaderBar` 的 javadoc，发现一句关键说明：
   *"The entire `HeaderBar` background is draggable by default, but its content is not."*
3. 也就是说这是**设计**：内容节点默认不参与拖动，需要拖的内容要用 `dragType` 显式声明。
4. 顺带发现：旧实现里「标题栏业务控件要登记 `markInteractive`，否则点不动」的整类问题，
   在新 API 下**从根上消失**了 —— 因为内容本来就不参与拖动，不需要登记。

**根因**：`HeaderBar` 把「拖动区」和「内容区」在语义上分开了，默认值站得住脚
（内容应该可交互，背景才负责拖动）。

**解法**：不需要额外代码，**删掉**旧的 `markInteractive` / `unmarkInteractive` 调用即可；
要可拖的内容用 `HeaderBar.setDragType(node, DRAGGABLE)`。

**验证**：标题栏空白处拖动生效、按钮点击生效，二者互不干扰。

**教训**：迁移 API 时先读**新实现的语义假设**，别把旧实现的补偿逻辑原样搬过来 ——
很多「workaround」在新设计下是负资产。

---

## HB-009 unicode 字形当图标渲染成豆腐块

**类型**：样式与主题

**现象**：活动栏的四个图标位置显示为「空白 + 一个小点」，看起来像图标没加载。

**排查过程**：

1. 先怀疑图标资源路径错 → 检查 classpath，资源在。
2. 打印节点尺寸，正常（有宽度），说明节点在、只是画不出东西。
3. 看到代码：`new Label("\u25A4")`、`"\u2699"` —— 用 unicode 字符当图标。
4. 结论：**默认字体没有这些字形**，JavaFX 找不到就退化成豆腐块/空白。

**根因**：用字体当图标库。字形覆盖率取决于系统装的字体，跨机器不可靠。

**解法**：改用 `SVGPath` 矢量路径，不依赖字体；颜色仍走 CSS（`-fx-stroke`）。

**验证**：四个图标正常显示，缩放窗口不变形。

**教训**：图标只用两种来源 —— **矢量路径**或**图标字体**（且字体必须随应用打包）。
用系统 unicode 字符属于「在我机器上能用」，是最容易过评审、最容易在别人机器上炸的做法。

---

## HB-010 `mvn` 不在 PATH

**类型**：构建与环境

**现象**：命令行里 `mvn` 报「command not found」，但 Maven 明明装着（`D:\apache-maven`）。

**排查过程**：

1. `where mvn` 找不到可执行文件 → 确认 PATH 里没有 Maven 的 `bin`。
2. 项目脚本内部是 `mvn ...` 直接调用的，所以在脚本里也会失败。

**根因**：Maven 是解压安装（非 MSI），没写进系统 PATH。

**解法**：脚本开头显式把 `D:\apache-maven\bin` 拼进 `$env:Path`；文档里写明绝对路径。

**验证**：`mvn -o -B test` 在脚本里可正常执行。

**教训**：本地脚本不要假设开发机的 PATH 与 CI 一致，**关键工具用绝对路径或显式拼 PATH**。

---

## HB-011 硬编码 Maven 仓库路径失效

**类型**：构建与环境

**现象**：启动脚本报「本地 Maven 仓库不存在：`D:\apache-maven-3.9.9\repository`」，
但仓库其实在 `D:\apache-maven\repository`（目录改过名）。

**排查过程**：

1. 先按报错路径去查，确实不存在。
2. 查 `settings.xml` 的 `localRepository` → 指向 `D:\apache-maven\repository`。
3. 结论：脚本里写死的路径是历史遗留（Maven 目录改过两次名：
   `E:\文档\mavenRepository` → `D:\apache-maven-3.9.9` → `D:\apache-maven`）。

**根因**：把「本机某次的环境事实」硬编码进了脚本。

**解法**：改成候选列表 + **按存在性探测**（检查 `org\openjfx` 是否存在来判定是不是真仓库）；
同时保留环境变量与命令行参数覆盖。

**验证**：脚本自动选中 `D:\apache-maven\repository`，不再报错。

**教训**：本地路径这类信息，**优先探测、其次环境变量、最后才硬编码**。

---

## HB-012 `Start-Process` 子进程随 shell 结束被回收

**类型**：构建与环境

**现象**：用 `Start-Process java ...` 启动应用，同一条 PowerShell 命令里能看到进程活着、
窗口正常；**下一条命令**再查，进程已经没了，截图拿不到窗口。

**排查过程**：

1. 一开始以为应用自己崩了 → 加日志，发现 `start()` 完整跑完、`showing=true`。
2. 在**同一条命令**里立刻截图 → 窗口在。
3. 分成两条命令 → 进程消失。规律很清楚：**命令结束 = 子进程被回收**。
4. 顺带踩到第二个坑：`Start-Process` 重定向到文件的 stdout 是**缓冲**的，
   进程被回收时缓冲区丢失，导致日志文件是空的 —— 一开始误判成「没有任何输出」。

**根因**：工具会话结束时清理其派生的子进程；这不是 Java 的问题，是运行环境的生命周期。

**解法**：把「启动 → 等待 → 截图 → 关闭」放进**同一条命令**；
需要看日志时用 `WaitForExit` 或让进程自然退出后再读文件。

**验证**：同一条命令里稳定拿到 1440×900 的窗口截图。

**教训**：调试 GUI 应用时，**观察者与被观察者必须在同一生命周期内**。
遇到「日志是空的」，先想想是不是没来得及 flush。

---

## HB-013 `ObservableList.replaceRange` 不是单事件批量替换

**类型**：API 语义

**现象**：升级到 JavaFX 27 后看到新 API `ObservableList.replaceRange(from, to, col)`，
以为可以「一次替换一段、只发一个变更事件」，准备用它优化列表刷新。

**排查过程**：

1. 先看签名：`default boolean replaceRange(int from, int to, Collection<? extends E> col)`。
2. 读默认实现（27 的源码）：
   ```java
   remove(from, to);
   addAll(from, col);
   ```
3. 也就是说它只是**语法糖**，会产生两次变更事件，监听器照样被触发两遍。

**根因**：名字暗示「原子替换」，实现是「先删后加」。属于**命名与语义不完全吻合**的 API。

**解法**：没有采用 —— 对「减少事件抖动」这个目的没有帮助。真要做到单事件，
得自己维护 `ObservableList` 的变更通知（或换用支持批量通知的容器）。

**验证**：读源码确认；未改动现有列表刷新逻辑。

**教训**：**新 API 不等于新能力**。升级后看到陌生方法，先读实现再决定要不要用，
尤其是那种「一看就知道能解决我当前问题」的方法 —— 最容易想当然。

---

## HB-014 JavaFX 27 把 `HeaderBar` 的静态方法全改了签名

**类型**：迁移与升级

**现象**：按 JavaFX 25 的写法调 `headerBar.getLeftSystemInset()`、`HeaderBar.setPrefButtonHeight(stage, h)`，
在 27 上编译失败：方法不存在 / 需要参数 `Stage`。

**排查过程**：

1. 逐个 `javap` 对比 25.0.5 与 27.0.1 的 `HeaderBar`，发现是**整体重构**而非新增：
   - `leftSystemInset()` / `rightSystemInset()` / `minSystemHeight()` 从**实例方法**变成
     **静态方法**（要传 `Stage`）；
   - `setPrefButtonHeight` → `setSystemButtonHeight`；
   - `leading` / `trailing` → `left` / `right`；
   - 新增 `systemColorScheme`（控制系统按钮的明暗）。
2. 注意这段 API 在 25 里是**预览**（`@since` 标 27 才转正），预览期改名属于正常操作。

**根因**：`EXTENDED` 在 27 从预览转正式，API 定型时做了重命名与静态化
（静态化的原因是这些值挂在 `Stage` 上，不是挂在某个 `HeaderBar` 实例上）。

**解法**：按 27 的签名改写；`HeaderBar` 相关调用集中在一个类里（`FTitleBar`），
所以改动面很小。

**验证**：`mvn -o test` 全绿；真窗运行标题栏正常。

**教训**：**预览 API 不要散着用**。把预览 API 的调用收进一个薄封装，
正式版改名时只改一处。另外升级前先 `javap` 一遍要用到的类，
比读发布说明更可靠（发布说明经常拿不到）。

---

## HB-015 图标不居中、1px 描边发虚

**类型**：布局与几何

> 来源：FableUI 时期（原 B-004），组件已并入本仓库，问题同样适用。

**现象**：标题栏三枚按钮的图标整体偏上偏左；横线 / 方框看起来发粗、边缘发毛。

**排查过程**：

1. 第一版手算坐标：按「18×18 视口中心」摆图标，结果最小化横线落在 `y=11.5`（偏下 2.5px）。
2. 改为「按图形包围盒居中」，仍偏 —— 因为 `Node#layoutBounds` **不含自身变换**，
   把缩放加在节点上时，布局仍按视口原始尺寸占位，居中算的是错的盒子。
3. 描边发虚单独查：把 0.5px 半像素偏移加在「会被居中」的节点上，会被居中运算抵消，
   1px 描边正好压在整像素边界 → 抗锯齿摊成两行各 49%。

**根因**：JavaFX 的布局尺寸与「眼睛看到的图形范围」是两套东西：
`layoutBounds`（布局用，不含变换）vs `boundsInParent`（图形包围盒，含变换）。
按错的那个算居中，永远差半个像素。

**解法**：按钮改继承 `StackPane`，图标包进 `Group`，居中完全交给布局（基于包围盒）；
0.5px 偏移加在 `Group` 上而不是图标本身。

**验证**：`snapshot()` 离屏渲染后数图标亮像素的包围盒中心，与按钮中心比（误差 ≤0.5px）；
描边分布必须只有 1 行（现为 `y=19:0.83`）。

**教训**：几何问题**不要手算**，让布局容器按包围盒做；要验就用 `snapshot` 数像素，
别用肉眼判断「看起来正了」。

---

## HB-016 图标栈：官方 SVG 被拒、大 viewBox 撑爆布局、CSS 洗掉显式颜色

**类型**：API 语义

> 来源：FableUI 时期（原 B-008），`FIconRegistry` 已并入 `com.fablecode.ui.icon`。

**现象**：三个独立问题同时出现 —— ① 注册 Lucide / Bootstrap Icons 的**官方文件**直接抛异常；
② Font Awesome（viewBox 512）的图标在 `HBox` 里撑出 512px 空白；
③ `of(id, size, color)` 给的显式颜色不生效。

**排查过程**：

1. 官方文件报错 → 打印被拒原因，发现是**根元素带 `class`**，而我的校验把 `class`
   当成「不支持的写法」直接拒绝。但官方图标文件本来就带 `class`，等于把主流图标库全挡了。
2. 撑出空白 → 又是 `layoutBounds` 不含变换：`setScaleX` 把 512 缩到 16，布局仍按 512 占位。
3. 颜色不生效 → 挂上主题 class 后，CSS 的 `-fx-background-color` 优先于代码 `setFill`。

**根因**：三条都是「按字面理解 API 边界」导致的：把不认识的属性一律拒绝、
把缩放当尺寸、把代码设的颜色当最终值。

**解法**：只拒绝真正有害的 `<style>` / `<defs>`，忽略 `class`；
缩放做成**内层 `Group` 上的 `Scale`**（这样 `layoutBounds` 跟着变）；
要保住显式颜色就不挂主题 class（走 `f-icon-shape-fixed`）。

**验证**：`FIconRegistryTest` 用 9 个真实图标（Lucide / Bootstrap / Font Awesome 各 3）跑通。

**教训**：解析外部格式时，**宽容输入、严格输出** —— 不认识的属性忽略即可，
不要因为「没见过」就拒绝整个文件。

---

## HB-017 浮层宽度塌陷成 70px；弹窗短内容被拉成整屏高

**类型**：布局与几何

> 来源：FableUI 时期（原 B-011），涉及 `FPopover` / `FMenuItem` / `FModal`，均已在本仓库。

**现象**：`FPopover` 自动宽度只有 70px，`FMenuItem` 的快捷键和勾选挤在文字后面；
`FModal` 只有两行内容却铺满整个窗口高度，操作行沉到底部。

**排查过程**：

1. 浮层窄：`FMenuItem` 继承 `Button`，`Button` 不会把 `graphic` 拉到整行宽。
   第一版给内容 `HBox` 绑定 `prefWidth = 按钮宽 - 16` → 按钮初始宽为 0 →
   内容 pref 0 → 按钮按文字最小宽度收敛 → **形成循环**，永远长不大。
2. 即使给了 `HBox` 宽度，`Label` 默认 `maxWidth = USE_COMPUTED_SIZE`，
   `HGrow.ALWAYS` 不会把它撑开，快捷键 / 勾选仍贴着文字。
3. 弹窗变高：卡片是 `StackPane` 的直接子节点，`StackPane` 会把可伸缩子节点拉到可用高度，
   而 `VBox` 默认 `maxHeight = USE_COMPUTED_SIZE` → 短内容也变高。

**根因**：三个容器默认值（`Button` 不拉宽 `graphic`、`Label` 的 `maxWidth`、
`StackPane` 拉伸可伸缩子节点）都在「宽容地长到可用空间」，组合起来就是
「要么长不大、要么长得太满」。

**解法**：`FMenuItem` 设最小行宽 170、内容 `HBox` 绑定按钮宽并给 `Label` `maxWidth = MAX`；
`FPopover` 卡片最小宽 180（`width()` 小于 180 按 180）；`FModal` 卡片
`maxHeight = USE_PREF_SIZE`，内容滚动区高度仍绑定宿主做上限。

**验证**：`OverlayComponentsTest` 断言勾选贴右（`layoutX > 150`）、浮层最小宽 180、
弹窗卡片 `maxHeight = USE_PREF_SIZE`；离屏快照看真实排布。

**教训**：遇到「尺寸不对」，先问**谁在拉伸、谁在压缩**：
`StackPane` / `BorderPane` 会拉伸子节点，`VBox` / `HBox` 默认不拉伸 ——
一个 `maxHeight/maxWidth` 就能定性。

---

## HB-018 标题栏拖不动：中间那个空槽位把整条拖动区吃掉了

**类型**：布局与几何

**现象**：窗口能双击最大化（说明 `HeaderBar` 的拖动逻辑本身是好的），但**按住标题栏空白处拖不动**。

**排查过程**（含两次误判，值得完整看）：

1. 先怀疑 `HeaderBar` 在 Windows 上没实现拖动 → 同一套代码在上一个项目里用真实鼠标验证过能拖，排除。
2. 怀疑标题文字 / 图标吃掉事件：`Label` 有文本区域，是可拾取的 —— 改成
   `setMouseTransparent(true)`，**没变化**。
3. **误判一**：看到 CSS 里 `.f-title-slot { -fx-background-color: transparent; }`，认定「transparent
   也是 Background，所以槽位吃鼠标」，改成 `null` —— 没变化。因为 **`-fx-background-color: null`
   不是合法取值，会被 CSS 解析器整条忽略**，等于没改。
4. 用 `Robot` 打点读事件目标，确认按下落在 `Pane[f-title-slot]` 上：`Region` 的
   `pickOnBounds` **默认 true**，节点只要在布局范围内就参与拾取，跟有没有 Background 无关 ——
   「透明与否」这个方向从一开始就是错的。
5. 转折点：把标题栏结构画出来 —— `leftArea(HBox)` / `centerSlot(Pane)` / `rightArea(HBox)`，
   而 `centerSlot` 被 `HBox.setHgrow(..., ALWAYS)` + `HeaderBar` 的「center 撑满可用宽度」**双重拉伸**，
   于是它铺满从标题文字到按钮之间的全部空间。按在空白处，事件目标永远是它。

**根因**：把旧 Swing 实现的「三槽位」布局搬到了 `HeaderBar` 上。`HeaderBar` 自己就有
`left / center / right` 三个区和 `alignment / margin` 约束，再叠一层槽位等于用两个布局系统抢同一块地，
而 `center` 的语义是「**撑满**中间」，空容器照样撑满 —— 整条拖动区就这样被一个「空盒子」吃干净了。

**解法**：删掉槽位体系，按原生长法重排（`FTitleBar` 现在只有左区标题 + 右区按钮）：
- `setLeft(图标+标题)`，`setRight(按钮组)`，**`center` 保持 null**；需要居中内容时单独调用
  `setCenterContent(...)`，并在文档里写明它会撑满；
- 拖动判定交给 `HeaderDragType`：标题区 `DRAGGABLE_SUBTREE`（文字、图标也算可拖），
  按钮区与后加的业务控件 `NONE`。不再用 `setMouseTransparent` 绕命中测试 ——
  那把「不参与交互」和「可以拖动」混成了一件事；
- `FTitleBarSlot` 整个类删除，`.f-title-slot` 样式删除。

**验证**：`Robot` 打点的按下目标从 `Pane[f-title-slot]` 变成 `FTitleBar`；**真实鼠标拖动通过**
（用户手动确认）。结构探针另测：标题栏高 38、`center == null`、三枚按钮各 44×38 且贴右缘。

**教训**：换布局框架时**不要搬运旧框架的结构**，先读新框架的布局契约（`HeaderBar` 的 center 会撑满、
background 默认可拖）。另外「节点的背景是 transparent 还是 null」与「节点会不会被拾取」无关 ——
`Region.pickOnBounds` 默认 true，要它不挡事件得用 `HeaderDragType` 或 `mouseTransparent`，
改 background 只是改外观。

---

## HB-019 最大化按钮点了没反应、也没有 Snap 菜单

**类型**：API 语义

**现象**：自绘的三枚标题栏按钮（`FTitleBarButton` 继承 `StackPane`）：
点击没反应，悬停最大化按钮也**不出** Win11 的贴靠布局浮出菜单。

**排查过程**：

1. 先查事件：按钮自己挂了 `MOUSE_PRESSED` / `MOUSE_RELEASED`，`armed` 逻辑也写了，
   按理点击会执行 `stage.setMaximized(...)`。
2. 查「为什么点了没变化」→ 发现 `HeaderBar.setButtonType(...)` **从来没被调用过**。
3. 读 `com.sun.javafx.scene.layout.HeaderButtonBehavior` 的源码才明白两件事：
   - 声明 `buttonType` 之后，**动作由它执行**（`ICONIFY → setIconified`、
     `MAXIMIZE → setMaximized(!isMaximized())`、`CLOSE → 派发 WINDOW_CLOSE_REQUEST`）；
   - 命中码 `HTMINBUTTON / HTMAXBUTTON / HTCLOSE` 也是声明之后才有的 ——
     **没有 `HTMAXBUTTON`，Windows 就不会给 Snap 浮出**。
4. 顺带发现一个更隐蔽的坑：如果「自己执行动作」+「声明 buttonType」两件事都做，
   最大化会被切换**两次**，表现正好是「点了没反应」。最小化/关闭因为幂等，看不出问题。

**根因**：这套 API 的契约是「你只负责画，行为交给框架」。我按旧实现的习惯把行为也自己写了，
既没有声明语义（于是没有 Snap、按下还可能被当成拖窗口），又留下了双重动作的隐患。

**解法**：
- 三枚按钮一律 `HeaderBar.setButtonType(node, ICONIFY/MAXIMIZE/CLOSE)`；
- **不再自己执行动作**（`FTitleBarButton` 的 action 传 `null`），只保留三态视觉；
- 最大化图标仍由 `stage.maximizedProperty()` 监听驱动（`bindStageState`），与行为解耦。

**验证**：进程内探针用真实鼠标点击最大化按钮 → `maximized=false → true` 通过；
真窗悬停最大化按钮 1.7 秒，Snap 浮出面板正常出现。

**教训**：接入新 API 时先分清**谁负责行为**。官方的 caption 按钮语义是
「声明类型 → 框架接管动作与命中码」，自己再写一遍轻则重复、重则互相抵消。
另外「点了没反应」这个描述，第一怀疑对象应该是**动作被执行了两次**，而不是「没绑定」。

---

## HB-020 `-fx-padding` 不接受 looked-up 值，其余尺寸属性接受

**类型**：样式与主题

**现象**：把标题区左侧留白写成 `-fx-padding: 0 0 0 -fx-fablecode-title-inset;`（token 里定义 `12px`），
运行时控制台报：
`ClassCastException: class java.lang.Double cannot be cast to class javafx.css.Size`
，且该条规则整条不生效（留白丢失）。

**排查过程**：先确认 token 本身没问题（同文件里 `-fx-spacing: -fx-fablecode-title-gap` 生效）。
差别在目标属性的类型：`-fx-padding` 走 `InsetsConverter`，需要 `Size` 对象；
looked-up 变量在解析后是 `Double`，转换直接失败。`-fx-spacing` / `-fx-min-width` / `-fx-pref-height`
的目标类型就是 `Double`，所以同样的写法没问题。

**根因**：JavaFX CSS 的 looked-up 值支持是**按目标类型**的，不是通用的「变量替换」。

**解法**：padding 写同值字面量（`12px`），并在 token 文件里注明原因；其余属性继续用 token。

**验证**：清掉报错，标题左侧留白 12px（结构探针量得标题区宽 90 = 12 + 16 图标 + 8 间距 + 文字）。

**教训**：用 CSS 变量时，**失败是静默的**（一条 warning 然后整条规则作废）。看见「样式没生效」先翻日志，
别怀疑选择器。

---

## HB-021 迁移时整包复制旧主题，配色全错且没有任何报错

**类型**：样式与主题

**现象**：JavaFX 界面全站是旧框架的那套蓝主色 `#2B77C4`，灰阶 `#17181A` / `#26282B` / `#E5EAF3`；
而原型是紫主色 `#7B7FF6` + `#17181C` / `#1C1D22` / `#23252C`。功能正常、编译通过、测试全绿，
**只有拿界面和原型并排看才发现不对**。

**排查过程**：先怀疑 `base.css` 里写死了颜色 → `grep -c '#[0-9A-Fa-f]{6}'` 结果 **0**，规则全部走 token；
再逐个 token 对照原型，38 个值里一个都对不上：主色是 FableUI 0.1.2 的 `#2B77C4`，
窗口底色 `#17181A`（原型 `#17181c` 是带一点紫的灰）。翻 `tokens.css` 的文件头，
它自己写着「数值来源：旧项目 theme.css 的 :root 块，不重新设计」——迁移那轮只把 `--x` 改名成 `-fx-fablecode-x`，
值原样带过来了。顺带在两处 Java 里发现旧色残留（`FxApp` 活动栏图标 `#A3A6AD`、
`FTabBar` 页签关闭图标 `#8D9095`），它们都是「CSS 没挂上时的兜底默认」，所以即使 token 全对，
这两个图标也会是旧色。

**根因**：token 文件是**语义槽位表**（window-background / accent / border…），迁移只换了槽位的名字、
没换槽位里的值，等于把另一套设计装进了新的槽位。而这类错误在链路上**没有一处会失败**：
CSS 解析成功、组件照常绘制、测试不比较像素，颜色错了也能一路绿灯。

**解法**：
1. `tokens.css` / `theme-dark.css` 按原型逐条重写，每个值在注释里标出处（`01-tokens.css` 的 `:root`
   或组件里的字面量）；原型没定义的少数档位（`title-button-pressed`、`control-disabled-background`、
   `fill-lighter`）从同一色相派生并写明规则，不引入新色相。
2. 删掉 Java 里两处色值字面量，颜色统一交给 CSS（`.f-activity-icon` / `.f-tab-close-icon`）。
3. `theme-light.css` 加「原型只有深色、尚未校准」的抬头，避免有人以为它也是基线。
4. 加 `ThemePaletteTest`：关键 token 与原型取值一致、11 个旧色进黑名单、`base.css` / `fx-app.css`
   不许出现色值字面量。

**验证**：`mvn -o test` **63 项全绿**；实机 1440×900 截图逐色统计：`#1C1D22` 341,538 px（surface 系）、
`#17181C` 887,944 px（canvas）、`#7B7FF6` 7,387 px（主色）、旧蓝 `#2B77C4` **0 px**；
活动栏图标描边 `#A2A6B0`（原型 `--text-2`）。

**教训**：迁移时说「搬结构」，但凡**存值**的文件（token / 主题 / 尺寸表）都必须按新设计重新取值，
不能连值一起搬。判断这类错误不能靠功能测试，只能靠「读 CSS 的断言」把值钉住——
测试读的是解析值，人眼只能抽查。

---

## HB-022 活动栏指示条左右粗细不一致

**类型**：布局与几何

**现象**：右侧活动栏的选中指示条（2px 主色竖线）比左侧细一档，右侧只剩 1 列像素；同时激活按钮的底色不是原型那个 36×36 方块，
而是被拉成 46 宽的整条。两侧代码是同一份实现，只有停靠方向不同。

**排查过程**：
1. 先查样式：原型 `.act-btn.active::before{width:2px;top:9px;bottom:9px;border-radius:1px;left:-6px}` 与我们的
   `.f-activity-indicator` 都是 2×18，看不出差异 —— **这一步没有答案，因为差异在布局而不在样式**。
2. 截图像素统计：左侧 `x=8,9` 两列全紫，右侧 `x=1431` 一列，另一列被窗口右缘裁掉。
   但截图坐标要按「窗口矩形含 8px 隐形边框」换算，越算越乱，两次判断自相矛盾 —— 走了弯路。
3. 改在场景图里打印几何（临时加 `-Dfablecode.debug.layout`，`lookupAll` 后打印 `localToScene(getLayoutBounds())`）：

   ```
   scene            w=1424  h=892
   .f-activity-bar  x=0.00     w=48   |  x=1376.00  w=48
   .f-activity-item x=0.00     w=48   |  x=1376.00  w=48
   .f-icon-button   x=0.00     w=36   |  x=1388.00  w=36   ← 按钮贴在栏边，不是居中
   .f-activity-indicator x=0.00 w=2   |  x=1422.00  w=2
   ```
   一眼看到两个问题：按钮在 `x=0`（应该在 `x=6`），右栏的指示条 `1422+2=1424` 正好顶到场景右缘。

**根因**（三条叠在一起）：
1. **border 属于 insets**：`.f-activity-bar` 写了 `width:48` 又加 `1px border`，JavaFX 从内容宽度里扣掉，48 → 47。
   原型是 `box-sizing:border-box` 的 48 含这条线，两边语义不同但视觉等价 —— 差别在于浏览器里按钮落在 `x=5.5`，
   而 JavaFX 里 47 的容器再叠加第 2、3 条就出事了。
2. **指示条被做成布局子节点**：`StackPane(button, indicator)` + `CENTER_LEFT/CENTER_RIGHT` 对齐，指示条和按钮抢同一片布局空间，
   而项容器 `minWidth=48` 又比父容器的 47 宽（VBox 只能按 48 放，多出的 1px 溢出到栏外） —— 右栏那 2px 因此有一半落在场景最外一列之外，被窗口边缘裁掉，只剩 1 列。
3. **按钮被拉伸**：`button.setMaxWidth(48)` 放宽了 FIconButton 定死的 36，`StackPane` 会把子节点拉到可用宽度，
   激活底色于是从 36×36 变成 46 宽。

**解法**：
1. 与面板相邻的 1px 线改成**背景层**：`-fx-background-color: border, surface; -fx-background-insets: 0 0 0 47, 0;`
   —— 视觉与原型一致（48 里含 1px 线），但不再扣内容宽度，内容保持 48。
2. 指示条**不建节点**，改成项容器的背景层：`.f-activity-bar-left .f-activity-item:active{-fx-background-insets: 9 46 9 0}`
   （右栏 `9 0 9 46`）—— 这正是 CSS 伪元素 `.act-btn.active::before` 的等价写法，几何全部落在整数像素上。
3. 去掉 `setMaxWidth(48)`，按钮保持 36，`StackPane` 居中后两侧各留 6。

**验证**：场景图复打：`.f-icon-button x=6.00 w=36`（左）/ `x=1382.00 w=36`（右），指示条内侧边缘 `0` 与 `1422`；
截图像素：左 2 列、右 2 列均为 `#7B7FF6`，纵向 16 行实心 + 上下各 1 行抗锯齿（=18 高）；激活底色 36 宽。

**教训**：**几何类问题不要在截图上猜坐标**。截图的坐标系还叠着窗口隐形边框与 DPI 缩放，两个变量一起动时判断必然反复。
正确顺序是：样式先读 CSS 原文（确认「应该是什么」）→ 场景图打印 `layoutBounds`（确认「实际是什么」）→ 最后用截图像素验收。
另外，凡是「装 48、里面放 36」这种带边线的容器，JavaFX 的 border 会改内容宽度，而浏览器的 border-box 不会 —— 换算时要把这条差异算进去。

---

## HB-023 多层 `-fx-background-color` 的层序和 CSS 直觉相反

**类型**：样式与主题

**现象**：把活动栏与面板之间的 1px 分割线从 `border` 改成「背景层」之后，线**彻底消失**，但 insets 算下来是对的
（`0 0 0 47` 在一根 48 宽的栏上正好留出 1px）。同一份写法换成 border 就正常，说明不是 token、不是宽高的问题。

**排查过程**：怀疑过 token 是否存在（`-fx-fablecode-border` = `#2A2C33`，存在）、有没有别的规则覆盖
（`grep activity-bar` 只有这一处）、insets 数值是否被裁（48 − 47 = 1 ✓）、有没有 CSS 解析告警
（`data/logs` 里没有）。最后去查官方语法文档才看到关键一句：

> Background rectangles are painted **in the order specified**.

**根因**：JavaFX 里多层背景**第一项先画、也就是在最底层**，后面的层盖住前面的层。而 CSS 的直觉（`background-image: a, b` 里 a 在上）
刚好相反。我按 CSS 的习惯把「线」写在第一项、底色写在第二项，于是不透明的底色把线整条盖掉。

**解法**：底色在前、覆盖层在后：

```css
-fx-background-color: -fx-fablecode-control-background, -fx-fablecode-border;
-fx-background-insets: 0, 0 0 0 47;   /* 右栏 0, 0 47 0 0 */
```

**验证**：场景图导出（1424×892，CSS 像素）在 `y=300` 横切：左栏分隔线 **x=47 单像素 `#2A2C33`**，
右栏 **x=1376 单像素 `#2A2C33`**；两侧对称、与原型 `x=47 / x=1392`（原型场景宽 1440）位置一致。

**教训**：JavaFX CSS 里凡是「多层」概念（background / border），层序和 CSS 都要单独确认一次，不能凭 CSS 习惯写。
这类错误既没有告警也不会报错，只能靠量像素发现。

---

## HB-024 `<line>` 的坐标一个都没解析出来

**类型**：API 语义

**现象**：右侧活动栏的 git 图标和原型对不上——原型是「一条竖线 + 两个圆 + 一段弧」，我们渲染成
「一个**小方点** + 两个圆 + 一段弧」，竖线整根不见了。其余图标（folder / message / settings / x）都正常。

**排查过程**：先怀疑图形 markup 抄错，把原型 `#i-git` 与 `LucideIcon.GIT` 逐字比了一遍——**完全一致**，
连空格都一样，于是排除数据问题。再怀疑 `StrokeLineCap.ROUND` 把 10px 的线画没了（不至于）。
最后写了个一次性小程序把 `create()` 造出来的图元打印出来：

```
Line    layoutBounds=... [0.0,0.0 -> 0.0,0.0]   strokeW=1.75 cap=ROUND
Circle  c=18.0,6.0  r=3.0
Circle  c=6.0,18.0  r=3.0
SVGPath (弧)
```

`Line` 退化成了零长度——坐标全是 0。零长度 + 圆头端点，正好画出截图里那个小方点。

**根因**：属性解析的正则写的是

```java
Pattern.compile("([a-zA-Z]+)=\"([^\"]*)\"")   // 字符类不含数字
```

`x1="6"` 里 `x` 后面紧跟数字 `1`，`[a-zA-Z]+` 在 `x` 处停下、后面要求 `="` 却遇到 `1`，
整个属性匹配失败。于是 `x1/x2/y1/y2` 全部为 0。`<circle>`（cx/cy/r）、`<rect>`（x/y/width/height）
的属性名不带数字，所以只有 `<line>` 坏了——**这解释了为什么只有 git 图标不对**。
顺带一个副作用：退化线把 Group 的包围盒拉到了 (0,0)，让 git 图标的居中比其他图标更歪（见 HB-025）。

**解法**：字符类放开数字：`([a-zA-Z][a-zA-Z0-9]*)=\"([^\"]*)\"`；并补单测 `LucideIconTest`（2 项）：
「每个 glyph 的 `=` 个数 == ATTR 匹配次数」「GIT 的 x1/y1/x2/y2 解析结果」，不再只测「图标节点非空」。

**验证**：图元打印从 `[0.0,0.0 -> 0.0,0.0]` 变为 **`[6.0,3.0 -> 6.0,15.0]`**；场景图上 git 图标恢复为
「竖线 + 两个圆 + 弧」；`mvn -o test` 65 项全绿（63 + 2 新增）。

**同族补充（2026-11-02，做抽屉时又踩到）**：`ELEMENT` 正则只认 `path / line / circle / rect`，
Lucide 里用 `polyline` 的图元（时钟指针、终端的 `>`）被整段跳过——图标只剩一个圆或一根下划线。
现在补了 `polyline` / `polygon`（把 `points="x y …"` 转成 `M/L`，polygon 再补 `Z`）。

**教训**：解析别人家的标记（SVG 属性名允许数字，如 `x1`、`stdDeviation`；图元类型还有 `polyline`/`polygon`）时，
**属性名与图元类型都要按规范枚举一遍**，不能只照抄「当前用到的」。这类 bug 的典型特征就是
「只有用了某一类图元的那个图标坏」。

---

## HB-025 图标恒定偏左上 2px：Scale 挂错了节点（HB-015 复发）

**类型**：布局与几何

**现象**：活动栏里每个图标都比按钮中心偏左上 1.5–2px，肉眼能看出「上面挤、下面空」。

**排查过程**：量像素得到 message 墨迹中心 (30.0, 99.5) / 按钮中心 (31.5, 101.5)、settings (29.5, 841.5) / (31.5, 843.5)
——两个图标偏移量一致（≈ −1.5、−2.0），说明是系统性的，不是某个图标画歪。
同时从图元打印里看到 `Group.getLayoutBounds()` 报的是 `width=21.875`（24 栅格单位），而实际画出来的墨迹只有 16.5 宽：
**布局量到的尺寸和眼睛看到的尺寸不是一个**。

**根因**：`LucideIcon.create()` 把 `Scale(size/24)` 加在**返回的那个 Group 自己身上**。JavaFX 布局
（这里是 Button 用 `layoutBounds` 居中 graphic）**不计节点自身的变换**——正是 HB-015 记过的那条。
于是皮肤按 24 栅格的 21.875 宽去量、按 12 栅格中心去对，而实际绘制是绕 (0,0) 缩到 0.833，
12 栅格中心被映射到 10，结果整体再向左上跑约 2px。

原型语义是「居中一个 20×20 的 svg 视口盒」，不是「居中墨迹包围盒」——两者必须区分。

**解法**：`create()` 返回一个**定尺寸容器**（Pane，min/pref/max = size）把带 Scale 的 Group 放在 (0,0)，
让布局量到的是 `size×size` 的视口盒，缩放只影响绘制、不影响被量到的尺寸。

**验证**：`prefWidth/prefHeight` 由 24 栅格的 21.875 变为 **20.0**；场景图上墨迹中心与按钮中心对比——
message `(23.5,101.5)` / `(23.5,101.5)`、settings `(23.5,843.5)` / `(23.5,843.5)`、git `(1399.5,63.5)` / `(1399.5,63.5)`
**完全重合**；folder 差 0.5px（该图形墨迹本身在 24 栅格里就不是整像素对称）。

**教训**：HB-015 已经踩过一次「layoutBounds 不含自身变换」，这次换了个形式复发。
**判定式**：只要一个返回给外层的节点自己带 `transform`，它的 `layoutBounds` 和肉眼尺寸就一定不一致——
必须把变换下沉到子节点，或者在返回节点外面套一个定尺寸容器。

---

## HB-026 子节点的不透明背景盖住了父节点的 border

**类型**：样式与主题

**现象**：标题栏底部 1px 分割线在中间正常，**一到右侧三枚系统按钮下面就断掉**，断掉的长度正好是按钮区 132px
（实测线色只覆盖 `x=0..1291`，从 1292 起消失）。

**排查过程**：先量线段范围 → 断点 1292 与「1424 − 3×44」完全吻合 → 锁定是按钮画的。
再比对原型：同一行 `#2A2C33` 是 0..1439 **连续**的，说明原型里线是穿过去的。

**根因**：`.f-title-button` 的常态背景是**不透明**的标题栏底色（`-fx-fablecode-title-button-background` = `#1C1D22`），
而按钮 44×40 撑满标题栏高度。JavaFX 里子节点绘制在父节点的 background **和 border 之上**，
于是按钮把父级那条底边压掉了。原型 `.win-btn{background:transparent}` 是透明的，线自然透得出来。

**解法**：`.f-title-button` 常态背景改 `transparent`，只让 `:hover` / `:pressed` / 关闭红底去画背景。
连带删掉因此失效的 `-fx-fablecode-title-button-background` token 与 `FxThemeColors.titleButtonBackground()`
（原型 `.win-btn` 本来就没有「常态底色」这个概念）。

**验证**：场景图 `y=39` 一行的 `#2A2C33` 覆盖 **x=0..1423 共 1424 像素**（修复前只到 1291），
三枚系统按钮下方连续；悬停/按下/关闭红底仍按 `:hover`/`:pressed` 规则生效。

**教训**：「线的某一段没了」优先怀疑**压线的那个节点**，而不是线本身：把断点坐标换算成布局常量
（这里 1424 − 132 = 1292）几乎是立刻能定位的。另外从浏览器搬样式时，`background:transparent` 这种
「不画就没颜色」的默认值要显式保留，别顺手给个子节点上了不透明底色。

---

## HB-027 行内 setStyle 盖住样式表：按钮字号在 CSS 里改不动

**类型**：样式与主题

**现象**：状态栏按钮（原型 `.sb-btn`，字号 11.5）渲染出来明显比旁边的状态文字大一号。在 CSS 里写
`.fx-status-logs { -fx-font-size: 11.5px; }`（当时的类名，现已改成 `.fx-status-btn`）完全无效，字号仍是 13。

**排查过程**：先确认 CSS 有没有被选中（用离屏 dump 打印 `lookup` 拿到的节点，样式类确实挂上了），
再打印节点的 `getStyle()`：

```
style=[-fx-font-size: 13.0px;]
```

`getStyle()` 是**行内样式**，不是样式表。源头是 `FButton.applySize()`：

```java
setStyle("-fx-font-size: " + size.fontSize() + "px;");
```

**根因**：JavaFX 的样式来源优先级是 user-agent < **代码设值** < 样式表 < **行内 style**。
行内 style 永远赢，所以只要组件自己写了 `-fx-font-size`，任何 `.css` 里的字号都进不来——
而且没有任何告警，看起来「CSS 里明明写了」。

**解法**：不去 CSS 里改字号，而是给尺寸档补一档正确的值
`Size.TINY(20, 11.5, "f-button-tiny")`（对应原型 `.sb-btn` 的 `height:20 / font-size:11.5`），
并在 `applySize()` 上写明「尺寸档是字号的唯一真源」。CSS 只负责原型里 CSS 独有的属性
（`-fx-graphic-text-gap`、圆角、颜色、光标）。

**验证**：离屏 dump 三个状态栏按钮 → `h=20.0 font=11.5 gap=5.0 icon=13x15 cursor=HAND`；
与原型同区域并排比字：墨迹高度两边都是 **13px**。

**教训**：**组件只要用 `setStyle` 写尺寸或颜色，CSS 就成了「看起来能改、实际改不动」的假接口**。
要么彻底走样式类，要么把行内值当唯一真源并在代码里写死这条注释——否则每改一次外观都要重踩一遍。
判定式：CSS 改了没生效 → 先 `print(node.getStyle())`，别急着加 `!important` 式的特异性。

---

## HB-028 还原组件只抄了配色：`.sb-btn` 少了图标、两个按钮和 `.on` 态

**类型**：API 语义

**现象**：原型状态栏右侧是三个 `.sb-btn`（Logs / Activity / Git，每个都是 13px 图标 + 文字 + `.on` 高亮），
我们的状态栏只有一个**纯文字** `Logs`，悬停/选中态都没有，字号还大一号（见 HB-027）。

**排查过程**：把原型里的证据逐条抄出来对照，而不是只看截图「差不多像」：

| 项 | 原型原文 | 当时的实现 |
|---|---|---|
| 结构 | HTML 三个 `<button class="sb-btn">`：`#sbLogs` / `#sbDrawer` / `#sbGit` | 只有一个 |
| 图标 | `.sb-btn svg{width:13px;height:13px}`，`gap:5px` | `graphic=null`，`gap` 默认 6 |
| 字号/高度 | `font-size:11.5px; height:20px` | 13 / 20（字号来源见 HB-027） |
| 常态色 | `color:var(--text-3)` = `#71757F` | 对 |
| 悬停 | `background:var(--raised); color:var(--text)` | 对 |
| 按下 | `background:var(--sunken)` = `#121317` | 用了 `surface-pressed` `#2E313A`（浅一档） |
| 选中 | `.sb-btn.on{background:var(--accent-soft); color:var(--accent-text)}` | 没有 |
| 行为 | `js/04-shell.js`：Logs＝打开抽屉切 Logs；Activity＝开合抽屉；Git＝开合右栏；`.on` 跟着**可见性**走 | 只有 Logs 一个动作 |
| 光标 | `cursor:pointer` | 靠 `.f-button` 继承（实测是 HAND，但换个容器就丢） |

顺带发现原型状态栏右侧**没有**版本号之类的标签，而我们塞了一个 `JavaFX 27`——凭空多出来的元素。

**根因**：上一轮做 `FButton.Variant.BARE` 时，只把「有没有底色」这一个维度对齐了，
把它当成了「配色问题」而不是「组件还原问题」：结构（几个按钮）、图标、间距、`.on` 状态、行为语义
全都留在原地。**变体对了 ≠ 组件对了**。

**解法**：
1. `Workbench.statusButton(glyph, text, action)` 统一构造：`BARE` + 13px 图标 + `Size.TINY`（20/11.5）
   + 样式类 `fx-status-btn`（`-fx-graphic-text-gap: 5`、圆角 4）。
2. 三个按钮按原型语义接线；`.on` 由 `drawer.collapsedProperty()` / `rightPanel.collapsedProperty()`
   驱动（跟着真实可见性，而不是跟着点击动作），与原型 `setDrawer()` / `setPanelRight()` 同构。
3. `.f-button-bare` 补 `-fx-cursor: hand`（显式，不靠继承）、按下改 `-fx-fablecode-sunken`。
4. 删掉原型里不存在的 `JavaFX 27` 标签；右侧按钮组间距 4 → 12（原型 `.statusbar{gap:12px}`）。

**验证**（离屏 dump + 与原型同区域并排）：

```
Logs      h=20.0 font=11.5 gap=5.0 cursor=HAND on=false bg=transparent text=#71757F
Activity  h=20.0 font=11.5 gap=5.0 cursor=HAND on=true  bg=#7B7FF624   text=#B9BCFF
Git       h=20.0 font=11.5 gap=5.0 cursor=HAND on=false bg=transparent text=#71757F
```

按钮间距 12、右内边距 8（原型 `padding:0 8px 0 12px`）；与原型并排比字，墨迹高度同为 13px。

**教训**：还原一个组件要按**「CSS 里的每一条声明 + HTML 里的每一个实例」**逐条对表，
而不是「先找最像的组件、把颜色调对」。只对颜色不对结构，会得到「用了正确变体但整体还是不像」的结果——
而这种偏差没法靠看一眼截图发现，只能靠对着 CSS/HTML 原文点条数。

---

## HB-029 点一下按钮就多出焦点边框：`:focused` 不等于「鼠标焦点」

**类型**：样式与主题

**现象**：状态栏的 `.sb-btn` 平时干净，**一旦点过它，就多出一圈 1px 的紫色边框**并一直挂着（直到点别处）。
原型里 `.sb-btn{border:none}`，鼠标任何状态都没有描边，只有键盘 `:focus-visible` 才给 `outline`。

**排查过程**：先确认边框来源不是 hover —— 悬停时是 `-fx-background-color: fill`，没有边框色变化。
再看基础规则：

```css
.f-button:focused { -fx-border-color: -fx-fablecode-control-focus; }
```

`.f-button-bare` 只覆盖了 `:hover` / `:pressed`，没管 `:focused`，于是**点击 → 焦点 → 边框**。
真实窗口里打印伪类状态可以确认：鼠标点击后是 `[focused, focus-within, ...]`，**没有 `focus-visible`**。

**根因**：浏览器里「鼠标点击」和「键盘导航」是两种焦点（`:focus` / `:focus-visible`），
JavaFX 从 19 起也提供了 `:focus-visible`，但组件写 CSS 时习惯性地只写 `:focused`，
于是把「键盘可达性提示」也贴到了鼠标点击上。工具位按钮本来没有边框，这个焦点框就成了凭空多出的装饰。

**解法**：BARE 变体按「键盘才显示焦点」处理，顺序不能反（两者特异性相同，后写的赢）：

```css
.f-button-bare:focused { -fx-border-color: transparent; }      /* 鼠标点击：无边框 */
.f-button-bare:focus-visible { -fx-border-color: -fx-fablecode-control-focus; }  /* 键盘：仍然可见 */
```

**验证**：离屏伪类模拟 —— 常态透明、`:focused` 透明、`:focus-visible` 为 `#7B7FF699`；
真实窗口（`opacity=0`）里 `requestFocus()` 后 `pseudo=[focused, focus-within]` 且 `border=0x00000000`，
默认变体按钮仍是 `0x7B7FF699`（不受影响）。

**教训**：凡「边框/描边」类样式，先问一句**这个状态是鼠标来的还是键盘来的**。
JavaFX 的 `:focused` 是两者的并集，把可访问性提示写进 `:focused`，代价就是鼠标操作会留下视觉残留。

---

## HB-030 状态栏按钮看着没居中：border 又吃掉 1px

**类型**：布局与几何

**现象**：状态栏右侧三个按钮视觉上偏下，上边空 3px、下边只空 1px（栏高 24、按钮高 20）。

**排查过程**：离屏打印几何：

```
statusbar y=868.0 h=24.0 | actions y=869.0 h=23.0 | button y=871.0 h=20.0 | top=3.0 bottom=1.0
```

`actions` 只有 23 高，比状态栏少 1 —— 因为 `.f-status-bar` 上有 `-fx-border-width: 1 0 0 0`。
再量原型对照（把 `.sb-btn` 临时涂红取盒）：状态栏 24、按钮 20、**上 3 下 1**，与我们一致。

**根因**：**JavaFX 的 border 属于 insets**（HB-022 记过一次），24 扣掉顶部 1px 只剩 23；
20 高的按钮居中到 23 里是 1.5，取整后变成 3/1。原型是 `border-box` + `align-items:center`，
它的 3/1 是同一个数学结果；但「看起来没居中」这件事与原型一致，不等于它就是对的——
栏高 24、按钮 20，人眼期望的是 2/2。

**解法**：顶部分隔线不再用 border，改成**背景层**（HB-023 的层序：线在下、底色在上）：

```css
.f-status-bar {
    -fx-background-color: -fx-fablecode-border, -fx-fablecode-control-background;
    -fx-background-insets: 0, 1 0 0 0;   /* 底色让出最上面 1px，线就从缝里透出来 */
}
```

内容高度回到 24，按钮居中即 2/2。

**验证**：离屏几何 `statusbar h=24.0 | button h=20.0 | top=2.0 bottom=2.0`；
场景图采样 `y=868` 仍是单像素 `#2A2C33`（分隔线还在），`y=869..891` 为底色 `#1C1D22`。

**教训**：「容器有边线」这件事在 JavaFX 里会连着扣两次账——**内容尺寸**（insets）与**居中位置**（半像素取整）。
凡是「固定高度 + 内部元素要严格居中」的容器，边线一律用背景层或覆盖层画，别用 border。
重复出现说明这不是偶发：**HB-022 是同一个根的第一次**，下次见到 `border-width` 先想 insets。

---

## HB-031 展开右栏时左栏和页签跟着跳：HBox 按比例抢所有子项

**类型**：布局与几何

**现象**：点状态栏 `Git` 展开右栏，**左边内容面板明显变窄、页签整体左移**，看着像整块界面在晃。

**排查过程**：离屏打印每一列的 x / 宽（`applyCss + layout` 后取 `localToScene`）：

```
== 收起右栏 ==
  .f-side-panel-left  x= 48.00 w= 247.00      ← 本该 256，已经少了 9
  .fx-center          x=295.00 w=1081.00
  .f-tab              x= 295.00 w= 114.00
== 展开右栏 ==
  .f-side-panel-left  x= 48.00 w= 175.00      ← 又少 72
  .fx-center          x=223.00 w= 945.00
  .f-side-panel-right x=1168.0 w= 208.00      ← 本该 288
  .f-tab              x= 223.00 w= 114.00     ← 页签跟着左移 72
```

再量各列 `minWidth / prefWidth`：

```
center       min=131  pref=1083
leftPanel    min=0    pref=256
rightPanel   min=0    pref=288
```

**根因**：中央区的 **pref 宽度被内容撑到了当前分配宽度**（1083）——会话正文是 `ScrollPane(fitToWidth)` 套 `TextFlow`，
它们的 `prefWidth` 会跟着上一次分配的宽度走。于是 HBox 的总 pref（48+256+1083+288+48 = 1723）**远超窗口 1424**，
HBox 进入「收缩模式」，而收缩是在**所有** `pref > min` 的子项之间按比例分配——
左右面板的 `minWidth` 是 0（`setMinWidth(0)`），于是它们被当成可压缩的弹性列，一起被抢走几十像素。
`setHgrow(center, ALWAYS)` 只决定「多出来的宽度给谁」，**完全管不了「不够时从谁身上扣」**。

**解法**（两条一起，缺一不可）：

1. **中央区 pref 归零**：`center.setPrefWidth(0)`——宽度永远等于「剩余空间」，pref 不参与分配，HBox 不进收缩模式。
2. **面板宽度钉死**：`FSidePanel` 的 `min/pref/max` 都设成默认宽（左 256 / 右 288），
   即使真的空间不足也动不了它（接 `FSplitter` 时只放开 `max` 与拖动改 `pref`，策略不变）。

**验证**：离屏复量 —— 收起 / 展开两态下左栏都是 `x=48 w=256`、页签都是 `x=304 w=114`，
右栏 `w=288`、中央区 `1072 → 784` 且多次 `layout()` 结果不变；截图采样 `y=300` 的列边界两态**完全一致**
（0..46 活动栏 / 47 分隔线 / 48..302 左面板 / 303 分隔线 / 304 中央区）。

> **注（2026-11-16）**：活动栏现宽 44（与主窗 / 子窗关闭按钮同宽，宽度真源 `-fx-fablecode-activity-width`）。上面 `x=48`、`0..46 活动栏` 是 48 px 时期的历史实测事实，原样保留，不改写当时的数值；当前几何以 UI_DESIGN §3.2 与本节下方 44 宽口径为准。

**教训**：`Hgrow` 只管「变宽」，**「变窄」属于另一套规则**——容器总 pref 超标时，HBox/VBox 会向所有
「pref > min」的子项按比例开刀。所以要表达「这一列宽度固定」，必须把 `min` 也钉住，光设 `pref` 不够；
而「吃剩余空间的弹性列」要把自己的 `pref` 压到 0，否则内容会通过 `prefWidth` 反向污染整条宽度分配。
互相给 `prefWidth` 记账的容器（ScrollPane + TextFlow + fitToWidth）尤其容易这样。

**2026-11-06 延伸（960 宽复核）**：同一机制在**行内**小容器上又踩了三次——输入器操作栏、
文件页签面包屑行、设置页的「说明 + 控件」行。行内总 pref 比可用宽超出 8~50px 时，
HBox 按 pref 比例把**每个**子项各削一点，于是 `Send` 变「Se…」、`Copy path` 变「Copy ...」、
分段控件变「E… W… I… De…」。行内的解法与列不同：**固定文案的控件 `setMinWidth(USE_PREF_SIZE)`**，
把不足的宽度全部压给可省略的文本（快捷键提示、语言/编码这类辅助信息，空间不够就整条隐藏），
而不是让每个控件都损失一点、看起来全都坏了。

---

## 复用到的排查手段

1. **先开追踪日志，别靠肉眼猜**：原生问题开追踪（打印命中码、消息序列、样式位），
   绝大多数「疑似框架 bug」都能在日志里直接看到答案。
2. **探针必须能自证**：像素/时序类测量一律留「当时的画面」；打印**实际生效**的值
   （`GWL_STYLE`、解析后的 `Background`），不要靠「我传了哪个参数」推断。
3. **颜色结论读解析值**：JavaFX 的颜色断言挂真样式表读 `getBackground()`，
   截图深浅在缩放环境下不可靠。
4. **状态机类问题先抄旧实现**：涉及 `WM_*` / `HT*` 时先把旧代码的分支逐条读一遍，
   别自创「更合理」的语义。
5. **交互类验证用真实输入**：合成鼠标事件驱动不了原生模态循环；
   命中码对不代表动作会发生（要看窗口真的动了没有）。
6. **改完立刻写一条能抓住旧行为的用例**：CSS 三态、命中掩码这类，
   用例读的是解析值/返回值，改坏了立刻红。

---

## HB-032 在 `.root` 写 `-fx-font-size` 会让全站文字重排

**类型**：样式 / 渲染

**现象**：样式重构时给 `.root` 加了一行 `-fx-font-size: 13px`（想给全站一个字号基准），
24 个离屏场景里有 7 个出现成片文字差异：右栏分支行、`Source control`、会话头、Git 分组标题全部变样，
但肉眼看两张图像是同一张。消息正文、设置页却完全不变。

**排查过程**：先用逐像素掩膜定位（红色区域正好圈住右栏与会话头的文字），确认不是布局位移；
再单独回退这一行重出图，10287 px 的差异降到 2805 px，剩下的都能对上已知 token 改动。

**根因**：JavaFX 的字体是 `Font` 对象。只设 `-fx-font-size` 时，CSS 会用**默认字体族**重新构造 Font，
`Font.getDefault()` 与 Modena 实际使用的族之间存在细微栅格差异（同一字号、不同 hinting），
于是每个字形都重画一次。它不影响布局尺寸，所以截图尺寸与位置全对，只有抗锯齿像素在变。

**解法**：不覆盖根字号。`typography.css` 里只写注释说明原因，字号统一走 `.f-type-*` 档位；
真要统一根字号，需要按 §16.6 走原型流程并重新取一次全站视觉基线。

**验证**：回退该行后，除预期的 token 变化外 24 场景零差异；`CssIntegrityTest` 的字号白名单防止有人再随手加值。

---

## HB-033 `lookupAll` 在首次布局前找不到动态生成的行

**类型**：验收工具 / 布局时序

**现象**：给离屏截图加 `-Dfablecode.shot.force=.f-tab:pressed` 后，pressed 态始终拍不到，
日志里 `matched=0`；`.f-tab` 明明在界面上。

**排查过程**：把 force 放在 `applyCss()` 之前、之后都试过，命中数都是 0；打印根节点确认是 `BorderPane`、
子节点也都在。直到在 `layout()` 之后再查找，才命中 4 个页签。

**根因**：页签、列表行、表格行是**布局期**才由容器生成的（组件在 `layoutChildren` / 首次布局时建行），
构造完成时场景图里还没有这些节点。CSS 的 `lookupAll` 只在现有节点上匹配。

**解法**：`FxApp.renderOffscreen` 的顺序改为 `applyCss → resize → layout → force → applyCss → layout → snapshot`：
先完成一次布局让行存在，再置伪类，然后重新应用 CSS 让状态生效。

**验证**：`-Dfablecode.shot.force=.f-tab:pressed` 拍到 `#121317`（sunken），
`.f-table-row:hover` 拍到 `#1A1B1F`（canvas + 1.5% 白），与原型取值一致。

---

## HB-034 面板一启动就被压到最小宽度：宽度监听的第一次值是 0

**类型**：布局 / 事件时序

**现象**：接上面板拖拽后，默认场景（左 256 / 右 288）变成 220 / 240，
消息列变宽、页签左移；但没人拖过面板，代码里也找不到写死 220 的地方。

**排查过程**：先量面板右缘——命中带强调线在 x=267（48+220-1），确认宽度真的是 220。
再把 `clampPanelWidths()` 的入参打印出来，发现它在**场景宽度还是 0** 的时候被调用了一次：
`free = 0 - 96 = -96`，动态上限算成负数，`Math.max(min, ...)` 于是把面板夹到最小值。

**根因**：`root.widthProperty()` 在首次布局前会先报 0（或中间值）；
`leftPanel.collapsedProperty()` 的初始化监听也会在此时触发夹取。
夹取逻辑只会缩小、不会放大，所以那一次 0 宽度的计算是**永久生效**的。

**解法**：`clampPanelWidths()` 在 `root.getWidth() < 900`（最小窗口宽 960 的对齐值）时直接返回；
宽度监听保留，但同样只在有效宽度时调用。真正的夹取由拖动、面板开合与窗口缩放触发。

**验证**：24 个场景默认截图恢复为逐像素零差异；960 宽下把两侧拖到 360，右栏先被夹到 240、左栏再被夹到约 304，
中央区维持 320，没有重叠。

---

## HB-035 设置页表格无限变宽：列宽反过来撑大了表的 minWidth

**类型**：布局 / 反馈回路

**现象**：打开 Settings → Agents，Agent 表格越来越宽（窗口宽 1424 时也能涨到远超内容列宽），
横向滚动条出现后仍继续长；切回别的页签再回来，宽度已经很大。

**排查过程**：表格宽度是 `FTable.applyWidths()` 从 `getWidth()` 算出来的，先怀疑是布局多跑了几轮。
在离屏模式里连跑 6 次 `applyCss + layout`，宽度稳定在 792，没有复现——说明单靠重复布局不触发。
于是换一种验证：临时让 `computePrefWidth()` 返回 5000（模拟「pref 比父容器大」），
修复前表格立刻跟着变宽，修复后仍然钉在 788。差异点就在**单元格的 minWidth**：

```
setCellWidth(cell, width):
  cell.setMinWidth(width)   ← 问题
  cell.setPrefWidth(width)
  cell.setMaxWidth(width)
```

**根因**：`minWidth` 是会被父容器沿用的硬约束。设成列宽后，行 / 表 / 设置页的最小宽度都变成了「当前算出的总宽」；
设置页在 `ScrollPane(fitToWidth=true)` 里，内容最小宽度一变大，视口就不再能把它压回去，
下一次布局 `getWidth()` 拿到更大的值 → 列宽更大 → minWidth 更大，形成正反馈。
`pref` 本来也会被父容器覆盖，只有 `min` 不会。

**解法**：
1. `FTable` 构造里 `setMinWidth(0)` + `setMaxWidth(Double.MAX_VALUE)`——宽度只由父容器驱动，pref 不再参与；
2. `setCellWidth` 只锁 `pref` / `max`，`minWidth` 一律归 0。

**验证**：settings 五个状态（normal / empty / readonly / dirty / invalid）与修复前逐像素一致；
临时注入 `prefWidth=5000` 后表格仍保持 788（与上方配置行等宽），不再溢出。

---

## HB-036 拖动列宽时多出一条竖线：强调线画在了把手自己身上

**类型**：样式 / 坐标换算

**现象**：拖 Agent 表格的列宽把手时，列线左边约 10px 处同时出现一条深色竖线，
松手后消失；列宽其实拖对了，只是看起来「有两条线」。

**排查过程**：先用离屏截图 + 强制伪类把强调态拍下来，再逐像素扫表头：
灰色列线在 x=606，强调线却落在 x=594，正好差 12px。12 = 单元格右内边距 10 + 边框 1 + 半像素取整。
后来把表头内边距从单元格移到文字标签上，差值从 12 降到 2——**剩 2px 是把手自身 translate 与
background-insets 的换算误差**，再调数值只能把误差挪到另一侧。

**根因**：强调线是画在「把手」这个独立节点上的。把手要经过
「StackPane 对齐 → 单元格 padding → translateX → background-insets」四道换算，
任何一处四舍五入都会让它和单元格的 1px 右边框（真正的列线）差 1-2px；
线宽一变动（1px 悬停 / 2px 拖动）误差还会变。

**解法**：强调线不再画在把手上，改为把 `:resizing` 伪类置在**表头单元格**上，
CSS 直接把单元格自己的 1px 右边框染成强调色（`.f-table-head-cell:resizing`）——
线就是列线本身，位置天然重合。把手退回纯透明命中带。
顺带把表头内边距从单元格移到 `.f-table-head-label`，避免把手被 padding 推进来。

**代价**：强调线是 1px（原型是 2px）。换来的是「永远压在列线上」，不会再错位。

**验证**：强制 `:resizing` 截图，强调色像素落在 x=606（与常态列线同一像素），周围没有第二条线；
常态截图与修复前逐像素一致；`mvn -o test` 69 项通过。

---

## HB-037 拖动列宽时后面几列在抖：逐列 floor + 每次都重设所有列

**类型**：布局 / 取整与重排

**现象**：拖 Agent 表格第一列时，后面几列的文字、开关会左右微抖（不是跟着整体平移的那种移动，
是原地的 1px 来回跳），松手后恢复。

**排查过程**：把宽度算完的结果逐步打印出来模拟拖动：

```
step=0 widths=[191, 111, 303, 95, 96]
step=1 widths=[207,  95, 303, 95, 96]
step=2 widths=[223,  79, 303, 95, 96]
```

第 2/3/4 列宽度没变——说明计算本身是稳的，问题出在「照样给它们写了一遍 prefWidth」。
再看取整方式：每列各自 `floor`、末列吃余量，被拖的两列取整变化会让末列宽度跟着 ±1px。

**根因**：
1. `applyWidths()` 对每一列都调用 `setPrefWidth`，即使宽度没变——每次拖拽事件都让整表重新布局，
   未受影响的列也被卷进来，连续事件之间 1px 的取整差来回交替，看起来就是抖。
2. 末列用「总宽 − 前面各列 floor 之和」，所以前面任意一列的取整都会改变末列宽度。

**解法**：
1. 列边界改成「累计宽度的四舍五入」：`boundary[i] = round(cumulative[i])`，末列边界固定为总宽。
   边界只由权重决定，拖第 i 列时 i+1 之后的边界完全不动。
2. 记一份 `appliedColumnWidths`，宽度没变就跳过，不碰节点（也就不会触发重排）。

**副作用**：默认列宽分布与旧算法差 ≤1px（Endpoint / Default 的边界右移 1px），属取整口径变化。

**验证**：模拟拖动第 0 列 7 步，第 2/3/4 列全程保持 303 / 95 / 96；settings 五个状态里只有
那 1px 边界所在的矩形有差异，其余逐像素一致；`mvn -o test` 69 项通过。

---

## HB-038 抽屉拉不动：CSS 写死高度压过了 Java 的 setPrefHeight

**类型**：样式优先级 / 尺寸真源

**现象**：抽屉上缘有命中带、hover 也能看到强调线，但上下拖动毫无反应，抽屉始终 200 高。

**排查过程**：用合成事件拖动命中带并打印 `getLayoutBounds().getHeight()` 与 `getPrefHeight()`：

```
step=1 dy=-4  drawerH=200.0 prefH=204.0
step=2 dy=-8  drawerH=200.0 prefH=208.0
step=3 dy=-12 drawerH=200.0 prefH=212.0
```

`pref` 在变、实际高度不动——说明拖拽逻辑没问题，是布局把实际高度钉住了。查 `.f-drawer` 的样式：

```css
.f-drawer { -fx-min-height: 200; -fx-pref-height: 200; -fx-max-height: 200; }
```

**根因**：JavaFX 的 CSS 来源优先级是 USER_AGENT < USER < AUTHOR < INLINE。
`setPrefHeight()` 属于 USER，样式表属于 AUTHOR——**CSS 会盖掉 Java 的 setter**。
`FDrawer` 在构造里设了三档高度，样式表里又写死 200，拖动改了 pref 也被 CSS 压回 200。

**解法**：
1. 删掉 `.f-drawer` 里的三行高度，尺寸只由 `FDrawer` 管理（140 / 200 / 320）。
2. `setDrawerHeight()` 让 `minHeight` 跟着目标高度一起走：VBox 空间不足时会先把最后一个子节点压到
   `minHeight`，只改 `prefHeight` 会被压回 140。
3. 默认 `minHeight` 取 200（不是 140），否则一启动就被压到 140。
4. 中央区高度变化时把抽屉夹回动态上限，避免窗口变矮后抽屉顶掉消息区。

**验证**：合成拖动 20 步，抽屉高度 200 → 204 → … → 236 连续变化；drawer / standard / git 三个场景截图与修改前逐像素一致。

---

## HB-039 图标「消失」：LucideIcon 只挂了调用方给的类，没有兜底颜色

**类型**：样式 / 组件默认值

**现象**：空页签页的两个按钮只显示文字、左侧一块 15px 空白；面板标题栏的 ＋ / 刷新、页签栏的 ＋ / …、
工具栏里的若干图标也时有时无。看着像「部分 SVG 缺失」。

**排查过程**：先怀疑图元解析（`FILE_CODE` 的路径带圆弧），但 `PLUS` 是最简单的两条 path 也不显示。
再看 `LucideIcon.create()`：

```java
shape.setFill(Color.TRANSPARENT);
if (styleClass != null) shape.getStyleClass().add(styleClass);   // 只挂调用方的类
```

调用方传的是 `fx-button-icon-shape`、`fx-tool-icon`、`fx-tab-icon` 这类类名，而 CSS 里**没有对应规则**；
描边色停留在 JavaFX 默认的黑色，压在深色底上就是「不存在」。空白仍然占 15px，
按钮的图文组因此整体偏移，看起来像「label 没居中」。

**根因**：组件的默认色依赖「调用方一定传了一个 CSS 里定义过的类」，这是一个没有兜底的隐式契约。
同类隐式契约还有：只给形状挂类、不给视口挂 `f-icon`，导致 `.f-icon .f-icon-shape` 的兜底规则也匹配不上。

**解法**：`LucideIcon.create()` 给每个图元追加 `f-icon-shape-outline`，`base.css` 里用**单类**选择器
（0,1,0）给一个默认描边色；调用方的自定义类同特异性、写在后面即可覆盖。这样：
- 没传类 → 用默认正文色，图标可见；
- 传了已定义的类（如 `.fx-activity-icon`）→ 覆盖默认；
- 传了未定义的类 → 退化为默认色，而不是消失。

**验证**：空页签（临时场景）、permission、settings 三处截图，按钮图标、面板工具图标、页签工具图标全部出现；
按钮图文组水平居中（左右留白差 ≤1px）；`mvn -o test` 69 项通过。

**教训**：组件给节点挂样式类时，必须有「类没定义也不至于不可见」的兜底，否则缺失是静默的。

---

## HB-040 页脚横线上移 16px：JavaFX 没有 margin，别用 padding 顶

**类型**：样式 / 布局等价

**现象**：Settings / Agents 里，5 个 mini 按钮行下方那条分隔横线紧贴按钮行；原型里它应该在按钮行下方 16px。

**排查过程**：先确认原型该区域是**两个块**（`.settings-toolbar` + `.settings-foot`），横线是 foot 的 `border-top`；
JavaFX 也是两个 HBox，结构没错。逐段量间距：`表格底 →12→ 按钮行(24) →?→ 横线(1) →14→ Cancel/Save(32)`，
原型在 `?` 处有 `margin-top:16px`，JavaFX 的 `page` 是 `-fx-spacing:0` 且 `add(foot(true))` 没有 `VBox.setMargin`。

**根因**：JavaFX CSS **没有 `-fx-margin` 属性**，原型 `margin-top` 的等价物是父容器的布局约束
`VBox.setMargin`。`.fx-settings-foot` 已正确写了 `border-top:1px` 与 `padding-top:14`，唯独外层 16px 没搬过来。

**第一版容易改错**：把 16px 加进 `-fx-padding`（写成 `30 0 0 0`）。border 画在节点上边缘、padding 在 border 内侧
（HB-022），改 padding 后横线**原地不动**，「线 → 内容」却从 14px 变成 30px —— 两头都错。

**解法**：在调用点 `VBox.setMargin(foot, new Insets(16,0,0,0))`，把整个节点（含 border）一起下移。
注意 `foot()` 被 Agents / Logging 共用、About 是独立 footer，必须三个调用点逐个声明，不能写进 `foot()` 内部。

**验证**：`Px` 扫 `#2A2C33` 线色，修改前 y=452、修改后 y=468（差 16）；`Crop` 裁 foot 带平移对比 `DIFF 0`；
掩膜差异只落 foot 带；`standard` 零差异；960×640 / 125% / 150% 复核；69 项测试通过。

**教训**：原型 `margin-*` 在 JavaFX 里没有同名 CSS 属性，必须映射到父容器布局约束；
`border` 在 insets 外层，padding 管不到 border 的位置。

---

## HB-041 面板滚动条压在拖拽命中带下；滑块被两层内缩挤成 2px 细线

**类型**：交互命中区 / 样式继承

**现象**：左面板（工作区 / 会话列表）的纵向滚动条点不动——鼠标按下去变成拖面板宽度。
另一处：全框架滚动条看着像一根 2px 的细线，原型是 6px 的胶囊滑块。

**排查过程**：
1. 用 CDP 量原型的几何：`.tree` 盒子 `[48,293]`、滚动条槽位 `[283,293]`、命中带 `[294,303]`，
   滚动条**整条在命中带下**（重叠 9px）。原型注释写着「右内边距 10px = 命中带 9 + 边框 1」，
   但 Chrome 的滚动条画在 **padding 之外**，`padding-right` 只是把内容推离滚动条，
   条本身仍贴着面板右缘 —— 那条 v2.13 的「修复」其实一直是错的。
2. JavaFX 侧同构：`ScrollPaneSkin` 也把竖直条画在 `ScrollPane` 的 padding 之外，
   给 `.f-scroll-pane` 写 `-fx-padding: 0 10 0 0` 实测条**不动**（只把视口推窄）。
3. 滑块细：`base.css` 里 `.scroll-bar{-fx-padding:2}` 与 `.thumb{-fx-background-insets:2}` 两处内缩叠加，
   10px 轨道实际只画出 `10-4-4=2px`。

**第一版改错的地方**：把 10px 让位加到**整个视图**（`.fx-workspace-view`）上，滚动条确实挪开了，
但面板头、分支栏、每一行都跟着左移 10px，右侧凭空多出一条空白带——「间隙加大」，被用户直接否掉。

**解法**：
- 让位给**滚动容器**，不是视图：原型 `.tree` / `.session-list` 用 `margin-right:10px`（原来的
  `padding-right:10` 改成 0）；JavaFX 用 `.f-side-panel-left .fx-workspace-tree` / `.fx-sessions-view`
  的 `-fx-padding: 0 10 0 0`（面板头与分支栏不受影响）。
- 同步把**内容自身**的右内边距减 10px（文件树行 `Insets(0,12,0,…)` → `(0,2,0,…)`、`.fx-session-list`
  `4 8` → `4 0`），文字 x 坐标与改动前逐像素一致：滚动条是挪进原有空位，不是挤出一块新空白。
- 滚动条：`.scroll-bar{-fx-padding:0}`，`.thumb{-fx-background-insets:2;-fx-background-radius:3}`
  → 轨道 10px、可见 6px，与原型 `::-webkit-scrollbar-thumb` 的 2px 透明边框等价。
  `.scroll-bar` 选择器不限定父容器，`TextArea` / `ComboBox` 内部那些也一起收敛（原来露出 14px 的 Modena 条）。

**验证**：原型 CDP 量得槽位 `[283,293]` vs 命中带 `[294,303]`，重叠 **0px**；行盒 `[54,283]` 与改动前一致。
JavaFX 生产态截图滑块像素 `285..290`（6px）、命中带从 294 起；24 个评审场景重跑，差异只剩两类：
滑块由 2px 变 6px、长文件名在 283 处提前 10px 截断（原来压在滚动条下面）。`mvn -o test` 92 项通过。

**同日改判（最终方案）**：上面「让出 10px 槽位」的做法被用户否掉——左栏滚动条与面板边框之间因此多出
一条 10px 空白带，而右栏/中央区的滚动条是贴着边框的，两侧位置不一致，一眼就能看出来。最终做法：
- 滚动条**贴面板内缘**，不为命中带留任何槽位（原型 `.tree` / `.session-list` 回到 `padding:2px 10px 12px 6px`
  / `4px 8px`；JavaFX 撤掉 `.fx-workspace-tree` / `.fx-sessions-view` 的右让 10px，文件树行回到 `Insets(0,12,0,…)`）。
- 改**命中带宽度**避让：左面板 4px（`Workbench.wrapPanel` 按侧别取值，`.panel.left .panel-resizer{width:4px}`），
  右面板仍 9px。4px 只压住 6px 滑块的**外侧 2px**，余下 4px 仍可拖动滚动条；视觉线随带宽调整为
  `-fx-background-insets: 0 0 0 3`。
- 实测（生产态）：滑块 `x=295..300`、面板边框 `303` → 间隙 **2px**，与右侧一致；命中带 `[299,303]`。

**教训**：滚动条不吃 padding，**要挪它只能改容器宽度**；而一旦挪动，就会和「面板内缘的拖拽命中带」
抢同一块地方。真正的旋钮是**命中带宽度**，不是滚动条位置——滚动条该待在边缘，让位的是命中的那几像素。
同一套几何在原型和 JavaFX 里各错了一次，改完两边都要量。

---

## 附：被有意舍弃的历史条目

2026-11-02 与 FableUI 的旧记录合并时，**原 B-001 / B-002 / B-003 / B-005 / B-006 / B-007 /
B-009 / B-010 / B-012 / B-013 十条没有收进来**，原因是它们针对的**那一层代码已经不存在了**：

| 弃用条目 | 涉及的技术 | 为什么不再需要 |
|---|---|---|
| 客户区尺寸 / 分屏丢 1px 边框 | `WM_NCCALCSIZE`、`WM_GETMINMAXINFO` | 系统标题栏由 `EXTENDED` 撤，几何交回 Glass |
| 三枚按钮点不动（两种模式） | `:pressed` 伪类 + Scene 事件过滤器 | 那条伪类坑已收进 HB-007；降级装饰器已删 |
| 关闭按钮处不能缩放 | 自写命中测试的判定顺序 | 命中码与缩放边框是 JavaFX 原生行为 |
| 悬停最大化无 Snap 菜单 | 命中码返回 `HTCLIENT` 而非 `HTMAXBUTTON` | `HeaderBar.setButtonType` 自动给出正确命中码 |
| 标题栏拖不动（回归） | `WM_NCLBUTTONDOWN` 吞掉了 `HTCAPTION` | 拖动不再经过我们的窗口过程 |
| Snap 释放露白底 | `WM_ERASEBKGND` + GDI 画刷 | 该补丁已删；`FillRect` 的教训留在 HB-002 |
| caption 按钮三态状态机 | 手写 `WM_NCMOUSEMOVE/LEAVE/BUTTONDOWN/UP` 状态机 | 已换成 `HeaderBar` 的 JavaFX 事件 + `FTitleBarButton` |
| 首显无淡入 / 重显丢原生支持 | `StageStyle` 选择 + 按 HWND 重装 | 结论已并入 HB-003；重装逻辑随 `nativewin` 删除 |
| 启动闪白（含四条 Win32 否决） | DWM 初始表面、cloak、`AnimateWindow` | 已完整并入 HB-003，这里是唯一保留处（后续上游确认 = JDK-8392595，修在 jfx 27.0.2） |

**保留判据**：问题是否还可能在**当前代码**上复现。
还在 → 收进来（HB-015 / HB-016 / HB-017 就是这样转过来的）；
随那一层代码一起消失 → 只把结论并进相关条目，原文不再保留。



## HB-042 确认框换行提示被视口裁掉：ScrollPane 没声明水平内容偏向

**类型**：布局测量 / 内容偏向 / 首显尺寸。

**现象**：分支确认窗口只有 243px 高，警告末行在正文滚动区外；即使内容很短也出现纵向滚动条。

**排查过程**：在生产入口离屏与真实 owned 窗口复现，测到 ScrollPane 视口 83px、VBox 内容 98px，
警告 Label 高 50px。第一版仅重写 computePrefHeight(width) 按宽度测正文，结果仍为 243px：父 VBox
没有看到水平内容偏向，传入的 width 仍为 -1，最终按无限宽度量成单行。

**根因**：换行正文高度依赖宽度，但 ScrollPane 默认不把正文的水平内容偏向向父布局声明；
首显 shell.prefHeight(width) 丢失有限宽度，内容真正布局后才多出一行。

**解法**：FxDialog 的正文 FScrollPane 声明 getContentBias() = HORIZONTAL，computePrefHeight(width)
扣掉自身左右 insets 后调用 content.prefHeight(contentWidth)，再加上下 insets。窗口高度仍由布局与屏幕上限决定，
不补任意固定高度、不把计算值写入 minHeight。

**验证**：视口和内容均为 98px，总高 258px；探针断言正文完全处于视口内。生产入口离屏 15 项、真窗口 16 项通过，
100% / 125% / 150% 布局与截图；设置编辑弹窗回归；完整测试 154 项（0 失败 / 4 跳过）。

## HB-043 session/prompt 固定 180s 截止误判：界面 Failed，Agent 回合仍在继续

**类型**：ACP 协议时序 / 长请求超时语义。

**现象**：偶尔出现 `session/prompt timed out after 180000 ms` 错误块，但会话继续流式输出、工具继续执行；
标题栏 / 状态栏已变 Failed，Send 按钮从 Stop 恢复为可发送，于是用户可以在旧回合未结束时再发一条。

**排查过程**：先怀疑 UI 在失败后没有停止接收 `session/update`，核对日志发现时间线为：08:38:25
发出 `session/prompt`（id=7），08:41:25.889 请求 future 超时并插入错误块，08:41:26–08:41:28
仍收到多条 `session/update`，随后工具段静默约 108 秒，08:43:16 起继续收到更新。说明 Agent 从未停止，
只是回合时长超过了客户端固定截止时间；超时只是让本地 future 失败，协议层没有取消能力。
响应最终也没有匹配到待处理请求（`pending` 已被移除），因此不会再有 Completed 事件把 UI 拉回 IDLE。

**根因**：`session/prompt` 是时长由 Agent / 模型 / 工具执行决定的流式请求，却被当成普通 RPC 套了
`AcpTimeouts.PROMPT_MS = 180_000` 的绝对截止时间。超时不会终止回合，只会让客户端单方面进入终态；
之后到达的 `session/update` 仍按正常事件渲染，形成「Failed 状态 + 正常运行内容」的分裂。

**解法**：`session/prompt` 不再设固定超时（`AcpTimeouts.NO_TIMEOUT = 0`，`AcpRequestManager` 对
`<= 0` 不注册 `orTimeout`）。终止条件改为显式取消（`session/cancel`）或连接关闭——子进程 stdout EOF /
`AcpConnection.close()` 会把所有待处理请求统一失败，不会无限等待。其它短请求（initialize / session/new /
session/load）仍保留各自超时。

**验证**：`AcpConnectionTest.zeroTimeoutKeepsRequestPendingUntilResponse` 断言零超时请求 150ms 后仍未完成，
收到响应后正常匹配；完整测试 191 项、0 失败、4 跳过。真实慢回合未重新触发（需要模型侧长任务），
但历史日志中的失败时间线已完整复现根因。未提交、未推送。

## HB-045 取消后重发污染旧回合：零超时 prompt 占用串行 worker

**类型**：ACP 请求生命周期 / 取消并发 / 进程回收。

**现象**：`session/prompt` 改为零超时后，Agent 活着但不响应会永久占用 worker；旧实现用全局取消标志，取消后立即重发时，旧回合迟到的 `Completed(cancelled)` 可能结束新回合。

**排查过程**：先尝试把取消标志在下一轮重置，内存 ACP 探针随即复现：第一轮取消后第二轮尚未返回，却收到第一轮的 `Completed(cancelled)`。随后尝试在 UI 端延迟发送，但无法解决服务内部的握手持锁、旧连接通知和 worker `join()` 问题。

**根因**：取消状态按服务而非请求保存；`CompletableFuture.join()` 本身不可中断；连接级通知没有回合世代；关闭和握手还可能在状态锁内等待。取消协议通知不保证 Agent 一定响应。

**解法**：引入请求级 `Round`、客户端 epoch 和单次终态保护。Stop 立即发布一次 `Cancelled`；2 秒宽限期内等待 Agent 收尾，超时调用 `AcpClient.abort()`，关闭请求表并强制终止进程。旧 worker 未退出期间新 prompt 最多排队一条，worker 完成后再串行启动；若连接已中止，保留 sessionId 并使用 `session/load` 恢复。启动与 session/new/load 的 RPC 移出状态锁，取消通知使用专用 I/O executor。

**验证**：`AcpSessionServiceTest.cancelThenResendKeepsRoundEventsScoped` 已验证取消即时反馈、旧 prompt 收尾后才发第二轮、旧回合不产生第二个终态；全量 **196 项、0 失败、0 错误、4 跳过**。仍需真实 Agent 忽略 `session/cancel` 的进程级验证；权限 handler 永久阻塞另记为后续风险。

## HB-044 会话内容增长后停止沉底：皮肤修正 vvalue 被误当作用户上滚

**类型**：JavaFX ScrollPane 皮肤 / 内容布局 / 跟底意图。

**现象**：发送后最初沉底，Agent 长正文、Markdown 重排或输入器长高后滚动条停在底部上方，后续输出不再跟随。

**排查过程**：新增延后 Markdown 布局与视口缩小回归，复现 vvalue 从 1 降至 0.9690821256038648。
第一版仅保护滚动容器 layoutChildren 并在内容高度变化时排队滚底，仍失败。临时堆栈定位到
ScrollPaneSkin$6.layoutChildren → 内容 resize → bounds 监听 → ScrollBar.setValue → updatePosY → onScroll；
内容子树布局不在外层 ScrollPane.layoutChildren 调用栈内。

**根因**：onScroll 将所有非显式程序滚动的 vvalue 变化都当作用户行为；皮肤为保留内容像素位置而同步修正
滚动比例，误把 following 设为 false，排队滚底回调随后按防抢位置规则退出。固定补两帧也无法覆盖全部布局。

**解法**：ConversationView 内容 holder.resize 在 bounds 通知前进入程序化保护；滚动容器布局时也保护
vvalue 并在跟底状态下置底，内容高度变化继续调度布局后沉底。主动发送恢复跟底；用户直接上滚仍通过
vvalue 监听暂停，旧回调继续检查 following，不能借修复重新抢占阅读位置。

**验证**：新增首次长回答溢出、Markdown 代码块延后布局、视口缩小、上滚后继续追加的离屏回归；
已有两帧回调间上滚及未读保留回归继续通过。全量 195 项、0 失败、4 跳过；真实 Agent 连续回合尚未人工复验。

## HB-046 祖先伪类 + 后代选择器命中子树，同一字段里的输入文字变黑

**类型**：样式与主题（JavaFX CSS 引擎 / 皮肤级 CssMetaData）。

**现象**：深色主题下 Add / Edit agent 弹窗的表单里，输入框的值（`OpenCode` / `opencode` / `acp`）
是纯黑 `#000000`，暗底上几乎读不出来；同一字段的标签、输入框底色、描边、内边距、字号全部正常。
主窗口里的同类输入框只是空值，看不出问题。

**排查过程**（走过的弯路全部保留）：

1. 先怀疑弹窗是独立 Scene、样式表没继承到：确认 `FxWindow.attach` 已挂 token → typography → base → theme-dark
   四张表，弹窗里 Label 的颜色也正确，排除。
2. 再按「JavaFX 输入框文字由 `-fx-text-inner-color` 绘制」补 `-fx-text-inner-color`、追加
   `.f-text-field .text { -fx-fill }`、给 `.f-dialog .f-text-field` 再写一遍 `-fx-text-fill`——
   孤立 `FTextField` 的回归测试全绿，弹窗截图依旧黑字。
3. 又怀疑离屏出图时子窗口根节点没 `applyCss` / 样式表 URL 解析不一致，在 `FxApp.writeDialogShots`
   里补 `applyCss` + 打印 `.text` 节点：打印出 `text=[OpenCode] fill=0x000000ff parent=<>`，
   说明皮肤文本节点确实拿到了默认黑，但补救措施无效。
4. 转机来自把「标签 + 输入框」放进同一个探针：**只要输入框套在 `FField` 里就黑，孤立的同款控件不黑**。
   随后写 CSS 探针，按顶层规则块二分 `base.css`：前 137 块正常，加上第 138 块立刻变黑；第 138 块正是
   `.f-field:disabled .f-field-label, ... { -fx-text-fill: -fx-fablecode-text-disabled; }`。
   再把规则体清空、换成 `-fx-opacity`、换成只匹配字段自己的 `.f-field:disabled .text-field`——
   仍然变黑；而把 `:disabled` 去掉、或把祖先换成不存在的类，则恢复正常。**结论：问题在选择器形状，不在声明内容。**
5. 顺带证实：`-fx-text-fill` / `-fx-prompt-text-fill` 落到皮肤级 `StyleableProperty` 上全部失效
   （prompt 取到 Modena 默认 `#808080`，inline `setStyle("-fx-text-fill: red")` 也不生效），
   而同一规则块里的 background / border / padding / font-size 正常。

**根因**：JavaFX CSS 引擎在「祖先带伪类的后代选择器」命中同一棵子树时，会漏掉该子树里
`TextInputControl` **皮肤级** `CssMetaData` 的应用；控件自身属性（Region / Control 上的）照常生效。
于是出现「框是对的、字是黑的」。触发条件是选择器形状 + 祖先类名命中，**不需要伪类真的成立**
（探针里没有任何节点被禁用，规则一条声明都没匹配上，仍然触发）。

**解法**：把伪类挂到节点自己身上——`.f-field-label:disabled` / `.f-field-message:disabled`
（`:disabled` 会向下传播到每个后代，与「挂在容器上」语义等价）。`base.css` 就地写了注释说明禁止再写回去，
`.agents/AGENTS.md` §6.2 补了对应行，`UI_DESIGN.md` §4.2.1 补了硬规则。

**验证**：新增 `FFieldTextColorTest`——按真实字段结构（`FField` + 标签 + `FTextField` / `FTextArea`）
断言文字色，正常态 `#E6E7EA`、整块禁用时 `#71757F`；旧 CSS 下该测试确实失败
（`expected: <0x71757fff> but was: <0x000000ff>`），不是空测试。全量 **253 项 / 0 失败 / 0 错误 / 4 跳过**；
`check-i18n.ps1` 通过；离屏 `settings-invalid` 弹窗与修复前逐像素对比，只有三处输入值区域变化（624 px），
`default` / `settings` / `settings-agents` / `settings-dirty` / `settings-readonly` 五组截图完全一致。
未做真窗口与高 DPI 人工走查。

## HB-047 FFlex 替换 HBox 后标题栏右移 1px、Details 下移 3px：测量未吸附 + 负偏移被夹成 0

**类型**：布局与像素栅格（JavaFX `Region` measure / layout / snap）。

**现象**：新增的 `FFlex` 替换 FableCode 的 HBox 后，`standard` 场景离屏图与基线有 2242 像素差异：
标题栏整块右移 1px；会话头右侧 `Details` 文字下移 3px（319 像素差异）。布局逻辑、样式类、
间距值都没有改，肉眼几乎看不出来。

**排查过程**：

1. 先怀疑 `Pos.CENTER_LEFT` 的映射写错，把 `align(CENTER)` 改成 `justify(CENTER) + align(START)`，
   重新出图后差异仍是 2242 像素，排除。
2. 按区域统计 diff：标题栏 `y[0,40)` 1322 像素、`bbox=(114,12)-(394,27)`；主区右侧
   `y[40,796)` 920 像素、`bbox=(1101,88)-(1207,770)`；状态栏 0。
3. 对标题栏做平移相关性：`shift(-1,0)` 时差异从 1322 降到 23，确认是整体 1px 水平偏移，
   不是颜色或字体变化。
4. 读 `HBox` 源码：`computePrefWidth` 用 `snapSpaceX(insets)`，`computeChildPrefAreaWidth` 用
   `snapSizeX(boundedSize(...))`，`layoutChildren` 用 `snapSpaceX(spacing)`；`FFlex` 第一版
   测量阶段直接累加原始 `prefWidth/Height`，只在 `resizeRelocate` 时吸附。
5. 修正测量吸附后，标题栏归零，只剩 `Details` 319 像素。把 `Details` 区域放大对比，文字
   垂直位置差 3px；查 `FButton` 得知按钮 `min = pref = max = 24`，而会话头内容区高 19。
6. 读 `HBox.layoutChildren`：`layoutInArea(..., alignVpos=CENTER)` 允许负偏移，把 24 高按钮
   放在 19 高内容区里时 `y = top + (19 - 24) / 2`；`FFlex.crossOffset` 当时用
   `Math.max(0, offset)` 把负值夹成 0，按钮因此下移 2.5px（吸附后 3px）。

**根因**：两处平台等价缺失——① `HBox` 在测量阶段就按设备像素栅格吸附子节点尺寸与间距，
`FFlex` 只在最终 `resizeRelocate` 吸附，导致总 pref 宽度差 1px；② 交叉轴居中 / 靠尾在子节点
大于可用空间时会产生负偏移，`FFlex` 把负值夹成 0，丢掉了 HBox / VBox 的溢出对齐语义。

**解法**：`FFlex` 的 `computeMin/PrefWidth/Height` 与 `layoutRow/Column` 全部改用
`snapSizeX/Y`、`snapSpaceX/Y`；`crossOffset` 不再夹取负值，直接返回 `(available - size) / 2`
或 `available - size`；新增三条与 HBox / VBox 的几何等价回归（含交叉轴溢出）。

**验证**：`FFlexTest` 17 项通过；`standard` / `git` 1280×820 与基线 **0 diff**；125% / 150%
离屏出图正常；`mvn -o test` 排除 `OpenCodeAcpLiveTest` 后 **242 项 / 0 失败**。

## HB-048 设置预览弹窗仍用旧单列表单：FGrid 两列在截图里退化成上下堆叠

**类型**：验证方法缺陷（预览 fixture 与生产组件分叉）。

**现象**：`settings-invalid` 离屏弹窗里 ID 与 Display name 上下堆叠，整窗高 477；
真实 `AgentEditDialog` 已改成 `FGrid` 两列（ID 左、名称右），两者形态不一致。
按预览图验收会把「两列表单」误判为未实现。

**排查过程**：

1. 先检查 `FGrid` 本身：2×2 位置、权重列、跨列测试均通过，排除网格布局算法。
2. 再看 `settings-invalid` 的调用链：场景走 `SettingsPane.showAgentEditInvalid(host)`，
   该方法自己拼了一个 `VBox(idField, nameField, commandField, argsField, enabledRow)`，
   并没有复用 `AgentEditDialog` 的 `idNameRow`。
3. 真实弹窗的 `idNameRow` 在上一轮已改为 `FGrid.of(2).columnWeights(1,1).columnGap(10)`；
   预览侧仍是旧的单列结构，因此出现「代码已改、预览没改」。

**根因**：预览 fixture 与真实表单各自维护一份布局。项目规则要求预览与生产共用同一组件形态，
这里为了预览直接拼了字段，导致新增的 FGrid 两列没有进入截图验收。

**解法**：`SettingsPane.showAgentEditInvalid` 改用与 `AgentEditDialog` 相同的
`FGrid.of(2).columnWeights(1,1).columnGap(10)`，ID / 名称放在同一行；`VBox` 只负责外层字段堆叠。

**验证**：`settings-invalid` 弹窗从 560×477 变为 560×417，ID / Display name 并排；
125% 缩放 700×522 同样并排；`standard` / `git` 仍与基线 **0 diff**；
`mvn -o test` 排除 live 后 **242 项 / 0 失败**。

## HB-049 文件树选中后 Git 状态色丢失：JavaFX 的 `:selected` 参与选择器特异性

**类型**：CSS 层叠 / 伪类特异性（同类：HB-038 AUTHOR 压过 Java setter、D-006 `:pressed` 手工置位）。

**现象**：左栏文件树里已修改文件显示黄色文件名，鼠标悬停时颜色还在，但一旦该行被选中
（打开对应页签 / 单击文件），文件名变回主文字色 `#e6e7ea`；右侧 Git 面板与页签颜色却正常。
按原型 CSS 的经验判断「状态色只写在文件名上，父行只改背景，不会影响子节点颜色」，第一版据此
认为不需要改，只把「父行 hover 压不掉状态色」写进了文档——结论是错的。

**排查过程**：

1. 对比选择器：`.f-tree-row-git-modified .f-tree-name`（2 段）与
   `.f-tree-row:selected .f-tree-name`（3 段）。按 Web CSS 的规则伪类不计入特异性，
   两者应是 2 段平手、后写的状态色胜出；但实测选中态仍是主文字色。
2. 写临时 `HoverDiagTest`（JavaFX 线程内挂真实样式表，逐态 `applyCss + layout` 后读
   `Label.getTextFill()`），打印 `rest=0xe5c07aff hover=0xe5c07aff selected=0xe6e7eaff`：
   悬停不变、选中变成 `-fx-fableui-text-primary`，定位到选中规则确实赢在层叠上。
3. 结论：**JavaFX 的伪类会计入选择器特异性**（`:selected` 让选择器变成 3 段），
   与浏览器不一致；诊断测试用完即删。

**根因**：状态色的 2 段选择器被选中规则的 3 段选择器按特异性压过，与书写顺序无关；
此前文档里「父行 hover 压不掉子节点状态色」的推断没有考虑 JavaFX 的特异性差异。

**解法**：状态色选择器补一层行类，提到 3 段且排在 `:selected` 之后：
`.f-tree-row.f-tree-row-git-* .f-tree-name`（`components.css`）；页签同理写成
`.f-tab .f-tab-label.fx-tab-git-*`（`panels.css`）。行底色仍由 `.f-tree-row:hover` /
`:selected` 控制，两者互不干扰。

**验证**：`WorkbenchGitChromeTest.treeGitStatusColorSurvivesHoverAndSelection` 断言
hover / selected（含两者叠加）后 `getTextFill()` 与常态完全相等；
`r6-tree-hover.png` / `r6-tree-selected.png`（1280×820，`-Dfablecode.shot.force`）里
AcpClient.java 保持黄色、底色分别变为 hover / selected；目标用例 7 项 / 0 失败。
