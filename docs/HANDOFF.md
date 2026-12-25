# FableCode 交接（当前状态）

> 只保留**当前基线、最近完成、未验证项和下一步**。2026-11 及更早的流水见
> [archive/HANDOFF-2026-11.md](archive/HANDOFF-2026-11.md)；逐日细节见 `.mem/YYYY-MM-DD.md`。
> 本文最后更新：2026-12-25。

## 1. 当前基线

- 仓库：`D:\IdeaProjects\FableCode`，工作区干净；当前分支 **`ui`**，HEAD **`a47f7d5`**（与 `origin/ui` 同步）。`master` 停在 `078b104`（Merge branch `ui`，落后 `ui` 2 个提交：`f2bd7fa`、`a47f7d5`）；`log` / `edit` / `gitui` 均已合并进当前历史（`6a91b6b`、`147c2b1`、`1bf76cb`），远端 `log` / `gitui` 分支已删除（本地保留 `ca6177e`）。
- 当前提交链（新 → 旧，2026-12-24–25）：
  - `a47f7d5` 已有 origin 时新分支推送直接绑定同名上游（2026-12-25）
  - `f2bd7fa` 修复非最大化窗口分数缩放下标题栏按钮悬停缝隙（HB-109，§2.115，2026-12-25）
  - `078b104` 合并分支 `ui`（2026-12-24）
  - `9978bf9` 优化编辑光标垂直居中并增加未保存关闭确认（§2.115，2026-12-24）
  - `6a91b6b` 合并分支 `log`
  - `cd0cfe3` 活动栏支持拖拽排序与悬浮占位效果（§2.115，2026-12-24）
  - `fc5c67c` 同步文档
  - `3b0fbb3` 完善日志系统覆盖与运维能力（§2.114）
  - `147c2b1` 合并分支 `edit`：文本文件编辑与保存、独立文件编辑器字体、光标像素对齐、设置页延迟创建、紧凑目录链、设置页精简（§2.112–§2.113）
  - `9d6e747` 文件树支持紧凑目录链显示（§2.113）
  - `ae0a4d5` 精简设置页面预览与底部说明（§2.113）
  - `7c6f7cf` 移除 Git 面板 `.gitignore` 编辑入口（§2.112）
  - `6d6a418` 优化文件编辑光标并独立文件字体设置（§2.112）
  - `b2c7e62` 支持文本文件编辑与保存（§2.112）
  - `aa00684` 优化设置页面打开速度与字体预览性能（§2.112）
  - `3a7b8fc` 修复连续输入时光标修正量累加漂移（§2.112，FableUI）
  - `36ca50a` 统一输入框内边距并对齐光标像素（§2.112，FableUI）
  - `6725e74` 文件状态栏只读标记（§2.112）
  - `1bf76cb` 合并 `gitui`；其内 `ca6177e` 新增启动自动 fetch 设置并精简同步菜单为纯文字（§2.112）、`1c46182` 重设计 Git 面板头部（分支分叉图标与同步胶囊菜单）
- 上一阶段：`tui` 分支（FFM 终端 / TUI 支持，§2.103–§2.108，2026-12-16）已收口；§2.109–§2.111（12-16 至 12-22，终端 IME / 会话状态点 / ACP 认证）为后续提交，均在当前 `ui` 分支历史内。Windows / Linux 真机通过，macOS 仅常量核对。更早提交链见下文保留备查。
  历史提交链（2026-12-16，保留备查）：`3a3b94a`「无上游时待推送计数按未推到远端的提交算；分支操作结果改走 notice」（§2.83）、
  `c7a289d`「非仓库目录初始化仓库 + 推送时补 upstream 的发布对话框」（§2.81 / §2.82）；
  （2026-12-15）：`c67f88f`「合并冲突两层：merge-tree 预演 + 冲突态横幅」（§2.79 / §2.80）、
  `1e55707`「分支浮层：远程分组、删除、合并进分支、重命名与删后 prune」（§2.76 / §2.77）、
  `d55b301`「分支浮层新增 Create branch…：建即切 + 名字预检」（§2.75）、
  `46b0798`「工具行详情可纵向翻页 + 拖选自动滚动改成多层双轴接力」（§2.74）、
  `332e7fa`「会话索引上限 200 -> 1000，溢出优先淘汰归档会话并清掉其快照」（§2.73）、
  `c8d3663`「补上一帧黑影：applyCss 只能在行挂进场景之后补」与 `e964d5e`「滚动不再闪黑影：三类虚拟列表改行节点池化，
  另修会话菜单图标与拖宽度闪动」（HB-107 / §2.71 / §2.72）、
  `45029bf`「补记 DirectWrite 崩溃根因：反汇编到指令级，renderShape 的 Bundled 字体查不到、静默换系统字体」（HB-106 补记 / §2.70）、
  `6fe457c`「DirectWrite 崩溃复现器收敛到两字符用例，并打成可直接交官方的复现包」、
  `9a6041a`「会话整理 + 客户端 `fs/read_text_file` + 代码块着色（§2.69）」、
  `5c66454`「复现器改为独立 GUI App：按展开活动总行复现（§2.68）」、
  `a546bd7`「DirectWrite 字形崩溃排查（HB-105）」。
  更早的提交链保留备查：
  `792269a`「提交图接入 5 秒轮询：
  静默刷新 + 内容去重（§2.67）」、`bad5434`「文档登记 JavaFX 首帧露白 = JDK-8392595（§2.66）」、
  `ff5e053`「附件能力按 Agent 收紧：doubao 的文件 / 图片提前说明（§2.65）」；再前 `585367b`
  「Git 提交图布局放宽 + 时间列独立 + 详情头部去重（§2.64）」、`c29493c`「Git 提交图 P2：提交详情 +
  提交详情里的 diff（同批 §2.62 崩溃复现包）」（2026-12-14，已与 `origin/master` 同步）；其前 `2002733`
  「右栏新增 Git 提交图面板：提交列表 +
  自算泳道图（P1）」（2026-12-14，24 files）；其前 `6bafc8e`「验收提交」（2026-12-14，只清
  §2.56–§2.60 的真机验收标记与文档，无代码改动）；其前是 §2.59 / §2.60 的提交「会话按工作区归属 +
  文件 / diff 页签横向滚动」（2026-12-14，21 files）；
  其前是 §2.58 的「文件树拖文件到输入器 + 页签溢出箭头」（`e559ba6`，同日）、
  §2.57 的「输入框右键菜单统一为 FPopover」（`8104871`）、
  §2.56 的「修复 CodeBuddy 中文提示词乱码：无扩展名 npm shim 未拆壳」（`80b0144`，2026-12-14）与
  §2.55 的「修复右栏被挤掉后不回弹、折叠全部按钮状态」（`a51a5fe`）、
  `c1270a4`「文档对齐到 e29a1de」、§2.54 的「实现 available_commands 功能」（`e29a1de`，2026-12-13）。再往前是 `0894545`「更新待验收项」（仅文档）、§2.53 的「最小窗口下 Send 不再被长模型名顶出输入器」
  （2026-12-11）、§2.52 的「中央区真正可压缩 + 流光不再闪」、§2.51 的「状态栏左右墨迹对齐」、§2.50 的「状态栏后台任务指示：单弧环 + 旋转」
  （HB-101 / HB-102）、`bcd7038`「文件页选区带按字形墨迹居中，代码字体改用
  JetBrains Mono」（§2.47）、`9e57fe1`「会话回复的 bug 修复，图标及其相关功能完善」（含 HB-098，§2.45）、
  `2ada882`「会话滚动：长会话虚拟视口统一管理位置与滑块」（2026-12-11，§2.44）；再往前依次是
  「会话滚轮抖动：删掉锚点补偿，改先结算再布局 + 跟底自愈」
  （2026-12-10，§2.43）、「修复豆包权限 chip 选中后消失、选择记不住」
  （`0a947e8`，§2.42）、「修复豆包 ACP 第二轮中文提示词 Parse error」（`5bb5a06`，§2.41）、
  「窗口化改按实际几何修复拖动滚动条 / 首次打开空白」（`812d914`，2026-12-09，§2.38）；其下依次是只含排查记录的 `d4941ab`、「未完成的bug修复」（`7f3e7e2`）、
  「修复滚动手势冻结内容高度后解冻失效：新内容不出现、底部空白」（`eb76fee`，2026-12-09）；
  再往下是「修复会话滚轮弹跳：vvalue 单一写入
  + 锚点用节点实际位置 + 手势期间冻结内容高度」（`b75b8ee`）、「修复窗口缩窄后标题栏系统按钮被撑出窗口」
  （`ac08084`）、「会话滚轮翻页：区分用户滚动与皮肤的 vvalue 修正，按行锚点保位」（`bc4d9cf`）、
  「doubao --acp 模式解析回退旧版 modes」（`72ae424`）、
  「文件树周期刷新合并回填 + 目录列举 mtime 缓存」（`d18dbca`）、
  「修复拖选滚动抖动与跨页选区丢失」（`6b5cb79`）与「选取滚动功能」（`fa9a312`）。
  再上一提交 `b5a3378` 为会话消息列窗口化（2026-12-07）。
- **2026-12-23–25 本轮**：`gitui` 收尾（`1c46182`、`ca6177e`）、`edit` 线（文本文件编辑与保存、编辑器字体、输入框 / 编辑光标像素对齐、设置页延迟创建与精简、文件树紧凑目录链）、`log` 线（日志覆盖与运维能力）与 `ui` 线（活动栏拖拽排序、未保存关闭确认、标题栏缝隙修复、推送上游绑定）均已提交到当前 `ui` 分支，详见 §2.112–§2.115；`master` 已合并至 `078b104`，仅落后 `f2bd7fa`、`a47f7d5` 两个提交。
- 历史（2026-12-16）：Git 四条（§2.81 初始化仓库、§2.82 发布对话框、§2.83 无上游 ahead 计数 + 分支结果走 notice、§2.84 凭据落盘与认证失败提示）已提交并 push（`c7a289d`、`3a3b94a`、`882eac3`）；图标统一 + 提交图远端状态（§2.85）已提交 `81086f9`；§2.86（文件树横向滚动条闪动修复 + Git runner 设置）、§2.87（文件树 / 页签右键复制 + 脚本外部运行 + 打包前结束进程）、§2.88（会话滚动条消失修复）已提交 `b54442c`；§2.89（Jump to latest 运行态边框转圈）与 §2.90（package-portable.ps1 修复）已提交 `214f3b3`；§2.91（关闭运行中会话页签保留后台运行）已提交 `c192eee`；§2.92（内置命令控制台 Console）、§2.93（控制台设置 / 一体化输入行 / 状态栏 Console 入口）与 §2.94（控制台拟真化 / 多开 / 脚本内外运行）已提交 `17bc7ff`；§2.95（控制台 ANSI 清洗 / 提示符可复制 / 运行中隐藏提示符）、§2.96（Ctrl+C / 右键 Clear / 自动聚焦）与 §2.97（抽屉最大化 / 自动沉底）已提交 `1250008`。
  2026-12-15 的分支浮层全套（§2.75–§2.80）、工具行详情与拖选（§2.74）、会话索引（§2.73）、行节点池化与提交图拖宽度（§2.71 / §2.72）、DirectWrite 补证（§2.70）、会话整理与代读与代码块着色（§2.69）均已提交并 push。
  更早的提交图 P1 / P2（§2.61–§2.67，`2002733`、`c29493c`、`585367b`、`ff5e053`、`bad5434`、`792269a`）与 HB-105（`a546bd7`）同样在远端。
- 构建：`fableui`（可复用 JavaFX 框架，`com.fableui.ui.*`）+ `app`（应用层，`com.fablecode.*`），
  依赖方向 `app → fableui`；JDK 25，JavaFX 27.0.1，Maven 多模块。
- 测试：2026-12-24 文档基线同步时跑定向回归（`LogSystemTest` 7、`LogStorageCleanerTest` 1、`ChannelFileWriterTest` 3、`LogFormatterTest` 4、`LogRedactorTest` 6、`LogModelMapperTest` 5、`SettingsPagesTest` 11、`SettingsStoreTest` 18、`AppSettingsFontsTest` 7、`FilePaneTest` 22、`WorkbenchFileReloadTest` 7、`FFileTreeCompactTest` 4、`WorkbenchGitChromeTest` 19；fableui `FCaretPixelSnapTest` 4、`FFieldTextColorTest` 3）：**fableui 7 + app 114（合计 121 项）/ 0 失败 / 0 错误 / 0 跳过**；**本轮未复跑全量**，最近一次全量记录仍是下面 2026-12-16 P5。2026-12-16 P5 全量 `mvn -o test`（工作区，含 §2.103–§2.108）：**fableui 126 + app 938（合计 1064 项）/ 0 失败 / 0 错误 / 14 跳过**（6 项 ACP 实机 + 3 项 WindowsConPty 集成 + 5 项 UnixPty 集成；ConPTY 3 项另在 Job 外 3/3 全绿）。此前全量 `mvn -o -pl app -am test`（HEAD `882eac3`，含 §2.84）：**fableui 126 + app 857（合计 983 项）/ 0 失败 / 0 错误 / 6 跳过**。此前同日全量（工作区，含 §2.83）：**app 851 / 0 失败 / 0 错误 / 6 跳过**，fableui 未改动（未重跑）。此前同日全量（工作区，含 §2.82 发布分支）：**app 849 / 0 失败 / 0 错误 / 6 跳过**，此前 2026-12-15 全量（工作区，含 §2.81 初始化仓库）：**app 843 / 0 失败 / 0 错误 / 6 跳过**，
  fableui 126 未改动（未重跑）。此前全量（含 §2.80 合并态）：**fableui 126 + app 842（合计 968 项）**，
  其中 4 项剪贴板测试报错（本会话系统剪贴板时而不可用，与代码无关，见 §2.80）。此前全量（含 §2.79 合并预演）：**fableui 126 + app 832（合计 958 项）**，
  同样 4 项剪贴板报错。此前全量（工作区，含 §2.78）：**fableui 126 + app 824
  （合计 950 项）/ 0 失败 / 0 错误 / 6 跳过**。此前同日全量 `mvn -o test`（工作区，含 §2.74）：**fableui 124 + app 793
  （合计 917 项）/ 0 失败 / 0 错误 / 6 跳过**。此前同日全量（工作区，含 §2.73）：**fableui 121 + app 793
  （合计 914 项）/ 0 失败 / 0 错误 / 6 跳过**。此前同日全量（工作区，含 §2.71 / §2.72）：**fableui 121 + app 790
  （合计 911 项）/ 0 失败 / 0 错误 / 6 跳过**。此前同日全量（工作区，含 §2.69）：**fableui 121 + app 783
  （合计 904 项）/ 0 失败 / 0 错误 / 6 跳过**。2026-12-14 全量 `mvn -o test`（工作区，含 §2.65）：**fableui 121 + app 752
  （合计 873 项）/ 0 失败 / 0 错误 / 5 跳过**，`check-i18n` 通过。此前同日全量（工作区，含 §2.64）：**fableui 121 + app 748
  （合计 869 项）/ 0 失败 / 0 错误 / 5 跳过**。此前同日全量（工作区，含 §2.63）：**fableui 121 + app 740
  （合计 861 项）/ 0 失败 / 0 错误 / 5 跳过**。此前同日全量（工作区，含 §2.61）：
  **fableui 121 + app 726（合计 847 项）/ 0 失败 / 0 错误 / 5 跳过**。此前同日全量（工作区，含 §2.59 / §2.60）：
  **fableui 121 + app 701（合计 822 项）/ 0 失败 / 0 错误 / 5 跳过**。此前同日全量（工作区，含 §2.59）：
  **fableui 121 + app 695（合计 816 项）/ 0 失败 / 0 错误 / 5 跳过**。此前同日全量（HEAD `e559ba6`，§2.58 收尾）：**fableui 121 + app 686
  （合计 807 项）/ 0 失败 / 0 错误 / 5 跳过**；同一 HEAD 的 §2.57 收尾：**fableui 114 + app 679
  （合计 793 项）/ 0 失败 / 0 错误 / 5 跳过**。此前 §2.56 收尾全量（HEAD `a51a5fe` 之上）：**fableui 107 + app 679
  （合计 786 项）/ 0 失败 / 0 错误 / 5 跳过**；同日把 5 个 `FABLECODE_LIVE_*` 打开跑 `OpenCodeAcpLiveTest`：
  **6/6 通过 / 54.2s**（`Skipped` 归零，覆盖 ACP 握手 + 模式切换、PONG 往返、权限审批、session/cancel、E2E 读文件、question/elicitation 应答）。同日 §2.55 收尾时全量：**fableui 107 + app 677
  （合计 784 项）/ 0 失败 / 0 错误 / 5 跳过**。此前同一 HEAD 全量：**fableui 107 + app 675（合计 782 项）/
  0 失败 / 0 错误 / 5 跳过**。此前 2026-12-10 全量 `mvn -o -pl app -am test`：**fableui 104 + app 651（合计 755 项）/
  0 失败 / 0 错误 / 5 跳过**（§2.43 后 `ScrollTraceTest` 恢复通过，滚动相关 40 项全绿）。
  2026-12-09 全量 `mvn -o -pl app -am test`：**fableui 104 + app 640（合计 744 项）/
  0 失败 / 0 错误 / 5 跳过**（§2.40 后含 `ScrollTraceTest`、`wheelScrollKeepsViewportFilled`、
  `measuredRowsKeepGapHeightsInSync` 与重写的 `ConversationScrollHeightTest`）。
  2026-12-08 拖选自动滚动定向 `FTextSelectionAutoScrollTest` 5（fableui）+
  `ConversationWindowingTest` 3 + `FTextSelectionTest` 23 + `ConversationHistoryReplayTest` 4 +
  `StreamingIncrementalRenderTest` 6 + `ConversationActivityTest` 21 + `FMessageBodyListTest` 3 +
  `FMessageTableTest` 4 = **69 项 / 0 失败 / 0 错误**。同日全量 `mvn -o -pl app -am test`：
  **fableui 107 + app 617（合计 724 项）/ 0 失败 / 0 错误 / 5 跳过**。
  上一基线（增量解析提交时）：fableui 102 + app 616（合计 718 项）；此前记录的 651 是
  `surefire-reports` 里含旧探针残留的求和，偏高。更早的全量记录：`mvn -o -pl fableui,app -am test` 通过
  （**fableui 95 + app 560（合计 655 项）/ 0 失败 / 0 错误 / 5 跳过**（2026-12-03 复跑；
  含新增 `PopoverTextSmoothingTest` / `PopoverScrollbarInsetTest`），
  2026-12-02 选区居中补完后）；定向 `FTabBarClosePressTest` 7 项、`FTabBarPressedStyleTest` 3 项、
  `FTextSelectionTest` 22 项、`FMessageBodyListTest` 3 项、`FMessageTableTest` 4 项均通过。
  2026-12-04 状态栏修复定向通过：`WorkbenchSettingsStatusTest` 1 项、`WorkbenchGitChromeTest` 17 项、
  `WorkbenchStatusTaskTest` 2 项、`WorkbenchActivityBarTest` 6 项、`WorkbenchWorkspaceStateTest` 1 项
  （本轮未复跑全量）。2026-12-04 设置页拆分第二阶段定向通过：`SettingsPagesTest` 6 项、
  `SettingsPaneCommandRunnerTest` 2 项、`WorkbenchSettingsStatusTest` 1 项、
  `WorkbenchGitChromeTest` 17 项、`WorkbenchActivityBarTest` 6 项、`WorkbenchWorkspaceSwitchTest` 3 项、
  `WorkbenchStartupEmptyTest` 1 项、`SessionChromeStatusTest` 2 项、`WorkbenchLogTest` 5 项（合计 43 项）。
  2026-12-04 日志抽屉拆分定向通过：`WorkbenchLogTest` 5 项、`WorkbenchGitChromeTest` 17 项、
  `WorkbenchSettingsStatusTest` 1 项、`WorkbenchActivityBarTest` 6 项、`WorkbenchStartupEmptyTest` 1 项、
  `WorkbenchWorkspaceSwitchTest` 3 项（合计 33 项）。2026-12-04 Git 写操作拆分定向通过：
  `WorkbenchGitChromeTest` 17 项、`WorkbenchLogTest` 5 项、`WorkbenchSettingsStatusTest` 1 项、
  `WorkbenchActivityBarTest` 6 项、`WorkbenchStartupEmptyTest` 1 项、`WorkbenchWorkspaceSwitchTest` 3 项、
  `SettingsPagesTest` 6 项（合计 39 项）。
- 本机 PowerShell 7 下 `mvn`、`java`、`javap`、`git` 不一定在 `PATH`：
  Maven 用 `D:\apache-maven\bin\mvn.cmd`，JDK 用 `D:\jdk-25`，Git 用 `D:\Git\cmd\git.exe`。
- 设置页字体、滚动条皮肤、会话渲染等改动已进入 `643fe26`；文档整理 / 测试合并 / 文件树单击与右键菜单
  已进入 `95c9e4c`；页签关闭三轮修复已进入 `7e733ee`。`d7ed56f` 提交了 `tab-pressed` 第四轮与选区
  第五轮的部分实现，但删除 `BAND_SLACK` / `BAND_TOP_INSET` 后仍留有引用，主代码无法编译；2026-12-02
  那轮补完居中实现、删除临时探针 `SelectionBandProbeTest` 并同步文档（见 §2.8 / §2.9 / §4）。

## 2. 最近完成（2026-12-01 至 2026-12-25）

### §2.115 2026-12-24–25 活动栏拖拽排序、未保存关闭确认与推送上游绑定（`cd0cfe3`、`9978bf9`、`f2bd7fa`、`a47f7d5`）

- **活动栏拖拽排序（`cd0cfe3`）**：新增 `FActivityBar`（`fableui` 通用件），支持拖拽排序与悬浮占位效果；顺序持久化到 `AppSettings` / `SettingsStore`；新增 `WorkbenchActivityBarTest`、`SettingsStoreTest` 用例与 `base.css` 样式。
- **编辑光标垂直居中与未保存关闭确认（`9978bf9`）**：`CodeLinesView` 优化编辑光标垂直居中；`Workbench` 新增关闭脏文件页签的三选确认弹窗（保存并关闭 / 不保存 / 取消，`confirmCloseDirtyFile`），保存与关闭期间的内容改动重新确认，批量关闭遇脏页签停住；`saveFileTab` 保存失败弹错误通知；新增 `FilePaneTest` / `WorkbenchFileReloadTest` 用例与 5 个 i18n key。
- **非最大化窗口分数缩放标题栏缝隙（`f2bd7fa`，HB-109）**：`base.css` 修补悬停暗缝与残留竖线；`docs/HARD-BUGS.md` 追加 HB-109。
- **新分支推送绑定上游（`a47f7d5`）**：`WorkbenchGitActions` 在已有 `origin` 时推送新分支直接绑定同名上游；新增 `GitPublishBranchTest`、`WorkbenchGitPushAutoPublishTest`。
- **伴随修复（工作区未提交）**：`messages.properties` 补齐 §2.114 漏掉的 15 个日志 i18n key（两份 bundle 键集恢复一致，`I18nTest` 通过）；`WorkspaceService.saveTextFile` 改为同目录临时文件 + 原子替换（并保留 POSIX 权限），写盘失败不再截断破坏原文件，新增 `WorkspaceServiceTest` 两例；`WorkbenchWorkspacePasteTest` 与 `ClipboardFilesTest` 增加句柄释放等待 / 系统剪贴板锁重试，消除 Windows 全量偶发红。全量回归 1358 项 / 0 失败 / 0 错误 / 14 跳过。

### §2.114 2026-12-24 日志系统覆盖与运维能力（`3b0fbb3`）

- **结构化上下文**：新增 `LogContext`（ThreadLocal 作用域，`open/close` 恢复上一层，可动态更新 `sessionId / agentId / requestId`）；`AcpSessionService` 在 prompt / restore / prepare 等回合任务中接入，`Round` 自带递增 `requestId`（`r1`、`r2`…）；`LogFormatter` 文本行追加 `[session=… agent=… request=…]`，JSON Lines 追加同名字段，空字段不输出。
- **异步背压与关停**：`AsyncLogWriter` 新增紧急队列（容量 1024，线程 `fablecode-log-fallback`），`WARN / ERROR` 在主队列满时不再阻塞调用线程；紧急队列也满才回退调用线程直写 `ERROR`，再失败写内存环形缓冲并累加丢弃计数；`closed` 标志 + `offerLock` 保证关闭窗口不丢已入队日志。
- **目录清理与文件自愈**：运行期每 60 秒在写入线程内执行一次 `LogStorageCleaner` 清理（不额外起线程），清理器接收各通道活动文件集合、不删正在写入的文件，保留期内过期优先、超总量按最旧 mtime 删；`ChannelFileWriter` 写失败降级后按 1s → 30s 指数退避，退避到期下次写入自动尝试重新打开恢复，并暴露 `activeFile()`。
- **脱敏增强**：`LogRedactor` 新增 PEM 私钥块（`****PRIVATE_KEY****`）、`Basic` 认证、独立 JWT、URL `scheme://user:password@host`、`cookie / set-cookie / session_id / csrf` 字段规则。
- **格式兜底**：JSON Lines 序列化失败改为内置单行 JSON 兜底（带 `log_error=serialization_failed`、`log_error_type`），不再破坏 JSONL 结构。
- **第三方日志桥**：新增 `ThirdPartyLogBridge`，启动时替换 JUL 根 `ConsoleHandler`，非 `fablecode.*` 日志转发到 `APP` 通道（保留异常栈，复用脱敏 / 滚动 / 清理 / 环形缓冲）；`AppLog` 新增 `trace` / `debug`。
- **启动与退出观测**：`App` 启动日志补齐版本、OS、Java、locale、时区、根目录、日志目录；`FxApp` 增加 UI 启动失败、FX 线程未捕获异常（`awaitIdle(1500ms)` 后退出）、`app_stopping` / `app_stopped`。
- **业务接入**：`AcpSessionService` 初始化 / 会话就绪 / 终端认证续跑；`WorkspaceService` 扫描失败；`ScriptRunner` 脚本启动、解释器回退与失败；`TerminalConsoleView` 控制台启停（`PROCESS`）；`AgentAuthDialog` 登录终端流程（`ACP`）。
- **设置与抽屉**：`SettingsLoggingPage` 新增可编辑项——JSON Lines、单通道文件数、目录总量上限、报文截断 KB、异步队列容量、stderr 总量上限、UI 缓冲行数；`WorkbenchLogsView` 抽屉展示行数改为跟随 `uiBufferLines`（100–2000 封顶），状态后缀显示队列丢弃数（`UI_LOG_DROPPED`）与磁盘降级提示（`UI_LOG_DEGRADED`）。
- **测试**：新增 / 扩充 `LogSystemTest`、`LogStorageCleanerTest`、`ChannelFileWriterTest`、`LogFormatterTest`、`LogRedactorTest`、`LogModelMapperTest`、`SettingsPagesTest`。
- **文档**：`docs/DESIGN.md` §9.2 / §10、`docs/UI_DESIGN.md` §9.4 / §10、`.mem/DOC-REVISIONS.md`、`.mem/2026-12-24.md`、本文 §2.114 已同步；真机验证项见 §3。

### §2.113 2026-12-24 文件树紧凑目录链与设置页精简（`9d6e747`、`ae0a4d5`）

- **文件树紧凑目录链（`9d6e747`）**：顶层目录以下连续单子目录链合并为一行（`src/main/java`，`/` 直接拼接），折叠时只占一行；顶层目录不参与合并。链尾为真实交互目标，链中间目录映射同一 `RowView`（选中自动上移到链尾）；懒加载补出单子目录后自动打开整条链；`allCollapsed()` 与可见行差量刷新（`sameDisplayRow`）按整条目录链比对。新增 `FFileTreeCompactTest`（269 行）。
- **设置页精简（`ae0a4d5`）**：移除 Appearance 内嵌字体预览区（`.fx-font-preview`）与 `onShown` 刷新；移除各分区页脚说明文字与 About `fx-settings-legal` 区块（`SettingsFooter` 只保留未保存提示 / 错误行 / 取消 / 保存）；清理对应 i18n 键。
- **测试**：`FFileTreeCompactTest`、`SettingsPagesTest` 更新。

### §2.112 2026-12-23 `gitui` 收尾与 `edit` 线（文本编辑 / 编辑器字体 / 光标像素对齐 / 设置页提速）

- **`gitui` 收尾（`1c46182`、`ca6177e`）**：
  - Git 面板头部重设计：分支分叉图标 + 同步胶囊菜单；Fetch / Pull / Push 从带图标项改为纯文字菜单项。
  - 新增启动自动 fetch 设置（`git.autoFetchOnStartup`，默认开启；首个工作区扫描完成后后台静默 `git fetch --prune`，失败只记日志；预览 / 离屏不执行），设置页 Git 分区提供 `Fetch on startup` 开关。
- **文本文件编辑与保存（`b2c7e62`、`6725e74`）**：
  - `CodeLinesView` 增加编辑模型：点击定位（折行按视觉段）、方向键 / Home / End / PageUp / PageDown、Enter、Tab 插 2 空格、Backspace / Delete、`Ctrl/Cmd+V`、撤销 / 重做（200 步）、IME 提交、脏状态基于载入 / 保存基线自动清除；光标按设备像素网格对齐（与 `CaretPixelSnap` 同法），500ms 闪烁。
  - `FilePane.isEditable()` / `editedText()` / `markSaved()`；`Ctrl/Cmd+S` 走 `onSaveRequested` → `Workbench.saveFileTab` 后台调用 `WorkspaceService.saveTextFile(root, relativePath, content, encoding)`（按读取编码写回并保留 BOM、沿用原换行风格与末尾换行）；保存成功去 `*`、刷新工作区、重算状态栏；有未保存改动时磁盘扫描 / Git 刷新触发重载跳过；`FilePane` 暴露 `isEditable` 供状态栏显示只读标记（`6725e74`）。保存失败只保留脏状态、关闭脏页签不弹确认（已知限制）。
  - `FilePaneTest`、`WorkbenchFileReloadTest` 新增 / 扩充。
- **独立文件编辑器字体（`6d6a418`）**：`AppSettings.EditorFont(family, size=12.5, lineHeight=1.55)`（范围 8–24 / 1.0–2.4，步进 0.5 / 0.05，空族名继承会话等宽族）；新增 `EditorFontStyles` 生成 `data/fonts/editor-font-*.css` 追加到 Scene 最后作用于 `.fx-file-pane .fx-code-*`；`SettingsAppearancePage` 新增 `File editor` 分区（字体族 / 字号 / 行高 − +）；`CodeLinesView` 行高与字宽随字号 / 行高倍率动态计算；保存后立即重算已打开文件页签。`AppSettingsFontsTest`、`SettingsStoreTest`、`SettingsPagesTest`、`FilePaneTest` 同步。
- **设置页打开性能（`aa00684`）**：`SettingsPane` 各分区页改为按需创建（首开只构造当前分区，避免 Console 页字体探测阻塞 Appearance），回填值 / 回调暂存并在创建时补齐；`SessionFontStyles` 与 `FSelect` 优化。
- **FableUI 输入框与光标（`36ca50a`、`3a7b8fc`）**：新增 `CaretPixelSnap`，`FTextFieldSkin` / `FTextAreaSkin` / `FPasswordField` 接入；`base.css` 统一输入框内边距；修复连续输入时光标修正量累加漂移。`FCaretPixelSnapTest`、`FFieldTextColorTest`。
- **其他**：`7c6f7cf` 移除 Git 面板 `.gitignore` 编辑入口；`6725e74` 状态栏只读标记。
- **文档**：`docs/DESIGN.md` §8.2 / §9.2 与 `docs/UI_DESIGN.md` §1 / §3.4 / §5.2 / §9.4 已同步（2026-12-24 文档基线同步补记）。

### §2.111 2026-12-22 ACP 标准认证（未登录 CLI 首次使用给出 Sign in 入口）

- **协议层**：新增 `AcpAuthMethod`（`id / name / description / terminal / args / env`），宽容解析 `initialize.authMethods` 与 `auth_required` 错误 `data`；`AcpRequestException` 保留错误 `data`；`AcpClient` 声明 `clientCapabilities.auth.terminal=true`，新增 `authenticate(methodId)`（超时 5 分钟）；错误码 `AUTH_REQUIRED=-32000`。
- **判定口径**：`-32000` 只有在错误 `data` 带 `authMethods`，或 `initialize` / 已缓存认证方式非空时才按登录处理；个别 Agent 复用 `-32000` 报普通错误（如 `model not found`）仍走原失败块。
- **服务层**：`AcpSessionService` 在 `session/new`、`session/load`、`session/prompt` 命中认证门时不丢弃已握手连接，记录被中断的操作并发出 `AuthRequired(methods, detail)`；`authenticate(methodId)` 成功发 `Authenticated(PROMPT|RESTORE|NONE)` 并在 worker 上自动重试原提示词或历史恢复，失败发 `AuthFailed(detail)` 且保留待重试操作；终端型登录完成后 `completeTerminalAuth()` 丢弃旧连接、重新 `initialize`（有会话 id 时经 `session/load` 恢复）并续跑；`terminalAuthSpec(method)` 组出「Agent 原命令 + 原 args + 方式 args」与叠加 env。
- **界面层**：`ErrorActionKind.AUTH` + `ErrorAction.auth`；`SessionController` 在 `AuthRequired` 时按失败态收尾并追加带 `Sign in`（在 `Open logs` 之前）的错误块，`Authenticated` 时移除该错误块并按续跑类型恢复 Running / Connecting / Idle（`PREPARE` 回空闲并等待模型列表），`AuthFailed` 回传弹窗；`Workbench` 按 pane 找到控制器打开 `AgentAuthDialog`：非终端方式在弹窗内等待 `authenticate`，终端方式改用 `FxDialog` + `TerminalSessionView` 内嵌 PTY（`TerminalSessionView` 新增追加环境变量构造，`PtySpec` 直接携带 env），退出码 0 后触发重连续跑；`SessionTranscriptStore` 落盘/读取时丢弃 `AUTH` 动作，重启后不留失效登录按钮。
- **初始化阶段检测（2026-12-22 补）**：`initialize` 本身没有登录状态字段，但会话页准备阶段就会调用 `session/new`。`prepareAgent` 命中认证门不再吞成空模型列表，而是发 `Models(空)` + `AuthRequired`，打开页面即显示 `Sign in`；`authenticate` / 终端登录成功后发 `Authenticated(PREPARE)`，自动重跑准备（同一连接建会话或重连后新建）并推送真实模型列表，之后发送直接复用该会话。
- **测试**：`AcpAuthProtocolTest` 6 项；`AcpSessionServiceTest` 新增 5 项（准备阶段即检测并登录后续跑准备加载模型；首次 prompt 被挡 → authenticate 后重发并完成；authenticate 失败后重试仍能续跑原提示词；restore 登录请求被挡 → authenticate 后重试 `session/load` 并收到 `HistoryLoaded`；终端登录重连重新握手并重发提示词）共 40 项；`SessionTranscriptStoreTest` 新增 AUTH 动作不落盘 1 项；连同 `*I18n*`、`Workbench*Test`、`Terminal*Test` 定向回归通过。
- **终端登录窗口尺寸修复（2026-12-22 真机反馈）**：豆包终端型登录（`Login with Doubao`）二维码显示不全且窗口高度拖不动。根因两处：一是 `FxDialog` 首显后 `Platform.runLater(fitWindowToContent)` 且 `content.heightProperty()` 变化再次按内容首选高度回写窗口高度，可缩放 + `contentFill(true)` 的窗口一拉高就被弹回；二是终端登录画布原首选高度 380px（约 20 行），登录 TUI 需要 40+ 行。修复：`FxDialog` 仅对不可缩放窗口做内容高度自适应（`fitWindowToContent` 也加 `resizable` 守卫，可缩放窗口如 `FImagePreview` 不再被内容高度变化复位）；`AgentAuthDialog.openTerminal` 画布首选 `620×720`、内容首选高 770、初始 `VtTerminal(110,50)`，`show` 后先 `applyCss` + `layout` 再启动 PTY，让登录 TUI 首帧就拿到真实行列数；窗口保持 `resizable(true)` + `minSize(480,420)` + `contentFill(true)`，可继续拖高 / 最大化，画布高度变化继续走 `TerminalCanvas` → PTY resize。
- **缩窗后二维码再次被裁（2026-12-22 二次反馈）**：首轮修复后窗口可拉高，但用户故意缩小再放大时二维码又不全，且无滚动条。根因：窗口缩小时 `TerminalCanvas` 跟随画布尺寸变小 → `terminal.resize` 直接裁掉终端网格底部行，登录 TUI 二维码是一次性输出不会因 SIGWINCH 自动补回；同时 `FxDialog` 仅在内容超过屏幕上限时才开纵条、横条默认关闭，`contentFill` 又把内容强压到视口，缩到内容以下既不保留网格也不出条。修复：`AgentAuthDialog.openTerminal` 给画布固定最小尺寸 `580×780`，窗口再小也保持完整终端网格；`FxDialog` 可缩放窗口的纵向 / 横向滚动策略统一为 `AS_NEEDED`（固定窗口仍保持原策略），缩小到内容最小尺寸以下由外层滚动容器出横 / 纵滚动条，PTY 行列不再被压小；回放大时画布随视口恢复拉伸。新增 `FxDialogTest.resizableDialogUsesAutoScrollBars`。**默认高度回调（2026-12-22 四次反馈）**：窗口已可自由拖拽，`FxDialog` 新增 `initialHeight(double)` 首显高度上限（不改变内容最小高度，超出由滚动区承接）；`AgentAuthDialog` 设置 `initialHeight(620)`（约 628px 窗口，较原约 890px 明显缩小），画布最小 / 首选尺寸仍为 `580×780` / `604×780`，默认查看完整二维码可拖高或滚动，PTY 初始仍为 110×50；新增 `FxDialogTest.initialHeightCapsFirstShowWithoutShrinkingContent`。
- **登录后模型仍未加载（2026-12-22 三次反馈）**：根因不是豆包未把登录态回传 ACP，而是 `TerminalSessionView` 只靠 PTY 读线程的 EOF 触发 `onExit`；Windows ConPTY 下子进程退出后输出管道仍由 conhost 持有，`ReadFile` 保持阻塞、不会返回 EOF，导致登录终端退出码 0 永远收不到、`terminalAuthenticated()` 不执行，用户只能手动重开/恢复会话（ACP 日志可见之后新连接 `session/load` 成功并返回 20 个模型）。修复：`TerminalSessionView.attach` 增加守护轮询线程 `watchExit`（每 40ms 检查 `PtySession.isAlive()`），进程退出即 `notifyExit()`；关闭时中断该线程。`AcpSessionService` 增加 `session_service_terminal_auth_complete` / `session_service_auth_resume` 日志，`AgentAuthDialog` 退出增加 `session_auth_terminal_exit` 日志。新增 `TerminalCanvasTest.sessionViewNotifiesExitWhenPtyReadStaysBlockedAfterProcessExit` 复现 ConPTY 无 EOF 场景；真机 ConPTY 探针对 `cmd /c exit 0` 与豆包登录命令验证 `onExit` 约 50–300ms 触发且退出码为 0。
- **登录体验修复（2026-12-22 五点反馈）**：
  - `TerminalCanvas.handleScroll` 仅在终端自身 `scrollOffset` 实际变化时 `consume()` 滚轮事件；登录 TUI 没有滚回历史（或已到滚动边界）时事件继续冒泡，`AgentAuthDialog` 外层 `ScrollPane` 的横向 / 纵向滚动条可用鼠标滚轮驱动；鼠标跟踪模式仍由终端消费。
  - `SessionController.onAuthRequired` 不再清掉 `localHistoryRestored`，保留本地历史对重试 `session/load` 回放的丢弃开关；`onAuthenticated(RESTORE)` 无论本地历史是否在先渲染，都会立即进入 `CONNECTING` / `pane.setRestoring(true)` / `pane.setComposerLoading(true)`（整行流光），等 `Models` 收起流光、`HistoryLoaded` 结束恢复态；本地历史已在消息列时不重建消息列也不进回放批处理，避免登录后先“放电影”再出模型。`onAuthenticated(PROMPT)` 清理回放丢弃开关，`PREPARE` 登录后保持流光直到 `Models` 回填。
  - 未登录错误早于本地快照到达时，`localSnapshotPending` 仍接受异步快照并在渐进渲染末尾保留登录错误块；`removeAuthNotice` 跳过取消渐进渲染的整表重建。`ConversationView` 渐进批次从 8 条 / 24 行提高到 128 条 / 512 行（仍受每帧 8ms 预算约束），2381 条 / 32MB 级长会话冷启动从约 5 秒降到亚秒级，未登录提示不再被渐进渲染拖到最后一起出现。
  - 测试：新增 `SessionAuthResumeTest` 2 项（登录后保留本地历史 + 立即流光 + 回放不重演；登录错误早于快照到达仍保留历史与错误块）、`TerminalCanvasTest.wheelBubblesWhenTerminalCannotScroll`；`SessionAuthResumeTest`、`ConversationHistoryReplayTest`、`TerminalCanvasTest` 定向通过。
