package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import java.util.List;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.PickResult;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 页签关闭按钮按下：即使事件 target 被重定向到页签，也不能选中页签或点亮整枚页签。
 */
class FTabBarClosePressTest {

  /** 页签正文按下伪类（自定义，避开 Node 自动向祖先传播的内置 :pressed）。 */
  private static final PseudoClass TAB_PRESSED = PseudoClass.getPseudoClass("tab-pressed");

  /** 启动 JavaFX。 */
  @BeforeAll
  static void startFx() throws Exception {
    FxTestHarness.startFx();
    // 真实窗口用例关闭最后一个 Stage 时不能让 JavaFX 退出，否则后续用例的 runLater 永远不执行。
    FxTestHarness.run(() -> javafx.application.Platform.setImplicitExit(false));
  }

  /** pickResult 指向关闭按钮时，页签保持原选中且不进入 :tab-pressed。 */
  @Test
  void closePickDoesNotSelectOrPressTab() throws Exception {
    FxTestHarness.run(() -> {
      FTabBar bar = new FTabBar();
      bar.addTab(FTabItem.of("a", "A"));
      bar.addTab(FTabItem.of("b", "B"));
      StackPane root = new StackPane(bar);
      new Scene(root, 480, 36);
      root.applyCss();
      root.layout();
      bar.select("a");

      Node tabB = tab(bar, "B");
      Node closeB = tabB.lookup(".f-tab-close");
      assertNotNull(closeB, "B 页签应有关闭按钮");

      Event.fireEvent(tabB, pressWithPick(closeB));

      assertFalse(tabB.getPseudoClassStates().contains(TAB_PRESSED),
          "关闭按钮按下不应点亮整个页签");
      assertEquals("a", bar.selectedId(), "按下 B 的关闭按钮不应把 B 选中");
    });
  }

  /** 事件 target 是页签、pickResult 为 null 时，按坐标落在关闭按钮内仍不能点亮页签。 */
  @Test
  void closeGeometryDoesNotSelectOrPressTab() throws Exception {
    FxTestHarness.run(() -> {
      FTabBar bar = new FTabBar();
      bar.addTab(FTabItem.of("a", "A"));
      bar.addTab(FTabItem.of("b", "B"));
      StackPane root = new StackPane(bar);
      new Scene(root, 480, 36);
      root.applyCss();
      root.layout();
      bar.select("a");

      Node tabB = tab(bar, "B");
      Node closeB = tabB.lookup(".f-tab-close");
      assertNotNull(closeB, "B 页签应有关闭按钮");
      // 模拟悬停后的可见 / 可点击状态，坐标仍是真实布局位置。
      closeB.setOpacity(1);
      closeB.setMouseTransparent(false);
      var center = closeB.localToScene(closeB.getBoundsInLocal().getCenterX(),
          closeB.getBoundsInLocal().getCenterY());

      Event.fireEvent(tabB, pressAt(center.getX(), center.getY()));

      assertFalse(tabB.getPseudoClassStates().contains(TAB_PRESSED),
          "按下点落在关闭按钮内不应点亮整个页签");
      assertEquals("a", bar.selectedId(), "按下 B 的关闭按钮不应把 B 选中");
    });
  }

  /** 悬停刚触发、关闭按钮仍 mouseTransparent 但已淡入时，按坐标仍应视为关闭手势。 */
  @Test
  void fadingInCloseStillCountsAsCloseGesture() throws Exception {
    FxTestHarness.run(() -> {
      FTabBar bar = new FTabBar();
      bar.addTab(FTabItem.of("a", "A"));
      bar.addTab(FTabItem.of("b", "B"));
      StackPane root = new StackPane(bar);
      new Scene(root, 480, 36);
      root.applyCss();
      root.layout();
      bar.select("a");

      Node tabB = tab(bar, "B");
      Node closeB = tabB.lookup(".f-tab-close");
      assertNotNull(closeB, "B 页签应有关闭按钮");
      // 模拟悬停监听还没来得及把 mouseTransparent 置 false 的那一帧。
      closeB.setOpacity(1);
      closeB.setMouseTransparent(true);
      var center = closeB.localToScene(closeB.getBoundsInLocal().getCenterX(),
          closeB.getBoundsInLocal().getCenterY());

      Event.fireEvent(tabB, pressAt(center.getX(), center.getY()));

      assertFalse(tabB.getPseudoClassStates().contains(TAB_PRESSED),
          "关闭按钮刚淡入时按下也不应点亮整个页签");
      assertEquals("a", bar.selectedId(), "关闭按钮刚淡入时按下也不应选中 B");
    });
  }

