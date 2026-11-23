package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.ui.components.FMessageBody;
import java.nio.file.Path;
import java.util.ArrayList;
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
 * 事件按帧排空：同一帧内的相邻正文分片合并成一次渲染，正文不重复重建。
 */
class SessionFrameDrainTest {

    /** 项目根目录。 */
    private static final Path ROOT = Path.of("D:\\work\\fablecode");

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

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /**
     * 一帧内到达的多个分片只应用一次正文：Markdown 重建与布局都不重复。
     */
    @Test
    void drainsAdjacentChunksInSingleBatch() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            SessionController controller = new SessionController(pane, ROOT);
            try {
                new Scene(new StackPane(pane), 900, 640);
                controller.enqueueEvent(new AcpSessionService.Event.TextChunk("Hel"));
                controller.enqueueEvent(new AcpSessionService.Event.TextChunk("lo"));
                controller.enqueueEvent(new AcpSessionService.Event.TextChunk(" there"));

                int processed = controller.drainFrame();

                assertEquals(1, processed, "adjacent text chunks should coalesce into one event");
                assertEquals(1, controller.textBatches(), "body should be rendered once per frame");
                // 无窗口测试不会自动跑脉冲：先应用 CSS / 布局，滚动容器才会挂上内容。
                pane.applyCss();
                pane.layout();
                assertTrue(conversationText(pane).contains("Hello there"),
                        "merged text should reach the conversation");
            } finally {
                controller.close();
            }
        });
    }

    /** 拼接会话里所有段落的文本。 */
    private static String conversationText(SessionPane pane) {
        StringBuilder out = new StringBuilder();
        List<FMessageBody> bodies = new ArrayList<>();
        collectBodies(pane.conversation(), bodies);
        for (FMessageBody body : bodies) {
            collectText(body, out);
        }
        return out.toString();
    }

    /** 按类型收集消息体；无窗口时 CSS 查询不一定能找到节点。 */
    private static void collectBodies(javafx.scene.Node node, List<FMessageBody> out) {
        if (node instanceof FMessageBody body) {
            out.add(body);
            return;
        }
        if (node instanceof javafx.scene.Parent parent) {
            for (javafx.scene.Node child : parent.getChildrenUnmodifiable()) {
                collectBodies(child, out);
            }
        }
    }

    /** 递归收集 Text 节点文字。 */
    private static void collectText(javafx.scene.Node node, StringBuilder out) {
        if (node instanceof javafx.scene.text.Text text) {
            out.append(text.getText());
        }
        if (node instanceof javafx.scene.Parent parent) {
            for (javafx.scene.Node child : parent.getChildrenUnmodifiable()) {
                collectText(child, out);
            }
        }
    }
}