- **下一步**：`codebuddy` 真机已测登录正常（用户验收）；`opencode` 无需登录；豆包终端登录后自动重连与模型加载待用户重新登录复测；本轮三点登录体验修复待用户真机确认滚轮与流光 / 首屏速度。

### §2.110 2026-12-22 会话列表运行中状态点呼吸

- `SessionsPanelView.SessionRow` 在状态文字前新增 6×6 状态圆点（`fx-session-row-dot-*`，与会话头状态点同语义：运行中绿、Ready 灰、等待黄、失败红），与状态文字间距 4px、垂直居中。
- 仅 `RUNNING` 时圆点由 `FPulse` 做 1.1s 呼吸（透明度 1 ↔ 0.70），状态文字保持常亮；`shownState` 去重避免 150ms 节流同步重启呼吸；归档分组折叠时显式 `setListShown(false)` 停止呼吸、展开恢复。
- 测试：`WorkbenchSessionSyncTest` 9 项（新增圆点配色 / 几何对齐 / 呼吸启停 / 归档折叠 2 个用例）、`SessionContextMenuTest` 3、`WorkbenchSessionSelectionTest` 3，共 15 项通过；`preview-ui standard` 离屏渲染无回归。真机呼吸观感与三档缩放待目视验收。

### §2.109 2026-12-16 Windows TUI 渲染防割裂：逻辑像素对齐 + 矢量块字符/框线 + 按帧合并重绘

- **像素对齐根因与修正**：`cellHeight` 为整数逻辑像素，`cellWidth` 保留字体实际 advance（避免未特殊处理的 glyph 与格子错位）。此前按窗口 `outputScaleX/Y`（如 125% = 1.25）吸附矩形；但 JavaFX `NGCanvas` 的内部栅格倍率是 `ceil(所有屏幕最大推荐输出缩放)`（125% 时实际为 2.0），用 1.25 吸附会让矩形边界落在 Canvas 像素网格之外、产生半像素抗锯齿与逐行漂移。现改为全部吸附整数逻辑像素：Canvas 内部倍率恒为整数，整数逻辑边界必定命中 Canvas 像素网格，100% / 125% / 150% / 200% 下均无漂移，且背景分段边界严格共享同一整数像素，不再出现格间接缝。
- **圆角框线与转角补齐**：圆角（`╭╮╯╰`）的直臂沿用普通 `│` / `─` 的吸附矩形，仅转角弧线描边，圆心取直臂吸附后的实际线中心；普通转角 / T 型 / 十字在横竖臂绘制后，再按横竖线带交集补齐中心像素，消除格宽为小数时单侧转角缺少 1px、看起来不直 / 错位的问题。
- **背景分段合并 + 两遍绘制**：`drawRow` 改为先按同色连续段合并填充背景（含宽字符续格处理），再合并选区，最后统一绘制文字与图形；避免逐格 `fillRect` 产生抗锯齿缝，也避免后续格背景覆盖前格粗体 / 宽字符边缘。
- **块元素与框线矢量绘制**：U+2580–U+259F 块元素（全块、半块、1/8 阶块、阴影、四象限等）与 U+2500–U+257F 的常用细 / 粗 / 混合角与 T 型 / 十字、圆角框线（`╭╮╯╰`）及半线（`╴╵╶╷╸╹╺╻╼╽╾╿`，U+2574–U+257F）改为像素对齐的矩形 / 折线路径绘制，不再依赖字体 glyph 的留白与 hinting；未覆盖的框线字符回退字体绘制。opencode 输入框左侧用 `┃`（U+2503）重竖线、底部用 `╹`（U+2579）半截重竖线收尾，半线纳入矢量绘制后与上方重竖线落在同一像素列，修复底部错位与字体抗锯齿模糊。横臂与竖臂拆分为独立方法，修复竖臂参数错位导致的竖线丢失 / 画到别处。
- **整帧一致性**：`draw()` 整帧读取与绘制放在 `synchronized (terminal)` 内，避免后台 PTY 线程在绘制中途 `feed` 下一帧造成同行/列错位与画面撕裂。
- **重绘按帧合并与首屏拆分帧合并**：后台 PTY 输出触发的重绘改由 `AnimationTimer` 在下一帧脉冲统一执行，一帧最多绘制一次；并在最后一包输出到达后等待至少 25ms 静默（持续输出时最长等待 45ms）再上屏。实测 opencode 进入 TUI 时首屏被拆成间隔 19ms 的两包（第一包只画出 5 行局部图形，第二包补齐 12 行完整界面），此前定时器在 19ms 空隙插入一帧导致瞬间闪现零散图形；静默合并后两包作为一次整帧绘制，不再闪半帧。`dispose` 停止帧定时器。
- **私有 CSI 不再误当 SGR（修复进入 TUI 瞬间的细白横线）**：opencode 启动时会发送 xterm `CSI > 4 ; 1 m`（modifyOtherKeys）。`VtTerminal.dispatchCsi` 此前忽略 `>` 前缀并把参数 `4;1` 当普通 SGR 解析，意外打开全屏下划线 / 加粗；紧接着清屏写入的 3000 个空格继承白色下划线，Canvas 给每个空白格画出细白横线，直到后续 SGR 重置才消失。现仅 `prefix == 0` 且无中间字节的 CSI `m` 才执行 `applySgr`，其它私有序列按未实现忽略；新增 `VtTerminalTest.privateCsiFinalMDoesNotMutateSgrAttributes` 覆盖。
- **输入法候选窗跟随终端光标**：`TerminalCanvas` 之前未提供 `InputMethodRequests` / `onInputMethodTextChanged`，JavaFX 对没有这两个属性的焦点节点不会启用 IME 请求，`getTextLocation` 退回场景坐标 `(0,0)`，候选窗被顶到窗口左上角。现实现 `InputMethodRequests`（把当前终端光标单元格底部经 `localToScene` 换算为含窗口宿主的屏幕坐标，宽字符续格取前一列）并接住 `InputMethodEvent`，组合中预编辑文本不上屏、提交的 `committed` 文本写入 PTY；新增 `TerminalCanvasTest.inputMethodTracksCursorAndCommitsText`。
- **测试**：`TerminalCanvasTest` 共 13 项，新增 `blockAndBoxGlyphsFillCellsWithoutSeams`、`roundedCornerStemsAlignWithStraightBoxLines`、`boxJunctionsStayConnectedAcrossRowsAndColumns`、`verticalBoxLinesStayPixelAlignedWithFractionalCellWidth`（6 个 Consolas 字号逐一检查竖线在所有行的整数像素区间与两侧无抗锯齿溢出）、`heavyVerticalHalfLineAtBottomAlignsWithFullHeavyBorder`（opencode 输入框 `┃` / `╹` 收尾对齐）、`backgroundRedrawCoalescesSplitInitialTuiFrame`（后台两包输出合并为一次整帧重绘）、`inputMethodTracksCursorAndCommitsText`；`VtTerminalTest` 共 14 项。像素测试在默认 100% 与强制 `-Dglass.win.uiScale=1.25` 下均通过。

### §2.108 2026-12-16 TUI 支持 P5：真机验收、回归与收尾

- **样式守卫修复**：全量回归发现 P4 在 `drawer.css` 写了色值字面量 `#0f1117`，触发 `AppCssGuardTest.noColorLiterals`。新增共享 token `-fx-fableui-terminal-background: #0F1117`（`fableui/.../theme/tokens.css`，与 `TerminalPalette.dark()` 一致，明暗主题共用），`drawer.css` 的 `.fx-terminal-pane` / `.fx-terminal-view` / `:focused` 改用该 token；重跑全量通过。
- **Windows 真机验收（WMI Job 外，真实 ConPTY + PowerShell + opencode）**：
  - 默认 `ConsoleDeck`（`Backend.AUTO`）首会话 `terminalBacked=true`，1080×560 抽屉内画布 1080×533、网格 140×25，字体 Consolas 14；执行 `Write-Output P5_READY; Get-Location` 输出与工作目录 `D:\IdeaProjects\FableCode` 正确。
  - 抽屉几何缩到 900×430：终端网格变为 116×19，子进程 `[Console]::WindowWidth/Height` 实测 `116x19`（与 PTY 网格一致），恢复 1080×560 后网格恢复。
  - 字号 14→18：画布实时切换，网格缩到 109 列、单元 9.9×27.0；恢复 14 后正常。
  - `Run in Console` 新建会话（2 个真实 PTY 会话），设置切到 `powershell` 后新会话实测 `P5_SHELL=5`（Windows PowerShell 5.1），旧会话不重启。
  - 第二会话运行真实 `opencode.exe`：进入备用屏，`title=OpenCode alt=true mouse=1003 sgrMouse=true bracketedPaste=true`；通过 Canvas 键盘事件输入 `p5check` 能在 TUI 输入框中显示；抽屉首次布局 resize 后 TUI 重排铺满；离屏快照 `target\smoke\p5-console.png`（1080×560）。`stopCommand()` 与页面右键 `Stop current command` 同路径，调用后 `isRunning=false`；`ConsoleDeck.close()` 关闭全部会话。
  - `WindowsConPtyTest` 在 Job 外启用 `-Dfablecode.pty.integration=true`：3/3 通过 / 0 失败 / 0 跳过。
- **Linux 真机复验（云主机，JDK 25）**：复跑 P2 独立探针 `Harness` 全部 `ALL_OK`：`/dev/pts/0`、`pid=pgid=sid`、环境变量 / cwd / 初始 24×80、交互写入、resize 后 `stty size` 为 `40 120`、退出码 7、`close` 唤醒阻塞读 19ms、`terminate` 结束前台 `sleep` 进程树。
- **macOS**：无可用真机环境，仅完成 Apple SDK 常量核对与源码编译；真机走查保留为后续项。
- **回归**：`mvn -o test` **fableui 126 + app 938（合计 1064 项）/ 0 失败 / 0 错误 / 14 跳过**。`scripts/check-i18n.ps1` 仍报既有预览夹具 `Workbench.java:3378` 的 `.setText("Here is my follow-up reply.")`（本轮未引入、未改动该处），不影响测试。
- **下一步**：macOS 真机走查；确认后将 `tui` 分支推送远端（本轮未推送）。

### §2.107 2026-12-16 TUI 支持 P2：Unix（Linux / macOS）PTY 后端 `UnixPty`

- **实现方式**：`UnixPty` 从占位改为 JDK 25 FFM 后端——`openpty` 创建主 / 从终端并写入初始 `winsize`（Linux/macOS 分别查 libc 或 `libutil.so.1` / `libutil.dylib`），`posix_spawnp` 启动子进程；`posix_spawn_file_actions_addopen` 在子进程中打开从终端路径并 `adddup2` 到 0/1/2，`addclose` 主 / 从 fd 防止泄漏；`POSIX_SPAWN_SETSID`（Linux glibc `0x80`、macOS `0x0400`）+ `POSIX_SPAWN_SETSIGDEF/SETSIGMASK`（默认信号 + 空信号掩码）让子进程成为新会话首进程，首次打开从终端自动取得控制终端，Shell 作业控制 / Ctrl+C / `TIOCSWINSZ` 生效。工作目录用 `posix_spawn_file_actions_addchdir_np`，旧 libc 缺失时回退 `/bin/sh -c 'cd "$1" && shift && exec "$@"'` 包装。
- **会话细节**：主 fd 挪到 3 以上并设 `FD_CLOEXEC` + `O_NONBLOCK`；`read` / `write` 通过 `poll`（20ms 超时）驱动，可被 `close` 唤醒；`read` 把 EOF / 0 / `EIO` / `EBADF` 视作结束；`resize` 用 `ioctl(TIOCSWINSZ)`（Linux `0x5414`、macOS `0x80087467`）；`isAlive` / `exitCode` 用 `waitpid(WNOHANG)` 轮询并缓存退出状态（正常退出低 8 位、信号退出 `128+sig`）；`terminate` 先取 `tcgetpgrp` 前台进程组，再 `kill(-fg, SIGKILL)` 与 `kill(-pid, SIGKILL)`，覆盖前台作业子进程树；`close` 先关主 fd，再强杀进程组并短暂 `waitpid(WNOHANG)` 回收，幂等。环境变量按 `System.getenv()` 合并 `PtySpec.environment` 并按 key 排序传 `envp`。`PtyBackends` 在非 Windows 平台无需改动即可自动启用新终端，`UnixPty.isSupported()` 为 false 时仍回退旧控制台。
- **测试**：新增 `UnixPtyTest` 8 项：平台无关纯逻辑（`buildEnvironment` 合并 / 排序 / 过滤非法项、`decodeWaitStatus` 正常 / 信号 / 停止、非 Unix 平台 `isSupported=false`）在 Windows 通过 3 项、5 项集成用例跳过；集成用例覆盖一次性命令环境 / cwd / 初始尺寸、交互写入 + resize + `exit 7` 退出码、`terminate` 结束前台 `sleep 30`、`close` 唤醒阻塞读、缺失命令报错。Windows 定向测试 `UnixPtyTest,TerminalConsoleViewTest,WorkbenchConsoleViewTest,WorkbenchDrawerMaximizeTest,TerminalCanvasTest,TerminalKeyEncoderTest,VtTerminalTest` 共 51 项（5 项 Unix 跳过）/ 0 失败 / 0 错误。
- **Linux 真机验证（云主机，JDK 25）**：独立探针编译 `com.fablecode.terminal.pty` 全部源码并直跑 `PtyBackends.open`：spawn 输出为真实 `/dev/pts/0`、`ENV=bar`、cwd、`SIZE=24 80`、`pid=pgid=sid=930`（控制终端 + 会话首进程）；交互写入回显、`resize(120,40)` 后 `stty size` 为 `40 120`、`exit 7` 退出码 7；`close` 在 0–15ms 内唤醒阻塞读并让读线程退出，重复 `close` 安全；`terminate()` 结束前台 `sleep 37`（独立进程组，ps 验证前后进程消失）。macOS 侧按 Apple SDK `spawn.h` / `ttycom.h` / `fcntl.h` 核对常量（`POSIX_SPAWN_SETSID=0x0400`、`TIOCSWINSZ=0x80087467`、`O_NONBLOCK=0x0004`），未在 macOS 真机运行。
- **下一步**：已由 §2.108 完成 P5 真机验收与收尾；P0–P4 代码与测试均纳入 `tui` 分支本轮提交。

### §2.106 2026-12-16 TUI 支持 P4：ConsoleDeck / 设置接入与旧控制台回退

- **统一会话接口**：新增 `ConsoleSession`（`build` / `node` / `applySettings` / `refreshWorkspace` / `focusInput` / `runExternalCommand` / `isRunning` / `stopCommand` / `close` / `terminalBacked`），`WorkbenchConsoleView implements ConsoleSession`，`ConsoleDeck.Session.view` 改为 `ConsoleSession`，`activeView()` 返回统一接口；旧控制台行为与既有测试不变。
- **新增 `TerminalConsoleView implements ConsoleSession`**：
  - `ConsoleDeck.Backend.AUTO` 且平台支持 `PtyBackends.isSupported()`（或测试注入 `TerminalSessionStarter`）时使用；`LEGACY` 强制旧控制台（Workbench 预览场景继续使用旧控制台，保持预览截图 / 焦点测试稳定）。
  - **懒启动**：`build()` 只创建根节点并挂 `sceneProperty` / `visibleProperty` 监听；只有当节点在场景中且自身及祖先可见（`refreshWorkspace` 或 `focusInput` 触发）才真正打开 PTY，避免 Workbench 构造阶段 `projectRoot` 尚未确定就把 Shell 开在错误目录。启动目录取当下工作区，缺失回退 `user.dir`。
  - **设置接入**：启动时读取最新 `AppSettings.Console`；`TerminalShell.command` 按 shell 设置生成 `pwsh` / `powershell -NoLogo` / Unix shell；`applySettings` 对已启动终端实时 `TerminalCanvas.setFont(family, size)`，Shell 版本对新建会话生效（不打断现有会话）。
  - **命令 / 停止 / 关闭**：`runExternalCommand` 向交互式 PTY 写入 `command + "\r"` 并清选区、滚到底（供「Run in Console」新会话执行）；`stopCommand` 终止进程树（TUI 卡住可右键 End）；`close` 关闭 PTY、读线程并释放 Canvas。
  - **自动回退**：默认启动器用 `TerminalSessionView.start()`，失败或 `TerminalSessionStarter` 抛异常时捕获原因、移除终端样式并在同一节点内安装 `WorkbenchConsoleView`，后续所有 `ConsoleSession` 调用委托旧控制台；`startFailure()` / `terminalBacked()` 可诊断。
  - **布局修正**：`TerminalCanvas` 设 `maxSize(MAX, MAX)`，`TerminalConsoleView.paneRoot` 设 `min(0,0)` / `max(MAX,MAX)`，并 `VBox.setVgrow(canvas, ALWAYS)`，解决终端画布只占 720×360 首选尺寸、未铺满抽屉的问题。
- **Workbench / 样式 / 文案**：`Workbench` 构造 ConsoleDeck 时传 `preview.isBlank() ? AUTO : LEGACY`，`applyLayout` 末尾补 `consoleDeck.refreshWorkspace()` 以便恢复可见 Console 时懒启动；`drawer.css` 增加 `.fx-terminal-pane` / `.fx-terminal-view` 深色底 `#0f1117`；控制台设置说明文案改为「terminal output / 新建控制台会话生效」。
- **测试**：新增 `TerminalConsoleViewTest` 5 项（懒启动 + 设置生效 + 运行命令 + 改字体不重启 + 停止关闭；未挂场景不启动且用最新工作区；启动失败回退旧控制台；ConsoleDeck 多会话终端 + 设置同步 + 停止 + 尺寸铺满；ConsoleDeck 启动失败回退）；`WorkbenchConsoleViewTest` 4 处 ConsoleDeck 显式改用 `Backend.LEGACY`。定向 43 项全绿（`TerminalConsoleViewTest`、`WorkbenchConsoleViewTest`、`WorkbenchDrawerMaximizeTest`、`TerminalCanvasTest`、`TerminalKeyEncoderTest`、`VtTerminalTest`）。
- **真机验证（WMI Job 外）**：默认 `ConsoleDeck` 走真实 ConPTY：首会话启动成功 `terminalBacked=true`；`runInNewSession("Write-Output P4_DECK_OK; Get-Location")` 输出包含 `P4_DECK_OK` 且 cwd 为 `D:\IdeaProjects\FableCode`；同会话内启动真实 `opencode.exe` 进入全屏 TUI（`title=OpenCode alt=true size=150x29 mouse=1003 running=true backed=true`）；`stopCommand()` 后 `running=false`。1080×560 快照 `target\smoke\p4-console.png`：顶部 `Console 1 / Console 2` 会话条铺满宽度，opencode logo / 输入框 / 状态栏完整居中。
- **下一步**：P2 `UnixPty` 已由 §2.107 完成（Linux/macOS 自动启用新终端）；P5 真机验收与收尾已由 §2.108 完成。

### §2.105 2026-12-16 TUI 支持 P3：JavaFX Canvas 终端视图与会话接线

- **新增 `com.fablecode.terminal.ui`**：
  - `TerminalPalette`：深色 xterm 调色板（背景 `#0f1117`、前景 `#d8dee9`、光标 `#7aa2f7`、选区 `#7aa2f7` 0.35 透明），解析 16 色 ANSI、256 索引色与真彩；`dark()` 工厂。
  - `TerminalCanvas extends Region`：内嵌 `Canvas` 按 `VtTerminal` 单元格绘制 SGR（粗 / 斜 / 下划线 / 删除线 / 反显 / 隐藏 / dim）、16 / 256 / 真彩色、CJK 宽字符与组合字符、选区高亮；支持滚回历史（滚轮 / `scrollBy` 夹到范围）、鼠标拖选、`selectAll` / `selectionText` / `copySelection` / `pasteClipboard`（尊重 bracketed paste）、`clearTerminal`；右键 `FPopover`（Copy / Paste / Select all / Clear terminal）；块 / 下划线 / 竖条光标与 530ms 闪烁；键盘映射走 `TerminalKeyEncoder`（方向键应用模式、修饰键、Ctrl/Cmd+Shift+C/V、Alt 前缀、KEY_TYPED 文本），鼠标追踪（?1000/1002/1003，SGR ?1006 与传统 X10 编码）与滚轮；焦点 / 尺寸变化重算行列并回调 `setResizeHandler`；`setFont(family,size)` 重算网格；`requestRedraw` 任意线程安全合并；`dispose` 停动画与浮层。
  - `TerminalSessionView`：绑定 `PtySession` + `VtTerminal` + `TerminalCanvas`。`start()` 用 `PtyBackends.open(PtySpec.of(...))`；`attach(PtySession)` 供测试注入；后台读线程持续 `feed` + 请求重绘；`terminal.setResponseHandler` 把 DSR / DA 应答写回 PTY；Canvas 输入写回 PTY、resize 同步 `session.resize`；`stop()` 终止子进程、`close()` 关 PTY + 等读线程 + 释放 Canvas；`onExit` / `onError` 回调；`isRunning` / `exitCode` / `focus`。
  - `TerminalShell`：按 `AppSettings.Console.shell` 解析交互式默认 Shell（Windows auto 优先 `pwsh.exe` 再 `powershell.exe`，均加 `-NoLogo`；其它平台用 `$SHELL` / `/bin/bash` / `/bin/sh`）。
- **接口补充**：`VtTerminal` 增加 `totalDisplayLines()` / `displayLine(int)`，`VtScreenBuffer` 增加 `scrollbackRow(int)`；`TerminalKeyEncoder` 增加 `encodeMouse(button, col, row, press, motion, sgr, shift, alt, ctrl)`（SGR `CSI < b;x;y M/m` 与 X10 6 字节编码，滚轮 64/65，移动 32+3）。`I18nKeys` / 两份 `messages*.properties` 增加终端右键菜单 4 键。
- **测试**：`TerminalCanvasTest` 6 项（布局网格与字体变化、离屏绘制彩色 / 宽字符 / 反显、键盘编码、滚回 / 全选 / 清屏、假 PTY 驱动会话读写 / resize / DSR 应答、Shell 解析）新增；`TerminalKeyEncoderTest` 补鼠标编码（5 项）；`VtTerminalTest` 13 项。定向 24 项全绿。
- **真实 TUI 验证**：Job 外 WMI 探针通过 `TerminalSessionView` 在 ConPTY 启动真实 `opencode.exe`（`opencode.exe`，工作区 `D:\IdeaProjects\FableCode`），1100×680 离屏快照 `target\smoke\terminal-canvas.png` 正确渲染 opencode logo、输入框、`Build · Big Pickle OpenCode`、`D:\IdeaProjects\FableCode:tui`、`shift+tab agents` / `ctrl+p commands` 与右下角 `2.4.2`；状态 `title=OpenCode alt=true cols=152 rows=37 mouse=1003 err=null`。
- **下一步**：P2 `UnixPty` 仍为占位；P4 将新终端接入 `ConsoleDeck` / 设置（保留旧 `WorkbenchConsoleView` 回退），然后做 P5 真机验收与收尾。

### §2.104 2026-12-16 TUI 支持 P1：纯 Java VT 终端内核与键位编码

- **新增 `com.fablecode.terminal.vt`（不依赖 JavaFX / 原生库）**：
  - `VtTerminal`：UTF-8 流式解码（多字节字符可跨 read）、VT 状态机（GROUND / ESC / CSI / OSC / DCS-APC 忽略）、主屏 + 备用屏（?47 / ?1047 / ?1049）、行列缓冲、光标与延迟换行（pending wrap）、滚动区域 DECSTBM、行 / 字符插入删除（IL / DL / ICH / DCH / ECH）、擦除（ED 0-3 / EL 0-2）、SGR（粗体 / 斜体 / 下划线 / 闪烁 / 反显 / 隐藏 / 删除线 / 16 色 / 256 色 / 真彩，支持 `38;5;n`、`38;2;r;g;b` 及冒号形式 `38:2::r:g:b`）、DECSC / DECRC、DECALN、OSC 标题、DSR / DA 应答（通过 `setResponseHandler` 回写 PTY）、制表位（HTS / TBC / CHT / CBT）、REP、光标样式 DECSCUSR、模式（DECCKM ?1、DECOM ?6、DECAWM ?7、DECTCEM ?25、IRC ?4、LNM ?20、bracketed paste ?2004、鼠标追踪 ?1000/1002/1003 + SGR ?1006、同步输出 ?2026）、RIS / DECSTR 复位、resize 保留内容并修正截断宽字符、滚回历史上限（默认 2000 行）。
  - `VtScreenBuffer`（主 / 备屏各行与滚回历史，整屏向上滚动才入历史）、`VtCell`（text / attributes / width，宽字符续格 width=0）、`TerminalAttributes`、`TerminalColor`（DEFAULT / INDEXED / RGB）、`TerminalWidth`（CJK / emoji 宽字符与组合字符判定）。
  - 读取接口：`cell(row,col)`、`rowText(row)`、`visibleLines()`、`visibleCells()`、`scrollbackCells()`、`scrollbackLines()`、光标 / 模式 / 标题 / 滚动区域等 getter，全部同步便于读线程 feed、UI 线程取快照。
  - `TerminalKeyEncoder`：方向键 / Home / End 区分普通与应用光标键模式，带修饰键参数；Insert / Delete / PgUp / PgDn / F1-F12；Enter / Backspace / Tab / Shift+Tab / Esc；`encodeChar` Ctrl 控制字符（Ctrl+C 等）与 Alt 前缀；`encodeText` UTF-8；`encodePaste` 支持 bracketed paste 包装及非 bracketed 换行转 CR。
- **测试**：新增 `VtTerminalTest` 13 项（文本换行 / 滚回、pending wrap 与 ?7、光标移动 / 擦除、滚动区域、SGR 颜色与属性、1049 备用屏恢复、模式与 reset、宽字符 / 组合字符 / 换行、UTF-8 拆分与非法字节、OSC 标题 / DSR / DA、ICH / DCH / ECH / REP / 插入模式 / origin mode、IL / DL / resize、DECALN / DECSTR）与 `TerminalKeyEncoderTest` 4 项，共 17 项全绿。
- **真实 TUI 联调**：临时探针在 Job 外通过 ConPTY 启动 `opencode.exe`，把输出实时喂给 `VtTerminal`：6 秒后得到 `title=OpenCode`、`alt=true`、`cursor=16,16`、`style=1`、`mouse=1003/true`、`bracketedPaste=true`，屏幕正确渲染出 opencode logo、输入框、状态栏与 `D:\IdeaProjects\FableCode:tui`；纯 Java 内核可直接承载真实全屏 TUI。
- **下一步**：P2 `UnixPty`（Linux / macOS PTY），P3 JavaFX Canvas 终端视图（按 `VtCell` 绘制、光标闪烁、选区 / 复制、滚轮滚回、鼠标事件与键位映射到 `TerminalKeyEncoder`），P4 接入 `ConsoleDeck` 与设置（保留旧 `WorkbenchConsoleView` 回退）。

### §2.103 2026-12-16 TUI 支持 P0：JDK 25 FFM Windows ConPTY 后端

- **架构方案**：纯 JDK 25 FFM（不引入 JNA / pty4j）→ 原生 ConPTY / Unix PTY 后端 → 纯 Java VT 终端内核（P1）→ JavaFX Canvas 终端视图（P3）→ 接入 `ConsoleDeck` 与设置（P4，旧行模式 `WorkbenchConsoleView` 作为回退）。按 P0 技术验证 → P1 终端内核 → P2 Unix PTY → P3 视图 → P4 接入 → P5 验收收尾推进。
- **P0 新增 `com.fablecode.terminal.pty`**：`PtySize`（默认 100x30）、`PtySpec`（command / workingDirectory / environment / size，`of` 默认注入 `TERM=xterm-256color`、`COLORTERM=truecolor`）、`PtySession` 接口（write / read / resize / isAlive / exitCode / terminate / close）、`PtyBackends`（按 `os.name` 分派）、`UnixPty`（P2 占位，`isSupported=false`）。
- **`WindowsConPty` FFM 后端**：用 `java.lang.foreign` 调用 `kernel32.dll` 的 `CreatePipe` / `CreatePseudoConsole` / `ResizePseudoConsole` / `ClosePseudoConsole` / `InitializeProcThreadAttributeList` / `UpdateProcThreadAttribute` / `DeleteProcThreadAttributeList` / `CreateProcessW` / `WaitForSingleObject` / `GetExitCodeProcess` / `TerminateProcess` / `CancelIoEx` / `ReadFile` / `WriteFile` / Job Object（`CreateJobObjectW` / `SetInformationJobObject` / `AssignProcessToJobObject` / `TerminateJobObject`）与 `CloseHandle`。`COORD` 在 x64 打包为 `(cols & 0xffff) | ((rows & 0xffff) << 16)`；`STARTUPINFOEXW` 的 `PROC_THREAD_ATTRIBUTE_PSEUDOCONSOLE = 0x00020016`；子进程 `dwFlags` 置 `STARTF_USESTDHANDLES` 但三个标准句柄保持 NULL，避免继承父进程被重定向的标准流；输入 read / 输出 write 端在 `CreateProcessW` 成功后再关闭；Job Object 设 `KILL_ON_JOB_CLOSE` 保证关闭会话回收子进程树。
- **根 `pom.xml`**：Surefire 增加 `--enable-native-access=ALL-UNNAMED`。
- **测试与探针**：`WindowsConPtyTest`（3 项：一次性命令输出、交互写入 + resize + exit、terminate + close 幂等）用 `-Dfablecode.pty.integration=true` 启用，默认跳过（受限 Job 如本机 Agent 工具/IDE 沙箱里 `CreatePseudoConsole` 会返回 `0x80070006`，需在普通终端运行；本轮通过 WMI 在 Job 外启动 Maven 验证 3 项全绿）。独立探针验证 `cmd.exe`、`pwsh.exe -NoLogo` 交互，以及直接启动 `opencode.exe` 时 ConPTY 输出含 513 个 ESC 的完整 TUI 重绘序列（`Starting background srv...`、状态栏、Build 标签等）；`opencode.cmd` 包装脚本被 Ctrl+C 中断时会停在「终止批处理操作吗」提示，故后续启动命令优先直接解析真实可执行文件或 `cmd /d /c`。
- **下一步**：P1 纯 Java VT 终端内核（屏幕缓冲、光标、SGR/256 色/真彩、备用屏、滚回、键位编码），P2 `UnixPty`（Linux/macOS FFM 或外部工具方案），P3 JavaFX 终端视图，P4 接入 `ConsoleDeck` 与设置。

### §2.102 2026-12-16 会话消息菜单：用户消息再次发送；用户 / Agent 消息引用到输入框

- **消息菜单入口**：每条 `FMessage` 身份行右上角新增「…」按钮，消息区域右键也可弹出同一 `FPopover`（有文本选区时仍优先走选区右键菜单）；`FMessage.action(Node)` 用叠层放在身份行右上角，不改变原身份行高度。
- **引用（Quote）**：用户与 Agent 消息都支持，整条消息以引用卡片显示在输入框上方（不把裸 Markdown 塞进草稿）：左侧强调条 + `QUOTE` 图标 + `Quoted message` 标题 + 单行摘要（约 140 字符省略，完整原文进 tooltip）+ 移除按钮，支持多条；发送时按顺序拼成 Markdown 引用块（每行 `> `）放在回复正文之前，成功后随草稿清空；排队消息取回时前导引用块还原成卡片。纯附件消息生成 `[Image: 名称]` / `[File: 名称]` 占位文本；流式消息定稿后替换为完整正文引用。
- **再次发送（Resend）**：仅用户消息提供，重新提交原文本、可用图片与文件引用；沿用发送前校验，丢失文件会提示并从载荷剔除；运行中走控制器自动入队，草稿不动。
- **i18n 与样式**：新增 `CONVERSATION_MESSAGE_QUOTE` / `CONVERSATION_MESSAGE_RESEND`（Quote / Resend）与 `UI_COMPOSER_QUOTE_LABEL` / `UI_COMPOSER_QUOTE_REMOVE`；`components.css` 新增 `.f-message-menu`，`shell.css` 新增 `.fx-composer-quote*`；`LucideIcon` 新增 `QUOTE`。
- **测试**：新增 `SessionMessageActionsTest`（3 项：菜单项与 Quote / Resend、消息右键打开菜单、排队消息取回还原引用卡片）；引用 / 输入器 / 样式守卫 / 国际化定向 22 项全绿；`long` 预览确认「…」位置正常，新增 `composer-quote` 预览场景确认引用卡片布局。

### §2.101 2026-12-16 Console 最大化 / 还原后焦点回输入框；点击控制台任意区域也可出光标

- **最大化后光标丢失**：`Workbench.setDrawerMaximized` 在切换最大化 / 还原后，若 Console 页签可见则调用 `consoleDeck.focusInput()`（延迟到事件循环执行），避免焦点停留在最大化按钮上；`WorkbenchConsoleView.focusInput()` 同步把输入光标放到文本末尾。
- **点击任意位置出光标**：`WorkbenchConsoleView` 在控制台根节点监听 `MOUSE_CLICKED`：点击输出文字、提示符或下方空白区域时聚焦输入框并把光标放到末尾（运行中则聚焦面板保留 Ctrl+C）；点击输入框自身与滚动条保持控件默认行为；拖选文字时 `FTextSelection` 会消费 clicked，不会抢走选区焦点。
- **测试**：`WorkbenchConsoleViewTest` 新增 `clickingConsoleAreaFocusesInput`（12 项）、`WorkbenchDrawerMaximizeTest` 新增 `maximizeAndRestoreRefocusConsoleInput`（2 项），共 14 项全绿。

### §2.100 2026-12-16 Console 页签右键 Close others / Close all；会话页签溢出横向滚动

- **右键菜单**：`ConsoleDeck` 会话页签右键菜单顺序为 `Stop current command`（非运行态禁用）→ `Close console` → `Close others`（仅 1 个会话时禁用，保留右击会话并选中）→ `Close all`（清空全部会话、关闭进程并自动补一个新会话，编号继续递增）；新增 i18n `UI_CONSOLE_CLOSE_OTHERS` / `UI_CONSOLE_CLOSE_ALL`。
- **溢出处理**：会话条改为「固定 `+` 新建按钮 + 横向滚动视口 + 左右 chevron 溢出箭头」；页签过多时隐藏原生横向滚动条，支持鼠标滚轮横向滚动、点击左右箭头按视口 80% 翻页；新建 / 选中 / 关闭会话后自动把当前页签滚进视口；布局宽度 / 页签位置变化时通过 `pendingReveal` + `scheduleReveal` 延后到布局完成后计算，避免窗口缩放或首帧布局时滚动位置失效。`LucideIcon` 新增 `CHEVRON_LEFT`，`drawer.css` 增加会话滚动容器与箭头样式。
- **TUI 评估**：当前 Console 为 `ProcessBuilder` 管道 + 按行输出去 ANSI 的轻量命令控制台，不是 PTY；`opencode` 等 TUI 需要 ConPTY / PTY + 终端模拟器（VT 解析、屏幕缓冲、光标与按键）或嵌入成熟终端组件，属于中高复杂度改造，本轮仅通过页签右键强停兜底。
- **测试**：`WorkbenchConsoleViewTest` 新增 `consoleTabMenuClosesOthersAndAll`、`consoleSessionBarScrollsAndRevealsActiveTabOnOverflow`（11 项）；与 `AppCssGuardTest`、`I18nTest` 共 21 项全绿。

### §2.99 2026-12-16 移除 Output 抽屉；Console 页签右键强停 + 关闭按钮常显

- **移除 Output 抽屉**：删除 `DRAWER_OUTPUT`、`Workbench` 的 `outputLines` / `outputScroll` / `outputQueue` / `pendingOutputLines` / `outputUiVisible` / `outputFollowing` / `onAgentStderr` / `bindProductionDrawers` / `syncOutputUiVisible` / `acceptStderr` / `pendingOutputLineCount` 与 `scrollToTail(FScrollPane…)`；抽屉只保留 `Console` / `Logs` 两个页签。`SessionController` 移除 `onStderr` 回调，`AcpSessionService` 移除 `Event.AgentStderr`（stderr 仍通过 `AppLog.infoRaw(LogChannel.AGENT_STDERR, line)` 写入 Logs）；`AppSettings.Layout.drawerTab` 仅接受 `console` / `logs`，旧配置 `output` 回退 `console`。清理 `UI_DRAWER_OUTPUT_NOTE` / `UI_OUTPUT_EMPTY` / `DRAWER_OUTPUT_NOTE` / `messages*.properties` / `drawer.css` / `typography.css` / `PreviewFixtures.output()`；`PreviewScene` 对话类场景不再默认展开抽屉，`drawer` 场景改开 Logs。
- **Console 页签右键强停**：`ConsoleDeck` 会话页签增加 `FPopover` 右键菜单（标题 `Console N`）：`Stop current command`（仅 `isRunning()` 时可用，调用包内可见的 `WorkbenchConsoleView.stopCommand()` 结束子进程树，用于 `opencode` 等 TUI 卡住）与 `Close console`（始终可用，关闭最后一个会话自动补新会话）。会话关闭按钮改为始终显示，不再在仅剩一个会话时隐藏。
- **测试**：`WorkbenchConsoleViewTest` 新增 `consoleTabMenuStopsRunningCommandAndSingleTabCanClose`（9 项）；`WorkbenchLogTest` 新增 `drawerHasOnlyConsoleAndLogsTabs`、移除 `collapsedDrawerBuffersStderr`（5 项）；`SettingsStoreTest` 往返改用 `logs` 并覆盖旧 `output` 回退 `console`；定向 42 + 4（FableUI CssIntegrityTest）项全绿。

