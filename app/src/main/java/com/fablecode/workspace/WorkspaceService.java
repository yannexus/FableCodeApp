package com.fablecode.workspace;

import com.fablecode.git.CommitDetail;
import com.fablecode.git.GitBranchCompare;
import com.fablecode.git.GitHistory;
import com.fablecode.git.GitService;
import com.fablecode.git.GitStatus;
import com.fablecode.git.GitTag;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 工作区服务：扫描项目目录、读取文件、汇总 Git 状态。
 *
 * <p>
 * UI 不直接访问文件系统或执行 git；这里统一做路径校验与读取体积上限，
 * 返回 {@link WorkspaceSnapshot} / {@link FileContent} 这样的应用层结果。
 * 扫描是纯内存计算，调用方负责放到后台线程（DESIGN.md §12）。
 * </p>
 */
public final class WorkspaceService {

    /** 单个文本文件读取上限（字节）：10 MB，超出部分截断。 */
    static final int MAX_FILE_BYTES = 10 * 1024 * 1024;

    /** 图片只读预览上限：防止误开超大图把内存拉满。 */
    static final long MAX_IMAGE_BYTES = 32L * 1024 * 1024;

    /** 识别为图片并走图片预览的扩展名。 */
    private static final Set<String> IMAGE_EXTENSIONS = Set.of(
            "png", "jpg", "jpeg", "jpe", "jfif", "gif", "bmp", "webp", "ico", "svg",
            "tif", "tiff");

    /** 判断二进制时检查的字节数。 */
    private static final int BINARY_SNIFF_BYTES = 8000;

    /** 目录 mtime 至少稳定这么久才信任缓存（FAT / 网络盘的 mtime 粒度可能到 2 秒）。 */
    private static final long CACHE_SETTLE_MILLIS = 2_000L;

    /** Git 服务。 */
    private final GitService gitService;

    /** 已列举目录的 mtime 缓存，周期刷新内容没变时省掉目录遍历。 */
    private final DirectoryListingCache directoryCache = new DirectoryListingCache();

    /** 上一次列举用的项目根；变化时清掉目录缓存，避免旧仓库条目常驻。 */
    private volatile Path cachedRoot;

    /**
     * 生产构造。
     */
    public WorkspaceService() {
        this(new GitService());
    }

    /**
     * 可注入构造（测试用）。
     *
     * @param gitService Git 服务
     */
    WorkspaceService(GitService gitService) {
        this.gitService = gitService;
    }

    /**
     * 切换 Git 分支。
     *
     * @param root   项目根目录
     * @param branch 目标分支
     * @param expectedBranch 确认时的源分支
     * @param dirtyConfirmed 是否已确认未提交更改风险
     * @return 结果
     */
    public GitService.SwitchResult switchBranch(Path root, String branch,
                                                String expectedBranch, boolean dirtyConfirmed) {
        return gitService.switchBranch(root, branch, expectedBranch, dirtyConfirmed);
    }

    /**
     * 新建本地分支并切换过去。
     *
     * @param root           项目根目录
     * @param name           新分支名
     * @param expectedBranch 确认时的源分支
     * @param dirtyConfirmed 是否已确认未提交更改会跟随到新分支
     * @return 结果
     */
    public GitService.SwitchResult createBranch(Path root, String name, String expectedBranch,
                                                boolean dirtyConfirmed) {
        return gitService.createBranch(root, name, expectedBranch, dirtyConfirmed);
    }

    /**
     * 删除本地分支。
     *
     * @param root           项目根目录
     * @param name           分支名
     * @param expectedBranch 确认时的当前分支
     * @param force          是否强制删除
     * @return 结果
     */
    public GitService.SwitchResult deleteBranch(Path root, String name, String expectedBranch,
                                                boolean force) {
        return gitService.deleteBranch(root, name, expectedBranch, force);
    }

    /**
     * 删除远程分支。
     *
     * @param root      项目根目录
     * @param remoteRef 远程分支全名
     * @return 结果
     */
    public GitService.SwitchResult deleteRemoteBranch(Path root, String remoteRef) {
        return gitService.deleteRemoteBranch(root, remoteRef);
    }

    /**
     * 清理已不存在的远程引用。
     *
     * @param root 项目根目录
     * @return 结果（失败不影响调用方的主流程）
     */
    public GitService.SyncResult pruneRemotes(Path root) {
        return gitService.pruneRemotes(root);
    }

    /**
     * 预演一次分支合并（只算不写，不动工作区）。
     *
     * @param root   项目根目录
     * @param target 目标分支
     * @param source 源分支
     * @return 预演结果
     */
    public GitService.MergePreview previewMerge(Path root, String target, String source) {
        return gitService.previewMerge(root, target, source);
    }

    /**
     * 在目录里初始化一个新仓库（可选写 {@code .gitignore}）。
     *
     * @param root           项目根目录
     * @param gitignoreLines 忽略规则；空表示不创建
     * @return 结果
     */
    public GitService.SwitchResult initRepository(Path root, List<String> gitignoreLines) {
        return gitService.initRepository(root, gitignoreLines);
    }

    /**
     * 读一次 Git 状态（初始化仓库后要拿分支名显示）。
     *
     * @param root 项目根目录
     * @return 状态
     */
    public GitStatus readStatus(Path root) {
        return gitService.readStatus(root);
    }

    /**
     * 列出已配置的远端名。
     *
     * @param root 项目根目录
     * @return 远端名
     */
    public List<String> listRemotes(Path root) {
        return gitService.listRemotes(root);
    }

    /**
     * 列出远端名与 URL。
     *
     * @param root 项目根目录
     * @return 远端详情
     */
    public List<com.fablecode.git.GitRemote> listRemoteDetails(Path root) {
        return gitService.listRemoteDetails(root);
    }

    public GitService.SwitchResult addRemote(Path root, String name, String url) {
        return gitService.addRemote(root, name, url);
    }

    /**
     * 修改远端 URL。
     *
     * @param root   项目根目录
     * @param name   远端名
     * @param url    新地址
     * @return 结果
     */
    public GitService.SwitchResult setRemoteUrl(Path root, String name, String url) {
        return gitService.setRemoteUrl(root, name, url);
    }

    /**
     * 重命名远端。
     *
     * @param root    项目根目录
     * @param oldName 旧远端名
     * @param newName 新远端名
     * @return 结果
     */
    public GitService.SwitchResult renameRemote(Path root, String oldName, String newName) {
        return gitService.renameRemote(root, oldName, newName);
    }

    /**
     * 删除远端。
     *
     * @param root 项目根目录
     * @param name 远端名
     * @return 结果
     */
    public GitService.SwitchResult removeRemote(Path root, String name) {
        return gitService.removeRemote(root, name);
    }

    /**
     * 从指定远端 Fetch。
     *
     * @param root   项目根目录
     * @param remote 远端名
     * @return 结果
     */
    public GitService.SyncResult fetchRemote(Path root, String remote) {
        return gitService.fetchRemote(root, remote);
    }

    /**
     * 从指定远端分支 Pull。
     *
     * @param root   项目根目录
     * @param remote 远端名
     * @param branch 远端分支名
     * @return 结果
     */
    public GitService.SyncResult pullFrom(Path root, String remote, String branch) {
        return gitService.pullFrom(root, remote, branch);
    }

