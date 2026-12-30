package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.shell.SessionPane;
import com.fablecode.ui.shell.WorkbenchModel.AgentActivity;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 请求活动行的 JavaFX 离屏回归：状态、流式正文与历史分离。 */
class ConversationActivityTest {

  /** 初始化工具包，不显示窗口。 */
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

  /** 在 JavaFX 线程执行断言，并将异常传回测试线程。 */
  private static void fx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> { action.run(); return null; });
    Platform.runLater(task);
    task.get(15, TimeUnit.SECONDS);
  }

  /** FButton 三种内容模式互不串尺寸和样式：容器默认、CSS 覆盖、set 优先、reset 回 CSS。 */
  @Test
  void unifiedButtonKeepsIconGeometryAndSemantics() throws Exception {
    fx(() -> {
      VBox box = new VBox();
      StackPane root = new StackPane(box);
      Scene scene = new Scene(root, 700, 500);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      var icon = com.fablecode.ui.icon.LucideIcon.create(
          com.fablecode.ui.icon.LucideIcon.Glyph.PLUS, 16, "");
      var button = com.fableui.ui.components.FButton.iconOnly(icon)
          .tooltip(I18n.get(I18nKeys.UI_TAB_NEW_SESSION));
      box.getChildren().add(button);
      // 文字高度 API 与变体 API 不得污染方形模式。
      button.buttonHeight(24).variant(com.fableui.ui.components.FButton.Variant.PRIMARY);
      root.applyCss();
      root.layout();
      // 默认盒 28 来自组件唯一默认值（样式表只给同一默认，验证属性确实落到布局）。
      assertEquals(28, button.getBoxSize(), 0.01);
      assertEquals(28, button.getWidth(), 0.01);
      assertEquals(28, button.getHeight(), 0.01);
      assertEquals(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY, button.getContentDisplay());
      assertSame(icon, button.getGraphic());
      assertFalse(button.getStyleClass().contains("f-button-primary"));
      assertFalse(button.getStyleClass().contains("f-button"));
      assertFalse(button.getStyleClass().contains("f-type-body"));
      assertEquals(button.getTooltip().getText(), button.getAccessibleText());

      // CSS（内联样式同样走 AUTHOR）覆盖盒边长。
      button.setStyle("-fx-fableui-button-box-size: 32;");
      root.applyCss();
      root.layout();
      assertEquals(32, button.getBoxSize(), 0.01);
      assertEquals(32, button.getWidth(), 0.01);

      // 代码 set 优先于 CSS。
      button.setBoxSize(18);
      button.setStyle("-fx-fableui-button-box-size: 40;");
      root.applyCss();
      root.layout();
      assertEquals(18, button.getBoxSize(), 0.01);
      assertEquals(18, button.getWidth(), 0.01);

      // reset 交还 CSS：恢复最近一次样式表值。
      button.resetBoxSize();
      root.applyCss();
      root.layout();
      assertEquals(40, button.getBoxSize(), 0.01);
      assertEquals(40, button.getWidth(), 0.01);

      assertTrue(button.isFocusTraversable());
      button.active(true);
      assertTrue(button.isActive());
      assertTrue(button.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("active")));
      button.active(false);
      assertFalse(button.getPseudoClassStates().contains(javafx.css.PseudoClass.getPseudoClass("active")));
      var replacement = new javafx.scene.image.ImageView();
      button.icon(replacement);
      assertSame(replacement, button.getGraphic());
      button.tooltip("");
      assertNull(button.getTooltip());
      assertEquals("", button.getAccessibleText());
      button.setDisable(true);
      root.applyCss();
      assertEquals(0.4, button.getOpacity(), 0.001);

      var text = com.fableui.ui.components.FButton.of(I18n.get(I18nKeys.UI_ERROR_OPEN_LOGS));
      text.icon(new javafx.scene.image.ImageView());
      box.getChildren().add(text);
      root.applyCss();
      root.layout();
      assertEquals(32, text.getHeight(), 0.01);
      assertEquals(javafx.scene.control.ContentDisplay.LEFT, text.getContentDisplay());
      assertFalse(text.isIconOnly());
      assertTrue(text.getStyleClass().contains("f-button"));
    });
  }

  /** 首字前只显示活动行，不再生成空 Agent 和竖线光标。 */
  @Test
  void streamingStartsWithoutEmptyMessageAndKeepsActivityLast() throws Exception {
    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      new Scene(root, 900, 500);
      root.applyCss();
      root.layout();
      view.appendItem(ChatMessage.user("test", ""));
      view.setActivity(I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING), true);
      view.beginStreaming();
      VBox thread = (VBox) view.lookup(".fx-thread");
      assertEquals(2, thread.getChildren().size());
      view.appendStreamingChunk("Hello");
      view.appendStreamingChunk(" world");
      assertEquals(3, thread.getChildren().size());
      assertTrue(thread.getChildren().getLast().getStyleClass().contains("fx-conversation-activity"));
      assertEquals("Hello world", view.endStreaming());
      view.setActivity("", false);
      // 结束后只隐藏文字，活动行仍留在消息列末尾，槽位不收回。
      assertEquals(3, thread.getChildren().size());
      assertTrue(thread.getChildren().getLast().getStyleClass().contains("fx-conversation-activity"));
      assertFalse(thread.getChildren().getLast().isVisible());
      assertTrue(thread.getChildren().getLast().isManaged());
    });
  }

  /** 活动耗时格式化：秒 / 分秒 / 时分三档。 */
  @Test
  void activityElapsedFormatting() {
    assertEquals("0s", ConversationView.formatActivityElapsed(0));
    assertEquals("59s", ConversationView.formatActivityElapsed(59_999));
    assertEquals("1m 00s", ConversationView.formatActivityElapsed(60_000));
    assertEquals("1m 05s", ConversationView.formatActivityElapsed(65_000));
    assertEquals("1h 01m", ConversationView.formatActivityElapsed(3_661_000));
  }

  /** 会话结束隐藏活动行时槽位不收回，消息列高度与贴底滚动位置保持不变。 */
  @Test
  void endingActivityKeepsSlotHeightAndScrollPosition() throws Exception {
    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      Scene scene = new Scene(root, 900, 500);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/shell.css",
          "pages/conversation.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      root.applyCss();
      root.layout();
      view.setItems(List.of(
          ChatMessage.user("You", "line\n".repeat(36)),
          ChatMessage.agent("Agent", "reply")));
      view.setActivity(I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING), true);
      root.applyCss();
      root.layout();
      VBox thread = (VBox) view.lookup(".fx-thread");
      var scroll = (javafx.scene.control.ScrollPane) view.lookup(".fx-conversation-scroll");
      scroll.setVvalue(1);
      root.layout();
      double heightBefore = thread.getHeight();
      double scrollBefore = scroll.getVvalue();
      view.setActivity("", false);
      root.layout();
      assertEquals(heightBefore, thread.getHeight(), 0.01,
          "hiding the activity text must not shrink the message column");
      assertEquals(scrollBefore, scroll.getVvalue(), 0.001,
          "hiding the activity text must not move the viewport");
      Node row = view.lookup(".fx-conversation-activity");
      assertNotNull(row);
      assertFalse(row.isVisible());
      assertTrue(row.isManaged());
    });
  }

  /** 每次状态更新使用同一行，等待、取消、完成、失败共享会话头的状态来源。 */
  @Test
  void sessionActivityTracksLifecycleWithoutDuplicates() throws Exception {
    fx(() -> {
      SessionPane pane = new SessionPane("");
      StackPane root = new StackPane(pane);
      new Scene(root, 900, 600);
      root.applyCss();
      root.layout();
      pane.setState(SessionState.RUNNING);
      for (AgentActivity state : List.of(AgentActivity.CONNECTING, AgentActivity.WORKING,
          AgentActivity.RUNNING_TOOL, AgentActivity.WAITING_APPROVAL, AgentActivity.CANCELLING)) {
        pane.setAgentActivity(state, I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_COMMAND));
        assertEquals(1, pane.lookupAll(".fx-conversation-activity").size());
        assertTrue(pane.lookupAll(".fx-conversation-activity-icon").isEmpty(),
            "activity row should rely on text shimmer instead of a rotating icon");
        Label label = (Label) pane.lookup(".fx-conversation-activity-text");
        // WORKING 现在也尊重传入短语（Waiting / Thinking / Responding），行文案恒等于状态文案。
        assertEquals(pane.activityText(), label.getText());
        assertTrue(label.isVisible());
        assertTrue(pane.conversation().isActivityAnimating());
      }
      pane.setState(SessionState.IDLE);
      assertFalse(pane.conversation().isActivityAnimating());
      Node idleRow = pane.lookup(".fx-conversation-activity");
      assertNotNull(idleRow, "idle must keep the activity slot in the message column");
      assertFalse(idleRow.isVisible());
      assertTrue(idleRow.isManaged());
      pane.setState(SessionState.RUNNING);
      pane.setState(SessionState.FAILED);
      assertFalse(pane.conversation().isActivityAnimating());
      Node failedRow = pane.lookup(".fx-conversation-activity");
      assertNotNull(failedRow, "failed must keep the activity slot in the message column");
      assertFalse(failedRow.isVisible());
      assertTrue(failedRow.isManaged());
    });
  }

  /** 空态清理旧活动，摘下/隐藏/移出场景时立即停表，再挂载时按真实状态恢复。 */
  @Test
  void activityAnimationStopsWhenDetachedOrReplacedByEmptyState() throws Exception {
    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      new Scene(root, 900, 500);
      root.applyCss();
      root.layout();
      view.setActivity(I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING), true);
      assertTrue(view.isActivityAnimating());
      VBox thread = (VBox) view.lookup(".fx-thread");
      javafx.scene.Node row = view.lookup(".fx-conversation-activity");
      thread.getChildren().remove(row);
      assertFalse(view.isActivityAnimating());
      thread.getChildren().add(row);
      assertTrue(view.isActivityAnimating());
      view.setVisible(false);
      assertFalse(view.isActivityAnimating());
      view.setVisible(true);
      assertTrue(view.isActivityAnimating());
      root.getChildren().remove(view);
      assertFalse(view.isActivityAnimating());
      root.getChildren().add(view);
      assertTrue(view.isActivityAnimating());
      view.showEmpty(new VBox());
      assertFalse(view.isActivityAnimating());
      assertFalse(row.isVisible());
      assertTrue(row.isManaged(), "empty state detaches the row but keeps it managed for reattach");
      assertNull(row.getParent());
      view.setItems(List.of(ChatMessage.user("next", "")));
      assertNotNull(view.lookup(".fx-conversation-activity"));
      assertEquals(2, thread.getChildren().size());
      assertFalse(row.isVisible(), "restored history must keep the ending slot hidden");
      assertTrue(row.isManaged());
      assertFalse(view.isActivityAnimating());
      view.setActivity(I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING), true);
      assertSame(row, view.lookup(".fx-conversation-activity"));
      assertTrue(row.isVisible());
      assertTrue(view.isActivityAnimating());
      view.setActivity("", false);
      assertFalse(row.isVisible());
      assertTrue(row.isManaged());
      assertFalse(view.isActivityAnimating());
    });
  }

  /** 审批请求、原位结果替换、后续正文均在同一活动行之前，不重复或丢弃活动。 */
  @Test
  void approvalAndResultRemainBeforeReusedActivityRow() throws Exception {
    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      new Scene(root, 900, 600);
      root.applyCss();
      root.layout();
      view.setActivity(I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING), true);
      javafx.scene.Node row = view.lookup(".fx-conversation-activity");
      VBox thread = (VBox) view.lookup(".fx-thread");
      view.appendStreamingChunk("Before approval");
      view.endStreaming();
      ApprovalRequest request = new ApprovalRequest("r1", "run_command", "C:/work", "mvn compile",
          List.of(new ApprovalOption("allow", "Allow once", ApprovalOptionKind.ALLOW_ONCE)), 0);
      view.appendItem(request);
      view.setActivity(I18n.get(I18nKeys.UI_AGENT_STATUS_WAITING_APPROVAL), false);
      assertEquals(3, thread.getChildren().size());
      assertSame(row, thread.getChildren().getLast());
      assertTrue(thread.getChildren().get(1).getStyleClass().contains("fx-approval"));
      assertTrue(view.hasApproval());
      assertFalse(view.isActivityAnimating());
      view.resolveApproval(request, ApprovalResult.of("run_command", "C:/work", ApprovalDecision.ALLOWED_ONCE));
      assertEquals(3, thread.getChildren().size());
      assertTrue(thread.getChildren().get(1).getStyleClass().contains("fx-approval-result"));
      assertFalse(view.hasApproval());
      assertSame(row, thread.getChildren().getLast());
      view.setActivity(I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING), true);
      view.appendStreamingChunk("After approval");
      assertEquals(4, thread.getChildren().size());
      assertSame(row, thread.getChildren().getLast());
      assertTrue(thread.getChildren().get(2).getStyleClass().contains("f-message"));
      assertEquals(1, thread.getChildren().stream().filter(node -> node == row).count());
      assertTrue(view.isActivityAnimating());
      view.setActivity("", false);
      // 结束隐藏文字但保留槽位，正文树节点数不减少。
      assertEquals(4, thread.getChildren().size());
      assertFalse(thread.getChildren().getLast().isVisible());
      assertTrue(thread.getChildren().getLast().isManaged());
      assertFalse(view.isActivityAnimating());
    });
  }

  /** 恢复历史会话：发送位保留但禁用，不显示 Stop；回放结束后恢复可发送。 */
  @Test
  void restoringComposerShowsDisabledSendInsteadOfStop() throws Exception {
    fx(() -> {
      SessionPane pane = new SessionPane("");
      StackPane root = new StackPane(pane);
      Scene scene = new Scene(root, 1000, 700);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/shell.css", "pages/conversation.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      List<String> sent = new java.util.ArrayList<>();
      pane.setOnSend(payload -> sent.add(payload.text()));
      pane.input().setText("draft");
      var sendButton = pane.lookupAll(".f-button").stream()
          .map(node -> (javafx.scene.control.Button) node)
          .filter(button -> I18n.get(I18nKeys.UI_CHAT_SEND).equals(button.getText()))
          .findFirst().orElseThrow();
      var stopButton = pane.lookupAll(".f-button").stream()
          .map(node -> (javafx.scene.control.Button) node)
          .filter(button -> I18n.get(I18nKeys.UI_CHAT_STOP).equals(button.getText()))
          .findFirst().orElseThrow();

      pane.setRestoring(true);
      pane.setState(SessionState.RUNNING);
      root.applyCss();
      root.layout();
      assertTrue(sendButton.isVisible());
      assertTrue(sendButton.isDisabled());
      assertFalse(stopButton.isVisible());
      sendButton.fire();
      // 发送键走后端 event filter（默认 Ctrl+Enter），这里用 fireEvent 让 filter 真正跑到。
      pane.input().fireEvent(new javafx.scene.input.KeyEvent(
          javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.ENTER,
          false, true, false, false));
      assertTrue(sent.isEmpty());

      pane.setRestoring(false);
      pane.setState(SessionState.IDLE);
      root.applyCss();
      root.layout();
      assertTrue(sendButton.isVisible());
      assertFalse(sendButton.isDisabled());
      assertFalse(stopButton.isVisible());
      sendButton.fire();
      assertEquals(List.of("draft"), sent);
    });
  }

  /** 工具组总行在思考态与工具统计之间切换，图标用 sparkles / 箭头区分。 */
  @Test
  void toolSummaryAlternatesThinkingAndStats() throws Exception {
    fx(() -> {
      ToolGroupView group = new ToolGroupView();
      StackPane root = new StackPane(group);
      Scene scene = new Scene(root, 900, 300);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/shell.css", "pages/conversation.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      var summary = (javafx.scene.control.Button) group.lookup(".fx-tool-summary");
      group.update(List.of(new ToolActivity("", "", "mvn test", ToolKind.COMMAND,
          ToolState.COMPLETED, "", "", List.of())));
      root.applyCss();
      root.layout();
      assertEquals("Tools", summary.getText());
      assertTrue(group.lookup(".fx-tool-summary-chevron").isVisible());
      assertFalse(group.lookup(".fx-tool-summary-sparkles").isVisible());

      group.setThinking("I should inspect the failing test first.\nThen update the guard.");
      assertTrue(group.isThinking());
      assertFalse(summary.getText().contains("Thinking"));
      assertFalse(summary.getText().startsWith("\u2026"));
      assertTrue(summary.getText().startsWith("I should inspect the failing test first."));
      assertTrue(summary.getText().contains("Then update the guard."));
      assertFalse(summary.getText().contains("\n"));
      assertFalse(group.lookup(".fx-tool-summary-chevron").isVisible());
      assertTrue(group.lookup(".fx-tool-summary-sparkles").isVisible());

      group.update(List.of(new ToolActivity("", "", "mvn test", ToolKind.COMMAND,
          ToolState.RUNNING, "", "", List.of())));
      assertEquals("Run mvn test", summary.getText());
      assertTrue(group.lookup(".fx-tool-summary-chevron").isVisible());
      assertFalse(group.lookup(".fx-tool-summary-sparkles").isVisible());

      group.clearThinking();
      assertFalse(group.isThinking());
      assertTrue(group.lookup(".fx-tool-summary-chevron").isVisible());
      assertFalse(group.lookup(".fx-tool-summary-sparkles").isVisible());
    });
  }

  /** 运行/审批期间输入区不禁用，可保留草稿；按钮和键盘都不能重复发送。 */
  @Test
  void busyComposerKeepsDraftEditableButCannotSend() throws Exception {
    fx(() -> {
      SessionPane pane = new SessionPane("");
      StackPane root = new StackPane(pane);
      Scene scene = new Scene(root, 1000, 700);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/shell.css", "pages/conversation.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      java.util.List<String> sent = new java.util.ArrayList<>();
      pane.setOnSend(payload -> sent.add(payload.text()));
      pane.input().setText("next draft");
      var sendButton = pane.lookupAll(".f-button").stream()
          .map(node -> (javafx.scene.control.Button) node)
          .filter(button -> I18n.get(I18nKeys.UI_CHAT_SEND).equals(button.getText()))
          .findFirst().orElseThrow();
      var stopButton = pane.lookupAll(".f-button").stream()
          .map(node -> (javafx.scene.control.Button) node)
          .filter(button -> I18n.get(I18nKeys.UI_CHAT_STOP).equals(button.getText()))
          .findFirst().orElseThrow();
      for (SessionState state : List.of(SessionState.RUNNING, SessionState.WAITING)) {
        pane.setState(state);
        root.applyCss();
        root.layout();
        assertFalse(pane.input().isDisabled());
        assertTrue(pane.input().isEditable());
        assertEquals(1, pane.input().getOpacity(), 0.001);
        pane.input().appendText(" more");
        assertTrue(sendButton.isDisabled());
        assertFalse(sendButton.isVisible());
        assertTrue(stopButton.isVisible());
        sendButton.fire();
        pane.input().fireEvent(new javafx.scene.input.KeyEvent(
            javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.ENTER,
            false, true, false, false));
        assertTrue(sent.isEmpty());
      }
      String draft = pane.input().getText();
      pane.setState(SessionState.IDLE);
      assertEquals(draft, pane.input().getText());
      assertFalse(sendButton.isDisabled());
      assertTrue(sendButton.isVisible());
      sendButton.fire();
      assertEquals(List.of(draft), sent);
      assertTrue(pane.input().getText().isEmpty());
      pane.setState(SessionState.FAILED);
      pane.input().setText("retry");
      assertTrue(pane.input().isEditable());
      assertFalse(sendButton.isDisabled());
      pane.conversation().setActivity("", false);
    });
  }

  /** 总组默认收起、实时计数，更新不重置总组/子行展开与详情外间距。 */
  @Test
  void toolGroupCountsUpdateWithoutResettingExpansion() throws Exception {
    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      Scene scene = new Scene(root, 900, 600);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/shell.css", "pages/conversation.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      ToolActivity read = new ToolActivity("", "", "docs/DESIGN.md", ToolKind.READ,
          ToolState.RUNNING, "", "", List.of("input  docs/DESIGN.md"));
      view.updateToolSegment(List.of(read));
      root.applyCss();
      root.layout();
      ToolGroupView group = (ToolGroupView) view.lookup(".fx-tool-group");
      assertFalse(group.isExpanded());
      assertFalse(group.lookup(".fx-tool-rows").isManaged());
      javafx.scene.control.Button summary = (javafx.scene.control.Button) group.lookup(".fx-tool-summary");
      assertEquals("Read docs/DESIGN.md", summary.getText());
      summary.fire();
      assertTrue(group.isExpanded());
      var row = (com.fableui.ui.components.FStatusRow) group.lookup(".fx-tool-row");
      row.setExpanded(true);
      ToolActivity changedRead = new ToolActivity("", "", "docs/DESIGN.md:20", ToolKind.READ,
          ToolState.COMPLETED, "", "", List.of("result  text"));
      ToolActivity command = new ToolActivity("", "", "mvn test", ToolKind.COMMAND,
          ToolState.RUNNING, "", "", List.of("input  mvn test"));
      view.updateToolSegment(List.of(changedRead, command));
      root.applyCss();
      root.layout();
      assertSame(group, view.lookup(".fx-tool-group"));
      assertTrue(group.isExpanded());
      assertEquals("Run mvn test", summary.getText());
      row = (com.fableui.ui.components.FStatusRow) group.lookup(".fx-tool-row");
      assertTrue(row.isExpanded());
      // 展开后的总行箭头必须比分项更大（交换两种路径，不只放大空白图标槽）。
      javafx.scene.Node groupArrow = group.lookup(".fx-tool-summary-icon");
      javafx.scene.Node itemArrow = row.lookup(".f-status-row-arrow");
      var groupBounds = groupArrow.localToScene(groupArrow.getBoundsInLocal());
      var itemBounds = itemArrow.localToScene(itemArrow.getBoundsInLocal());
      assertTrue(groupBounds.getWidth() > itemBounds.getWidth());
      assertTrue(groupBounds.getHeight() > itemBounds.getHeight());
      double lineBottom = row.line().localToScene(row.line().getBoundsInLocal()).getMaxY();
      double detailTop = row.detailContainer().localToScene(row.detailContainer().getBoundsInLocal()).getMinY();
      assertEquals(8, detailTop - lineBottom, 0.1);
      summary.fire();
      assertFalse(group.isExpanded());
      summary.fire();
      assertTrue(row.isExpanded());
      view.endToolSegment();
      view.appendStreamingChunk("After tools");
      root.applyCss();
      root.layout();
      VBox thread = (VBox) view.lookup(".fx-thread");
      assertSame(group, thread.getChildren().getFirst());
      assertNotSame(group, thread.getChildren().getLast());
      assertNull(group.lookup(".f-message-who"));
      root.resize(330, 600);
      root.applyCss();
      root.layout();
      assertTrue(summary.getHeight() >= 24);
      assertTrue(summary.getHeight() + 1 >= summary.prefHeight(summary.getWidth()));
    });
  }

  /** 显式换行也不能撑高参数行，detail 保留原文；汇总焦点不得出现描边。 */
  @Test
  void multilineCommandStaysInOneLineAndSummaryHasNoFocusBorder() throws Exception {
    fx(() -> {
      String script = "$a = Get-Content README.md\r\nWrite-Output $a\n\tgit status";
      ToolGroupView group = new ToolGroupView();
      group.update(List.of(new ToolActivity("", "", script, ToolKind.COMMAND,
          ToolState.RUNNING, "", "", List.of("input  " + script))));
      group.setExpanded(true);
      StackPane root = new StackPane(group);
      root.setAlignment(javafx.geometry.Pos.TOP_LEFT);
      Scene scene = new Scene(root, 480, 300);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/shell.css", "pages/conversation.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      root.applyCss();
      root.layout();
      Label argument = (Label) group.lookup(".f-status-row-argument");
      assertEquals("$a = Get-Content README.md Write-Output $a git status", argument.getText());
      assertNull(argument.getTooltip(), "tool row arguments no longer expose tooltips");
      assertFalse(argument.isWrapText());
      assertTrue(argument.getHeight() <= 34);
      var row = (com.fableui.ui.components.FStatusRow) group.lookup(".fx-tool-row");
      assertEquals(30, row.line().getHeight(), 0.1);
      row.setExpanded(true);
      assertEquals("input  " + script, ((Label) row.lookup(".f-status-detail-text")).getText());
      var summary = (javafx.scene.control.Button) group.lookup(".fx-tool-summary");
      assertTrue(summary.isFocusTraversable());
      assertNull(summary.getTooltip(), "summary row no longer exposes a tooltip");
      assertFalse(summary.isWrapText(), "activity summary stays on one line");
      assertFalse(summary.getText().contains("\n"), "multiline command is collapsed into one summary line");
      for (boolean hover : List.of(false, true)) {
        summary.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("hover"), hover);
        summary.pseudoClassStateChanged(javafx.css.PseudoClass.getPseudoClass("focused"), true);
        root.applyCss();
        root.layout();
        assertTrue(summary.getBorder().getStrokes().stream().allMatch(stroke ->
            javafx.scene.paint.Color.TRANSPARENT.equals(stroke.getTopStroke()) &&
            javafx.scene.paint.Color.TRANSPARENT.equals(stroke.getBottomStroke()) &&
            javafx.scene.paint.Color.TRANSPARENT.equals(stroke.getLeftStroke()) &&
            javafx.scene.paint.Color.TRANSPARENT.equals(stroke.getRightStroke())));
      }
    });
  }

  /** 错误块动作行填满主列并右对齐，正文仍在左侧。 */
  @Test
  void errorActionsAreRightAligned() throws Exception {
    fx(() -> {
      var button = com.fableui.ui.components.FButton.of(
          I18n.get(I18nKeys.UI_ERROR_OPEN_LOGS),
          com.fableui.ui.components.FButton.Variant.DEFAULT);
      var block = com.fablecode.ui.components.FErrorBlock.of(
          I18n.get(I18nKeys.UI_SESSION_FAILED), "session/prompt timed out").addAction(button);
      StackPane root = new StackPane(block);
      new Scene(root, 800, 180);
      root.applyCss();
      root.layout();
      assertEquals(com.fableui.ui.layout.FFlex.Justify.END, block.actions().getJustify());
      assertTrue(button.getLayoutX() > 500);
      assertEquals(block.actions().getWidth(), button.getLayoutX() + button.getWidth(), 1);
    });
  }

  /** 用户上滚后，阶段变化不抢位置、不增加未读条目。 */
  @Test
  void activityUpdateDoesNotPullReaderToBottom() throws Exception {
    java.util.concurrent.atomic.AtomicReference<ConversationView> ref =
        new java.util.concurrent.atomic.AtomicReference<>();
    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      new Scene(root, 900, 260);
      view.setItems(java.util.stream.IntStream.range(0, 50)
          .mapToObj(i -> (ConversationItem) ChatMessage.agent("History " + i, ""))
          .toList());
      view.setActivity(I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING), true);
      root.applyCss();
      root.layout();
      ref.set(view);
    });
    // 滚底有两次排队布局，先排空它们再模拟上滚。
    fx(() -> { });
    fx(() -> { });
    fx(() -> {
      ConversationView view = ref.get();
      javafx.scene.control.ScrollPane scroll =
          (javafx.scene.control.ScrollPane) view.lookup(".fx-conversation-scroll");
      userScrollTo(scroll, 0.25);
      view.applyCss();
      view.layout();
      double before = offsetPx(scroll);
      view.setActivity(I18n.get(I18nKeys.UI_AGENT_STATUS_CANCELLING), true);
      view.applyCss();
      view.layout();
      // 窗口重建会让内容高度变化，vvalue 比例随之变化；读者真正关心的像素位置不能动。
      assertEquals(before, offsetPx(scroll), 4, "活动行文案更新不能把读者从当前位置拉走");
      assertTrue(view.lookup(".fx-jump-latest").isVisible());
    });
  }

  /** 当前像素滚动位置。 */
  private static double offsetPx(javafx.scene.control.ScrollPane scroll) {
    double viewport = scroll.getViewportBounds().getHeight();
    double content = scroll.getContent() == null
        ? 0 : scroll.getContent().getBoundsInLocal().getHeight();
    return scroll.getVvalue() * Math.max(0, content - viewport);
  }

  /**
   * 模拟真实用户拖动滚动条到指定比例：按下纵向滚动条 → 改 vvalue → 松开。
   * 视图只把「真实用户输入」引起的 vvalue 变化当作翻页意图；裸 setVvalue 会被当成
   * 皮肤的比例修正而忽略，因此测试必须带上滚动条按下事件。
   */
  private static void userScrollTo(javafx.scene.control.ScrollPane scroll, double v) {
    Node vsb = scroll.lookup(".scroll-bar:vertical");
    if (vsb != null) {
      vsb.fireEvent(new MouseEvent(MouseEvent.MOUSE_PRESSED, 5, 5, 5, 5, MouseButton.PRIMARY, 1,
          false, false, false, false, true, false, false, false, false, true, null));
    }
    scroll.setVvalue(v);
    if (vsb != null) {
      vsb.fireEvent(new MouseEvent(MouseEvent.MOUSE_RELEASED, 5, 5, 5, 5, MouseButton.PRIMARY, 1,
          false, false, false, false, true, false, false, false, false, true, null));
    }
  }

  /** 滚动条已经贴底（只剩亚像素缝隙）时不误显示 Jump to latest。 */
  @Test
  void jumpHiddenWhenScrollbarIsEffectivelyAtBottom() throws Exception {
    java.util.concurrent.atomic.AtomicReference<ConversationView> ref =
        new java.util.concurrent.atomic.AtomicReference<>();
    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      new Scene(root, 900, 260);
      view.setItems(java.util.stream.IntStream.range(0, 50)
          .mapToObj(i -> (ConversationItem) ChatMessage.agent("History " + i, ""))
          .toList());
      view.setActivity(I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING), true);
      root.applyCss();
      root.layout();
      ref.set(view);
    });
    // 滚底有两次排队布局，先排空它们再模拟滚动。
    fx(() -> { });
    fx(() -> { });
    fx(() -> {
      ConversationView view = ref.get();
      javafx.scene.control.ScrollPane scroll =
          (javafx.scene.control.ScrollPane) view.lookup(".fx-conversation-scroll");
      userScrollTo(scroll, 0.25);
      assertTrue(view.lookup(".fx-jump-latest").isVisible());

      double scrollable = scroll.getContent().getBoundsInLocal().getHeight()
          - scroll.getViewportBounds().getHeight();
      // 长会话里 1/1000 的 vvalue 能对应二三十像素；这里只留 0.5px，
      // 视觉上滚动条已经贴底，按钮必须保持隐藏。
      assertTrue(scrollable > 1000, "fixture should overflow enough for a ratio gap");
      userScrollTo(scroll, 1 - 0.5 / scrollable);
      view.applyCss();
      view.layout();
      assertFalse(view.lookup(".fx-jump-latest").isVisible());
      assertTrue(view.isFollowingBottom());
    });
  }

  /** Jump to latest 是纯图标，停在滚动条一侧、完全离开消息列文字区域。 */
  @Test
  void jumpLatestSitsNearScrollbarAsIconOnly() throws Exception {
    java.util.concurrent.atomic.AtomicReference<ConversationView> ref =
        new java.util.concurrent.atomic.AtomicReference<>();
    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      Scene scene = new Scene(root, 900, 260);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/shell.css",
          "pages/conversation.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      view.setItems(java.util.stream.IntStream.range(0, 50)
          .mapToObj(i -> (ConversationItem) ChatMessage.agent("History " + i, ""))
          .toList());
      root.applyCss();
      root.layout();
      ref.set(view);
    });
    fx(() -> { });
    fx(() -> { });
    fx(() -> {
      ConversationView view = ref.get();
      javafx.scene.control.ScrollPane scroll =
          (javafx.scene.control.ScrollPane) view.lookup(".fx-conversation-scroll");
      userScrollTo(scroll, 0.25);
      view.applyCss();
      view.layout();
      javafx.scene.Node jump = view.lookup(".fx-jump-latest");
      javafx.scene.Node thread = view.lookup(".fx-thread");
      assertTrue(jump.isVisible());
      assertTrue(((com.fableui.ui.components.FButton) jump).isIconOnly(),
          "jump button should be icon-only");
      javafx.geometry.Bounds threadInView =
          view.sceneToLocal(thread.localToScene(thread.getBoundsInLocal()));
      double contentRight = threadInView.getMaxX() - 24;
      double rightEdge = jump.getLayoutX() + jump.getLayoutBounds().getWidth();
      assertEquals(ConversationView.JUMP_BUTTON_SIZE, jump.getLayoutBounds().getWidth(), 0.5,
          "icon-only button should keep a square jump-button box");
      assertTrue(rightEdge > contentRight,
          "button should sit outside the message column");
      assertTrue(view.getWidth() - rightEdge <= 20,
          "button should hug the scrollbar on the right edge");
      assertEquals(I18n.get(I18nKeys.CONVERSATION_JUMP_LATEST), jump.getAccessibleText(),
          "text moves to the tooltip / accessible name");
    });
  }

  /** 两次排队滚底期间的上滚均使旧回调作废，不抢位置、不清除新未读。 */
  @Test
  void queuedScrollDoesNotOverrideNewUserScroll() throws Exception {
    java.util.concurrent.atomic.AtomicReference<ConversationView> ref =
        new java.util.concurrent.atomic.AtomicReference<>();
    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      new Scene(root, 900, 260);
      view.setItems(java.util.stream.IntStream.range(0, 50)
          .mapToObj(i -> (ConversationItem) ChatMessage.agent("History " + i, ""))
          .toList());
      root.applyCss();
      root.layout();
      ref.set(view);
    });
    fx(() -> { });
    fx(() -> { });
    fx(() -> {
      ConversationView view = ref.get();
      var scroll = (javafx.scene.control.ScrollPane) view.lookup(".fx-conversation-scroll");
      view.scrollToLatest();
      // 在第一帧回调之前上滚并接收一条新消息。
      userScrollTo(scroll, 0.25);
      view.appendItem(ChatMessage.agent("Unread", ""));
    });
    fx(() -> {
      ConversationView view = ref.get();
      var scroll = (javafx.scene.control.ScrollPane) view.lookup(".fx-conversation-scroll");
      assertEquals(0.25, scroll.getVvalue(), 0.001);
      var jump = (javafx.scene.control.Button) view.lookup(".fx-jump-latest");
      assertTrue(jump.isVisible());
      assertEquals(I18n.get(I18nKeys.CONVERSATION_JUMP_LATEST_COUNT, 1), jump.getAccessibleText());
      view.scrollToLatest();
      // 此回调排在第一帧后、补帧前，模拟两帧之间上滚。
      Platform.runLater(() -> userScrollTo(scroll, 0.35));
    });
    fx(() -> { });
    fx(() -> {
      ConversationView view = ref.get();
      var scroll = (javafx.scene.control.ScrollPane) view.lookup(".fx-conversation-scroll");
      assertEquals(0.35, scroll.getVvalue(), 0.001);
      assertTrue(view.lookup(".fx-jump-latest").isVisible());
    });
  }

  /** Agent 首字时间在流式过程中不变，定稿后的历史重建保留同一个时间。 */
  @Test
  void assistantTimeSurvivesStreamingAndRebuild() throws Exception {
    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      new Scene(root, 900, 500);
      view.appendStreamingChunk("Hello", "09:42");
      root.applyCss();
      root.layout();
      Label time = (Label) view.lookup(".f-message-time");
      assertEquals("09:42", time.getText());
      assertTrue(time.isVisible());
      view.appendStreamingChunk(" world", "09:43");
      assertEquals("09:42", time.getText());
      String markdown = view.endStreaming();
      view.setItems(List.of(ChatMessage.agent(markdown, "09:42")));
      assertEquals("09:42", ((Label) view.lookup(".f-message-time")).getText());
      view.setItems(List.of(ChatMessage.agent("Restored without timestamp", "")));
      assertFalse(view.lookup(".f-message-time").isVisible());
    });
  }

  /** 发送后首次溢出、Markdown 延后布局及输入器改变视口高度均保持沉底，上滚仍可暂停。 */
  @Test
  void followingSurvivesDelayedLayoutAndViewportResize() throws Exception {
    var ref = new java.util.concurrent.atomic.AtomicReference<ConversationView>();
    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      new Scene(root, 700, 280);
      view.setItems(List.of(ChatMessage.user("Send", "09:42")));
      view.beginStreaming();
      view.scrollToLatest();
      view.appendStreamingChunk("Long response\n\n".repeat(70), "09:42");
      root.applyCss();
      root.layout();
      ref.set(view);
    });
    fx(() -> { });
    fx(() -> { });
    fx(() -> {
      ConversationView view = ref.get();
      var scroll = (javafx.scene.control.ScrollPane) view.lookup(".fx-conversation-scroll");
      assertEquals(1, scroll.getVvalue(), 0.001);
      view.appendStreamingChunk("\n\n```java\n" + "int n = 1;\n".repeat(60) + "```", "09:43");
      // 模拟草稿自动长高令会话视口缩小，再次换行/布局。
      view.getScene().getRoot().resize(420, 180);
      view.getScene().getRoot().layout();
    });
    fx(() -> { });
    fx(() -> { });
    fx(() -> {
      ConversationView view = ref.get();
      var scroll = (javafx.scene.control.ScrollPane) view.lookup(".fx-conversation-scroll");
      assertEquals(1, scroll.getVvalue(), 0.001);
      userScrollTo(scroll, 0.2);
      view.appendStreamingChunk("\n\nMore text".repeat(20));
      view.getScene().getRoot().layout();
    });
    fx(() -> { });
    fx(() -> { });
    fx(() -> {
      ConversationView view = ref.get();
      var scroll = (javafx.scene.control.ScrollPane) view.lookup(".fx-conversation-scroll");
      assertTrue(scroll.getVvalue() < 0.9);
      assertTrue(view.lookup(".fx-jump-latest").isVisible());
    });
  }

  /** 工具与系统消息排在活动行前，重建历史不丢当前活动。 */
  @Test
  void toolAndHistoryUpdatesKeepOneTransientTail() throws Exception {
    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      new Scene(root, 900, 500);
      root.applyCss();
      root.layout();
      view.setActivity(I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING), true);
      view.updateToolSegment(List.of());
      view.appendItem(ChatMessage.user("next", ""));
      VBox thread = (VBox) view.lookup(".fx-thread");
      assertEquals(3, thread.getChildren().size());
      assertTrue(thread.getChildren().getLast().getStyleClass().contains("fx-conversation-activity"));
      view.setItems(List.of(ChatMessage.agent("history", "")));
      assertEquals(2, thread.getChildren().size());
      assertTrue(thread.getChildren().getLast().getStyleClass().contains("fx-conversation-activity"));
      view.setActivity("", false);
      // 历史 1 条 + 隐藏的固定状态槽，活动行不因结束被摘除。
      assertEquals(2, thread.getChildren().size());
      assertFalse(thread.getChildren().getLast().isVisible());
      assertTrue(thread.getChildren().getLast().isManaged());
    });
  }

  /** 长会话窗口重建不得把活动行摘下重挂：扫光不应重启，底部状态行不能闪。 */
  @Test
  void activityRowStaysMountedAcrossWindowRebuild() throws Exception {
    fx(() -> {
      ConversationView view = new ConversationView();
      StackPane root = new StackPane(view);
      new Scene(root, 900, 400);
      view.setItems(java.util.stream.IntStream.range(0, 40)
          .mapToObj(i -> (ConversationItem) ChatMessage.agent("History " + i, "line\n".repeat(6)))
          .toList());
      view.setActivity(I18n.get(I18nKeys.UI_AGENT_STATUS_THINKING), true);
      root.applyCss();
      root.layout();
      root.applyCss();
      root.layout();
      VBox thread = (VBox) view.lookup(".fx-thread");
      Node row = view.lookup(".fx-conversation-activity");
      assertNotNull(row, "long conversation should keep the activity row");
      java.util.concurrent.atomic.AtomicInteger reparents =
          new java.util.concurrent.atomic.AtomicInteger();
      row.parentProperty().addListener((obs, oldParent, newParent) -> reparents.incrementAndGet());

      view.beginStreaming();
      view.appendStreamingChunk("chunk");
      root.applyCss();
      root.layout();
      root.applyCss();
      root.layout();

      assertEquals(0, reparents.get(),
          "window rebuild must not detach the activity row (it restarts the shimmer)");
      assertSame(row, thread.getChildren().getLast(), "activity row stays last");
      assertTrue(view.isActivityAnimating());
    });
  }

  /** 用户气泡单行正文必须上下居中：内边距对称，段落不再额外带下边距。 */
  @Test
  void userBubbleCentersSingleLineText() throws Exception {
    fx(() -> {
      com.fablecode.ui.components.FMessage message =
          com.fablecode.ui.components.FMessage.user("You", "10:05");
      message.paragraph("Review the project");
      StackPane root = new StackPane(message);
      Scene scene = new Scene(root, 720, 240);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      root.applyCss();
      root.layout();

      com.fablecode.ui.components.FMessageBody body = message.body();
      assertEquals(body.getInsets().getTop(), body.getInsets().getBottom(), 0.01,
          "bubble vertical padding must be consistent");
      double textHeight = message.lookup(".f-message-paragraph").getLayoutBounds().getHeight();
      double bubbleHeight = body.getHeight();
      assertEquals(body.getInsets().getTop() * 2 + textHeight, bubbleHeight, 1.5,
          "single-line body should fill the bubble available height, not stick to the top");
    });
  }

  /** 代码块后有正文时保留外部留白，代码块位于消息末尾时不追加空白。 */
  @Test
  void codeBlockSeparatesFollowingMessageBlock() throws Exception {
    fx(() -> {
      com.fablecode.ui.components.FMessageBody body =
          new com.fablecode.ui.components.FMessageBody();
      com.fablecode.ui.components.FCodeBlock code =
          com.fablecode.ui.components.FCodeBlock.of("text", "line one\nline two");
      body.addNode(code);
      body.paragraph("Plain text after the code block");

      StackPane root = new StackPane(body);
      Scene scene = new Scene(root, 720, 240);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      root.applyCss();
      root.layout();

      javafx.scene.Node paragraph = body.lookup(".f-message-paragraph");
      double gap = paragraph.getLayoutY() - (code.getLayoutY() + code.getHeight());
      assertEquals(12, gap, 0.5, "code block and following body need 12px external spacing");

      com.fablecode.ui.components.FMessageBody tailBody =
          new com.fablecode.ui.components.FMessageBody();
      com.fablecode.ui.components.FCodeBlock tailCode =
          com.fablecode.ui.components.FCodeBlock.of("text", "tail");
      tailBody.addNode(tailCode);
      assertNull(VBox.getMargin(tailCode), "trailing code block should not add bottom spacing");
    });
  }
}
