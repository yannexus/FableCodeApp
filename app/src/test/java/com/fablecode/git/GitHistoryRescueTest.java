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
 * 历史救援：Revert / Cherry-pick / Reset 与通用进行中操作状态（GIT_PLAN M4）。
 */
class GitHistoryRescueTest {

    @TempDir
    Path root;

    private final GitService service = new GitService();
    private Path repo;

    @BeforeEach
    void prepare() throws Exception {
        repo = root.resolve("repo");
        Files.createDirectories(repo);
        git("init", "-b", "main");
        git("config", "user.name", "Rescue test");
        git("config", "user.email", "rescue@example.invalid");
        git("config", "commit.gpgsign", "false");
        git("config", "core.autocrlf", "false");
        write("file.txt", "base\n");
        git("add", "file.txt");
        git("commit", "-m", "base");
    }

    @Test
    void revertCreatesReverseCommit() throws Exception {
        write("file.txt", "changed\n");
        git("add", "file.txt");
        git("commit", "-m", "change");
        String target = git("rev-parse", "HEAD").strip();

        GitService.SyncResult result = service.revertCommit(repo, target);

        assertTrue(result.ok(), result.message());
        assertEquals("Revert \"change\"", git("log", "-1", "--pretty=%s").strip());
        assertEquals("base\n", Files.readString(repo.resolve("file.txt")));
        assertFalse(service.readMergeState(repo).inProgress());
    }

    @Test
    void revertConflictEntersOperationAndCanContinueOrAbort() throws Exception {
        write("file.txt", "A\n");
        git("add", "file.txt");
        git("commit", "-m", "A");
        String a = git("rev-parse", "HEAD").strip();
        write("file.txt", "B\n");
        git("add", "file.txt");
        git("commit", "-m", "B");

        GitService.SyncResult conflict = service.revertCommit(repo, a);
        assertFalse(conflict.ok());
        assertEquals(I18nKeys.UI_GIT_REVERT_CONFLICT, conflict.messageKey());
        GitService.MergeState state = service.readMergeState(repo);
        assertEquals(GitService.MergeState.Operation.REVERT, state.operation());
        assertTrue(state.conflicts().contains("file.txt"));
        assertTrue(service.continueOperation(repo).messageKey()
            .equals(I18nKeys.UI_GIT_CONTINUE_OPERATION_UNMERGED));

        GitService.SwitchResult abort = service.abortMerge(repo);
        assertTrue(abort.ok(), abort.message());
        assertEquals("B\n", Files.readString(repo.resolve("file.txt")));
        assertFalse(service.readMergeState(repo).inProgress());

        assertFalse(service.revertCommit(repo, a).ok());
        assertEquals(GitService.MergeState.Operation.REVERT,
            service.readMergeState(repo).operation());
        write("file.txt", "resolved\n");
        assertTrue(service.markMergeResolved(repo, List.of("file.txt")).ok());
        GitService.SyncResult cont = service.continueOperation(repo);
        assertTrue(cont.ok(), cont.message());
        assertFalse(service.readMergeState(repo).inProgress());
        assertEquals("resolved\n", Files.readString(repo.resolve("file.txt")));
    }

    @Test
    void revertRejectsDirtyWorkspaceAndInvalidCommit() throws Exception {
        write("file.txt", "dirty\n");
        assertEquals(I18nKeys.UI_GIT_OPERATION_DIRTY,
            service.revertCommit(repo, git("rev-parse", "HEAD").strip()).messageKey());
        assertEquals(I18nKeys.UI_GIT_REVERT_INVALID,
            service.revertCommit(repo, "main").messageKey());
        assertEquals(I18nKeys.UI_GIT_REVERT_INVALID,
            service.revertCommit(repo, "deadbeef").messageKey());
    }

