package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
    return statusBarTextNode(root).getText();
  }

  /** 状态栏文本节点。 */
  private static Label statusBarTextNode(StackPane root) {
    Label status = (Label) root.lookup(".f-status-text");
    assertNotNull(status, "status bar should have text");
    return status;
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

  /** 后台任务进行时左侧指示器旋转；结束后停转；左右墨迹到窗口边缘等距（空闲不占槽）。 */
  @Test
  void statusTaskIndicatorSpinsOnlyWhileBusy() throws Exception {
    fx(() -> {
      Workbench workbench = new Workbench("standard");
      StackPane root = mount(workbench);
      StatusTaskIndicator indicator = workbench.statusTask();
      assertNotNull(indicator, "状态栏应持有后台任务指示器");
      assertFalse(indicator.isActive(), "空闲时指示器不应处于进行中");
      assertFalse(indicator.isRunning(), "空闲时旋转必须停表");
      assertFalse(indicator.node().isManaged(), "空闲时指示器不占位，状态文字回到栏左边距");
      assertSymmetricInsets(root, statusBarTextNode(root), "空闲");

      workbench.backgroundTasks().begin("test-fetch", BackgroundTasks.PRIORITY_GIT_WRITE,
          I18nKeys.UI_STATUS_TASK_FETCHING);
      assertTrue(indicator.isActive(), "有任务时指示器应进入进行中");
      assertTrue(indicator.isRunning(), "已挂载且有任务时旋转应在跑");
      assertTrue(indicator.node().isManaged(), "有任务时指示器插入占位");
      assertSymmetricInsets(root, indicator.node(), "进行中");

      workbench.backgroundTasks().end("test-fetch");
      assertFalse(indicator.isActive(), "任务结束后指示器应退出进行中");
      assertFalse(indicator.isRunning(), "任务结束后旋转必须停表");
      assertFalse(indicator.node().isManaged(), "任务结束后指示器收起占位");
    });
  }

  /**
   * 左侧最外层元素与右侧最后一个按钮文字的墨迹，到状态栏左右边缘的距离应一致。
   *
   * <p>右侧按钮自带 {@code .f-button-bare} 的 7px 内边距，栏右内边距因此只有 5；三者之和
   * 要落回和左侧相同的约 12，否则状态栏看着就是一边贴边、一边空荡。</p>
   */
  private static void assertSymmetricInsets(StackPane root, Node leftmost, String state) {
    Node bar = root.lookup(".f-status-bar");
    Bounds barBounds = bar.localToScene(bar.getLayoutBounds());
    double leftGap = leftmost.localToScene(leftmost.getLayoutBounds()).getMinX()
        - barBounds.getMinX();

    List<Node> buttons = root.lookupAll(".fx-status-btn").stream().toList();
    Node lastButton = buttons.get(buttons.size() - 1);
    Node lastText = lastButton.lookup(".text");
    assertNotNull(lastText, "右侧最后一个按钮应有文字");
    double rightGap = barBounds.getMaxX()
        - lastText.localToScene(lastText.getLayoutBounds()).getMaxX();

    assertEquals(12, leftGap, 1, state + "：左侧墨迹到左边缘应为 12");
    assertEquals(12, rightGap, 1.5, state + "：右侧墨迹到右边缘应为 12");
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
