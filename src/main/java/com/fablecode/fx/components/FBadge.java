package com.fablecode.fx.components;

import javafx.scene.control.Label;

/**
 * 小徽标：高 19、胶囊圆角，用来标注「谁 / 什么状态」，不承载点击。
 *
 * <p>
 * 三种语义：{@link Variant#USER} 用户态（主色底）、{@link Variant#WARN} 需注意（警示色底）、
 * {@link Variant#MUTED} 中性（填充底）。文字固定 10.5px / 半粗。
 * </p>
 *
 * <pre>{@code
 * FBadge badge = FBadge.of("local", FBadge.Variant.USER);
 * }</pre>
 */
public class FBadge extends Label {

  /**
   * 语义。
   */
  public enum Variant {
    /** 中性（默认）：填充底 + 次要文字色。 */
    MUTED("f-badge-muted"),
    /** 用户态：主色底 + 强调文字。 */
    USER("f-badge-user"),
    /** 需注意：警示色底 + 警示文字。 */
    WARN("f-badge-warn");

    /** 样式类。 */
    private final String styleClass;

    Variant(String styleClass) {
      this.styleClass = styleClass;
    }

    /**
     * 取样式类名。
     *
     * @return 样式类
     */
    public String styleClass() {
      return styleClass;
    }
  }

  /** 当前语义。 */
  private Variant variant = Variant.MUTED;

  /**
   * 空徽标。
   */
  public FBadge() {
    this("");
  }

  /**
   * 带文字的徽标。
   *
   * @param text 文字
   */
  public FBadge(String text) {
    super(text);
    getStyleClass().add("f-badge");
    getStyleClass().add(variant.styleClass());
    setMinHeight(19);
    setPrefHeight(19);
    setMaxHeight(19);
    setMouseTransparent(true);
  }

  /**
   * 快捷构造。
   *
   * @param text    文字
   * @param variant 语义
   * @return 徽标
   */
  public static FBadge of(String text, Variant variant) {
    return new FBadge(text).variant(variant);
  }

  /**
   * 换语义。
   *
   * @param value 语义
   * @return this（链式）
   */
  public FBadge variant(Variant value) {
    if (variant != null) {
      getStyleClass().remove(variant.styleClass());
    }
    variant = value == null ? Variant.MUTED : value;
    getStyleClass().add(variant.styleClass());
    return this;
  }

  /**
   * 取语义。
   *
   * @return 语义
   */
  public Variant variant() {
    return variant;
  }
}
