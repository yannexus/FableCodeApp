package com.fablecode.ui.shell;

import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 无 upstream 时的推送分流：已有 origin、已有提交且处于具名分支才直推同名分支，其余仍走发布对话框。
 */
class WorkbenchGitPushAutoPublishTest {

    @Test
    void autoPublishesToOriginWhenBranchHasCommitAndOriginExists() {
        assertTrue(WorkbenchGitActions.canAutoPublishToOrigin(
            true, "ui", List.of("origin")));
        assertTrue(WorkbenchGitActions.canAutoPublishToOrigin(
            true, "feature/login", List.of("upstream", "origin")),
            "存在多个远端时仍优先按 origin 同名分支直推");
    }

    @Test
    void fallsBackToPublishDialogWithoutOriginCommitOrNamedBranch() {
        assertFalse(WorkbenchGitActions.canAutoPublishToOrigin(
            true, "ui", List.of("upstream")), "只有非 origin 远端时必须确认发布目标");
        assertFalse(WorkbenchGitActions.canAutoPublishToOrigin(
            true, "ui", List.of()), "没有远端时不能直推");
        assertFalse(WorkbenchGitActions.canAutoPublishToOrigin(
            false, "ui", List.of("origin")), "空分支还没有可推提交");
        assertFalse(WorkbenchGitActions.canAutoPublishToOrigin(
            true, "", List.of("origin")), "detached HEAD 没有同名分支");
        assertFalse(WorkbenchGitActions.canAutoPublishToOrigin(
            true, "   ", List.of("origin")));
        assertFalse(WorkbenchGitActions.canAutoPublishToOrigin(
            true, null, List.of("origin")));
        assertFalse(WorkbenchGitActions.canAutoPublishToOrigin(
            true, "ui", null));
    }
}