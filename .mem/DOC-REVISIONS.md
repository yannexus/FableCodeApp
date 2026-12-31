# FableCode 设计决策记录

> 2026-12 起只保留**仍然影响实现**的决策；每条写清「改了什么 / 理由 / 权衡 / 日期」。
> 2026-11 及更早的决策原文见 [archive/DOC-REVISIONS-2026-11.md](archive/DOC-REVISIONS-2026-11.md)。
> 新条目加在最上面；正文规则已合并进 `docs/DESIGN.md` / `docs/UI_DESIGN.md`，这里不再重复整段规格。

## 2026-12-31 — 本地会话快照改为标准 UTF-8（无 BOM）明文 JSON

- **改了什么**：`SessionTranscriptStore.save` 不再使用 gzip 压缩，改为直接写入无 BOM 的 UTF-8 紧凑明文 JSON；`openSnapshot` 仍按 gzip 魔数兼容读取旧版压缩快照与旧版明文快照。同步更新 `docs/DESIGN.md` 的快照存储说明与测试。
- **理由**：用户用记事本打开 `data/sessions/*.json` 看到乱码并被识别为 ANSI；根因是文件实际为 gzip 二进制（魔数 `1F 8B`），不是编码损坏。去掉压缩后，记事本 / 编辑器可直接查看明文；不写 BOM 遵循 JSON 规范，避免干扰严格 JSON 解析器。
- **权衡**：磁盘占用相对 gzip 快照增大约四倍，长会话首次加载的磁盘读取量也增大；换取用户可直接检查 / 备份会话文件。旧 gzip 文件不会自动重写，下次保存该会话时转为明文。

## 2026-12-24 — 日志系统覆盖与运维能力（结构化上下文 / 紧急队列 / 运行期清理 / 第三方桥）

- **改了什么**：新增 `LogContext`（ThreadLocal 作用域，`open/close` 可嵌套并恢复上一层，可动态更新 `sessionId / agentId / requestId`），`AcpSessionService` 回合任务接入、`Round` 带递增 `requestId`；文本行追加 `[session=… agent=… request=…]`，JSON Lines 追加同名字段。`AsyncLogWriter` 增加紧急队列（容量 1024，线程 `fablecode-log-fallback`）：主队列满时 WARN/ERROR 转投紧急队列而非阻塞调用线程，紧急队列也满才调用线程直写 `ERROR`；`closed` + `offerLock` 保证关闭窗口不丢日志；写线程内每 60 秒执行一次 `LogStorageCleaner`（传入活动文件集合、不删活动文件，按保留期清零到期文件、超总量按最旧 mtime 删）。`ChannelFileWriter` 写失败后 1s → 30s 指数退避自愈并暴露 `activeFile()`。`LogRedactor` 新增 PEM 私钥块、`Basic`、JWT、URL userinfo、`cookie / set-cookie / session_id / csrf`；JSONL 序列化失败改为单行 JSON 兜底（`log_error=serialization_failed`）。新增 `ThirdPartyLogBridge` 桥接非 `fablecode.*` 的 JUL 日志到 `APP` 通道；`AppLog` 增加 `trace` / `debug`。启动 / 退出记录版本、OS、Java、locale、时区、根目录、日志目录及 `app_stopping` / `app_stopped`，FX 未捕获异常 `awaitIdle(1500ms)` 后退出；`WorkspaceService`、`ScriptRunner`、`TerminalConsoleView`、`AgentAuthDialog` 补充关键路径日志。`SettingsLoggingPage` 可编辑 JSON Lines / 单通道文件数 / 目录总量 / 报文截断 / 队列容量 / stderr 上限 / UI 缓冲行数；日志抽屉展示行数跟随 `uiBufferLines`（100–2000 封顶），状态后缀显示丢弃数与磁盘降级标记。规则并入 `docs/DESIGN.md` §9.2 / §10、`docs/UI_DESIGN.md` §9.4 / §10。
- **理由**：早期日志只覆盖基本落盘，主队列满时 WARN/ERROR 会阻塞业务线程；清理只在启动 / 跨天发生，运行期目录可长期超限；写入失败后无自动恢复；第三方库日志、上下文关联与排障关键路径空白较多。
- **权衡**：新增降级线程与紧急队列换取「业务线程零阻塞 + 关键日志优先落地」，极端情况下仍可能丢弃 WARN（计数可见）；JSONL 兜底放弃该条的完整字段但保住逐行可解析；清理只在 writer 线程内串行调度，不引入额外线程，但目录极大时清理耗时会占用一次写入周期；日志抽屉封顶 2000 行避免大 `uiBufferLines` 配置拖慢界面。第三方桥不接管 `fablecode.*` 记录，避免重复输出。
- **验证**：定向回归 `LogSystemTest` 7、`LogStorageCleanerTest` 1、`ChannelFileWriterTest` 3、`LogFormatterTest` 4、`LogRedactorTest` 6、`LogModelMapperTest` 5、`SettingsPagesTest` 11 通过（与 edit 线合并后一轮 121 项 / 0 失败）；真机走查项见 `docs/HANDOFF.md` §3。

## 2026-12-24 — 文件树紧凑目录链；设置页移除内嵌预览与页脚说明

- **改了什么**：`FFileTree` 在顶层目录以下把连续单子目录链合并为一行显示（`/` 直接拼接，链尾为真实交互目标；链中间目录映射同一行、选中自动上移到链尾；折叠只占一行；懒加载后自动展开整条链；`allCollapsed()` 与差量刷新按整条链比对）。`SettingsAppearancePage` 移除内嵌字体预览区（`.fx-font-preview`）与 `onShown` 刷新；`SettingsFooter` 移除页脚说明文案，各分区与 About 的 `fx-settings-legal` 区块删除并清理 i18n 键。规则并入 `docs/UI_DESIGN.md` §3.4 / §5.2 / §9.4。
- **理由**：单子目录长链在文件树里逐层缩进浪费横向空间；字体预览区与页脚说明让设置页变长、维护两套字体样式，且保存后效果已可直接在会话 / 文件页签查看。
- **权衡**：合并行使目录链中的中间目录不能单独选中 / 折叠，交互统一落到链尾；顶层目录不合并以保证根级入口清晰；去掉了说明文字，设置项含义依赖行内描述（label + desc）。
- **验证**：`FFileTreeCompactTest` 4、`SettingsPagesTest` 11 通过（2026-12-24 定向回归）；真机走查项见 `docs/HANDOFF.md` §3。

## 2026-12-23 — 文本文件页签可编辑与保存

- **改了什么**：`CodeLinesView` 增加编辑模型（点击 / 折行视觉段定位、方向键 / Home / End / PageUp / PageDown、Enter、Tab 插 2 空格、Backspace / Delete、粘贴、撤销 / 重做 200 步、IME 提交；正文回到载入 / 保存基线自动清脏）；`FilePane` 提供 `isEditable()` / `editedText()` / `markSaved()`；`Ctrl/Cmd+S` 经 `onSaveRequested` → `Workbench.saveFileTab` 后台调用 `WorkspaceService.saveTextFile(root, relativePath, content, encoding)`，沿用读取编码（BOM 保留、GBK 用 GB18030）与换行风格 / 末尾换行；页签标题追加 ` *`；有未保存改动时磁盘扫描 / Git 刷新触发的重载跳过；状态栏为不可编辑页签显示只读标记。规则并入 `docs/DESIGN.md` §8.2、`docs/UI_DESIGN.md` §1 / §3.4 / §5.2。
- **理由**：工作台内打开代码文件后需要小改与保存，之前只读预览必须切到外部编辑器；沿用原编码 / 换行可避免无谓的整文件 diff。
- **权衡**：只支持普通文本文件（图片 / 二进制 / 截断与 diff 页签仍只读），不做 IDE 能力（补全、查找替换、多光标）；保存失败只保留脏状态不弹通知、关闭脏页签不弹确认，作为已知限制登记；写盘在后台线程串行执行，成功后刷新工作区与状态栏。
- **验证**：`FilePaneTest` 22、`WorkbenchFileReloadTest` 7 通过（2026-12-24 定向回归，含未保存时不重载、保存去脏标记等）；真机走查项见 `docs/HANDOFF.md` §3。

## 2026-12-23 — 独立文件编辑器字体；输入框与编辑光标像素对齐

- **改了什么**：`AppSettings.Ui` 新增 `editorFont`（`EditorFont(family, size=12.5, lineHeight=1.55)`，字号 8–24 步进 0.5、行高 1.0–2.4 步进 0.05，空族名继承会话等宽族）；新增 `EditorFontStyles` 生成 `data/fonts/editor-font-*.css` 追加到 Scene 最后作用于 `.fx-file-pane .fx-code-*`；`SettingsAppearancePage` 新增 `File editor` 分区；`CodeLinesView` 行高 / 字宽 / 行号列宽随字体与行高动态计算，光标按设备像素网格对齐并 500ms 闪烁。FableUI 新增 `CaretPixelSnap` 并接入 `FTextFieldSkin` / `FTextAreaSkin` / `FPasswordField`，统一输入框内边距，修复连续输入时光标修正量累加漂移。规则并入 `docs/DESIGN.md` §9.2、`docs/UI_DESIGN.md` §3.4 / §9.4。
- **理由**：文件页签需要独立于会话代码块的阅读密度；高 DPI / 分数缩放下光标竖条半像素定位发虚或漂移。
- **权衡**：编辑器字体只覆盖文件页签选择器，不影响会话代码块与 diff 页签；字体修改保存后立即替换 Scene 样式表（生成 CSS 文件写入 `data/fonts/`），启动时按偏好重新生成。
- **验证**：`AppSettingsFontsTest` 7、`SettingsStoreTest` 18、`SettingsPagesTest` 11、`FilePaneTest` 22、`FCaretPixelSnapTest` 4、`FFieldTextColorTest` 3 通过（2026-12-24 定向回归）；真机走查项见 `docs/HANDOFF.md` §3。

## 2026-12-23 — 设置页分区按需创建（首开提速）

- **改了什么**：`SettingsPane` 不再在构造时一次性创建六个分区页，改为首次打开该分区时创建；回填值、保存 / 回读回调与状态暂存在 `SettingsPane`，页面创建时一次性补齐；重复打开同一分区时不换挂载节点（避免整页重走 CSS / 布局）。`SessionFontStyles` 与 `FSelect` 同步优化。
- **理由**：首次打开设置页会同步构造 Console 页（含等宽字体探测）等重活，阻塞 Appearance 页出现。
- **权衡**：`SettingsPane` 需要维护一份与各分区页字段并行的暂存状态，新增设置分区时要在 `SettingsPane` 补暂存与回填两处；换来首开只付当前分区的构造成本。
- **验证**：`SettingsPagesTest` 11、`AppSettingsFontsTest` 7、`SettingsStoreTest` 18 通过；`SettingsPanePaneAttachmentTest` 同步更新。

## 2026-12-23 — 启动时自动 fetch（默认开启，可设置）

- **改了什么**：`AppSettings.Git` 新增 `autoFetchOnStartup`（默认 `true`，旧 `settings.json` 缺字段也按开启处理）；Git 设置页 Status refresh 组增加 `Fetch on startup` 开关。`FxApp` 真实启动时调用 `Workbench.scheduleStartupAutoFetch()`，等首个工作区扫描确认当前目录是 Git 仓库后，在后台静默执行一次 `WorkbenchGitActions.autoFetchOnStartup()`（`git fetch --prune`），完成后重扫工作区更新同步计数；不弹成功/失败通知，失败只记日志；若此时已有手动 Git 写操作则跳过。预览 / 离屏截图与测试不触发。
- **理由**：启动即可看到最新的远端 ahead / behind 数，不必先手动点 Fetch；独立开关让不需要网络访问的启动场景可以关闭。
- **权衡**：自动 fetch 独立于周期自动刷新开关，关闭自动刷新时仍可在启动时更新远端引用；后台静默执行避免每次启动弹通知；存在远端网络不可达时仅记日志，不阻塞启动也不弹错误。
- **验证**：`SettingsStoreTest` 18 项（含旧文件缺字段默认开启、显式关闭往返）、`SettingsPagesTest` 10 项（含开关保存与回填）、`WorkbenchGitChromeTest` 19 项、`WorkbenchGitGraphTest` 3 项、`WorkbenchWorkspaceSwitchTest` 3 项通过。

## 2026-12-23 — Git 面板头部收敛为「分支 + 同步胶囊 + 两个工具」

- **改了什么**：分支摘要占满右栏 40 高头部，分支名前放三节点分叉 `GIT_FORK`（新增到 `LucideIcon`，与标题栏分支切换 / 活动栏的 `GIT` 形状区分）；原来独立摆着的 `0↓ 0↑` 计数合并成一颗可点击的同步胶囊（箭头在前、数字在后、末尾 chevron），点击弹出 Fetch / Pull / Push 菜单；头部右侧只留 24px 的 Refresh / More 两个图标。移除头部重复的 Commit 图标，提交统一走底部提交区。`FSidePanel.leading` 放开 maxWidth，让 HGrow 真正拉满并让胶囊靠右。
- **理由**：6 个无标签图标占掉头部大半宽度，默认 288 栏宽下分支名被截成 `featur...`，同步计数也挤在中间没有落点。合并同类的远端同步动作后，信息层级变成「当前分支 → 同步状态/动作 → 刷新/更多」。
- **权衡**：Fetch / Pull / Push 多一次点击（从图标变为胶囊菜单），换来分支名完整可读、头部保持单行不增高、动作有文字标签；Refresh / More 仍保持一键直达。
- **验证**：`WorkbenchGitChromeTest` 19 项、`WorkbenchGitGraphTest` 3 项、`AppCssGuardTest` 5 项通过；离屏预览 `git` 场景确认默认 288 栏宽下完整显示 `feature/acp-session`。

