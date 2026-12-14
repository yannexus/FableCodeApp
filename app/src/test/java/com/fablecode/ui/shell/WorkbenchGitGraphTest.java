package com.fablecode.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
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
