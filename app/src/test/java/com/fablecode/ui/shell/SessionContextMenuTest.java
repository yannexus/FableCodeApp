package com.fablecode.ui.shell;

import com.fablecode.session.SessionTranscriptStore;
import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话列表右键菜单：
 *
 * <ul>
 *   <li>右击一行弹出 FPopover 动作菜单，含复制路径 / 重命名 / 归档 / 删除；</li>
 *   <li>点击菜单项触发对应回调，回调收到被右击的会话；</li>
 *   <li>归档段的行给「取消归档」；</li>
 *   <li>快照路径是应用目录下 data/sessions/<sha256>.json 的绝对路径。</li>
 * </ul>
 */
class SessionContextMenuTest {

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
        // 关闭测试窗口不应让 FX toolkit 退出，否则同批后续测试类的 Platform.startup 会挂起。
        Platform.setImplicitExit(false);
    }

    /** 菜单四项齐全；点重命名 / 归档 / 删除分别触发回调。 */
    @Test
    void contextMenuOffersSessionActions() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = new StackPane(view);
            Stage stage = show(root);
            view.setSessions(PreviewFixtures.sessions());
            layout(root);

            AtomicReference<Session> renamed = new AtomicReference<>();
            AtomicReference<Session> deleted = new AtomicReference<>();
            AtomicReference<Boolean> archived = new AtomicReference<>();
            view.setOnRename(renamed::set);
            view.setOnDelete(deleted::set);
            view.setOnArchivedChanged((session, value) -> {
                renamed.set(session);
                archived.set(value);
            });

            Node row = view.lookupAll(".fx-session-row").iterator().next();
            assertEquals("refactor", row.getUserData());
            openMenu(root, row);

            List<Node> items = List.copyOf(root.lookupAll(".f-popover-item"));
            assertEquals(4, items.size(), "menu should offer copy, rename, archive and delete");
            for (Node item : items) {
                Node iconSlot = item.lookup(".f-popover-item-icon");
                assertNotNull(iconSlot);
                assertFalse(iconSlot.isManaged(), "会话菜单不放图标，图标槽应一直收起");
            }

            fireItem(root, "Rename");
            assertEquals("refactor", renamed.get().id());

            openMenu(root, row);
            fireItem(root, "Archive");
            assertEquals(Boolean.TRUE, archived.get());

            openMenu(root, row);
            fireItem(root, "Delete");
            assertEquals("refactor", deleted.get().id());

            stage.hide();
        });
    }

    /** 归档行给「取消归档」，回调拿到 archived=false。 */
    @Test
    void archivedRowOffersUnarchive() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = new StackPane(view);
            Stage stage = show(root);
            view.setSessions(List.of());
            view.setArchivedSessions(List.of(new Session("old", "Old session", "OpenCode", "Now",
                WorkbenchModel.SessionState.IDLE)));
            layout(root);

            // 归档分组默认折叠，先展开。
            Node head = root.lookup(".fx-session-archived-head");
            head.fireEvent(new javafx.scene.input.MouseEvent(
                javafx.scene.input.MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
                javafx.scene.input.MouseButton.PRIMARY, 1, false, false, false, false,
                true, false, false, false, false, false, null));
            layout(root);

            AtomicReference<Boolean> archived = new AtomicReference<>();
            view.setOnArchivedChanged((session, value) -> archived.set(value));

            Node row = root.lookup(".fx-session-row-archived");
            row.fireEvent(new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                0, 0, 0, 0, false, null));
            layout(root);
            fireItem(root, "Unarchive");

            assertEquals(Boolean.FALSE, archived.get());
            stage.hide();
        });
    }

    /** 快照路径为 data/sessions 目录下的短摘要（16 位 SHA-256 前缀）.json 绝对路径。 */
    @Test
    void snapshotPathUsesSha256FileName() throws Exception {
        Path dir = Files.createTempDirectory("fablecode-snap-path");
        SessionTranscriptStore store = new SessionTranscriptStore(new ObjectMapper(), dir);
        Path path = store.snapshotPath("ses_abc123");
        assertNotNull(path);
        assertTrue(path.isAbsolute());
        assertTrue(path.getFileName().toString().endsWith(".json"));
        assertEquals(16, path.getFileName().toString().length() - ".json".length(),
            "file name stem should be a 16-char SHA-256 prefix");
        assertEquals(null, store.snapshotPath(""));
    }

    /** 打开一个离屏窗口。 */
    private static Stage show(StackPane root) {
        Scene scene = new Scene(root, 320, 480);
        Stage stage = new Stage();
        stage.setScene(scene);
        stage.show();
        return stage;
    }

    /** 打开一行会话的右键菜单。 */
    private static void openMenu(StackPane root, Node row) {
        row.fireEvent(new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
            0, 0, 0, 0, false, null));
        layout(root);
    }

    /** 按菜单项标题点击。 */
    private static void fireItem(StackPane root, String title) {
        for (Node item : root.lookupAll(".f-popover-item")) {
            Node label = item.lookup(".f-popover-item-title");
            if (label instanceof Label text && text.getText().contains(title)) {
                item.fireEvent(new javafx.event.ActionEvent(item, item));
                return;
            }
        }
        throw new IllegalStateException("menu item not found: " + title);
    }

    /** 重新跑一遍 CSS 与布局。 */
    private static void layout(StackPane root) {
        root.applyCss();
        root.layout();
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
