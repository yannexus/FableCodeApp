# FableCode 交接（当前状态）

> 只保留**当前基线、最近完成、未验证项和下一步**。2026-11 及更早的流水见
> [archive/HANDOFF-2026-11.md](archive/HANDOFF-2026-11.md)；逐日细节见 `.mem/YYYY-MM-DD.md`。
> 本文最后更新：2026-12-30。

## 1. 当前基线

- 仓库：`D:\IdeaProjects\FableCode`；当前分支 **`CompareBranches`**，HEAD `bb0cb83`（分支比较改为主区域并排 diff 页签），工作区有分支比较页签第一阶段交互完善（§2.134）、第二阶段视觉 / 可读性打磨（§2.135）与第三阶段功能增强（§2.136）未提交改动。`master` 停在 `4f0dd35`（落后 `fix` 15 个代码提交）。2026-12-27–29 的提交链（新 → 旧）：`04b95a1`（文件页签光学居中与思考视口整三行高度）、`bc62724`（会话列表浮动搜索与键盘导航）、`912c77d`（Agent 活动显示优化）、`9d19180`（打包脚本自动关闭命令窗口）、`277717c`（审查 P1–P4 修复）、`e1c3344`（思考总行三行滚动）、`b3e25b5`（大型壳类拆分）、`7af6c1d`（总行固定预留 3 行）、`ab3b907`（审查 P1–P5 修复）、`11c4506`（活动总行去统计）。
- 历史（2026-12-25 基线，保留备查）：`ui` 分支 HEAD `a47f7d5`（与 `origin/ui` 同步）；`master` 当时停在 `078b104`；`log` / `edit` / `gitui` 均已合并进历史（`6a91b6b`、`147c2b1`、`1bf76cb`）。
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

## 2. 最近完成（2026-12-16 至 2026-12-25）

> **历史归档**：§2.1–§2.99（2026-12-01 至 2026-12-16 的完成明细）见 [archive/HANDOFF-2026-12-early.md](archive/HANDOFF-2026-12-early.md)，只作追溯。


### §2.139 2026-12-31 Agent 浮层勾选显示在 ACP 标记前（工作区未提交）

- **变更**：`PopoverItem` 内容列顺序调整为图标、标题/描述、勾选、快捷键；Agent 选择浮层当前项从 `ACP ✓` 改为 `✓ ACP`（ACP 仍贴右对齐）。
- **测试**：`SessionPaneAgentTest` 增加勾选位于 ACP 之前的断言；`SessionPaneAgentTest`、`PopoverItemDescriptionTest`、`FPopoverActiveItemTest` 通过；真机走查未做。

### §2.138 2026-12-30 分支比较右侧改为单页统一 diff（工作区未提交）

- **变更**：按用户要求只把并排对比改为单页显示；移除 `SideBySideDiff` / `SideBySideDiffView`、Split / Unified 切换与相关样式 / 文案 / 测试，`BranchComparePane` 右侧固定用 `DiffLinesView` 渲染 unified diff。此前阶段一至三的 ref 切换、忽略空白、更多上下文、搜索高亮、差异导航、文件右键菜单、提交详情等能力保持不变。
- **测试**：`BranchComparePaneTest`（单页行数与高亮行号断言）、`I18nTest`、`AppCssGuardTest`、`WorkbenchGitGraphTest` 通过；`branch-compare` 预览截图确认单页排版。

### §2.137 2026-12-30 分支比较左栏贴边手柄与横向滚动（工作区未提交）

- **问题**：左栏使用独立 5px `FSplitter` 列导致视觉边框线距滚动条滑块约 4–5px、`FSplitter` 未设置节点光标（hover 不出现调整宽度样式），且左栏 `fitToWidth(true)` 无法横向滚动。
- **修复**：`BranchComparePane` 改用 `StackPane(sideScroll, sideHandle)`：4px 手柄贴面板右缘并设 `H_RESIZE` 光标，常态 1px 边框线、hover / 聚焦 / 拖动点亮，支持方向键与双击复位；手柄只覆盖 6px 滑块外侧 2px，余 4px 仍可拖动滚动条。左栏改 `bothDirections().fitToWidth(false)`，`side` 内容宽取自然宽与视口宽较大值，文件路径 / 提交主题不折行，超宽出现横向滚动条。`FSplitter` 构造时设置节点光标。
- **拖拽跟进**：真实拖拽时手柄会随宽度移动，若事件目标落到侧栏其他节点就不再收到 `MOUSE_DRAGGED`；按下时改在场景上挂 `MOUSE_DRAGGED` / `MOUSE_RELEASED` 过滤器（松手 / 窗口失焦清理），并去掉仅看 `isPrimaryButtonDown` 的跳过条件。另将 `sideWrap` 的 minWidth 与 prefWidth 同步（初始 260），否则两侧面板打开、中央区变窄时 HBox 会把侧栏压回 200px，拖动只看得到极小变化甚至看不出变化。
- **测试**：`BranchComparePaneTest` 新增手柄贴边 / 光标 / 拖拽（含目标离开手柄）、滚动条贴边、横向滚动条与内容位移断言；`FSplitterCursorTest` 补 hover 光标断言。

### §2.136 2026-12-30 分支比较页签第三阶段功能增强（工作区未提交）

