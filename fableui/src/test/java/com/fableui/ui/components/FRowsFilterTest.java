package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * FRows 的排除过滤器：点内部关闭按钮时，整行不进入 pressed；点行本身仍进入。
 */
class FRowsFilterTest {

  /** 行按下态伪类。 */
  private static final PseudoClass PRESSED = PseudoClass.getPseudoClass("pressed");

  /** 启动 JavaFX。 */
  @BeforeAll
  static void startFx() throws Exception {
    FxTestHarness.startFx();
  }

  /** 关闭按钮命中不点亮整行。 */
  @Test
  void closeButtonDoesNotPressTheRow() throws Exception {
    FxTestHarness.run(() -> {
      HBox row = new HBox();
      FButton close = FButton.iconOnly(new Region());
      row.getChildren().add(close);
      FRows.install(row, event -> !isInside(event.getTarget(), close));

      Event.fireEvent(close, press());
      assertFalse(row.getPseudoClassStates().contains(PRESSED),
          "点关闭按钮不应让整行进入 :pressed");

      Event.fireEvent(row, press());
      assertTrue(row.getPseudoClassStates().contains(PRESSED),
          "点行本身仍应有按下态");
    });
  }

  /** 主键按下事件。 */
  private static MouseEvent press() {
    return new MouseEvent(MouseEvent.MOUSE_PRESSED, 0, 0, 0, 0, MouseButton.PRIMARY, 1,
        false, false, false, false, false, false, false, false, false, true, null);
  }

  /** 目标节点是否为指定节点或其后代。 */
  private static boolean isInside(Object target, Node node) {
    if (!(target instanceof Node current)) {
      return false;
    }
    while (current != null) {
      if (current == node) {
        return true;
      }
      current = current.getParent();
    }
    return false;
  }
}
