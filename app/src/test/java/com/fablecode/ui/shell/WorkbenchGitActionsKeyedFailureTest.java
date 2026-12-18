package com.fablecode.ui.shell;

import com.fablecode.git.GitService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Git 暂存 / 提交 / Amend / 撤销失败提示：有专用 key 的走本地化摘要，没有 key 的留给旧流程。
 */
class WorkbenchGitActionsKeyedFailureTest {

    @Test
    void mapsNoStagedToExplicitMessage() {
        GitService.SyncResult result = new GitService.SyncResult(
            false, "no staged changes", I18nKeys.UI_GIT_COMMIT_NO_STAGED);

        String text = WorkbenchGitActions.gitKeyedFailure(result);

        assertEquals(I18n.get(I18nKeys.UI_GIT_COMMIT_NO_STAGED), text);
        assertTrue(text.contains("staged"), text);
    }

    @Test
    void mapsConflictsAndIdentityMessages() {
        assertEquals(I18n.get(I18nKeys.UI_GIT_COMMIT_CONFLICTS),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "unresolved conflicts", I18nKeys.UI_GIT_COMMIT_CONFLICTS)));
        assertEquals(I18n.get(I18nKeys.UI_GIT_COMMIT_NO_IDENTITY),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "missing commit identity", I18nKeys.UI_GIT_COMMIT_NO_IDENTITY)));
        assertEquals(I18n.get(I18nKeys.UI_GIT_COMMIT_INVALID_MESSAGE),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "empty commit message", I18nKeys.UI_GIT_COMMIT_INVALID_MESSAGE)));
    }

    @Test
    void includesGitDetailForWhitespaceStageAmendAndUndoFailures() {
        String whitespace = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "a.txt:1: trailing whitespace.\n+oops   ", I18nKeys.UI_GIT_COMMIT_WHITESPACE));
        assertTrue(whitespace.contains("a.txt:1: trailing whitespace."), whitespace);

        String stage = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: unable to write", I18nKeys.UI_GIT_STAGE_FAILED));
        assertTrue(stage.startsWith(I18n.get(I18nKeys.UI_GIT_STAGE_FAILED, "")), stage);
        assertTrue(stage.contains("fatal: unable to write"), stage);

        String unstage = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: bad revision", I18nKeys.UI_GIT_UNSTAGE_FAILED));
        assertTrue(unstage.contains("fatal: bad revision"), unstage);

        String amend = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: amend failed", I18nKeys.UI_GIT_AMEND_FAILED));
        assertTrue(amend.contains("fatal: amend failed"), amend);

        String undo = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: reset failed", I18nKeys.UI_GIT_UNDO_COMMIT_FAILED));
        assertTrue(undo.contains("fatal: reset failed"), undo);
    }

    @Test
    void mapsStashAndTagFailures() {
        assertEquals(I18n.get(I18nKeys.UI_GIT_STASH_NOTHING),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "no changes", I18nKeys.UI_GIT_STASH_NOTHING)));
        assertEquals(I18n.get(I18nKeys.UI_GIT_STASH_CONFLICTS),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "conflicts", I18nKeys.UI_GIT_STASH_CONFLICTS)));
        assertEquals(I18n.get(I18nKeys.UI_GIT_STASH_NOT_FOUND),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "missing", I18nKeys.UI_GIT_STASH_NOT_FOUND)));
        assertEquals(I18n.get(I18nKeys.UI_GIT_TAG_NAME_EXISTS),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "exists", I18nKeys.UI_GIT_TAG_NAME_EXISTS)));
        assertEquals(I18n.get(I18nKeys.UI_GIT_TAG_REMOTE_INVALID),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "remote", I18nKeys.UI_GIT_TAG_REMOTE_INVALID)));

        String stash = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: stash failed", I18nKeys.UI_GIT_STASH_FAILED));
        assertTrue(stash.contains("fatal: stash failed"), stash);
        String tagPush = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: push rejected", I18nKeys.UI_GIT_TAG_PUSH_FAILED));
        assertTrue(tagPush.contains("fatal: push rejected"), tagPush);
        String remoteDelete = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: remote ref does not exist",
            I18nKeys.UI_GIT_TAG_DELETE_REMOTE_FAILED));
        assertTrue(remoteDelete.contains("fatal: remote ref does not exist"), remoteDelete);
    }

    @Test
    void mapsRemoteAndUpstreamFailures() {
        assertEquals(I18n.get(I18nKeys.UI_GIT_REMOTE_NOT_FOUND),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "unknown remote", I18nKeys.UI_GIT_REMOTE_NOT_FOUND)));
        assertEquals(I18n.get(I18nKeys.UI_GIT_UPSTREAM_REMOTE_BRANCH_MISSING),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "remote branch not found",
                I18nKeys.UI_GIT_UPSTREAM_REMOTE_BRANCH_MISSING)));
        String update = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: No such remote", I18nKeys.UI_GIT_REMOTE_UPDATE_FAILED));
        assertTrue(update.contains("fatal: No such remote"), update);
        String push = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: rejected", I18nKeys.UI_GIT_REMOTE_SYNC_FAILED));
        assertTrue(push.contains("fatal: rejected"), push);
    }

    @Test
    void mapsHistoryRescueFailureKeys() {
        assertEquals(I18n.get(I18nKeys.UI_GIT_OPERATION_IN_PROGRESS),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "operation in progress", I18nKeys.UI_GIT_OPERATION_IN_PROGRESS)));
        assertEquals(I18n.get(I18nKeys.UI_GIT_OPERATION_DIRTY),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "dirty workspace", I18nKeys.UI_GIT_OPERATION_DIRTY)));
        assertEquals(I18n.get(I18nKeys.UI_GIT_REVERT_CONFLICT),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "conflict", I18nKeys.UI_GIT_REVERT_CONFLICT)));
        assertEquals(I18n.get(I18nKeys.UI_GIT_CHERRY_PICK_CONFLICT),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "conflict", I18nKeys.UI_GIT_CHERRY_PICK_CONFLICT)));
        String revert = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: revert failed", I18nKeys.UI_GIT_REVERT_FAILED));
        assertTrue(revert.contains("fatal: revert failed"), revert);
        String cherry = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: cherry-pick failed", I18nKeys.UI_GIT_CHERRY_PICK_FAILED));
        assertTrue(cherry.contains("fatal: cherry-pick failed"), cherry);
        String reset = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: reset failed", I18nKeys.UI_GIT_RESET_FAILED));
        assertTrue(reset.contains("fatal: reset failed"), reset);
        String cont = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: continue failed", I18nKeys.UI_GIT_CONTINUE_OPERATION_FAILED));
        assertTrue(cont.contains("fatal: continue failed"), cont);
        String skip = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: skip failed", I18nKeys.UI_GIT_SKIP_OPERATION_FAILED));
        assertTrue(skip.contains("fatal: skip failed"), skip);
        String rebase = WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: rebase failed", I18nKeys.UI_GIT_REBASE_FAILED));
        assertTrue(rebase.contains("fatal: rebase failed"), rebase);
        assertEquals(I18n.get(I18nKeys.UI_GIT_REBASE_CONFLICT),
            WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
                false, "conflict", I18nKeys.UI_GIT_REBASE_CONFLICT)));
        assertTrue(WorkbenchGitActions.gitKeyedFailure(new GitService.SyncResult(
            false, "fatal: hunk apply failed", I18nKeys.UI_GIT_HUNK_FAILED))
            .contains("fatal: hunk apply failed"));
    }

    @Test
    void returnsEmptyForLegacyResultsWithoutKey() {
        assertEquals("", WorkbenchGitActions.gitKeyedFailure(
            new GitService.SyncResult(false, "raw git failure")));
    }
}