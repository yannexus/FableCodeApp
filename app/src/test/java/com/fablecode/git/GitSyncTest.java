package com.fablecode.git;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 手动 fetch / pull / merge：用真实本地裸仓库验证远端引用、快进与合并都能落盘。
 */
class GitSyncTest {

    /** 每例独立仓库，不接触开发工作区。 */
    @TempDir
    Path root;

    /** 待测服务。 */
    private final GitService service = new GitService();

    /** 裸远端。 */
    private Path remote;

    /** 本地工作副本。 */
    private Path local;

    /** 模拟另一台机器的工作副本。 */
    private Path peer;

    /** 建一个带初始提交的 remote + local + peer。 */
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

    /** 非仓库目录明确失败，不抛异常。 */
    @Test
    void nonRepositoryFails() {
        assertFalse(service.fetch(root).ok());
        assertFalse(service.pull(root).ok());
        assertFalse(service.merge(root).ok());
        assertFalse(service.commit(root, "msg").ok());
        assertFalse(service.push(root).ok());
    }

    /** Commit 自动暂存全部改动并提交，工作区随之干净。 */
    @Test
    void commitStagesAndCommitsAllChanges() throws Exception {
        Files.writeString(local.resolve("new.txt"), "new\n");
        GitService.SyncResult result = service.commit(local, "add new file");
        assertTrue(result.ok(), result.message());
        assertEquals("add new file", git(local, "log", "-1", "--pretty=%s").strip());
        assertEquals("", git(local, "status", "--porcelain"));
    }

    /** 空白提交信息直接拒绝，不产生任何提交。 */
    @Test
    void commitRejectsBlankMessage() throws Exception {
        Files.writeString(local.resolve("new.txt"), "new\n");
        assertFalse(service.commit(local, "  ").ok());
        // 空信息在暂存前就被拒绝：文件保持未跟踪，没有任何副作用。
        assertEquals("?? new.txt", git(local, "status", "--porcelain").strip());
    }

    /** Push 把本地提交推到上游，裸仓库可见。 */
    @Test
    void pushPublishesLocalCommitToUpstream() throws Exception {
        Files.writeString(local.resolve("pushed.txt"), "pushed\n");
        assertTrue(service.commit(local, "pushed").ok());
        var pushed = service.push(local);
        assertTrue(pushed.ok(), pushed.message());
        assertEquals("pushed", git(remote, "log", "-1", "--pretty=%s", "main").strip());
    }

    /** fetch 只更新引用；随后 pull 把远端提交带进工作区。 */
    @Test
    void fetchThenPullBringsRemoteCommit() throws Exception {
        Files.writeString(peer.resolve("pulled.txt"), "pulled\n");
        git(peer, "add", "pulled.txt");
        git(peer, "commit", "-m", "pulled");
        git(peer, "push", "origin", "main");

        assertTrue(service.fetch(local).ok());
        assertTrue(service.pull(local).ok());
        assertEquals("pulled\n", Files.readString(local.resolve("pulled.txt")));
    }

    /** fetch 后再 merge 上游：不自动 pull，合并仍把远端提交带进来。 */
    @Test
    void fetchThenMergeUpstream() throws Exception {
        Files.writeString(peer.resolve("merged.txt"), "merged\n");
        git(peer, "add", "merged.txt");
        git(peer, "commit", "-m", "merged");
        git(peer, "push", "origin", "main");

        assertTrue(service.fetch(local).ok());
        assertTrue(service.merge(local).ok());
        assertEquals("merged\n", Files.readString(local.resolve("merged.txt")));
    }

    /** 固定参数运行测试夹具命令；超时视为失败。 */
    private static String git(Path directory, String... args) throws Exception {
        var command = new java.util.ArrayList<String>();
        command.add("git");
        command.addAll(java.util.List.of(args));
        var process = new ProcessBuilder(command).directory(directory.toFile())
            .redirectErrorStream(true).start();
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        return output.strip();
    }

    /** 测试仓库统一身份与换行设置，避免依赖用户全局配置。 */
    private static void configure(Path directory) throws Exception {
        git(directory, "config", "user.name", "Sync test");
        git(directory, "config", "user.email", "test@example.invalid");
        git(directory, "config", "commit.gpgsign", "false");
        git(directory, "config", "core.autocrlf", "false");
        git(directory, "config", "pull.rebase", "false");
    }
}
