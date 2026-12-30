package com.fablecode.ui.conversation;

import com.fableui.ui.components.FStatusRow;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 工具组子行更新：收起不建行，展开后只重建变化的行。
 */
class ToolGroupViewTest {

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

  /** 在 JavaFX 线程执行断言。 */
  private static void fx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      action.run();
      return null;
    });
    Platform.runLater(task);
    task.get(15, TimeUnit.SECONDS);
  }

  /** 构建一条工具活动。 */
  private static ToolActivity tool(String name, String target, ToolState state) {
    return new ToolActivity(name, "", target, ToolKind.COMMAND, state, null, "",
        List.of("detail " + name));
  }

  /** 视口高度正好等于三行字高，底部锚点落在行边界，避免顶部露出上一行下沿。 */
  @Test
  void thinkingViewportHeightMatchesExactThreeTextLines() throws Exception {
    fx(() -> {
      ToolGroupView view = new ToolGroupView();
      StackPane root = new StackPane(view);
      Scene scene = new Scene(root, 640, 360);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      root.applyCss();
      root.layout();
      view.update(List.of(tool("A", "a", ToolState.COMPLETED)));
      root.applyCss();
      root.layout();
      view.setThinking("Reasoning line that should wrap cleanly across the viewport. ".repeat(20));
      root.applyCss();
      root.layout();
      root.applyCss();
      root.layout();

      ToolThinkingViewport viewport = view.thinkingViewport();
      Label text = viewport.textNode();
      // 独立探针量字高，不改写视口 Label 的文本与内部动画/布局状态。
      Label probe = new Label("Xg\nXg\nXg");
      probe.setFont(text.getFont());
      probe.setWrapText(true);
      probe.setManaged(false);
      probe.setVisible(false);
      root.getChildren().add(probe);
      root.applyCss();
      double threeLines = probe.prefHeight(viewport.getWidth());
      root.getChildren().remove(probe);
      assertEquals(threeLines, viewport.getHeight(), 0.5,
          "thinking viewport must be exactly three text lines high");
      double lineHeight = threeLines / 3.0;
      double remainder = viewport.targetOffset() % lineHeight;
      assertTrue(remainder < 0.01 || lineHeight - remainder < 0.01,
          "bottom anchor must align to a full line boundary: target=" + viewport.targetOffset()
              + " lineHeight=" + lineHeight + " remainder=" + remainder);
      view.clearThinking();
    });
  }

  /** 思考态在固定行高内展示更多推理文本，文本更新不改变总行高度，也不拼接工具统计。 */
  @Test
  void thinkingShowsMoreContentWithoutCounts() throws Exception {
    fx(() -> {
      ToolGroupView view = new ToolGroupView();
      javafx.scene.layout.StackPane root = new javafx.scene.layout.StackPane(view);
      Scene scene = new Scene(root, 640, 360);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      root.applyCss();
      root.layout();
      view.update(List.of(tool("A", "a", ToolState.COMPLETED)));
      root.applyCss();
      root.layout();
      var summary = (javafx.scene.control.Button) view.lookup(".fx-tool-summary");
      double statsHeight = summary.getHeight();
      assertFalse(summary.isWrapText(), "normal activity summary stays single-line");

      String longThought = "Checking the failing assertion first. ".repeat(12);
      view.setThinking(longThought);
      root.applyCss();
      root.layout();
      root.applyCss();
      root.layout();

      ToolThinkingViewport viewport = view.thinkingViewport();
      Label thinking = viewport.textNode();
      assertTrue(thinking.isWrapText(), "thinking viewport wraps inside three-line window");
      assertTrue(thinking.getText().length() >= 300,
          "thinking summary should keep much more reasoning text");
      assertFalse(thinking.getText().contains("Tools"),
          "thinking state should not append tool statistics");
      assertFalse(thinking.getText().matches(".*\\d.*"),
          "thinking state should not append numeric counts");
      double firstHeight = summary.getHeight();
      assertEquals(statsHeight, firstHeight, 0.5,
          "all states reserve the same three-line height so state switches do not move the list");
      assertEquals(summary.getMinHeight(), summary.getMaxHeight(), 0.5,
          "summary height must be fixed even with stylesheets");
      assertEquals("", summary.getStyle() == null ? "" : summary.getStyle(),
          "summary height must be managed by Java, not inline styles");
      assertTrue(viewport.getHeight() > 0, "thinking viewport should have measurable height");
      assertTrue(viewport.getWidth() > 100, "thinking viewport should fill the summary width");
      assertEquals(viewport.getWidth(), thinking.getWidth(), 1.0,
          "thinking text should use the full viewport width");
      assertTrue(viewport.targetOffset() > 0, "long thought should scroll upward inside viewport");
      assertEquals(viewport.targetOffset(), viewport.scrollOffset(), 0.5,
          "first long thought starts at its bottom anchor");

      view.setThinking(longThought + " Additional tail text to scroll higher. ".repeat(4));
      root.applyCss();
      root.layout();
      assertEquals(firstHeight, summary.getHeight(), 0.5,
          "summary height must stay fixed while thinking text updates");
      assertTrue(viewport.isScrolling(), "appended reasoning should animate upward scroll");

      view.clearThinking();
      root.applyCss();
      root.layout();
      root.applyCss();
      root.layout();
      assertFalse(summary.isWrapText(), "normal summary returns to single line");
      assertEquals("Tools", summary.getText());
      assertEquals(firstHeight, summary.getHeight(), 0.5,
          "leaving thinking must not shrink summary height");
      assertEquals(summary.getMinHeight(), summary.getMaxHeight(), 0.5,
          "summary height stays fixed across states");
    });
  }

  /** 非思考内容只显示单行，但所有状态都预留同样的三行高度，切换状态不改变总行高度。 */
  @Test
  void statsStaySingleLineWhileThinkingReservesThreeLines() throws Exception {
    fx(() -> {
      ToolGroupView view = new ToolGroupView();
      javafx.scene.layout.StackPane root = new javafx.scene.layout.StackPane(view);
      Scene scene = new Scene(root, 360, 240);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      root.applyCss();
      root.layout();

      ToolActivity multiline = new ToolActivity("Ran", "", "first line\nsecond line\nthird line\nfourth line",
          ToolKind.COMMAND, ToolState.RUNNING, null, "", List.of("cmd"));
      view.update(List.of(multiline));
      root.applyCss();
      root.layout();
      var summary = (javafx.scene.control.Button) view.lookup(".fx-tool-summary");
      assertFalse(summary.isWrapText(), "tool summary stats stay single-line");
      assertFalse(summary.getText().contains("\n"), "multiline tool target is collapsed to one line");
      assertTrue(summary.getText().contains("first line second line third line fourth line"));
      double singleLineHeight = summary.getHeight();
      assertTrue(singleLineHeight >= 40, "summary always reserves the three-line height");
      assertEquals(summary.getMinHeight(), summary.getMaxHeight(), 0.5,
          "single-line tool content keeps the reserved height");

      view.update(List.of());
      view.setThinking("Reasoning stream with a different number of wrapped lines. ".repeat(8));
      root.applyCss();
      root.layout();
      root.applyCss();
      root.layout();
      double thinkingHeight = summary.getHeight();
      assertEquals(singleLineHeight, thinkingHeight, 0.5,
          "thinking uses the same reserved three-line height");
      assertEquals(summary.getMinHeight(), summary.getMaxHeight(), 0.5,
          "thinking summary height stays fixed");

      view.clearThinking();
      view.update(List.of(new ToolActivity("Ran", "", "single line",
          ToolKind.COMMAND, ToolState.COMPLETED, null, "", List.of("cmd"))));
      root.applyCss();
      root.layout();
      root.applyCss();
      root.layout();
      assertEquals(singleLineHeight, summary.getHeight(), 0.5,
          "completed summary keeps the reserved height");
      assertEquals(singleLineHeight, summary.getMaxHeight(), 0.5);
    });
  }

  /** 追加思考文本时在三行视口内向上滚动，且视口高度保持稳定。 */
  @Test
  void appendedThinkingScrollsUpwardInThreeLineWindow() throws Exception {
    fx(() -> {
      ToolGroupView view = new ToolGroupView();
      StackPane root = new StackPane(view);
      Scene scene = new Scene(root, 420, 240);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      root.applyCss();
      root.layout();
      String first = "First reasoning line with enough words to wrap across the small tool summary width. ".repeat(6);
      view.setThinking(first);
      root.applyCss();
      root.layout();
      root.applyCss();
      root.layout();
      ToolThinkingViewport viewport = view.thinkingViewport();
      assertTrue(viewport.getHeight() > 0, "viewport should reserve visible height");
      double baseOffset = viewport.scrollOffset();
      assertTrue(baseOffset > 0, "long thought should be anchored to the latest lines");
      assertEquals(baseOffset, viewport.targetOffset(), 0.5);

      String appended = first
          + "Newest reasoning continues below the previous window so the content scrolls upward. ".repeat(4);
      view.setThinking(appended);
      root.applyCss();
      root.layout();
      assertTrue(viewport.isScrolling(), "appending thought text should start an upward scroll animation");
      assertTrue(viewport.targetOffset() > baseOffset, "new text should extend the bottom anchor upward");
      assertTrue(viewport.scrollOffset() >= baseOffset, "animation should move upward, not backward");
      view.clearThinking();
    });
  }

  /** 长思考保留完整文本不再从头部截断；高频追加时滚动偏移单调向上，不回退。 */
  @Test
  void longThinkingKeepsFullTextAndScrollsMonotonically() throws Exception {
    fx(() -> {
      ToolGroupView view = new ToolGroupView();
      StackPane root = new StackPane(view);
      Scene scene = new Scene(root, 420, 240);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
        scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
      }
      root.applyCss();
      root.layout();
      StringBuilder varied = new StringBuilder();
      for (int i = 0; varied.length() < 4200; i++) {
        varied.append("token").append(i).append(' ');
      }
      String first = varied.substring(0, 4000).stripTrailing();
      view.setThinking(first);
      root.applyCss();
      root.layout();
      root.applyCss();
      root.layout();
      ToolThinkingViewport viewport = view.thinkingViewport();
      assertEquals(first, viewport.textNode().getText());
      var summary = (javafx.scene.control.Button) view.lookup(".fx-tool-summary");
      assertTrue(summary.getText().length() <= 300,
          "总行按钮只保留思考短预览，不写入完整长文本");
      double baseOffset = viewport.scrollOffset();
      assertTrue(baseOffset > 0, "long thought should fill the viewport");
      double previousOffset = baseOffset;
      double previousTarget = viewport.targetOffset();
      for (int round = 1; round <= 8; round++) {
        view.setThinking(first + " newest reasoning tail ".repeat(round));
        root.applyCss();
        root.layout();
        assertTrue(viewport.textNode().getText().startsWith(first),
            "长思考保留完整文本，不再从头部截断");
        assertTrue(viewport.textNode().getText().length() > 4000,
            "超过 4000 字符后仍保留前缀");
        assertTrue(viewport.targetOffset() >= previousTarget,
            "追加文本不应降低底部锚点");
        assertTrue(viewport.scrollOffset() >= previousOffset - 0.01,
            "高频追加时滚动偏移必须单调向上，不能先向下回跳");
        previousOffset = viewport.scrollOffset();
        previousTarget = viewport.targetOffset();
      }
      assertTrue(viewport.targetOffset() > baseOffset, "追加文本应抬高底部锚点");
      assertTrue(viewport.isScrolling(), "长思考追加应保持向上滚动动画");

      String shared = "reasoning text ".repeat(4);
      assertEquals("appended tail", ToolThinkingViewport.appendedDelta(
          "prefix " + shared, shared + "appended tail"),
          "滑动窗口重叠检测只报告新增后缀");
      assertEquals(100.0, ToolThinkingViewport.slideStartOffset(100, 120, 50), 0.01,
          "滑动追加起点不得小于当前偏移");
      assertEquals(25.0, ToolThinkingViewport.slideStartOffset(10, 120, 95), 0.01,
          "当前偏移领先时从目标前新增高度起步");
      assertEquals(80.0, ToolThinkingViewport.slideStartOffset(120, 80, 20), 0.01,
          "目标收缩时直接对齐新目标");
      assertEquals(20.0 / 0.22, ToolThinkingViewport.scrollMillis(20), 0.001,
          "动画时长按固定速度计算，不受最小 90ms 下限影响");
      assertEquals(200.0 / 0.22, ToolThinkingViewport.scrollMillis(200), 0.001,
          "动画时长按固定速度计算，不受最大 520ms 上限影响");
      view.clearThinking();
    });
  }

  /** 思考视口保留推理段落换行；总行按钮自身文本仍折叠为单行。 */
  @Test
  void thinkingKeepsParagraphBreaksInViewport() throws Exception {
    fx(() -> {
      ToolGroupView view = new ToolGroupView();
      StackPane root = new StackPane(view);
      new Scene(root, 420, 240);
      root.applyCss();
      root.layout();
      view.setThinking("first line\n\nsecond   line");
      root.applyCss();
      root.layout();
      assertEquals("first line\n\nsecond line",
          view.thinkingViewport().textNode().getText());
      var summary = (javafx.scene.control.Button) view.lookup(".fx-tool-summary");
      assertFalse(summary.getText().contains("\n"),
          "summary button text stays single-line");
    });
  }

  /** 分项行：失败 / 取消有语义状态词；命令 / 子代理或 ≥1 秒操作显示耗时，编辑增删统计优先。 */
  @Test
  void subRowsShowFailureCancelledBadgesAndDuration() throws Exception {
    fx(() -> {
      ToolGroupView view = new ToolGroupView();
      ToolActivity failed = new ToolActivity("Run", "", "mvn test", ToolKind.COMMAND,
          ToolState.FAILED, null, "2.4s", List.of("out"));
      ToolActivity cancelled = new ToolActivity("Read", "", "src/A.txt", ToolKind.READ,
          ToolState.CANCELLED, null, "0.3s", List.of("out"));
      ToolActivity edit = new ToolActivity("Edit", "", "src/Main.java", ToolKind.EDIT,
          ToolState.COMPLETED, null, "0.4s", List.of("out"), "", 3, 1);
      ToolActivity slowRead = new ToolActivity("Read", "", "src/Big.java", ToolKind.READ,
          ToolState.COMPLETED, null, "1.5s", List.of("out"));
      view.update(List.of(failed, cancelled, edit, slowRead));
      view.setExpanded(true);

      Node failedRow = view.rowAt(0);
      Label failedBadge = (Label) failedRow.lookup(".f-status-row-state");
      assertEquals("Failed", failedBadge.getText());
      assertTrue(failedBadge.getStyleClass().contains("f-status-row-state-fail"));
      assertEquals("2.4s", ((Label) failedRow.lookup(".f-status-row-duration")).getText());

      Node cancelledRow = view.rowAt(1);
      Label cancelledBadge = (Label) cancelledRow.lookup(".f-status-row-state");
      assertEquals("Cancelled", cancelledBadge.getText());
      assertTrue(cancelledBadge.getStyleClass().contains("f-status-row-state-idle"));
      assertNull(cancelledRow.lookup(".f-status-row-duration"),
          "非命令类短耗时（<1s）不展示");

      Node editRow = view.rowAt(2);
      assertNotNull(editRow.lookup(".fx-tool-diff-stats"));
      assertNull(editRow.lookup(".f-status-row-duration"),
          "编辑行的增删统计优先于耗时");

      Node readRow = view.rowAt(3);
      assertEquals("1.5s", ((Label) readRow.lookup(".f-status-row-duration")).getText());
    });
  }

  /**
   * 默认收起时不创建子行；展开后补建，并在后续更新中复用未变化的节点。
   */
  @Test
  void buildsRowsLazilyAndReusesUnchangedRows() throws Exception {
    fx(() -> {
      ToolGroupView view = new ToolGroupView();
      view.update(List.of(tool("A", "a", ToolState.RUNNING), tool("B", "b", ToolState.COMPLETED)));
      assertEquals(0, view.rowCount(), "collapsing should not create child rows");

      view.setExpanded(true);
      assertEquals(2, view.rowCount());
      var first = view.rowAt(0);
      var second = view.rowAt(1);

      view.update(List.of(tool("A", "a", ToolState.RUNNING), tool("B", "b", ToolState.COMPLETED)));
      assertSame(first, view.rowAt(0), "unchanged row should be reused");
      assertSame(second, view.rowAt(1), "unchanged row should be reused");

      view.update(List.of(tool("A", "a", ToolState.RUNNING), tool("B", "b2", ToolState.COMPLETED)));
      assertSame(first, view.rowAt(0), "changed row should be rebuilt");
      assertNotSame(second, view.rowAt(1));
    });
  }

  /** 任务与命令同时存在时：行上是任务，行尾是次级命令文本。 */
  @Test
  void rowShowsCommandHintBesideTask() throws Exception {
    fx(() -> {
      ToolGroupView view = new ToolGroupView();
      view.update(List.of(new ToolActivity("", "ui.chat.tool.command_ran", "Compile the project",
          ToolKind.COMMAND, ToolState.COMPLETED, null, "1.2s", List.of("mvn compile"),
          "mvn compile")));
      view.setExpanded(true);

      Label hint = (Label) view.rowAt(0).lookup(".f-status-row-hint");
      assertEquals("mvn compile", hint.getText());
      assertTrue(hint.isVisible(), "secondary text should be visible when a command exists");
      assertNull(hint.getTooltip(), "tool rows no longer expose tooltips");
    });
  }

  /** 无详情的行也预留 14px 空白箭头槽：名称标签与有详情的行对齐，且不显示不可用箭头。 */
  @Test
  void rowsReserveArrowSlotWithoutDetail() throws Exception {
    fx(() -> {
      ToolGroupView view = new ToolGroupView();
      ToolActivity plain = new ToolActivity("Ran", "", "mvn test", ToolKind.COMMAND,
          ToolState.RUNNING, "", "", List.of());
      ToolActivity detailed = new ToolActivity("Read", "", "C:/repo/DESIGN.md", ToolKind.READ,
          ToolState.COMPLETED, "", "", List.of("read ok"));
      view.update(List.of(plain, detailed));
      view.setExpanded(true);

      FStatusRow plainRow = (FStatusRow) view.rowAt(0);
      FStatusRow detailRow = (FStatusRow) view.rowAt(1);

      VBox root = new VBox(plainRow, detailRow);
      new Scene(root, 600, 200);
      root.applyCss();
      root.layout();

      Node twist = plainRow.lookup(".f-status-row-twist");
      assertTrue(twist.isManaged(), "no-detail row should keep the arrow slot managed");
      assertTrue(twist.isVisible(), "no-detail row should keep the arrow slot visible");
      Node arrowViewport = ((StackPane) twist).getChildren().get(0);
      assertTrue(!arrowViewport.isVisible(), "no-detail row must not show a non-functional chevron");

      Label plainName = (Label) plainRow.lookup(".f-status-row-name");
      Label detailName = (Label) detailRow.lookup(".f-status-row-name");
      assertEquals(detailName.localToScene(0, 0).getX(), plainName.localToScene(0, 0).getX(), 1.0,
          "name labels should start at the same x with or without detail");
    });
  }

  /** 带增删统计的编辑行在行尾显示 +N / -N；未知统计时不显示空节点。 */
  @Test
  void rowShowsDiffStatsOnlyWhenKnown() throws Exception {
    fx(() -> {
      ToolGroupView view = new ToolGroupView();
      ToolActivity withStats = new ToolActivity("", "", "src/Main.java", ToolKind.EDIT,
          ToolState.COMPLETED, null, "", List.of(), "", 12, 3);
      ToolActivity editUnknown = new ToolActivity("", "", "src/Other.java", ToolKind.EDIT,
          ToolState.COMPLETED, null, "", List.of());
      ToolActivity readWithStats = new ToolActivity("", "", "src/Main.java", ToolKind.READ,
          ToolState.COMPLETED, null, "", List.of(), "", 12, 3);
      view.update(List.of(withStats, editUnknown, readWithStats));
      view.setExpanded(true);

      Label add = (Label) view.rowAt(0).lookup(".fx-tool-diff-add");
      Label del = (Label) view.rowAt(0).lookup(".fx-tool-diff-del");
      assertEquals("+12", add.getText());
      assertEquals("-3", del.getText());
      assertNull(view.rowAt(1).lookup(".fx-tool-diff-stats"));
      assertNull(view.rowAt(2).lookup(".fx-tool-diff-stats"));
      assertTrue(!readWithStats.hasLineStats(), "非编辑行不得展示增删统计");
    });
  }
}
