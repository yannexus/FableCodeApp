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

/** GitStashTagOperations：GitService 按职责拆出的操作集合。 */
final class GitStashTagOperations {

  private final GitOperationsBase base;

  GitStashTagOperations(GitOperationsBase base) {
    this.base = base;
  }

public List<GitStash> listStashes(Path directory) {
        return readStashes(directory);
    }

List<GitStash> readStashes(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return List.of();
        }
        GitOperationsBase.CommandResult result = base.readCommand(directory, "git", "-c", "core.quotePath=false",
                "stash", "list", "--format=%gd" + GitOperationsBase.FIELD_SEP + "%gs");
        if (result.error() != null) {
            return List.of();
        }
        List<GitStash> list = new ArrayList<>();
        for (String line : result.output().split("\\R")) {
            if (line.isBlank()) {
                continue;
            }
            int sep = line.indexOf(GitOperationsBase.FIELD_SEP);
            if (sep <= 0) {
                continue;
            }
            String ref = line.substring(0, sep).strip();
            if (!GitOperationsBase.isValidStashRef(ref)) {
                continue;
            }
            list.add(new GitStash(ref, line.substring(sep + 1).strip()));
        }
        return list;
    }

public List<GitTag> listTags(Path directory) {
        return readTags(directory);
    }

List<GitTag> readTags(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return List.of();
        }
        String format = "%(refname:short)" + GitOperationsBase.FIELD_SEP + "%(objecttype)" + GitOperationsBase.FIELD_SEP
                + "%(objectname:short)" + GitOperationsBase.FIELD_SEP + "%(*objectname:short)" + GitOperationsBase.FIELD_SEP
                + "%(contents:subject)";
        GitOperationsBase.CommandResult result = base.readCommand(directory, "git", "-c", "core.quotePath=false",
                "for-each-ref", "--sort=-creatordate", "--format=" + format, "refs/tags");
        if (result.error() != null) {
            return List.of();
        }
        List<GitTag> list = new ArrayList<>();
        for (String line : result.output().split("\\R")) {
            if (line.isBlank()) {
                continue;
            }
            String[] fields = line.split(String.valueOf(GitOperationsBase.FIELD_SEP), -1);
            if (fields.length < 5) {
                continue;
            }
            String name = fields[0].strip();
            if (name.isEmpty()) {
                continue;
            }
            boolean annotated = "tag".equals(fields[1].strip());
            String target = fields[3].isBlank() ? fields[2].strip() : fields[3].strip();
            list.add(new GitTag(name, target, annotated, annotated ? fields[4].strip() : ""));
        }
        return list;
    }

public synchronized SyncResult stashPush(Path directory, String message, boolean includeUntracked) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_STASH_FAILED);
        }
        GitStatus status = base.reads().readStatus(directory);
        if (!status.available()) {
            return new SyncResult(false, status.error(), I18nKeys.UI_GIT_STASH_FAILED);
        }
        if (!base.commits().unmergedPaths(directory).isEmpty()) {
            return new SyncResult(false, "unmerged conflicts", I18nKeys.UI_GIT_STASH_CONFLICTS);
        }
        boolean hasTracked = false;
        boolean hasUntracked = false;
        for (String line : status.changes()) {
            if (line.startsWith("??")) {
                hasUntracked = true;
            } else if (!line.isBlank()) {
                hasTracked = true;
            }
        }
        if (!hasTracked && !(includeUntracked && hasUntracked)) {
            return new SyncResult(false, "no changes to stash", I18nKeys.UI_GIT_STASH_NOTHING);
        }
        String text = "";
        if (message != null && !message.isBlank()) {
            String normalized = GitCommitOperations.normalizeCommitMessage(message);
            if (normalized == null) {
                return new SyncResult(false, "invalid stash message", I18nKeys.UI_GIT_STASH_FAILED);
            }
            // stash 一行说明，避免 `%gs` 列表被多行拆乱。
            text = normalized.replace('\n', ' ').replace('\t', ' ').strip();
        }
        List<String> command = new ArrayList<>(List.of("git", "stash", "push"));
        if (includeUntracked) {
            command.add("--include-untracked");
        }
        if (!text.isEmpty()) {
            command.add("-m");
            command.add(text);
        }
        SyncResult result = base.runSyncCommand(directory, command.toArray(String[]::new));
        if (!result.ok()) {
            return new SyncResult(false, result.message(), I18nKeys.UI_GIT_STASH_FAILED);
        }
        if (result.message().toLowerCase(Locale.ROOT).contains("no local changes")) {
            return new SyncResult(false, result.message(), I18nKeys.UI_GIT_STASH_NOTHING);
        }
        return result;
    }

