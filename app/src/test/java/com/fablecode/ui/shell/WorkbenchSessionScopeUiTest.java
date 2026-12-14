package com.fablecode.ui.shell;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.runtime.AppPaths;
import com.fablecode.session.SessionIndex;
import com.fableui.ui.components.FActivityBar;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Comparator;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 会话列表跟工作区走：切到另一个工作区后，左栏只显示那个工作区自己的会话。
 */
class WorkbenchSessionScopeUiTest {

    /** 工作区 A。 */
    private Path workspaceA;

    /** 工作区 B。 */
    private Path workspaceB;

    /** 隔离出来的应用根目录（会话索引写在这里）。 */
    private Path appHome;

    /** 测试里创建的工作台。 */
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

    /** 删除临时目录；仍被占用时留给系统回收。 */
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

    /** 在 JavaFX 线程执行。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /** 在 JavaFX 线程取值。 */
    private static <T> T fxGet(Supplier<T> supplier) throws Exception {
        FutureTask<T> task = new FutureTask<>(supplier::get);
        Platform.runLater(task);
        return task.get(15, TimeUnit.SECONDS);
    }

    /** 轮询等待列表刷新收敛到期望值（后台读盘 + runLater 应用，行在布局时才建）。 */
    private static void awaitRows(Workbench workbench, String... expected) throws Exception {
        long deadline = System.currentTimeMillis() + 8000;
        Set<String> want = new TreeSet<>(java.util.List.of(expected));
        while (System.currentTimeMillis() < deadline) {
            Set<String> actual = new TreeSet<>(fxGet(() -> {
                javafx.scene.Parent root =
                    workbench.getScene() == null ? null : workbench.getScene().getRoot();
                if (root != null) {
                    root.applyCss();
                    root.layout();
                }
                return rowIds(workbench);
            }));
            if (actual.equals(want)) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("session rows never became " + want
                + ", last=" + fxGet(() -> rowIds(workbench)));
    }

    /** 当前左栏渲染出的会话行 id。 */
    private static Set<String> rowIds(Workbench workbench) {
        Set<String> ids = new TreeSet<>();
        for (Node node : workbench.lookupAll(".fx-session-row")) {
            if (node.getUserData() instanceof String id) {
                ids.add(id);
            }
        }
        return ids;
    }

    /** A 里的会话不进 B 的列表，B 的会话也不进 A 的列表。 */
    @Test
    void sessionListFollowsWorkspace() throws Exception {
        workspaceA = Files.createTempDirectory("fablecode-scope-a");
        workspaceB = Files.createTempDirectory("fablecode-scope-b");
        appHome = Files.createTempDirectory("fablecode-scope-home");
        System.setProperty(AppPaths.PROJECT_PROPERTY, workspaceA.toAbsolutePath().toString());
        System.setProperty(AppPaths.HOME_PROPERTY, appHome.toAbsolutePath().toString());
        try {
            SessionIndex index = new SessionIndex(new ObjectMapper(), AppPaths.sessionIndexFile());
            Instant base = Instant.parse("2026-12-14T02:00:00Z");
            index.record("in-a", "A 的会话", "OpenCode",
                workspaceA.toAbsolutePath().normalize().toString(), base);
            index.record("in-b", "B 的会话", "OpenCode",
                workspaceB.toAbsolutePath().normalize().toString(), base.plusSeconds(5));

            fx(() -> {
                Workbench workbench = new Workbench("");
                opened = workbench;
                StackPane root = new StackPane(workbench);
                new Scene(root, 1280, 800);
                root.applyCss();
                root.layout();
                FActivityBar left = (FActivityBar) workbench.lookup(".f-activity-bar-left");
                left.item("sessions").fire();
                root.applyCss();
                root.layout();
            });

            awaitRows(opened, "in-a");

            fx(() -> {
                opened.switchWorkspace(workspaceB);
                javafx.scene.Parent root =
                    opened.getScene() == null ? null : opened.getScene().getRoot();
                if (root != null) {
                    root.applyCss();
                    root.layout();
                }
            });

            awaitRows(opened, "in-b");
            assertEquals(java.util.List.of("in-b"), fxGet(() -> workbenchRowOrder(opened)),
                "切到 B 之后列表里只剩 B 的会话");
        } finally {
            System.clearProperty(AppPaths.PROJECT_PROPERTY);
            System.clearProperty(AppPaths.HOME_PROPERTY);
        }
    }

    /** 列表行的实际顺序（按渲染顺序）。 */
    private static java.util.List<String> workbenchRowOrder(Workbench workbench) {
        java.util.List<String> ids = new java.util.ArrayList<>();
        for (Node node : workbench.lookupAll(".fx-session-row")) {
            if (node.getUserData() instanceof String id) {
                ids.add(id);
            }
        }
        return ids;
    }
}
