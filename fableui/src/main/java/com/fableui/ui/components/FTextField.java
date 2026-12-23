package com.fableui.ui.components;

import javafx.css.PseudoClass;
import javafx.scene.control.Skin;
import javafx.scene.control.TextField;

/**
 * 单行输入框：高 30、凹陷底、1px 描边；带等宽与错误态两个开关。
 *
 * <p>
 * 只负责「长什么样 + 错误态怎么显示」，<b>不做校验也不做绑定</b>：值就是 {@link #textProperty()}，
 * 校验结果用 {@link #error(boolean)} 显示（错误态还可以配 {@link FField#error(String)} 给一行说明）。
 * </p>
 *
 * <pre>{@code
 * FTextField host = new FTextField();
 * host.setPromptText("/path/to/project");
 * host.mono();                       // 路径 / 命令这类内容用等宽
 * host.error(true);                  // 校验失败时描边转危险色
 * }</pre>
 */
public class FTextField extends TextField {

  /** 错误态伪类。 */
  private static final PseudoClass ERROR = PseudoClass.getPseudoClass("error");

  /** 高度。 */
  private static final double HEIGHT = 30;

  /**
   * 空输入框。
   */
  public FTextField() {
    getStyleClass().add("f-text-field");
    setMinHeight(HEIGHT);
    setPrefHeight(HEIGHT);
    setMaxHeight(HEIGHT);
    // 右键菜单统一成主题浮层（复制 / 粘贴 / 撤销 / 全选 / 删除），不用 JavaFX 原生 ContextMenu。
    FTextInputMenu.install(this);
  }

  /**
   * 默认皮肤：原生 TextFieldSkin + 光标像素对齐。
   *
   * @return 皮肤
   */
  @Override
  protected Skin<?> createDefaultSkin() {
    return new FTextFieldSkin(this);
  }

  /**
   * 带初始文字的输入框。
   *
   * @param text 初始文字
   */
  public FTextField(String text) {
    this();
    setText(text);
  }

  /**
   * 切成等宽字体（路径、命令、标识符）。
   *
   * @return this（链式）
   */
  public FTextField mono() {
    if (!getStyleClass().contains("f-text-field-mono")) {
      getStyleClass().add("f-text-field-mono");
    }
    return this;
  }

  /**
   * 切换错误态（只影响描边与焦点环颜色，不显示文字）。
   *
   * @param value true 表示错误态
   * @return this（链式）
   */
  public FTextField error(boolean value) {
    pseudoClassStateChanged(ERROR, value);
    return this;
  }

  /**
   * 是否处于错误态。
   *
   * @return 是否错误
   */
  public boolean isError() {
    return getPseudoClassStates().contains(ERROR);
  }
}
