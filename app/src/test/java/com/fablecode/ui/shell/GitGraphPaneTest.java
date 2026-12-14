package com.fablecode.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fablecode.git.GitHistory;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 提交图面板：列表渲染、窗口化、选中与空 / 非仓库 / 失败态。
 */
class GitGraphPaneTest {

  /** 大历史：远大于视口，用来验证只渲染窗口。 */
  private static final int LARGE_HISTORY = 500;

  /** 初始化 JavaFX（离屏）。 */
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

  /** 正常历史：头部给出提交数，列表行数与数据一致，默认选中第一条。 */
  @Test
  void rendersHistoryWithStatusAndSelection() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(LARGE_HISTORY));
      settle(pane);

      assertEquals("", pane.noticeText());
      assertTrue(pane.statusText().contains(Integer.toString(LARGE_HISTORY)), pane.statusText());
      assertEquals(LARGE_HISTORY, pane.rowCount());
      assertTrue(pane.renderedRowCount() < 40,
          "视口约 17 行 + overscan，实际 " + pane.renderedRowCount());
      assertEquals(0, pane.selectedIndex(), "打开时选中最新一条");
      assertEquals(0, pane.lines().firstRenderedRow());
    });
  }

  /** 大历史只渲染窗口；滚到底能看到最后一条。 */
  @Test
  void rendersOnlyVisibleWindowAndScrollsToEnd() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(LARGE_HISTORY));
      settle(pane);

      pane.graphScroll().setVvalue(1);
      settle(pane);
      assertEquals(LARGE_HISTORY - 1, pane.lines().lastRenderedRow());
      assertTrue(pane.renderedRowCount() < 40,
          "滚动后仍只保留窗口行，实际 " + pane.renderedRowCount());
    });
  }

  /** 空仓库：提示条，不显示列表。 */
  @Test
  void emptyRepositoryShowsNotice() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(GitHistory.Snapshot.empty());
      settle(pane);
      assertEquals(I18n.get(I18nKeys.UI_GIT_GRAPH_EMPTY), pane.noticeText());
      assertEquals(0, pane.rowCount());
      assertFalse(pane.graphScroll().isVisible());
    });
  }

  /** 非仓库：提示条用「这个目录没有 Git 仓库」。 */
  @Test
  void noRepositoryShowsNotice() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(GitHistory.Snapshot.noRepository());
      settle(pane);
      assertEquals(I18n.get(I18nKeys.UI_GIT_GRAPH_NO_REPO), pane.noticeText());
      assertFalse(pane.graphScroll().isVisible());
    });
  }

  /** 刷新失败：保留上一次的列表，只在顶部说明读到的是旧数据。 */
  @Test
  void refreshFailureKeepsPreviousRows() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(40));
      settle(pane);
      assertEquals(40, pane.rowCount());

      pane.setHistory(new GitHistory.Snapshot(GitHistory.State.ERROR, List.of(), false,
          "git command timed out"));
      settle(pane);
      assertTrue(pane.noticeText().contains("git command timed out"), pane.noticeText());
      assertTrue(pane.graphScroll().isVisible(), "旧图要留着");
      assertEquals(40, pane.rowCount());
    });
  }

  /** 键盘导航：上下 / Home / End 移动选中，不越界。 */
  @Test
  void keyboardNavigationMovesSelection() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(LARGE_HISTORY));
      settle(pane);

      assertTrue(pane.lines().handleKey(javafx.scene.input.KeyCode.DOWN));
      assertEquals(1, pane.selectedIndex());
      assertTrue(pane.lines().handleKey(javafx.scene.input.KeyCode.UP));
      assertEquals(0, pane.selectedIndex());
      assertTrue(pane.lines().handleKey(javafx.scene.input.KeyCode.UP));
      assertEquals(0, pane.selectedIndex(), "第一条再向上不越界");
      assertTrue(pane.lines().handleKey(javafx.scene.input.KeyCode.END));
      assertEquals(LARGE_HISTORY - 1, pane.selectedIndex());
      assertTrue(pane.lines().handleKey(javafx.scene.input.KeyCode.HOME));
      assertEquals(0, pane.selectedIndex());
    });
  }

  /** 图形与胶囊都画出来了；行是两行文字、行高 34。 */
  @Test
  void drawsGraphAndRefChips() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(60));
      settle(pane);

      assertFalse(pane.lookupAll(".fx-graph-edge").isEmpty(), "泳道线段应已绘制");
      assertFalse(pane.lookupAll(".fx-graph-node").isEmpty(), "提交节点应已绘制");
      assertFalse(pane.lookupAll(".fx-graph-chip").isEmpty(), "最新提交应带 HEAD / 分支胶囊");

      Node row = pane.lookup(".fx-graph-row");
      assertNotNull(row);
      assertEquals(GraphLinesView.ROW_HEIGHT, row.getLayoutBounds().getHeight(), 0.5);
      assertTrue(row.lookup(".fx-graph-subject") instanceof Label);
      assertTrue(row.lookup(".fx-graph-meta") instanceof Label);
    });
  }

  /** 一条提交：HEAD / 本地分支两个胶囊都在。 */
  @Test
  void showsHeadAndBranchChips() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(1));
      settle(pane);
      List<String> chips = new ArrayList<>();
      for (Node node : pane.lookupAll(".fx-graph-chip")) {
        if (node instanceof Label label) {
          chips.add(label.getText());
        }
      }
      assertTrue(chips.contains("HEAD"), chips.toString());
      assertTrue(chips.contains("main"), chips.toString());
    });
  }

  /** 造一段线性历史；最新一条带 HEAD 与 main。 */
  private static GitHistory.Snapshot snapshot(int count) {
    List<GitHistory.Commit> commits = new ArrayList<>();
    for (int index = count - 1; index >= 0; index--) {
      String hash = String.format("%040d", index);
      List<String> parents = index == 0
          ? List.of()
          : List.of(String.format("%040d", index - 1));
      List<GitHistory.Ref> refs = index == count - 1
          ? List.of(new GitHistory.Ref("HEAD", GitHistory.RefKind.HEAD),
              new GitHistory.Ref("main", GitHistory.RefKind.LOCAL))
          : List.of();
      commits.add(new GitHistory.Commit(hash, hash.substring(0, 7), parents,
          "author", 1_797_223_363L + index, refs, "commit " + index));
    }
    return new GitHistory.Snapshot(GitHistory.State.OK, commits, false, "");
  }

  /** 反复布局，直到内容与滚动容器的尺寸收敛。 */
  private static void settle(GitGraphPane pane) {
    for (int round = 0; round < 3; round++) {
      pane.applyCss();
      pane.getParent().applyCss();
      pane.getParent().layout();
      pane.layout();
      pane.graphScroll().layout();
    }
  }

  /** 把面板挂到 288x600（右栏默认宽）的场景里并加载主题样式。 */
  private static GitGraphPane mount() {
    GitGraphPane pane = new GitGraphPane();
    StackPane root = new StackPane(pane);
    Scene scene = new Scene(root, 288, 600);
    for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
        "theme/theme-dark.css", "components/components.css", "pages/file.css")) {
      scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
    }
    root.applyCss();
    root.layout();
    return pane;
  }

  /** 在 JavaFX 线程执行断言。 */
  private static void fx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      action.run();
      return null;
    });
    Platform.runLater(task);
    task.get(30, TimeUnit.SECONDS);
  }
}
