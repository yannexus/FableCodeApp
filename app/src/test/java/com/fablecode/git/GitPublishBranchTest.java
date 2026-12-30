package com.fablecode.git;

import com.fablecode.i18n.I18nKeys;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 临时真实仓库验证「推送并绑定 upstream」：首次推送（无远端 / 有远端无 upstream）能否补齐。
 */
class GitPublishBranchTest {

    /** 本地仓库。 */
    @TempDir
    Path root;

    /** 充当远端的裸仓库。 */
    @TempDir
    Path bare;

    /** 待测服务。 */
    private final GitService service = new GitService();

    /** 准备一个有一个提交但没有远端的本地仓库。 */
    @BeforeEach
    void prepare() throws Exception {
        git(root, "init", "-b", "main");
        git(root, "config", "user.name", "Publish test");
        git(root, "config", "user.email", "test@example.invalid");
        git(root, "config", "commit.gpgsign", "false");
        Files.writeString(root.resolve("file.txt"), "hello\n");
        git(root, "add", "file.txt");
        git(root, "commit", "-m", "first");
    }

    /** 没有上游时「待推送」不能恒为 0：数不在任何远端分支上的本地提交。 */
    @Test
    void countsUnpushedCommitsWithoutUpstream() throws Exception {
        GitStatus local = service.readStatus(root);
        assertEquals("main", local.branch());
        assertEquals(1, local.ahead(), "没有远端时，本地提交都应算待推送");
        assertEquals(0, local.behind());

        initBare();
        assertTrue(service.publishBranch(root, "origin", bare.toUri().toString(), "main").ok());
        assertEquals(0, service.readStatus(root).ahead(), "推送并绑定 upstream 后归零");

        Files.writeString(root.resolve("file.txt"), "second\n");
        git(root, "add", "file.txt");
        git(root, "commit", "-m", "second");
        GitStatus tracked = service.readStatus(root);
        assertEquals(1, tracked.ahead(), "有 upstream 时仍用 status 的 ahead");
        assertEquals(0, tracked.behind());

        // 新建一条没有 upstream 的分支：main 尚未推送的提交也算在它的待推送里。
        git(root, "switch", "-c", "topic", "--no-track");
        assertEquals(1, service.readStatus(root).ahead(), "main 还没推送的提交还没到任何远端分支");
        Files.writeString(root.resolve("topic.txt"), "topic\n");
        git(root, "add", "topic.txt");
        git(root, "commit", "-m", "topic");
        assertEquals(2, service.readStatus(root).ahead(), "topic 自己的提交 + main 未推送的提交");
    }

    /** 无 upstream 但存在同名远程分支：即使 remote 领先，也必须能算出可更新数。 */
    @Test
    void countsBehindRemoteBranchWithoutUpstream() throws Exception {
        initBare();
        git(root, "remote", "add", "origin", bare.toUri().toString());
        // 模拟命令行 push 没带 -u：远端有 main，本地分支却没有跟踪配置。
        git(root, "push", "origin", "main");
        assertFalse(service.hasUpstream(root));
        Files.writeString(root.resolve("file.txt"), "remote-second\n");
        git(root, "add", "file.txt");
        git(root, "commit", "-m", "second");
        git(root, "push", "origin", "main");
        git(root, "reset", "--hard", "HEAD~1");
        git(root, "fetch", "origin");

        GitStatus behind = service.readStatus(root);
        assertEquals("main", behind.branch());
        assertEquals(0, behind.ahead());
        assertEquals(1, behind.behind(), "同名 origin/main 领先 1 个提交，可更新数不能是 0");

        // 本地再分叉一条提交：按同名远程分支同时算出领先与落后。
        Files.writeString(root.resolve("local.txt"), "local\n");
        git(root, "add", "local.txt");
        git(root, "commit", "-m", "local");
        GitStatus diverged = service.readStatus(root);
        assertEquals(1, diverged.ahead());
        assertEquals(1, diverged.behind());
    }

    /** 无 upstream 但同名远程分支落后时，Pull 自动补绑定并正常快进。 */
    @Test
    void pullBindsSameNameRemoteBranchWhenUpstreamMissing() throws Exception {
        initBare();
        git(root, "remote", "add", "origin", bare.toUri().toString());
        git(root, "push", "origin", "main");
        Files.writeString(root.resolve("file.txt"), "remote-second\n");
        git(root, "add", "file.txt");
        git(root, "commit", "-m", "second");
        git(root, "push", "origin", "main");
        git(root, "reset", "--hard", "HEAD~1");
        git(root, "fetch", "origin");
        assertFalse(service.hasUpstream(root), "前置条件：本地分支没有 upstream");
        assertEquals(1, service.readStatus(root).behind());

        GitService.SyncResult pulled = service.pull(root);
        assertTrue(pulled.ok(), pulled.message());
        assertTrue(service.hasUpstream(root), "Pull 后应补上 origin/main 跟踪关系");
        assertEquals(0, service.readStatus(root).behind());
        assertEquals("remote-second", Files.readString(root.resolve("file.txt")).strip());
    }

