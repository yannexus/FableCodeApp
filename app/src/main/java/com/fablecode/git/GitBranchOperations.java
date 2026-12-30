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

/** GitBranchOperations：GitService 按职责拆出的操作集合。 */
final class GitBranchOperations {

  private final GitOperationsBase base;

  GitBranchOperations(GitOperationsBase base) {
    this.base = base;
  }

public synchronized SwitchResult switchBranch(Path directory, String branch,
                                                  String expectedBranch, boolean dirtyConfirmed) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "branch_switch_request from={0} to={1}", expectedBranch, branch);
        SwitchResult result = doSwitch(directory, branch, expectedBranch, dirtyConfirmed);
        AppLog.info(LogChannel.GIT, "branch_switch_result from={0} to={1} ok={2} elapsedMs={3} key={4} detail={5}",
                expectedBranch, branch, result.ok(), (System.nanoTime() - started) / 1_000_000,
                result.messageKey(), result.message());
        if (!result.ok()) {
            AppLog.warn(LogChannel.GIT, "branch_switch_blocked_or_failed key={0}", result.messageKey());
        }
        return result;
    }

private SwitchResult doSwitch(Path directory, String branch, String expectedBranch,
                                  boolean dirtyConfirmed) {
        if (directory == null || branch == null || branch.isBlank()
                || branch.startsWith("-") || branch.chars().anyMatch(Character::isWhitespace)
                || !this.base.reads().listBranches(directory).contains(branch)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_SWITCH_INVALID);
        }
        GitStatus status = base.reads().readStatus(directory);
        if (status.error() != null || !status.branch().equals(expectedBranch)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_SWITCH_CHANGED);
        }
        if (!status.clean() && !dirtyConfirmed) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_SWITCH_DIRTY);
        }
        // --no-guess 禁止隐式检出远程分支；不传 force/discard，保留 Git 的冲突保护。
        return runSwitch(directory, "switch", "--no-guess", "--", branch);
    }

public synchronized SwitchResult createBranch(Path directory, String name, String expectedBranch,
                                                  boolean dirtyConfirmed) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "branch_create_request from={0} to={1}", expectedBranch, name);
        SwitchResult result = doCreateBranch(directory, name, expectedBranch, dirtyConfirmed);
        AppLog.info(LogChannel.GIT,
                "branch_create_result from={0} to={1} ok={2} elapsedMs={3} key={4} detail={5}",
                expectedBranch, name, result.ok(), (System.nanoTime() - started) / 1_000_000,
                result.messageKey(), result.message());
        if (!result.ok()) {
            AppLog.warn(LogChannel.GIT, "branch_create_failed key={0}", result.messageKey());
        }
        return result;
    }

private SwitchResult doCreateBranch(Path directory, String name, String expectedBranch,
                                        boolean dirtyConfirmed) {
        String branch = name == null ? "" : name.trim();
        if (directory == null || !GitOperationsBase.isValidBranchName(branch)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_CREATE_INVALID);
        }
        if (this.base.reads().listBranches(directory).contains(branch)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_CREATE_EXISTS);
        }
        GitStatus status = base.reads().readStatus(directory);
        if (status.error() != null || !status.branch().equals(expectedBranch)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_SWITCH_CHANGED);
        }
        if (!status.clean() && !dirtyConfirmed) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_SWITCH_DIRTY);
        }
        // -c 直接建分支并切过去；不传 force/discard，冲突仍由 Git 拦下。
        return runSwitch(directory, "switch", "--no-guess", "-c", branch);
    }

public synchronized SwitchResult deleteBranch(Path directory, String name, String expectedBranch,
                                                 boolean force) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "branch_delete_request name={0} force={1} current={2}",
                name, force, expectedBranch);
        SwitchResult result = doDeleteBranch(directory, name, expectedBranch, force);
        AppLog.info(LogChannel.GIT, "branch_delete_result name={0} ok={1} elapsedMs={2} key={3} detail={4}",
                name, result.ok(), (System.nanoTime() - started) / 1_000_000, result.messageKey(),
                result.message());
        if (!result.ok()) {
            AppLog.warn(LogChannel.GIT, "branch_delete_failed name={0} key={1}", name,
                    result.messageKey());
        }
        return result;
    }

private SwitchResult doDeleteBranch(Path directory, String name, String expectedBranch,
                                        boolean force) {
        if (directory == null || name == null || !GitOperationsBase.isValidBranchName(name)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_BRANCH_DELETE_INVALID);
        }
        if (!this.base.reads().listBranches(directory).contains(name)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_BRANCH_DELETE_MISSING);
        }
        GitStatus status = base.reads().readStatus(directory);
        if (status.error() != null || !status.branch().equals(expectedBranch)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_SWITCH_CHANGED);
        }
        if (status.branch().equals(name)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_BRANCH_DELETE_CURRENT);
        }
        SwitchResult result = runGit(directory, I18nKeys.UI_GIT_BRANCH_DELETE_FAILED,
                I18nKeys.UI_GIT_SWITCH_TIMEOUT, GitOperationsBase.SWITCH_TIMEOUT_SECONDS, "branch",
                force ? "-D" : "-d", "--", name);
        // -d 的拒绝理由只有原文，把这一个可操作的分支单独译出来，界面才能升级成「强制删除」。
        if (!result.ok() && !force && result.message().contains("not fully merged")) {
            return new SwitchResult(false, result.message(), I18nKeys.UI_GIT_BRANCH_DELETE_UNMERGED);
        }
        return result;
    }

public synchronized SwitchResult deleteRemoteBranch(Path directory, String remoteRef) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "branch_delete_remote_request ref={0}", remoteRef);
        SwitchResult result = doDeleteRemoteBranch(directory, remoteRef);
        AppLog.info(LogChannel.GIT,
                "branch_delete_remote_result ref={0} ok={1} elapsedMs={2} key={3} detail={4}",
                remoteRef, result.ok(), (System.nanoTime() - started) / 1_000_000,
                result.messageKey(), result.message());
        if (!result.ok()) {
            AppLog.warn(LogChannel.GIT, "branch_delete_remote_failed ref={0} key={1}", remoteRef,
                    result.messageKey());
        }
        return result;
    }

