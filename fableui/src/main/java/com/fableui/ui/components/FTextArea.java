package com.fableui.ui.components;

import javafx.beans.value.ChangeListener;
import javafx.css.PseudoClass;
import javafx.scene.control.Skin;
import javafx.scene.control.TextArea;
import javafx.scene.text.Font;

/**
 * 多行输入框：最小高 66、凹陷底；可选「随内容长高」与「无边框」两个变体。
 *
 * <p>
 * {@link #autoGrow(double, double)} 让输入区随行数长高（聊天输入框 52 → 200），
 * {@link #borderless()} 去掉描边（放进 {@code FComposer} 那种外壳里时用）。
 * </p>
 *
 * <pre>{@code
 * FTextArea input = new FTextArea().autoGrow(52, 200).borderless();
 * }</pre>
 */
public class FTextArea extends TextArea {

  /** 错误态伪类。 */
  private static final PseudoClass ERROR = PseudoClass.getPseudoClass("error");

  /** 默认最小高。 */
  private static final double MIN_HEIGHT = 66;

  /** 长高的最小 / 最大高度（NaN 表示不启用 autoGrow）。 */
  private double growMin = Double.NaN;

  /** 长高的最大高度。 */
  private double growMax = Double.NaN;

  /** 文本变化监听（autoGrow 用）。 */
  private final ChangeListener<String> growListener = (observable, oldValue, newValue) -> relayoutHeight();

  /**
   * 空多行输入框。
   */
  public FTextArea() {
    getStyleClass().add("f-text-area");
    setMinHeight(MIN_HEIGHT);
    setPrefRowCount(3);
    setWrapText(true);
    // 右键菜单统一成主题浮层（复制 / 粘贴 / 撤销 / 全选 / 删除），不用 JavaFX 原生 ContextMenu。
    FTextInputMenu.install(this);
  }

  /**
   * 默认皮肤：原生 TextAreaSkin + 光标像素对齐。
   *
   * @return 皮肤
   */
  @Override
  protected Skin<?> createDefaultSkin() {
    return new FTextAreaSkin(this);
  }

  /**
   * 带初始内容的多行输入框。
   *
   * @param text 初始内容
   */
  public FTextArea(String text) {
    this();
    setText(text);
  }

  /**
   * 随内容长高。
   *
   * @param min 最小高度（不再随内容缩小）
   * @param max 最大高度（超过后出滚动条）
   * @return this（链式）
   */
  public FTextArea autoGrow(double min, double max) {
    growMin = Math.max(1, min);
    growMax = Math.max(growMin, max);
    setMinHeight(growMin);
    textProperty().removeListener(growListener);
    textProperty().addListener(growListener);
    relayoutHeight();
    return this;
  }

  /**
   * 无边框变体（放进带自己描边的外壳里）。
   *
   * @return this（链式）
   */
  public FTextArea borderless() {
    if (!getStyleClass().contains("f-text-area-borderless")) {
      getStyleClass().add("f-text-area-borderless");
    }
    return this;
  }

  /**
   * 切成等宽字体。
   *
   * @return this（链式）
   */
  public FTextArea mono() {
    if (!getStyleClass().contains("f-text-area-mono")) {
      getStyleClass().add("f-text-area-mono");
    }
    return this;
  }

  /**
   * 切换错误态。
   *
   * @param value true 表示错误态
   * @return this（链式）
   */
  public FTextArea error(boolean value) {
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

  /**
   * 按内容行数算高度并夹到 [min, max]。
   */
  private void relayoutHeight() {
    if (Double.isNaN(growMin)) {
      return;
    }
    // 行高按字体算：文本行数 × 行高 + 上下内边距（6 + 6）
    Font font = getFont();
    double lineHeight = font == null ? 18 : Math.max(12, font.getSize() * 1.5);
    int lines = Math.max(1, getText() == null ? 1 : getText().split("\n", -1).length);
    double wanted = Math.min(growMax, Math.max(growMin, lines * lineHeight + 12));
    setPrefHeight(wanted);
  }
}
