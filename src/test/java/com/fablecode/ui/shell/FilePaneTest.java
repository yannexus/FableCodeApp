package com.fablecode.ui.shell;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文件预览渲染上限：大文件不能把所有行都建成节点。
 */
class FilePaneTest {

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

    /** 超过 3000 行只渲染前 3000 行，并给出截断说明。 */
    @Test
    void capsRenderedLines() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            StringBuilder content = new StringBuilder();
            for (int index = 0; index < 3_100; index++) {
                content.append("line ").append(index).append('\n');
            }
            FilePane pane = new FilePane();
            pane.setFile(new WorkbenchModel.FilePreview("big.txt", "Text", content.toString(), false));

            assertEquals(3_000, pane.renderedLineCount());
            assertTrue(pane.showsTruncationNote());
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }
}
