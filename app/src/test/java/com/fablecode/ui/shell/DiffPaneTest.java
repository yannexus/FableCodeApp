package com.fablecode.ui.shell;

import com.fableui.ui.components.FTextSelection;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane.ScrollBarPolicy;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * diff 页签：行渲染、提示条、虚拟化窗口。
 */
class DiffPaneTest {

    /** 大 diff 的行数：远大于视口，用来验证只渲染窗口。 */
    private static final int LARGE_DIFF_LINES = 5_000;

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

    /** 普通 diff：隐藏提示、显示行，行数等于解析结果（去掉文件头）。 */
    @Test
    void rendersDiffLinesWithoutNotice() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff(sampleDiff(), false, false, "");
            assertEquals("", pane.noticeText());
            assertTrue(pane.showingLines());
            assertEquals(6, pane.totalLineCount(), "hunk + 2 上下文 + 1 删除 + 2 新增");
        });
    }

    /** 二进制文件只给提示，不渲染行。 */
    @Test
    void binaryShowsNoticeWithoutLines() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff("Binary files a/x.bin and b/x.bin differ", true, false, "");
            assertTrue(pane.noticeText().startsWith("Binary file"), pane.noticeText());
            assertFalse(pane.showingLines());
        });
    }

    /** 工作区没有改动时给空态提示。 */
    @Test
    void emptyDiffShowsNotice() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff("", false, false, "");
            assertEquals("No changes in the working tree", pane.noticeText());
            assertFalse(pane.showingLines());
        });
    }

    /** 超限截断：提示与内容同时存在。 */
    @Test
    void truncatedDiffKeepsLinesAndNotice() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff(sampleDiff(), false, true, "");
            assertTrue(pane.noticeText().startsWith("Diff is too large"), pane.noticeText());
            assertTrue(pane.showingLines());
            assertTrue(pane.totalLineCount() > 0);
        });
    }

    /** 读取失败：提示里带上 git 的错误信息。 */
    @Test
    void failureShowsErrorText() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff("", false, false, "not a git repository");
            assertTrue(pane.noticeText().contains("not a git repository"), pane.noticeText());
            assertFalse(pane.showingLines());
        });
    }

    /** 大 diff 只渲染视口窗口；滚到底能看到最后一行。 */
    @Test
    void largeDiffRendersOnlyVisibleWindow() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff(largeDiff(), false, false, "");
            pane.diffScroll().layout();
            pane.getParent().layout();
            assertEquals(LARGE_DIFF_LINES + 1, pane.totalLineCount(), "hunk + 5000 行");
            assertEquals(1, pane.firstRenderedLine());
            assertTrue(pane.renderedLineCount() < 60,
                "视口约 30 行 + overscan，实际 " + pane.renderedLineCount());

            pane.diffScroll().setVvalue(1);
            pane.diffScroll().layout();
            pane.getParent().layout();
            assertEquals(LARGE_DIFF_LINES + 1, pane.lastRenderedLine());
            assertTrue(pane.renderedLineCount() < 60,
                "滚动后仍只保留窗口行，实际 " + pane.renderedLineCount());
        });
    }

    /** 连续选中多行 diff 时，选区带铺满行高且相邻行首尾重叠，不出现横向断裂带。 */
    @Test
    void multiLineSelectionBandsTouchWithoutVerticalGap() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff(sampleDiff(), false, false, "");
            pane.diffScroll().layout();
            pane.getParent().layout();
            List<Text> texts = visibleTexts(pane);
            dragSelect(texts.getFirst(), texts.get(texts.size() - 1));

            List<Bounds> bands = pane.lookupAll(".f-text-selection-layer").stream()
                .filter(javafx.scene.shape.Path.class::isInstance)
                .map(node -> node.localToScene(node.getBoundsInLocal()))
                .sorted(Comparator.comparingDouble(Bounds::getMinY))
                .toList();
            assertTrue(bands.size() >= 2, "multiple diff rows should have selection bands");
            for (int i = 0; i < bands.size(); i++) {
                assertTrue(bands.get(i).getHeight() >= DiffLinesView.ROW_HEIGHT - 1.0,
                    "diff selection band must cover full row height: " + bands.get(i));
                if (i > 0) {
                    assertTrue(bands.get(i).getMinY() <= bands.get(i - 1).getMaxY() + 0.01,
                        "adjacent selected diff row bands must overlap or touch: prev="
                            + bands.get(i - 1) + " next=" + bands.get(i));
                }
            }
        });
    }

    /** diff 正文可拖选；行号与 +/- 标记不进入复制内容。 */
    @Test
    void dragSelectsDiffTextWithoutNumbersOrMarks() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff(sampleDiff(), false, false, "");
            pane.diffScroll().layout();
            pane.getParent().layout();

            List<Text> texts = visibleTexts(pane);
            dragSelect(texts.getFirst(), texts.getLast());

            FTextSelection selection = pane.textSelection();
            assertTrue(selection.hasSelection(), selection.debugState());
            String selected = selection.selectedText();
            assertTrue(selected.contains("keep"), selected);
            assertTrue(selected.contains("old"), selected);
            assertTrue(selected.contains("new"), selected);
            assertTrue(selected.contains("extra"), selected);
            for (String line : selected.lines().toList()) {
                assertFalse(line.matches("^\\d.*"), "line numbers must not be copied: " + line);
                assertFalse(line.startsWith("+") || line.startsWith("-"),
                    "change marks must not be copied: " + line);
            }
        });
    }

    /** 增删行底色铺满整行时，正文在行盒里垂直居中。 */
    @Test
    void diffTextIsVerticallyCenteredInRow() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff(sampleDiff(), false, false, "");
            pane.diffScroll().layout();
            pane.getParent().layout();

            HBox row = (HBox) pane.lookup(".fx-diff-line");
            Text text = (Text) row.lookup(".fx-diff-text");
            Bounds bounds = text.getBoundsInParent();
            assertEquals(DiffLinesView.ROW_HEIGHT / 2, bounds.getCenterY(), 1.0,
                "diff text must sit on the row centre: " + bounds);
        });
    }

    /** 长行 diff：横向滚动条出现，内容宽于视口。 */
    @Test
    void longDiffLineShowsHorizontalScrollBar() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff("@@ -1,2 +1,2 @@\n keep\n+" + "z".repeat(400) + "\n", false, false, "");
            settle(pane);
            assertEquals(ScrollBarPolicy.AS_NEEDED, pane.diffScroll().getHbarPolicy(),
                "横向条必须按需出现，不能永久隐藏");
            assertTrue(horizontalBarVisible(pane), "900px 视口放不下 400 列 diff 行，应出现横向滚动条");
            assertTrue(pane.diffScroll().getContent().prefWidth(-1)
                    > pane.diffScroll().getViewportBounds().getWidth(),
                "内容宽应大于视口宽：" + pane.diffScroll().getContent().prefWidth(-1)
                    + " vs " + pane.diffScroll().getViewportBounds().getWidth());
        });
    }

    /** 短行 diff 不凭空长横向滚动条。 */
    @Test
    void shortDiffHidesHorizontalScrollBar() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff(sampleDiff(), false, false, "");
            settle(pane);
            assertFalse(horizontalBarVisible(pane), "短行 diff 不应出现横向滚动条");
            assertEquals(pane.diffScroll().getViewportBounds().getWidth(),
                pane.diffScroll().getContent().getLayoutBounds().getWidth(), 1.0,
                "内容应撑满视口，增删底色不留缺口");
        });
    }

    /** 横向滚到最右，内容整体左移。 */
    @Test
    void scrollsDiffHorizontallyToLineEnd() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff("@@ -1,2 +1,2 @@\n keep\n+" + "z".repeat(400) + "\n", false, false, "");
            settle(pane);
            double start = pane.diffScroll().getContent().localToScene(0, 0).getX();
            pane.diffScroll().setHvalue(1);
            settle(pane);
            double end = pane.diffScroll().getContent().localToScene(0, 0).getX();
            assertTrue(end < start - 100, "滚到行尾时内容应整体左移：" + start + " -> " + end);
        });
    }

    /** 横向滚动条是否可见。 */
    private static boolean horizontalBarVisible(DiffPane pane) {
        javafx.scene.Node bar = pane.lookup(".scroll-bar:horizontal");
        return bar != null && bar.isVisible();
    }

    /** 反复布局，直到内容宽度测量带来的二次布局收敛。 */
    private static void settle(DiffPane pane) {
        for (int round = 0; round < 3; round++) {
            pane.getParent().applyCss();
            pane.getParent().layout();
            pane.diffScroll().layout();
        }
    }

    /** 当前窗口里的 diff 正文，按屏幕从上到下排列。 */
    private static List<Text> visibleTexts(DiffPane pane) {
        return pane.lookupAll(".fx-diff-text").stream()
            .filter(node -> node instanceof Text)
            .map(node -> (Text) node)
            .sorted(Comparator.comparingDouble(node -> node.localToScene(0, 0).getY()))
            .toList();
    }

    /** 从第一个文本的开头拖到第二个文本的末尾。 */
    private static void dragSelect(Text start, Text end) {
        Point2D from = start.localToScene(1, start.getLayoutBounds().getHeight() / 2);
        Point2D to = end.localToScene(
            end.getLayoutBounds().getWidth() - 1, end.getLayoutBounds().getHeight() / 2);
        start.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, from.getX(), from.getY()));
        end.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, to.getX(), to.getY()));
        end.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, to.getX(), to.getY()));
    }

    /** 主键鼠标事件。 */
    private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null);
    }

    /** 把面板挂到 900x600 的场景里并加载主题样式。 */
    private static DiffPane mount() {
        DiffPane pane = new DiffPane();
        StackPane root = new StackPane(pane);
        Scene scene = new Scene(root, 900, 600);
        for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
            "theme/theme-dark.css", "components/components.css", "pages/file.css")) {
            scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
        }
        root.applyCss();
        root.layout();
        return pane;
    }

    /** 固定样例：一个 hunk、两行上下文、一行删除、一行新增。 */
    private static String sampleDiff() {
        return "diff --git a/a.txt b/a.txt\n"
            + "index 111..222 100644\n"
            + "--- a/a.txt\n"
            + "+++ b/a.txt\n"
            + "@@ -1,3 +1,4 @@\n"
            + " keep\n"
            + " second\n"
            + "-old\n"
            + "+new\n"
            + "+extra\n";
    }

    /** 大 diff：一个超长 hunk，行号连续。 */
    private static String largeDiff() {
        StringBuilder text = new StringBuilder();
        text.append("diff --git a/big.txt b/big.txt\n");
        text.append("--- a/big.txt\n");
        text.append("+++ b/big.txt\n");
        text.append("@@ -1,").append(LARGE_DIFF_LINES).append(" +1,")
            .append(LARGE_DIFF_LINES).append(" @@\n");
        List<String> lines = new ArrayList<>();
        for (int index = 0; index < LARGE_DIFF_LINES; index++) {
            lines.add("+" + index);
        }
        text.append(String.join("\n", lines)).append('\n');
        return text.toString();
    }

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }
}