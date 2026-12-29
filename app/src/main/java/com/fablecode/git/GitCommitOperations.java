package com.fablecode.git;

import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import java.io.IOException;
import java.net.URI;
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

import static com.fablecode.git.GitService.*;

/** GitCommitOperations：GitService 按职责拆出的操作集合。 */
final class GitCommitOperations {

  private final GitOperationsBase base;

  GitCommitOperations(GitOperationsBase base) {
    this.base = base;
  }

public synchronized SyncResult fetch(Path directory) {
        return base.sync(directory, "fetch", "git", "fetch", "--prune");
    }

public synchronized SyncResult pull(Path directory) {
        if (directory != null && Files.isDirectory(directory) && !base.remotes().hasUpstream(directory)) {
            // 没有 upstream 但存在同名远程分支（命令行 push 没带 -u）：先补绑定再 pull；
            // 否则 fetch 后明明显示可更新，点 Pull 却只得到「没有跟踪信息」。
            String branch = base.currentBranchName(directory);
            String remoteRef = base.reads().matchedRemoteBranch(directory, branch);
            if (remoteRef != null) {
                int slash = remoteRef.indexOf('/');
                if (slash > 0) {
                    SyncResult linked = base.remotes().setUpstream(directory, remoteRef.substring(0, slash), branch);
                    if (!linked.ok()) {
                        AppLog.warn(LogChannel.GIT, "pull_upstream_bind_failed ref={0} key={1}",
                                remoteRef, linked.messageKey());
                    }
                }
            }
        }
        return base.sync(directory, "pull", "git", "pull", "--no-edit");
    }

public synchronized SyncResult commit(Path directory, String message) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory");
        }
        String text = normalizeCommitMessage(message);
        if (text == null) {
            return new SyncResult(false, "empty commit message",
                    I18nKeys.UI_GIT_COMMIT_INVALID_MESSAGE);
        }
        if (!unmergedPaths(directory).isEmpty()) {
            return new SyncResult(false, "unresolved conflicts", I18nKeys.UI_GIT_COMMIT_CONFLICTS);
        }
        if (!hasStagedChanges(directory)) {
            return new SyncResult(false, "no staged changes", I18nKeys.UI_GIT_COMMIT_NO_STAGED);
        }
        if (!base.remotes().hasCommitIdentity(directory)) {
            return new SyncResult(false, "missing commit identity", I18nKeys.UI_GIT_COMMIT_NO_IDENTITY);
        }
        String whitespace = whitespaceProblems(directory);
        if (!whitespace.isBlank()) {
            return new SyncResult(false, whitespace, I18nKeys.UI_GIT_COMMIT_WHITESPACE);
        }
        return base.sync(directory, "commit", "git", "commit", "-m", text);
    }

public synchronized SyncResult amend(Path directory, String message, boolean includeStaged) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_AMEND_FAILED);
        }
        String text = normalizeCommitMessage(message);
        if (text == null) {
            return new SyncResult(false, "empty commit message",
                    I18nKeys.UI_GIT_COMMIT_INVALID_MESSAGE);
        }
        if (!base.remotes().hasCommits(directory)) {
            return new SyncResult(false, "no commits yet", I18nKeys.UI_GIT_COMMIT_NO_COMMITS);
        }
        if (base.branches().readMergeState(directory).merging()) {
            return new SyncResult(false, "merge in progress", I18nKeys.UI_GIT_AMEND_FAILED);
        }
        if (includeStaged && hasStagedChanges(directory)) {
            if (!unmergedPaths(directory).isEmpty()) {
                return new SyncResult(false, "unresolved conflicts",
                        I18nKeys.UI_GIT_COMMIT_CONFLICTS);
            }
            String whitespace = whitespaceProblems(directory);
            if (!whitespace.isBlank()) {
                return new SyncResult(false, whitespace, I18nKeys.UI_GIT_COMMIT_WHITESPACE);
            }
        }
        if (!base.remotes().hasCommitIdentity(directory)) {
            return new SyncResult(false, "missing commit identity", I18nKeys.UI_GIT_COMMIT_NO_IDENTITY);
        }
        List<String> command = new ArrayList<>();
        command.add("git");
        command.add("commit");
        command.add("--amend");
        if (!includeStaged) {
            command.add("--only");
        }
        command.add("-m");
        command.add(text);
        SyncResult result = base.sync(directory, "amend", command.toArray(String[]::new));
        return result.ok() ? result
                : new SyncResult(false, result.message(), I18nKeys.UI_GIT_AMEND_FAILED);
    }