private SwitchResult doDeleteRemoteBranch(Path directory, String remoteRef) {
        if (directory == null || remoteRef == null || remoteRef.isBlank()) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_BRANCH_DELETE_INVALID);
        }
        String ref = remoteRef.strip();
        if (!base.reads().listRemoteBranches(directory).contains(ref)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_BRANCH_DELETE_MISSING);
        }
        int slash = ref.indexOf('/');
        if (slash <= 0 || slash == ref.length() - 1) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_BRANCH_DELETE_INVALID);
        }
        String remote = ref.substring(0, slash);
        String branch = ref.substring(slash + 1);
        SyncResult pushed = base.runSyncCommand(directory, "git", "push", remote, "--delete", branch);
        return new SwitchResult(pushed.ok(), pushed.message(),
                pushed.ok() ? "" : I18nKeys.UI_GIT_DELETE_REMOTE_FAILED);
    }

public synchronized SyncResult pruneRemotes(Path directory) {
        long started = System.nanoTime();
        SyncResult result = directory != null && Files.isDirectory(directory)
                ? base.runSyncCommand(directory, "git", "fetch", "--prune")
                : new SyncResult(false, "not a directory");
        AppLog.info(LogChannel.GIT, "branch_prune_result ok={0} elapsedMs={1} message={2}",
                result.ok(), (System.nanoTime() - started) / 1_000_000, result.message());
        return result;
    }

public MergePreview previewMerge(Path directory, String target, String source) {
        if (directory == null || target == null || source == null
                || !GitOperationsBase.isValidBranchName(target) || !GitOperationsBase.isValidBranchName(source)) {
            return new MergePreview(true, List.of(), "invalid branch");
        }
        List<String> local = this.base.reads().listBranches(directory);
        if (!local.contains(target) || !local.contains(source)) {
            return new MergePreview(true, List.of(), "branch missing");
        }
        long started = System.nanoTime();
        MergePreview preview = doPreviewMerge(directory, target, source);
        AppLog.info(LogChannel.GIT,
                "branch_merge_preview target={0} source={1} supported={2} conflicts={3} elapsedMs={4}",
                target, source, preview.supported(), preview.conflicts().size(),
                (System.nanoTime() - started) / 1_000_000);
        return preview;
    }

private MergePreview doPreviewMerge(Path directory, String target, String source) {
        GitOperationsBase.GitRun run = base.runForExit(directory, GitOperationsBase.TIMEOUT_SECONDS, "git", "merge-tree", "--write-tree",
                "--name-only", target, source);
        if (run == null) {
            return new MergePreview(false, List.of(), "merge-tree failed");
        }
        if (run.exit() == 0) {
            return new MergePreview(true, List.of(), "");
        }
        if (run.exit() == 1) {
            List<String> conflicts = new ArrayList<>();
            String[] lines = run.output().split("\\R");
            // 第 0 行是结果树 OID；随后是 "Auto-merging <p>" / "CONFLICT (...): ..." 提示行，
            // 最后才是 --name-only 的冲突路径清单。提示行按前缀剔除，不猜位置。
            for (int index = 1; index < lines.length; index++) {
                String line = lines[index].strip();
                if (line.isEmpty() || line.startsWith("CONFLICT") || line.startsWith("Auto-merging")) {
                    continue;
                }
                conflicts.add(line);
            }
            conflicts.sort(String::compareTo);
            return new MergePreview(true, conflicts, "");
        }
        // 12.1 / 2.37 及更早没有 --write-tree：usage 打到 stderr 后以 129 退出。
        String output = run.output();
        boolean unsupported = run.exit() == 129 || output.contains("usage: git merge-tree")
                || output.contains("unknown option") || output.contains("error: unknown");
        return new MergePreview(!unsupported, List.of(), output.strip());
    }

public synchronized SwitchResult renameBranch(Path directory, String from, String to,
                                                 String expectedBranch) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "branch_rename_request from={0} to={1} current={2}", from, to,
                expectedBranch);
        SwitchResult result = doRenameBranch(directory, from, to, expectedBranch);
        AppLog.info(LogChannel.GIT,
                "branch_rename_result from={0} to={1} ok={2} elapsedMs={3} key={4} detail={5}",
                from, to, result.ok(), (System.nanoTime() - started) / 1_000_000,
                result.messageKey(), result.message());
        if (!result.ok()) {
            AppLog.warn(LogChannel.GIT, "branch_rename_failed from={0} to={1} key={2}", from, to,
                    result.messageKey());
        }
        return result;
    }

private SwitchResult doRenameBranch(Path directory, String from, String to,
                                        String expectedBranch) {
        String source = from == null ? "" : from.trim();
        String target = to == null ? "" : to.trim();
        if (directory == null || !GitOperationsBase.isValidBranchName(source) || !GitOperationsBase.isValidBranchName(target)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_RENAME_INVALID);
        }
        if (source.equals(target)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_RENAME_SAME);
        }
        List<String> local = this.base.reads().listBranches(directory);
        if (!local.contains(source)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_RENAME_MISSING);
        }
        if (local.contains(target)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_RENAME_EXISTS);
        }
        GitStatus status = base.reads().readStatus(directory);
        if (status.error() != null || !status.branch().equals(expectedBranch)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_SWITCH_CHANGED);
        }
        // 名字已按 isValidBranchName 严格校验（不含空白、不以 - 开头），不需要 -- 分隔。
        return runGit(directory, I18nKeys.UI_GIT_RENAME_FAILED, I18nKeys.UI_GIT_SWITCH_TIMEOUT,
                GitOperationsBase.SWITCH_TIMEOUT_SECONDS, "branch", "-m", source, target);
    }

public synchronized SwitchResult checkoutRemote(Path directory, String remoteRef,
                                                    String expectedBranch, boolean dirtyConfirmed) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "remote_checkout_request ref={0} from={1}", remoteRef,
                expectedBranch);
        SwitchResult result = doCheckoutRemote(directory, remoteRef, expectedBranch, dirtyConfirmed);
        AppLog.info(LogChannel.GIT,
                "remote_checkout_result ref={0} ok={1} elapsedMs={2} key={3} detail={4}",
                remoteRef, result.ok(), (System.nanoTime() - started) / 1_000_000,
                result.messageKey(), result.message());
        if (!result.ok()) {
            AppLog.warn(LogChannel.GIT, "remote_checkout_failed ref={0} key={1}", remoteRef,
                    result.messageKey());
        }
        return result;
    }

