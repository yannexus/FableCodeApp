package com.fablecode.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 右活动栏的提交图入口：与源码管理共用同一个右栏，切换时只换内容、头部与工具组。
 */
class WorkbenchGitGraphTest {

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

  /** 切到提交图：Git 面板让位，头部换成提交数标签；切回来恢复 Git 面板与分支摘要。 */
  @Test
  void switchesBetweenSourceControlAndCommitGraph() throws Exception {
    fx(() -> {
      Workbench workbench = new Workbench("standard");
      StackPane root = mount(workbench);
      assertNotNull(root.lookup(".fx-git-panel"), "默认右栏是源码管理");

      workbench.showRightPanel(Workbench.PANEL_GRAPH);
      settle(root);
      assertNull(root.lookup(".fx-git-panel"), "切到提交图后 Git 面板必须让位");
      GitGraphPane graph = (GitGraphPane) root.lookup(".fx-graph-pane");
      assertNotNull(graph);
      // 预览场景没有真实仓库：首次打开就落到「这个目录没有 Git 仓库」。
      assertEquals(I18n.get(I18nKeys.UI_GIT_GRAPH_NO_REPO), graph.noticeText());
      assertNotNull(root.lookup(".fx-graph-status"), "头部左侧要换成提交数状态");

      workbench.showRightPanel(Workbench.PANEL_GIT);
      settle(root);
      assertNotNull(root.lookup(".fx-git-panel"), "切回来必须恢复 Git 面板");
      assertNull(root.lookup(".fx-graph-pane"));
      assertNotNull(root.lookup(".fx-git-top"), "Git 头部的分支摘要要回位");
    });
  }

  /** 预览的提交详情景：面板直接进详情态，双击变更文件能打开该提交的 diff 页签。 */
  @Test
  void previewDetailScenarioOpensCommitDiffTab() throws Exception {
    fx(() -> {
      Workbench workbench = new Workbench("git-graph-detail");
      StackPane root = mount(workbench);
      settle(root);

      GitGraphPane graph = (GitGraphPane) root.lookup(".fx-graph-pane");
      assertNotNull(graph);
      assertTrue(graph.detailVisible(), "git-graph-detail 场景直接进详情");
      Node detail = root.lookup(".fx-graph-detail");
      assertNotNull(detail);
      CommitDetailView view = graph.detailView();
      assertEquals("9f3c1a2", graph.statusText(), "短 hash 只在面板头部出现一次");
      assertEquals(7, view.fileRowCount());
      assertFalse(view.bodyText().isEmpty());
      Node back = root.lookup(".fx-graph-detail-back");
      assertNotNull(back, "返回按钮挂在面板头部");
      assertTrue(back.isVisible(), "详情态头部要显示返回");

      view.openFile(0);
      settle(root);

      // 页签内容是只读 diff：预览分支直接喂 fixture，不用等后台线程。
      Node diff = root.lookup(".fx-diff-pane");
      assertNotNull(diff, "双击变更文件应打开提交内 diff 页签");
      boolean labelled = root.lookupAll(".f-tab-label").stream()
          .anyMatch(node -> node instanceof javafx.scene.control.Label label
              && label.getText().contains("9f3c1a2"));
      assertTrue(labelled, "新页签标题要带提交短 hash");
    });
  }

  /** 轮询去重口径：状态 / 截断 / 错误 / 逐条 hash 一致才算等价。 */
  @Test
  void sameHistoryComparesStateAndHashes() {
    GitHistory.Snapshot base = PreviewFixtures.gitHistory();
    assertTrue(Workbench.sameHistory(base, PreviewFixtures.gitHistory()), "同一份数据等价");
    assertTrue(Workbench.sameHistory(base, base));
    assertFalse(Workbench.sameHistory(null, base), "null 与有数据不等价");
    assertFalse(Workbench.sameHistory(base, null));

    List<GitHistory.Commit> dropped = new ArrayList<>(base.commits());
    dropped.remove(dropped.size() - 1);
    assertFalse(Workbench.sameHistory(base,
        new GitHistory.Snapshot(GitHistory.State.OK, dropped, false, "")), "少一条提交要算变过");

    assertFalse(Workbench.sameHistory(base,
        new GitHistory.Snapshot(GitHistory.State.OK, base.commits(), true, "")), "截断标记变了要重画");
    assertFalse(Workbench.sameHistory(base,
        GitHistory.Snapshot.noRepository()), "状态变了要重画");
    assertFalse(Workbench.sameHistory(base,
        new GitHistory.Snapshot(GitHistory.State.ERROR, List.of(), false, "boom")),
        "错误文案变了要重画");

    // hash 没变但参考变了（push / fetch / 建删分支）：提交图上的远端状态必须能刷新。
    GitHistory.Commit head = base.commits().get(0);
    List<GitHistory.Ref> moved = new ArrayList<>(head.refs());
    moved.add(new GitHistory.Ref("origin/main", GitHistory.RefKind.REMOTE));
    List<GitHistory.Commit> withRemote = new ArrayList<>(base.commits());
    withRemote.set(0, new GitHistory.Commit(head.hash(), head.shortHash(), head.parents(),
        head.author(), head.authorTime(), moved, head.subject()));
    assertFalse(Workbench.sameHistory(base,
        new GitHistory.Snapshot(GitHistory.State.OK, withRemote, false, "")),
        "参考变化要算变过，否则推完远端状态不刷新");
  }

  /** 最外层的场景：主题 + 页面样式都挂上，布局收敛后再断言。 */
  private static StackPane mount(Workbench workbench) {
    StackPane root = new StackPane(workbench);
    Scene scene = new Scene(root, 1440, 900);
    for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
        "theme/theme-dark.css", "components/components.css", "pages/panels.css",
        "pages/shell.css", "pages/file.css")) {
      scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
    }
    root.applyCss();
    root.layout();
    return root;
  }

  /** 布局两轮，让面板内容与头部都完成尺寸计算。 */
  private static void settle(StackPane root) {
    for (int round = 0; round < 3; round++) {
      root.applyCss();
      root.layout();
    }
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