### §2.98 2026-12-16 删除 Git 面板头部 Merge upstream 与状态栏 Copy path；评估 Output 抽屉

- **Git 面板**：删除 `gitMergeTool`（头部工具由 6 个减为 5 个：Fetch / Pull / Commit / Push / Refresh）及 `performGitOperation("merge")` 分支；同步移除只服务于该入口的 `GitService.merge(Path)`、`WorkspaceService.merge(Path)`、`UI_GIT_MERGE` / `UI_GIT_MERGE_OK` 与 `GitSyncTest.fetchThenMergeUpstream`。分支切换浮层右键的 `Merge current branch into …` 与合并态横幅保留。
- **状态栏**：删除 `statusCopyPath`、`copyActiveFilePath()`、`UI_FILE_COPY_PATH` 与 `.fx-status-copy` 显隐逻辑；文件页签路径 / Modified 文案保留，复制文件名与绝对路径继续走文件树 / 主页签右键菜单。
- **Output 抽屉评估**：Output 只显示 Agent 子进程 stderr 脱敏后的内存视图（最多 2000 行、换会话清空、不显示 ACP stdout / 控制台命令输出）；相同 stderr 也会以 `agent-stderr` 通道写入日志并出现在 Logs 抽屉，当前属于诊断便利入口而非独立数据源，暂未删除。
- **测试**：`WorkbenchGitChromeTest`、`GitSyncTest`、`GitPanelMergeBannerTest`、`BranchSwitcherGroupsTest`、`WorkbenchLogTest`、`I18nTest`、`AppCssGuardTest` 共 45 项全绿。

### §2.97 2026-12-16 抽屉最大化：工具栏按钮撑满中央区 + 打开文件/会话自动沉底

- **最大化 / 还原**：`LucideIcon` 新增 `MAXIMIZE_2` / `MINIMIZE_2`；`Workbench.initDrawer` 在抽屉工具栏右侧加入最大化按钮（`fx-drawer-maximize`），点击切换图标与提示（`ui.drawer.maximize` / `ui.drawer.restore`）；`Workbench.setDrawerMaximized` 最大化时隐藏 `tabBar` 与 `centerPaneWrap`（页签栏 + 内容宿主），记录原高度，调用 `FDrawer.setFilled(true)`（minHeight=0、maxHeight=∞、VGrow=ALWAYS、样式类 `maximized`）让抽屉撑满中央区；还原时恢复 `tabBar` 可见性绑定、显示内容宿主并还原高度。抽屉折叠监听：最大化时点收起先还原布局再折叠。
- **自动沉底**：`sinkDrawerIfMaximized()` 在激活页签、打开文件 / diff / 提交内 diff、打开会话页签、打开设置页前调用；抽屉最大化时打开文件或会话会自动还原到底部停靠，并恢复最大化前的高度。
- **测试**：新增 `WorkbenchDrawerMaximizeTest`（1 项）：最大化隐藏页签区并撑满中央区、再次点击还原原高度、最大化后 `newSession()` 自动沉底。

### §2.96 2026-12-16 控制台 Ctrl+C 终止 / 右键 Clear / 命令结束自动聚焦输入框

- **Ctrl+C 终止进程**：运行中把焦点从隐藏的输入行交给 `WorkbenchConsoleView` 面板自身（`focusTraversable` + `requestFocus`），Ctrl+C 由面板事件过滤器接住（不再依赖场景级过滤器，后台控制台会话不会误收）；启动新命令前清空旧选区，避免 Ctrl+C 被选区复制逻辑吞掉。`stopCommand` 结束子进程树，退出后补 `Process stopped`。
- **右键 Clear**：`FTextSelection` 新增 `addMenuAction(label, action)`，可配置自定义右键动作；有选区时排在复制 / 添加到输入框之后，无选区时右键控制台空白处也会弹出菜单。控制台注册 `UI_CONSOLE_CLEAR`（Clear console），点击调用 `clearOutput` 清空输出（不影响运行中进程）。
- **光标自动出现**：命令结束后 `finishRun` 显示提示符输入行并调用 `focusInput()` 自动聚焦输入框（光标恢复）；`focusInput` 改为按状态聚焦：空闲且可见 → 输入框，运行中 → 面板；抽屉收起 / 页签隐藏时不抢焦点。
- **测试**：`WorkbenchConsoleViewTest` 新增 `rightClickMenuProvidesClear`（8 项），Ctrl+C 用例改为在面板层派发事件；全量 `mvn -o -pl app -am test`：FableUI 126 + App 891 / 0 失败 / 0 错误 / 6 跳过。

### §2.95 2026-12-16 控制台输出 ANSI 清洗 + 初始提示符可复制 + 运行中隐藏提示符行

- **ANSI 乱码**：`WorkbenchConsoleView` 输出入队前统一 `stripAnsi`（去 CSI / OSC / 两字节 ESC 序列），PowerShell 7+ 启动包装追加 `$PSStyle.OutputRendering = 'PlainText'`；`Get-Command … | Select-Object Source` 等带颜色输出不再出现 `[32;1m` 残片。
- **初始提示符可复制**：选区根从输出行容器改为整个终端（输出 + 输入行），`FTextSelection` 自动跳过输入框 `Control`、只收集提示符 `Label`；未执行过命令时也能拖选 / Ctrl+C / 右键复制初始提示符行。
- **运行中不提前显示起始行**：命令启动后隐藏输入行（`visible` / `managed=false`），命令结束并补齐输出与退出码后再恢复显示下一轮提示符；运行期间在场景层挂 Ctrl+C 监听，输入行隐藏后仍能终止命令。
- **测试**：`WorkbenchConsoleViewTest` 新增 `stripsAnsiEscapeSequencesFromProcessOutput`、`promptRowSelectableAndHiddenWhileRunning`（7 项全绿）；工作目录断言改为 `toRealPath()` 比较，避免 Windows 8.3 短路径环境误判。

### §2.94 2026-12-16 控制台拟真化 + 多会话 + 脚本内外运行 + Tab 右键 Run

- **拟真化**：`WorkbenchConsoleView` 删除顶部工具条与 Run / Clear / Stop 按钮；工作目录并入输入行提示符（Windows `PS <cwd>>`，其它平台 `<cwd> $`），Enter 执行、Ctrl+C 杀掉运行中进程树、内置 `clear` / `cls` 清屏；`drawer.css` 控制台背景改用更深的 `-fx-fableui-sunken`，输入行与输出同一滚动容器。
- **多开**：新增 `ConsoleDeck`（会话条 `Console N` + `+` 新建 + 关闭按钮，每个会话独立 `WorkbenchConsoleView` 状态）；`Workbench` 抽屉 Console 页签改挂 `ConsoleDeck`，工作区刷新 / 字体设置 / 应用退出广播到全部会话；«Run in Console» 新开会话执行不打断旧会话。
- **抽屉顺序**：Console 页签移到第一位并作为默认页签（`activeDrawer` 默认 `console`；`AppSettings.Layout` 规范化与默认值同步支持 `console`，旧值 `activity` 归一为 `console`）。
- **脚本运行**：`ScriptRunner.internalCommand(Path, os)` 按后缀生成控制台内运行命令（ps1/bat `& 'path'`、cmd vbs cscript、shell / awk / tcl / expect 对应解释器，路径按 PowerShell / POSIX 单引号转义）；文件树脚本右键拆为 **Run in Console**（内部，自动展开抽屉 Console 并新开会话）与 **Run Externally**（原有外部窗口）；打开脚本文件的主页签右键同样提供两项 Run（`Workbench.showTabContextMenu` 按 `WorkspacePanelView.isScriptFile` + 文件存在判定）。
- **测试与预览**：`WorkbenchConsoleViewTest` 5 项（含 Enter 执行 / clear 历史 / Ctrl+C 停止 / 多会话 deck 内部运行 / 无工具条校验）；`FFileTreeInteractionTest`、`ScriptRunnerTest`、`SettingsStoreTest` 同步更新；定向测试全绿，`console` 场景离屏预览通过。

### §2.93 2026-12-16 控制台字体 / PowerShell 设置 + 输入输出一体化 + 状态栏 Console 入口

- **控制台设置**：`AppSettings` 新增 `Console(fontFamily, fontSize, shell)`（字号 8–24 按 0.5 取整，shell 只接受 `auto` / `pwsh` / `powershell`）与 `withConsole`；Settings 左侧导航新增 **Console** 分区（`SettingsConsolePage`），可配置控制台字体（含 Default monospace stack + 系统字体列表）、字号（减 / 输入 / 加，非法字号不允许保存）、PowerShell 版本（Auto 优先 PATH 中 `pwsh`，否则 `powershell.exe`；可显式选 PowerShell 7+ / Windows PowerShell 5.1）。保存后 `Workbench.saveConsoleSettings` 落盘并调 `consoleView.applySettings`，输出行 / 输入框 / 提示符立即换字体；PowerShell 版本在下一条命令生效（`commandFor` 新增 shell 参数重载）。
- **输入输出一体化**：`WorkbenchConsoleView` 把输出行 `rows` 与输入行（`>` 提示符 + 透明无边框输入框）放进同一个 `fx-console-terminal` 滚动容器，输入行紧跟在输出末尾；移除独立底栏 `.fx-console-input-bar`，Run / Clear / Stop 收进顶部工具条；`drawer.css` 增加 `.fx-console-terminal` / `.fx-console-input-row` 与无底无边框输入框覆盖；`typography.css` 等宽字体清单登记 `.fx-console-input` / `.fx-console-prompt`。
- **状态栏入口**：`statusDrawer` 由 Clock / `Drawer` 改为 `SQUARE_TERMINAL` 图标 + `Console` 文案；抽屉收起时点击直接展开 Console 页签，展开时折叠。
- **测试与预览**：`WorkbenchConsoleViewTest` 扩到 4 项（PowerShell 版本、设置模型规范化、字体应用、输入行位于输出滚动容器内且无独立输入栏）；`SettingsPagesTest` 新增 Console 分区保存 / 校验 / Cancel 用例；定向 42 项全绿；新增 `console`、`settings-console` 离屏预览场景并截图验证。

### §2.92 2026-12-16 底部抽屉内置命令控制台（Console）

- **入口与布局**：底部抽屉新增第三个页签 `console`（`SQUARE_TERMINAL` 图标，`DRAWER_CONSOLE`），`WorkbenchConsoleView` 构建：顶部工具条（当前工作目录 + 状态 + Clear + Stop）→ 可拖选复制的等宽输出区（`FScrollPane` + `FTextSelection`）→ 底部输入行（`>` 提示符 + `FTextField` 等宽输入 + Run）。展开页签 / 切换工作区 / 恢复抽屉布局时刷新工作目录并聚焦输入框；应用退出 `close()` 终止仍在运行的命令。
- **执行**：单命令模式，`ProcessBuilder` 在工作区目录（缺省回退 `user.dir`）启动；Windows 走 `powershell.exe -NoProfile -ExecutionPolicy Bypass -Command` 并强制 UTF-8 输出，其它平台走 `/bin/sh -c`。stdout / stderr 分线程按 UTF-8 逐行读入队列，FX 线程每脉冲最多 200 行批量落行（最多保留 600 行，用户停在底部时跟底）；命令回显、stderr、退出码 / 停止 / 失败状态分别着色；运行中禁用 Run、可 Stop（先杀子进程树再杀 Shell），退出收尾前同步排空当前 token 的剩余输出保证退出码在最后。
- **历史与清屏**：↑ / ↓ 翻历史命令（最多 100 条，相邻重复合并，首次上翻保留当前草稿）；Clear 只清界面输出与选区，不清历史；启动失败给出错误行与 Failed 状态。
- **测试**：新增 `WorkbenchConsoleViewTest` 3 项（平台命令包装；在工作区真实执行命令、输出与工作目录校验、清屏 + 历史上下翻；Stop 终止长命令并恢复按钮状态）；定向 Console 3 + Logs 2 + Log 5 共 10 项全绿。CSS 增加 `.fx-console-*`（`drawer.css`），等宽字体清单在 `typography.css` 登记 `.fx-console-line`，i18n 中英 key 同步。

### §2.91 2026-12-16 关闭运行中会话页签后保持后台运行，重开原样接回

- **行为**：关闭页签时若会话正在进行中（`RUNNING` / `WAITING` / `WAITING_QUESTION`，或控制器仍有在途回合且非历史恢复），不调用 `controller.close()` / `pane.dispose()`，改为从 `sessionTabs` / `panes` / `tabBar` 摘除并登记到 `backgroundSessions`（保留原 tabId 与会话 id 映射）。左栏列表通过 `stateOf()` 同时扫描可见与后台会话，行状态继续实时显示 Running / Waiting；后台状态变化仍走 `queueSessionRowSync`；标题同步也覆盖后台页。会话结束（进入 IDLE / FAILED 且不 busy）后延迟 1.2s 释放（避开终态到队列续发的瞬时切换），期间重新运行会取消释放；释放时关闭控制器落盘、销毁页面并让列表行回落 Ready。
- **重开复用**：`sessionsView` 打开行改走 `openSessionFromList`；已打开页签聚焦，`sessionTabBySession` 命中后台会话则 `reattachBackgroundSession` 接回原页面与控制器、沿用原 tabId（`nextSessionTabId` 跳过后台占用 id），不重复恢复/启动 Agent。`pane` 重新挂回场景后现有 scene listener 会自动恢复活动扫光 / Jump to latest 转圈。
- **强制终止路径**：删除会话、切换工作区关闭别项目会话、应用退出通过 `forceCloseTabIds` 或直接 `releaseBackgroundSession` 真正关闭控制器与页面，不转入后台；`Workbench.close()` 同时释放 `backgroundSessions` 与所有 `backgroundReleases` 定时器。
- **测试**：新增 `WorkbenchBackgroundSessionTest`（运行中关页签转入后台且列表保持 Running → 后台变 Waiting 同步 → 从列表重开复用同 pane / 原 tabId → 再关后跑完自动释放；空闲会话关页签不留后台）；定向 `WorkbenchBackgroundSessionTest` 2 + `WorkbenchSessionSelectionTest` 3 + `WorkbenchSessionScopeUiTest` 1 + `WorkbenchSessionSyncTest` 7 + `WorkbenchWorkspaceSwitchTest` 3 共 16 项全绿。

### §2.90 2026-12-16 package-portable.ps1 在 Windows PowerShell 5.1 下 `java -version` 报 NativeCommandError

- **现象**：文件树右键 Run 运行 `scripts/package-portable.ps1`，在 Windows PowerShell 5.1 下第 58 行 `java -version 2>&1` 被 `$ErrorActionPreference = 'Stop'` 当成终止错误（`NativeCommandError` / `RemoteException`），打包刚开始就中断。
- **原因**：`java -version` 把版本写到 stderr；PS 5.1 下 `2>&1` 会把原生 stderr 包装成 ErrorRecord，遇 Stop 直接终止。
- **修复**：不再调用 `java -version`，改为读取 JDK 根目录 `release` 文件的 `JAVA_VERSION=` 行做 25 版本校验；JDK 版本不符或文件缺失时给出清晰报错。已在 Windows PowerShell 5.1 下验证语法解析和版本判断通过。
- **清理 dist 失败加固（同轮后续）**：结束进程改为按「进程名 + 可执行路径位于 `dist\` 下」一起识别（jpackage 启动器会拉起同路径子进程），循环重查并最多等 10 秒，杀进程后额外等 500ms 让文件句柄释放；删 `dist` 的重试从 3×700ms 提到 12×500ms，不再静默吞掉错误，失败时带上最近一次删除异常（能指出具体被占用的 jar）和占用排查提示。

### §2.89 2026-12-16 Jump to latest 运行态边框转圈

- **效果**：会话运行中（非 READY / FAILED，与现有活动扫光同源）且 Jump to latest 按钮可见时，按钮描边上叠加一段强调色圆弧（`-fx-fableui-accent-text`，96°、1.5px 圆头描边），绕按钮圆心匀速旋转（1100ms / 圈，线性、无限循环）；运行结束、按钮隐藏、视图不可见或离开场景时停止并回正，不残留在空闲态。
- **实现**：`ConversationView` 新增 `Arc` + 固定 36×36 装饰容器，叠在按钮之上、与按钮同定位（右下角，右 16 / 下 14），`mouseTransparent=true`，不改变 36×36 命中区；**几何修正**：不要旋转节点（`Arc` 的 layoutBounds 只包住部分弧段，交给 StackPane 居中会被按弧段包围盒偏移，导致圆周转圈走偏心轨迹），改为 `jumpSpinnerArc.setManaged(false)` 保持圆心固定在 (18,18)，用 `Timeline` 线性推进 `startAngle` 90° → -270°（1100ms/圈、无限循环）沿圆周转动；`updateJumpSpinner()` 统一按「`activityAnimated && jumpLatest.isVisible() && 在场景且可见`」启停动画，停止时将 `startAngle` 归位 90°；在 `updateActivityAnimation()`、`setJumpVisible()` 接线；CSS 新增 `.fx-jump-latest-spinner-arc`。
- **测试**：新增 `JumpLatestSpinnerTest`（上滚出现按钮后空闲无圆弧 → 运行出现并旋转且与按钮完全重合/鼠标穿透 → 圆弧圆心与按钮圆心重合且不被父容器重定位 → 停止运行收起停表 → 运行中 `scrollToLatest()` 隐藏按钮后同步停止）；定向 `JumpLatestSpinnerTest` 1 + `ConversationJumpButtonTest` 1 + `JumpLatestHitAreaTest` 2 + `ConversationActivityTest` 22 共 26 项全绿；几何修正后三项 4 项全绿。

### §2.88 2026-12-16 会话主对话滚动条消失修复（虚拟滚动宽度锁死）

- **现象**：主对话仍在滚（滚轮可用），但右侧纵向滚动条不可见；实机 UI 树确认滚动条存在，只是被推到中央区裁剪框外（x=2421，中央区右缘 x=2005），被右栏/裁剪层盖住。
- **根因**：不是 §2.85–§2.87 最近几轮功能改动。`ConversationView` 的 `FScrollPane` 使用自绘 `VirtualSkin`（继承 `SkinBase`），其计算出的 `minWidth/prefWidth` 会锁死在首次布局宽度（启动时先以无左右栏的宽中央区 1960 布局，随后恢复左 360 / 右 337.6 把中央区压窄到约 1275）。父级 StackPane 看到子滚动容器最小宽 1960，就按 1960 居中布局，10px 纵向滚动条被顶到会话页右侧 ~685px 之外，落在外层 `wrapPaneHost` 的 clip 之外，视觉上完全消失。
- **修复**：`ConversationView` 构造时显式 `setMinWidth(0)`、`scroll.setMinWidth(0)`，滚动容器宽度只跟会话页走，不再受虚拟皮肤首次布局宽度锁定。
- **测试**：新增 `ConversationScrollWidthTest`：40 条长会话在 1960 宽布局后再缩到 1275，断言滚动条仍为 VirtualSkin 可见、贴右缘且滚动容器宽度无残留。`ConversationActivityTest` 22 项、`WheelScrollPagingTest` 3 项同跑全绿（共 26 项）。

### §2.87 2026-12-16 文件树 / 页签右键复制 + 脚本外部运行 + 打包前结束进程

- **文件树右键**：新增 `Copy file name`（含后缀）、`Copy absolute path`（经 `pathResolver` 解析工作区绝对路径，解析不到时不显示）；脚本文件（`WorkspacePanelView.isScriptFile`，扩展名同图标脚本类）顶部额外显示 `Run`，通过 `ScriptRunner.run` 在外部启动：Windows 上 `.ps1/.psm1/.psd1` 开新 PowerShell 窗口（`-NoExit -ExecutionPolicy Bypass -File`）、`.bat/.cmd` 开新 cmd 窗口 `/k call`、`.vbs/.vbe` 用 `wscript.exe`、sh 系尝试 `bash`，其它退回系统默认程序；macOS / Linux 的 shell 脚本走终端。失败时在通知中心提示 `ui.file.run_failed`。
- **页签右键**：`Workbench.tabFilePath` 解析 `file:` / `diff:` / `commit:<hash>:<path>` 三类页签路径，菜单新增 `Copy file name` 与 `Copy absolute path`（会话 / 设置等页签不显示），原有关闭 / 关闭其它 / 全部关闭 / 新建会话保持不变。
- **打包脚本**：`scripts/package-portable.ps1` 清理 dist 前先强制结束正在运行的 `FableCode.exe`（按 `-Name` 进程名，最多等 5 秒，仍存在则报错），避免旧进程占用产物导致删除失败。
- **测试**：`FFileTreeInteractionTest` +2（脚本菜单 Run / 复制项、非脚本无 Run）、新增 `ScriptRunnerTest` 3 项、`WorkbenchTabFilePathTest` 2 项；定向测试全绿（含 `WorkspacePanelTest` 7、`I18nTest` 5），`package-portable.ps1` 通过 PowerShell 语法解析检查。

### §2.86 2026-12-16 文件树横向滚动条闪动修复 + Git runner 设置

- **文件树调宽横向条闪动**：根因是 `FFileTree` 把 `rows.minWidth` 绑定到上一次布局的 `scroll.viewportBounds` 宽度；`ScrollPaneSkin` 单次布局先算尺寸后更新视口，缩窄时仍用旧的大宽度判定内容溢出，每拖一步闪出一帧横向滚动条。
  修法：去掉该绑定，`FScrollPane` 改 `fitToWidth(true)`——内容窄于视口时 ScrollPane 把行撑满视口（悬停 / 选中底色仍整行），内容更宽时 `VBox` 的自然 `minWidth` 顶住视口并出现横向滚动条，均在单次布局内算准。
  新增 `FFileTreeResizeTest`（2 项）：连续逐像素缩窄不出现横向条且行宽跟随视口；长文件名能显示横向条、拉宽后收起。
- **Git runner 设置**：`AppSettings.Git` 增加 `runner` 字段（保留 3 参数构造兼容旧调用与旧 `settings.json`）；新增 `GitRunner` 解析优先级 `FABLECODE_GIT` → `GIT_EXECUTABLE` → 设置页自定义路径 → PATH 里的 `git`，每次执行命令前现取（保存后下一条命令生效）。`GitService` 所有进程创建点（状态 / 历史 / diff / 同步操作 / 凭据助手 / runGit）统一使用解析后的可执行文件。
  设置页 Git 分区新增 Git executable 分组：可编辑路径输入 + Browse / Clear；文案 8 个新键同步两份 properties。新增 `GitRunnerTest`（5 项）与 `SettingsPagesTest` 1 项 runner 保存 / 取消用例。
- **测试**：定向测试通过——`FFileTreeResizeTest` 2、`FFileTreeBatchTest` 1、`FFileTreeDragTest` 7、`FFileTreeInteractionTest` 3、`FFileTreeLazyTest` 7、`WorkspacePanelTest` 7；`GitRunnerTest` 5、`SettingsPagesTest` 7、`SettingsPaneCommandRunnerTest` 2、`GitCredentialTest` 6、`GitHistoryTest` 9、`GitReadStatusTest` 4。

### §2.85 2026-12-16 图标统一 + 提交图远端状态

- **分支浮层图标**：`BranchSwitcherView.branchRow` 本地分支（含当前分支）改用 `MONITOR`，远程分支用 `CLOUD`；新增 `LucideIcon` glyph `CLOUD` / `MONITOR` / `SQUARE_TERMINAL` / `FILE_TEXT` / `FILE_BRACES`（均为 Lucide 官方 24px 几何）。
- **文件树图标**：`WorkspacePanelView.fileKind` 按扩展名分 SCRIPT / CODE / IMAGE / BINARY / TEXT / OTHER 六类；脚本 `square-terminal`、代码 `file-braces`、图片 `file-image`（`png/jpg/gif/webp/svg/psd/...`）、二进制 `file-digit`（`exe/dll/jar/zip/pdf/mp3/mp4/...`，图片除外）、文本 `file-text`（`txt/md/json/yaml/properties/...`）、其余 `file`（未知扩展名 / 无扩展名如 `Makefile`）。位图缓存按 `script / code / image / binary / text / file` 六类共享，目录仍 `folder`。同日按用户要求共三次修正：二进制由 file-text → file-digit、图片独立 file-image、未识别兜底为 file。
- **页签图标与文件树一致**：`Workbench` 打开文件预览页签、Git diff 页签、提交 diff 页签的图标统一改调 `WorkspacePanelView.fileGlyph(path)`，不再固定 `FILE_CODE` / `FILE_DIFF`；新增 `LucideIcon.FILE_DIGIT` / `FILE_IMAGE`（`file-digit` / `file-image`）。
- **提交图远端状态**：
  - `GitHistory.remoteHashes(commits)` 从 `REMOTE` 引用种子沿父提交 BFS 求可达集合；`GraphLinesView` 对不在集合里的提交在时间列左侧显示 `Unpushed` 胶囊（`.fx-graph-unpushed`，悬停 tooltip 同步）。
  - `GitHistory.parse(raw, localBranches, remoteBranches)` 用真实分支名单校正 `%D` 分类，含斜杠的本地分支不再误判为远端；`GitService.readHistory` 附带调用 `readBranchRefs`。
  - 胶囊上限 2 → 3：288 默认宽下 `HEAD / main / origin/main` 三枚同时可见，远端分支不再被折成 `+1`。
  - `Workbench.sameHistory` 比较逐条 hash 时一并比较 `refs()`：push / fetch / 建删分支 / 切换分支即使 hash 不变也会重画提交图。
- **测试**：`GitHistoryTest` +2（带名单解析、远端可达）、`GitGraphPaneTest` +1（未推送标记及推送后消失）并更新折胶囊用例、`WorkspacePanelTest` +2（类别 glyph 映射、按类别共享位图）、`WorkbenchGitGraphTest` 补参考变化等价判断；定向测试全绿：GitHistory 9、LucideIcon 3、GitGraphPane 25、WorkspacePanel 7、BranchSwitcher 7、WorkbenchGitGraph 3、I18n 5、WorkbenchGitChrome 17、GitPanelNoRepo 1、GitPanelSelection 5（去重合计 82 项，0 失败）。
- **文案**：新增 `ui.git.graph.unpushed` / `ui.git.graph.unpushed_tip`（中英同步到 messages.properties / messages_en.properties）。离屏截图 `target\smoke\git-graph-remote.png` 确认三枚胶囊同时露出、无未推送标记（fixture 远端在最新提交）。

### 2.84 发布对话框填账号密码：经 Git 凭据助手落盘 + 认证失败提示（2026-12-16）

- **需求**：https 远端、本地没存账号密码时，后台 push 带 `GIT_TERMINAL_PROMPT=0` 没地方输密码。
  按方案 4 做：发布对话框提供「用户名 / 密码或令牌」，密码像命令行登录一样交给 Git 自己的凭据助手落盘。
- **服务层**（`GitService`，`WorkspaceService` 同名委派）：
  - `credentialTarget(url)`：只认 http / https，返回 protocol + host（+ 非默认 port）；SSH、本地路径返回 null。
  - `isValidCredentialUsername`（去空白后非空、无控制字符）/ `isValidCredentialPassword`
    （非空、无控制字符，空格与符号原样保留）。
  - `storeCredential(dir, url, user, password)`：走 `git credential approve`，按 git-credential 协议
    从 **stdin** 喂 `protocol / host / [port] / username / password`（不走 argv，密码不进进程列表）。
    落点由已配的 `credential.helper` 决定：本机系统级 `manager`（Git Credential Manager）→ Windows
    凭据管理器；`store` → `~/.git-credentials`。一个助手都没配时只给当前仓库
    `git config --local credential.helper store` 再存（等同原生开 store 明文落盘，之后的普通 push 也取得到）。
  - `rejectCredential(dir, url, user, password)`：`git credential reject`；推送若被认证拒绝，
    把刚存进去的错凭据删掉，免得错误密码赖在凭据管理器里。
  - `remoteUrl(dir, remote)`：`git remote get-url`——已有远端的发布框靠它判断该远端是不是 http(s)。
  - `isAuthFailure(message)`：识别 `could not read Username/Password`、`terminal prompts disabled`、
    `Authentication failed`、`Permission denied (publickey)`、`HTTP Basic: Access denied`、
    `returned error: 401/403`、`repository not found` 等。
- **界面**（`WorkbenchGitActions`）：
  - 发布对话框在目标 URL 是 http / https 时才显示凭据区：`FTextField` 用户名 + 新组件 `FPasswordField`
    密码 / 令牌（圆点遮蔽，`LOCK` 图标说明行：留空 = 用本机已存凭据；填了 = 由 Git 凭据助手存盘）。
    只填一边或含换行 → 提示行 + 禁用确认按钮；SSH 地址整块隐藏；选已有远端时按该远端 `remoteUrl` 切换显隐。
    密码框回车等同确认（非禁用时）。
  - `performPublishBranch` 在后台先 `storeCredential`（失败即中止并报错），再 `publishBranch`；
    push 失败且属于认证类 → `rejectCredential` 清掉刚存的。
  - 统一失败摘要 `syncFailureText`：认证类失败在摘要最前面加一行 `UI_GIT_AUTH_FAILED`
    （"Authentication failed. Check your Git username and password (or token), or use an SSH key."），
    普通 fetch / pull / merge / commit / push 与发布共用。
- **组件**：fableui 新增 `FPasswordField`（继承 `PasswordField`，挂 `.f-text-field` 样式、高 30、
  装 `FTextInputMenu`），与 `FTextField` 同外观。
- **文案**：`I18nKeys` 新增 10 个键（6 个 `UI_GIT_PUBLISH_CREDENTIAL_*`、3 个 `UI_GIT_CREDENTIAL_*`、
  `UI_GIT_AUTH_FAILED`），两套 properties 同步（`Git''s` 双写单引号）。
- **测试**：新增 `GitCredentialTest` 6 项：`credentialTarget` 只认 http / https；用户名 / 密码校验；
  认证失败识别；经真实 `git credential approve / reject` 落盘与清除（测试仓库先写空 `credential.helper`
  重置系统级 `manager`，只挂 `store --file=<临时文件>`，凭据不进 Windows 凭据管理器；
  `--get-all` 不显示空值重置项，所以直接断言 `.git/config` 文本）；非 http / 非法字符拒绝；`remoteUrl` 读取。

### 2.83 无上游时待推送计数不再恒为 0 + 分支操作提示改走 notice（2026-12-16）

- **问题 1**：刚 init（没有远端 / 没有 upstream）的仓库，本地已经提交，Git 面板头部 `领先 ↑` 却一直是 0。
  根因：`git status --porcelain=v1 --branch` 对没有上游的分支只输出 `## main`，没有 `[ahead N]` 段，
  `parseStatus` 的 `count()` 取不到就填 0。
  **修复**（`GitService.readStatus`）：解析后看第一行是否带 `...`（`trackedByUpstream`），
  不带时补跑一次 `git rev-list --count HEAD --not --remotes`，把「不在任何远端跟踪分支上的本地提交数」
  填进 `ahead`（`behind` 仍 0）。没有远端时 = 本地全部提交；已有远端时 = 还没推到任何远端分支的提交；
  空仓库（HEAD 不存在）或命令失败仍为 0；有上游的分支仍用 status 的 ahead/behind，不增加调用。
- **问题 2**：分支操作（切换 / 新建 / 删除 / 删除远程 / 重命名 / 合并 / 被任务运行拦住）的失败与拦截信息
  原来写在 `BranchSwitcherView.showError`：只进分支条 tooltip + 分支浮层底部的 `.fx-branch-error`，
  而点完动作浮层已经收起，提示看不见。
  **修复**（`WorkbenchGitActions`）：新增 `branchNotice(level, message)`，全部改走
  `host.notices().show(...)`（标题 `Git`）：失败 `ERROR`（可翻译的一句 + 脱敏后的 Git 原文，最多 500 字符；
  notice 正文三行截断、悬停看全文），被任务运行拦住 `WARNING`；顺带给新建分支与切换 / 检出成功补
  `SUCCESS` notice（新文案 `ui.git.create.ok` / `ui.git.switch.ok`，两套 properties 同步），
  与删除 / 重命名 / 合并已有的成功 notice 对齐。`BranchSwitcherView.showError` 保留（预览夹具仍在用），
  应用层不再调用。
- **测试**：`GitPublishBranchTest` 新增 2 项（无远端时 ahead=1 → 发布后 0 → 再提交 ahead=1 →
  `--no-track` 新分支的 ahead 计入未推送提交、再提交后为 2；空仓库 ahead=0 且不报错）→ 该文件 8 项。

### 2.82 推送时没有 upstream：弹「发布」对话框补远端 + 绑定上游（2026-12-16）

- **需求**：`git init` 之后直接点推送报 `no upstream configured for branch 'master'`——只报错不解决：
  仓库既没有远端，也没有 `-u` 绑过。用户确认「推送时补 upstream + 顺带远端 add 对话框」，不做独立远端管理页。
- **根因两处**：①`GitService.push` 第一步 `rev-parse --abbrev-ref --symbolic-full-name @{upstream}`
  没 upstream 就直接失败，代码里从来没有 `remote add` 或 `push -u` 的入口；②空仓库 `git status --porcelain=v1 --branch`
  输出 `## No commits yet on master`（git 2.53），旧 `parseBranch` 按第一个空格截断，返回 `"No"`。
  已修：先剥 `"No commits yet on "` / `"Initial commit on "` 前缀再走原逻辑。
- **服务层**（`GitService`，`WorkspaceService` 同名委派）：`listRemotes`（`git remote`）、
  `hasUpstream`（`rev-parse @{upstream}` 退出码）、`hasCommits`（`rev-parse --verify -q HEAD`）、
  `isValidRemoteName`（`[A-Za-z0-9._-]+`、不以 `-` 开头）、`isValidRemoteUrl`（非空、无空白/控制字符、不以 `-` 开头）、
  `addRemote`（重名返回 `UI_GIT_REMOTE_EXISTS`，非法名 / URL 分别返回 `UI_GIT_REMOTE_INVALID` / `UI_GIT_REMOTE_URL_INVALID`）、
  `pushWithUpstream(dir, remote, branch)`（remote 必须在 `listRemotes` 里，`git push -u <remote> <branch>`）、
  `publishBranch(dir, remote, url, branch)`（url 非空先 `addRemote` 再 `pushWithUpstream`）。
- **界面**（`WorkbenchGitActions`）：`performGitOperation` 的后台任务开头，`push` 且 `!hasUpstream(root)` 时
  不再跑普通 push：复位 busy / 禁工具 / `TASK_GIT_WRITE` 后回到 FX 线程弹发布对话框。三种情况——
  **还没提交**：只在 Git 面板出 `UI_GIT_PUBLISH_NO_COMMITS` 错误条，不弹框；**无远端**：ACCENT 对话框 + `FTextField`
  填 URL（实时 `isValidRemoteUrl` 校验，非法显示提示且禁用确认按钮，回车等同确认），确认后以 `origin` 发布；
  **已有远端**：单远端一个确认按钮，多远端用 `FSelect<String>` 选一个再确认。确认后 `performPublishBranch`
  走 `TASK_GIT_WRITE` + `UI_STATUS_TASK_PUSHING`，成功 notice `UI_GIT_PUBLISH_OK(branch, remote)`，
  失败走 `showSyncError` + ERROR notice，结束 `refreshWorkspace()`（远端跟踪引用出现后分支浮层的远程分组可见）。
- **文案**：`I18nKeys` 新增 13 个 `UI_GIT_PUBLISH_*` / `UI_GIT_REMOTE_*`，两套 properties 同步。
- **测试**：新增 `GitPublishBranchTest` 6 项（空分支 status 解析、新仓库无 upstream/无提交/无远端、
  无远端时 `publishBranch` 加 origin + `push -u` 且远端真收到 main、已有远端空 URL 直接 `-u` 推、
  未知远端 / 空分支 / 非法分支名拒绝、远端名与 URL 校验 + 重名拒绝）。全部用临时目录 + 本地裸仓库，不碰网络。

### 2.81 非仓库目录可直接初始化（git init，2026-12-15）

- **需求**：Git 面板在非仓库目录只有一句 `Source control is unavailable for this folder.`，
  用户得自己去命令行 `git init` 再回来刷新。
- **服务层**：`GitService.initRepository(dir, gitignoreLines)` 三条门禁——目录存在、当前确实不是仓库
  （`readStatus` 可用即「已是仓库」，返回 `UI_GIT_INIT_ALREADY`）、`readStatus` 的 stderr 命中
  `GitHistory.isNotRepository` 才认为是「不在仓库里」（否则是 git 跑不起来，返回 `UI_GIT_INIT_NO_GIT`）。
  然后 `git init`：**不传 `-b`**，跟随用户的 `init.defaultBranch`；**不自动 add / commit**
  （空仓库第一次提交内容应由人看过再写）。可选写 `.gitignore` 的最小集合
  （`target/ build/ dist/ out/ bin/ node_modules/ .idea/ *.iml *.class .DS_Store Thumbs.db *.log`），
  文件已存在就一律不动。
- **身份检测**：`hasCommitIdentity(dir)` 读 `git config --get user.name / user.email`，两项都非空才算配好。
  缺身份时 init 照常成功，但额外弹一条 warning 提示「首次提交会被拒绝」——**不替用户写全局配置**。
- **界面**：非仓库状态卡片（`gitState` 重载带 action 节点）在说明下方加一枚 primary 按钮
  `Initialize repository`；点击弹 ACCENT 确认框，正文只有「是否写 .gitignore」的勾选（默认勾上）
  与「不会自动提交」的说明；执行期间走 `TASK_GIT_WRITE` + 状态栏 `Initializing repository…`。
- **测试**：新增 `GitInitRepositoryTest` 4 项（空目录能建起来且不自动 add/commit、写 .gitignore、
  已有 .gitignore 不覆盖、已是仓库时拒绝且不落文件）与 `GitPanelNoRepoTest` 1 项
  （非仓库卡片才有按钮、点了走回调，切到干净仓库后消失）。回归：**app 843 / 0 失败 / 0 错误 /
  6 跳过**（本次剪贴板测试全绿），fableui 未改动（仍 126）。
- **踩坑**：「有没有按钮」不能用 `initButton.getParent() != null` 判断——卡片整体换掉后按钮仍挂在旧
  `VBox` 上，父节点链不会变空，测试会假通过；改成由快照派生的 `initActionShown` 标志位。

### 2.80 合并冲突第二层：冲突态变成可操作状态（2026-12-15）

