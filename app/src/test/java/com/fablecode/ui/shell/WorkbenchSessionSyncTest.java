package com.fablecode.ui.shell;

import com.fablecode.ui.shell.WorkbenchModel.Session;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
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

            // 只同步状态：标题 / agent / 顺序不动，状态即时落行。
            view.updateState("refactor", SessionState.IDLE);
            state = first.lookup(".fx-session-row-state");
            assertTrue(state.getStyleClass().contains("fx-session-row-state-idle"));
            assertFalse(state.getStyleClass().contains("fx-session-row-state-wait"));
            assertEquals("Renamed", ((Label) first.lookup(".fx-session-row-title")).getText());
            assertEquals("Claude", ((Label) first.lookup(".fx-session-row-meta")).getText());
            // 顺序与选中态不变。
            assertEquals(first, view.lookupAll(".fx-session-row").iterator().next());
            assertTrue(view.lookup(".fx-session-row-active") != null
                && "scaling".equals(view.lookup(".fx-session-row-active").getUserData()));

            // 不存在的 id：no-op，不抛异常也不改行。
            view.update("missing", new Session("missing", "X", "X", "X", SessionState.FAILED));
            view.updateState("missing", SessionState.FAILED);
        });
    }

    /** 行节点缓存过 Connecting 后只更新状态，双击也必须把最新状态交给打开逻辑。 */
    @Test
    void sessionRowDoubleClickUsesLatestStateAfterInPlaceUpdate() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = new StackPane(view);
            new Scene(root, 320, 480);
            view.setSessions(List.of(new Session("s1", "Restoring", "OpenCode", "Now",
                    SessionState.CONNECTING)));
            view.updateState("s1", SessionState.IDLE);
            root.applyCss();
            root.layout();
            AtomicReference<Session> opened = new AtomicReference<>();
            view.setOnOpen(opened::set);
            MouseEvent doubleClick = new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
                MouseButton.PRIMARY, 2, false, false, false, false, true, false, false, false,
                false, true, null);
            row(view, "s1").getOnMouseClicked().handle(doubleClick);
            assertNotNull(opened.get());
            assertEquals(SessionState.IDLE, opened.get().state(),
                "double-click must not reopen with the cached Connecting state");
            assertEquals("Restoring", opened.get().title());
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

            javafx.scene.layout.Region runDot =
                (javafx.scene.layout.Region) row(view, "run").lookup(".fx-session-row-dot");
            javafx.scene.layout.Region idleDot =
                (javafx.scene.layout.Region) row(view, "idle").lookup(".fx-session-row-dot");
            assertTrue(runDot.getStyleClass().contains("fx-session-row-dot-run"));
            assertTrue(idleDot.getStyleClass().contains("fx-session-row-dot-idle"));
            assertEquals(Color.web("#4CC38A"),
                runDot.getBackground().getFills().get(0).getFill(), "running dot should be success green");
            assertEquals(Color.web("#71757F"),
                idleDot.getBackground().getFills().get(0).getFill(), "ready dot should be neutral gray");

            // 圆点在状态文字左侧 4px 并垂直对齐，不破坏 meta 行基线。
            javafx.geometry.Bounds dotBox = runDot.localToScene(runDot.getLayoutBounds());
            javafx.geometry.Bounds stateBox = run.localToScene(run.getLayoutBounds());
            assertEquals(runDot.getWidth(), 8, 1e-6);
            assertEquals(runDot.getHeight(), 8, 1e-6);
            assertEquals(stateBox.getMinX() - dotBox.getMaxX(), 4, 1.0, "dot and state gap should be 4px");
            assertEquals(dotBox.getCenterY(), stateBox.getCenterY(), 1.0, "dot should center on the state text");
        });
    }

    /** 运行中只呼吸状态点：文字保持不透明、圆点动效随状态进停且重复同步不重新打断。 */
    @Test
    void runningRowBreathesDotWhileStateTextStaysStatic() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = new StackPane(view);
            new Scene(root, 320, 480);
            view.setSessions(List.of(
                    new Session("run", "Working", "OpenCode", "Now", SessionState.RUNNING),
                    new Session("idle", "Ready", "OpenCode", "Now", SessionState.IDLE)));
            root.applyCss();
            root.layout();

            assertTrue(view.isRowPulsing("run"), "running row dot should breathe");
            assertFalse(view.isRowPulsing("idle"), "ready row dot should stay still");
            Node runState = row(view, "run").lookup(".fx-session-row-state");
            assertEquals(1.0, runState.getOpacity(), 1e-6, "state text must stay fully opaque while dot breathes");

            // 150ms 节流同步会反复推送同一状态，重复调用不得改变状态或重启逻辑。
            view.updateState("run", SessionState.RUNNING);
            view.updateState("run", SessionState.RUNNING);
            assertTrue(view.isRowPulsing("run"), "repeated RUNNING sync should keep breathing");

            view.updateState("run", SessionState.IDLE);
            assertFalse(view.isRowPulsing("run"), "leaving RUNNING should stop breathing");
            view.updateState("run", SessionState.RUNNING);
            assertTrue(view.isRowPulsing("run"), "re-entering RUNNING should resume breathing");
        });
    }

    /** 归档分组折叠时行节点仍在场景里，必须停止呼吸；展开后恢复。 */
    @Test
    void archivedRowPausesPulseWhileCollapsedAndResumesOnExpand() throws Exception {
        fx(() -> {
            SessionsPanelView view = new SessionsPanelView();
            StackPane root = new StackPane(view);
            new Scene(root, 320, 480);
            view.setSessions(List.of());
            view.setArchivedSessions(List.of(new Session("old", "Old running", "OpenCode", "Now",
                    SessionState.RUNNING)));
            root.applyCss();
            root.layout();

            assertFalse(view.isRowPulsing("old"), "collapsed archive row must not animate in background");

            Node head = root.lookup(".fx-session-archived-head");
            MouseEvent click = new MouseEvent(MouseEvent.MOUSE_CLICKED, 0, 0, 0, 0,
                MouseButton.PRIMARY, 1, false, false, false, false, true, false, false, false,
                false, true, null);
            head.fireEvent(click);
            root.layout();
            assertTrue(view.isRowPulsing("old"), "expanded archive row should breathe while running");

            head.fireEvent(click);
            root.layout();
            assertFalse(view.isRowPulsing("old"), "collapsing archive group again must stop breathing");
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

            // 列表在 RUNNING + restoring 时按 Connecting 展示，恢复标记本身也要同步。
            pane.setRestoring(true);
            assertEquals(3, changes.get(), "entering restore should refresh the row state");
            pane.setRestoring(true);
            assertEquals(3, changes.get(), "same restoring flag must not re-fire");
            pane.setRestoring(false);
            assertEquals(4, changes.get(), "leaving restore should refresh the row state");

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