    /** 空仓库（还没提交）待推送为 0，HEAD 不存在不能报错。 */
    @Test
    void unbornBranchHasZeroAhead(@TempDir Path empty) throws Exception {
        git(empty, "init", "-b", "main");
        GitStatus status = service.readStatus(empty);
        assertNull(status.error());
        assertEquals("main", status.branch());
        assertEquals(0, status.ahead());
        assertEquals(0, status.behind());
    }

    /** 空分支（还没提交）的 status 行解析成真实分支名，不是 "No"。 */
    @Test
    void parsesUnbornBranchHeader() {
        assertEquals("master", GitService.parseBranch("## No commits yet on master"));
        assertEquals("main", GitService.parseBranch("## Initial commit on main"));
        assertEquals("main", GitService.parseBranch("## main...origin/main [ahead 1]"));
    }

    /** 新 init 的仓库：没有提交、没有远端、没有 upstream。 */
    @Test
    void freshRepositoryHasNoUpstreamAndNoCommits(@TempDir Path empty) throws Exception {
        git(empty, "init", "-b", "main");

        assertFalse(service.hasUpstream(empty));
        assertFalse(service.hasCommits(empty));
        assertTrue(service.listRemotes(empty).isEmpty());
        assertEquals("main", service.readStatus(empty).branch(), "空仓库也要读得出分支名");
    }

    /** 一个远端都没有：给 URL 就加为 origin，推上去并把 upstream 绑好。 */
    @Test
    void publishAddsRemoteAndSetsUpstream() throws Exception {
        initBare();

        GitService.SyncResult result = service.publishBranch(root, "origin",
            bare.toUri().toString(), "main");

        assertTrue(result.ok(), result.message());
        assertEquals(List.of("origin"), service.listRemotes(root));
        assertTrue(service.hasUpstream(root), "推送后必须绑上 upstream");
        // 远程真的收到了提交：上游分支列表里有 main。
        String refs = git(bare, "for-each-ref", "--format=%(refname)", "refs/heads");
        assertTrue(refs.contains("refs/heads/main"), refs);
        // 远端跟踪引用出现，分支浮层的远程分组才看得见。
        assertTrue(service.listRemoteBranches(root).contains("origin/main"),
            service.listRemoteBranches(root).toString());
    }

    /** 已配了远端但没有 upstream（命令行 remote add 过）：空 URL 直接 -u 推。 */
    @Test
    void publishUsesExistingRemoteWithoutUrl() throws Exception {
        initBare();
        git(root, "remote", "add", "upstream", bare.toUri().toString());

        GitService.SyncResult result = service.publishBranch(root, "upstream", "", "main");

        assertTrue(result.ok(), result.message());
        assertTrue(service.hasUpstream(root));
        assertTrue(service.listRemoteBranches(root).contains("upstream/main"));
    }

    /** 已有 origin 的新分支：直接同名 push -u 即可绑定 upstream（界面直推走的路径）。 */
    @Test
    void pushWithUpstreamBindsNewBranchToExistingOrigin() throws Exception {
        initBare();
        git(root, "remote", "add", "origin", bare.toUri().toString());
        git(root, "switch", "-c", "feature", "--no-track");
        Files.writeString(root.resolve("feature.txt"), "feature\n");
        git(root, "add", "feature.txt");
        git(root, "commit", "-m", "feature");
        assertFalse(service.hasUpstream(root), "前置条件：新分支没有 upstream");

        GitService.SyncResult result = service.pushWithUpstream(root, "origin", "feature");

        assertTrue(result.ok(), result.message());
        assertTrue(service.hasUpstream(root), "直推后应绑定 origin/feature");
        assertEquals("origin", git(root, "config", "--get", "branch.feature.remote"));
        assertEquals("refs/heads/feature", git(root, "config", "--get", "branch.feature.merge"));
        assertTrue(service.listRemoteBranches(root).contains("origin/feature"));
    }

    /** 新分支没有 upstream：默认远端沿用 master / main 配置的 remote，只绑当前分支。 */
    @Test
    void defaultPublishRemoteFollowsMasterRemoteForNewBranch() throws Exception {
        initBare();
        git(root, "remote", "add", "origin", bare.toUri().toString());
        git(root, "remote", "add", "upstream", bare.toUri().toString());
        git(root, "config", "branch.main.remote", "upstream");
        git(root, "config", "branch.main.merge", "refs/heads/main");
        git(root, "switch", "-c", "topic", "--no-track");
        assertFalse(service.hasUpstream(root));

        assertEquals("upstream", service.defaultPublishRemote(root));
        GitService.SyncResult result = service.publishBranch(root, "upstream", "", "topic");
        assertTrue(result.ok(), result.message());
        assertTrue(service.hasUpstream(root));
        assertTrue(service.listRemoteBranches(root).contains("upstream/topic"));
        assertEquals("upstream", git(root, "config", "--get", "branch.topic.remote"));
        assertEquals("refs/heads/topic", git(root, "config", "--get", "branch.topic.merge"));

        git(root, "config", "--unset", "branch.main.remote");
        git(root, "config", "--unset", "branch.main.merge");
        git(root, "config", "--unset", "branch.topic.remote");
        git(root, "config", "--unset", "branch.topic.merge");
        assertEquals("origin", service.defaultPublishRemote(root), "没有分支配置时回退 origin");
    }

