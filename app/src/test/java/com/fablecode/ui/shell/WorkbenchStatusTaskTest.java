package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** 状态栏：后台任务优先、多任务计数、结束后回退上下文，且不再显示分支名。 */
class WorkbenchStatusTaskTest {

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

  /** 造一个已经完成布局的场景（带上主题与页面样式）。 */
  private static StackPane mount(Workbench workbench) {
    StackPane root = new StackPane(workbench);
    Scene scene = new Scene(root, 1440, 900);
    for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
        "theme/theme-dark.css", "components/components.css", "pages/panels.css", "pages/shell.css")) {
      scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
    }
    root.applyCss();
    root.layout();
    return root;
  }

  /** 状态栏文本。 */
  private static String statusBarText(StackPane root) {
    Label status = (Label) root.lookup(".f-status-text");
    assertNotNull(status, "status bar should have text");
    return status.getText();
  }

  /** 后台任务进行中时状态栏显示任务文案；多个任务追加计数；结束后回退。 */
  @Test
  void backgroundTaskTakesOverStatusBarThenFallsBack() throws Exception {
    fx(() -> {
      Workbench workbench = new Workbench("standard");
      StackPane root = mount(workbench);
      String idle = statusBarText(root);

      workbench.backgroundTasks().begin("test-fetch", BackgroundTasks.PRIORITY_GIT_WRITE,
          I18nKeys.UI_STATUS_TASK_FETCHING);
      assertEquals(I18n.get(I18nKeys.UI_STATUS_TASK_FETCHING), statusBarText(root),
          "active task should take over the status bar");

      workbench.backgroundTasks().begin("test-scan", BackgroundTasks.PRIORITY_WORKSPACE_SCAN,
          I18nKeys.UI_STATUS_TASK_SCANNING);
      assertEquals(I18n.get(I18nKeys.UI_STATUS_TASK_FETCHING) + " \u00b7 2", statusBarText(root),
          "higher priority label should win and the count should be appended");

      workbench.backgroundTasks().end("test-fetch");
      workbench.backgroundTasks().end("test-scan");
      assertEquals(idle, statusBarText(root), "status bar should fall back after tasks finish");
    });
  }

  /** 会话页签空闲时状态栏不再出现分支名。 */
  @Test
  void sessionTabDoesNotShowBranchName() throws Exception {
    fx(() -> {
      Workbench workbench = new Workbench("standard");
      StackPane root = mount(workbench);
      String text = statusBarText(root);
      assertFalse(text.contains("feature/"), "status bar must not show the git branch name");
      assertFalse(text.contains("acp-session"), "status bar must not show the git branch name");
    });
  }
}