private SwitchResult doCheckoutRemote(Path directory, String remoteRef, String expectedBranch,
                                          boolean dirtyConfirmed) {
        if (directory == null || remoteRef == null || remoteRef.isBlank()) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_SWITCH_INVALID);
        }
        String ref = remoteRef.strip();
        if (!base.reads().listRemoteBranches(directory).contains(ref)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_SWITCH_INVALID);
        }
        int slash = ref.indexOf('/');
        String local = slash < 0 ? "" : ref.substring(slash + 1);
        if (!GitOperationsBase.isValidBranchName(local)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_SWITCH_INVALID);
        }
        GitStatus status = base.reads().readStatus(directory);
        if (status.error() != null || !status.branch().equals(expectedBranch)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_SWITCH_CHANGED);
        }
        if (!status.clean() && !dirtyConfirmed) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_SWITCH_DIRTY);
        }
        if (this.base.reads().listBranches(directory).contains(local)) {
            // 同名本地分支已存在：按普通切换处理，不覆盖本地提交。
            SwitchResult switched = runSwitch(directory, "switch", "--no-guess", "--", local);
            if (!switched.ok() || base.remotes().hasUpstream(directory)) {
                return switched;
            }
            // 本地分支没有上游（例如命令行 push 没带 -u）：既然用户明确点了这条远程分支，
            // 就顺手把 upstream 补上，否则 fetch 后看不出落后、pull 也会报没有跟踪信息。
            String remote = ref.substring(0, slash);
            SyncResult linked = base.remotes().setUpstream(directory, remote, local);
            if (!linked.ok()) {
                AppLog.warn(LogChannel.GIT, "remote_checkout_upstream_failed ref={0} key={1}",
                        ref, linked.messageKey());
                return switched;
            }
            String message = switched.message().isBlank() ? linked.message()
                    : switched.message() + "\n" + linked.message();
            return new SwitchResult(true, message, switched.messageKey());
        }
        return runSwitch(directory, "switch", "--no-guess", "--track", "-c", local, ref);
    }

public synchronized SwitchResult mergeInto(Path directory, String source, String target,
                                              boolean dirtyConfirmed) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "branch_merge_request source={0} target={1}", source, target);
        SwitchResult result = doMergeInto(directory, source, target, dirtyConfirmed);
        AppLog.info(LogChannel.GIT,
                "branch_merge_result source={0} target={1} ok={2} elapsedMs={3} key={4} detail={5}",
                source, target, result.ok(), (System.nanoTime() - started) / 1_000_000,
                result.messageKey(), result.message());
        if (!result.ok()) {
            AppLog.warn(LogChannel.GIT, "branch_merge_failed source={0} target={1} key={2}", source,
                    target, result.messageKey());
        }
        return result;
    }

private SwitchResult doMergeInto(Path directory, String source, String target,
                                     boolean dirtyConfirmed) {
        if (directory == null || source == null || target == null
                || !GitOperationsBase.isValidBranchName(source) || !GitOperationsBase.isValidBranchName(target)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_MERGE_INVALID);
        }
        if (source.equals(target)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_MERGE_SAME);
        }
        List<String> local = this.base.reads().listBranches(directory);
        if (!local.contains(source) || !local.contains(target)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_MERGE_INVALID);
        }
        GitStatus status = base.reads().readStatus(directory);
        if (status.error() != null || !status.branch().equals(source)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_SWITCH_CHANGED);
        }
        if (!status.clean() && !dirtyConfirmed) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_SWITCH_DIRTY);
        }
        if (readMergeState(directory).merging()) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_MERGE_FAILED);
        }
        String sourceCommit = resolveCommit(directory, source);
        String targetCommit = resolveCommit(directory, target);
        if (sourceCommit.isBlank() || targetCommit.isBlank()) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_MERGE_FAILED);
        }
        MergeContext context = new MergeContext(source, target, sourceCommit, targetCommit);
        recordMergeContext(directory, context);
        // 在源分支上原地反向合并目标分支：HEAD/MERGE_HEAD 让 ours=源分支、theirs=目标分支，
        // 解决冲突期间用户看到的分支始终不变。
        SyncResult staged = base.runSyncCommand(directory, "git", "merge", "--no-ff", "--no-commit",
                "--", target);
        MergeState mergeState = readMergeState(directory);
        if (staged.ok()) {
            SwitchResult completed = completeReversedMerge(directory, context,
                    mergeState.merging());
            if (completed.ok()) {
                return new SwitchResult(true, staged.message(), "");
            }
            return new SwitchResult(false, completed.message(), I18nKeys.UI_GIT_MERGE_FAILED);
        }
        if (mergeState.merging()) {
            return new SwitchResult(false, staged.message(), I18nKeys.UI_GIT_MERGE_CONFLICT);
        }
        // 合并未真正开始（例如脏工作区覆盖、无关历史）：清掉记录，仓库保持原状。
        clearMergeSource(directory);
        return new SwitchResult(false, staged.message(), I18nKeys.UI_GIT_MERGE_FAILED);
    }

private SwitchResult completeReversedMerge(Path directory, MergeContext context,
                                               boolean mergeInProgress) {
        GitStatus status = base.reads().readStatus(directory);
        if (status.error() != null || !status.branch().equals(context.source())) {
            return new SwitchResult(false, "current branch changed during merge",
                    I18nKeys.UI_GIT_MERGE_FAILED);
        }
        if (!context.sourceCommit().equals(resolveCommit(directory, context.source()))
                || !context.targetCommit().equals(resolveCommit(directory, context.target()))) {
            return new SwitchResult(false, "branch moved during merge",
                    I18nKeys.UI_GIT_MERGE_FAILED);
        }
        String tree;
        if (mergeInProgress) {
            SyncResult written = base.runSyncCommand(directory, "git", "write-tree");
            if (!written.ok() || written.message().isBlank()) {
                return new SwitchResult(false, written.message(), I18nKeys.UI_GIT_MERGE_FAILED);
            }
            tree = GitOperationsBase.lastLine(written.message());
        } else {
            SyncResult sourceTree = base.runSyncCommand(directory, "git", "rev-parse", "--verify",
                    context.sourceCommit() + "^{tree}");
            if (!sourceTree.ok() || sourceTree.message().isBlank()) {
                return new SwitchResult(false, sourceTree.message(),
                        I18nKeys.UI_GIT_MERGE_FAILED);
            }
            tree = GitOperationsBase.lastLine(sourceTree.message());
        }
        String mergeMessage = "Merge branch '" + context.source() + "'";
        SyncResult commit = base.runSyncCommand(directory, "git", "commit-tree", tree,
                "-p", context.targetCommit(), "-p", context.sourceCommit(), "-m", mergeMessage);
        String newCommit = commit.ok() ? GitOperationsBase.lastLine(commit.message()) : "";
        if (newCommit.isBlank()) {
            return new SwitchResult(false, commit.message(), I18nKeys.UI_GIT_MERGE_FAILED);
        }
        if (mergeInProgress) {
            // 先撤销源分支上的临时合并态，恢复源分支工作区；目标分支此时尚未移动。
            SyncResult aborted = base.runSyncCommand(directory, "git", "merge", "--abort");
            if (!aborted.ok()) {
                return new SwitchResult(false, aborted.message(), I18nKeys.UI_GIT_MERGE_FAILED);
            }
        }
        SyncResult updated = base.runSyncCommand(directory, "git", "update-ref",
                "refs/heads/" + context.target(), newCommit, context.targetCommit());
        if (!updated.ok()) {
            clearMergeSource(directory);
            return new SwitchResult(false, updated.message(), I18nKeys.UI_GIT_MERGE_FAILED);
        }
        clearMergeSource(directory);
        return new SwitchResult(true, "", "");
    }

