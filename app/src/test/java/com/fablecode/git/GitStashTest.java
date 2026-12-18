package com.fablecode.git;

import com.fablecode.i18n.I18nKeys;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Stash 全套（GIT_PLAN M2）：push / list / apply / pop / drop，含未跟踪文件与冲突拒绝。
 */
class GitStashTest {

    /** 每个用例独立的临时仓库。 */
    @TempDir
    Path root;

    /** 保存修改（含已暂存改动）后工作区干净、stash 列表出现一条记录。 */
    @Test
    void stashPushSavesTrackedChangesAndCleansWorktree() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "changed\n");
        Files.writeString(root.resolve("b.txt"), "staged b\n");
        git("add", "b.txt");

        GitService.SyncResult result = service().stashPush(root, "work in progress", false);

        assertTrue(result.ok(), "stash push should succeed: " + result.message());
        assertEquals("", porcelain(), "worktree should be clean after stash");
        List<GitStash> stashes = service().listStashes(root);
        assertEquals(1, stashes.size());
        assertEquals("stash@{0}", stashes.get(0).ref());
        assertTrue(stashes.get(0).message().contains("work in progress"),
            "stash message should include custom text: " + stashes.get(0).message());
    }

    /** 未跟踪文件默认不 stash：只有它时返回 no changes；勾选后一并带走并可 Pop 回来。 */
    @Test
    void stashPushIncludesUntrackedOnlyWhenRequested() throws Exception {
        initRepo();
        Files.writeString(root.resolve("new.txt"), "untracked\n");

        GitService.SyncResult without = service().stashPush(root, "", false);
        assertFalse(without.ok(), "untracked-only without -u must fail");
        assertEquals(I18nKeys.UI_GIT_STASH_NOTHING, without.messageKey());
        assertTrue(Files.exists(root.resolve("new.txt")));

        GitService.SyncResult with = service().stashPush(root, "with untracked", true);
        assertTrue(with.ok(), "stash -u should succeed: " + with.message());
        assertFalse(Files.exists(root.resolve("new.txt")), "untracked file should be stashed");
        assertEquals("", porcelain());

        GitService.SyncResult popped = service().stashPop(root, "stash@{0}");
        assertTrue(popped.ok(), "pop should succeed: " + popped.message());
        assertEquals("untracked\n", Files.readString(root.resolve("new.txt")));
        assertTrue(service().listStashes(root).isEmpty());
    }

    /** 冲突未清时拒绝 stash（Git 也不允许对未合并索引 stash）。 */
    @Test
    void stashPushRefusesOnConflicts() throws Exception {
        initConflictRepo();

        GitService.SyncResult result = service().stashPush(root, "conflict", false);

        assertFalse(result.ok(), "stash with conflicts must be refused");
        assertEquals(I18nKeys.UI_GIT_STASH_CONFLICTS, result.messageKey());
        assertEquals("UU a.txt", porcelain());
    }

    /** 干净工作区：明确返回 nothing，不创建空 stash。 */
    @Test
    void stashPushWithNoChangesReturnsNothing() throws Exception {
        initRepo();

        GitService.SyncResult result = service().stashPush(root, "", true);

        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_GIT_STASH_NOTHING, result.messageKey());
        assertTrue(service().listStashes(root).isEmpty());
    }

    /** Apply 恢复改动但保留 stash 记录。 */
    @Test
    void stashApplyKeepsEntryAndRestoresChanges() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "changed\n");
        assertTrue(service().stashPush(root, "apply me", false).ok());

        GitService.SyncResult applied = service().stashApply(root, "stash@{0}");

        assertTrue(applied.ok(), "apply should succeed: " + applied.message());
        assertEquals("changed\n", Files.readString(root.resolve("a.txt")));
        assertEquals(1, service().listStashes(root).size(), "apply keeps the stash entry");
    }

    /** Pop 恢复改动并删除记录。 */
    @Test
    void stashPopRestoresAndDropsEntry() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "changed\n");
        assertTrue(service().stashPush(root, "pop me", false).ok());

        GitService.SyncResult popped = service().stashPop(root, "stash@{0}");

        assertTrue(popped.ok(), "pop should succeed: " + popped.message());
        assertEquals("changed\n", Files.readString(root.resolve("a.txt")));
        assertTrue(service().listStashes(root).isEmpty());
    }

    /** Drop 只删记录，不动工作区。 */
    @Test
    void stashDropRemovesEntry() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "changed\n");
        assertTrue(service().stashPush(root, "drop me", false).ok());

        GitService.SyncResult dropped = service().stashDrop(root, "stash@{0}");

        assertTrue(dropped.ok(), "drop should succeed: " + dropped.message());
        assertTrue(service().listStashes(root).isEmpty());
        assertEquals("", porcelain());
    }

    /** 非法引用或不存在编号一律拒绝，不把选项或任意 revision 传给 git。 */
    @Test
    void stashActionsRejectInvalidOrMissingRef() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "changed\n");
        assertTrue(service().stashPush(root, "one", false).ok());

        GitService.SyncResult invalid = service().stashApply(root, "HEAD~1");
        assertFalse(invalid.ok());
        assertEquals(I18nKeys.UI_GIT_STASH_NOT_FOUND, invalid.messageKey());

        GitService.SyncResult missing = service().stashDrop(root, "stash@{9}");
        assertFalse(missing.ok());
        assertEquals(I18nKeys.UI_GIT_STASH_NOT_FOUND, missing.messageKey());
        assertEquals(1, service().listStashes(root).size());
    }

    /** 脏工作区 stash 后可直接切换分支，改动留在 stash 并可 Pop 回来（Stash & switch 的数据层路径）。 */
    @Test
    void stashThenSwitchKeepsChangesInStash() throws Exception {
        initRepo();
        git("branch", "feature");
        Files.writeString(root.resolve("a.txt"), "changed\n");
        Files.writeString(root.resolve("new.txt"), "untracked\n");
        assertTrue(service().stashPush(root, "before switch", true).ok());

        GitService.SwitchResult switched = service().switchBranch(root, "feature", "main", false);

        assertTrue(switched.ok(), "switch after stash should succeed: " + switched.message());
        assertEquals("feature", service().readStatus(root).branch());
        assertEquals("", porcelain());
        assertEquals(1, service().listStashes(root).size());
        assertTrue(service().stashPop(root, "stash@{0}").ok());
        assertEquals("changed\n", Files.readString(root.resolve("a.txt")));
        assertEquals("untracked\n", Files.readString(root.resolve("new.txt")));
    }

    /** readStatus 附带 stash 列表，写操作后同步变化。 */
    @Test
    void readStatusIncludesStashes() throws Exception {
        initRepo();
        Files.writeString(root.resolve("a.txt"), "changed\n");
        assertTrue(service().stashPush(root, "status", false).ok());

        GitStatus status = service().readStatus(root);
        assertTrue(status.available());
        assertEquals(1, status.stashes().size());
        assertEquals("stash@{0}", status.stashes().get(0).ref());

        assertTrue(service().stashDrop(root, "stash@{0}").ok());
        assertTrue(service().readStatus(root).stashes().isEmpty());
    }

    /** stash 保存成功时返回内容键之外的通用结果；空说明也能用。 */
    @Test
    void stashPushWithoutMessageAndWithStagedOnly() throws Exception {
        initRepo();
        Files.writeString(root.resolve("b.txt"), "staged\n");
        git("add", "b.txt");

        GitService.SyncResult result = service().stashPush(root, "   ", false);

        assertTrue(result.ok(), "staged-only stash without message should succeed: " + result.message());
        assertTrue(service().listStashes(root).size() == 1);
        assertEquals("", porcelain());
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

    private void configureRepo() throws Exception {
        git("config", "user.name", "Stash test");
        git("config", "user.email", "test@example.invalid");
        git("config", "commit.gpgsign", "false");
        git("config", "core.autocrlf", "false");
    }

    /** 停在冲突合并中的仓库：a.txt 为 UU。 */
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

    private GitService service() {
        return new GitService();
    }

    private String porcelain() throws Exception {
        return git("status", "--porcelain").stripTrailing();
    }

    private String git(String... args) throws Exception {
        List<String> command = new ArrayList<>();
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

    private int runGit(String... args) throws Exception {
        List<String> command = new ArrayList<>();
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