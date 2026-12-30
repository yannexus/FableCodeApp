package com.fablecode.ui.components;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import com.fablecode.attachment.ClipboardFiles;
import com.fableui.ui.components.PopoverItem;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文件树鼠标行为：单击文件即打开、单击目录即展开，不再依赖双击。
 */
class FFileTreeInteractionTest {

    @TempDir
    Path tempDir;

    /** 用例前后清空系统剪贴板：避免宿主机剪贴板里恰好有文件影响 Paste 显隐断言。 */
    @BeforeEach
    @AfterEach
    void resetSystemClipboard() throws Exception {
        fx(ClipboardFiles::clear);
    }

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

    /** 单击文件触发打开回调。 */
    @Test
    void singleClickOpensFile() throws Exception {
        fx(() -> {
            FFileTree tree = tree();
            List<String> opened = new ArrayList<>();
            tree.setOnOpen(opened::add);
            tree.expanded("src", true);

            Event.fireEvent(row(tree, "A.java"), click(1));

            assertEquals(List.of("src/A.java"), opened, "单击文件应立即打开");
        });
    }

    /** 单击目录切换展开态。 */
    @Test
    void singleClickTogglesDirectory() throws Exception {
        fx(() -> {
            FFileTree tree = tree();
            assertEquals(2, tree.visibleRowCount(), "默认只显示顶层目录与根文件");

            Event.fireEvent(row(tree, "src"), click(1));

            assertTrue(tree.expandedPaths().contains("src"), "单击目录应展开");
            assertEquals(4, tree.visibleRowCount(), "展开后应出现两个子文件");
        });
    }

    /** 文件行右键菜单包含打开与添加附件两个动作。 */
    @Test
    void fileContextMenuOffersExplorerAndAttachment() throws Exception {
        fx(() -> {
            FFileTree tree = tree();
            tree.expanded("src", true);
            List<String> revealed = new ArrayList<>();
            List<String> attached = new ArrayList<>();
            tree.setOnOpenInExplorer(revealed::add);
            tree.setOnAttachToConversation(attached::add);

            Event.fireEvent(row(tree, "A.java"), contextMenu());
            Node root = tree.getScene().getRoot();
            root.applyCss();

            PopoverItem reveal = item(root, "Open in Explorer");
            PopoverItem attach = item(root, "Add to current conversation");
            attach.fire();

            assertEquals(List.of("src/A.java"), attached, "菜单应把文件路径交给附件回调");
            reveal.fire();
            assertEquals(List.of("src/A.java"), revealed, "菜单应把文件路径交给资源管理器回调");
        });
    }

    /** 文件与目录右键都提供「Add to .gitignore」，传入树内相对路径。 */
    @Test
    void fileAndFolderContextMenuOfferAddToGitignore() throws Exception {
        fx(() -> {
            FFileTree tree = tree();
            tree.expanded("src", true);
            List<String> ignored = new ArrayList<>();
            tree.setOnAddToGitignore(ignored::add);

            Event.fireEvent(row(tree, "README.md"), contextMenu());
            Node root = tree.getScene().getRoot();
            root.applyCss();
            item(root, "Add to .gitignore").fire();

            Event.fireEvent(row(tree, "src"), contextMenu());
            root.applyCss();
            item(root, "Add to .gitignore").fire();

            assertEquals(List.of("README.md", "src"), ignored,
                "文件和目录都应交出树内相对路径");
        });
    }

