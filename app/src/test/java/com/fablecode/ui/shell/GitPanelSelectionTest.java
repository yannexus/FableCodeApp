package com.fablecode.ui.shell;

import com.fablecode.ui.shell.WorkbenchModel.GitChange;
import com.fablecode.ui.shell.WorkbenchModel.GitSnapshot;
import com.fablecode.ui.shell.WorkbenchModel.GitState;
import java.util.List;
import java.util.Set;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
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
import static org.junit.jupiter.api.Assertions.assertNull;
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

    /** 未暂存 / 未跟踪文件右键给 Stage，不给 Unstage；点击只把对应文件交给暂存回调。 */
    @Test
    void contextMenuStagesUnstagedAndUntrackedFiles() throws Exception {
        fx(() -> {
            GitPanelView view = mountedWithStaging();
            StackPane root = (StackPane) view.getParent();
            AtomicReference<List<String>> staged = new AtomicReference<>();
            view.setOnStage(staged::set);

            rightClick(root, row(view, "b.txt"));
            List<String> unstagedMenu = menuLabels(root);
            assertTrue(unstagedMenu.stream().anyMatch(text -> text.equals("Stage")),
                "unstaged file should offer Stage: " + unstagedMenu);
            assertFalse(unstagedMenu.stream().anyMatch(text -> text.startsWith("Unstage")),
                "unstaged file must not offer Unstage: " + unstagedMenu);
            Node stageItem = menuItem(root, "Stage");
            stageItem.fireEvent(new javafx.event.ActionEvent(stageItem, stageItem));
            assertEquals(List.of("b.txt"), staged.get());

            rightClick(root, row(view, "u.txt"));
            List<String> untrackedMenu = menuLabels(root);
            assertTrue(untrackedMenu.stream().anyMatch(text -> text.equals("Stage")),
                "untracked file should offer Stage: " + untrackedMenu);
            assertTrue(untrackedMenu.stream().anyMatch(text -> text.startsWith("Delete")),
                "untracked file should still offer Delete: " + untrackedMenu);
            Node untrackedStage = menuItem(root, "Stage");
            untrackedStage.fireEvent(new javafx.event.ActionEvent(untrackedStage, untrackedStage));
            assertEquals(List.of("u.txt"), staged.get());
        });
    }

    /** 已暂存文件右键给 Unstage，不给 Stage。 */
    @Test
    void contextMenuUnstagesStagedFile() throws Exception {
        fx(() -> {
            GitPanelView view = mountedWithStaging();
            StackPane root = (StackPane) view.getParent();
            AtomicReference<List<String>> unstaged = new AtomicReference<>();
            view.setOnUnstage(unstaged::set);

            rightClick(root, row(view, "a.txt"));
            List<String> labels = menuLabels(root);
            assertTrue(labels.stream().anyMatch(text -> text.equals("Unstage")),
                "staged file should offer Unstage: " + labels);
            assertFalse(labels.stream().anyMatch(text -> text.equals("Stage")),
                "staged file must not offer Stage: " + labels);
            Node item = menuItem(root, "Unstage");
            item.fireEvent(new javafx.event.ActionEvent(item, item));
            assertEquals(List.of("a.txt"), unstaged.get());
        });
    }

    /** 未解决冲突文件不能直接 Stage / Unstage，仍走 Accept Yours / Theirs。 */
    @Test
    void contextMenuNeverStagesOrUnstagesConflictFiles() throws Exception {
        fx(() -> {
            GitPanelView view = mountedWithStaging();
            StackPane root = (StackPane) view.getParent();

            rightClick(root, row(view, "c.txt"));
            List<String> labels = menuLabels(root);
            assertFalse(labels.stream().anyMatch(text -> text.startsWith("Stage")),
                "conflict file must not offer Stage: " + labels);
            assertFalse(labels.stream().anyMatch(text -> text.startsWith("Unstage")),
                "conflict file must not offer Unstage: " + labels);
            assertTrue(labels.stream().anyMatch(text -> text.startsWith("Accept Yours")),
                "conflict file should still offer Accept Yours: " + labels);
            assertTrue(labels.stream().anyMatch(text -> text.startsWith("Accept Theirs")),
                "conflict file should still offer Accept Theirs: " + labels);
        });
    }

    /** 分组标题的批量动作：只收集本组非冲突路径，并调用对应回调。 */
    @Test
    void groupHeaderActionsStageAndUnstageGroupPathsExcludingConflicts() throws Exception {
        fx(() -> {
            GitPanelView view = mountedWithStaging();
            StackPane root = (StackPane) view.getParent();
            AtomicReference<List<String>> staged = new AtomicReference<>();
            AtomicReference<List<String>> unstaged = new AtomicReference<>();
            view.setOnStage(staged::set);
            view.setOnUnstage(unstaged::set);

            Node unstagedGroupAction = groupAction(root, "Unstage all");
            unstagedGroupAction.fireEvent(new javafx.event.ActionEvent(unstagedGroupAction, unstagedGroupAction));
            assertEquals(List.of("a.txt"), unstaged.get(),
                "staged group action must unstage staged non-conflict paths only");

            List<Node> stageActions = groupActions(root, "Stage all");
            assertEquals(2, stageActions.size(), "unstaged and untracked groups each get Stage all");
            stageActions.get(0).fireEvent(new javafx.event.ActionEvent(stageActions.get(0), stageActions.get(0)));
            assertEquals(List.of("b.txt"), staged.get(),
                "unstaged group action must skip conflict files");
            stageActions.get(1).fireEvent(new javafx.event.ActionEvent(stageActions.get(1), stageActions.get(1)));
            assertEquals(List.of("u.txt"), staged.get(),
                "untracked group action must stage untracked files");
        });
    }

    /** 提交区更多菜单：Amend / Undo 入口可触发回调，且文本域支持多行提交信息。 */
    @Test
    void commitAreaOffersAmendUndoAndMultilineMessage() throws Exception {
        fx(() -> {
            GitPanelView view = mounted();
            StackPane root = (StackPane) view.getParent();
            AtomicBoolean amend = new AtomicBoolean();
            AtomicBoolean undo = new AtomicBoolean();
            view.setOnRequestAmend(() -> amend.set(true));
            view.setOnRequestUndoCommit(() -> undo.set(true));

            view.commitMoreButton().fire();
            root.applyCss();
            root.layout();
            List<String> menu = menuLabels(root);
            assertTrue(menu.stream().anyMatch(text -> text.startsWith("Amend last commit")),
                "commit menu should offer Amend: " + menu);
            assertTrue(menu.stream().anyMatch(text -> text.startsWith("Undo last commit")),
                "commit menu should offer Undo: " + menu);
            Node amendItem = menuItem(root, "Amend last commit");
            amendItem.fireEvent(new javafx.event.ActionEvent(amendItem, amendItem));
            assertTrue(amend.get(), "Amend menu item should invoke callback");

            view.commitMoreButton().fire();
            root.applyCss();
            root.layout();
            Node undoItem = menuItem(root, "Undo last commit");
            undoItem.fireEvent(new javafx.event.ActionEvent(undoItem, undoItem));
            assertTrue(undo.get(), "Undo menu item should invoke callback");

            AtomicReference<String> submitted = new AtomicReference<>();
            view.setOnCommit(submitted::set);
            view.commitInput().setText("Subject line\n\nBody line");
            Node commitButton = root.lookup(".fx-git-commit-actions .f-button");
            assertNotNull(commitButton, "commit button should exist");
            assertNull(root.lookup(".fx-git-commit-hint"),
                "commit actions row should not keep a permanent hint label");
            commitButton.fireEvent(new javafx.event.ActionEvent(commitButton, commitButton));
            assertEquals("Subject line\n\nBody line", submitted.get(),
                "multiline message must reach the commit callback intact");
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

    /** 造一个带暂存区与冲突文件的面板：a 已暂存，b 未暂存，c 冲突（同时出现在两组），u 未跟踪。 */
    private static GitPanelView mountedWithStaging() {
        GitPanelView view = new GitPanelView();
        StackPane root = new StackPane(view);
        Scene scene = new Scene(root, 320, 640);
        Stage stage = new Stage();
        stage.setScene(scene);
        stage.show();
        view.setSnapshot(new GitSnapshot("main", 0, 0,
            List.of(new GitChange("a.txt", "M"), new GitChange("c.txt", "U")),
            List.of(new GitChange("b.txt", "M"), new GitChange("c.txt", "U")),
            List.of(new GitChange("u.txt", "U")),
            GitState.CHANGES, true, List.of("c.txt")));
        root.applyCss();
        root.layout();
        return view;
    }

    /** 按文案取分组标题里的批量动作按钮。 */
    private static Node groupAction(StackPane root, String text) {
        List<Node> found = groupActions(root, text);
        assertEquals(1, found.size(), "expected exactly one group action: " + text);
        return found.get(0);
    }

    /** 按文案取所有分组标题里的批量动作按钮。 */
    private static List<Node> groupActions(StackPane root, String text) {
        List<Node> found = new java.util.ArrayList<>();
        for (Node node : root.lookupAll(".fx-git-group-action")) {
            if (node instanceof javafx.scene.control.Labeled labeled && text.equals(labeled.getText())) {
                found.add(node);
            }
        }
        assertTrue(!found.isEmpty(), "group action not found: " + text);
        return found;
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