public synchronized SyncResult undoLastCommit(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_UNDO_COMMIT_FAILED);
        }
        if (!base.remotes().hasCommits(directory)) {
            return new SyncResult(false, "no commits yet", I18nKeys.UI_GIT_COMMIT_NO_COMMITS);
        }
        if (base.branches().readMergeState(directory).merging()) {
            return new SyncResult(false, "merge in progress", I18nKeys.UI_GIT_UNDO_COMMIT_FAILED);
        }
        GitOperationsBase.GitRun parent = base.runForExit(directory, GitOperationsBase.TIMEOUT_SECONDS, "git", "rev-parse", "--verify",
                "--quiet", "HEAD~1^{commit}");
        SyncResult result;
        if (parent != null && parent.exit() == 0 && !parent.output().isBlank()) {
            result = base.sync(directory, "undo_commit", "git", "reset", "--soft", "HEAD~1");
        } else {
            result = base.sync(directory, "undo_commit", "git", "update-ref", "-d", "HEAD");
        }
        return result.ok() ? result
                : new SyncResult(false, result.message(), I18nKeys.UI_GIT_UNDO_COMMIT_FAILED);
    }

public String lastCommitMessage(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return "";
        }
        GitOperationsBase.CommandResult result = base.readCommand(directory, GitOperationsBase.DETAIL_TIMEOUT_SECONDS, "git", "log", "-1",
                "--pretty=%B");
        return result.error() == null ? result.output().strip() : "";
    }

public synchronized SyncResult stage(Path directory, List<String> paths) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_STAGE_FAILED);
        }
        List<String> allowed = excludeConflicts(directory, existingRepoPaths(directory, paths));
        if (allowed.isEmpty()) {
            return new SyncResult(false, "no stageable paths", I18nKeys.UI_GIT_STAGE_FAILED);
        }
        SyncResult result = base.sync(directory, "stage", addPathsCommand(allowed));
        return result.ok() ? result
                : new SyncResult(false, result.message(), I18nKeys.UI_GIT_STAGE_FAILED);
    }

public synchronized SyncResult stageAll(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_STAGE_FAILED);
        }
        GitStatus status = base.reads().readStatus(directory);
        if (!status.available()) {
            return new SyncResult(false, status.error(), I18nKeys.UI_GIT_STAGE_FAILED);
        }
        List<String> conflicts = unmergedPaths(directory);
        List<String> targets = new ArrayList<>();
        for (String line : status.changes()) {
            if (line == null || line.length() < 3) {
                continue;
            }
            String xy = line.substring(0, 2);
            String path = com.fablecode.git.GitPaths.parse(line.substring(2));
            if (path.isBlank() || isUnmergedPair(xy) || conflicts.contains(path)) {
                continue;
            }
            // 只要工作区还有未暂存的变化（或未跟踪）就加入；已经整个在暂存区的文件跳过。
            if ("??".equals(xy) || xy.charAt(1) != ' ') {
                targets.add(path);
            }
        }
        if (targets.isEmpty()) {
            return new SyncResult(false, "nothing to stage", I18nKeys.UI_GIT_STAGE_FAILED);
        }
        SyncResult result = base.sync(directory, "stage", addPathsCommand(targets));
        return result.ok() ? result
                : new SyncResult(false, result.message(), I18nKeys.UI_GIT_STAGE_FAILED);
    }

public synchronized SyncResult unstage(Path directory, List<String> paths) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_UNSTAGE_FAILED);
        }
        List<String> allowed = excludeConflicts(directory, existingRepoPaths(directory, paths));
        if (allowed.isEmpty()) {
            return new SyncResult(false, "no stageable paths", I18nKeys.UI_GIT_UNSTAGE_FAILED);
        }
        SyncResult result = base.runSyncCommand(directory, restoreStagedCommand(allowed));
        if (!result.ok() && isMissingHeadError(result.message())) {
            result = base.runSyncCommand(directory, rmCachedCommand(allowed));
        }
        return result.ok() ? result
                : new SyncResult(false, result.message(), I18nKeys.UI_GIT_UNSTAGE_FAILED);
    }