    /**
     * 推送到指定远端分支。
     *
     * @param root           项目根目录
     * @param remote         远端名
     * @param branch         本地分支名
     * @param setUpstream    是否绑定 upstream
     * @param forceWithLease 是否使用 --force-with-lease
     * @return 结果
     */
    public GitService.SyncResult pushTo(Path root, String remote, String branch,
                                        boolean setUpstream, boolean forceWithLease) {
        return gitService.pushTo(root, remote, branch, setUpstream, forceWithLease);
    }

    /**
     * 绑定当前分支 upstream。
     *
     * @param root   项目根目录
     * @param remote 远端名
     * @param branch 远端分支名
     * @return 结果
     */
    public GitService.SyncResult setUpstream(Path root, String remote, String branch) {
        return gitService.setUpstream(root, remote, branch);
    }

    public boolean isRepository(Path root) {
        return gitService.isRepository(root);
    }

    /**
     * 读取提交身份（Global / Local / 生效值）。
     *
     * @param root 项目根目录
     * @return 身份快照
     */
    public com.fablecode.git.GitIdentity readIdentity(Path root) {
        return gitService.readIdentity(root);
    }

    /**
     * 保存提交身份（Global 或 Local）。
     *
     * @param root   项目根目录
     * @param global true 写 Global，false 写 Local
     * @param name   user.name；空白清除
     * @param email  user.email；空白清除
     * @return 结果
     */
    public GitService.SyncResult saveIdentity(Path root, boolean global, String name, String email) {
        return gitService.saveIdentity(root, global, name, email);
    }

    /**
     * 当前分支是否已有 upstream。
     *
     * @param root 项目根目录
     * @return true 表示可以普通推送
     */
    public boolean hasUpstream(Path root) {
        return gitService.hasUpstream(root);
    }

    /**
     * 没有 upstream 的新分支选默认发布远端（沿用 master / main 或当前分支的 remote）。
     *
     * @param root 项目根目录
     * @return 远端名；无远端时为空串
     */
    public String defaultPublishRemote(Path root) {
        return gitService.defaultPublishRemote(root);
    }

    /**
     * 当前分支是否至少有一个提交。
     *
     * @param root 项目根目录
     * @return true 表示 HEAD 可解析
     */
    public boolean hasCommits(Path root) {
        return gitService.hasCommits(root);
    }

    /**
     * 推送并绑定 upstream（{@code git push -u}）。
     *
     * @param root   项目根目录
     * @param remote 远端名
     * @param branch 分支名
     * @return 结果
     */
    public GitService.SyncResult pushWithUpstream(Path root, String remote, String branch) {
        return gitService.pushWithUpstream(root, remote, branch);
    }

    /**
     * 发布分支：可选先加远端，再推送并绑定 upstream。
     *
     * @param root   项目根目录
     * @param remote 远端名
     * @param url    远端地址；空表示远端已存在
     * @param branch 分支名
     * @return 结果
     */
    public GitService.SyncResult publishBranch(Path root, String remote, String url,
                                               String branch) {
        return gitService.publishBranch(root, remote, url, branch);
    }

    /**
     * 为手动输入的远端 URL 找到可复用的远端的名称，没有则新建唯一命名的远端。
     *
     * @param root 项目根目录
     * @param url  手动输入的远端 URL
     * @return 远端名；失败时为空串
     */
    public String ensureRemoteForUrl(Path root, String url) {
        return gitService.ensureRemoteForUrl(root, url);
    }

    /**
     * 把 HTTPS 远端凭据交给 Git 凭据助手保存（git credential approve）。
     *
     * @param root     项目根目录
     * @param url      远端 URL
     * @param username 用户名
     * @param password 密码或私人令牌
     * @return 结果
     */
    public GitService.SwitchResult storeCredential(Path root, String url, String username,
                                                   String password) {
        return gitService.storeCredential(root, url, username, password);
    }

    /**
     * 认证失败后清掉刚保存的凭据（git credential reject）。
     *
     * @param root     项目根目录
     * @param url      远端 URL
     * @param username 用户名
     * @param password 密码或私人令牌
     */
    public void rejectCredential(Path root, String url, String username, String password) {
        gitService.rejectCredential(root, url, username, password);
    }

    /**
     * 读取某个远端的 URL。
     *
     * @param root   项目根目录
     * @param remote 远端名
     * @return URL；读不到时为空串
     */
    public String remoteUrl(Path root, String remote) {
        return gitService.remoteUrl(root, remote);
    }

    /**
     * 是否配了提交身份（{@code user.name} / {@code user.email}）。
     *
     * @param root 项目根目录
     * @return true 表示两项都已配置
     */
    public boolean hasCommitIdentity(Path root) {
        return gitService.hasCommitIdentity(root);
    }

    /**
     * 读合并态（{@code MERGE_HEAD} 是否存在、还剩几个冲突）。
     *
     * @param root 项目根目录
     * @return 合并态；没有合并时 {@link GitService.MergeState#none()}
     */
    public GitService.MergeState readMergeState(Path root) {
        return gitService.readMergeState(root);
    }

    /**
     * 放弃进行中的合并。
     *
     * @param root 项目根目录
     * @return 结果
     */
    public GitService.SwitchResult abortMerge(Path root) {
        return gitService.abortMerge(root);
    }

    /**
     * 把冲突文件标记为已解决（{@code git add}）。
     *
     * @param root  项目根目录
     * @param paths 冲突文件
     * @return 结果
     */
    public GitService.SwitchResult markMergeResolved(Path root, List<String> paths) {
        return gitService.markMergeResolved(root, paths);
    }

    /**
     * 冲突文件采用某一侧版本（ours / theirs）并暂存。
     *
     * @param root     项目根目录
     * @param paths    冲突文件
     * @param keepOurs true 取当前分支，false 取合入分支
     * @return 结果
     */
    public GitService.SwitchResult acceptMergeSide(Path root, List<String> paths, boolean keepOurs) {
        return gitService.acceptMergeSide(root, paths, keepOurs);
    }

    /**
     * 收尾合并（{@code git commit --no-edit}）。
     *
     * @param root 项目根目录
     * @return 结果
     */
    public GitService.SwitchResult continueMerge(Path root) {
        return gitService.continueMerge(root);
    }

    /**
     * 对指定提交生成反向提交。
     *
     * @param root   仓库根
     * @param commit 提交 hash
     * @return 结果
     */
    public GitService.SyncResult revertCommit(Path root, String commit) {
        return gitService.revertCommit(root, commit);
    }

    /**
     * Cherry-pick 一个或多个提交。
     *
     * @param root    仓库根
     * @param commits 提交 hash 列表（旧→新）
     * @return 结果
     */
    public GitService.SyncResult cherryPick(Path root, List<String> commits) {
        return gitService.cherryPick(root, commits);
    }

    /**
     * 重置当前分支到指定提交。
     *
     * @param root   仓库根
     * @param commit 提交 hash
     * @param mode   soft / mixed / hard
     * @return 结果
     */
    public GitService.SyncResult resetTo(Path root, String commit, String mode) {
        return gitService.resetTo(root, commit, mode);
    }

    /**
     * 继续当前进行中的操作。
     *
     * @param root 仓库根
     * @return 结果
     */
    public GitService.SyncResult continueOperation(Path root) {
        return gitService.continueOperation(root);
    }

    /**
     * 跳过当前 Cherry-pick 冲突提交。
     *
     * @param root 仓库根
     * @return 结果
     */
    public GitService.SyncResult skipOperation(Path root) {
        return gitService.skipOperation(root);
    }

