package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import javafx.geometry.Bounds;
import javafx.geometry.Orientation;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollBar;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 浮层的纵向滚动条必须贴住卡片内缘，不能在滑块与边框之间留出一条空白带。
 *
 * <p>
 * {@code ScrollPaneSkin} 把滚动条放在 {@code ScrollPane} 的内边距之外：内边距只推内容，
 * 条本身不动。所以 5px 内边距必须加在内容层上，不能加在卡片上——加在卡片上等于把整条
 * 滚动条往里推 5px，滑块和边框之间就多出一条空背景（125% 缩放下约 9 个物理像素）。
 * </p>
 *
 * <p>
 * 这条测试盯几何关系而不是像素：滑块轨道右缘与卡片内缘（边框之内）的距离不得超过 1px。
 * </p>
 */
class PopoverScrollbarInsetTest {

  /** 初始化 JavaFX（单跑本类时也要能起 toolkit）。 */
  @BeforeAll
  static void startFx() throws Exception {
    FxTestHarness.startFx();
  }

  /** 长列表才出滚动条。 */
  @Test
  void verticalScrollbarHugsCardInnerEdge() throws Exception {
    FxTestHarness.run(() -> {
      Pane root = new Pane();
      FxTestHarness.scene(root, 800, 600);
      Button trigger = new Button("anchor");
      trigger.relocate(300, 500);
      root.getChildren().add(trigger);

      FPopover popover = new FPopover();
      for (int i = 0; i < 40; i++) {
        popover.addItem("Font item " + i);
      }
      popover.attach(trigger, FPopover.Placement.ABOVE).width(220);
      popover.toggle();
      root.applyCss();
      root.layout();

      Region card = (Region) popover.lookup(".f-popover");
      assertNotNull(card, "popover card should exist");
      ScrollBar bar = verticalBar(popover);
      assertNotNull(bar, "a 40 item list should show a vertical scrollbar");
      assertTrue(bar.isVisible(), "vertical scrollbar should be visible");

      Bounds cardBounds = card.localToScene(card.getBoundsInLocal());
      Bounds barBounds = bar.localToScene(bar.getBoundsInLocal());
      double borderRight = card.getBorder() == null ? 0 : card.getBorder().getInsets().getRight();
      double gap = cardBounds.getMaxX() - borderRight - barBounds.getMaxX();
      assertTrue(gap <= 1.0,
          "scrollbar should hug the card inner edge, gap=" + gap
              + " (padding must live on .f-popover-body, not on .f-popover)");

      popover.dispose();
    });
  }

  /** 找竖向滚动条。 */
  private static ScrollBar verticalBar(Node popover) {
    for (Node node : popover.lookupAll(".scroll-bar")) {
      if (node instanceof ScrollBar bar && bar.getOrientation() == Orientation.VERTICAL) {
        return bar;
      }
    }
    return null;
  }
}
