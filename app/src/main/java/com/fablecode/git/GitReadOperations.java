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

/** GitReadOperations：GitService 按职责拆出的操作集合。 */
final class GitReadOperations {

  private final GitOperationsBase base;

  GitReadOperations(GitOperationsBase base) {
    this.base = base;
  }

public GitStatus readStatus(Path directory) {
        GitOperationsBase.CommandResult result = base.readCommand(directory,
                "git", "-c", "core.quotePath=false", "status", "--porcelain=v1", "--branch",
                // 未跟踪目录必须逐文件列出：默认把整个新目录压成一行（路径带尾斜杠），
                // 面板会显示目录名、拿不到文件名，文件树也标不到具体文件。
                "--untracked-files=all");
        if (result.error() != null) {
            return new GitStatus("", true, List.of(), result.error());
        }
        String output = result.output().strip();
        GitStatus status = parseStatus(output);
        if (!status.available()) {
            return status;
        }
        // stash / tag 列表随状态刷新：只读、单次遍历，失败时按空列表处理（不让整个状态读取失败）。
        GitStatus withLists = new GitStatus(status.branch(), status.clean(), status.changes(), null,
                status.ahead(), status.behind(), base.stashTags().readStashes(directory), base.stashTags().readTags(directory));
        // 分支没有上游时 status 的分支行只有 `## main`，ahead / behind 恒为 0——
        // 本地刚提交完也显示「待推送 0」，会误导。优先找同名远程分支计算差异，
        // 找不到再退化为「数不在任何远端跟踪分支上的本地提交」。
        return trackedByUpstream(output) ? withLists : withUntrackedBranchCounts(directory, withLists);
    }

private GitStatus withUntrackedBranchCounts(Path directory, GitStatus status) {
        String remoteRef = matchedRemoteBranch(directory, status.branch());
        if (remoteRef != null) {
            GitOperationsBase.CommandResult counts = base.readCommand(directory, "git", "rev-list", "--left-right",
                    "--count", "HEAD...refs/remotes/" + remoteRef);
            if (counts.error() == null) {
                String[] parts = counts.output().strip().split("\\s+");
                if (parts.length == 2) {
                    try {
                        int ahead = Integer.parseInt(parts[0]);
                        int behind = Integer.parseInt(parts[1]);
                        return new GitStatus(status.branch(), status.clean(), status.changes(),
                                status.error(), ahead, behind, status.stashes(), status.tags());
                    } catch (NumberFormatException ignored) {
                        // 解析失败按旧口径继续尝试。
                    }
                }
            }
        }
        return withUnpushedAhead(directory, status);
    }

String matchedRemoteBranch(Path directory, String branch) {
        if (branch == null || branch.isBlank()) {
            return null;
        }
        String preferred = "origin/" + branch;
        List<String> matches = new ArrayList<>();
        for (String ref : listRemoteBranches(directory)) {
            int slash = ref.indexOf('/');
            if (slash > 0 && ref.substring(slash + 1).equals(branch)) {
                matches.add(ref);
            }
        }
        if (matches.contains(preferred)) {
            return preferred;
        }
        return matches.size() == 1 ? matches.get(0) : null;
    }

private static boolean trackedByUpstream(String output) {
        int end = output.indexOf('\n');
        String header = end < 0 ? output : output.substring(0, end);
        return header.startsWith("## ") && header.contains("...");
    }

private GitStatus withUnpushedAhead(Path directory, GitStatus status) {
        GitOperationsBase.CommandResult rev = base.readCommand(directory, "git", "rev-list", "--count", "HEAD",
                "--not", "--remotes");
        if (rev.error() != null) {
            return status;
        }
        int unpushed;
        try {
            unpushed = Integer.parseInt(rev.output().strip());
        } catch (NumberFormatException e) {
            return status;
        }
        if (unpushed <= 0) {
            return status;
        }
        return new GitStatus(status.branch(), status.clean(), status.changes(), status.error(),
                unpushed, 0, status.stashes(), status.tags());
    }

public DiffResult readDiff(Path directory, String path) {
        if (directory == null || path == null || path.isBlank()) {
            return new DiffResult("", false, false, "");
        }
        String relative = path.replace('\\', '/');
        GitOperationsBase.CommandResult result = runDiff(directory, "HEAD", relative);
        if (result.error() != null && looksLikeMissingHead(result.error())) {
            // 首次提交之前没有 HEAD：分别取 index 与工作区，拼成一段可读的 diff。
            StringBuilder joined = new StringBuilder();
            GitOperationsBase.CommandResult cached = runDiff(directory, "--cached", relative);
            if (cached.error() == null && !cached.output().isBlank()) {
                joined.append(cached.output());
            }
            GitOperationsBase.CommandResult worktree = runDiff(directory, null, relative);
            if (worktree.error() == null && !worktree.output().isBlank()) {
                if (!joined.isEmpty() && !joined.toString().endsWith("\n")) {
                    joined.append('\n');
                }
                joined.append(worktree.output());
            }
            if (joined.isEmpty()) {
                return worktree.error() == null ? new DiffResult("", false, false, "")
                        : new DiffResult("", false, false, worktree.error());
            }
            result = new GitOperationsBase.CommandResult(joined.toString(), null);
        }
        if (result.error() != null) {
            return new DiffResult("", false, false, result.error());
        }
        return toDiffResult(result);
    }

public DiffResult readCommitDiff(Path directory, String hash, String path) {
        if (directory == null || !GitOperationsBase.isRevision(hash) || path == null || path.isBlank()) {
            return new DiffResult("", false, false, "");
        }
        String relative = path.replace('\\', '/');
        GitOperationsBase.CommandResult result = base.readCommand(directory, GitOperationsBase.DIFF_TIMEOUT_SECONDS,
                "git", "-c", "core.quotePath=false", "show", "--no-color", "--no-ext-diff",
                "--unified=3", "--format=", hash, "--", relative);
        if (result.error() != null) {
            return new DiffResult("", false, false, result.error());
        }
        return toDiffResult(result);
    }

public DiffResult readBranchDiff(Path directory, String baseBranch, String targetBranch,
                                     String path) {
        return readBranchDiff(directory, baseBranch, targetBranch, path, false, 3);
    }

public DiffResult readBranchDiff(Path directory, String baseBranch, String targetBranch,
                                     String path, boolean ignoreWhitespace, int contextLines) {
        if (directory == null || path == null || path.isBlank()
                || baseBranch == null || targetBranch == null
                || !GitOperationsBase.isValidRef(baseBranch)
                || !GitOperationsBase.isValidRef(targetBranch)) {
            return new DiffResult("", false, false, "");
        }
        String relative = path.replace('\\', '/');
        List<String> command = new ArrayList<>(List.of(
                "git", "-c", "core.quotePath=false", "diff", "--no-color", "--no-ext-diff"));
        if (ignoreWhitespace) {
            command.add("-w");
        }
        command.add("--unified=" + Math.max(0, contextLines));
        command.add(baseBranch);
        command.add(targetBranch);
        command.add("--");
        command.add(relative);
        GitOperationsBase.CommandResult result = base.readCommand(directory,
                GitOperationsBase.DIFF_TIMEOUT_SECONDS, command.toArray(String[]::new));
        if (result.error() != null) {
            return new DiffResult("", false, false, result.error());
        }
        return toDiffResult(result);
    }

public DiffResult readDiffAgainstRef(Path directory, String ref, String path) {
        if (directory == null || path == null || path.isBlank() || !GitOperationsBase.isValidRef(ref)) {
            return new DiffResult("", false, false, "");
        }
        String relative = path.replace('\\', '/');
        GitOperationsBase.CommandResult result = base.readCommand(directory,
                GitOperationsBase.DIFF_TIMEOUT_SECONDS, "git", "-c", "core.quotePath=false",
                "diff", "--no-color", "--no-ext-diff", "--unified=3", ref, "--", relative);
        if (result.error() != null) {
            return new DiffResult("", false, false, result.error());
        }
        return toDiffResult(result);
    }

public RefFileContent readFileAtRef(Path directory, String ref, String path) {
        if (directory == null || path == null || path.isBlank()
                || !GitOperationsBase.isValidRef(ref)
                || !GitOperationsBase.validRelativePath(path.replace('\\', '/'))) {
            return RefFileContent.failed("invalid ref or path");
        }
        String relative = path.replace('\\', '/');
        GitOperationsBase.CommandResult result = base.readCommand(directory,
                GitOperationsBase.DIFF_TIMEOUT_SECONDS, "git", "-c", "core.quotePath=false",
                "show", "--no-color", "--no-ext-diff", ref + ":" + relative);
        if (result.error() != null) {
            return new RefFileContent(relative, "", false, false, result.error());
        }
        String text = result.output();
        boolean binary = text.indexOf('\0') >= 0;
        boolean truncated = text.length() > GitOperationsBase.MAX_DIFF_CHARS;
        if (truncated) {
            int cut = text.lastIndexOf('\n', GitOperationsBase.MAX_DIFF_CHARS);
            text = text.substring(0, cut > 0 ? cut : GitOperationsBase.MAX_DIFF_CHARS);
        }
        return new RefFileContent(relative, binary ? "" : text, binary, truncated, "");
    }

private static DiffResult toDiffResult(GitOperationsBase.CommandResult result) {
        String text = result.output();
        boolean binary = text.contains("Binary files ") && text.contains(" differ");
        boolean truncated = text.length() > GitOperationsBase.MAX_DIFF_CHARS;
        if (truncated) {
            int cut = text.lastIndexOf('\n', GitOperationsBase.MAX_DIFF_CHARS);
            text = text.substring(0, cut > 0 ? cut : GitOperationsBase.MAX_DIFF_CHARS);
        }
        return new DiffResult(text, binary, truncated, "");
    }

public CommitDetail readCommitDetail(Path directory, String hash) {
        if (directory == null || !Files.isDirectory(directory) || !GitOperationsBase.isRevision(hash)) {
            return CommitDetail.failed("invalid commit reference");
        }
        GitOperationsBase.CommandResult body = base.readCommand(directory, GitOperationsBase.DETAIL_TIMEOUT_SECONDS,
                "git", "-c", "core.quotePath=false", "show", "-s", "--format=%B", hash);
        if (body.error() != null) {
            return CommitDetail.failed(body.error());
        }
        GitOperationsBase.CommandResult names = base.readCommand(directory, GitOperationsBase.DETAIL_TIMEOUT_SECONDS,
                "git", "-c", "core.quotePath=false", "show", "--no-color", "--no-ext-diff",
                "--format=", "--name-status", "-M", hash);
        if (names.error() != null) {
            return CommitDetail.failed(names.error());
        }
        GitOperationsBase.CommandResult stats = base.readCommand(directory, GitOperationsBase.DETAIL_TIMEOUT_SECONDS,
                "git", "-c", "core.quotePath=false", "show", "--no-color", "--no-ext-diff",
                "--format=", "--numstat", "-M", hash);
        List<CommitDetail.FileChange> files = GitOperationsBase.parseFileChanges(names.output(),
                stats.error() == null ? stats.output() : "");
        boolean truncated = files.size() > GitOperationsBase.MAX_DETAIL_FILES;
        if (truncated) {
            files = files.subList(0, GitOperationsBase.MAX_DETAIL_FILES);
        }
        return new CommitDetail(body.output(), files, truncated, "");
    }
private GitOperationsBase.CommandResult runDiff(Path directory, String revision, String path) {
        java.util.List<String> command = new java.util.ArrayList<>(java.util.List.of(
                "git", "-c", "core.quotePath=false",
                "diff", "--no-color", "--no-ext-diff", "--unified=3"));
        if (revision != null) {
            command.add(revision);
        }
        command.add("--");
        command.add(path);
        return base.readCommand(directory, GitOperationsBase.DIFF_TIMEOUT_SECONDS, command.toArray(String[]::new));
    }

private static boolean looksLikeMissingHead(String error) {
        String lower = error.toLowerCase(java.util.Locale.ROOT);
        return lower.contains("ambiguous argument 'head'")
                || lower.contains("unknown revision")
                || lower.contains("bad revision 'head'")
                || lower.contains("does not have any commits yet");
    }

public GitHistory.Snapshot readHistory(Path directory, int limit) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new GitHistory.Snapshot(GitHistory.State.NO_REPO, List.of(), false, "");
        }
        int cap = limit <= 0 ? GitHistory.DEFAULT_LIMIT : limit;
        GitOperationsBase.CommandResult result = base.readCommand(directory, GitOperationsBase.HISTORY_TIMEOUT_SECONDS,
                "git", "-c", "core.quotePath=false", "log", "--all", "--date-order",
                "-n", Integer.toString(cap), "-z",
                "--pretty=format:%H%x1f%h%x1f%P%x1f%an%x1f%at%x1f%D%x1f%s");
        if (result.error() != null) {
            if (GitHistory.isNotRepository(result.error())) {
                return new GitHistory.Snapshot(GitHistory.State.NO_REPO, List.of(), false, "");
            }
            // 刚 init 的仓库没有 HEAD：git log 直接失败，这里按「还没有提交」处理。
            if (GitHistory.isEmptyRepository(result.error())) {
                return GitHistory.Snapshot.empty();
            }
            return new GitHistory.Snapshot(GitHistory.State.ERROR, List.of(), false, result.error());
        }
        BranchRefs refs = readBranchRefs(directory);
        List<GitHistory.Commit> commits = GitHistory.parse(result.output(),
                Set.copyOf(refs.local()), Set.copyOf(refs.remote()));
        return new GitHistory.Snapshot(GitHistory.State.OK, commits, commits.size() >= cap, "");
    }

