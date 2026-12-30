package com.fablecode.git;

import com.fablecode.i18n.I18nKeys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 远端管理、指定远端同步、upstream 与提交身份（GIT_PLAN M3）。
 */
class GitRemoteConfigTest {

    @TempDir
    Path root;

    private final GitService service = new GitService();
    private Path remote;
    private Path local;
    private Path peer;

    @BeforeEach
    void prepare() throws Exception {
        remote = root.resolve("remote.git");
        local = root.resolve("local");
        peer = root.resolve("peer");
        git(root, "init", "--bare", "-b", "main", "remote.git");
        Files.createDirectories(local);
        git(local, "init", "-b", "main");
        configure(local);
        Files.writeString(local.resolve("base.txt"), "base\n");
        git(local, "add", "base.txt");
        git(local, "commit", "-m", "base");
        git(local, "remote", "add", "origin", remote.toString());
        git(local, "push", "-u", "origin", "main");
        git(root, "clone", remote.toString(), "peer");
        configure(peer);
    }

    @Test
    void remoteCrudUpdatesConfiguration() throws Exception {
        List<GitRemote> before = service.listRemoteDetails(local);
        assertEquals(1, before.size());
        assertEquals("origin", before.get(0).name());
        assertEquals(remote.toString(), before.get(0).url());

        assertTrue(service.addRemote(local, "backup", "https://example.invalid/a.git").ok());
        assertEquals(2, service.listRemoteDetails(local).size());

        assertTrue(service.setRemoteUrl(local, "backup",
                "https://example.invalid/b.git").ok());
        assertEquals("https://example.invalid/b.git", service.remoteUrl(local, "backup"));

        assertTrue(service.renameRemote(local, "backup", "mirror").ok());
        assertTrue(service.listRemotes(local).contains("mirror"));
        assertFalse(service.listRemotes(local).contains("backup"));

        assertTrue(service.removeRemote(local, "mirror").ok());
        assertEquals(List.of("origin"), service.listRemotes(local));
    }

    @Test
    void remoteCrudValidatesNamesAndExistence() {
        assertEquals(I18nKeys.UI_GIT_REMOTE_INVALID,
                service.setRemoteUrl(local, "bad name", "https://x.invalid/r.git").messageKey());
        assertEquals(I18nKeys.UI_GIT_REMOTE_URL_INVALID,
                service.setRemoteUrl(local, "origin", "bad url").messageKey());
        assertEquals(I18nKeys.UI_GIT_REMOTE_NOT_FOUND,
                service.setRemoteUrl(local, "missing", "https://x.invalid/r.git").messageKey());
        assertEquals(I18nKeys.UI_GIT_REMOTE_NOT_FOUND,
                service.renameRemote(local, "missing", "next").messageKey());
        assertEquals(I18nKeys.UI_GIT_REMOTE_EXISTS,
                service.renameRemote(local, "origin", "origin").messageKey());
        assertEquals(I18nKeys.UI_GIT_REMOTE_NOT_FOUND,
                service.removeRemote(local, "missing").messageKey());
    }

    @Test
    void fetchRemoteAndPullFromSelectedRemoteBranch() throws Exception {
        Files.writeString(peer.resolve("pulled.txt"), "pulled\n");
        git(peer, "add", "pulled.txt");
        git(peer, "commit", "-m", "peer change");
        git(peer, "push", "origin", "main");

        assertTrue(service.fetchRemote(local, "origin").ok());
        assertTrue(service.pullFrom(local, "origin", "main").ok());
        assertEquals("pulled\n", Files.readString(local.resolve("pulled.txt")));
    }

    @Test
    void fetchRemoteAfterAddCreatesTrackingRefsForNewRemote() throws Exception {
        Path backup = root.resolve("backup.git");
        git(root, "init", "--bare", "-b", "main", "backup.git");
        Path publisher = root.resolve("publisher");
        git(root, "init", "-b", "main", "publisher");
        configure(publisher);
        Files.writeString(publisher.resolve("feature.txt"), "feature\n");
        git(publisher, "add", "feature.txt");
        git(publisher, "commit", "-m", "feature");
        git(publisher, "remote", "add", "origin", backup.toString());
        git(publisher, "push", "origin", "main:feature");

        assertTrue(service.addRemote(local, "backup", backup.toString()).ok());
        GitService.SyncResult fetched = service.fetchRemote(local, "backup");
        assertTrue(fetched.ok(), fetched.message());
        assertEquals("refs/remotes/backup/feature",
            git(local, "for-each-ref", "--format=%(refname)", "refs/remotes/backup").strip());
    }

