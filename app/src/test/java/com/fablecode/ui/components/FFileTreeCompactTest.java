package com.fablecode.ui.components;

import com.fableui.ui.components.PopoverItem;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文件树紧凑目录链：连续单子目录合并一行，第一层保持独立，展开 / 收起和刷新拆分。
 */
class FFileTreeCompactTest {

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

    /** 带场景布局的树，便于按标签文本查找行。 */
    private static FFileTree treeWithScene() {
        FFileTree tree = new FFileTree();
        StackPane root = new StackPane(tree);
        new Scene(root, 460, 360);
        root.applyCss();
        root.layout();
        return tree;
    }

    /** 第一层目录独立；其下连续单子目录合并为一行，悬停提示完整相对路径。 */
    @Test
    void mergesUnaryChainUnderFirstLevel() throws Exception {
        fx(() -> {
            FFileTree tree = treeWithScene();
            tree.setWorkspace(
                List.of("app/src/main/java/com/fablecode/App.java"),
                List.of(FFileTree.Mark.NONE),
                List.of("app", "app/src", "app/src/main", "app/src/main/java",
                    "app/src/main/java/com"),
                null, null);

            assertEquals(1, tree.visibleRowCount(), "未展开时只有第一层 app");
            tree.expanded("app", true);
            assertEquals(2, tree.visibleRowCount(),
                "app 保持独立，其下 src/main/java/com/fablecode 合并成一行");

            Label chain = label(tree, "src/main/java/com/fablecode");
            assertNotNull(chain, "单链应合并成一行");
            assertEquals("app/src/main/java/com/fablecode", chain.getTooltip().getText(),
                "悬停提示应显示完整相对路径");
            assertNull(label(tree, "main"), "被合并的中间目录不应单独占行");
            assertNull(label(tree, "App.java"), "合并行折叠时不应显示子文件");

            Event.fireEvent(rowOf(chain), click());
            assertEquals(3, tree.visibleRowCount(), "展开合并行后显示末端目录的子文件");
            assertNotNull(label(tree, "App.java"));
            assertTrue(tree.expandedPaths().containsAll(List.of(
                "app/src", "app/src/main", "app/src/main/java",
                "app/src/main/java/com", "app/src/main/java/com/fablecode")),
                "展开合并行应把整条链上的真实目录都标记为展开");

            Event.fireEvent(rowOf(chain(tree, "src/main/java/com/fablecode")), click());
            assertEquals(2, tree.visibleRowCount(), "再次单击合并行应收起整条链");
            assertNull(label(tree, "App.java"));
        });
    }

    /** 目录出现分支时自动拆开，恢复单子目录后重新合并，并保留末端目录展开态。 */
    @Test
    void splitsAndRejoinsChainWhenChildrenChange() throws Exception {
        fx(() -> {
            FFileTree tree = treeWithScene();
            tree.setWorkspace(
                List.of("app/src/main/A.java", "app/src/main/B.java"),
                null,
                List.of("app", "app/src", "app/src/main"),
                null, null);
            tree.expanded("app", true);
            assertNotNull(label(tree, "src/main"), "src 与 main 连续单子目录应合并");
            Event.fireEvent(rowOf(chain(tree, "src/main")), click());
            assertEquals(4, tree.visibleRowCount(), "app + 合并链 + 两个文件");

            tree.setChildren("app/src", List.of(
                new FFileTree.DirEntry("main", true),
                new FFileTree.DirEntry("test", true)));
            assertNull(label(tree, "src/main"), "src 出现多个子目录后应拆开");
            assertNotNull(label(tree, "src"), "拆分后 src 单独一行");
            assertNotNull(label(tree, "main"), "main 作为独立目录行显示");
            assertNotNull(label(tree, "test"), "新子目录应显示");
            assertEquals(6, tree.visibleRowCount(), "app + src + main + A + B + test");

            tree.setChildren("app/src", List.of(new FFileTree.DirEntry("main", true)));
            Label merged = label(tree, "src/main");
            assertNotNull(merged, "恢复只含 main 后应重新合并");
            assertEquals("app/src/main", merged.getTooltip().getText(),
                "工具提示指向链尾真实目录");
            assertNull(label(tree, "src"), "合并后不再单独显示 src 行");
            assertEquals(4, tree.visibleRowCount(), "重新合并并保留 main 的展开态");
            assertNotNull(label(tree, "A.java"));
            assertFalse(tree.allCollapsed(), "展开态仍保留，不应视为全折叠");
        });
    }

