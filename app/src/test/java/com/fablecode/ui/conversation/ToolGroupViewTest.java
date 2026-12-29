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
      String longThought = "Checking the failing assertion first. ".repeat(12);
      view.setThinking(longThought);
      root.applyCss();
      root.layout();

      var summary = (javafx.scene.control.Button) view.lookup(".fx-tool-summary");
      assertTrue(summary.isWrapText(), "summary should wrap content inside reserved height");
      assertTrue(summary.getText().length() >= 300,
          "thinking summary should keep much more reasoning text");
      assertFalse(summary.getText().contains("Tools"),
          "thinking state should not append tool statistics");
      assertFalse(summary.getText().matches(".*\\d.*"),
          "thinking state should not append numeric counts");
      double firstHeight = summary.getHeight();
      assertTrue(firstHeight > 24, "summary should reserve multi-line height");
      assertEquals(summary.getMinHeight(), summary.getMaxHeight(), 0.5,
          "summary height must be fixed even with stylesheets");
      assertEquals("", summary.getStyle() == null ? "" : summary.getStyle(),
          "summary height must be managed by Java, not inline styles");

      // 滑动窗口文本变化（行数/字符宽度变化）不得改变总行高度。
      view.setThinking("Another streamed reasoning segment with different words. ".repeat(12));
      root.applyCss();
      root.layout();
      assertEquals(firstHeight, summary.getHeight(), 0.5,
          "summary height must stay fixed while text updates");

      view.clearThinking();
      root.applyCss();
      root.layout();
      assertTrue(summary.isWrapText(), "normal summary also wraps inside reserved height");
      assertFalse(summary.getText().contains("Checking the failing assertion"));
      assertEquals("Tools", summary.getText());
      assertEquals(firstHeight, summary.getHeight(), 0.5,
          "normal summary keeps the same reserved height as thinking");
    });
  }

  /** 非思考内容出现多行（工具目标含换行 / 长文本）时总行高度也不变化，思考切换同样不改变预留高度。 */
  @Test
  void reservedSummaryHeightStaysFixedForMultilineToolContent() throws Exception {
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
      assertTrue(summary.isWrapText(), "tool summary text should be allowed to wrap");
      assertTrue(summary.getText().contains("\n"), "test setup should provide multiline tool content");
      double reserved = summary.getHeight();
      assertTrue(reserved > 24, "reserved summary height should cover multiple lines");
      assertEquals(summary.getMinHeight(), summary.getMaxHeight(), 0.5,
          "multiline tool content must not enlarge the summary row");

      view.setThinking("Reasoning stream with a different number of wrapped lines. ".repeat(8));
      root.applyCss();
      root.layout();
      assertEquals(reserved, summary.getHeight(), 0.5,
          "thinking state must reuse the same reserved height");

      view.clearThinking();
      view.update(List.of(new ToolActivity("Ran", "", "single line",
          ToolKind.COMMAND, ToolState.COMPLETED, null, "", List.of("cmd"))));
      root.applyCss();
      root.layout();
      assertEquals(reserved, summary.getHeight(), 0.5,
          "completed single-line summary must keep the same reserved height");
      assertEquals(reserved, summary.getMaxHeight(), 0.5);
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
