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