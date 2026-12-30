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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * M5：Rebase、分支比较、提交创建分支 / 检出、忽略规则。
 */
class GitM5Test {

    @TempDir
    Path root;

    private final GitService service = new GitService();
    private Path repo;

    @BeforeEach
    void prepare() throws Exception {
        repo = root.resolve("repo");
        Files.createDirectories(repo);
        git("init", "-b", "main");
        git("config", "user.name", "M5 test");
        git("config", "user.email", "m5@example.invalid");
        git("config", "commit.gpgsign", "false");
        git("config", "core.autocrlf", "false");
        write("file.txt", "base\n");
        git("add", "file.txt");
        git("commit", "-m", "base");
    }

    @Test
    void rebaseSuccessReplaysFeatureOnTarget() throws Exception {
        git("checkout", "-b", "feature");
        write("feature.txt", "feature\n");
        git("add", "feature.txt");
        git("commit", "-m", "feature work");
        git("checkout", "main");
        write("main.txt", "main\n");
        git("add", "main.txt");
        git("commit", "-m", "main work");
        git("checkout", "feature");

        GitService.SyncResult result = service.rebase(repo, "main");

        assertTrue(result.ok(), result.message());
        assertTrue(git("log", "--pretty=%s").contains("feature work"));
        assertTrue(git("log", "--pretty=%s").contains("main work"));
        assertTrue(git("log", "--pretty=%s").contains("base"));
        assertFalse(service.readMergeState(repo).inProgress());
    }

    @Test
    void rebaseConflictCanContinueOrAbort() throws Exception {
        git("checkout", "-b", "feature");
        write("file.txt", "feature\n");
        git("add", "file.txt");
        git("commit", "-m", "feature edit");
        git("checkout", "main");
        write("file.txt", "main\n");
        git("add", "file.txt");
        git("commit", "-m", "main edit");
        git("checkout", "feature");

        GitService.SyncResult conflict = service.rebase(repo, "main");
        assertFalse(conflict.ok());
        assertEquals(I18nKeys.UI_GIT_REBASE_CONFLICT, conflict.messageKey());
        GitService.MergeState state = service.readMergeState(repo);
        assertEquals(GitService.MergeState.Operation.REBASE, state.operation());
        assertTrue(state.conflicts().contains("file.txt"));

        GitService.SwitchResult abort = service.abortMerge(repo);
        assertTrue(abort.ok(), abort.message());
        assertFalse(service.readMergeState(repo).inProgress());
        assertEquals("feature\n", Files.readString(repo.resolve("file.txt")));

        assertFalse(service.rebase(repo, "main").ok());
        write("file.txt", "resolved\n");
        assertTrue(service.markMergeResolved(repo, List.of("file.txt")).ok());
        GitService.SyncResult cont = service.continueOperation(repo);
        assertTrue(cont.ok(), cont.message());
        assertFalse(service.readMergeState(repo).inProgress());
        assertEquals("main edit", git("log", "--pretty=%s", "--skip=1", "-1").strip());
    }

    @Test
    void rebaseSkipDropsConflictingCommit() throws Exception {
        git("checkout", "-b", "feature");
        write("file.txt", "feature\n");
        git("add", "file.txt");
        git("commit", "-m", "feature edit");
        git("checkout", "main");
        write("file.txt", "main\n");
        git("add", "file.txt");
        git("commit", "-m", "main edit");
        git("checkout", "feature");

        assertFalse(service.rebase(repo, "main").ok());
        assertTrue(service.acceptMergeSide(repo, List.of("file.txt"), false).ok());
        GitService.SyncResult skipped = service.skipOperation(repo);
        assertTrue(skipped.ok(), skipped.message());
        assertFalse(service.readMergeState(repo).inProgress());
        assertEquals("main\n", Files.readString(repo.resolve("file.txt")));
        assertEquals("main edit", git("log", "-1", "--pretty=%s").strip());
    }

    @Test
    void rebaseRejectsDirtyWorkspaceAndInvalidTarget() throws Exception {
        write("file.txt", "dirty\n");
        assertEquals(I18nKeys.UI_GIT_OPERATION_DIRTY,
            service.rebase(repo, "main").messageKey());
        assertEquals(I18nKeys.UI_GIT_REBASE_INVALID,
            service.rebase(repo, "no-such-branch").messageKey());
    }

