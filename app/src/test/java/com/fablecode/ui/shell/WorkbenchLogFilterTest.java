package com.fablecode.ui.shell;

import com.fableui.ui.components.PopoverItem;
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

/**
 * 抽屉日志的级别 / 通道过滤必须真正改变可见行（复用 FPopover 菜单）。
 */
class WorkbenchLogFilterTest {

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

    /** 选择通道后只保留该通道的日志行。 */
    @Test
    void channelFilterHidesOtherRows() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("failed");
            StackPane root = new StackPane(workbench);
            new Scene(root, 1440, 900);
            root.applyCss();
            root.layout();

            Button channel = (Button) workbench.lookup(".fx-log-channel-filter");
            channel.fire();
            root.applyCss();
            root.layout();

            PopoverItem target = root.lookupAll(".f-popover-item").stream()
                .filter(PopoverItem.class::isInstance)
                .map(PopoverItem.class::cast)
                .filter(item -> {
                    Node title = item.lookup(".f-popover-item-title");
                    return title instanceof Label label && "agent-stderr".equals(label.getText());
                })
                .findFirst()
                .orElseThrow(() -> new AssertionError("agent-stderr channel should have an entry"));
            target.fire();
            root.applyCss();
            root.layout();

            var visible = workbench.lookupAll(".fx-log-line").stream()
                .filter(Node::isVisible)
                .toList();
            assertEquals(1, visible.size(), "only the agent-stderr log line should be kept");
            Label label = (Label) visible.get(0).lookup(".fx-log-channel");
            assertEquals("[agent-stderr]", label.getText());
            assertFalse(workbench.lookup(".fx-drawer-empty").isVisible(),
                "should not show an empty hint when there are matching lines");
        });
    }
}
