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