    /** 脚本文件右键显示 Run 并触发回调；复制文件名 / 绝对路径对文件可见。 */
    @Test
    void scriptContextMenuOffersRunAndCopyActions() throws Exception {
        fx(() -> {
            FFileTree scriptTree = new FFileTree();
            scriptTree.setWorkspace(List.of("run.ps1", "A.java"),
                List.of(FFileTree.Mark.NONE, FFileTree.Mark.NONE), List.of(), null, null);
            StackPane rootPane = new StackPane(scriptTree);
            new Scene(rootPane, 400, 320);
            rootPane.applyCss();
            rootPane.layout();
            scriptTree.setPathResolver(path -> java.nio.file.Path.of("C:/workspace").resolve(path).normalize());
            scriptTree.setScriptChecker(name -> name.endsWith(".ps1"));
            List<String> ran = new ArrayList<>();
            List<String> ranInternal = new ArrayList<>();
            scriptTree.setOnRunScript(ran::add);
            scriptTree.setOnRunScriptInternal(ranInternal::add);

            Event.fireEvent(row(scriptTree, "run.ps1"), contextMenu());
            rootPane.applyCss();
            Node root = rootPane;
            PopoverItem runExternal = item(root, "Run Externally");
            PopoverItem runInternal = item(root, "Run");
            item(root, "Copy file name");
            item(root, "Copy absolute path");
            runExternal.fire();
            runInternal.fire();
            assertEquals(List.of("run.ps1"), ran, "Run Externally 应把脚本路径交给外部运行回调");
            assertEquals(List.of("run.ps1"), ranInternal, "Run 应把脚本路径交给内部运行回调");
        });
    }

    /** 非脚本文件不显示 Run。 */
    @Test
    void nonScriptContextMenuHasNoRun() throws Exception {
        fx(() -> {
            FFileTree tree = tree();
            tree.setScriptChecker(name -> name.endsWith(".ps1"));
            Event.fireEvent(row(tree, "README.md"), contextMenu());
            Node root = tree.getScene().getRoot();
            root.applyCss();
            boolean hasRun = false;
            for (Node node : root.lookupAll(".f-popover-item")) {
                if (node instanceof PopoverItem item
                    && item.lookup(".f-popover-item-title") instanceof Label label
                    && label.getText() != null && label.getText().contains("Run")) {
                    hasRun = true;
                }
            }
            assertTrue(!hasRun, "普通文本文件不应出现 Run");
        });
    }

    /** 文件 / 文件夹右键都有 Cut / Copy；剪贴板为空时没有 Paste；复制后目录行可粘贴到该目录。 */
    @Test
    void copyThenPasteIntoFolderInvokesCallback() throws Exception {
        fx(() -> {
            FFileTree tree = tree();
            List<FFileTree.PasteRequest> pastes = new ArrayList<>();
            tree.setOnPaste(pastes::add);

            Event.fireEvent(row(tree, "README.md"), contextMenu());
            Node root = tree.getScene().getRoot();
            root.applyCss();
            item(root, "Cut");
            item(root, "Copy");
            assertFalse(hasItem(root, "Paste"), "剪贴板为空时不应显示 Paste");
            item(root, "Copy").fire();

            assertEquals(List.of("README.md"), tree.clipboardPaths());
            assertFalse(tree.clipboardCut(), "Copy 不应标记为剪切");

            Event.fireEvent(row(tree, "src"), contextMenu());
            root.applyCss();
            item(root, "Paste").fire();

            assertEquals(1, pastes.size());
            assertEquals(List.of("README.md"), pastes.get(0).sources());
            assertEquals("src", pastes.get(0).targetDir(), "目录行粘贴进该目录");
            assertFalse(pastes.get(0).cut());
        });
    }

