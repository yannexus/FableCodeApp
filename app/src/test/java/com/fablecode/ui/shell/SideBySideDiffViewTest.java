package com.fablecode.ui.shell;

import com.fablecode.git.DiffText;
import com.fablecode.git.SideBySideDiff;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 并排 diff 行视图：行数映射与长 diff 虚拟化。
 */
class SideBySideDiffViewTest {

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
    }

    /** hunk / 配对修改 / 多出的新增行都映射为并排行。 */
    @Test
    void rowsMatchAlignedDiff() throws Exception {
        fx(() -> {
            SideBySideDiffView view = mount();
            String diff = """
                    diff --git a/a.txt b/a.txt
                    --- a/a.txt
                    +++ b/a.txt
                    @@ -1,3 +1,4 @@
                     keep
                     second
                    -old
                    +new
                    +extra
                    """;
            view.setRows(SideBySideDiff.align(DiffText.parse(diff)));
            settle(view);
            assertEquals(5, view.totalRowCount());
            assertEquals(5, view.renderedRowCount());
        });
    }

    /** 超长 diff 只创建视口附近的行节点。 */
    @Test
    void virtualizesLargeDiff() throws Exception {
        fx(() -> {
            SideBySideDiffView view = mount();
            StringBuilder text = new StringBuilder("@@ -1,1 +1,5000 @@\n");
            for (int i = 0; i < 5_000; i++) {
                text.append('+').append("line ").append(i).append('\n');
            }
            view.setRows(SideBySideDiff.align(DiffText.parse(text.toString())));
            settle(view);
            assertEquals(5_001, view.totalRowCount());
            assertTrue(view.renderedRowCount() < 200, "渲染行数应受视口限制：" + view.renderedRowCount());
            assertEquals(1, view.firstRenderedRow());
        });
    }

    /** 差异导航按变更块逐处移动并滚动到目标行附近。 */
    @Test
    void changeNavigationMovesBetweenChangeBlocks() throws Exception {
        fx(() -> {
            FScrollPane scroll = FScrollPane.of(null).bothDirections().fitToWidth(false);
            SideBySideDiffView view = new SideBySideDiffView(scroll);
            scroll.setContent(view);
            StackPane root = new StackPane(scroll);
            Scene scene = new Scene(root, 900, 260);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/file.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            root.applyCss();
            root.layout();

            StringBuilder text = new StringBuilder("@@ -1,1 +1,1 @@\n-old\n+new\n");
            text.append("@@ -2,300 +2,300 @@\n");
            for (int i = 0; i < 300; i++) {
                text.append(" line ").append(i).append('\n');
            }
            text.append("-old2\n+new2\n");
            view.setRows(SideBySideDiff.align(DiffText.parse(text.toString())));
            settle(view);

            assertEquals(2, view.changeCount());
            assertEquals(-1, view.changeCursor());
            assertTrue(view.nextChange());
            assertEquals(0, view.changeCursor());
            assertTrue(view.nextChange());
            assertEquals(1, view.changeCursor());
            assertTrue(scroll.getVvalue() > 0.5, "应滚动到第二处差异：" + scroll.getVvalue());
            assertTrue(view.previousChange());
            assertEquals(0, view.changeCursor());
        });
    }

    /** 修改行用行内颜色标出变化片段，上下文行不加行内标记。 */
    @Test
    void highlightsChangedSegmentsOnChangeRows() throws Exception {
        fx(() -> {
            SideBySideDiffView view = mount();
            String diff = """
                    @@ -1,2 +1,2 @@
                     keep
                    -if (count == 1) {
                    +if (count == 2) {
                    """;
            view.setRows(SideBySideDiff.align(DiffText.parse(diff)));
            settle(view);
            List<String> removed = view.lookupAll(".fx-sbs-inline-del").stream()
                .filter(javafx.scene.text.Text.class::isInstance)
                .map(node -> ((javafx.scene.text.Text) node).getText()).toList();
            List<String> added = view.lookupAll(".fx-sbs-inline-add").stream()
                .filter(javafx.scene.text.Text.class::isInstance)
                .map(node -> ((javafx.scene.text.Text) node).getText()).toList();
            assertEquals(List.of("1"), removed);
            assertEquals(List.of("2"), added);
        });
    }

    /** 修改行拆成 TextFlow span 后仍可拖选，行号不进入复制文本。 */
    @Test
    void selectsAcrossTextFlowSpansWithoutLineNumbers() throws Exception {
        fx(() -> {
            SideBySideDiffView view = mount();
            String diff = """
                    @@ -1,2 +1,2 @@
                     keep
                    -if (count == 1) {
                    +if (count == 2) {
                    """;
            view.setRows(SideBySideDiff.align(DiffText.parse(diff)));
            settle(view);
            List<Text> spans = view.lookupAll(".fx-diff-text").stream()
                .filter(Text.class::isInstance).map(Text.class::cast)
                .sorted(Comparator.comparingDouble(node -> node.localToScene(0, 0).getY()))
                .toList();
            dragSelect(spans.getFirst(), spans.getLast());
            FTextSelection selection = view.textSelection();
            assertTrue(selection.hasSelection(), selection.debugState());
            String selected = selection.selectedText();
            assertTrue(selected.contains("keep"), selected);
            assertTrue(selected.contains("if (count == 1) {"), selected);
            assertTrue(selected.contains("if (count == 2) {"), selected);
            for (String line : selected.lines().toList()) {
                assertFalse(line.matches("^\\d.*"), "line numbers must not be copied: " + line);
            }
        });
    }

    private static void dragSelect(Text start, Text end) {
        Point2D from = start.localToScene(1, start.getLayoutBounds().getHeight() / 2);
        Point2D to = end.localToScene(
            end.getLayoutBounds().getWidth() - 1, end.getLayoutBounds().getHeight() / 2);
        start.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, from.getX(), from.getY()));
        end.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, to.getX(), to.getY()));
        end.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, to.getX(), to.getY()));
    }

    private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null);
    }

    private static SideBySideDiffView mount() {
        FScrollPane scroll = FScrollPane.of(null).bothDirections().fitToWidth(false);
        SideBySideDiffView view = new SideBySideDiffView(scroll);
        scroll.setContent(view);
        StackPane root = new StackPane(scroll);
        Scene scene = new Scene(root, 900, 400);
        for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
            "theme/theme-dark.css", "components/components.css", "pages/file.css")) {
            scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
        }
        root.applyCss();
        root.layout();
        return view;
    }

    private static void settle(SideBySideDiffView view) {
        for (int round = 0; round < 3; round++) {
            if (view.getParent() != null) {
                view.getParent().applyCss();
                view.getParent().layout();
            }
            view.requestLayout();
            view.layout();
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