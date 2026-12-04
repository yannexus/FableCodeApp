package com.fablecode.ui.shell;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 行号列不能被压缩成省略号：5 位行号、diff 双列都要保持完整并等宽。
 */
class LineNumberColumnTest {

    /** 代码页签的行数：5 位数，最容易顶破旧的固定列宽。 */
    private static final int CODE_LINES = 12_000;

    /** diff 的行数：4 位数。 */
    private static final int DIFF_LINES = 5_000;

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

    /** 代码页签：所有行号都是纯数字、宽度等于首选宽度、彼此等宽。 */
    @Test
    void codeLineNumbersAreNeverEllipsized() throws Exception {
        fx(() -> {
            StackPane root = mount(new FilePane(), content(CODE_LINES));
            assertLineNumbers(root, ".fx-code-line-number", true);
        });
    }

    /** diff 页签：两侧行号同样不省略；空行号用空格占位，列宽仍然一致。 */
    @Test
    void diffLineNumbersAreNeverEllipsized() throws Exception {
        fx(() -> {
            DiffPane pane = new DiffPane();
            StackPane root = mount(pane, null);
            pane.setDiff(diffText(DIFF_LINES), false, false, "");
            pane.diffScroll().layout();
            root.layout();
            assertLineNumbers(root, ".fx-diff-number", false);
        });
    }

    /** 逐个检查：行号列等宽、数字完整不裁切、没有省略号。 */
    private static void assertLineNumbers(StackPane root, String selector, boolean numbersOnly) {
        List<Node> nodes = new ArrayList<>(root.lookupAll(selector));
        assertFalse(nodes.isEmpty(), "没有找到行号节点: " + selector);
        double width = -1;
        for (Node node : nodes) {
            assertTrue(node instanceof javafx.scene.text.Text, "行号必须是 Text: " + node);
            javafx.scene.text.Text text = (javafx.scene.text.Text) node;
            Node parent = text.getParent();
            assertNotNull(parent, "行号 Text 必须有父节点（定宽列）");
            double cell = parent.getLayoutBounds().getWidth();
            if (width < 0) {
                width = cell;
            }
            assertEquals(width, cell, 0.5, "同一列必须等宽: [" + text.getText() + "]");
            assertFalse(text.getText().contains("…"), "行号出现省略号: [" + text.getText() + "]");
            if (numbersOnly) {
                assertTrue(text.getText().matches("\\d+"), "行号应为纯数字: [" + text.getText() + "]");
                assertTrue(text.getLayoutBounds().getWidth() <= cell,
                    "行号被裁切: [" + text.getText() + "] textW=" + text.getLayoutBounds().getWidth()
                        + " cell=" + cell);
            }
        }
    }
    /** 代码页签内容。 */
    private static String content(int lines) {
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < lines; index++) {
            text.append("line ").append(index).append('\n');
        }
        return text.toString();
    }

    /** 一个超长 hunk 的 diff。 */
    private static String diffText(int lines) {
        StringBuilder text = new StringBuilder();
        text.append("diff --git a/big.txt b/big.txt\n");
        text.append("--- a/big.txt\n");
        text.append("+++ b/big.txt\n");
        text.append("@@ -1,").append(lines).append(" +1,").append(lines).append(" @@\n");
        for (int index = 0; index < lines; index++) {
            text.append("+value ").append(index).append('\n');
        }
        return text.toString();
    }

    /** 把面板挂进 900x600 的场景并加载主题样式。 */
    private static StackPane mount(javafx.scene.layout.Region pane, String content) {
        StackPane root = new StackPane(pane);
        Scene scene = new Scene(root, 900, 600);
        for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
            "theme/theme-dark.css", "components/components.css", "pages/file.css")) {
            scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
        }
        if (pane instanceof FilePane file && content != null) {
            file.setFile(new WorkbenchModel.FilePreview("src/A.java", "Java", content, false));
        }
        root.applyCss();
        root.layout();
        return root;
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