    /**
     * 把当前分支 Rebase 到目标本地分支或提交。
     *
     * @param root   仓库根
     * @param target 分支名或提交 hash
     * @return 结果
     */
    public GitService.SyncResult rebase(Path root, String target) {
        return gitService.rebase(root, target);
    }

    /**
     * 比较当前分支与目标本地分支。
     *
     * @param root   仓库根
     * @param base   当前分支
     * @param target 目标分支
     * @return 比较结果
     */
    public GitBranchCompare compareBranches(Path root, String base, String target) {
        return gitService.compareBranches(root, base, target);
    }

    /**
     * 在指定提交上创建本地分支（不切换）。
     *
     * @param root   仓库根
     * @param name   新分支名
     * @param commit 提交 hash
     * @return 结果
     */
    public GitService.SyncResult createBranchAt(Path root, String name, String commit) {
        return gitService.createBranchAt(root, name, commit);
    }

    /**
     * 检出指定提交（detached HEAD）。
     *
     * @param root   仓库根
     * @param commit 提交 hash
     * @return 结果
     */
    public GitService.SyncResult checkoutCommit(Path root, String commit) {
        return gitService.checkoutCommit(root, commit);
    }

    /**
     * 读取当前分支名；detached HEAD 时为空串。
     *
     * @param root 仓库根
     * @return 分支名
     */
    public String currentBranch(Path root) {
        return gitService.currentBranch(root);
    }

    /**
     * 读取 reflog。
     *
     * @param root  仓库根
     * @param limit 条数上限
     * @return 记录列表
     */
    public List<GitService.ReflogEntry> readReflog(Path root, int limit) {
        return gitService.readReflog(root, limit);
    }

    /**
     * 把未跟踪文件加入 .gitignore。
     *
     * @param root  仓库根
     * @param paths 相对路径
     * @return 结果
     */
    public GitService.SyncResult addToGitignore(Path root, List<String> paths) {
        return gitService.addToGitignore(root, paths);
    }

    /**
     * 读取 .gitignore。
     *
     * @param root 仓库根
     * @return 文本
     */
    public String readGitignore(Path root) {
        return gitService.readGitignore(root);
    }

    /**
     * 保存 .gitignore。
     *
     * @param root    仓库根
     * @param content 内容
     * @return 结果
     */
    public GitService.SyncResult saveGitignore(Path root, String content) {
        return gitService.saveGitignore(root, content);
    }

    /**
     * 读取文件 diff hunk 列表。
     *
     * @param root   仓库根
     * @param path   相对路径
     * @param staged true 表示已暂存方向
     * @return hunk 列表
     */
    public List<GitService.GitHunk> readHunks(Path root, String path, boolean staged) {
        return gitService.readHunks(root, path, staged);
    }

    /**
     * 对单个 hunk 执行操作。
     *
     * @param root      仓库根
     * @param path      相对路径
     * @param hunkIndex hunk 序号
     * @param action    操作
     * @return 结果
     */
    public GitService.SyncResult performHunkAction(Path root, String path, int hunkIndex,
                                                   GitService.HunkAction action) {
        return gitService.performHunkAction(root, path, hunkIndex, action);
    }

    /**
     * 按路径过滤读取提交历史。
     *
     * @param root       仓库根
     * @param limit      条数上限
     * @param pathFilter 路径过滤；空表示不过滤
     * @return 历史快照
     */
    public GitHistory.Snapshot readHistory(Path root, int limit, String pathFilter) {
        return gitService.readHistory(root, limit, pathFilter);
    }

    /**
     * 重命名本地分支。
     *
     * @param root           项目根目录
     * @param from           原分支名
     * @param to             新分支名
     * @param expectedBranch 确认时的当前分支
     * @return 结果
     */
    public GitService.SwitchResult renameBranch(Path root, String from, String to,
                                                String expectedBranch) {
        return gitService.renameBranch(root, from, to, expectedBranch);
    }

    /**
     * 检出远程分支（必要时建跟踪分支）。
     *
     * @param root           项目根目录
     * @param remoteRef      远程分支全名
     * @param expectedBranch 确认时的当前分支
     * @param dirtyConfirmed 是否已确认未提交更改风险
     * @return 结果
     */
    public GitService.SwitchResult checkoutRemote(Path root, String remoteRef, String expectedBranch,
                                                  boolean dirtyConfirmed) {
        return gitService.checkoutRemote(root, remoteRef, expectedBranch, dirtyConfirmed);
    }

    /**
     * 把当前分支合并进另一条本地分支。
     *
     * @param root           项目根目录
     * @param source         源分支（当前分支）
     * @param target         目标分支
     * @param dirtyConfirmed 是否已确认未提交更改风险
     * @return 结果
     */
    public GitService.SwitchResult mergeInto(Path root, String source, String target,
                                             boolean dirtyConfirmed) {
        return gitService.mergeInto(root, source, target, dirtyConfirmed);
    }

    /**
     * 手动 fetch 远端引用。
     *
     * @param root 项目根目录
     * @return 结果
     */
    public GitService.SyncResult fetch(Path root) {
        return gitService.fetch(root);
    }

    /**
     * 手动 pull（fetch + 合并上游）。
     *
     * @param root 项目根目录
     * @return 结果
     */
    public GitService.SyncResult pull(Path root) {
        return gitService.pull(root);
    }

    /**
     * 手动提交：只提交暂存区内容（不再自动暂存全部改动）。
     *
     * @param root    项目根目录
     * @param message 提交信息（可多行）
     * @return 结果
     */
    public GitService.SyncResult commit(Path root, String message) {
        return gitService.commit(root, message);
    }

    /**
     * 修改最近一次提交：改提交信息，可选并入当前暂存改动。
     *
     * @param root          项目根目录
     * @param message       新提交信息（可多行）
     * @param includeStaged 是否把当前暂存改动并入该提交
     * @return 结果
     */
    public GitService.SyncResult amend(Path root, String message, boolean includeStaged) {
        return gitService.amend(root, message, includeStaged);
    }

    /**
     * 撤销最近一次提交（改动保留在暂存区）。
     *
     * @param root 项目根目录
     * @return 结果
     */
    public GitService.SyncResult undoLastCommit(Path root) {
        return gitService.undoLastCommit(root);
    }

    /**
     * 读取最近一次提交的完整信息（Amend 弹窗预填）。
     *
     * @param root 项目根目录
     * @return 提交信息；失败或空仓库返回空串
     */
    public String lastCommitMessage(Path root) {
        return gitService.lastCommitMessage(root);
    }

    /**
     * 暂存指定文件（只改索引，不动工作区）。
     *
     * @param root  项目根目录
     * @param paths 文件相对路径
     * @return 结果
     */
    public GitService.SyncResult stage(Path root, List<String> paths) {
        return gitService.stage(root, paths);
    }

    /**
     * 暂存当前所有未暂存 / 未跟踪的改动（未解决冲突文件除外）。
     *
     * @param root 项目根目录
     * @return 结果
     */
    public GitService.SyncResult stageAll(Path root) {
        return gitService.stageAll(root);
    }

    /**
     * 取消暂存指定文件。
     *
     * @param root  项目根目录
     * @param paths 文件相对路径
     * @return 结果
     */
    public GitService.SyncResult unstage(Path root, List<String> paths) {
        return gitService.unstage(root, paths);
    }

    /**
     * 取消暂存当前所有已暂存内容（未解决冲突文件除外）。
     *
     * @param root 项目根目录
     * @return 结果
     */
    public GitService.SyncResult unstageAll(Path root) {
        return gitService.unstageAll(root);
    }

