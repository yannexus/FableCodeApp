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

/** Git 命令执行与跨职责共享的校验 / 基础工具。 */
final class GitOperationsBase {

  GitReadOperations reads;
  GitBranchOperations branches;
  GitWorkspaceOperations workspaceOps;
  GitRemoteOperations remotes;
  GitCommitOperations commits;
  GitStashTagOperations stashTags;

  void bind(GitReadOperations reads, GitBranchOperations branches,
            GitWorkspaceOperations workspaceOps, GitRemoteOperations remotes,
            GitCommitOperations commits, GitStashTagOperations stashTags) {
    this.reads = reads;
    this.branches = branches;
    this.workspaceOps = workspaceOps;
    this.remotes = remotes;
    this.commits = commits;
    this.stashTags = stashTags;
  }

  GitReadOperations reads() { return reads; }
  GitBranchOperations branches() { return branches; }
  GitWorkspaceOperations workspaceOps() { return workspaceOps; }
  GitRemoteOperations remotes() { return remotes; }
  GitCommitOperations commits() { return commits; }
  GitStashTagOperations stashTags() { return stashTags; }

  GitOperationsBase(Supplier<String> runner) {
    this.runner = runner == null ? () -> GitRunner.DEFAULT_EXECUTABLE : runner;
  }

final Supplier<String> runner;

String gitExecutable() {
        String value = runner.get();
        value = value == null ? "" : value.trim();
        return value.isEmpty() ? GitRunner.DEFAULT_EXECUTABLE : value;
    }

String[] resolvedCommand(String... command) {
        String[] resolved = command.clone();
        if (resolved.length > 0 && "git".equals(resolved[0])) {
            resolved[0] = gitExecutable();
        }
        return resolved;
    }

static final long TIMEOUT_SECONDS = 5L;

static final long SWITCH_TIMEOUT_SECONDS = 20L;

static final long SYNC_TIMEOUT_SECONDS = 60L;

static final long DIFF_TIMEOUT_SECONDS = 10L;

static final long HISTORY_TIMEOUT_SECONDS = 10L;

static final long DETAIL_TIMEOUT_SECONDS = 10L;

static final int MAX_DIFF_CHARS = 400_000;

static final int MAX_DETAIL_FILES = 400;

static final Pattern REVISION = Pattern.compile("[0-9a-fA-F]{4,40}");

static final String HEADS_PREFIX = "refs/heads/";

static final String REMOTES_PREFIX = "refs/remotes/";

static final Pattern STASH_REF = Pattern.compile("stash@\\{\\d+}");

static final char FIELD_SEP = '\u001f';

static List<CommitDetail.FileChange> parseFileChanges(String nameStatus, String numStat) {
        List<int[]> counts = new ArrayList<>();
        if (numStat != null) {
            for (String line : numStat.split("\\R")) {
                if (line.isBlank()) {
                    continue;
                }
                String[] fields = line.split("\t", 3);
                if (fields.length < 3) {
                    continue;
                }
                counts.add(new int[] {parseCount(fields[0]), parseCount(fields[1])});
            }
        }
        List<CommitDetail.FileChange> files = new ArrayList<>();
        if (nameStatus == null) {
            return files;
        }
        int index = 0;
        for (String line : nameStatus.split("\\R")) {
            if (line.isBlank()) {
                continue;
            }
            String[] fields = line.split("\t");
            if (fields.length < 2) {
                continue;
            }
            // 重命名 / 复制是「状态 + 旧路径 + 新路径」，展示用最后一段（新路径）。
            String status = fields[0];
            String path = fields[fields.length - 1];
            int additions = -1;
            int deletions = -1;
            if (index < counts.size()) {
                additions = counts.get(index)[0];
                deletions = counts.get(index)[1];
            }
            files.add(new CommitDetail.FileChange(status, path, additions, deletions));
            index++;
        }
        return files;
    }

static boolean isRevision(String hash) {
        return hash != null && REVISION.matcher(hash).matches();
    }

/**
 * 能否作为比较 / 读取版本的 ref：分支名、标签名、提交 hash 或 HEAD。
 *
 * @param ref ref 名
 * @return 合法时为 true
 */
static boolean isValidRef(String ref) {
    return ref != null && ("HEAD".equals(ref) || isRevision(ref) || isValidBranchName(ref));
}

public static boolean isValidBranchName(String name) {
        if (name == null) {
            return false;
        }
        // 首尾空白不做自动修剪：调用方先 trim 再传，避免「输入里带空格」被静默改写成另一个分支名。
        String value = name;
        if (value.isEmpty() || !value.equals(value.trim()) || value.startsWith("-")
                || value.startsWith("/") || value.endsWith("/") || value.endsWith(".")
                || value.endsWith(".lock") || value.contains("..") || value.contains("@{")
                || value.contains("//") || value.equals("@") || value.equals("HEAD")) {
            return false;
        }
        return value.chars().noneMatch(code -> Character.isWhitespace(code) || code < 0x20
                || code == 0x7f || "~^:?*[\\".indexOf(code) >= 0);
    }

GitRun runForExit(Path directory, long timeoutSeconds, String... command) {
        ProcessBuilder builder = new ProcessBuilder(resolvedCommand(command));
        builder.directory(directory.toFile());
        builder.redirectErrorStream(true);
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            return null;
        }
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
                // 超时强杀会关闭流；结论由调用线程给出。
            }
        });
        try {
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                reader.join(1000);
                return new GitRun(-1, "timed out");
            }
            reader.join(1000);
            return new GitRun(process.exitValue(), output.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return null;
        }
    }