public synchronized SyncResult stashApply(Path directory, String ref) {
        return stashAction(directory, "apply", ref, I18nKeys.UI_GIT_STASH_APPLY_FAILED);
    }

public synchronized SyncResult stashPop(Path directory, String ref) {
        return stashAction(directory, "pop", ref, I18nKeys.UI_GIT_STASH_POP_FAILED);
    }

public synchronized SyncResult stashDrop(Path directory, String ref) {
        SyncResult result = stashAction(directory, "drop", ref, I18nKeys.UI_GIT_STASH_DROP_FAILED);
        if (!result.ok() && result.messageKey().isEmpty()) {
            return new SyncResult(false, result.message(), I18nKeys.UI_GIT_STASH_DROP_FAILED);
        }
        return result;
    }

private SyncResult stashAction(Path directory, String action, String ref, String failKey) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", failKey);
        }
        String target = ref == null ? "" : ref.strip();
        if (!GitOperationsBase.isValidStashRef(target)) {
            return new SyncResult(false, "invalid stash ref", I18nKeys.UI_GIT_STASH_NOT_FOUND);
        }
        boolean exists = readStashes(directory).stream().anyMatch(entry -> entry.ref().equals(target));
        if (!exists) {
            return new SyncResult(false, "stash not found: " + target, I18nKeys.UI_GIT_STASH_NOT_FOUND);
        }
        SyncResult result = base.runSyncCommand(directory, "git", "stash", action, target);
        if (!result.ok()) {
            return new SyncResult(false, result.message(), failKey);
        }
        return result;
    }

public synchronized SyncResult createTag(Path directory, String name, String target,
                                             String message, boolean annotated) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_TAG_CREATE_FAILED);
        }
        String tag = name == null ? "" : name.trim();
        if (!GitOperationsBase.isValidTagName(tag)) {
            return new SyncResult(false, "invalid tag name", I18nKeys.UI_GIT_TAG_INVALID);
        }
        if (readTags(directory).stream().anyMatch(existing -> existing.name().equals(tag))) {
            return new SyncResult(false, "tag already exists: " + tag, I18nKeys.UI_GIT_TAG_NAME_EXISTS);
        }
        String rev = target == null || target.isBlank() ? "HEAD" : target.trim();
        if (!("HEAD".equals(rev) || GitOperationsBase.isRevision(rev) || GitOperationsBase.isValidBranchName(rev))) {
            return new SyncResult(false, "invalid tag target", I18nKeys.UI_GIT_TAG_TARGET_INVALID);
        }
        GitOperationsBase.CommandResult resolved = base.readCommand(directory, "git", "rev-parse", "--verify", "--quiet",
                rev + "^{commit}");
        String hash = resolved.output().strip();
        if (resolved.error() != null || !GitOperationsBase.isRevision(hash)) {
            return new SyncResult(false, "cannot resolve tag target: " + rev,
                    I18nKeys.UI_GIT_TAG_TARGET_INVALID);
        }
        String text = "";
        if (annotated) {
            if (message == null || message.isBlank()) {
                return new SyncResult(false, "missing tag message", I18nKeys.UI_GIT_TAG_MESSAGE_REQUIRED);
            }
            String normalized = GitCommitOperations.normalizeCommitMessage(message);
            if (normalized == null) {
                return new SyncResult(false, "invalid tag message",
                        I18nKeys.UI_GIT_TAG_MESSAGE_INVALID);
            }
            text = normalized;
        }
        SyncResult result = annotated
                ? base.runSyncCommand(directory, "git", "-c", "tag.gpgSign=false", "tag", "-a",
                        "-m", text, tag, hash)
                : base.runSyncCommand(directory, "git", "tag", tag, hash);
        if (!result.ok()) {
            return new SyncResult(false, result.message(), I18nKeys.UI_GIT_TAG_CREATE_FAILED);
        }
        return result;
    }