    /** 剪切行置 :cut；粘贴到文件行时目标是其父目录；清空剪贴板后压暗消失。 */
    @Test
    void cutMarksRowAndPastesIntoParentOfFile() throws Exception {
        fx(() -> {
            FFileTree tree = tree();
            tree.expanded("src", true);
            List<FFileTree.PasteRequest> pastes = new ArrayList<>();
            tree.setOnPaste(pastes::add);

            Event.fireEvent(row(tree, "A.java"), contextMenu());
            Node root = tree.getScene().getRoot();
            root.applyCss();
            item(root, "Cut").fire();

            assertTrue(tree.clipboardCut(), "Cut 应标记为剪切");
            assertEquals(List.of("src/A.java"), tree.clipboardPaths());
            PseudoClass cut = PseudoClass.getPseudoClass("cut");
            assertTrue(row(tree, "A.java").getPseudoClassStates().contains(cut), "剪切行应置 :cut");
            assertFalse(row(tree, "B.java").getPseudoClassStates().contains(cut),
                "未剪切的同级行不应置 :cut");

            Event.fireEvent(row(tree, "B.java"), contextMenu());
            root.applyCss();
            item(root, "Paste").fire();

            assertEquals(1, pastes.size());
            assertEquals("src", pastes.get(0).targetDir(), "文件行粘贴到父目录");
            assertTrue(pastes.get(0).cut(), "剪切后的粘贴请求应带 cut");

            tree.clearClipboard();
            assertTrue(tree.clipboardPaths().isEmpty(), "清空后剪贴板应为空");
            assertFalse(row(tree, "A.java").getPseudoClassStates().contains(cut),
                "清空剪贴板后应取消剪切压暗");
        });
    }

    /** Ctrl+C / Ctrl+X / Ctrl+V 与右键菜单等价。 */
    @Test
    void keyboardShortcutsDriveClipboard() throws Exception {
        fx(() -> {
            FFileTree tree = tree();
            tree.expanded("src", true);
            List<FFileTree.PasteRequest> pastes = new ArrayList<>();
            tree.setOnPaste(pastes::add);

            Event.fireEvent(row(tree, "A.java"), shortcut(KeyCode.C));
            assertEquals(List.of("src/A.java"), tree.clipboardPaths());
            assertFalse(tree.clipboardCut());

            Event.fireEvent(row(tree, "B.java"), shortcut(KeyCode.X));
            assertEquals(List.of("src/B.java"), tree.clipboardPaths());
            assertTrue(tree.clipboardCut());

            Event.fireEvent(row(tree, "src"), shortcut(KeyCode.V));
            assertEquals(1, pastes.size());
            assertEquals(List.of("src/B.java"), pastes.get(0).sources());
            assertEquals("src", pastes.get(0).targetDir());
            assertTrue(pastes.get(0).cut());
        });
    }

    /** 剪贴板非空时，点空白处右键只提供粘贴到工作区根。 */
    @Test
    void blankAreaContextMenuPastesIntoWorkspaceRoot() throws Exception {
        fx(() -> {
            FFileTree tree = tree();
            List<FFileTree.PasteRequest> pastes = new ArrayList<>();
            tree.setOnPaste(pastes::add);

            Event.fireEvent(row(tree, "src"), contextMenu());
            Node root = tree.getScene().getRoot();
            root.applyCss();
            item(root, "Copy").fire();

            Event.fireEvent(tree, contextMenu());
            root.applyCss();
            assertEquals(3, itemCount(root),
                "空白处菜单提供 New File… / New Folder… / Paste 三项");
            item(root, "Paste").fire();

            assertEquals(1, pastes.size());
            assertEquals(List.of("src"), pastes.get(0).sources());
            assertEquals("", pastes.get(0).targetDir(), "空白处粘贴到工作区根");
        });
    }