    @Test
    void cherryPickSingleCommitOntoAnotherBranch() throws Exception {
        git("checkout", "-b", "feature");
        write("feature.txt", "feature\n");
        git("add", "feature.txt");
        git("commit", "-m", "feature work");
        String featureHash = git("rev-parse", "HEAD").strip();
        git("checkout", "main");

        GitService.SyncResult result = service.cherryPick(repo, List.of(featureHash));

        assertTrue(result.ok(), result.message());
        assertEquals("feature work", git("log", "-1", "--pretty=%s").strip());
        assertEquals("feature\n", Files.readString(repo.resolve("feature.txt")));
        assertFalse(service.readMergeState(repo).inProgress());
    }

    @Test
    void cherryPickMultipleCommitsAppliesInGivenOrder() throws Exception {
        git("checkout", "-b", "feature");
        write("a.txt", "a\n");
        git("add", "a.txt");
        git("commit", "-m", "first");
        String first = git("rev-parse", "HEAD").strip();
        write("b.txt", "b\n");
        git("add", "b.txt");
        git("commit", "-m", "second");
        String second = git("rev-parse", "HEAD").strip();
        git("checkout", "main");

        GitService.SyncResult result = service.cherryPick(repo, List.of(first, second));

        assertTrue(result.ok(), result.message());
        List<String> subjects = List.of(git("log", "-2", "--pretty=%s").strip().split("\\R"));
        assertEquals(List.of("second", "first"), subjects);
    }

    @Test
    void cherryPickConflictSupportsContinueAndSkip() throws Exception {
        write("file.txt", "B\n");
        git("add", "file.txt");
        git("commit", "-m", "B");
        git("checkout", "-b", "other", "HEAD~1");
        write("file.txt", "A\n");
        git("add", "file.txt");
        git("commit", "-m", "A");
        String a = git("rev-parse", "HEAD").strip();
        git("checkout", "main");

        GitService.SyncResult conflict = service.cherryPick(repo, List.of(a));
        assertFalse(conflict.ok());
        assertEquals(I18nKeys.UI_GIT_CHERRY_PICK_CONFLICT, conflict.messageKey());
        GitService.MergeState state = service.readMergeState(repo);
        assertEquals(GitService.MergeState.Operation.CHERRY_PICK, state.operation());
        assertTrue(state.conflicts().contains("file.txt"));
        assertEquals(I18nKeys.UI_GIT_SKIP_OPERATION_UNMERGED,
            service.skipOperation(repo).messageKey());

        // 取 ours 后 Skip：当前提交被跳过，操作结束。
        assertTrue(service.acceptMergeSide(repo, List.of("file.txt"), true).ok());
        GitService.SyncResult skipped = service.skipOperation(repo);
        assertTrue(skipped.ok(), skipped.message());
        assertFalse(service.readMergeState(repo).inProgress());
        assertEquals("B\n", Files.readString(repo.resolve("file.txt")));

        // 再冲突一次并 Continue：解决冲突后生成 cherry-pick 提交。
        assertFalse(service.cherryPick(repo, List.of(a)).ok());
        write("file.txt", "resolved\n");
        assertTrue(service.markMergeResolved(repo, List.of("file.txt")).ok());
        GitService.SyncResult cont = service.continueOperation(repo);
        assertTrue(cont.ok(), cont.message());
        assertFalse(service.readMergeState(repo).inProgress());
        assertEquals("resolved\n", Files.readString(repo.resolve("file.txt")));
    }