    @Test
    void compareBranchesReportsAheadBehindCommitsAndFiles() throws Exception {
        git("checkout", "-b", "other");
        write("other.txt", "other\n");
        git("add", "other.txt");
        git("commit", "-m", "only on other");
        git("checkout", "main");
        write("main.txt", "main\n");
        git("add", "main.txt");
        git("commit", "-m", "only on main");

        GitBranchCompare compare = service.compareBranches(repo, "main", "other");

        assertTrue(compare.ok(), compare.error());
        assertEquals(1, compare.ahead());
        assertEquals(1, compare.behind());
        assertEquals(List.of("only on main"),
            compare.aheadCommits().stream().map(GitHistory.Commit::subject).toList());
        assertEquals(List.of("only on other"),
            compare.behindCommits().stream().map(GitHistory.Commit::subject).toList());
        List<GitBranchCompare.ChangedFile> files = compare.changedFiles();
        assertEquals(List.of("main.txt", "other.txt"), files.stream()
            .map(GitBranchCompare.ChangedFile::path).sorted().toList());
        GitBranchCompare.ChangedFile mainFile = files.stream()
            .filter(file -> "main.txt".equals(file.path())).findFirst().orElseThrow();
        assertEquals("D", mainFile.status());
        assertEquals(0, mainFile.additions());
        assertEquals(1, mainFile.deletions());
        GitBranchCompare.ChangedFile otherFile = files.stream()
            .filter(file -> "other.txt".equals(file.path())).findFirst().orElseThrow();
        assertEquals("A", otherFile.status());
        assertEquals(1, otherFile.additions());
        assertEquals(0, otherFile.deletions());
        assertFalse(service.compareBranches(repo, "main", "missing").ok());
    }

    @Test
    void compareBranchesReportsStatusAndLineCountsForModifiedDeletedAndAddedFiles()
        throws Exception {
        write("keep.txt", "one\ntwo\n");
        write("drop.txt", "gone\n");
        git("add", "keep.txt", "drop.txt");
        git("commit", "-m", "base files");
        git("checkout", "-b", "other");
        write("keep.txt", "one\nchanged\n");
        Files.delete(repo.resolve("drop.txt"));
        write("new.txt", "fresh\n");
        git("add", "-A");
        git("commit", "-m", "change files");
        git("checkout", "main");

        GitBranchCompare compare = service.compareBranches(repo, "main", "other");

        assertTrue(compare.ok(), compare.error());
        List<GitBranchCompare.ChangedFile> files = compare.changedFiles();
        assertEquals(3, files.size());
        GitBranchCompare.ChangedFile keep = changed(files, "keep.txt");
        assertEquals("M", keep.status());
        assertEquals(1, keep.additions());
        assertEquals(1, keep.deletions());
        GitBranchCompare.ChangedFile drop = changed(files, "drop.txt");
        assertEquals("D", drop.status());
        assertEquals(0, drop.additions());
        assertEquals(1, drop.deletions());
        GitBranchCompare.ChangedFile added = changed(files, "new.txt");
        assertEquals("A", added.status());
        assertEquals(1, added.additions());
        assertEquals(0, added.deletions());
    }

    private static GitBranchCompare.ChangedFile changed(
        List<GitBranchCompare.ChangedFile> files, String path) {
        return files.stream().filter(file -> path.equals(file.path())).findFirst().orElseThrow();
    }

    @Test
    void readBranchDiffReadsSingleFileBetweenBranches() throws Exception {
        git("checkout", "-b", "other");
        write("file.txt", "other\n");
        git("add", "file.txt");
        git("commit", "-m", "edit on other");
        git("checkout", "main");

        GitService.DiffResult forward = service.readBranchDiff(repo, "main", "other", "file.txt");
        assertEquals("", forward.error());
        assertTrue(forward.text().contains("-base"), forward.text());
        assertTrue(forward.text().contains("+other"), forward.text());

        GitService.DiffResult reverse = service.readBranchDiff(repo, "other", "main", "file.txt");
        assertTrue(reverse.text().contains("-other"), reverse.text());
        assertTrue(reverse.text().contains("+base"), reverse.text());

        assertFalse(service.readBranchDiff(repo, "main", "missing", "file.txt").error().isEmpty());
    }

    @Test
    void compareBranchesAcceptsTagAndCommitRefs() throws Exception {
        String baseHash = git("rev-parse", "HEAD").strip();
        git("checkout", "-b", "feature");
        write("feature.txt", "feature\n");
        git("add", "feature.txt");
        git("commit", "-m", "feature");
        git("tag", "v1.0.0");
        git("checkout", "main");

        GitBranchCompare againstTag = service.compareBranches(repo, "main", "v1.0.0");
        assertTrue(againstTag.ok(), againstTag.error());
        assertTrue(againstTag.changedFiles().stream()
            .anyMatch(file -> file.path().equals("feature.txt")), againstTag.changedFiles().toString());

        GitBranchCompare againstCommit = service.compareBranches(repo, baseHash, "v1.0.0");
        assertTrue(againstCommit.ok(), againstCommit.error());
        assertTrue(againstCommit.changedFiles().stream()
            .anyMatch(file -> file.path().equals("feature.txt")));
        assertFalse(service.compareBranches(repo, "main", "no-such-ref").ok());
    }