- **任意 ref 比较**：`GitOperationsBase.isValidRef`（分支 / 标签 / 提交 hash / HEAD）+ `compareBranches` 的 `rev-parse --verify ref^{commit}` 校验替代本地分支列表校验；`readBranchDiff` / `readFileAtRef` / `readDiffAgainstRef` 同步放宽到合法 ref。`BranchComparePane` 基准 / 目标标签可点击弹出 `FPopover`（搜索框 + 分支 / 标签 / 提交分组 + 当前项勾选），选中另一侧自动交换；`WorkbenchFileTabs` 加载分支、标签与最近 40 条提交作为 ref 列表。
- **diff 选项与视图模式**：`readBranchDiff` 新增 `ignoreWhitespace`（`-w`）与 `contextLines`（`--unified=N`）重载；顶部新增 `FSegmentedControl` Split / Unified 切换、Ignore WS 与 More context 开关；统一模式复用 `DiffLinesView` 并补齐变更块导航与搜索高亮，切换模式不重读、切换选项重载当前文件。
- **文件操作与搜索**：diff 头新增复制路径按钮与搜索框（回车逐处定位、当前命中行 `.fx-search-hit` 高亮、无结果显示 No matches）；文件行右键菜单提供复制路径、打开 base / target 版本只读文件页签、打开工作区文件、打开 target 与工作区 diff 页签。数据层新增 `RefFileContent` / `readFileAtRef` / `readDiffAgainstRef`，`WorkbenchFileTabs` 新增 `openRefFileTab` / `openRefWorkingDiffTab`。
- **测试**：`GitM5Test` 新增 tag / commit ref 比较、`-w` / context、按 ref 读文件与工作区 diff；`BranchComparePaneTest` 新增 ref 浮层与切换、选项重载、统一模式、搜索高亮、文件菜单回调与预览端到端（共 12 项）；`DiffLinesView` 补导航 / 搜索高亮；定向测试、`scripts/check-i18n.ps1` 与 `branch-compare` 预览截图通过；真机走查未做。

### §2.135 2026-12-30 分支比较页签第二阶段视觉与可读性打磨（工作区未提交）

- **行内差异**：`SideBySideDiff.inlineDiff` 对配对的修改行做词级差异（空白 / 单词 / 标点 / 单个 CJK 字符切分，先裁公共前后缀再做 LCS，合并相邻同类片段，超长行回退整段标记）；`SideBySideDiffView` 的左右正文改为 `TextFlow` + `Text` span，修改行的变化片段分别挂 `.fx-sbs-inline-del`（危险色）与 `.fx-sbs-inline-add`（成功色），不改字重以免影响列宽测量；已补 TextFlow 跨段拖选复制测试。
- **侧栏与版式**：顶部摘要拆成 ahead / behind 两个徽章（`UI_GIT_COMPARE_AHEAD_BADGE` / `UI_GIT_COMPARE_BEHIND_BADGE`）；两侧独有提交与变更文件三组改为点击折叠并保留折叠状态；侧栏改用框架 `FSplitter`（200–440px，默认 260）替换固定边框；hunk / note 文本统一占位色，分组头增加 hover 与折叠箭头。
- **测试**：`SideBySideDiffTest` 新增行内词级 / 插入 / 中文 / 相同文本用例；`SideBySideDiffViewTest` 新增行内 span 着色与 TextFlow 选区复制用例；`BranchComparePaneTest` 新增徽章、分组折叠持久化与侧栏宽度边界用例。定向测试与 `branch-compare` 离屏预览截图通过；长行自动换行未实现，保留横向滚动与切文件复位；真机走查未做。

### §2.134 2026-12-30 分支比较页签第一阶段交互完善（工作区未提交）

- **数据层**：`GitBranchCompare.changedFiles` 从路径列表升级为 `ChangedFile(path, status, additions, deletions)`；`GitBranchOperations.compareBranches` 改跑 `git diff --name-status -M` 与 `--numstat -M`，复用 `GitOperationsBase.parseFileChanges`，补齐 A/M/D/R 状态、增删行数与二进制判定。
- **加载与侧栏**：`BranchComparePane` 引入请求序号丢弃过期 diff / 比较结果；切文件复位 diff 滚动并自动把选中文件滚入侧栏视口；内容区区分加载 / 空 diff / 二进制 / 截断 / 失败状态。侧栏文件行显示状态徽标、`+n/-n` 与分组计数。
- **工具条与差异导航**：顶部改为分支标签 + 交换 base/target + 刷新；差异头显示路径、状态、增删统计与上一处 / 下一处差异跳转（`SideBySideDiff.changeStarts` 划分连续变更块，`SideBySideDiffView` 按行滚动定位并按边界禁用按钮）。
- **提交入口**：侧栏独有提交行可点击打开 `CommitDetailPane` 提交详情页签（复制短 hash）；详情内双击文件走 `WorkbenchFileTabs.openCommitDiffTab(hash, path)` 复用提交内 diff 页签。
- **测试**：新增 `BranchComparePaneTest` 5 项（状态统计与导航、过期结果与滚动复位、交换刷新、提交点击、预览端到端），扩展 `SideBySideDiffTest`、`SideBySideDiffViewTest`、`GitM5Test`；定向回归、`scripts/check-i18n.ps1`、fableui 样式测试与 `branch-compare` 离屏预览截图通过；真机走查未做。

### §2.133 2026-12-30 新分支推送不再沿用 master 远端与账户，改为每次手动设置远端（工作区未提交）

