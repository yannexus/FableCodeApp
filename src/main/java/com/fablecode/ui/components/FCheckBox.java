package com.fablecode.ui.components;

import javafx.scene.control.CheckBox;

/**
 * 勾选框：14px 方框，用于「提交时一起生效」的多选项。
 *
 * <p>
 * 与 {@link FSwitch} 的分工：开关是<b>立刻生效</b>的二元设置；勾选框是<b>提交时才生效</b>的选择
 * （表单里必填确认、批量操作范围）。样式全部来自 {@code .f-check-box} 选择器，行为沿用 JavaFX。
 * </p>
 *
 * <pre>{@code
 * FCheckBox agree = new FCheckBox("I have read the terms");
 * }</pre>
 */
public class FCheckBox extends CheckBox {

  /**
   * 空勾选框。
   */
  public FCheckBox() {
    this("");
  }

  /**
   * 带文字的勾选框。
   *
   * @param text 文字
   */
  public FCheckBox(String text) {
    super(text);
    getStyleClass().add("f-check-box");
  }

  /**
   * 快捷构造。
   *
   * @param text    文字
   * @param checked 初始是否选中
   * @return 勾选框
   */
  public static FCheckBox of(String text, boolean checked) {
    FCheckBox box = new FCheckBox(text);
    box.setSelected(checked);
    return box;
  }
}
