package com.fablecode.git;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/** 验证只读 Git 命令在输出超过系统管道容量时仍可完整返回。 */
class GitReadStatusTest {
    /** 隔离仓库，不修改开发工作区。 */
    @TempDir Path root;

    /** 大量未跟踪文件输出不能因先 waitFor 后读取而超时。 */
    @Test @Timeout(30)
    void drainsLargeStatusOutput() throws Exception {
        git("init", "-b", "main");
        for (int index = 0; index < 1200; index++) {
            Files.writeString(root.resolve("file-" + index + "-" + "x".repeat(100) + ".txt"), "test");
        }
        GitStatus status = new GitService().readStatus(root);
        assertNull(status.error());
        assertFalse(status.clean());
        assertEquals(1200, status.changes().size());
    }

    /** 大量本地分支输出必须完整读取，而不是管道阻塞后返回空表。 */
    @Test @Timeout(30)
    void drainsLargeBranchOutput() throws Exception {
        git("init", "-b", "main");
        git("config", "user.name", "Read test");
        git("config", "user.email", "test@example.invalid");
        git("-c", "commit.gpgsign=false", "commit", "--allow-empty", "-m", "base");
        String head = git("rev-parse", "HEAD").strip();
        Path refs = root.resolve(".git/refs/heads");
        for (int index = 0; index < 1200; index++) {
            Files.writeString(refs.resolve("branch-" + index + "-" + "x".repeat(100)), head + "\n");
        }
        assertEquals(1201, new GitService().listBranches(root).size());
    }

    /** 非仓库返回诊断信息，stderr 不得混入状态正文。 */
    @Test void nonRepositoryHasError() {
        GitStatus status = new GitService().readStatus(root);
        assertNotNull(status.error());
        assertTrue(status.changes().isEmpty());
        assertTrue(new GitService().listBranches(root).isEmpty());
    }

    /** 夹具命令输出很小；独立限定运行时间。 */
    private String git(String... args) throws Exception {
        var command = new java.util.ArrayList<String>();
        command.add("git");
        command.addAll(java.util.List.of(args));
        Process process = new ProcessBuilder(command).directory(root.toFile()).redirectErrorStream(true).start();
        assertTrue(process.waitFor(10, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        return output;
    }
}