public synchronized SyncResult unstageAll(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_UNSTAGE_FAILED);
        }
        List<String> conflicts = unmergedPaths(directory);
        SyncResult result;
        if (conflicts.isEmpty()) {
            if (!hasStagedChanges(directory)) {
                return new SyncResult(false, "no staged changes", I18nKeys.UI_GIT_UNSTAGE_FAILED);
            }
            result = base.runSyncCommand(directory, "git", "restore", "--staged", "--", ".");
        } else {
            List<String> staged = stagedPaths(directory);
            staged.removeAll(conflicts);
            if (staged.isEmpty()) {
                return new SyncResult(false, "no staged changes", I18nKeys.UI_GIT_UNSTAGE_FAILED);
            }
            result = base.runSyncCommand(directory, restoreStagedCommand(staged));
        }
        if (!result.ok() && isMissingHeadError(result.message())) {
            result = base.runSyncCommand(directory, "git", "rm", "--cached", "-r", "--ignore-unmatch",
                    "--", ".");
        }
        return result.ok() ? result
                : new SyncResult(false, result.message(), I18nKeys.UI_GIT_UNSTAGE_FAILED);
    }

static String normalizeCommitMessage(String message) {
        if (message == null || message.isBlank()) {
            return null;
        }
        String text = message.replace("\r\n", "\n").replace('\r', '\n').strip();
        if (text.isBlank()) {
            return null;
        }
        for (int index = 0; index < text.length(); index++) {
            char ch = text.charAt(index);
            if (ch == '\n' || ch == '\t') {
                continue;
            }
            if (ch < 0x20 || ch == 0x7f) {
                return null;
            }
        }
        return text;
    }

private boolean hasStagedChanges(Path directory) {
        GitOperationsBase.CommandResult result = base.readCommand(directory, "git", "-c", "core.quotePath=false",
                "diff", "--cached", "--name-only");
        return result.error() == null && !result.output().isBlank();
    }

private List<String> stagedPaths(Path directory) {
        GitStatus status = base.reads().readStatus(directory);
        if (!status.available()) {
            return new ArrayList<>();
        }
        List<String> staged = new ArrayList<>();
        for (String line : status.changes()) {
            if (line == null || line.length() < 3) {
                continue;
            }
            String xy = line.substring(0, 2);
            char index = xy.charAt(0);
            if (isUnmergedPair(xy) || index == ' ' || index == '?' || index == '!') {
                continue;
            }
            String path = com.fablecode.git.GitPaths.parse(line.substring(2));
            if (!path.isBlank()) {
                staged.add(path);
            }
        }
        return staged;
    }

private String whitespaceProblems(Path directory) {
        GitOperationsBase.GitRun run = base.runForExit(directory, GitOperationsBase.TIMEOUT_SECONDS, "git", "diff", "--cached", "--check");
        // 有空白问题时 git 以非零退出（当前版本为 2）并逐行列出问题；退出码不足以区分错误类型，
        // 但不能把检出问题的输出当成无问题放过。
        if (run == null || run.exit() == 0) {
            return "";
        }
        return run.output().strip();
    }

List<String> unmergedPaths(Path directory) {
        GitOperationsBase.CommandResult result = base.readCommand(directory, "git", "-c", "core.quotePath=false",
                "diff", "--name-only", "--diff-filter=U");
        if (result.error() != null) {
            return List.of();
        }
        List<String> paths = new ArrayList<>();
        for (String line : result.output().split("\\R")) {
            String path = com.fablecode.git.GitPaths.parse(line.strip());
            if (!path.isBlank()) {
                paths.add(path);
            }
        }
        return paths;
    }

private List<String> excludeConflicts(Path directory, List<String> paths) {
        if (paths.isEmpty()) {
            return List.of();
        }
        List<String> conflicts = unmergedPaths(directory);
        if (conflicts.isEmpty()) {
            return paths;
        }
        List<String> allowed = new ArrayList<>(paths.size());
        for (String path : paths) {
            if (!conflicts.contains(path)) {
                allowed.add(path);
            }
        }
        return allowed;
    }

private static boolean isUnmergedPair(String xy) {
        return "DD".equals(xy) || "AU".equals(xy) || "UD".equals(xy) || "UA".equals(xy)
                || "DU".equals(xy) || "AA".equals(xy) || "UU".equals(xy);
    }

private static boolean isMissingHeadError(String message) {
        if (message == null) {
            return false;
        }
        String lower = message.toLowerCase(Locale.ROOT);
        return lower.contains("could not resolve 'head'") || lower.contains("could not resolve \"head\"")
                || lower.contains("ambiguous argument 'head'");
    }

private static String[] addPathsCommand(List<String> paths) {
        List<String> command = new ArrayList<>(3 + paths.size());
        command.add("git");
        command.add("add");
        command.add("--");
        command.addAll(paths);
        return command.toArray(new String[0]);
    }

