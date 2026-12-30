package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.attachment.ComposerPayload;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.SystemNote;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话回合结束耗时：终态追加低强调系统提示，并验证不同时长格式。
 */
class SessionTurnElapsedTest {

    /** 临时工作区（不启动 Agent）。 */
    @TempDir
    Path tempDir;

    /** 初始化 JavaFX 工具包（离屏，不显示窗口）。 */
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

    /** 耗时格式：不足 1 分钟显示秒、分钟级显示 m ss、小时级显示 h mm。 */
    @Test
    void formatsTurnElapsed() {
        assertEquals("0.1s", SessionController.formatTurnElapsed(0));
        assertEquals("12.3s", SessionController.formatTurnElapsed(12_300));
        assertEquals("1m 05s", SessionController.formatTurnElapsed(65_000));
        assertEquals("1h 02m", SessionController.formatTurnElapsed(3_720_000));
    }

    /** 正常完成时在消息流末尾追加耗时提示，随快照一起保存。 */
    @Test
    void completedTurnAppendsElapsedNote() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            new Scene(new StackPane(pane), 900, 640);
            pane.setWorkspaceReady(true);
            SessionController controller = new SessionController(pane, tempDir);
            try {
                List<ComposerPayload> sent = new ArrayList<>();
                controller.setPromptSender(sent::add);
                pane.input().setText("hello");
                pane.input().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                        KeyCode.ENTER, false, true, false, false));
                assertEquals(1, sent.size(), "发送后应进入实时回合");

                controller.onEvent(new AcpSessionService.Event.Completed("end_turn"));

                List<ConversationItem> items = controller.snapshotItems();
                ConversationItem last = items.get(items.size() - 1);
                SystemNote note = assertInstanceOf(SystemNote.class, last,
                        "回合终态应追加系统提示");
                assertEquals(I18nKeys.UI_CHAT_NOTE_ELAPSED_COMPLETED, note.messageKey());
                assertEquals(1, note.arguments().length);
                assertTrue(String.valueOf(note.arguments()[0])
                                .matches("\\d+\\.\\ds|\\d+m \\d\\ds"),
                        String.valueOf(note.arguments()[0]));
                assertEquals(SessionState.IDLE, pane.state());
            } finally {
                controller.close();
            }
        });
    }
}
