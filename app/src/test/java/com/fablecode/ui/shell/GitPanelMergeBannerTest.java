package com.fablecode.ui.shell;

import com.fablecode.git.GitService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.shell.WorkbenchModel.GitChange;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fablecode.ui.shell.WorkbenchModel.GitState;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Git 面板的合并态横幅：出现条件、按钮可用性，以及「选中冲突文件时只标记选中的那几行」。
 */
class GitPanelMergeBannerTest {

    /** 初始化工具包，不显示窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FutureTask<Void> ready = new FutureTask<>(() -> null);
        try {
            Platform.startup(ready);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(ready);
        }
        ready.get(15, TimeUnit.SECONDS);
    }

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /** 冲突态快照：一个冲突文件 + 一行未暂存改动。 */
    private static GitSnapshot conflicted(List<String> conflicts) {
        return new GitSnapshot("main", 0, 0,
            List.of(new GitChange("file.txt", "M")), List.of(new GitChange("file.txt", "U")),
            List.of(), GitState.CHANGES, true, conflicts);
    }

    /** 指定操作类型与冲突的快照。 */
    private static GitSnapshot operationSnapshot(GitService.MergeState.Operation operation,
                                                List<String> conflicts) {
        return new GitSnapshot("main", 0, 0,
            List.of(new GitChange("file.txt", "M")), List.of(new GitChange("file.txt", "U")),
            List.of(), GitState.CHANGES, operation != GitService.MergeState.Operation.NONE,
            conflicts, List.of(), List.of(), operation);
    }

    /** 没有合并时横幅整块收起，不占高度。 */
    @Test
    void bannerHiddenWhenNotMerging() throws Exception {
        fx(() -> {
            GitPanelView panel = new GitPanelView();
            panel.setSnapshot(new GitSnapshot("main", 0, 0, List.of(), List.of(), List.of(),
                GitState.CLEAN));

            assertFalse(panel.mergeBannerVisible());
            assertFalse(panel.canContinueMerge());
        });
    }

    /** 冲突还在：横幅出现，Continue 禁用（Git 自己也会拒绝，别让用户白点）。 */
    @Test
    void bannerShowsWithConflictsAndBlocksContinue() throws Exception {
        fx(() -> {
            GitPanelView panel = new GitPanelView();
            panel.setSnapshot(conflicted(List.of("file.txt", "a.txt")));

            assertTrue(panel.mergeBannerVisible());
            assertFalse(panel.canContinueMerge());
        });
    }

    /** 冲突清空但 MERGE_HEAD 还在：横幅保留，Continue 可点。 */
    @Test
    void bannerKeepsShowingAfterConflictsResolved() throws Exception {
        fx(() -> {
            GitPanelView panel = new GitPanelView();
            panel.setSnapshot(conflicted(List.of()));
            assertTrue(panel.mergeBannerVisible());
            assertTrue(panel.canContinueMerge());
        });
    }

    /** 采用冲突两侧版本：选中了冲突文件只报选中的，否则报全部剩余冲突。 */
    @Test
    void acceptSideUsesSelectionWhenItHitsConflicts() throws Exception {
        fx(() -> {
            GitPanelView panel = new GitPanelView();
            panel.setSnapshot(conflicted(List.of("a.txt", "b.txt")));
            AtomicReference<List<String>> ours = new AtomicReference<>();
            AtomicReference<List<String>> theirs = new AtomicReference<>();
            panel.setOnAcceptOurs(ours::set);
            panel.setOnAcceptTheirs(theirs::set);

            panel.select("b.txt");
            panel.acceptOursButton().fire();
            assertEquals(List.of("b.txt"), ours.get());

            panel.select("elsewhere.txt");
            panel.acceptTheirsButton().fire();
            assertEquals(List.of("a.txt", "b.txt"), theirs.get());
        });
    }

    /** 冲突清空后两个采用版本按钮都禁用。 */
    @Test
    void acceptButtonsDisabledWhenNoConflictsRemain() throws Exception {
        fx(() -> {
            GitPanelView panel = new GitPanelView();
            panel.setSnapshot(conflicted(List.of()));
            assertTrue(panel.acceptOursButton().isDisable());
            assertTrue(panel.acceptTheirsButton().isDisable());
        });
    }

