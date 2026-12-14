package com.fablecode.ui.shell;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.settings.WorkspaceTreeStateStore;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 切工作区换 cwd，并且**收掉别的项目的会话页签**。
 *
 * <p>2026-12-14 改判：页签属于它创建时的工作区，切换工作区等于换项目，旧项目的会话
 * 连同控制器一起关掉（{@code close()} 会结束 Agent 进程，正在跑的回合直接停）。
 * 唯一例外是「还没有工作区时建的页签」——它还不属于任何项目，切过去后绑定新目录继续用。</p>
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

    /** 隔离出来的应用根目录（settings / workspace.json / 会话索引）。 */
    private Path appHome;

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
        delete(appHome);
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

    /**
     * 无工作区启动后再选目录：空会话页必须补建控制器并解除 No folder open。
     *
     * @throws Exception FX / IO
     */
    @Test
    void openingWorkspaceAfterNoProjectEnablesSession() throws Exception {
        workspaceA = Files.createTempDirectory("fablecode-ws-first");
        appHome = Files.createTempDirectory("fablecode-home-first");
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

                assertNull(workbench.workspaceRoot(), "首次启动应没有工作区");
                // 启动不再自动开空页签（2026-11-27）：显式新建一个会话页，覆盖
                // 「无工作区建出的页签在选目录后补建控制器」这条路径。
                workbench.newSession();
                root.applyCss();
                root.layout();
                SessionPane pane = (SessionPane) workbench.lookup(".fx-session-pane");
                assertNotNull(pane, "session pane not found");
                assertFalse(pane.isWorkspaceReady(), "没有工作区时发送应禁用");

                workbench.switchWorkspace(workspaceA);

                assertEquals(workspaceA.toAbsolutePath().normalize(), workbench.workspaceRoot());
                assertTrue(pane.isWorkspaceReady(), "选中目录后会话页应变为就绪");
                assertTrue(workbench.activeSessionHasController(),
                    "选中目录后必须为无控制器的空页签补建会话控制器");
            });
        } finally {
            System.clearProperty("jpackage.app-version");
            System.clearProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY);
        }
    }

    /**
     * 启动时从 workspace.json 的第一个条目恢复上次打开的工作区。
     *
     * @throws Exception IO
     */
    @Test
    void startupRestoresWorkspaceFromWorkspaceJson() throws Exception {
        workspaceA = Files.createTempDirectory("fablecode-ws-saved");
        appHome = Files.createTempDirectory("fablecode-home-saved");
        System.clearProperty(com.fablecode.runtime.AppPaths.PROJECT_PROPERTY);
        System.setProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY,
            appHome.toAbsolutePath().toString());
        WorkspaceTreeStateStore store = new WorkspaceTreeStateStore(new ObjectMapper(),
            com.fablecode.runtime.AppPaths.workspaceStateFile());
        // 最新一条先放一个已删除的临时目录：启动应跳过它，继续使用下一个有效工作区。
        store.save(workspaceA.toAbsolutePath().normalize().toString(),
            WorkspaceTreeStateStore.State.empty());
        Path stale = appHome.resolve("deleted-workspace");
        store.save(stale.toString(), WorkspaceTreeStateStore.State.empty());
        try {
            fx(() -> {
                Workbench workbench = new Workbench("");
                opened = workbench;
                assertEquals(workspaceA.toAbsolutePath().normalize(), workbench.workspaceRoot(),
                    "启动工作区应来自 workspace.json");
            });
        } finally {
            System.clearProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY);
        }
    }

    /** 切到别的工作区：旧工作区的会话页签关掉，换成新工作区自己的空会话页签。 */
    @Test
    void switchingWorkspaceClosesForeignSessionTabs() throws Exception {
        workspaceA = Files.createTempDirectory("fablecode-ws-a");
        workspaceB = Files.createTempDirectory("fablecode-ws-b");
        appHome = Files.createTempDirectory("fablecode-home-switch");
        System.setProperty(com.fablecode.runtime.AppPaths.PROJECT_PROPERTY,
            workspaceA.toAbsolutePath().toString());
        // 切工作区会写 workspace.json：测试必须用临时 app home，不能污染真实偏好。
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

                assertEquals(workspaceA.toAbsolutePath().normalize(), workbench.workspaceRoot(),
                    "the test should start in workspace A");

                // 启动不再自动开空页签（2026-11-27）：显式新建一个会话页再切工作区。
                workbench.newSession();
                root.applyCss();
                root.layout();
                SessionPane before = (SessionPane) workbench.lookup(".fx-session-pane");
                assertNotNull(before, "A 里应有一个会话页签");

                workbench.switchWorkspace(workspaceB);
                root.applyCss();
                root.layout();

                assertEquals(workspaceB.toAbsolutePath().normalize(), workbench.workspaceRoot(),
                    "switching should update the workspace root");
                FTabBar tabs = (FTabBar) workbench.lookup(".f-tab-bar");
                assertNotNull(tabs, "tab bar should exist");
                assertEquals(1, tabs.tabs().size(),
                    "A 的会话页签应被关掉，只剩 B 新开的空会话页签");
                SessionPane after = (SessionPane) workbench.lookup(".fx-session-pane");
                assertNotNull(after, "B 里应补开一个空会话页签");
                assertNotEquals(before, after, "旧工作区的会话页（连同控制器）必须关掉重建");
                assertTrue(after.isWorkspaceReady(), "新页签应已绑定 B");
            });
        } finally {
            System.clearProperty(com.fablecode.runtime.AppPaths.PROJECT_PROPERTY);
            System.clearProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY);
        }
    }
}