- **需求**：接上 §2.79 的第二层——真的合出冲突后，工作台要能停在那里继续干，而不是只剩一句报错。
  动作只有三个：`Abort merge`（放弃）、`Mark resolved`（把冲突文件 add 进去）、`Continue`（提交合并）。
  仍然不做自动 `-X ours/theirs`，也不做三方合并编辑器。
- **状态识别**：`GitService.readMergeState(dir)` 只看 `git rev-parse --verify MERGE_HEAD` 的退出码，
  **不看冲突数**——用户把冲突都 `git add` 完但还没 commit 时，合并仍在进行中，横幅必须继续在、
  Continue 必须能点。冲突文件另用 `git diff --name-only --diff-filter=U` 取，不从 porcelain 字母猜。
  新增 `MergeState(merging, conflicts, error)` + `none()` + `blocked()`。
- **三个动作**：`abortMerge`（`merge --abort`，破坏性，先弹 danger 确认并列冲突文件）、
  `markMergeResolved(dir, paths)`（`git add -- <paths>`，**只接受当前确实处于 U 态**的路径，
  防止把无关改动一起塞进暂存区）、`continueMerge`（`git commit --no-edit`，沿用 `MERGE_MSG`；
  还有冲突就先返回 `UI_GIT_CONTINUE_MERGE_UNMERGED`，不让用户白点）。
- **数据流**：`WorkspaceSnapshot` 增加第 8 个组件 `merge`（保留 6 参 / 7 参构造，旧调用点不动），
  `scan` / `scanShallow` 在 `status.available()` 且未取消时读一次合并态；`WorkspaceModelMapper`
  把它带进 `GitSnapshot`（新增 `merging` / `conflicts` 两个组件 + 7 参兼容构造 + `blocked()`）。
- **界面**：`GitPanelView` 在变更列表上方加一条常驻横幅（`.fx-git-merge-banner`，danger 左竖条），
  标题 `Merge in progress`、冲突时写「N conflicting file(s) still need attention」、清空后换成
  「All conflicts resolved. Commit to finish the merge.」并提示「Mark resolved 只做暂存，先清掉冲突标记」。
  按钮可用性：有冲突时 Continue 禁用，冲突清零后 Mark resolved 禁用。
  **Mark resolved 支持按选区收窄**：选中的行里有冲突文件就只处理这几行，否则一次处理全部剩余冲突。
- **测试**：新增 `GitMergeStateTest` 6 项（冲突态可读、冲突未清不许 continue、标已解决后 continue 生成
  双父合并提交、非冲突路径被拒、abort 回到合并前内容、无合并时三个动作都拒绝）与
  `GitPanelMergeBannerTest` 4 项（无合并不占高度、有冲突禁用 Continue、冲突清空后 Continue 可点、
  选区命中冲突只报选中的那几行）。回归：**fableui 126 + app 842（合计 968）**，其中 4 项剪贴板测试
  报错（`FTextInputMenuTest` 2、`FTextSelectionTest` 1、`SessionPaneImagePasteTest` 1），同一批测试
  上一轮曾全绿、本轮又挂，属本会话系统剪贴板时而不可用（`Ctrl+C should put text on the clipboard
  ==> expected: not <null>`），与代码无关。
- **踩坑**：`GitSnapshot` / `WorkspaceSnapshot` 都是 record，加组件想不炸调用点就必须同时补一条
  「少参数」的兼容构造器，并把新组件放在**末尾**——放中间会让既有 6/7 参构造的实参位置整体错位。

### 2.79 合并冲突第一层：合并前试算（merge-tree 预演，2026-12-15）

- **背景**：合并冲突提了两层方案，用户先要**第一层**——合并前先算一遍，会冲突就别动工作区。
  明确不做：自动 `-X ours/theirs`、自动 `merge --abort`、内置三方合并编辑器。
- **服务层**：`GitService.previewMerge(dir, target, source)` 跑
  `git merge-tree --write-tree --name-only <target> <source>`，**只读对象库**：不切分支、不写工作区、
  不动索引。退出码 0 = 干净；1 = 有冲突（取第 1 行之后剔除 `CONFLICT`/`Auto-merging` 提示行的路径，
  再排序）；129 或 `usage: git merge-tree` / `unknown option` = git < 2.38，返回 `supported=false`
  让调用方回退老路径（只记日志，不打断用户）。新增 `MergePreview(supported, conflicts, error)` record
  + `clean()`，以及 `runForExit`/`GitRun` 私有辅助（这条命令的结论就在退出码上，不能复用 `runGit`
  的「非零即失败」）。日志 `branch_merge_preview target= source= supported= conflicts= elapsedMs=`。
- **交互**：`WorkbenchGitActions.requestBranchMerge` 改成「先置 `branchSwitchPending` → 后台 preflight →
  回 FX 线程再弹框」。冲突时对话框换标题 / 副标题（`{0} → {1} has {2} conflicting file(s). Nothing has
  changed yet.`）、tone 降为 DANGER、正文用既有的 `dangerFileList` 列冲突文件（超过 10 个折成 `+N`）、
  按钮变 `Merge anyway`，并说明「会切到目标分支并停在冲突处」。
- **踩坑**：`merge-tree --write-tree` 即使不带 `--messages`，也会在结果树 OID 之后、`--name-only` 清单
  之前打出 `Auto-merging <p>` 和 `CONFLICT (content): Merge conflict in <p>`。第一版按「第 0 行之后全是路径」
  解析，直接把提示行当成文件名，被新测试当场抓住。现在按前缀剔除，不猜位置。
- **测试**：新增 `GitMergePreviewTest` 4 项——冲突时列出文件且工作区/HEAD/索引零改动（内容里不能出现
  `<<<<<<<`）、干净合并不落文件、多文件冲突按路径排序、分支不存在时不误报冲突。
  回归：**fableui 126 / app 832（合计 958）**，其中 4 项剪贴板测试报错（`FTextInputMenuTest` 2、
  `FTextSelectionTest` 1、`SessionPaneImagePasteTest` 1），原因都是本机当前会话拿不到系统剪贴板
  （`Ctrl+C should put text on the clipboard ==> expected: not <null>`），与本次改动无关，换会话重跑即可。

### 2.78 分支行右键不再关掉分支浮层（FPopover 同伴关系，2026-12-15）

- **现象**：在分支浮层里对某条分支点右键，整个分支切换面板先关掉了（用户报的 bug）。
- **根因**：`BranchSwitcherView.showBranchMenu` 里显式 `branchPopover.hide()`（当时担心两个弹层
  抢外点关闭）。而 `FPopover` 是**场景内节点**，不是窗口：它的外部按下探测挂在锚点场景上，
  按右键菜单里的任何一行都会命中「按到外面」，所以即使不显式 hide，菜单一被按住面板也会关。
- **修法**：给 `FPopover` 加 `companion(FPopover)`——声明「同伴浮层」，外部按下探测里多一条：
  按下的目标在**正在显示的同伴**内部时直接返回，不算离开本浮层。分支浮层在构造器里
  `branchPopover.companion(branchMenu)`，`showBranchMenu` 去掉显式 hide。菜单项自己的语义不变
  （合并 / 删除 / 重命名仍会收起面板再弹对话框，复制则不收，用户可以连着复制几个名字）。
- **测试**：新增 `FPopoverCompanionTest` 2 项——声明同伴时按菜单项列表仍在（对照：不声明则照旧收起）。
  全量 `mvn -o test`：**fableui 126 + app 824（合计 950 项）/ 0 失败 / 0 错误 / 6 跳过**。
- **文档**：`docs/UI_DESIGN.md` §8.2 补一句「右键只叠一层菜单，面板不关」。

### 2.77 分支重命名 + 删远程后自动 prune（2026-12-15）

- **需求**：接上 §2.76 的两个尾巴——分支重命名；删除成功后自动 prune。
- **重命名**：`GitService.renameBranch(dir, from, to, expectedBranch)` 先校验两条名字、原分支在、
  新名字不重名、同名直接拒（`UI_GIT_RENAME_SAME`）、源分支未变，再 `git branch -m`。
  **不需要脏工作区确认**：改名不动工作区与 HEAD 的提交；当前分支也允许改名（HEAD 跟着换名字）。
  界面在分支行右键加 `Rename branch…`（只对本地分支出现，当前分支也给），输入框预填原名、
  实时算合法 / 重名 / 同名并禁用确认；成功后发通知并重扫（标题栏分支名来自快照）。
  改名不会推送远端：远程那边仍是旧名字，对话框副标题写明这一点。
- **prune**：新增 `GitService.pruneRemotes(dir)`（`git fetch --prune`，走 `runSyncCommand`，
  60s 超时 + `GIT_TERMINAL_PROMPT=0`）。删远程分支成功后在同一次后台任务里先删、再 prune，
  prune 失败只记 warn 不影响删除结果，然后统一重扫。
  实测修正一条旧笔记：`git push origin --delete <b>` 会**顺手删掉本地对应的
  `refs/remotes/origin/<b>`**，所以「删完还看得见」只在极端情况成立；prune 是对陈旧引用
  （别的远程、别人删的分支）的兜底，不是必需项。测试据此断言「删完即消失 + prune 幂等」。
- **i18n**：新增 11 个 `ui.git.branch_rename.*` / `ui.git.branch.menu_rename` 与
  `ui.status.task.renaming_branch`，两套 properties 同步。
- **测试**：`GitBranchOpsTest` 13 → 18（改名成功 / 改当前分支 / 重名 / 缺分支 / 非法名 / 同名 /
  陈旧源、删远程后引用即消失 + prune 幂等）；`BranchSwitcherGroupsTest` 菜单项数改为
  本地非当前 4 项、当前分支 2 项（重命名 + 复制）。全量 `mvn -o test`：
  **fableui 124 + app 824（合计 948 项）/ 0 失败 / 0 错误 / 6 跳过**。

### 2.76 分支浮层：远程分组 + 删除分支 + 「把当前分支合并进另一条」（2026-12-15）

- **需求（用户一句话三条）**：同时显示远程与本地分支；要有分支删除；右键菜单给「把当前分支合并进另一分支」。
- **读分支**：`listBranches` 原来只读 `refs/heads`。新增 `readBranchRefs` 用**一次**
  `git for-each-ref --format=%(refname) refs/heads refs/remotes` 同时取两侧——
  用全名而不是 `%(refname:short)`，因为本地与远程同名时 short 会把 `refs/heads/x` 也缩成 `x`，
  两条分支无法区分；远程侧以 `/HEAD` 结尾的是符号引用，直接丢弃。`listBranches` 变成它的投影，
  `listRemoteBranches` 是另一半。`WorkspaceSnapshot` 加第 7 个组件 `remoteBranches`，并保留
  6 参构造器让既有的 8 处构造点无需改动（只有 2 处成功路径填远程）。
- **删除**：`GitService.deleteBranch(dir, name, expectedBranch, force)`——名字合法 → 分支存在 →
  源分支未变 → 不是当前分支，然后 `git branch -d`；被 Git 判 `not fully merged` 时返回专用 key
  `UI_GIT_BRANCH_DELETE_UNMERGED`，界面据此**再问一次**「强制删除」（走 `-D`），不自动升级。
  `deleteRemoteBranch(dir, origin/x)` 拆出远程名与分支名后 `git push <remote> --delete <branch>`
  （走 `runSyncCommand`，沿用 60s 超时与 `GIT_TERMINAL_PROMPT=0`）。远程侧不可回退，确认框单独一套文案。
- **合并**：`GitService.mergeInto(dir, source, target, dirtyConfirmed)` 两步——先
  `switch --no-guess target`，再 `git merge --no-edit source`；冲突时 Git 停在目标分支并留冲突标记，
  服务只带回原文与 `UI_GIT_MERGE_CONFLICT`，界面**仍然按已切到目标分支**刷新（`controller.branchSwitched`），
  不假装失败没发生、也不自动解决或回退。
- **检出远程**：`checkoutRemote(dir, origin/x, ...)`——本地已有同名分支就普通切换（不覆盖本地提交），
  否则 `switch --no-guess --track -c x origin/x`；同样要求源分支未变、脏工作区已确认。
- **界面**：浮层列表拆成 `Local · n` / `Remote · n` 两个分组（`.fx-branch-group` 11px 三级文字、
  不参与焦点；上下键用新 `moveFocus` 跳过不可聚焦节点），远程行加 `.fx-branch-item-remote`
  （文字与图标降为 placeholder 色，图标 `DOWNLOAD`）。分支行右键弹 `FPopover`：
  本地非当前给「Merge current branch into …／Copy branch name／Delete branch…」，
  远程给「Copy／Delete remote branch…」，当前分支只给 Copy——不放点了没反应的禁用项。
  菜单内容抽成 `fillBranchMenu` + 包内可见 `rowMenuFor(Branch)`，测试不必真弹窗。
- **门禁与收尾**：切换 / 检出 / 删除 / 合并四个写路径统一走 `beginBranchWrite` / `endBranchWrite`
  （`branchSwitching` 占位、`setInteractionDisabled`、`TASK_BRANCH_SWITCH` 背景任务），
  错误统一由 `branchErrorText` 拼「可翻译摘要 + 脱敏原文（≤500 字）」。`requestBranchSwitch`
  与新的 `requestRemoteCheckout` 合并成同一个确认流程 `requestCheckout(target, remote)`。
- **i18n**：新增 25 个 key（分组、右键、删除、合并进分支）+ `deleting_branch` / `merging_branch`
  两条状态栏文案。踩坑：`ui.git.delete.title/body/action` 与 `ui.git.merge.ok` **已被「删除未跟踪文件」
  和「合并上游」占用**，新键改名前缀为 `ui.git.branch_delete.*` 与 `ui.git.merge_into.ok`，
  否则 Java `Properties` 后定义覆盖前定义、`I18nKeys` 直接重复定义编译失败。
- **测试**：新增 `GitBranchOpsTest` 13 项（读写全量、删已合并 / 未合并 / 当前 / 不存在 /
  陈旧源、删远程、远程缺失、检出远程两种路径与门禁、合并成功 / 冲突 / 同分支 / 缺分支，
  夹具自带裸仓库当 origin）；新增 `BranchSwitcherGroupsTest` 5 项（分组顺序、远程行回调、
  三种行的菜单项）。全量 `mvn -o test`：**fableui 124 + app 819（合计 943 项）/
  0 失败 / 0 错误 / 6 跳过**。
- **未做**：不做分支重命名；删远程后 `origin/*` 引用要等下一次 `fetch --prune` 才消失，
  界面此刻仍可能显示已删的远程分支（本轮未在删除后自动 prune）。

### 2.75 Git 分支浮层新增「Create branch…」：建即切（2026-12-15）

- **需求**：用户要「添加创建分支功能」。语义定为**建完直接切过去**（`git switch -c`），未提交更改跟着过去、
  脏工作区需确认；不做「只建不切」（`git branch`）的第二个入口，名字输入放对话框而不是浮层内嵌输入框。
- **服务层**：`GitService.createBranch(directory, name, expectedBranch, dirtyConfirmed)` 与
  `doCreateBranch` 同 `doSwitch` 同构——名字合法 → 无重名 → 重读 `status` 复检 `error` 与
  `expectedBranch`（不符给 `UI_GIT_SWITCH_CHANGED`）→ 脏未确认给 `UI_GIT_SWITCH_DIRTY` → 走
  `runSwitch(directory, "switch", "--no-guess", "-c", branch)`。原先藏在 `doSwitch` 里的
  ProcessBuilder + 虚拟线程排空管道 + 超时销毁抽成 `private SwitchResult runSwitch(Path, String...)`，
  `doSwitch` 改成一行复用。新增纯函数 `isValidBranchName`：**不 trim**（首尾空白本身判非法，
  避免「输入 ` lead` 被静默写成 `lead`」），拒 `-` 开头、`/` 开头或结尾、`.` 结尾、`.lock` 结尾、
  含 `..` / `@{` / `//`、等于 `@` / `HEAD`，以及空白与控制字符、`~^:?*[\`。
- **入口**：`BranchSwitcherView` 浮层在搜索行与分支列表之间插一行 `Create branch…`（`PLUS` 图标、
  `.fx-branch-item` + `.fx-branch-create`，底部 1px 分隔线、主色文字），可聚焦、Enter/Space 触发、
  上下键在兄弟行间移焦点；点击先收起浮层、把焦点还给分支条，再回调 `setOnCreateBranch`。
- **对话框与执行**：`WorkbenchGitActions.requestBranchCreate()` 组 `FxDialog`（`MEDIUM`、忙碌时
  `DANGER`），输入框实时算合法 / 重名，非法或重名时确认按钮禁用并在下方 hint 给原因；脏工作区追加
  变更文件数警示、任务在跑追加「先停止任务」。确认后 `performBranchCreate` 与 `performBranchSwitch`
  同构：`branchSwitching` 置位、背景任务 `TASK_BRANCH_SWITCH`（文案 `Creating branch…`）、
  后台线程调服务、回 FX 线程收尾（成功 `controller.branchSwitched`，失败把 `I18n` 文案 + 脱敏摘要
  交给 `switcher().showError`），最后统一 `refreshWorkspace()`。
- **文案**：`UI_GIT_CREATE_ENTRY/TITLE/SUBTITLE/PROMPT/ACTION/INVALID/EXISTS/RUNNING` +
  `UI_STATUS_TASK_CREATING_BRANCH`，`messages.properties` 与 `messages_en.properties` 同步
  （en 漏加会让 `I18nTest.everyDeclaredKeyExistsInBundles` 挂，本轮踩过一次）。
- **测试**：`GitBranchSwitchTest` 13 项（新增建并切 / 脏确认 / 重名 / 非法名批量 / 名字纯函数 /
  源分支陈旧）；新增 `BranchSwitcherCreateTest` 2 项（入口排在列表之前且点击只回调一次、回车触发），
  走 `view.popover().body().lookup(...)` —— 节点在 `ScrollPane` 的内容里，`card()` 上 `lookup`
  在未上屏时找不到 skin 子节点。全量 `mvn -o test`：**fableui 124 + app 801（合计 925 项）/
  0 失败 / 0 错误 / 6 跳过**。
- **文档**：`docs/UI_DESIGN.md` §8.2 补入口与对话框流程。
- **未做**：成功后的系统提示仍复用 `ui.chat.note.branch_switched`，没有区分「新建并切换」；
  远程分支与「推送新分支」未接。

### 2.74 工具行详情可纵向翻页 + 拖选自动滚动改成多层双轴接力（2026-12-15）

- **背景**：用户报「agent 活动 detail 视图，鼠标选中的时候，无法上滑（翻页），也无法向左右移动选择」。
- **根因（两条，均以 JavaFX 27 源码取证，详见 HB-108）**：详情用 `horizontalOnly()` + `maxHeight 140`，
  纵向条被置为 `NEVER`；`ScrollPaneSkin.layoutChildren()` 无条件跑 `updateVerticalSB()`，条不可见时
  `viewContent.setLayoutY(0)` 把内容按回顶部，而 `viewRect` 的滚动处理器又已 `consume()` 事件——滚轮
  在详情上转，内层弹回、外层收不到，等于谁都不动，140px 以下的内容不可达。选区侧 `FTextSelection`
  只有一个 `autoScrollPane`，只算纵向：横向没有 `hvalue` 推进，也不认文字下面的内层滚动容器。
- **改动**：
  - `FStatusRow.detail(String)`：`horizontalOnly()` → `bothDirections()`，新增常量
    `DETAIL_MAX_HEIGHT = 240`（原 140）。纵向条按需出现后，JDK 只在真正滚动时 consume，到边界的
    事件自动冒泡给会话列，嵌套透传不需要手写转发。
  - `FTextSelection`：新增 `scrollChain` / `scrollChainFor(run)`（命中文本向上收集所有 `ScrollPane`，
    内层在前、`autoScroll()` 的会话列兜底）；`viewportSceneBounds` 改为按容器取；新增
    `horizontalOvershoot`、`scrollableExtent`、`canScroll`、`scrollAxis`、`hasScrollDemand`；
    `stepAutoScroll()` 改成**每帧每轴只让一层滚**（内层有量就由它吃，到头才接力外层）；
    `tickAutoScroll()` 滚动后先 `collectRuns()` + `remapAnchor()` 再 `updateFocusFromPointer()`。
- **测试**：`FTextSelectionAutoScrollTest` 6 → 8（新增横向内层、纵向内层优先 + 接力外层两项）；
  新增 `FStatusRowDetailTest`（纵向条不是 `NEVER`、高度 240、内容高于视口、滚到底后重新布局仍不被按回顶部）。
  全量 `mvn -o test`：**fableui 124 + app 793（合计 917 项）/ 0 失败 / 0 错误 / 6 跳过**。
- **文档**：`docs/UI_DESIGN.md` 拖选自动滚动段（补「嵌套滚动区改逐层接力」）、`docs/HARD-BUGS.md` 新增 HB-108。
- **未做（需真机手感验收）**：真实窗口里 40 行输出的连续滚轮翻页、拖选跨左右边界跟手；`240` 这个上限
  是否够用仍取决于用户实际输出长度，可在验收后再调。

### 2.73 会话索引上限 200 → 1000，溢出优先淘汰归档会话并清快照（2026-12-15）

- **背景**：用户问「会话列表最大限度是多少，超出怎么处理 / 归档后的文件在哪里找，能否恢复」。
  查明旧行为有两个实际问题：① 上限 `SessionIndex.MAX_ENTRIES = 200`，统计范围是未归档 + 归档合计；
  ② 超限时只按 `updatedAt` 倒序截前 200，**最久没活动的条目从 `data/sessions.json` 剔除，但正文快照
  `data/sessions/<sha256>.json` 不删**，于是磁盘上留下一批界面看不见、也无从恢复的孤儿会话。
  另有一个隐性偏差：归档后不再刷新 `updatedAt`，所以长期归档的会话往往最先被丢——用户以为
  「归档 = 存档」，实际归档反而让它更容易消失。
- **用户选定方向**：维持现状（归档收在列表底部默认折叠的 `Archived · N` 分组），只改上限与溢出策略。
- **改动**：
  - `SessionIndex.MAX_ENTRIES` 200 → 1000；`record()` 拆成 5 参（老签名，返回 `SessionRecord`）与
    6 参（返回 `RecordResult`，带 `evicted` 列表）两个重载，5 参只是转调 6 参。
  - 新增 `trim()`：两轮淘汰——第一轮只挑 `archived=true` 且不在 `protectedIds` 里的（从最久未活动开始），
    不够再按最久未活动淘汰未归档的；`protectedIds` 里的会话一律不动，极端情况（受保护会话本身超上限）
    允许临时超标而不是驱逐正在用的会话。
  - `Workbench.onSessionActivity` 传入 `sessionTabBySession.keySet()` 作为保护集合；拿 `evicted` 逐个
    `transcripts().delete(id)` 删快照，并记 `session_index_evicted`（count + ids），同时在 FX 线程把
    `sessionRecords` / `sessionSelections` 里的对应条目清掉。`Workbench` 新增懒建字段
    `sessionTranscripts` + `transcripts()`，与「Copy session file path」「deleteSession」共用一份，
    不再各处 `new SessionTranscriptStore(...)`。
- **语义**：归档仍然只是 `sessions.json` 里的 `archived=true`（不移动 / 不压缩 / 不删快照），归档行仍在
  底部折叠分组、可双击打开 / 改名 / 取消归档 / 删除。变化只在溢出：**归档会话是第一批让位的**，
  而且让位时快照一并删除，不再留孤儿。
- **测试**：`SessionIndexTest` 重写 `trimsToMaxEntries`（改为先 `save()` 预置记录，避免 1000 次全表读写），
  新增 `evictsArchivedBeforeActiveSessions`（归档会话即使更新也先被淘汰）、
  `protectedSessionsAreNeverEvicted`（受保护的归档会话不动，改由最久未活动的未归档会话让位）、
  `underCapEvictsNothing`。定向 22 + 3 全绿；全量 `mvn -o test`：**fableui 121 + app 793（合计 914 项）
  / 0 失败 / 0 错误 / 6 跳过**。
- **文档**：`docs/UI_DESIGN.md` 会话索引段（上限 200 → 1000 + 新增「上限与溢出策略」段）。

### 2.72 滚动时文字 / 图形「黑影」：行节点池化（2026-12-15）

- **背景**：用户报「filepane、diffpane 等等滚动的时候，文字会有黑影」，追加「快速拖动
  GitGraphPane 的时候，图形也有黑影」，并选定方案二（行节点池化）。
- **根因**：三个窗口化列表（`CodeLinesView` / `DiffLinesView` / `GraphLinesView`）原先在
  `layoutChildren()` 里把滚出视口的行 `getChildren().remove()` 丢掉，再在视口边缘 `buildRow()`
  新建整行。JavaFX 一个 pulse 的顺序是 CSS → 布局 → 渲染，新行要到布局阶段才挂进场景图，
  当帧渲染时还没被 CSS 处理：临时探针实测新行 `Text` 是 `fill=0x000000ff`、`font=System 12.0`，
  而已套 CSS 的行是 `fill=0xd3d6deff`、`font=JetBrains Mono 12.5`。于是每帧在视口上下边缘
  闪一行「纯黑 + 错字体」的字，下一帧才变正常——视觉上就是文字带黑影、轻微发抖。提交图同理：
  `Line` / `CubicCurve` 的描边与 `Circle` 的填充都来自 CSS，未套 CSS 时是默认黑 → 图形黑影。
  静止时不会出现，只有滚动才会重建行；diff 页最明显，因为增删行有浅色底，黑字反差最大。
- **已排除**：视口缓存开 / 关两态滚动帧耗时都约 13.3ms（vsync 锁住），不是性能问题；LCD 子像素
  平滑在离屏渲染与 150% 缩放下都复现不出，与 §2.10「缓存导致灰阶发虚」不是同一问题。
- **方案（行节点池化）**：三类视图各引入 `Row`（内聚该行全部节点）与 `Deque<Row> pool`
  （上限 160 / 160 / 80）。`layoutChildren()` 先把滚出窗口的行回收进池，再 `takeRow()` 取节点
  复用，只有池空才 `new Row()`；`bind(index)` 只改文本、几何与样式类，节点本身不重建，因此
  主题色、字体、描边都沿用已经解析好的 CSS 结果。
  - **代码行**：token 节点按需增补，多出来的 `setVisible(false)` + `setText("")`；token 样式类
    变化（`plain` ↔ `comment` / `string` / `keyword` / `number`）时标 `restyled`。
  - **diff 行**：增删底色类整段换（`remove` 旧 + `add` 新）；行号列宽随位数在 `bind()` 里同步。
  - **提交图**：线段按位置复用，只有直线 / 曲线类型变了才换节点；上一行多出来的线段只是
    `setVisible(false)` 藏起来（留在原位，下次直接复用）；泳道类去旧加新；节点圆只改圆心、半径与
    `fx-graph-node-merge`；行 tooltip 与日期 tooltip 各自复用一个 `Tooltip`（只 `setText`，无时间
    时把属性摘掉）。`ChipsRow` 改成无参构造 + `bind(refs)`：胶囊按需增补、多留的收起，
    `used` 决定 `prefHeight` 与 `+N` 折行。
  - **关键补丁（第二次返工）**：凡 `restyled`（新建节点或样式类变了）都要补一次 CSS，但**必须
    等行挂进场景图之后**——`Node.applyCss()` 只对已在 `Scene` 里的节点有效，对刚 `new` 出来、
    还没 `getChildren().setAll()` 的行是**空操作**。第一版是在 `bind()` 里补的，于是留下一个
    尾巴：用户反馈「filepane 刚开始拖动的时候还是会有黑影，后面就没了」。原因是最开始视口只
    往下挪一行、顶部行还没滚出去，回收池是空的，底部这行只能新建——那一帧仍是默认黑；后面几帧
    池子有货、只改文本，才恢复正常。改成 `Row.applyPendingCss()`：`bind()` 只置 `cssPending`，
    由 `layoutChildren()` 在 `syncChildren()` 之后对本次新增的行逐个调用。
- **测试**：`ScrollShadowTest` 5 项，只调 `layout()`、**不补 `applyCss()`**，正好模拟真实脉冲里
  「CSS 已跑过、布局阶段补了行」的那一刻。判定用默认值特征（`fill=黑` / `font=System 12.0` /
  描边黑），不比对某个具体色——语法着色本来就分五种色。覆盖：① 代码页第一次拖动（池空、只补
  一行，正对用户复现的「刚开始拖动」）；② diff 页第一次拖动；③ 代码页滚到底；④ diff 页滚到
  底；⑤ 提交图滚到底；后三项还断言行节点身份集合有交集（证明确实复用而非整屏重建）。第一版
  这 4 项里有 3 项先红后绿，红的那一帧量到 `0x000000ff` / `System 12.0` / 描边 `0x000000ff`，
  与本条根因完全一致。
  全量 `mvn -o test`：**fableui 121 + app 790（合计 911 项）/ 0 失败 / 0 错误 / 6 跳过**。
- **未做**：真窗口里手滚滚动条 / 拖滚动条复核一遍（离屏断言只到「当帧取样值」这一层）。

### 2.71 会话右键菜单去图标 + 提交图拖宽度不再闪（2026-12-15）

- **背景**：两条 UI 反馈——会话列表右键菜单里的图标多余；拖分隔条调右栏宽度时，提交图的泳道
  图形与文字强烈闪动。
- **会话右键菜单**：`SessionsPanelView.showContextMenu()` 里重命名 / 归档 / 删除三项不再挂
  `LucideIcon`，改传 `null`（`FPopover.addItem` 没有两参重载，`null` 是唯一占位写法）；
  `panels.css` 删掉只服务这三个图标的 `.fx-session-menu-icon`，`.fx-session-archived-chevron`
  保留。`LucideIcon` 在该类仍用于归档段箭头与空态图标，import 不动。
- **闪动根因**：`GraphLinesView.layoutChildren()` 原先只要视口宽变化超过 `WIDTH_EPSILON`(0.5)
  就 `clearRows()` 并在同一帧重建全部可见行。拖分隔条时宽度每帧都变，于是每帧整屏换节点；而新行
  在当帧还没套上 CSS，文字先按默认字号画一帧再跳变，泳道 Shape / Label 全部重造 → 图形与文字一起抖。
- **方案（行不依赖视口宽）**：主题本来靠 HBox 分配宽度做省略，时间列只由文本决定，图形列只由
  泳道数决定，唯一随宽度变的只有胶囊个数——于是把胶囊行换成 `ChipsRow`（`HBox` 子类）：构造时
  一次建好全部胶囊，`layoutChildren()` 先按当前宽度决定露几个（最多 `MAX_CHIPS` 个，其余预留
  `+N` 的位置后折起来），再交给 HBox 排；收起只是 `managed=false`，节点全程复用。宽度变化因此只剩
  `resizeRelocate`，不重建任何节点。
  - **为什么不用自绘 `Pane`**：`Label` 的宽度来自它的 skin，skin 要到 CSS 落地后才建，自绘 Pane
    在首帧拿到的全是 0 宽（实测胶囊 0×0、行高 0、胶囊整行不显示）；HBox 会在子节点度量变化时
    自动被标脏重排，永远用得到现成的宽度。
  - **帧级去抖被否决**：先试过「连续两次布局同宽才算停住」，但一次 `pass()` 里 `pane.layout()`
    与 `scroll.layout()` 会各触发一次 `layoutChildren`，第二次就满足「同宽」，第 1 帧仍重建。
- **删除的旧机制**：`measureChip` 探针（含构造里的挂载与 `setRows` 里的 `setAll` 兜底）、
  `WIDTH_EPSILON`、`chips(...)`、`textWidth()`、`chipWidth()`、`viewportWidth()`、`textLeft()`、
  `.fx-graph-measure-chip`。样式类 `fx-graph-chip` / `fx-graph-chip-more` / `-head` / `-local` /
  `-remote` / `-tag` 保持不变，CSS 与既有断言不受影响。
- **测试**：`GitGraphPaneTest` 的 `settle()` 拆成调用三次 `pass()`（CSS + 父 `layout` + 自身
  `layout` + `scroll.layout`）；新增 `widthDragKeepsRowInstances`（400→200→420 逐帧改宽，行实例
  与已渲染行数全程不变）与 `widthDragFoldsAndUnfoldsChips`（窄栏出现 `+N`、宽的回来复原，行实例
  不变、日期不越出视口），并抽出 `visibleChips()` / `assertDateInsideViewport()` 供窄栏用例复用；
  `SessionContextMenuTest` 断言每个 `.f-popover-item` 的 `.f-popover-item-icon` 槽
  `isManaged()==false`。全量 `mvn -o test`：785 项通过、跳过 6 项。
- **未做**：真窗口里手拖分隔条复核一遍（离屏渲染只验了 288 / 200 两档版式：宽栏 `HEAD`、`main`、
  `+1`，窄栏 `HEAD`、`+2`，日期列始终贴右缘）。

### 2.70 DirectWrite 字形崩溃补证：`renderShape` 的二次排版其实换了字体（HB-106 补记，2026-12-15）

- **背景**：`javafx-glyphoffset-repro.zip` 已交官方，本轮只补根因取证，不改产品代码。
- **反汇编**：`javafx_font.dll` 里 offline 反汇编（capstone）看清 `GetGlyphOffsets` 的拷贝循环——run 记录 0x58 字节/条、offsets 指针在 +0x20、`esi = min(2 × glyphCount, 数组长度 − offset)`，全程无 `test rdx,rdx`。
- **纠正**：`hs_err_pid9848.log` 的 `RSI=2` 是 2 个 float = **1 个字形**（此前记成 2 个字形）：配合 `RBX=0`、`R10=0`，现场是「首个 run、1 个字形、offsets 为 NULL」。
- **新发现（关键）**：`DWFactory.registerEmbeddedFont()` 不向 DWrite 系统集合注册字体，而 `renderShape()` 用 family 名查系统集合、查不到就静默用系统默认字体（实测不存在的 family 也 `format=ok`、全落 Segoe UI）。所以「代码字体 = JetBrains Mono · Bundled」的机器上，缺字形后的重排发生在系统默认字体里。
- **字体覆盖**：仓库 bundled ttf 仅 670 字形、希腊区 3 个，两个码点都缺；本机装的是完整 JBM（1363 字形、希腊区 79 个、`U+03AA` 有字形），所以本机压根不进 `renderShape`——这是「本机不能复现」的第一条原因。
- **run 切分实测**：同构重放 `CreateTextFormat + CreateTextLayout + Draw`，证实 run 怎么切完全由字体覆盖决定（全缺→合成多字形 run；单缺→1 字形 run；有覆盖→各自成 run；符号字体→整段塌缩；零宽字符→0 字形 run）。
- **待补一环**：崩溃机跑 `docs/javafx-repro/probe/DWProbe.java`（`-o` 模式会在崩溃前 flush 打印致命 run 的字体/字形数/字形 id）。
- **文件**：`docs/HARD-BUGS.md` HB-106 补记、`docs/javafx-repro/probe/DWProbe.java`、`probe/disasm.py`；`run-repro.ps1` 未改动（`*.java` 通配不递归，探针不会进复现包）。

### 2.69 会话整理 / 客户端代读 / 代码块着色（2026-12-15）

- 背景：项目审查列出三块「没做」的闭环——会话列表只能新增不能整理、doubao 文件附件因客户端
  没有 `fs/read_text_file` 被整体禁用、会话内代码块是纯文本。三块一起补，不引入新的界面语言。
- **会话整理**：
  - `SessionRecord` 增加 `customTitle` / `archived` 两个组件，并保留七参构造，旧调用与旧 JSON
    （缺字段）都按 false 读入；`touched()` 只在 `!customTitle` 时接受提示词标题，`renamed()`
    写 `customTitle=true` 且不动 `updatedAt`（重命名不该把会话顶到最前）。
  - `SessionIndex` 增加 `rename` / `setArchived` / `delete`：三者都读整份 → 改一条 → 原子写回，
    与既有 `updateSelection` 同一套路；`delete` 只删记录，快照由 `SessionTranscriptStore.delete`
    负责（附件内容寻址、可能被别的会话共用，不随会话删除）。
  - 列表：未归档与归档分两段渲染，归档段是列表底部一个默认折叠的 `Archived · N` 分组，点分组头
    展开；归档行压暗、仍可双击打开。右键菜单复用 `FPopover`，按行的归档态给 Archive / Unarchive。
    列表行的双击 / 右键都读行上的最新快照（`SessionRow.current`），不读构造时捕获的旧对象。
  - 删除顺序：先 `tabBar.removeTab`（关闭会 `flushTranscript()` 回写一次快照），再后台删索引与
    快照，最后 `refreshSessionList()`；反过来会把刚删的快照又写回来。
  - 重命名后页签标题只在 `!customTitle` 时跟提示词走：`onSessionActivity` 里用 `result.customTitle()`
    卡住 `syncSessionTabTitle`。
- **客户端 `fs/read_text_file`**：
  - `AcpFileReader`：只读文本；路径先 `toRealPath` 解符号链接、再要求仍在会话工作目录内（同时挡
    `..` 与链接逃逸）；4 MB 上限、前 8 KB 有 NUL 判二进制；`line` / `limit` 只在显式给出时切片
    （行间归一化成 `\n`，不给就返回原文，保留原换行）。
  - `AcpClient`：`clientCapabilities.fs.readTextFile=true`、`writeTextFile=false`、`terminal=false`；
    `session/new` / `session/load` 成功后登记 `sessionId → cwd`，请求缺 sessionId 或会话未登记时
    退回进程启动目录；读取放 `fablecode-acp-fs` 单线程，避免一次大文件 IO 卡住协议读线程。
  - 失败一律 `-32602`（路径非法 / 越界 / 缺失 / 目录 / 过大 / 二进制），客户端内部异常才 `-32603`。
  - 附件联动：`AcpInitializeResult.supportsFileReferences()` 不再对 doubao 返回 false，改为
    `requiresCwdOnlyFileReferences()`，`SessionPane.addPaths` 在添加阶段就拒绝工作区外文件
    （`ui.file.cwd_only`），不再等发出去吃 `-32602`。
- **代码块着色**：
  - `SyntaxHighlighter` 按语言标签挑注释符 / 块注释 / 引号（含 Python 三引号、JS 反引号）与关键字表；
    顺序扫描，注释先于字符串判断，所以字符串里的 `//` 不会被整段灰掉；未知语言只认字符串与数字。
  - 契约：片段按顺序拼接必须等于原文——复制、选区与流式尾部更新都依赖这一点（测试逐语言断言）。
  - `FCodeBlock` 正文从 `Label` 换成 `TextFlow`，每个 token 一个 `Text`，样式类 `f-code-*` 取
    `-fx-fableui-syntax-*`；`.f-code-text` 留在 `TextFlow` 上（字号 / 字体族 / padding 由它继承）。
  - 性能：短块（≤8 KB）同步重排；长块改 120ms 节流（`PauseTransition`，不是 debounce，流式期间
    仍每 120ms 刷新一次），避免每个增量都重新切词、重建上万节点。
  - 踩坑：`Node.lookup(".f-code-text")` 在未进 Scene 的节点上返回 null（离屏测试要先 `new Scene(...)`）；
    旧测试取 `Label` 内部 `.text` 节点，改 `TextFlow` 后要取首个子 `Text`。
