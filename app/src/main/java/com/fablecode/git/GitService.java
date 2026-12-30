package com.fablecode.git;

import java.io.IOException;
import java.net.URI;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Git 服务：只读状态 + 受控的分支切换。
 *
 * <p>UI 层不直接执行 git 命令；本服务固定参数、限定超时。当前提供分支 / 上游计数 / 工作区变更 /
 * 本地分支列表读取，以及 {@link #switchBranch(Path, String, String, boolean)}。</p>
 */
public final class GitService {

  /** 共享命令执行上下文。 */
  private final GitOperationsBase base;


  /** 按职责拆出的只读状态 / 分支合并 / 工作区规则 / 远端 / 提交暂存 / stash 与 tag 操作。 */
  private final GitReadOperations reads;
  private final GitBranchOperations branches;
  private final GitWorkspaceOperations workspaceOps;
  private final GitRemoteOperations remotes;
  private final GitCommitOperations commits;
  private final GitStashTagOperations stashTags;

  /**
   * 生产构造：按环境变量 → 设置页自定义路径 → PATH 里的 git 解析。
   */
  public GitService() {
    this(GitRunner::current);
  }

  /**
   * 可注入构造（测试用）。
   *
   * @param runner 可执行文件来源；null 时退回 {@code git}
   */
  GitService(Supplier<String> runner) {
    this.base = new GitOperationsBase(runner);
    this.reads = new GitReadOperations(base);
    this.branches = new GitBranchOperations(base);
    this.workspaceOps = new GitWorkspaceOperations(base);
    this.remotes = new GitRemoteOperations(base);
    this.commits = new GitCommitOperations(base);
    this.stashTags = new GitStashTagOperations(base);
    base.bind(reads, branches, workspaceOps, remotes, commits, stashTags);
  }


public GitStatus readStatus(Path directory) {
    return reads.readStatus(directory);
  }

public DiffResult readDiff(Path directory, String path) {
    return reads.readDiff(directory, path);
  }

public DiffResult readCommitDiff(Path directory, String hash, String path) {
    return reads.readCommitDiff(directory, hash, path);
  }

public DiffResult readBranchDiff(Path directory, String baseBranch, String targetBranch,
                                   String path) {
    return reads.readBranchDiff(directory, baseBranch, targetBranch, path);
  }

public DiffResult readBranchDiff(Path directory, String baseBranch, String targetBranch,
                                   String path, boolean ignoreWhitespace, int contextLines) {
    return reads.readBranchDiff(directory, baseBranch, targetBranch, path,
        ignoreWhitespace, contextLines);
  }

public DiffResult readDiffAgainstRef(Path directory, String ref, String path) {
    return reads.readDiffAgainstRef(directory, ref, path);
  }

public RefFileContent readFileAtRef(Path directory, String ref, String path) {
    return reads.readFileAtRef(directory, ref, path);
  }

public CommitDetail readCommitDetail(Path directory, String hash) {
    return reads.readCommitDetail(directory, hash);
  }

static List<CommitDetail.FileChange> parseFileChanges(String nameStatus, String numStat) {
    return GitOperationsBase.parseFileChanges(nameStatus, numStat);
  }

static boolean isRevision(String hash) {
    return GitOperationsBase.isRevision(hash);
  }

public record DiffResult(String text, boolean binary, boolean truncated, String error) {

        /** 规范字段。 */
        public DiffResult {
            text = text == null ? "" : text;
            error = error == null ? "" : error;
        }

        /** 读取是否成功。 */
        public boolean available() {
            return error.isEmpty();
        }

        /** 是否没有任何可显示的改动。 */
        public boolean empty() {
            return available() && !binary && text.isBlank();
        }
    }

    /**
     * 某个版本（分支 / 标签 / 提交）里的单个文件内容。
     *
     * @param path      文件相对路径
     * @param content   文本内容（二进制时为空串）
     * @param binary    是否二进制
     * @param truncated 是否被截断
     * @param error     失败原因；成功时为空串
     */
    public record RefFileContent(String path, String content, boolean binary,
                                 boolean truncated, String error) {

        /** 规范字段。 */
        public RefFileContent {
            path = path == null ? "" : path;
            content = content == null ? "" : content;
            error = error == null ? "" : error;
        }

        /** 失败结果。 */
        public static RefFileContent failed(String error) {
            return new RefFileContent("", "", false, false, error);
        }

        /** 读取是否成功。 */
        public boolean available() {
            return error.isEmpty();
        }
    }

public GitHistory.Snapshot readHistory(Path directory, int limit) {
    return reads.readHistory(directory, limit);
  }

public List<String> listBranches(Path directory) {
    return reads.listBranches(directory);
  }

public BranchRefs readBranchRefs(Path directory) {
    return reads.readBranchRefs(directory);
  }

public List<String> listRemoteBranches(Path directory) {
    return reads.listRemoteBranches(directory);
  }

public record BranchRefs(List<String> local, List<String> remote) {

        /** 规范化集合，避免下游出现 null。 */
        public BranchRefs {
            local = local == null ? List.of() : List.copyOf(local);
            remote = remote == null ? List.of() : List.copyOf(remote);
        }
    }

public synchronized SwitchResult switchBranch(Path directory, String branch,
                                                  String expectedBranch, boolean dirtyConfirmed) {
    return branches.switchBranch(directory, branch, expectedBranch, dirtyConfirmed);
  }

public synchronized SwitchResult createBranch(Path directory, String name, String expectedBranch,
                                                  boolean dirtyConfirmed) {
    return branches.createBranch(directory, name, expectedBranch, dirtyConfirmed);
  }

public static boolean isValidBranchName(String name) {
    return GitOperationsBase.isValidBranchName(name);
  }

public synchronized SwitchResult deleteBranch(Path directory, String name, String expectedBranch,
                                                 boolean force) {
    return branches.deleteBranch(directory, name, expectedBranch, force);
  }

public synchronized SwitchResult deleteRemoteBranch(Path directory, String remoteRef) {
    return branches.deleteRemoteBranch(directory, remoteRef);
  }

public synchronized SyncResult pruneRemotes(Path directory) {
    return branches.pruneRemotes(directory);
  }

public MergePreview previewMerge(Path directory, String target, String source) {
    return branches.previewMerge(directory, target, source);
  }

public record MergePreview(boolean supported, List<String> conflicts, String error) {

        /** 规范化集合，避免下游出现 null。 */
        public MergePreview {
            conflicts = conflicts == null ? List.of() : List.copyOf(conflicts);
            error = error == null ? "" : error;
        }

        /**
         * 是否预演为干净合并。
         *
         * @return true 表示没有冲突
         */
        public boolean clean() {
            return conflicts.isEmpty();
        }
    }

public synchronized SwitchResult renameBranch(Path directory, String from, String to,
                                                 String expectedBranch) {
    return branches.renameBranch(directory, from, to, expectedBranch);
  }

public synchronized SwitchResult checkoutRemote(Path directory, String remoteRef,
                                                    String expectedBranch, boolean dirtyConfirmed) {
    return branches.checkoutRemote(directory, remoteRef, expectedBranch, dirtyConfirmed);
  }

public synchronized SwitchResult mergeInto(Path directory, String source, String target,
                                              boolean dirtyConfirmed) {
    return branches.mergeInto(directory, source, target, dirtyConfirmed);
  }

public synchronized SwitchResult acceptMergeSide(Path directory, List<String> paths,
                                                     boolean keepOurs) {
    return branches.acceptMergeSide(directory, paths, keepOurs);
  }

public MergeState readMergeState(Path directory) {
    return branches.readMergeState(directory);
  }

public synchronized SwitchResult abortMerge(Path directory) {
    return branches.abortMerge(directory);
  }

public synchronized SwitchResult markMergeResolved(Path directory, List<String> paths) {
    return branches.markMergeResolved(directory, paths);
  }

public synchronized SwitchResult continueMerge(Path directory) {
    return branches.continueMerge(directory);
  }

public synchronized SyncResult revertCommit(Path directory, String commit) {
    return branches.revertCommit(directory, commit);
  }

public synchronized SyncResult cherryPick(Path directory, List<String> commits) {
    return branches.cherryPick(directory, commits);
  }

public synchronized SyncResult resetTo(Path directory, String commit, String mode) {
    return branches.resetTo(directory, commit, mode);
  }

public synchronized SyncResult continueOperation(Path directory) {
    return branches.continueOperation(directory);
  }

public synchronized SyncResult skipOperation(Path directory) {
    return branches.skipOperation(directory);
  }

public synchronized SyncResult rebase(Path directory, String target) {
    return branches.rebase(directory, target);
  }

public GitBranchCompare compareBranches(Path directory, String base, String target) {
    return branches.compareBranches(directory, base, target);
  }

public synchronized SyncResult createBranchAt(Path directory, String name, String commit) {
    return branches.createBranchAt(directory, name, commit);
  }

public synchronized SyncResult checkoutCommit(Path directory, String commit) {
    return branches.checkoutCommit(directory, commit);
  }

public String currentBranch(Path directory) {
    return base.currentBranch(directory);
  }

public List<ReflogEntry> readReflog(Path directory, int limit) {
    return workspaceOps.readReflog(directory, limit);
  }

public record ReflogEntry(String shortHash, String hash, String selector,
                              String subject, String author, long time) {
    }

public synchronized SyncResult addToGitignore(Path directory, List<String> paths) {
    return workspaceOps.addToGitignore(directory, paths);
  }

public String readGitignore(Path directory) {
    return workspaceOps.readGitignore(directory);
  }

public synchronized SyncResult saveGitignore(Path directory, String content) {
    return workspaceOps.saveGitignore(directory, content);
  }

public List<GitHunk> readHunks(Path directory, String path, boolean staged) {
    return workspaceOps.readHunks(directory, path, staged);
  }

static List<GitHunk> parseHunks(String diff) {
    return GitOperationsBase.parseHunks(diff);
  }

public record GitHunk(String header, String patch) {
    }

public enum HunkAction {
        /** 暂存该 hunk（索引→工作区 diff 应用到索引）。 */
        STAGE,
        /** 取消暂存该 hunk（索引→HEAD diff 反向应用到索引）。 */
        UNSTAGE,
        /** 丢弃工作区该 hunk。 */
        DISCARD
    }

public synchronized SyncResult performHunkAction(Path directory, String path,
                                                      int hunkIndex, HunkAction action) {
    return workspaceOps.performHunkAction(directory, path, hunkIndex, action);
  }

public GitHistory.Snapshot readHistory(Path directory, int limit, String pathFilter) {
    return reads.readHistory(directory, limit, pathFilter);
  }

public synchronized SwitchResult initRepository(Path directory, List<String> gitignoreLines) {
    return workspaceOps.initRepository(directory, gitignoreLines);
  }

public List<String> listRemotes(Path directory) {
    return remotes.listRemotes(directory);
  }

public List<GitRemote> listRemoteDetails(Path directory) {
    return remotes.listRemoteDetails(directory);
  }

public synchronized SwitchResult setRemoteUrl(Path directory, String name, String url) {
    return remotes.setRemoteUrl(directory, name, url);
  }

public synchronized SwitchResult renameRemote(Path directory, String oldName, String newName) {
    return remotes.renameRemote(directory, oldName, newName);
  }

public synchronized SwitchResult removeRemote(Path directory, String name) {
    return remotes.removeRemote(directory, name);
  }

public synchronized SyncResult fetchRemote(Path directory, String remote) {
    return remotes.fetchRemote(directory, remote);
  }

public synchronized SyncResult pullFrom(Path directory, String remote, String branch) {
    return remotes.pullFrom(directory, remote, branch);
  }

public synchronized SyncResult pushTo(Path directory, String remote, String branch,
                                          boolean setUpstream, boolean forceWithLease) {
    return remotes.pushTo(directory, remote, branch, setUpstream, forceWithLease);
  }

public synchronized SyncResult setUpstream(Path directory, String remote, String branch) {
    return remotes.setUpstream(directory, remote, branch);
  }

public GitIdentity readIdentity(Path directory) {
    return remotes.readIdentity(directory);
  }

public synchronized SyncResult saveIdentity(Path directory, boolean global,
                                                String name, String email) {
    return remotes.saveIdentity(directory, global, name, email);
  }

public boolean isRepository(Path directory) {
    return remotes.isRepository(directory);
  }

public boolean hasUpstream(Path directory) {
    return remotes.hasUpstream(directory);
  }

public String defaultPublishRemote(Path directory) {
    return remotes.defaultPublishRemote(directory);
  }

public boolean hasCommits(Path directory) {
    return remotes.hasCommits(directory);
  }

public static boolean isValidRemoteName(String name) {
    return GitOperationsBase.isValidRemoteName(name);
  }

public static boolean isValidRemoteUrl(String url) {
    return GitOperationsBase.isValidRemoteUrl(url);
  }

public synchronized SwitchResult addRemote(Path directory, String name, String url) {
    return remotes.addRemote(directory, name, url);
  }

public synchronized SyncResult pushWithUpstream(Path directory, String remote, String branch) {
    return remotes.pushWithUpstream(directory, remote, branch);
  }

public synchronized SyncResult publishBranch(Path directory, String remote, String url,
                                                String branch) {
    return remotes.publishBranch(directory, remote, url, branch);
  }

public synchronized String ensureRemoteForUrl(Path directory, String url) {
    return remotes.ensureRemoteForUrl(directory, url);
  }

public record CredentialTarget(String protocol, String host, String port) {

        /** 规范化：空值兜底空串。 */
        public CredentialTarget {
            protocol = protocol == null ? "" : protocol;
            host = host == null ? "" : host;
            port = port == null ? "" : port;
        }
    }

public static CredentialTarget credentialTarget(String url) {
    return GitOperationsBase.credentialTarget(url);
  }

public static boolean isValidCredentialUsername(String username) {
    return GitOperationsBase.isValidCredentialUsername(username);
  }

public static boolean isValidCredentialPassword(String password) {
    return GitOperationsBase.isValidCredentialPassword(password);
  }

public synchronized SwitchResult storeCredential(Path directory, String url,
                                                    String username, String password) {
    return remotes.storeCredential(directory, url, username, password);
  }

public synchronized void rejectCredential(Path directory, String url, String username,
                                              String password) {
    remotes.rejectCredential(directory, url, username, password);
  }

public String remoteUrl(Path directory, String remote) {
    return remotes.remoteUrl(directory, remote);
  }

public static boolean isAuthFailure(String message) {
    return GitOperationsBase.isAuthFailure(message);
  }

public boolean hasCommitIdentity(Path directory) {
    return remotes.hasCommitIdentity(directory);
  }

public record MergeState(boolean merging, List<String> conflicts, String error,
                             Operation operation) {

        /** 进行中操作类型。 */
        public enum Operation {
            /** 没有进行中的操作。 */
            NONE,
            /** 合并进行中（MERGE_HEAD）。 */
            MERGE,
            /** Revert 进行中（REVERT_HEAD）。 */
            REVERT,
            /** Cherry-pick 进行中（CHERRY_PICK_HEAD）。 */
            CHERRY_PICK,
            /** Rebase 进行中（rebase-merge / rebase-apply）。 */
            REBASE
        }

        /** 规范化集合与操作类型；非 NONE 时 merging 恒为 true。 */
        public MergeState {
            conflicts = conflicts == null ? List.of() : List.copyOf(conflicts);
            error = error == null ? "" : error;
            operation = operation == null
                ? (merging ? Operation.MERGE : Operation.NONE) : operation;
            merging = merging || operation != Operation.NONE;
        }

        /**
         * 三参兼容构造：merging=true 视为 MERGE。
         *
         * @param merging   是否处于操作中
         * @param conflicts 未解决冲突文件
         * @param error     读取错误
         */
        public MergeState(boolean merging, List<String> conflicts, String error) {
            this(merging, conflicts, error, merging ? Operation.MERGE : Operation.NONE);
        }

        /**
         * 没有进行中的操作。
         *
         * @return 空状态
         */
        public static MergeState none() {
            return new MergeState(false, List.of(), "", Operation.NONE);
        }

        /**
         * 是否有进行中的操作（合并 / Revert / Cherry-pick）。
         *
         * @return true 表示有操作进行中
         */
        public boolean inProgress() {
            return operation != Operation.NONE;
        }

        /**
         * 是否还有未解决的冲突。
         *
         * @return true 表示还有冲突
         */
        public boolean blocked() {
            return !conflicts.isEmpty();
        }
    }

public record SwitchResult(boolean ok, String message, String messageKey) {
    }

public synchronized SyncResult fetch(Path directory) {
    return commits.fetch(directory);
  }

public synchronized SyncResult pull(Path directory) {
    return commits.pull(directory);
  }

public synchronized SyncResult commit(Path directory, String message) {
    return commits.commit(directory, message);
  }

public synchronized SyncResult amend(Path directory, String message, boolean includeStaged) {
    return commits.amend(directory, message, includeStaged);
  }

public synchronized SyncResult undoLastCommit(Path directory) {
    return commits.undoLastCommit(directory);
  }

public String lastCommitMessage(Path directory) {
    return commits.lastCommitMessage(directory);
  }

public synchronized SyncResult stage(Path directory, List<String> paths) {
    return commits.stage(directory, paths);
  }

public synchronized SyncResult stageAll(Path directory) {
    return commits.stageAll(directory);
  }

public synchronized SyncResult unstage(Path directory, List<String> paths) {
    return commits.unstage(directory, paths);
  }

public synchronized SyncResult unstageAll(Path directory) {
    return commits.unstageAll(directory);
  }

public synchronized SyncResult rollback(Path directory, List<String> restorePaths,
                                           List<String> deletePaths) {
    return commits.rollback(directory, restorePaths, deletePaths);
  }

public synchronized SyncResult deleteUntracked(Path directory, List<String> paths) {
    return commits.deleteUntracked(directory, paths);
  }

public List<GitStash> listStashes(Path directory) {
    return stashTags.listStashes(directory);
  }

public List<GitTag> listTags(Path directory) {
    return stashTags.listTags(directory);
  }

public static boolean isValidStashRef(String ref) {
    return GitOperationsBase.isValidStashRef(ref);
  }

public synchronized SyncResult stashPush(Path directory, String message, boolean includeUntracked) {
    return stashTags.stashPush(directory, message, includeUntracked);
  }

public synchronized SyncResult stashApply(Path directory, String ref) {
    return stashTags.stashApply(directory, ref);
  }

public synchronized SyncResult stashPop(Path directory, String ref) {
    return stashTags.stashPop(directory, ref);
  }

public synchronized SyncResult stashDrop(Path directory, String ref) {
    return stashTags.stashDrop(directory, ref);
  }

public static boolean isValidTagName(String name) {
    return GitOperationsBase.isValidTagName(name);
  }

public synchronized SyncResult createTag(Path directory, String name, String target,
                                             String message, boolean annotated) {
    return stashTags.createTag(directory, name, target, message, annotated);
  }

public synchronized SyncResult deleteTag(Path directory, String name) {
    return stashTags.deleteTag(directory, name);
  }

public synchronized SyncResult pushTag(Path directory, String name, String remote) {
    return stashTags.pushTag(directory, name, remote);
  }

public synchronized SyncResult deleteRemoteTag(Path directory, String name, String remote) {
    return stashTags.deleteRemoteTag(directory, name, remote);
  }

public synchronized SyncResult push(Path directory) {
    return commits.push(directory);
  }

public record SyncResult(boolean ok, String message, String messageKey) {

        /**
         * 两参构造：没有专用提示 key 时为空串。
         *
         * @param ok      是否成功
         * @param message 输出摘要
         */
        public SyncResult(boolean ok, String message) {
            this(ok, message, "");
        }

        /** 规范化 key，避免下游出现 null。 */
        public SyncResult {
            message = message == null ? "" : message;
            messageKey = messageKey == null ? "" : messageKey;
        }
    }

static GitStatus parseStatus(String output) {
        // 纯静态解析委托给 GitStatusParser；此处保留包内测试钩子门面。
        return GitStatusParser.parseStatus(output);
    }

static String parseBranch(String header) {
        return GitStatusParser.parseBranch(header);
    }
}