## 2026-12-22 — ACP 标准认证（authMethods / authenticate / auth_required）

- **改了什么**：新增 `AcpAuthMethod`，解析 `initialize.authMethods` 与 `auth_required`（`-32000`）错误 `data` 中的认证方式；`AcpRequestException` 保留错误 `data`；`AcpClient` 声明 `clientCapabilities.auth.terminal=true` 并新增 `authenticate(methodId)`（超时 5 分钟）。`AcpSessionService` 在 `session/new`、`session/load`、`session/prompt` 遇到 `-32000` 时保留连接、记录被中断的操作并发出 `AuthRequired`；`authenticate` 成功（或登录终端退出码 0 后重建连接）自动重试原提示词 / 会话恢复，并发出 `Authenticated(resumeKind)`；失败发 `AuthFailed`。UI 错误块新增 `Sign in` 动作（`ErrorActionKind.AUTH`），点击弹出认证方式窗口；终端型认证方式打开内置 PTY 登录终端窗口。规则见 `docs/DESIGN.md` §6.6 与 `docs/UI_DESIGN.md` §10.1。
- **理由**：CLI 在外部登录过时 FableCode 可正常使用，但首次在 FableCode 里使用未登录 CLI 只会得到通用 “Unable to create ACP session”，用户看不到登录入口。按 ACP 标准认证能把“需要登录”变成可操作状态，并保留原请求在登录后继续。
- **权衡**：只做标准 `authenticate` 与 terminal 型登录，不为每个 CLI 新增登录命令配置；错误块沿用 `ErrorNotice` 而不引入新对话条目类型；`AUTH` 动作不写入会话快照，避免重启后出现不可用的登录按钮；未声明 `authMethods` 的 Agent 仍回退通用错误块（豆包声明了终端型 `Login with Doubao`，可触发登录终端）。终端登录窗口在 2026-12-22 真机反馈后改为仅不可缩放对话框自动贴合内容高度（可缩放窗口不再被 `fitWindowToContent` 弹回），登录画布首选 604×780、最小 580×780、初始 50 行，并在 `show` 后先排版再启动 PTY 以按真实行列数渲染二维码；可缩放对话框横 / 纵滚动策略设为 `AS_NEEDED`，缩窗到画布最小尺寸以下由外层滚动条承接，避免压缩终端网格裁掉二维码。登录体验补丁：`TerminalCanvas` 在终端无法继续滚动时不消费滚轮，让事件冒泡给登录弹窗外层 `ScrollPane`；`SessionController` 在认证失败时保留 `localHistoryRestored` 以在登录后丢弃重试的 `session/load` 回放，`Authenticated(RESTORE)` 立即回到 Connecting + 输入器流光并由 `Models` / `HistoryLoaded` 收尾，快照晚于认证错误到达时也保留本地历史与错误块；`ConversationView` 渐进批次提高到 128 条 / 512 行（仍以 8ms 帧预算封顶）解决长会话未登录首屏约 5 秒等待。
- **验证**：`AcpAuthProtocolTest` 6 项 + `AcpSessionServiceTest` 40 项（新增准备阶段检测并登录后续跑、prompt 认证门重发、authenticate 失败保留待重试、restore 认证门重试、终端登录重连 5 个用例）+ `SessionTranscriptStoreTest`（新增 AUTH 动作不落盘）通过；`*I18n*`、`Workbench*Test`、`Terminal*Test` 定向回归及 app 全量测试通过；`FxDialogTest`、`FImagePreviewTest`、`TerminalCanvasTest`、`TerminalConsoleViewTest` 与上述 ACP 测试在终端窗口尺寸修复后回归通过；修复后 fableui + app 全量测试 1177 项（14 skipped）0 失败通过；`mvn -o -q -DskipTests compile` 全模块通过。`codebuddy` 真机登录正常（用户验收）；`opencode` 无需登录。豆包登录终端退出检测补充：`TerminalSessionView` 新增存活轮询线程，解决 Windows ConPTY 子进程退出后输出管道不 EOF、`onExit` 不触发导致登录后续跑/模型刷新丢失的问题（新增 `TerminalCanvasTest` 用例），真机 ConPTY 探针验证退出码 0 约 50–300ms 回调。登录体验补丁新增 `SessionAuthResumeTest` 2 项与 `TerminalCanvasTest.wheelBubblesWhenTerminalCannotScroll`，连同 `ConversationHistoryReplayTest`、`TerminalCanvasTest` 定向通过。

## 2026-12-22 — 会话列表运行中状态点呼吸动效

- **改了什么**：`SessionsPanelView.SessionRow` 在状态文字前新增 6×6 状态圆点（`stateDot`，套 `fx-session-row-dot-*` 状态类），与状态文字以 4px 间距组成一组；状态圆点用 `FPulse` 做 1.1s 呼吸（透明度 1 ↔ 0.70），只在 `RUNNING` 且所在列表可见时激活，状态文字保持常亮。归档分组折叠时通过 `setListShown(false)` 停止归档行呼吸、展开后恢复；`updateState` 记录已落地的 `shownState`，同一状态重复同步直接返回，避免 150ms 节流反复重启呼吸。`panels.css` 增加 `.fx-session-row-dot` 与四种状态配色（与会话头状态点同语义）。`WorkbenchSessionSyncTest` 增补圆点配色、几何对齐、呼吸启停与归档折叠用例。同步 `docs/UI_DESIGN.md` 状态色章节。
- **理由**：会话列表的 Running 目前只有绿色文字，不便于在多个会话并行时快速定位正在活动的会话；用圆点呼吸可以一眼看出运行态，同时避免文字流动画在 12px 小字上的栅格化开销与干扰。
- **权衡**：所有状态都常驻圆点（颜色随状态变化），不引入布局位移；归档折叠时 `FPulse` 自身只检查节点 scene / visible，父容器隐藏仍会空转，因此在列表层显式传可见性。圆点尺寸与 `SessionPane` 会话头状态点一致（6px），配色也复用同一语义。
- **验证**：`WorkbenchSessionSyncTest` 9 项（含 2 个新用例）、`SessionContextMenuTest` 3 项、`WorkbenchSessionSelectionTest` 3 项，共 15 项通过；离屏渲染 `standard` 场景无回归。真机长时间运行与三档缩放下的呼吸观感待目视验收。

## 2026-12-22 — Edit 增删行统计兼容内容块里的文本统一 diff

- **改了什么**：`AcpSessionService.contentDiffStats` 除了 `type=diff` 的显式统计与 oldText/newText，还会读取 `type=content` 文本块（标准 `content.text` 或直接 `text`）中内嵌的统一 diff（`--- / +++ / @@ / + / -`）并累计增删行；新增 `itemText` 兼容文本 / 嵌套对象。补充 `AcpToolCallParseTest` 文本 diff 用例。
- **理由**：当前实际运行的 Agent 把 Edit 的完整统一 diff 当作普通文本内容返回，不走 `type=diff`、没有 additions/deletions，也没有 `rawOutput.metadata.diff`，导致编辑行统计一直未知、行尾不显示 `+N -N`。
- **验证**：`AcpToolCallParseTest` 12、`ToolGroupViewTest` 4、`ToolCallEntryTest` 22，共 38 项通过。运行中的旧进程需重新打包 / 重启后才会生效，历史快照里已有的空统计不会追溯补算。

## 2026-12-22 — 新分支发布复用 master/main 的远端，不再手选远端与分支

- **改了什么**：`GitService.defaultPublishRemote` / `WorkspaceService.defaultPublishRemote` 按「当前分支配置的 remote → master → main → origin → 第一个远端」选择默认发布远端；主 Push 发现无 upstream 且已有远端时，发布对话框直接沿用该远端并推送当前分支（`push -u <remote> <currentBranch>`），去掉多远端选择/分支填写，副标题明确显示 `<remote>/<branch>`；More → Push to… 对话框的默认远端也按同一规则选择；`ui.git.publish.pick_subtitle` 增加 `{1}` 远端占位。
- **理由**：master 的上游分支不能复用（否则 pull/push 目标会错），但 master 使用的远端可以复用；新分支只需要确认一次即可完成发布并绑定同名远端分支。
- **权衡**：只复用远端名与凭据机制，绝不把新分支上游绑到 `origin/master`；没有远端时仍需填写一次仓库 URL（仓库确实没有可复用的远端信息）。
- **验证**：定向测试 48 项通过（`GitPublishBranchTest` 11，含默认远端跟随 master/main、绑定 `upstream/topic`、无配置回退 origin；`GitRemoteConfigTest` 7、`WorkbenchGitChromeTest` 18、`WorkbenchGitActionsKeyedFailureTest` 7、`I18nTest` 5）。全量 `mvn -o test` 上次在 `GitReadStatusTest` 处被手动终止，未重跑；已确认无残留 Java/测试进程。

## 2026-12-22 — 工具活动统计按唯一文件去重、编辑 / 写入行显示 `+N -N`

- **改了什么**：`ToolSummary` 对 Edit / Write / Read / Fetch 按规范化目标去重（统一斜杠、去掉 `./`），无目标调用仍逐个计数；命令 / 搜索 / 子代理 / 其他保持按调用次数。`AcpSessionService.ToolCallState` / `ToolActivity` 新增 `additions` / `deletions`（未知 `-1`），解析优先级为内容块 diff（显式统计或 oldText/newText 行级 LCS diff）→ `rawOutput.metadata.diff` → `rawInput` old/new 文本估算 → write 工具 content 行数；`ToolCallEntry` 按原始 toolCallId 保存统计，同调用更新覆盖、合并的多次编辑累加；`ToolGroupView` 行尾渲染绿色 `+N` / 红色 `-N`（`.fx-tool-diff-*`），`SessionTranscriptStore.StoredTool` 兼容保存（旧快照缺字段按未知处理）；同步 `docs/UI_DESIGN.md` 工具活动章节与 `typography.css` 等宽栈。
- **理由**：同一文件重复 Read / Write 或未合并的 Edit 会被汇总成多个文件；编辑活动缺少一眼可见的改动规模。
- **权衡**：不同 Agent 的 diff 上报格式不一致，缺少 diff 线索且没有 old/new 文本时不显示统计；old/new 文本按行 LCS 估算（超大片段退化为整段替换估算），不等同 Git 统计；同一文件跨工具组仍各自保留独立工具组统计。
- **验证**：定向测试通过（`ToolSummaryTest` 5、`AcpToolCallParseTest` 11、`ToolCallEntryTest` 22、`ToolGroupViewTest` 4、`SessionTranscriptStoreTest` 7、`SessionToolMergeTest` 5）；全量 `mvn -o test` 通过（FableUI 128 + App 1158 = 1286 run / 0 failures / 0 errors / 14 skipped）。真实 Agent 的编辑行统计待真机目视验收。

## 2026-12-22 — 审批键值行对齐修复、控制台抽屉懒加载与展开过渡

- **改了什么**：`ApprovalView` 的 Tool / Target 键值行改用 `FFlex.row().gap(10).align(CENTER)`，Target 行直接追加值文字与复制按钮并在值区 `grow`，移除嵌套值容器；`conversation.css` 去掉 `.fx-approval-key` 的 12px 覆盖并加 `center-left`，补齐 `.fx-approval-kv .fx-approval-mono` 12px 规则，使键与值同字号且垂直居中；新增 `ApprovalViewTest` 校验键 / 值 `centerY` 对齐。`Workbench.initDrawer` 不再预建 Console 面板，改为 `drawerPane` 首次访问时构建；`TerminalConsoleView` 在场景可见后延迟 160ms 再启动 PTY（`runExternalCommand` 保持立即启动并消费待聚焦标记）；`FDrawer` 展开时播放 150ms 淡入 + 10px 上滑过渡（离屏场景不播放并在收起 / 重复展开时复位）。同步 `docs/UI_DESIGN.md` §7.1、§10。
- **理由**：Target 行 28px 复制按钮使值文字居中而键标签顶对齐，叠加字号覆盖导致键值基线错位；打开抽屉瞬间同步构建节点、拉起 Shell 阻塞 FX 线程造成卡顿掉帧。
- **权衡**：Console 面板首次展开会多一次建节点开销，用 160ms 延迟让展开过渡先完成，终端内容随后出现；PTY 启动仍不可避免有短暂耗时，但不再卡住抽屉展开动画；`runExternalCommand` 与 `focusInput` 分别保留立即启动与待聚焦语义。
- **验证**：定向测试通过（`ApprovalViewTest` 1、`QuestionViewTest` 10、`TerminalConsoleViewTest` 5 等）；全量 `mvn -o test` 通过（FableUI 128 + App 1150 = 1278 run / 0 failures / 0 errors / 14 skipped）。真机审批卡片与控制台展开动画待目视验收。

## 2026-12-21 — 文件剪贴板改走 AWT CF_HDROP、文件树支持清空选中

