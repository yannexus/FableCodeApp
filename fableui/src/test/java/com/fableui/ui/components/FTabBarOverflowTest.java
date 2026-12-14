package com.fableui.ui.components;

import com.fableui.ui.core.FxStrings;
import com.fableui.ui.testing.FxTestHarness;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 页签溢出：页签条装不下时，两端出现翻页箭头，且只在该方向确实还有被裁掉的页签时出现。
 */
class FTabBarOverflowTest {

  private static final double NARROW = 320;

  private static final double WIDE = 1600;

  /** 启动 JavaFX。 */
  @BeforeAll
  static void startFx() throws Exception {
    FxTestHarness.startFx();
    FxTestHarness.run(() -> javafx.application.Platform.setImplicitExit(false));
  }

  /** 页签装不下时：右侧出现箭头，左侧不出现。 */
  @Test
  void overflowAtStartShowsRightArrowOnly() throws Exception {
    FxTestHarness.run(() -> {
      FTabBar bar = manyTabs(8);
      StackPane root = host(bar, NARROW);
      layoutAll(bar, root);

      assertTrue(overflowRight(bar).isVisible(), "未滚到最右侧时右侧应有翻页箭头");
      assertFalse(overflowLeft(bar).isVisible(), "还在最左侧时左侧不应有箭头");
    });
  }

  /** 点右侧箭头推进一屏，之后左侧也出现箭头。 */
  @Test
  void clickRightArrowScrollsAndRevealsLeftArrow() throws Exception {
    FxTestHarness.run(() -> {
      FTabBar bar = manyTabs(8);
      StackPane root = host(bar, NARROW);
      layoutAll(bar, root);
      ScrollPane pane = scroll(bar);

      ((FButton) overflowRight(bar)).fire();
      layoutAll(bar, root);

      assertTrue(pane.getHvalue() > 0, "点右侧箭头后应向右滚动");
      assertTrue(overflowLeft(bar).isVisible(), "滚动后左侧应出现箭头");
      assertTrue(overflowRight(bar).isVisible(), "还没滚到最后，右侧箭头仍在");
    });
  }

  /** 滚到最右：右侧箭头消失，左侧保留。 */
  @Test
  void reachedEndHidesRightArrow() throws Exception {
    FxTestHarness.run(() -> {
      FTabBar bar = manyTabs(8);
      StackPane root = host(bar, NARROW);
      layoutAll(bar, root);

      scroll(bar).setHvalue(1);
      layoutAll(bar, root);

      assertFalse(overflowRight(bar).isVisible(), "滚到最右后右侧箭头应消失");
      assertTrue(overflowLeft(bar).isVisible(), "滚到最右后左侧箭头应出现");
    });
  }

  /** 页签装得下时两个箭头都不出现。 */
  @Test
  void noOverflowHidesBothArrows() throws Exception {
    FxTestHarness.run(() -> {
      FTabBar bar = new FTabBar();
      bar.addTab(FTabItem.of("a", "A"));
      bar.addTab(FTabItem.of("b", "B"));
      StackPane root = host(bar, WIDE);
      layoutAll(bar, root);

      assertFalse(overflowLeft(bar).isVisible(), "页签装得下时左侧不应有箭头");
      assertFalse(overflowRight(bar).isVisible(), "页签装得下时右侧不应有箭头");
    });
  }

  /** 关掉多余页签、窗口又变宽后，箭头要跟着消失。 */
  @Test
  void arrowsDisappearAfterTabsFitAgain() throws Exception {
    FxTestHarness.run(() -> {
      FTabBar bar = manyTabs(8);
      StackPane root = host(bar, NARROW);
      layoutAll(bar, root);
      assertTrue(overflowRight(bar).isVisible(), "先要有溢出");

      root.setPrefWidth(WIDE);
      root.resize(WIDE, 36);
      scroll(bar).setHvalue(0);
      layoutAll(bar, root);

      assertFalse(overflowRight(bar).isVisible(), "窗口变宽后右侧箭头应消失");
      assertFalse(overflowLeft(bar).isVisible(), "窗口变宽后左侧箭头也应消失");
    });
  }