    /**
     * 保存当前改动到 stash。
     *
     * @param root             项目根目录
     * @param message          可选说明
     * @param includeUntracked 是否包含未跟踪文件
     * @return 结果
     */
    public GitService.SyncResult stashPush(Path root, String message, boolean includeUntracked) {
        return gitService.stashPush(root, message, includeUntracked);
    }

    /**
     * 应用指定 stash（保留记录）。
     *
     * @param root 项目根目录
     * @param ref  stash@{N}
     * @return 结果
     */
    public GitService.SyncResult stashApply(Path root, String ref) {
        return gitService.stashApply(root, ref);
    }

    /**
     * 弹出指定 stash。
     *
     * @param root 项目根目录
     * @param ref  stash@{N}
     * @return 结果
     */
    public GitService.SyncResult stashPop(Path root, String ref) {
        return gitService.stashPop(root, ref);
    }

    /**
     * 丢弃指定 stash。
     *
     * @param root 项目根目录
     * @param ref  stash@{N}
     * @return 结果
     */
    public GitService.SyncResult stashDrop(Path root, String ref) {
        return gitService.stashDrop(root, ref);
    }

    /**
     * 创建轻量或附注 tag。
     *
     * @param root      项目根目录
     * @param name      tag 名
     * @param target    目标 revision（空表示 HEAD）
     * @param message   附注信息
     * @param annotated 是否附注 tag
     * @return 结果
     */
    public GitService.SyncResult createTag(Path root, String name, String target,
                                           String message, boolean annotated) {
        return gitService.createTag(root, name, target, message, annotated);
    }

    /**
     * 删除本地 tag。
     *
     * @param root 项目根目录
     * @param name tag 名
     * @return 结果
     */
    public GitService.SyncResult deleteTag(Path root, String name) {
        return gitService.deleteTag(root, name);
    }

    /**
     * 推送指定 tag 到远端。
     *
     * @param root   项目根目录
     * @param name   tag 名
     * @param remote 远端名
     * @return 结果
     */
    public GitService.SyncResult pushTag(Path root, String name, String remote) {
        return gitService.pushTag(root, name, remote);
    }

    /**
     * 删除远端上的指定 tag。
     *
     * @param root   项目根目录
     * @param name   tag 名
     * @param remote 远端名
     * @return 结果
     */
    public GitService.SyncResult deleteRemoteTag(Path root, String name, String remote) {
        return gitService.deleteRemoteTag(root, name, remote);
    }

    /**
     * 手动推送到当前分支上游。
     *
     * @param root 项目根目录
     * @return 结果
     */
    public GitService.SyncResult push(Path root) {
        return gitService.push(root);
    }

    /**
     * 读取单个文件「已提交版本 → 工作区」的只读 diff。
     *
     * @param root 项目根目录
     * @param path 文件相对路径（{@code /} 分隔）
     * @return diff 结果；root 为空时返回空结果
     */
    public GitService.DiffResult readDiff(Path root, String path) {
        if (root == null) {
            return new GitService.DiffResult("", false, false, "");
        }
        return gitService.readDiff(root, path);
    }

    /**
     * 读取提交历史（只读，所有分支）。
     *
     * @param root  项目根目录
     * @param limit 最多读取的提交数；{@code <= 0} 用默认上限
     * @return 历史快照；root 为空时按「不是仓库」返回
     */
    public GitHistory.Snapshot readHistory(Path root, int limit) {
        if (root == null) {
            return GitHistory.Snapshot.noRepository();
        }
        return gitService.readHistory(root, limit);
    }

    /**
     * 读取某次提交里单个文件的只读 diff。
     *
     * @param root 项目根目录
     * @param hash 提交 hash
     * @param path 文件相对路径（{@code /} 分隔）
     * @return diff 结果；root 为空时返回空结果
     */
    public GitService.DiffResult readCommitDiff(Path root, String hash, String path) {
        if (root == null) {
            return new GitService.DiffResult("", false, false, "");
        }
        return gitService.readCommitDiff(root, hash, path);
    }

    /**
     * 读取两个分支之间单个文件的 unified diff。
     *
     * @param root         项目根目录
     * @param baseBranch   基准分支
     * @param targetBranch 目标分支
     * @param path         文件相对路径（{@code /} 分隔）
     * @return diff 结果；root 为空时返回空结果
     */
    public GitService.DiffResult readBranchDiff(Path root, String baseBranch,
                                                String targetBranch, String path) {
        return readBranchDiff(root, baseBranch, targetBranch, path, false, 3);
    }

    /**
     * 读取两个 ref 之间单个文件的 unified diff，可控制忽略空白与上下文行数。
     *
     * @param root             项目根目录
     * @param baseRef          基准 ref
     * @param targetRef        目标 ref
     * @param path             文件相对路径
     * @param ignoreWhitespace 是否忽略空白差异
     * @param contextLines     上下文行数
     * @return diff 结果；root 为空时返回空结果
     */
    public GitService.DiffResult readBranchDiff(Path root, String baseRef, String targetRef,
                                                String path, boolean ignoreWhitespace,
                                                int contextLines) {
        if (root == null) {
            return new GitService.DiffResult("", false, false, "");
        }
        return gitService.readBranchDiff(root, baseRef, targetRef, path,
            ignoreWhitespace, contextLines);
    }

    /**
     * 读取某个 ref 与本地工作区之间单个文件的 unified diff。
     */
    public GitService.DiffResult readDiffAgainstRef(Path root, String ref, String path) {
        if (root == null) {
            return new GitService.DiffResult("", false, false, "");
        }
        return gitService.readDiffAgainstRef(root, ref, path);
    }

    /**
     * 读取某个 ref 下的单个文件内容（只读）。
     */
    public GitService.RefFileContent readFileAtRef(Path root, String ref, String path) {
        if (root == null) {
            return GitService.RefFileContent.failed("no workspace");
        }
        return gitService.readFileAtRef(root, ref, path);
    }

    /**
     * 列出本地分支。
     */
    public List<String> listBranches(Path root) {
        return root == null ? List.of() : gitService.listBranches(root);
    }

    /**
     * 列出标签。
     */
    public List<GitTag> listTags(Path root) {
        return root == null ? List.of() : gitService.listTags(root);
    }

    /**
     * 读取单条提交的详情（正文 + 变更文件）。
     *
     * @param root 项目根目录
     * @param hash 提交 hash
     * @return 详情；root 为空时返回失败结果
     */
    public CommitDetail readCommitDetail(Path root, String hash) {
        if (root == null) {
            return CommitDetail.failed("no workspace");
        }
        return gitService.readCommitDetail(root, hash);
    }

    /**
     * 回滚选中的变更（已跟踪文件退回 HEAD，已暂存新增文件删除）。
     *
     * @param root         项目根目录
     * @param restorePaths 退回 HEAD 的已跟踪文件
     * @param deletePaths  删除的已暂存新增文件
     * @return 结果
     */
    public GitService.SyncResult rollback(Path root, List<String> restorePaths, List<String> deletePaths) {
        return gitService.rollback(root, restorePaths, deletePaths);
    }

    /**
     * 删除未跟踪文件。
     *
     * @param root  项目根目录
     * @param paths 待删除文件
     * @return 结果
     */
    public GitService.SyncResult deleteUntracked(Path root, List<String> paths) {
        return gitService.deleteUntracked(root, paths);
    }