- 测试：`SessionIndexTest` 19、`SessionTranscriptStoreTest` 6、`SessionContextMenuTest` 3、
  `AcpFileReaderTest` 8、`AcpFileReadFlowTest` 4、`SyntaxHighlighterTest` 7、`FCodeBlockTest` 3；
  全量 **fableui 121 + app 783 = 904 / 0 失败 / 6 跳过**。离屏 `standard` 场景核对了 Java 代码块
  的注释 / 关键字 / 字符串配色；归档分组单独出图核对（临时用例已删）。
- 剩余（未做）：真机右键菜单与键盘可达、归档分组滚动、删除运行中会话的页签关闭、doubao 真实
  工作区内文件代读验收。

### 2.68 DirectWrite 字形崩溃：独立 GUI 复现器抓不到，改成品抓取（HB-105，2026-12-14）

- 背景：Oracle 要求可复现程序，而产品源码不便外发，于是 §2.62 的 `docs/javafx-repro` 从「复现脚本」
  扩成带界面的独立示例：只重建节点结构（`Label → StackPane → ScrollPane → VBox`，工具行详情形状），
  取内置 JetBrains Mono 内存字体 + LCD + 长 CJK 行，挂真实 `Stage` 由 `AnimationTimer` 驱动
  滚动 / 展开 / 换字号 / GC 压力。
- 结果：同机器上复现器 50–60 秒 **0 崩溃**；成品 `dist\FableCode` 打开该会话滚一下 **3/3 必崩**
  （pc RVA `0x7518`，`reading address 0x0`）。说明缺的不是某段文本或某张字体，而是产品自有视图在
  脉冲里的量高路径。
- 根因（当前结论）：`Scene.doLayoutPass → VirtualSkin.place → VBox.getAreaHeights →
  ScrollPaneSkin.computePrefHeight → LabeledSkinBase.computePrefHeight → Utils.computeTextHeight →
  PrismTextLayout.shape → DWGlyphLayout.renderShape(+301) → JFXTextRenderer.GetGlyphOffsets`——
  真实窗口脉冲里对产品自己的行做**首选高度测量**时，DirectWrite 交回的字形偏移缓冲为 NULL
  被直接解引用。属 JDK/JFX 侧缺陷，不是产品代码错误。
- 处置：不外发源码，改「在成品上抓」——`-Dfablecode.home` 指向私有数据副本、`sessions.json` 裁到
  只剩该崩溃会话，点开并滚动两下，命中检测避免误点用户实例；产物为 hs_err +
  `-XX:+CreateCoredumpOnCrash` 的 minidump。
- 踩坑与教训已并入 HB-105：`Application` 子类直接当 main class 起不来、参数解析必须挪进 `init()`、
  PowerShell 5.1 的 `Set-Content -Encoding UTF8` 写 BOM、`OutOfMemoryError` 的退出码会被误认成
  原生崩溃（判定必须看 hs_err 里有没有 `EXCEPTION_ACCESS_VIOLATION`）。
- 提交：`a546bd7`（4 files：`docs/HARD-BUGS.md` + `docs/javafx-repro/` 的 README / `Repro.java` /
  `run-repro.ps1`），已 push。
- 未完成：到崩溃那台机器跑 `run-repro.ps1` 抓肇事字符串（见 §3 与 `.agents/TODO.md`）。
- 2026-12-15 更新：按用户反馈「崩溃发生在展开 agent 活动总行时」，复现器由「文本回放 + 手动量高」
  改成独立 GUI App（`ReproApp.java`）：真实 `Stage`，会话列里一个默认收起的活动组，每个用例分
  两步点击 —— 展开总行、展开子行详情（多行 Label 首次布局），中间靠 toolkit 脉冲驱动，不再手动调
  `layout()`。字体默认换成内置 JetBrains Mono 14px + `lcd`，与产品设置一致；消息正文（换行 Label）
  与总行 CJK 摘要也在同一脉冲里参与量高，覆盖两份日志的两条入口。本机仍未复现（与 OS/DWrite
  版本相关），待在崩溃机上验证。

### 2.67 提交图接入 5 秒轮询：静默刷新 + 内容去重（2026-12-14）

- 背景：P1 时定的是「5 秒轮询不碰 `git log --all`」，理由是别让定时器反复跑历史。真用起来的问题
  反过来——在编辑器里提交完，右栏提交图要等手动刷新才动，用户明确要求**轮询也刷**。
- 接线：`Workbench.refreshWorkspace(boolean manual)` 里原来的 `if (manual) reloadGraph();` 改成
  `reloadGraph(manual)`。轮询本来就有「git 关闭时不刷」与「切分支期间不刷」两道前置，面板没开时
  `reloadGraph` 第一行就返回，所以不开这个面板的仓库完全不会多跑命令。
- 静默模式（`manual = false`）三条约束：
  1. **不写「加载中」**：头部每 5 秒闪一次 `Loading…` 比不刷新更烦；
  2. **正在看提交详情时不刷**：进详情是用户的阅读状态，轮询把他拽回列表是最难受的「自动刷新」；
  3. **内容没变什么都不做**：新增 `Workbench.sameHistory(a, b)`，比状态、截断标记、错误文案与逐条
     hash；等价就直接 return，连 `setRows` 都不进。
- 选中行：`GitGraphPane.setHistory(snapshot)` 拆出 `setHistory(snapshot, boolean keepSelection)`。
  静默刷新走 `keepSelection = true`——按 hash 找回原来选中的提交并 `scrollTo`，有新提交压在前面时
  行号顺延、高亮跟着人走；原提交消失（rebase / force push）才退回第一行。手动刷新仍回到第一行
  （数据刚变，行号本来就不可信）。
- 并发：新增 `graphLoading` 门禁，上一拍没读完就跳过这一拍——慢仓库上 `git log --all` 可能超过 5 秒，
  不拦会把读盘请求排成队。手动刷新也走同一道门（点一下立即再点不会叠读）。
- 代价：面板开着时每 5 秒一条 `git log --all -n 300`（本仓库约几十毫秒）。换来「提交完图就动」，
  用户接受；真要省 CPU，可以后面按「窗口是否在前台」再收一层。
- 测试：`GitGraphPaneTest` +1（静默刷新保住选中、新提交压前顺延行号、原提交消失退回第一行）、
  `WorkbenchGitGraphTest` +1（`sameHistory` 的状态 / 截断 / 错误 / 逐条 hash 口径）。
  全量 **fableui 121 + app 754（合计 875）/ 0 失败 / 0 错误 / 5 跳过**，`check-i18n` 通过。
- 已提交并 push（2026-12-14，`792269a`，8 files）。未真机验收（见 §3）。

### 2.66 JavaFX 首帧露白（JDK-8392595）：确认命中，只登记等 27.0.2（2026-12-14，仅文档）

- 背景：用户指出「JDK BUG：JDK-8392595，在本项目中也有体现，先分析排查」。查证结论：单子存在，
  就是 **Windows 深色窗口在 JavaFX 画出第一帧前露白**，与 HB-003 记的 40~75ms 系统白底同一件事。
- 上游事实：JDK-8392595（Affects `jfx27`，Fix Version `jfx28 b11`），回填单 **JDK-8393421 → jfx27.0.2**；
  修法是「收到第一条 `WM_PAINT` 之前由 toolkit 手动擦一次背景」。前史 JDK-8088179（scene fill）因
  JDK-8171852（resize 闪烁）被回退。
- 本项目实证（JDK 25.0.4.1，最小探针 `StageStyle.EXTENDED` + `#101014`，采窗口内 200×120 区域亮度）：
  27.0.1 亮度 `55 → 89 → 152 → 192 → 255` 后才是首帧 `101014`，白阶段约 30~70ms、区域像素 100% 纯白，
  4 次跑中 3 次复现；28-ea+12 亮度从桌面 221 单调降到深色，**从未出现白阶段**，5 次跑 0 复现。
  420×300 小窗同样复现 → 主窗（`FxApp.startUi`）与每个 `FxDialog` 都在命中面。
- 版本现实：Central 上 27.x 只有 `27.0.1` / `27.0.1.1`（后者是 Java4Shell CVE 的安全重建），
  **没有 27.0.2**；`latest` 是 `28-ea+12`（已修但不上生产）。升级路径暂时堵住。
- 处置：按用户选择 **B 方案——不改代码，只登记**。理由写进 HB-003：有效方向是 toolkit 内部擦背景，
  应用侧重做要恢复已删除的 nativewin 层；EXTENDED 下旧预热方案实测仍剩 1~2 帧；
  `opacity=0` 首帧后显形未实证。跟踪项在 `.agents/TODO.md`。
- 文档：`HARD-BUGS.md` HB-003 追加「根因已被上游确认并修掉」整段（含对照数据、版本可用性、
  测量口径提醒）+ 类型索引一句话；`TODO.md` 新增一节；本小节；`.mem/2026-12-14.md`。
  代码、测试、文案均未改动，`mvn test` 未复跑（无代码变更）。

### 2.65 附件能力按 Agent 收紧：doubao 的文件 / 图片提前说明（2026-12-14）

- 背景：用户报「doubao agent acp 为什么不支持粘贴图片和引用外部文件」，实际错误是
  `code=-32602 Invalid params: File resource must be inside the session working directory.`。
  用临时 Node 探针直接和 `doubao --acp` 握手（`initialize` / `session/new` / `session/prompt`），
  三条限制全部复现：
  1. `initialize` 返回 `promptCapabilities: {}`（无 `image`），prompt 里出现 `image` 块直接
     `-32602 Unsupported prompt content: image`；
  2. `file:` 资源 URI 必须落在会话 cwd 内，否则 `-32602 File resource must be inside the session
     working directory.`（Windows 忽略大小写、斜杠归一化后按前缀比）；
  3. 该宿主自己读不了附件，要求客户端声明 `fs.readTextFile` 并响应 `fs/read_text_file`，否则
     `-32602 File references on this host require client fs/read_text_file support.`——本客户端
     `readTextFile: false` 且没有该方法 handler，所以连工作区内的 `pom.xml` 也发不出去。
- 判定：前两条属 doubao ACP 适配层的本地限制，第三条要客户端代读能力（B 方案，未做）。本轮按
  A 方案只做可解释降级，不动协议、不为一个 Agent 改所有 Agent 的发送路径。
- 实现：`AcpInitializeResult.supportsFileReferences()` 对 `agentInfo.name == doubao` 返回 false
  （注释写明两道限制与将来接 `fs.readTextFile` 的改法）；`AcpSessionService.supportsFileReferences()`
  透出；`SessionController` 在 `Started` / `Models` 两个事件里连同图片能力一起回填给
  `SessionPane.setFileAttachmentsSupported`。
- UI：`SessionPane` 新增 `fileAttachmentsSupported`（默认 true）与 `updateAttachmentAffordance()`——
  回形针禁用 + 原因 tooltip、拖拽覆盖层换成同一句说明且 `DRAG_OVER` 不再 `acceptTransferModes`
  （光标禁止态，松手也不挂）、`addPaths` 对文件整批拒绝并往会话流发一条说明；图片在
  「图片与文件都不可用」时不再降级成文件引用，直接按图片不支持提示。
- 兜底：`AcpSessionService.promptFailureKey` 把三种附件 `-32602` 措辞映射成可读摘要
  （工作区外 / 需要客户端代读 / 不支持图片），原始报文仍进失败块的 native detail。
- 文案：新增 `ui.file.attach_hint` / `ui.file.unsupported` / `ui.file.unsupported_hint` /
  `ui.file.denied_outside` / `ui.file.denied_client_read`，`messages.properties` 与
  `messages_en.properties` 同步。
- 测试：新增 `AcpInitializeResultTest` 3 项（doubao 拒绝文件引用、opencode / codex 保持、
  图片与文件能力互不影响）与 `SessionPaneAttachmentSupportTest` 1 项（按钮禁用 / tooltip 切换 /
  拖拽层文案来回切换）。全量 **fableui 121 + app 752（合计 873）/ 0 失败 / 0 错误 / 5 跳过**，
  `check-i18n` 通过。
- 未做：客户端 `fs/read_text_file` 代读（B 方案）、工作区外文件内联或落盘、图片替代通道；
  doubao 升级后若声明 `promptCapabilities.image` 或放宽资源限制，这里要跟着改回能力探测。

### 2.64 Git 提交图布局放宽：行留白 + 时间列独立 + 详情横向滚动（2026-12-14）

- 背景：真机看 P2 的提交图「有点拥挤」——行高 34 里塞两行 12.5px + 11px 文字、图形列只留 10px、
  胶囊永远最多两个、日期和胶囊挤在第二行（日期还占 64px）；随后用户又指出「时间显示位置拥挤」，
  定为把时间独立成右侧一列。
- 列表（`GraphLinesView`）：行高 34→38（两行 13px / 11px + 2px 行距 + 上下留白），图形列左右留白
  10→12、图形与文字间距 8→10、行右留白 10→12、胶囊间距 4→5、胶囊最大宽 92→96。
- **时间独立成右侧一列**（方案 B）：行结构 `[泳道图][主题 + 胶囊][时间列]`，时间列垂直居中、最小宽 34，
  右对齐；本年显示 `MM-dd`、跨年显示 `yy-MM-dd`，完整 `yyyy-MM-dd HH:mm` 挂在自己的 tooltip 上。
  时间不再和胶囊抢第二行的宽度，胶囊可用宽从 134 涨到 162（288 宽 / 3 泳道），240 宽下 86 → 114。
- 胶囊按**可用宽度**折：隐藏 `Text` 探针（`.fx-graph-measure-chip`，与胶囊同字号）量文本宽，按
  「视口宽 − 图形列 − 时间列 − 两侧留白」贪心放入，放不下就折成 `+N`（并给 `+N` 预留位置）。
  行是虚拟化缓存的，`layoutChildren` 里比 `builtViewportWidth` 与当前视口宽，差 >0.5 就 `clearRows()`
  重建——拖面板 / 改缩放时胶囊数量与时间列位置都跟着视口走。
- **列表不做横向滚动**：时间列钉在行右缘与「列表横滚」互斥（横滚会把主题推到时间列底下压字），
  所以 `GitGraphPane.scroll` 改 `fitToWidth(true).verticalOnly()`，超宽主题单行省略（`...`），
  完整主题在行 tooltip 里。横向滚动只留在**提交详情**（长文件路径才是真的被裁掉就丢信息）。
- 试过又撤掉的写法：让列表内容宽随最宽主题增长 + `fitToWidth(false)` + 主题 `USE_PREF_SIZE`。
  结果是真实仓库里主题一长，时间列被推到视口外，整列时间全看不见（截图确认）；再把时间 `translate`
  回视口右缘又会出现主题从时间列底下穿过的压字，两条路都不成立。
- 详情（`CommitDetailView`）：内边距 10/10/12/10 → 12/14/16/14；`scroll` 改
  `bothDirections().fitToWidth(false)`；变更文件行的文件名与父目录都改 `USE_PREF_SIZE` 不省略，
  `+N/-N` 用弹性留白推到右边；内容容器覆写 `computePrefWidth` = `min(1400, max(视口宽, 最宽文件行))`，
  于是只有长路径会把内容撑宽。正文 `maxWidth` 绑到「视口宽 − 内边距」，仍然在视口内折行——
  不必为了读正文左右横滚。
- 技术点：`Tooltip.install(label, tooltip)` 在 JavaFX 27 下不写 `Label.getTooltip()`，Control 要直接
  `setTooltip`；测宽探针是 `Pane` 的子节点，`layoutChildren` 里 `getChildren().setAll(rows…)` 必须把
  探针一起并回去，否则被挤出场景图、字体取不到。
- **详情头部去重（同日第三轮）**：双击进详情后，面板头部与详情正文第一行都印了一遍短 hash。
  现在详情正文不再自带头部行，`CommitDetailView` 删掉返回按钮、短 hash `Label`、复制按钮与
  `onBack / setOnBack / hashText()`；改为 `GitGraphPane` 的 `leading`（`HBox(6)`：`back` + `summary`）
  与面板工具组承担——详情态 `back`（`CHEVRON_RIGHT` 旋转 180°、`.fx-graph-detail-back`）出现在短 hash
  左侧，`copy`（`.fx-graph-detail-icon`）进右侧工具组排在刷新前，两个按钮都 `boxSize(24)`；
  `setDetailMode(boolean)` 统一切换「显示 / 隐藏且 unmanaged」，`Workbench.showRightPanel(PANEL_GRAPH)`
  统一用 `graphPane.headerLeading()` + `[copyTool(), graphRefreshTool]`，列表态与详情态共用一条头部，
  切换时不再重建。CSS 删掉 `.fx-graph-detail-head` / `.fx-graph-detail-hash`（`typography.css` 的等宽栈同步删）。
- 测试：`GitGraphPaneTest` +8（长主题省略且时间列贴右缘 / 短主题撑满视口不出横向条 / 详情长路径出
  横向条并可滚 / 详情短路径不出条 / 200px 窄栏胶囊折成 `+N` 且时间列在视口内 / 时间列本年 `MM-dd`
  且垂直居中并带完整时间 tooltip / 跨年补年份且右缘对齐 / 返回与复制只在详情态出现在头部），
  并把断言从 `detailView().hashText()` 换成 `statusText()` + `lookup(".fx-graph-detail-hash") == null`；
  `WorkbenchGitGraphTest` 断言 `.fx-graph-detail-back` 可见。共 23 项针对本面板。
  全量 **fableui 121 + app 748（合计 869）/ 0 失败 / 0 错误 / 5 跳过**，`check-i18n` 通过。
- 预览：重出 `target\smoke\git-graph.png` 与 `git-graph-detail.png`；列表里时间成一列、垂直居中，
  详情图里能看到底部横向条与右对齐的 `+N/-N`，正文仍在视口内折行；详情头部左端是返回箭头 + 短 hash，
  右端是复制 + 刷新，正文从作者与时间直接开始。
- 已提交并 push（2026-12-14）：`GraphLinesView` / `GitGraphPane` / `CommitDetailView` / `Workbench` /
  `file.css` / `typography.css` / `GitGraphPaneTest` / `WorkbenchGitGraphTest` 与文档同批。

### 2.63 Git 提交图 P2：提交详情 + 提交内 diff（2026-12-14）

- 落点：仍是右栏那一块面板，改成**两态**而不是上下分栏——240–400 宽的栏里分栏会把两块都压废。
  双击提交行 / Enter 进详情（`CommitDetailView`），详情整块替换列表；返回按钮或 Esc 回列表，
  并恢复进入前的选中行与头部「N commits」文案。刷新（手动 / 切工作区）一律回列表：新数据里行号
  已指向别的提交，留在详情里会出现「头部短 hash ≠ 列表选中行」的自相矛盾。
- 数据：`GitService.readCommitDetail` 两条命令——`show -s --format=%B <hash>` 取正文，
  `show --format= --name-status -M <hash>` 取状态、`show --format= --numstat -M <hash>` 取 ± 行数。
  **`--name-status` 与 `--numstat` 不能同一条命令**（后写的选项直接覆盖前一个，实测只剩 name-status），
  所以分两次跑，再按下标对齐（重命名在 numstat 里是 `old => new`，按路径拼不出同一个键）。
  重命名 / 复制取新路径；二进制是 `-`，按 -1 记并隐藏 ± 列；文件数上限 400，超出标 truncated。
- 安全：hash 先过 `[0-9a-fA-F]{4,40}` 白名单再进 argv（`--output=…` 这类「引用」会被 git 当成选项）。
- 提交内 diff：`readCommitDiff` 跑 `show --no-color --no-ext-diff --unified=3 --format= <hash> -- <path>`，
  复用工作区 diff 的二进制识别 / 40 万字符截断（抽成 `toDiffResult`）；根提交由 `git show` 直接给全新增，
  不需要工作区那条「没有 HEAD 就降级」的分支。
- 页签：`commit:<hash>:<path>`，标题 `文件名 · 短hash`，工具提示 `路径 @ 短hash`；同一 hash + 路径只留一个。
  提交不可变，所以**这类页签不登记进 `diffPanes`**（那张表只为工作区 diff 的重读与未跟踪合成服务）；
  空 diff 的文案也换掉（`ui.git.commit_diff.empty`），否则会说成「工作区没有改动」——`DiffPane`
  新增 `setEmptyMessage` 覆盖这一句。
- 交互：行右键 → 「Copy full hash」（`FPopover`，与 Git 文件行同一外观）；详情头部也有复制按钮，
  短 hash 的 tooltip 是全 hash。变更文件行两行式（状态字母 + 文件名 + `+N/-N`，第二行父目录），
  双击行打开该提交内该文件的 diff；`0` 行数不显示，避免「删除 37 行」旁边写「+0」。
- 样式：`pages/file.css` 新增 `.fx-graph-detail-*`（头 / hash / meta / 正文 / 文件行 / 计数 / 空提示），
  状态字母复用 Git 面板的 `.fx-git-status-*`；`.fx-graph-detail-hash` / `-count` 进 `typography.css`
  的等宽栈。图标是描边图形，颜色走 `-fx-stroke`（`.fx-graph-detail-icon`）。
- 测试：`CommitDetailTest` 8（解析对齐、二进制、hash 白名单、正文与文件、重命名、提交内 diff、未知 hash）、
  `GitGraphPaneTest` +5（Enter 激活、详情替换列表、返回恢复选中、双击文件、无文件提示）、
  `WorkbenchGitGraphTest` +1（`git-graph-detail` 预览场景直接进详情并开出 `commit:` diff 页签）。
  全量 **fableui 121 + app 740（合计 861）/ 0 失败 / 0 错误 / 5 跳过**，`check-i18n` 通过。
- 预览：新增场景 `git-graph-detail`（`PreviewScene.graphDetail`）与 `PreviewFixtures.commitDetail`，
  离屏图 `target\smoke\git-graph-detail.png`（多行正文 + 7 个文件：M / A / D / R / 二进制各一）。
- 已提交（2026-12-14，与 §2.62 复现包同一提交）并 push。
- 未做（P3 起）：搜索与路径过滤、`--all` 之外的 ref 选择、图形列在窄栏下的横向滚动、
  详情里的文件级键盘导航、P1 遗留的两个小决策（5 秒轮询是否刷提交图、面板是否记住宽度）。
  **轮询一项已定**：改为轮询也刷，见 §2.67；宽度记忆仍未决。

### 2.62 JavaFX 崩溃的独立复现包（2026-12-14）

- 背景：`bugreport.java.com` 转来的 Oracle 回复（Andrew）要「能独立复现的最小 JavaFX 程序 + 被排版的
  文本 + 字体名与字号 + 控件 + 触发步骤」。此前结论是崩溃在 `javafx_font.dll` RVA 0x7518
  （`JFXTextRendererGetGlyphOffsets` 不判空），但本机重放一直复现不了。
- **机制核准（并纠正过一版错误说法）**：`PrismFontFactory.createFont(...)` 对 Windows 字体恒传
  `wantComp=true`，物理字体一律被 `PrismCompositeFontResource` 包一层，所以 `DWGlyphLayout.layout` 里
  `composite` 恒为真——只要槽字体把某个字符映射成 glyph 0（等宽族里的 CJK / emoji / 控制符都算）就会进
  `renderShape`。也就是说**这条慢路径两台机器上都在反复走**，进不进去不是差别；
  真正的条件在它内部：`IDWriteTextLayout::Draw` 交回某个 run，`glyphCount > 0` 而
  `glyphOffsets == NULL`（DirectWrite 允许全零偏移时给 NULL），原生拷贝循环不判空才崩。
- 产出 `docs/javafx-repro/`：
  - `Repro.java`（单文件、除 JavaFX 无依赖）：按 `FStatusRow.detail(String)` 原样搭
    `Label(wrapText=false, USE_PREF_SIZE) → StackPane → 横向 ScrollPane(maxHeight=140) → VBox → 会话 ScrollPane`，
    字体走 CSS（`"Consolas", "JetBrains Mono", "Courier New", monospace` / 12px），每个用例执行
    `applyCss + layout + Label.prefHeight + StackPane.prefHeight + ScrollPane.prefHeight`（即崩溃栈的同一串查询）。
  - 用例来源：`--matrix`（ESC/控制符、CJK、emoji、ZWJ、组合符、变体选择符、RTL、孤立代理项、超长行，
    与 ASCII 尾巴交叉）与 `--session`（把会话快照里所有 JSON 字符串抽出来，即会话视图能排版的全部文本）。
  - 崩溃取证：每个用例渲染前把文本写进 `current-case.txt` 并追加一行 `repro.log`，所以硬崩溃后能直接拿到
    肇事字符串；`--start N` 用于二分。
  - `run-repro.ps1`：定位 JDK（优先 app-image 自带 runtime，注意它没有 javac，编译用系统 JDK）与
    JavaFX jar（app-image 的 `app` 目录 / 本地 m2），编译后运行，并在退出码非 0 时打印最后用例。
  - `README.md`（英文，说明为什么是这个节点结构）与 `oracle-reply.md`（英文回信草稿：最短步骤、
    控件、字体字号、脱敏文本样本、renderShape 条件、复现状态与附件清单）。
- 本机验证：矩阵 **110 例**、真实会话 **2776 条**唯一字符串，全部渲染通过、无崩溃 —— 结论仍是
  「文本本身不足以在本机触发，还依赖那台机器的字体/DirectWrite 状态」，复现包的价值在于**去那台机器上
  抓肇事字符串**。
- 未做：真机（i5-13600KF / Win11 26100 / JDK 25 GA）跑复现包；给 `javafx_font.dll` 打判空补丁做验证。

### 2.61 Git 提交图 P1：右栏独立面板 + 泳道图（2026-12-14）

- 落点：右活动栏新增第二项（提交图标，tooltip `Commit history`），面板是 `FSidePanel` 里的独立内容
  `GitGraphPane`，与 Git 变更面板同级切换；同一项再点=收起，点另一项=换内容。中途否决了「中心页签」
  方案——288px 的右栏本来就是给只读流准备的，提交图不需要 diff 那种宽度。
- 数据：`GitService.readHistory` 跑 `git -c core.quotePath=false log --all --date-order -n 300
  -z --pretty=format:…`，字段 `0x1F` 分隔、记录 `0x00` 分隔，超时 10s；`GitHistory.parse` 逐条容错
  （BOM / 尾 NUL / 脏记录跳过 / `grafted` 等伪参考忽略），refs 分 HEAD / LOCAL / REMOTE / TAG 四类。
  非仓库 → `NO_REPO`，「还没有任何提交」→ 空 `OK`，其余 → `ERROR`；`truncated` 按取满上限判断。
- 布局：`CommitGraph.layout` 是纯函数，不用 `git log --graph` 的 ASCII 图。每行先收集行顶泳道，
  找等待本提交的泳道（找不到=分支尖端，最右开新泳道并取空闲色）；第一个父提交原位继承泳道与颜色，
  其余父提交右侧新开；父提交不在已取窗口（浅克隆 / 超上限）或已画过则跳过，避免悬空线。
  跨泳道走 S 形三次曲线，合并提交画空心环。行内 y 归一化为 0 / 0.5 / 1，行与行之间只靠
  「上一行底部 = 下一行顶部」对齐，因此每行自包含、可窗口化。
- 面板：行高 34 的两行式行（主题在上，参考胶囊 + 日期在下），288px 默认宽下不放作者列（进 tooltip）；
  胶囊最多 2 个、其余折成 `+N`；图形列宽 = `20 + 泳道数 × 12`，线段与节点不参与命中。
  窗口化与 `DiffLinesView` 同一套：只物化视口 ±4 行，上下键 / Home / End / 翻页导航并自动滚进视口。
- 刷新：只在手动刷新、切工作区、切到该面板时读历史；5 秒自动轮询刻意不跑 `git log --all`。
  读盘走后台执行器，回 FX 线程时校验面板仍打开、根目录没换、当前仍是图面板。刷新失败保留旧图 +
  顶部说明「读到的是旧数据」，首次就失败才收起列表。
- 样式：`tokens.css` 新增 `-fx-fableui-graph-1..8`，全部别名到已有语义 / 语法色（不新增色相）；
  行 / 胶囊 / 泳道 / 节点 / 曲线在 `pages/file.css`。曲线必须在泳道规则之后关 `fill`，否则三次曲线
  围出的面积会糊成一片。
- 测试：`GitHistoryTest` 7、`CommitGraphTest` 9、`GitGraphPaneTest` 8、`WorkbenchGitGraphTest` 1；
  全量 **fableui 121 + app 726（合计 847）/ 0 失败 / 0 错误 / 5 跳过**，`check-i18n` 通过。
  离屏截图 `target\smoke\git-graph.png`（`-Scenario git-graph`：13 条 fixture 提交、3 条泳道、
  4 次合并、1 条中文主题）。
- 顺手修：`scripts/_jvm-quiet.ps1` 的 `java -version` 探测在 `ErrorActionPreference = Stop` 下会抛
  `NativeCommandError` 被 catch 成「没有 java」，静默丢掉 `--enable-native-access`；`preview-ui.ps1`
  里 mvn / java 的 stderr 同样会被当成终止错误，脚本直接退出、不出图。两处改成局部 `Continue`。
- 已提交（2026-12-14，24 files）并 push（`2002733`）。真机验收待做（见 §3）。
- P2 已落地（提交详情 / 提交内 diff / 右键复制 hash，见 §2.63）；仍未做：搜索与路径过滤、
  `--all` 之外的 ref 选择、图形列在窄栏下的横向滚动。

### 2.60 文件 / diff 页签的横向滚动：长行不再被右侧面板裁掉（2026-12-14）

- 现象：代码预览与 diff 预览都没有横向滚动条，长行一行到底就被右侧面板 / 边框切掉，行尾看不到。
  原实现两处都是 `FScrollPane.of(null).verticalOnly().fitToWidth(true)`：横条被 `HbarPolicy.NEVER`
  关掉，`fitToWidth` 又把内容宽度按视口写死，长行只能被视口右边界裁掉。
- 修（滚动策略）：`FilePane` / `DiffPane` 改为 `bothDirections().fitToWidth(false)`。
  `FScrollPane` 新增 `bothDirections()`（横向 + 纵向都 `AS_NEEDED`），
  文档里原有的「配合 `fitToWidth(false)` 使用」一并写清。
- 修（内容宽度）：`CodeLinesView` / `DiffLinesView` 新增 `computePrefWidth`
  = `max(行号列 + 最宽一行, 视口宽)`。宽出视口出横条；窄于视口仍撑满，行底色不留缺口。
- 修（怎么量最宽一行）：新增 `LineWidths`——先按显示列宽（Tab 记 4 列、CJK 记 2 列）挑 8 个候选行，
  再用真实字体精确量；大文件只量固定次数，不逐行测量。候选行下标在 `setContent` / `setLines` 时算一次。
- 修（为什么放在 `computePrefWidth`）：读过 javafx-graphics 27 源码，`ScrollPaneSkin` 把内容宿主
  `viewContent` 设成 unmanaged，`Parent.requestParentLayout` 在父节点正在布局时直接丢弃请求
  （`!p.performingLayout || forceParentLayout`），所以布局期间补的 `requestLayout()` 到不了皮肤；
  第一次布局量晚了就永远不会重排。把测量挪进 `computePrefWidth` 后，同一趟布局里皮肤拿到的就是
  最终宽度（实测首轮布局内容宽就已是 3076，而不是先 900 再不动）。
- 修（字体从哪来）：每个视图挂一个隐藏测量探针（`.fx-code-measure` / `.fx-diff-measure`，
  `setVisible(false)` + `setManaged(false)` + `FTextSelection.IGNORE_CLASS`），因为挂在视图里，
  CSS 在首帧布局前就已应用，`computePrefWidth` 能直接读它的 `getFont()`。
  探针刻意不用 `.fx-code-line-text` / `.fx-diff-text` 类：一旦用了，按这些类做的 `lookupAll`
  （选区拖拽取行、复制收集文本）会把探针当成一行，`dragSelectsLinesWithoutGutterNumbers` 会少选一行。
- 测试：`FilePaneTest` +3（长行出横条且内容宽 > 视口、短行不出横条且内容撑满视口、滚到最右内容整体左移），
  `DiffPaneTest` +3（同构三项）。全量 **fableui 121 + app 701（合计 822）/ 0 失败 / 0 错误 / 5 跳过**。
- 已提交并 push（2026-12-14，与 §2.59 / §2.60 同一提交，`6bafc8e`，21 files）。
- 真机验收（2026-12-14，用户人工确认）：长行文件出横条且能拖到行尾，短文件不出横条，
  diff 页签同样成立，改字号 / 切主题后宽度仍正确。

### 2.59 会话按工作区归属：左栏列表不再混别的项目（2026-12-14）

- 现象：左栏「Agent sessions」把 `data/sessions.json` 里的全部会话都列出来，换到另一个项目后，
  上一个项目的会话仍排在列表里（按最近活动还可能排得更靠前），点开还会把工作区切到那个项目。
- 修：`Workbench.refreshSessionList` 在后台读盘后先按工作区过滤（`sessionsOfWorkspace`），
  只留 `cwd` 等于当前工作区的记录；两边都 `toAbsolutePath().normalize()` 后比较，
  Windows 上大小写不敏感，末尾分隔符 / `sub\..` 这类写法不会把同一目录拆成两个工作区。
  工作区根在发起刷新时捕获，过滤在后台线程完成，避免「读盘时在 A、应用时已在 B」。
- 切换：`switchWorkspace` 在换完根目录后立刻重算列表；别的项目的会话不再出现在新工作区里。
- 无工作区：只显示 `cwd` 为空的旧记录（它们本来就无处归属）；有工作区时这些记录不混进列表。
- 旧记录补目录：`SessionRecord.adoptCwd` + `SessionIndex.record` 让空 `cwd` 的记录在第一次真实活动时
  补上当前目录，之后就能归入该项目；已有 `cwd` 的记录不被后来的工作区覆盖（切工作区继续对话不会搬家）。
- 页签一起收：切换工作区时，属于别的项目的会话页签直接关掉（`closeForeignSessionTabs`），
  走既有页签关闭回调 → `SessionController.close()` → 结束该会话的 Agent 进程，正在跑的回合直接停。
  会话页签现在记着自己创建时的工作区（`SessionTab.workspace`）；「没有工作区时建的页签」不算别的项目，
  切过去后绑定新目录继续用（`WorkbenchWorkspaceSwitchTest.openingWorkspaceAfterNoProjectEnablesSession` 守着）。
  2026-12-14 改判：此前 `switchWorkspace` 刻意不关页签（怕杀正在跑的回合），用户明确要求换项目即收工。
- 测试：`WorkbenchSessionWorkspaceTest` 6 项（只留当前工作区、路径写法差异、无工作区的旧记录、
  旧记录不混进工作区、坏 `cwd` 被跳过、空输入）、`WorkbenchSessionScopeUiTest` 1 项
  （真实工作台：A 列表只有 A 的会话，切到 B 后只剩 B 的）、`SessionIndexTest` +2
  （空 cwd 补目录、已有 cwd 不被覆盖），`WorkbenchWorkspaceSwitchTest` 的
  `switchingWorkspaceKeepsSessionTabs` 改写为 `switchingWorkspaceClosesForeignSessionTabs`。
  全量 **fableui 121 + app 695（合计 816）/ 0 失败 / 0 错误 / 5 跳过**。
- 已提交并 push（2026-12-14，与 §2.60 同一提交，`6bafc8e`）。
- 真机验收（2026-12-14，用户人工确认）：在 A 跑回合时切到 B，旧页签消失、Agent 进程结束，
  两个项目来回切后列表只剩当前项目的会话。

### 2.58 文件树拖文件到输入器 + 页签溢出的可见入口（2026-12-14）

- 现象一：只能靠右键「Add to current conversation」或附件按钮把文件加进对话，鼠标拖文件进去没有任何反应——
  输入器的落点其实早就写好了，是文件树从来没发起过拖拽。
- 现象二：页签开多了以后右侧被裁掉、看不到也点不到，`ScrollPane` 的横条被关掉（`HbarPolicy.NEVER`），
  除滚轮外没有任何可见入口，用户的原话是「容器无法容纳的时候，没有解决方案」。
- 修一（拖拽来源）：`FFileTree.createRow` 只给文件行挂 `setOnDragDetected`，`TransferMode.COPY` +
  `ClipboardContent` 同时 `putFiles` / `putString`，并带一个透明底行快照当拖拽影像（偏移 14×10）；
  目录行不启拖。树里存的是相对工作区根的路径，新增 `setPathResolver(Function<String, Path>)`，
  `Workbench` 注入既有的 `resolveWorkspacePath`；解析不出来就不发起拖拽，不拿错路径去喂附件链路。
  落点仍是 `SessionPane.configureDropTarget`（`hasFiles()` → `addPaths` → `attachFiles`：
  目录拒绝、去重、图片分流、上限），链路没有第二套校验。
- 修二（页签溢出）：`FTabBar` 在页签视口两端各加一个 26px 宽、整栏高的 `FButton`
  （`IconPaths` 24 栅格 chevron，`managed=false` 绝对定位，压在页签上、不占常驻宽度），
  `updateOverflow()` 只在「内容宽 > 视口宽」且该方向还有被裁掉的页签时显示（左 `hvalue > 0`、右 `hvalue < 1`），
  点一次翻 `0.85 × 视口`；触发源是 `hvalue` / `viewportBounds` / `strip` 宽度三个监听加 `layoutChildren` 末尾，
  不轮询。滚轮处理补上触控板横向增量（取 `deltaX` / `deltaY` 绝对值大的那个）。
- 文案：`FxStrings` 新增 `ui.tab.scroll_left` / `ui.tab.scroll_right`（`Keys.SCROLL_TABS_LEFT` /
  `SCROLL_TABS_RIGHT`，英文默认值 `Scroll tabs left` / `Scroll tabs right`），`I18nKeys` 补
  `UI_TAB_SCROLL_LEFT` / `UI_TAB_SCROLL_RIGHT`，两份 bundle 同步。
- 样式：`base.css` 新增 `.f-tab-overflow`（底色取页签栏同款 `-fx-fableui-control-background`，
  hover `fill` / pressed `sunken`）、`.f-tab-overflow-left` / `-right`（内侧 1px 分隔线）、
  `.f-tab-overflow-icon`（描边 secondary，hover 转 primary）。
- 测试：`FTabBarOverflowTest` 7 项（起始只有右侧箭头、点右箭头后左侧出现、滚到末尾右侧消失、
  装得下时两个都没有、窗口变宽后都消失、可访问名称与 tooltip、只有 `deltaX` 也能滚）；
  `FFileTreeDragTest` 7 项（拖拽内容含文件与路径文本、相对路径经解析器落到绝对路径、解析器返回 null
  或抛异常时不拖、无解析器只拖绝对路径、空路径不拖、文件行有 `onDragDetected` 而目录行没有、`setPathResolver` 链式）。
  全量 **fableui 121 + app 686（合计 807）/ 0 失败 / 0 错误 / 5 跳过**；`check-i18n` 通过。
