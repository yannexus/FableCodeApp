package com.fablecode.ui.conversation;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.control.Label;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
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
    });
  }
}
