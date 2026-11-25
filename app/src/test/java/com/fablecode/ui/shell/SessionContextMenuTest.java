package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.session.SessionTranscriptStore;
import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话列表右键菜单：
 *
 * <ul>
 *   <li>右击一行弹出 FPopover 动作菜单，含「复制会话快照文件路径」；</li>
 *   <li>点击菜单项触发复制回调，回调收到被右击的会话；</li>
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

    /** 右键菜单含复制项，点击触发回调并收到对应会话。 */
    @Test
    void contextMenuOffersCopySnapshotPathAndFiresCallback() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = new StackPane(view);
            Scene scene = new Scene(root, 320, 480);
            Stage stage = new Stage();
            stage.setScene(scene);
            stage.show();
            view.setSessions(PreviewFixtures.sessions());
            root.applyCss();
            root.layout();

            AtomicReference<Session> copied = new AtomicReference<>();
            view.setOnCopySessionPath(copied::set);

            Node row = view.lookupAll(".fx-session-row").iterator().next();
            assertEquals("refactor", row.getUserData());
            row.fireEvent(new ContextMenuEvent(ContextMenuEvent.CONTEXT_MENU_REQUESTED,
                0, 0, 0, 0, false, null));

            root.applyCss();
            root.layout();
            List<Node> items = List.copyOf(root.lookupAll(".f-popover-item"));
            assertEquals(1, items.size(), "context menu should have exactly one item");
            Node item = items.get(0);
            String label = item.lookup(".f-popover-item-title") == null
                ? "" : ((javafx.scene.control.Label) item.lookup(".f-popover-item-title")).getText();
            assertTrue(label.contains("Copy"), "menu item should be the copy action: " + label);
            item.fireEvent(new javafx.event.ActionEvent(item, item));
            assertNotNull(copied.get(), "copy callback should fire");
            assertEquals("refactor", copied.get().id());
            stage.hide();
        });
    }

    /** 快照路径为 data/sessions 目录下的 <sha256>.json 绝对路径。 */
    @Test
    void snapshotPathUsesSha256FileName() throws Exception {
        Path dir = java.nio.file.Files.createTempDirectory("fablecode-snap-path");
        SessionTranscriptStore store = new SessionTranscriptStore(new ObjectMapper(), dir);
        Path path = store.snapshotPath("ses_abc123");
        assertNotNull(path);
        assertTrue(path.isAbsolute());
        assertTrue(path.getFileName().toString().endsWith(".json"));
        assertEquals(64, path.getFileName().toString().length() - ".json".length(),
            "file name stem should be a 64-char SHA-256 hex digest");
        assertEquals(null, store.snapshotPath(""));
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
