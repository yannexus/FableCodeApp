package com.fablecode.git;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 只读 diff：命令参数、二进制识别、无提交历史降级。
 */
class GitDiffTest {

    /** 临时仓库。 */
    @TempDir
    Path root;

    /** 修改未提交的文件：diff 里同时看到删除与新增行。 */
    @Test
    @Timeout(30)
    void readsWorktreeDiffAgainstHead() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "one\ntwo\n");
        git("add", "a.txt");
        git("-c", "commit.gpgsign=false", "commit", "-m", "base");
        Files.writeString(root.resolve("a.txt"), "one\nTWO\n");

        GitService.DiffResult result = new GitService().readDiff(root, "a.txt");
        assertTrue(result.available(), result.error());
        assertFalse(result.empty());
        assertTrue(result.text().contains("-two"), result.text());
        assertTrue(result.text().contains("+TWO"), result.text());
    }

    /** 已暂存的改动也要能看到：diff 的基准是 HEAD，而不是 index。 */
    @Test
    @Timeout(30)
    void includesStagedChanges() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "one\n");
        git("add", "a.txt");
        git("-c", "commit.gpgsign=false", "commit", "-m", "base");
        Files.writeString(root.resolve("a.txt"), "one\nstaged\n");
        git("add", "a.txt");

        GitService.DiffResult result = new GitService().readDiff(root, "a.txt");
        assertTrue(result.available(), result.error());
        assertTrue(result.text().contains("+staged"), result.text());
    }

    /** 未跟踪文件没有 diff，交给调用方合成「全部新增」。 */
    @Test
    @Timeout(30)
    void untrackedFileHasNoDiff() throws Exception {
        initRepo();
        Files.writeString(root.resolve("new.txt"), "hello\n");

        GitService.DiffResult result = new GitService().readDiff(root, "new.txt");
        assertTrue(result.available(), result.error());
        assertTrue(result.empty(), result.text());
    }

    /** 二进制文件只返回标记，不返回乱码文本。 */
    @Test
    @Timeout(30)
    void detectsBinaryDiff() throws Exception {
        initRepo();
        Path file = root.resolve("blob.bin");
        Files.write(file, new byte[] {0, 1, 2, 3});
        git("add", "blob.bin");
        git("-c", "commit.gpgsign=false", "commit", "-m", "base");
        Files.write(file, new byte[] {0, 1, 2, 9});

        GitService.DiffResult result = new GitService().readDiff(root, "blob.bin");
        assertTrue(result.available(), result.error());
        assertTrue(result.binary(), result.text());
    }

    /** 还没有任何提交时，降级为 index / 工作区，不能直接报错。 */
    @Test
    @Timeout(30)
    void fallsBackWhenHeadIsMissing() throws Exception {
        initRepo();
        Files.writeString(root.resolve("first.txt"), "first line\n");
        git("add", "first.txt");

        GitService.DiffResult result = new GitService().readDiff(root, "first.txt");
        assertTrue(result.available(), result.error());
        assertTrue(result.text().contains("+first line"), result.text());
    }

    /** 非仓库返回错误信息，不抛异常。 */
    @Test
    @Timeout(30)
    void reportsErrorOutsideRepository() {
        GitService.DiffResult result = new GitService().readDiff(root, "a.txt");
        assertFalse(result.available());
        assertNotNull(result.error());
        assertTrue(result.text().isEmpty());
        assertEquals("", result.text());
    }

    /** 建立仓库并配置提交身份。 */
    private void initRepo() throws Exception {
        git("init", "-b", "main");
        git("config", "user.name", "Diff test");
        git("config", "user.email", "diff@example.invalid");
    }

    /** 在临时仓库里执行 git 命令。 */
    private String git(String... args) throws Exception {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).directory(root.toFile())
                .redirectErrorStream(true).start();
        assertTrue(process.waitFor(10, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        return output;
    }
}