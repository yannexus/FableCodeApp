package com.fablecode.ui.components;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import com.fableui.ui.components.PopoverItem;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文件树鼠标行为：单击文件即打开、单击目录即展开，不再依赖双击。
 */
class FFileTreeInteractionTest {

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
            PopoverItem runInternal = item(root, "Run in Console");
            item(root, "Copy file name");
            item(root, "Copy absolute path");
            runExternal.fire();
            runInternal.fire();
            assertEquals(List.of("run.ps1"), ran, "Run Externally 应把脚本路径交给外部运行回调");
            assertEquals(List.of("run.ps1"), ranInternal, "Run in Console 应把脚本路径交给内部运行回调");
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