    /** 不存在的远端名不推；分支为空或名字非法时拒绝。 */
    @Test
    void pushWithUpstreamRejectsUnknownRemoteOrBadName() {
        assertFalse(service.pushWithUpstream(root, "nope", "main").ok());
        assertFalse(service.pushWithUpstream(root, "origin", "").ok());
        assertFalse(service.pushWithUpstream(root, "origin", "bad name").ok());
    }

    /** 加远端：名校验挡住选项注入与空格，URL 校验挡住空串与带换行，重名拒绝。 */
    @Test
    void addRemoteValidatesNameUrlAndDuplicates() throws Exception {
        assertFalse(GitService.isValidRemoteName("-origin"));
        assertFalse(GitService.isValidRemoteName("a b"));
        assertFalse(GitService.isValidRemoteName(""));
        assertFalse(GitService.isValidRemoteUrl("  "));
        assertFalse(GitService.isValidRemoteUrl("https://x/y.git\nrm -rf"));
        assertFalse(GitService.isValidRemoteUrl("-oops"));
        assertTrue(GitService.isValidRemoteUrl("https://gitee.com/you/project.git"));
        assertTrue(GitService.isValidRemoteUrl("git@github.com:you/project.git"));

        assertEquals(I18nKeys.UI_GIT_REMOTE_INVALID,
            service.addRemote(root, "-bad", "https://example.invalid/r.git").messageKey());
        assertEquals(I18nKeys.UI_GIT_REMOTE_URL_INVALID,
            service.addRemote(root, "origin", " ").messageKey());

        assertTrue(service.addRemote(root, "origin", "https://example.invalid/r.git").ok());
        assertEquals(I18nKeys.UI_GIT_REMOTE_EXISTS,
            service.addRemote(root, "origin", "https://example.invalid/other.git").messageKey());
        assertEquals(List.of("origin"), service.listRemotes(root));
    }

    /** 手动填入与已有远端相同的 URL：复用现有远端名，不新增重复远端。 */
    @Test
    void ensureRemoteForUrlReusesExistingRemoteWithSameUrl() throws Exception {
        initBare();
        String url = bare.toUri().toString();
        assertTrue(service.addRemote(root, "origin", url).ok());
        assertEquals("origin", service.ensureRemoteForUrl(root, url));
        assertEquals(List.of("origin"), service.listRemotes(root));
        assertEquals("", service.ensureRemoteForUrl(root, "  "));
    }

    /** 手动填入不同于 origin 的 URL：新增唯一命名远端，不改 origin，且能 push -u 绑定该远端。 */
    @Test
    void ensureRemoteForUrlAddsUniqueRemoteForDifferentUrl(@TempDir Path otherBare) throws Exception {
        initBare();
        git(otherBare, "init", "--bare", "-b", "main");
        String originUrl = bare.toUri().toString();
        String otherUrl = otherBare.toUri().toString();
        assertTrue(service.addRemote(root, "origin", originUrl).ok());

        String remote = service.ensureRemoteForUrl(root, otherUrl);
        assertFalse(remote.isBlank());
        assertNotEquals("origin", remote, "不同地址不能覆盖或复用 origin");
        assertEquals(2, service.listRemotes(root).size());
        assertEquals(otherUrl.replaceAll("/+$", ""), service.remoteUrl(root, remote));
        assertEquals(originUrl, service.remoteUrl(root, "origin"),
            "master 的 origin 地址不能被改动");

        git(root, "switch", "-c", "feature", "--no-track");
        Files.writeString(root.resolve("feature.txt"), "feature\n");
        git(root, "add", "feature.txt");
        git(root, "commit", "-m", "feature");
        GitService.SyncResult result = service.pushWithUpstream(root, remote, "feature");
        assertTrue(result.ok(), result.message());
        assertEquals(remote, git(root, "config", "--get", "branch.feature.remote"));
        assertTrue(service.listRemoteBranches(root).contains(remote + "/feature"));
    }

    /** 用临时目录当裸仓库远端（不需要网络）。 */
    private void initBare() throws Exception {
        git(bare, "init", "--bare", "-b", "main");
    }

    /** 在指定 worktree 运行 git；超时或非零退出视为断言失败。 */
    private static String git(Path directory, String... args) throws Exception {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).directory(directory.toFile())
            .redirectErrorStream(true).start();
        assertTrue(process.waitFor(20, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        return output.strip();
    }
}