public List<String> listBranches(Path directory) {
        return readBranchRefs(directory).local();
    }

public BranchRefs readBranchRefs(Path directory) {
        List<String> output = base.run(directory, "git", "for-each-ref", "--format=%(refname)",
                "refs/heads", "refs/remotes");
        if (output == null) {
            return new BranchRefs(List.of(), List.of());
        }
        List<String> local = new ArrayList<>();
        List<String> remote = new ArrayList<>();
        for (String line : output) {
            String ref = line.strip();
            if (ref.startsWith(GitOperationsBase.HEADS_PREFIX)) {
                String name = ref.substring(GitOperationsBase.HEADS_PREFIX.length());
                if (!name.isBlank()) {
                    local.add(name);
                }
            } else if (ref.startsWith(GitOperationsBase.REMOTES_PREFIX)) {
                String name = ref.substring(GitOperationsBase.REMOTES_PREFIX.length());
                if (!name.isBlank() && !name.endsWith("/HEAD")) {
                    remote.add(name);
                }
            }
        }
        local.sort(String::compareTo);
        remote.sort(String::compareTo);
        return new BranchRefs(local, remote);
    }

public List<String> listRemoteBranches(Path directory) {
        return readBranchRefs(directory).remote();
    }

public GitHistory.Snapshot readHistory(Path directory, int limit, String pathFilter) {
        if (pathFilter == null || pathFilter.isBlank()) {
            return readHistory(directory, limit);
        }
        if (directory == null || !Files.isDirectory(directory)
                || !GitOperationsBase.validRelativePath(pathFilter.strip())) {
            return new GitHistory.Snapshot(GitHistory.State.ERROR, List.of(), false,
                    "invalid path filter");
        }
        int cap = limit <= 0 ? GitHistory.DEFAULT_LIMIT : limit;
        String filter = pathFilter.strip();
        GitOperationsBase.CommandResult result = base.readCommand(directory, GitOperationsBase.HISTORY_TIMEOUT_SECONDS,
                "git", "-c", "core.quotePath=false", "log", "--all", "--date-order",
                "-n", Integer.toString(cap), "-z",
                "--pretty=format:%H%x1f%h%x1f%P%x1f%an%x1f%at%x1f%D%x1f%s",
                "--", filter);
        if (result.error() != null) {
            if (GitHistory.isNotRepository(result.error())) {
                return GitHistory.Snapshot.noRepository();
            }
            if (GitHistory.isEmptyRepository(result.error())) {
                return GitHistory.Snapshot.empty();
            }
            return new GitHistory.Snapshot(GitHistory.State.ERROR, List.of(), false, result.error());
        }
        BranchRefs refs = readBranchRefs(directory);
        List<GitHistory.Commit> commits = GitHistory.parse(result.output(),
                Set.copyOf(refs.local()), Set.copyOf(refs.remote()));
        return new GitHistory.Snapshot(GitHistory.State.OK, commits, commits.size() >= cap, "");
    }

}