private String resolveCommit(Path directory, String branch) {
        SyncResult result = base.runSyncCommand(directory, "git", "rev-parse", "--verify", "--quiet",
                "refs/heads/" + branch + "^{commit}");
        return result.ok() ? GitOperationsBase.lastLine(result.message()) : "";
    }
private record MergeContext(String source, String target, String sourceCommit,
                                String targetCommit) {
        /** 是否为新版原地反向合并记录（目标分支非空）。 */
        boolean reversed() {
            return target != null && !target.isBlank();
        }
    }

private void recordMergeContext(Path directory, MergeContext context) {
        Path file = mergeSourceFile(directory);
        if (file == null || context == null) {
            return;
        }
        String payload = "v2\n" + context.source() + "\n" + context.target() + "\n"
                + context.sourceCommit() + "\n" + context.targetCommit() + "\n";
        try {
            Files.writeString(file, payload, StandardCharsets.UTF_8);
        } catch (IOException e) {
            AppLog.warn(LogChannel.GIT, "merge_context_record_failed detail={0}",
                    String.valueOf(e.getMessage()));
        }
    }

private MergeContext readMergeContext(Path directory) {
        Path file = mergeSourceFile(directory);
        if (file == null || !Files.exists(file)) {
            return null;
        }
        try {
            String raw = Files.readString(file, StandardCharsets.UTF_8);
            String[] lines = raw.split("\\R", -1);
            if (lines.length >= 5 && "v2".equals(lines[0].strip())) {
                String source = lines[1].strip();
                String target = lines[2].strip();
                String sourceCommit = lines[3].strip();
                String targetCommit = lines[4].strip();
                if (GitOperationsBase.isValidBranchName(source) && GitOperationsBase.isValidBranchName(target)
                        && !sourceCommit.isBlank() && !targetCommit.isBlank()) {
                    return new MergeContext(source, target, sourceCommit, targetCommit);
                }
                return null;
            }
            String legacy = raw.strip();
            return GitOperationsBase.isValidBranchName(legacy) ? new MergeContext(legacy, "", "", "") : null;
        } catch (IOException e) {
            return null;
        }
    }

private void clearMergeSource(Path directory) {
        Path file = mergeSourceFile(directory);
        if (file == null) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException e) {
            AppLog.warn(LogChannel.GIT, "merge_source_clear_failed detail={0}",
                    String.valueOf(e.getMessage()));
        }
    }

private Path mergeSourceFile(Path directory) {
        if (directory == null) {
            return null;
        }
        GitOperationsBase.CommandResult result = this.base.readCommand(directory, GitOperationsBase.TIMEOUT_SECONDS, "git", "rev-parse",
                "--absolute-git-dir");
        if (result.error() == null && !result.output().isBlank()) {
            return Path.of(result.output().strip()).resolve("FABLECODE_MERGE_SOURCE");
        }
        return directory.resolve(".git").resolve("FABLECODE_MERGE_SOURCE");
    }

private void restoreLegacyMergeSource(Path directory, String source) {
        String preferred = source == null ? "" : source;
        if (preferred.isBlank()) {
            MergeContext context = readMergeContext(directory);
            if (context != null && !context.reversed()) {
                preferred = context.source();
            }
        }
        clearMergeSource(directory);
        if (preferred.isBlank()) {
            return;
        }
        GitStatus status = base.reads().readStatus(directory);
        if (status.error() == null && preferred.equals(status.branch())) {
            return;
        }
        if (!this.base.reads().listBranches(directory).contains(preferred)) {
            return;
        }
        SwitchResult back = runSwitch(directory, "switch", "--no-guess", "--", preferred);
        if (!back.ok()) {
            AppLog.warn(LogChannel.GIT, "merge_restore_branch_failed branch={0} detail={1}",
                    preferred, back.message());
        }
    }

public synchronized SwitchResult acceptMergeSide(Path directory, List<String> paths,
                                                     boolean keepOurs) {
        String failKey = keepOurs ? I18nKeys.UI_GIT_ACCEPT_OURS_FAILED
                : I18nKeys.UI_GIT_ACCEPT_THEIRS_FAILED;
        if (directory == null || paths == null || paths.isEmpty()) {
            return GitOperationsBase.failure(failKey);
        }
        List<String> conflicts = readMergeState(directory).conflicts();
        List<String> accepted = new ArrayList<>();
        for (String path : paths) {
            if (path != null && conflicts.contains(path.replace('\\', '/'))) {
                accepted.add(path.replace('\\', '/'));
            }
        }
        if (accepted.isEmpty()) {
            return GitOperationsBase.failure(failKey);
        }
        long started = System.nanoTime();
        String[] command = new String[accepted.size() + 3];
        command[0] = "checkout";
        command[1] = keepOurs ? "--ours" : "--theirs";
        command[2] = "--";
        for (int i = 0; i < accepted.size(); i++) {
            command[i + 3] = accepted.get(i);
        }
        SwitchResult picked = runGit(directory, failKey, I18nKeys.UI_GIT_SWITCH_TIMEOUT,
                GitOperationsBase.SWITCH_TIMEOUT_SECONDS, command);
        SwitchResult result = picked;
        if (picked.ok()) {
            String[] add = new String[accepted.size() + 2];
            add[0] = "add";
            add[1] = "--";
            for (int i = 0; i < accepted.size(); i++) {
                add[i + 2] = accepted.get(i);
            }
            result = runGit(directory, failKey, I18nKeys.UI_GIT_SWITCH_TIMEOUT,
                    GitOperationsBase.SWITCH_TIMEOUT_SECONDS, add);
        }
        AppLog.info(LogChannel.GIT, "branch_merge_accept_side side={0} files={1} ok={2} elapsedMs={3}",
                keepOurs ? "ours" : "theirs", accepted.size(), result.ok(),
                (System.nanoTime() - started) / 1_000_000);
        return result;
    }