    /** 右键 New File… / New Folder…：目录行新建到该目录，文件行新建到父目录，空白处新建到工作区根。 */
    @Test
    void newFileAndFolderMenusPassTargetDirectory() throws Exception {
        fx(() -> {
            FFileTree tree = tree();
            tree.expanded("src", true);
            List<String> newFiles = new ArrayList<>();
            List<String> newFolders = new ArrayList<>();
            tree.setOnNewFile(newFiles::add);
            tree.setOnNewFolder(newFolders::add);

            Event.fireEvent(row(tree, "src"), contextMenu());
            Node root = tree.getScene().getRoot();
            root.applyCss();
            item(root, "New File…").fire();
            Event.fireEvent(row(tree, "src"), contextMenu());
            root.applyCss();
            item(root, "New Folder…").fire();
            assertEquals(List.of("src"), newFiles, "目录行新建文件进该目录");
            assertEquals(List.of("src"), newFolders, "目录行新建文件夹进该目录");

            Event.fireEvent(row(tree, "A.java"), contextMenu());
            root.applyCss();
            item(root, "New File…").fire();
            assertEquals("src", newFiles.get(newFiles.size() - 1), "子文件行新建到其父目录");

            Event.fireEvent(row(tree, "README.md"), contextMenu());
            root.applyCss();
            item(root, "New Folder…").fire();
            assertEquals("", newFolders.get(newFolders.size() - 1), "顶层文件行新建到工作区根");

            Event.fireEvent(tree, contextMenu());
            root.applyCss();
            item(root, "New File…").fire();
            Event.fireEvent(tree, contextMenu());
            root.applyCss();
            item(root, "New Folder…").fire();
            assertEquals("", newFiles.get(newFiles.size() - 1), "空白处新建文件到工作区根");
            assertEquals("", newFolders.get(newFolders.size() - 1), "空白处新建文件夹到工作区根");
        });
    }