private static String[] rmCachedCommand(List<String> paths) {
        List<String> command = new ArrayList<>(6 + paths.size());
        command.add("git");
        command.add("rm");
        command.add("--cached");
        command.add("-r");
        command.add("--ignore-unmatch");
        command.add("--");
        command.addAll(paths);
        return command.toArray(new String[0]);
    }

public synchronized SyncResult rollback(Path directory, List<String> restorePaths,
                                           List<String> deletePaths) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory");
        }
        List<String> restore = existingRepoPaths(directory, restorePaths);
        List<String> deletes = existingRepoPaths(directory, deletePaths);
        if (restore.isEmpty() && deletes.isEmpty()) {
            return new SyncResult(false, "no valid paths");
        }
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "git_rollback_request restore={0} delete={1}",
                restore.size(), deletes.size());

        List<String> all = new ArrayList<>(restore);
        all.addAll(deletes);
        // 取消暂存对「本来就不在索引里」的路径会失败，这里只当提示，不阻断后续工作区回滚。
        SyncResult unstaged = base.runSyncCommand(directory, restoreStagedCommand(all));
        String unstageNote = unstaged.ok() ? "" : unstaged.message();

        String restoreError = "";
        if (!restore.isEmpty()) {
            SyncResult restored = base.runSyncCommand(directory, restoreWorktreeCommand(restore));
            if (!restored.ok()) {
                restoreError = restored.message();
            }
        }
        int deleted = 0;
        String deleteError = "";
        for (String relative : deletes) {
            try {
                // 取消暂存后它是未跟踪文件：删掉才算回到 HEAD。
                Path target = directory.resolve(relative).normalize();
                if (target.startsWith(directory.normalize()) && Files.deleteIfExists(target)) {
                    deleted++;
                }
            } catch (IOException | RuntimeException e) {
                deleteError = String.valueOf(e.getMessage());
            }
        }

        boolean ok = restoreError.isBlank() && deleteError.isBlank();
        String message = ok ? "" : (restoreError.isBlank() ? deleteError : restoreError);
        AppLog.info(LogChannel.GIT,
                "git_rollback_result ok={0} elapsedMs={1} restore={2} deleted={3} note={4} error={5}",
                ok, (System.nanoTime() - started) / 1_000_000, restore.size(), deleted,
                unstageNote, message);
        return new SyncResult(ok, message);
    }

public synchronized SyncResult deleteUntracked(Path directory, List<String> paths) {
        return rollback(directory, List.of(), paths);
    }

private static String[] restoreStagedCommand(List<String> paths) {
        return withPaths("restore", "--staged", paths);
    }

private static String[] restoreWorktreeCommand(List<String> paths) {
        return withPaths("restore", "--worktree", paths);
    }

private static String[] withPaths(String verb, String flag, List<String> paths) {
        List<String> command = new ArrayList<>(4 + paths.size());
        command.add("git");
        command.add(verb);
        command.add(flag);
        command.add("--");
        command.addAll(paths);
        return command.toArray(new String[0]);
    }

private static List<String> existingRepoPaths(Path directory, List<String> paths) {
        if (paths == null || paths.isEmpty()) {
            return List.of();
        }
        Path root = directory.toAbsolutePath().normalize();
        List<String> safe = new ArrayList<>(paths.size());
        for (String raw : paths) {
            if (raw == null || raw.isBlank() || raw.indexOf('\0') >= 0) {
                continue;
            }
            try {
                Path resolved = root.resolve(raw).normalize();
                if (!resolved.startsWith(root) || resolved.equals(root)) {
                    continue;
                }
                safe.add(root.relativize(resolved).toString().replace('\\', '/'));
            } catch (RuntimeException e) {
                // 非法路径（其它平台的盘符、超长路径等）直接跳过。
            }
        }
        return safe;
    }

public synchronized SyncResult push(Path directory) {
        // git push 的首个位置参数被当作仓库名，@\{upstream\} 不能直接当参数；
        // 先解析成 <remote>/<branch>（rev-parse 输出形如 origin/main）再显式推送。
        SyncResult upstream = base.sync(directory, "push", "git", "rev-parse", "--abbrev-ref",
            "--symbolic-full-name", "@{upstream}");
        if (!upstream.ok()) {
            return upstream;
        }
        String[] parts = upstream.message().strip().split("/", 2);
        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            return new SyncResult(false, "unexpected upstream: " + upstream.message().strip());
        }
        return base.sync(directory, "push", "git", "push", parts[0], parts[1]);
    }

}
