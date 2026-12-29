package com.fablecode.ui.shell;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.runtime.AppPaths;
import com.fablecode.session.SessionIndex;
import com.fablecode.session.SessionRecord;
import com.fablecode.settings.WorkspaceTreeStateStore;
import com.fableui.ui.components.FTabBar;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 启动恢复会话页签（第一版）：按 workspace.json 重建页签外壳并展示本地快照，
 * 只有上次激活的会话页签立即连接 Agent。
 */
class WorkbenchSessionTabRestoreTest {

    /** 临时工作区。 */
    private Path workspace;

    /** 临时应用根目录。 */
    private Path appHome;

    /** 切换工作区测试用的第二个临时工作区。 */
    private Path otherWorkspace;

    /** 测试创建的工作台。 */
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

    /** 在 JavaFX 线程执行动作并等待完成。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /** 关闭工作台并清理临时目录。 */
    @AfterEach
    void cleanUp() throws Exception {
        if (opened != null) {
            fx(opened::close);
            opened = null;
        }
        System.clearProperty(AppPaths.PROJECT_PROPERTY);
        System.clearProperty(AppPaths.HOME_PROPERTY);
        delete(workspace);
        delete(otherWorkspace);
        delete(appHome);
    }

    /** 删除临时目录；仍被占用时忽略。 */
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
     * 启动时恢复两个会话页签：非激活页签保持延迟状态，激活页签立即进入连接。
     *
     * @throws Exception IO / FX
     */
    @Test
    void startupRestoresSessionTabsWithOnlyActiveConnected() throws Exception {
        workspace = Files.createTempDirectory("fablecode-tabs-ws");
        appHome = Files.createTempDirectory("fablecode-tabs-home");
        System.setProperty(AppPaths.PROJECT_PROPERTY, workspace.toAbsolutePath().toString());
        System.setProperty(AppPaths.HOME_PROPERTY, appHome.toAbsolutePath().toString());

        WorkspaceTreeStateStore store = new WorkspaceTreeStateStore(new ObjectMapper(),
                AppPaths.workspaceStateFile());
        store.save(workspace.toAbsolutePath().normalize().toString(),
                new WorkspaceTreeStateStore.State(List.of(), "", List.of(), "",
                        List.of("ses_a", "ses_b"), "ses_b"));
        SessionIndex index = new SessionIndex(new ObjectMapper(), AppPaths.sessionIndexFile());
        Instant now = Instant.now();
        index.record("ses_a", "会话 A", "", workspace.toAbsolutePath().toString(), now);
        index.record("ses_b", "会话 B", "", workspace.toAbsolutePath().toString(), now);

        fx(() -> {
            Workbench workbench = new Workbench("");
            opened = workbench;
            StackPane root = new StackPane(workbench);
            new Scene(root, 1440, 900);
            root.applyCss();
            root.layout();
        });

        // 工作区扫描在后台线程完成后回填页签。
        long deadline = System.currentTimeMillis() + 8000;
        AtomicInteger count = new AtomicInteger();
        while (System.currentTimeMillis() < deadline) {
            fx(() -> count.set(opened.openSessionTabCountForTest()));
            if (count.get() == 2) {
                break;
            }
            Thread.sleep(50);
        }
        assertEquals(2, count.get(), "启动应恢复保存的两个会话页签");

        fx(() -> {
            FTabBar tabs = (FTabBar) opened.lookup(".f-tab-bar");
            assertEquals(2, tabs.tabs().size(), "页签栏应显示两个会话页签");
            assertTrue(opened.sessionTabDeferredForTest("ses_a"),
                    "未激活的会话页签应停在延迟恢复状态");
            assertFalse(opened.sessionTabDeferredForTest("ses_b"),
                    "上次激活的会话页签应立即进入恢复连接");
        });

        fx(opened::close);
        opened = null;
        WorkspaceTreeStateStore.State saved = store.load(
                workspace.toAbsolutePath().normalize().toString());
        assertEquals(List.of("ses_a", "ses_b"), saved.openSessions(),
                "退出后仍应记住两个会话页签");
        assertEquals("ses_b", saved.activeSession(), "退出后应记住激活的会话页签");
    }