- **需求**：取消新建分支后手动推送时沿用 master / main 远端地址和账户信息的设定，改为每次都要手动设置远端。
- **推送分流**：`WorkbenchGitRemoteActions.performGitOperation` 对无 upstream 的 push 不再走 `canAutoPublishToOrigin` 直推 origin（删除该助手及旧测试），也不再调用 `defaultPublishRemote`，统一回到 `requestPublishBranch(root, commits)` 弹发布对话框；有 upstream 的普通推送不受影响。
- **发布对话框**：`WorkbenchGitPublishActions.requestPublishBranch` 每次都显示空白 URL 输入框（不预填 master 远端），HTTP(S) 远端必须重新填写 `Username` + `Password or token` 才能确认（无「留空用本机已存凭据」）；`CredentialFields.complete()` 校验两格齐全合法。手动 URL 通过 `GitService.ensureRemoteForUrl` 解析：已有远端 URL 相同则复用其名，否则新增唯一命名远端（无 `origin` 用 `origin`，已有 `origin` 则从仓库名派生并避让重名），不修改 master 的 `origin`，再 `push -u` 绑定当前分支。文案 `ui.git.publish.url_subtitle` / `credential_note` / `credential_incomplete` 同步更新。
- **测试**：`GitPublishBranchTest` 新增 `ensureRemoteForUrlReusesExistingRemoteWithSameUrl`、`ensureRemoteForUrlAddsUniqueRemoteForDifferentUrl`（验证不改 origin、能 push -u 绑定新远端）；`GitPublishBranchTest`、`I18nTest` 通过；移除 `WorkbenchGitPushAutoPublishTest`；真机走查未做。

### §2.132 2026-12-30 文件树支持新建文件与新建文件夹（`463dd0a` 已提交）

- **数据层**：`WorkspaceFileOps.create(root, targetDir, name, directory)` 校验目标目录（必须在工作区内且已存在）与合法名称（`isValidName`），同名不覆盖返回 `NAME_TAKEN`，分别用 `Files.createFile` / `Files.createDirectory` 创建空文件或空文件夹并返回相对路径；`WorkspaceService.createPath` 委托并记录日志、清目录缓存。
- **菜单与回调**：`FFileTree` 新增 `setOnNewFile` / `setOnNewFolder`（参数为目标目录相对路径）；行右键菜单标题下固定给 `New File…` / `New Folder…`（目录行→该目录，文件行→父目录），空白处右键菜单始终给这两项（有可粘贴内容时再加分隔线与 `Paste`）；`WorkspacePanelView` 与 `Workbench` 完成回调接线。
- **对话框**：`Workbench.createWorkspaceEntry` 弹 `FxDialog`（`MEDIUM`、ACCENT）输入框实时校验名称，后台执行；失败按 `INVALID_NAME` / `NAME_TAKEN` / `INVALID_TARGET` / `IO_FAILED` 给 error 通知，成功静默、展开目标目录、刷新工作区并选中新条目。
- **测试**：`WorkspaceFileOpsTest` 新增新建文件 / 文件夹、冲突校验与 `WorkspaceService` 委托用例；`FFileTreeInteractionTest` 覆盖各入口目标目录参数并更新空白菜单项数；`WorkbenchWorkspacePasteTest` 新增 `createFileAndFolderEndToEnd` 端到端用例；`WorkspaceFileOpsTest`、`FFileTreeInteractionTest`、`FFileTreeCompactTest`、`WorkbenchWorkspacePasteTest`、`WorkspacePanelTest`、`I18nTest` 通过，`scripts/check-i18n.ps1` 通过；真机走查未做。

### §2.131 2026-12-30 控制台复制快捷键不再把按键输入进终端（`463dd0a` 已提交）

- **问题**：`TerminalCanvas` 只识别 `Ctrl+Shift+C` / 有选区 `Ctrl+C` / `Ctrl+Insert`，且只消费 `KEY_PRESSED`；有选区时按 `Ctrl+R` 仍落到 `modifierChar` 编码为 `0x12`（`^R`）写进 Shell，复制时平台 / 输入法补发的 `KEY_TYPED` 也可能漏进 PTY。后续验证发现 Windows / PowerShell 下 `Ctrl+Alt+字母` 会编码为 `ESC + 控制字符`，PSReadLine 把 `^Q` / `^R` 当作字面量写进命令行（真实 ConPTY 探针已复现）。**最终根因（真实 Robot 按键驱动 `TerminalCanvas` 复现）**：`modifierChar` 对 `event.getText()` 为空的控制键会回退到 `KeyCode.getChar()`，而 JavaFX 把 CONTROL/ALT 的虚拟键码当字符返回——单独按 **Ctrl** 发送 `0x11`（PowerShell 显示 `^Q`），单独按 **Alt** 发送 `ESC+0x12`（显示 `^R`），用户连续按 Ctrl、Alt 就得到 `^Q^Q…^R^R…`。
- **修复**：复制支持 `Ctrl+Shift+C`、有选区 `Ctrl(+Alt/Shift)+C`、`Alt+C`（有选区）、`Ctrl+Insert`、macOS `Cmd+C`；粘贴支持 `Ctrl+Shift+V`、`Ctrl+V`、`Cmd+V`、`Shift+Insert`。所有已在 `KEY_PRESSED` 消费的按键（快捷键、特殊键、Ctrl / Alt 控制字符）记录 `suppressedTypedCode`，在抬起前吞掉后续一次或多次补发的 `KEY_TYPED`（`KEY_RELEASED` / 失焦 / 下一次其它按键清理）；有选区时 `Ctrl(+Shift/Alt)+R` 按复制处理不再发送 `0x12`，无选区时 `Ctrl+R` 保持历史反向搜索；`Ctrl+Alt+字母` 直接吞掉不发送，避免 PowerShell 输出 `^Q` / `^R` 字面量。**补修**：`handleKeyPressed` 开头直接消费 `KeyCode.isModifierKey()`（Ctrl / Alt / Shift / Meta / AltGr 等），`modifierChar` 拒绝修饰键并过滤 `Character.isISOControl` 的 `KeyCode.getChar()` 回退值，杜绝单按修饰键产生控制字符。
- **测试**：`TerminalCanvasTest.copyShortcutsDoNotLeakKeysToTerminal` 覆盖各复制快捷键零字节、补发多次 typed 被吞、选区 Ctrl+R 复制、无选区 Ctrl+R 仍发 `0x12`、`Ctrl+Alt+Q/R` 零字节、`Ctrl+Alt+C` 复制、单独按 Ctrl/Alt/Shift/AltGr/Meta 零字节；真实 Robot 探针验证 `Ctrl+Alt+Q/R` 零字节（临时探针已删）；`TerminalCanvasTest`、`TerminalConsoleViewTest`、`TerminalKeyEncoderTest` 通过；真机走查未做。