private SwitchResult runSwitch(Path directory, String... args) {
        return runGit(directory, I18nKeys.UI_GIT_SWITCH_FAILED, I18nKeys.UI_GIT_SWITCH_TIMEOUT,
                GitOperationsBase.SWITCH_TIMEOUT_SECONDS, args);
    }

SwitchResult runGit(Path directory, String failKey, String timeoutKey,
                                long timeoutSeconds, String... args) {
        List<String> command = new ArrayList<>(args.length + 1);
        command.add(base.gitExecutable());
        command.addAll(List.of(args));
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(directory.toFile());
        builder.redirectErrorStream(true);
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            return new SwitchResult(false, String.valueOf(e.getMessage()), failKey);
        }
        // 边运行边排空管道，避免大量文件警告填满 stdout 后 waitFor 卡住。
        StringBuffer output = new StringBuffer();
        Thread reader = Thread.ofVirtual().start(() -> {
            try (var stream = process.inputReader(StandardCharsets.UTF_8)) {
                char[] buffer = new char[2048];
                int count;
                while ((count = stream.read(buffer)) != -1) {
                    int remaining = Math.max(0, 16_384 - output.length());
                    output.append(buffer, 0, Math.min(count, remaining));
                }
            } catch (IOException ignored) {
                // 超时或取消时进程销毁会关闭流；结果由调用线程报告。
            }
        });
        try {
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                reader.join(1000);
                return GitOperationsBase.failure(timeoutKey);
            }
            reader.join(1000);
            return new SwitchResult(process.exitValue() == 0, output.toString().strip(),
                    process.exitValue() == 0 ? "" : failKey);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return GitOperationsBase.failure(failKey);
        }
    }

public MergeState readMergeState(Path directory) {
        if (directory == null) {
            return MergeState.none();
        }
        MergeState.Operation operation = MergeState.Operation.NONE;
        // Rebase 没有可 rev-parse 的固定 marker，改用 git 自己的 rebase 状态目录判断。
        if (base.hasGitPath(directory, "rebase-merge") || base.hasGitPath(directory, "rebase-apply")) {
            operation = MergeState.Operation.REBASE;
        }
        for (var entry : List.of(
                Map.entry("MERGE_HEAD", MergeState.Operation.MERGE),
                Map.entry("REVERT_HEAD", MergeState.Operation.REVERT),
                Map.entry("CHERRY_PICK_HEAD", MergeState.Operation.CHERRY_PICK))) {
            if (operation != MergeState.Operation.NONE) {
                break;
            }
            GitOperationsBase.GitRun marker = base.runForExit(directory, GitOperationsBase.TIMEOUT_SECONDS, "git", "rev-parse", "-q",
                    "--verify", entry.getKey());
            if (marker != null && marker.exit() == 0) {
                operation = entry.getValue();
                break;
            }
        }
        if (operation == MergeState.Operation.NONE) {
            return MergeState.none();
        }
        GitOperationsBase.CommandResult unmerged = this.base.readCommand(directory, "git", "-c", "core.quotePath=false",
                "diff", "--name-only", "--diff-filter=U");
        if (unmerged.error() != null) {
            return new MergeState(true, List.of(), unmerged.error(), operation);
        }
        List<String> conflicts = new ArrayList<>();
        for (String line : unmerged.output().split("\\R")) {
            String path = com.fablecode.git.GitPaths.parse(line.strip());
            if (!path.isBlank()) {
                conflicts.add(path);
            }
        }
        conflicts.sort(String::compareTo);
        return new MergeState(true, conflicts, "", operation);
    }

public synchronized SwitchResult abortMerge(Path directory) {
        long started = System.nanoTime();
        MergeState state = readMergeState(directory);
        if (state.operation() == MergeState.Operation.REVERT) {
            SyncResult result = base.runSyncCommand(directory, "git", "revert", "--abort");
            AppLog.info(LogChannel.GIT, "revert_abort ok={0} elapsedMs={1}",
                    result.ok(), (System.nanoTime() - started) / 1_000_000);
            return new SwitchResult(result.ok(), result.message(),
                    result.ok() ? "" : I18nKeys.UI_GIT_ABORT_MERGE_FAILED);
        }
        if (state.operation() == MergeState.Operation.CHERRY_PICK) {
            SyncResult result = base.runSyncCommand(directory, "git", "cherry-pick", "--abort");
            AppLog.info(LogChannel.GIT, "cherry_pick_abort ok={0} elapsedMs={1}",
                    result.ok(), (System.nanoTime() - started) / 1_000_000);
            return new SwitchResult(result.ok(), result.message(),
                    result.ok() ? "" : I18nKeys.UI_GIT_ABORT_MERGE_FAILED);
        }
        if (state.operation() == MergeState.Operation.REBASE) {
            SyncResult result = base.runSyncCommand(directory, "git", "rebase", "--abort");
            AppLog.info(LogChannel.GIT, "rebase_abort ok={0} elapsedMs={1}",
                    result.ok(), (System.nanoTime() - started) / 1_000_000);
            return new SwitchResult(result.ok(), result.message(),
                    result.ok() ? "" : I18nKeys.UI_GIT_ABORT_MERGE_FAILED);
        }
        SwitchResult result = runGit(directory, I18nKeys.UI_GIT_ABORT_MERGE_FAILED,
                I18nKeys.UI_GIT_SWITCH_TIMEOUT, GitOperationsBase.SWITCH_TIMEOUT_SECONDS, "merge", "--abort");
        if (result.ok()) {
            MergeContext context = readMergeContext(directory);
            if (context != null && context.reversed()) {
                // 新版原地反向合并：冲突就在源分支上，abort 后仍在源分支，只需清记录。
                clearMergeSource(directory);
            } else {
                restoreLegacyMergeSource(directory, context == null ? "" : context.source());
            }
        }
        AppLog.info(LogChannel.GIT, "branch_merge_abort ok={0} elapsedMs={1} key={2}",
                result.ok(), (System.nanoTime() - started) / 1_000_000, result.messageKey());
        return result;
    }

