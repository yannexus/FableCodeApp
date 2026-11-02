package com.fablecode.fx.components;

import javafx.geometry.Orientation;
import javafx.scene.layout.Region;

/**
 * 1px 分隔线：横向（分组、卡片之间）或纵向（工具条按钮组之间）。
 *
 * <p>
 * 只画线、不参与交互：横向默认高度 1 并横向撑满；纵向默认宽 1、默认高 16（工具条里正好等高于图标）。
 * </p>
 *
 * <pre>{@code
 * HBox tools = new HBox(4, save, FDivider.vertical(), remove);
 * }</pre>
 */
public class FDivider extends Region {

  /** 方向。 */
  private final Orientation orientation;

  /** 纵向时的默认高度（工具条里与图标等高）。 */
  private double verticalLength = 16;

  /**
   * 构造。
   *
   * @param orientation 方向
   */
  public FDivider(Orientation orientation) {
    this.orientation = orientation == null ? Orientation.HORIZONTAL : orientation;
    getStyleClass().add("f-divider");
    if (this.orientation == Orientation.VERTICAL) {
      getStyleClass().add("f-divider-vertical");
      setMinWidth(1);
      setPrefWidth(1);
      setMaxWidth(1);
    } else {
      getStyleClass().add("f-divider-horizontal");
      setMinHeight(1);
      setPrefHeight(1);
      setMaxHeight(1);
    }
    setMouseTransparent(true);
  }

  /**
   * 横向分隔线。
   *
   * @return 分隔线
   */
  public static FDivider horizontal() {
    return new FDivider(Orientation.HORIZONTAL);
  }

  /**
   * 纵向分隔线。
   *
   * @return 分隔线
   */
  public static FDivider vertical() {
    return new FDivider(Orientation.VERTICAL);
  }

  /**
   * 取方向。
   *
   * @return 方向
   */
  public Orientation orientation() {
    return orientation;
  }

  /**
   * 纵向分隔线的高度（横向分隔线忽略）。
   *
   * @param value 高度
   * @return this（链式）
   */
  public FDivider length(double value) {
    verticalLength = value;
    if (orientation == Orientation.VERTICAL) {
      setMinHeight(value);
      setPrefHeight(value);
      setMaxHeight(value);
    }
    return this;
  }

  /**
   * 取纵向分隔线高度。
   *
   * @return 高度
   */
  public double verticalLength() {
    return verticalLength;
  }
}
