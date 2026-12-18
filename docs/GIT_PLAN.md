# FableCode · Git 基础操作补齐计划

> 记录日期：2026-12-17
>
> 范围：桌面端日常工作需要的 Git 基本操作。原则仍是 UI 不直接拼 Git 命令，所有写操作经
> `GitService` / `WorkspaceService`；危险操作二次确认；用户可见文案走 `I18nKeys` + 中英 bundle；
> 同一仓库写操作串行并禁用重复触发。

## 1. 已经具备的能力

- **仓库与状态**：初始化仓库（首次生成 `.gitignore`）、分支 / ahead-behind / 已修改文件摘要、自动与手动刷新。
- **差异与历史**：工作区相对 HEAD 的只读 diff、未跟踪文件全新增预览；提交图（`--all` 历史、泳道、分支胶囊配色与泳道一致）、提交详情、提交内 diff、复制完整 hash。
- **分支**：本地 / 远程分支列表与搜索、新建并切换、切换本地分支、检出远程分支、重命名本地分支、删除本地分支（未合并可确认强制删除）、删除远程分支并 prune。
- **合并**：预演冲突、把当前分支合并进本地目标分支（全程不切分支）、Accept Yours / Theirs、标记已解决、Continue / Abort；合并成功在目标分支生成双亲提交。
- **远程同步**：Fetch、Pull、Push（当前分支 upstream）、首次发布时添加 `origin` / 选择远端并 `push -u`、HTTPS 凭据保存与失败清除、Prune；2026-12-17 起头部 More 菜单支持 Remote 管理（Add / Edit URL / Rename / Remove）、指定远端 Fetch / 指定远端分支 Pull / Push、Set upstream 与 `--force-with-lease` 强推（M3）。
- **提交与文件级恢复**：内联多行提交框（2026-12-17 起只提交暂存区，提交前检查空白 / 冲突 / 身份）、逐文件与分组 Stage / Unstage、Amend last commit、撤销最近提交（`reset --soft`）、已跟踪文件整文件 Rollback 到 HEAD、删除未跟踪文件、Git runner 路径设置（环境变量优先，可自定义）。
- **Stash 与 Tag**：Stash 保存（可选说明 / 包含未跟踪文件）、列表、Apply、Pop、Drop，分支切换确认「Stash & switch」（2026-12-17 起提供）；本地 Tag 列表、提交行 / 分支行右键创建轻量或附注 Tag、删除本地 Tag、推送指定 Tag、删除远端 Tag（2026-12-17 起提供）。

## 2. 还没做的功能（按优先级）

### P0 — 日常高频，优先补齐

1. **逐文件暂存 / 取消暂存**（2026-12-17 已完成，M1）
   - 现状：Staged / Unstaged 分组只读，提交固定 `add -A`，无法把一部分改动单独提交。
   - 已补：单文件 / 多选 / 全部 Stage、Unstage；行右键菜单与分组标题操作；提交只提交暂存区（无暂存内容时明确提示）；未解决冲突文件不可直接 Stage / Unstage；设计文档已先更新。

2. **提交增强**（2026-12-17 已完成，M1）
   - `Amend last commit`：修改最近一次提交信息，可选把当前暂存改动并入（确认后执行）。
   - 撤销最近一次提交：`reset --soft HEAD~1`（保留全部改动在暂存区）作为低风险入口。
   - 多行提交信息（摘要 + 正文）与提交前空白 / 冲突 / 身份检查。
   - 首次提交缺少 `user.name` / `user.email` 时给出明确入口提示。

3. **Stash**（2026-12-17 已完成，M2）
   - 已补：提交区更多菜单 `Stash changes…`（可选说明 + 是否包含未跟踪文件）；Git 面板 Stashes 分组列出 `stash@{n}` 与说明，行菜单 Apply / Pop / Drop… / Copy stash name；Drop 危险确认；冲突未清时拒绝保存；列表随状态刷新。
   - 分支切换确认弹窗在脏工作区提供「Stash & switch」：先 `stash push --include-untracked` 再切换，stash 失败则不切换。
   - 每个写操作沿用同一把仓库写操作锁与危险操作确认。

