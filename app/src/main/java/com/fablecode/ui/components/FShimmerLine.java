package com.fablecode.ui.components;

import com.fableui.ui.components.FTextShimmer;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;

/**
 * 一行加载占位：文字走 {@link FTextShimmer} 的流光，和工具活动行 / 输入器元数据行同一套动效。
 *
 * <p>不再用一块移动的白色扫光条：原型里的扫光是「文字渐变高光」，宽带 2× 文字宽、
 * 1.2 s 一轮，明暗幅度由 {@code FMotion} 统一。占位只负责一行文案与高度，动画由
 * {@code FTextShimmer} 在入场景、可见时自己启停。</p>
 */
public final class FShimmerLine extends StackPane {

  /** 占位文字。 */
  private final Label label = new Label();

  /** 文字流光。 */
  private final FTextShimmer shimmer;

  /** 构造。 */
  public FShimmerLine() {
    getStyleClass().add("fx-shimmer-line");
    label.getStyleClass().add("fx-shimmer-label");
    getChildren().add(label);
    setAlignment(Pos.CENTER_LEFT);
    shimmer = new FTextShimmer(label);
    // 占位隐藏时停掉时间线，避免不可见行继续跑动画
    visibleProperty().addListener((observable, wasVisible, visible) ->
        shimmer.setActive(visible));
  }

  /**
   * 设置占位文字。
   *
   * @param value 文案
   * @return 自身
   */
  public FShimmerLine text(String value) {
    label.setText(value == null ? "" : value);
    return this;
  }

  /**
   * 设置占位文字。
   *
   * @param value 文案
   */
  public void setText(String value) {
    text(value);
  }

  /**
   * 当前文案。
   *
   * @return 文案
   */
  public String getText() {
    return label.getText();
  }

  /** 开始流光（入场景后由 FTextShimmer 自动播放）。 */
  public void start() {
    shimmer.setActive(true);
  }

  /** 停止流光并还原文字色。 */
  public void stop() {
    shimmer.setActive(false);
  }
}
