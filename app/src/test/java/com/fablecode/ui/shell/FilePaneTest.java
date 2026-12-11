package com.fablecode.ui.shell;

import com.fableui.ui.components.FTextSelection;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Scene;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文件预览虚拟化：大文件只建视口附近的行，滚动到尾部也不全量建节点。
 */
class FilePaneTest {

    /** 大文件行数：远大于视口能容纳的行数。 */
    private static final int LARGE_FILE_LINES = 50_000;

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

    /** 只渲染视口附近的行，行节点数不随文件行数增长。 */
    @Test
    void rendersOnlyVisibleWindow() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount(largeFile());
            assertEquals(LARGE_FILE_LINES, pane.totalLineCount(), "all lines should be scrollable, no truncation");
            assertEquals(1, pane.firstRenderedLine(), "first rendered line should be 1");
            assertTrue(pane.renderedLineCount() < 60,
                "viewport is about 30 lines + overscan, actual " + pane.renderedLineCount());
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 滚动到底部后渲染最后一行，节点数仍保持窗口大小。 */
    @Test
    void scrollsToLastLineWithoutRenderingAll() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount(largeFile());
            pane.codeScroll().setVvalue(1);
            pane.codeScroll().layout();
            pane.getParent().layout();

            assertEquals(LARGE_FILE_LINES, pane.lastRenderedLine(), "scrolling to bottom should show the last line");
            assertTrue(pane.renderedLineCount() < 60,
                "after scrolling only window lines should be kept, actual " + pane.renderedLineCount());
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 小文件照常逐行渲染，行号与内容一一对应。 */
    @Test
    void rendersSmallFileFully() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("first\nsecond\nthird");
            assertEquals(3, pane.renderedLineCount());
            assertEquals("third", pane.preview().content().substring(
                pane.preview().content().lastIndexOf('\n') + 1));
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 鼠标拖选行文字：可跨行，行号不进入复制内容。 */
    @Test
    void dragSelectsLinesWithoutGutterNumbers() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("alpha\nbravo\ncharlie\ndelta");
            List<TextFlow> rows = visibleRows(pane);
            dragSelect(rows.get(0), rows.get(2));

            FTextSelection selection = pane.textSelection();
            assertTrue(selection.hasSelection(), "drag should select code text");
            assertEquals("alpha\nbravo\ncharlie", selection.selectedText(),
                "gutter numbers must not be copied: " + selection.selectedText());
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** hover 背景铺满整行时，文字字形在行盒里垂直居中。 */
    @Test
    void rowTextIsVerticallyCenteredInRow() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("alpha\nbravo");
            HBox row = (HBox) pane.lookup(".fx-code-line");
            TextFlow text = (TextFlow) row.lookup(".fx-code-line-text");
            Text span = (Text) text.getChildren().getFirst();
            Bounds glyph = span.localToScene(span.getBoundsInLocal());
            Bounds inRow = row.sceneToLocal(glyph);
            assertEquals(CodeLinesView.ROW_HEIGHT / 2, inRow.getCenterY(), 1.0,
                "glyph must sit on the row centre: " + inRow);
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 选区存在时滚动到文件尾部，起点行仍被钉住，复制内容不变。 */
    @Test
    void selectionSurvivesScrollingAway() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount(largeFile());
            List<TextFlow> rows = visibleRows(pane);
            dragSelect(rows.get(0), rows.get(2));
            assertTrue(pane.textSelection().selectedText().startsWith("line 0"),
                pane.textSelection().selectedText());

            pane.codeScroll().setVvalue(1);
            pane.codeScroll().layout();
            pane.getParent().layout();

            assertEquals(1, pane.firstRenderedLine(),
                "pinned rows must survive the window move");
            assertEquals(LARGE_FILE_LINES, pane.lastRenderedLine(),
                "the window should still follow the scroll position");
            assertTrue(pane.renderedLineCount() < 120,
                "pinned rows stay bounded, actual " + pane.renderedLineCount());
            assertTrue(pane.textSelection().selectedText().startsWith("line 0"),
                "selection start must not be lost: " + pane.textSelection().selectedText());
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 选区高亮带按字形墨迹居中：比 TextFlow 行盒再上移半段行距。 */
    @Test
    void selectionBandIsCenteredOnGlyphs() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("alpha\nbravo");
            HBox row = (HBox) pane.lookup(".fx-code-line");
            TextFlow flow = (TextFlow) row.lookup(".fx-code-line-text");
            Text span = (Text) flow.getChildren().getFirst();
            dragSelect(flow, flow);