    /** 右键 Rename 与 F2 都触发重命名回调，并交出条目路径。 */
    @Test
    void renameMenuAndF2InvokeCallback() throws Exception {
        fx(() -> {
            FFileTree tree = tree();
            tree.expanded("src", true);
            List<String> renames = new ArrayList<>();
            tree.setOnRename(renames::add);

            Event.fireEvent(row(tree, "README.md"), contextMenu());
            Node root = tree.getScene().getRoot();
            root.applyCss();
            item(root, "Rename…").fire();
            assertEquals(List.of("README.md"), renames, "右键 Rename 应把条目路径交给回调");

            Event.fireEvent(row(tree, "A.java"),
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.F2, false, false, false, false));
            assertEquals(List.of("README.md", "src/A.java"), renames, "F2 应触发重命名回调");
        });
    }

    /** 右键 Delete… 与 Delete 键都触发删除回调，并交出条目路径（文件与文件夹一致）。 */
    @Test
    void deleteMenuAndKeyInvokeCallback() throws Exception {
        fx(() -> {
            FFileTree tree = tree();
            tree.expanded("src", true);
            List<String> deletes = new ArrayList<>();
            tree.setOnDelete(deletes::add);

            Event.fireEvent(row(tree, "README.md"), contextMenu());
            Node root = tree.getScene().getRoot();
            root.applyCss();
            PopoverItem delete = item(root, "Delete…");
            assertEquals("Delete", ((Label) delete.lookup(".f-popover-item-shortcut")).getText());
            delete.fire();
            assertEquals(List.of("README.md"), deletes, "右键 Delete… 应把条目路径交给回调");

            Event.fireEvent(row(tree, "src"),
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DELETE, false, false, false, false));
            assertEquals(List.of("README.md", "src"), deletes, "Delete 键应触发文件夹删除回调");

            Event.fireEvent(row(tree, "A.java"),
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.DELETE, false, false, false, false));
            assertEquals(List.of("README.md", "src", "src/A.java"), deletes,
                "Delete 键应触发文件删除回调");
        });
    }

    /** 复制会把磁盘绝对路径写入系统剪贴板；应用内粘贴仍使用相对路径与剪切标记。 */
    @Test
    void copyPublishesToSystemClipboardAndPasteKeepsRelativeSources() throws Exception {
        fx(() -> {
            Path readme = externalFile("README.md");
            FFileTree tree = tree();
            tree.setPathResolver(path -> tempDir.resolve(path).normalize());
            List<FFileTree.PasteRequest> pastes = new ArrayList<>();
            tree.setOnPaste(pastes::add);

            Event.fireEvent(row(tree, "README.md"), contextMenu());
            Node root = tree.getScene().getRoot();
            root.applyCss();
            item(root, "Copy").fire();

            List<Path> files = ClipboardFiles.read();
            assertEquals(List.of(readme), files, "复制应把文件写入系统剪贴板");
            assertFalse(ClipboardFiles.read().isEmpty(), "系统剪贴板应含文件");

            Event.fireEvent(row(tree, "src"), contextMenu());
            root.applyCss();
            item(root, "Paste").fire();

            assertEquals(1, pastes.size());
            assertEquals(List.of("README.md"), pastes.get(0).sources(), "应用内粘贴沿用相对路径");
            assertEquals("src", pastes.get(0).targetDir());
            assertFalse(pastes.get(0).cut());
        });
    }

    /** 系统剪贴板被外部覆盖后，应用内剪切状态作废，并把外部文件按绝对路径复制进来。 */
    @Test
    void externalClipboardChangeInvalidatesCutAndPastesExternally() throws Exception {
        fx(() -> {
            externalFile("src/A.java");
            FFileTree tree = tree();
            tree.setPathResolver(path -> tempDir.resolve(path).normalize());
            tree.expanded("src", true);
            List<FFileTree.PasteRequest> pastes = new ArrayList<>();
            tree.setOnPaste(pastes::add);
            PseudoClass cut = PseudoClass.getPseudoClass("cut");

            Event.fireEvent(row(tree, "A.java"), shortcut(KeyCode.X));
            assertTrue(row(tree, "A.java").getPseudoClassStates().contains(cut), "剪切行应置 :cut");
            assertEquals(1, ClipboardFiles.read().size(), "剪切也应写入系统剪贴板");

            // 外部程序（如资源管理器）覆盖了系统剪贴板：应用内剪切状态随之作废。
            Path outside = externalFile("outside.txt");
            ClipboardContent content = new ClipboardContent();
            content.putFiles(List.of(outside.toFile()));
            Clipboard.getSystemClipboard().setContent(content);

            Event.fireEvent(row(tree, "src"), contextMenu());
            Node root = tree.getScene().getRoot();
            root.applyCss();
            item(root, "Paste").fire();

            assertEquals(1, pastes.size());
            assertEquals(List.of(outside.toString()), pastes.get(0).sources(), "外部文件按绝对路径粘贴");
            assertEquals("src", pastes.get(0).targetDir());
            assertFalse(pastes.get(0).cut(), "外部来源一律按复制处理");
            assertTrue(tree.clipboardPaths().isEmpty(), "外部覆盖后应用内剪贴板应清空");
            assertFalse(row(tree, "A.java").getPseudoClassStates().contains(cut), "剪切压暗应取消");
        });
    }

    /** 剪贴板同步清空：copy 后再 clearClipboard 时系统剪贴板也被清空。 */
    @Test
    void clearClipboardAlsoClearsSystemClipboardWhenSynced() throws Exception {
        fx(() -> {
            externalFile("README.md");
            FFileTree tree = tree();
            tree.setPathResolver(path -> tempDir.resolve(path).normalize());
            Event.fireEvent(row(tree, "README.md"), shortcut(KeyCode.C));
            assertFalse(ClipboardFiles.read().isEmpty(), "复制后系统剪贴板应有文件");

            tree.clearClipboard();

            assertTrue(tree.clipboardPaths().isEmpty());
            assertTrue(ClipboardFiles.read().isEmpty(), "同步过的系统剪贴板应一并清空");
        });
    }

    /** 资源管理器快捷键复制的文件（原生 CF_HDROP）：焦点在树上时 Ctrl+V 也能按绝对路径粘贴到工作区根。 */
    @Test
    void ctrlVPastesExternalClipboardFilesWhenTreeFocused() throws Exception {
        fx(() -> {
            Path external = externalFile("from-desktop.txt");
            FFileTree tree = tree();
            List<FFileTree.PasteRequest> pastes = new ArrayList<>();
            tree.setOnPaste(pastes::add);
            assertTrue(ClipboardFiles.write(List.of(external)), "应能把文件写入系统剪贴板");

            // 模拟从桌面切回应用后焦点落在树容器而不是某一行。
            Event.fireEvent(tree, shortcut(KeyCode.V));

            assertEquals(1, pastes.size(), "Ctrl+V 应触发粘贴");
            assertEquals(List.of(external.toString()), pastes.get(0).sources(), "外部文件按绝对路径粘贴");
            assertEquals("", pastes.get(0).targetDir(), "无选中行时粘贴到工作区根");
            assertFalse(pastes.get(0).cut(), "外部来源按复制处理");
        });
    }

    /** 单击空白与 Esc 都能清空文件树选中态，且选中伪类同步消失。 */
    @Test
    void blankClickAndEscapeClearSelection() throws Exception {
        fx(() -> {
            FFileTree tree = tree();
            PseudoClass selected = PseudoClass.getPseudoClass("selected");
            tree.select("README.md");
            assertEquals("README.md", tree.selectedPath());
            assertTrue(row(tree, "README.md").getPseudoClassStates().contains(selected), "选中行应有 :selected");

            Event.fireEvent(tree, click(1));
            assertEquals("", tree.selectedPath(), "单击空白应清空选中");
            assertFalse(row(tree, "README.md").getPseudoClassStates().contains(selected),
                "清空后选中伪类应消失");

            tree.select("README.md");
            Event.fireEvent(row(tree, "README.md"),
                new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE, false, false, false, false));
            assertEquals("", tree.selectedPath(), "Esc 应清空选中");
        });
    }

