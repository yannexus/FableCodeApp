package com.fablecode.ui.core;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.css.CssMetaData;
import javafx.css.StyleOrigin;
import javafx.css.Styleable;
import javafx.css.StyleableProperty;
import javafx.css.converter.SizeConverter;
import javafx.scene.layout.Region;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** FStyleableDouble 的默认值、CSS 覆盖与用户设置优先级。 */
class FStyleableDoubleTest {

  /** 测试用 CSS 元数据。 */
  private static final CssMetaData<Region, Number> META =
      new CssMetaData<>("-fx-test-size", SizeConverter.getInstance(), 32) {
        @Override
        public boolean isSettable(Region node) {
          return true;
        }

        @Override
        public StyleableProperty<Number> getStyleableProperty(Region node) {
          return null;
        }
      };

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

  /** 默认值只在没有样式表时使用。 */
  @Test
  void defaultValueIsUsedUntilStyleArrives() {
    FStyleableDouble value = new FStyleableDouble(META, new Region(), "size", 32);
    assertEquals(32, value.get(), 0.001);
    assertFalse(value.isUserSet());
  }

  /** CSS 值可以覆盖默认值，但不会把属性误标成用户设置。 */
  @Test
  void styleOverridesDefaultWithoutBecomingUserSet() {
    FStyleableDouble value = new FStyleableDouble(META, new Region(), "size", 32);
    value.applyStyle(StyleOrigin.AUTHOR, 24);
    assertEquals(24, value.get(), 0.001);
    assertFalse(value.isUserSet());
  }

  /** set 之后，后续样式值不得把用户设置打回。 */
  @Test
  void userSetWinsOverLaterStyle() {
    FStyleableDouble value = new FStyleableDouble(META, new Region(), "size", 32);
    value.applyStyle(StyleOrigin.AUTHOR, 24);
    value.set(40);
    assertEquals(40, value.get(), 0.001);
    assertTrue(value.isUserSet());

    value.applyStyle(StyleOrigin.AUTHOR, 18);
    assertEquals(40, value.get(), 0.001);
  }

  /** reset 后重新交还 CSS。 */
  @Test
  void resetReturnsControlToStyle() {
    FStyleableDouble value = new FStyleableDouble(META, new Region(), "size", 32);
    value.set(40);
    value.resetToStyle();
    assertFalse(value.isUserSet());

    value.applyStyle(StyleOrigin.AUTHOR, 18);
    assertEquals(18, value.get(), 0.001);
  }

  /** JavaFX 27 的行内样式走 INLINE 源，同样不得压过用户设置；reset 后可恢复。 */
  @Test
  void inlineStyleYieldsToUserSetAndReturnsOnReset() {
    FStyleableDouble value = new FStyleableDouble(META, new Region(), "size", 32);
    value.set(40);
    value.applyStyle(StyleOrigin.INLINE, 20);
    assertEquals(40, value.get(), 0.001);
    assertTrue(value.isUserSet());

    value.resetToStyle();
    assertEquals(20, value.get(), 0.001);
    assertFalse(value.isUserSet());
  }
}
