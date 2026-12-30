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

/** GitRemoteOperations：GitService 按职责拆出的操作集合。 */
final class GitRemoteOperations {

  private final GitOperationsBase base;

  GitRemoteOperations(GitOperationsBase base) {
    this.base = base;
  }

public List<String> listRemotes(Path directory) {
        if (directory == null) {
            return List.of();
        }
        GitOperationsBase.CommandResult result = base.readCommand(directory, "git", "remote");
        if (result.error() != null) {
            return List.of();
        }
        List<String> remotes = new ArrayList<>();
        for (String line : result.output().split("\\R")) {
            String name = line.strip();
            if (!name.isEmpty()) {
                remotes.add(name);
            }
        }
        return remotes;
    }

public List<GitRemote> listRemoteDetails(Path directory) {
        if (directory == null) {
            return List.of();
        }
        GitOperationsBase.CommandResult result = base.readCommand(directory, "git", "config", "--get-regexp",
                "^remote\\..*\\.url$");
        if (result.error() != null) {
            return List.of();
        }
        LinkedHashMap<String, String> byName = new LinkedHashMap<>();
        for (String line : result.output().split("\\R")) {
            if (line.isBlank()) {
                continue;
            }
            int space = line.indexOf(' ');
            if (space <= 0) {
                continue;
            }
            String key = line.substring(0, space);
            if (!key.startsWith("remote.") || !key.endsWith(".url")) {
                continue;
            }
            String name = key.substring("remote.".length(), key.length() - ".url".length());
            if (!name.isBlank()) {
                byName.putIfAbsent(name, line.substring(space + 1).strip());
            }
        }
        List<GitRemote> remotes = new ArrayList<>();
        for (var entry : byName.entrySet()) {
            remotes.add(new GitRemote(entry.getKey(), entry.getValue()));
        }
        return remotes;
    }

public synchronized SwitchResult setRemoteUrl(Path directory, String name, String url) {
        if (directory == null || !Files.isDirectory(directory)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_UPDATE_FAILED);
        }
        if (!GitOperationsBase.isValidRemoteName(name)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_INVALID);
        }
        if (!GitOperationsBase.isValidRemoteUrl(url)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_URL_INVALID);
        }
        if (!listRemotes(directory).contains(name)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_NOT_FOUND);
        }
        SwitchResult result = base.branches().runGit(directory, I18nKeys.UI_GIT_REMOTE_UPDATE_FAILED,
                I18nKeys.UI_GIT_SWITCH_TIMEOUT, GitOperationsBase.SWITCH_TIMEOUT_SECONDS,
                "remote", "set-url", name, url.strip());
        AppLog.info(LogChannel.GIT, "remote_set_url name={0} ok={1}", name, result.ok());
        return result;
    }

public synchronized SwitchResult renameRemote(Path directory, String oldName, String newName) {
        if (directory == null || !Files.isDirectory(directory)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_RENAME_FAILED);
        }
        if (!GitOperationsBase.isValidRemoteName(oldName) || !GitOperationsBase.isValidRemoteName(newName)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_INVALID);
        }
        List<String> existing = listRemotes(directory);
        if (!existing.contains(oldName)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_NOT_FOUND);
        }
        if (existing.contains(newName)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_EXISTS);
        }
        SwitchResult result = base.branches().runGit(directory, I18nKeys.UI_GIT_REMOTE_RENAME_FAILED,
                I18nKeys.UI_GIT_SWITCH_TIMEOUT, GitOperationsBase.SWITCH_TIMEOUT_SECONDS,
                "remote", "rename", oldName, newName);
        AppLog.info(LogChannel.GIT, "remote_rename from={0} to={1} ok={2}",
                oldName, newName, result.ok());
        return result;
    }