    /** 标记已解决：选中了冲突文件就只报选中的，没选中就报全部剩余冲突。 */
    @Test
    void markResolvedUsesSelectionWhenItHitsConflicts() throws Exception {
        fx(() -> {
            GitPanelView panel = new GitPanelView();
            panel.setSnapshot(conflicted(List.of("a.txt", "b.txt")));
            AtomicReference<List<String>> sent = new AtomicReference<>();
            panel.setOnMarkResolved(sent::set);

            // 选中里只含 b.txt（a.txt 仍是冲突但没被选中）：只处理 b.txt。
            panel.select("b.txt");
            panel.resolveMergeButton().fire();
            assertEquals(List.of("b.txt"), sent.get());

            // 没有命中冲突的选中：一次处理全部剩余冲突。
            panel.select("elsewhere.txt");
            panel.resolveMergeButton().fire();
            assertEquals(List.of("a.txt", "b.txt"), sent.get());
        });
    }

    /** Revert 进行中：标题与按钮文案切到 Revert，不显示 Skip。 */
    @Test
    void revertOperationUsesRevertTextsAndHidesSkip() throws Exception {
        fx(() -> {
            GitPanelView panel = new GitPanelView();
            panel.setSnapshot(operationSnapshot(GitService.MergeState.Operation.REVERT,
                List.of("file.txt")));

            assertTrue(panel.mergeBannerVisible());
            assertEquals(I18n.get(I18nKeys.UI_GIT_REVERT_BANNER_TITLE), panel.bannerTitleText());
            assertEquals(I18n.get(I18nKeys.UI_GIT_CONTINUE_REVERT), panel.continueOperationText());
            assertEquals(I18n.get(I18nKeys.UI_GIT_ABORT_REVERT), panel.abortOperationText());
            assertFalse(panel.skipOperationShown());
            assertFalse(panel.canSkipOperation());
            assertFalse(panel.canContinueMerge());
        });
    }

    /** Cherry-pick 进行中：标题与按钮文案切换，Skip 仅在无冲突时可点。 */
    @Test
    void cherryPickOperationShowsSkipOnlyWhenReady() throws Exception {
        fx(() -> {
            GitPanelView panel = new GitPanelView();
            panel.setSnapshot(operationSnapshot(GitService.MergeState.Operation.CHERRY_PICK,
                List.of("file.txt")));

            assertEquals(I18n.get(I18nKeys.UI_GIT_CHERRY_PICK_BANNER_TITLE),
                panel.bannerTitleText());
            assertEquals(I18n.get(I18nKeys.UI_GIT_CONTINUE_CHERRY_PICK),
                panel.continueOperationText());
            assertEquals(I18n.get(I18nKeys.UI_GIT_ABORT_CHERRY_PICK),
                panel.abortOperationText());
            assertTrue(panel.skipOperationShown());
            assertFalse(panel.canSkipOperation(), "冲突未解决时不能 Skip");
            assertFalse(panel.canContinueMerge(), "冲突未解决时不能 Continue");

            panel.setSnapshot(operationSnapshot(GitService.MergeState.Operation.CHERRY_PICK,
                List.of()));
            assertTrue(panel.canContinueMerge());
            assertTrue(panel.canSkipOperation(), "冲突清空后可跳过当前提交");
        });
    }

    /** 旧 9 参快照仍按 MERGE 展示（兼容路径）。 */
    @Test
    void legacyMergeSnapshotUsesMergeTexts() throws Exception {
        fx(() -> {
            GitPanelView panel = new GitPanelView();
            panel.setSnapshot(conflicted(List.of()));

            assertEquals(I18n.get(I18nKeys.UI_GIT_MERGE_BANNER_TITLE), panel.bannerTitleText());
            assertEquals(I18n.get(I18nKeys.UI_GIT_CONTINUE_MERGE),
                panel.continueOperationText());
            assertFalse(panel.skipOperationShown());
        });
    }

    /** Rebase 进行中：标题与按钮切到 Rebase，Skip 可用状态随冲突变化。 */
    @Test
    void rebaseOperationUsesRebaseTextsAndSkip() throws Exception {
        fx(() -> {
            GitPanelView panel = new GitPanelView();
            panel.setSnapshot(operationSnapshot(GitService.MergeState.Operation.REBASE,
                List.of("file.txt")));
            assertEquals(I18n.get(I18nKeys.UI_GIT_REBASE_BANNER_TITLE), panel.bannerTitleText());
            assertEquals(I18n.get(I18nKeys.UI_GIT_CONTINUE_REBASE),
                panel.continueOperationText());
            assertEquals(I18n.get(I18nKeys.UI_GIT_ABORT_REBASE), panel.abortOperationText());
            assertTrue(panel.skipOperationShown());
            assertFalse(panel.canSkipOperation());

            panel.setSnapshot(operationSnapshot(GitService.MergeState.Operation.REBASE,
                List.of()));
            assertTrue(panel.canContinueMerge());
            assertTrue(panel.canSkipOperation());
        });
    }
}
