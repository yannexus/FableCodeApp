package com.fablecode.ui.components;

import com.fableui.ui.components.FTabBar;
import com.fableui.ui.components.FTabItem;
import com.fableui.ui.theme.FxThemeResources;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 页签正文的 pressed 底色必须真正落到主题 sunken 色（防止 CSS 被 active / hover 覆盖）。
 */
class FTabBarPressedStyleTest {

  /** 页签按下伪类。 */
  private static final PseudoClass PRESSED = PseudoClass.getPseudoClass("pressed");

  /** 启动 JavaFX。 */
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

  /** 非激活页签正文按下。 */
  @Test
  void inactiveTabPressedUsesSunken() throws Exception {
    runFx(() -> assertPressedColor("a", "B"));
  }

  /** 激活页签正文按下：active 的双层背景不能把 pressed 盖掉。 */
  @Test
  void activeTabPressedUsesSunken() throws Exception {
    runFx(() -> assertPressedColor("b", "B"));
  }

  /** 选中 selectedId 后按 B，断言 B 的实际背景色。 */
  private static void assertPressedColor(String selectedId, String pressedTitle) {
    FTabBar bar = new FTabBar();
    bar.addTab(FTabItem.of("a", "A"));
    bar.addTab(FTabItem.of("b", "B"));
    StackPane root = new StackPane(bar);
    Scene scene = new Scene(root, 480, 40);
    for (String css : List.of(FxThemeResources.TOKENS, FxThemeResources.TYPOGRAPHY,
        FxThemeResources.THEME_DARK, FxThemeResources.BASE,
        "/com/fablecode/ui/pages/interactions.css")) {
      scene.getStylesheets().add(FTabBarPressedStyleTest.class.getResource(css).toExternalForm());
    }
    root.applyCss();
    root.layout();
    bar.select(selectedId);

    Node tab = tab(bar, pressedTitle);
    tab.pseudoClassStateChanged(PRESSED, true);
    tab.applyCss();

    var background = ((Region) tab).getBackground();
    assertNotNull(background, "页签按下后应有背景");
    assertEquals(Color.web("#121317"), background.getFills().get(0).getFill(),
        "页签正文按下应使用 sunken #121317");
    for (var fill : background.getFills()) {
      assertEquals(0, fill.getInsets().getTop(), 0.01,
          "pressed 必须覆盖整块页签，不能继承 active 的 0 0 34 0 顶部线 insets");
      assertEquals(0, fill.getInsets().getBottom(), 0.01,
          "pressed 必须覆盖整块页签，不能继承 active 的 0 0 34 0 顶部线 insets");
    }
  }

  /** 按标题找页签视图。 */
  private static Node tab(FTabBar bar, String title) {
    for (Node node : bar.lookupAll(".f-tab")) {
      if (node.lookup(".f-tab-label") instanceof Label label && title.equals(label.getText())) {
        return node;
      }
    }
    throw new AssertionError("tab not found: " + title);
  }

  /** 在 FX 线程执行并回传异常。 */
  private static void runFx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> {
      action.run();
      return null;
    });
    Platform.runLater(task);
    task.get(15, TimeUnit.SECONDS);
  }
}