    /**
     * 扫描项目目录。
     *
     * @param root 项目根目录
     * @return 快照；目录不存在时返回带错误的空快照
     */
    public WorkspaceSnapshot scan(Path root) {
        return scan(root, () -> false);
    }

    /**
     * 扫描项目目录，并支持协作取消。
     *
     * <p>目录遍历不设文件数 / 深度上限，除系统隐藏条目（Windows {@code hidden} 属性 /
     * Unix 点号前缀）外磁盘上有什么就返回什么；慢盘或超大 {@code node_modules} 可能跑很久，
     * 但调用方在后台线程执行，工作区切换或关闭时通过 {@code cancelled} 立即终止遍历，
     * 避免下一次刷新排在旧任务后面。</p>
     *
     * @param root      项目根目录
     * @param cancelled 取消判定；返回 true 时停止遍历
     * @return 快照；目录不存在时返回带错误的空快照
     */
    public WorkspaceSnapshot scan(Path root, java.util.function.BooleanSupplier cancelled) {
        if (root == null) {
            return new WorkspaceSnapshot(null, List.of(), List.of(), List.of(),
                    new GitStatus("", true, List.of(), "no directory"), "no directory");
        }
        Path normalized = root.toAbsolutePath().normalize();
        if (!Files.isDirectory(normalized)) {
            return new WorkspaceSnapshot(normalized, List.of(), List.of(), List.of(),
                    new GitStatus("", true, List.of(), "not a directory"), "not a directory");
        }

        GitStatus status = gitService.readStatus(normalized);
        Map<String, String> marks = marks(status);
        List<WorkspaceFile> files = new ArrayList<>();
        // 目录单独收集：空目录没有任何文件，只靠文件路径反推目录会让树和资源管理器对不上。
        List<String> folders = new ArrayList<>();
        try {
            // 跟随符号链接 / 快捷方式目录；循环由 FileTreeWalker 以 FileSystemLoopException
            // 交给 visitFileFailed 处理，不会死循环。
            Files.walkFileTree(normalized, EnumSet.of(java.nio.file.FileVisitOption.FOLLOW_LINKS),
                    Integer.MAX_VALUE, new SimpleFileVisitor<>() {
                        @Override
                        public FileVisitResult preVisitDirectory(Path dir,
                                                                 BasicFileAttributes attrs) {
                            if (cancelled.getAsBoolean()) {
                                return FileVisitResult.TERMINATE;
                            }
                            if (!dir.equals(normalized)) {
                                // 系统隐藏目录连同子树一起跳过；根目录本身不过滤。
                                if (isHidden(dir)) {
                                    return FileVisitResult.SKIP_SUBTREE;
                                }
                                String relative = relative(normalized, dir);
                                if (!relative.isBlank()) {
                                    folders.add(relative);
                                }
                            }
                            return FileVisitResult.CONTINUE;
                        }

                        @Override
                        public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                            if (cancelled.getAsBoolean()) {
                                return FileVisitResult.TERMINATE;
                            }
                            if (!attrs.isRegularFile() || isHidden(file)) {
                                return FileVisitResult.CONTINUE;
                            }
                            String relative = relative(normalized, file);
                            if (!relative.isBlank()) {
                                files.add(new WorkspaceFile(relative, marks.getOrDefault(relative, "")));
                            }
                            return FileVisitResult.CONTINUE;
                        }

                        @Override
                        public FileVisitResult visitFileFailed(Path file, IOException exc) {
                            // 单个文件读不到（权限 / 占用）不应中断整棵树
                            return FileVisitResult.CONTINUE;
                        }
                    });
        } catch (IOException e) {
            AppLog.warn(LogChannel.APP, "workspace_scan_failed root={0} error={1}:{2}",
                    normalized, e.getClass().getSimpleName(), e.getMessage());
            return new WorkspaceSnapshot(normalized, List.of(), List.of(), List.of(), status,
                    String.valueOf(e.getMessage()));
        }

