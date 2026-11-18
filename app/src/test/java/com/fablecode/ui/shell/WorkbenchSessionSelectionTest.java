package com.fablecode.ui.shell;

import com.fableui.ui.components.FActivityBar;
import com.fableui.ui.components.FTabBar;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话列表选中态只跟随「当前打开的会话页签」：没有会话时列表不能残留选中行。
 */
class WorkbenchSessionSelectionTest {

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

    /** 列表自身不自动选第一行。 */
    @Test
    void listDoesNotAutoSelectFirstRow() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = new StackPane(view);
            new Scene(root, 320, 480);
            root.applyCss();
            root.layout();

            view.setSessions(PreviewFixtures.sessions());
            root.applyCss();
            root.layout();

            assertFalse(view.lookupAll(".fx-session-row-active").iterator().hasNext(),
                "session tab list should not auto-select the first row without tabs");
        });
    }

    /** 关闭会话页签后，左栏列表的选中态必须同步消失。 */
    @Test
    void closingSessionTabClearsListSelection() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("standard");
            StackPane root = new StackPane(workbench);
            new Scene(root, 1440, 900);
            root.applyCss();
            root.layout();

            FActivityBar leftBar = (FActivityBar) workbench.lookup(".f-activity-bar-left");
            leftBar.select("sessions");
            root.applyCss();
            root.layout();
            assertTrue(workbench.lookupAll(".fx-session-row-active").iterator().hasNext(),
                "conversation tab should select a row when opened");

            FTabBar tabBar = (FTabBar) workbench.lookup(".f-tab-bar");
            assertTrue(tabBar.removeTab("session"), "should be able to close the conversation tab");
            root.applyCss();
            root.layout();
            assertFalse(workbench.lookupAll(".fx-session-row-active").iterator().hasNext(),
                "session tab list should not keep a stale selection after closing tabs");
        });
    }

    /** 会话 id 回填 / 清空时通过回调驱动列表。 */
    @Test
    void sessionIdChangesNotifyList() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            AtomicReference<String> notified = new AtomicReference<>();
            pane.setOnSessionIdChanged(notified::set);

            pane.setSessionDetails("ses_test", "", "");
            assertEquals("ses_test", notified.get());
            pane.setSessionId("");
            assertEquals("", notified.get());
        });
    }
}