- **改了什么**：新增 `ClipboardFiles`，统一读写系统剪贴板文件列表：优先 AWT `DataFlavor.javaFileListFlavor`（Windows 即 `CF_HDROP`，支持资源管理器 Ctrl+C 复制与粘贴互通），不可用时退回 JavaFX `Clipboard`；`FFileTree` 与 `FileAttachments.readClipboard` 均改走该入口。`FFileTree` 增加树容器级快捷键（焦点在树而非行时 Ctrl+V 粘贴到工作区根，Esc 清空选中）与空白单击清空选中；行内仍按该行条目处理快捷键。同步 `docs/DESIGN.md` §8.1.1 8i 与 `docs/UI_DESIGN.md` §5.2。
- **理由**：Windows 资源管理器快捷键复制只提供原生 `CF_HDROP`，JavaFX `Clipboard.hasFiles()/getFiles()` 在部分环境下读不到；选中态原先前只能靠选中另一行或重载替换，无法取消。
- **权衡**：AWT 剪贴板在繁忙时可能抛 `IllegalStateException`，做最多 3 次短暂重试后退化为空；写入统一走 AWT 后不再依赖 JavaFX 的私有文件列表格式。
- **验证**：定向测试通过（`ClipboardFilesTest` 4、`FileAttachmentsTest` 2、`FFileTreeInteractionTest` 16、`WorkbenchWorkspacePasteTest` 8、`I18nTest` 5）。

## 2026-12-21 — 文件树支持删除文件 / 文件夹；文件操作成功不再弹通知

- **改了什么**：`WorkspaceFileOps.delete` / `WorkspaceService.deletePath` 新增递归删除（校验工作区边界、非根、不跟随符号链接、不进回收站）；`FFileTree` 增加右键 `Delete…`（快捷键 `Delete`）与 `Delete` 键回调，`WorkspacePanelView` 转发，`Workbench` 用 `FxDialog` 危险确认框确认后后台删除，成功后关闭被删路径及其子路径的 `file:` 页签、清理指向该路径的剪贴板并静默刷新文件树，失败弹 error 通知。顺带移除复制 / 剪切 / 粘贴 / 重命名成功时的 info 通知及对应 i18n 键。同步 `docs/DESIGN.md` §8.1.1 8i、`docs/UI_DESIGN.md` §5.2。
- **理由**：文件树需要完整的文件管理能力；文件操作成功频繁弹通知会造成噪音，失败才需要错误提示。
- **权衡**：删除为永久删除，不接入系统回收站，以危险确认框明确不可撤销来降低误删风险；删除会连带关闭相关已打开页签。
- **验证**：定向测试通过（`WorkspaceFileOpsTest` 22、`FFileTreeInteractionTest` 14、`WorkbenchWorkspacePasteTest` 7、`I18nTest` 5、`AppCssGuardTest` 5）。

## 2026-12-21 — 通知组件迁入应用层、托盘右键菜单改为自定义弹层风格

- **改了什么**：`fableui` 不再提供 `FNotice` / `FNoticeCenter` 及 `.f-notice-*` 样式，类与测试整体迁入 `app`（`com.fablecode.ui.notify`），样式并入 `app/.../components/components.css`，文案与图标改用应用层 `I18n` / `FIcon`；`DesktopNotifier` 移除 AWT `PopupMenu`，新增 `TrayMenu`（透明 JavaFX Stage + `FPopover` / `PopoverItem` 卡片，主窗口样式表复用、Show / Exit、Esc / 失焦收起、按指针位置夹取到显示器可视区域），`FxApp` / `Workbench.setWindowActions` 传入主窗口样式表；`docs/DESIGN.md` §8.7 与 `docs/UI_DESIGN.md` §10 / §15 同步。顺带把 `pages/file.css` 图片缩放工具条阴影的色值字面量改为 `-fx-fableui-card-shadow` token。
- **理由**：桌面通知依赖应用文案与品牌图标，不再具备框架复用价值；AWT 原生 `PopupMenu` 只能由系统绘制，颜色 / 圆角 / 图标 / 暗色风格均无法与 FableCode 一致。
- **权衡**：右键菜单使用独立透明窗口而非 AWT 菜单，失去系统菜单的键盘焦点细节与多屏原生位置处理，因此自行处理屏幕可视区域夹取、Esc / 上下键与失焦收起；不引入打包资源变化（仅内存中构造）。
- **验证**：定向测试通过（FableUI `UiFrameworkBoundaryTest` 2、`CssIntegrityTest` 4、`ThemePaletteTest` 3；App `AppCssGuardTest` 5、`I18nTest` 5、`FNoticeCenterTest` 5、`TrayMenuTest` 4、`WorkbenchGitDeleteDialogTest` 1、`WorkbenchStatusTaskTest` 6、`WorkbenchWorkspacePasteTest` 6）；全量 `mvn -o test` 通过（FableUI 128 + App 1136 = 1264 run / 0 failures / 0 errors / 14 skipped）。真机托盘菜单与打包后气泡待验收。

## 2026-12-17 — M5 / M6：Rebase、分支比较、忽略规则、提交图搜索、Reflog、hunk 级操作

- **改了什么**：`docs/DESIGN.md` §8.1.1 新增 8g（Rebase / 分支比较 / 提交建分支 / detached 检出 / 忽略规则）与 8h（搜索 / 路径过滤 / Reflog / hunk 级 Stage / Unstage / Discard）；`docs/UI_DESIGN.md` 同步提交行与分支行菜单、筛选条、Reflog 对话框、diff hunk 菜单。
- **理由**：M4 留下 Rebase、分支比较、提交行操作与忽略规则管理；提交历史缺少搜索与路径过滤，误删提交没有 reflog 恢复入口，diff 只能整文件暂存 / 回滚。
- **权衡**：Rebase 仅支持非交互式 rebase 到本地分支或提交，要求 clean、非 detached、无进行中操作；Continue / Skip / Abort 复用通用操作状态；detached 检出明确提示后续提交不属于任何分支。hunk 操作通过单文件 diff 拆出带文件头 patch 并走 `git apply --cached|--reverse`，Discard 需 danger 确认且只用于工作区 diff；路径过滤拒绝绝对路径与 `..`；`--all` 之外的 ref 选择与 diff 行级操作留后续。
- **验证**：定向测试通过（`GitM5Test` 7、`GitM6Test` 3、`GitGraphPaneTest`、`GitPanelMergeBannerTest`、`BranchSwitcherGroupsTest`、`WorkbenchGitChromeTest`、`WorkbenchGitActionsKeyedFailureTest`）；中英资源键集合一致（1042/1042，无重复，`I18nKeys` 常量均有对应条目；`check-i18n.ps1` 仅命中既有 `Workbench.java:3584` 硬编码预览文本）；全量 `mvn -o test` 通过（FableUI 127 + App 1065 = 1192 run / 0 failures / 0 errors / 14 skipped）；真机验收待做。

## 2026-12-17 — 历史救援：Revert / Cherry-pick / Reset 与通用操作状态（GIT_PLAN M4）

- **改了什么**：`DESIGN.md` §8.1.1 新增第 8f 条；`UI_DESIGN.md` §8.1 把合并横幅泛化为 MERGE / REVERT / CHERRY_PICK 通用进行中横幅（Cherry-pick 增加 Skip），§8.4 提交行右键菜单新增 Cherry-pick / Revert / Reset；`GitService.MergeState` 增加操作类型并识别 `REVERT_HEAD` / `CHERRY_PICK_HEAD`，新增 revert / cherry-pick / reset / continue / skip / abort 分发。
- **理由**：提交图此前只读 + 复制 / 创建 tag，误提交无法在应用内反向或回退，多提交搬运依赖命令行。
- **权衡**：Reset 只接受 Soft / Mixed / Hard 且先解析成提交、有进行中操作时拒绝；Hard 必须 danger 确认并列出会被丢弃的未提交文件；Cherry-pick 多选按旧→新顺序执行，冲突时复用统一横幅与 Accept Yours/Theirs，Continue / Skip 用 `-c core.editor=true` 避免编辑器阻塞；不提供 Reflog 或任意 ref 重置。
- **验证**：2026-12-17 定向测试通过（`GitHistoryRescueTest` 10、`GitGraphPaneTest` 29、`GitPanelMergeBannerTest` 9、`WorkbenchGitActionsKeyedFailureTest` 7）；中英资源键集合一致（977/977，无重复，`I18nKeys` 常量均有对应条目；`check-i18n.ps1` 仅命中既有 `Workbench.java:3556` 硬编码预览文本）；全量 `mvn -o test` 通过（FableUI 127 + App 1052 = 1179 run / 0 failures / 0 errors / 14 skipped）。真机验收待做。

## 2026-12-17 — 远端 / upstream 与提交身份（GIT_PLAN M3）

- **改了什么**：`DESIGN.md` §8.1.1 新增第 8e 条并从非目标列表移除远端 / upstream 管理，`UI_DESIGN.md` §8.1 增加头部 More 菜单（Manage remotes… / Fetch from… / Pull from… / Push to… / Force push with lease… / Set upstream…）及 Settings > Git 的 Commit identity 区（Global / Local 两级）；`GitService` 增加远端详情 / URL 编辑 / 重命名 / 删除、指定远端 fetch / pull / push、upstream 绑定、`--force-with-lease` 强推，以及提交身份读写。
- **理由**：此前只能通过发布流程添加远端，无法编辑 / 改名 / 删除或指定远端与分支同步；提交身份缺失时只能提示用户去命令行配置。
- **权衡**：强制推送只提供 `--force-with-lease`，不提供裸 `--force`；删除远端与强推使用 danger 确认并明示远端 / 分支；远端名、URL、分支名在 `GitService` 侧校验，远端不存在与远端分支不存在分别返回专用 key；身份设置分 Global / Local，Local 仅在当前工作区为 Git 仓库时可编辑，空白表示清除（不代填默认身份）。
- **验证**：2026-12-17 定向测试通过（`GitRemoteConfigTest` 7、`SettingsPagesTest` 9、`WorkbenchGitChromeTest` 17、`WorkbenchGitActionsKeyedFailureTest` 6）；`I18nKeys` 与中英资源 915/915 键一致（`check-i18n.ps1` 仅命中既有 `Workbench.java:3552` 硬编码预览文本）；全量 `mvn -o test` 通过（1037 run / 0 failures / 0 errors / 14 skipped）。真机验收待做。

## 2026-12-17 — Stash 与 Tag 契约调整（GIT_PLAN M2）

- **改了什么**：`DESIGN.md` §8.1.1 第 8 / 8d 条与原非目标列表放开 Stash（保存 / 列表 / Apply / Pop / Drop）与分支切换「Stash and switch」，并补充 Tag 创建（轻量 / 附注，提交或分支为目标）、删除本地 Tag、推送指定 Tag、删除远端 Tag 与 Git 面板 Tags 列表；`UI_DESIGN.md` §8.1 / §8.2 / §8.3 / §8.4 同步界面入口与确认规则。
- **理由**：日常切分支前需要保留半成品改动而不制造临时提交；Tag 目前只在提交图只读展示，无法创建、删除或推送。
- **权衡**：Stash 冲突时直接报错，不做自动 merge 处理；分支切换的「Stash and switch」固定包含未跟踪文件，避免切换时被未跟踪文件阻塞，改动保留在 stash 可供 Pop 恢复；附注 Tag 必须填写说明，不提供改写已有 Tag 指向；远端 Tag 的推送与删除使用明确选择的远端，不做 `--force` 覆盖。
- **验证**：2026-12-17 定向测试通过（`GitStashTest` 11、`GitTagTest` 12、`GitPanelStashTagTest` 4、`BranchSwitcherGroupsTest` 6、`WorkbenchGitActionsKeyedFailureTest` 5、`GitGraphPaneTest` 28）；新增中英文案键 836/836 一致（`check-i18n.ps1` 仅命中既有 `Workbench.java:3513` 硬编码预览文本，与本次无关）；全量 `mvn -o test` 通过（1027 run / 0 failures / 0 errors / 14 skipped）。真机验收待做。

## 2026-12-17 — 逐文件暂存与提交契约调整（GIT_PLAN M1）

- **改了什么**：`DESIGN.md` §8.1.1 第 8a 条与原「首期暂不实现」列表放开逐文件 stage；`GitService.commit` 从「先 `git add -A` 再提交全部」改为只提交暂存区，并在提交前检查暂存区非空、无未解决冲突、提交信息合法（允许多行）、已暂存内容无空白错误与提交身份是否已配置；新增 `stage` / `stageAll` / `unstage` / `unstageAll` / `amend` / `undoLastCommit` / `lastCommitMessage`。`GitPanelView` 分组标题增加全部 Stage / Unstage，文件右键菜单增加 Stage / Unstage，提交信息输入框改多行，提交区菜单提供 Amend last commit 与撤销最近提交。
- **理由**：原契约把「不提供逐文件暂存」当作简化，但日常提交需要把一部分改动单独提交；隐式 `add -A` 会把无关改动一并带进提交。先改设计文档再落地，避免代码与文档各说一套。
- **权衡**：未解决冲突文件禁止直接 Stage / Unstage，只能走 Accept Yours / Accept Theirs / Mark resolved，避免把冲突标记误提交；提交前空白检查采用阻断式（git diff --cached --check），不提供「仍然提交」覆盖入口；Amend 不提供修改提交内容的独立流程，并入暂存改动与否由确认弹窗里的选项决定。撤销最近提交仅做 `reset --soft`，不提供 mixed / hard。
- **验证**：`GitStageCommitTest` 23 项、`GitPanelSelectionTest` 10 项、`WorkbenchGitActionsKeyedFailureTest` 4 项、`WorkbenchGitChromeTest` 16 项、`GitSyncTest` 5 项通过；`messages.properties` 与 `messages_en.properties` 键数一致（755 / 755），新增 key 在 `I18nKeys` 均有常量；全量 `mvn -o test` 通过（997 run，0 failures / 0 errors，14 skipped）。

