package com.fablecode.ui.shell;

import com.fableui.ui.components.FTabBar;
import com.fableui.ui.components.FTabItem;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 没有页签时整条页签栏必须消失，不能留 36px 空栏（原型空态直接贴顶）。
 */
class WorkbenchTabBarVisibilityTest {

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

    /** 打开页签可见，全部关闭后不可见且不占位，再开一个又出现。 */
    @Test
    void tabBarHidesWhenNoTabs() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("standard");
            StackPane root = new StackPane(workbench);
            new Scene(root, 1440, 900);
            root.applyCss();
            root.layout();

            FTabBar tabBar = (FTabBar) workbench.lookup(".f-tab-bar");
            assertNotNull(tabBar, "tab strip not found");
            assertTrue(tabBar.isVisible(), "standard scenario should have a conversation tab");

            tabBar.closeAll();
            root.applyCss();
            root.layout();
            assertFalse(tabBar.isVisible(), "tab strip should not be visible without tabs");
            assertFalse(tabBar.isManaged(), "tab strip should not occupy space without tabs");

            tabBar.addTab(FTabItem.of("probe", "Probe"));
            root.applyCss();
            root.layout();
            assertTrue(tabBar.isVisible(), "reopening a tab should restore the tab strip");
            assertTrue(tabBar.isManaged(), "reopening a tab should keep the tab strip occupying space");
        });
    }
}