- 已提交并 push（2026-12-14，`e559ba6`）。
- 真机验收（2026-12-14，用户人工确认）：文件树拖文件进输入器（含图片分流）、拖到输入框外无副作用、
  目录行拖不动；20+ 页签后箭头出现并翻页，滚到头 / 拉宽窗口后箭头消失，125% / 150% 命中区正常。

### 2.57 输入框右键菜单统一为 FPopover（2026-12-14）

- 现象：所有输入框右键弹出的都是 JavaFX 皮肤自建的 `ContextMenu`（系统外观，字号 / 底色 / 圆角 / 边距不跟主题），
  每个输入框各弹一个；深色界面里与页签、文件树、会话列表的 `FPopover` 菜单明显两套外观。
- 修：新增 `fableui` 的 `FTextInputMenu`；`FTextField` / `FTextArea` 构造时安装
  `ContextMenuEvent.CONTEXT_MENU_REQUESTED` 事件过滤器并消费事件——皮肤的处理函数注册在冒泡阶段，
  收不到事件就不再弹原生菜单。菜单复用共享 `FPopover`（同一时刻只挂一处），五项固定：
  复制 / 粘贴 / 撤销 / 全选 / 删除。
- 文案：`FxStrings.Keys` 新增 `action.paste` / `action.undo` / `action.select_all` / `action.delete`
  （`messages.properties` 与 `messages_en.properties` 同步，`I18nKeys` 补常量）；快捷键提示按平台
  `Ctrl+C` / `⌘C`。
- 状态：复制 / 删除要求有选区；粘贴要求可编辑且剪贴板有文本；撤销 / 全选要求可编辑且文本非空；
  不可用的行置灰而不隐藏，菜单高度稳定。
- 焦点：JavaFX 输入框获得焦点会把整段文字全选（失焦 → 点菜单行 → 再聚焦会毁掉结果选区），
  聚焦前记下 anchor / caret，聚焦后与 `showAt` 触发的那次布局之后再写回。
- 测试：`FTextInputMenuTest` 7 项（五项顺序与文案、选区驱动的置灰、只读控件、复制、粘贴、
  全选后删除、`FTextArea` 同菜单）；全量 **fableui 114 + app 679（合计 793）/ 0 失败 / 0 错误 / 5 跳过**。
- 已提交并 push（2026-12-14，`8104871`）。
- 真机验收（2026-12-14，用户人工确认）：会话输入器、Git 提交信息框、设置页、Agent 编辑弹窗右键
  五项与置灰正常，125% / 150% 浮层位置正确。

### 2.56 CodeBuddy 中文提示词乱码 / `-32700 Parse error`：无扩展名 npm shim 没拆壳（HB-104，2026-12-14）

- 现象：新增 `codebuddy`（`codebuddy --acp`，模型 `hy4flash-free`）后中文提示词被 Agent 当乱码——codebuddy transcript 里记的是 `鐔熸倝褰撳墠椤圭洰`，模型只能反推「熟悉当前项目」；带字母的中文句（`在当前对话中发起question工具，我测试一下`）直接 `-32700 Parse error`，10:02–10:05 共 5 轮。纯 ASCII 正常。
- 根因：`codebuddy.cmd` 的转发行是 `"%_prog%"  "%dp0%\node_modules\@tencent-ai\codebuddy-code\bin\codebuddy" %*`，目标是**无扩展名** bin 入口；`PROG_SCRIPT` 只认 `.js/.cjs/.mjs`，`unwrapBatchTarget` 拆不开 → 落到 `pwsh -NoProfile -File codebuddy.ps1`，该壳 `$input | & node …` 把 stdin 按系统代码页解码（GUI 进程无控制台，实测 `[Console]::InputEncoding=gb2312`），UTF-8 被按 GBK 重编码。属 §2.41 / HB-094 同族复发。
- 修法：`PlatformCommandResolver.PROG_SCRIPT` 改为「`"%_prog%"` 后面的目标，带引号或不带引号都取，不再限定后缀」；目标文件存在即拆成 `node.exe <bin/codebuddy> --acp`，ACP 报文不经过任何 shell。
- 测试：`PlatformCommandResolverTest` 12 项（新增「无扩展名 bin 目标要拆壳」——runner 故意传 pwsh 断言首元素不是 pwsh；「转发目标不存在仍回退解释器」）；全量 **fableui 107 + app 679（合计 786）**。
- 真机：`resolve("codebuddy", ["--acp"], pwsh)` → `[D:\nodejs\node.exe, …\codebuddy-code\bin\codebuddy, --acp]`；用该命令直连 codebuddy 发 `编码验证熟悉当前项目`，transcript 记录为正确中文。FableCode 内重开会话已复验（2026-12-14，用户人工确认）：中文多轮正常，不再出现 `-32700`。
- 已提交并 push（2026-12-14，`80b0144`）。

### 2.55 被挤掉的右栏自动回来 + 「折叠全部」按钮状态（HB-103，2026-12-14）

- 右栏：`clampPanelWidths` 原来只收不放。新增 `rightAutoCollapsed` / `rightWidthBeforeSqueeze`：因预算不足被自动收起时记标记与宽度，可用宽回到预算内就还原宽度并展开；用户经活动栏、状态栏 Git 按钮、`applyLayout` 恢复布局或预览 fixture 手动开合，都会清掉标记，窗口再变宽也不替他改。`clampingPanels` 挡住 `setCollapsed` 的监听重入。
- 可用宽：`availableWidth()` 改为「窗口 `isShowing()` 才取场景宽度，否则取自身宽度」。离屏截图是 `region.resize()` 铺根节点、窗口不上屏，`Scene` 永远停在 960，此前所有离屏图的面板预算都按 960 算（Git 面板因此永远被收起）。
- 文件树：`FFileTree.allCollapsed()` 从「`expandedSet.isEmpty()`」改为「画面上没有可见的展开目录」。收起上级时下级保留的展开态（再次展开会复原）不再让「折叠全部」按钮亮着却点不动。
- 测试：`WorkbenchNarrowWindowTest.rightPanelComesBackWhenWindowWidensAgain`、`WorkspacePanelTest.allCollapsedIgnoresHiddenExpansion`；全量 **fableui 107 + app 677（合计 784）/ 0 失败 / 0 错误 / 5 跳过**。
- 验收：`git` 场景重新出图，Git 面板（分支摘要 + 6 工具 + Staged/Unstaged/Untracked + 提交区）完整可见；`standard` / `standard-narrow` 重出图无回归。
- Live 真机（2026-12-14，本轮补验）：Magpie 网关在线后把 5 个 `FABLECODE_LIVE_*` 全开跑 `-Dtest=OpenCodeAcpLiveTest`，**6/6 通过 / 54.2s**（握手 2.7s、PONG 5.4s、权限 9.1s、取消 5.8s、E2E 16.0s、question 15.1s），日志 `app/target/test-logs/acp-live/`。**前提：`magpie tray` 在跑（127.0.0.1:3425）**，网关没起时这 5 项会全部以 `ECONNREFUSED: Unable to connect` 失败，属环境问题不是产品缺陷（本轮先踩过一次）。
- 已提交并 push（`a51a5fe`，2026-12-14）。

### 2.54 输入器斜杠命令建议（ACP available_commands_update）（2026-12-13）

- 协议：`AcpSessionService` 新增 `SessionCommand(name, description, inputHint)` 与 `Event.Commands`；`available_commands_update` 按当前 `sessionId` 过滤，整表替换（空数组 = 撤回），`input.hint` 已解析但 MVP 不使用。命令名 / 说明保持 Agent 原文，不翻译。
- 界面：`SessionPane` 在可见输入器卡片上挂 380 宽的 `FPopover`。默认贴下方，下方空间不足时自动翻到上方；锚点是 `.fx-composer` 而不是整列宽的 `composerWrap`，浮层左缘与输入器边框左缘对齐。草稿正好是「`/` 开头、无空白、光标在末尾的单个 token」时出现；前缀过滤大小写不敏感、保持 Agent 顺序、无匹配即收起；点击或 ↑↓ + Enter / Space 选中后把草稿替换成 `/name ` 并保留焦点。Esc / 点输入器外部只收菜单，不改草稿；换 Agent、标记 Agent 不可用、收到空列表时立即清空。
- 框架：`FPopover.refreshLayout()` 支持展开期间原地换内容重排；`clear()` 清掉当前高亮行，避免 Enter 触发已移除的行；带修饰键的 Enter 不再被菜单拦截（Ctrl+Enter 仍走 `chat.send`）。输入建议用 `open(anchor, placement, false)`，点进输入框定位光标不算「主动关闭」。
- 测试：`AcpSessionServiceTest` 36（新增整表替换 / 跨会话隔离 / 空列表 / 会话 id 发布前的竞态）、`SessionComposerCommandMenuTest` 4（触发 / 过滤 / 插入 / Esc / 点输入框后重开）、`FPopoverActiveItemTest` 5（新增原地刷新与修饰键 Enter）；定向 fableui 12 + app 40 全绿。
- 真机问题（2026-12-13）：用户在自己的 OpenCode 会话里输入 `/` 不弹菜单。用 Node 直连 `opencode acp` 复现：`session/new` 与 `session/load` 的响应之后都会立刻发 `available_commands_update`（`availableCommands` 数组，名字与描述均与解析一致），但该通知由 ACP 读线程直接分发，`sessionId` 要等 worker 拿到响应后才发布，通知几乎总是先到；原实现按 `sessionId` 严格过滤，把这条唯一一次的命令列表丢掉了。修法：命令通知在「会话 id 尚未落库」（`sessionId` 为空）时放行，其余仍按当前会话过滤；新增 `AcpSessionServiceTest.reportsAvailableCommandsBeforeSessionIdIsPublished`（整表替换测试后共 36）。同轮把 `available_commands` 到达记一条 INFO 便于真机确认。
- 真机反馈（2026-12-13，菜单已能弹出）：浮层位置不对。原实现固定 `Placement.ABOVE` 且锚在整列宽的 `composerWrap`，水平偏到会话列左缘。改为锚定可见的输入器卡片 `.fx-composer`，默认 `Placement.BELOW`（下方放不下时 `FPopover` 自动翻上方），左缘与输入器边框对齐；`SessionComposerCommandMenuTest` 增加左缘对齐与贴底翻上的断言（4 项仍全绿）。
- 未提交（等待用户确认）；真窗口 100% / 125% / 150% 尚未验收（见 §3）。

### 2.53 最小窗口下 Send 不再被长模型名顶出输入器（HB-101 三度复发）（2026-12-11）

- 复现：944 内容宽 + `person-deepseek-v4-1-flash-261017`（227px）→ 操作栏内容超出输入器，Send 压在边框外。
- 修法：四枚芯片里只放开**模型芯片**（`minWidth 88` + `shrink 1`），标签改 `CENTER_ELLIPSIS` 保留版本号，完整 id 进 tooltip；Agent / 强度 / 模式与动作按钮继续 `USE_PREF_SIZE`。缩到 88 仍放不下才会溢出，而 552 硬底给模型留出的最窄空间是 104。
- 验证：`realChipsStayInsideCenter` 增加 944 档与「Send 右缘距输入器右缘 ≥ 8」断言（944 / 1000 / 1100 / 1200 / 1280 五档实测 33px）；全量 105 + 669。
- 真机验收（2026-12-13）：用户人工确认，长模型名中间省略仍可辨认（保留版本号后缀），Send 未被顶出输入器。

### 2.52 中央区真正可压缩 + 流光不再闪（HB-101 / HB-102 复发再修）（2026-12-11）

- HB-101：`SessionPane`、会话头、`composerWrap`、`composer`、操作栏全部 `setMinWidth(0)`，最小宽不再由子树（651）向上传；紧凑阈值 540/560 → **660/690**（高于常规最小宽）；`CENTER_FLOOR` 400 → **552**（实测紧凑最小 545）；`clampPanelWidths` 的 <900 早退改为 <200。1280 / 1200 / 1150 / 1100 / 1000 五档操作栏溢出 0 / 0 / -3 / -3 / -8px。
- HB-102：`FTextShimmer` 监听 `textFillProperty`，运行中一旦被 CSS 冲成纯色就在同一回调里重画渐变；`sync()` 不再重置 `startNanos`，短空档不跳回起点。
- 测试：`WorkbenchNarrowWindowTest.realChipsStayInsideCenter`、`FTextShimmerTest.runningBandSurvivesStyleRecalculation`；全量 105 + 671。
- 真机验收（2026-12-13）：用户人工确认，三档 DPI 下拖分隔条到中央区 552 下限时操作栏仍有余量，长回合流式输出中活动行扫光连续、无闪。

### 2.51 状态栏左右墨迹对齐（2026-12-11）

- 问题：空闲时状态文字被常驻的 12+6 图标槽推到 x=30，右侧按钮文字墨迹约 15，左右观感明显不齐。
- 修法：状态栏右内边距 8 → 5（右侧按钮自带 7px 内边距，5+7 让墨迹落在约 12）；任务指示器空闲时 `visible/managed = false`，收起 18px 占位，文字回到栏左边距 12。进行中图标墨迹 12.8、右侧文字墨迹 13.1，两态一致。
- 回归：`WorkbenchStatusTaskTest.statusTaskIndicatorSpinsOnlyWhileBusy` 改为断言「左侧最外层元素与右侧最后一个按钮文字的墨迹到左右边缘各约 12」，空闲与进行中各量一次；仍盯旋转启停与占位增删。

### 2.50 状态栏后台任务指示：单弧环 + 旋转（2026-12-11）

- 新增 `LucideIcon.Glyph.LOADER_CIRCLE`（Lucide `loader-circle`，单条 3/4 圆弧）。八辐条 `LOADER` 在 24px 状态栏上旋转会糊，单弧在大 / 小尺寸都干净。
- `FStatusBar` 补 `setLeading(Node)` / `leading()`：左侧分组新增可选前导节点，排在状态点之前；状态栏只负责位置，显示与动画由调用方决定。
- 新增 `StatusTaskIndicator`：12×12 环 + `RotateTransition`（1.1s/圈、线性、无限），`setActive()` 切淡入淡出（120ms）与旋转；只在「进行中 + 已挂载 + 可见」时转，离屏 / 隐藏停表。任务状态来自 `updateStatus()` 已算好的 `taskKey`，会话恢复与 Agent 启动走同一分支。
- 槽位常驻：图标透明度 0↔1，不移出布局，任务开始 / 结束不会把状态栏文字左右挤动（回归断言文字 `localToScene` x 不变）。
- 样式：`.fx-status-task-icon` 常态 placeholder 色，`.fx-status-task.active` 升 `-fx-fableui-accent-text`。
- 测试：`WorkbenchStatusTaskTest.statusTaskIndicatorSpinsOnlyWhileBusy`（空闲不转 / 有任务转 / 结束停转 / 文字起点不变）；定向 26 项（含 `LucideIconTest`、`SessionChromeStatusTest`、`WorkbenchGitChromeTest`）全绿。
- 文档：`UI_DESIGN.md` §10.3 补图标与动效说明，并标注与原型 `.statusbar` 的差异。

### 2.49 Logs 抽屉支持文本选择（2026-12-11）

- Logs 抽屉的日志区装上 `FTextSelection`：跨行拖选、`Ctrl+C` / 右键复制、拖到视口外自动滚动；复制结果按视觉行拼接，一行日志就是「时间 级别 [通道] 消息」，可直接贴进 issue。
- 行容器光标改为 I 形；拖选阈值沿用框架的 3px，滚动与 Follow 行为不变。
- `applyLogFilter()` 只对带 `LogEntry` 的节点改可见性：选区高亮层是 `managed=false` 的 `Path`，挂在行容器 0 号位，若被一并设成 managed 会参与 VBox 布局。空态判定改用真实日志行数（原来数子节点，挂上图层后会误判为「过滤无匹配」）。
- 清空、整表重建（打开抽屉）、以及实时流淘汰最老一行时都会先 `selection.clear()` 或直接收掉：选区锚点是字符偏移，前面整行被摘掉会指向别的日志。
- `Workbench` 在构造时把 `KeyBindings.load()` 接进抽屉（与文件页 / diff 页同一路径）；抽屉未建时先存匹配器，`build()` 里补上。
- 新增 `WorkbenchLogsViewTest.dragSelectsLogLines`：两行日志从第一行时间列拖到最后一行消息末尾，断言选中内容含两条消息、从 `10:00:00` 起、且不含工具条文案。

### 2.48 右栏展开时中央区真正压缩、活动行不再闪（2026-12-11，HB-101 / HB-102）

- 输入器新增窄宽紧凑模式：外框宽 < 540 时进入、> 560 退出，芯片去掉下拉箭头、操作栏间距 8→4、隐藏上下文计量环，操作栏最小宽从约 478～520 降到约 384；文字、键位与功能不变。
- 面板预算的中央硬底从写死的 320 改为 `CENTER_FLOOR = 400`（紧凑输入器 384 + 16 余量）；`clampPanelWidths()` 改用「88 + 左右面板 + 400」判断，逐级压到面板最小宽，仍放不下才收起右栏。此前 `Workbench.minWidth(-1)` 因中央 `setMinWidth(0)` 恒为 548，永远看不到真实下限。
- 会话消息列的重建从 `setAll()` 改为 `syncChildren()` 原地同步：只移除多余节点、把位置不对的节点搬到正确下标，已就位的活动行不再经历 `parent = null`，`FTextShimmer` 不会停表重启。
- 新增 `WorkbenchNarrowWindowTest.rightPanelCompressesCenterWithoutOverflow`（1280 / 1100 / 946 三档断言不溢出、中央区 ≥ 396）与 `ConversationActivityTest.activityRowStaysMountedAcrossWindowRebuild`（40 行会话重建期间 parent 变化为 0）。`ConversationHistoryReplayTest` 的两项计数改为先跑一次布局再数，与 HB-097「物化发生在布局里」对齐。
- 全量 `mvn -o test`：**fableui 104 + app 666（合计 770）/ 0 失败 / 0 错误 / 5 跳过**。真窗 100% / 125% / 150% 手感已于 2026-12-13 由用户人工验收通过。

### 2.47 文件页与 diff 页支持文本选择（2026-12-11，`bcd7038`）

- 文件页签与 diff 页签复用会话的 `FTextSelection`：正文可拖选、`Ctrl+C` / 右键复制、拖到视口外自动滚动；行号（以及 diff 的 `+`/`-` 标记、顶部提示条）通过 `IGNORE_CLASS` 排除在选区之外。
- 两个行视图由 `Region` 改为 `Pane`，行容器接管 `FTextSelection`；布局时按行号重排子节点，保证复制文本按视觉顺序拼接。
- 虚拟化与选区：有选区 / 拖选时钉住已物化的行（上限 500），窗口移走不回收，选区起点不会因补行被清掉；选区收掉后恢复纯窗口化。
- 行盒统一 `CENTER_LEFT` 并关闭 `fillHeight`（`TextFlow` 可拉伸，默认填充会让字形贴顶），hover / 增删底色铺满整行时文字垂直居中；选区高亮带按字形墨迹居中（`bandInkAligned()`：再上移半段行距），中文 / emoji 行在紧凑字体下按回退字形的上升补 0.07em、带高补 0.08em。代码正文与行号优先 `JetBrains Mono`（未安装回退 Consolas），修正 Consolas 1.0em 行盒下中英混排中文显高的问题；diff 正文仍是系统字体。
- Workbench 打开文件 / diff 页签时注入 `KeyBindings.load()` 的选区键位。
- 新增 `FilePaneTest` 4 项（跨行复制不含行号、行内垂直居中、中文回退字形留白、滚走后半区保留）与 `DiffPaneTest` 2 项（diff 正文复制不含行号与标记、增删行垂直居中）；100% / 125% / 150% 探针中英文行上下余量约 2px / 1px、中文行 0.7～1.5px（修复前中文贴上沿、下方 3～4px）。`FilePaneTest` / `DiffPaneTest` / `LineNumberColumnTest` / `FTextSelectionTest` 共 41 项全绿。

### 2.46 Logs 打开目录与 Agents Open（2026-12-11，`9e57fe1`）

- Logs 抽屉的打开目录按钮之前只挂了图标、没有动作；现在调用 `FileActions.reveal(AppPaths.logsDirectory())`，图标换成原禁用导出按钮的 `EXTERNAL`，并删除该禁用占位。
- Agents 路径行删除固定的 User file 徽标；`Open` 使用系统默认程序打开 `acp.json`，文件不存在时退回所在目录，只读状态仍降级为 Copy path。
- 新增 `WorkbenchLogsViewTest` / `SettingsAgentsPageTest`；相关设置、Logs 与工作台定向 20 项全绿；100% / 125% / 150% 离屏出图确认布局未变。

### 2.45 恢复长会话时旧 ScrollPaneSkin 仍收到布局事件（HB-098，2026-12-11，`9e57fe1`）

- 恢复会话时视图先以空态 attach，原生皮肤已经创建；历史到达切到长会话皮肤后，旧皮肤仍通过宿主上的弱监听和内部 `viewContent` 收到 bounds / managed 变化，对已置空的 `getSkinnable()` 抛空指针。
- `updateScrollSkin()` 在原生 → 窗口化前先 `scroll.setContent(null)`，让原生皮肤自己解绑并摘掉宿主，再 dispose、重挂、安装 `VirtualSkin`。
- 新增 `ConversationSkinSwapTest`；它与滚动、恢复和会话相关定向测试共 71 项全绿。100% / 125% / 150% 真窗探针按同样切换顺序均 0 个未捕获异常、视口内 9 条消息。

### 2.44 长会话虚拟视口统一管理滚动位置（2026-12-11）

- `ConversationView` 的长会话皮肤在同一次布局确认行高、可见窗口、阅读位置和滑块位置。保留原生短会话布局与框架滚动条外观。
- 定向测试覆盖滚轮、实际滑块事件、跟底、流式停驻、选择和首次历史渲染。100% / 125% / 150% 显示窗口已注入合成事件逐 pulse 验证，物理鼠标手感待人工验收。复现与证据见 `HARD-BUGS.md` HB-097。

### 2.43 会话区滚轮「抖一下 / 弹回原点」的早期修复（HB-097 已替代）

- 现象（用户反馈）：长会话里滚一格、拖滚动条，内容先跳一下再弹回原位；流式输出时滚动条偶尔差几像素贴不到底。
- 根因：行高只能实测（代码块 / 长消息估算误差几百像素，同一行还会二次实测出不同值）。只要**视口上方**
  的行高度变了，下面整体挪位；皮肤按像素保持位置改写 `vvalue`，看见的就是错位后的内容。事后再按
  「行锚点 + 旧分母比例换算」写回 `vvalue`，等于和皮肤的换算互相覆盖，所以 `59d2f7d` 那版加了三道启发式
  守卫仍然跳。
- 修复（`ConversationView` 单个文件，+117 / −154）：
  1. `layoutChildren()` 固定顺序：`reconcileHeights()` → `super.layoutChildren()` → 跟底时
     `setVvalue(getVmax())`。布局前视口上方的高度已经与上一帧一致，皮肤的像素保持换算落在同一处内容上。
  2. `reconcileHeights()` 每趟都 `applyCss + layout + measureMaterialized()`（不实测则模型滞后，
     换出的行按旧估算撑占位块，总高当场缩短、视口被拽走）；只把**视口上方**行的差额吃进上方占位块。
  3. 差额做成持久账 `aboveCompensation`：窗口重建时 `makeGap()` 按模型重算占位块，一次性改写会被
     抹掉——这正是「滚一格抖一下」的最后一环。`rebuildChildren()` 重建后继续扣。
  4. 视口下方差额不处理：不动上方高度、皮肤按像素保持位置画面即不动，且总高与模型保持同构。
  5. 贴底自愈：`vvalue` 监听与 `holder` 高度监听里，跟底且非用户输入时立刻补 `vmax`
     （内容刚变高皮肤会把 `vvalue` 从 1 拉回几个像素，长会话就是永远差一点贴不到底）。
- 删除：锚点族（`anchorIndex/anchorDelta`、`rememberOffset`、`rowTop`、`restoreVvalueAfterLayout`、
  `applyCompensation`、`heightCompensation`、`ANCHOR_DRIFT_TOLERANCE_PX`、`laidOutContentHeight`）、
  已死的 `pendingFirstMeasure` 与 `restoring` 字段。
- 验证：`ConversationScrollAnchoringTest` 3、`ConversationWindowingTest` 9、`ConversationActivityTest` 21、
  `WheelScrollPagingTest` 2、`WheelScrollSmoothnessTest` 2、`ConversationScrollHeightTest` 3 共 40 项全绿；
  全量 `mvn -o -pl app -am test`：**fableui 104 + app 651（合计 755 项）/ 0 失败 / 0 错误 / 5 跳过**。
  顺带修好 `ScrollTraceTest`（日志行改回 `layout after …`，它自 `59d2f7d` 起就因日志改名而失败）。
- 详见 `docs/HARD-BUGS.md` HB-096。真机（125% / 150%）连续上翻、拖滚动条手感仍需验收。

### 2.42 豆包权限 chip 选中后消失、选择记不住：增量 config 更新清掉旧版 modes（2026-12-10）

- 现象（用户反馈）：切到 `doubao` 后，权限 chip 选完一档就自己消失，权限也不生效（下次仍按默认档要审批）。
- 根因：豆包的权限档**只在 `session/new` 的旧版 `modes` 里声明一次**，`configOptions` 里只有
  `_permissions` / `model` / `effort`（`_permissions` 没有 `category`，id 也不是 `mode`）。
  `AcpModeState.parse(options, null)` 对这类报文只能返回空；而 `config_option_update` 在
  **每次改模型 / 思考强度 / 权限** 后都会重发，`AcpSessionService.onUpdate` 随即
  `applyConfigOptions(options, null)` 把「空列表」当成 Agent 撤回声明 → 权限 chip 立刻隐藏，
  `rememberSelection` 记下 `mode=""`，恢复会话时也补不回来。真机日志证据：
  `config_option_update` 后紧跟 `session_selection_saved … mode=`（11:02:05 模型切换）；11:14:52 发
  `session/set_mode` 后只有 2 条通知，没有对应的 `session_selection_saved`。
- 探针实测（`node run.cjs --acp`）：`session/new` → `modes`（default/auto/bypass_permissions/plan）+
  `_permissions`(ask_always)；`session/set_mode auto` → `current_mode_update:auto` →
  `config_option_update`（`_permissions=ask_risky`，**仍不带 modes**）；`set_mode` 的响应只有 `{}`。
- 修复：
  1. `AcpSessionService.keepDeclaredModes`：增量更新（`config_option_update` 与模型 / 思考强度 / 模式的
     切换响应）里解析不出模式时，保留已有列表——但只限当前列表来自旧版 `modes`（`configId` 为空）；
     声明放在 `configOptions`（`category=mode`）的 Agent 发空列表仍照旧清空，原有测试
     `configModeUpdatesReplaceDeclaredChoices` 不变。
  2. `applyConfigOptions` 增加 `keepModes` 参数（`session/new` / `session/load` 传 false）。
  3. 新增 `restoreLegacyMode`：旧版档的恢复补写走 `session/set_mode`，并且必须在
     `applyConfigOptions` **之后**——加载结果回带的默认档会覆盖更早的切换通知。`runRestore` 与
     `ensureStarted` 的恢复分支各调用一次。
- 验证：`AcpSessionServiceTest` 34 项（新增 `legacyModeListSurvivesConfigOnlyUpdates` /
  `restoresLegacyModeFromSessionSelection`）+ `AcpModeStateTest` 6 项全绿；新增用例第一次即通过，
  关掉 `keepDeclaredModes` 时前者失败（列表被清空）。
- 详见 `docs/HARD-BUGS.md` HB-095。

### 2.41 豆包 ACP 第二轮中文提示词必现 Parse error：PowerShell runner 重编码 stdin（2026-12-10）

- 现象（用户反馈）：升级豆包 CLI 到 2.40.2 后，切到 `doubao --acp`，第一轮 `hi~` 正常；第二轮
  `先熟悉项目` 立即失败（截图：`Prompt request failed. code=-32700 session/prompt failed: Parse error`），
  之后 `time?` 也失败。日志里 `request_sent … session/prompt` 后 **2–5ms** 就收到
  `{"jsonrpc":"2.0","id":null,"error":{"code":-32700,"message":"Parse error"}}`，该轮没有任何
  `session/update`；修复前 `message_unrecognized` 还会把它当垃圾丢掉，界面永久停在运行中。
- 排查（关键证据）：
  1. 豆包自身 TEA 日志没有对应的 `acp_message_server` 事件，说明 prompt 根本没进业务层。
  2. 直连 `doubao.exe --acp` 与 `pwsh -File doubao.ps1 --acp` 的 Node 探针都能连续多轮成功，
     只有走 FableCode 的真实启动链（Java + 配置的 `commandRunner`）才复现；把 runner 换成空串
     （cmd.exe）后中文也正常 → 差异在 PowerShell 包装层。
  3. 用假 agent（仿 npm cmd/ps1 壳 + Node 回声）抓到转发后的原始字节：UTF-8 `先熟悉项目`
     （`e5 85 88 e7 86 9f …`）被按 GBK 解码再编码成 `e9 8d 8f e5 a0 a2 … 3f`，末尾的 `?`
     吃掉了 JSON 字符串的收尾引号，`JSON.parse` 报 `Bad control character in string literal`。
  4. 启动链：`doubao` → `doubao.cmd`，最后一行是 `… & "%_prog%" "…\run.cjs" %*`。`_prog` 在
     `SET "_prog=…"` 里，`unwrapBatchTarget` 只认行首 exe，拆不出来就落到
     `pwsh -NoProfile -File doubao.ps1`；`doubao.ps1` 的 `$input | & node …` 按系统 ANSI
     代码页（简中 GBK）解码标准输入 —— 非 ASCII 提示词必然被破坏。
- 修复：
  1. `PlatformCommandResolver`：新增 npm 变量形态拆壳——解析 `SET "_prog=…"`（本地 `node.exe`
     不存在时回退 PATH 上的 `node`）与 `"%_prog%" "…run.cjs"`，直接起 `node.exe run.cjs …`，
     不再经过 PowerShell / cmd.exe。
  2. `AcpProcessManager`：`process_started` 日志补 `resolved=[…]`，实际启动命令一眼可见。
  3. 保留客户端兜底：`AcpConnection` 收到 `id:null` 的 `error` 时记
     `protocol_error_response code=… pending=…` 并让待处理请求以该错误码失败（不再永久等待）；
     `AcpConnection.write` 把报文 + 换行合成单个 `byte[]` 一次写出；
     `AcpClient.awaitResult` 保留协议错误码；`AcpSessionService` 仅在「`-32700` 且本轮尚无
     `session/update`」时等 200ms 重发一次。
- 验证：`PlatformCommandResolverTest` 10 项（新增 `unwrapsNpmNodeShimToNodeAndScript` /
  `unwrapsNpmNodeShimWhenNodeComesFromPath`）、`AcpConnectionTest` 7 项、`AcpSessionServiceTest` 32 项
  等定向 78 项全绿。真机：`resolve("doubao", ["--acp"], pwsh)` →
  `[D:\nodejs\node.exe, …\run.cjs, --acp]`；同一连接 `hi~` / `先熟悉项目` / `time?` 三轮全部成功
  （修复前中文第二轮 3/3 失败）。
- 未覆盖：其它非 npm 形态、拆不开的 `.cmd` 壳仍会走配置的 PowerShell；届时同样存在 stdin 编码风险。
- 详见 `docs/HARD-BUGS.md` HB-094。

### 2.40 滚动空白的根因：手势冻结高度 + 占位块高度不同步（2026-12-09）

- 证据（用户两次复现的 `scroll-trace.log`，500 行会话）：
  1. `layout after following=true v=1 content=752 viewport=752 model=99,766` —— 刚打开的那一帧消息列
     只有视口高度；`freeze 752` 把它钉死，整段历史被压成 752px，`vvalue × scrollable` 的滚动范围
     错到天外，视口落在占位块上（`BLANK … gaps=0..511`）。
  2. 只修冻结后仍空白：`content=82,777 model=82,543`、`anchor=518` 出现 223 次——占位块是建的时候
     算好的一次性高度，行高实测让模型变高 / 变矮后没有同步，VBox 比子节点高出一块空带（或把行
     拉伸），锚点的行定位按实际几何找不到落点就退到「最后一行」，每帧把视口拽向底部。
- 修复：
  1. **删除内容高度冻结**（`freezeContentHeight` / `release…` / 定时器全部移除）：该机制三次引发回归，
     代价已大于收益；内容高度始终跟随模型，位置由行锚点负责。
  2. 新增 `syncGapHeights()`：`measureMaterialized()` 标记 `modelDirty`，`afterLayout` 按最新模型重算
     所有占位块高度（只改高度、不重建节点），保证「内容总高 = 模型高度」。
  3. `ConversationScrollFreezeTest` 重写为 `ConversationScrollHeightTest`：断言上滚不再钉高度、
     流式内容与活动行落在消息列内、换内容后高度不超过模型。
- 验证：全量 `mvn -o -pl app -am test`：**fableui 104 + app 640（合计 744 项）/ 0 失败 / 0 错误 / 5 跳过**；
  新增 `ConversationWindowingTest.measuredRowsKeepGapHeightsInSync`（30 步滚轮下翻，每步断言内容总高
  不超过模型；关掉 `syncGapHeights` 时第一步就失败：24,320 vs 23,708）。

### 2.39 滚动空白兜底 + 滚动诊断开关（2026-12-09）

- 现象（用户二次反馈）：会话滚动过程中仍会出现整片空白；同时按 §2.38 记录创建的 `~/.fablecode/scroll-trace.on`
  没有产生日志——文件开关在重构里丢了，代码只认 `-Dfablecode.scroll.debug` 系统属性。
- 修复：
  1. 恢复文件开关：`~/.fablecode/scroll-trace.on` 存在即把轨迹追加到同目录 `scroll-trace.log`
     （每次调用重新判断，删文件即停；可用 `-Dfablecode.scroll.trace.dir` 改目录）。日志含每帧
     `v / content / viewport / model / offset / window / materialized`，空白时另记 `BLANK` 与 `BLANK repaired`。
  2. 新增按**场景坐标**的空白兜底：`viewportShowsNoRow()` 用 `.viewport` 在场景里的矩形判断视口是否只剩占位块；
     `repairBlankViewport()` 在 `afterLayout` 把视口实际压到的占位块行补进窗口（与模型窗口取并集），
     一帧内消灭空白；内容重排后 `vvalue` 与内容高度恢复一致，不会被模型窗口再拉回去。
  3. `computeWindow()` 增加 `coverViewport()`：把视口下的占位块行并进窗口，作为第一道保险。
  4. 测试进程默认不写用户目录（surefire 下关闭文件轨迹，`-Dfablecode.scroll.trace.test=true` 才写）；
     新增 `ScrollTraceTest` 自检「开关文件 → 写出含布局轨迹的日志」。
- 验证：全量 `mvn -o -pl app -am test`：**fableui 104 + app 638（合计 742 项）/ 0 失败 / 0 错误 / 5 跳过**；
  新增 `ConversationWindowingTest.wheelScrollKeepsViewportFilled`（40 步滚轮下翻逐步断言视口无占位块）。
- 未覆盖：真机长时间滚动与流式增长叠加的复现仍需按日志复核（开关已可用）。

### 2.38 拖动滚动条 / 首次打开空白：窗口化改按实际几何（2026-12-09）

- 现象：长会话里拖动滚动条翻页，视口整屏落在占位块上、看不到内容；刚打开会话内容显示不全，滚一下滚轮才恢复。
  行高估算与实测差距大的会话（长段落、代码块）稳定复现。
- 根因（三套坐标互相差十几像素）：
  1. `computeWindow()` 用 content bounds 算偏移、却用模型累加高度挑行；
  2. `rowTop()` 在锚点行未被物化时从 0 累加，漏掉 24px 上内边距（锚点行被窗口重建回收后挪 13~18px）；
  3. `ScrollPaneSkin` 在内容变高后用「上一轮的可滚动高度」把 `vvalue` 换算成像素再改写一次，布局中提前写入会被二次换算；
     旧 `settleWindowGeometry()` 又在皮肤布局前 resize 内容，让"旧高度"进一步失真。
- 修复：
  1. `makeGap()` 用 `userData` 记录覆盖的行区间；新增 `rowTop(index)` / `rowIndexAt(offset)` 按 `thread` 实际子节点几何定位
     （行节点读 `boundsInParent`，占位块内部按模型高度累加，与块高同构）；未布局时退回纯模型坐标。
  2. `rememberOffset()` 改用 `rowIndexAt` 取锚点；`applyAnchorOffset(basisScrollable)` 以「本次布局开始前的可滚动高度」为分母写
     `vvalue`，让皮肤的换算正好落到目标像素。
  3. 锚点行位置变化 ≤24px 时不写 `vvalue`（行高实测的正常误差不动调用方位置），没写就回落到 `restoreVvalueAfterLayout` 的比例保位。
  4. 删除 `settleWindowGeometry()`；锚点所需的行几何改在布局内单独 `thread.layout()` 获取（只排位置、不 resize）。
  5. `onScroll` 用「内容高度刚变 + 新旧像素差 ≤24px」识别皮肤的比例换算（替换 200ms 时间窗与 `lastPixelOffsetPx`/`keepsContentGrowOffset()`）；
     回到跟底时清空锚点。
- 验证：全量 `mvn -o -pl app -am test`：**fableui 104 + app 636（合计 740 项）/ 0 失败 / 0 错误 / 5 跳过**（连跑两次一致）；
  `ConversationWindowingTest` 7（含 `scrollbarJumpKeepsViewportFilled` / `initialOpenShowsContent`）、`ConversationActivityTest` 21 全绿。
- 未覆盖：真机拖滚动条 / 首次打开的手感、125% · 150% 缩放与高 DPI 行高差异。

### 2.37 内容增长保护误吞用户滚动（2026-12-09）

- 现象（`eb76fee` 引入）：全量测试 `ConversationActivityTest` 5 项、`ConversationWindowingTest` 2 项报错；
  测试 / 滚动条直接 `setVvalue(...)` 被当成皮肤修正吞掉，`following` 仍为 true，下一次布局又把视口贴回底部，
  窗口化与拖选的测试前提被破坏。
- 根因：`contentGrowNanos` 保护只看「距内容变高是否 <200ms」，没有确认这次 `vvalue` 变化是否真的保持了旧像素位置；
  内容刚加载（旧偏移为 0）时，任何 `setVvalue(0)` 都会被误判。
- 修复：
  1. 新增 `lastPixelOffsetPx`：每次布局结束 / `vvalue` 变化后记录真实像素偏移（`vvalue × scrollable`）；
  2. `keepsContentGrowOffset()` 用当前 `pixelOffset()` 与该值比较（容差 4px），只有像素位置没变才认定为皮肤比例修正；
  3. `ConversationWindowingTest.longHistoryAtTop` 先发一次滚轮上翻再 `setVvalue(0)`，让夹具明确走用户滚动路径
     （直接设 0 与「内容从不溢出变溢出」时皮肤的修正无法区分）；
  4. `activityUpdateDoesNotPullReaderToBottom` 改为断言像素偏移不变——内容高度变化时 `vvalue` 比例本就会变。