### §2.130 2026-12-30 会话字体设置合并为单正文字体 + 中文回退微软雅黑（`a2ddbec` 已提交）

- **需求**：应用也用于非编码办公任务，不再区分 Body font 与 Code font，只保留一套 Body font + Body size；会话内正文、代码块、行内代码、工具总行、活动行、状态行等全部共用；中文字形缺失时自动回退到 `Microsoft YaHei`。
- **实现**：`AppSettings.Fonts` 从 5 字段简化为 `(bodyFamily, bodySize, smoothing)`；旧 `settings.json` 的 `monoFamily` / `monoSize` 忽略；`EditorFont.resolvedFamily` 改继承正文族。`SessionFontStyles` 用 `ALL_TEXT_SELECTORS` 将所有会话文本选择器统一到正文族与字号（表头 / 系统提示小一档 `max(10, bodySize-1)`），删除 MONO_SELECTORS 与 mono 生成逻辑；`FontCatalog` 新增 `supportsCjk(family)`（AWT `canDisplay` 检测 + 缓存）与 `CJK_FALLBACK_FAMILY = "Microsoft YaHei"`，`SessionFontStyles.resolvedFamily` 对不含 CJK 的字体族整体回退微软雅黑（JavaFX CSS 不支持字体栈逐字回退；无微软雅黑或空族名则走系统逻辑字体）。`EditorFontStyles` 空族名继承带同样回退的会话正文族。
- **清理**：删除上一版 `CjkRuns` 与 `.f-message-inline-code-cjk` 拆段逻辑，`FMessageBody` / `FMessageTable` 行内代码恢复单个 `Text`；`components.css` 移除行内代码 12.5px/12px 字号，只保留强调色；`FMessageBody.INLINE_CODE_LIFT` 改为 0（单字体同字号共用基线）；Appearance 页删除 Code font / Code size 控件与相关 i18n 键，旧 mono 字段不再生成；正文字号 / 编辑器字号 / 行高输入框补稳定 id 供测试定位。
- **测试**：`FontCatalogTest` 更新为单正文字体断言，新增 `nonCjkBodyFontFallsBackToMicrosoftYaHei`、`summaryActivityAndInlineCodeShareSingleBodyFont`；`AppSettingsFontsTest`、`SettingsStoreTest`（含旧 mono JSON 兼容）、`SettingsPagesTest`、`FilePaneTest`、`InlineCodeVerticalAlignTest`、`FMessageBodyListTest`、`FMessageTableTest`、`ConversationActivityTest`、`CssIntegrityTest`、`I18nTest` 定向回归通过；真机走查与全量测试未做。

### §2.129 2026-12-30 SessionView 选区小间隙桥接（`58dfe7b` 已提交）

- **问题**：`SessionView` 同一消息正文内换行本身连续，但跨段落 / 列表项 / 标题选取时，布局 padding 与项间距形成的小空白未被选区蓝底覆盖，看起来是一条条横向断带。
- **修复**：`FTextSelection` 新增可选 `bridgeGaps(maxGap)`（默认关闭）；同一个宿主 Path 内，相邻直线选区带垂直间隙 ≤ 阈值且水平范围有交叠时，在交叠区间内补桥接矩形，上下边界吸附设备像素并与原带重叠 1px。`ConversationView` 启用 `bridgeGaps(12)`；超过阈值、水平错开的带以及跨消息间距保持断开。
- **测试**：`FTextSelectionTest` 新增 `bridgesSmallVerticalGapBetweenOverlappingBands`、`doesNotBridgeLargeGapOrDisjointBands`、`conversationSelectionBridgesParagraphGaps`；`FTextSelectionTest` 26 项通过。

### §2.128 2026-12-29 代码 / diff 多行选区带横向断裂修复（`1f6dd22` 已提交）

- **问题**：`CodeLinesView` 与 `DiffLinesView` 多行拖选时，行内选区带按字体行高 +2px 计算（Diff 甚至明显小于行高），相邻选中行之间露出横向暗缝。
- **修复**：`FTextSelection` 新增 `bandRows(rowHeight, originY)`：固定行高视图按行网格铺满整行高度，并把上下边界吸附到设备像素网格，相邻选中行共用同一条像素边界（无暗缝也不因半透明重叠产生亮缝）。`CodeLinesView` / `DiffLinesView` 在布局时配置 `bandRows(rowHeight/ROW_HEIGHT, 0)`（选区图层挂在每行 HBox 上，行内坐标从 0 起）。
- **测试**：新增 `FilePaneTest.multiLineSelectionBandsTouchWithoutVerticalGap`、`DiffPaneTest.multiLineSelectionBandsTouchWithoutVerticalGap`；更新固定行高选区带高度断言；`FilePaneTest`（26）、`DiffPaneTest`（12）通过。

### §2.127 2026-12-29 审查 04b95a1 的 P2–P3 修复（工作区未提交）

