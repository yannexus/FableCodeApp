package com.fablecode.ui.shell;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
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
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 已打开的文件页签跟随磁盘刷新：外部修改内容、切换分支后正文都要更新。
 */
class WorkbenchFileReloadTest {

    /** 临时工作区。 */
    private Path workspace;

    /** 隔离的应用根目录。 */
    private Path appHome;

    /** 测试里创建的工作台。 */
    private Workbench opened;

    /** 初始化 JavaFX。 */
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

    /** 关闭工作台并清理临时目录。 */
    @AfterEach
    void cleanUp() throws Exception {
        if (opened != null) {
            fx(opened::close);
            opened = null;
        }
        delete(workspace);
        delete(appHome);
        System.clearProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY);
        System.clearProperty("jpackage.app-version");
    }

    /** 外部程序修改文件内容后，工作区刷新应把已打开文件页签的正文更新到最新。 */
    @Test
    void openFileTabReloadsAfterExternalEdit() throws Exception {
        workspace = Files.createTempDirectory("fablecode-reload-ws");
        appHome = Files.createTempDirectory("fablecode-reload-home");
        Files.writeString(workspace.resolve("note.txt"), "before\n");
        Workbench workbench = openWorkspace(workspace, "");

        openAndWait(workbench, "note.txt", "before\n");

        // 模拟外部编辑器改文件：工作区定时刷新走同一条 refreshWorkspace 路径。
        Files.writeString(workspace.resolve("note.txt"), "after external edit\n");
        fx(workbench::refreshWorkspaceForTest);
        waitFor("file pane should reload external edit", () ->
            contentOfFx(workbench, "note.txt").equals("after external edit\n"));
    }

    /** 切分支后，已打开文件页签应显示新分支里的文件内容。 */
    @Test
    void openFileTabReloadsAfterBranchSwitch() throws Exception {
        workspace = Files.createTempDirectory("fablecode-reload-branch");
        appHome = Files.createTempDirectory("fablecode-reload-home");
        git(workspace, "init", "-b", "main");
        git(workspace, "config", "user.name", "Reload test");
        git(workspace, "config", "user.email", "test@example.invalid");
        git(workspace, "config", "commit.gpgsign", "false");
        git(workspace, "config", "core.autocrlf", "false");
        Files.writeString(workspace.resolve("note.txt"), "main branch\n");
        git(workspace, "add", "note.txt");
        git(workspace, "commit", "-m", "main version");
        git(workspace, "switch", "-c", "topic");
        Files.writeString(workspace.resolve("note.txt"), "topic branch\n");
        git(workspace, "commit", "-am", "topic version");
        git(workspace, "switch", "main");
        Workbench workbench = openWorkspace(workspace, "");

        openAndWait(workbench, "note.txt", "main branch\n");

        // 外部 git 切分支；应用内切分支成功后会调用同一个 refreshWorkspace。
        git(workspace, "switch", "topic");
        fx(workbench::refreshWorkspaceForTest);
        waitFor("file pane should reload after branch switch", () ->
            contentOfFx(workbench, "note.txt").equals("topic branch\n"));
    }

    /** 打开工作区并完成场景挂载。 */
    private Workbench openWorkspace(Path root, String preview) throws Exception {
        System.clearProperty(com.fablecode.runtime.AppPaths.PROJECT_PROPERTY);
        System.setProperty("jpackage.app-version", "test");
        System.setProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY,
            appHome.toAbsolutePath().toString());
        Workbench[] holder = new Workbench[1];
        fx(() -> {
            Workbench workbench = new Workbench(preview);
            opened = workbench;
            holder[0] = workbench;
            StackPane pane = new StackPane(workbench);
            new Scene(pane, 1440, 900);
            pane.applyCss();
            pane.layout();
            workbench.switchWorkspace(root);
        });
        return holder[0];
    }

    /** 打开文件并等待后台读取完成。 */
    private void openAndWait(Workbench workbench, String path, String expected) throws Exception {
        waitFor("file tab should open: " + path, () -> {
            if (workbench.openFilePaneForTest(path) != null) {
                return true;
            }
            workbench.openFileTab(path);
            return false;
        });
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        String actual = "";
        while (System.nanoTime() < deadline) {
            actual = contentOf(workbench, path);
            if (actual.equals(expected)) {
                return;
            }
            Thread.sleep(100);
        }
        fail("file tab content mismatch for " + path + ": expected [" + expected
            + "] but was [" + actual + "]");
    }

    /** 在 FX 线程读取指定文件页签当前正文（只能在 FX 线程调用）。 */
    private static String contentOfFx(Workbench workbench, String path) {
        FilePane pane = workbench.openFilePaneForTest(path);
        return pane == null || pane.preview() == null ? "" : pane.preview().content();
    }

    /** 在 FX 线程读取指定文件页签当前正文。 */
    private static String contentOf(Workbench workbench, String path) throws Exception {
        return callFx(() -> contentOfFx(workbench, path));
    }

    /** 轮询等待条件成立；条件与轮询在 FX 线程执行。 */
    private static void waitFor(String message, Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (callFx(condition)) {
                return;
            }
            Thread.sleep(100);
        }
        fail("timed out: " + message);
    }

    /** 在 FX 线程求值并等待结果。 */
    private static <T> T callFx(Callable<T> action) throws Exception {
        FutureTask<T> task = new FutureTask<>(action);
        Platform.runLater(task);
        return task.get(15, TimeUnit.SECONDS);
    }

    /** 在 FX 线程执行。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /** 运行一条 git 命令。 */
    private static void git(Path directory, String... args) throws Exception {
        List<String> command = new java.util.ArrayList<>();
        command.add("git");
        command.addAll(List.of(args));
        Process process = new ProcessBuilder(command).directory(directory.toFile())
            .redirectErrorStream(true).start();
        assertTrue(process.waitFor(20, TimeUnit.SECONDS));
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        assertEquals(0, process.exitValue(), output);
    }

    /** 删除临时目录。 */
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
}