## 2026-12-14 — 窗口首帧露白：不改代码，只登记等 jfx 27.0.2（JDK-8392595）

- **改了什么**：只在文档层登记，代码 / 测试 / 文案零改动。`HARD-BUGS.md` HB-003 追加「根因已被上游确认并修掉」整段（上游单号、回填目标、修法、27.0.1 与 28-ea+12 的对照数据、Central 版本可用性、测量口径提醒），类型索引补「等 jfx 27.0.2」；`TODO.md` 新增跟进项（27.0.2 发布后升级并复测）；`HANDOFF.md` 新增 §2.66、§1 基线 HEAD 补到 `ff5e053`。
- **理由**：实证确认这轮就是 JDK-8392595（深色窗口在 JavaFX 画第一帧前露白，30~70ms、区域像素 100% 纯白），同探针下 28-ea+12 已无此现象。有效修法在 toolkit 内部（第一条 `WM_PAINT` 前擦背景），应用侧要自己实现就得恢复 2026-11-02 删掉的 nativewin 窗口过程层。
- **权衡**：不引入 `opacity=0` 首帧后显形这类应用侧兜底——HB-003 记过的旧预热方案在 EXTENDED 下实测仍剩 1~2 帧，兜底同样没有可信采样；保留 27.0.1 意味着接受每次开窗 / 弹窗闪一帧白，等 27.0.2 一次解决比叠一层自绘淡入更干净。
- **未验证**：27.0.2 尚未发布（Central 27.x 只有 `27.0.1` / `27.0.1.1`，后者是安全重建），升级后的复测未做；`opacity` 兜底在 EXTENDED 下是否真能消白也未测。

## 2026-12-11 — 中央区压缩预算改为输入器真实下限（HB-101）

- **改了什么**：输入器在宽 < 540 时进入 `compact` 伪类（> 560 退出）：芯片去掉下拉箭头、操作栏间距 8→4、隐藏上下文计量环，操作栏最小宽从 478～520 降到约 384。面板预算的中央硬底从写死的 320 改为 `CENTER_FLOOR = 400`，`clampPanelWidths()` 按「88 + 左右面板 + 400」逐级压到面板最小宽，仍放不下才收起右栏。
- **理由**：`center.setMinWidth(0)` 只是让外层弹性列可分到更少宽度，并没有让中央内容真的可压缩；输入器操作栏的最小宽才是中央区的真实下限。预算继续按 320 估算时，右栏展开会把中央区压到 328～468，输入器按 478～520 布局并向右溢出，被右栏盖住。
- **权衡**：紧凑模式只收修饰、不动文案与功能，代价是窄宽下芯片失去下拉箭头提示；没有做芯片文字截断或溢出菜单。窗口压到 960 以下且两栏同时展开时，右栏会先被压到最小宽、再自动收起——这是原型「窄窗优先收起两侧」的既定顺序，不引入抽屉或浮层替代。
- **验证**：`WorkbenchNarrowWindowTest.rightPanelCompressesCenterWithoutOverflow` 在 1280 / 1100 / 946 断言 `paneHost` 不宽于中央区、中央区 ≥ 396；全量 104 + 666 通过。

## 2026-12-11 — 会话消息列重建改为原地同步（HB-102）

- **改了什么**：`ConversationView.rebuildChildren()` / `materializeAll()` 不再用 `thread.getChildren().setAll(...)`，改走 `syncChildren()`：先移除目标列表之外的节点，再按目标顺序把位置不对的节点搬到正确下标，已就位的节点保持挂载。
- **理由**：`setAll` 先清空再添加，活动行每次窗口重建都会经历 `parent = null`，`FTextShimmer` 停表并 `restoreOriginals()`，重新挂载后扫光从 0 重来，表现为底部状态行闪动。长会话（> 24 行）一次流式更新会触发多轮重建，闪烁概率随之放大。
- **权衡**：`syncChildren()` 用 `indexOf` 做顺序对齐，复杂度 O(n²)，但 n 是窗口内行数（约 20～60），可忽略；没有改成增量插入排序，避免在布局回调里引入额外状态。
- **验证**：`ConversationActivityTest.activityRowStaysMountedAcrossWindowRebuild` 断言 40 行会话重建期间 parent 变化为 0、活动行仍在末尾；会话 22 项、全量通过。

## 2026-12-11 — 文件页 / diff 页复用会话选区

- **改了什么**：文件页签与 diff 页签把 `CodeLinesView` / `DiffLinesView` 从 `Region` 改为 `Pane`，安装 `FTextSelection`；行号、diff 标记与提示条挂 `IGNORE_CLASS`。布局时按行号重排子节点，拖选期间钉住已物化行（上限 500）。行盒统一 `CENTER_LEFT`，代码行同时 `fillHeight(false)`；文件页的选区带启用 `bandInkAligned()`，按字形墨迹居中（`TextFlow` 行盒比字体行高多出的行距全在基线下，带子再上移半段）；代码正文与行号优先 `JetBrains Mono`，未安装回退 Consolas。
- **理由**：两个只读视图此前无法选字复制；hover 底色铺满整行时文字靠在顶部，选区底色又比文字低 3～4px。会话的选区能力已经处理了跨节点拼接、右键菜单与自动滚动，直接复用比另写一套可靠。
- **权衡**：不直接复用 `ConversationView`（行模型是 `ConversationItem`、可变行高与流式状态）。钉住上限设为 500：超过后停止扩大，仍保持虚拟化，极端长选区会退回窗口内可选。`bandInkAligned` 对 `TextFlow` 行盒生效；纯 `Text` 的 diff 行行盒本身就是字体行高，不受影响。中文 / emoji 由回退字体绘制，上升比 Consolas 高约 1.4px 且 JavaFX 查不到回退度量，按字符区间判断后把带顶再让出 0.07em、带高补 0.08em（只在主字体行盒 ≤1.1em 时启用）。Consolas 行盒只有 1.0em，拉丁相对中文偏小，中英混排时中文视觉重心高约 2px；改用随包分发的 JetBrains Mono（1.32em）后仍等宽、尺度接近。diff 正文不在本轮范围，仍是系统字体（`.fx-diff-text` 未登记等宽字体表）。
- **验证**：`FilePaneTest` / `DiffPaneTest` 新增 6 项（复制不含行号 / 标记、垂直居中、中文回退字形留白、滚走选区保留），`FilePaneTest` / `DiffPaneTest` / `LineNumberColumnTest` / `FTextSelectionTest` 共 41 项全绿；`tabs` 场景三档离屏出图确认 hover 行文字居中，选区带在 100% / 125% / 150% 探针中上下余量 2～3px，中英视觉中心差约 1px。

## 2026-12-11 — Logs 目录入口与 Agents Open 收敛

- **改了什么**：Logs 抽屉的打开目录按钮接上 `FileActions.reveal(AppPaths.logsDirectory())`，图标改为 `EXTERNAL` 并删除相邻的禁用导出按钮；Agents 路径行删除 User file 徽标，`Open` 打开 `acp.json`（失败退回所在目录），只读时仍为 Copy path。
- **理由**：两个按钮此前只有外观没有动作；User file 徽标在普通状态没有额外信息，只读状态已有横幅说明。
- **权衡**：Open 依赖系统关联程序；不支持 Desktop 时禁用，避免留下“点了没反应”的控件。
- **验证**：`WorkbenchLogsViewTest` / `SettingsAgentsPageTest` 与相关设置、Logs、工作台定向 20 项通过；100% / 125% / 150% 离屏出图确认。

## 2026-12-11 — 恢复长会话时先解绑旧滚动皮肤

- **改了什么**：`ConversationView.updateScrollSkin()` 在原生 → 窗口化切换前先 `scroll.setContent(null)`，让 `ScrollPaneSkin` 解绑内容监听并摘掉宿主，再 dispose、重挂宿主、安装 `VirtualSkin`。新增 `ConversationSkinSwapTest`。
- **理由**：原生皮肤 dispose 后仍保留宿主上的 bounds 弱监听，内部 `viewContent` 也仍是宿主的父节点；恢复长会话时下一次布局就会调用已置空的 `getSkinnable()`，`error.log` 连续空指针。
- **权衡**：切换期间内容属性短暂为 null（同一 FX 线程内同步完成，不会渲染中间帧）；保留原生皮肤处理空态与小列表。
- **未验证**：真机同时恢复多个长会话的物理操作；125% / 150% 缩放下的恢复。

## 2026-12-11 — 长会话由专用视口管理滚动位置

- **改动**：长会话统一提交行高、可见窗口、阅读位置和滚动条位置。
- **理由**：原生皮肤的子容器在控件布局返回后仍会调整内容高度并回写 `vvalue`，触发再次物化。真实窗口复现了滚轮与滑块的跨帧回弹。
- **权衡**：会话层维护长会话的垂直滚动几何，复用消息节点和滚动条外观。小列表和空态使用原生皮肤。

## 2026-12-09 — 删除手势冻结，内容高度始终跟随模型

- **改了什么**：删除 `ConversationView` 的 `freezeContentHeight()` / `releaseContentHeightIfIdle()` / `releaseContentHeightFreeze()` / `isContentHeightFrozen()` 与 300ms 解冻定时器（滚轮事件只记时间戳与方向）；新增 `syncGapHeights()`：`measureMaterialized()` 标记 `modelDirty`，`afterLayout` 按最新模型重算所有占位块高度（只改高度、不重建节点）。`ConversationScrollFreezeTest` 重写为 `ConversationScrollHeightTest`。
- **为什么**：用户两次复现日志显示——① 冻结值取到过渡帧的视口高度（`content=752 model=99,766`），整段历史被压成 752px；② 即使冻对高度，窗口重建后子节点总高变化也留下空带、把可拉伸的行拉高，实测行高被写脏（`content=82,777 model=82,543`、`anchor=518` 223 次），锚点退到「最后一行」，滚动反复空白。冻结机制三次引发回归，收益已小于代价。
- **取舍**：手势期间皮肤可以按内容变化改写 `vvalue`，但行锚点（按节点实际几何、以布局前可滚动高度为分母）会把位置放回同一行；`WheelScrollSmoothnessTest` / `WheelScrollPagingTest` 仍全绿，说明单格位移没有退回抖动。
- **未验证**：真机长时间滚动与流式增长叠加的手感；125% / 150%。
- **日期**：2026-12-09
## 2026-12-09 — 滚动空白按场景坐标兜底，恢复文件诊断开关

- **改了什么**：`ConversationView` 恢复 `~/.fablecode/scroll-trace.on` → `scroll-trace.log` 的文件诊断（每次调用重新判断；`-Dfablecode.scroll.trace.dir` 可改目录；surefire 测试进程默认不写）。新增 `viewportShowsNoRow()`（按 `.viewport` 场景矩形）与 `afterLayout` 里的 `repairBlankViewport()`：视口只剩占位块时把视口压到的行补物化；`computeWindow()` 里另有 `coverViewport()` 把模型窗口与视口下的行取并集。
- **为什么**：用户二次复测仍有整屏空白，且文件开关在重构中丢失；窗口挑选与内容高度簿记在极端时机会同时偏掉，仅靠模型坐标无法保证视口一定有内容。
- **取舍**：场景坐标只在布局后可信（`computeWindow` 在 `vvalue` 变化的瞬间被调用时量到的是旧位置，实测差 1500px），因此只用于兜底、不作为窗口偏移来源；兜底会在极端情况下多物化几行并触发一次重建，换「绝不空白」。
- **未验证**：真机长时间滚动 + 流式增长叠加的复现；125% / 150%。
- **日期**：2026-12-09

## 2026-12-09 — 会话窗口化统一到实际几何：锚点只在真落错时写 vvalue，写入以旧可滚动高度为分母

- **改了什么**：删除 `lastPixelOffsetPx` / `keepsContentGrowOffset()` 与 200ms 时间窗识别；`ConversationView` 新增 `rowTop(index)` / `rowIndexAt(offset)`（遍历 `thread` 实际子节点，占位块用 `userData` 记 `[from,to)`，块内按模型高度累加），`rememberOffset()` 改用 `rowIndexAt`；`applyAnchorOffset(basisScrollable)` 以 `laidOutContentHeight`（本轮布局开始前的可滚动高度）为分母写 `vvalue`，且只在目标像素与当前像素差 >24px 时写入；删除 `settleWindowGeometry()`；`onScroll` 用「内容高度刚变 + 新旧像素差 ≤24px」判定皮肤比例换算。
- **为什么**：拖动滚动条翻页 / 首次打开长会话会整屏落在占位块上。三套坐标（content bounds、模型累加、节点实际位置）差十几像素，锚点提前写入又会被皮肤用上一轮的旧高度二次换算，越补越偏。
- **取舍**：行高实测误差 ≤24px（约一行）时不纠正，改为保留调用方设置的像素位置——视觉上更稳，也避免「行高实测把用户位置挪走」；整屏落错（上百像素）仍按锚点重定位。皮肤修正的识别不再依赖时间窗，慢机器与全量测试下表现一致。
- **未验证**：真机拖滚动条 / 首次打开手感；125% · 150% 与高 DPI 行高差异。
- **日期**：2026-12-09

