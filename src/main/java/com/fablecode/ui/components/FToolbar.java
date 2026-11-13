package com.fablecode.ui.components;

import java.util.Objects;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;

/**
 * 横向工具条：左槽 + 弹性空隙 + 右槽，两档间距。
 *
 * <p>
 * 只负责排列，**不画背景**（背景归外层容器，避免和侧栏 / 卡片底色打架）。
 * 适用于面板头右侧、日志工具行、输入区工具行这类「一排按钮」的位置。
 * </p>
 *
 * <pre>{@code
 * FToolbar bar = new FToolbar();
 * bar.addLeft(searchField, FDivider.vertical());
 * bar.addRight(FButton.iconOnly("lucide-refresh"), FButton.of("Run", FButton.Variant.PRIMARY));
 * }</pre>
 */
public class FToolbar extends HBox {

  /**
   * 间距档。
   */
  public enum Density {
    /** 4px：日志工具行这种密集排列。 */
    COMPACT(4),
    /** 8px：面板头、输入区工具行（默认）。 */
    NORMAL(8);

    /** 间距。 */
    private final double gap;

    Density(double gap) {
      this.gap = gap;
    }

    /**
     * 间距。
     *
     * @return 逻辑像素
     */
    public double gap() {
      return gap;
    }
  }

  /** 左槽。 */
  private final HBox left = new HBox();

  /** 右槽。 */
  private final HBox right = new HBox();

  /** 把右槽推到最右边的弹性空隙。 */
  private final Region spacer = new Region();

  /** 当前间距档。 */
  private final Density density;

  /**
   * 构造（默认 8px 间距）。
   */
  public FToolbar() {
    this(Density.NORMAL);
  }

  /**
   * 构造。
   *
   * @param density 间距档
   */
  public FToolbar(Density density) {
    this.density = Objects.requireNonNull(density, "density");
    getStyleClass().addAll("f-toolbar", "f-toolbar-" + density.name().toLowerCase(java.util.Locale.ROOT));
    setAlignment(Pos.CENTER_LEFT);
    setSpacing(density.gap());

    left.getStyleClass().add("f-toolbar-left");
    left.setAlignment(Pos.CENTER_LEFT);
    left.setSpacing(density.gap());

    right.getStyleClass().add("f-toolbar-right");
    right.setAlignment(Pos.CENTER_RIGHT);
    right.setSpacing(density.gap());

    HBox.setHgrow(spacer, Priority.ALWAYS);

    getChildren().addAll(left, spacer, right);
  }

  /**
   * 左槽（靠近起始边）。
   *
   * @return 容器
   */
  public HBox left() {
    return left;
  }

  /**
   * 右槽（靠近结束边）。
   *
   * @return 容器
   */
  public HBox right() {
    return right;
  }

  /**
   * 往左槽加节点。
   *
   * @param nodes 节点
   * @return this
   */
  public FToolbar addLeft(Node... nodes) {
    left.getChildren().addAll(nodes);
    return this;
  }

  /**
   * 往右槽加节点。
   *
   * @param nodes 节点
   * @return this
   */
  public FToolbar addRight(Node... nodes) {
    right.getChildren().addAll(nodes);
    return this;
  }

  /**
   * 当前间距档。
   *
   * @return 间距档
   */
  public Density density() {
    return density;
  }
}