            javafx.scene.shape.Path band =
                (javafx.scene.shape.Path) pane.lookup(".f-text-selection-layer");
            Bounds bandInRow = row.sceneToLocal(band.localToScene(band.getBoundsInLocal()));
            Bounds glyphInRow = row.sceneToLocal(span.localToScene(span.getBoundsInLocal()));
            // TextFlow 行盒比字体自身行高多出的行距全在基线下方，带子要再上移一半。
            Text probe = new Text("Xg");
            probe.setFont(span.getFont());
            double leading = span.getLayoutBounds().getHeight() - probe.getLayoutBounds().getHeight();
            assertEquals(glyphInRow.getCenterY() - leading / 2, bandInRow.getCenterY(), 0.6,
                "band must be centred on the ink, not the line box: glyph=" + glyphInRow
                    + " leading=" + leading + " band=" + bandInRow);
            assertTrue(bandInRow.getMinY() <= glyphInRow.getMinY() + 0.5,
                "band must not start below the glyph top: glyph=" + glyphInRow
                    + " band=" + bandInRow);
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 中文 / 英文混排行：选区带上沿要盖住中文字形，不能被字形穿出去。 */
    @Test
    void selectionBandCoversCjkGlyphs() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("String s = \"中文\";");
            HBox row = (HBox) pane.lookup(".fx-code-line");
            TextFlow flow = (TextFlow) row.lookup(".fx-code-line-text");
            Text span = (Text) flow.getChildren().getFirst();
            dragSelect(flow, flow);

            javafx.scene.shape.Path band =
                (javafx.scene.shape.Path) pane.lookup(".f-text-selection-layer");
            Bounds bandInRow = row.sceneToLocal(band.localToScene(band.getBoundsInLocal()));
            Bounds glyphInRow = row.sceneToLocal(span.localToScene(span.getBoundsInLocal()));
            assertTrue(bandInRow.getMinY() < glyphInRow.getMinY(),
                "band must cover the CJK top: glyph=" + glyphInRow + " band=" + bandInRow);
            assertTrue(bandInRow.getHeight() > 15.0,
                "mixed CJK line must use a taller band: " + bandInRow);
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 当前窗口里的行文本，按屏幕从上到下排列。 */
    private static List<TextFlow> visibleRows(FilePane pane) {
        return pane.lookupAll(".fx-code-line-text").stream()
            .filter(node -> node instanceof TextFlow)
            .map(node -> (TextFlow) node)
            .sorted(Comparator.comparingDouble(node -> node.localToScene(0, 0).getY()))
            .toList();
    }

    /** 从第一个文本的开头拖到第二个文本的末尾。 */
    private static void dragSelect(TextFlow start, TextFlow end) {
        Point2D from = start.localToScene(1, start.getHeight() / 2);
        Point2D to = end.localToScene(end.getWidth() - 1, end.getHeight() / 2);
        start.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, from.getX(), from.getY()));
        end.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, to.getX(), to.getY()));
        end.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, to.getX(), to.getY()));
    }

    /** 主键鼠标事件。 */
    private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null);
    }

    /**
     * 把预览放进 900x600 的场景并完成布局。
     *
     * @param content 文件文本
     * @return 已完成布局的面板
     */
    private static FilePane mount(String content) {
        FilePane pane = new FilePane();
        StackPane root = new StackPane(pane);
        Scene scene = new Scene(root, 900, 600);
        for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
            "theme/theme-dark.css", "components/components.css", "pages/file.css")) {
            scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
        }
        root.applyCss();
        root.layout();
        pane.setFile(new WorkbenchModel.FilePreview("big.txt", "Text", content, false));
        root.applyCss();
        root.layout();
        // 行节点在 layoutChildren 里才建出来，再补一次 CSS 才能量到真实字体（Consolas 12.5）。
        root.applyCss();
        root.layout();
        return pane;
    }

    /** 构造一个大文件文本。 */
    private static String largeFile() {
        StringBuilder content = new StringBuilder();
        for (int index = 0; index < LARGE_FILE_LINES; index++) {
            content.append("line ").append(index).append('\n');
        }
        return content.toString();
    }
}
