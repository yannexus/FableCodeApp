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
- **远程同步**：Fetch、Pull、Push（当前分支 upstream）、首次发布时添加 `origin` / 选择远端并 `push -u`、HTTPS 凭据保存与失败清除、Prune。
- **提交与文件级恢复**：内联提交框（当前固定 `git add -A` 后提交全部改动）；已跟踪文件整文件 Rollback 到 HEAD；删除未跟踪文件；Git runner 路径设置（环境变量优先，可自定义）。

## 2. 还没做的功能（按优先级）

### P0 — 日常高频，优先补齐

1. **逐文件暂存 / 取消暂存**
   - 现状：Staged / Unstaged 分组只读，提交固定 `add -A`，无法把一部分改动单独提交。
   - 待补：单文件 / 多选 / 全部 Stage、Unstage；行右键菜单与分组操作；提交改为只提交暂存区（无暂存内容时明确提示）；未解决冲突文件不可直接 Stage。
   - 注意：这是当前 `DESIGN.md` §8.1.1 第 8a 条与提交契约明确排除的能力，落地前先改设计文档与 `.mem/DOC-REVISIONS.md`。

2. **提交增强**
   - `Amend last commit`：修改最近一次提交信息，可选把当前暂存改动并入（确认后执行）。
   - 撤销最近一次提交：`reset --soft HEAD~1`（保留全部改动在暂存区）作为低风险入口。
   - 多行提交信息（摘要 + 正文）与提交前空白 / 冲突检查。
   - 首次提交缺少 `user.name` / `user.email` 时给出明确入口提示。

3. **Stash**
   - 待补：保存（可填说明，可选包含未跟踪文件）、列表、Apply、Pop、Drop。
   - 分支切换确认弹窗可增加「Stash 后切换」选项（需先更新 DESIGN §8.1.1 第 8 条「不提供 stash」的旧约束）。
   - 每个写操作沿用同一把仓库写操作锁与危险操作确认。

4. **Tag 管理**
   - 现状：提交图只读展示 tag 胶囊。
   - 待补：在提交 / 分支 / 分支浮层右键创建轻量或附注 tag、删除本地 tag、推送指定 tag、删除远程 tag；tag 列表查看与复制名称。

5. **远端与 upstream 管理**
   - 现状：只能通过发布流程添加远端；Remote 列表可读但没有管理界面。
   - 待补：Remote 列表、Add / Edit URL / Rename / Remove；Fetch 指定远端；Pull 指定远端分支；显式 Push 到指定远端 / 分支；设置或变更当前分支 upstream；`push --force-with-lease`（强确认）。

6. **Git 身份与常用配置**
   - 设置页增加 `user.name` / `user.email`（Global 与仓库 Local 两级）；显示当前生效值。
   - 可选仓库配置：默认分支、换行符策略（`core.autocrlf`）、pull 策略（merge / rebase / ff-only）——先做身份，其余按需。

### P1 — 常用历史与协作操作

7. **提交回退 / 撤销**
   - Revert 指定提交（生成反向提交，冲突时进入统一冲突处理）。
   - Reset 当前分支到指定提交：Soft / Mixed / Hard 三种模式说明清楚并危险确认；Hard 必须列出会丢弃的改动风险。
   - Reflog 查看与恢复入口（可放在 P2，视 Reset 落地后的需求决定）。

8. **Cherry-pick**
   - 提交右键 Cherry-pick 到当前分支；支持多选按提交顺序执行；冲突时支持 Continue / Skip / Abort。
   - 需要把当前只面向 merge 的 `MERGE_HEAD` + 标记文件模型泛化为通用进行中操作（merge / cherry-pick / rebase），复用冲突横幅与 Accept Yours/Theirs。

9. **Rebase**
   - 当前分支 Rebase 到目标本地分支；冲突期间 Continue / Skip / Abort；不提供交互式改写顺序的首版。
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

13. **提交图 P3**：历史搜索、按路径过滤、`--all` 之外的 ref 选择、图形列横向滚动、详情文件级键盘导航。
14. **片段级操作**：diff 行 / hunk 级 Stage、Unstage、Discard（依赖 P0 暂存区模型）。
15. **同步策略**：多远端同步状态、Pull 策略设置（merge / rebase / ff-only）、Fetch 全远端 / prune 选项。
16. **Reflog / Undo 历史**：查看 HEAD 与分支移动记录，按 reflog 恢复误删提交 / 分支。
17. **暂缓评估**：Submodule、Worktree、LFS、Sparse checkout、Git hooks 管理——不属于首轮基础操作；如要做单独立项。
18. **明确不作为基础能力**：任意 git 命令透传（安全边界不变；已有内置 Console 由用户自行运行命令）。

## 3. 推荐实施顺序

1. **M1 暂存区与提交模型**：逐文件 Stage / Unstage + 提交只提交暂存区 + 多行提交信息 + Amend / 撤销最近提交。先完成数据与锁模型，后续操作复用。
2. **M2 工作区暂存与标签**：Stash 全套 + 分支切换「Stash 后切换」+ Tag 增删推。
3. **M3 远端与配置**：Remote 管理、upstream 设置、指定远端 push/pull/fetch、force-with-lease、Git 身份设置。
4. **M4 历史救援**：Revert、Reset（Soft/Mixed/Hard）、通用冲突操作状态、Cherry-pick。
5. **M5 Rebase 与提交图交互**：Rebase、分支比较、提交右键操作、忽略规则管理。
6. **M6 提交图 P3 与片段级操作**：搜索过滤、hunk stage / discard、Reflog。

## 4. 落地前需要同步的设计点

- `docs/DESIGN.md` §8.1.1 第 8 / 8a 条当前写着「不提供 stash、逐文件 stage、任意 git 命令透传」；实现 P0-1 / P0-3 前先改设计并记录理由。
- 合并冲突横幅与 `FABLECODE_MERGE_SOURCE` 上下文目前绑定 merge；Cherry-pick / Rebase 前抽成通用 `GitOperationState`，避免再出现分支切换与冲突视角错位。
- 所有新增写操作沿用：路径必须在仓库内、分支 / ref 名校验、旧值校验（防并发移动）、超时与 `GIT_TERMINAL_PROMPT=0`、日志脱敏、成功后刷新工作区与会话分支状态。
- 破坏性操作（Reset Hard、放弃改动、删除分支 / Tag / Remote、强推）统一使用 `FxDialog` danger 语气二次确认并展示目标与影响。
- 每个功能补对应 `GitService*Test` / `WorkbenchGit*Test`，界面变更按 `UI_DESIGN.md` §6.4 离屏截图与 100% / 125% / 150% 验收。