package com.fablecode.ui.shell;

import com.fablecode.git.GitBranchCompare;
import com.fablecode.git.GitHistory;
import com.fablecode.git.GitService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FScrollPane;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分支比较页签：文件状态与统计、异步加载竞态、刷新交换、差异导航与提交入口。
 */
class BranchComparePaneTest {

    /** 同步执行器：让加载器立即跑完，Platform.runLater 回调由 {@link #drainFx()} 推进。 */
    private static final ExecutorService DIRECT = new AbstractExecutorService() {
        @Override
        public void shutdown() {
        }

        @Override
        public List<Runnable> shutdownNow() {
            return List.of();
        }

        @Override
        public boolean isShutdown() {
            return false;
        }

        @Override
        public boolean isTerminated() {
            return false;
        }

        @Override
        public boolean awaitTermination(long timeout, TimeUnit unit) {
            return true;
        }

        @Override
        public void execute(Runnable command) {
            command.run();
        }
    };

    /** 初始化 JavaFX（离屏）。 */
    @BeforeAll
    static void startFx() throws Exception {
        FutureTask<Void> ready = new FutureTask<>(() -> null);
        try {
            Platform.startup(ready);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(ready);
        }
        ready.get(15, TimeUnit.SECONDS);
        Platform.setImplicitExit(false);
    }