public synchronized SwitchResult removeRemote(Path directory, String name) {
        if (directory == null || !Files.isDirectory(directory)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_REMOVE_FAILED);
        }
        if (!GitOperationsBase.isValidRemoteName(name)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_INVALID);
        }
        if (!listRemotes(directory).contains(name)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_NOT_FOUND);
        }
        SwitchResult result = base.branches().runGit(directory, I18nKeys.UI_GIT_REMOTE_REMOVE_FAILED,
                I18nKeys.UI_GIT_SWITCH_TIMEOUT, GitOperationsBase.SWITCH_TIMEOUT_SECONDS,
                "remote", "remove", name);
        AppLog.info(LogChannel.GIT, "remote_remove name={0} ok={1}", name, result.ok());
        return result;
    }

public synchronized SyncResult fetchRemote(Path directory, String remote) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_REMOTE_SYNC_FAILED);
        }
        if (!GitOperationsBase.isValidRemoteName(remote) || !listRemotes(directory).contains(remote)) {
            return new SyncResult(false, "unknown remote", I18nKeys.UI_GIT_REMOTE_NOT_FOUND);
        }
        return base.sync(directory, "fetch", "git", "fetch", "--prune", remote);
    }

public synchronized SyncResult pullFrom(Path directory, String remote, String branch) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_REMOTE_SYNC_FAILED);
        }
        if (!GitOperationsBase.isValidRemoteName(remote) || !listRemotes(directory).contains(remote)) {
            return new SyncResult(false, "unknown remote", I18nKeys.UI_GIT_REMOTE_NOT_FOUND);
        }
        if (branch == null || !GitOperationsBase.isValidBranchName(branch)) {
            return new SyncResult(false, "invalid branch", I18nKeys.UI_GIT_BRANCH_INVALID);
        }
        return base.sync(directory, "pull", "git", "pull", "--no-edit", remote, branch);
    }

public synchronized SyncResult pushTo(Path directory, String remote, String branch,
                                          boolean setUpstream, boolean forceWithLease) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_REMOTE_SYNC_FAILED);
        }
        if (!GitOperationsBase.isValidRemoteName(remote) || !listRemotes(directory).contains(remote)) {
            return new SyncResult(false, "unknown remote", I18nKeys.UI_GIT_REMOTE_NOT_FOUND);
        }
        if (branch == null || !GitOperationsBase.isValidBranchName(branch)
                || !base.reads().listBranches(directory).contains(branch)) {
            return new SyncResult(false, "invalid local branch", I18nKeys.UI_GIT_BRANCH_INVALID);
        }
        List<String> command = new ArrayList<>(List.of("git", "push"));
        if (forceWithLease) {
            command.add("--force-with-lease");
        }
        if (setUpstream) {
            command.add("-u");
        }
        command.add(remote);
        command.add(branch);
        return base.sync(directory, forceWithLease ? "force-push" : "push",
                command.toArray(String[]::new));
    }

public synchronized SyncResult setUpstream(Path directory, String remote, String branch) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory", I18nKeys.UI_GIT_UPSTREAM_FAILED);
        }
        if (!GitOperationsBase.isValidRemoteName(remote) || !listRemotes(directory).contains(remote)) {
            return new SyncResult(false, "unknown remote", I18nKeys.UI_GIT_REMOTE_NOT_FOUND);
        }
        if (branch == null || !GitOperationsBase.isValidBranchName(branch)) {
            return new SyncResult(false, "invalid branch", I18nKeys.UI_GIT_BRANCH_INVALID);
        }
        String current = base.currentBranchName(directory);
        if (current == null || current.isBlank()) {
            return new SyncResult(false, "no current branch", I18nKeys.UI_GIT_UPSTREAM_FAILED);
        }
        GitOperationsBase.GitRun remoteRef = base.runForExit(directory, GitOperationsBase.TIMEOUT_SECONDS, "git", "rev-parse", "--verify",
                "-q", "refs/remotes/" + remote + "/" + branch);
        if (remoteRef == null || remoteRef.exit() != 0) {
            return new SyncResult(false, "remote branch not found",
                    I18nKeys.UI_GIT_UPSTREAM_REMOTE_BRANCH_MISSING);
        }
        SyncResult result = base.sync(directory, "set-upstream", "git", "branch",
                "--set-upstream-to=" + remote + "/" + branch, current);
        AppLog.info(LogChannel.GIT, "set_upstream branch={0} remote={1}/{2} ok={3}",
                current, remote, branch, result.ok());
        return result;
    }