    @Test
    void readBranchDiffSupportsIgnoreWhitespaceAndContextLines() throws Exception {
        String baseText = "line 1\nline 2\nline 3\nline 4\nline 5\nline 6\nline 7\nline 8\n"
            + "line 9\nline 10\nline 11\nline 12\nline 13\nline 14\nline 15\nline 16\n";
        write("spacing.txt", baseText);
        git("add", "spacing.txt");
        git("commit", "-m", "base spacing");
        git("checkout", "-b", "other");
        write("spacing.txt", baseText.replace("line 10", "line 10 changed"));
        git("add", "spacing.txt");
        git("commit", "-m", "change line 10");
        git("checkout", "main");

        GitService.DiffResult normal = service.readBranchDiff(repo, "main", "other", "spacing.txt");
        assertTrue(normal.text().contains("line 10 changed"), normal.text());
        GitService.DiffResult narrow = service.readBranchDiff(
            repo, "main", "other", "spacing.txt", false, 3);
        assertFalse(narrow.text().contains("\n line 2\n"), narrow.text());
        GitService.DiffResult wide = service.readBranchDiff(
            repo, "main", "other", "spacing.txt", false, 10);
        assertTrue(wide.text().contains("\n line 2\n"), wide.text());

        write("ws.txt", "alpha line\n");
        git("add", "ws.txt");
        git("commit", "-m", "add ws");
        git("checkout", "-b", "ws-branch");
        write("ws.txt", "alpha   line\n");
        git("add", "ws.txt");
        git("commit", "-m", "spaces only");
        git("checkout", "main");

        GitService.DiffResult withSpaces = service.readBranchDiff(
            repo, "main", "ws-branch", "ws.txt");
        assertFalse(withSpaces.text().isBlank(), withSpaces.text());
        GitService.DiffResult ignored = service.readBranchDiff(
            repo, "main", "ws-branch", "ws.txt", true, 3);
        assertTrue(ignored.text().isBlank(), ignored.text());
    }

    @Test
    void readFileAtRefAndDiffAgainstWorkingTree() throws Exception {
        git("tag", "v1");
        git("checkout", "-b", "other");
        write("file.txt", "other\n");
        git("add", "file.txt");
        git("commit", "-m", "other");
        git("checkout", "main");
        write("file.txt", "working\n");

        GitService.RefFileContent other = service.readFileAtRef(repo, "other", "file.txt");
        assertTrue(other.available(), other.error());
        assertEquals("other\n", other.content());
        GitService.RefFileContent tagged = service.readFileAtRef(repo, "v1", "file.txt");
        assertTrue(tagged.available(), tagged.error());
        assertEquals("base\n", tagged.content());
        assertFalse(service.readFileAtRef(repo, "main", "missing.txt").available());

        GitService.DiffResult worktree = service.readDiffAgainstRef(repo, "other", "file.txt");
        assertTrue(worktree.text().contains("-other"), worktree.text());
        assertTrue(worktree.text().contains("+working"), worktree.text());
    }

    @Test
    void createBranchAtCommitAndCheckoutDetached() throws Exception {
        String head = git("rev-parse", "HEAD").strip();

        GitService.SyncResult created = service.createBranchAt(repo, "saved", head);
        assertTrue(created.ok(), created.message());
        assertTrue(git("branch", "--list").contains("saved"));
        assertEquals(I18nKeys.UI_GIT_CREATE_EXISTS,
            service.createBranchAt(repo, "saved", head).messageKey());
        assertEquals(I18nKeys.UI_GIT_CREATE_INVALID,
            service.createBranchAt(repo, "bad..name", head).messageKey());
        assertEquals("main", service.currentBranch(repo));

        git("checkout", "saved");
        write("second.txt", "second\n");
        git("add", "second.txt");
        git("commit", "-m", "second");
        String second = git("rev-parse", "HEAD").strip();
        git("checkout", "main");

        GitService.SyncResult checkout = service.checkoutCommit(repo, second);
        assertTrue(checkout.ok(), checkout.message());
        assertTrue(service.currentBranch(repo).isBlank(), "detached HEAD 时应返回空分支名");
        assertEquals("second", git("log", "-1", "--pretty=%s").strip());
        assertEquals(I18nKeys.UI_GIT_SWITCH_INVALID,
            service.checkoutCommit(repo, "main").messageKey());

        write("file.txt", "dirty\n");
        assertEquals(I18nKeys.UI_GIT_OPERATION_DIRTY,
            service.checkoutCommit(repo, head).messageKey());
    }

    @Test
    void gitignoreAddsAnchoredPatternsAndPreservesExistingLines() throws Exception {
        write(".gitignore", "*.log");
        assertTrue(service.addToGitignore(repo, List.of("secret.txt", "secret.txt")).ok());
        assertTrue(service.addToGitignore(repo, List.of("secret.txt")).ok());
        String content = service.readGitignore(repo);
        assertEquals("*.log\n/secret.txt\n", content);
        assertEquals(I18nKeys.UI_GIT_IGNORE_INVALID,
            service.addToGitignore(repo, List.of("../escape.txt")).messageKey());
        assertTrue(service.saveGitignore(repo, "build/\n").ok());
        assertEquals("build/\n", service.readGitignore(repo));
    }

    private void write(String name, String content) throws Exception {
        Files.writeString(repo.resolve(name), content);
    }

    private String git(String... args) throws Exception {
        List<String> command = new java.util.ArrayList<>(List.of("git"));
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).directory(repo.toFile())
            .redirectErrorStream(true).start();
        assertTrue(process.waitFor(30, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
        return output;
    }
}