- **P2 选区带**：核实 `FTextSelection` 对 TextFlow 子 span 统一按 `flow.getRangeShape` + `flow.localToScene` 计算选区带，子 span 的 `translateY` 不参与映射，因此不会出现高低台阶；新增 `FilePaneTest.selectionBandStaysUniformWithOpticallyShiftedSpans` 锁定「带子顶/底一致且覆盖平移括号」并删除 `ToolGroupViewTest` 直接改写视口 Label 文本的做法，改用独立探针 Label 测量三行字高。
- **P3 文档同步**：基线更新到 HEAD `04b95a1` / `origin/fix` 落后 2 个提交；§2.125 / §2.126 标为已提交；删除重复的旧 §2.124，保留浮动筛选浮层版本并标 `bc62724`；`.agents/TODO.md`、`.mem/2026-12-29.md` 同步提交状态。
- **验证**：`FilePaneTest`（25）、`ToolGroupViewTest`（11）、`LineNumberColumnTest`、`DiffPaneTest`、`I18nTest` 通过；`scripts/check-i18n.ps1` 通过。

### §2.126 2026-12-29 思考视口固定整三行高度消除顶部旧行残影（`04b95a1` 已提交）

- 现象：思考滚动到位后视口上沿仍露出上一行文字底部的细条。原因：`reservedSummaryHeight` 为视觉余量额外加了 2px，`syncThinkingGeometry` 直接把按钮内容高度（三行字高 + 2px）当作视口高度，底部锚点落在行中间，顶部露出 2px 上一行下沿。
- 修复：`ToolGroupView.syncThinkingGeometry` 把思考行与视口高度设为 `min(按钮内容高度, summaryLineHeight × 3)`，即整三行字高；视口高度不变时仍不重复触发布局，总行预留高度与不抖动约束保持不变。
- 测试：新增 `ToolGroupViewTest.thinkingViewportHeightMatchesExactThreeTextLines`，断言视口高度等于三行字高且底部目标偏移是行高的整数倍；`ToolGroupViewTest`、`ToolGroupMotionTest`、`ToolSummaryTest`、`ConversationActivityTest` 通过。

### §2.125 2026-12-29 文件页签代码行光学垂直居中修复（`04b95a1` 已提交）

- **问题**：`FilePane` / `CodeLinesView` 行内仍有大写字母、符号、中文、emoji 在行内视觉偏高或偏低。根因是 `HBox CENTER_LEFT` 只居中 `TextFlow` 度量盒，未对齐字形墨迹中心；不同回退字体（CJK / emoji）与主字体的墨迹中心也不一致。
- **修复**：`CodeLinesView.updateFontMetrics` 用离屏 `Text`（`TextBoundsType.VISUAL`）测量当前字体 `H` / `x` 的墨迹中心作为主字体光学中心，并测量中文 / emoji / 数字 `0` 的墨迹中心；布局时 `Row.applyOpticalShift` 把代码 `TextFlow` 平移到「行高中心 − 光学中心 − 实际基线」，行号数字单独按 `0` 的墨迹中心对齐行中心。`withFallbackShifts` 把 CJK / 全角与 emoji / 杂项符号拆成独立 `Text` span 并施加 `translateY` 修正；括号类高符号 `()[]{}` 单独对齐小写 x-height 墨迹中心，避免比正文明显偏高。字体 / 字号变化后自动重算并重绑行。
- **测试**：`FilePaneTest.rowOpticalCentersAlignTextFallbackGlyphsAndLineNumber` 覆盖行号、大写 / 小写主字体、中文、emoji 与括号墨迹中心；`FilePaneTest`（24）、`LineNumberColumnTest`（2）、`DiffPaneTest`（11）、`I18nTest` 通过；`scripts/check-i18n.ps1` 通过；未跑全量测试与真机走查。

### §2.120 2026-12-29 大型壳类拆分（`b3e25b5`，本地已提交未推送）

- **Git 层：** `GitService` 保留公共 API、记录 / 枚举与包内测试钩子，命令执行与共用工具集中到 `GitOperationsBase`，读 / 分支 / 工作区 / 远端 / 提交 / stash 与 tag 操作拆到 `GitReadOperations` / `GitBranchOperations` / `GitWorkspaceOperations` / `GitRemoteOperations` / `GitCommitOperations` / `GitStashTagOperations`，门面统一委托。
- **Git UI：** `WorkbenchGitActions` 保留宿主接线与 `gitKeyedFailure` / `canAutoPublishToOrigin` 静态钩子委托，公共写门禁在 `WorkbenchGitSupport`，分支 / 远端 / 发布 / 暂存 / stash / tag 操作拆到对应助手。
- **Workbench 会话：** 会话页签生命周期、列表索引、后台会话、重命名 / 删除 / 归档与恢复移到 `WorkbenchSessions`；`Workbench` 保留 `sessionsOfWorkspace` / `belongsToWorkspace` / `orderSessionIds` 等包内钩子委托。
- **会话页与控制器 / ACP / 会话视图：** `SessionPane` 的引用卡片与 Markdown 引用编解码移到 `SessionQuoteStrip`，待发队列面板移到 `SessionQueuePanel`；`AcpSessionService` 拆出认证、失败映射、模型选项解析、权限、提问、选择恢复 / 支持与更新映射；`ConversationView` 拆出条目渲染、行、行度量、滚动几何 / 追踪与虚拟化皮肤；`SessionController` 拆出事件泵、请求映射、工具模型与转写持久化。`ConversationScrollWidthTest` 的断言同步为 `ConversationVirtualSkin`。
- **验证：** `com.fablecode.git.*Test`、`com.fablecode.acp.*Test`、`com.fablecode.ui.conversation.*Test`、`com.fablecode.ui.shell.Workbench*Test`、`SessionController*Test`、`SessionPane*Test` 等定向回归共 621 项全部通过（0 失败 / 6 跳过）；已提交为 `b3e25b5`；未跑全量测试与真机走查。

