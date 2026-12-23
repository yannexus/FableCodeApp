package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FDrawer;
import com.fableui.ui.components.FActivityBar;
import com.fableui.ui.components.FButton;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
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
   * 左侧最外层元素与右侧最右元素的墨迹，到状态栏左右边缘的距离应一致。
   *
   * <p>右侧通知收纳固定最右，20px 盒内居中走 13px 图标，配合状态栏 8px 右内边距落到约 12。</p>
   */
  private static void assertSymmetricInsets(StackPane root, Node leftmost, String state) {
    Node bar = root.lookup(".f-status-bar");
    Bounds barBounds = bar.localToScene(bar.getLayoutBounds());
    double leftGap = leftmost.localToScene(leftmost.getLayoutBounds()).getMinX()
        - barBounds.getMinX();

    Parent actions = (Parent) root.lookup(".f-status-actions");
    assertNotNull(actions, "status bar should have right actions");
    Node rightmost = null;
    for (Node child : actions.getChildrenUnmodifiable()) {
      if (child.isVisible() && child.isManaged()) {
        rightmost = child;
      }
    }
    assertNotNull(rightmost, "status bar should expose at least the notice button");
    Bounds rightBounds = rightmostInkBounds(rightmost);
    double rightGap = barBounds.getMaxX() - rightBounds.getMaxX();

    assertEquals(12, leftGap, 1, state + "：左侧墨迹到左边缘应为 12");
    assertEquals(12, rightGap, 1.5, state + "：右侧墨迹到右边缘应为 12");
  }

  /** 取右侧最右节点的可见墨迹范围：通知按钮取内部图标，编码标签取文字。 */
  private static Bounds rightmostInkBounds(Node rightmost) {
    if (rightmost.getStyleClass().contains("fx-status-notice")) {
      Node button = rightmost.lookup(".fx-status-notice-btn");
      assertNotNull(button, "notice slot should contain the icon button");
      Node icon = ((FButton) button).getGraphic();
      assertNotNull(icon, "notice button should be icon-only");
      return icon.localToScene(icon.getLayoutBounds());
    }
    Node text = rightmost.lookup(".text");
    Node ink = text == null ? rightmost : text;
    return ink.localToScene(ink.getLayoutBounds());
  }

  /** 状态栏右侧：只读标记、编码标签在前、通知收纳固定在窗口最右；不再有旧的控制台 / Git 按钮。 */
  @Test
  void statusBarRightKeepsEncodingThenNoticeTray() throws Exception {
    fx(() -> {
      Workbench workbench = new Workbench("tabs");
      StackPane root = mount(workbench);

      List<Node> rightChildren = new ArrayList<>();
      Parent rightActions = (Parent) root.lookup(".f-status-actions");
      for (Node child : rightActions.getChildrenUnmodifiable()) {
        if (child.isVisible() && child.isManaged()) {
          rightChildren.add(child);
        }
      }
      assertEquals(3, rightChildren.size(), "右侧应只有只读标记、编码标签与通知收纳");
      assertTrue(rightChildren.get(0).getStyleClass().contains("fx-status-readonly"),
          "只读标记应在最左");
      assertTrue(rightChildren.get(1).getStyleClass().contains("fx-status-encoding"),
          "编码标签应在通知收纳左侧");
      assertTrue(rightChildren.get(2).getStyleClass().contains("fx-status-notice"),
          "通知收纳应始终在状态栏最右");

      Label readonly = (Label) rightChildren.get(0);
      assertEquals(I18n.get(I18nKeys.UI_STATUS_READONLY), readonly.getText(),
          "打开文件页签后应亮出只读标记");
      Label encoding = (Label) rightChildren.get(1);
      assertEquals("UTF-8", encoding.getText(), "fixture 文件默认 UTF-8");

      assertNull(root.lookup(".fx-status-notice-btn .text"), "通知入口应为纯图标按钮");
      for (Node button : root.lookupAll(".fx-status-btn")) {
        assertNull(button.lookup(".text"), "状态栏不应再保留旧的控制台 / Git 文字按钮");
      }
      assertSymmetricInsets(root, statusBarTextNode(root), "文件页签");
    });
  }

  /** 通知收纳：右下角卡片消失后历史仍保留；打开浮层清零未读并展示历史。 */
  @Test
  void noticeTrayKeepsHistoryAndClearsUnreadWhenOpened() throws Exception {
    fx(() -> {
      Workbench workbench = new Workbench("no-project");
      StackPane root = mount(workbench);
      workbench.noticeCenter().show(com.fablecode.ui.notify.FNotice.Level.INFO,
          "Build", "Build finished");
      assertEquals(1, workbench.noticeCenter().history().size());
      assertEquals(1, workbench.noticeCenter().unreadCount());
      Node dot = root.lookup(".fx-status-notice-dot");
      assertNotNull(dot);
      assertTrue(dot.isVisible(), "未读通知应显示圆点");

      FButton notice = (FButton) root.lookup(".fx-status-notice-btn");
      assertNotNull(notice);
      notice.fire();
      assertEquals(0, workbench.noticeCenter().unreadCount(), "打开通知收纳应清零未读");
      assertFalse(dot.isVisible(), "已读后圆点应隐藏");
      assertFalse(workbench.noticeCenter().history().isEmpty(), "历史通知不应因已读而消失");
    });
  }

  /** 控制台入口移到左侧活动栏：开关抽屉但不抢占左侧分区选中态。 */
  @Test
  void consoleEntryLivesInLeftActivityBarAndTracksDrawer() throws Exception {
    fx(() -> {
      Workbench workbench = new Workbench("no-project");
      StackPane root = mount(workbench);
      FActivityBar left = (FActivityBar) workbench.lookup(".f-activity-bar-left");
      assertNotNull(left);
      FButton console = left.item(Workbench.ITEM_CONSOLE);
      assertNotNull(console, "左侧活动栏应有控制台入口");
      FDrawer drawer = (FDrawer) workbench.lookup(".f-drawer");
      assertNotNull(drawer);
      assertTrue(drawer.isCollapsed(), "默认抽屉收起");
      assertFalse(console.isActive(), "收起时控制台入口不亮");
      String selectedBefore = left.selectedId();

      console.fire();
      assertFalse(drawer.isCollapsed(), "点击控制台入口应展开抽屉");
      assertTrue(console.isActive(), "展开后控制台入口应亮起");
      assertEquals(selectedBefore, left.selectedId(), "独立开关不应抢走左侧分区选中");

      console.fire();
      assertTrue(drawer.isCollapsed(), "再次点击应收起控制台抽屉");
      assertFalse(console.isActive(), "收起后控制台入口熄灭");
      assertEquals(selectedBefore, left.selectedId(), "收起后左侧分区选中保持不变");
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