    @Test
    void failedFetchAfterAddKeepsRemoteConfigured() throws Exception {
        String missing = root.resolve("missing.git").toUri().toString();
        assertTrue(service.addRemote(local, "broken", missing).ok());
        GitService.SyncResult fetched = service.fetchRemote(local, "broken");
        assertFalse(fetched.ok(), "fetching a missing repository should fail");
        assertTrue(service.listRemotes(local).contains("broken"),
            "failed fetch must not remove the saved remote");
    }

    @Test
    void pushToSelectedRemoteBranchAndSetUpstream() throws Exception {
        git(local, "checkout", "-b", "feature");
        Files.writeString(local.resolve("feature.txt"), "feature\n");
        git(local, "add", "feature.txt");
        git(local, "commit", "-m", "feature");

        assertTrue(service.pushTo(local, "origin", "feature", true, false).ok());
        assertTrue(service.hasUpstream(local));
        assertEquals("feature", git(remote, "log", "-1", "--pretty=%s", "feature").strip());

        git(local, "checkout", "main");
        assertFalse(service.hasUpstream(local) && service.readStatus(local).branch().equals("feature"));
        assertTrue(service.fetchRemote(local, "origin").ok());
        assertTrue(service.setUpstream(local, "origin", "main").ok());
        assertEquals("origin/main", git(local, "rev-parse", "--abbrev-ref",
                "--symbolic-full-name", "@{upstream}").strip());
    }

    @Test
    void forcePushWithLeaseRejectsStaleRemote() throws Exception {
        Files.writeString(local.resolve("local.txt"), "local\n");
        git(local, "add", "local.txt");
        git(local, "commit", "-m", "local");
        Files.writeString(peer.resolve("peer.txt"), "peer\n");
        git(peer, "add", "peer.txt");
        git(peer, "commit", "-m", "peer");
        git(peer, "push", "origin", "main");

        GitService.SyncResult rejected = service.pushTo(local, "origin", "main", false, true);
        assertFalse(rejected.ok(), "stale lease must reject force push");
        assertEquals("peer", git(remote, "log", "-1", "--pretty=%s", "main").strip());

        // 同步远端后再 force-with-lease 才能看到远端最新值并成功覆盖。
        assertTrue(service.fetchRemote(local, "origin").ok());
        GitService.SyncResult accepted = service.pushTo(local, "origin", "main", false, true);
        assertTrue(accepted.ok(), accepted.message());
        assertEquals("local", git(remote, "log", "-1", "--pretty=%s", "main").strip());
    }

    @Test
    void upstreamMissingRemoteBranchReturnsKey() {
        GitService.SyncResult result = service.setUpstream(local, "origin", "missing");
        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_UPSTREAM_REMOTE_BRANCH_MISSING, result.messageKey());
        assertEquals(I18nKeys.UI_GIT_REMOTE_NOT_FOUND,
                service.fetchRemote(local, "missing").messageKey());
        assertEquals(I18nKeys.UI_GIT_REMOTE_NOT_FOUND,
                service.pullFrom(local, "missing", "main").messageKey());
        assertEquals(I18nKeys.UI_GIT_BRANCH_INVALID,
                service.pushTo(local, "origin", "does-not-exist", false, false).messageKey());
    }

    @Test
    void localIdentitySavesAndClears() {
        assertTrue(service.saveIdentity(local, false, "Local Name", "local@example.invalid").ok());
        GitIdentity saved = service.readIdentity(local);
        assertEquals("Local Name", saved.localName());
        assertEquals("local@example.invalid", saved.localEmail());
        assertEquals("Local Name", saved.effectiveName());
        assertEquals("local@example.invalid", saved.effectiveEmail());

        assertTrue(service.saveIdentity(local, false, "", "").ok());
        GitIdentity cleared = service.readIdentity(local);
        assertEquals("", cleared.localName());
        assertEquals("", cleared.localEmail());

        GitService.SyncResult invalid = service.saveIdentity(local, false, "bad\nname", "a@b.c");
        assertEquals(I18nKeys.UI_GIT_IDENTITY_INVALID, invalid.messageKey());
        GitService.SyncResult noRepo = service.saveIdentity(root, false, "A", "a@b.c");
        assertEquals(I18nKeys.UI_GIT_IDENTITY_NO_REPO, noRepo.messageKey());
    }

    private static String git(Path directory, String... args) throws Exception {
        var command = new java.util.ArrayList<String>();
        command.add("git");
        command.addAll(List.of(args));
        var process = new ProcessBuilder(command).directory(directory.toFile())
                .redirectErrorStream(true).start();
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        return output.strip();
    }

    private static void configure(Path directory) throws Exception {
        git(directory, "config", "user.name", "Remote test");
        git(directory, "config", "user.email", "test@example.invalid");
        git(directory, "config", "commit.gpgsign", "false");
        git(directory, "config", "core.autocrlf", "false");
        git(directory, "config", "pull.rebase", "false");
    }
}