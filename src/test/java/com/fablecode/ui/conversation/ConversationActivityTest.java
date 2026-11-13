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
import javafx.scene.Scene;
import javafx.scene.control.Label;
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

  /** FButton 三种内容模式互不串尺寸和样式，纯图标保留三档方形及激活态。 */
  @Test
  void unifiedButtonKeepsIconGeometryAndSemantics() throws Exception {
    fx(() -> {
      VBox box = new VBox();
      StackPane root = new StackPane(box);
      Scene scene = new Scene(root, 700, 500);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css")) {
        scene.getStylesheets().add(getClass().getResource("/com/fablecode/ui/" + path).toExternalForm());
      }
      for (var size : com.fablecode.ui.components.FButton.IconSize.values()) {
        var icon = com.fablecode.ui.icon.LucideIcon.create(
            com.fablecode.ui.icon.LucideIcon.Glyph.PLUS, size.iconSize(), "");
        var button = com.fablecode.ui.components.FButton.iconOnly(icon, size)
            .tooltip(I18n.get(I18nKeys.UI_TAB_NEW_SESSION));
        box.getChildren().add(button);
        // 文字高度档与变体 API 不得污染方形模式。
        button.size(com.fablecode.ui.components.FButton.Size.MINI)
            .variant(com.fablecode.ui.components.FButton.Variant.PRIMARY);
        root.applyCss();
        root.layout();
        assertEquals(size.boxSize(), button.getWidth(), 0.01);
        assertEquals(size.boxSize(), button.getHeight(), 0.01);
        assertEquals(javafx.scene.control.ContentDisplay.GRAPHIC_ONLY, button.getContentDisplay());
        assertSame(icon, button.getGraphic());
        assertFalse(button.getStyleClass().contains("f-button-primary"));
        assertFalse(button.getStyleClass().contains("f-button-mini"));
        assertEquals(button.getTooltip().getText(), button.getAccessibleText());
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
      }
      var text = com.fablecode.ui.components.FButton.of(I18n.get(I18nKeys.UI_ERROR_OPEN_LOGS));
      text.icon(new javafx.scene.image.ImageView());
      box.getChildren().add(text);
      root.applyCss();
      root.layout();
      assertEquals(32, text.getHeight(), 0.01);
      assertEquals(javafx.scene.control.ContentDisplay.LEFT, text.getContentDisplay());
      assertNull(text.iconSize());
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
      assertTrue(view.lookupAll(".f-message-caret").isEmpty());
      assertEquals("Hello world", view.endStreaming());
      view.setActivity("", false);
      assertEquals(2, thread.getChildren().size());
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
      for (AgentActivity state : List.of(AgentActivity.CONNECTING, AgentActivity.THINKING,
          AgentActivity.RUNNING_TOOL, AgentActivity.WAITING_APPROVAL, AgentActivity.CANCELLING)) {
        pane.setAgentActivity(state, I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_COMMAND));
        assertEquals(1, pane.lookupAll(".fx-conversation-activity").size());
        Label label = (Label) pane.lookup(".fx-conversation-activity-text");
        assertEquals(pane.activityText(), label.getText());
        assertTrue(label.isVisible());
      }
      pane.setState(SessionState.IDLE);
      assertNull(pane.lookup(".fx-conversation-activity"));
      pane.setState(SessionState.RUNNING);
      pane.setState(SessionState.FAILED);
      assertNull(pane.lookup(".fx-conversation-activity"));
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
          "theme/theme-dark.css", "pages/shell.css", "pages/conversation.css")) {
        scene.getStylesheets().add(getClass().getResource("/com/fablecode/ui/" + path).toExternalForm());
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
      assertTrue(summary.getText().contains("read 1 file"));
      summary.fire();
      assertTrue(group.isExpanded());
      var row = (com.fablecode.ui.components.FStatusRow) group.lookup(".fx-tool-row");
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
      assertTrue(summary.getText().contains("Ran 1 command, read 1 file"));
      row = (com.fablecode.ui.components.FStatusRow) group.lookup(".fx-tool-row");
      assertTrue(row.isExpanded());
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
          "theme/theme-dark.css", "pages/shell.css", "pages/conversation.css")) {
        scene.getStylesheets().add(getClass().getResource("/com/fablecode/ui/" + path).toExternalForm());
      }
      root.applyCss();
      root.layout();
      Label argument = (Label) group.lookup(".f-status-row-argument");
      assertEquals("$a = Get-Content README.md Write-Output $a git status", argument.getText());
      assertEquals(script, argument.getTooltip().getText());
      assertFalse(argument.isWrapText());
      assertTrue(argument.getHeight() <= 34);
      var row = (com.fablecode.ui.components.FStatusRow) group.lookup(".fx-tool-row");
      assertEquals(34, row.line().getHeight(), 0.1);
      row.setExpanded(true);
      assertEquals("input  " + script, ((Label) row.lookup(".f-status-detail-text")).getText());
      var summary = (javafx.scene.control.Button) group.lookup(".fx-tool-summary");
      assertTrue(summary.isFocusTraversable());
      assertFalse(summary.isWrapText());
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
      var button = com.fablecode.ui.components.FButton.of(
          I18n.get(I18nKeys.UI_ERROR_OPEN_LOGS),
          com.fablecode.ui.components.FButton.Variant.DEFAULT);
      var block = com.fablecode.ui.components.FErrorBlock.of(
          I18n.get(I18nKeys.UI_SESSION_FAILED), "session/prompt timed out").addAction(button);
      StackPane root = new StackPane(block);
      new Scene(root, 800, 180);
      root.applyCss();
      root.layout();
      assertEquals(javafx.geometry.Pos.CENTER_RIGHT, block.actions().getAlignment());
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
      scroll.setVvalue(0.25);
      double before = scroll.getVvalue();
      view.setActivity(I18n.get(I18nKeys.UI_AGENT_STATUS_CANCELLING), true);
      view.applyCss();
      view.layout();
      assertEquals(before, scroll.getVvalue(), 0.001);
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
      assertEquals(1, thread.getChildren().size());
    });
  }
}
