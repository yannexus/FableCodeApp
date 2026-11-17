package com.fablecode.ui.components;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** FButton 语义高度、内容宽度、CSS 覆盖、set 优先与 reset 回归。 */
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

  /** 默认 32，CSS 可改，set 后不被 CSS 打回，reset 后重新跟随 CSS。 */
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

      // CSS（内联样式同样走 AUTHOR 通道）覆盖默认高度。
      button.setStyle("-fx-fablecode-button-height: 24;");
      root.applyCss();
      root.layout();
      assertEquals(24, button.getButtonHeight(), 0.01);
      assertEquals(24, button.getHeight(), 0.01);

      // set 优先于 CSS：之后样式表再改也不打回。
      button.setButtonHeight(40);
      button.setStyle("-fx-fablecode-button-height: 20;");
      root.applyCss();
      root.layout();
      assertEquals(40, button.getButtonHeight(), 0.01);
      assertEquals(40, button.getHeight(), 0.01);

      // reset 交还 CSS：恢复最近一次样式表值。
      button.resetButtonHeight();
      root.applyCss();
      root.layout();
      assertEquals(20, button.getButtonHeight(), 0.01);
      assertEquals(20, button.getHeight(), 0.01);
    });
  }

  /** 文字按钮宽度由内容决定；固定宽仍走 Region 标准通道。 */
  @Test
  void textWidthFollowsContentAndStaysOverridable() throws Exception {
    fx(() -> {
      FButton shortButton = FButton.of("OK");
      FButton longButton = FButton.of("Open workspace settings");
      FButton fixed = FButton.of("OK");
      fixed.setPrefWidth(120);
      HBox box = new HBox(8, shortButton, longButton, fixed);
      StackPane root = new StackPane(box);
      new Scene(root, 640, 200);
      root.applyCss();
      root.layout();

      // auto：宽度落在计算出的 pref 宽（布局按像素向上取整），并随文案变长。
      assertTrue(shortButton.getWidth() > shortButton.getHeight(), "文字按钮宽度应大于高度");
      assertTrue(longButton.getWidth() > shortButton.getWidth(), "文案更长时宽度应更大");
      assertEquals(Math.ceil(shortButton.prefWidth(-1)), shortButton.getWidth(), 0.01,
          "未设置宽度时应落在计算出的 pref 宽（像素向上取整）");

      // 固定宽：Region 标准属性仍然有效（不参与 set > CSS 的语义通道）。
      assertEquals(120, fixed.getWidth(), 0.01, "setPrefWidth 应生效");
    });
  }

  /** 守卫：尺寸档枚举与旧档位 API 不得回归。 */
  @Test
  void noSizeEnumsOrTierApiRemain() {
    for (Class<?> nested : FButton.class.getDeclaredClasses()) {
      assertFalse("Size".equals(nested.getSimpleName()) || "IconSize".equals(nested.getSimpleName()),
          "FButton 不允许再出现尺寸档枚举：" + nested.getSimpleName());
    }
    assertThrows(NoSuchMethodException.class, () -> FButton.class.getMethod("mini"),
        "mini() 已删除，改 buttonHeight(24) 或 CSS");
    assertThrows(NoSuchMethodException.class, () -> FButton.class.getMethod("size"),
        "size() 已删除，改 buttonHeight(...) / boxSize(...) 或 CSS");
  }
}
