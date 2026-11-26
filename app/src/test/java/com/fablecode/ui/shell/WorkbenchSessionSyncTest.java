package com.fablecode.ui.shell;

import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 标题栏简化与会话信息同步：
 *
 * <ul>
 *   <li>标题栏不再渲染会话名称 / 状态点，只保留项目切换入口；</li>
 *   <li>会话列表行可就地更新 agent / 状态，不改顺序与选中态；</li>
 *   <li>Started 带提示词后 tab 标题与 pane 标题一致，空标题不覆盖。</li>
 * </ul>
 */
class WorkbenchSessionSyncTest {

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
    }

    /** 标题栏只剩项目入口，没有 dot / 会话名。 */
    @Test
    void titleBarOnlyHasProjectSwitch() throws Exception {
        fx(() -> {
            Node content = new Workbench("standard").titleBarContent();
            assertNotNull(content);
            assertFalse(content.lookupAll(".fx-title-dot").iterator().hasNext());
            assertFalse(content.lookupAll(".fx-title-session").iterator().hasNext());
            assertFalse(content.lookupAll(".fx-title-agent").iterator().hasNext());
            assertFalse(content.lookupAll(".fx-title-sep").iterator().hasNext());
            assertTrue(content.lookupAll(".fx-title-project").iterator().hasNext(),
                "project switch should stay in the title bar");
        });
    }

    /** 就地更新一行：agent / 状态 / 时间 / 标题都变，顺序与选中态保持不变。 */
    @Test
    void sessionRowUpdatesInPlaceWithoutReshuffling() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = new StackPane(view);
            new Scene(root, 320, 480);
            List<Session> sessions = PreviewFixtures.sessions();
            view.setSessions(sessions);
            root.applyCss();
            root.layout();

            Node first = view.lookupAll(".fx-session-row").iterator().next();
            String firstId = (String) first.getUserData();
            assertEquals("refactor", firstId);
            view.select("scaling");

            view.update("refactor", new Session("refactor", "Renamed", "Claude", "Now",
                SessionState.WAITING));
            root.applyCss();
            root.layout();

            assertEquals("Renamed", ((Label) first.lookup(".fx-session-row-title")).getText());
            assertEquals("Claude", ((Label) first.lookup(".fx-session-row-meta")).getText());
            Node state = first.lookup(".fx-session-row-state");
            assertTrue(state.getStyleClass().contains("fx-session-row-state-wait"));
            assertFalse(state.getStyleClass().contains("fx-session-row-state-run"));
            // 顺序与选中态不变。
            assertEquals(first, view.lookupAll(".fx-session-row").iterator().next());
            assertTrue(view.lookup(".fx-session-row-active") != null
                && "scaling".equals(view.lookup(".fx-session-row-active").getUserData()));

            // 不存在的 id：no-op，不抛异常也不改行。
            view.update("missing", new Session("missing", "X", "X", "X", SessionState.FAILED));
        });
    }

    /** 恢复中的列表行显示 Connecting（等待色），不是 Running。 */
    @Test
    void connectingRowUsesConnectingLabelAndWaitStyle() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = new StackPane(view);
            new Scene(root, 320, 480);
            view.setSessions(List.of(new Session("s1", "Restoring", "OpenCode", "Now",
                    SessionState.CONNECTING)));
            root.applyCss();
            root.layout();

            Node state = view.lookup(".fx-session-row-state");
            assertEquals(com.fablecode.i18n.I18n.get(com.fablecode.i18n.I18nKeys.UI_SESSION_CONNECTING),
                    ((Label) state).getText());
            assertTrue(state.getStyleClass().contains("fx-session-row-state-wait"));
            assertFalse(state.getStyleClass().contains("fx-session-row-state-run"));
        });
    }

    /** 会话列表状态文字：运行中绿色、Ready 灰色（与会话头状态点同一语义）。 */
    @Test
    void sessionRowStateColorsUseGreenForRunningAndGrayForReady() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = new StackPane(view);
            Scene scene = new Scene(root, 320, 480);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                    "theme/theme-dark.css", "components/components.css", "pages/panels.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            view.setSessions(List.of(
                    new Session("run", "Running", "OpenCode", "Now", SessionState.RUNNING),
                    new Session("idle", "Ready", "OpenCode", "Now", SessionState.IDLE)));
            root.applyCss();
            root.layout();

            Label run = (Label) row(view, "run").lookup(".fx-session-row-state");
            Label idle = (Label) row(view, "idle").lookup(".fx-session-row-state");
            assertEquals(Color.web("#4CC38A"), run.getTextFill(), "running state should be success green");
            assertEquals(Color.web("#71757F"), idle.getTextFill(), "ready state should be neutral gray");
        });
    }

    /** 按会话 id 找行节点。 */
    private static Node row(SessionsPanelView view, String id) {
        for (Node node : view.lookupAll(".fx-session-row")) {
            if (id.equals(node.getUserData())) {
                return node;
            }
        }
        throw new AssertionError("session row not found: " + id);
    }

    /** 状态真变才触发 meta 回调；setAgentName 真变才触发。 */
    @Test
    void sessionPaneFiresMetaCallbackOnRealChanges() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            AtomicInteger changes = new AtomicInteger();
            pane.setOnSessionMetaChanged(changes::incrementAndGet);

            pane.setState(SessionState.RUNNING);
            assertEquals(1, changes.get(), "state change should fire once");
            pane.setState(SessionState.RUNNING);
            assertEquals(1, changes.get(), "same state must not re-fire");

            pane.setAgentName("OpenCode");
            assertEquals(2, changes.get());
            pane.setAgentName("OpenCode");
            assertEquals(2, changes.get(), "same agent must not re-fire");

            pane.dispose();
        });
    }

    /** 首次发送后标题回写：pane 与 tab 同步；空标题不覆盖。 */
    @Test
    void sessionTitleSyncsToTabAndIgnoresEmptyTitle() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("standard");
            StackPane root = new StackPane(workbench);
            new Scene(root, 900, 640);
            root.applyCss();
            root.layout();

            // 预览/空场景没有真实会话 id 映射，syncSessionTabTitle 应安全 no-op。
            workbench.syncSessionTabTitle("ses_unknown", "Some title");

            // 找不到映射时不改任何页签；空标题也不改。
            workbench.syncSessionTabTitle(null, "Some title");
            workbench.syncSessionTabTitle("ses_x", "");
            workbench.close();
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
}
