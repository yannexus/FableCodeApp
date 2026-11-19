package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.nio.file.Path;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 恢复后的状态归位：连接事件不能把已经结束恢复的会话显示成 Working。
 */
class SessionRestoreStateTest {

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
     * 本地历史先渲染完成、ACP 握手后才返回 Started：没有在途提示词时保持 Ready。
     */
    @Test
    void lateStartedDoesNotEnterWorkingState() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            SessionController controller = new SessionController(pane, ROOT);
            try {
                new Scene(new StackPane(pane), 900, 640);
                assertEquals(WorkbenchModel.SessionState.IDLE, pane.state());

                controller.onEvent(new AcpSessionService.Event.Started("Test Agent"));

                assertEquals(WorkbenchModel.SessionState.IDLE, pane.state());
                assertEquals("Test Agent \u00b7 " + I18n.get(I18nKeys.UI_AGENT_STATUS_READY),
                        pane.metaText());
            } finally {
                controller.close();
            }
        });
    }
}
