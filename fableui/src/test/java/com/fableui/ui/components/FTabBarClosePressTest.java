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

/**
 * 页签关闭按钮按下：即使事件 target 被重定向到页签，也不能选中页签或点亮整枚页签。
 */
class FTabBarClosePressTest {

  /** 行按下伪类。 */
  private static final PseudoClass PRESSED = PseudoClass.getPseudoClass("pressed");

  /** 启动 JavaFX。 */
  @BeforeAll
  static void startFx() throws Exception {
    FxTestHarness.startFx();
  }

  /** pickResult 指向关闭按钮时，页签保持原选中且不进入 :pressed。 */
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

      assertFalse(tabB.getPseudoClassStates().contains(PRESSED),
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

      assertFalse(tabB.getPseudoClassStates().contains(PRESSED),
          "按下点落在关闭按钮内不应点亮整个页签");
      assertEquals("a", bar.selectedId(), "按下 B 的关闭按钮不应把 B 选中");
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
    return new MouseEvent(MouseEvent.MOUSE_PRESSED, sceneX, sceneY, sceneX, sceneY,
        MouseButton.PRIMARY, 1,
        false, false, false, false, false, false, false, false, false, true, null);
  }
}
