package com.fablecode.ui.shell;

import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 会话列表 Ctrl 多选：高亮、批量归档与批量删除菜单。 */
class SessionMultiSelectTest {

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

    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    private static List<Session> sessions() {
        return List.of(
            new Session("s1", "One", "OpenCode", "Now", SessionState.IDLE),
            new Session("s2", "Two", "OpenCode", "Now", SessionState.IDLE),
            new Session("s3", "Three", "OpenCode", "Now", SessionState.IDLE));
    }

    /** Ctrl 单击切换多选；批量删除与批量归档一次拿到所有选中会话。 */
    @Test
    void ctrlClickSelectsMultipleAndBatchActionsFire() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = new StackPane(view);
            new Scene(root, 320, 480);
            view.setSessions(sessions());
            root.applyCss();
            root.layout();

            Node first = row(view, "s1");
            Node second = row(view, "s2");
            AtomicReference<Session> singleSelected = new AtomicReference<>();
            view.setOnSelect(singleSelected::set);

            first.fireEvent(ctrlClick());
            second.fireEvent(ctrlClick());
            root.applyCss();
            root.layout();

            assertTrue(first.getStyleClass().contains("fx-session-row-selected"),
                "Ctrl 点击的行应高亮");
            assertTrue(second.getStyleClass().contains("fx-session-row-selected"));
            assertFalse(row(view, "s3").getStyleClass().contains("fx-session-row-selected"));
            assertEquals(null, singleSelected.get(), "Ctrl 多选不应触发单选打开预览");

            AtomicReference<List<Session>> archived = new AtomicReference<>();
            AtomicBoolean archiveFlag = new AtomicBoolean();
            view.setOnArchivedChangedMany((sessions, value) -> {
                archived.set(sessions);
                archiveFlag.set(value);
            });
            second.fireEvent(contextMenu());
            root.applyCss();
            fireItem(root, "Archive");
            assertEquals(List.of("s1", "s2"),
                archived.get().stream().map(Session::id).toList());
            assertTrue(archiveFlag.get());
            assertFalse(first.getStyleClass().contains("fx-session-row-selected"),
                "批量动作后应清空多选");

            first.fireEvent(ctrlClick());
            second.fireEvent(ctrlClick());
            AtomicReference<List<Session>> deleted = new AtomicReference<>();
            view.setOnDeleteMany(targets -> {
                deleted.set(targets);
                return true;
            });
            second.fireEvent(contextMenu());
            root.applyCss();
            fireItem(root, "Delete");
            assertEquals(List.of("s1", "s2"),
                deleted.get().stream().map(Session::id).toList());
            assertFalse(first.getStyleClass().contains("fx-session-row-selected"),
                "已同步确认的批量删除应清空多选");

            // 普通单击清空多选并恢复单击选择。
            first.fireEvent(ctrlClick());
            first.fireEvent(click(false));
            assertEquals("s1", singleSelected.get().id());
            assertFalse(first.getStyleClass().contains("fx-session-row-selected"));
        });
    }

    /** 批量删除进入异步确认（返回 false）时保留多选高亮；取消后仍选中，确认执行后调用方清空。 */
    @Test
    void asyncDeleteKeepsSelectionUntilCallerClears() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = new StackPane(view);
            new Scene(root, 320, 480);
            view.setSessions(sessions());
            root.applyCss();
            root.layout();

            Node first = row(view, "s1");
            Node second = row(view, "s2");
            first.fireEvent(ctrlClick());
            second.fireEvent(ctrlClick());

            AtomicBoolean requested = new AtomicBoolean();
            view.setOnDeleteMany(targets -> {
                requested.set(true);
                return false;
            });
            second.fireEvent(contextMenu());
            root.applyCss();
            fireItem(root, "Delete");
            assertTrue(requested.get());
            assertTrue(first.getStyleClass().contains("fx-session-row-selected"),
                "异步确认未完成前不能清空多选");
            assertTrue(second.getStyleClass().contains("fx-session-row-selected"),
                "取消确认后多选高亮应保留");

            view.clearMultiSelection();
            assertFalse(first.getStyleClass().contains("fx-session-row-selected"));
            assertFalse(second.getStyleClass().contains("fx-session-row-selected"));
        });
    }

    /** Shift 单击连续选择：可从普通列表跨到归档分段，反向也能收窄。 */
    @Test
    void shiftClickSelectsRangeAcrossSections() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = new StackPane(view);
            new Scene(root, 320, 480);
            view.setSessions(sessions());
            view.setArchivedSessions(List.of(
                new Session("old", "Old", "OpenCode", "Now", SessionState.IDLE)));
            root.applyCss();
            root.layout();

            Node first = row(view, "s1");
            Node second = row(view, "s2");
            Node third = row(view, "s3");
            Node archived = row(view, "old");

            first.fireEvent(click(false));
            archived.fireEvent(shiftClick());
            root.applyCss();
            root.layout();

            assertTrue(first.getStyleClass().contains("fx-session-row-selected"));
            assertTrue(second.getStyleClass().contains("fx-session-row-selected"),
                "中间行应被区间选中");
            assertTrue(third.getStyleClass().contains("fx-session-row-selected"));
            assertTrue(archived.getStyleClass().contains("fx-session-row-selected"),
                "区间应跨越归档分段");

            second.fireEvent(shiftClick());
            assertTrue(first.getStyleClass().contains("fx-session-row-selected"));
            assertTrue(second.getStyleClass().contains("fx-session-row-selected"));
            assertFalse(third.getStyleClass().contains("fx-session-row-selected"),
                "反向 Shift 单击应收窄区间");
            assertFalse(archived.getStyleClass().contains("fx-session-row-selected"));
        });
    }

    private static MouseEvent click(boolean control) {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
            MouseButton.PRIMARY, 1, false, control, false, false,
            true, false, false, false, false, true, null);
    }

    private static MouseEvent ctrlClick() {
        return click(true);
    }

    private static MouseEvent shiftClick() {
        return new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
            MouseButton.PRIMARY, 1, true, false, false, false,
            true, false, false, false, false, true, null);
    }

    private static ContextMenuEvent contextMenu() {
        return new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
            0, 0, 20, 20, false, null);
    }

    private static Node row(SessionsPanelView view, String id) {
        for (Node node : view.lookupAll(".fx-session-row")) {
            if (id.equals(node.getUserData())) {
                return node;
            }
        }
        throw new AssertionError("row not found: " + id);
    }

    private static void fireItem(Node root, String title) {
        for (Node node : root.lookupAll(".f-popover-item")) {
            if (node instanceof com.fableui.ui.components.PopoverItem item
                && item.lookup(".f-popover-item-title") instanceof javafx.scene.control.Label label
                && label.getText() != null && label.getText().contains(title)) {
                item.fire();
                return;
            }
        }
        throw new AssertionError("menu item not found: " + title);
    }
}