    /**
     * 切到另一个保存过会话页签的工作区时：恢复它自己的会话页签，不额外补一个空会话页签。
     *
     * @throws Exception IO / FX
     */
    @Test
    void switchingWorkspaceRestoresItsSavedSessionTabs() throws Exception {
        workspace = Files.createTempDirectory("fablecode-tabs-ws-a");
        otherWorkspace = Files.createTempDirectory("fablecode-tabs-ws-b");
        appHome = Files.createTempDirectory("fablecode-tabs-home-switch");
        System.setProperty(AppPaths.PROJECT_PROPERTY, workspace.toAbsolutePath().toString());
        System.setProperty(AppPaths.HOME_PROPERTY, appHome.toAbsolutePath().toString());

        String rootB = otherWorkspace.toAbsolutePath().normalize().toString();
        WorkspaceTreeStateStore store = new WorkspaceTreeStateStore(new ObjectMapper(),
                AppPaths.workspaceStateFile());
        store.save(rootB, new WorkspaceTreeStateStore.State(List.of(), "", List.of(), "",
                List.of("ses_b1"), "ses_b1"));
        SessionIndex index = new SessionIndex(new ObjectMapper(), AppPaths.sessionIndexFile());
        index.record("ses_b1", "B 的会话", "", rootB, Instant.now());

        fx(() -> {
            Workbench workbench = new Workbench("");
            opened = workbench;
            new Scene(new StackPane(workbench), 1440, 900);
        });
        fx(() -> opened.switchWorkspace(otherWorkspace));

        long deadline = System.currentTimeMillis() + 8000;
        AtomicInteger count = new AtomicInteger();
        while (System.currentTimeMillis() < deadline) {
            fx(() -> count.set(opened.openSessionTabCountForTest()));
            if (count.get() >= 1) {
                break;
            }
            Thread.sleep(50);
        }
        assertEquals(1, count.get(), "切换后应只恢复保存的一个会话页签，不额外补空页签");
        fx(() -> assertFalse(opened.sessionTabDeferredForTest("ses_b1"),
                "保存的激活会话页签切过去应立即进入恢复连接"));

        fx(opened::close);
        opened = null;
        WorkspaceTreeStateStore.State saved = store.load(rootB);
        assertEquals(List.of("ses_b1"), saved.openSessions(), "切回后仍应保留该工作区的会话页签");
        assertEquals("ses_b1", saved.activeSession(), "切回后仍应保留激活会话");
    }

    /**
     * 关闭时激活的是不会保存的 diff 页签：会话页签恢复后仍要选中一个，
     * 中央区不能停在「No tabs open」。
     *
     * @throws Exception IO / FX
     */
    @Test
    void startupWithNonPersistedActiveTabSelectsFallbackSessionTab() throws Exception {
        workspace = Files.createTempDirectory("fablecode-tabs-ws-diff");
        appHome = Files.createTempDirectory("fablecode-tabs-home-diff");
        System.setProperty(AppPaths.PROJECT_PROPERTY, workspace.toAbsolutePath().toString());
        System.setProperty(AppPaths.HOME_PROPERTY, appHome.toAbsolutePath().toString());

        String root = workspace.toAbsolutePath().normalize().toString();
        WorkspaceTreeStateStore store = new WorkspaceTreeStateStore(new ObjectMapper(),
                AppPaths.workspaceStateFile());
        // diff 页签不保存：activeFile / activeSession 都是空串，只留下会话页签。
        store.save(root, new WorkspaceTreeStateStore.State(List.of(), "", List.of(), "",
                List.of("ses_a", "ses_b"), ""));
        SessionIndex index = new SessionIndex(new ObjectMapper(), AppPaths.sessionIndexFile());
        Instant now = Instant.now();
        index.record("ses_a", "会话 A", "", root, now);
        index.record("ses_b", "会话 B", "", root, now);

        fx(() -> {
            Workbench workbench = new Workbench("");
            opened = workbench;
            new Scene(new StackPane(workbench), 1440, 900);
        });

        long deadline = System.currentTimeMillis() + 8000;
        AtomicInteger count = new AtomicInteger();
        while (System.currentTimeMillis() < deadline) {
            fx(() -> count.set(opened.openSessionTabCountForTest()));
            if (count.get() == 2) {
                break;
            }
            Thread.sleep(50);
        }
        assertEquals(2, count.get(), "应恢复两个会话页签");
        fx(() -> {
            FTabBar tabs = (FTabBar) opened.lookup(".f-tab-bar");
            assertNotNull(tabs.selectedId(), "恢复后必须有一个激活页签，不能停在空态");
            assertTrue(opened.sessionTabDeferredForTest("ses_a"), "未选中的会话页签保持延迟恢复");
            assertFalse(opened.sessionTabDeferredForTest("ses_b"), "回退选中的会话页签应立即连接");
        });
    }