public synchronized SwitchResult markMergeResolved(Path directory, List<String> paths) {
        if (directory == null || paths == null || paths.isEmpty()) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_RESOLVE_MERGE_FAILED);
        }
        List<String> conflicts = readMergeState(directory).conflicts();
        List<String> accepted = new ArrayList<>();
        for (String path : paths) {
            if (path != null && conflicts.contains(path.replace('\\', '/'))) {
                accepted.add(path.replace('\\', '/'));
            }
        }
        if (accepted.isEmpty()) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_RESOLVE_MERGE_FAILED);
        }
        List<String> command = new ArrayList<>();
        command.add("add");
        command.add("--");
        command.addAll(accepted);
        long started = System.nanoTime();
        SwitchResult result = runGit(directory, I18nKeys.UI_GIT_RESOLVE_MERGE_FAILED,
                I18nKeys.UI_GIT_SWITCH_TIMEOUT, GitOperationsBase.SWITCH_TIMEOUT_SECONDS, command.toArray(String[]::new));
        AppLog.info(LogChannel.GIT, "branch_merge_resolve files={0} ok={1} elapsedMs={2}",
                accepted.size(), result.ok(), (System.nanoTime() - started) / 1_000_000);
        return result;
    }

public synchronized SwitchResult continueMerge(Path directory) {
        MergeState state = readMergeState(directory);
        if (!state.merging()) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_CONTINUE_MERGE_FAILED);
        }
        if (!state.conflicts().isEmpty()) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_CONTINUE_MERGE_UNMERGED);
        }
        long started = System.nanoTime();
        MergeContext context = readMergeContext(directory);
        SwitchResult result;
        if (context != null && context.reversed()) {
            // 反向合并：结果提交到目标分支，源分支工作区恢复原样（全程不切分支）。
            result = completeReversedMerge(directory, context, true);
            if (!result.ok()) {
                result = new SwitchResult(false, result.message(),
                        I18nKeys.UI_GIT_CONTINUE_MERGE_FAILED);
            }
        } else {
            result = runGit(directory, I18nKeys.UI_GIT_CONTINUE_MERGE_FAILED,
                    I18nKeys.UI_GIT_SWITCH_TIMEOUT, GitOperationsBase.SYNC_TIMEOUT_SECONDS, "commit", "--no-edit");
            if (result.ok()) {
                restoreLegacyMergeSource(directory, context == null ? "" : context.source());
            }
        }
        AppLog.info(LogChannel.GIT, "branch_merge_continue ok={0} elapsedMs={1} key={2}",
                result.ok(), (System.nanoTime() - started) / 1_000_000, result.messageKey());
        return result;
    }

public synchronized SyncResult revertCommit(Path directory, String commit) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_REVERT_FAILED);
        }
        if (readMergeState(directory).inProgress()) {
            return new SyncResult(false, "operation in progress",
                    I18nKeys.UI_GIT_OPERATION_IN_PROGRESS);
        }
        String hash = base.resolveCommitHash(directory, commit);
        if (hash.isBlank()) {
            return new SyncResult(false, "invalid commit", I18nKeys.UI_GIT_REVERT_INVALID);
        }
        GitStatus status = base.reads().readStatus(directory);
        if (status.error() == null && !status.clean()) {
            return new SyncResult(false, "working tree not clean",
                    I18nKeys.UI_GIT_OPERATION_DIRTY);
        }
        SyncResult result = base.runSyncCommand(directory, "git", "revert", "--no-edit", hash);
        if (result.ok()) {
            AppLog.info(LogChannel.GIT, "revert_commit hash={0} ok=true", hash);
            return new SyncResult(true, "");
        }
        MergeState state = readMergeState(directory);
        String key = state.operation() == MergeState.Operation.REVERT
                ? I18nKeys.UI_GIT_REVERT_CONFLICT : I18nKeys.UI_GIT_REVERT_FAILED;
        AppLog.warn(LogChannel.GIT, "revert_commit hash={0} ok=false key={1}", hash, key);
        return new SyncResult(false, result.message(), key);
    }

public synchronized SyncResult cherryPick(Path directory, List<String> commits) {
        if (directory == null || !Files.isDirectory(directory)
                || commits == null || commits.isEmpty()) {
            return new SyncResult(false, "invalid request", I18nKeys.UI_GIT_CHERRY_PICK_INVALID);
        }
        if (readMergeState(directory).inProgress()) {
            return new SyncResult(false, "operation in progress",
                    I18nKeys.UI_GIT_OPERATION_IN_PROGRESS);
        }
        List<String> hashes = new ArrayList<>();
        for (String commit : commits) {
            String hash = base.resolveCommitHash(directory, commit);
            if (hash.isBlank()) {
                return new SyncResult(false, "invalid commit",
                        I18nKeys.UI_GIT_CHERRY_PICK_INVALID);
            }
            hashes.add(hash);
        }
        GitStatus status = base.reads().readStatus(directory);
        if (status.error() == null && !status.clean()) {
            return new SyncResult(false, "working tree not clean",
                    I18nKeys.UI_GIT_OPERATION_DIRTY);
        }
        List<String> command = new ArrayList<>();
        command.add("git");
        command.add("cherry-pick");
        command.addAll(hashes);
        SyncResult result = base.runSyncCommand(directory, command.toArray(String[]::new));
        if (result.ok()) {
            AppLog.info(LogChannel.GIT, "cherry_pick count={0} ok=true", hashes.size());
            return new SyncResult(true, "");
        }
        MergeState state = readMergeState(directory);
        String key = state.operation() == MergeState.Operation.CHERRY_PICK
                ? I18nKeys.UI_GIT_CHERRY_PICK_CONFLICT : I18nKeys.UI_GIT_CHERRY_PICK_FAILED;
        AppLog.warn(LogChannel.GIT, "cherry_pick count={0} ok=false key={1}", hashes.size(), key);
        return new SyncResult(false, result.message(), key);
    }

