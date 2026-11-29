package com.fablecode.git;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 回滚：已跟踪文件退回 HEAD、已暂存新增文件删除、越界路径一律拒绝。
 *
 * <p>用真实 git 仓库跑（与 {@code GitSyncTest} 一致）：回滚的正确性取决于
 * {@code restore --staged} 与 {@code restore --worktree} 的执行顺序，桩实现测不出来。</p>
 */
class GitServiceRollbackTest {

    /** 每个用例独立的临时仓库。 */
    @TempDir
    Path root;

    /** 未暂存的修改：回滚后内容回到 HEAD，工作区干净。 */
    @Test
    void rollbackRestoresUnstagedModification() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "changed\n");
        assertEquals("M a.txt", porcelain());

        GitService service = new GitService();
        GitService.SyncResult result = service.rollback(root, List.of("a.txt"), List.of());

        assertTrue(result.ok(), "rollback should succeed: " + result.message());
        assertEquals("base\n", Files.readString(root.resolve("a.txt")));
        assertEquals("", porcelain(), "working tree should be clean after rollback");
    }

    /** 已暂存的修改：连暂存一起退回 HEAD（不是只回滚工作区）。 */
    @Test
    void rollbackDiscardsStagedModificationToo() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "changed\n");
        git("add", "a.txt");
        assertEquals("M  a.txt", porcelain());

        GitService.SyncResult result = new GitService().rollback(root, List.of("a.txt"), List.of());

        assertTrue(result.ok(), "rollback should succeed: " + result.message());
        assertEquals("base\n", Files.readString(root.resolve("a.txt")));
        assertEquals("", porcelain(), "staged change must be discarded as well");
    }

    /** 已暂存的新增文件：HEAD 里没有它，回滚等于取消暂存后删除。 */
    @Test
    void rollbackDeletesStagedNewFile() throws Exception {
        initRepo();
        Files.writeString(root.resolve("new.txt"), "brand new\n");
        git("add", "new.txt");
        assertEquals("A  new.txt", porcelain());

        GitService.SyncResult result = new GitService().rollback(root, List.of(), List.of("new.txt"));

        assertTrue(result.ok(), "rollback should succeed: " + result.message());
        assertFalse(Files.exists(root.resolve("new.txt")), "staged new file should be removed");
        assertEquals("", porcelain(), "index should no longer contain the file");
    }

    /** 工作区被删掉的文件：回滚把它从索引恢复出来。 */
    @Test
    void rollbackRestoresDeletedFile() throws Exception {
        initRepo();
        Files.delete(root.resolve("a.txt"));
        assertEquals("D a.txt", porcelain());

        GitService.SyncResult result = new GitService().rollback(root, List.of("a.txt"), List.of());

        assertTrue(result.ok(), "rollback should succeed: " + result.message());
        assertEquals("base\n", Files.readString(root.resolve("a.txt")));
    }

    /** 越界路径不进 git 也不删文件：删除是不可逆操作，只认仓库内路径。 */
    @Test
    void rejectsPathsOutsideRepository() throws Exception {
        initRepo();
        Path outside = root.getParent().resolve("outside-" + System.nanoTime() + ".txt");
        Files.writeString(outside, "keep me\n");
        try {
            GitService.SyncResult result = new GitService().rollback(root,
                    List.of("../" + outside.getFileName()), List.of("../" + outside.getFileName()));

            assertFalse(result.ok(), "escaping path should be rejected");
            assertTrue(Files.exists(outside), "file outside the repo must not be deleted");
        } finally {
            Files.deleteIfExists(outside);
        }
    }

    /** 空选择直接失败，不执行任何命令。 */
    @Test
    void emptySelectionFails() {
        GitService.SyncResult result = new GitService().rollback(root, List.of(), List.of());
        assertFalse(result.ok());
    }

    /** 建一个有一个提交的仓库。 */
    private void initRepo() throws Exception {
        git("init", "-b", "main");
        git("config", "user.name", "Rollback test");
        git("config", "user.email", "test@example.invalid");
        git("config", "commit.gpgsign", "false");
        git("config", "core.autocrlf", "false");
        Files.writeString(root.resolve("a.txt"), "base\n");
        git("add", "a.txt");
        git("commit", "-m", "base");
    }

    /** 当前 {@code git status --porcelain} 输出（去掉末尾换行）。 */
    private String porcelain() throws Exception {
        return git("status", "--porcelain").strip();
    }

    /** 执行一条 git 命令，返回合并输出。 */
    private String git(String... args) throws Exception {
        var command = new java.util.ArrayList<String>();
        command.add("git");
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
            .directory(root.toFile())
            .redirectErrorStream(true)
            .start();
        String output = new String(process.getInputStream().readAllBytes(),
            java.nio.charset.StandardCharsets.UTF_8);
        int exit = process.waitFor();
        if (exit != 0) {
            throw new IllegalStateException("git " + String.join(" ", args) + " failed: " + output);
        }
        return output;
    }
}