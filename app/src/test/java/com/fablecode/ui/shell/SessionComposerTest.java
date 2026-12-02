package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.session.SessionMode;
import com.fablecode.session.SessionThoughtLevel;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 输入器：上下文计量、元数据加载态、空工作区闸门与 token 格式。
 */
class SessionComposerTest {

    /** 上下文用量的 warning 伪类。 */
    private static final PseudoClass WARN = PseudoClass.getPseudoClass("warn");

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

    /** 未上报用量时不占位；已知后只显示圆环、数字进 tooltip；接近上限切 warning。 */
    @Test
    void contextMeterShowsUsageAndWarnsNearLimit() throws Exception {
        fx(() -> {
            SessionPane pane = pane();
            Node meter = pane.lookup(".fx-context-meter");
            assertNotNull(meter, "composer should host a context meter");
            assertNull(pane.lookup(".fx-context-label"), "the usage label is gone; keep only the ring");
            assertFalse(meter.isVisible(), "no usage yet: the meter stays out of the way");
            assertFalse(meter.isManaged());
            assertNotNull(pane.lookup(".fx-context-ring"), "the ring node stays");

            pane.setContextUsage(48_200, 200_000);
            assertTrue(meter.isVisible());
            assertTrue(meter.isManaged());
            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_CONTEXT_TOOLTIP, "48.2k", "200k", 24),
                meter.getAccessibleText());
            assertFalse(meter.getPseudoClassStates().contains(WARN));

            pane.setContextUsage(170_000, 200_000);
            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_CONTEXT_TOOLTIP, "170k", "200k", 85),
                meter.getAccessibleText());
            assertTrue(meter.getPseudoClassStates().contains(WARN),
                "usage above 80% should switch the ring to warning");

            pane.clearContextUsage();
            assertFalse(meter.isVisible(), "switching agents clears the old window");
            pane.dispose();
        });
    }

    /** 加载期间各组件被一行流光文字替代，Send 即使有草稿也禁用；加载结束后恢复。 */
    @Test
    void loadingRowReplacesChipsAndDisablesSend() throws Exception {
        fx(() -> {
            SessionPane pane = pane();
            pane.setAgentName("OpenCode");
            pane.setModelOptions(List.of("gpt-4o"), "gpt-4o");
            pane.setThoughtLevels(List.of(new SessionThoughtLevel("high", "High", "")), "high");
            pane.setSessionModes(List.of(new SessionMode("build", "Build", "")), "build");
            pane.setContextUsage(48_200, 200_000);
            TextArea input = (TextArea) pane.lookup(".f-text-area");
            input.setText("draft");
            Button send = findSend(pane);
            assertFalse(send.isDisabled(), "content is ready, so Send should be enabled");

            pane.setComposerLoading(true);
            Label loading = (Label) pane.lookup(".fx-composer-loading");
            assertNotNull(loading);
            assertTrue(loading.isVisible());
            assertTrue(loading.isManaged());
            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_LOADING_AGENT, "OpenCode"), loading.getText());
            assertFalse(pane.lookup(".fx-agent-chip").isVisible());
            assertFalse(pane.lookup(".fx-model-chip").isVisible());
            assertFalse(pane.lookup(".fx-effort-chip").isVisible());
            assertFalse(pane.lookup(".fx-mode-chip").isVisible());
            assertFalse(pane.lookup(".fx-context-meter").isVisible());
            assertTrue(send.isDisabled(), "sending waits until metadata finishes loading");

            pane.setComposerLoading(false);
            assertFalse(loading.isVisible());
            assertFalse(loading.isManaged());
            assertTrue(pane.lookup(".fx-agent-chip").isVisible());
            assertTrue(pane.lookup(".fx-model-chip").isVisible());
            assertTrue(pane.lookup(".fx-effort-chip").isVisible());
            assertTrue(pane.lookup(".fx-mode-chip").isVisible());
            assertTrue(pane.lookup(".fx-context-meter").isVisible());
            assertFalse(send.isDisabled());
            pane.dispose();
        });
    }

    /** token 数只取一眼能读的量级，不展示精确个位。 */
    @Test
    void tokenFormattingIsCompact() {
        assertEquals("950", SessionPane.formatTokens(950));
        assertEquals("9.5k", SessionPane.formatTokens(9_500));
        assertEquals("48.2k", SessionPane.formatTokens(48_200));
        assertEquals("170k", SessionPane.formatTokens(170_000));
        assertEquals("200k", SessionPane.formatTokens(200_000));
        assertEquals("1M", SessionPane.formatTokens(1_000_000));
    }

    /** 没有工作区时只禁用 Send；选定后恢复常规提示并允许发送。 */
    @Test
    void workspaceReadyTogglesComposerState() throws Exception {
        fx(() -> {
            SessionPane pane = pane();
            pane.setWorkspaceReady(false);
            assertFalse(pane.isWorkspaceReady());
            assertNull(pane.lookup(".fx-composer-hint"),
                "composer status hint should be removed");

            TextArea input = (TextArea) pane.lookup(".f-text-area");
            assertFalse(input.isDisabled(), "input should not be disabled in an empty workspace");
            assertTrue(input.isEditable(), "input should still be editable in an empty workspace");
            input.setText("draft");
            assertTrue(findSend(pane).isDisabled(), "Send should be disabled in an empty workspace");

            pane.setWorkspaceReady(true);
            assertTrue(pane.isWorkspaceReady());
            assertNull(pane.lookup(".fx-composer-hint"),
                "composer status hint should stay removed after workspace ready");
            Button send = findSend(pane);
            Tooltip tooltip = send.getTooltip();
            assertNotNull(tooltip, "Send should host the shortcut hint");
            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_HINT_IDLE), tooltip.getText());
            assertFalse(send.isDisabled(),
                "Send should be enabled when a workspace is open and a draft exists");
        });
    }

    /** 创建完成离屏布局的会话页。 */
    private static SessionPane pane() {
        SessionPane pane = new SessionPane("Test");
        StackPane root = new StackPane(pane);
        new Scene(root, 900, 640);
        root.applyCss();
        root.layout();
        return pane;
    }

    /** 按文案找输入器里的发送按钮。 */
    private static Button findSend(SessionPane pane) {
        String label = I18n.get(I18nKeys.UI_CHAT_SEND);
        for (Node node : pane.lookupAll(".f-button")) {
            if (node instanceof Button button && label.equals(button.getText())) {
                return button;
            }
        }
        throw new AssertionError("send button not found");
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
