package com.fablecode.fx.components;

import javafx.css.PseudoClass;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Pane;
import javafx.scene.shape.Circle;

/**
 * 单选圆点：14px，选中时描边转主色并在中间填一个 9px 的实心圆。
 *
 * <p>
 * 圆环与实心圆都是 {@link Circle}，圆心写死在同一个点（7,7）——
 * 用 CSS 的 border + 子节点组合时，圆环的绘制区域和内容区不是同一个矩形，
 * 实心圆很容易看起来「偏了一点」；这里直接用几何图形，同心是确定的。
 * </p>
 *
 * <p>
 * 它只是「指示 + 可点」，<b>不负责互斥</b>：一组里只有一个选中由使用方保证。
 * </p>
 *
 * <pre>{@code
 * FRadioDot dot = new FRadioDot();
 * dot.selectedProperty().addListener((obs, old, on) -> table.getSelectionModel().select(row));
 * }</pre>
 */
public class FRadioDot extends Pane {

  /** 选中伪类。 */
  private static final PseudoClass ON = PseudoClass.getPseudoClass("on");

  /** 直径。 */
  private static final double SIZE = 14;

  /** 内部实心圆直径。 */
  private static final double KNOB_SIZE = 9;

  /** 描边宽度（画在圆环上，居中在半径路径两侧，所以半径要减去一半描边）。 */
  private static final double RING_WIDTH = 1.5;

  /** 圆心。 */
  private static final double CENTER = SIZE / 2;

  /** 圆环（半径扣掉半个描边，保证整圈正好落在 14px 内）。 */
  private final Circle ring = new Circle(CENTER - RING_WIDTH / 2);

  /** 中间实心圆。 */
  private final Circle knob = new Circle(KNOB_SIZE / 2);

  /** 是否选中。 */
  private boolean selected;

  /** 是否可点（表格里的只读圆点设 false）。 */
  private boolean clickable = true;

  /** 选中变化回调（可为空）。 */
  private Runnable onSelected;

  /**
   * 构造（默认未选）。
   */
  public FRadioDot() {
    getStyleClass().add("f-radio-dot");
    setMinSize(SIZE, SIZE);
    setPrefSize(SIZE, SIZE);
    setMaxSize(SIZE, SIZE);
    setFocusTraversable(true);

    ring.getStyleClass().add("f-radio-dot-ring");
    ring.setFill(null);
    ring.setStrokeWidth(RING_WIDTH);
    ring.setMouseTransparent(true);

    knob.getStyleClass().add("f-radio-dot-knob");
    knob.setMouseTransparent(true);
    knob.setVisible(false);

    getChildren().addAll(ring, knob);

    setOnMouseClicked(event -> {
      if (!clickable || isDisabled()) {
        return;
      }
      requestFocus();
      setSelected(true);
      if (onSelected != null) {
        onSelected.run();
      }
      event.consume();
    });
    setOnKeyPressed(event -> {
      if (!clickable || isDisabled()) {
        return;
      }
      if (event.getCode() == KeyCode.SPACE || event.getCode() == KeyCode.ENTER) {
        setSelected(true);
        if (onSelected != null) {
          onSelected.run();
        }
        event.consume();
      }
    });
  }

  @Override
  protected void layoutChildren() {
    // 圆环与实心圆共用同一个圆心：同心不靠布局引擎算，直接摆坐标
    ring.setCenterX(CENTER);
    ring.setCenterY(CENTER);
    knob.setCenterX(CENTER);
    knob.setCenterY(CENTER);
  }

  /**
   * 快捷构造。
   *
   * @param value 是否选中
   * @return 圆点
   */
  public static FRadioDot of(boolean value) {
    FRadioDot dot = new FRadioDot();
    dot.setSelected(value);
    return dot;
  }

  /**
   * 是否选中。
   *
   * @return 是否选中
   */
  public boolean isSelected() {
    return selected;
  }

  /**
   * 设置选中态。
   *
   * @param value 是否选中
   */
  public void setSelected(boolean value) {
    selected = value;
    pseudoClassStateChanged(ON, value);
    knob.setVisible(value);
  }

  /**
   * 设成不可点（只做指示，例如表格单选列里由行点击决定）。
   *
   * @param value true 表示不可点
   * @return this（链式）
   */
  public FRadioDot clickable(boolean value) {
    this.clickable = value;
    return this;
  }

  /**
   * 选中时回调（点它或按空格时触发）。
   *
   * @param action 回调
   * @return this（链式）
   */
  public FRadioDot onSelected(Runnable action) {
    this.onSelected = action;
    return this;
  }

  /**
   * 取圆环（测试用：断言与实心圆同心）。
   *
   * @return 圆环
   */
  Circle ring() {
    return ring;
  }

  /**
   * 取实心圆（测试用：断言与圆环同心）。
   *
   * @return 实心圆
   */
  Circle knob() {
    return knob;
  }
}