## 2026-12-09 — 皮肤比例修正按「像素偏移是否不变」识别，不再只靠时间窗（已被上一条取代）

- **改了什么**：`ConversationView` 新增 `lastPixelOffsetPx`（每次布局结束 / `vvalue` 变化后记录 `vvalue × scrollable`）；`keepsContentGrowOffset()` 只有在当前像素偏移与它相差 ≤4px 时才把 `vvalue` 变化当成皮肤的比例修正。`longHistoryAtTop` 夹具先发滚轮上翻再 `setVvalue(0)`；活动行测试改为断言像素偏移不变。
- **为什么**：`eb76fee` 只按「距内容变高 <200ms」判断，任何直接 `setVvalue`（测试、滚动条、程序化上滚）都会被吞掉，`following` 保持 true，下一次布局又贴底，窗口化 / 拖选测试前提被破坏。皮肤改写 `vvalue` 时保持的是像素偏移，这个不变量比时间窗可靠。
- **取舍**：内容刚变高时用户若在 4px 内滚动会被当成皮肤修正（视觉上仍是贴底附近，影响可忽略）；直接 `setVvalue(0)` 与「内容从不溢出变溢出」的皮肤修正无法区分，测试夹具必须模拟真实滚轮输入。
- **未验证**：真机滚轮 / 触控板连续滚动时恰好遇到内容增长的组合；125% / 150%。
- **日期**：2026-12-09

## 2026-12-08 — 滚动手势期间冻结内容高度，vvalue 只由一个地方写

- **改了什么**：滚轮事件到达时把 `thread` 的 min/pref/max 高度冻结在当前值，手势结束（250ms 无滚轮）解冻、重量一次并按锚点对齐；`vvalue` 只在 `scroll.layoutChildren()` 内 `super` 之后写一次；锚点位置改用节点实际 `boundsInParent`；删除 `holder.resize` 与 `afterLayout` 里的旧补偿；重建后真布局 `thread` 取实测高度。
- **为什么**：`ScrollPaneSkin` 在内容高度变化时会按比例改写 `vvalue`，而我们的锚点补偿用模型累加高度算目标，两套几何不一致 ⇒ 每格都可能互相推翻，表现为弹跳。冻结期间内容高度不变，皮肤没有改写理由。
- **取舍**：手势期间内容区高度不随新行变化（极端情况下新增内容会画在冻结高度之外一帧，解冻后归位）；换来滚轮手感稳定。只影响滚轮/触控板手势期间，程序化跳转与贴底不走这条路径。
- **未验证**：图片等高度不可预估的行；125%/150% 缩放下的手感。
- **日期**：2026-12-08

## 2026-12-08 — 行高估算按实测校准，物化后同帧落位

- **改了什么**：`estimateHeight` 从「每行 20px + 52 基础」改为「每行 7.5px + 40 基础」（按单行 39px、12 段长消息 215px 校准），代码围栏内的行单独按 18.5px/行（代码块实测 343px，按普通行估会低一半）；新增 `settleWindowGeometry()`，窗口重建后用 `applyCss + prefHeight` 预量新行并在同一帧按行锚点落位；`measureMaterialized()` 抽出复用。
- **为什么**：未物化行的高度估算决定内容总高，估算与实测差 3 倍时，物化瞬间总高突缩 400px，`vvalue` 按比例保存会把视口整体推走一帧；补偿放在布局之后必然晚一拍。
- **取舍**：预量用 `prefHeight` 而非真实布局（不在监听里跑 `layout()`——那会让皮肤比例修正叠加，滚一格放大成好几格），代价是 `prefHeight` 与实测仍可能差几像素（实测残留 ≤12px）。估算值只影响未物化行的占位与滚动条比例，不影响已物化内容。
- **未验证**：真机手感、图片/代码块等高度不可预估的行、125%/150% 缩放。
- **日期**：2026-12-08

## 2026-12-08 — 会话区允许被压到 0 宽，标题栏用 maxWidth 钉在场景宽度

- **改了什么**：`Workbench` 中央区 `center.setMinWidth(0)`；`clampPanelWidths()` 预算改为场景宽度并按真实最小宽兜底（必要时折叠右栏）；`FxWindow` 把 `titleBar.maxWidth` 绑定到 `scene.widthProperty()`。
- **为什么**：右栏展开时工作台最小布局宽度 ≈1026 > 最小窗口内容区 944，根节点按最小宽布局时标题栏一起被撑宽，三枚系统按钮落在窗口外且不会自愈。要么让会话区可压窄，要么让标题栏不跟随溢出。
- **取舍**：会话列在最小窗口 + 双栏时会被压到 ≈300px（可读但偏窄），换来系统按钮永远可用；`maxWidth` 绑定让标题栏在任何内容溢出时都不超出场景，代价是标题栏不会随溢出的内容变宽（本来也不需要）。
- **未验证**：真机连续拖拽、125%/150%、多显示器 DPI 切换下的观感。
- **日期**：2026-12-08

## 2026-12-08 — 会话滚轮翻页按「行锚点」落位，皮肤夹到底部不算用户回底

- **改了什么**：`ConversationView` 给 `scroll` 加 `ScrollEvent` 过滤器记「用户滚动 / 往上翻」时间戳；`afterLayout` 只在「刚滚过轮」的那一帧按 `pendingAnchorIndex + pendingAnchorDelta` 校正 `vvalue`；`onScroll` / `updateJump` 的「贴底即恢复跟底」在刚上翻的时间窗内跳过，下翻清空该状态。原先 `restoreVvalueAfterLayout` 的比例还原保留不动。
- **为什么**：`ScrollPaneSkin` 每次布局末尾按内容总高改写 `vvalue`，会话窗口物化与行高实测又不断改总高；比例还原把用户刚滚出来的位置拉回去，长历史上翻 15 格只挪动 463px（约一格）。皮肤把 `vvalue` 夹到底部时，`onScroll` 还会把它当成「用户回到底部」重新贴底。
- **取舍**：位置校正只覆盖滚轮帧，程序化跳转 / 直接设 `vvalue` 不被干预（`ConversationActivityTest` 依赖这一点）；不引入全局禁用皮肤修正，避免影响其它面板的滚动。
- **未验证**：真机长历史手感（滚轮 / 触控板 / 拖动滚动条）；行高估计误差大时仍有零散格位移偏大。
- **日期**：2026-12-08

## 2026-12-08 · 修复拖选抖动 / 向上跨页选区丢内容（`selectionPinBlock` 只增不减）

- **改了什么**：删除 `ConversationView` 里基于 `contiguousBlock` 的钉住块。`selectionPinBlock` 改为「选区存在期间已物化行的并集，只增不减」，超过 200 行才放弃并退回窗口内可选；`rebuildChildren` 只在目标窗口真的回收已物化行时清选区；松手后钉住继续有效。`FTextSelection` 增加场景级 `MOUSE_RELEASED` 过滤器，松开事件没落到消息列节点时也能结束拖选并停表。
- **为什么**：两轮现象——底部拖选抖动、向上跨页部分内容选不中——根因是 `BitSet.get(from, to)` 返回把 `from` 平移到 0 的相对副本，`contiguousBlock` 生成的钉住块全部变成 `{0..长度-1}`：底部拖选会把第 0 行起的旧窗口并进当前窗口，内容高度反复变化导致抖动；向上拖选会不断并回顶部行并把钉住块末端挤出窗口，导致选区被清空或截断。钉住块还以估算出的可见行为种子，模型高度与真实布局不一致时会反复放弃 / 重新取块。
- **权衡**：选区存在期间窗口只增不减，最多 200 行物化；拖选期间用滚轮整页跳转时窗口之间仍可能留下未物化空洞，本次只保证自动滚动的小步长路径连续。场景级 release 与 root filter 可能各收到一次，`onMouseReleased` 本身幂等。
- **未验证**：真机长历史 / 125% / 150% 的松手与滚动手感；窗口失焦时在应用外松开是否仍能收到 release（OS 层可能不派发）；「按住拖选 + 滚轮跳页」组合未走查。
- **日期**：2026-12-08。

## 2026-12-08 · 文件树周期刷新合并回填、内容未变不重建行

- **改了什么**：`FFileTree` 新增 `setChildren(Map<String, List<DirEntry>>)`，多个已加载目录一次替换、只刷新一次可见行；`setChildren(String, ...)` 与批量入口共用 `replaceChildren`，扫描结果与当前子项同名 / 同类型 / 同顺序时直接返回，不重建节点、不触发 `refresh()`。`Workbench.applyLoadedChildren` 改走批量入口。
- **为什么**：定时工作区刷新每 5 秒会为每个已加载（曾展开过）的目录回填扫描结果。原实现逐目录 `setChildren`，每个都扁平化可见行并做一次前后缀 diff；即使目录内容完全没变，也会在 FX 线程重复 N 次，展开目录多时形成周期性卡顿。
- **权衡**：只比较目录的直接子项（名称、类型、顺序），不比较文件大小 / 时间；文件元数据由 Git 标记与编辑页自行刷新。内容未变时跳过 `resolveDeferred`——已加载目录的延迟展开在首次装载时已经结算，之后新增的延迟路径要么在重建树时重新走加载，要么由新目录回填触发。目录内容真变化时仍保留同名节点、图标、展开态与选择。
- **未验证**：真机大量展开目录（50+）下 5 秒周期刷新的手感；未复跑全量。
- **日期**：2026-12-08。

## 2026-12-08 · 拖选自动滚动

- **改了什么**：`FTextSelection` 增加 `autoScroll(ScrollPane)` 与 `isDragging()`；拖动越过视口上下边缘时用 `AnimationTimer` 每帧推进 `vvalue`，48px 内速度从 180 线性升到 1200 px/s，单帧步长上限 50ms，并把选区终点跟到指针横向位置下最近的可见文字。`ConversationView` 在拖选期间用 `pinSelectionRows` 钉住已物化行，`rebuildChildren` 只在确实回收已物化行时清选区；anchor 改为以文本节点为锚点重算（`remapAnchor`）。
- **为什么**：长会话/长回复里按浏览器习惯拖选到视口外应继续滚动并扩展选区；窗口化会在滚动时回收行，原实现直接清空选区，导致无法跨屏选择。
- **权衡**：不把整段历史物化，只在拖选期间连续扩展窗口，上限 200 行；只跟踪视口那一块连续的行，滚轮 + 拖动同时进行导致这一块出现未物化空洞时宁可清空选区，也不能复制出缺内容的文本。固定物化的实时尾部 / 待处理行远在下方不算空洞。起点用文本节点而非纯数字偏移，多一次 `collectRuns`，换来上方补行不漂移。合成测试直接推进 `tickAutoScroll`，不依赖真实脉冲。
- **未验证**：真机手感、125% / 150%、滚轮与拖动同时进行的降级体验。
- **日期**：2026-12-08。

## 2026-12-08 · 流式 Markdown 增量解析

- **改了什么**：新增 `MarkdownStreamParser`（按行累积、切稳定前缀、缓存已完成块），`MarkdownParser` 拆出 `parseLines(lines, from, to, streaming, initialIndents)`，`MarkdownRenderer` 增加接收增量解析器的 `renderIncremental`，`ConversationView` 流式路径改用它。切点规则：空行之后的下一行、不在围栏内、最后一个非空行不含 `|`；切点保存列表缩进栈并在尾部解析时恢复。新增 `MarkdownStreamParserTest` 5 项。
- **为什么**：GPT 审查报告的 P1——每个 chunk 都 `MarkdownParser.parse(全文)`，切分、扫行、行内解析全部随消息长度线性增长，单条超长回复会越来越慢。窗口化解决的是滚动，不解决流式增长。
- **权衡**：只切「结构上已经不可能再变」的前缀，不做任意行级快照；因此单个超长段落或未闭合围栏仍会作为尾部逐片重解析（这是「尾块」语义的固有成本）。为避免表格被后文改写，最后一个非空行含 `|` 时不切，表格附近会多解析几行，但不会错误固化。字符串版 `renderIncremental` 保留给测试，历史回放本来就走整篇 `render`；两版共用节点对账。
- **未验证**：真机长回复流式观感（节点更新路径未变）；未测单个超长段落 / 未闭合围栏的最坏情况收益。
- **日期**：2026-12-08。

## 2026-12-08 · 无选区流式刷新不再扫描文本树

