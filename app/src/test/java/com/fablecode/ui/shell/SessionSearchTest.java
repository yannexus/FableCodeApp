package com.fablecode.ui.shell;

import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 会话列表悬浮搜索与键盘导航。 */
class SessionSearchTest {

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
            new Session("s1", "Fix build", "OpenCode", "Now", SessionState.IDLE),
            new Session("s2", "Review diff", "CodeBuddy", "Now", SessionState.RUNNING),
            new Session("s3", "Write docs", "OpenCode", "Now", SessionState.IDLE));
    }

    private static void layout(StackPane root) {
        root.applyCss();
        root.layout();
    }

    /** 宿主页面只提供列表本体，头部搜索按钮由 Workbench 挂进左栏；测试把按钮一起放进场景。 */
    private static StackPane mount(SessionsPanelView view) {
        StackPane root = new StackPane(view, view.searchTool());
        new Scene(root, 320, 480);
        return root;
    }

    private static List<String> rowIds(SessionsPanelView view) {
        List<String> ids = new ArrayList<>();
        for (Node node : view.lookupAll(".fx-session-row")) {
            ids.add(String.valueOf(node.getUserData()));
        }
        return ids;
    }

    /** 搜索浮层默认收起、不占布局；展开后不挤压列表，按标题 / Agent 过滤，清空后恢复。 */
    @Test
    void searchIsHiddenByDefaultFiltersAndResetsOnClose() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = mount(view);
            view.setSessions(sessions());
            layout(root);

            Node listScroll = view.lookup(".fx-session-list-scroll");
            double listHeightBefore = listScroll.getBoundsInParent().getHeight();
            assertFalse(view.isSearchOpen(), "搜索浮层默认收起");
            assertNull(root.lookup(".fx-session-search-panel"), "未展开时浮层不在场景中");
            assertEquals(List.of("s1", "s2", "s3"), rowIds(view));

            view.searchTool().fire();
            layout(root);
            assertTrue(view.isSearchOpen(), "点击头部搜索按钮展开浮层");
            Node panel = root.lookup(".fx-session-search-panel");
            assertNotNull(panel, "展开后搜索浮层挂到场景根");
            assertTrue(panel.getBoundsInParent().getHeight() < 100,
                "搜索浮层只占一行高度，不能铺满列表");
            assertEquals(listHeightBefore, listScroll.getBoundsInParent().getHeight(), 1.0,
                "搜索浮层不改变列表可用高度");

            view.searchField().setText("review");
            layout(root);
            assertEquals(List.of("s2"), rowIds(view), "按标题过滤");
            assertTrue(view.searchTool().getStyleClass().contains("filter-active"),
                "过滤生效时头部搜索按钮高亮");
            assertTrue(view.hasSessions(), "过滤无结果前不应切换为空面板");
            assertEquals(3, view.count(), "count 统计全部会话而非过滤结果");

            view.searchField().setText("codebuddy");
            layout(root);
            assertEquals(List.of("s2"), rowIds(view), "按 Agent 名过滤（大小写不敏感）");

            view.searchField().setText("zzz");
            layout(root);
            assertTrue(rowIds(view).isEmpty());
            Node empty = view.lookup(".fx-session-search-empty");
            assertTrue(empty != null && empty.isVisible(), "无匹配时显示提示");
            assertTrue(view.hasSessions(), "过滤为空仍保留完整会话列表");

            view.clearSearchButton().fire();
            layout(root);
            assertTrue(view.isSearchOpen(), "清空过滤后浮层保持展开方便继续搜索");
            assertTrue(view.searchField().getText().isEmpty(), "清空按钮清空关键字");
            assertFalse(view.searchTool().getStyleClass().contains("filter-active"));
            assertEquals(List.of("s1", "s2", "s3"), rowIds(view));

            view.closeSearch();
            layout(root);
            assertFalse(view.isSearchOpen());
            assertNull(root.lookup(".fx-session-search-panel"), "关闭后浮层从场景移除");
            assertTrue(view.searchField().getText().isEmpty(), "关闭时清空关键字");
            assertEquals(List.of("s1", "s2", "s3"), rowIds(view));
        });
    }

    /** 搜索命中归档会话并自动展开；Esc 只收起浮层，过滤保持到清空按钮清除。 */
    @Test
    void searchFindsArchivedSessionsAndEscClosesPopoverKeepingFilter() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = mount(view);
            view.setSessions(sessions());
            view.setArchivedSessions(List.of(
                new Session("old", "Old task", "OpenCode", "Now", SessionState.IDLE)));
            layout(root);

            view.openSearch();
            view.searchField().setText("old task");
            layout(root);
            assertEquals(List.of("old"), rowIds(view), "搜索结果包含归档会话");
            assertTrue(view.lookup(".fx-session-archived").isVisible(), "归档分组可见");
            assertEquals("Archived \u00b7 1",
                ((Label) view.lookup(".fx-session-archived-title")).getText(),
                "归档计数只统计匹配行");

            KeyEvent escape = new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                KeyCode.ESCAPE, false, false, false, false);
            javafx.event.Event.fireEvent(view.getScene(), escape);
            layout(root);
            assertFalse(view.isSearchOpen(), "Esc 收起搜索浮层");
            assertEquals("old task", view.searchField().getText(), "收起浮层保留搜索词");
            assertEquals(List.of("old"), rowIds(view), "收起浮层后过滤继续生效");
            assertTrue(view.lookup(".fx-session-archived").isVisible(), "归档分组仍展开");

            view.searchTool().fire();
            layout(root);
            assertTrue(view.isSearchOpen(), "再次点击搜索按钮恢复浮层");
            view.clearSearchButton().fire();
            layout(root);
            assertEquals(List.of("s1", "s2", "s3", "old"), rowIds(view),
                "清空过滤后全部会话恢复渲染");
            assertFalse(row(view, "old").getParent().isVisible(),
                "清空搜索后归档分组恢复搜索前的折叠状态");
        });
    }

    /** 列表键盘导航：方向键移动高亮，Home / End 跳首尾，Enter 打开，Delete 删除。 */
    @Test
    void keyboardNavigationMovesSelectionAndOpensDeletes() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = mount(view);
            view.setSessions(sessions());
            layout(root);
            view.requestFocus();

            AtomicReference<Session> opened = new AtomicReference<>();
            AtomicReference<Session> deleted = new AtomicReference<>();
            view.setOnOpen(opened::set);
            view.setOnDelete(deleted::set);

            key(view, KeyCode.DOWN);
            layout(root);
            assertTrue(row(view, "s1").getStyleClass().contains("fx-session-row-active"),
                "首次按下方向键高亮首行");

            key(view, KeyCode.DOWN);
            layout(root);
            assertFalse(row(view, "s1").getStyleClass().contains("fx-session-row-active"));
            assertTrue(row(view, "s2").getStyleClass().contains("fx-session-row-active"));

            key(view, KeyCode.END);
            layout(root);
            assertTrue(row(view, "s3").getStyleClass().contains("fx-session-row-active"));

            key(view, KeyCode.HOME);
            layout(root);
            assertTrue(row(view, "s1").getStyleClass().contains("fx-session-row-active"));

            key(view, KeyCode.ENTER);
            assertEquals("s1", opened.get().id(), "Enter 打开当前高亮行");

            key(view, KeyCode.DOWN);
            key(view, KeyCode.DELETE);
            assertEquals("s2", deleted.get().id(), "Delete 删除当前高亮行");
        });
    }

    /** 搜索打开时按方向键可把焦点移入列表并高亮首个匹配；Esc 关闭搜索且不删除会话。 */
    @Test
    void keyboardWorksWithActiveSearch() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = mount(view);
            view.setSessions(sessions());
            layout(root);

            view.openSearch();
            view.searchField().setText("doc");
            layout(root);
            assertEquals(List.of("s3"), rowIds(view));
            view.searchField().fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "",
                KeyCode.DOWN, false, false, false, false));
            layout(root);
            assertTrue(row(view, "s3").getStyleClass().contains("fx-session-row-active"),
                "搜索框按 ↓ 高亮首个匹配行");

            key(view, KeyCode.ESCAPE);
            layout(root);
            assertFalse(view.isSearchOpen(), "列表按 Esc 也收起搜索浮层");
            assertNull(root.lookup(".fx-session-search-panel"), "浮层从场景移除");
            assertEquals(List.of("s3"), rowIds(view), "Esc 收起浮层但保留过滤结果");
        });
    }

    private static void key(Node target, KeyCode code) {
        target.fireEvent(new KeyEvent(KeyEvent.KEY_PRESSED, "", "", code,
            false, false, false, false));
    }

    private static Node row(SessionsPanelView view, String id) {
        for (Node node : view.lookupAll(".fx-session-row")) {
            if (id.equals(node.getUserData())) {
                return node;
            }
        }
        throw new AssertionError("row not found: " + id);
    }
}