/** 在临时目录里写一个外部文件（自动建父目录），返回规范化绝对路径。 */
    private Path externalFile(String name) {
        try {
            Path path = tempDir.resolve(name);
            Files.createDirectories(path.getParent());
            return Files.writeString(path, "external").toAbsolutePath().normalize();
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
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

    /** 菜单里是否存在指定标题的动作行。 */
    private static boolean hasItem(Node root, String title) {
        for (Node node : root.lookupAll(".f-popover-item")) {
            if (node instanceof PopoverItem item
                && item.lookup(".f-popover-item-title") instanceof Label label
                && title.equals(label.getText())) {
                return true;
            }
        }
        return false;
    }

    /** 当前浮层里的动作行数量。 */
    private static int itemCount(Node root) {
        int count = 0;
        for (Node node : root.lookupAll(".f-popover-item")) {
            if (node instanceof PopoverItem) {
                count++;
            }
        }
        return count;
    }

    /** Ctrl + 指定按键的按下事件。 */
    private static KeyEvent shortcut(KeyCode code) {
        return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code, false, true, false, false);
    }

    /** 右键菜单事件。 */
    private static ContextMenuEvent contextMenu() {
        return new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
            0, 0, 20, 20, false, null);
    }

    /** 建一个已完成布局的两层树。 */
    private static FFileTree tree() {
        FFileTree tree = new FFileTree();
        tree.setWorkspace(List.of("src/A.java", "src/B.java", "README.md"),
            List.of(FFileTree.Mark.NONE, FFileTree.Mark.NONE, FFileTree.Mark.NONE),
            List.of("src"), null, null);
        StackPane root = new StackPane(tree);
        new Scene(root, 400, 320);
        root.applyCss();
        root.layout();
        return tree;
    }

    /** 按名称找可见行。 */
    private static Node row(FFileTree tree, String name) {
        for (Node node : tree.lookupAll(".f-tree-row")) {
            if (node.lookup(".f-tree-name") instanceof Label label && name.equals(label.getText())) {
                return node;
            }
        }
        throw new AssertionError("row not found: " + name);
    }

    /** 主键单击事件。 */
    private static MouseEvent click(int count) {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0, MouseButton.PRIMARY, count,
            false, false, false, false, false, false, false, false, false, true, null);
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