### §2.121 2026-12-29 思考总行三行滚动与普通摘要单行（`e1c3344`，本地已提交未推送；高度策略由 §2.122 修订）

- `ToolGroupView` 区分状态高度：思考态固定 3 行并使用新增 `ToolThinkingViewport` 三行滚动视口，追加推理文本时从当前偏移平滑向上滚到底部锚点，文本替换 / 视口尺寸变化直接对齐，清空、隐藏或离开场景停止动画并复位；普通活动摘要固定单行，换行与连续空白折叠为空格，超长由按钮省略号截断。
- `ToolSummary.normalizeTarget` 折叠目标中的换行 / 制表符，保证多行命令不再撑开总行摘要；总行高度继续由 `ToolGroupView` 在 Java 中管理，CSS 只保留字体与颜色、不声明高度。
- 测试：`ToolGroupViewTest` 更新为普通摘要单行 / 思考三行滚动与追加滚动动画断言；`ConversationActivityTest` 同步多行命令摘要断言；`ToolSummaryTest` 增加多行目标折叠用例；conversation 与相关 shell 定向测试 116 项通过（0 失败）。

### §2.123 2026-12-29 Agent 活动显示优化（方案 A + 审查修复，`912c77d` 本地已提交）

- **底部活动行**：运行工具显示 `动作 + 当前目标`（`Editing src/Main.java...`，目标折叠空白 / 上限 80 字符；路径类保留尾部、命令类保留头部；无目标回落分类短语）；`Waiting...` 改为 `Preparing...`；纯排队显示 `Queued <目标>...`，等待审批显示 `Waiting for approval: <目标>`；行尾新增独立经过时间标签（`0s` 每秒刷新，`12s / 1m 05s / 1h 02m`，活动隐藏 / 离场停表，重新显示时立即刷新；更新不重置扫光也不触发跟底）；`ui.agent.status.*_target` 文案同步两份 bundle。
- **当前工具一致性**：`ToolSummary.activeTool` 改为公开并作为唯一选择规则（最后一个 `RUNNING`）；`SessionToolModel.currentActivity` 共用该规则，无运行中工具时才回退 `QUEUED` / `WAITING_APPROVAL`；`SessionController.syncActivity` 改用 `currentActivity()`。
- **分项行**：失败 / 取消显示语义状态词（`Failed` 危险色 / `Cancelled` 中性色）；命令 / 子代理或 ≥1 秒操作显示耗时，编辑行 `+N -N` 优先；行尾元信息统一右对齐分组；`sameRow` 纳入耗时避免漏重建。
- **思考滚动稳定性（审查修复）**：移除 `SessionController` / `ToolGroupView` 的 4000 字符截头窗口，当前推理段保留完整文本（`SessionToolModel.appendThought` 不再删除头部），追加时只靠 `translateY` 滚动、不再每帧重排换行起点；`ToolThinkingViewport.slideStartOffset` 保证滑动追加起点不小于当前偏移，不再先向下回跳再向上滚。`ToolGroupViewTest.longThinkingKeepsFullTextAndScrollsMonotonically` 覆盖长文本保留与偏移单调性。
- **思考流式性能（审查修复 3+4）**：`ToolGroupView.normalizeThinking` 改为单趟字符扫描（去 split / 正则），`setThinking` 对相同文本直接跳过；按钮文本 / 无障碍文本改用 300 字符单行短预览（`thinkingPreview`），不再每帧写入完整长文本；`syncThinkingGeometry` 仅在宽高变化时更新并 `requestLayout`。`ToolThinkingViewport.animateTo` 去掉 90ms / 520ms 上下限，改为固定速度连续追底（`scrollMillis(distance) = distance / 0.22`）。
- **测试**：`ToolGroupViewTest`（10）、`ConversationActivityTest`（23）、`SessionActivityPhaseTest`（5）、`SessionSubagentStatusTest`（2）、`SessionChromeStatusTest`（2）、`I18nTest` 通过；`scripts/check-i18n.ps1` 通过。

### §2.124 2026-12-29 会话列表搜索改为浮动筛选浮层（`bc62724` 已提交）

- 用户反馈原会话列表顶部搜索条过丑、占满列表垂直空间且输入后看不到搜索结果，要求参考 Git 提交图搜索。根因：旧实现把 `FFlex` 搜索条与 `FScrollPane` 放进 `StackPane`，`FFlex` 默认最大高度无限而被拉伸到宿主全高并盖住列表。
- `SessionsPanelView` 移除叠加搜索条，改为与 `GitGraphPane` 一致的 `FPopover` 浮动筛选浮层（锚定头部搜索按钮下方，宽 300，单行搜索框 + 清空按钮）；列表直接占据全部可用高度。输入即时过滤，结果在下方列表可见；点外部 / Esc 收起浮层但保留过滤并高亮搜索按钮，清空按钮清除过滤并恢复归档展开态。
- `Workbench.showLeftPanel` 复用 `SessionsPanelView.searchTool()` 头部按钮；新增 `ui.session.search_clear` 文案与 `.fx-session-search-panel` / `.fx-session-search-tool.filter-active` 样式；更新 `SessionSearchTest` 与 `WorkbenchActivityBarTest`（按 tooltip 定位新建会话按钮）。
- 验证：`SessionSearchTest`（4）、`SessionMultiSelectTest`（3）、`WorkbenchActivityBarTest`（9）、`WorkbenchSessionTabRestoreTest`（5）共 21 项通过；`scripts/check-i18n.ps1` 通过；未跑全量测试与真机走查。

