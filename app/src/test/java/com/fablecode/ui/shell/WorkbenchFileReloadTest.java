package com.fablecode.ui.shell;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.control.Button;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.scene.image.Image;
import javafx.scene.layout.StackPane;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
        Platform.setImplicitExit(false);
    }

    /** 关闭工作台并清理临时目录。 */
    @AfterEach
    void cleanUp() throws Exception {
        fx(() -> {
            String title = com.fablecode.i18n.I18n.get(
                com.fablecode.i18n.I18nKeys.UI_FILE_UNSAVED_TITLE);
            for (Window window : List.copyOf(Window.getWindows())) {
                if (window instanceof Stage stage && title.equals(stage.getTitle())) {
                    stage.close();
                }
            }
        });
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

    /** 生产文本页签可编辑：脏状态不被外部刷新覆盖，Ctrl+S 写回磁盘并清除脏标记。 */
    @Test
    void editedFileTabSavesWithCtrlSAndKeepsDirtyOnReload() throws Exception {
        workspace = Files.createTempDirectory("fablecode-edit-ws");
        appHome = Files.createTempDirectory("fablecode-edit-home");
        Files.writeString(workspace.resolve("note.txt"), "v1\n");
        Workbench workbench = openWorkspace(workspace, "");

        openAndWait(workbench, "note.txt", "v1\n");
        FilePane pane = callFx(() -> workbench.openFilePaneForTest("note.txt"));
        assertTrue(callFx(pane::isEditable), "生产文本页签应可编辑");
        assertFalse(callFx(pane::isDirty));

        fx(() -> {
            pane.codeView().insertText("edit ");
            assertTrue(pane.isDirty());
        });
        Files.writeString(workspace.resolve("note.txt"), "external\n");
        fx(workbench::refreshWorkspaceForTest);
        Thread.sleep(300);
        assertEquals("edit v1\n", callFx(pane::editedText), "脏页签不应被磁盘刷新覆盖");

        fx(() -> Event.fireEvent(pane.codeView(), new KeyEvent(KeyEvent.KEY_PRESSED,
            "", "", KeyCode.S, false, true, false, false)));
        waitFor("Ctrl+S should save file and clear dirty", () -> {
            try {
                return !pane.isDirty()
                    && Files.readString(workspace.resolve("note.txt")).equals("edit v1\n");
            } catch (IOException e) {
                return false;
            }
        });
    }
    /** 脏文件关闭必须弹未保存确认；取消不动，选择不保存后关页签但磁盘保持不变。 */
    @Test
    void dirtyFileClosePromptsAndCancelKeepsTab() throws Exception {
        workspace = Files.createTempDirectory("fablecode-close-dirty-ws");
        appHome = Files.createTempDirectory("fablecode-close-dirty-home");
        Files.writeString(workspace.resolve("note.txt"), "v1\n");
        Workbench workbench = openWorkspace(workspace, "");
        openAndWait(workbench, "note.txt", "v1\n");
        FilePane pane = callFx(() -> workbench.openFilePaneForTest("note.txt"));
        fx(() -> pane.codeView().insertText("edit "));
        assertTrue(callFx(pane::isDirty));

        boolean closed = callFx(() -> workbench.tabBarForTest().removeTab("file:note.txt"));
        assertFalse(closed, "脏文件页签首次关闭应被确认框拦下");
        assertNotNull(callFx(() -> workbench.openFilePaneForTest("note.txt")),
            "确认框未选择前页签必须保持打开");
        Stage dialog = callFx(() -> dialogWithTitle(
            com.fablecode.i18n.I18n.get(com.fablecode.i18n.I18nKeys.UI_FILE_UNSAVED_TITLE)));
        assertNotNull(dialog, "关闭脏文件应弹出未保存确认框");

        fx(() -> buttonWithText(dialog, com.fablecode.i18n.I18n.get(
            com.fablecode.i18n.I18nKeys.UI_FILE_UNSAVED_DISCARD)).fire());
        waitFor("discard should close dirty tab", () ->
            workbench.openFilePaneForTest("note.txt") == null);
        assertEquals("v1\n", Files.readString(workspace.resolve("note.txt")),
            "选择不保存只关页签，不应改写磁盘");
    }

    /** 脏文件关闭选择「保存并关闭」：写回磁盘后关闭页签。 */
    @Test
    void dirtyFileCloseCanSaveAndClose() throws Exception {
        workspace = Files.createTempDirectory("fablecode-close-save-ws");
        appHome = Files.createTempDirectory("fablecode-close-save-home");
        Files.writeString(workspace.resolve("note.txt"), "v1\n");
        Workbench workbench = openWorkspace(workspace, "");
        openAndWait(workbench, "note.txt", "v1\n");
        FilePane pane = callFx(() -> workbench.openFilePaneForTest("note.txt"));
        fx(() -> pane.codeView().insertText("edit "));

        boolean closed = callFx(() -> workbench.tabBarForTest().removeTab("file:note.txt"));
        assertFalse(closed, "脏文件页签首次关闭应被确认框拦下");
        Stage dialog = callFx(() -> dialogWithTitle(
            com.fablecode.i18n.I18n.get(com.fablecode.i18n.I18nKeys.UI_FILE_UNSAVED_TITLE)));
        assertNotNull(dialog, "关闭脏文件应弹出未保存确认框");
        fx(() -> buttonWithText(dialog, com.fablecode.i18n.I18n.get(
            com.fablecode.i18n.I18nKeys.UI_FILE_UNSAVED_SAVE)).fire());

        waitFor("save and close should write disk then close tab", () -> {
            try {
                return workbench.openFilePaneForTest("note.txt") == null
                    && Files.readString(workspace.resolve("note.txt")).equals("edit v1\n");
            } catch (IOException e) {
                return false;
            }
        });
    }

    /** 按标题找未保存确认框。 */
    private static Stage dialogWithTitle(String title) {
        for (Window window : List.copyOf(Window.getWindows())) {
            if (window instanceof Stage stage && title.equals(stage.getTitle())) {
                return stage;
            }
        }
        return null;
    }

    /** 在对话框里按文案找按钮。 */
    private static Button buttonWithText(Stage dialog, String text) {
        for (var node : dialog.getScene().getRoot().lookupAll(".f-button")) {
            if (node instanceof Button button && text.equals(button.getText())) {
                return button;
            }
        }
        throw new AssertionError("缺少按钮：" + text);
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

    /** 文件树里的图片直接显示图片预览，而不是 Binary file；外部修改后也能刷新。 */
    @Test
    void openImageFileShowsImageInsteadOfBinary() throws Exception {
        workspace = Files.createTempDirectory("fablecode-image-ws");
        appHome = Files.createTempDirectory("fablecode-image-home");
        writePng(workspace.resolve("pic.png"), 20, 10, Color.RED);
        Workbench workbench = openWorkspace(workspace, "");

        openImageAndWait(workbench, "pic.png", 20);

        FilePane pane = callFx(() -> workbench.openFilePaneForTest("pic.png"));
        assertTrue(callFx(() -> pane.isImageMode()), "图片页签应进入图片模式");
        assertEquals("", callFx(pane::imageNoticeText), "正常图片不应显示提示");
        String text = callFx(() -> pane.preview().content());
        assertFalse(text.contains("Binary file"), "图片预览不应显示 Binary file 文案");
    }

    /** 扩展名是 .jpg 但内容实际为 WebP 的图片、以及 .webp 图片都能正常显示预览。 */
    @Test
    void openWebpAndMisnamedJpgShowImage() throws Exception {
        workspace = Files.createTempDirectory("fablecode-webp-ws");
        appHome = Files.createTempDirectory("fablecode-webp-home");
        byte[] webp = Base64.getDecoder()
            .decode("UklGRiQAAABXRUJQVlA4IBgAAAAwAQCdASoBAAEAAwA0JaQAA3AA/vuUAAA=");
        Files.write(workspace.resolve("photo.webp"), webp);
        Files.write(workspace.resolve("fake.jpg"), webp);
        Workbench workbench = openWorkspace(workspace, "");

        openImageAndWait(workbench, "photo.webp", 1);
        openImageAndWait(workbench, "fake.jpg", 1);

        for (String path : List.of("photo.webp", "fake.jpg")) {
            FilePane pane = callFx(() -> workbench.openFilePaneForTest(path));
            assertTrue(callFx(pane::isImageMode), path + " 应进入图片模式");
            assertEquals("", callFx(pane::imageNoticeText), path + " 不应显示错误提示");
        }
    }

    /** 图片损坏 / 无法解码时给出友好提示，而不是 Binary file，也不崩溃。 */
    @Test
    void openCorruptImageShowsFriendlyNotice() throws Exception {
        workspace = Files.createTempDirectory("fablecode-broken-image-ws");
        appHome = Files.createTempDirectory("fablecode-broken-image-home");
        Files.writeString(workspace.resolve("broken.png"), "not an image");
        Workbench workbench = openWorkspace(workspace, "");

        waitFor("broken image tab should open", () -> {
            FilePane pane = workbench.openFilePaneForTest("broken.png");
            if (pane != null) {
                return true;
            }
            workbench.openFileTab("broken.png");
            return false;
        });
        waitFor("broken image should show notice", () ->
            workbench.openFilePaneForTest("broken.png").imageNoticeText().length() > 0);

        FilePane pane = callFx(() -> workbench.openFilePaneForTest("broken.png"));
        assertTrue(callFx(() -> pane.isImageMode()));
        assertNull(callFx(pane::currentImage), "损坏图片不应留下图片节点");
        assertTrue(callFx(pane::imageNoticeText).length() > 0);
        assertFalse(callFx(() -> pane.preview().content()).contains("Binary file"));
    }

    /** 外部替换图片文件后，工作区刷新应重新解码并更新图片。 */
    @Test
    void openImageTabReloadsAfterExternalEdit() throws Exception {
        workspace = Files.createTempDirectory("fablecode-image-reload-ws");
        appHome = Files.createTempDirectory("fablecode-image-reload-home");
        writePng(workspace.resolve("pic.png"), 20, 10, Color.RED);
        Workbench workbench = openWorkspace(workspace, "");
        openImageAndWait(workbench, "pic.png", 20);

        writePng(workspace.resolve("pic.png"), 30, 15, Color.GREEN);
        fx(workbench::refreshWorkspaceForTest);
        waitFor("image pane should reload external edit", () -> {
            FilePane pane = workbench.openFilePaneForTest("pic.png");
            Image image = pane == null ? null : pane.currentImage();
            return image != null && (int) image.getWidth() == 30 && (int) image.getHeight() == 15;
        });
    }

    /** 写入一张纯色 PNG。 */
    private static void writePng(Path file, int width, int height, Color color)
        throws IOException {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setColor(color);
            graphics.fillRect(0, 0, width, height);
        } finally {
            graphics.dispose();
        }
        ImageIO.write(image, "png", file.toFile());
    }

    /** 打开图片并等待解码完成。 */
    private void openImageAndWait(Workbench workbench, String path, int width)
        throws Exception {
        waitFor("image tab should open: " + path, () -> {
            FilePane pane = workbench.openFilePaneForTest(path);
            if (pane != null) {
                return true;
            }
            workbench.openFileTab(path);
            return false;
        });
        waitFor("image should decode: " + path, () -> {
            FilePane pane = workbench.openFilePaneForTest(path);
            Image image = pane == null ? null : pane.currentImage();
            return pane != null && pane.isImageMode() && image != null
                && (int) image.getWidth() == width;
        });
        assertNotNull(callFx(() -> workbench.openFilePaneForTest(path).currentImage()));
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