- 验证：全量 `mvn -o -pl app -am test`：**fableui 104 + app 634（合计 738 项）/ 0 失败 / 0 错误 / 5 跳过**；
  `ConversationActivityTest` 21、`ConversationWindowingTest` 5、`ConversationScrollFreezeTest` 2、
  `WheelScrollSmoothnessTest` 2、`WheelScrollPagingTest` 1 全绿。
- 未覆盖：真机滚轮 / 触控板连续滚动时恰好遇到内容增长的组合；125% / 150%。

### 2.36 修复「手势期间冻结内容高度」引入的回归（2026-12-09）

- 现象（上一版 2.35 引入）：会话仍在继续，但新内容不出现、底部贴死、Agent 状态行不显示；
  进行中的会话底部出现空白；切换会话后旧会话的高度还残留。
- 根因：`freezeContentHeight()` 把 `thread` 的 min/pref/max 钉死，而解冻只在 `afterLayout` 里做；
  用户上滚后 Agent 立刻停止输出时场景没有下一帧，冻结永远不解除，新消息与活动行都落在滚动范围之外。
- 修复：
  1. 新增 `PauseTransition` 停止计时器，滚轮停止 300ms 后主动解冻（不依赖布局脉冲）；
  2. `afterLayout` 也补一次解冻，定时器与脉冲谁先到都行；
  3. `setItems` / 空态 / 自定义内容 / 恢复历史时显式 `releaseContentHeightFreeze()`，不把旧高度带到新会话；
  4. 解冻时 `maxHeight` 恢复为 `USE_PREF_SIZE`（不是 `USE_COMPUTED_SIZE`），避免消息列被拉满视口；
  5. 内容刚变高 200ms 内，皮肤的比例修正不再被当成「用户离开底部」，跟底不会被打断。
- 验证：新增 `ConversationScrollFreezeTest`（2 项：无后续脉冲也能解冻且活动行在消息列内；替换内容清空冻结）；
  `WheelScrollSmoothnessTest` / `WheelScrollPagingTest` / `ConversationActivityTest` / `ConversationWindowingTest` /
  `ConversationHistoryReplayTest` / `StreamingIncrementalRenderTest` / `FTextSelectionTest` 全绿。
- 未覆盖：真机长会话连续上滚后立刻让 Agent 继续输出的组合；125%/150% 缩放。

### 2.35 滚轮上翻偶发弹跳（2026-12-08）

- 现象：长会话滚轮上翻，偶尔整段内容跳一下（几十到几百像素），随即回位。
- 根因（最终确认，按排查顺序）：
  1. 未物化行的估算高度与实测差距大（长消息估 612 实测 215；代码块按普通行估又低一半），
     物化瞬间内容总高突变，`ScrollPaneSkin` 按比例改写 `vvalue`；
  2. 我们的锚点补偿用「模型累加高度」算目标，而实际布局按节点真实高度排，两个坐标系不一致；
  3. `holder.resize` 里还有一处旧的 `setVvalue(keep)`，与锚点补偿在同一帧互相覆盖。
- 修复（按此顺序落地）：
  1. `estimateHeight` 按实测校准：普通行 7.5px/行、代码围栏内 18.5px/行；
  2. 重建窗口后真布局一次 `thread`（只排子树、不碰 ScrollPane），用实测高度回写模型；
  3. 锚点位置改取节点实际 `boundsInParent`（`rowTop`），与皮肤看到的几何一致；
  4. 只保留一处 `vvalue` 写入：`scroll.layoutChildren()` 内 `super` 之后按锚点落位；
  5. 滚动手势期间把 `thread` 的 min/pref/max 高度冻结在当前值，`ScrollPane` 没有「内容变高」可依据；
     手势结束（250ms 无滚轮）解冻、重新量一次并对齐。
- 验证：`WheelScrollSmoothnessTest`（纯文本 + 代码块，逐格视觉偏离 ≤20px）；实机日志按
  「视觉位置 = 锚点行实际位置 − 视口偏移」统计：同一锚点相邻帧跳变 >120px 仅 1 次（连续两格滚轮），
  其余稳定；用户确认手感正常。`ConversationActivityTest` / `ConversationWindowingTest` /
  `ConversationHistoryReplayTest` / `StreamingIncrementalRenderTest` / `FTextSelectionTest` 全绿。
- 教训：不要用 `vvalue` 反算像素偏差当指标——内容总高在两步之间会变，会得到假偏差（曾据此误判两次）。
- 未覆盖：图片等高度不可预估的行；125% / 150% 缩放。

### 2.34 标题栏系统按钮被撑出窗口（2026-12-08）

- 现象：窗口拖窄后右上角三枚按钮永久消失，拉宽才回来；会话区右上「Details」也被窗口右缘切掉。
- 取证：场景 944px（最小窗口 960 减边框）+ 右栏展开时，`workbench.minWidth(-1)` = 1026，
  根节点按最小宽布局，标题栏被撑到 1026，关闭按钮落在 1026~1027（窗口只有 944），再次布局也不恢复；
  通用复现：`BorderPane` 中心区 `minWidth=1200` 时标题栏同样变 1200（标题栏自身 `minWidth` 只有 30）。
- 根因：窗口最小宽度（960）与工作台布局最小宽度（右栏展开 ≈1026）没有联动；
  `clampPanelWidths()` 用 `root.getWidth()` 做预算，溢出时该值已是 1026，永远算不出「超了」，
  于是面板不收缩、状态一直保持。
- 修复：预算改用场景宽度并监听 `scene.widthProperty()`；仍放不下时按 `minWidth(-1)` 把右栏、左栏依次压到
  最小宽（最后才折叠右栏）；`center.setMinWidth(0)` 让会话区可被压窄（944px 下右栏保留 280px）；
  `FxWindow` 把 `titleBar.maxWidth` 绑到场景宽度兜底（中心区 1400px 时标题栏仍为 960）。
- 验证：新增 `WorkbenchNarrowWindowTest`；`Workbench*Test`、`WorkspacePanelTest`、
  `FTitleBarCenterContentTest` 全绿。
- 未覆盖：真机连续拖拽与 125%/150%、多显示器 DPI 切换走查。

### 2.33 会话滚轮翻页被布局还原吞掉（2026-12-08）

- 现象：长历史会话里连续上翻十几格，视口只挪动不到一格，表现为「有时候翻页没反应」。
- 取证：离屏探针（300 条消息、视口 478px）逐格发 `ScrollEvent` 并跑「布局 + 布局后回调」；
  HEAD 上 15 格上滚合计只移动 **463px**（约一格），修后 **2250px**，逐格视觉位移稳定 53px。
- 根因：皮肤在每次布局末尾按内容总高改写 `vvalue`（窗口物化 / 行高实测都会改高度），
  随后 `layoutChildren` 的「重建后恢复 vvalue」把用户刚滚出来的位置还原回旧值；
  另外皮肤把 `vvalue` 夹到底部时，`onScroll` 会把它当成「用户回到底部」重新贴底。
- 修复：
  1. 滚轮 / 触控板加事件过滤器，记下时间戳与方向（`userScrollNanos` / `wheelUpNanos`）；
  2. 复刻 HEAD 的比例还原之外，在 `afterLayout`（Scene post-layout 回调）按「行索引 + 行内偏移」
     校正一次位置，仅限刚发生滚轮的那一帧，避免程序化跳转被拉走；
  3. `onScroll` / `updateJump` 的「贴底即恢复跟底」在刚上翻的时间窗内不生效，
     下翻或点「回到最新」立即恢复。
- 验证：新增 `WheelScrollPagingTest`（每格后不得重新贴底、不得连续两格无位移、15 格净位移 > 600px、
  下滚回底恢复跟底）；`ConversationActivityTest` 21 项、`ConversationWindowingTest` 5 项全绿；
  整个 `app` 模块 629 项仅剩 2 项与本次无关的剪贴板用例失败（HEAD 上同样失败）。
- 未覆盖：真机长历史的手感（滚轮 / 触控板 / 拖动滚动条）；行高估计误差较大时仍有零散格位移偏大。

### 2.32 doubao --acp 权限列表为空（模式解析回退，2026-12-08）

- 现象：接 `doubao --acp` 后输入框下方的模式 / 权限芯片是空的。
- 取证：直接起 `doubao.cmd --acp` 走 JSON-RPC，`session/new` 同时返回 `modes`
  （default / auto / bypass_permissions / plan）与 `configOptions`（`_permissions` / `model` /
  `effort`，其中权限项没有 `category`）；`session/set_mode` 可用（返回 `{}`）。
- 根因：`AcpModeState.parse` 只要看到 `configOptions` 就只认 `category=mode` 或 `id=mode` 的
  select，找不到直接返回空，不回退旧版 `modes`。
- 修复：`configOptions` 里没有 mode 选项时回退解析 `modes.availableModes` + `currentModeId`，
  切换走 `session/set_mode`；仍然不从 `_permissions` 这类无 `category` 的选项猜模式，
  `configOptions` 里确有 mode 时依旧以它为准。
- 验证：`AcpModeStateTest` 6 项（含 doubao 真实 payload）、`AcpSessionServiceTest` 30、
  `SessionModePickerTest` 2，合计 38 项全绿。
- 未覆盖：真机 UI 走查（芯片显示与切换）；其他 Agent 是否存在同类混合形态。

### 2.31 目录列举按 mtime 缓存（2026-12-08）

- 目标：5 秒周期刷新会为每个已加载目录调一次 `listDirectory`，内容没变也要遍历一遍；批量回填之后，剩下的开销就是这些系统调用。
- 改动：`WorkspaceService.listDirectory` 先读目录 mtime，命中 `DirectoryListingCache`（新增，键为绝对路径 + mtime）直接返回；未命中再遍历并把结果连同 mtime 存进去。mtime 落在最近 **2 秒**内的目录不信任缓存（FAT / 网络盘 mtime 粒度可能到 2 秒），每次重新列举；切换项目根时清空缓存，避免旧仓库条目常驻。
- 边界：缓存只作用于「目录列举」，文件内容读取、Git 状态、`scan` / `scanShallow` 都不受影响；目录 mtime 在子文件**内容**变化时不更新，但列举只关心名字，因此不受影响。
- 验证：新增 `WorkspaceDirectoryCacheTest` 5 项（命中、mtime 未变返回缓存、mtime 变化重新列举、刚改过的目录不吃缓存、切根清空），连同 `WorkspaceServiceTest` 10 项 = 15 项全绿。
- 未覆盖：真机 50+ 目录 5 秒刷新的手感与命中率；网络盘 / FAT 设备未实测；缓存条目数没有上限（目录极多时内存线增长）。

### 2.30 修复拖选滚动抖动与跨页选区丢失（2026-12-08）

- 现象：`fa9a312` 之后，首次打开会话（停在底部）拖选时消息区域抖动；向上跨页拖选时部分内容选不中；松手后选区有时立刻消失、页面继续自己往下滚，表现为“会话翻页不正常、鼠标选区也不正常”。
- 根因：最终定位到 `ConversationView.contiguousBlock` 用 `BitSet.get(start, end + 1)` 生成钉住块，`BitSet.get(from, to)` 实际返回**把 `from` 平移到 0 的相对副本**（实测 `seed=65 start=59 end=79` 得 `{0..20}`），钉住块恒为 `{0..长度-1}`。底部拖选把旧窗口顶行并进当前窗口 → 抖动；向上跨页时钉住块错乱 → 选区清空/截断。
- 修复：钉住改为「选区存在期间物化行并集、只增不减」（>200 行退回窗口内可选）；`rebuildChildren` 只在目标窗口回收已物化行时清选区；松手后钉住继续有效；`FTextSelection` 场景级 release 兜底。
- 验证：`ConversationWindowingTest#dragSelectionAtBottomKeepsWindowAnchored` 与 `#dragSelectionUpwardsKeepsSelectionContiguous` 新增；定向 65 项全绿；真窗口探针确认抖动消失、向上选区连续。
- 未覆盖：真机长历史 / 125% / 150% 手感；窗口失焦时在应用外松开是否仍能收到 release；拖选 + 滚轮跳页留空洞。

### 2.29 文件树周期刷新合并回填（2026-12-08）

- 目标：GPT 审查报告剩余的低优先项——定时工作区刷新会为每个已加载目录逐个回填，目录内容没变
  也会在 FX 线程重复扁平化可见行。
- 改动：`FFileTree` 新增 `setChildren(Map<String, List<DirEntry>>)`，多个目录一次替换、只刷新一次；
  `setChildren(String, ...)` 与批量入口共用 `replaceChildren`，扫描结果与当前子项同名 / 同类型 /
  同顺序时直接跳过，不重建节点也不 `refresh()`。`Workbench.applyLoadedChildren` 改走批量入口。
- 验证：新增 `FFileTreeLazyTest#unchangedChildrenSkipRefresh`（内容一致时刷新计数为 0）与
  `#multipleDirectoriesRefreshOnce`（两个目录一起回填只刷新 1 次）；`FFileTreeLazyTest` 7 +
  `FFileTreeBatchTest` 1 + `FFileTreeInteractionTest` 3 + `WorkspacePanelTest` 4 +
  `WorkspaceRefreshGateTest` 4 = 19 项全绿。
- 未覆盖：真机展开 50+ 目录时 5 秒周期刷新的手感；后台目录扫描的 IO 次数未改（仍是每 5 秒
  重扫已加载目录，只是内容未变时不再重建行）；本轮未复跑全量。

### 2.28 拖选自动滚动（2026-12-08）

- 目标：按住鼠标拖选文字时，指针移出消息列视口即可继续滚动并扩展选区，不用松开再拖。
- 框架层：`FTextSelection` 新增 `autoScroll(ScrollPane)` 与 `isDragging()`；拖动期间用 `AnimationTimer` 每帧按越界距离推进 `vvalue`（48px 内从 180 px/s 线性升到 1200 px/s，单帧步长上限 50ms）。滚动后把终点跟到指针横向位置下最近的可见文字；指针回到视口内、松开或选区清除时立即停表，鼠标停住不动也能持续滚动。
- 窗口化配合：`ConversationView` 在拖选期间把已物化行一起钉住（`pinSelectionRows`），滚动补进来的行连续扩展窗口；`rebuildChildren` 只在确实回收已物化行时才清选区。起点以文本节点为锚点重算全局偏移（`remapAnchor`），向上补行时选区不漂移。
- 降级：钉住只跟踪视口那一块连续的行；行数超过 `MAX_SELECTION_PINNED_ROWS = 200`，或这一块出现未物化空洞（滚轮 + 拖动同时导致窗口跳变）时不再钉住，退回「窗口内可选」并清空选区，避免把整段历史拉回场景。固定物化的实时尾部 / 待处理行远在下方时不算空洞。
- 测试：新增 fableui `FTextSelectionAutoScrollTest` 5 项（越界符号 / 速度封顶、视口内不滚、越界滚动并扩展选区、上方插入行后起点不漂移）；`ConversationWindowingTest` 新增 1 项验证拖选滚动时起点行不被回收。定向 69 项全绿。
- 未覆盖：真机手感与 125% / 150%（滚轮 + 拖动同时进行的跳变降级只能人工试）。
- 状态：已随 `fa9a312` 提交（2026-12-08，已同步 `origin/master`）。

### 2.27 流式 Markdown 增量解析（2026-12-08）

- 目标：GPT 审查报告的 P1——每个 chunk 都 `MarkdownParser.parse(全文)`，成本随消息长度线性增长。改为保存解析游标与已完成块，只重解析仍未收口的尾部。
- 切割：新增 `MarkdownStreamParser`，按行累积文本；在「空行之后的下一行」切出稳定前缀。切点还必须满足：不在围栏代码块内、最后一个非空行不含 `|`（否则后文若全是管道行，这段可能重新识别成表格或被 `pendingTable` 吞掉，已切出的块不能再被改写）。
- 状态：空行**不会**清空列表缩进栈，所以切点保存当时的缩进栈，尾部解析原样恢复；段落 / 标题 / 围栏 / 表格仍按原规则清栈。`MarkdownParser` 拆出 `parseLines(lines, from, to, streaming, initialIndents)`，表格识别、围栏读取、表格候选扫描全部限制在区间内；`parse` 只是对整篇调用这个方法。
- 接入：`ConversationView` 持有 `MarkdownStreamParser`；`appendStreamingChunk` 追加后交给 `MarkdownRenderer.renderIncremental(..., parser, ...)`，`endStreaming` 用 `streaming=false` 定稿，`resetStreaming` / `endStreaming` 复位。字符串版 `renderIncremental` 保留给测试（历史回放走整篇 `render`），节点对账逻辑两版共用。
- 等价性：新增 `MarkdownStreamParserTest` 5 项——语料按单字符与 1–13 字符逐片喂入，**每一步**都与全文解析逐块比较；另有固定种子的随机行序列（120 轮）、前缀块对象复用、跨空行嵌套列表层级断言。定稿结果同样与全文 `streaming=false` 一致。
- 实测（`target/smoke/MarkdownIncrementalPerf`，纯解析，不含建节点）：6401 行 / 90 KB、24 字符分片，全文重解析 1821ms → 增量 31.5ms（约 58×）；4 字符分片 16137ms → 246ms（约 66×）；16001 行 / 226 KB、16 字符分片 27046ms → 436ms（约 62×）。
- 未覆盖：真机长回复流式观感（节点更新路径未变，`StreamingIncrementalRenderTest` 6 项通过）。单个超长段落或未闭合围栏仍作为尾部逐片重解析，这是「尾块」语义的固有成本；有空白结构时会持续切走已完成部分。

### 2.26 无选区流式刷新不再扫描文本树（2026-12-08）

- 背景：GPT 审查报告的 P1 指出 `appendStreamingChunk()` 每片都 `selection.refresh()`，无选区时也 `collectRuns()` 全树遍历并逐个计算文字包围盒；窗口化后扫描范围已缩到一个窗口，但每片仍有固定浪费。
- 改动：`FTextSelection.refresh()` 无选区时直接返回；TEXT 光标改为文本节点创建时设置（`FMessageBody` 段落 / 标题 / 列表正文 / 行内 `Text`，`FMessageTable.Cell` 原本已设），结构变化仍由 `thread` 子节点监听补收，按下 / 拖选时 `hit()` 按需 `collectRuns()`。
- 验证：新增 `refreshWithoutSelectionDoesNotScanTextTree`——用重写 `localToScene(Bounds)` 的 `TextFlow` 计数，断言无选区 `refresh()` 为 0、有选区 `refresh()` > 0，且拖选 / 复制仍正常；定向 `FTextSelectionTest` 23 + `StreamingIncrementalRenderTest` 6 + `ConversationWindowingTest` 2 = 31 项全绿。
- 未覆盖：真机流式更新时选区的跟随手感；第三方新增的文本节点若没自设光标，会退回 `thread` 的 TEXT 继承光标（观感一致，但显式 cursor 属性为空）。
- 文件：`fableui/src/main/java/com/fableui/ui/components/FTextSelection.java`、`app/src/main/java/com/fablecode/ui/components/FMessageBody.java`、`app/src/test/java/com/fablecode/ui/components/FTextSelectionTest.java`。

### 2.25 会话消息列窗口化（2026-12-07）

- 目标：把长会话滚动帧耗时压成与历史条数无关的常数（§2.24 的线性增长是唯一剩余根因）。
- 结构：`thread` 仍是 `VBox`，新增 `Row` 模型列表（条目 + 节点 + 实测 / 估算高度 + pinned 标记）；只物化「视口可见行 + 上下各 6 行（`WINDOW_OVERSCAN_ROWS`）+ 实时尾部行」，窗口外由上下 / 中间占位 `Region` 撑高。少于 `VIRTUALIZE_MIN_ROWS = 24` 行、空态与 `setContent` 自定义节点不窗口化，全部物化，保留原有 `thread.getChildren()` 精确断言。
- 高度：行首次进入视口时按 `layoutBounds` 实测并缓存；未测过的先用 `estimateHeight`（按 Markdown 行数 / 工具数 / 附件数估）。窗口变化后先保住用户 `vvalue`，再由 post-layout 对账（`reconcileHeights`）按锚点行顶部像素差补偿滚动位置，避免测量校正导致跳动。
- 实时尾部固定物化：流式消息、工具段、未决 `ApprovalRequest` / `QuestionRequest` 永远有节点（按节点身份 + 条目类型双重判定），窗口外也能原位更新、审批 / 提问跳转不落空；节点被回收时从 `toolGroups` 移除映射，重新物化时按模型重建。
- 选区降级：窗口重建会移除窗口外节点，`FTextSelection` 的锚点是全局文本偏移，重建前主动 `selection.clear()`；跨消息选区因此降级为「窗口内可选」（任务开始时已确认的折中）。
- 历史回放：渐进渲染从「逐批建全部节点」改为「只装模型 + 物化当前窗口」，`setItemsProgressive` 期间不再创建节点；收尾时一次性恢复布局、置底并补物化末尾。
- 验证：`ConversationHistoryReplayTest` 按新契约改写（40 / 60 条不再全量物化，新增 200 条滚动窗口上界），新增 `ConversationWindowingTest` 2 项（视口外审批 / 流式尾部仍挂载、原位替换与跟底后仍只物化一个窗口）；全量 `app` 651 项 + `fableui` 102 项，0 失败 / 0 错误。
- 实测（`target/smoke/ScrollPerf`，1100×760，125% DPI，每条 16 行 Markdown，真实滚动 150 帧）：300 条 avg 4.48ms / p90 6.74 / p99 16.04；600 条 4.58 / 7.11 / 18.03；2000 条 4.53 / 6.30 / 15.83；5000 条 4.51 / 6.71 / 16.06；`over33 = 0`。场景内常驻节点约 820、`thread` 子节点约 10，与历史长度无关（改造前 300 条约 43ms、600 条约 54ms，且随条数线性增长）。150% 缩放同一份 600 条为 4.52 / 6.93 / 15.01。
- 未覆盖：真机 125% / 150% 的滚轮 / 拖动滚动条手感（离屏探针是真窗口但由 `AnimationTimer` 推进 `vvalue`）；跨消息选区的降级观感；首次跨段跳转（如从头拖到中段）有一次约 30–40ms 的脉冲用于批量建窗。
- 文件：`app/src/main/java/com/fablecode/ui/conversation/ConversationView.java`、`app/src/test/java/com/fablecode/ui/conversation/ConversationHistoryReplayTest.java`、新增 `ConversationWindowingTest`。

### 2.24 移除会话滚动按节点缓存（2026-12-05）

- 结论：长会话滚动的成本由**场景图节点总数**决定，不是「文字没缓存」。会话列是普通 `VBox`，历史全部常驻；滚动时整窗变脏，Prism 对整棵子树关掉预裁剪（`NGNode.doRender` 的 `setHasPreCullingBits(false)`），每帧遍历并绘制全部历史节点。
- 实测（125% DPI、1100×760、每条消息约 16 行 Markdown ≈ 90 节点）：100 条 16ms / 200 条 87ms / 300 条 133ms（开 vsync 177ms）/ 600 条约 54ms（去掉缓存后）。`cacheWhileScrolling` 给每条消息开全尺寸纹理（约 2.5MB），200 条约 500MB，逼近 Prism 默认 `maxvram=512MB`；超出后每帧 `CacheFilter rebuilding` = 消息条数，帧耗时再放大 3–5 倍，停手 160ms 再滚首帧还要多付约 100ms。
- 改动：删除 `ConversationView` 的 `scrollCacheIdle` / `scrollCaching` / `cacheWhileScrolling()` / `releaseScrollCache()` 与 `CacheHint` 导入，滚动监听只保留跟底判定；删除 `ConversationScrollCacheTest`。
- 验证：`ConversationActivityTest` 21、`ConversationHistoryReplayTest` 3、`JumpLatestHitAreaTest` 2、`StreamingIncrementalRenderTest` 6、`ConversationToolSegmentTest` 3，合计 35 项全绿。
- 效果：300 条消息 177ms → 约 43ms（生产视图，vsync 开，约 4 倍）；剥掉选区 / 容器的探针对照为 28ms，说明剩余成本来自消息节点总量与 `FTextSelection`，不是缓存。短会话不变；`-Dprism.maxvram=2g` 对照实验证明瓶颈是纹理池而非文字栅格化。
- 剩余：长会话基线仍随历史线性增长（600 条约 54ms），根治要窗口化（见 §2.19 末条与 `.agents/TODO.md`）。
- 探针：`target/smoke/ScrollPerf.java` / `ScrollPerfLabels.java`（未跟踪，不入库）。

### 2.23 应用图标换成 block squircle（2026-12-05）

- 新稿：`design/brand/fablecode-f-block-squircle.svg`（圆角方块底 `#6c5bff` + 白色块状 F + 右下短横，3 条 path），运行时资源同名；旧 `fablecode-f-italic.svg` 删除，`AppIcon.BRAND_SVG` 指向新文件。
- 填充：用户提供的 SVG 原样约 81%，按本轮确认沿用 96%，最外层补 `scale(1.1852)`；重新生成七档 PNG 与 ICO，实测 64 档 62/64、256 档 246/256。
- 验证：`AppIconTest` 3 项（七档尺寸 / 托盘 32 / ICO 七项目录）、`BrandMarkTest` 1 项（固定 16×16、3 条固定色 path、非 ImageView）通过；125% 离屏截图（`target/smoke/icon-block-125.png`）标题栏标记锐利。
- 未覆盖：真机任务栏 / 托盘 / 标题栏目视与三档缩放；便携包未重建；Windows 图标缓存。

### 2.22 Git 只读 diff 页签（2026-12-04）

- 数据：`GitService.readDiff` 固定 `git diff --no-color --no-ext-diff --unified=3 HEAD -- <path>`（含已暂存，只看工作区改动），10s 超时、40 万字符按行截断、二进制只回标记；无提交历史时降级为 `--cached` + 工作区两段。
- 解析与视图：`DiffText` 纯函数解析 hunk / 上下文 / 增删 / 无换行标记 + 双行号；`DiffLinesView` 虚拟化行（双行号列 + 增删标记 + 增绿删红），`DiffPane` 负责顶部提示（空 / 二进制 / 截断 / 失败）。未跟踪文件在 UI 侧合成「全部新增」。
- 入口：Git 面板**双击**打开 diff、右键菜单 `Open diff`；`Open` 仍打开文件本身。Git 自动刷新时重载已打开的 diff 页签，关闭页签即释放。
- 行号列：代码页签与 diff 页签都改为「固定宽度列 + 右对齐 `Text`」（列宽 = 位数 × 8px + 留白）——此前按「位数 × 7px」估宽会省略，改用 Label 首选宽度又因皮肤未建量出 0 导致空白列塌陷；新增 `LineNumberColumnTest` 2 项（12000 行代码、5000 行 diff，断言同列等宽、不裁字、无省略）。
- 验证：`DiffTextTest` 8、`GitDiffTest` 6（真实仓库：已暂存改动、二进制、无 HEAD、非仓库）、`DiffPaneTest` 6（含 5000 行虚拟化）、`LineNumberColumnTest` 2、`GitPanelSelectionTest` 5、`WorkbenchGitChromeTest` 17 等定向全绿（两批合计 116 + 119 项）；`check-i18n` 通过。
- 未覆盖：真机大仓库的打开响应；浅色主题与 125% / 150% 下增删底色对比度；rename 只显示单侧路径的观感。
### 2.21 应用图标换成 squircle 版（2026-12-04，2026-12-05 已被 §2.23 取代）

- 新稿：`design/brand/fablecode-f-italic.svg` 与运行时资源同步替换为圆角方块底 `#6c5bff` + 白色斜体 F + 右下短横，3 条 path（旧稿是 2 条白色 path、无底色）。
- 位图：重新生成 16 / 24 / 32 / 48 / 64 / 128 / 256 七档 PNG 与 7 项 ICO；生成方式改为对 `AppIcon.brandMark(size)` 这个生产用矢量节点快照，窗口图标与标题栏标记共用同一份几何。
- 尺寸：新稿自带 5/64 安全边，内容只占 81.2%，任务栏 / 托盘 / 标题栏都比旧图标小一圈。先对齐旧稿 87.5%（`scale(1.0802)`）仍偏小，按要求提到 **96%**（`scale(1.1852)`）：64 档 62/64、256 档 246/256，16 / 32 档实际铺满，位图与 ICO 重新生成。
- 测试：`BrandMarkTest` 的固定色 path 数 2 → 3；`AppIconTest` + `BrandMarkTest` 共 4 项通过。
- 未覆盖：真机任务栏 / 托盘目视、深浅任务栏对比、125% / 150% 标题栏观感；Windows 图标缓存可能仍显示旧图标，需重启资源管理器。

### 2.20 工具展示文本剥离 ANSI 与控制字符（2026-12-04）

- 背景：两份 `hs_err_pid*.log` 显示 JVM 在 `javafx_font.dll` 的 `JFXTextRendererGetGlyphOffsets`（RVA 0x7518）空指针崩溃——DirectWrite 返回了 `glyphOffsets == NULL` 的 glyph run，而 JavaFX 该函数不判空（jfx21u/24u/25u/master 均如此，属上游长期缺陷）。崩溃栈落在 `ScrollPaneSkin.computePrefHeight → StackPane → Label`，与工具行详情（`FStatusRow.detail`）的节点结构一致；用户反馈「点一下工具活动总行」触发。
- 发现：工具详情是终端原始输出，会话 `2431…` 里 106 条详情含 869 个 U+001B（SGR 颜色 / 光标控制），应用没有终端层，这些码被原样画成 `[32;1m`。
- 改动：新增 `com.fablecode.text.AnsiText`（CSI / OSC / DCS / 两字节转义整段移除，CRLF 归一 LF，其余 C0 / DEL / C1 丢弃，换行与制表符保留）；`ToolCallEntry.merge` 在合并入口清洗 title / description / name / location / input / output / contentLines，清洗后为空的字段不覆盖旧值。行目标、行尾次级文本与详情一起受益，`looksLikeOutput` 也不再被颜色码干扰。
- 验证：新增 `AnsiTextTest` 12 项、`ToolCallEntryTest` 增 1 项（合计 33 项）；工具相关定向 `ToolSummaryTest` / `SessionToolMergeTest` / `ConversationToolSegmentTest` / `AcpToolCallParseTest` / `ToolGroupViewTest` / `ToolGroupMotionTest` 27 项全绿。
- 未覆盖：JavaFX 原生缺陷未修（只能缩小触发面）；真机崩溃是否复现需在崩溃机器上继续观察；Markdown 正文里的转义码未处理。上游报告草稿见 `docs/bug-report-javafx-glyph-offsets.md`（JBS 无自助注册，走 `bugreport.java.com`）。

### 2.19 性能放大器：流光 30fps + 设置页只挂当前分区（2026-12-04）

- 流光：`FTextShimmer` 改用 `AnimationTimer` 按 33ms 节流推进（同格重复回调丢弃），文字重栅格化从 60 次/秒降到约 30 次/秒；运行态改由 `running` 标志表达。
- 设置页：`SettingsPane` 只把当前分区挂进内容宿主（五页对象仍全部构造，回填 / 草稿语义不变），首次打开的 CSS Pass 不再覆盖五页。
- 验证：`FTextShimmerTest` 6、`FTabBarClosePressTest` 7、`CssIntegrityTest` 4、新增 `SettingsPanePaneAttachmentTest` 1、`SettingsPagesTest` 6、`WorkbenchSettingsStatusTest` 1、`WorkbenchGitChromeTest` 17、`WorkbenchActivityBarTest` 6、`SessionChromeStatusTest` 2，合计 50 项全绿。
- 未覆盖：真窗口流光观感；设置页首次打开实测耗时；未复跑全量。
- 会话滚动：2026-12-04 曾给消息节点开 `cache=true` + `CacheHint.SPEED`（停手 160ms 解除），2026-12-05 已移除——长会话纹理打爆 Prism VRAM 池，反而慢 3–5 倍（见 §2.24）。
- **会话区完全虚拟化：2026-12-07 已完成**（见 §2.25）。此前曾用「滚动期间按节点缓存」替代，已证伪并移除；窗口化同时处理了索引式节点管理、跨消息选区（降级为窗口内可选）、流式 / 工具段 / 审批提问尾部钉住、历史回放渐进渲染与 Jump to latest 偏移。

### 2.18 面板滚动视口关闭缓存（性能，2026-12-04）

- 目标：无独显机器（UHD 630 + 单通道内存）上鼠标 hover / 滚动不跟手。
- 根因：`ScrollPaneSkin` 默认 `viewRect.setCache(true)`，缓存粒度是整个视口位图；视口内一行
  hover 也会让整张纹理失效并重画全部节点（文件树实测单帧 15ms / 212 节点）。
- 改动：`FScrollPane` 新增 `disableViewportCache(ScrollPane)`（`cache=false` + `CacheHint.DEFAULT`，
  监听 `skinProperty` 以便皮肤替换后重关），构造器直接调用；原生 `ScrollPane` 两处接入——
  `FTabBar.scroll`（页签横向条）、`SessionPane.queueScroll`（会话队列）。
- 效果：hover 单帧 15ms → 7ms；会话滚动平均 25.6ms → 20.5ms，>33ms 帧 15/102 → 0/114，
  `CacheFilter rebuilding` 归零。副作用：视口内文字改走窗口级 LCD 子像素平滑。
- 验证：新增 `FScrollPaneViewportCacheTest` 3 项；连同 `PopoverTextSmoothingTest` 1、
  `FTabBarClosePressTest` 7、`FTabBarPressedStyleTest` 3、`CssIntegrityTest` 4、
  `UiFrameworkBoundaryTest` 2，合计 20 项全绿；主代码编译通过。
- 未覆盖：真窗口长文本滚动 / 三档缩放手感、独显与 macOS / Linux 对比、未复跑全量。
- 规格：`docs/UI_DESIGN.md` §4.3、`docs/DESIGN.md` §8.1、`.mem/DOC-REVISIONS.md`。

### 2.17 大型壳类拆分第三阶段续：Workbench Git 写操作（2026-12-04）

- 目标：分支切换、fetch / pull / merge / commit / push、回滚 / 删除未跟踪从 `Workbench` 移出。
- 新增 `WorkbenchGitActions`（626 行）：`Host` 接口注入工作区快照 / 根目录 / 会话控制器 / Git 面板 /
  分支切换器 / 覆盖层 / 任务中心 / 执行器 / Git 服务 / 通知中心，以及禁用交互、禁用工具按钮、
  完成后重扫三个回调；`branchSwitchPending` / `branchSwitching` / `gitSyncRunning` / `branchDialog`
  改由控制器自持。
- 接线：`Workbench` 3892 → **3531 行**；`initPanels` 的分支选择、Git 面板提交、五个工具按钮、
  右键回滚 / 删除都改调 `gitActions`；切工作区与 `refreshWorkspace` 的门禁改读
  `gitActions.branchSwitching()`；`close()` 调 `gitActions.close()`。`TASK_GIT_WRITE` /
  `TASK_BRANCH_SWITCH` 改为包内可见供控制器引用；`setGitToolsDisabled` 仍留在 `Workbench`
  （按钮属于布局），通过 `Host.setToolsDisabled` 回调。
- 行为保持：干净且空闲直接切分支；脏 / Agent 忙时仍出确认框；写操作期间按钮禁用、面板就地报错、
  成功后发通知并重扫；回滚时已暂存新增文件仍归入删除列表。
- 验证：主代码编译通过；7 个定向测试类 39 项全绿；`git` / `git-clean` / `branch-error` 三个场景
  1440×900 离屏截图布局与拆分前一致。
- 未覆盖：真窗口分支切换 / 冲突确认 / 回滚删除的实机走查；高 DPI 三档缩放；本轮未复跑全量。
- 后续：拆 `SessionPane` 输入器 / 附件、`SessionController` 事件泵 / 工具模型 / 快照；最后
  `AcpSessionService`（高风险，需真实 ACP 冒烟）。

### 2.16 大型壳类拆分第三阶段：Workbench 日志抽屉（2026-12-04）

- 目标：Logs 抽屉的过滤、实时增量、跟底与行渲染从 `Workbench` 移出；`Workbench` 只留页签挂载、
  可见性同步和测试钩子。
- 新增 `WorkbenchLogsView`（588 行）：级别 / 通道过滤、`FPopover` 选项重建、200 行上限、100ms
  合并窗口、监听器注册 / 注销、预览 fixture 与生产环形缓冲两种数据源、跟底两帧补滚。
- 接线：`Workbench` 4356 → **3892 行**；`initDrawer` / `fillDrawer` 改为 `logsView.build(...)`，
  `syncDrawerUi` 改为 `logsView.setVisible(...)`，`close()` 改为 `logsView.close()`；
  `acceptLogEvent` / `logUiLive` / `pendingLogEventCount` 保留为委托。
- 行为保持：抽屉收起时实时日志丢弃、不排队；Output 的 stderr 缓冲与 `acceptStderr` /
  `pendingOutputLineCount` 仍在 `Workbench`，行为未动。
- 验证：主代码编译通过；6 个定向测试类 33 项全绿；`failed` / `git` 两个场景 1440×900 离屏截图
  日志抽屉布局与拆分前一致。
- 未覆盖：真窗口日志滚动 / Follow 交互；只读 / 冲突弹窗无关；高 DPI 缩放；本轮未复跑全量。
- 后续：Git 操作拆分（右栏 fetch / pull / merge / commit / push、分支切换、回滚 / 删除未跟踪）——
  已在 §2.17 完成。

### 2.15 大型壳类拆分第二阶段：设置页五个分区（2026-12-04）

- 目标：`SettingsPane` 2300 → 只留导航 / 分区显隐 / 对外门面；五个分区页各自持有控件、
  草稿、脏标记、保存与回滚。
- 新增：`SettingsFooter`（未保存 / 错误 / Cancel / Save / 脚注，116 行）、
  `SettingsLoggingPage`（239）、`SettingsGitPage`（151）、`SettingsAboutPage`（77）、
  `SettingsAppearancePage`（460）、`SettingsAgentsPage`（988）；`SettingsChrome` 补 `parseInt`
  （空串 / 非数字回退当前值）。
- 接线：`SettingsPane` 现在 404 行，字段改为五个分区页；原有 `setLogging` / `setLoggingSaver` /
  `setGit` / `setGitSaver` / `setFonts` / `setFontSaver` / `setAgentSaver` / `setAgentReloader` /
  `setConfigWritable` / `setCommandRunner` / `setCommandRunnerSaver` / `stageCommandRunner` /
  `saveAgents` / `revertDraft` / `setAgentsState` / `agentsState` / `showAgentEditInvalid` 全部改为委托，
  `Workbench` 与既有测试的调用点不变。Appearance 切回分区时调 `onShown()` 重算预览。
- 行为保持：Logging / Git / Appearance 的「改控件只标脏，Save 才落盘，Cancel 回到上次保存值」与拆分前
  一致；Agents 的只读 / 空态 / 校验 / 冲突弹窗与 Shell runner 草稿继续由 `SettingsAgentsPage` 承担。