### §2.122 2026-12-29 审查 P1–P4 修复（`277717c`，本地已提交未推送）

- **P1 滑动窗口滚动**：`ToolThinkingViewport` 识别缓冲截头后的滑动窗口（旧文本后缀与新文本前缀重叠，提取实际新增片段），按新增片段高度计算滚动距离，思考超过 4000 字符后仍保持向上滚动动画，不再退化为瞬间跳转；`ToolGroupViewTest.slidingThinkingWindowStillAnimatesScroll` 覆盖。
- **P2 总行固定预留高度**：所有状态（思考 / 工具 / 完成）统一预留 3 行高度，普通活动摘要仍只渲染单行并由省略号截断，思考态使用 3 行滚动视口；状态切换不再改变总行高度，消除滚动条贴底跟随时整页上下位移；更新 `ToolGroupViewTest` 高度断言与 `docs/UI_DESIGN.md`。
- **P3 文档状态同步**：更新 `docs/HANDOFF.md` 基线（HEAD `e1c3344`、领先 5 个提交）、§2.119 / §2.121 状态、`.agents/TODO.md` 与 `.mem/2026-12-29.md` 的已提交 / 未提交标记。
- **P4 小修**：思考原文保留段落换行（`ToolGroupView.normalizeThinking`，视口内换行展示，按钮文本仍单行）；`ToolSummary.activeText` 截断长目标时避免切开 UTF-16 代理对；同步 `ToolGroupView` 类与高度注释。
- **验证**：定向回归 `ToolGroupViewTest`（9）、`ToolGroupMotionTest`（5）、`ToolSummaryTest`（8）、`ConversationActivityTest`（22）、`ConversationToolSegmentTest`（3）、`I18nTest` 通过；`scripts/check-i18n.ps1` 通过；未跑全量测试与真机走查。

### §2.119 2026-12-29 总行固定预留 3 行高度（`7af6c1d`，本地已提交未推送；§2.121 曾改为按状态切换，§2.122 恢复统一预留）

- 用户反馈总行仍会因多行内容导致 `SessionView` 抖动，且不限于思考内容。`ToolGroupView` 不再区分普通态 24 与思考态 3 行：所有状态统一预留固定 3 行高度（按当前字体行高 + 内边距计算，CSS 不声明高度），总行始终允许换行，超出预留区域裁切；字体变化时按新字体重算一次。
- 这样思考开始 / 结束、运行中工具目标、完成摘要或其他多行内容都不会改变总行高度，虚拟布局总高不变，滚动条贴底时也不再上下抖动。
- 测试：`ToolGroupViewTest` 更新固定高度断言并新增 `reservedSummaryHeightStaysFixedForMultilineToolContent`（多行工具目标 / 思考切换 / 完成摘要高度一致）；`ConversationActivityTest` 同步总行去统计化与换行断言。

### §2.118 2026-12-29 审查 P1–P5 修复（`ab3b907`，本地已提交未推送）

- **P1 恢复页签兜底**：`Workbench.showFileTab` 在 `select=false` 添加恢复文件页签后，若此时 `tabBar.selectedId() == null`（上次激活的是不持久化页签且没有可恢复会话），自动兜底选中该文件页签，避免中央区停在「No tabs open」空态；已选中会话页签时不会抢焦点。新增 `WorkbenchSessionTabRestoreTest.startupWithOnlyFileTabsSelectsFallbackFileTab`。
- **P2 总行高度单一来源**：删除 `components.css` 中 `.f-tool-summary` 的 `-fx-min-height / -fx-pref-height / -fx-max-height`（消除与代码的双声明）；`ToolGroupView` 改为纯 Java 管理总行固定高度（普通 24、思考态固定 3 行），仅在状态切换或字体导致高度变化时写一次 `min/pref/max`，不再每个思考分片构造内联样式；`ToolGroupViewTest` 断言不使用内联样式并通过带真实样式表的固定高度回归。
- **P3 批量删除取消后保留选区**：`SessionsPanelView.setOnDeleteMany` 改为 `Function<List<Session>, Boolean>`，返回 `true` 表示已同步确认执行、面板立即清空多选；返回 `false` 表示异步确认，取消时保留高亮。`Workbench.requestDeleteSessions / requestDeleteSession` 在确认按钮回调里调用 `sessionsView.clearMultiSelection()` 后再删除；`SessionMultiSelectTest` 覆盖同步清空与异步保留 / 显式清空。
- **P4 旧长文件名复制路径**：`SessionTranscriptStore.snapshotPath` 复用 `existingFile`，旧版 64 位长文件名尚未迁移时返回真实存在的旧路径，短名存在时优先短名，都不存在回退规范短名路径；`SessionTranscriptStoreTest.snapshotPathPrefersExistingLegacyFileUntilMigration` 覆盖。
- **P5 文档同步**：移除 `docs/UI_DESIGN.md` 中与已删除总行统计冲突的 `汇总计数为 fetched N resources`，并补充总行高度单一来源说明；同步本文件、`.mem/2026-12-28.md`、`.mem/2026-12-29.md` 与 `.agents/TODO.md`。

### §2.117 2026-12-27–28 多选整理、显示名、内存优化与工具总行（`0807166`–`11c4506`）