    @Test
    void cherryPickAbortAndOperationGuard() throws Exception {
        write("file.txt", "B\n");
        git("add", "file.txt");
        git("commit", "-m", "B");
        git("checkout", "-b", "other", "HEAD~1");
        write("file.txt", "A\n");
        git("add", "file.txt");
        git("commit", "-m", "A");
        String a = git("rev-parse", "HEAD").strip();
        git("checkout", "main");

        assertFalse(service.cherryPick(repo, List.of(a)).ok());
        assertEquals(I18nKeys.UI_GIT_OPERATION_IN_PROGRESS,
            service.revertCommit(repo, a).messageKey());
        assertEquals(I18nKeys.UI_GIT_OPERATION_IN_PROGRESS,
            service.resetTo(repo, a, "soft").messageKey());
        assertEquals(I18nKeys.UI_GIT_OPERATION_IN_PROGRESS,
            service.cherryPick(repo, List.of(a)).messageKey());
        assertTrue(service.abortMerge(repo).ok());
        assertFalse(service.readMergeState(repo).inProgress());
        assertEquals("B\n", Files.readString(repo.resolve("file.txt")));
        assertEquals(I18nKeys.UI_GIT_SKIP_OPERATION_UNSUPPORTED,
            service.skipOperation(repo).messageKey());
    }

    @Test
    void resetModesMoveBranchAndHandleChanges() throws Exception {
        write("file.txt", "v2\n");
        git("add", "file.txt");
        git("commit", "-m", "v2");
        String target = git("rev-parse", "HEAD").strip();
        write("file.txt", "v3\n");
        git("add", "file.txt");
        git("commit", "-m", "v3");
        write("file.txt", "dirty\n");

        assertTrue(service.resetTo(repo, target, "soft").ok());
        assertEquals("v2", git("log", "-1", "--pretty=%s").strip());
        assertEquals("MM file.txt", git("status", "--porcelain").strip());

        assertTrue(service.resetTo(repo, target, "mixed").ok());
        assertEquals("M file.txt", git("status", "--porcelain").strip());

        write("untracked.txt", "keep\n");
        assertTrue(service.resetTo(repo, target, "hard").ok());
        assertEquals("?? untracked.txt", git("status", "--porcelain").strip());
        assertEquals("v2\n", Files.readString(repo.resolve("file.txt")));
        assertEquals("keep\n", Files.readString(repo.resolve("untracked.txt")));
    }

    @Test
    void resetRejectsInvalidModeAndCommit() {
        assertEquals(I18nKeys.UI_GIT_RESET_INVALID_MODE,
            service.resetTo(repo, "0000000000000000000000000000000000000000", "merge").messageKey());
        assertEquals(I18nKeys.UI_GIT_RESET_INVALID,
            service.resetTo(repo, "not-a-hash", "soft").messageKey());
        assertEquals(I18nKeys.UI_GIT_CHERRY_PICK_INVALID,
            service.cherryPick(repo, List.of("HEAD")).messageKey());
    }

    @Test
    void mergeStateKeepsMergeOperationCompat() throws Exception {
        git("checkout", "-b", "side");
        write("side.txt", "side\n");
        git("add", "side.txt");
        git("commit", "-m", "side");
        write("file.txt", "side\n");
        git("add", "file.txt");
        git("commit", "-m", "side edit");
        git("checkout", "main");
        write("main.txt", "main\n");
        git("add", "main.txt");
        git("commit", "-m", "main");
        // merge 冲突后 MERGE_HEAD 存在，readMergeState 仍判为 MERGE。
        write("file.txt", "main edit\n");
        git("add", "file.txt");
        git("commit", "-m", "main edit");
        try {
            git("merge", "side");
        } catch (AssertionError expected) {
            // 预期冲突：merge 退出码非零。
        }
        GitService.MergeState state = service.readMergeState(repo);
        assertTrue(state.merging());
        assertEquals(GitService.MergeState.Operation.MERGE, state.operation());
        assertTrue(state.conflicts().contains("file.txt"));
    }

    private void write(String name, String content) throws Exception {
        Files.writeString(repo.resolve(name), content);
    }

    private String git(String... args) throws Exception {
        var command = new java.util.ArrayList<String>();
        command.add("git");
        command.addAll(List.of(args));
        var process = new ProcessBuilder(command).directory(repo.toFile())
                .redirectErrorStream(true).start();
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        return output.strip();
    }
}