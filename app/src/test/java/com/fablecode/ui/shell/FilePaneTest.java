package com.fablecode.ui.shell;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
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

    /** 把预览放进 900x600 的场景并完成布局。 */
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