- **静默回放与拒绝提示（`0807166`）**：`AcpSessionService` / `AcpPromptResult` 补齐 `prompt_refused` 分类与提示；`ConversationView` 按当前时间自适应显示消息时间（当天 `HH:mm`、同年 `MM-dd HH:mm`、跨年 `yyyy-MM-dd HH:mm`），快照保留时间；文件树支持加入 `.gitignore`。
- **Agent 显示名与回合耗时（`6c1efe3`、`47348bd`、`f25eba1`）**：会话消息显示配置的 Agent 名称并显示回合耗时；修改 Agent 显示名后已有会话实时刷新；新增用户消息显示名设置并实时刷新会话（`SessionUserAliasTest`）。
- **内存优化与快照短文件名（`c40accf`）**：本地会话快照改为 gzip 紧凑写入，文件名从 64 位完整 SHA-256 改为 16 位短名并兼容旧长名迁移；旧长名在读取或启动迁移时就地迁到短名；读入时按会话预算裁剪旧工具详情（`ToolDetailBudget`），图片附件按需加载；目录列举缓存与附件存储优化。
- **会话列表多选（`abbf7d3`）**：`SessionsPanelView` 支持 Ctrl / Shift 多选与批量归档 / 删除，`SessionIndex` 批量归档，`SessionMultiSelectTest` 覆盖；批量删除确认一次。
- **活动总行去统计化与思考态固定高度（`11c4506`）**：`ToolSummary` 不再显示分类计数 / 文件数 / `+N -M`；思考态总行在固定 3 行高度内展示约 360 字符尾部推理文本，超出裁切，不再随分片改变高度导致底部跟随时页面抖动；恢复页签在异步加载完成后不再抢走已激活的会话页签。

### §2.116 2026-12-28 工程质量加固：最小 CI、上帝类拆分、ACP 异常测试、文档瘦身与诊断包导出

- **最小 CI**：新增 `.github/workflows/ci.yml`（`windows-latest` + JDK 25 temurin + `mvn -B test` + `scripts/check-i18n.ps1`）；顺带把 `Workbench.java` 预览场景里 `UI_PREVIEW_COMPOSER_QUOTE_REPLY` 的硬编码文案收进 i18n，静态扫描通过。
- **上帝类拆分（小步、行为不变）**：`AcpSessionService` 的纯静态工具调用解析提取为 `AcpToolCallParser`（-520 行），`GitService` 的 `parseStatus`/`parseBranch` 提取为 `GitStatusParser`（-56 行）；原包内测试钩子保留为委托门面，`AcpToolCallParseTest` / `GitReadStatusTest` / `GitPublishBranchTest` 全绿。
- **ACP 异常路径测试**：`AcpSessionServiceTest` 新增 3 例——Agent 崩溃（stdout EOF）产生唯一 Failed 终态、parse error 重发一次后失败、在途回合/取消窗口切换权限芯片回填解除 pending。
- **文档瘦身**：`docs/HANDOFF.md` §2 早期流水（§2.1–§2.99，2026-12-01 至 12-16）归档到 `docs/archive/HANDOFF-2026-12-early.md`，主文档从 2108 行收敛到 424 行并链接归档，历史不丢失。
- **诊断包导出（阶段 B 收口）**：新增 `DiagnosticsExporter` 生成 zip（环境信息、脱敏 `settings.json`、最近日志尾部裁剪、丢弃计数与 WARN/ERROR 摘要），导出前统一过 `LogRedactor`、不含工作区源码；`WorkbenchLogsView` 增加下载按钮，`Workbench.exportDiagnostics` 弹保存对话框；新增 `DiagnosticsExporterTest` 两例验证 zip 结构、脱敏与无源码泄露。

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

## 3. 当前未验证 / 风险

- **12-29 审查 P1–P4 修复已提交未推送**：提交 `277717c`（见 §2.122）：长思考超过 4000 字符后仍保持滚动动画；总行所有状态统一预留 3 行高度、普通摘要只显示单行，消除思考 / 工具 / 完成切换时的整页位移；文档状态同步与 P4 小修。定向回归通过但未跑全量测试与真机走查。
- **12-27–29 改动未真机走查**（§2.117–§2.122）：会话列表 Ctrl / Shift 多选与批量删除 / 归档（含批量删除确认取消后保留多选）；总行在滚动条贴底时持续刷新（思考 / 工具 / 完成）不上下抖动，所有状态统一预留 3 行高度，思考态在三行视口内向上滚动且超过 4000 字符仍平滑滚动，普通活动摘要只显示单行；思考态保留推理段落换行；重启恢复页签时脚本文件不抢占会话页签、仅有文件页签时兜底激活；旧长文件名快照未迁移时「复制会话路径」指向真实存在的文件。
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

1. 真机验收 12-27–29 改动（§2.117–§2.118）：多选整理与批量删除取消保留选区、思考态贴底不抖动、恢复页签兜底 / 不抢占、旧快照路径复制；以及此前四条线（§2.112–§2.115）：文本编辑 / 保存与脏页签确认、文件编辑器字体与光标、文件树紧凑目录链、设置页精简与延迟创建、日志抽屉 / 清理 / 第三方桥 / 启动退出观测、活动栏拖拽排序（见 §3 顶部）。
2. 分支收尾：当前 `fix` 分支领先 `master` 9 个提交（`0807166`–`ab3b907` 及本地总行预留高度修复）；真机验收通过并提交本地修复后合并并推送 `master`。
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
- 排查：`docs/HARD-BUGS.md`（HB-001–HB-109）；12 月早期完成流水：`docs/archive/HANDOFF-2026-12-early.md`。
- 当前待办：`.agents/TODO.md`；历史待办：`.agents/archive/TODO-2026-11.md`。
- 决策：`.mem/DOC-REVISIONS.md`；2026-11 历史：`.mem/archive/DOC-REVISIONS-2026-11.md`。
- 每日流水：`.mem/2026-12-01.md` ~ `.mem/2026-12-08.md`（2026-12-09 起见同目录后续日期文件，最新到 `.mem/2026-12-29.md`）。