    /**
     * 上次激活的是会话页签：异步恢复普通文件页签完成后，不能把激活页签抢到文件上。
     *
     * @throws Exception IO / FX
     */
    @Test
    void restoredFileTabDoesNotStealActiveSessionTab() throws Exception {
        workspace = Files.createTempDirectory("fablecode-tabs-ws-file");
        appHome = Files.createTempDirectory("fablecode-tabs-home-file");
        System.setProperty(AppPaths.PROJECT_PROPERTY, workspace.toAbsolutePath().toString());
        System.setProperty(AppPaths.HOME_PROPERTY, appHome.toAbsolutePath().toString());

        String root = workspace.toAbsolutePath().normalize().toString();
        Files.createDirectories(workspace.resolve("scripts"));
        Files.writeString(workspace.resolve("scripts/run.ps1"), "Write-Host hi");
        WorkspaceTreeStateStore store = new WorkspaceTreeStateStore(new ObjectMapper(),
                AppPaths.workspaceStateFile());
        store.save(root, new WorkspaceTreeStateStore.State(List.of(), "",
                List.of("scripts/run.ps1"), "", List.of("ses_a"), "ses_a"));
        SessionIndex index = new SessionIndex(new ObjectMapper(), AppPaths.sessionIndexFile());
        index.record("ses_a", "会话 A", "", root, Instant.now());

        fx(() -> {
            Workbench workbench = new Workbench("");
            opened = workbench;
            new Scene(new StackPane(workbench), 1440, 900);
        });

        long deadline = System.currentTimeMillis() + 8000;
        AtomicInteger fileTabs = new AtomicInteger();
        while (System.currentTimeMillis() < deadline) {
            fx(() -> {
                FTabBar tabs = (FTabBar) opened.lookup(".f-tab-bar");
                fileTabs.set((int) tabs.tabs().stream()
                    .filter(item -> item.id().equals("file:scripts/run.ps1"))
                    .count());
            });
            if (fileTabs.get() == 1) {
                break;
            }
            Thread.sleep(50);
        }
        assertEquals(1, fileTabs.get(), "脚本文件页签应恢复");

        fx(() -> {
            FTabBar tabs = (FTabBar) opened.lookup(".f-tab-bar");
            String selected = tabs.selectedId();
            assertNotNull(selected, "恢复后必须有激活页签");
            assertFalse(selected.startsWith("file:"),
                "异步文件页签不能抢走已激活的会话页签，实际选中: " + selected);
            assertFalse(opened.sessionTabDeferredForTest("ses_a"),
                "上次激活的会话页签应保持激活并进入恢复连接");
        });
    }

    /**
     * 上次激活的是不会保存的 diff 页签且没有可恢复会话：文件页签全部以非激活方式恢复，
     * 仍必须有兜底激活页签，不能停在「No tabs open」空态。
     *
     * @throws Exception IO / FX
     */
    @Test
    void startupWithOnlyFileTabsSelectsFallbackFileTab() throws Exception {
        workspace = Files.createTempDirectory("fablecode-tabs-ws-file-fallback");
        appHome = Files.createTempDirectory("fablecode-tabs-home-file-fallback");
        System.setProperty(AppPaths.PROJECT_PROPERTY, workspace.toAbsolutePath().toString());
        System.setProperty(AppPaths.HOME_PROPERTY, appHome.toAbsolutePath().toString());

        String root = workspace.toAbsolutePath().normalize().toString();
        Files.createDirectories(workspace.resolve("scripts"));
        Files.writeString(workspace.resolve("scripts/run.ps1"), "Write-Host hi");
        WorkspaceTreeStateStore store = new WorkspaceTreeStateStore(new ObjectMapper(),
                AppPaths.workspaceStateFile());
        // diff 页签不保存：activeFile / activeSession 均为空，只有文件页签且无会话页签。
        store.save(root, new WorkspaceTreeStateStore.State(List.of(), "",
                List.of("scripts/run.ps1"), "", List.of(), ""));

        fx(() -> {
            Workbench workbench = new Workbench("");
            opened = workbench;
            new Scene(new StackPane(workbench), 1440, 900);
        });

        long deadline = System.currentTimeMillis() + 8000;
        AtomicInteger fileTabs = new AtomicInteger();
        while (System.currentTimeMillis() < deadline) {
            fx(() -> {
                FTabBar tabs = (FTabBar) opened.lookup(".f-tab-bar");
                fileTabs.set((int) tabs.tabs().stream()
                    .filter(item -> item.id().equals("file:scripts/run.ps1"))
                    .count());
            });
            if (fileTabs.get() == 1) {
                break;
            }
            Thread.sleep(50);
        }
        assertEquals(1, fileTabs.get(), "脚本文件页签应恢复");

        fx(() -> {
            FTabBar tabs = (FTabBar) opened.lookup(".f-tab-bar");
            assertEquals("file:scripts/run.ps1", tabs.selectedId(),
                "没有任何选中页签时必须兜底激活一个文件页签");
        });
    }
}