public synchronized SyncResult resetTo(Path directory, String commit, String mode) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_RESET_FAILED);
        }
        String normalized = mode == null ? "" : mode.strip().toLowerCase(Locale.ROOT);
        if (!List.of("soft", "mixed", "hard").contains(normalized)) {
            return new SyncResult(false, "invalid reset mode", I18nKeys.UI_GIT_RESET_INVALID_MODE);
        }
        if (readMergeState(directory).inProgress()) {
            return new SyncResult(false, "operation in progress",
                    I18nKeys.UI_GIT_OPERATION_IN_PROGRESS);
        }
        String hash = base.resolveCommitHash(directory, commit);
        if (hash.isBlank()) {
            return new SyncResult(false, "invalid commit", I18nKeys.UI_GIT_RESET_INVALID);
        }
        SyncResult result = base.runSyncCommand(directory, "git", "reset", "--" + normalized, hash);
        if (result.ok()) {
            AppLog.info(LogChannel.GIT, "reset_to hash={0} mode={1} ok=true", hash, normalized);
            return new SyncResult(true, "");
        }
        AppLog.warn(LogChannel.GIT, "reset_to hash={0} mode={1} ok=false", hash, normalized);
        return new SyncResult(false, result.message(), I18nKeys.UI_GIT_RESET_FAILED);
    }

public synchronized SyncResult continueOperation(Path directory) {
        MergeState state = readMergeState(directory);
        if (!state.inProgress()) {
            return new SyncResult(false, "no operation in progress",
                    I18nKeys.UI_GIT_CONTINUE_OPERATION_FAILED);
        }
        if (!state.conflicts().isEmpty()) {
            return new SyncResult(false, "unresolved conflicts",
                    I18nKeys.UI_GIT_CONTINUE_OPERATION_UNMERGED);
        }
        if (state.operation() == MergeState.Operation.MERGE) {
            SwitchResult merged = continueMerge(directory);
            return new SyncResult(merged.ok(), merged.message(), merged.messageKey());
        }
        String command = switch (state.operation()) {
            case REVERT -> "revert";
            case CHERRY_PICK -> "cherry-pick";
            case REBASE -> "rebase";
            default -> "";
        };
        if (command.isEmpty()) {
            return new SyncResult(false, "unsupported operation",
                    I18nKeys.UI_GIT_CONTINUE_OPERATION_FAILED);
        }
        SyncResult result = base.runSyncCommand(directory, "git", "-c", "core.editor=true",
                command, "--continue");
        if (result.ok()) {
            AppLog.info(LogChannel.GIT, "operation_continue op={0} ok=true", state.operation());
            return new SyncResult(true, "");
        }
        MergeState after = readMergeState(directory);
        String key = I18nKeys.UI_GIT_CONTINUE_OPERATION_FAILED;
        if (after.operation() != MergeState.Operation.NONE && !after.conflicts().isEmpty()) {
            key = switch (after.operation()) {
                case REVERT -> I18nKeys.UI_GIT_REVERT_CONFLICT;
                case CHERRY_PICK -> I18nKeys.UI_GIT_CHERRY_PICK_CONFLICT;
                case REBASE -> I18nKeys.UI_GIT_REBASE_CONFLICT;
                default -> I18nKeys.UI_GIT_CONTINUE_OPERATION_FAILED;
            };
        }
        return new SyncResult(false, result.message(), key);
    }

public synchronized SyncResult skipOperation(Path directory) {
        MergeState state = readMergeState(directory);
        MergeState.Operation operation = state.operation();
        if (operation != MergeState.Operation.CHERRY_PICK
                && operation != MergeState.Operation.REBASE) {
            return new SyncResult(false, "cannot skip current operation",
                    I18nKeys.UI_GIT_SKIP_OPERATION_UNSUPPORTED);
        }
        if (!state.conflicts().isEmpty()) {
            return new SyncResult(false, "unresolved conflicts",
                    I18nKeys.UI_GIT_SKIP_OPERATION_UNMERGED);
        }
        String command = operation == MergeState.Operation.REBASE ? "rebase" : "cherry-pick";
        SyncResult result = base.runSyncCommand(directory, "git", command, "--skip");
        if (result.ok()) {
            AppLog.info(LogChannel.GIT, "operation_skip op={0} ok=true", operation);
            return new SyncResult(true, "");
        }
        AppLog.warn(LogChannel.GIT, "operation_skip op={0} ok=false", operation);
        return new SyncResult(false, result.message(), I18nKeys.UI_GIT_SKIP_OPERATION_FAILED);
    }

public synchronized SyncResult rebase(Path directory, String target) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_REBASE_FAILED);
        }
        if (readMergeState(directory).inProgress()) {
            return new SyncResult(false, "operation in progress",
                    I18nKeys.UI_GIT_OPERATION_IN_PROGRESS);
        }
        String current = base.currentBranchName(directory);
        if (current == null || current.isBlank()) {
            return new SyncResult(false, "detached HEAD", I18nKeys.UI_GIT_REBASE_NOT_BRANCH);
        }
        String resolved = resolveRebaseTarget(directory, target);
        if (resolved.isBlank()) {
            return new SyncResult(false, "invalid rebase target", I18nKeys.UI_GIT_REBASE_INVALID);
        }
        GitStatus status = base.reads().readStatus(directory);
        if (status.error() == null && !status.clean()) {
            return new SyncResult(false, "working tree not clean",
                    I18nKeys.UI_GIT_OPERATION_DIRTY);
        }
        SyncResult result = base.runSyncCommand(directory, "git", "-c", "core.editor=true",
                "rebase", resolved);
        if (result.ok()) {
            AppLog.info(LogChannel.GIT, "rebase branch={0} target={1} ok=true", current, resolved);
            return new SyncResult(true, "");
        }
        MergeState state = readMergeState(directory);
        String key = state.operation() == MergeState.Operation.REBASE
                ? I18nKeys.UI_GIT_REBASE_CONFLICT : I18nKeys.UI_GIT_REBASE_FAILED;
        AppLog.warn(LogChannel.GIT, "rebase branch={0} target={1} ok=false key={2}",
                current, resolved, key);
        return new SyncResult(false, result.message(), key);
    }

