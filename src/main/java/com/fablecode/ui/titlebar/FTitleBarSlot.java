package com.fablecode.ui.titlebar;

import com.fablecode.ui.config.WindowConstants;
import javafx.scene.Node;
import javafx.scene.layout.Pane;

/**
 * 标题栏插槽：左侧 / 中间 / 右侧三块放业务控件的位置。
 *
 * <p>
 * 自己负责子节点的水平排布（等距、垂直居中），不做换行也不做裁剪——标题栏空间不够时的
 * 让位逻辑在 {@link FTitleBar} 里统一处理（那里的规则是「整槽让位，左 → 中 → 右」）。
 * </p>
 */
public final class FTitleBarSlot extends Pane {

  /** 插槽位置。 */
  public enum Position {

    /** 左侧（标题文字之前）。 */
    LEADING,

    /** 中间（在左右两块剩余空间里居中）。 */
    CENTER,

    /** 右侧（系统按钮之前）。 */
    TRAILING
  }

  /** 插槽位置。 */
  private final Position position;

  /**
   * 构造插槽。
   *
   * @param position 位置
   */
  public FTitleBarSlot(Position position) {
    this.position = position;
    getStyleClass().addAll("f-title-slot", "f-title-slot-" + position.name().toLowerCase(java.util.Locale.ROOT));
    // 插槽本身不画东西（背景交给 CSS 按需覆盖），高度撑满标题栏
    setMinHeight(WindowConstants.TITLE_HEIGHT);
    setPrefHeight(WindowConstants.TITLE_HEIGHT);
  }

  /**
   * 取位置。
   *
   * @return 位置
   */
  public Position position() {
    return position;
  }

  /**
   * 计算首选宽度：所有可见子节点的首选宽度之和 + 间距。
   *
   * @param height 可用高度
   * @return 首选宽度
   */
  @Override
  protected double computePrefWidth(double height) {
    double total = 0;
    int visible = 0;
    for (Node child : getChildren()) {
      if (!child.isManaged() || !child.isVisible()) {
        continue;
      }
      total += child.prefWidth(height);
      visible++;
    }
    if (visible > 1) {
      total += (double) WindowConstants.TITLE_ACCESSORY_HORIZONTAL_GAP * (visible - 1);
    }
    return total;
  }

  /**
   * 计算首选高度：标题栏高度（子节点在其中垂直居中）。
   *
   * @param width 可用宽度
   * @return 首选高度
   */
  @Override
  protected double computePrefHeight(double width) {
    return WindowConstants.TITLE_HEIGHT;
  }

  /**
   * 排布子节点：从左到右依次摆放，各自按首选宽度、垂直居中。
   */
  @Override
  protected void layoutChildren() {
    double gap = WindowConstants.TITLE_ACCESSORY_HORIZONTAL_GAP;
    double availableHeight = getHeight();
    double x = 0;
    for (Node child : getChildren()) {
      if (!child.isManaged() || !child.isVisible()) {
        continue;
      }
      double childWidth = Math.min(child.prefWidth(availableHeight), Math.max(0, getWidth() - x));
      double childHeight = Math.min(child.prefHeight(childWidth), availableHeight);
      double y = Math.round((availableHeight - childHeight) / 2.0);
      child.resizeRelocate(Math.round(x), y, childWidth, childHeight);
      x += childWidth + gap;
    }
  }
}
