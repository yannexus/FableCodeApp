package com.fablecode.ui.shell;

import com.fablecode.ui.shell.WorkbenchModel.GitChange;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fablecode.ui.shell.WorkbenchModel.GitState;
import java.util.List;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Git 面板文件行：多选（Ctrl 加减 / Shift 范围）与右键菜单动作。
 */
class GitPanelSelectionTest {

    /** 初始化 JavaFX，不显示真实窗口。 */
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

    /** 普通单击换单选；Ctrl 点击加减；Shift 点击连选。 */
    @Test
    void clickControlAndShiftBuildSelection() throws Exception {
        fx(() -> {
            GitPanelView view = mounted();
            Node a = row(view, "a.txt");
            Node b = row(view, "b.txt");
            Node c = row(view, "c.txt");

            Event.fireEvent(a, click(1, false, false));
            assertEquals(List.of("a.txt"), view.selection());

            // Ctrl 点击追加，再点一次移除。
            Event.fireEvent(b, click(1, true, false));
            assertEquals(List.of("a.txt", "b.txt"), view.selection());
            Event.fireEvent(b, click(1, true, false));
            assertEquals(List.of("a.txt"), view.selection());

            // Shift 从「最近一次点击」（b，虽然刚被移除）连选到 c。
            Event.fireEvent(c, click(1, false, true));
            assertEquals(List.of("b.txt", "c.txt"), view.selection());

            // 不带修饰键的单击回到单选。
            Event.fireEvent(b, click(1, false, false));
            assertEquals(List.of("b.txt"), view.selection());
        });
    }

    /** 双击只打开 diff，不破坏已有多选。 */
    @Test
    void doubleClickOpensDiffWithoutCollapsingSelection() throws Exception {
        fx(() -> {
            GitPanelView view = mounted();
            AtomicReference<String> opened = new AtomicReference<>();
            view.setOnOpenDiff(opened::set);

            Event.fireEvent(row(view, "a.txt"), click(1, false, false));
            Event.fireEvent(row(view, "b.txt"), click(1, true, false));
            assertEquals(List.of("a.txt", "b.txt"), view.selection());

            Event.fireEvent(row(view, "b.txt"), click(2, false, false));
            assertEquals("b.txt", opened.get(), "double click should open the diff");
            assertEquals(List.of("a.txt", "b.txt"), view.selection(),
                "double click must not collapse the multi-selection");
        });
    }

    /** 右键已跟踪文件只给 Rollback；未跟踪文件只给 Delete file。 */
    @Test
    void contextMenuOffersRollbackForTrackedAndDeleteForUntracked() throws Exception {
        fx(() -> {
            GitPanelView view = mounted();
            StackPane root = (StackPane) view.getParent();

            // 已跟踪：Open diff / Open / Copy path / Rollback，没有 Delete。
            rightClick(root, row(view, "a.txt"));
            List<String> tracked = menuLabels(root);
            assertTrue(tracked.stream().anyMatch(text -> text.startsWith("Open diff")),
                "tracked file should offer Open diff: " + tracked);
            assertTrue(tracked.stream().anyMatch(text -> text.equals("Open")),
                "tracked file should still offer Open: " + tracked);
            assertTrue(tracked.stream().anyMatch(text -> text.startsWith("Rollback")),
                "tracked file should offer Rollback: " + tracked);
            assertFalse(tracked.stream().anyMatch(text -> text.startsWith("Delete")),
                "tracked file must not offer Delete: " + tracked);

            // 未跟踪：只有 Delete，没有 Rollback。
            rightClick(root, row(view, "u.txt"));
            List<String> untracked = menuLabels(root);
            assertTrue(untracked.stream().anyMatch(text -> text.startsWith("Delete")),
                "untracked file should offer Delete: " + untracked);
            assertFalse(untracked.stream().anyMatch(text -> text.startsWith("Rollback")),
                "untracked file must not offer Rollback: " + untracked);
        });
    }