private String resolveRebaseTarget(Path directory, String target) {
        String candidate = target == null ? "" : target.strip();
        String hash = base.resolveCommitHash(directory, candidate);
        if (!hash.isBlank()) {
            return hash;
        }
        if (GitOperationsBase.isValidBranchName(candidate) && this.base.reads().listBranches(directory).contains(candidate)) {
            return candidate;
        }
        return "";
    }

public GitBranchCompare compareBranches(Path directory, String base, String target) {
        if (directory == null || !Files.isDirectory(directory)
                || base == null || target == null
                || !GitOperationsBase.isValidRef(base) || !GitOperationsBase.isValidRef(target)) {
            return GitBranchCompare.failed("invalid ref");
        }
        if (!resolvesToCommit(directory, base) || !resolvesToCommit(directory, target)) {
            return GitBranchCompare.failed("unknown ref");
        }
        GitOperationsBase.CommandResult counts = this.base.readCommand(directory, "git", "rev-list", "--left-right",
                "--count", base + "..." + target);
        if (counts.error() != null) {
            return GitBranchCompare.failed(counts.error());
        }
        String[] parts = counts.output().strip().split("\\s+");
        if (parts.length < 2) {
            return GitBranchCompare.failed("unexpected rev-list output");
        }
        int ahead;
        int behind;
        try {
            ahead = Integer.parseInt(parts[0]);
            behind = Integer.parseInt(parts[1]);
        } catch (NumberFormatException e) {
            return GitBranchCompare.failed("unexpected rev-list output");
        }
        GitOperationsBase.CommandResult log = this.base.readCommand(directory, "git", "-c", "core.quotePath=false",
                "log", "--left-right", "--format=%m%x1f%H%x1f%h%x1f%P%x1f%an%x1f%at%x1f%s",
                base + "..." + target);
        List<GitHistory.Commit> aheadCommits = new ArrayList<>();
        List<GitHistory.Commit> behindCommits = new ArrayList<>();
        if (log.error() == null) {
            for (String line : log.output().split("\\R")) {
                if (line.isBlank()) {
                    continue;
                }
                String[] fields = line.split("\u001f", -1);
                if (fields.length < 7) {
                    continue;
                }
                String side = fields[0].strip();
                List<String> parents = fields[3].isBlank()
                        ? List.of() : List.of(fields[3].strip().split("\\s+"));
                long time = 0;
                try {
                    time = Long.parseLong(fields[5].strip());
                } catch (NumberFormatException ignored) {
                    // 时间解析失败时保留 0，不影响列表展示。
                }
                GitHistory.Commit commit = new GitHistory.Commit(fields[1].strip(),
                        fields[2].strip(), parents, fields[4].strip(), time, List.of(),
                        fields[6]);
                if ("<".equals(side)) {
                    aheadCommits.add(commit);
                } else if (">".equals(side)) {
                    behindCommits.add(commit);
                }
            }
        }
        GitOperationsBase.CommandResult names = this.base.readCommand(directory, "git", "-c", "core.quotePath=false",
                "diff", "--name-status", "-M", base, target);
        GitOperationsBase.CommandResult stats = this.base.readCommand(directory, "git", "-c", "core.quotePath=false",
                "diff", "--numstat", "-M", base, target);
        List<GitBranchCompare.ChangedFile> changedFiles = new ArrayList<>();
        if (names.error() == null) {
            for (CommitDetail.FileChange change : GitOperationsBase.parseFileChanges(names.output(),
                    stats.error() == null ? stats.output() : "")) {
                changedFiles.add(new GitBranchCompare.ChangedFile(change.path(), change.status(),
                        change.additions(), change.deletions()));
            }
        }
        return new GitBranchCompare(true, "", ahead, behind,
                aheadCommits, behindCommits, changedFiles);
    }

    /** 用 rev-parse 确认 ref 能解析成提交，避免把同名但无效的输入交给后续命令。 */
    private boolean resolvesToCommit(Path directory, String ref) {
        GitOperationsBase.CommandResult resolved = this.base.readCommand(directory,
                GitOperationsBase.TIMEOUT_SECONDS, "git", "rev-parse", "--verify", "--quiet",
                ref + "^{commit}");
        return resolved.error() == null && GitOperationsBase.isRevision(resolved.output().strip());
    }

public synchronized SyncResult createBranchAt(Path directory, String name, String commit) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_CREATE_FAILED);
        }
        String branch = name == null ? "" : name.trim();
        if (!GitOperationsBase.isValidBranchName(branch)) {
            return new SyncResult(false, "invalid branch name", I18nKeys.UI_GIT_CREATE_INVALID);
        }
        if (this.base.reads().listBranches(directory).contains(branch)) {
            return new SyncResult(false, "branch exists: " + branch, I18nKeys.UI_GIT_CREATE_EXISTS);
        }
        String hash = base.resolveCommitHash(directory, commit);
        if (hash.isBlank()) {
            return new SyncResult(false, "invalid commit", I18nKeys.UI_GIT_CREATE_INVALID);
        }
        SyncResult result = base.runSyncCommand(directory, "git", "branch", branch, hash);
        if (result.ok()) {
            AppLog.info(LogChannel.GIT, "branch_create_at branch={0} commit={1} ok=true",
                    branch, hash);
            return new SyncResult(true, "");
        }
        return new SyncResult(false, result.message(), I18nKeys.UI_GIT_CREATE_FAILED);
    }

public synchronized SyncResult checkoutCommit(Path directory, String commit) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_SWITCH_FAILED);
        }
        if (readMergeState(directory).inProgress()) {
            return new SyncResult(false, "operation in progress",
                    I18nKeys.UI_GIT_OPERATION_IN_PROGRESS);
        }
        GitStatus status = base.reads().readStatus(directory);
        if (status.error() == null && !status.clean()) {
            return new SyncResult(false, "working tree not clean",
                    I18nKeys.UI_GIT_OPERATION_DIRTY);
        }
        String hash = base.resolveCommitHash(directory, commit);
        if (hash.isBlank()) {
            return new SyncResult(false, "invalid commit", I18nKeys.UI_GIT_SWITCH_INVALID);
        }
        SyncResult result = base.runSyncCommand(directory, "git", "checkout", "--detach", hash);
        if (result.ok()) {
            AppLog.info(LogChannel.GIT, "checkout_commit hash={0} ok=true", hash);
            return new SyncResult(true, "");
        }
        return new SyncResult(false, result.message(), I18nKeys.UI_GIT_SWITCH_FAILED);
    }

}