public GitIdentity readIdentity(Path directory) {
        Path workdir = directory != null && Files.isDirectory(directory)
                ? directory : Path.of(".");
        boolean repo = directory != null && isRepository(directory);
        String globalName = configValue(workdir, "--global", "user.name");
        String globalEmail = configValue(workdir, "--global", "user.email");
        String localName = repo ? configValue(directory, "--local", "user.name") : "";
        String localEmail = repo ? configValue(directory, "--local", "user.email") : "";
        String effectiveName = repo ? configValue(directory, "--get", "user.name") : globalName;
        String effectiveEmail = repo ? configValue(directory, "--get", "user.email") : globalEmail;
        return new GitIdentity(globalName, globalEmail, localName, localEmail,
                effectiveName, effectiveEmail);
    }

public synchronized SyncResult saveIdentity(Path directory, boolean global,
                                                String name, String email) {
        if (!global && (directory == null || !Files.isDirectory(directory)
                || !isRepository(directory))) {
            return new SyncResult(false, "not a repository", I18nKeys.UI_GIT_IDENTITY_NO_REPO);
        }
        String cleanName = identityValue(name);
        String cleanEmail = identityValue(email);
        if (cleanName == null || cleanEmail == null) {
            return new SyncResult(false, "invalid identity",
                    I18nKeys.UI_GIT_IDENTITY_INVALID);
        }
        Path workdir = directory != null && Files.isDirectory(directory)
                ? directory : Path.of(".");
        String scope = global ? "--global" : "--local";
        for (String[] pair : new String[][] {{"user.name", cleanName}, {"user.email", cleanEmail}}) {
            String key = pair[0];
            String value = pair[1];
            String current = configValue(workdir, scope, key);
            if (value.isBlank()) {
                if (!current.isBlank()) {
                    SwitchResult unset = base.branches().runGit(workdir, I18nKeys.UI_GIT_IDENTITY_SAVE_FAILED,
                            I18nKeys.UI_GIT_SWITCH_TIMEOUT, GitOperationsBase.SWITCH_TIMEOUT_SECONDS,
                            "config", scope, "--unset-all", key);
                    if (!unset.ok()) {
                        return new SyncResult(false, unset.message(),
                                I18nKeys.UI_GIT_IDENTITY_SAVE_FAILED);
                    }
                }
            } else {
                SwitchResult set = base.branches().runGit(workdir, I18nKeys.UI_GIT_IDENTITY_SAVE_FAILED,
                        I18nKeys.UI_GIT_SWITCH_TIMEOUT, GitOperationsBase.SWITCH_TIMEOUT_SECONDS,
                        "config", scope, key, value);
                if (!set.ok()) {
                    return new SyncResult(false, set.message(),
                            I18nKeys.UI_GIT_IDENTITY_SAVE_FAILED);
                }
            }
        }
        AppLog.info(LogChannel.GIT, "identity_save scope={0} ok=true", scope);
        return new SyncResult(true, "");
    }

private String configValue(Path directory, String scope, String key) {
        List<String> command = new ArrayList<>(List.of("git", "config"));
        if ("--global".equals(scope) || "--local".equals(scope)) {
            command.add(scope);
        }
        command.add("--get");
        command.add(key);
        GitOperationsBase.CommandResult result = base.readCommand(directory, command.toArray(String[]::new));
        return result.error() == null ? result.output().strip() : "";
    }