- **改了什么**：`FTextSelection.refresh()` 在 `anchor / focus` 未激活时直接返回，不再 `collectRuns()`；TEXT 光标改为文本节点创建时设置（`FMessageBody` 的段落 / 标题 / 列表正文 / 行内 `Text`；`FMessageTable.Cell` 原本已设），`bindScene` 与 `thread` 子节点变化仍会补收。新增 `FTextSelectionTest#refreshWithoutSelectionDoesNotScanTextTree`。
- **为什么**：GPT 审查报告的 P1——流式每片都 `selection.refresh()`，无选区时也递归整棵树并逐个 `localToScene` 算文字包围盒。窗口化后扫描范围已缩到一个窗口，但仍是每 chunk 的固定浪费；无选区时这些 run 只用于注入光标，命中测试在按下时本来就会 `collectRuns()`。
- **权衡**：光标语义从「refresh 时扫全树」改为「创建时设置 + 结构变化补收」。第三方或后续新增的文本节点若忘记设 cursor，会退回 `thread` 根节点的 TEXT 继承光标（观感一致，但显式属性为空）；因此文档写明新增文本节点要自设光标。
- **未验证**：真机流式更新时光标 / 已存在选区高亮的跟随；未做帧耗时对比（窗口化后绝对收益有限，主要消除每片的全窗包围盒计算）。
- **日期**：2026-12-08。

## 2026-12-07 · 会话消息列窗口化

- **改了什么**：`ConversationView` 引入 `Row` 模型与 `BitSet materialized`，消息列只在场景里保留「视口可见行 + 上下各 6 行 + 实时尾部行」，窗口外的连续行折叠成透明占位 `Region`（高度 = 行高之和 + 行距）；少于 24 行 / 空态 / `setContent` 全部物化。行高首次进入视口实测并缓存，未测过的用估算值，布局后按锚点补偿滚动位置。流式消息、工具段、未决审批 / 提问固定物化；窗口重建前清空 `FTextSelection` 选区。`setItemsProgressive` 改为「只装模型 + 物化窗口」，不再逐批建全部节点。`docs/UI_DESIGN.md` §6.2 新增「会话列窗口化」、§4.3 撤销缓存结论并指向窗口化，`docs/HANDOFF.md` §2.25 记录实测。
- **为什么**：§2.24 证明长会话滚动成本随场景图节点总数线性增长（300 条约 43ms、600 条约 54ms），窗口化是唯一能把帧耗时压成常数的办法；按节点缓存已被证伪（打爆 Prism 512MB 纹理池）。
- **权衡**：跨消息选区降级为「窗口内可选」——窗口外的节点不存在，`FTextSelection` 的全局文本偏移锚点无法映射，重建窗口时主动清空选区（用户已确认接受）。保留 `VBox` 而不是换 `VirtualFlow`，是为了保住空态 `Vgrow`、居中和现有小列表的精确节点断言；代价是占位块需要自己维护高度公式，并用估算值处理未测行。滚动条比例会随测量轻微变化，但可见行布局与锚点位置不受影响。
- **未验证**：真机 125% / 150% 的滚轮 / 拖动滚动条 / 触控板手势；首次跨段跳转有一次约 30–40ms 的批量建窗脉冲；选区降级观感。
- **日期**：2026-12-07。

## 2026-12-05 · 移除会话滚动按节点缓存

- **改了什么**：`ConversationView` 删除 `scrollCacheIdle` / `scrollCaching` / `cacheWhileScrolling()` / `releaseScrollCache()` 与 `CacheHint` 导入，`vvalue` 监听只保留跟底判定；删除 `ConversationScrollCacheTest`。`docs/UI_DESIGN.md` §4.3、`docs/HANDOFF.md` §2.19 / §2.24、`.agents/TODO.md` 同步撤销 2026-12-04 的结论。
- **为什么**：2026-12-04 的「滚动期间按节点缓存」建立在「滚动帧在重栅格化文字」的判断上；实测长会话的真正成本是**场景图节点总数**——消息列是普通 `VBox`，历史全部常驻，滚动时整窗变脏、Prism 关闭子树预裁剪，每帧遍历并绘制全部历史节点。按节点缓存给每条消息分配一张全尺寸纹理（125% 下约 2.5MB），200 条约 500MB，逼近 Prism 默认 `maxvram=512MB`；超出后纹理逐出、每帧重建，300 条消息从约 43ms 恶化到 133–177ms（停手 160ms 再滚首帧另加约 100ms）。
- **权衡**：移除后短会话不变（≤100 条仍 16ms 左右），长会话回到无缓存的基线（300 条约 43ms、600 条约 54ms）；要压成常数只能窗口化。对照实验：`-Dprism.maxvram=2g -Dprism.targetvram=1g` 下同一份 300 条会话恢复到 18ms，证明瓶颈是纹理池而非文字栅格化。
- **未验证**：真机 125% / 150% 长会话手感（移除后应立即变清晰，不再有停手 160ms 的过渡）；虚拟化设计当时未开始（2026-12-07 已完成，见上）。
- **日期**：2026-12-05。

## 2026-12-05 · 应用图标换成 block squircle

- **改了什么**：用户提供新几何 `fablecode-f-block-squircle.svg`（圆角方块底 `#6c5bff` + 白色块状 F + 右下短横，3 条 path），存为 `design/brand/fablecode-f-block-squircle.svg` 并同步到 `app/src/main/resources/com/fablecode/ui/brand/`；删除旧 `fablecode-f-italic.svg`，`AppIcon.BRAND_SVG` 指向新文件。按 96% 填充率在最外层补 `translate(32 32) scale(1.1852) translate(-32 -32)`，用 `AppIcon.brandMark(size)` 重新生成 16 / 24 / 32 / 48 / 64 / 128 / 256 七档 PNG 与 `fablecode.ico`（7 项，256 记 0）。`docs/UI_DESIGN.md` §11.1 同步形态与文件名。
- **为什么**：用户重新设计了图标几何并要求全部替换；F 由斜体改为直边块状，右下短横保留，整体更规整。
- **权衡**：用户提供的 SVG 外层只有 `scale(0.96)`，squircle 实际占画布约 81%；沿用 2026-12-04 已拍板的 96% 填充率（用户本轮确认「沿用 96%」），所以在外层补 `scale(1.1852)`。实测 64 档 bbox 62/64、256 档 246/256，16 / 32 档因抗锯齿铺满。若以后想回到更松的 81%，只需去掉最外层 `scale(1.1852)` 后重生成。
- **未验证**：真机任务栏 / 托盘 16px 目视、深浅任务栏对比、125% / 150% 标题栏标记；Windows 图标缓存可能继续显示旧图标；便携包尚未重建。
- **日期**：2026-12-05。

## 2026-12-04 · Git 只读 diff 页签

- **改了什么**：`GitService.readDiff` 读取「工作区（含已暂存）相对 HEAD」的 unified diff（`--no-color --no-ext-diff --unified=3 HEAD -- <path>`，10s 超时、40 万字符上限、二进制标记、无 HEAD 时降级为 index + 工作区两段）；新增纯解析器 `DiffText`（hunk / 上下文 / 增删 / 无换行标记 + 双行号）与 `DiffLinesView` / `DiffPane`（虚拟化行、双行号列、增绿删红、提示条）；Git 面板双击与右键 `Open diff` 打开 `diff:<path>` 页签，Git 刷新时重载，关闭即释放。未跟踪文件在 UI 侧合成「全部新增」。`docs/DESIGN.md` §8 增 8b、`docs/UI_DESIGN.md` §8.1 补规格。
- **为什么**：用户提出「git diff view」，并定下入口（Git 面板点文件 + 右键菜单）、范围（只看工作区改动）与只读属性。原面板只能打开文件本身，看改动要去外部工具。
- **权衡**：不做 staged / worktree 三态切换，也不做 stage / unstage 与行级操作——保持「一个按钮一种结果」；代价是暂存区与工作区混在一段 diff 里（以 HEAD 为基准，正是「工作区改动」的语义）。diff 行不做语法着色（维持可读的增删配色），长行按视口裁切，与代码页签一致。
- **未验证**：真机大仓库（几千文件、二进制大文件）打开 diff 的响应；浅色主题与 125% / 150% 下的增删底色对比度；rename 只显示一侧路径的观感。
- **日期**：2026-12-04。
## 2026-12-04 · 应用图标换成 squircle 版（紫底 + 白 F + 右下短横）

- **改了什么**：`design/brand/fablecode-f-italic.svg` 与运行时资源 `app/src/main/resources/com/fablecode/ui/brand/fablecode-f-italic.svg` 换成用户提供的新稿：圆角方块底 `#6c5bff` + 白色斜体 F + 右下短横，3 条 path（旧稿只有 2 条白色 path、无底色）。重新生成 16 / 24 / 32 / 48 / 64 / 128 / 256 七档 PNG 与 `fablecode.ico`；`BrandMarkTest` 的固定色 path 数由 2 改为 3。`docs/UI_DESIGN.md` 品牌图标段补当前形态描述。
- **为什么**：用户重新设计了应用图标并要求整体替换；旧稿在深色任务栏/浅色标题栏上缺底色，视觉权重偏弱。
- **权衡**：标题栏 16px 标记从「裸 F」变成「带底色的方块」，视觉更重、更像应用图标而不是字形；底色是固定品牌紫，不随浅色/深色主题变化（保持与其他平台图标一致）。七档位图改为由 `AppIcon.brandMark(size)` 这个矢量节点快照生成，和标题栏共用同一份几何，不再依赖外部 SVG 光栅化脚本；代价是重新生成时必须用应用的 `target/classes`（依赖 `SvgParser`）。
- **未验证**：真机任务栏 / 托盘 16px 目视与深浅任务栏对比；125% / 150% 缩放下标题栏标记的观感；Windows 图标缓存可能让资源管理器继续显示旧图标（重启资源管理器后才会刷新）。
- **补：画布填充率（同日，两轮）**：新稿自带 5/64 安全边，位图内容只占画布 81.2%，任务栏 / 托盘 / 标题栏都比旧图标小一圈。先在 SVG 最外层加 `translate(32 32) scale(1.0802) translate(-32 -32)` 放大到 87.5%（与旧稿 16 / 32 档的 14/16、28/32 一致）仍偏小；按要求再提到 **96%**（`scale(1.1852)`），七档位图与 ICO 重新生成，实测 64 档 62/64、256 档 246/256，16 / 32 档因抗锯齿实际铺满。
- **日期**：2026-12-04。

## 2026-12-08 · 模式解析：configOptions 无 mode 时回退旧版 modes

- **改了什么**：`AcpModeState.parse` 在 `configOptions` 里找不到 `category=mode` / `id=mode` 的 select 时，不再直接返回空，而是回退解析 `modes.availableModes` + `currentModeId`；切换继续走 `session/set_mode`。
- **为什么**：`doubao --acp`（2.39.2）的 `session/new` 同时返回 `configOptions`（`_permissions` / `model` / `effort`）与旧版 `modes`，权限模式只在 `modes` 里。旧逻辑「只要声明了 configOptions 就以它为准」直接判成空列表，表现为「获取不到权限列表」。已用真实子进程验证返回结构，并确认 `session/set_mode` 可用（返回 `{}`）。
- **权衡**：仍然不从 `_permissions` 这类无 `category` 的选项猜模式，避免与 `modes` 两套并存互相打架；`configOptions` 里确有 mode 时依旧以它为准，不回退。
- **未验证**：真机 UI 走查（芯片显示与切换）；其他 Agent 是否存在同类混合形态。
- **日期**：2026-12-08。
## 2026-12-08 · 目录列举按 mtime 缓存

- **改了什么**：`WorkspaceService.listDirectory` 用 `DirectoryListingCache` 按「绝对路径 + mtime」缓存列举结果；mtime 落在最近 2 秒内的目录不信任缓存，每次重新列举；切换项目根时清空缓存。`docs/DESIGN.md` §9.2 补规格。
- **为什么**：5 秒周期刷新会为每个已加载目录重复遍历；上一轮把多目录回填合并成一次行刷新只省了节点重建，系统调用还在。
- **权衡**：只缓存「名字列表」，不缓存文件内容与 Git 状态；目录 mtime 在子文件内容变化时不更新，但列举只关心名字，因此可接受；对 mtime 粒度粗的文件系统用 2 秒窗口兜底，代价是刚改过的目录多遍历一次。
- **未验证**：真机 50+ 目录的命中率与手感；网络盘 / FAT 设备；缓存条目数没有上限。
- **日期**：2026-12-08。
## 2026-12-04 · 工具展示文本剥离 ANSI 与控制字符

- **改了什么**：新增 `com.fablecode.text.AnsiText`（CSI / OSC / DCS / 两字节转义整段移除，CRLF 归一为 LF，其余 C0 / DEL / C1 丢弃，换行与制表符保留，残段直接丢到文本末尾）；`ToolCallEntry.merge` 在合并协议字段（title / description / name / location / input / output / contentLines）时先清洗，清洗后为空的字段不覆盖旧值。`docs/UI_DESIGN.md` §6.2 补规格。
- **为什么**：工具输出是终端原始输出，会带 SGR 颜色、光标控制与 OSC 8 超链接。应用没有终端层，这些码被原样交给 `Label`——详情里画出 `[32;1m` 之类的参数，控制字符还会一起进入 DirectWrite 排版。抽查会话 `2431…`：106 条工具详情里共有 869 个 U+001B。同期排查的两份 JVM 崩溃日志（`JFXTextRendererGetGlyphOffsets` 空指针，JavaFX 27.0.1 原生缺陷）也落在「工具详情 Label → ScrollPane」这条测量链路上，剥离控制字符既修显示、也缩小该缺陷的触发面。
- **权衡**：detail 不再是字节级「原文」——CRLF 归一、转义码消失；对 GUI 展示这是期望行为（换行与制表符仍保留）。不做 ANSI 着色（不引入终端模拟），也不处理 Markdown 正文里的转义码。
- **未验证**：JavaFX 原生缺陷本身未修，真机崩溃是否因此消失无法由此证明，只能确认触发面变小；浅色主题与三档缩放下 detail 的可读性未走查。
- **日期**：2026-12-04。

