package com.fablecode.ui.shell;

import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogEvent;
import com.fablecode.logging.LogLevel;
import com.fableui.ui.components.PopoverItem;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Logs 抽屉：级别与通道过滤、时间 / 通道列宽，以及收起状态下实时日志不建节点。
 */
class WorkbenchLogTest {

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

    /** 选择通道后只保留该通道的日志行。 */
    @Test
    void channelFilterHidesOtherRows() throws Exception {
        fx(() -> {
            Workbench workbench = workbench("failed");
            try {
                Button channel = (Button) workbench.lookup(".fx-log-channel-filter");
                channel.fire();
                workbench.getScene().getRoot().applyCss();
                workbench.getScene().getRoot().layout();

                PopoverItem target = workbench.getScene().getRoot().lookupAll(".f-popover-item").stream()
                    .filter(PopoverItem.class::isInstance)
                    .map(PopoverItem.class::cast)
                    .filter(item -> {
                        Node title = item.lookup(".f-popover-item-title");
                        return title instanceof Label label && "agent-stderr".equals(label.getText());
                    })
                    .findFirst()
                    .orElseThrow(() -> new AssertionError("agent-stderr channel should have an entry"));
                target.fire();
                workbench.getScene().getRoot().applyCss();
                workbench.getScene().getRoot().layout();

                var visible = workbench.lookupAll(".fx-log-line").stream()
                    .filter(Node::isVisible)
                    .toList();
                assertEquals(1, visible.size(), "only the agent-stderr log line should be kept");
                Label label = (Label) visible.get(0).lookup(".fx-log-channel");
                assertEquals("[agent-stderr]", label.getText());
                assertFalse(workbench.lookup(".fx-drawer-empty").isVisible(),
                    "should not show an empty hint when there are matching lines");
            } finally {
                workbench.close();
            }
        });
    }

    /** 时间列完整显示 HH:mm:ss.SSS，不被固定列宽压成省略号。 */
    @Test
    void logTimeColumnShowsFullTimestamp() throws Exception {
        fx(() -> {
            Workbench workbench = workbench("failed");
            try {
                var times = workbench.lookupAll(".fx-log-time");
                assertFalse(times.isEmpty(), "failed scenario should include log time column");
                for (Node node : times) {
                    Label label = (Label) node;
                    assertTrue(label.getWidth() + 0.5 >= label.prefWidth(-1),
                        "log time was truncated: " + label.getText()
                            + " width=" + label.getWidth() + " pref=" + label.prefWidth(-1));
                }
            } finally {
                workbench.close();
            }
        });
    }

    /** 通道列按自身文字宽度占位，不同通道行的消息起点自然错开。 */
    @Test
    void logChannelColumnUsesNaturalWidth() throws Exception {
        fx(() -> {
            Workbench workbench = workbench("failed");
            try {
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
                assertTrue(messageXs.size() > 1,
                    "different channel name lengths should offset message starts");
            } finally {
                workbench.close();
            }
        });
    }

    /** 抽屉收起时实时日志直接丢弃，不排队、不建节点。 */
    @Test
    void collapsedDrawerDropsRealtimeLogs() throws Exception {
        fx(() -> {
            Workbench workbench = workbench("");
            try {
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

    /** 底部抽屉只保留 Console / Logs 两个页签，不再有 Output。 */
    @Test
    void drawerHasOnlyConsoleAndLogsTabs() throws Exception {
        fx(() -> {
            Workbench workbench = workbench("console");
            try {
                var labels = workbench.lookupAll(".f-tab-strip-item").stream()
                    .filter(Button.class::isInstance)
                    .map(Button.class::cast)
                    .map(Button::getText)
                    .toList();
                assertEquals(2, labels.size(), "抽屉应只有两个页签：" + labels);
                assertTrue(labels.contains("Console") && labels.contains("Logs"),
                    "抽屉页签应为 Console / Logs：" + labels);
                assertFalse(labels.contains("Output"), "Output 页签应已移除：" + labels);
            } finally {
                workbench.close();
            }
        });
    }

    /** 建一个完成场景与首次布局的工作台。 */
    private static Workbench workbench(String scenario) {
        Workbench workbench = new Workbench(scenario);
        StackPane root = new StackPane(workbench);
        new Scene(root, 1440, 900);
        root.applyCss();
        root.layout();
        return workbench;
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
}