public boolean isRepository(Path directory) {
        GitOperationsBase.GitRun run = base.runForExit(directory, GitOperationsBase.TIMEOUT_SECONDS, "git", "rev-parse", "--is-inside-work-tree");
        return run != null && run.exit() == 0;
    }

private static String identityValue(String value) {
        String text = value == null ? "" : value.strip();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch < 0x20 || ch == 0x7f) {
                return null;
            }
        }
        return text;
    }

public boolean hasUpstream(Path directory) {
        if (directory == null) {
            return false;
        }
        GitOperationsBase.GitRun run = base.runForExit(directory, GitOperationsBase.TIMEOUT_SECONDS, "git", "rev-parse", "--abbrev-ref",
                "--symbolic-full-name", "@{upstream}");
        return run != null && run.exit() == 0 && !run.output().isBlank();
    }

public String defaultPublishRemote(Path directory) {
        if (directory == null || !Files.isDirectory(directory)) {
            return "";
        }
        List<String> remotes = listRemotes(directory);
        if (remotes.isEmpty()) {
            return "";
        }
        String current = base.currentBranchName(directory);
        List<String> candidates = new ArrayList<>();
        if (!current.isBlank()) {
            candidates.add(current);
        }
        candidates.add("master");
        candidates.add("main");
        for (String branch : candidates) {
            String remote = configValue(directory, "", "branch." + branch + ".remote");
            if (!remote.isBlank() && remotes.contains(remote)) {
                return remote;
            }
        }
        if (remotes.contains("origin")) {
            return "origin";
        }
        return remotes.get(0);
    }

public boolean hasCommits(Path directory) {
        if (directory == null) {
            return false;
        }
        GitOperationsBase.GitRun run = base.runForExit(directory, GitOperationsBase.TIMEOUT_SECONDS, "git", "rev-parse", "--verify", "-q",
                "HEAD");
        return run != null && run.exit() == 0;
    }

