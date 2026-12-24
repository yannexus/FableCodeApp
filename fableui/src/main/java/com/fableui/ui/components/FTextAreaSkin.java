package com.fableui.ui.components;

import javafx.scene.control.TextArea;
import javafx.scene.control.skin.TextAreaSkin;

/**
 * 多行输入框皮肤：沿用 JavaFX 原生 {@link TextAreaSkin}，额外把光标对齐到设备像素网格。
 */
final class FTextAreaSkin extends TextAreaSkin {

  /** 光标对齐支持。 */
  private final CaretPixelSnap caretSnap;

  /**
   * 创建多行输入框皮肤。
   *
   * @param textArea 多行输入框
   */
  FTextAreaSkin(TextArea textArea) {
    super(textArea);
    caretSnap = CaretPixelSnap.install(textArea, this);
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