package com.fableui.ui.components;

import javafx.scene.control.Skin;
import javafx.scene.control.TextField;
import javafx.scene.control.skin.TextFieldSkin;

/**
 * 单行输入框皮肤：沿用 JavaFX 原生 {@link TextFieldSkin}，额外把光标对齐到设备像素网格。
 */
final class FTextFieldSkin extends TextFieldSkin {

  /** 光标对齐支持。 */
  private final CaretPixelSnap caretSnap;

  /**
   * 创建单行输入框皮肤。
   *
   * @param textField 单行输入框
   */
  FTextFieldSkin(TextField textField) {
    super(textField);
    caretSnap = CaretPixelSnap.install(textField, this);
  }

  @Override
  protected void layoutChildren(double x, double y, double width, double height) {
    super.layoutChildren(x, y, width, height);
    if (caretSnap != null) {
      caretSnap.align();
    }
  }

  @Override
  public void dispose() {
    if (caretSnap != null) {
      caretSnap.dispose();
    }
    super.dispose();
  }
}