public synchronized SwitchResult addRemote(Path directory, String name, String url) {
        if (directory == null || !Files.isDirectory(directory)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_ADD_FAILED);
        }
        if (!GitOperationsBase.isValidRemoteName(name)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_INVALID);
        }
        if (!GitOperationsBase.isValidRemoteUrl(url)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_URL_INVALID);
        }
        if (listRemotes(directory).contains(name)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_REMOTE_EXISTS);
        }
        SwitchResult result = base.branches().runGit(directory, I18nKeys.UI_GIT_REMOTE_ADD_FAILED,
                I18nKeys.UI_GIT_SWITCH_TIMEOUT, GitOperationsBase.SWITCH_TIMEOUT_SECONDS,
                "remote", "add", name, url.strip());
        AppLog.info(LogChannel.GIT, "remote_add name={0} ok={1}", name, result.ok());
        return result;
    }

    /**
     * 为手动输入的远端 URL 找到可复用的命名远端：地址已存在则直接返回其远端名，
     * 否则新增一个唯一命名的远端（无 {@code origin} 时用 {@code origin}，已有则从仓库名派生）。
     *
     * @param directory 仓库根
     * @param url       手动输入的远端 URL
     * @return 远端名；URL 非法或添加失败时返回空串
     */
    public synchronized String ensureRemoteForUrl(Path directory, String url) {
        if (directory == null || !Files.isDirectory(directory)
                || !GitOperationsBase.isValidRemoteUrl(url)) {
            return "";
        }
        String target = normalizeRemoteUrl(url);
        List<GitRemote> details = listRemoteDetails(directory);
        for (GitRemote remote : details) {
            if (normalizeRemoteUrl(remote.url()).equals(target)) {
                return remote.name();
            }
        }
        List<String> names = listRemotes(directory);
        String name = choosePublishRemoteName(names, target);
        SwitchResult added = addRemote(directory, name, target);
        return added.ok() ? name : "";
    }

    private static String normalizeRemoteUrl(String url) {
        String value = url == null ? "" : url.strip();
        while (value.endsWith("/") && !value.endsWith("://")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    private static String choosePublishRemoteName(List<String> names, String normalizedUrl) {
        if (!names.contains("origin")) {
            return "origin";
        }
        String base = normalizedUrl;
        int scheme = base.indexOf("://");
        if (scheme >= 0) {
            base = base.substring(scheme + 3);
        }
        if (base.endsWith(".git")) {
            base = base.substring(0, base.length() - 4);
        }
        int cut = Math.max(base.lastIndexOf('/'), base.lastIndexOf(':'));
        if (cut >= 0) {
            base = base.substring(cut + 1);
        }
        String candidate = base.replaceAll("[^A-Za-z0-9._-]+", "-");
        while (candidate.startsWith("-")) {
            candidate = candidate.substring(1);
        }
        if (candidate.isBlank() || !GitOperationsBase.isValidRemoteName(candidate)) {
            candidate = "remote";
        }
        boolean used = false;
        for (String existing : names) {
            if (existing.equals(candidate)) {
                used = true;
                break;
            }
        }
        if (!used) {
            return candidate;
        }
        for (int index = 2; ; index++) {
            String next = candidate + "-" + index;
            if (!names.contains(next)) {
                return next;
            }
        }
    }

public synchronized SyncResult pushWithUpstream(Path directory, String remote, String branch) {
        if (directory == null || !Files.isDirectory(directory)) {
            return new SyncResult(false, "not a directory");
        }
        if (!GitOperationsBase.isValidRemoteName(remote) || branch == null || !GitOperationsBase.isValidBranchName(branch)) {
            return new SyncResult(false, "invalid remote or branch");
        }
        if (!listRemotes(directory).contains(remote)) {
            return new SyncResult(false, "unknown remote: " + remote);
        }
        SyncResult result = base.sync(directory, "push", "git", "push", "-u", remote, branch);
        AppLog.info(LogChannel.GIT, "push_upstream remote={0} branch={1} ok={2}",
                remote, branch, result.ok());
        return result;
    }

public synchronized SyncResult publishBranch(Path directory, String remote, String url,
                                                String branch) {
        if (url != null && !url.isBlank()) {
            SwitchResult added = addRemote(directory, remote, url);
            if (!added.ok()) {
                return new SyncResult(false, added.message().isBlank()
                        ? "remote add failed" : added.message());
            }
        }
        return pushWithUpstream(directory, remote, branch);
    }

public synchronized SwitchResult storeCredential(Path directory, String url,
                                                    String username, String password) {
        if (directory == null || !Files.isDirectory(directory)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_CREDENTIAL_FAILED);
        }
        CredentialTarget target = GitOperationsBase.credentialTarget(url);
        if (target == null) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_CREDENTIAL_UNSUPPORTED);
        }
        String user = username == null ? "" : username.strip();
        if (!GitOperationsBase.isValidCredentialUsername(user) || !GitOperationsBase.isValidCredentialPassword(password)) {
            return GitOperationsBase.failure(I18nKeys.UI_GIT_CREDENTIAL_INVALID);
        }
        if (!hasCredentialHelper(directory)) {
            // 本机没有任何凭据助手：像原生 `git config credential.helper store` 一样只给当前仓库启用明文落盘。
            SwitchResult configured = base.branches().runGit(directory, I18nKeys.UI_GIT_CREDENTIAL_FAILED,
                    I18nKeys.UI_GIT_SWITCH_TIMEOUT, GitOperationsBase.SWITCH_TIMEOUT_SECONDS,
                    "config", "--local", "credential.helper", "store");
            if (!configured.ok()) {
                return configured;
            }
            AppLog.info(LogChannel.GIT, "credential_helper_enabled helper=store");
        }
        SwitchResult stored = credentialCommand(directory, "approve", target, user, password);
        AppLog.info(LogChannel.GIT, "credential_store host={0} ok={1}",
                target.host(), stored.ok());
        return stored;
    }

