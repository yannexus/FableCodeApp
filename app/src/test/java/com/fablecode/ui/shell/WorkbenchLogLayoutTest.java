package com.fablecode.ui.shell;

import java.util.HashSet;
import java.util.Set;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 抽屉日志时间列必须完整显示 HH:mm:ss.SSS，不能被固定列宽压成省略号。
 */
class WorkbenchLogLayoutTest {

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

    /** failed 场景默认展开 Logs，逐行比较实际宽度与文本首选宽度。 */
    @Test
    void logTimeColumnShowsFullTimestamp() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("failed");
            StackPane root = new StackPane(workbench);
            new Scene(root, 1440, 900);
            root.applyCss();
            root.layout();

            var times = workbench.lookupAll(".fx-log-time");
            assertFalse(times.isEmpty(), "failed scenario should include log time column");
            for (Node node : times) {
                Label label = (Label) node;
                assertTrue(label.getWidth() + 0.5 >= label.prefWidth(-1),
                    "log time was truncated: " + label.getText()
                        + " width=" + label.getWidth() + " pref=" + label.prefWidth(-1));
            }
        });
    }

    /** 通道列按自身文字宽度占位，不同通道行的消息起点自然错开。 */
    @Test
    void logChannelColumnUsesNaturalWidth() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("failed");
            StackPane root = new StackPane(workbench);
            new Scene(root, 1440, 900);
            root.applyCss();
            root.layout();

            var channels = workbench.lookupAll(".fx-log-channel");
            assertFalse(channels.isEmpty(), "failed scenario should include log channel column");
            for (Node node : channels) {
                Label label = (Label) node;
                assertEquals(label.prefWidth(-1), label.getWidth(), 1.0,
                    "channel column should not be stretched to a fixed width: " + label.getText());
            }

            Set<Double> messageXs = new HashSet<>();
            for (Node node : workbench.lookupAll(".fx-log-msg")) {
                messageXs.add(Math.round(node.localToScene(0, 0).getX() * 2) / 2.0);
            }
            assertTrue(messageXs.size() > 1, "different channel name lengths should offset message starts");
        });
    }
}