record GitRun(int exit, String output) {
    }

static SwitchResult failure(String key) {
        return new SwitchResult(false, "", key);
    }

boolean hasGitPath(Path directory, String name) {
        CommandResult result = readCommand(directory, "git", "rev-parse", "--git-path", name);
        if (result.error() != null) {
            return false;
        }
        String path = result.output().strip();
        if (path.isBlank()) {
            return false;
        }
        Path resolved = Path.of(path);
        return Files.exists(resolved.isAbsolute() ? resolved : directory.resolve(path));
    }

public String currentBranch(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return "";
        }
        return currentBranchName(directory);
    }

static List<GitHunk> parseHunks(String diff) {
        if (diff == null || diff.isBlank()) {
            return List.of();
        }
        return parseHunksStrict(diff);
    }

static List<GitHunk> parseHunksStrict(String diff) {
        List<GitHunk> hunks = new ArrayList<>();
        String[] lines = diff.split("\n", -1);
        List<String> header = new ArrayList<>();
        StringBuilder body = null;
        for (String raw : lines) {
            String line = raw.endsWith("\r") ? raw.substring(0, raw.length() - 1) : raw;
            if (line.startsWith("@@")) {
                if (body != null) {
                    hunks.add(new GitHunk(String.join("\n", header),
                            String.join("\n", header) + "\n" + body));
                }
                body = new StringBuilder();
                body.append(line).append("\n");
            } else if (line.startsWith("diff --git ")) {
                if (body != null) {
                    hunks.add(new GitHunk(String.join("\n", header),
                            String.join("\n", header) + "\n" + body));
                    body = null;
                }
                header.clear();
                header.add(line);
            } else if (body != null) {
                if (line.startsWith("\\ No newline")) {
                    body.append(line).append("\n");
                } else {
                    body.append(line).append("\n");
                }
            } else if (!header.isEmpty()) {
                header.add(line);
            }
        }
        if (body != null) {
            hunks.add(new GitHunk(String.join("\n", header),
                    String.join("\n", header) + "\n" + body));
        }
        return List.copyOf(hunks);
    }

static boolean validRelativePath(String path) {
        if (path == null || path.isBlank() || path.startsWith("/")
                || path.startsWith("\\") || path.contains("..")
                || path.matches(".*[\\x00-\\x1f\\x7f].*")) {
            return false;
        }
        return true;
    }

String resolveCommitHash(Path directory, String commit) {
        String candidate = commit == null ? "" : commit.strip();
        if (!candidate.matches("[0-9a-fA-F]{4,64}")) {
            return "";
        }
        SyncResult resolved = runSyncCommand(directory, "git", "rev-parse", "--verify", "--quiet",
                candidate + "^{commit}");
        String hash = resolved.ok() ? lastLine(resolved.message()) : "";
        return hash.matches("[0-9a-fA-F]{40,64}") ? hash : "";
    }

public static boolean isValidRemoteName(String name) {
        if (name == null || name.isBlank() || !name.equals(name.strip()) || name.startsWith("-")) {
            return false;
        }
        return name.matches("[A-Za-z0-9._-]+");
    }

public static boolean isValidRemoteUrl(String url) {
        if (url == null) {
            return false;
        }
        String value = url.strip();
        if (value.isEmpty() || value.startsWith("-")) {
            return false;
        }
        for (int index = 0; index < value.length(); index++) {
            char ch = value.charAt(index);
            if (ch < 0x20 || ch == 0x7f || Character.isWhitespace(ch)) {
                return false;
            }
        }
        return true;
    }