    /** 文件行显示状态徽标与增删行数，差异导航按块移动并更新按钮状态。 */
    @Test
    void showsFileStatusStatsAndChangeNavigation() throws Exception {
        GitBranchCompare data = data(List.of(
            new GitBranchCompare.ChangedFile("src/A.java", "M", 2, 1),
            new GitBranchCompare.ChangedFile("src/B.java", "A", 5, 0)),
            List.of(commit("a1", "first")), List.of());
        BranchComparePane[] paneRef = new BranchComparePane[1];
        runFx(() -> paneRef[0] = mount(data, (b, t) -> data,
            (b, t, path) -> new GitService.DiffResult(twoChangeDiff(path), false, false, ""),
            commit -> { }));

        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            assertEquals(2, pane.fileRowCount());
            assertEquals("src/A.java", pane.pathHeaderText());
            assertEquals("src/A.java", pane.selectedFile());
            assertEquals("", pane.noticeText());
            HBox rowA = pane.fileRowForTest("src/A.java");
            HBox rowB = pane.fileRowForTest("src/B.java");
            assertTrue(rowA.getStyleClass().contains("fx-compare-file-row-selected"));
            assertFalse(rowB.getStyleClass().contains("fx-compare-file-row-selected"));
            assertTrue(rowLabelTexts(rowA).containsAll(List.of("M", "+2", "-1")),
                rowLabelTexts(rowA).toString());
            assertTrue(rowLabelTexts(rowB).containsAll(List.of("A", "+5")),
                rowLabelTexts(rowB).toString());

            assertEquals(6, pane.totalRowCount());
            assertEquals(I18n.get(I18nKeys.UI_GIT_COMPARE_CHANGE_COUNT, 2),
                pane.changePositionText());
            boolean[] disabled = pane.navDisabledForTest();
            assertTrue(disabled[0], "初始上一处不可用");
            assertFalse(disabled[1], "初始下一处可用");

            pane.diffViewForTest().nextChange();
            assertEquals(I18n.get(I18nKeys.UI_GIT_COMPARE_CHANGE_POSITION, 1, 2),
                pane.changePositionText());
            disabled = pane.navDisabledForTest();
            assertTrue(disabled[0], "第一处时上一处仍不可用");
            assertFalse(disabled[1]);

            pane.diffViewForTest().nextChange();
            assertEquals(I18n.get(I18nKeys.UI_GIT_COMPARE_CHANGE_POSITION, 2, 2),
                pane.changePositionText());
            disabled = pane.navDisabledForTest();
            assertFalse(disabled[0], "第二处可以回到上一处");
            assertTrue(disabled[1], "最后一处再下一处禁用");
        });
    }

    /** 连续切换文件时旧请求的异步结果被丢弃，并复位 diff 滚动位置。 */
    @Test
    void staleDiffResultIsIgnoredAndScrollResets() throws Exception {
        GitBranchCompare data = data(List.of(
            new GitBranchCompare.ChangedFile("src/A.java", "M", 2, 1),
            new GitBranchCompare.ChangedFile("src/B.java", "M", 1, 0)), List.of(), List.of());
        BranchComparePane[] paneRef = new BranchComparePane[1];
        runFx(() -> paneRef[0] = mount(data, (b, t) -> data, (b, t, path) -> {
            if ("src/A.java".equals(path)) {
                return new GitService.DiffResult(twoChangeDiff(path), false, false, "");
            }
            return new GitService.DiffResult(oneChangeDiff(path), false, false, "");
        }, commit -> { }));

        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            assertEquals(6, pane.totalRowCount());
            FScrollPane scroll = (FScrollPane) pane.lookup(".fx-diff-scroll");
            assertNotNull(scroll);
            scroll.setVvalue(0.8);
            settle(pane);
            pane.selectFileForTest("src/B.java");
            assertEquals(I18n.get(I18nKeys.UI_GIT_COMPARE_LOADING), pane.noticeText());
            assertEquals(0.0, scroll.getVvalue(), 0.001, "切换文件后 diff 应回到顶部");
            pane.selectFileForTest("src/A.java");
        });
        drainFx();
        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            assertEquals("src/A.java", pane.selectedFile());
            assertEquals(6, pane.totalRowCount(), "B 的过期结果不能覆盖 A");
            assertEquals("", pane.noticeText());
        });
    }

    /** 交换分支会反向重读比较结果并尽量保留当前文件；刷新按当前方向重读。 */
    @Test
    void swapAndRefreshReloadComparison() throws Exception {
        List<String> calls = new ArrayList<>();
        GitBranchCompare forward = data(List.of(
            new GitBranchCompare.ChangedFile("src/A.java", "M", 1, 0),
            new GitBranchCompare.ChangedFile("src/B.java", "M", 2, 0)),
            List.of(commit("a1", "ahead")), List.of());
        GitBranchCompare reverse = new GitBranchCompare(true, "", 3, 4,
            List.of(), List.of(commit("b1", "behind")),
            List.of(new GitBranchCompare.ChangedFile("src/B.java", "M", 2, 0)));
        BranchComparePane[] paneRef = new BranchComparePane[1];
        runFx(() -> paneRef[0] = mount(forward, (from, to) -> {
            calls.add(from + "->" + to);
            return "feature".equals(from) ? reverse : forward;
        }, (b, t, path) -> new GitService.DiffResult(oneChangeDiff(path), false, false, ""),
            commit -> { }));

        fx(() -> paneRef[0].selectFileForTest("src/B.java"));
        drainFx();
        fx(() -> {
            settle(paneRef[0]);
            assertEquals("src/B.java", paneRef[0].selectedFile());
            paneRef[0].swapForTest();
        });
        drainFx();
        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            assertEquals(List.of("feature->main"), calls);
            assertEquals("feature", pane.baseForTest());
            assertEquals("main", pane.targetForTest());
            assertEquals("src/B.java", pane.selectedFile(), "交换后仍存在当前文件则保持选中");
            assertEquals(1, pane.fileRowCount());
            pane.refreshForTest();
        });
        drainFx();
        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            assertEquals(2, calls.size());
            assertEquals("feature->main", calls.get(1));
            assertEquals("src/B.java", pane.selectedFile());
        });
    }

    /** 点击侧栏提交行回调打开提交详情。 */
    @Test
    void commitRowOpensCommitDetail() throws Exception {
        AtomicReference<GitHistory.Commit> opened = new AtomicReference<>();
        GitHistory.Commit commit = commit("abcdef1234567", "subject one");
        GitBranchCompare data = data(List.of(), List.of(commit), List.of());
        BranchComparePane[] paneRef = new BranchComparePane[1];
        runFx(() -> paneRef[0] = mount(data, (b, t) -> data,
            (b, t, path) -> new GitService.DiffResult("", false, false, ""),
            opened::set));

        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            Node row = pane.lookup(".fx-compare-commit-row");
            assertNotNull(row);
            row.getOnMouseClicked().handle(click());
            assertNotNull(opened.get());
            assertEquals("abcdef1234567", opened.get().hash());
        });
    }

    /** 预览分支比较：点击提交打开提交详情页签，再双击文件打开提交内 diff 页签。 */
    @Test
    void previewBranchCompareOpensCommitDetailAndDiffTabs() throws Exception {
        StackPane[] rootRef = new StackPane[1];
        fx(() -> {
            Workbench workbench = new Workbench("branch-compare");
            StackPane root = new StackPane(workbench);
            Scene scene = new Scene(root, 1440, 900);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/panels.css",
                "pages/shell.css", "pages/file.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            rootRef[0] = root;
        });
        drainFx();
        CommitDetailPane[] detailRef = new CommitDetailPane[1];
        fx(() -> {
            StackPane root = rootRef[0];
            settle(root);
            assertNotNull(root.lookup(".fx-compare-pane"));
            Node row = root.lookup(".fx-compare-commit-row");
            assertNotNull(row, "预览数据应包含可点击的独有提交");
            row.getOnMouseClicked().handle(click());
            CommitDetailPane detail = (CommitDetailPane) root.lookup(".fx-commit-detail-pane");
            assertNotNull(detail, "点击提交应打开提交详情页签");
            detailRef[0] = detail;
        });
        drainFx();
        fx(() -> {
            StackPane root = rootRef[0];
            detailRef[0].detailView().openFile(0);
            settle(root);
            assertNotNull(root.lookup(".fx-diff-pane"), "双击详情文件应复用提交内 diff 页签");
        });
    }

    private static MouseEvent click() {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
            MouseButton.PRIMARY, 1, false, false, false, false, false, false, false,
            false, false, false, null);
    }

    private static BranchComparePane mount(GitBranchCompare data,
                                           BranchComparePane.CompareLoader compareLoader,
                                           BranchComparePane.DiffLoader diffLoader,
                                           java.util.function.Consumer<GitHistory.Commit> open) {
        BranchComparePane pane = new BranchComparePane("main", "feature", data,
            compareLoader, diffLoader, DIRECT,
            (action, code, shift, ctrl, alt) -> false, open);
        StackPane root = new StackPane(pane);
        Scene scene = new Scene(root, 1000, 500);
        for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
            "theme/theme-dark.css", "components/components.css", "pages/panels.css",
            "pages/shell.css", "pages/file.css")) {
            scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
        }
        root.applyCss();
        root.layout();
        return pane;
    }

    private static GitBranchCompare data(List<GitBranchCompare.ChangedFile> files,
                                         List<GitHistory.Commit> ahead,
                                         List<GitHistory.Commit> behind) {
        return new GitBranchCompare(true, "", ahead.size(), behind.size(), ahead, behind, files);
    }

    private static GitHistory.Commit commit(String hash, String subject) {
        String shortHash = hash.length() > 7 ? hash.substring(0, 7) : hash;
        return new GitHistory.Commit(hash, shortHash, List.of(), "author", 0L, List.of(), subject);
    }

    private static String oneChangeDiff(String path) {
        return "diff --git a/" + path + " b/" + path + "\n"
            + "--- a/" + path + "\n"
            + "+++ b/" + path + "\n"
            + "@@ -1,2 +1,2 @@\n"
            + " keep\n"
            + "-old\n"
            + "+new\n";
    }

    private static String twoChangeDiff(String path) {
        return "diff --git a/" + path + " b/" + path + "\n"
            + "--- a/" + path + "\n"
            + "+++ b/" + path + "\n"
            + "@@ -1,2 +1,2 @@\n"
            + " keep\n"
            + "-old\n"
            + "+new\n"
            + "@@ -20,2 +20,2 @@\n"
            + " keep2\n"
            + "-old2\n"
            + "+new2\n";
    }

    private static List<String> rowLabelTexts(HBox row) {
        List<String> texts = new ArrayList<>();
        for (Node node : row.lookupAll(".fx-compare-file-badge")) {
            if (node instanceof Label label) {
                texts.add(label.getText());
            }
        }
        for (Node node : row.lookupAll(".fx-compare-stat")) {
            if (node instanceof Label label) {
                texts.add(label.getText());
            }
        }
        return texts;
    }

    private static void settle(Region root) {
        for (int round = 0; round < 3; round++) {
            if (root.getScene() != null) {
                Node sceneRoot = root.getScene().getRoot();
                sceneRoot.applyCss();
                if (sceneRoot instanceof Region region) {
                    region.layout();
                }
            }
            root.applyCss();
            root.layout();
        }
    }

    /** 在 FX 线程执行一步，然后在测试线程推进已排队的 runLater 回调。 */
    private static void runFx(Runnable action) throws Exception {
        fx(action);
        drainFx();
    }

    private static void drainFx() {
        for (int i = 0; i < 6; i++) {
            FutureTask<Void> task = new FutureTask<>(() -> null);
            Platform.runLater(task);
            try {
                task.get(10, TimeUnit.SECONDS);
            } catch (Exception failure) {
                throw new AssertionError(failure);
            }
        }
    }

    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }
}
