package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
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
    FxTestHarness.startFx();
  }

  /** 默认 32，CSS 可改，set 后不被 CSS 打回，reset 后重新跟随 CSS。 */
  @Test
  void heightFollowsDefaultThenCssThenUserSet() throws Exception {
    FxTestHarness.run(() -> {
      VBox box = new VBox();
      StackPane root = new StackPane(box);
      FxTestHarness.scene(root, 400, 300);

      FButton button = FButton.of("Save");
      box.getChildren().add(button);
      root.applyCss();
      root.layout();
      assertEquals(32, button.getButtonHeight(), 0.01);
      assertEquals(32, button.getHeight(), 0.01);

      // CSS（内联样式同样走 AUTHOR 通道）覆盖默认高度。
      button.setStyle("-fx-fableui-button-height: 24;");
      root.applyCss();
      root.layout();
      assertEquals(24, button.getButtonHeight(), 0.01);
      assertEquals(24, button.getHeight(), 0.01);

      // set 优先于 CSS：之后样式表再改也不打回。
      button.setButtonHeight(40);
      button.setStyle("-fx-fableui-button-height: 20;");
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
    FxTestHarness.run(() -> {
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
      assertTrue(shortButton.getWidth() > shortButton.getHeight(), "text button width should be greater than height");
      assertTrue(longButton.getWidth() > shortButton.getWidth(), "width should be greater when the text is longer");
      assertEquals(Math.ceil(shortButton.prefWidth(-1)), shortButton.getWidth(), 0.01,
          "when no width is set it should fall back to the computed pref width (round up to integer pixels)");

      // 固定宽：Region 标准属性仍然有效（不参与 set > CSS 的语义通道）。
      assertEquals(120, fixed.getWidth(), 0.01, "setPrefWidth should take effect");
    });
  }

  /** 守卫：尺寸档枚举与旧档位 API 不得回归。 */
  @Test
  void noSizeEnumsOrTierApiRemain() {
    for (Class<?> nested : FButton.class.getDeclaredClasses()) {
      assertFalse("Size".equals(nested.getSimpleName()) || "IconSize".equals(nested.getSimpleName()),
          "FButton should no longer have size enum entries: " + nested.getSimpleName());
    }
    assertThrows(NoSuchMethodException.class, () -> FButton.class.getMethod("mini"),
        "mini() has been deleted, use buttonHeight(24) or CSS");
    assertThrows(NoSuchMethodException.class, () -> FButton.class.getMethod("size"),
        "size() has been deleted, use buttonHeight(...) / boxSize(...) or CSS");
  }
}
