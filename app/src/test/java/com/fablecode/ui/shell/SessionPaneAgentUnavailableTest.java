package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.session.SessionTranscriptStore;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import com.fableui.ui.components.FButton;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 历史会话的 Agent 被删除 / 禁用后：芯片显示 unavailable，发送保持禁用，手选后恢复。
 */
class SessionPaneAgentUnavailableTest {

  /** 临时目录（会话快照）。 */
  @TempDir
  Path tempDir;

  /** 初始化 JavaFX 工具包（离屏，不显示窗口）。 */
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

  /** 在 JavaFX 线程执行断言。 */
  private static void fx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      action.run();
      return null;
    });
    Platform.runLater(task);
    task.get(15, TimeUnit.SECONDS);
  }

  /** 建一个已就绪、可发送的会话页。 */
  private static SessionPane readyPane() {
    SessionPane pane = new SessionPane("Test");
    new Scene(new StackPane(pane), 900, 640);
    pane.setWorkspaceReady(true);
    pane.setState(SessionState.IDLE);
    return pane;
  }

  /** 发送键（默认 Ctrl+Enter）。 */
  private static KeyEvent enter() {
    return new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ENTER, false, true, false, false);
  }

  /** Agent unavailable：旧名不显示，发送禁用；手选新 Agent 后才恢复。 */
  @Test
  void unavailableAgentBlocksSendUntilReselected() throws Exception {
    fx(() -> {
      SessionPane pane = readyPane();
      WorkbenchModel.Agent agent = new WorkbenchModel.Agent(
          "opencode", "OpenCode", "stdio", "opencode", true, true);
      pane.setAgents(List.of(agent));
      pane.setAgentName("DeletedAgent");

      pane.markAgentUnavailable();
      // setAgents 不能在 unavailable 状态下自动填入第一个 Agent。
      pane.setAgents(List.of(agent));

      assertEquals("", pane.agentName());
      assertEquals(I18n.get(I18nKeys.UI_SESSION_AGENT_UNAVAILABLE),
          pane.lookup(".fx-agent-chip").getAccessibleText());
      assertEquals(I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_AGENT_UNAVAILABLE),
          pane.input().getPromptText());

      pane.input().setText("hello");
      FButton send = (FButton) pane.lookup(".fx-composer-send");
      assertTrue(send.isDisable(), "Agent unavailable 时 Send 必须禁用");

      AtomicInteger sent = new AtomicInteger();
      pane.setOnSend(payload -> sent.incrementAndGet());
      pane.input().fireEvent(enter());
      assertEquals(0, sent.get(), "Agent unavailable 时 Enter 不得发送");

      // 手选当前启用的 Agent 后解除闸门。
      pane.setAgentName("OpenCode");
      assertFalse(send.isDisable(), "选中可用 Agent 后 Send 恢复");
      pane.input().fireEvent(enter());
      assertEquals(1, sent.get());
    });
  }

  /** 恢复只展示本地/空历史并落空闲态，预加载 Started 不得覆盖 unavailable。 */
  @Test
  void restoreUnavailableStaysIdleAndIgnoresPreloadEvents() throws Exception {
    fx(() -> {
      SessionPane pane = readyPane();
      SessionController controller = new SessionController(pane, tempDir,
          new SessionTranscriptStore(new ObjectMapper(), tempDir.resolve("sessions")));
      controller.restoreUnavailable("missing-session");

      assertFalse(controller.isBusy(), "没有本地快照时不能停在 Connecting");
      assertEquals(SessionState.IDLE, pane.state());
      assertEquals("", pane.agentName());
      assertEquals(I18n.get(I18nKeys.UI_SESSION_AGENT_UNAVAILABLE),
          pane.lookup(".fx-agent-chip").getAccessibleText());
      pane.input().setText("hello");
      assertTrue(((FButton) pane.lookup(".fx-composer-send")).isDisable());

      // 构造期预加载的默认 Agent 事件不得把芯片改回 Codex。
      controller.onEvent(new com.fablecode.acp.AcpSessionService.Event.Started("Codex"));
      assertEquals("", pane.agentName());
      assertEquals(I18n.get(I18nKeys.UI_SESSION_AGENT_UNAVAILABLE),
          pane.lookup(".fx-agent-chip").getAccessibleText());
    });
  }
}
