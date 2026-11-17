package com.fablecode.ui.components;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** FButton 语义高度的默认值、CSS 覆盖、set 优先与 reset 回归。 */
class FButtonHeightTest {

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

  /** 在 JavaFX 线程执行断言，并将异常传回测试线程。 */
  private static void fx(Runnable action) throws Exception {
    FutureTask<Void> task = new FutureTask<>(() -> { action.run(); return null; });
    Platform.runLater(task);
    task.get(15, TimeUnit.SECONDS);
  }

  /** 默认 32，CSS 档位可改，set 后不被 CSS 打回，reset 后重新跟随 CSS。 */
  @Test
  void heightFollowsDefaultThenCssThenUserSet() throws Exception {
    fx(() -> {
      VBox box = new VBox();
      StackPane root = new StackPane(box);
      Scene scene = new Scene(root, 400, 300);
      for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
          "theme/theme-dark.css")) {
        scene.getStylesheets().add(getClass().getResource("/com/fablecode/ui/" + path).toExternalForm());
      }

      FButton button = FButton.of("Save");
      box.getChildren().add(button);
      root.applyCss();
      root.layout();
      assertEquals(32, button.getButtonHeight(), 0.01);
      assertEquals(32, button.getHeight(), 0.01);

      button.size(FButton.Size.MINI);
      root.applyCss();
      root.layout();
      assertEquals(24, button.getButtonHeight(), 0.01);
      assertEquals(24, button.getHeight(), 0.01);

      button.setButtonHeight(40);
      button.size(FButton.Size.TINY);
      root.applyCss();
      root.layout();
      assertEquals(40, button.getButtonHeight(), 0.01);
      assertEquals(40, button.getHeight(), 0.01);

      button.resetButtonHeight();
      root.applyCss();
      root.layout();
      assertEquals(20, button.getButtonHeight(), 0.01);
      assertEquals(20, button.getHeight(), 0.01);
    });
  }
}
