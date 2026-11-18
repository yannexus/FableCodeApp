package com.fablecode.ui.shell;

import com.fablecode.ui.components.FTabBar;
import com.fablecode.ui.components.FTabItem;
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
            assertNotNull(tabBar, "找不到页签栏");
            assertTrue(tabBar.isVisible(), "standard 场景应有一个会话页签");

            tabBar.closeAll();
            root.applyCss();
            root.layout();
            assertFalse(tabBar.isVisible(), "没有页签时页签栏不应显示");
            assertFalse(tabBar.isManaged(), "没有页签时页签栏不应占位");

            tabBar.addTab(FTabItem.of("probe", "Probe"));
            root.applyCss();
            root.layout();
            assertTrue(tabBar.isVisible(), "重新打开页签后页签栏应恢复");
            assertTrue(tabBar.isManaged(), "重新打开页签后页签栏应占位");
        });
    }
}
