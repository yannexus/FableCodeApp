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

/** GitWorkspaceOperations：GitService 按职责拆出的操作集合。 */
final class GitWorkspaceOperations {

  private final GitOperationsBase base;

  GitWorkspaceOperations(GitOperationsBase base) {
    this.base = base;
  }

public List<ReflogEntry> readReflog(Path directory, int limit) {
        if (directory == null || !Files.isDirectory(directory)) {
            return List.of();
        }
        int cap = limit <= 0 ? 100 : Math.min(limit, 500);
        GitOperationsBase.CommandResult result = base.readCommand(directory, "git", "-c", "core.quotePath=false",
                "reflog", "show", "--date=unix",
                "--format=%h%x1f%H%x1f%gd%x1f%gs%x1f%an%x1f%at", "-n", Integer.toString(cap));
        if (result.error() != null) {
            return List.of();
        }
        List<ReflogEntry> entries = new ArrayList<>();
        for (String line : result.output().split("\\R")) {
            if (line.isBlank()) {
                continue;
            }
            String[] fields = line.split("\u001f", -1);
            if (fields.length < 6) {
                continue;
            }
            long time = 0;
            try {
                time = Long.parseLong(fields[5].strip());
            } catch (NumberFormatException ignored) {
                // 保持 0。
            }
            entries.add(new ReflogEntry(fields[0].strip(), fields[1].strip(),
                    fields[2].strip(), fields[3].strip(), fields[4].strip(), time));
        }
        return entries;
    }

public synchronized SyncResult addToGitignore(Path directory, List<String> paths) {
        if (directory == null || !Files.isDirectory(directory)
                || paths == null || paths.isEmpty()) {
            return new SyncResult(false, "invalid ignore path", I18nKeys.UI_GIT_IGNORE_INVALID);
        }
        List<String> patterns = new ArrayList<>();
        for (String raw : paths) {
            String entry = ignoreEntry(raw);
            if (entry == null) {
                return new SyncResult(false, "invalid ignore path",
                        I18nKeys.UI_GIT_IGNORE_INVALID);
            }
            if (!patterns.contains(entry)) {
                patterns.add(entry);
            }
        }
        Path file = directory.resolve(".gitignore");
        try {
            String existing = Files.exists(file)
                    ? Files.readString(file, StandardCharsets.UTF_8) : "";
            List<String> lines = new ArrayList<>();
            String normalized = existing.replace("\r\n", "\n");
            for (String line : normalized.split("\n", -1)) {
                if (!line.isEmpty()) {
                    lines.add(line);
                }
            }
            for (String pattern : patterns) {
                if (!lines.contains(pattern)) {
                    lines.add(pattern);
                }
            }
            String content = String.join("\n", lines);
            if (!lines.isEmpty()) {
                content += "\n";
            }
            Files.writeString(file, content, StandardCharsets.UTF_8);
            AppLog.info(LogChannel.GIT, "gitignore_add count={0} ok=true", patterns.size());
            return new SyncResult(true, "");
        } catch (IOException e) {
            AppLog.warn(LogChannel.GIT, "gitignore_add ok=false detail={0}", e.getMessage());
            return new SyncResult(false, String.valueOf(e.getMessage()),
                    I18nKeys.UI_GIT_IGNORE_FAILED);
        }
    }

private static String ignoreEntry(String raw) {
        String value = raw == null ? "" : raw.strip().replace('\\', '/');
        if (value.isEmpty() || value.startsWith("/") || value.contains("..")
                || value.matches(".*[\\x00-\\x1f\\x7f].*")) {
            return null;
        }
        while (value.startsWith("./")) {
            value = value.substring(2);
        }
        if (value.isEmpty()) {
            return null;
        }
        return "/" + value;
    }

public String readGitignore(Path directory) {
        if (directory == null) {
            return "";
        }
        Path file = directory.resolve(".gitignore");
        if (!Files.isRegularFile(file)) {
            return "";
        }
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            return "";
        }
    }

public synchronized SyncResult saveGitignore(Path directory, String content) {
        if (directory == null || !Files.isDirectory(directory) || content == null
                || content.indexOf('\0') >= 0) {
            return new SyncResult(false, "invalid gitignore content",
                    I18nKeys.UI_GIT_IGNORE_FAILED);
        }
        try {
            Files.writeString(directory.resolve(".gitignore"), content,
                    StandardCharsets.UTF_8);
            return new SyncResult(true, "");
        } catch (IOException e) {
            return new SyncResult(false, String.valueOf(e.getMessage()),
                    I18nKeys.UI_GIT_IGNORE_FAILED);
        }
    }

