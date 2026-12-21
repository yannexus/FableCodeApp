package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FFileTree;
import com.fableui.ui.components.FNotice;
import com.fableui.ui.components.FNoticeCenter;
import com.fableui.ui.components.PopoverItem;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * 文件树复制 / 剪切 / 粘贴在工作台里的端到端接线：菜单触发 → 后台落盘 → 刷新文件树与通知。
 */
class WorkbenchWorkspacePasteTest {

    /** 临时工作区。 */
    private Path workspace;

    /** 隔离的应用根目录。 */
    private Path appHome;

    /** 测试里创建的工作台。 */
    private Workbench opened;

    /** 场景根节点（右键菜单浮层挂在它下面）。 */
    private StackPane rootPane;

    /** 工作区外的临时目录（模拟资源管理器里的来源文件）。 */
    private Path outside;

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
        // 重命名对话框是独立窗口：关闭后不能触发 JavaFX 隐式退出，否则后续用例拿不到 FX 线程。
        Platform.setImplicitExit(false);
    }

    /** 用例前后清空系统剪贴板，避免宿主机剪贴板干扰 Paste 菜单显隐。 */
    @BeforeEach
    @AfterEach
    void resetSystemClipboard() throws Exception {
        fx(() -> Clipboard.getSystemClipboard().setContent(new ClipboardContent()));
    }

    /** 关闭工作台并清理临时目录与残留对话框。 */
    @AfterEach
    void cleanUp() throws Exception {
        if (opened != null) {
            fx(opened::close);
            opened = null;
        }
        fx(() -> {
            String renameTitle = I18n.get(I18nKeys.UI_FILE_RENAME_TITLE);
            for (Window window : List.copyOf(Window.getWindows())) {
                if (window instanceof Stage stage && renameTitle.equals(stage.getTitle())) {
                    stage.close();
                }
            }
        });
        delete(workspace);
        delete(appHome);
        delete(outside);
        System.clearProperty(com.fablecode.runtime.AppPaths.PROJECT_PROPERTY);
        System.clearProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY);
        System.clearProperty("jpackage.app-version");
    }

    /** 复制文件粘贴到文件夹：落盘副本、保留源文件、展开目标目录并给成功通知。 */
    @Test
    void copyFileThenPasteIntoFolder() throws Exception {
        workspace = Files.createTempDirectory("fablecode-paste-copy-ws");
        appHome = Files.createTempDirectory("fablecode-paste-copy-home");
        Files.writeString(workspace.resolve("notes.txt"), "hello");
        Files.createDirectories(workspace.resolve("dst"));
        Workbench workbench = openWorkspace(workspace);
        FFileTree tree = treeOf(workbench);
        waitFor("tree should list workspace root", () ->
            row(tree, "notes.txt") != null && row(tree, "dst") != null);

        fireMenu(tree, workbench, "notes.txt", "Copy");
        assertEquals(List.of("notes.txt"), callFx(tree::clipboardPaths));
        assertFalse(callFx(tree::clipboardCut), "Copy 不应标记为剪切");

        fireMenu(tree, workbench, "dst", "Paste");
        waitFor("paste should write the copy", () ->
            Files.exists(workspace.resolve("dst/notes.txt")));
        assertEquals("hello", Files.readString(workspace.resolve("dst/notes.txt")));
        assertEquals("hello", Files.readString(workspace.resolve("notes.txt")),
            "复制后源文件应保留");
        waitFor("target folder should expand and show the pasted copy", () ->
            tree.expandedPaths().contains("dst") && tree.visibleRowCount() == 3);
        waitFor("success notice should appear", () -> {
            return lastNotice(workbench) != null
                && "Pasted notes.txt".equals(lastNotice(workbench).message());
        });
        assertFalse(callFx(tree::clipboardPaths).isEmpty(), "复制粘贴后剪贴板应保留");
    }

    /** 剪切文件夹粘贴到另一目录：整体移动、清空剪贴板、取消剪切压暗。 */
    @Test
    void cutFolderThenPasteMovesItAndClearsClipboard() throws Exception {
        workspace = Files.createTempDirectory("fablecode-paste-cut-ws");
        appHome = Files.createTempDirectory("fablecode-paste-cut-home");
        Files.createDirectories(workspace.resolve("src"));
        Files.writeString(workspace.resolve("src/A.java"), "class A {}");
        Files.createDirectories(workspace.resolve("dst"));
        Workbench workbench = openWorkspace(workspace);
        FFileTree tree = treeOf(workbench);
        waitFor("tree should list workspace root", () ->
            row(tree, "src") != null && row(tree, "dst") != null);

        fireMenu(tree, workbench, "src", "Cut");
        assertTrue(callFx(tree::clipboardCut), "Cut 应标记为剪切");
        assertEquals(List.of("src"), callFx(tree::clipboardPaths));
        PseudoClass cut = PseudoClass.getPseudoClass("cut");
        assertTrue(callFx(() -> row(tree, "src").getPseudoClassStates().contains(cut)),
            "剪切行应置 :cut");

        fireMenu(tree, workbench, "dst", "Paste");
        waitFor("cut folder should be moved into dst", () ->
            !Files.exists(workspace.resolve("src"))
                && Files.exists(workspace.resolve("dst/src/A.java")));
        assertEquals("class A {}", Files.readString(workspace.resolve("dst/src/A.java")));
        waitFor("clipboard should clear after cut paste", () ->
            tree.clipboardPaths().isEmpty());
        waitFor("moved folder should no longer be marked as cut", () -> {
            Node moved = row(tree, "src");
            return moved != null && !moved.getPseudoClassStates().contains(cut);
        });
    }

    /** 把文件夹粘贴进它自己：报错通知、不产生副本、剪贴板保留。 */
    @Test
    void pastingFolderIntoItselfReportsError() throws Exception {
        workspace = Files.createTempDirectory("fablecode-paste-self-ws");
        appHome = Files.createTempDirectory("fablecode-paste-self-home");
        Files.createDirectories(workspace.resolve("src"));
        Files.writeString(workspace.resolve("src/A.java"), "class A {}");
        Workbench workbench = openWorkspace(workspace);
        FFileTree tree = treeOf(workbench);
        waitFor("tree should list workspace root", () -> row(tree, "src") != null);

        fireMenu(tree, workbench, "src", "Copy");
        fireMenu(tree, workbench, "src", "Paste");
        waitFor("error notice should appear", () -> {
            FNoticeCenter.NoticeRecord notice = lastNotice(workbench);
            return notice != null && notice.level() == FNotice.Level.ERROR;
        });
        assertEquals("A folder cannot be pasted into itself.", lastNotice(workbench).message());
        assertFalse(Files.exists(workspace.resolve("src (2)")), "被拒绝的粘贴不应产生副本");
        assertEquals(List.of("src"), callFx(tree::clipboardPaths), "失败时剪贴板应保留");
    }

    /** 重命名文件与文件夹：对话框预填名称并校验，确认后落盘、刷新文件树并给成功通知。 */
    @Test
    void renameFileAndFolderEndToEnd() throws Exception {
        workspace = Files.createTempDirectory("fablecode-rename-ws");
        appHome = Files.createTempDirectory("fablecode-rename-home");
        Files.writeString(workspace.resolve("notes.txt"), "hello");
        Files.createDirectories(workspace.resolve("src"));
        Files.writeString(workspace.resolve("src/A.java"), "class A {}");
        Workbench workbench = openWorkspace(workspace);
        FFileTree tree = treeOf(workbench);
        waitFor("tree should list workspace root", () ->
            row(tree, "notes.txt") != null && row(tree, "src") != null);

        fireMenu(tree, workbench, "notes.txt", "Rename…");
        submitRename("", false);
        submitRename("readme.md", true);
        waitFor("renamed file should exist", () ->
            Files.exists(workspace.resolve("readme.md"))
                && !Files.exists(workspace.resolve("notes.txt")));
        assertEquals("hello", Files.readString(workspace.resolve("readme.md")));
        waitFor("success notice should appear", () -> {
            FNoticeCenter.NoticeRecord notice = lastNotice(workbench);
            return notice != null && "Renamed to readme.md".equals(notice.message());
        });
        waitFor("tree should show the renamed file", () -> row(tree, "readme.md") != null);

        fireMenu(tree, workbench, "src", "Rename…");
        submitRename("lib", true);
        waitFor("renamed folder should exist", () ->
            Files.exists(workspace.resolve("lib/A.java")) && !Files.exists(workspace.resolve("src")));
        assertEquals("class A {}", Files.readString(workspace.resolve("lib/A.java")));
        waitFor("tree should show the renamed folder", () -> row(tree, "lib") != null);
    }

    /** 命名冲突：重命名成已存在的名称时报错通知，磁盘保持原样。 */
    @Test
    void renameToExistingNameReportsError() throws Exception {
        workspace = Files.createTempDirectory("fablecode-rename-taken-ws");
        appHome = Files.createTempDirectory("fablecode-rename-taken-home");
        Files.writeString(workspace.resolve("a.txt"), "a");
        Files.writeString(workspace.resolve("b.txt"), "b");
        Workbench workbench = openWorkspace(workspace);
        FFileTree tree = treeOf(workbench);
        waitFor("tree should list workspace root", () ->
            row(tree, "a.txt") != null && row(tree, "b.txt") != null);

        fireMenu(tree, workbench, "a.txt", "Rename…");
        submitRename("b.txt", true);
        waitFor("error notice should appear", () -> {
            FNoticeCenter.NoticeRecord notice = lastNotice(workbench);
            return notice != null && notice.level() == FNotice.Level.ERROR;
        });
        assertEquals(I18n.get(I18nKeys.UI_FILE_OP_NAME_TAKEN), lastNotice(workbench).message());
        assertEquals("a", Files.readString(workspace.resolve("a.txt")), "重名时源文件应保持原样");
        assertEquals("b", Files.readString(workspace.resolve("b.txt")), "重名时已有文件不被覆盖");
    }

    /** 系统剪贴板里有资源管理器复制来的文件时，文件树菜单出现 Paste 并把它复制进工作区。 */
    @Test
    void pastesFileFromSystemClipboardIntoWorkspace() throws Exception {
        workspace = Files.createTempDirectory("fablecode-paste-sys-ws");
        appHome = Files.createTempDirectory("fablecode-paste-sys-home");
        outside = Files.createTempDirectory("fablecode-paste-sys-out");
        Path external = outside.resolve("ext.txt");
        Files.writeString(external, "from explorer");
        Files.createDirectories(workspace.resolve("dst"));
        Workbench workbench = openWorkspace(workspace);
        FFileTree tree = treeOf(workbench);
        waitFor("tree should list workspace root", () -> row(tree, "dst") != null);

        ClipboardContent content = new ClipboardContent();
        content.putFiles(List.of(external.toFile()));
        fx(() -> Clipboard.getSystemClipboard().setContent(content));

        fireMenu(tree, workbench, "dst", "Paste");
        waitFor("external file should be copied into dst", () -> {
            return Files.exists(workspace.resolve("dst/ext.txt"));
        });
        assertEquals("from explorer", Files.readString(workspace.resolve("dst/ext.txt")));
        assertTrue(Files.exists(external), "外部源文件应保留");
        waitFor("success notice should appear", () -> {
            FNoticeCenter.NoticeRecord notice = lastNotice(workbench);
            return notice != null && "Pasted ext.txt".equals(notice.message());
        });
    }

    /**
     * 在当前打开的「Rename」对话框里填名称并（可选）确认提交。
     *
     * @param name   输入的新名称
     * @param submit true 表示点击 Rename 确认，false 只校验确认按钮变为禁用后返回
     */
    private void submitRename(String name, boolean submit) throws Exception {
        fx(() -> {
            Stage dialog = null;
            String title = I18n.get(I18nKeys.UI_FILE_RENAME_TITLE);
            for (Window window : List.copyOf(Window.getWindows())) {
                if (window instanceof Stage stage && title.equals(stage.getTitle())) {
                    dialog = stage;
                    break;
                }
            }
            assertNotNull(dialog, "rename dialog should be shown");
            dialog.getScene().getRoot().applyCss();
            TextField field = (TextField) dialog.getScene().getRoot().lookup(".f-text-field");
            assertNotNull(field, "rename field should exist");
            Button confirm = null;
            String action = I18n.get(I18nKeys.UI_FILE_RENAME_ACTION);
            for (Node node : dialog.getScene().getRoot().lookupAll(".f-button")) {
                if (node instanceof Button button && action.equals(button.getText())) {
                    confirm = button;
                    break;
                }
            }
            assertNotNull(confirm, "rename confirm button should exist");
            field.setText(name);
            if (!submit) {
                assertTrue(confirm.isDisabled(), "empty name should disable rename: " + confirm.isDisabled());
                return;
            }
            assertFalse(confirm.isDisabled(), "valid new name should enable rename");
            confirm.fire();
        });
    }

    /** 打开工作区并完成场景挂载。 */
    private Workbench openWorkspace(Path root) throws Exception {
        System.setProperty(com.fablecode.runtime.AppPaths.PROJECT_PROPERTY,
            root.toAbsolutePath().toString());
        System.setProperty("jpackage.app-version", "test");
        System.setProperty(com.fablecode.runtime.AppPaths.HOME_PROPERTY,
            appHome.toAbsolutePath().toString());
        Workbench[] holder = new Workbench[1];
        fx(() -> {
            Workbench workbench = new Workbench("");
            opened = workbench;
            holder[0] = workbench;
            rootPane = new StackPane(workbench);
            new Scene(rootPane, 1440, 900);
            rootPane.applyCss();
            rootPane.layout();
        });
        return holder[0];
    }

    /** 场景里的文件树。 */
    private FFileTree treeOf(Workbench workbench) throws Exception {
        FFileTree tree = callFx(() -> (FFileTree) workbench.lookup(".f-file-tree"));
        assertNotNull(tree, "file tree not found");
        return tree;
    }

    /** 右键指定行并点击菜单里的指定动作。 */
    private void fireMenu(FFileTree tree, Workbench workbench, String rowName,
                          String actionTitle) throws Exception {
        fx(() -> {
            Node row = row(tree, rowName);
            assertNotNull(row, "row not found: " + rowName);
            Event.fireEvent(row, contextMenu());
            rootPane.applyCss();
            item(rootPane, actionTitle).fire();
        });
    }

    /** 最近一条通知（没有则为 null）。 */
    private static FNoticeCenter.NoticeRecord lastNotice(Workbench workbench) {
        List<FNoticeCenter.NoticeRecord> history = workbench.noticeCenter().history();
        return history.isEmpty() ? null : history.get(history.size() - 1);
    }

    /** 按菜单标题找动作行。 */
    private static PopoverItem item(Node root, String title) {
        for (Node node : root.lookupAll(".f-popover-item")) {
            if (node instanceof PopoverItem item
                && item.lookup(".f-popover-item-title") instanceof Label label
                && title.equals(label.getText())) {
                return item;
            }
        }
        throw new AssertionError("menu item not found: " + title);
    }

    /** 右键菜单事件。 */
    private static ContextMenuEvent contextMenu() {
        return new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
            0, 0, 20, 20, false, null);
    }

    /** 按名称找可见行（没有则为 null）。 */
    private static Node row(FFileTree tree, String name) {
        for (Node node : tree.lookupAll(".f-tree-row")) {
            if (node.lookup(".f-tree-name") instanceof Label label && name.equals(label.getText())) {
                return node;
            }
        }
        return null;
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

    /** 删除临时目录（仍被占用时留给系统回收）。 */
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