## 2026-12-04 · 会话滚动期间按节点缓存（替代完全虚拟化）

- **改了什么**：`ConversationView` 在用户滚动（`programmaticScroll=false` 的 vvalue 变化）时给消息列子节点开 `cache=true` + `CacheHint.SPEED`，`PauseTransition` 停表 160ms 后全部解除；活动行跳过（挂着流光，缓存会每帧失效）。`docs/UI_DESIGN.md` §4.3 补规格。
- **为什么**：会话列是普通 `VBox`，滚动帧要重新栅格化每个可见节点的文字；这是性能分析里「会话区不做虚拟化」的放大器。完全虚拟化需要重做索引式节点管理与跨消息选区模型（`FTextSelection` 依赖全部消息在场景里），风险与工期都不成比例；按节点缓存以极小改动拿到滚动帧的主要收益。
- **权衡**：滚动期间文字使用缓存纹理，125% / 150% 下快速滚动可能瞬时发虚，停手 160ms 即恢复清晰；节点对象仍全部存在（内存不降），只省滚动期的栅格化与绘制。
- **未验证**：真窗口长会话滚动与三档缩放的发虚程度；每帧耗时未复测（预期改善但本轮未测）；未复跑全量。
- **日期**：2026-12-04。
## 2026-12-04 · 流光 30fps + 设置页只挂当前分区

- **改了什么**：`FTextShimmer` 由 `Timeline`（每帧推进）改为 `AnimationTimer` 按 33ms 节流推进（同一格内的重复回调直接丢弃），`isRunning()` 改读自有运行标志；`SettingsPane` 的内容宿主只挂当前分区页（五个分区对象仍全部构造，回填与草稿不丢），`showPane` 用换页代替五页同时 `visible=false`。`docs/UI_DESIGN.md` §4.3 / §9.1 补规格。
- **为什么**：性能分析里点名的两个放大器——① 流光每帧给文字换 `textFill`，等于每帧重新栅格化文字（60fps 下翻倍）；② 设置页首次打开一次性挂五页，单次 CSS Pass 230ms（Appearance 枚举系统字体、Agents 建表）。本机 UHD 630 上这两项都在可感知区间。
- **权衡**：流光 30fps 与 60fps 的观感差别在 1.2s 软扫光上几乎不可见，换来文字重栅格化减半；设置页按分区挂载后，未显示分区的节点不参与 CSS / 布局，代价是切分区要多一次换页（可忽略）。
- **未验证**：真窗口流光观感（30fps 是否有顿挫）；设置页首次打开的实测耗时（预计大幅下降但本轮未测）；未复跑全量。
- **日期**：2026-12-04。

## 2026-12-04 · 面板滚动视口默认关闭缓存

- **改了什么**：`FScrollPane` 在皮肤创建 / 替换后把 `.viewport` 设为 `cache=false` + `CacheHint.DEFAULT`；新增 `FScrollPane.disableViewportCache(ScrollPane)`，页签横向条（`FTabBar`）与会话队列（`SessionPane.queueScroll`）两个原生 `ScrollPane` 也接入。`docs/UI_DESIGN.md` §4.3 与 `docs/DESIGN.md` §8.1 补规格。
- **为什么**：JavaFX `ScrollPaneSkin` 默认 `viewRect.setCache(true)`，缓存失效粒度是整个视口。文件树 hover 只改一行，也会重建整张视口纹理并重画全部节点；本机 UHD 630 + 单通道内存实测单帧 15ms、滚动平均 25.6ms 且 15% 的帧超过 33ms，直接表现为鼠标反馈慢半拍。
- **权衡**：关闭后 hover 单帧降到 7ms，滚动平均 20.5ms、超 33ms 帧降为 0，`CacheFilter rebuilding` 归零；代价是视口内文字改走窗口级 LCD 子像素平滑（更清晰，但文字栅格化略重），以及极少数「整块视口被祖先动画复用纹理」的场景失去缓存收益——本应用没有这种场景。未保留按面板开关，避免同类问题在别的容器复发。
- **未验证**：真窗口长文本滚动 / 高 DPI 三档缩放手感；独显机器与 macOS / Linux 的对比；本轮未复跑全量。
- **日期**：2026-12-04。

## 2026-12-04 · Workbench Git 写操作独立成控制器

- **改了什么**：`docs/DESIGN.md` 的拆分约定补充 Git 落点——分支切换、fetch / pull / merge / commit / push、回滚 / 删除未跟踪移到 `WorkbenchGitActions`；`Workbench` 只保留工具按钮、面板 / 覆盖层 / 任务中心等宿主能力，以及 `branchSwitching()` 门禁。
- **为什么**：这些流程共享「确认 → 后台执行 → 完成重扫」的骨架，但分支切换、同步操作、破坏性回滚的确认弹窗与并发约束各成一类；留在 `Workbench` 里会继续和会话、工作区、设置逻辑抢同一个类。
- **权衡**：控制器通过 `Host` 接口拿状态与副作用，不直接持有 `Workbench`，也不把 `Workbench` 的私有字段暴露成公开 API；分支确认框与三个进行中标志改由控制器自持，`Workbench` 切工作区 / 自动刷新只读 `gitActions.branchSwitching()`。工具按钮的禁用仍在 `Workbench`（按钮属于布局），由 `Host.setToolsDisabled` 回调。
- **日期**：2026-12-04。

## 2026-12-04 · Workbench Logs 抽屉独立成视图

- **改了什么**：`docs/DESIGN.md` 的拆分约定补充第三阶段落点——Logs 的过滤条、级别 / 通道过滤、实时增量节流、跟底、行渲染整体移到 `WorkbenchLogsView`；`Workbench` 只保留抽屉页签挂载、`syncDrawerUi()` 可见性同步和 `WorkbenchLogTest` 使用的三个包内钩子。
- **为什么**：日志视图有独立的 200 行环形上限、100ms 合并窗口、监听器生命周期和预览 / 生产两套数据源，与工作区的会话 / Git / 文件逻辑没有共享可写状态；留在 `Workbench` 里只会让每次抽屉改动都碰到 4000 行文件。
- **权衡**：不拆 Output 抽屉——stderr 缓冲与 `SessionController` 生命周期、`scrollToTail` 还有耦合，留到 Git 之后单独处理。`WorkbenchLogsView` 通过 `BooleanSupplier` 判断预览模式，而不是把 `Workbench.preview` 暴露出去；测试钩子继续委托，`WorkbenchLogTest` 不用改。
- **日期**：2026-12-04。

## 2026-12-04 · 设置页分区页自持草稿、脏态与页脚

- **改了什么**：`docs/DESIGN.md` 的「大型壳类拆分约定」补充设置页第二批的落点——`SettingsPane` 只保留导航、分区显隐与对外门面；`SettingsLoggingPage` / `SettingsGitPage` / `SettingsAppearancePage` / `SettingsAgentsPage` / `SettingsAboutPage` 各自持有控件、草稿、脏标记、保存 / 回滚，页脚统一用 `SettingsFooter`，排版统一用 `SettingsChrome`。
- **为什么**：五个分区的保存 / 脏标记 / 只读 / 冲突处理互不相干，却挤在同一个 2300 行类里共享字段；拆完后改一个分区不会再碰到其他分区的状态，页脚也能独立复用。
- **权衡**：`SettingsPane` 保留原有的 `setLogging*` / `setGit*` / `setFonts*` / `setAgentSaver` / `stageCommandRunner` / `saveAgents` / `revertDraft` 等包内或公开方法作为委托门面，`Workbench` 与既有测试不用改调用点；分区页之间不共享可写状态，切换分区只 `setVisible` / `setManaged`，不自动保存也不丢弃草稿。Appearance 的预览在切回该分区时重算一次，避免离屏截图和真实切换时字体不刷新。
- **日期**：2026-12-04。

## 2026-12-04 · 大型壳类按职责分阶段拆，不为行数拆单一机制类

- **改了什么**：`docs/DESIGN.md` 架构约定新增「大型壳类拆分约定」——`Workbench` / `SettingsPane` / `SessionPane` / `SessionController` / `AcpSessionService` 按职责分阶段拆；`FTabBar` / `FPopover` / `FTextSelection` 这类单一机制类不再拆。第一阶段已落地：预览场景解析移到 `PreviewScene`（`Workbench` 4546 → 4356 行），设置页静态排版助手移到 `SettingsChrome`（`SettingsPane` 2300 → 2213 行）。
- **为什么**：五个壳类各自承担 5 类以上互不相干的状态与流程，改一处要跨几百行找关联；但行数本身不是拆分理由——单机制类拆开只会增加跳转成本，且容易破坏封装与测试。
- **权衡**：拆分不改变任何公开 / 包内 API，测试使用的 `Workbench` 钩子继续保留；每阶段只做「纯搬运」或「一个完整职责」，该阶段的定向测试与离屏截图通过后，下一阶段才动行为更复杂的保存 / 脏标记 / ACP 时序代码。`PreviewScene` 复用 `Workbench` 的面板 / 抽屉 id 常量（包内可见），避免预览层自造一套标识。
- **日期**：2026-12-04。

## 2026-12-04 · 状态栏上下文必须由当前页签与页签内部状态推导

- **改了什么**：`docs/UI_DESIGN.md` 状态栏两处——设置页签显示 `Settings · 当前分区` 且**在设置页左栏切分区时立即同步**（不依赖页签重新选中）；文件页签的 ` · Modified` 取实时 Git 状态，与页签标题颜色同源，不再用打开文件那一刻的 `FilePreview.modified` 快照。
- **为什么**：`updateStatus()` 是推送式，只挂在页签选中 / 后台任务 / 会话状态上；设置页内部切分区不改页签，状态栏因此停在旧分区。文件页签的修改标记与标题颜色用了两个来源，磁盘 / Agent 改动后只有标题变、状态栏不变。
- **权衡**：设置页新增一条 `setOnPaneChanged` 回调（只在分区实际变化时触发），而不是让状态栏去轮询导航；`Modified` 改为每次 `updateStatus` 查 `gitMarks`，不额外读盘。工作区扫描失败不再直接写 `No project open`，改由同一个上下文函数决定——扫描失败不等于没有打开项目。
- **日期**：2026-12-04。

## 2026-12-03 · 浮层滚动条必须贴卡片内缘

- **改了什么**：`docs/UI_DESIGN.md` 浮层一节新增「滚动条贴卡片内缘」——`.f-popover` 不留内边距，5px 内边距加在标题行与 `.f-popover-body` 上。
- **为什么**：用户反馈浮层滚动条离右边框有明显空白。`ScrollPaneSkin` 把纵向滚动条画在 `ScrollPane` 的内边距之外（内边距只推内容），所以卡片上的 5px 等于把整条滚动条往里推 5px；滑块自身再内缩 2px，合计 7px。原型里 WebKit 滚动条贴容器边缘，2px 只是滑块自己的透明边框。
- **权衡**：改的是内边距归属而不是"给滚动条加负偏移"之类的补丁；内容左缘 `1+5+8=14` 保持不变，所以所有浮层的文字位置不变，只有滚动条与行悬停底色向右扩 5px。回归 `PopoverScrollbarInsetTest` 盯住"滑块右缘距卡片内缘 ≤1px"。
- **日期**：2026-12-03。

## 2026-12-03 · 脚本统一抑制 JDK 24+ 启动告警

- **改了什么**：新增 `scripts/_jvm-quiet.ps1`，作为 `scripts/` 下所有启动脚本共用的 JVM 参数入口；`run-ui` / `run-app` / `run-cli` / `preview-ui` / `fx-smoke` / `package-portable` 均接入。
- **为什么**：这两段 WARNING 来自 Maven 自己的 JVM（jansi 的 `System::load`、guava 的 `sun.misc.Unsafe`），与业务代码无关，但每次跑脚本都刷屏，掩盖真正的输出。
- **权衡**：只在 JDK 版本支持时追加参数（`--enable-native-access` ≥17、`--sun-misc-unsafe-memory-access` ≥24），避免老 JDK 上因未知参数直接起不来；`MAVEN_OPTS` 采用追加而非覆盖，用户自定义参数保留。模块化 JavaFX 脚本用 `ALL-UNNAMED,javafx.graphics`，非模块化脚本只用 `ALL-UNNAMED`——写错任何一个方向都会换来新的告警。
- **日期**：2026-12-03。

## 2026-12-03 · 浮层文字必须真正参与 LCD 平滑