- 验证：`mvn -o -q -pl app -am -DskipTests compile` 通过；9 个定向测试类 43 项全绿，
  其中新增 `SettingsPagesTest` 6 项覆盖 Git 保存 / Cancel / 越界夹取、Logging 保存与非法数字回退、
  Appearance 校验与保存失败；`settings-agents` / `settings-logging` / `settings-git` /
  `settings-appearance` / `settings-about` 五张 1280×900 离屏截图布局与拆分前一致。
- 未覆盖：真窗口逐分区点击与保存；只读 / 冲突弹窗的实机走查；高 DPI 三档缩放；本轮未复跑全量。
- 后续：Workbench 日志 / Git → `SessionPane` / `SessionController` → `AcpSessionService`（最后做）。

### 2.14 大型壳类拆分第一阶段（2026-12-04）

- 背景：`Workbench` 4546、`SettingsPane` 2300、`SessionPane` 2489、`SessionController` 2230、
  `AcpSessionService` 2735（含空行）。约定见 `docs/DESIGN.md`「大型壳类拆分约定」：按职责拆多职责壳类，
  不拆单一机制类，测试钩子保留为委托门面。
- 第一阶段（纯搬运，不改行为）：预览场景解析移到 `PreviewScene`（`Workbench` 4546 → 4356）；
  `heading` / `configRow` / `section` / `setRow` / `unit` / `mini` 六个排版助手移到 `SettingsChrome`
  （`SettingsPane` 2300 → 2213）。`PreviewScene` 复用 `Workbench` 的面板 / 抽屉 id，避免两套标识。
- 验证：主代码编译通过；12 个定向测试类 44 项全绿（清单见 `.agents/TODO.md`）；
  `settings-appearance` 离屏截图无布局变化。
- 后续：设置页五分区 → Workbench 日志 / Git → `SessionPane` / `SessionController` →
  `AcpSessionService`（最后做，高风险）。设置页五分区已在 §2.15 完成。

### 2.13 状态栏左侧上下文跟随（2026-12-04）

- 现象：设置页签内点左栏切分区，底部状态栏仍停在旧分区（例如从 Agents 切到 Logging，仍是
  `Settings · Agents`）；文件页签的 ` · Modified` 只在打开文件那一刻取值，之后磁盘 / Agent 改动
  不会更新。
- 原因：状态栏是推送式 `updateStatus()`，只挂在「页签选中 / 后台任务 / 会话状态」上；设置页内部
  切分区不改页签，没有回调。文件页签则读 `FilePreview.modified` 快照，而页签标题颜色走实时
  `gitMarks`，两者不同源。
- 修复：`SettingsPane` 新增 `setOnPaneChanged`（`showPane` 实际切分区后触发，`Workbench` 注入
  `updateStatus`）；文件页签的 `Modified` 改为查实时 `gitMarks`；`updateStatus` 补未知页签兜底，
  工作区扫描失败分支不再直接写死 `No project open`，统一交给上下文函数。未知 / 空分区 id 统一落到
  About，避免 `nav.select` 抛错或状态栏拿不到显示名。
- 回归：新增 `WorkbenchSettingsStatusTest`——点击设置导航把状态栏从 Agents 切到 Logging /
  Appearance / About；把 `setOnPaneChanged` 注入临时注释掉时，该测试报
  `expected: <Settings · Logging> but was: <Settings · Agents>`。
- 未覆盖：真窗口点击设置导航、后台任务与设置分区同时变化的文案切换、Agent 改盘后 `Modified`
  自动出现 / 消失的实机观察。

### 2.12 浮层滚动条与边框之间的空白带（2026-12-03）

- 现象：浮层（如设置页的字体选择器）里竖向滚动条明显离右边框有一段空白，滑块像悬在卡片中间。
- 原因：`.f-popover` 自身有 5px 内边距，而 `ScrollPaneSkin` 把纵向滚动条画在 `ScrollPane` 的内边距之外——卡片的内边距把整条滚动条（含 10px 轨道）往里推了 5px；滑块自身再内缩 2px，合计 7px（125% 缩放下约 9 个物理像素）。与原型不一致：WebKit 的 `::-webkit-scrollbar` 贴容器边缘，2px 只是滑块自己的透明边框。
- 修复（纯 CSS）：`.f-popover` 的 `-fx-padding` 改 0，5px 内边距移到 `.f-popover-header`（`5 5 0 5`）与 `.f-popover-body`（`5`）。内容左缘仍是「边框 1 + 5 + 行内边距 8 = 14」，与改前逐像素一致；滚动条则贴住卡片内缘、上下贯通整个滚动区。
- 回归：新增 `PopoverScrollbarInsetTest`——40 行菜单弹出后，滑块轨道右缘距卡片内缘（边框以内）不得超过 1px。把 `.f-popover` 的 padding 临时改回 5，该测试报 `gap=5.0` 失败。
- 未覆盖：未在真机 125% / 150% 下逐屏目视；160% 及以上缩放未验。

### 2.11 脚本 JVM 告警收敛（2026-12-03）

- 现象：`scripts/` 下各运行脚本（`run-ui` / `run-app` / `run-cli` / `preview-ui` / `package-portable`）执行时，Maven 自己的 JVM 先打两段 WARNING：jansi 的 `System::load`（restricted method）与 guava 的 `sun.misc.Unsafe::objectFieldOffset`（terminally deprecated）。两者都在 `D:\apache-maven\lib` 下，与业务代码无关。
- 修复：新增 `scripts/_jvm-quiet.ps1`，按当前 JDK 版本返回应追加的参数（≥17 给 `--enable-native-access`，≥24 给 `--sun-misc-unsafe-memory-access=allow`），并并入 `MAVEN_OPTS`（不覆盖用户已有值）；各脚本 dot-source 后调 `Enable-FableQuietMaven`，应用自身的 `java` 启动改用 `Get-FableQuietJvmOptions` 生成参数。
- 细节：用 `--module-path` 启 JavaFX 的 `run-app` / `fx-smoke` 传 `--enable-native-access=ALL-UNNAMED,javafx.graphics`——JavaFX 的原生加载记在 `javafx.graphics` 名下，只写 `ALL-UNNAMED` 盖不住；反过来对非模块化 JVM 写 `javafx.graphics` 会被 JDK 报「Unknown module」。
- 验证：同一条 `mvn -q` 在不设 `MAVEN_OPTS` 时稳定复现两段 WARNING，设置后清零；`preview-ui -Scenario standard -Shot target\smoke\quiet-check.png` 正常出图且无 WARNING；8 个脚本 `Parser::ParseFile` 均无语法错误。`package-portable` 的 jpackage `--java-options` 未改：运行时不含 guava，未观察到 Unsafe 告警。

### 2.10 浮层文字发虚：视口缓存导致灰阶平滑（2026-12-03）

- 现象：浮层（会话列表 / Git 面板 / 字体选择器等右键与下拉菜单）里的文字看起来比浮层外的同一段文字发虚，125% / 150% 缩放下更明显。
- 定位：全局 CSS 已声明 `* { -fx-font-smoothing-type: lcd }`，节点上的 `getFontSmoothingType()` 也确实返回 `LCD`，但屏幕像素没有彩边。原因是 `FPopover` 内部 `ScrollPane` 的默认皮肤给 `.viewport` 开了 `cache=true`：内容先画进一张带 alpha 的离屏纹理再合成，Prism 在离屏纹理上不做 LCD 子像素平滑，于是退化成灰阶。
- 证据（同一字体，只切换视口缓存，屏幕抓取文字像素的通道差 max−min）：普通 Label 对照 `avgSpread 40.9 / maxSpread 93`；浮层缓存开启 `11.8 / 14`；浮层缓存关闭 `38.4 / 97`。去掉卡片 `DropShadow` 不能改善（说明与阴影无关，是视口缓存）。
- 修复：`fableui/.../ui/components/FPopover.java` 新增 `uncacheViewport()`（`viewport.setCache(false)` + `CacheHint.DEFAULT`），在 `bodyScroll.skinProperty()` 变化与浮层显示时各调一次；皮肤被替换后要重新关。
- 回归：新增 `PopoverTextSmoothingTest`——浮层显示后断言 `.viewport` 不缓存、菜单文字 `FontSmoothingType == LCD`；把修复临时改成空操作时该测试立刻失败（证明视口默认确实开缓存）。诊断用的 `FxApp` `fablecode.probe.popover` 探针与像素探针测试已删除。
- 未覆盖：真机 125% / 150% 缩放逐屏目视、浅色主题未验；`settings.json` 的 Appearance `smoothing`（LCD / Gray）与这条修复的交互尚未逐项验证——用户选 Gray 时本应看到灰阶，属预期。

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
- 第四轮（已随 `d7ed56f` 提交）：第三次的 `consume()` 并不能阻止整枚页签变色的真正原因，是 JavaFX 内置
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

### 2.8 页签关闭按下反馈隔离（2026-12-02 第四轮，已随 `d7ed56f` 提交）

- 用户反馈：按住 X 时整枚页签仍有按下底色，要求按下效果只对关闭按钮生效。
- 根因见 §2.5 第四轮与 HB-086：Node 的内置 `:pressed` 会自动沿祖先传播，`consume()` 拦不住。
- 改动：`FTabBar.TAB_PRESSED` 改为自定义 `tab-pressed`；`interactions.css` 选择器改为
  `.f-tab:tab-pressed`；关闭按钮保留自身 `:pressed`。
- 回归：`FTabBarPressedStyleTest#closePressDoesNotPaintTabSunken`（真实 `primaryButtonDown=true`），
  以及原 2 项按下底色用例，共 3 项通过；`FTabBarClosePressTest` 7 项通过。

### 2.9 行内代码选中行垂直居中（2026-12-02 第五轮）

- 用户反馈：会话内容拖选时仍有个别行文字没有落在蓝色选区背景的垂直中间，蓝底下方多出一截。
- 根因：高亮带只有“高度”没有“中心”。旧实现把 `rangeShape` 的行盒顶边当锚点，截平只改底边、
  `BAND_TOP_INSET` 只改顶边；行内代码把行盒撑高、基线相对下移后，顶边固定，单方向裁切无法让
  文字回到蓝底中间。上一轮把 `BAND_SLACK` 从 2.5 降到 0.5 只让混排行进入截平分支，没有解决锚点。
- 修复：`FTextSelection` 统一取 `BAND_PAD = 2.0`，`bandHeight(font) = 字体行高 + 2`；`clampBand`
  把每行直线子路径换成固定高度矩形，**以原行盒中心为基准上下均分**，不再从顶边单方向截平 / 扩边。
  TextFlow 用正文主字体行高；直接 `Text` 用自身字体行高；`Label` 的 `LabeledText` 行盒已包含
  Label 自己的行距，保留完整行盒（传 0），避免代码块被按字体行高削短。删除 `BAND_SLACK`、
  `BAND_TOP_INSET`、`mixedCodeAndText`、`isInlineCode` 与 `padBand`。详见 `docs/HARD-BUGS.md` HB-087。
- 回归：`FTextSelectionTest` 新增 `assertBandCenteredOnText`（带中心 == `rangeShape` 行盒中心，
  容差 0.6px，并覆盖行盒高度）；`inlineCodeKeepsHighlightCenteredOnBodyText` 加载真实主题 / 组件 /
  页面 CSS，断言带高为正文行高 + 2、中心与行盒中心一致。4x 探针复测混排行上 / 下墨迹余量约
  `2.5 / 2.25px`（旧 `4.5 / 0px`）。定向 29 项、全量 560 项通过。临时探针
  `SelectionBandProbeTest` 已删除；`d7ed56f` 遗留的编译错误一并修复。

### Git 暂存区与提交增强（2026-12-17，GIT_PLAN M1）

- 设计先行：`docs/DESIGN.md` §8.1.1 第 8a 条与首期非目标列表放开逐文件暂存，`docs/UI_DESIGN.md` §8.1 同步；理由与权衡见 `.mem/DOC-REVISIONS.md`。
- 数据层（`GitService` / `WorkspaceService`）：新增 `stage`、`stageAll`、`unstage`、`unstageAll`、`amend`、`undoLastCommit`、`lastCommitMessage`；`commit` 改为只提交暂存区，依次检查信息合法（允许换行，拒绝其他控制字符）、无未解决冲突、暂存区非空、提交身份已配置、`git diff --cached --check` 无空白错误；`SyncResult` 增加 `messageKey`（保留两参构造，旧调用不受影响）。无 HEAD 时取消暂存回退 `git rm --cached -r --ignore-unmatch --`，根提交撤销用 `git update-ref -d HEAD`；冲突路径在 `stage` / `stageAll` / `unstage` / `unstageAll` 中一律排除。
- 界面层（`GitPanelView`）：右键菜单增加 Stage / Unstage（多选带计数，冲突行不给）；分组标题增加 `Stage all` / `Unstage all`；提交信息改多行 `FTextArea`（自动长高 48–110，`Ctrl/Cmd+Enter` 提交），提交区标题行增加更多菜单（Amend last commit… / Undo last commit…），操作行加 `Only staged changes are committed` 提示。
- 接线（`WorkbenchGitActions` + `Workbench`）：`performStage` / `performUnstage` 走统一后台写流程；`requestAmendLastCommit` 先读最近提交信息再开预填编辑窗（可选是否并入暂存改动，空信息在字段上报错不关窗）；`requestUndoLastCommit` 二次确认后 soft 回退；`performGitOperation("commit")` 对空暂存 / 冲突前置拦截，失败按 `messageKey` 映射提示（空白错误带 git 原文）。
- 回归：定向测试通过（`GitStageCommitTest` 23、`GitPanelSelectionTest` 10、`WorkbenchGitActionsKeyedFailureTest` 4、`WorkbenchGitChromeTest` 16、`GitSyncTest` 5）；全量 `mvn -o test` 通过（997 run，0 failures / 0 errors，14 skipped）；`I18nKeys` 与中英 bundle 键数一致（755 / 755）。

### Git 提交图搜索 / Reflog / hunk 级操作（2026-12-17，GIT_PLAN M6）

- 设计：`docs/DESIGN.md` §8.1.1 新增 8h；`docs/UI_DESIGN.md` 更新提交图筛选条、Reflog 与 diff hunk 菜单说明。
- 数据层（`GitService` / `WorkspaceService`）：`readHistory(directory, limit, pathFilter)` 支持 `git log --all -- <path>`（校验相对路径）；`readReflog(directory, limit)` 返回 `ReflogEntry`；`readHunks(directory, path, staged)` 解析单文件 diff 为 `GitHunk`（含文件头 patch）；`performHunkAction` 通过临时 patch 执行 `git apply --cached`（Stage）、`git apply --cached --reverse`（Unstage）、`git apply --reverse`（Discard），Discard 在 UI 需 danger 确认。
- 界面层：`GitGraphPane` 顶部增加搜索框（主题 / 作者 / hash 客户端过滤，清空恢复）与路径过滤框（回车调用 `setOnPathFilter`，由 `Workbench` 后台重读）；`WorkbenchGitActions.requestReflog` 展示最近 100 条 reflog，可在记录上创建分支或发起 Reset；`DiffLinesView` 为行节点绑定右键菜单（Stage / Unstage / Discard hunk），`DiffPane.setOnHunkAction` 转发，`Workbench` 仅对工作区 diff 页签接线并调用 `requestHunkAction`，操作后 `refreshWorkspace` 触发 `reloadDiffTabs`。
- 测试：`GitM6Test` 3 项通过；`GitGraphPaneTest` 搜索与路径过滤测试通过；中英资源 1042/1042 键集合一致且无重复；全量 `mvn -o test` 通过（FableUI 127 + App 1065 = 1192 run，0 failures / 0 errors，14 skipped）。真机验收待做。

### Git Rebase / 分支比较 / 忽略规则（2026-12-17，GIT_PLAN M5）

- 设计：`docs/DESIGN.md` §8.1.1 新增 8g；`docs/UI_DESIGN.md` 更新提交行菜单、比较对话框、筛选条等说明。
- 数据层（`GitService` / `WorkspaceService`）：`MergeState.Operation` 增加 `REBASE`，`readMergeState` 检测 rebase-merge / rebase-apply；`rebase(directory, target)` 仅接受本地分支或提交 hash，要求工作区 clean、HEAD 非 detached、无进行中操作，冲突返回 `UI_GIT_REBASE_CONFLICT`；Continue / Skip / Abort 支持 Rebase；新增 `compareBranches`（`GitBranchCompare`：ahead / behind / 两侧提交 / 两分支差异文件）、`createBranchAt`、`checkoutCommit`、`currentBranch`、`addToGitignore`、`readGitignore`、`saveGitignore`。
- 界面层：`GraphLinesView` 菜单增加 Copy short hash / Create branch here… / Checkout this commit (detached)… 及对应回调；`GitGraphPane` / `WorkbenchGitActions` 新增 `requestRebase`、`requestCreateBranchAt`、`requestCheckoutCommit`、`requestCompareBranch`、`requestAddToIgnore`、`requestEditGitignore`；`BranchSwitcherView` 本地非当前分支菜单增加 Compare with current branch…；`GitPanelView` 横幅支持 REBASE、未跟踪文件菜单增加 Add to .gitignore、detached HEAD 显示提示；`Workbench` 更多菜单增加 Reflog… 与 Edit .gitignore… 并接线。
- 测试：`GitM5Test` 7 项通过；`GitGraphPaneTest`、`GitPanelMergeBannerTest`、`BranchSwitcherGroupsTest`、`WorkbenchGitChromeTest`、`WorkbenchGitActionsKeyedFailureTest` 已同步；真机验收待做。

### Git 历史救援：Revert / Cherry-pick / Reset 与通用操作状态（2026-12-17，GIT_PLAN M4）

- 设计先行：`docs/DESIGN.md` §8.1.1 新增第 8f 条；`docs/UI_DESIGN.md` §8.1 把合并横幅泛化为 MERGE / REVERT / CHERRY_PICK 通用进行中横幅（Cherry-pick 额外显示 Skip），§8.4 提交行右键菜单新增 Cherry-pick / Revert / Reset；理由与权衡见 `.mem/DOC-REVISIONS.md`。
- 数据层（`GitService` / `WorkspaceService`）：`MergeState` 扩展为 `(merging, conflicts, error, operation)` 并保留 3 参兼容构造，`readMergeState` 依次检测 `MERGE_HEAD` / `REVERT_HEAD` / `CHERRY_PICK_HEAD`；新增 `revertCommit`（`revert --no-edit`）、`cherryPick`（多提交按传入旧→新顺序）、`resetTo`（仅 soft / mixed / hard，先解析提交、拒绝进行中操作）、`continueOperation`（MERGE 委派 `continueMerge`，REVERT / CHERRY_PICK 用 `-c core.editor=true`）、`skipOperation`（仅 CHERRY_PICK）；`abortMerge` 按 operation 分发 `revert --abort` / `cherry-pick --abort`；提交 hash 经 `resolveCommitHash` 校验防 ref 注入；`WorkspaceService` 透传。
- 界面层（`GitPanelView` / `GraphLinesView` / `GitGraphPane`）：`GitPanelView` 按操作类型切换横幅标题与 Continue / Abort 文案，Skip 仅 CHERRY_PICK 显示且冲突时禁用，保留 `applyMergeBanner` 兼容包装；`GraphLinesView` 支持 Ctrl / Cmd 多选（`multiSelected`），提交行菜单按序提供 Copy hash / Create tag… / Cherry-pick / Revert… / Reset branch to this commit…，多选含目标行时 Cherry-pick 目标按旧→新（行号降序）收集；`GitGraphPane` 转发 `setOnCherryPick` / `setOnRevert` / `setOnRequestReset`；`WorkbenchModel.GitSnapshot` 末尾增加 `operation` 并保留 11 / 9 / 7 参兼容构造，`WorkspaceModelMapper` 传递。
- 接线（`WorkbenchGitActions` + `Workbench`）：新增 `requestCherryPick` / `requestRevert` / `requestReset`（Soft / Mixed / Hard 说明，Hard danger 确认并列出会被丢弃的未提交已跟踪文件，不含未跟踪文件）/ `requestSkipOperation` / `performHistoryWrite`；`performMergeAction` 泛化 Continue / Skip / Abort 与成功文案；`requestAbortMerge` 按操作类型切换标题 / 说明；`gitKeyedFailure` 增加 revert / cherry-pick / reset / continue / skip 带 Git 原文失败 key；`Workbench` 注册提交行回调与 Skip 回调。
- 回归：新增 `GitHistoryRescueTest` 10 项；`GitGraphPaneTest` 29 项、`GitPanelMergeBannerTest` 9 项、`WorkbenchGitActionsKeyedFailureTest` 7 项定向通过；中英资源 977/977 键集合一致且无重复，`I18nKeys` 常量均有对应条目（`check-i18n.ps1` 仅命中既有 `Workbench.java:3556` 硬编码预览文本）；全量 `mvn -o test` 通过（FableUI 127 + App 1052 = 1179 run，0 failures / 0 errors，14 skipped）。真机验收待做。

### Git 远端 / upstream 与提交身份（2026-12-17，GIT_PLAN M3）

- 设计先行：`docs/DESIGN.md` §8.1.1 新增第 8e 条（远端 / upstream / 身份契约）并从非目标移除远端 / upstream 管理；`docs/UI_DESIGN.md` §8.1 增加头部 More 菜单（Manage remotes… / Fetch from… / Pull from… / Push to… / Force push with lease… / Set upstream…），Settings > Git 增加 Commit identity 区；`.mem/DOC-REVISIONS.md` 记录理由与权衡。
- 数据层（`GitService` / `WorkspaceService`）：新增 `GitRemote` / `GitIdentity`；远端管理提供 `listRemoteDetails` / `addRemote` / `setRemoteUrl` / `renameRemote` / `removeRemote`（名称、URL 校验与不存在 / 重名 key）；同步提供 `fetchRemote`（`--prune`）、`pullFrom`（`--no-edit <remote> <branch>`）、`pushTo`（可选 `-u` 与只走 `--force-with-lease`，不提供裸 `--force`，本地分支须存在）、`setUpstream`（当前分支绑定指定远端分支，远端分支不存在返回专用 key）；身份提供 `readIdentity`（Global / Local / 生效值）与 `saveIdentity`（Global 或 Local，空白清除，控制字符拒绝），`WorkspaceService` 全量透传并暴露 `isRepository`。
- 界面与接线：`Workbench` Git 头部工具组新增 More 按钮（6 个工具，测试计数同步）与 `gitMoreMenu`；`WorkbenchGitActions` 新增远端管理列表（Add / Edit URL / Rename / Remove，删除 danger 确认）与指定远端同步 / upstream 对话框（远端选择、分支输入、Push 默认 Set as upstream；Force push with lease 使用 danger 语气并展示目标分支；空远端提示先去 Manage remotes），后台任务复用 `TASK_GIT_WRITE` 并刷新工作区；`SettingsGitPage` 增加 Commit identity 区（生效值展示、Global / Local 字段、Local 仅仓库可编辑、保存回调返回错误文案），`SettingsPane` / `Workbench` 接入读取与保存（Global 总保存，Local 仅在当前工作区为仓库时保存）。
- 回归：`GitRemoteConfigTest` 7 项、`WorkbenchGitChromeTest` 17 项、`SettingsPagesTest` 9 项、`WorkbenchGitActionsKeyedFailureTest` 6 项；`I18nKeys` 与中英资源 915/915 键一致（`check-i18n.ps1` 仅命中既有 `Workbench.java:3552` 硬编码预览文本）；全量 `mvn -o test` 通过（1037 run，0 failures / 0 errors，14 skipped）。真机验收待做。

### Git Stash 与 Tag（2026-12-17，GIT_PLAN M2）

- 设计先行：`docs/DESIGN.md` §8.1.1 第 8 / 8d 条与非目标列表放开 Stash（含「Stash and switch」）与 Tag 管理，`docs/UI_DESIGN.md` §8.1–§8.4 同步；理由与权衡见 `.mem/DOC-REVISIONS.md`。
- 数据层（`GitService` / `WorkspaceService`）：新增 `GitStash` / `GitTag` 记录，`GitStatus` 末尾附带 `stashes` / `tags`（保留 4 / 6 参构造，`withUnpushedAhead` 保留列表）；新增 `stashPush`（说明可空、`includeUntracked` 走 `--include-untracked`、冲突拒绝、无改动返回 `UI_GIT_STASH_NOTHING`）、`listStashes`、`stashApply`、`stashPop`、`stashDrop`（stash 引用只接受 `stash@{N}`，不存在返回 `UI_GIT_STASH_NOT_FOUND`）；新增 `listTags`、`createTag`（轻量 / 附注、`tag.gpgSign=false`、目标先 `rev-parse` 解析成提交、名称与说明校验）、`deleteTag`、`pushTag`、`deleteRemoteTag`（远端名须在本地配置中，不做强推）。
- 界面层（`GitPanelView`）：提交区更多菜单新增 `Stash changes…`；变更区新增 Stashes 与 Tags 分组（有内容时显示，clean 快照也保留），行尾更多按钮与右键菜单提供 Apply / Pop / Drop… / Copy stash name 与 Copy tag name / Push tag… / Delete tag… / Delete remote tag…；`LucideIcon` 增加 `TAG` 图标；`panels.css` 增加对应行样式。
- 其他界面：`BranchSwitcherView` 分支行菜单全部增加 `Create tag…`（测试项数同步更新）；`GraphLinesView` / `GitGraphPane` 提交行右键菜单增加 `Create tag…`；分支切换确认框在脏工作区且非任务运行时新增 `Stash & switch`。
- 接线（`WorkbenchGitActions` + `Workbench`）：`requestStash` / `runStashPush`、`performStashApply` / `performStashPop`、`requestStashDrop`（危险确认）、`runStashAction`；`performCheckout` 增加 `stashFirst` 分支（stash 失败不切换，切换失败提示改动已留在 stash）；`requestCreateTag`（实时校验名称合法 / 重名、附注必填说明）、`requestDeleteTag`、`requestPushTag` / `requestDeleteRemoteTag`（后台读远端后弹确认 / 选择框）、`runTagWrite`；`gitKeyedFailure` 增加 stash / tag 专用 key 映射。
- 回归：`GitStashTest` 11 项、`GitTagTest` 12 项、`GitPanelStashTagTest` 4 项、`BranchSwitcherGroupsTest` 6 项、`WorkbenchGitActionsKeyedFailureTest` 5 项、`GitGraphPaneTest` 28 项（含新增行菜单用例）定向通过；中英 resource 836/836 键一致（`check-i18n.ps1` 仅命中既有 `Workbench.java:3513` 硬编码预览文本）；全量 `mvn -o test` 通过（1027 run，0 failures / 0 errors，14 skipped）。真机验收待做。

## 3. 当前未验证 / 风险

- **日志系统新能力未真机走查**（2026-12-24，§2.114）：真实运行确认日志抽屉行数跟随 `uiBufferLines`、状态后缀丢弃数 / 降级提示、JSON Lines 单行兜底、第三方 JUL 桥接输出与脱敏、运行期 60 秒清理不删活动文件、写入失败退避恢复；Windows / Linux 真机各走一遍启动 / 退出日志与 `awaitIdle` 收尾。
- **文本文件编辑与保存未真机走查**（2026-12-23，§2.112）：真实窗口下点击 / 折行定位光标、方向键 / 翻页 / 输入法、粘贴与撤销重做（200 步）、`Ctrl/Cmd+S` 保存后的编码 / BOM / 换行风格保留、页签 `*` 标记、未保存时外部改动不覆盖编辑、保存失败保持脏状态；关闭脏页签确认弹窗与保存失败通知已在 `9978bf9` 实现（§2.115），待真机走查。
- **文件编辑器字体与输入框光标像素对齐未真机走查**（2026-12-23，§2.112）：100% / 125% / 150% 缩放下文件页签行高、行号列宽与长行横滚；编辑器字体修改保存后已打开页签即时生效；`FTextField` / `FTextArea` / 密码框光标在连续输入、IME 组合下不漂移。
- **文件树紧凑目录链未真机走查**（2026-12-24，§2.113）：单子目录长链折叠 / 展开、选中链中间自动上移到链尾、右键 / 拖拽 / 复制粘贴 / 重命名 / 删除作用对象、懒加载自动展开整条链；大仓库下刷新是否仍无跳动。
- **设置页精简与延迟创建未真机走查**（2026-12-24，§2.113）：首次打开设置页速度；切分区时状态保留；Appearance 去掉预览后的可用性；页脚去掉说明后各分区排版是否留白异常。

- **DirectWrite 字形崩溃仍无稳定样例**（2026-12-14，HB-105）：独立复现器在本机 0 崩溃，只有成品在
  崩溃机上 3/3 复现，抓到的是 hs_err + minidump 而非最小用例；到崩溃那台机器跑
  `docs/javafx-repro/run-repro.ps1` 之前，bug 报告只能停在「栈 + 概率」。

- **提交图轮询刷新未真机验收**（2026-12-14，§2.67）：真仓库里提交一条，5 秒内图应自己多出一行且
  原选中行仍高亮；停在第 N 条的详情里时轮询不得把人拽回列表；大仓库（>300 提交）上轮询的读盘耗时
  与 CPU 占用；面板收起 / 切到 Git 面板时确认不再跑 `git log`。

- **提交图面板未真机验收**（2026-12-14）：真仓库（含多分支、merge、tag、中文主题）里泳道是否连贯不
  跳色、图形列在 240 / 288 / 400 三档宽度下是否压到文字；刷新 / 切面板 / 切工作区的读盘时机与
  面板收起时不再读盘；浅色主题与 125% / 150% 缩放下的节点与曲线清晰度；大仓库（>300 提交）截断提示。

- **输入器斜杠命令建议未真机验收**（2026-12-13）：真窗口 100% / 125% / 150% 下浮层位置与宽度、输入器长高时是否仍贴住上缘；接真实 Agent（OpenCode / Claude Code）确认 `available_commands_update` 到达时机、命令名与说明、`/compact` 等命令发送后 Agent 的行为；中文输入法组合输入期间不误触发；点浮层行用真实鼠标选中（合成事件只验状态机）。

- **doubao 模式解析回退未真机验收**（2026-12-08）：接 `doubao --acp` 后芯片应显示 default / auto / bypass_permissions / plan，切换走 `session/set_mode`；其他 Agent 的混合形态没收过样本。`configOptions` 有 mode 时仍以它为准，不回退。

- **拆不开的 `.cmd` 壳仍会走 PowerShell runner**（2026-12-10，2026-12-14 收窄）：`PlatformCommandResolver`
  已能拆开 npm 的三种转发形态（行首 exe、`SET "_prog=…"` + 带后缀脚本、`SET "_prog=…"` + 无扩展名
  bin 入口，见 §2.56）。剩余风险是非 npm 生成的批处理壳、或转发目标本身不存在（判不出真实命令时
  只能交给解释器）：此时若用户配置了 PowerShell runner，pwsh 的 `$input` 管道仍会按系统代码页重编码
  标准输入，非 ASCII 提示词可能变成非法 JSON（见 §2.41 / HB-094、HB-104）。真机验收：
  `process_started` 日志里 `resolved=` 不应再出现 `pwsh`。

- **拖选自动滚动松手后的选区和停表未真机验收**（2026-12-08）：长历史里松手后高亮应保留，滚动条不应再自己走；应用窗口失焦、在应用外松开时 OS 可能不派发 release，场景级兜底无法覆盖；125% / 150% 手感本轮未走查。

- **文件树周期刷新未真机验收**（2026-12-08）：展开 50+ 目录时 5 秒周期刷新是否还有可见卡顿；后台仍会重扫已加载目录，只是内容未变时不再重建行；本轮未复跑全量。

- **会话窗口化未真机验收**（2026-12-07）：真窗口滚轮 / 拖动滚动条 / 触控板手势在 125% / 150% 缩放下的跟手程度；首次跨段跳转有一次约 30–40ms 建窗脉冲；跨消息选区已降级为「窗口内可选」（窗口重建会清空选区），需确认用户接受；`estimateHeight` 误差只影响滚动条比例，但视觉上仍可能出现滚动条长度随测量轻微变化。2026-12-09 已复跑全量（738 项全绿）。

- **无选区刷新优化未做帧耗时对比**（2026-12-08）：收益主要在单条超长回复的流式阶段，窗口化后单次扫描本来已限制在一个窗口；真机需确认流式文字的光标与选区跟随没有回退。

- **流式 Markdown 增量解析未真机验收**（2026-12-08）：长回复连续输出时文字不闪、表格 / 列表收口时机与原来一致；125% / 150% 缩放。解析入口换了实现，节点对账路径未变。

- **拖选自动滚动未真机验收**（2026-12-08）：长历史里按住拖选越过视口后跟手、速度可接受；125% / 150%；拖选时同时滚轮造成的窗口跳变会按设计清空选区，需确认真实手感可接受。合成事件测试不经过真实 `AnimationTimer` 脉冲。

- **Git diff 页签未真机验收**（2026-12-04）：大仓库 / 二进制大文件打开响应；浅色主题与 125% / 150% 下增删底色对比度；rename 只显示单侧路径、超长行被裁切的观感。

- **工具行详情的 ANSI 清洗未真机验收**（2026-12-04）：展开含命令输出的工具行，确认不再出现 `[32;1m`
  这类残码、多行输出换行正常、浅色主题与三档缩放下可读；崩溃机器上是否还复现需继续观察
  （JavaFX `JFXTextRendererGetGlyphOffsets` 原生缺陷未修，见 HB-105 / §2.68、§2.20）。

- **流光 30fps 与设置页按分区挂载未真机验收**（2026-12-04）：扫光是否有顿挫；设置页首次打开是否明显变快；未复跑全量。
- **滚动视口缓存关闭的手感未真机验收**（2026-12-04）：文件树 hover、会话长文本滚动、页签横向条、
  会话队列四个位置在真窗口的跟手程度；100 / 125 / 150% 缩放下文字是否因改走窗口级 LCD 平滑而变粗；
  独显机器（家里电脑）与 macOS / Linux 上的对比；本轮未复跑全量。
- **状态栏跟随未真机走查**：设置页点左栏切分区时状态栏是否即时换文案；开着设置页同时后台跑
  扫描 / Git 任务，任务结束后是否回到当前分区而不是旧分区；打开文件后在外部改动，` · Modified`
  是否随 Git 刷新出现 / 消失（需要 Git 自动刷新确实触发）。
- **真窗口手感未走查**：滚动条拖动、轨道点击、滚轮、窄窗口；页签关闭真实点击（第四轮只做了离屏 /
  事件级验证，需再按一次确认 X 上只有 X 变色）；行内代码选区居中只在离屏 4x 探针 + 事件级测试中
  验证（混排行上下墨迹余量约 2.5 / 2.25px），需真窗口拖选扫一眼；字体平滑在 100 / 125 / 150% 与
  浅色主题下的观感。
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

1. 真机验收本轮四条线（§2.112–§2.115）：文本编辑 / 保存与脏页签确认、文件编辑器字体与光标、文件树紧凑目录链、设置页精简与延迟创建、日志抽屉 / 清理 / 第三方桥 / 启动退出观测、活动栏拖拽排序（见 §3 顶部）。
2. 分支收尾：`master` 已合入 `ui` 至 `078b104`，仅剩 `f2bd7fa`、`a47f7d5` 两个提交；真机验收通过后将其合入并推送 `master`。
3. 真机验收 ACP 登录收尾（§2.111）：豆包终端登录后自动重连与模型加载、滚轮与流光 / 首屏速度。
4. 真机验收提交图面板（§2.61）：多分支仓库的泳道连贯性、右栏三档宽度、刷新与切工作区时机、
   浅色主题 / 缩放；通过后再决定是否进 P2（提交详情与 diff、右键复制 hash、搜索过滤）。
5. 真机验收会话窗口化：300 / 600 / 5000 条历史在 125% / 150% 下滚轮、拖动滚动条、触控板；确认跟手、
   没有白屏或高度跳动，跨消息选区降级可接受（见 §2.25）。
6. 真机验收拖选自动滚动：长历史里越过视口上下边缘拖选，确认速度跟手、选区连续；滚轮与拖动同时进行
   导致窗口跳变时会清空选区，确认真实手感可接受（见 §2.28）。
7. 真机验收工具行详情：展开含命令输出的行，确认 ANSI 残码消失、多行输出正常；在崩溃过的机器上继续观察
   `JFXTextRendererGetGlyphOffsets` 是否还复现（见 §2.20）。
   补证与缓解见 §2.70：崩溃机跑一次 `DWProbe -o` 取到致命 run 的字体名；产品侧可选「换完整 JBM 子集」或「等上游补判空」，两者都未拍板。
8. 真窗口验收滚动视口缓存关闭后的手感：文件树 hover、会话长文本滚动、页签横向滚动、会话队列；
   100 / 125 / 150% 与浅色主题下文字观感；家里独显机器对比。
9. 真窗口验收页签关闭：按住 X 时只有 X 按下、页签保持原背景；松开正常关闭。真窗口拖选含行内代码的列表行，
   确认蓝底上下留白一致。再走滚动条、Manage agents、字体平滑；确认轨道点击语义。
10. 继续真机验收文件树单击 / 右键菜单与附件 chip（代码已随 `95c9e4c` 提交）。
11. 继续排查会话渲染视图结构（列表 / 表格 / 工具组 / 审批 / 提问 / 错误 / 附件）的剩余观感问题；
    选区高亮居中的离屏证据见 HB-087。
12. 视用户反馈补文本编辑后续：查找 / 跳转行（当前不在范围；保存失败通知与关闭脏页签确认已在 `9978bf9` 实现）。
13. 仍未提交的长期项：LICENSE 占位、便携版手工验收、Mac 真机走查。
14. 真机验收流式 Markdown 增量解析：长回复连续输出、以表格 / 代码围栏结尾、125% / 150%；
    确认表格仍只在收口后挂出、列表层级不跳（见 §2.27）。
15. GPT 审查报告剩余的低优先项：文件树周期刷新已改为批量回填、内容未变不重建行（`d18dbca`，见 §2.29），
    已补目录 mtime 预检（见 §2.31）；仍可继续评估后台目录扫描改文件监听。
16. 真机验收 `doubao --acp`：模式 / 权限芯片显示与切换（`session/set_mode`），其他 Agent 混合形态（见 §2.32）。
17. 豆包 ACP：真机确认 `process_started` 的 `resolved=` 已直接是 `node.exe …\run.cjs`（不再有 `pwsh`），
    连续两轮中文提示词正常；若还有 `-32700`，保留 `protocol_error_response` /
    `session_service_prompt_retry` 日志继续定位（见 §2.41 / HB-094）。

## 5. 常用入口

- 规范：`docs/README.md`、`docs/DESIGN.md`、`docs/UI_DESIGN.md`。
- 排查：`docs/HARD-BUGS.md`（HB-001–HB-109）。
- 当前待办：`.agents/TODO.md`；历史待办：`.agents/archive/TODO-2026-11.md`。
- 决策：`.mem/DOC-REVISIONS.md`；2026-11 历史：`.mem/archive/DOC-REVISIONS-2026-11.md`。
- 每日流水：`.mem/2026-12-01.md` ~ `.mem/2026-12-08.md`（2026-12-09 起见同目录后续日期文件，最新到 `.mem/2026-12-24.md`）。