public synchronized SyncResult deleteTag(Path directory, String name) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_TAG_DELETE_FAILED);
        }
        String tag = name == null ? "" : name.trim();
        if (!GitOperationsBase.isValidTagName(tag)) {
            return new SyncResult(false, "invalid tag name", I18nKeys.UI_GIT_TAG_INVALID);
        }
        if (readTags(directory).stream().noneMatch(existing -> existing.name().equals(tag))) {
            return new SyncResult(false, "tag not found: " + tag, I18nKeys.UI_GIT_TAG_NOT_FOUND);
        }
        SyncResult result = base.runSyncCommand(directory, "git", "tag", "-d", tag);
        if (!result.ok()) {
            return new SyncResult(false, result.message(), I18nKeys.UI_GIT_TAG_DELETE_FAILED);
        }
        return result;
    }

public synchronized SyncResult pushTag(Path directory, String name, String remote) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_TAG_PUSH_FAILED);
        }
        String tag = name == null ? "" : name.trim();
        if (!GitOperationsBase.isValidTagName(tag)) {
            return new SyncResult(false, "invalid tag name", I18nKeys.UI_GIT_TAG_INVALID);
        }
        if (readTags(directory).stream().noneMatch(existing -> existing.name().equals(tag))) {
            return new SyncResult(false, "tag not found: " + tag, I18nKeys.UI_GIT_TAG_NOT_FOUND);
        }
        String targetRemote = remote == null ? "" : remote.trim();
        if (!GitOperationsBase.isValidRemoteName(targetRemote) || !base.remotes().listRemotes(directory).contains(targetRemote)) {
            return new SyncResult(false, "invalid remote", I18nKeys.UI_GIT_TAG_REMOTE_INVALID);
        }
        SyncResult result = base.runSyncCommand(directory, "git", "push", targetRemote,
                "refs/tags/" + tag);
        if (!result.ok()) {
            return new SyncResult(false, result.message(), I18nKeys.UI_GIT_TAG_PUSH_FAILED);
        }
        return result;
    }

public synchronized SyncResult deleteRemoteTag(Path directory, String name, String remote) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_TAG_DELETE_REMOTE_FAILED);
        }
        String tag = name == null ? "" : name.trim();
        if (!GitOperationsBase.isValidTagName(tag)) {
            return new SyncResult(false, "invalid tag name", I18nKeys.UI_GIT_TAG_INVALID);
        }
        String targetRemote = remote == null ? "" : remote.trim();
        if (!GitOperationsBase.isValidRemoteName(targetRemote) || !base.remotes().listRemotes(directory).contains(targetRemote)) {
            return new SyncResult(false, "invalid remote", I18nKeys.UI_GIT_TAG_REMOTE_INVALID);
        }
        SyncResult result = base.runSyncCommand(directory, "git", "push", targetRemote, "--delete",
                "refs/tags/" + tag);
        if (!result.ok()) {
            return new SyncResult(false, result.message(),
                    I18nKeys.UI_GIT_TAG_DELETE_REMOTE_FAILED);
        }
        return result;
    }

}