  /** 两个箭头都有可访问名称与 tooltip，方便读屏与悬停解释。 */
  @Test
  void arrowsAreAccessible() throws Exception {
    FxTestHarness.run(() -> {
      FTabBar bar = manyTabs(8);
      StackPane root = host(bar, NARROW);
      layoutAll(bar, root);

      assertEquals(FxStrings.get(FxStrings.Keys.SCROLL_TABS_LEFT),
          overflowLeft(bar).getAccessibleText(), "左侧箭头应有可访问名称");
      assertEquals(FxStrings.get(FxStrings.Keys.SCROLL_TABS_RIGHT),
          overflowRight(bar).getAccessibleText(), "右侧箭头应有可访问名称");
      Tooltip left = ((FButton) overflowLeft(bar)).getTooltip();
      Tooltip right = ((FButton) overflowRight(bar)).getTooltip();
      assertNotNull(left, "左侧箭头应有 tooltip");
      assertNotNull(right, "右侧箭头应有 tooltip");
      assertEquals(FxStrings.get(FxStrings.Keys.SCROLL_TABS_LEFT), left.getText(),
          "左侧 tooltip 文案应来自 i18n");
    });
  }

  /** 触控板横向滑动（只有 deltaX）也应滚页签，而不是被忽略。 */
  @Test
  void horizontalWheelDeltaScrollsTabs() throws Exception {
    FxTestHarness.run(() -> {
      FTabBar bar = manyTabs(8);
      StackPane root = host(bar, NARROW);
      layoutAll(bar, root);
      ScrollPane pane = scroll(bar);

      Event.fireEvent(pane, wheel(0, 40));
      layoutAll(bar, root);

      assertTrue(pane.getHvalue() > 0, "横向滑动应把页签滚起来");
    });
  }

  /** 造 n 个页签。 */
  private static FTabBar manyTabs(int n) {
    FTabBar bar = new FTabBar();
    for (int i = 0; i < n; i++) {
      bar.addTab(FTabItem.of("t" + i, "标签 " + i + " 比较长"));
    }
    return bar;
  }

  /** 把页签栏放进固定宽度的场景。 */
  private static StackPane host(FTabBar bar, double width) {
    StackPane root = new StackPane(bar);
    root.setPrefSize(width, 36);
    new Scene(root, width, 36);
    root.resize(width, 36);
    return root;
  }

  /** 反复布局：页签栏是手写 layout，视口尺寸要等 ScrollPane 自己布局后才确定。 */
  private static void layoutAll(FTabBar bar, StackPane root) {
    for (int i = 0; i < 3; i++) {
      root.applyCss();
      root.layout();
      ScrollPane pane = scroll(bar);
      pane.applyCss();
      pane.layout();
      bar.requestLayout();
      bar.layout();
    }
  }

  /** 取内部滚动容器。 */
  private static ScrollPane scroll(FTabBar bar) {
    return (ScrollPane) bar.lookup(".f-tab-bar-scroll");
  }

  /** 取左侧箭头。 */
  private static Node overflowLeft(FTabBar bar) {
    return bar.lookup(".f-tab-overflow-left");
  }

  /** 取右侧箭头。 */
  private static Node overflowRight(FTabBar bar) {
    return bar.lookup(".f-tab-overflow-right");
  }

  /** 触控板 / 鼠标滚轮事件。 */
  private static ScrollEvent wheel(double deltaX, double deltaY) {
    return new ScrollEvent(ScrollEvent.SCROLL, 20, 20, 20, 20, false, false, false, false,
        false, false, deltaX, deltaY, deltaX, deltaY,
        ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
        ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null);
  }
}