    /** 多选混合时两个动作都出现，并带数量。 */
    @Test
    void contextMenuCountsMixedSelection() throws Exception {
        fx(() -> {
            GitPanelView view = mounted();
            StackPane root = (StackPane) view.getParent();

            Event.fireEvent(row(view, "a.txt"), click(1, false, false));
            Event.fireEvent(row(view, "b.txt"), click(1, true, false));
            Event.fireEvent(row(view, "u.txt"), click(1, true, false));

            rightClick(root, row(view, "u.txt"));
            List<String> labels = menuLabels(root);
            assertTrue(labels.stream().anyMatch(text -> text.contains("Rollback 2")),
                "two tracked files should be counted: " + labels);
            assertTrue(labels.stream().anyMatch(text -> text.startsWith("Delete")),
                "untracked file should offer Delete: " + labels);
        });
    }

    /** 右键菜单里的 Rollback 只把已跟踪文件交给回调。 */
    @Test
    void rollbackCallbackReceivesTrackedPathsOnly() throws Exception {
        fx(() -> {
            GitPanelView view = mounted();
            StackPane root = (StackPane) view.getParent();
            AtomicReference<List<String>> rolledBack = new AtomicReference<>();
            view.setOnRollback(rolledBack::set);

            Event.fireEvent(row(view, "a.txt"), click(1, false, false));
            Event.fireEvent(row(view, "u.txt"), click(1, true, false));
            rightClick(root, row(view, "a.txt"));

            Node item = menuItem(root, "Rollback");
            item.fireEvent(new javafx.event.ActionEvent(item, item));
            assertEquals(List.of("a.txt"), rolledBack.get(),
                "rollback must only receive tracked files");
        });
    }

    /** 造一个已布局的面板：两个已跟踪修改 + 一个未跟踪文件。 */
    private static GitPanelView mounted() {
        GitPanelView view = new GitPanelView();
        StackPane root = new StackPane(view);
        Scene scene = new Scene(root, 320, 480);
        Stage stage = new Stage();
        stage.setScene(scene);
        stage.show();
        view.setSnapshot(new GitSnapshot("main", 0, 0,
            List.of(),
            List.of(new GitChange("a.txt", "M"), new GitChange("b.txt", "M"),
                new GitChange("c.txt", "M")),
            List.of(new GitChange("u.txt", "U")),
            GitState.CHANGES));
        root.applyCss();
        root.layout();
        return view;
    }

    /** 按路径取文件行。 */
    private static Node row(GitPanelView view, String path) {
        for (Node node : view.lookupAll(".fx-git-file")) {
            if (path.equals(node.getUserData())) {
                return node;
            }
        }
        throw new IllegalStateException("row not found: " + path);
    }

    /** 右键一行。 */
    private static void rightClick(StackPane root, Node row) {
        row.fireEvent(new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
            0, 0, 0, 0, false, null));
        root.applyCss();
        root.layout();
    }

    /** 当前弹层里的菜单文案（只取有标题的项）。 */
    private static List<String> menuLabels(StackPane root) {
        List<String> labels = new java.util.ArrayList<>();
        for (Node item : root.lookupAll(".f-popover-item")) {
            Node title = item.lookup(".f-popover-item-title");
            if (title instanceof Label label && !label.getText().isBlank()) {
                labels.add(label.getText());
            }
        }
        return labels;
    }

    /** 取菜单里文案以 prefix 开头的那一项。 */
    private static Node menuItem(StackPane root, String prefix) {
        for (Node item : root.lookupAll(".f-popover-item")) {
            Node title = item.lookup(".f-popover-item-title");
            if (title instanceof Label label && label.getText().startsWith(prefix)) {
                return item;
            }
        }
        throw new IllegalStateException("menu item not found: " + prefix);
    }

    /** 造一次点击事件；control / shift 决定多选语义。 */
    private static MouseEvent click(int clicks, boolean control, boolean shift) {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, 10, 10, 10, 10, MouseButton.PRIMARY,
            clicks, shift, control, false, false, true, false, false, true, false, false, null);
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