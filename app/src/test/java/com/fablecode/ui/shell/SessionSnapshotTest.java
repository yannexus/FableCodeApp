package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.MessageRole;
import com.fablecode.ui.conversation.ToolState;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 实时快照：流式正文与未收尾工具段必须进入快照，否则强杀进程会丢掉整轮内容。
 */
class SessionSnapshotTest {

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
     * 流式正文进入快照时按普通助手消息落盘：恢复后不能留下流式光标。
     */
    @Test
    void streamingTextIsSnapshottedWithoutCursor() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            SessionController controller = new SessionController(pane, ROOT);
            try {
                new Scene(new StackPane(pane), 900, 640);

                controller.onEvent(new AcpSessionService.Event.TextChunk("partial answer"));

                List<ConversationItem> snapshot = controller.snapshotItems();
                ChatMessage last = assertInstanceOf(ChatMessage.class,
                        snapshot.get(snapshot.size() - 1));
                assertEquals(MessageRole.AGENT, last.role());
                assertEquals("partial answer", last.markdown());
                assertFalse(last.streaming(), "恢复后不应继续显示流式光标");
                assertTrue(last.tools().isEmpty());
            } finally {
                controller.close();
            }
        });
    }

    /**
     * 未收尾的工具段按原位置进入快照，并且不改变正在进行的正文。
     */
    @Test
    void openToolSegmentIsSnapshotted() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            SessionController controller = new SessionController(pane, ROOT);
            try {
                new Scene(new StackPane(pane), 900, 640);

                controller.onEvent(new AcpSessionService.Event.TextChunk("before tool"));
                controller.onEvent(new AcpSessionService.Event.ToolUpdated(new AcpSessionService.ToolCallState(
                        "tool-1", "Edit file", "edit src/A.java", "edit", "edit",
                        "in_progress", "src/A.java", "input", "", List.of())));

                List<ConversationItem> snapshot = controller.snapshotItems();
                // 工具段另起一条助手消息：文字段在前，工具段在后。
                ChatMessage text = assertInstanceOf(ChatMessage.class, snapshot.get(0));
                assertEquals("before tool", text.markdown());
                ChatMessage tools = assertInstanceOf(ChatMessage.class,
                        snapshot.get(snapshot.size() - 1));
                assertEquals(1, tools.tools().size());
                assertEquals(ToolState.RUNNING, tools.tools().get(0).state());
                assertFalse(tools.streaming());
            } finally {
                controller.close();
            }
        });
    }
}
