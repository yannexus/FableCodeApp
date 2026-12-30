package com.fablecode.ui.shell;

import com.fablecode.git.GitBranchCompare;
import com.fablecode.git.GitHistory;
import com.fablecode.git.GitService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.PopoverItem;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.ContextMenuEvent;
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
            (b, t, path, ignoreWs, context) -> new GitService.DiffResult(twoChangeDiff(path), false, false, ""),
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
            List<String> badges = pane.lookupAll(".fx-compare-summary-badge").stream()
                .filter(Label.class::isInstance).map(node -> ((Label) node).getText())
                .toList();
            assertTrue(badges.contains(I18n.get(I18nKeys.UI_GIT_COMPARE_AHEAD_BADGE, 1)),
                badges.toString());
            assertTrue(badges.contains(I18n.get(I18nKeys.UI_GIT_COMPARE_BEHIND_BADGE, 0)),
                badges.toString());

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

    /** 侧栏分组可折叠并在刷新后保持折叠状态；分隔条宽度夹在 200~440。 */
    @Test
    void sectionsCollapseAndSidebarResizes() throws Exception {
        GitBranchCompare data = data(List.of(
            new GitBranchCompare.ChangedFile("src/A.java", "M", 1, 0)),
            List.of(commit("a1", "ahead")), List.of());
        BranchComparePane[] paneRef = new BranchComparePane[1];
        runFx(() -> paneRef[0] = mount(data, (b, t) -> data,
            (b, t, path, ignoreWs, context) -> new GitService.DiffResult(oneChangeDiff(path), false, false, ""),
            commit -> { }));

        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            assertTrue(pane.sectionVisibleForTest("ahead"));
            assertTrue(pane.sectionVisibleForTest("behind"));
            assertTrue(pane.sectionVisibleForTest("files"));
            Node head = pane.sectionHeadForTest(0);
            assertNotNull(head);
            head.getOnMouseClicked().handle(click());
            assertFalse(pane.sectionVisibleForTest("ahead"));
            assertTrue(pane.sectionVisibleForTest("files"));

            double initial = pane.sidebarWidthForTest();
            assertTrue(initial >= 200 && initial <= 440, "initial width " + initial);
            pane.setSidebarWidthForTest(360);
            assertEquals(360, pane.sidebarWidthForTest(), 1.0);
            pane.setSidebarWidthForTest(900);
            assertEquals(440, pane.sidebarWidthForTest(), 1.0);
            pane.setSidebarWidthForTest(20);
            assertEquals(200, pane.sidebarWidthForTest(), 1.0);
            pane.refreshForTest();
        });
        drainFx();
        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            assertFalse(pane.sectionVisibleForTest("ahead"), "刷新后保持折叠");
            assertTrue(pane.sectionVisibleForTest("behind"));
            Node head = pane.sectionHeadForTest(0);
            assertNotNull(head);
            head.getOnMouseClicked().handle(click());
            assertTrue(pane.sectionVisibleForTest("ahead"));
        });
    }

    /** 连续切换文件时旧请求的异步结果被丢弃，并复位 diff 滚动位置。 */
    @Test
    void staleDiffResultIsIgnoredAndScrollResets() throws Exception {
        GitBranchCompare data = data(List.of(
            new GitBranchCompare.ChangedFile("src/A.java", "M", 2, 1),
            new GitBranchCompare.ChangedFile("src/B.java", "M", 1, 0)), List.of(), List.of());
        BranchComparePane[] paneRef = new BranchComparePane[1];
        runFx(() -> paneRef[0] = mount(data, (b, t) -> data, (b, t, path, ignoreWs, context) -> {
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
        }, (b, t, path, ignoreWs, context) -> new GitService.DiffResult(oneChangeDiff(path), false, false, ""),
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

    /** ref 选择浮层：点击基准标签加载分支 / 标签 / 提交列表，点标签项触发重读。 */
    @Test
    void refPopoverLoadsAndSelectsTarget() throws Exception {
        GitBranchCompare forward = data(List.of(
            new GitBranchCompare.ChangedFile("src/A.java", "M", 1, 0)), List.of(), List.of());
        GitBranchCompare tagged = data(List.of(
            new GitBranchCompare.ChangedFile("src/B.java", "M", 2, 0)), List.of(), List.of());
        BranchComparePane[] paneRef = new BranchComparePane[1];
        runFx(() -> {
            paneRef[0] = mount(forward, (from, to) -> "v1.0.0".equals(to) ? tagged : forward,
                (b, t, path, ignoreWs, context) ->
                    new GitService.DiffResult(oneChangeDiff(path), false, false, ""),
                commit -> { });
            paneRef[0].setRefLoader(() -> List.of(
                new BranchComparePane.RefOption("branch", "main", "main"),
                new BranchComparePane.RefOption("tag", "v1.0.0", "v1.0.0"),
                new BranchComparePane.RefOption("commit", "abcdef1234", "abcdef1  subject")));
        });

        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            Node target = pane.lookup(".fx-compare-branch-target");
            assertNotNull(target);
            target.getOnMouseClicked().handle(click());
        });
        drainFx();
        fx(() -> {
            BranchComparePane pane = paneRef[0];
            assertTrue(pane.refPopoverForTest().isShowing());
            PopoverItem target = null;
            for (Node node : pane.refPopoverForTest().lookupAll(".f-popover-item")) {
                if (!(node instanceof PopoverItem item)) {
                    continue;
                }
                boolean match = item.lookupAll(".f-popover-item-title").stream()
                    .anyMatch(n -> n instanceof Label label && "v1.0.0".equals(label.getText()));
                if (match) {
                    target = item;
                }
            }
            assertNotNull(target, "浮层应列出标签 ref");
            target.fire();
        });
        drainFx();
        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            assertFalse(pane.refPopoverForTest().isShowing());
            assertEquals("v1.0.0", pane.targetForTest());
            assertEquals("src/B.java", pane.selectedFile());
        });
    }

    /** 文件行右键菜单触发复制 / 打开版本 / 打开工作区文件 / 工作区比较回调。 */
    @Test
    void fileRowMenuTriggersFileActions() throws Exception {
        List<String> calls = new ArrayList<>();
        GitBranchCompare data = data(List.of(
            new GitBranchCompare.ChangedFile("src/A.java", "M", 1, 0)), List.of(), List.of());
        BranchComparePane[] paneRef = new BranchComparePane[1];
        runFx(() -> paneRef[0] = mount(data, (b, t) -> data,
            (b, t, path, ignoreWs, context) ->
                new GitService.DiffResult(oneChangeDiff(path), false, false, ""),
            commit -> { }));

        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            pane.setOnOpenRefFile((ref, path) -> calls.add("ref:" + ref + ":" + path));
            pane.setOnOpenWorkingFile(path -> calls.add("work:" + path));
            pane.setOnOpenRefWorkingDiff((ref, path) -> calls.add("diff:" + ref + ":" + path));
            HBox row = pane.fileRowForTest("src/A.java");
            row.fireEvent(new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                0, 0, 0, 0, false, null));
            FPopover menu = pane.fileMenuForTest();
            assertFalse(menu.items().isEmpty());
            for (PopoverItem item : List.copyOf(menu.items())) {
                item.fire();
            }
            assertTrue(calls.contains("ref:main:src/A.java"), calls.toString());
            assertTrue(calls.contains("ref:feature:src/A.java"), calls.toString());
            assertTrue(calls.contains("work:src/A.java"), calls.toString());
            assertTrue(calls.contains("diff:feature:src/A.java"), calls.toString());
        });
    }

    /** 页面内切换任意 ref：选择标签反向重读，选择另一个 ref，以及选中另一侧时交换。 */
    @Test
    void selectsRefsAndReloadsComparison() throws Exception {
        List<String> calls = new ArrayList<>();
        GitBranchCompare forward = data(List.of(
            new GitBranchCompare.ChangedFile("src/A.java", "M", 1, 0)),
            List.of(commit("a1", "ahead")), List.of());
        GitBranchCompare tagged = data(List.of(
            new GitBranchCompare.ChangedFile("src/B.java", "M", 2, 0)),
            List.of(), List.of());
        BranchComparePane[] paneRef = new BranchComparePane[1];
        runFx(() -> paneRef[0] = mount(forward, (from, to) -> {
            calls.add(from + "->" + to);
            return "v1.0.0".equals(to) ? tagged : forward;
        }, (b, t, path, ignoreWs, context) ->
            new GitService.DiffResult(oneChangeDiff(path), false, false, ""), commit -> { }));

        fx(() -> paneRef[0].selectRefForTest(false, "v1.0.0"));
        drainFx();
        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            assertEquals(List.of("main->v1.0.0"), calls);
            assertEquals("main", pane.baseForTest());
            assertEquals("v1.0.0", pane.targetForTest());
            assertEquals("src/B.java", pane.selectedFile());
            assertEquals(1, pane.fileRowCount());
            pane.selectRefForTest(true, "v1.0.0");
        });
        drainFx();
        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            assertEquals("v1.0.0->main", calls.get(calls.size() - 1));
            assertEquals("v1.0.0", pane.baseForTest(), "选到另一侧 ref 时交换基准与目标");
            assertEquals("main", pane.targetForTest());
            assertEquals("src/A.java", pane.selectedFile());
        });
    }

    /** 忽略空白 / 更多上下文会带参数重载 diff；统一与并排模式可切换。 */
    @Test
    void diffOptionsReloadAndUnifiedModeSwitches() throws Exception {
        boolean[] lastIgnore = new boolean[1];
        int[] lastContext = new int[1];
        int[] loads = new int[1];
        GitBranchCompare data = data(List.of(
            new GitBranchCompare.ChangedFile("src/A.java", "M", 1, 0)), List.of(), List.of());
        BranchComparePane[] paneRef = new BranchComparePane[1];
        runFx(() -> paneRef[0] = mount(data, (b, t) -> data,
            (b, t, path, ignoreWs, context) -> {
                loads[0]++;
                lastIgnore[0] = ignoreWs;
                lastContext[0] = context;
                return new GitService.DiffResult(twoChangeDiff(path), false, false, "");
            }, commit -> { }));

        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            assertEquals(1, loads[0]);
            assertFalse(lastIgnore[0]);
            assertEquals(3, lastContext[0]);
            assertEquals(6, pane.totalRowCount());
            pane.toggleIgnoreWhitespaceForTest();
        });
        drainFx();
        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            assertEquals(2, loads[0]);
            assertTrue(lastIgnore[0]);
            assertEquals(6, pane.totalRowCount());
            pane.toggleMoreContextForTest();
        });
        drainFx();
        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            assertEquals(3, loads[0]);
            assertEquals(10, lastContext[0]);
            pane.setUnifiedModeForTest(true);
            settle(pane);
            assertTrue(pane.unifiedModeForTest());
            assertEquals(8, pane.totalRowCount());
            assertEquals(I18n.get(I18nKeys.UI_GIT_COMPARE_CHANGE_COUNT, 2),
                pane.changePositionText());
            pane.setUnifiedModeForTest(false);
            settle(pane);
            assertFalse(pane.unifiedModeForTest());
            assertEquals(6, pane.totalRowCount());
        });
    }

    /** diff 内搜索按回车逐处定位并高亮，切换统一模式后行号映射也正确。 */
    @Test
    void searchLocatesAndHighlightsMatches() throws Exception {
        GitBranchCompare data = data(List.of(
            new GitBranchCompare.ChangedFile("src/A.java", "M", 1, 0)), List.of(), List.of());
        BranchComparePane[] paneRef = new BranchComparePane[1];
        runFx(() -> paneRef[0] = mount(data, (b, t) -> data,
            (b, t, path, ignoreWs, context) ->
                new GitService.DiffResult(twoChangeDiff(path), false, false, ""),
            commit -> { }));

        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            pane.searchForTest("new");
            assertEquals(I18n.get(I18nKeys.UI_GIT_COMPARE_CHANGE_POSITION, 1, 2),
                pane.searchStatusText());
            assertTrue(pane.highlightedRowForTest() >= 0);
            int first = pane.highlightedRowForTest();
            pane.searchForTest("new");
            assertEquals(I18n.get(I18nKeys.UI_GIT_COMPARE_CHANGE_POSITION, 2, 2),
                pane.searchStatusText());
            assertTrue(pane.highlightedRowForTest() > first, "第二次回车跳到下一处命中");

            pane.searchForTest("zzz");
            assertEquals(I18n.get(I18nKeys.UI_GIT_COMPARE_SEARCH_EMPTY), pane.searchStatusText());
            assertEquals(-1, pane.highlightedRowForTest());

            pane.setUnifiedModeForTest(true);
            settle(pane);
            assertEquals("", pane.searchStatusText());
            pane.searchForTest("new2");
            assertEquals(I18n.get(I18nKeys.UI_GIT_COMPARE_CHANGE_POSITION, 1, 1),
                pane.searchStatusText());
            assertEquals(7, pane.highlightedRowForTest(), "统一视图里命中 ADDED 行（忽略文件头）");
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
            (b, t, path, ignoreWs, context) -> new GitService.DiffResult("", false, false, ""),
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

    /** 左栏分隔手柄贴右缘并有调整宽度光标；纵向滚动条贴边；长路径出现横向滚动条并可滚动。 */
    @Test
    void sidebarHandleTouchesEdgeAndSupportsHorizontalScroll() throws Exception {
        List<GitBranchCompare.ChangedFile> files = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            files.add(new GitBranchCompare.ChangedFile(
                "src/main/java/com/example/very/long/package/name/FileNumber" + i + ".java",
                "M", i + 1, i));
        }
        GitBranchCompare data = data(files, List.of(), List.of());
        BranchComparePane[] paneRef = new BranchComparePane[1];
        runFx(() -> paneRef[0] = mount(data, (b, t) -> data,
            (b, t, path, ignoreWs, context) ->
                new GitService.DiffResult(oneChangeDiff(path), false, false, ""),
            commit -> { }));

        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            FScrollPane side = pane.sideScrollForTest();
            Region handle = pane.sidebarHandleForTest();
            assertFalse(side.isFitToWidth(), "左栏需保持内容自然宽度才能横向滚动");
            assertEquals(Cursor.H_RESIZE, handle.getCursor(), "分隔手柄必须显示调整宽度光标");

            Bounds scrollBounds = side.localToScene(side.getBoundsInLocal());
            Bounds handleBounds = handle.localToScene(handle.getBoundsInLocal());
            assertEquals(scrollBounds.getMaxX(), handleBounds.getMaxX(), 0.5,
                "分隔手柄应贴在面板右缘");
            assertEquals(4.0, handleBounds.getWidth(), 0.5);
            Node vbar = side.lookup(".scroll-bar:vertical");
            assertNotNull(vbar);
            assertTrue(vbar.isVisible());
            assertEquals(scrollBounds.getMaxX(),
                vbar.localToScene(vbar.getBoundsInLocal()).getMaxX(), 0.5,
                "纵向滚动条应贴右边框");
            Node hbar = side.lookup(".scroll-bar:horizontal");
            assertNotNull(hbar);
            assertTrue(hbar.isVisible(), "长路径应出现横向滚动条");
            assertTrue(side.getContent().prefWidth(-1) > side.getViewportBounds().getWidth() + 100,
                "内容自然宽应超过视口宽");

            double before = pane.sidebarWidthForTest();
            Bounds hb = handle.localToScene(handle.getBoundsInLocal());
            double x = hb.getMaxX() - 1;
            double y = hb.getMinY() + 20;
            handle.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, x, y));
            handle.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, x + 80, y));
            handle.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, x + 80, y));
            settle(pane);
            assertEquals(Math.min(440, before + 80), pane.sidebarWidthForTest(), 1.0,
                "拖动分隔手柄应改变侧栏宽度");

            // 真实拖拽中手柄会跟手移动；即使拖拽事件目标变成侧栏其他节点，也应继续改宽。
            double afterFirstDrag = pane.sidebarWidthForTest();
            Bounds hb2 = handle.localToScene(handle.getBoundsInLocal());
            double x2 = hb2.getMaxX() - 1;
            double y2 = hb2.getMinY() + 20;
            handle.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, x2, y2));
            side.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, x2 - 30, y2));
            side.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, x2 - 30, y2));
            settle(pane);
            assertEquals(Math.max(200, afterFirstDrag - 30), pane.sidebarWidthForTest(), 1.0,
                "拖拽目标离开手柄时仍应继续调整宽度");
            double settled = pane.sidebarWidthForTest();
            side.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, x2 + 20, y2));
            assertEquals(settled, pane.sidebarWidthForTest(), 0.01,
                "松手后不应再响应拖拽");

            String longPath = files.get(0).path();
            double beforeScroll = pane.fileRowForTest(longPath).localToScene(0, 0).getX();
            side.setHvalue(1);
            settle(pane);
            double afterScroll = pane.fileRowForTest(longPath).localToScene(0, 0).getX();
            assertTrue(afterScroll < beforeScroll - 100,
                "横向滚动应带动行内容左移：" + beforeScroll + " -> " + afterScroll);
        });
    }

    /** 中央区被压窄时 HBox 不能把侧栏压回最小宽度，拖宽必须真实生效。 */
    @Test
    void sidebarWidthSurvivesNarrowPaneLayout() throws Exception {
        GitBranchCompare data = data(List.of(
            new GitBranchCompare.ChangedFile("src/A.java", "M", 1, 0)), List.of(), List.of());
        BranchComparePane[] paneRef = new BranchComparePane[1];
        runFx(() -> paneRef[0] = mountAt(data, (b, t) -> data,
            (b, t, path, ignoreWs, context) ->
                new GitService.DiffResult(oneChangeDiff(path), false, false, ""),
            commit -> { }, 600));

        fx(() -> {
            BranchComparePane pane = paneRef[0];
            settle(pane);
            assertEquals(260.0, pane.sideScrollForTest().getWidth(), 1.0,
                "窄中央区下初始侧栏宽度仍应是 260");
            Region handle = pane.sidebarHandleForTest();
            Bounds hb = handle.localToScene(handle.getBoundsInLocal());
            double x = hb.getMaxX() - 1;
            double y = hb.getMinY() + 20;
            handle.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, x, y));
            handle.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, x + 80, y));
            handle.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, x + 80, y));
            settle(pane);
            assertEquals(340.0, pane.sideScrollForTest().getWidth(), 1.0,
                "窄中央区下拖动也要真实变宽：" + pane.sideScrollForTest().getWidth());
        });
    }

    /** 预览分支比较：文件右键菜单打开 ref 版本文件页签与工作区比较 diff 页签。 */
    @Test
    void previewFileMenuOpensRefVersionAndWorktreeDiffTabs() throws Exception {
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
        fx(() -> {
            StackPane root = rootRef[0];
            settle(root);
            BranchComparePane pane = (BranchComparePane) root.lookup(".fx-compare-pane");
            assertNotNull(pane);
            String path = pane.selectedFile();
            HBox row = pane.fileRowForTest(path);
            row.fireEvent(new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                0, 0, 0, 0, false, null));
            List<PopoverItem> items = List.copyOf(pane.fileMenuForTest().items());
            assertTrue(items.size() >= 5, items.toString());
            items.get(1).fire();
            items.get(4).fire();
            settle(root);
        });
        drainFx();
        fx(() -> {
            StackPane root = rootRef[0];
            settle(root);
            List<String> labels = root.lookupAll(".f-tab-label").stream()
                .filter(Label.class::isInstance).map(node -> ((Label) node).getText())
                .toList();
            assertTrue(labels.stream().anyMatch(text -> text.contains(" @ ")),
                labels.toString());
            assertTrue(labels.stream().anyMatch(text -> text.contains("vs working tree")),
                labels.toString());
        });
    }

    private static MouseEvent click() {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
            MouseButton.PRIMARY, 1, false, false, false, false, false, false, false,
            false, false, false, null);
    }

    private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null);
    }

    private static BranchComparePane mount(GitBranchCompare data,
                                           BranchComparePane.CompareLoader compareLoader,
                                           BranchComparePane.DiffLoader diffLoader,
                                           java.util.function.Consumer<GitHistory.Commit> open) {
        return mountAt(data, compareLoader, diffLoader, open, 1000);
    }

    private static BranchComparePane mountAt(GitBranchCompare data,
                                             BranchComparePane.CompareLoader compareLoader,
                                             BranchComparePane.DiffLoader diffLoader,
                                             java.util.function.Consumer<GitHistory.Commit> open,
                                             double width) {
        BranchComparePane pane = new BranchComparePane("main", "feature", data,
            compareLoader, diffLoader, DIRECT,
            (action, code, shift, ctrl, alt) -> false, open);
        StackPane root = new StackPane(pane);
        Scene scene = new Scene(root, width, 500);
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
