package com.fablecode.ui.shell;

import com.fableui.ui.components.FTabBar;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 生产入口启动不自动开空会话页签。
 *
 * <p>空页签会常驻一个 Agent 子进程（每页签一条 ACP 连接），而用户往往只是想打开某个
 * 历史会话。启动改为「No open tabs」空态，点空态主行动 / 左栏 + 才建连接。</p>
 */
class WorkbenchStartupEmptyTest {

    /** 测试里创建的工作台，退出时关闭它的后台线程。 */
    private Workbench opened;

    /** 隔离出来的应用根目录。 */
    private Path appHome;

    /** 初始化工具箱，不显示窗口。 */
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

    /** 关闭工作台并删除临时目录。 */
    @AfterEach
    void cleanUp() throws Exception {
        if (opened != null) {
            fx(opened::close);
            opened = null;
        }
        if (appHome != null) {
            delete(appHome);
            appHome = null;
        }
    }

    /** 启动后没有会话页签与页签栏，显示无页签空态；新建后才出现会话页。 */
    @Test
    void startupShowsEmptyPaneWithoutSessionTab() throws Exception {
        appHome = Files.createTempDirectory("fablecode-home-startup");
        System.clearProperty(com.fablecode.runtime.AppPaths.PROJECT_PROPERTY);
        // 模拟便携版首次启动：没有保存过工作区时保持空工作区。
        System.setProperty("jpackage.app-version", "test");
        System.setProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY,
            appHome.toAbsolutePath().toString());
        try {
            fx(() -> {
                Workbench workbench = new Workbench("");
                opened = workbench;
                StackPane root = new StackPane(workbench);
                new Scene(root, 1440, 900);
                root.applyCss();
                root.layout();

                assertNull(workbench.lookup(".fx-session-pane"),
                    "启动不应自动创建会话页签（会常驻一个 Agent 子进程）");
                assertNotNull(workbench.lookup(".fx-empty-pane"),
                    "没有页签时应显示 No open tabs 空态");
                FTabBar tabBar = (FTabBar) workbench.lookup(".f-tab-bar");
                assertNotNull(tabBar, "tab strip not found");
                assertFalse(tabBar.isVisible(), "没有页签时页签栏不应出现");

                // 空态主行动（New session）走的是同一个 newSession 入口。
                workbench.newSession();
                root.applyCss();
                root.layout();
                assertNotNull(workbench.lookup(".fx-session-pane"), "新建后应出现会话页");
                assertTrue(tabBar.isVisible(), "新建后页签栏应出现");
                assertNull(workbench.lookup(".fx-empty-pane"), "有页签后空态应收起");
            });
        } finally {
            System.clearProperty("jpackage.app-version");
            System.clearProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY);
        }
    }

    /** 删除临时目录；仍被占用时留给系统回收，不影响断言。 */
    private static void delete(Path dir) {
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // 后台线程尚未释放句柄。
                }
            });
        } catch (IOException ignored) {
            // 同上。
        }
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