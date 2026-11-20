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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 切工作区只换 cwd，不关页签。
 *
 * <p>旧实现走 {@code tabBar.closeAll()}，会把每个会话页签连同控制器一起关掉；
 * 用户从会话列表打开另一个工作区的会话时，当前正在跑的回合就被杀了。</p>
 *
 * <p>两个临时目录手工创建并在关闭工作台后删除：工作区的目录监听与后台线程
 * 还持有句柄时，JUnit 的 {@code @TempDir} 回收会因文件占用失败。</p>
 */
class WorkbenchWorkspaceSwitchTest {

    /** 工作区 A。 */
    private Path workspaceA;

    /** 工作区 B。 */
    private Path workspaceB;

    /** 测试里创建的工作台，退出时关闭它的后台线程。 */
    private Workbench opened;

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

    /** 关闭工作台并删除临时目录。 */
    @AfterEach
    void cleanUp() throws Exception {
        if (opened != null) {
            fx(opened::close);
            opened = null;
        }
        delete(workspaceA);
        delete(workspaceB);
    }

    /** 删除临时目录；仍被占用时留给系统回收，不影响断言。 */
    private static void delete(Path dir) {
        if (dir == null) {
            return;
        }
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

    /** 打开的工作区变了，会话页签必须继续存在，且仍保持选中。 */
    @Test
    void switchingWorkspaceKeepsSessionTabs() throws Exception {
        workspaceA = Files.createTempDirectory("fablecode-ws-a");
        workspaceB = Files.createTempDirectory("fablecode-ws-b");
        System.setProperty(com.fablecode.runtime.AppPaths.PROJECT_PROPERTY,
            workspaceA.toAbsolutePath().toString());
        try {
            fx(() -> {
                Workbench workbench = new Workbench("");
                opened = workbench;
                StackPane root = new StackPane(workbench);
                new Scene(root, 1440, 900);
                root.applyCss();
                root.layout();

                assertEquals(workspaceA.toAbsolutePath().normalize(), workbench.workspaceRoot(),
                    "the test should start in workspace A");

                workbench.switchWorkspace(workspaceB);

                assertEquals(workspaceB.toAbsolutePath().normalize(), workbench.workspaceRoot(),
                    "switching should update the workspace root");
                FTabBar tabs = (FTabBar) workbench.lookup(".f-tab-bar");
                assertNotNull(tabs, "tab bar should exist");
                assertNotNull(tabs.item("session"),
                    "the session tab must survive a workspace switch");
                assertEquals("session", tabs.selectedId(),
                    "the surviving session tab should stay selected");
            });
        } finally {
            System.clearProperty(com.fablecode.runtime.AppPaths.PROJECT_PROPERTY);
        }
    }
}
