package com.fablecode.ui.shell;

import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogEvent;
import com.fablecode.logging.LogLevel;
import java.time.Instant;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Logs 抽屉收起时不接收实时日志：恢复会话回放的上千条日志只进环形缓冲，
 * 不能逐条排 FX 任务并刷新 200 行过滤，否则恢复末尾会整段卡住。
 */
class WorkbenchLogStreamTest {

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

    /** 抽屉收起时实时日志直接丢弃，不排队、不建节点。 */
    @Test
    void collapsedDrawerDropsRealtimeLogs() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("");
            try {
                new Scene(new StackPane(workbench), 1440, 900);
                assertFalse(workbench.logUiLive(), "Logs 抽屉默认收起，不应实时刷新");
                workbench.acceptLogEvent(new LogEvent(Instant.now(), LogLevel.INFO,
                        LogChannel.ACP, "reader", "AcpConnection",
                        "notification_received method=session/update", null));
                assertEquals(0, workbench.pendingLogEventCount(),
                        "抽屉收起时实时日志只进环形缓冲，不能排进 UI 队列");
            } finally {
                workbench.close();
            }
        });
    }

    /** 抽屉收起时 stderr 只进缓冲，不逐行建节点。 */
    @Test
    void collapsedDrawerBuffersStderr() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("");
            try {
                new Scene(new StackPane(workbench), 1440, 900);
                workbench.acceptStderr("level=INFO msg=loading session");
                workbench.acceptStderr("level=INFO msg=replay done");
                assertEquals(2, workbench.pendingOutputLineCount(),
                        "Output 抽屉未展开时不建 stderr 节点，只进缓冲等打开时补齐");
            } finally {
                workbench.close();
            }
        });
    }
}