public List<GitHunk> readHunks(Path directory, String path, boolean staged) {
        if (directory == null || !Files.isDirectory(directory) || !GitOperationsBase.validRelativePath(path)) {
            return List.of();
        }
        List<String> command = new ArrayList<>(List.of("git", "-c", "core.quotePath=false",
                "diff"));
        if (staged) {
            command.add("--cached");
        }
        command.add("--");
        command.add(path);
        GitOperationsBase.CommandResult diff = base.readCommand(directory, command.toArray(String[]::new));
        if (diff.error() != null) {
            return List.of();
        }
        return GitOperationsBase.parseHunks(diff.output());
    }

public synchronized SyncResult performHunkAction(Path directory, String path,
                                                      int hunkIndex, HunkAction action) {
        if (directory == null || !Files.isDirectory(directory) || !GitOperationsBase.validRelativePath(path)
                || action == null) {
            return new SyncResult(false, "invalid hunk request",
                    I18nKeys.UI_GIT_HUNK_INVALID);
        }
        boolean stagedSource = action == HunkAction.UNSTAGE;
        List<GitHunk> hunks = readHunks(directory, path, stagedSource);
        if (hunkIndex < 0 || hunkIndex >= hunks.size()) {
            return new SyncResult(false, "hunk not found", I18nKeys.UI_GIT_HUNK_INVALID);
        }
        Path patch = null;
        try {
            patch = Files.createTempFile("fablecode-hunk-", ".patch");
            Files.writeString(patch, hunks.get(hunkIndex).patch(), StandardCharsets.UTF_8);
            List<String> command = new ArrayList<>(List.of("git", "apply",
                    "--whitespace=nowarn"));
            if (action == HunkAction.STAGE) {
                command.add("--cached");
            } else if (action == HunkAction.UNSTAGE) {
                command.add("--cached");
                command.add("--reverse");
            } else {
                command.add("--reverse");
            }
            command.add("--");
            command.add(patch.toAbsolutePath().toString());
            SyncResult result = base.runSyncCommand(directory, command.toArray(String[]::new));
            if (result.ok()) {
                AppLog.info(LogChannel.GIT, "hunk_action path={0} index={1} action={2} ok=true",
                        path, hunkIndex, action);
                return new SyncResult(true, "");
            }
            return new SyncResult(false, result.message(), I18nKeys.UI_GIT_HUNK_FAILED);
        } catch (IOException e) {
            return new SyncResult(false, String.valueOf(e.getMessage()),
                    I18nKeys.UI_GIT_HUNK_FAILED);
        } finally {
            if (patch != null) {
                try {
                    Files.deleteIfExists(patch);
                } catch (IOException ignored) {
                    // 临时文件清理失败不影响结果。
                }
            }
        }
    }

public synchronized SwitchResult initRepository(Path directory, List<String> gitignoreLines) {
        long started = System.nanoTime();
        SwitchResult result = doInitRepository(directory, gitignoreLines);
        AppLog.info(LogChannel.GIT, "repo_init ok={0} elapsedMs={1} key={2} detail={3}",
                result.ok(), (System.nanoTime() - started) / 1_000_000, result.messageKey(),
                result.ok() ? "" : result.message());
        return result;
    }

private SwitchResult doInitRepository(Path directory, List<String> gitignoreLines) {
        if (directory == null || !Files.isDirectory(directory)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_INIT_FAILED);
        }
        GitStatus status = base.reads().readStatus(directory);
        if (status.available()) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_INIT_ALREADY);
        }
        // readStatus 的 error 是 git 的 stderr：只有「不在仓库里」这一种情况才轮得到 init。
        if (!GitHistory.isNotRepository(status.error())) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_INIT_NO_GIT);
        }
        SwitchResult inited = base.branches().runGit(directory, I18nKeys.UI_GIT_INIT_FAILED,
                I18nKeys.UI_GIT_SWITCH_TIMEOUT, GitOperationsBase.SWITCH_TIMEOUT_SECONDS, "init");
        if (!inited.ok()) {
            return inited;
        }
        writeGitignore(directory, gitignoreLines);
        return inited;
    }

private static void writeGitignore(Path directory, List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return;
        }
        Path gitignore = directory.resolve(".gitignore");
        if (Files.exists(gitignore)) {
            return;
        }
        StringBuilder text = new StringBuilder();
        for (String line : lines) {
            if (line != null && !line.isBlank()) {
                text.append(line.strip()).append('\n');
            }
        }
        if (text.isEmpty()) {
            return;
        }
        try {
            Files.writeString(gitignore, text.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            // 写不进去不影响仓库本身：init 已经成功，忽略规则可以稍后手工补。
            AppLog.warn(LogChannel.GIT, "repo_init_gitignore_failed detail={0}",
                    String.valueOf(e.getMessage()));
        }
    }

}