public static CredentialTarget credentialTarget(String url) {
        if (url == null || url.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(url.strip());
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null || host.isBlank()) {
                return null;
            }
            String lower = scheme.toLowerCase(Locale.ROOT);
            if (!"http".equals(lower) && !"https".equals(lower)) {
                return null;
            }
            int port = uri.getPort();
            return new CredentialTarget(lower, host.toLowerCase(Locale.ROOT),
                    port > 0 ? Integer.toString(port) : "");
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

public static boolean isValidCredentialUsername(String username) {
        if (username == null) {
            return false;
        }
        String value = username.strip();
        return !value.isEmpty() && isCredentialSafe(value);
    }

public static boolean isValidCredentialPassword(String password) {
        return password != null && !password.isEmpty() && isCredentialSafe(password);
    }

static boolean isCredentialSafe(String value) {
        for (int index = 0; index < value.length(); index++) {
            char ch = value.charAt(index);
            if (ch < 0x20 || ch == 0x7f) {
                return false;
            }
        }
        return true;
    }

static final List<String> AUTH_FAILURE_MARKERS = List.of(
            "could not read username", "could not read password", "terminal prompts disabled",
            "authentication failed", "permission denied (publickey)", "invalid username or password",
            "http basic: access denied", "returned error: 401", "returned error: 403",
            "repository not found", "you may not have permission", "authentication required");

public static boolean isAuthFailure(String message) {
        if (message == null || message.isBlank()) {
            return false;
        }
        String lower = message.toLowerCase(Locale.ROOT);
        for (String marker : AUTH_FAILURE_MARKERS) {
            if (lower.contains(marker)) {
                return true;
            }
        }
        return false;
    }

public static boolean isValidStashRef(String ref) {
        return ref != null && STASH_REF.matcher(ref).matches();
    }

public static boolean isValidTagName(String name) {
        if (name == null || !isValidBranchName(name) || name.startsWith("refs/")) {
            return false;
        }
        for (String part : name.split("/", -1)) {
            if (part.isEmpty() || part.startsWith(".") || part.endsWith(".") || part.endsWith(".lock")) {
                return false;
            }
        }
        return true;
    }

List<String> run(Path directory, String... command) {
        CommandResult result = readCommand(directory, command);
        return result.error() == null ? result.output().lines().toList() : null;
    }

record CommandResult(String output, String error) {
    }

CommandResult readCommand(Path directory, String... command) {
        return readCommand(directory, TIMEOUT_SECONDS, command);
    }

CommandResult readCommand(Path directory, long timeoutSeconds,
                                      String... command) {
        Process process = null;
        var readers = java.util.concurrent.Executors.newVirtualThreadPerTaskExecutor();
        try {
            ProcessBuilder builder = new ProcessBuilder(resolvedCommand(command));
            builder.directory(directory.toFile());
            // stderr 不能混入 porcelain 首行，也不能在 waitFor 期间无人消费。
            process = builder.start();
            final Process running = process;
            var stdout = readers.submit(() -> running.getInputStream().readAllBytes());
            var stderr = readers.submit(() -> running.getErrorStream().readAllBytes());
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                return new CommandResult("", "git command timed out");
            }
            String output = new String(
                    stdout.get(timeoutSeconds, TimeUnit.SECONDS), StandardCharsets.UTF_8);
            String error = new String(
                    stderr.get(timeoutSeconds, TimeUnit.SECONDS), StandardCharsets.UTF_8).strip();
            if (process.exitValue() != 0) {
                return new CommandResult("", error.isEmpty() ? "git exited with " + process.exitValue() : error);
            }
            return new CommandResult(output, null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new CommandResult("", "git command interrupted");
        } catch (IOException | java.util.concurrent.ExecutionException
                 | java.util.concurrent.TimeoutException e) {
            return new CommandResult("", String.valueOf(e.getMessage()));
        } finally {
            if (process != null) {
                process.destroyForcibly();
                try {
                    process.getInputStream().close();
                    process.getErrorStream().close();
                } catch (IOException ignored) {
                    // 进程销毁后流可能已关闭。
                }
            }
            readers.shutdownNow();
        }
    }


  /** 带计时与日志的同步命令入口。 */
    SyncResult sync(Path directory, String operation, String... command) {
        long started = System.nanoTime();
        AppLog.info(LogChannel.GIT, "git_sync_request op={0}", operation);
        SyncResult result = directory != null && Files.isDirectory(directory)
            ? runSyncCommand(directory, command)
            : new SyncResult(false, "not a directory");
        AppLog.info(LogChannel.GIT, "git_sync_result op={0} ok={1} elapsedMs={2} message={3}",
            operation, result.ok(), (System.nanoTime() - started) / 1_000_000, result.message());
        return result;
    }

  /** 执行 fetch / pull：边跑边排空输出，超时强杀进程。 */
    SyncResult runSyncCommand(Path directory, String... command) {
        ProcessBuilder builder = new ProcessBuilder(resolvedCommand(command));
        builder.directory(directory.toFile());
        builder.redirectErrorStream(true);
        // 凭据由本机 git / ssh 配置负责：禁止交互式密码提示挂住后台线程（MEMORY.md 凭据纪律）。
        builder.environment().put("GIT_TERMINAL_PROMPT", "0");
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            return new SyncResult(false, String.valueOf(e.getMessage()));
        }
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
            if (!process.waitFor(SYNC_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                reader.join(1000);
                return new SyncResult(false, "git command timed out");
            }
            reader.join(1000);
            String message = output.toString().strip();
            return new SyncResult(process.exitValue() == 0, message);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return new SyncResult(false, "git command interrupted");
        }
    }

  static int parseCount(String value) {
    try {
      return Integer.parseInt(value.trim());
    } catch (NumberFormatException e) {
      return -1;
    }
  }

  static String lastLine(String output) {
    if (output == null) {
      return "";
    }
    String[] lines = output.split("\\R");
    for (int index = lines.length - 1; index >= 0; index--) {
      String line = lines[index].strip();
      if (!line.isEmpty()) {
        return line;
      }
    }
    return "";
  }

  String currentBranchName(Path directory) {
    CommandResult result = readCommand(directory, "git", "branch", "--show-current");
    return result.error() == null ? result.output().strip() : "";
  }

}