  /**
   * 按下点落在关闭按钮视觉盒外 2px（命中容差内）时，仍不能点亮页签；抬起后应补一次关闭。
   */
  @Test
  void nearMissCloseStillCountsAsCloseGesture() throws Exception {
    FxTestHarness.run(() -> {
      FTabBar bar = new FTabBar();
      bar.addTab(FTabItem.of("a", "A"));
      bar.addTab(FTabItem.of("b", "B"));
      StackPane root = new StackPane(bar);
      new Scene(root, 480, 36);
      root.applyCss();
      root.layout();
      bar.select("a");

      Node tabB = tab(bar, "B");
      Node closeB = tabB.lookup(".f-tab-close");
      assertNotNull(closeB, "B 页签应有关闭按钮");
      closeB.setOpacity(1);
      closeB.setMouseTransparent(false);
      var bounds = closeB.localToScene(closeB.getBoundsInLocal());
      // 视觉盒左侧 2px：按 18px 盒算已经出界，但真实鼠标常落在这里。
      double x = bounds.getMinX() - 2;
      double y = bounds.getCenterY();

      Event.fireEvent(tabB, mouseAt(MouseEvent.MOUSE_PRESSED, x, y));

      assertFalse(tabB.getPseudoClassStates().contains(TAB_PRESSED),
          "X 边缘 2px 内按下也不应点亮整个页签");
      assertEquals("a", bar.selectedId(), "X 边缘按下不应选中 B");

      Event.fireEvent(tabB, mouseAt(MouseEvent.MOUSE_RELEASED, x, y));

      assertEquals(1, bar.tabs().size(), "X 边缘抬起应补一次关闭，而不是只吞掉按下");
    });
  }

  /** 关闭按钮自己的按下不应冒泡点亮整枚页签。 */
  @Test
  void closeButtonPressDoesNotPressTab() throws Exception {
    FxTestHarness.run(() -> {
      FTabBar bar = new FTabBar();
      bar.addTab(FTabItem.of("a", "A"));
      StackPane root = new StackPane(bar);
      new Scene(root, 480, 36);
      root.applyCss();
      root.layout();
      bar.select("a");

      Node tabA = tab(bar, "A");
      Node closeA = tabA.lookup(".f-tab-close");
      assertNotNull(closeA, "A 页签应有关闭按钮");
      var center = closeA.localToScene(closeA.getBoundsInLocal().getCenterX(),
          closeA.getBoundsInLocal().getCenterY());

      Event.fireEvent(closeA, pressAt(center.getX(), center.getY()));

      assertFalse(tabA.getPseudoClassStates().contains(TAB_PRESSED),
          "按关闭按钮不应点亮页签 tab-pressed");
      assertEquals("a", bar.selectedId(), "按关闭按钮不应改变选中页签");

      Event.fireEvent(closeA, mouseAt(MouseEvent.MOUSE_RELEASED,
          center.getX(), center.getY()));
      assertEquals(0, bar.tabs().size(), "关闭按钮按下后抬起应关闭页签");
    });
  }