- **改了什么**：`docs/UI_DESIGN.md` §4.3 新增「浮层文字必须真正走 LCD 平滑」——`FPopover` 的滚动视口不得开 `cache`，否则内容先画进带 alpha 的离屏纹理，Prism 放弃 LCD 子像素平滑，即使全局 `-fx-font-smoothing-type: lcd` 生效也会退化成灰阶。
- **为什么**：用户反馈浮层文字比浮层外发虚。定位发现节点 `FontSmoothingType` 已是 `LCD`，问题在 `.viewport` 默认 `cache=true`；实测同一字体下缓存开 `avgSpread 11.8 / maxSpread 14`、关掉 `38.4 / 97`，与普通 Label 对照（`40.9 / 93`）一致。去掉卡片 `DropShadow` 无改善，排除阴影。
- **权衡**：关缓存意味着浮层内容每次重绘；浮层内容小、几乎全是文字，重绘成本可接受，换来文字锐度。与 Appearance 的 `smoothing` 设置（LCD / Gray）不冲突：用户选 Gray 时本就应看到灰阶。
- **日期**：2026-12-03。

## 2026-12-02 · 选区高亮带改为固定高度 + 行盒中心对齐

- **改了什么**：`FTextSelection` 删除 `BAND_SLACK` / `BAND_TOP_INSET` / `mixedCodeAndText` /
  `isInlineCode` / `padBand`，改为 `BAND_PAD = 2.0` 与 `bandHeight(font) = 字体行高 + 2`；
  `clampBand` 把每行直线子路径换成固定高度矩形，并以原行盒中心为基准上下均分
  （`top = lineMinY + (lineHeight - bandHeight) / 2`）。TextFlow 用正文主字体行高；直接 `Text`
  用自身字体行高；`Label` 的 `LabeledText` 行盒已包含 Label 行距，保留完整行盒（传 0）。
- **理由**：旧逻辑把行盒顶边当锚点，截平只改底边、顶部内缩只改顶边；行内代码撑高行盒、基线相对
  下移后，顶边固定，任何单方向裁切都无法让文字回到蓝底中间。上一轮只收紧 `BAND_SLACK` 没有解决
  锚点问题，用户仍看到“上紧下松”。
- **权衡**：高亮带不再保留 1–2px 抗锯齿余量，而是统一 `字体行高 + 2` 并上下均分；混排行与纯文字行
  高度一致，Label 仍按自身完整行盒，不强行压到字体行高。若未来引入更大字号的内联代码，`bandFont`
  仍取最大字号，基准会随之抬高。

## 2026-12-02 · 页签按下改用自定义 :tab-pressed（内置 :pressed 会被 Node 自动传播）

- **改了什么**：`FTabBar.TabView` 的页签正文按下态由 JavaFX 内置 `:pressed` 改为自定义
  `PseudoClass.getPseudoClass("tab-pressed")`（`TAB_PRESSED`）；只在“非关闭手势”分支置位，
  release / exit 复位。应用层选择器 `.f-tab:pressed` 改为 `.f-tab:tab-pressed`，仍保留
  `-fx-background-insets: 0`。关闭按钮继续用自己的内置 `:pressed`。
- **理由**：`javafx.scene.Node` 在每次主键按下时由 preprocess 派发器从事件目标逐级向上 `setPressed(true)`，
  发生在本节点派发链执行完之后且不检查 `consume()`。所以按关闭按钮时页签也必然进入 `:pressed`，
  手动 `pseudoClassStateChanged(false)` 还会被随后覆盖。要区分“按在页签正文”与“按在 X 上”，
  只能改用组件自己的伪类。
- **权衡**：页签按下不再是平台内置状态，第三方皮肤若只写 `.f-tab:pressed` 不会生效；换来的行为确定：
  X 按下只点亮 X。事件仍 `consume()`，但只用于阻断页签选中 / 拖动分支，不再承担阻止整枚页面变色的职责。

## 2026-12-02 · 页签不走通用 FRows，pressed 样式重置 insets

- **改了什么**：`FTabBar.TabView` 不再调用 `FRows.install`，因此不挂 `f-row`；pressed 只在页签自己的
  `setOnMousePressed` 的“非关闭手势”分支点亮，`setOnMouseReleased` / `setOnMouseExited` 复位。
  `isCloseGesture` 保留 `closePressActive`、`close.isPressed()`、target / pickResult，并把几何兜底
  改成关闭按钮视觉盒外扩 4px；按下时几何命中区先行，X 槽位永远不点亮正文；按下判定关闭、抬起仍在命中区时补一次 `removeTab`。
  应用层 `.f-tab:pressed` 同时写 `-fx-background-insets: 0`。
- **理由**：第二次修复后真窗口仍出现「X 按下 + 页签顶部 sunken 线」。根因不是单次 target 漏判，而是页签
  同时挂了通用 `FRows`，应用层 `.f-row:pressed` 会把整枚页签刷成 `--sunken`；`FRows` 与页签自己的
  按压处理是两套独立判断，只要漏一次就同时点亮。去掉通用行反馈后，即使极端皮肤仍把 target 重定向，
  也不会再画出整枚页签的 pressed。另：只补 `.f-tab:pressed` 颜色不够——激活页签的 `.f-tab:active`
  带 `-fx-background-insets: 0 0 34 0, 2 0 0 0`，按下色会只落在顶部 2px，正文看起来没有反馈；
  必须把 pressed 的 insets 归零才能整块变深。
- **权衡**：页签不再有通用行的 pressed 底色，改由应用层 `.f-tab:pressed` 单独提供正文按下反馈；
  关闭按钮不点亮它。这是有意的，页签的“按下”由 X 按钮自身 `:pressed` 表达。关闭命中区左右各多 4px，
  换来真实鼠标落在 X 边缘时仍能关闭，代价是极窄的一条页签右侧留白也算关闭手势。
  > 2026-12-02 追加：`.f-tab:pressed` 已由自定义 `:tab-pressed` 取代，原因见上一条 HB-086。

## 2026-12-02 · 文件树单击打开 + 右键动作菜单

- **改了什么**：`FFileTree` 行点击只接受主键 `clickCount == 1`；文件单击 `onOpen`，目录单击展开 /
  收起，双击第二下忽略。右键先选中行，再弹 `FPopover`：`Open in Explorer` 对文件 / 目录都显示，
  `Add to current conversation` 仅文件显示。
- **理由**：用户明确要求把双击改为单击；右键菜单先收敛到两个高频动作。
- **权衡**：单击即选中并打开，选中与打开不再分离；附件走 `SessionPane.attachFiles` 复用 8 文件上限
  与图片分流。`FileActions.reveal` 对文件只打开父目录，不是 Explorer 精确选中，待真机确认是否需要改。

## 2026-12-02 · 列表标记与正文间距 2 → 2.5px

- **改了什么**：`docs/UI_DESIGN.md` §6.2「列表排版」的标记列间距从 2px 改为 2.5px，正文左缘从 22px 改为 22.5px（嵌套第二层从 42 → 42.5px）；`FMessageBody.MARKER_GAP` 与 `FMessageBodyListTest` 同步。
- **理由**：用户要求把 dot 与后续内容的间距调到 2.5。
- **权衡**：正文左缘比原型 20px 多 2.5px（原为多 2px），换取 1–2 位序号共用同一列；数值仍是半像素，缩放后由 JavaFX 四舍五入，不影响列对齐。

## 2026-12-02 · 文档分层与归档

- **改了什么**：`HANDOFF.md` 只保留当前基线 / 最近完成 / 未验证项 / 下一步；`TODO.md` 只保留可执行待办；
  2026-11 的交接、待办、审计、发布说明、决策记录移入 `archive/`，新增 `docs/README.md` 统一入口。
- **理由**：此前 `HANDOFF.md`（239KB）与 `TODO.md`（187KB）逐条复制同一批已完成任务，历史越长越难判断
  “现在在哪”；一个事实保留一处真源。
- **权衡**：历史不再出现在默认阅读路径，需要追溯时多一次跳转；归档文件不改写，避免破坏证据。

## 2026-12-01 · Appearance 字体平滑改为可选

- **改了什么**：`AppSettings.Fonts.smoothing` 增加 `GRAY` / `LCD`，默认 `LCD`；设置页
  `Appearance → Fonts → Font smoothing` 提供两档。正式会话生成全局 `*` 规则，设置页预览只用
  `.fx-font-preview *`，保存后才替换。
- **理由**：全局 LCD 在 100% 缩放下更锐利，但放大或特定显示器上会有彩边；用户要求把选择权收进设置。
- **权衡**：旧 `settings.json` 缺字段自动回 LCD，不升结构版本；未知枚举字符串目前会让 Jackson
  回退整份默认设置，容错测试待补。

## 2026-12-01 · 自定义滚动条皮肤

- **改了什么**：`FScrollBarSkin` 替换所有 `.scroll-bar` 默认皮肤，滑块最小 40px（短轨道最多一半），
  省略两端箭头，保留轨道点击 / 拖动 / 键盘；`base.css` 通过 `-fx-skin` 全局接入。
- **理由**：JavaFX 默认 `minThumbLength = 1.5 × 宽度`，10px 细条只有 15px，长内容时滑块过短。
- **权衡**：轨道点击改为“直接跳到点击位置”，与原生分页不同；尚未真窗口手感验收。
  `ScrollBarSkin.minThumbLength()` 是包私有，不能继承覆盖，因此自实现而非复制 GPL 源码。

## 2026-12-01 · 页签关闭按钮排除行按下态

- **改了什么**：`FRows.install(Node, Predicate<MouseEvent>)` 新增过滤器；`FTabBar.TabView` 在关闭按钮
  子树内不置 `:pressed`，事件不 consume。
- **理由**：`MOUSE_PRESSED` 从关闭按钮冒泡到页签根节点，旧实现让整枚页签出现 pressed 背景。
- **权衡**：过滤器只决定整行是否进入 pressed，不影响关闭按钮自身状态与点击。

## 2026-12-01 · Manage agents 作为真实入口

- **改了什么**：Agent chip 浮层最后一项去掉 `SETTINGS` 图标，改为执行 `onManageAgents`；
  `Workbench.wireSessionPane` 注入 `openSettings(PANE_AGENTS, "normal")`。
- **理由**：原菜单项只有视觉，无响应；图标与文字入口重复。
- **权衡**：菜单每次展开前重建，回调通过 `() -> onManageAgents.run()` 读取当前值，避免构造期捕获空实现。

## 2026-12-01 · Jump to latest 尺寸

- **改了什么**：28×28 → 36×36；箭头 16；投影层 36×36；右下边距 14；圆角 18。
- **理由**：28px 纯图标按钮在 1100+ 宽窗口里过小，命中区与视觉都偏弱；36px 仍不压正文。
- **权衡**：投影仍挂在 `mouseTransparent` 兄弟节点，避免 `-fx-effect` 扩大命中区（HB-075 类问题）。

## 2026-12-21 · 文件树增加复制 / 剪切 / 粘贴

- **改了什么**：`docs/DESIGN.md` §8.1.1 新增 8i；`docs/UI_DESIGN.md` §5.2 与菜单表补充文件树
  `Cut` / `Copy` / `Paste`、空白处粘贴到根、剪切行 `:cut` 压暗、重名自动编号与快捷键。
- **理由**：用户要求文件树支持复制、粘贴、剪切，并同时覆盖文件与文件夹。
- **权衡**：剪贴板用应用内状态（`paths + cut`），不走系统剪贴板：系统剪贴板无法可靠表达
  「剪切后粘贴即移动」的语义，也避免与复制文本 / 输入框粘贴互相干扰；代价是不能从资源管理器
  复制后在文件树里粘贴。重名不弹覆盖确认，而是像资源管理器一样自动追加 ` (2)` / ` (3)`，
  保证不丢数据、操作后可一步完成；代价是同目录粘贴会得到副本而不是提示。

## 2026-12-21 · 文件树重命名 + 系统剪贴板互通 + Git 删除确认框文案修复

- **改了什么**：`docs/DESIGN.md` §8.1.1 的 8i 改写为「应用内状态镜像 + 系统剪贴板互通」，补充
  `WorkspaceFileOps.rename` / `isValidName`、`INVALID_NAME` / `NAME_TAKEN`、`WorkspaceService.renamePath`；
  `docs/UI_DESIGN.md` §5.2 重写该段并补 `Rename…` / `F2`、`Renamed to <name>` 通知、外部剪贴板复制进来；
  §16 菜单表加 `Rename…` 与 Paste 显隐条件；§8.1 注明 Delete file 确认框标题 / 正文 / 按钮。
- **理由**：用户要求 ① 文件与文件夹重命名；② 复制 / 剪切 / 粘贴与操作系统剪贴板互通（上一轮自持的
  应用内剪贴板不与 OS 共用）；③ 修复 Git 面板右键删除未跟踪文件时确认框标题仍显示删除分支文案。
- **权衡**：系统剪贴板改为与资源管理器互通后，复制 / 剪切同时写入文件列表；粘贴优先沿用应用内相对路径
  与剪切标记，系统剪贴板被外部覆盖时作废应用内状态，外部来源一律按复制处理（重名自动编号、不覆盖）。
  本地限制：JavaFX 写不了 Windows 的 `Preferred DropEffect`，剪切到资源管理器侧只表现为复制；系统剪贴板
  不可用或无绝对路径时退化为纯应用内剪贴板。Git 删除确认框改用既有但此前无人使用的
  `UI_GIT_DELETE_TITLE/BODY/ACTION`，不再复用分支删除的三条文案。

## 原型偏差登记

按 `docs/UI_DESIGN.md` §16 登记，编号从 `D-001` 起，逐条累加、不删历史。当前没有未关闭的偏差。