        files.sort(Comparator.comparing(WorkspaceFile::path, String.CASE_INSENSITIVE_ORDER));
        folders.sort(String.CASE_INSENSITIVE_ORDER);
        // 已被取消时不再执行额外的 git 调用，让下一次刷新尽快开始。
        GitService.BranchRefs refs = status.available() && !cancelled.getAsBoolean()
                ? gitService.readBranchRefs(normalized) : new GitService.BranchRefs(List.of(), List.of());
        // 合并态只在刷新时读一次：面板横幅靠它判断「还在合并 / 还有几个冲突没解决」。
        GitService.MergeState merge = status.available() && !cancelled.getAsBoolean()
                ? gitService.readMergeState(normalized) : GitService.MergeState.none();
        return new WorkspaceSnapshot(normalized, files, folders, refs.local(), refs.remote(), status,
                merge, null);
    }

    /**
     * 浅扫描：只列顶层条目 + Git 状态/分支。
     *
     * <p>文件树展开某个目录时再通过 {@link #listDirectory(Path, String)} 单独扫描，
     * 首屏不再为整个仓库建节点，也不用一次遍历上万目录。系统隐藏条目
     * （Windows {@code hidden} 属性 / Unix 点号前缀）不返回。</p>
     *
     * @param root 项目根目录
     * @return 顶层快照；目录不存在时返回带错误的空快照
     */
    public WorkspaceSnapshot scanShallow(Path root) {
        return scanShallow(root, () -> false);
    }

    /**
     * 浅扫描，支持协作取消。
     *
     * @param root      项目根目录
     * @param cancelled 取消判定
     * @return 顶层快照
     */
    public WorkspaceSnapshot scanShallow(Path root, java.util.function.BooleanSupplier cancelled) {
        if (root == null) {
            return new WorkspaceSnapshot(null, List.of(), List.of(), List.of(),
                    new GitStatus("", true, List.of(), "no directory"), "no directory");
        }
        Path normalized = root.toAbsolutePath().normalize();
        if (!Files.isDirectory(normalized)) {
            return new WorkspaceSnapshot(normalized, List.of(), List.of(), List.of(),
                    new GitStatus("", true, List.of(), "not a directory"), "not a directory");
        }

        GitStatus status = gitService.readStatus(normalized);
        Map<String, String> marks = marks(status);
        List<WorkspaceFile> files = new ArrayList<>();
        List<String> folders = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(normalized)) {
            for (Path entry : stream) {
                if (cancelled.getAsBoolean()) {
                    break;
                }
                if (isHidden(entry)) {
                    continue;
                }
                String name = entry.getFileName().toString();
                if (Files.isDirectory(entry)) {
                    folders.add(name);
                } else if (Files.isRegularFile(entry)) {
                    files.add(new WorkspaceFile(name, marks.getOrDefault(name, "")));
                }
            }
        } catch (IOException e) {
            AppLog.warn(LogChannel.APP, "workspace_scan_shallow_failed root={0} error={1}:{2}",
                    normalized, e.getClass().getSimpleName(), e.getMessage());
            return new WorkspaceSnapshot(normalized, List.of(), List.of(), List.of(), status,
                    String.valueOf(e.getMessage()));
        }

        files.sort(Comparator.comparing(WorkspaceFile::path, String.CASE_INSENSITIVE_ORDER));
        folders.sort(String.CASE_INSENSITIVE_ORDER);
        GitService.BranchRefs refs = status.available() && !cancelled.getAsBoolean()
                ? gitService.readBranchRefs(normalized) : new GitService.BranchRefs(List.of(), List.of());
        GitService.MergeState merge = status.available() && !cancelled.getAsBoolean()
                ? gitService.readMergeState(normalized) : GitService.MergeState.none();
        return new WorkspaceSnapshot(normalized, files, folders, refs.local(), refs.remote(), status,
                merge, null);
    }

    /**
     * 只列一个目录的直接子项（展开目录时用）。
     *
     * @param root        项目根目录
     * @param relativeDir 相对目录路径；空串表示根
     * @return 直接子项；目录不可读时为空
     */
    public DirectoryListing listDirectory(Path root, String relativeDir) {
        if (root == null) {
            return DirectoryListing.empty();
        }
        Path base = root.toAbsolutePath().normalize();
        String relative = relativeDir == null ? "" : relativeDir.replace('\\', '/');
        Path dir = relative.isBlank() ? base : base.resolve(relative).normalize();
        if (!dir.startsWith(base) || !Files.isDirectory(dir)
            || (!dir.equals(base) && isHidden(dir))) {
            return DirectoryListing.empty();
        }
        trackRoot(base);
        FileTime mtime;
        try {
            mtime = Files.getLastModifiedTime(dir);
        } catch (IOException e) {
            AppLog.warn(LogChannel.APP, "workspace_dir_list_failed path={0} error={1}:{2}",
                    dir, e.getClass().getSimpleName(), e.getMessage());
            return DirectoryListing.empty();
        }
        // 目录刚变过时不信任缓存：mtime 粒度粗的文件系统会把同一时间片里的增删
        // 判成「没变化」，宁可多遍历一次。
        boolean settled = System.currentTimeMillis() - mtime.toMillis() > CACHE_SETTLE_MILLIS;
        if (settled) {
            DirectoryListing cached = directoryCache.lookup(dir, mtime);
            if (cached != null) {
                return cached;
            }
        }
        List<WorkspaceFile> files = new ArrayList<>();
        List<String> folders = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path entry : stream) {
                if (isHidden(entry)) {
                    continue;
                }
                String name = entry.getFileName().toString();
                if (Files.isDirectory(entry)) {
                    folders.add(name);
                } else if (Files.isRegularFile(entry)) {
                    files.add(new WorkspaceFile(name, ""));
                }
            }
        } catch (IOException e) {
            AppLog.warn(LogChannel.APP, "workspace_dir_list_failed path={0} error={1}:{2}",
                    dir, e.getClass().getSimpleName(), e.getMessage());
            return DirectoryListing.empty();
        }
        files.sort(Comparator.comparing(WorkspaceFile::path, String.CASE_INSENSITIVE_ORDER));
        folders.sort(String.CASE_INSENSITIVE_ORDER);
        DirectoryListing listing = new DirectoryListing(files, folders);
        directoryCache.store(dir, mtime, listing);
        return listing;
    }

    /**
     * 工作区切换时丢掉目录缓存，避免旧仓库的条目一直留着。
     *
     * @param base 当前项目根目录
     */
    private void trackRoot(Path base) {
        if (!base.equals(cachedRoot)) {
            directoryCache.clear();
            cachedRoot = base;
        }
    }

    /**
     * 目录列举缓存条目数（回归用）。
     *
     * @return 当前缓存条目数
     */
    int cachedDirectoryCount() {
        return directoryCache.size();
    }

    /**
     * 单个目录的直接子项。
     *
     * @param files   文件
     * @param folders 目录
     */
    public record DirectoryListing(List<WorkspaceFile> files, List<String> folders) {

        /** 空结果。 */
        public static DirectoryListing empty() {
            return new DirectoryListing(List.of(), List.of());
        }
    }

    /**
     * 读取只读文件内容。
     *
     * @param root         项目根目录
     * @param relativePath 相对路径
     * @param modified     是否有未提交变更
     * @return 文件内容（含编码识别结果）；路径非法 / 文件不存在时为空
     */
    public Optional<FileContent> readFile(Path root, String relativePath, boolean modified) {
        Path file = resolveRegularFile(root, relativePath);
        if (file == null) {
            return Optional.empty();
        }
        try {
            long size = Files.size(file);
            byte[] bytes;
            boolean truncated = size > MAX_FILE_BYTES;
            if (truncated) {
                try (var input = Files.newInputStream(file)) {
                    bytes = input.readNBytes(MAX_FILE_BYTES);
                }
            } else {
                bytes = Files.readAllBytes(file);
            }
            DecodedContent decoded = decodeContent(bytes, truncated);
            return Optional.of(new FileContent(relativePath.replace('\\', '/'), languageOf(file),
                    decoded.text(), modified, decoded.binary(), truncated, decoded.encoding()));
        } catch (IOException e) {
            AppLog.warn(LogChannel.APP, "workspace_read_file_failed path={0} error={1}:{2}",
                    relativePath, e.getClass().getSimpleName(), e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * 按原有编码把编辑后的正文写回工作区内的普通文件。
     *
     * @param root         项目根目录
     * @param relativePath 相对路径
     * @param content      完整正文
     * @param encoding     读取时识别出的编码展示值（UTF-8 BOM / UTF-16 LE / UTF-16 BE / GBK / UTF-8）
     * @return true 表示写入成功
     */
    public boolean saveTextFile(Path root, String relativePath, String content, String encoding) {
        Path file = resolveRegularFile(root, relativePath);
        if (file == null || content == null) {
            return false;
        }
        byte[] bytes;
        try {
            bytes = encodeForSave(content, encoding);
        } catch (RuntimeException e) {
            AppLog.warn(LogChannel.APP, "workspace_save_file_failed path={0} encoding={1} error={2}:{3}",
                    relativePath, encoding, e.getClass().getSimpleName(), e.getMessage());
            return false;
        }
        // 先写同目录临时文件再原子替换：写盘中途失败时原文件保持完整，不会被截断成半截内容。
        Path temp = null;
        try {
            temp = Files.createTempFile(file.getParent(), ".fablecode-save-", ".tmp");
            Files.write(temp, bytes);
            try {
                Files.setPosixFilePermissions(temp, Files.getPosixFilePermissions(file));
            } catch (UnsupportedOperationException | IOException ignored) {
                // Windows 无 POSIX 权限；原文件权限读不到时也不阻断保存。
            }
            try {
                Files.move(temp, file, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(temp, file, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
            temp = null;
            return true;
        } catch (IOException | RuntimeException e) {
            AppLog.warn(LogChannel.APP, "workspace_save_file_failed path={0} encoding={1} error={2}:{3}",
                    relativePath, encoding, e.getClass().getSimpleName(), e.getMessage());
            return false;
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // 清理失败不影响主结果，临时文件留待系统回收。
                }
            }
        }
    }

    /** 按读取时识别出的编码把正文编码回字节（保留 BOM）。 */
    private static byte[] encodeForSave(String content, String encoding) {
        String mode = encoding == null ? "" : encoding;
        if ("UTF-8 BOM".equals(mode)) {
            byte[] body = content.getBytes(StandardCharsets.UTF_8);
            byte[] out = new byte[body.length + 3];
            out[0] = (byte) 0xEF;
            out[1] = (byte) 0xBB;
            out[2] = (byte) 0xBF;
            System.arraycopy(body, 0, out, 3, body.length);
            return out;
        }
        if ("UTF-16 LE".equals(mode)) {
            byte[] body = content.getBytes(StandardCharsets.UTF_16LE);
            byte[] out = new byte[body.length + 2];
            out[0] = (byte) 0xFF;
            out[1] = (byte) 0xFE;
            System.arraycopy(body, 0, out, 2, body.length);
            return out;
        }
        if ("UTF-16 BE".equals(mode)) {
            byte[] body = content.getBytes(StandardCharsets.UTF_16BE);
            byte[] out = new byte[body.length + 2];
            out[0] = (byte) 0xFE;
            out[1] = (byte) 0xFF;
            System.arraycopy(body, 0, out, 2, body.length);
            return out;
        }
        if ("GBK".equals(mode)) {
            return content.getBytes(Charset.forName("GB18030"));
        }
        return content.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 相对路径按扩展名是否属于图片文件。
     *
     * @param relativePath 相对路径（/ 或 \ 分隔均可）
     * @return true 表示走图片预览
     */
    public static boolean isImageFile(String relativePath) {
        if (relativePath == null || relativePath.isBlank()) {
            return false;
        }
        String name = relativePath.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return false;
        }
        return IMAGE_EXTENSIONS.contains(name.substring(dot + 1).toLowerCase(Locale.ROOT));
    }

    /** 图片磁盘签名：修改时间 + 文件大小，周期刷新时用来判断是否需要重新读图。 */
    public record ImageSignature(long lastModified, long size) { }

    /**
     * 读取图片文件的磁盘签名（不读文件内容）。
     *
     * @param root         项目根目录
     * @param relativePath 相对路径
     * @return 磁盘签名；路径非法 / 文件不存在 / 读取失败时为空
     */
    public Optional<ImageSignature> imageSignature(Path root, String relativePath) {
        Path file = resolveRegularFile(root, relativePath);
        if (file == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(new ImageSignature(
                    Files.getLastModifiedTime(file).toMillis(), Files.size(file)));
        } catch (IOException e) {
            AppLog.warn(LogChannel.APP, "workspace_image_stat_failed path={0} error={1}:{2}",
                    relativePath, e.getClass().getSimpleName(), e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * 读取图片原始字节（不走文本编码识别与截断）。
     *
     * @param root         项目根目录
     * @param relativePath 相对路径
     * @return 图片原始字节与磁盘签名；路径非法 / 文件不存在 / 读取失败时为空
     */
    public Optional<ImageContent> readImage(Path root, String relativePath) {
        Path file = resolveRegularFile(root, relativePath);
        if (file == null) {
            return Optional.empty();
        }
        try {
            long size = Files.size(file);
            long lastModified = Files.getLastModifiedTime(file).toMillis();
            String path = relativePath.replace('\\', '/');
            if (size > MAX_IMAGE_BYTES) {
                return Optional.of(new ImageContent(path, new byte[0], lastModified, size, true));
            }
            byte[] bytes = size <= 0 ? new byte[0] : Files.readAllBytes(file);
            return Optional.of(new ImageContent(path, bytes, lastModified, size));
        } catch (IOException e) {
            AppLog.warn(LogChannel.APP, "workspace_read_image_failed path={0} error={1}:{2}",
                    relativePath, e.getClass().getSimpleName(), e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * 复制工作区内的文件 / 文件夹到目标目录（文件树粘贴）。
     *
     * @param root      项目根目录
     * @param sources   源相对路径列表
     * @param targetDir 目标目录相对路径；空串表示工作区根
     * @return 结果（落盘后的相对路径或失败原因）
     */
    public WorkspaceFileOps.Result copyPaths(Path root, List<String> sources, String targetDir) {
        WorkspaceFileOps.Result result = WorkspaceFileOps.copy(root, sources, targetDir);
        logFileOperation("copy", sources, targetDir, result);
        if (!result.paths().isEmpty()) {
            directoryCache.clear();
        }
        return result;
    }

    /**
     * 移动（剪切）工作区内的文件 / 文件夹到目标目录（文件树粘贴）。
     *
     * @param root      项目根目录
     * @param sources   源相对路径列表
     * @param targetDir 目标目录相对路径；空串表示工作区根
     * @return 结果（落盘后的相对路径或失败原因）
     */
    public WorkspaceFileOps.Result movePaths(Path root, List<String> sources, String targetDir) {
        WorkspaceFileOps.Result result = WorkspaceFileOps.move(root, sources, targetDir);
        logFileOperation("move", sources, targetDir, result);
        if (!result.paths().isEmpty()) {
            directoryCache.clear();
        }
        return result;
    }

    /**
     * 在工作区内新建空文件 / 空文件夹（文件树右键 New File / New Folder）。
     *
     * @param root      项目根目录
     * @param targetDir 目标目录相对路径；空串表示工作区根
     * @param name      新条目名称（单段）
     * @param directory true 为文件夹，false 为空文件
     * @return 结果（落盘后的相对路径或失败原因）
     */
    public WorkspaceFileOps.Result createPath(Path root, String targetDir, String name,
                                              boolean directory) {
        WorkspaceFileOps.Result result = WorkspaceFileOps.create(root, targetDir, name, directory);
        logFileOperation(directory ? "new-folder" : "new-file",
            List.of(targetDir == null ? "" : targetDir), name, result);
        if (result.ok()) {
            directoryCache.clear();
        }
        return result;
    }

    /**
     * 重命名工作区内的文件 / 文件夹（不移动目录）。
     *
     * @param root    项目根目录
     * @param source  源相对路径
     * @param newName 新名称（单段）
     * @return 结果（落盘后的相对路径或失败原因）
     */
    public WorkspaceFileOps.Result renamePath(Path root, String source, String newName) {
        WorkspaceFileOps.Result result = WorkspaceFileOps.rename(root, source, newName);
        logFileOperation("rename", List.of(source == null ? "" : source), newName, result);
        if (result.ok()) {
            directoryCache.clear();
        }
        return result;
    }

    /**
     * 永久删除工作区内的文件 / 文件夹（文件树右键 Delete）。
     *
     * @param root   项目根目录
     * @param source 源相对路径（不能是工作区根）
     * @return 结果（成功时 paths 为被删除条目的相对路径或失败原因）
     */
    public WorkspaceFileOps.Result deletePath(Path root, String source) {
        WorkspaceFileOps.Result result = WorkspaceFileOps.delete(root, source);
        logFileOperation("delete", List.of(source == null ? "" : source), "", result);
        if (result.ok()) {
            directoryCache.clear();
        }
        return result;
    }

    /**
     * 记录文件操作结果：失败固定 WARN，破坏性成功操作用 INFO 留痕，普通复制成功用 DEBUG。
     *
     * @param operation 操作类型
     * @param sources   源路径列表
     * @param target    目标路径或新名称
     * @param result    操作结果
     */
    private static void logFileOperation(String operation, List<String> sources, String target,
                                         WorkspaceFileOps.Result result) {
        String sourceText = String.join(",", sources == null ? List.of() : sources);
        if (!result.ok()) {
            AppLog.warn(LogChannel.APP,
                    "workspace_file_op_failed op={0} sources={1} target={2} error={3} completed={4}",
                    operation, sourceText, target, result.error(), result.paths().size());
            return;
        }
        String message = "workspace_file_op op={0} sources={1} target={2} completed={3}";
        Object[] args = {operation, sourceText, target, result.paths().size()};
        if ("delete".equals(operation) || "rename".equals(operation) || "move".equals(operation)) {
            AppLog.info(LogChannel.APP, message, args);
        } else {
            AppLog.debug(LogChannel.APP, message, args);
        }
    }

    /**
     * 解析工作区内的常规文件；路径越界、不存在或不是常规文件时返回 null。
     *
     * @param root         项目根目录
     * @param relativePath 相对路径
     * @return 绝对路径或 null
     */
    private static Path resolveRegularFile(Path root, String relativePath) {
        if (root == null || relativePath == null || relativePath.isBlank()) {
            return null;
        }
        Path base = root.toAbsolutePath().normalize();
        Path file = base.resolve(relativePath.replace('\\', '/')).normalize();
        if (!file.startsWith(base) || !Files.isRegularFile(file)) {
            return null;
        }
        return file;
    }

    /**
     * 识别并解码文本：支持 BOM（UTF-8 / UTF-16 LE / UTF-16 BE）、UTF-8，非法 UTF-8 回退 GBK。
     *
     * @param bytes     原始字节（可能已按上限截断）
     * @param truncated 是否截断
     * @return 解码结果
     */
    private static DecodedContent decodeContent(byte[] bytes, boolean truncated) {
        if (startsWith(bytes, 0xEF, 0xBB, 0xBF)) {
            return new DecodedContent(new String(bytes, 3, bytes.length - 3,
                    StandardCharsets.UTF_8), "UTF-8 BOM", false);
        }
        if (startsWith(bytes, 0xFF, 0xFE)) {
            return new DecodedContent(new String(bytes, 2, bytes.length - 2,
                    StandardCharsets.UTF_16LE), "UTF-16 LE", false);
        }
        if (startsWith(bytes, 0xFE, 0xFF)) {
            return new DecodedContent(new String(bytes, 2, bytes.length - 2,
                    StandardCharsets.UTF_16BE), "UTF-16 BE", false);
        }
        if (isBinary(bytes)) {
            return new DecodedContent("", "", true);
        }
        // 截断只表示末尾可能落在半个多字节字符上，不代表文件编码发生变化：
        // 超过上限的 GBK 文件如果按 UTF-8 硬解，会得到大量缺字回退的乱码码位，
        // 进而触发 JavaFX DirectWrite 字形偏移空指针崩溃。因此截断时也要识别编码，
        // 校验时允许去掉末尾至多 3 个不完整的字节。
        if (!isValidText(bytes, StandardCharsets.UTF_8, truncated)) {
            Charset gb18030 = Charset.forName("GB18030");
            if (isValidText(bytes, gb18030, truncated)) {
                return new DecodedContent(new String(bytes, gb18030), "GBK", false);
            }
        }
        return new DecodedContent(new String(bytes, StandardCharsets.UTF_8), "UTF-8", false);
    }

    /**
     * 字节序列是否以指定魔数开头。
     */
    private static boolean startsWith(byte[] bytes, int... magic) {
        if (bytes.length < magic.length) {
            return false;
        }
        for (int index = 0; index < magic.length; index++) {
            if ((bytes[index] & 0xFF) != magic[index]) {
                return false;
            }
        }
        return true;
    }

    /**
     * 以严格模式校验字节是否为合法文本编码。
     *
     * @param truncated 为 true 时允许末尾 1–3 个字节是截断留下的半个多字节字符
     */
    private static boolean isValidText(byte[] bytes, Charset charset, boolean truncated) {
        int tail = truncated ? Math.min(3, bytes.length) : 0;
        for (int drop = 0; drop <= tail; drop++) {
            CharsetDecoder decoder = charset.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT);
            ByteBuffer input = ByteBuffer.wrap(bytes, 0, bytes.length - drop);
            try {
                decoder.decode(input);
                return true;
            } catch (CharacterCodingException e) {
                // 末尾字节可能被截断：继续尝试少一个字节的合法前缀。
            }
        }
        return false;
    }

    /**
     * 解码后的文本与编码标记。
     *
     * @param text     正文
     * @param encoding 编码展示值
     * @param binary   是否二进制
     */
    private record DecodedContent(String text, String encoding, boolean binary) {
    }

    /**
     * 是否系统隐藏条目：Windows 看 {@code hidden} 属性，Unix 看点号前缀。
     *
     * <p>读不到属性时按可见处理，宁可多显示也不要静默吞掉文件。</p>
     *
     * @param path 文件或目录
     * @return true 表示隐藏
     */
    private static boolean isHidden(Path path) {
        try {
            return Files.isHidden(path);
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * 相对路径（{@code /} 分隔）。
     *
     * @param root 根目录
     * @param file 文件
     * @return 相对路径
     */
    private static String relative(Path root, Path file) {
        return root.relativize(file).toString().replace('\\', '/');
    }

    /**
     * 简单二进制嗅探：前 8KB 出现 NUL 即视为二进制。
     *
     * @param bytes 内容
     * @return 二进制为 {@code true}
     */
    private static boolean isBinary(byte[] bytes) {
        int limit = Math.min(bytes.length, BINARY_SNIFF_BYTES);
        for (int index = 0; index < limit; index++) {
            if (bytes[index] == 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * 按扩展名给出语言展示值。
     *
     * @param file 文件
     * @return 语言
     */
    static String languageOf(Path file) {
        String name = file.getFileName() == null
                ? "" : file.getFileName().toString().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot + 1);
        return switch (extension) {
            case "java" -> "Java";
            case "kt", "kts" -> "Kotlin";
            case "js", "mjs", "cjs" -> "JavaScript";
            case "ts" -> "TypeScript";
            case "tsx" -> "TSX";
            case "jsx" -> "JSX";
            case "xml", "pom" -> "XML";
            case "json" -> "JSON";
            case "md", "markdown" -> "Markdown";
            case "properties" -> "properties";
            case "css" -> "CSS";
            case "html", "htm" -> "HTML";
            case "yml", "yaml" -> "YAML";
            case "toml" -> "TOML";
            case "sh", "bash" -> "Shell";
            case "ps1" -> "PowerShell";
            case "py" -> "Python";
            case "go" -> "Go";
            case "rs" -> "Rust";
            case "c", "h" -> "C";
            case "cpp", "cc", "hpp" -> "C++";
            case "cs" -> "C#";
            case "sql" -> "SQL";
            case "txt", "log", "gitignore" -> "Text";
            default -> "Text";
        };
    }

    /**
     * 从 porcelain 输出提取「路径 → 标记」。
     *
     * @param status Git 状态
     * @return 标记表
     */
    static Map<String, String> marks(GitStatus status) {
        Map<String, String> marks = new HashMap<>();
        if (status == null || status.changes().isEmpty()) {
            return marks;
        }
        for (String line : status.changes()) {
            if (line == null || line.length() < 3) {
                continue;
            }
            String xy = line.substring(0, 2);
            String path = pathOf(line.substring(2));
            if (path.isBlank()) {
                continue;
            }
            String mark;
            if ("??".equals(xy)) {
                mark = "U";
            } else if (xy.indexOf('D') >= 0) {
                mark = "D";
            } else if (xy.indexOf('A') >= 0) {
                mark = "A";
            } else {
                mark = "M";
            }
            marks.merge(path, mark, WorkspaceService::strongerMark);
        }
        return marks;
    }

    /**
     * 同路径出现多条记录时取更醒目的一种。
     *
     * @param first  已有标记
     * @param second 新标记
     * @return 合并结果
     */
    private static String strongerMark(String first, String second) {
        List<String> priority = List.of("U", "A", "D", "M");
        return priority.indexOf(first) <= priority.indexOf(second) ? first : second;
    }

    /**
     * 从 porcelain 行的路径段取真实路径（处理重命名与引号）。
     *
     * @param raw 路径段
     * @return 相对路径
     */
    private static String pathOf(String raw) {
        return com.fablecode.git.GitPaths.parse(raw);
    }
}
