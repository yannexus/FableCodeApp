package com.fableui.ui.components;

import javafx.scene.control.PasswordField;
import javafx.scene.control.Skin;

/**
 * 密码输入框：与 {@link FTextField} 同一套外观（高 30、凹陷底、1px 描边），输入内容以圆点遮蔽。
 *
 * <pre>{@code
 * FPasswordField token = new FPasswordField();
 * token.setPromptText("Password or personal access token");
 * }</pre>
 */
public class FPasswordField extends PasswordField {

  /** 高度。 */
  private static final double HEIGHT = 30;

  /**
   * 空密码框。
   */
  public FPasswordField() {
    getStyleClass().add("f-text-field");
    setMinHeight(HEIGHT);
    setPrefHeight(HEIGHT);
    setMaxHeight(HEIGHT);
    FTextInputMenu.install(this);
  }

  /**
   * 默认皮肤：原生 TextFieldSkin（密码模式）+ 光标像素对齐。
   *
   * @return 皮肤
   */
  @Override
  protected Skin<?> createDefaultSkin() {
    return new FTextFieldSkin(this);
  }
}