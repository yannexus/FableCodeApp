package com.fablecode.git;

import com.fablecode.i18n.I18nKeys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 暂存区、只提交暂存区、Amend 与撤销最近提交（GIT_PLAN M1）。
 *
 * <p>用真实 git 仓库跑：工作区 / 暂存区 / HEAD 三者之间的状态迁移只能由真实 git 验证。</p>
 */
class GitStageCommitTest {

    /** 每个用例独立的临时仓库。 */
    @TempDir
    Path root;

    /** 单文件暂存只影响选中文件，未选中的留在工作区。 */
    @Test
    void stageStagesSelectedFileOnly() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "changed a\n");
        Files.writeString(root.resolve("b.txt"), "changed b\n");

        GitService.SyncResult result = service().stage(root, List.of("a.txt"));

        assertTrue(result.ok(), "stage should succeed: " + result.message());
        assertEquals("M  a.txt\n M b.txt", porcelain(), "only a.txt should be staged");
    }

    /** 取消暂存把文件退回工作区，内容保持不变。 */
    @Test
    void unstageMovesFileBackToWorktree() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "changed a\n");
        git("add", "a.txt");
        assertEquals("M  a.txt", porcelain());

        GitService.SyncResult result = service().unstage(root, List.of("a.txt"));

        assertTrue(result.ok(), "unstage should succeed: " + result.message());
        assertEquals(" M a.txt", porcelain());
        assertEquals("changed a\n", Files.readString(root.resolve("a.txt")));
    }

    /** 全部暂存覆盖修改、删除与未跟踪文件，但不碰未选中的已暂存文件。 */
    @Test
    void stageAllStagesModifiedDeletedAndUntracked() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "changed a\n");
        Files.delete(root.resolve("b.txt"));
        Files.writeString(root.resolve("c.txt"), "new file\n");

        GitService.SyncResult result = service().stageAll(root);

        assertTrue(result.ok(), "stageAll should succeed: " + result.message());
        String status = porcelain();
        assertTrue(status.contains("M  a.txt"), "modified file should be staged: " + status);
        assertTrue(status.contains("D  b.txt"), "deleted file should be staged: " + status);
        assertTrue(status.contains("A  c.txt"), "untracked file should be staged: " + status);
    }

    /** 选中文件一开始就在暂存区时，全部暂存不应重复或报错。 */
    @Test
    void stageAllSkipsFilesAlreadyFullyStaged() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "changed a\n");
        git("add", "a.txt");

        GitService.SyncResult result = service().stageAll(root);

        assertFalse(result.ok(), "nothing left to stage should fail explicitly");
        assertEquals("M  a.txt", porcelain());
    }

    /** 无提交仓库也能取消暂存：restore --staged 失败时回退到 rm --cached。 */
    @Test
    void unstageAllClearsIndexEvenWithoutHead() throws Exception {
        initEmptyRepo();
        Files.writeString(root.resolve("a.txt"), "first\n");
        assertTrue(service().stage(root, List.of("a.txt")).ok());
        assertEquals("A  a.txt", porcelain());

        GitService.SyncResult result = service().unstageAll(root);

        assertTrue(result.ok(), "unstageAll should succeed without HEAD: " + result.message());
        assertEquals("?? a.txt", porcelain());
        assertEquals("first\n", Files.readString(root.resolve("a.txt")));
    }

    /** 全部取消暂存清空整个索引。 */
    @Test
    void unstageAllClearsEveryStagedPath() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "changed a\n");
        Files.writeString(root.resolve("b.txt"), "changed b\n");
        git("add", "a.txt", "b.txt");

        GitService.SyncResult result = service().unstageAll(root);

        assertTrue(result.ok(), "unstageAll should succeed: " + result.message());
        assertEquals(" M a.txt\n M b.txt", porcelain());
    }

    /** 冲突文件不能被单文件暂存（否则等于悄悄把冲突标记标记为已解决）。 */
    @Test
    void stageExcludesConflictFiles() throws Exception {
        initConflictRepo();
        assertEquals("UU a.txt", porcelain());

        GitService.SyncResult result = service().stage(root, List.of("a.txt"));

        assertFalse(result.ok(), "conflict-only stage must be refused");
        assertEquals("UU a.txt", porcelain(), "conflict entry must remain unmerged");
    }

    /** 混合选择时：正常文件照常暂存，冲突文件被跳过且保持未合并。 */
    @Test
    void stageSkipsConflictsButStagesOtherFiles() throws Exception {
        initConflictRepo();
        Files.writeString(root.resolve("c.txt"), "new file\n");

        GitService.SyncResult result = service().stage(root, List.of("a.txt", "c.txt"));

        assertTrue(result.ok(), "non-conflicting file should still be staged: " + result.message());
        String status = porcelain();
        assertTrue(status.contains("UU a.txt"), "conflict entry must remain unmerged: " + status);
        assertTrue(status.contains("A  c.txt"), "c.txt should be staged: " + status);
    }

    /** 全部暂存和全部取消暂存都不触碰冲突文件。 */
    @Test
    void stageAllAndUnstageAllLeaveConflictsAlone() throws Exception {
        initConflictRepo();
        Files.writeString(root.resolve("c.txt"), "new file\n");

        GitService.SyncResult staged = service().stageAll(root);
        assertTrue(staged.ok(), "stageAll should stage non-conflict files: " + staged.message());
        String afterStage = porcelain();
        assertTrue(afterStage.contains("UU a.txt"), "conflict must stay unmerged: " + afterStage);
        assertTrue(afterStage.contains("A  c.txt"), "c.txt should be staged: " + afterStage);

        GitService.SyncResult unstaged = service().unstageAll(root);
        assertTrue(unstaged.ok(), "unstageAll should succeed: " + unstaged.message());
        String afterUnstage = porcelain();
        assertTrue(afterUnstage.contains("UU a.txt"), "conflict must stay unmerged: " + afterUnstage);
        assertTrue(afterUnstage.contains("?? c.txt"), "c.txt should be back to untracked: " + afterUnstage);
    }

    /** 越界路径不进 git。 */
    @Test
    void stageRejectsPathsOutsideRepository() throws Exception {
        initRepo();

        GitService.SyncResult result = service().stage(root, List.of("../outside.txt"));

        assertFalse(result.ok(), "escaping path should be rejected");
        assertEquals("", porcelain());
    }

    /** 提交只提交暂存区：未暂存的改动留在工作区。 */
    @Test
    void commitOnlyCommitsStagedChanges() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "staged change\n");
        Files.writeString(root.resolve("b.txt"), "unstaged change\n");
        git("add", "a.txt");

        GitService.SyncResult result = service().commit(root, "only a");

        assertTrue(result.ok(), "commit should succeed: " + result.message());
        assertEquals("only a", git("log", "-1", "--pretty=%s").strip());
        assertEquals(" M b.txt", porcelain(), "unstaged change must stay in the worktree");
    }

    /** 暂存区为空时拒绝提交，并带明确提示 key。 */
    @Test
    void commitFailsWhenNothingStaged() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "unstaged\n");

        GitService.SyncResult result = service().commit(root, "nothing");

        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_COMMIT_NO_STAGED, result.messageKey());
        assertEquals("base", git("log", "-1", "--pretty=%s").strip());
        assertEquals(" M a.txt", porcelain(), "worktree change must stay untouched");
    }

    /** 多行提交信息保留摘要与正文。 */
    @Test
    void commitAllowsMultilineMessage() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "staged\n");
        git("add", "a.txt");

        GitService.SyncResult result = service().commit(root, "Subject line\r\n\r\nBody line 1\nBody line 2");

        assertTrue(result.ok(), "multiline commit should succeed: " + result.message());
        String body = git("log", "-1", "--pretty=%B").replace("\r\n", "\n").strip();
        assertEquals("Subject line\n\nBody line 1\nBody line 2", body);
    }

    /** 提交信息里的非法控制字符仍然拒绝。 */
    @Test
    void commitRejectsControlCharacters() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "staged\n");
        git("add", "a.txt");

        GitService.SyncResult result = service().commit(root, "bad\u0001message");

        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_COMMIT_INVALID_MESSAGE, result.messageKey());
        assertEquals("base", git("log", "-1", "--pretty=%s").strip());
    }

    /** 提交前空白检查：已暂存内容有行尾空白时拒绝提交。 */
    @Test
    void commitRejectsWhitespaceErrors() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "trailing spaces   \n");
        git("add", "a.txt");

        GitService.SyncResult result = service().commit(root, "has whitespace");

        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_COMMIT_WHITESPACE, result.messageKey());
        assertTrue(result.message().contains("trailing whitespace"),
                "git detail should be preserved: " + result.message());
        assertEquals("base", git("log", "-1", "--pretty=%s").strip());
    }

    /** 冲突未解决时拒绝提交。 */
    @Test
    void commitRejectsUnresolvedConflicts() throws Exception {
        initConflictRepo();
        Files.writeString(root.resolve("c.txt"), "unrelated\n");
        git("add", "c.txt");

        GitService.SyncResult result = service().commit(root, "with conflict");

        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_COMMIT_CONFLICTS, result.messageKey());
        assertEquals("main", git("log", "-1", "--pretty=%s").strip());
    }

    /** 缺少 user.name / user.email 时给出明确提示 key，不代写配置。 */
    @Test
    void commitFailsWithHintWhenIdentityMissing() throws Exception {
        initRepo();
        git("config", "user.name", "");
        git("config", "user.email", "");
        Files.writeString(root.resolve("a.txt"), "staged\n");
        git("add", "a.txt");

        GitService.SyncResult result = service().commit(root, "no identity");

        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_COMMIT_NO_IDENTITY, result.messageKey());
        assertEquals("base", git("log", "-1", "--pretty=%s").strip());
    }

    /** Amend 只改信息时不动暂存区，也不新建提交。 */
    @Test
    void amendRewordsWithoutConsumingStagedChanges() throws Exception {
        initRepo();
        Files.writeString(root.resolve("c.txt"), "staged change\n");
        git("add", "c.txt");

        GitService.SyncResult result = service().amend(root, "new subject\n\nnew body", false);

        assertTrue(result.ok(), "amend should succeed: " + result.message());
        assertEquals("new subject", git("log", "-1", "--pretty=%s").strip());
        assertEquals("new body", git("log", "-1", "--pretty=%b").strip());
        assertEquals("A  c.txt", porcelain(), "staged change must remain staged");
        assertEquals("1", git("rev-list", "--count", "HEAD").strip());
    }

    /** Amend 并入暂存改动：暂存被吸收进上次提交，提交数不变。 */
    @Test
    void amendCanIncludeStagedChanges() throws Exception {
        initRepo();
        Files.writeString(root.resolve("c.txt"), "staged change\n");
        git("add", "c.txt");

        GitService.SyncResult result = service().amend(root, "amended with file", true);

        assertTrue(result.ok(), "amend should succeed: " + result.message());
        assertEquals("", porcelain(), "staged change should be consumed");
        assertEquals("1", git("rev-list", "--count", "HEAD").strip());
        assertTrue(git("show", "--name-only", "--pretty=", "HEAD").contains("c.txt"));
    }

    /** 没有提交时不能 Amend。 */
    @Test
    void amendFailsWithoutCommits() throws Exception {
        initEmptyRepo();
        Files.writeString(root.resolve("a.txt"), "first\n");
        git("add", "a.txt");

        GitService.SyncResult result = service().amend(root, "nope", false);

        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_COMMIT_NO_COMMITS, result.messageKey());
    }

    /** 撤销最近提交：提交消失，改动保留在暂存区。 */
    @Test
    void undoLastCommitKeepsChangesStaged() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "second\n");
        git("commit", "-am", "second");
        assertEquals("second", git("log", "-1", "--pretty=%s").strip());

        GitService.SyncResult result = service().undoLastCommit(root);

        assertTrue(result.ok(), "undo should succeed: " + result.message());
        assertEquals("base", git("log", "-1", "--pretty=%s").strip());
        assertEquals("M  a.txt", porcelain(), "undone changes must stay staged");
        assertEquals("second\n", Files.readString(root.resolve("a.txt")));
    }

    /** 撤销根提交：删除分支引用，文件仍留在暂存区。 */
    @Test
    void undoRootCommitKeepsFilesStaged() throws Exception {
        initRepo();

        GitService.SyncResult result = service().undoLastCommit(root);

        assertTrue(result.ok(), "undo root should succeed: " + result.message());
        assertFalse(service().hasCommits(root), "repository should have no commits again");
        assertEquals("A  a.txt\nA  b.txt", porcelain());
        assertEquals("base\n", Files.readString(root.resolve("a.txt")));
    }

    /** 读取最近提交的完整信息（预填 Amend 用）。 */
    @Test
    void lastCommitMessageReturnsSubjectAndBody() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "second\n");
        git("commit", "-am", "second subject", "-m", "second body");

        assertEquals("second subject\n\nsecond body", service().lastCommitMessage(root));
    }

    private GitService service() {
        return new GitService();
    }

    /** 建一个有两个文件、一个提交的仓库。 */
    private void initRepo() throws Exception {
        git("init", "-b", "main");
        configureRepo();
        Files.writeString(root.resolve("a.txt"), "base\n");
        Files.writeString(root.resolve("b.txt"), "base b\n");
        git("add", "a.txt", "b.txt");
        git("commit", "-m", "base");
    }

    /** 建一个没有提交的空仓库。 */
    private void initEmptyRepo() throws Exception {
        git("init", "-b", "main");
        configureRepo();
    }

    private void configureRepo() throws Exception {
        git("config", "user.name", "Stage test");
        git("config", "user.email", "test@example.invalid");
        git("config", "commit.gpgsign", "false");
        git("config", "core.autocrlf", "false");
    }

    /** 建一个停在冲突合并中的仓库：a.txt 为 UU。 */
    private void initConflictRepo() throws Exception {
        initRepo();
        git("checkout", "-b", "side");
        Files.writeString(root.resolve("a.txt"), "side\n");
        git("commit", "-am", "side");
        git("checkout", "main");
        Files.writeString(root.resolve("a.txt"), "main\n");
        git("commit", "-am", "main");
        int exit = runGit("merge", "side");
        assertEquals(1, exit, "merge should stop with a conflict");
    }

    /** 当前 {@code git status --porcelain} 输出（去掉末尾换行，保留首行前置空格）。 */
    private String porcelain() throws Exception {
        return git("status", "--porcelain").stripTrailing();
    }

    /** 执行一条 git 命令，返回合并输出；非零退出抛异常。 */
    private String git(String... args) throws Exception {
        var command = new java.util.ArrayList<String>();
        command.add("git");
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
            .directory(root.toFile())
            .redirectErrorStream(true)
            .start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int exit = process.waitFor();
        if (exit != 0) {
            throw new IllegalStateException("git " + String.join(" ", args) + " failed: " + output);
        }
        return output;
    }

    /** 执行一条允许失败的 git 命令，只返回退出码。 */
    private int runGit(String... args) throws Exception {
        var command = new java.util.ArrayList<String>();
        command.add("git");
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command)
            .directory(root.toFile())
            .redirectErrorStream(true)
            .start();
        process.getInputStream().readAllBytes();
        return process.waitFor();
    }
}