  /** 关闭按钮尚未淡入、仍 mouseTransparent 时，按在 X 槽位也不能点亮页签。 */
  @Test
  void hiddenCloseSlotDoesNotPressTab() throws Exception {
    FxTestHarness.run(() -> {
      FTabBar bar = new FTabBar();
      bar.addTab(FTabItem.of("a", "A"));
      bar.addTab(FTabItem.of("b", "B"));
      StackPane root = new StackPane(bar);
      new Scene(root, 480, 36);
      root.applyCss();
      root.layout();
      bar.select("a");

      Node tabB = tab(bar, "B");
      Node closeB = tabB.lookup(".f-tab-close");
      assertNotNull(closeB, "B 页签应有关闭按钮");
      closeB.setOpacity(0);
      closeB.setMouseTransparent(true);
      var center = closeB.localToScene(closeB.getBoundsInLocal().getCenterX(),
          closeB.getBoundsInLocal().getCenterY());

      Event.fireEvent(tabB, pressAt(center.getX(), center.getY()));

      assertFalse(tabB.getPseudoClassStates().contains(TAB_PRESSED),
          "X 尚未淡入时按在槽位也不应点亮整枚页签");
      assertEquals("a", bar.selectedId(), "X 尚未淡入时按在槽位不应选中 B");

      Event.fireEvent(tabB, mouseAt(MouseEvent.MOUSE_RELEASED, center.getX(), center.getY()));
      assertEquals(1, bar.tabs().size(), "关闭槽位抬起仍应关闭 B");
    });
  }

  /** 页签正文按下仍应正常选中并点亮 tab-pressed，不能因为关闭手势判断过宽而失效。 */
  @Test
  void labelPressStillPressesAndSelectsTab() throws Exception {
    FxTestHarness.run(() -> {
      FTabBar bar = new FTabBar();
      bar.addTab(FTabItem.of("a", "A"));
      bar.addTab(FTabItem.of("b", "B"));
      StackPane root = new StackPane(bar);
      new Scene(root, 480, 36);
      root.applyCss();
      root.layout();
      bar.select("a");

      Node tabB = tab(bar, "B");
      assertFalse(tabB.getStyleClass().contains("f-row"),
          "页签不应再挂 f-row，避免通用 .f-row:pressed 把整枚页签刷成 sunken");
      var labelPoint = tabB.localToScene(12, tabB.getBoundsInLocal().getCenterY());

      Event.fireEvent(tabB, pressAt(labelPoint.getX(), labelPoint.getY()));

      assertTrue(tabB.getPseudoClassStates().contains(TAB_PRESSED),
          "页签正文按下仍应点亮 tab-pressed");
      assertEquals("b", bar.selectedId(), "页签正文按下应选中 B");
    });
  }

  /** 按标题找页签视图。 */
  private static Node tab(FTabBar bar, String title) {
    List<Node> tabs = bar.lookupAll(".f-tab").stream().toList();
    for (Node node : tabs) {
      if (node.lookup(".f-tab-label") instanceof Label label && title.equals(label.getText())) {
        return node;
      }
    }
    throw new AssertionError("tab not found: " + title);
  }

  /** 主键按下，pickResult 仍指向真实命中的关闭按钮。 */
  private static MouseEvent pressWithPick(Node picked) {
    return new MouseEvent(MouseEvent.MOUSE_PRESSED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
        false, false, false, false, false, false, false, false, false, true,
        new PickResult(picked, 10, 10));
  }

  /** 主键按下，只有场景坐标，没有 pickResult。 */
  private static MouseEvent pressAt(double sceneX, double sceneY) {
    return mouseAt(MouseEvent.MOUSE_PRESSED, sceneX, sceneY);
  }

  /** 主键鼠标事件，只有场景坐标，没有 pickResult。 */
  private static MouseEvent mouseAt(javafx.event.EventType<MouseEvent> type,
      double sceneX, double sceneY) {
    return new MouseEvent(type, sceneX, sceneY, sceneX, sceneY,
        MouseButton.PRIMARY, 1,
        false, false, false, false, false, false, false, false, false, true, null);
  }
}
