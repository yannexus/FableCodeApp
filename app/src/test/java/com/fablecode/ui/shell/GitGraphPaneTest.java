package com.fablecode.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fablecode.git.CommitDetail;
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

  /** Enter / 双击激活一条提交：面板的回调拿到那条提交，并记住返回时的行号。 */
  @Test
  void activatesCommitWithEnter() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(20));
      settle(pane);
      List<GitHistory.Commit> activated = new ArrayList<>();
      pane.setOnActivate(activated::add);

      pane.select(2);
      assertTrue(pane.lines().handleKey(javafx.scene.input.KeyCode.ENTER));

      assertEquals(1, activated.size());
      // 列表最新在前：第 3 行对应 snapshot(20) 里的 index 17。
      assertEquals(String.format("%040d", 17), activated.get(0).hash());
    });
  }

  /** 详情态：整块替换列表，头部换成短 hash；正文、文件数、± 行数都填上。 */
  @Test
  void detailReplacesListAndShowsBodyAndFiles() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(20));
      settle(pane);
      GitHistory.Commit commit = commitOf(3);
      assertTrue(pane.lines().activate(3), "激活第 4 行");

      pane.showDetailLoading(commit);
      settle(pane);
      assertTrue(pane.detailVisible());
      assertFalse(pane.listVisible(), "详情态里列表让位");
      assertEquals(commit.shortHash(), pane.statusText());
      assertEquals(commit.hash(), pane.currentHash());
      assertEquals(commit.shortHash(), pane.detailView().hashText());
      assertEquals(I18n.get(I18nKeys.UI_GIT_GRAPH_DETAIL_LOADING),
          pane.detailView().noticeText(), "先出骨架再填内容");

      pane.setDetail(new CommitDetail("subject line\n\nbody line",
          List.of(new CommitDetail.FileChange("M", "app/src/Main.java", 12, 3),
              new CommitDetail.FileChange("A", "docs/NEW.md", 40, 0)),
          false, ""));
      settle(pane);

      assertEquals("", pane.detailView().noticeText());
      assertEquals("subject line\n\nbody line", pane.detailView().bodyText());
      assertTrue(pane.detailView().filesTitleText().contains("2"),
          pane.detailView().filesTitleText());
      assertEquals(2, pane.detailView().fileRowCount());
      List<String> counts = new ArrayList<>();
      for (Node node : pane.lookupAll(".fx-graph-detail-count")) {
        if (node instanceof Label label) {
          counts.add(label.getText());
        }
      }
      assertTrue(counts.contains("+12"), counts.toString());
      assertTrue(counts.contains("-3"), counts.toString());
    });
  }

  /** 返回列表：恢复进入前的选中行与头部文案（提交数）。 */
  @Test
  void returnToListRestoresSelectionAndStatus() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(20));
      settle(pane);
      assertTrue(pane.lines().activate(7));

      pane.showDetailLoading(commitOf(7));
      pane.setDetail(new CommitDetail("body", List.of(), false, ""));
      settle(pane);
      assertTrue(pane.detailVisible());

      pane.returnToList();
      settle(pane);

      assertFalse(pane.detailVisible());
      assertTrue(pane.listVisible());
      assertEquals(7, pane.selectedIndex(), "返回后仍停在那条提交");
      assertTrue(pane.statusText().contains("20"), pane.statusText());
    });
  }

  /** 详情里双击变更文件：回调拿到仓库内相对路径。 */
  @Test
  void fileRowOpensCommitDiff() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(5));
      settle(pane);
      List<String> opened = new ArrayList<>();
      pane.setOnOpenFile(opened::add);
      pane.lines().activate(0);
      pane.showDetailLoading(commitOf(4));
      pane.setDetail(new CommitDetail("body",
          List.of(new CommitDetail.FileChange("M", "src/A.java", 1, 1)), false, ""));
      settle(pane);

      pane.detailView().openFile(0);

      assertEquals(List.of("src/A.java"), opened);
    });
  }

  /** 详情里的提示：成功但没有文件时说明「这次提交没有文件改动」。 */
  @Test
  void detailWithNoFilesShowsEmptyHint() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(5));
      settle(pane);
      pane.showDetailLoading(commitOf(0));
      pane.setDetail(new CommitDetail("merge", List.of(), false, ""));
      settle(pane);

      assertEquals(0, pane.detailView().fileRowCount());
      assertTrue(pane.detailView().filesTitleText().contains("0"),
          pane.detailView().filesTitleText());
    });
  }

  /** 造一条与 {@link #snapshot(int)} 同形的提交。 */
  private static GitHistory.Commit commitOf(int index) {
    String hash = String.format("%040d", index);
    return new GitHistory.Commit(hash, hash.substring(0, 7),
        index == 0 ? List.of() : List.of(String.format("%040d", index - 1)),
        "author", 1_797_223_363L + index, List.of(), "commit " + index);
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
