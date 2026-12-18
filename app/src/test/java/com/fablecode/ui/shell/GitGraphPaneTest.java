package com.fablecode.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Circle;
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

  /** 手动刷新后回到顶部：切分支 / 合并后新的 HEAD 与合并提交不能被旧滚动位置挡住。 */
  @Test
  void manualRefreshResetsScrollToTop() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(LARGE_HISTORY));
      settle(pane);
      pane.graphScroll().setVvalue(1);
      settle(pane);
      assertTrue(pane.graphScroll().getVvalue() > 0.9);

      pane.setHistory(snapshot(LARGE_HISTORY + 1), false);
      settle(pane);

      assertTrue(pane.graphScroll().getVvalue() < 0.01,
          "手动刷新必须回到最新提交，实际 vvalue=" + pane.graphScroll().getVvalue());
      assertEquals(0, pane.selectedIndex());
      assertEquals(0, pane.lines().firstRenderedRow());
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

  /** 图形与胶囊都画出来了；行是两行文字，胶囊完整落在行高内。 */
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
      assertTrue(row.lookup(".fx-graph-date") instanceof Label);
      Label chip = (Label) row.lookup(".fx-graph-chip");
      assertNotNull(chip);
      Bounds chipInRow = row.sceneToLocal(chip.localToScene(chip.getBoundsInLocal()));
      assertTrue(chipInRow.getMinY() >= -0.5,
          "胶囊顶部不应超出提交行：" + chipInRow);
      assertTrue(chipInRow.getMaxY() <= row.getLayoutBounds().getHeight() + 0.5,
          "胶囊底部不应超出提交行：" + chipInRow);
    });
  }

  /** 分支名称胶囊的颜色与所在泳道 / 节点一致，不同泳道仍可区分。 */
  @Test
  void branchChipColorMatchesLaneColor() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount(420, 600);
      String h4 = String.format("%040d", 4);
      String h3 = String.format("%040d", 3);
      String h2 = String.format("%040d", 2);
      String h1 = String.format("%040d", 1);
      List<GitHistory.Commit> commits = List.of(
          new GitHistory.Commit(h4, h4.substring(0, 7), List.of(h2, h3), "author",
              1_797_223_367L,
              List.of(new GitHistory.Ref("HEAD", GitHistory.RefKind.HEAD),
                  new GitHistory.Ref("master", GitHistory.RefKind.LOCAL),
                  new GitHistory.Ref("origin/master", GitHistory.RefKind.REMOTE),
                  new GitHistory.Ref("v1", GitHistory.RefKind.TAG)),
              "merge"),
          new GitHistory.Commit(h3, h3.substring(0, 7), List.of(h2), "author",
              1_797_223_366L, List.of(new GitHistory.Ref("feature", GitHistory.RefKind.LOCAL)),
              "feature"),
          new GitHistory.Commit(h2, h2.substring(0, 7), List.of(h1), "author",
              1_797_223_365L, List.of(), "main"),
          new GitHistory.Commit(h1, h1.substring(0, 7), List.of(), "author",
              1_797_223_364L, List.of(), "base"));
      pane.setHistory(new GitHistory.Snapshot(GitHistory.State.OK, commits, false, ""));
      settle(pane);

      Node masterRow = rowContainingChip(pane, "master");
      assertNotNull(masterRow, "应渲染 master 胶囊所在行");
      String masterLane = laneClassOf(masterRow);
      String masterTone = masterLane.replace("fx-graph-lane-", "fx-graph-chip-tone-");
      Circle masterNode = (Circle) masterRow.lookup(".fx-graph-node");
      assertNotNull(masterNode);
      for (String name : List.of("HEAD", "master", "origin/master")) {
        Label chip = chipInRow(masterRow, name);
        assertNotNull(chip, "应渲染 " + name + " 胶囊");
        assertTrue(chip.getStyleClass().contains(masterTone),
            name + " 胶囊应使用与泳道一致的色调 " + masterTone + "：" + chip.getStyleClass());
        assertEquals(masterNode.getStroke(), chip.getTextFill(),
            name + " 胶囊文字颜色应与节点 / 泳道颜色一致");
      }

      Node featureRow = rowContainingChip(pane, "feature");
      assertNotNull(featureRow, "应渲染 feature 胶囊所在行");
      String featureTone = laneClassOf(featureRow).replace("fx-graph-lane-",
          "fx-graph-chip-tone-");
      Label feature = chipInRow(featureRow, "feature");
      assertNotNull(feature);
      assertTrue(feature.getStyleClass().contains(featureTone),
          "feature 胶囊应使用自身泳道色调：" + feature.getStyleClass());
      assertFalse(featureTone.equals(masterTone), "不同泳道的分支名称应能通过颜色区分");
      Circle featureNode = (Circle) featureRow.lookup(".fx-graph-node");
      assertNotNull(featureNode);
      assertEquals(featureNode.getStroke(), feature.getTextFill(),
          "feature 胶囊文字颜色应与节点 / 泳道颜色一致");
    });
  }

  /** 找到包含指定胶囊文案的图形行。 */
  private static Node rowContainingChip(GitGraphPane pane, String text) {
    for (Node row : pane.lookupAll(".fx-graph-row")) {
      if (chipInRow(row, text) != null) {
        return row;
      }
    }
    return null;
  }

  /** 在指定行中找文案匹配的胶囊（含折起但仍在节点树里的）。 */
  private static Label chipInRow(Node row, String text) {
    for (Node node : row.lookupAll(".fx-graph-chip")) {
      if (node instanceof Label label && text.equals(label.getText())) {
        return label;
      }
    }
    return null;
  }

  /** 取一行节点上的泳道样式类。 */
  private static String laneClassOf(Node row) {
    Node node = row.lookup(".fx-graph-node");
    if (node == null) {
      throw new AssertionError("行内没有提交节点");
    }
    return node.getStyleClass().stream()
        .filter(value -> value.startsWith("fx-graph-lane-"))
        .findFirst()
        .orElseThrow(() -> new AssertionError("节点没有泳道颜色类：" + node.getStyleClass()));
  }

  /** 时间列独立：本年只显示 MM-dd，垂直居中，完整时间进 tooltip。 */
  @Test
  void dateColumnIsCompactAndCentered() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(20));
      settle(pane);

      Label date = (Label) pane.lookup(".fx-graph-date");
      assertNotNull(date, "时间列应存在");
      assertTrue(date.getText().matches("\\d{2}-\\d{2}"),
          "本年应只显示月-日：" + date.getText());
      assertNotNull(date.getTooltip(), "时间列应带完整时间 tooltip");
      assertTrue(date.getTooltip().getText().matches("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}"),
          "tooltip 应是完整时间：" + date.getTooltip().getText());

      Node row = pane.lookup(".fx-graph-row");
      assertNotNull(row);
      double rowCenter = row.localToScene(0, row.getLayoutBounds().getHeight() / 2).getY();
      double dateCenter = date.localToScene(0, date.getLayoutBounds().getHeight() / 2).getY();
      assertEquals(rowCenter, dateCenter, 1.5, "时间列应垂直居中于整行");
    });
  }

  /** 跨年提交补两位年份，且时间列右边缘仍对齐成一列。 */
  @Test
  void crossYearDateKeepsColumnAligned() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      GitHistory.Commit recent = commitAt(0, "2026-12-13T02:26:00Z");
      GitHistory.Commit older = commitAt(1, "2025-11-23T09:10:00Z");
      pane.setHistory(new GitHistory.Snapshot(GitHistory.State.OK, List.of(recent, older),
          false, ""));
      settle(pane);

      List<Label> dates = new ArrayList<>();
      for (Node node : pane.lookupAll(".fx-graph-date")) {
        if (node instanceof Label label) {
          dates.add(label);
        }
      }
      assertEquals(2, dates.size());
      assertTrue(dates.stream().anyMatch(label -> label.getText().matches("\\d{2}-\\d{2}")),
          "本年提交只显示月-日：" + dates.get(0).getText());
      assertTrue(dates.stream().anyMatch(label -> label.getText().matches("\\d{2}-\\d{2}-\\d{2}")),
          "跨年提交补年份：" + dates.get(1).getText());
      double first = dates.get(0).localToScene(dates.get(0).getWidth(), 0).getX();
      double second = dates.get(1).localToScene(dates.get(1).getWidth(), 0).getX();
      assertEquals(first, second, 0.5, "文案变宽也应右对齐在同一列");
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
      assertEquals(commit.shortHash(), pane.statusText(), "短 hash 只在面板头部出现一次");
      assertEquals(commit.hash(), pane.currentHash());
      assertNull(pane.detailView().lookup(".fx-graph-detail-hash"),
          "详情正文里不再重复显示 hash");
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

  /** 返回与复制统一在面板头部：列表态隐藏，详情态出现，返回后再次隐藏。 */
  @Test
  void backAndCopyLiveInPaneHeader() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(20));
      settle(pane);
      assertFalse(pane.backButton().isVisible(), "列表态不需要返回");
      assertFalse(pane.copyTool().isVisible(), "列表态没有可复制的 hash");
      assertTrue(pane.filterTool().isVisible(), "列表态在头部显示筛选入口");

      pane.showDetailLoading(commitOf(3));
      pane.setDetail(new CommitDetail("body", List.of(), false, ""));
      settle(pane);
      assertTrue(pane.backButton().isVisible(), "详情态显示返回");
      assertTrue(pane.copyTool().isVisible(), "详情态显示复制");
      assertFalse(pane.filterTool().isVisible(), "详情态隐藏筛选入口");
      assertTrue(pane.headerLeading().getChildren().contains(pane.backButton()),
          "返回按钮在头部左侧，与状态文案同一行");

      pane.returnToList();
      settle(pane);
      assertFalse(pane.backButton().isVisible(), "回到列表后收起返回");
      assertFalse(pane.copyTool().isVisible(), "回到列表后收起复制");
      assertTrue(pane.filterTool().isVisible(), "回到列表后恢复筛选入口");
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

  /** 长主题不横滚：单行省略、时间列仍在行右端（列表横滚会把主题压在时间列下面）。 */
  @Test
  void longSubjectEllipsizesAndKeepsDateColumn() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshotWithLongSubject("x".repeat(160)));
      settle(pane);

      assertFalse(horizontalBarVisible(pane.graphScroll()), "列表不做横向滚动");
      assertEquals(pane.graphScroll().getViewportBounds().getWidth(),
          pane.graphScroll().getContent().getLayoutBounds().getWidth(), 1.0,
          "内容应撑满视口，不撑出横向条");

      Label subject = (Label) pane.lookup(".fx-graph-subject");
      assertNotNull(subject);
      assertFalse(subject.isWrapText(), "主题保持单行");
      assertTrue(subject.getWidth() + 0.5 < subject.prefWidth(-1),
          "超宽主题应被截断：" + subject.getWidth() + " vs " + subject.prefWidth(-1));

      Label date = (Label) pane.lookup(".fx-graph-date");
      assertNotNull(date);
      double right = date.localToScene(date.getWidth(), 0).getX();
      double panelRight = pane.graphScroll().localToScene(
          pane.graphScroll().getViewportBounds().getWidth(), 0).getX();
      assertTrue(right <= panelRight + 0.5 && right > panelRight - 20,
          "时间列应贴在视口右缘：" + right + " vs " + panelRight);
    });
  }

  /** 短主题不凭空长横向条，内容撑满视口（行底色与日期列都铺到右边）。 */
  @Test
  void shortSubjectFillsViewportWithoutBar() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(20));
      settle(pane);

      assertFalse(horizontalBarVisible(pane.graphScroll()), "短主题不应出现横向滚动条");
      assertEquals(pane.graphScroll().getViewportBounds().getWidth(),
          pane.graphScroll().getContent().getLayoutBounds().getWidth(), 1.0,
          "内容应撑满视口");
    });
  }

  /** 详情里的超长文件路径不省略：出横向滚动条，滚到尾部能看到路径结尾。 */
  @Test
  void longDetailPathShowsHorizontalScrollBar() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(5));
      settle(pane);
      pane.showDetailLoading(commitOf(0));
      pane.setDetail(new CommitDetail("body",
          List.of(new CommitDetail.FileChange("M",
              "app/src/main/java/com/fablecode/ui/shell/very/deep/nested/directory/for/layout/"
                  + "tuning/GraphLinesViewFactory.java",
              12, 3)), false, ""));
      settle(pane);

      assertTrue(horizontalBarVisible(pane.detailView().detailScroll()),
          "超长路径应出现横向滚动条");
      double contentWidth = pane.detailView().detailScroll().getContent().prefWidth(-1);
      double viewport = pane.detailView().detailScroll().getViewportBounds().getWidth();
      assertTrue(contentWidth > viewport,
          "详情内容宽应大于视口宽：" + contentWidth + " vs " + viewport);

      double start = pane.detailView().detailScroll().getContent().localToScene(0, 0).getX();
      pane.detailView().detailScroll().setHvalue(1);
      settle(pane);
      double end = pane.detailView().detailScroll().getContent().localToScene(0, 0).getX();
      assertTrue(end < start - 50, "滚到尾部时详情内容应整体左移：" + start + " -> " + end);
    });
  }

  /** 详情里的短路径不出横向条，正文按内容宽折行。 */
  @Test
  void shortDetailPathFitsViewport() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(5));
      settle(pane);
      pane.showDetailLoading(commitOf(0));
      pane.setDetail(new CommitDetail("body", List.of(
          new CommitDetail.FileChange("M", "src/A.java", 1, 1)), false, ""));
      settle(pane);

      assertFalse(horizontalBarVisible(pane.detailView().detailScroll()),
          "短路径不应出现横向滚动条");
      assertEquals(pane.detailView().detailScroll().getViewportBounds().getWidth(),
          pane.detailView().detailScroll().getContent().getLayoutBounds().getWidth(), 1.0,
          "详情内容应撑满视口");
    });
  }

  /** 窄栏（200px）里三个参考放不下：折成 +N，日期仍留在视口右边。 */
  @Test
  void narrowPanelFoldsChipsAndKeepsDateInside() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount(200, 600);
      pane.setHistory(snapshotWithRefs());
      settle(pane);

      List<String> chips = visibleChips(pane);
      assertTrue(chips.stream().anyMatch(text -> text.startsWith("+")),
          "放不下时应折成 +N：" + chips);
      assertDateInsideViewport(pane);
    });
  }

  /** 当前真正显示出来的胶囊文案（没露脸的胶囊节点还留着，只是不可见）。 */
  private static List<String> visibleChips(GitGraphPane pane) {
    List<String> texts = new ArrayList<>();
    for (Node node : pane.lookupAll(".fx-graph-chip")) {
      if (node instanceof Label label && label.isVisible() && label.getParent().isVisible()) {
        texts.add(label.getText());
      }
    }
    return texts;
  }

  /** 时间列右缘不越过视口右缘（宽度变化时它最容易被顶出去）。 */
  private static void assertDateInsideViewport(GitGraphPane pane) {
    Node date = pane.lookup(".fx-graph-date");
    assertNotNull(date, "时间列应存在");
    double right = date.localToScene(date.getLayoutBounds().getWidth(), 0).getX();
    double panelRight = pane.graphScroll().localToScene(
        pane.graphScroll().getViewportBounds().getWidth(), 0).getX();
    assertTrue(right <= panelRight + 0.5,
        "日期应留在视口右侧：" + right + " vs " + panelRight);
  }

  /**
   * 拖分隔条改宽度：行实例全程不变，胶囊只按宽度增减可见数。
   *
   * <p>以前宽度一变就在同一帧重建整屏行，新行还没套上 CSS，文字先用默认字号画一帧再跳变，
   * 泳道图与文字一起抖。现在行不依赖视口宽，宽度变化只重新定位，绝不重建。</p>
   */
  @Test
  void widthDragKeepsRowInstances() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount(420, 600);
      pane.setHistory(snapshot(LARGE_HISTORY));
      settle(pane);

      Node row = pane.lookup(".fx-graph-row");
      assertNotNull(row);
      int rendered = pane.renderedRowCount();

      // 一路拖窄再拖宽：每帧换一个宽度并排一版，行与已渲染行数都不该动。
      for (int width : new int[] {400, 340, 288, 240, 200, 240, 288, 360, 420}) {
        pane.getParent().resize(width, 600);
        pass(pane);
        assertSame(row, pane.lookup(".fx-graph-row"), "宽度 " + width + " 下行被重建了");
        assertEquals(rendered, pane.renderedRowCount(), "宽度 " + width + " 下行数变了");
      }
    });
  }

  /**
   * 同一个行在宽度来回变时按宽度折 / 展胶囊：节点不重建，只是露出来的个数变。
   */
  @Test
  void widthDragFoldsAndUnfoldsChips() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount(420, 600);
      pane.setHistory(snapshotWithRefs());
      settle(pane);

      Node row = pane.lookup(".fx-graph-row");
      assertNotNull(row);
      List<String> wide = visibleChips(pane);
      // 上限三个：宽栏里 HEAD、main、origin/main 应同时露出来（远端分支不再被折掉）。
      assertTrue(wide.containsAll(List.of("HEAD", "main", "origin/main")), wide.toString());

      pane.getParent().resize(200, 600);
      settle(pane);
      assertSame(row, pane.lookup(".fx-graph-row"), "拖窄不该重建行");
      List<String> narrow = visibleChips(pane);
      assertTrue(narrow.stream().anyMatch(text -> text.startsWith("+")),
          "窄栏放不下时应折成 +N：" + narrow);
      assertTrue(narrow.size() < wide.size(),
          "窄栏露出的胶囊应更少：" + narrow + " vs " + wide);
      assertDateInsideViewport(pane);

      pane.getParent().resize(420, 600);
      settle(pane);
      assertSame(row, pane.lookup(".fx-graph-row"), "拖宽回来也不该重建行");
      assertEquals(wide, visibleChips(pane), "宽度回来胶囊应重新展开");
      assertDateInsideViewport(pane);
    });
  }

  /** 提交行显示远端状态：不在任何远端跟踪分支上的提交标 Unpushed，已推送的不标。 */
  @Test
  void marksUnpushedCommitsInRemoteStatus() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount(288, 600);
      String h0 = String.format("%040d", 10);
      String h1 = String.format("%040d", 11);
      String h2 = String.format("%040d", 12);
      List<GitHistory.Commit> commits = List.of(
          new GitHistory.Commit(h2, h2.substring(0, 7), List.of(h1), "author",
              1_797_223_365L, List.of(new GitHistory.Ref("HEAD", GitHistory.RefKind.HEAD),
                  new GitHistory.Ref("main", GitHistory.RefKind.LOCAL)), "local only"),
          new GitHistory.Commit(h1, h1.substring(0, 7), List.of(h0), "author",
              1_797_223_364L, List.of(new GitHistory.Ref("origin/main", GitHistory.RefKind.REMOTE)),
              "pushed"),
          new GitHistory.Commit(h0, h0.substring(0, 7), List.of(), "author",
              1_797_223_363L, List.of(), "base"));
      pane.setHistory(new GitHistory.Snapshot(GitHistory.State.OK, commits, false, ""));
      settle(pane);

      List<Label> badges = new ArrayList<>();
      for (Node node : pane.lookupAll(".fx-graph-unpushed")) {
        if (node instanceof Label label && label.isVisible() && label.isManaged()) {
          badges.add(label);
        }
      }
      assertEquals(1, badges.size(), "只有最新那条未推送提交应带标记");
      assertFalse(badges.get(0).getText().isBlank(), "未推送标记应有文案");
      Node firstRow = pane.lookup(".fx-graph-row");
      assertNotNull(firstRow);
      assertFalse(firstRow.lookupAll(".fx-graph-unpushed").isEmpty(), "标记应挂在第一行");

      // 推送后远端引用移到最新提交：标记消失。
      List<GitHistory.Commit> pushed = new ArrayList<>();
      pushed.add(new GitHistory.Commit(h2, h2.substring(0, 7), List.of(h1), "author",
          1_797_223_365L, List.of(new GitHistory.Ref("HEAD", GitHistory.RefKind.HEAD),
              new GitHistory.Ref("main", GitHistory.RefKind.LOCAL),
              new GitHistory.Ref("origin/main", GitHistory.RefKind.REMOTE)), "local only"));
      pushed.addAll(commits.subList(1, commits.size()));
      pane.setHistory(new GitHistory.Snapshot(GitHistory.State.OK, pushed, false, ""), true);
      settle(pane);
      long visible = pane.lookupAll(".fx-graph-unpushed").stream()
          .filter(node -> node instanceof Label label && label.isVisible() && label.isManaged())
          .count();
      assertEquals(0, visible, "origin/main 移到最新提交后不应再有未推送标记");
    });
  }

  /** 静默刷新（5 秒轮询）按 hash 找回选中行；原提交消失才退回第一行。 */
  @Test
  void silentRefreshKeepsSelectedCommit() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(10));
      settle(pane);
      pane.select(6);
      settle(pane);
      String selected = pane.selectedHash();
      assertFalse(selected.isEmpty());

      // 新提交压在最前面：原来第 6 条顺延到第 7 条，选中要跟着它走。
      pane.setHistory(prependNewHead(snapshot(10)), true);
      settle(pane);
      assertEquals(selected, pane.selectedHash(), "静默刷新后仍选中同一条提交");
      assertEquals(7, pane.selectedIndex(), "行号应随新提交顺延");
      assertTrue(pane.statusText().contains("11"), pane.statusText());

      // 原来的提交在刷新后消失（rebase / force push）：退回第一行。
      pane.setHistory(otherHistory(), true);
      settle(pane);
      assertEquals(0, pane.selectedIndex());
    });
  }

  /** 提交行右键菜单：复制 hash、创建 tag、Cherry-pick、Revert 与 Reset，回调带目标提交。 */
  @Test
  void rowMenuOffersCreateTag() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(3));
      settle(pane);
      String[] target = new String[1];
      List<GitHistory.Commit> picked = new ArrayList<>();
      pane.setOnRequestCreateTag(commit -> target[0] = commit.hash());
      pane.setOnCreateBranchAt(commit -> target[0] = "branch:" + commit.hash());
      pane.setOnCheckoutCommit(commit -> target[0] = "checkout:" + commit.hash());
      pane.setOnCherryPick(picked::addAll);
      pane.setOnRevert(commit -> target[0] = "revert:" + commit.hash());
      pane.setOnRequestReset(commit -> target[0] = "reset:" + commit.hash());

      var items = pane.lines().rowMenuFor(0).items();
      assertEquals(8, items.size(),
          "菜单应含复制、短 hash、tag、建分支、cherry-pick、revert、reset、检出");
      assertTrue(items.get(0).label().getText().toLowerCase().contains("copy"));
      assertTrue(items.get(1).label().getText().toLowerCase().contains("short"));
      assertTrue(items.get(2).label().getText().toLowerCase().contains("tag"));
      items.get(2).fire();
      assertEquals(String.format("%040d", 2), target[0]);
      items.get(3).fire();
      assertEquals("branch:" + String.format("%040d", 2), target[0]);

      items.get(4).fire();
      assertEquals(1, picked.size());
      assertEquals(String.format("%040d", 2), picked.get(0).hash());
      items.get(5).fire();
      assertEquals("revert:" + String.format("%040d", 2), target[0]);
      items.get(6).fire();
      assertEquals("reset:" + String.format("%040d", 2), target[0]);
      items.get(7).fire();
      assertEquals("checkout:" + String.format("%040d", 2), target[0]);
    });
  }

  /** 搜索框按主题过滤已加载提交，清空后恢复。 */
  @Test
  void searchFiltersCommitsAndClears() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(5));
      settle(pane);
      pane.setSearchQuery("commit 2");
      settle(pane);
      assertEquals(1, pane.rowCount());
      assertEquals("", pane.noticeText());

      pane.setSearchQuery("no-such-commit");
      settle(pane);
      assertEquals(0, pane.rowCount());
      assertEquals(I18n.get(I18nKeys.UI_GIT_GRAPH_FILTER_EMPTY), pane.noticeText());

      pane.setSearchQuery("");
      settle(pane);
      assertEquals(5, pane.rowCount());
    });
  }

  /** 搜索与路径过滤收进浮动面板：列表顶部无常驻筛选栏，头部按钮高亮表示过滤生效。 */
  @Test
  void filtersLiveInFloatingPanelAndToolShowsActiveState() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(5));
      settle(pane);
      assertNull(pane.lookup(".fx-graph-filters"), "筛选控件不应常驻占用列表高度");
      assertNull(pane.lookup(".fx-graph-filter-panel"), "浮动筛选面板未展开时不在场景里");
      assertEquals(1, pane.filterPopover().body().getChildren().size());

      pane.setSearchQuery("commit 2");
      settle(pane);
      assertEquals(1, pane.rowCount());
      assertTrue(pane.filterTool().getStyleClass().contains("filter-active"),
          "生效中的搜索过滤应高亮头部筛选入口");
      pane.setSearchQuery("");
      settle(pane);
      assertEquals(5, pane.rowCount());
      assertFalse(pane.filterTool().getStyleClass().contains("filter-active"));

      pane.submitPathFilter("src/Main.java");
      assertTrue(pane.filterTool().getStyleClass().contains("filter-active"),
          "生效中的路径过滤应高亮头部筛选入口");
      pane.submitPathFilter("");
      assertFalse(pane.filterTool().getStyleClass().contains("filter-active"));
    });
  }

  /** 路径过滤提交后通知应用层重读。 */
  @Test
  void pathFilterNotifiesApplicationLayer() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      List<String> requests = new ArrayList<>();
      pane.setOnPathFilter(requests::add);
      pane.submitPathFilter("src/Main.java");
      assertEquals(List.of("src/Main.java"), requests);
      assertEquals("src/Main.java", pane.activePathFilter());
      pane.submitPathFilter("");
      assertEquals(List.of("src/Main.java", ""), requests);
    });
  }

  /** Ctrl 多选后 Cherry-pick 按旧→新返回（图顶部最新，行号降序即旧→新）。 */
  @Test
  void multiSelectCherryPickReturnsOldestFirst() throws Exception {
    fx(() -> {
      GitGraphPane pane = mount();
      pane.setHistory(snapshot(5));
      settle(pane);
      List<GitHistory.Commit> picked = new ArrayList<>();
      pane.setOnCherryPick(picked::addAll);

      pane.select(1);
      pane.lines().toggleMulti(3);
      settle(pane);
      assertEquals(List.of(1, 3), pane.lines().selectedIndices());
      pane.lines().rowMenuFor(3).items().get(4).fire();

      assertEquals(2, picked.size());
      // 行号 3 比行号 1 更旧（列表最新在前），所以先应用行 3。
      assertEquals(String.format("%040d", 1), picked.get(0).hash());
      assertEquals(String.format("%040d", 3), picked.get(1).hash());
    });
  }

  /** 在最前面插一条新提交（父提交是原来的第一条）。 */
  private static GitHistory.Snapshot prependNewHead(GitHistory.Snapshot base) {
    List<GitHistory.Commit> commits = new ArrayList<>();
    String hash = String.format("%040d", 42);
    commits.add(new GitHistory.Commit(hash, hash.substring(0, 7),
        List.of(base.commits().get(0).hash()), "author", 1_797_300_000L,
        List.of(new GitHistory.Ref("HEAD", GitHistory.RefKind.HEAD)), "brand new commit"));
    commits.addAll(base.commits());
    return new GitHistory.Snapshot(GitHistory.State.OK, commits, false, "");
  }

  /** 另一段历史：hash 与 {@link #snapshot(int)} 不重叠，用来模拟「选中的提交没了」。 */
  private static GitHistory.Snapshot otherHistory() {
    List<GitHistory.Commit> commits = new ArrayList<>();
    for (int index = 901; index >= 900; index--) {
      String hash = String.format("%040d", index);
      commits.add(new GitHistory.Commit(hash, hash.substring(0, 7), List.of(), "author",
          1_797_223_363L + index, List.of(), "other " + index));
    }
    return new GitHistory.Snapshot(GitHistory.State.OK, commits, false, "");
  }

  /** 横向滚动条是否可见（只在给定节点里找，列表与详情各有一条滚动容器）。 */
  private static boolean horizontalBarVisible(Node scope) {
    Node bar = scope.lookup(".scroll-bar:horizontal");
    return bar != null && bar.isVisible();
  }

  /** 造一条提交，三个参考：HEAD / 本地分支 / 远端分支。 */
  private static GitHistory.Snapshot snapshotWithRefs() {
    String hash = String.format("%040d", 1);
    GitHistory.Commit commit = new GitHistory.Commit(hash, hash.substring(0, 7), List.of(),
        "author", 1_797_223_363L,
        List.of(new GitHistory.Ref("HEAD", GitHistory.RefKind.HEAD),
            new GitHistory.Ref("main", GitHistory.RefKind.LOCAL),
            new GitHistory.Ref("origin/main", GitHistory.RefKind.REMOTE)),
        "commit 1");
    return new GitHistory.Snapshot(GitHistory.State.OK, List.of(commit), false, "");
  }

  /** 造一条指定时间的提交（无父提交）。 */
  private static GitHistory.Commit commitAt(int index, String instant) {
    String hash = String.format("%040d", index);
    return new GitHistory.Commit(hash, hash.substring(0, 7), List.of(), "author",
        java.time.Instant.parse(instant).getEpochSecond(), List.of(), "commit " + index);
  }

  /** 造一条与 {@link #snapshot(int)} 同形的提交。 */
  private static GitHistory.Commit commitOf(int index) {
    String hash = String.format("%040d", index);
    return new GitHistory.Commit(hash, hash.substring(0, 7),
        index == 0 ? List.of() : List.of(String.format("%040d", index - 1)),
        "author", 1_797_223_363L + index, List.of(), "commit " + index);
  }

  /** 造一段线性历史；所有提交用同一个长主题（验横向滚动）。 */
  private static GitHistory.Snapshot snapshotWithLongSubject(String subject) {
    List<GitHistory.Commit> commits = new ArrayList<>();
    for (int index = 4; index >= 0; index--) {
      String hash = String.format("%040d", index);
      List<String> parents = index == 0
          ? List.of()
          : List.of(String.format("%040d", index - 1));
      List<GitHistory.Ref> refs = index == 4
          ? List.of(new GitHistory.Ref("HEAD", GitHistory.RefKind.HEAD))
          : List.of();
      commits.add(new GitHistory.Commit(hash, hash.substring(0, 7), parents,
          "author", 1_797_223_363L + index, refs, subject));
    }
    return new GitHistory.Snapshot(GitHistory.State.OK, commits, false, "");
  }

  /** 造一段线性历史；最新一条带 HEAD 与 main。 */
  private static GitHistory.Snapshot snapshot(int count) {    List<GitHistory.Commit> commits = new ArrayList<>();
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
      pass(pane);
    }
  }

  /** 排一版（约一帧）：CSS + 场景根 + 面板 + 滚动容器各排一次。 */
  private static void pass(GitGraphPane pane) {
    pane.applyCss();
    pane.getParent().applyCss();
    pane.getParent().layout();
    pane.layout();
    pane.graphScroll().layout();
  }

  /** 把面板挂到 288x600（右栏默认宽）的场景里并加载主题样式。 */
  private static GitGraphPane mount() {
    return mount(288, 600);
  }

  /** 把面板挂到指定尺寸的场景里并加载主题样式。 */
  private static GitGraphPane mount(double width, double height) {
    GitGraphPane pane = new GitGraphPane();
    StackPane root = new StackPane(pane);
    Scene scene = new Scene(root, width, height);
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
