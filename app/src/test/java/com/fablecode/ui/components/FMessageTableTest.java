package com.fablecode.ui.components;

import com.fablecode.ui.components.FMessageBody.Inline;
import com.fableui.ui.components.FScrollPane;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.scene.text.TextFlow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link FMessageTable} 的表头 / 数据行、列数切换与横向滚动模式。
 */
class FMessageTableTest {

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

    /** 在 JavaFX 线程执行并返回结果。 */
    private static <T> T fx(java.util.function.Supplier<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action::get);
        Platform.runLater(task);
        return task.get(15, TimeUnit.SECONDS);
    }

    /**
     * 少量列时铺满正文宽，表头与数据行都能读到。
     */
    @Test
    void buildsHeaderAndRowsWithinBodyWidth() throws Exception {
        String text = fx(() -> {
            FMessageTable table = new FMessageTable(
                row("Name", "Status"),
                List.of(row("A.java", "done"), row("B.java", "ok")),
                List.of(TextAlignment.LEFT, TextAlignment.RIGHT));
            StackPane root = mount(table);
            root.applyCss();
            root.layout();
            assertFalse(table.scrollsHorizontally());
            assertTrue(table.getWidth() <= 600.5, "table must not exceed the message column");
            GridPane grid = assertInstanceOf(GridPane.class, table.getChildren().getFirst());
            assertTrue(grid.getWidth() <= table.getWidth() + 0.5,
                "grid must fit inside the table border");
            return table.plainText();
        });
        assertEquals("Name | Status\nA.java | done\nB.java | ok", text);
    }

    /**
     * 列数超过阈值时改为表格内横向滚动，网格宽度大于可视宽。
     */
    @Test
    void manyColumnsScrollHorizontally() throws Exception {
        fx(() -> {
            List<List<Inline>> header = new ArrayList<>();
            List<List<Inline>> firstRow = new ArrayList<>();
            for (int column = 0; column < 8; column++) {
                header.add(List.of(Inline.text("H" + column)));
                firstRow.add(List.of(Inline.text("value " + column)));
            }
            FMessageTable table = new FMessageTable(header, List.of(firstRow), List.of());
            StackPane root = mount(table);
            root.applyCss();
            root.layout();
            assertTrue(table.scrollsHorizontally());
            FScrollPane scroll = assertInstanceOf(FScrollPane.class, table.getChildren().getFirst());
            GridPane grid = assertInstanceOf(GridPane.class, scroll.getContent());
            assertEquals(8, grid.getColumnConstraints().size());
            assertTrue(grid.getWidth() > table.getWidth(),
                "wide tables must scroll inside the table instead of widening the message");
            return null;
        });
    }

    /**
     * 同列数流式更新就地改文字并追加行；列数变化时返回 false 由调用方重建。
     */
    @Test
    void updateReusesTableWhenColumnsStayStable() throws Exception {
        fx(() -> {
            FMessageTable table = new FMessageTable(
                row("Name", "Status"),
                List.of(row("A.java", "done")),
                List.of(TextAlignment.LEFT, TextAlignment.LEFT));
            assertTrue(table.update(row("Name", "Status"),
                List.of(row("A.java", "done"), row("B.java", "ok")),
                List.of(TextAlignment.LEFT, TextAlignment.LEFT)));
            assertEquals("Name | Status\nA.java | done\nB.java | ok", table.plainText());
            assertFalse(table.update(row("Only one column"), List.of(), List.of()),
                "column count changes must fall back to a rebuild");
            return null;
        });
    }

    /**
     * 同一行里内容少的单元格必须纵向居中，不能顶在行首。
     */
    @Test
    void shortCellStaysVerticallyCenteredInTallRow() throws Exception {
        fx(() -> {
            FMessageTable table = new FMessageTable(
                row("短", "长"),
                List.of(row("short", "第一行\n第二行\n第三行")),
                List.of(TextAlignment.LEFT, TextAlignment.LEFT));
            StackPane root = mountStyled(table);
            root.applyCss();
            root.layout();

            GridPane grid = (GridPane) table.lookup(".f-message-table-grid");
            StackPane shortCell = null;
            for (Node node : grid.getChildren()) {
                if (node instanceof StackPane cell && GridPane.getRowIndex(cell) == 1
                    && GridPane.getColumnIndex(cell) == 0) {
                    shortCell = cell;
                }
            }
            assertTrue(shortCell != null, "short cell should exist");
            TextFlow flow = (TextFlow) shortCell.getChildren().getFirst();
            Text text = (Text) flow.getChildren().getFirst();
            Bounds cellScene = shortCell.localToScene(shortCell.getBoundsInLocal());
            Bounds textScene = text.localToScene(text.getBoundsInLocal());
            assertEquals(cellScene.getCenterY(), textScene.getCenterY(), 1.0,
                "single-line cell must be centered in the tall row");
            assertTrue(cellScene.getHeight() > textScene.getHeight() + 20,
                "row must actually be taller than the single-line cell");
            return null;
        });
    }

    /**
     * 挂载时加载真实表格样式，让 padding / min-height 生效。
     */
    private static StackPane mountStyled(FMessageTable table) {
        StackPane root = new StackPane(table);
        Scene scene = new Scene(root, 600, 400);
        for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
            "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
            scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
        }
        return root;
    }

    /** 把表格放进 600px 宽的正文列。 */
    private static StackPane mount(FMessageTable table) {
        StackPane root = new StackPane(table);
        new Scene(root, 600, 400);
        return root;
    }

    /** 一行单元格。 */
    private static List<List<Inline>> row(String... cells) {
        List<List<Inline>> row = new ArrayList<>(cells.length);
        for (String cell : cells) {
            row.add(List.of(Inline.text(cell)));
        }
        return row;
    }
}
