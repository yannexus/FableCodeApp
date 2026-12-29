package com.fablecode.ui.shell;

import com.fableui.ui.components.FTextSelection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane.ScrollBarPolicy;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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

    /**
     * 光标与选区蓝底同源：任意字体 / 行高倍率下，光标都落在蓝底正中，上下余量对称。
     */
    @Test
    void caretCenteredInSelectionBandAcrossFontsAndLineHeights() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("alpha\nbravo");
            pane.setEditable(true);
            for (var config : List.of(
                new String[]{"JetBrains Mono", "12.5", "1.55"},
                new String[]{"JetBrains Mono", "16", "1.4"},
                new String[]{"Consolas", "16", "1.8"})) {
                var sessionFonts = new com.fablecode.settings.AppSettings.Fonts(
                    "Inter", 13, "Consolas", 10.0);
                var editorFont = new com.fablecode.settings.AppSettings.EditorFont(
                    config[0], Double.parseDouble(config[1]), Double.parseDouble(config[2]));
                com.fablecode.ui.font.EditorFontStyles.apply(
                    pane.getScene(), editorFont, sessionFonts);
                pane.setEditorLineHeight(editorFont.lineHeight());
                pane.codeView().setCaret(0, 0);
                for (int i = 0; i < 2; i++) {
                    pane.getParent().applyCss();
                    pane.getParent().layout();
                }
                HBox row = (HBox) pane.lookup(".fx-code-line");
                TextFlow flow = (TextFlow) row.lookup(".fx-code-line-text");
                dragSelect(flow, flow);
                Node caret = pane.lookup(".fx-code-caret");
                javafx.scene.shape.Path band =
                    (javafx.scene.shape.Path) pane.lookup(".f-text-selection-layer");
                Bounds caretInRow = row.sceneToLocal(caret.localToScene(caret.getBoundsInLocal()));
                Bounds bandInRow = row.sceneToLocal(band.localToScene(band.getBoundsInLocal()));
                double rowCenterY = row.getLayoutBounds().getHeight() / 2.0;
                assertEquals(rowCenterY, caretInRow.getCenterY(), 1.1,
                    String.join("/", config) + " caret should stay near row centre: caret="
                        + caretInRow);
                assertTrue(caretInRow.getMinY() >= bandInRow.getMinY() - 0.5
                        && caretInRow.getMaxY() <= bandInRow.getMaxY() + 0.5,
                    String.join("/", config) + " caret must stay inside band: caret="
                        + caretInRow + " band=" + bandInRow);
                assertTrue(bandInRow.getHeight() >= row.getLayoutBounds().getHeight() - 1.0,
                    String.join("/", config) + " band should cover the full row: band="
                        + bandInRow + " rowH=" + row.getLayoutBounds().getHeight());
                pane.textSelection().clear();
                com.fablecode.ui.font.EditorFontStyles.clear(pane.getScene());
            }
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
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

    /** 外部重读：内容变化才替换正文，元数据变化不重建/不重置滚动。 */
    @Test
    void updateFileReplacesContentOnlyWhenChanged() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("first\nsecond");
            assertFalse(pane.updateFile(new WorkbenchModel.FilePreview("big.txt", "Text",
                "first\nsecond", true)), "同内容只更新元数据，不应触发正文重建");
            assertTrue(pane.preview().modified());
            assertTrue(pane.updateFile(new WorkbenchModel.FilePreview("big.txt", "Text",
                "first\nchanged", false)), "内容变化应重建正文");
            assertEquals("first\nchanged", pane.preview().content());
            assertFalse(pane.updateFile(new WorkbenchModel.FilePreview("big.txt", "Text",
                "first\nchanged", true)), "第二次同内容不再重建");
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

    /** 主字体光学中心、回退字形与行号都按墨迹居中，而不是只居中字体度量盒。 */
    @Test
    void rowOpticalCentersAlignTextFallbackGlyphsAndLineNumber() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            String emoji = Character.toString(0x1F600);
            FilePane pane = mount("HTML\nalpha\n中文\n" + emoji + "\nline 123\n{x}");
            List<HBox> rows = pane.lookupAll(".fx-code-line").stream()
                .filter(HBox.class::isInstance).map(HBox.class::cast).toList();
            assertEquals(6, rows.size());

            for (HBox row : rows) {
                Text number = (Text) row.lookup(".fx-code-line-number");
                double rowCenter = row.localToScene(0, row.getLayoutBounds().getHeight() / 2.0).getY();
                double numberCenter = number.localToScene(0, 0).getY()
                    + visualCenter(number.getFont(), number.getText());
                assertEquals(rowCenter, numberCenter, 0.35,
                    "line number ink should be optically centred: " + number.getText());
            }

            assertRowInkNearCenter(rows.get(0), "HTML", 0.85);
            assertRowInkNearCenter(rows.get(1), "alpha", 0.85);
            assertFallbackInkCentered(rows.get(2), "中文", 0.35);
            assertFallbackInkCentered(rows.get(3), emoji, 0.35);
            // 括号与同行的 x 墨迹中心对齐，不再比小写正文明显偏高。
            double bracketCenter = spanInkCenter(rows.get(5), "{");
            double xCenter = spanInkCenter(rows.get(5), "x");
            assertEquals(xCenter, bracketCenter, 0.35,
                "bracket ink should align with lowercase x-height centre");
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 取某行内指定文本 span 的墨迹中心（场景 Y 坐标）。 */
    private static double spanInkCenter(HBox row, String expectedText) {
        TextFlow flow = (TextFlow) row.lookup(".fx-code-line-text");
        Text span = flow.getChildren().stream().filter(Text.class::isInstance)
            .map(Text.class::cast).filter(t -> expectedText.equals(t.getText())).findFirst()
            .orElseThrow(() -> new AssertionError("span not found: " + expectedText));
        return span.localToScene(0, span.getBaselineOffset()).getY()
            + visualCenter(span.getFont(), span.getText());
    }

    /** 连续选中多行时，各行选区带在垂直方向首尾重叠，不出现横向断裂带。 */
    @Test
    void multiLineSelectionBandsTouchWithoutVerticalGap() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("alpha\nbravo\ncharlie");
            List<TextFlow> rows = visibleRows(pane);
            dragSelect(rows.get(0), rows.get(2));

            List<javafx.geometry.Bounds> bands = pane.lookupAll(".f-text-selection-layer").stream()
                .filter(javafx.scene.shape.Path.class::isInstance)
                .map(node -> node.localToScene(node.getBoundsInLocal()))
                .sorted(java.util.Comparator.comparingDouble(javafx.geometry.Bounds::getMinY))
                .toList();
            assertEquals(3, bands.size(), "three selected rows should each draw a band");
            for (int i = 0; i < bands.size(); i++) {
                if (i > 0) {
                    assertTrue(bands.get(i).getMinY() <= bands.get(i - 1).getMaxY() + 0.01,
                        "adjacent selected row bands must overlap or touch: prev="
                            + bands.get(i - 1) + " next=" + bands.get(i));
                }
            }
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 带光学垂直偏移的括号 span 不会让选区高亮带出现高低不一的阶梯，且仍覆盖字形。 */
    @Test
    void selectionBandStaysUniformWithOpticallyShiftedSpans() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("{x}\n中文");
            HBox row = (HBox) pane.lookup(".fx-code-line");
            TextFlow flow = (TextFlow) row.lookup(".fx-code-line-text");
            Text bracket = flow.getChildren().stream().filter(Text.class::isInstance)
                .map(Text.class::cast).filter(t -> "{".equals(t.getText())).findFirst()
                .orElseThrow();
            assertTrue(Math.abs(bracket.getTranslateY()) > 0.3,
                "bracket span should carry optical vertical shift: " + bracket.getTranslateY());
            dragSelect(flow, flow);

            javafx.scene.shape.Path band =
                (javafx.scene.shape.Path) pane.lookup(".f-text-selection-layer");
            double subTop = Double.NaN;
            double subBottom = Double.NaN;
            double firstTop = Double.NaN;
            double firstBottom = Double.NaN;
            int subpaths = 0;
            for (javafx.scene.shape.PathElement element : band.getElements()) {
                if (element instanceof javafx.scene.shape.MoveTo move) {
                    if (!Double.isNaN(subTop)) {
                        if (Double.isNaN(firstTop)) {
                            firstTop = subTop;
                            firstBottom = subBottom;
                        }
                        assertEquals(firstTop, subTop, 0.05, "selection band top must be uniform");
                        assertEquals(firstBottom, subBottom, 0.05, "selection band bottom be uniform");
                        subpaths++;
                    }
                    subTop = move.getY();
                    subBottom = move.getY();
                } else if (element instanceof javafx.scene.shape.LineTo line) {
                    subTop = Math.min(subTop, line.getY());
                    subBottom = Math.max(subBottom, line.getY());
                }
            }
            if (!Double.isNaN(subTop)) {
                if (Double.isNaN(firstTop)) {
                    firstTop = subTop;
                    firstBottom = subBottom;
                }
                assertEquals(firstTop, subTop, 0.05, "selection band top must be uniform");
                assertEquals(firstBottom, subBottom, 0.05, "selection band bottom be uniform");
                subpaths++;
            }
            assertTrue(subpaths >= 3, "each span should contribute a selection band: " + subpaths);
            Bounds bandInRow = row.sceneToLocal(band.localToScene(band.getBoundsInLocal()));
            Bounds bracketInRow = row.sceneToLocal(bracket.localToScene(bracket.getBoundsInLocal()));
            assertTrue(bandInRow.getMinY() <= bracketInRow.getMinY() + 0.5,
                "band should cover shifted bracket top");
            assertTrue(bandInRow.getMaxY() >= bracketInRow.getMaxY() - 0.5,
                "band should cover shifted bracket bottom: band=" + bandInRow
                    + " bracket=" + bracketInRow);
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 只有一种字体的行：墨迹中心应贴近行中心。 */
    private static void assertRowInkNearCenter(HBox row, String expectedText, double tolerance) {
        TextFlow flow = (TextFlow) row.lookup(".fx-code-line-text");
        Text span = flow.getChildren().stream().filter(Text.class::isInstance)
            .map(Text.class::cast).filter(t -> !t.getText().isBlank()).findFirst().orElseThrow();
        assertEquals(expectedText, span.getText());
        double rowCenter = row.localToScene(0, row.getLayoutBounds().getHeight() / 2.0).getY();
        double inkCenter = span.localToScene(0, span.getBaselineOffset()).getY()
            + visualCenter(span.getFont(), span.getText());
        assertEquals(rowCenter, inkCenter, tolerance,
            "ink should sit near row centre for " + expectedText + ", actual=" + inkCenter
                + " row=" + rowCenter);
    }

    /** CJK / emoji 回退字形行：对应 span 墨迹中心应落在行中心。 */
    private static void assertFallbackInkCentered(HBox row, String expectedText, double tolerance) {
        TextFlow flow = (TextFlow) row.lookup(".fx-code-line-text");
        Text span = flow.getChildren().stream().filter(Text.class::isInstance)
            .map(Text.class::cast).filter(t -> expectedText.equals(t.getText())).findFirst()
            .orElseThrow(() -> new AssertionError("fallback span not found: " + expectedText));
        double rowCenter = row.localToScene(0, row.getLayoutBounds().getHeight() / 2.0).getY();
        double inkCenter = span.localToScene(0, span.getBaselineOffset()).getY()
            + visualCenter(span.getFont(), span.getText());
        assertEquals(rowCenter, inkCenter, tolerance,
            "fallback ink should be centred for " + expectedText + ", actual=" + inkCenter
                + " row=" + rowCenter);
    }

    /** 与 CodeLinesView.visualCenter 同口径：VISUAL bounds 的墨迹垂直中心。 */
    private static double visualCenter(javafx.scene.text.Font font, String sample) {
        Text probe = new Text(sample);
        probe.setFont(font);
        probe.setBoundsType(javafx.scene.text.TextBoundsType.VISUAL);
        Bounds bounds = probe.getLayoutBounds();
        return (bounds.getMinY() + bounds.getMaxY()) / 2.0;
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
            // 代码页选区带铺满整行高度（上下各溢出 0.5px 与相邻行重叠），
            // 不再按字体行高截短后在行间留出缝隙。
            double rowHeight = row.getLayoutBounds().getHeight();
            assertEquals(rowHeight, bandInRow.getHeight(), 0.8,
                "editor selection band must fill the row height: band=" + bandInRow);
            assertEquals(0.0, bandInRow.getMinY(), 0.8, "band top should align to row top");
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

    /** 长行超出视口：横向滚动条出现，内容宽度大于视口。 */
    @Test
    void longLineShowsHorizontalScrollBar() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("short\n" + "x".repeat(400) + "\nalso short");
            settle(pane);
            assertEquals(ScrollBarPolicy.AS_NEEDED, pane.codeScroll().getHbarPolicy(),
                "横向条必须按需出现，不能永久隐藏");
            assertTrue(horizontalBarVisible(pane), "900px 视口放不下 400 列，应出现横向滚动条");
            assertTrue(pane.codeScroll().getContent().prefWidth(-1)
                    > pane.codeScroll().getViewportBounds().getWidth(),
                "内容宽应大于视口宽：" + pane.codeScroll().getContent().prefWidth(-1)
                    + " vs " + pane.codeScroll().getViewportBounds().getWidth());
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 短行不凭空长横向滚动条，行底色仍铺满视口。 */
    @Test
    void shortFileHidesHorizontalScrollBar() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("a\nbb\nccc");
            settle(pane);
            assertFalse(horizontalBarVisible(pane), "短行不应出现横向滚动条");
            assertEquals(pane.codeScroll().getViewportBounds().getWidth(),
                pane.codeScroll().getContent().getLayoutBounds().getWidth(), 1.0,
                "内容应撑满视口，行底色不留缺口");
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 横向滚到最右，内容整体左移，行尾能完整看到。 */
    @Test
    void scrollsHorizontallyToLineEnd() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("short\n" + "y".repeat(400) + "\nalso short");
            settle(pane);
            double start = pane.codeScroll().getContent().localToScene(0, 0).getX();
            pane.codeScroll().setHvalue(1);
            settle(pane);
            double end = pane.codeScroll().getContent().localToScene(0, 0).getX();
            assertTrue(end < start - 100, "滚到行尾时内容应整体左移：" + start + " -> " + end);
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 图片模式：小图不放大，大图等比缩到可用区域；可切回文本并支持错误提示。 */
    @Test
    void imageModeShowsImageAndFitsWithoutUpscaling() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            WritableImage small = new WritableImage(40, 20);
            FilePane pane = mountImage(small);
            assertTrue(pane.isImageMode());
            assertSame(small, pane.currentImage());
            assertTrue(pane.imageView().isVisible(), "图片节点应可见");
            assertEquals("", pane.imageNoticeText(), "正常图片不应显示提示");
            assertEquals(40, pane.imageView().getFitWidth(), 0.01, "小图保持原始宽度");
            assertEquals(20, pane.imageView().getFitHeight(), 0.01, "小图保持原始高度");

            WritableImage large = new WritableImage(1200, 800);
            assertTrue(pane.updateImage(new WorkbenchModel.FilePreview("large.png", "Image",
                "", false, ""), large, ""));
            assertSame(large, pane.currentImage());
            pane.getParent().applyCss();
            pane.getParent().layout();
            assertTrue(pane.imageView().getFitHeight() <= 600,
                "大图应等比缩到视口内：" + pane.imageView().getFitHeight());
            assertTrue(pane.imageView().getFitWidth() < 1200);
            double ratio = pane.imageView().getFitWidth() / pane.imageView().getFitHeight();
            assertEquals(1.5, ratio, 0.02, "缩放后保持宽高比");

            assertFalse(pane.updateImage(new WorkbenchModel.FilePreview("large.png", "Image",
                "", true, ""), large, ""), "图片未变不重复切换");
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 缩放：放大 / 缩小更新比例与百分比，点百分比恢复适应窗口，放大超出视口后可滚动。 */
    @Test
    void zoomInOutAndReset() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mountImage(new WritableImage(400, 200));
            assertTrue(pane.isFitZoom());
            assertEquals(1.0, pane.imageZoom(), 0.01, "小图适应窗口保持 100%");
            assertEquals("100%", pane.zoomLabelText());

            pane.zoomIn();
            assertFalse(pane.isFitZoom());
            assertEquals(1.25, pane.imageZoom(), 0.01);
            assertEquals("125%", pane.zoomLabelText());
            assertEquals(500, pane.imageView().getFitWidth(), 0.5);
            assertEquals(250, pane.imageView().getFitHeight(), 0.5);

            pane.zoomOut();
            assertEquals(1.0, pane.imageZoom(), 0.01);
            assertEquals("100%", pane.zoomLabelText());

            pane.zoomIn();
            pane.resetZoom();
            assertTrue(pane.isFitZoom());
            assertEquals(1.0, pane.imageZoom(), 0.01);
            assertEquals("100%", pane.zoomLabelText());
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 大图放大后舞台超出视口，滚动区可滚动；缩放比例有上下限。 */
    @Test
    void zoomedImageCanScrollAndIsClamped() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mountImage(new WritableImage(2000, 1000));
            assertTrue(pane.isFitZoom());
            assertTrue(pane.imageZoom() < 1.0, "大图适应窗口应缩小");
            assertTrue(pane.imageView().getFitWidth() <= 900, "适应后宽度不超过视口");

            pane.zoomIn();
            pane.getParent().applyCss();
            pane.getParent().layout();
            assertTrue(pane.imageScroll().getContent().prefWidth(-1)
                    > pane.imageScroll().getViewportBounds().getWidth(),
                "放大后图片应超出视口宽度，允许横向滚动");

            for (int index = 0; index < 40; index++) {
                pane.zoomIn();
            }
            assertEquals(8.0, pane.imageZoom(), 0.001, "最大缩放 800%");
            for (int index = 0; index < 80; index++) {
                pane.zoomOut();
            }
            assertEquals(0.05, pane.imageZoom(), 0.001, "最小缩放 5%");
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 图片加载失败显示提示行；切回文本模式释放图片引用。 */
    @Test
    void imageNoticeAndModeSwitchBackToText() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            WritableImage image = new WritableImage(10, 10);
            FilePane pane = mountImage(image);
            pane.setImage(new WorkbenchModel.FilePreview("broken.png", "Image", "", false, ""),
                null, "无法预览该图片");
            assertTrue(pane.isImageMode());
            assertNull(pane.currentImage());
            assertEquals("无法预览该图片", pane.imageNoticeText());
            assertFalse(pane.imageView().isVisible(), "失败时隐藏图片节点");

            pane.setFile(new WorkbenchModel.FilePreview("note.txt", "Text", "hello", false));
            assertFalse(pane.isImageMode());
            assertNull(pane.currentImage());
            assertEquals("hello", pane.preview().content());
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 构造只为图片预览布局的面板。 */
    private static FilePane mountImage(javafx.scene.image.Image image) {
        FilePane pane = new FilePane();
        StackPane root = new StackPane(pane);
        Scene scene = new Scene(root, 900, 600);
        for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
            "theme/theme-dark.css", "components/components.css", "pages/file.css")) {
            scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
        }
        pane.setImage(new WorkbenchModel.FilePreview("pic.png", "Image", "", false, ""), image, "");
        root.applyCss();
        root.layout();
        root.applyCss();
        root.layout();
        return pane;
    }

    /** 横向滚动条是否可见。 */
    private static boolean horizontalBarVisible(FilePane pane) {
        javafx.scene.Node bar = pane.lookup(".scroll-bar:horizontal");
        return bar != null && bar.isVisible();
    }

    /** 反复布局，直到内容宽度测量带来的二次布局收敛。 */
    private static void settle(FilePane pane) {
        for (int round = 0; round < 3; round++) {
            pane.getParent().applyCss();
            pane.getParent().layout();
            pane.codeScroll().layout();
        }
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

    /** 几 MB 压成一行的极长行按视口折成多条视觉行，不把整串塞给单个 Text；复制不插换行。 */
    @Test
    void hugeSingleLineWrapsIntoVirtualRowsWithoutGiantTextNode() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            String giant = "var blob=\"" + "abc123".repeat(20_000) + "\";";
            FilePane pane = mount("head\n" + giant + "\ntail");
            settle(pane);
            assertTrue(pane.renderedLineCount() > 1,
                "极长行应拆成多条可见的视觉行，实际 " + pane.renderedLineCount());
            assertTrue(pane.renderedLineCount() < 80,
                "视觉行仍须虚拟化，只保留视口附近，实际 " + pane.renderedLineCount());
            List<TextFlow> rows = visibleRows(pane);
            for (TextFlow row : rows) {
                for (javafx.scene.Node child : row.getChildren()) {
                    if (child instanceof Text text) {
                        assertTrue(text.getText().length() <= 500,
                            "单个 Text 不得承载整条极长行，实际长度 " + text.getText().length());
                    }
                }
            }
            assertTrue(rows.get(1).getChildren().getFirst() instanceof Text first
                && first.getText().startsWith("var blob=\""));
            assertFalse(horizontalBarVisible(pane),
                "折行后每段都在视口内，不应靠横向滚动条补看");

            // 同一逻辑行的相邻两段拖选复制时不应插入换行。
            StringBuilder expected = new StringBuilder();
            for (int index = 1; index <= 2; index++) {
                for (javafx.scene.Node child : rows.get(index).getChildren()) {
                    if (child instanceof Text text) {
                        expected.append(text.getText());
                    }
                }
            }
            dragSelect(rows.get(1), rows.get(2));
            assertEquals(expected.toString(), pane.textSelection().selectedText(),
                "同一逻辑行的折行段复制时应拼回原样，不能插入换行");
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 超长压缩行（数万字符、上千引号）不能因词法切分抛 StackOverflow，导致滚动时行丢失。 */
    @Test
    void longQuotedLineRendersCompletelyWithoutOverflow() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            String minified = "var a=[" + "\"item\",".repeat(6000) + "];";
            FilePane pane = mount("head\n" + minified + "\ntail");
            settle(pane);
            assertEquals(3, pane.renderedLineCount(), "三行都应渲染出来");
            List<TextFlow> rows = visibleRows(pane);
            StringBuilder rendered = new StringBuilder();
            for (javafx.scene.Node child : rows.get(1).getChildren()) {
                if (child instanceof Text text) {
                    rendered.append(text.getText());
                }
            }
            assertEquals(minified, rendered.toString(), "超长行内容必须完整，不能截断或半途丢失");
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 普通代码行仍保留关键字 / 数字 / 注释 / 字符串着色。 */
    @Test
    void shortCodeLineKeepsSyntaxHighlighting() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("int x = 42; // note\nString s = \"hi\";");
            List<TextFlow> rows = visibleRows(pane);
            String[] first = new String[rows.get(0).getChildren().size()];
            List<String> firstStyles = new java.util.ArrayList<>();
            StringBuilder firstText = new StringBuilder();
            for (int i = 0; i < rows.get(0).getChildren().size(); i++) {
                Text span = (Text) rows.get(0).getChildren().get(i);
                firstText.append(span.getText());
                firstStyles.addAll(span.getStyleClass());
            }
            assertEquals("int x = 42; // note", firstText.toString());
            assertTrue(firstStyles.contains("fx-code-keyword"), "关键字应着色：" + firstStyles);
            assertTrue(firstStyles.contains("fx-code-number"), "数字应着色：" + firstStyles);
            assertTrue(firstStyles.contains("fx-code-comment"), "注释应着色：" + firstStyles);
            StringBuilder secondText = new StringBuilder();
            for (javafx.scene.Node child : rows.get(1).getChildren()) {
                if (child instanceof Text span) {
                    secondText.append(span.getText());
                }
            }
            assertEquals("String s = \"hi\";", secondText.toString());
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 编辑：保留原换行 / 末尾换行，撤销回到干净状态，脏页签不被磁盘重读覆盖。 */
    @Test
    void editableTextPreservesNewlinesUndoAndDirtyGuard() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("first\r\nsecond\r\n");
            assertFalse(pane.isEditable(), "默认应为只读预览");
            pane.setEditable(true);
            assertTrue(pane.isEditable());
            CodeLinesView code = pane.codeView();
            code.insertText("X");
            assertEquals("Xfirst\r\nsecond\r\n", pane.editedText());
            assertTrue(pane.isDirty());
            code.setCaret(1, 6);
            code.backspace();
            assertEquals("Xfirst\r\nsecon\r\n", pane.editedText());
            code.undo();
            assertEquals("Xfirst\r\nsecond\r\n", pane.editedText());
            code.undo();
            assertEquals("first\r\nsecond\r\n", pane.editedText());
            assertFalse(pane.isDirty(), "撤销回原始正文后应恢复干净状态");
            code.setCaret(0, 5);
            code.insertText("\nnew");
            assertEquals("first\r\nnew\r\nsecond\r\n", pane.editedText());
            code.setCaret(1, 3);
            code.deleteForward();
            assertEquals("first\r\nnewsecond\r\n", pane.editedText());
            assertTrue(pane.isDirty());
            assertFalse(pane.updateFile(new WorkbenchModel.FilePreview("big.txt", "Text",
                "disk overwrite", false)), "脏页签应拒绝磁盘扫描覆盖");
            assertEquals("first\r\nnewsecond\r\n", pane.editedText());
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }
    /** 即使焦点被 ScrollPane 容器拿走，挂在滚动容器上的键盘过滤也能正常输入。 */
    @Test
    void typedTextWorksWhenScrollPaneOwnsFocus() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            FilePane pane = mount("abc");
            pane.setEditable(true);
            javafx.scene.input.KeyEvent typed = new javafx.scene.input.KeyEvent(
                javafx.scene.input.KeyEvent.KEY_TYPED, "Z", "", javafx.scene.input.KeyCode.UNDEFINED,
                false, false, false, false);
            javafx.event.Event.fireEvent(pane.codeScroll(), typed);
            assertEquals("Zabc", pane.editedText());
            assertTrue(pane.isDirty());
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }
    /** 文件编辑器字体独立于会话字体：族、字号、行高只随编辑器设置变化。 */
    @Test
    void codeFontFollowsIndependentEditorSettings() throws Exception {
        Path home = Files.createTempDirectory("fablecode-file-font-home");
        String oldHome = System.getProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY);
        System.setProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY, home.toString());
        try {
            FutureTask<Void> task = new FutureTask<>(() -> {
                FilePane pane = mount("hello world\nsecond line");
                Scene scene = pane.getScene();
                var sessionFonts = new com.fablecode.settings.AppSettings.Fonts(
                    "Inter", 13, "Consolas", 10.0);
                com.fablecode.ui.font.SessionFontStyles.apply(scene, sessionFonts);
                com.fablecode.ui.font.EditorFontStyles.apply(scene,
                    com.fablecode.settings.AppSettings.EditorFont.defaults(), sessionFonts);
                for (int i = 0; i < 3; i++) {
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();
                }
                Text codeText = null;
                for (javafx.scene.Node node : pane.lookupAll(".fx-code-plain")) {
                    if (node instanceof Text text && !text.getText().isBlank()) {
                        codeText = text;
                        break;
                    }
                }
                assertTrue(codeText != null, "应有可见代码文本节点");
                // 默认编辑器字体：12.5px、继承会话等宽族 Consolas，不受会话字号 10px 牵连。
                assertEquals(12.5, codeText.getFont().getSize(), 0.1);
                assertEquals("Consolas", codeText.getFont().getFamily());
                Text number = (Text) pane.lookup(".fx-code-line-number");
                assertEquals(12.5, number.getFont().getSize(), 0.1);
                assertEquals(19.4,
                    pane.lookup(".fx-code-line").getLayoutBounds().getHeight(), 0.2);

                var editorFont = new com.fablecode.settings.AppSettings.EditorFont(
                    "JetBrains Mono", 16.0, 1.8);
                com.fablecode.ui.font.EditorFontStyles.apply(scene, editorFont, sessionFonts);
                pane.setEditorLineHeight(editorFont.lineHeight());
                for (int i = 0; i < 3; i++) {
                    scene.getRoot().applyCss();
                    scene.getRoot().layout();
                }
                assertEquals(16.0, codeText.getFont().getSize(), 0.1);
                assertEquals("JetBrains Mono", codeText.getFont().getFamily());
                assertEquals(16.0, number.getFont().getSize(), 0.1);
                assertEquals(28.8,
                    pane.lookup(".fx-code-line").getLayoutBounds().getHeight(), 0.2);

                // 仅调整行高也要立即重排，字号与字体族不变。
                pane.setEditorLineHeight(1.4);
                scene.getRoot().layout();
                assertEquals(16.0, codeText.getFont().getSize(), 0.1);
                assertEquals(22.4,
                    pane.lookup(".fx-code-line").getLayoutBounds().getHeight(), 0.2);

                com.fablecode.ui.font.EditorFontStyles.clear(scene);
                com.fablecode.ui.font.SessionFontStyles.clear(scene);
                return null;
            });
            Platform.runLater(task);
            task.get(30, TimeUnit.SECONDS);
        } finally {
            if (oldHome == null) {
                System.clearProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY);
            } else {
                System.setProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY, oldHome);
            }
            try (var walk = Files.walk(home)) {
                walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (java.io.IOException ignored) {
                        // 临时目录清理失败不影响断言。
                    }
                });
            } catch (java.io.IOException ignored) {
                // 同上。
            }
        }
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