4. **Tag 管理**（2026-12-17 已完成，M2）
   - 已补：提交行与分支行右键 `Create tag…`（轻量 / 附注、目标为提交 hash 或分支，实时校验合法性 / 重名）；Git 面板 Tags 分组列出本地 tag 名与目标短 hash，行菜单 Copy tag name / Push tag… / Delete tag… / Delete remote tag…；删除与远端操作均二次确认并选择远端。

5. **远端与 upstream 管理**（2026-12-17 已完成，M3）
   - 已补：GitService 提供 `listRemoteDetails` / `addRemote` / `setRemoteUrl` / `renameRemote` / `removeRemote`；头部 More 菜单 `Manage remotes…` 列出名称与 URL，支持 Add remote / Edit URL / Rename / Remove（删除 danger 确认）。
   - 已补：`Fetch from remote…`、`Pull from remote branch…`、`Push to remote / branch…`（可选 Set as upstream）、`Force push with lease…`（只走 `--force-with-lease`，danger 确认）、`Set upstream…`（要求远端分支已存在）。
   - 远端名 / URL / 分支名在数据层校验；未知远端、未知远端分支、非法分支分别返回专用 key。

6. **Git 身份与常用配置**（2026-12-17 已完成身份部分，M3）
   - 设置页 Git 分区新增 Commit identity：显示当前生效 `Name <email>` 或 Not configured；Global 与仓库 Local 两级 Name / Email 输入框，Local 仅当前工作区为 Git 仓库时可编辑，空白表示清除该级配置；保存后刷新生效值展示。
   - 其余仓库配置（默认分支、换行符策略、pull 策略）按需再排期。

### P1 — 常用历史与协作操作

7. **提交回退 / 撤销**（2026-12-17 已完成 Revert / Reset，M4）
   - 已补：提交行右键 `Revert…` 生成反向提交，冲突时进入通用进行中横幅并支持 Continue / Abort；`Reset branch to this commit…` 提供 Soft / Mixed / Hard 三种模式说明，Hard 使用 danger 确认并列出会被丢弃的未提交已跟踪文件（不删未跟踪文件）；Reset 先解析目标提交、有进行中操作时拒绝。
   - Reflog 查看与恢复入口仍留 P2（见第 16 项）。

8. **Cherry-pick**（2026-12-17 已完成，M4）
   - 已补：提交行右键 `Cherry-pick` 到当前分支；支持 Ctrl / Cmd 多选并按旧→新顺序执行；冲突时复用通用进行中横幅（MERGE / REVERT / CHERRY_PICK），提供 Continue / Skip / Abort 与 Accept Yours / Theirs。
   - `GitService.MergeState` 已泛化为通用进行中操作状态（识别 `MERGE_HEAD` / `REVERT_HEAD` / `CHERRY_PICK_HEAD`），后续 Rebase 可继续复用。

9. **Rebase**（2026-12-17 已完成，M5）
   - 当前分支 Rebase 到目标本地分支或提交；冲突期间 Continue / Skip / Abort（复用通用进行中横幅）；不提供交互式改写顺序的首版。
   - 由提交行右键发起，确认后后台执行；脏工作区、detached HEAD 与非法目标在数据层拒绝。
   - 合并选项：普通 merge（已有）、Squash merge、Fast-forward only（可选）。Squash 会生成单提交，必须确认提交信息与基线差异。

10. **提交图右键操作与从提交出发的操作**
    - 从提交创建本地分支、创建 tag、复制短 hash / 完整 hash（完整 hash 已有）。
    - 检出指定提交（detached HEAD 时在分支按钮与面板明确提示，提供「新建分支并切换」回退路径）。
    - 查看某提交相对当前分支的 ahead / behind。