    /** 右键菜单的 Rename / Delete 作用于合并链最后一个真实目录。 */
    @Test
    void contextActionsTargetLeafDirectory() throws Exception {
        fx(() -> {
            FFileTree tree = treeWithScene();
            tree.setWorkspace(
                List.of("app/src/main/java/App.java"),
                null,
                List.of("app", "app/src", "app/src/main", "app/src/main/java"),
                null, null);
            tree.expanded("app", true);
            List<String> renames = new ArrayList<>();
            List<String> deletes = new ArrayList<>();
            tree.setOnRename(renames::add);
            tree.setOnDelete(deletes::add);

            Node row = rowOf(chain(tree, "src/main/java"));
            Event.fireEvent(row, contextMenu());
            Node root = tree.getScene().getRoot();
            root.applyCss();
            popoverItem(root, "Rename…").fire();
            assertEquals(List.of("app/src/main/java"), renames,
                "合并链右键重命名应指向链尾目录");

            Event.fireEvent(row, contextMenu());
            root.applyCss();
            popoverItem(root, "Delete…").fire();
            assertEquals(List.of("app/src/main/java"), deletes,
                "合并链右键删除应指向链尾目录");

            Event.fireEvent(row, new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                KeyCode.F2, false, false, false, false));
            assertEquals(List.of("app/src/main/java", "app/src/main/java"), renames,
                "F2 同样应指向链尾真实目录");
        });
    }

    /** 懒加载补出单子目录后链自动合并，并沿用户已展开状态继续加载下一层。 */
    @Test
    void lazyChainMergesAndStaysExpandedAfterLoad() throws Exception {
        FFileTree tree = treeWithScene();
        fx(() -> tree.setDirectoryLoader(path -> switch (path) {
            case "app" -> List.of(new FFileTree.DirEntry("src", true));
            case "app/src" -> List.of(new FFileTree.DirEntry("main", true));
            case "app/src/main" -> List.of(new FFileTree.DirEntry("App.java", false));
            default -> List.of();
        }, Runnable::run));
        fx(() -> tree.setWorkspace(List.of(), null, List.of("app"),
            List.of("app"), null, true));
        fxAwait(() -> tree.visibleRowCount() == 2, "app + src");
        fx(() -> {
            assertEquals("src", label(tree, "src").getText(),
                "懒加载未知子项时不提前合并");
            tree.expanded("app/src", true);
        });
        fxAwait(() -> tree.visibleRowCount() == 3, "app + src/main + App.java");
        fx(() -> {
            Label merged = label(tree, "src/main");
            assertNotNull(merged, "加载出 main 后 src/main 应自动合并");
            assertEquals("app/src/main", merged.getTooltip().getText());
            assertNotNull(label(tree, "App.java"), "展开状态应沿链继续生效");
        });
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

    /** 在 JavaFX 线程轮询条件。 */
    private static void fxAwait(java.util.function.BooleanSupplier condition, String message)
        throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            FutureTask<Boolean> task = new FutureTask<>(condition::getAsBoolean);
            Platform.runLater(task);
            if (task.get(15, TimeUnit.SECONDS)) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError(message);
    }

    /** 按标签文本查找名称 Label。 */
    private static Label label(Node root, String text) {
        for (Node node : root.lookupAll(".f-tree-name")) {
            if (node instanceof Label label && text.equals(label.getText())) {
                return label;
            }
        }
        return null;
    }

    /** 取名称 Label（要求存在）。 */
    private static Label chain(Node root, String text) {
        Label label = label(root, text);
        assertNotNull(label, "tree label not found: " + text);
        return label;
    }

    /** 从名称 Label 向上找到行 HBox。 */
    private static Node rowOf(Node label) {
        for (Node node = label; node != null; node = node.getParent()) {
            if (node.getStyleClass().contains("f-tree-row")) {
                return node;
            }
        }
        throw new AssertionError("row not found");
    }

    /** 按菜单标题查找动作行。 */
    private static PopoverItem popoverItem(Node root, String title) {
        for (Node node : root.lookupAll(".f-popover-item")) {
            if (node instanceof PopoverItem item
                && item.lookup(".f-popover-item-title") instanceof Label label
                && title.equals(label.getText())) {
                return item;
            }
        }
        throw new AssertionError("menu item not found: " + title);
    }

    /** 主键单击事件。 */
    private static MouseEvent click() {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
            MouseButton.PRIMARY, 1, false, false, false, false, false, false,
            false, false, false, true, null);
    }

    /** 右键菜单事件。 */
    private static ContextMenuEvent contextMenu() {
        return new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
            0, 0, 20, 20, false, null);
    }
}