public synchronized void rejectCredential(Path directory, String url, String username,
                                              String password) {
        CredentialTarget target = GitOperationsBase.credentialTarget(url);
        if (directory == null || !Files.isDirectory(directory) || target == null
                || !GitOperationsBase.isValidCredentialUsername(username)) {
            return;
        }
        SwitchResult erasure = credentialCommand(directory, "reject", target,
                username.strip(), password == null ? "" : password);
        AppLog.info(LogChannel.GIT, "credential_reject host={0} ok={1}",
                target.host(), erasure.ok());
    }

private boolean hasCredentialHelper(Path directory) {
        GitOperationsBase.CommandResult helpers = base.readCommand(directory, "git", "config", "--get-all",
                "credential.helper");
        return helpers.error() == null && !helpers.output().isBlank();
    }

private SwitchResult credentialCommand(Path directory, String action,
                                                   CredentialTarget target, String username,
                                                   String password) {
        List<String> lines = new ArrayList<>();
        lines.add("protocol=" + target.protocol());
        lines.add("host=" + target.host());
        if (!target.port().isEmpty()) {
            lines.add("port=" + target.port());
        }
        lines.add("username=" + username);
        lines.add("password=" + password);
        lines.add("");
        byte[] input = (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8);
        ProcessBuilder builder = new ProcessBuilder(base.gitExecutable(), "credential", action);
        builder.directory(directory.toFile());
        builder.redirectErrorStream(true);
        builder.environment().put("GIT_TERMINAL_PROMPT", "0");
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            return new SwitchResult(false, String.valueOf(e.getMessage()),
                    I18nKeys.UI_GIT_CREDENTIAL_FAILED);
        }
        try (var stdin = process.getOutputStream()) {
            stdin.write(input);
            stdin.flush();
        } catch (IOException ignored) {
            // 进程提前退出时写管道会失败；结果以退出码与输出为准。
        }
        StringBuffer output = new StringBuffer();
        Thread reader = Thread.ofVirtual().start(() -> {
            try (var stream = process.inputReader(StandardCharsets.UTF_8)) {
                char[] buffer = new char[1024];
                int count;
                while ((count = stream.read(buffer)) != -1) {
                    int remaining = Math.max(0, 4096 - output.length());
                    output.append(buffer, 0, Math.min(count, remaining));
                }
            } catch (IOException ignored) {
                // 超时销毁进程会关闭流；结果由调用线程报告。
            }
        });
        try {
            if (!process.waitFor(GitOperationsBase.SWITCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                reader.join(1000);
                return new SwitchResult(false, "git credential timed out",
                        I18nKeys.UI_GIT_CREDENTIAL_FAILED);
            }
            reader.join(1000);
            String message = output.toString().strip();
            boolean ok = process.exitValue() == 0;
            return new SwitchResult(ok, message, ok ? "" : I18nKeys.UI_GIT_CREDENTIAL_FAILED);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return new SwitchResult(false, "git credential interrupted",
                    I18nKeys.UI_GIT_CREDENTIAL_FAILED);
        }
    }

public String remoteUrl(Path directory, String remote) {
        if (directory == null || !GitOperationsBase.isValidRemoteName(remote)) {
            return "";
        }
        GitOperationsBase.CommandResult result = base.readCommand(directory, "git", "remote", "get-url", remote);
        return result.error() == null ? result.output().strip() : "";
    }

public boolean hasCommitIdentity(Path directory) {
        if (directory == null) {
            return false;
        }
        GitOperationsBase.CommandResult name = base.readCommand(directory, "git", "config", "--get", "user.name");
        GitOperationsBase.CommandResult mail = base.readCommand(directory, "git", "config", "--get", "user.email");
        return name.error() == null && !name.output().isBlank()
                && mail.error() == null && !mail.output().isBlank();
    }

}