11. **分支比较**
    - 比较当前分支与目标分支：领先 / 落后计数、差异提交列表、差异文件列表；可从比较结果跳转 diff 或提交详情。

12. **忽略规则管理**
    - 未跟踪文件右键 Add to `.gitignore`（已跟踪文件不提供）；编辑 `.gitignore` 入口。
    - 初始化仓库时已有 `.gitignore` 模板逻辑保持不变，只追加不覆盖用户内容。

### P2 — 体验增强与长尾

13. **提交图 P3**（2026-12-17 已完成搜索 / 路径过滤与 Reflog，M6）：历史搜索、按路径过滤、Reflog 查看与恢复；`--all` 之外的 ref 选择、图形列横向滚动、详情文件级键盘导航留后续。
14. **片段级操作**（2026-12-17 已完成 hunk 级 Stage / Unstage / Discard，M6；Discard 危险确认）：diff 行级操作留后续。
15. **同步策略**：多远端同步状态、Pull 策略设置（merge / rebase / ff-only）、Fetch 全远端 / prune 选项。
16. **Reflog / Undo 历史**：查看 HEAD 与分支移动记录，按 reflog 恢复误删提交 / 分支。
17. **暂缓评估**：Submodule、Worktree、LFS、Sparse checkout、Git hooks 管理——不属于首轮基础操作；如要做单独立项。
18. **明确不作为基础能力**：任意 git 命令透传（安全边界不变；已有内置 Console 由用户自行运行命令）。

## 3. 推荐实施顺序

1. **M1 暂存区与提交模型**：逐文件 Stage / Unstage + 提交只提交暂存区 + 多行提交信息 + Amend / 撤销最近提交。先完成数据与锁模型，后续操作复用。
2. **M2 工作区暂存与标签**（2026-12-17 已完成）：Stash 全套 + 分支切换「Stash 后切换」+ Tag 增删推。
3. **M3 远端与配置**（2026-12-17 已完成）：Remote 管理、upstream 设置、指定远端 push/pull/fetch、force-with-lease、Git 身份设置。
4. **M4 历史救援**（2026-12-17 已完成）：Revert、Reset（Soft/Mixed/Hard）、通用冲突操作状态、Cherry-pick。
5. **M5 Rebase 与提交图交互**（2026-12-17 已完成）：Rebase、分支比较、提交右键操作（建分支 / 复制短 hash / 检出 detached HEAD）、忽略规则管理。
6. **M6 提交图 P3 与片段级操作**（2026-12-17 已完成）：搜索过滤、hunk stage / unstage / discard、Reflog。

## 4. 落地前需要同步的设计点

- `docs/DESIGN.md` §8.1.1 第 8 / 8a / 8d / 8e / 8f 条原本写着「不提供 stash、逐文件 stage、任意 git 命令透传」等；逐文件 stage 与提交契约已于 2026-12-17 放开并改文档（M1），Stash / Tag 契约与「Stash and switch」已同步（M2），远端 / upstream / 提交身份契约已同步（M3），历史救援（Revert / Cherry-pick / Reset）与通用进行中操作状态已同步（M4）；仍不提供任意 git 命令透传。
- 合并冲突横幅已泛化为 MERGE / REVERT / CHERRY_PICK / REBASE 通用进行中横幅（`GitService.MergeState.Operation` + 数据层状态读取），不再新增一套分支切换 / 冲突视角。
- 所有新增写操作沿用：路径必须在仓库内、分支 / ref 名校验、旧值校验（防并发移动）、超时与 `GIT_TERMINAL_PROMPT=0`、日志脱敏、成功后刷新工作区与会话分支状态。
- 破坏性操作（Reset Hard、放弃改动、删除分支 / Tag / Remote、强推）统一使用 `FxDialog` danger 语气二次确认并展示目标与影响。
- 每个功能补对应 `GitService*Test` / `WorkbenchGit*Test`，界面变更按 `UI_DESIGN.md` §6.4 离屏截图与 100% / 125% / 150% 验收。