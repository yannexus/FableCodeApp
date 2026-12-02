package com.fableui.ui.components;

import javafx.beans.value.ChangeListener;
import javafx.geometry.Orientation;
import javafx.scene.AccessibleRole;
import javafx.scene.control.ScrollBar;
import javafx.scene.control.SkinBase;
import javafx.event.EventHandler;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * 细滚动条皮肤：只画透明轨道 + 圆角滑块，并给滑块一个可抓的最小长度。
 *
 * <p>
 * JavaFX 默认皮肤的 {@code minThumbLength} 是 {@code 1.5 × 宽度}，10px 细条只有 15px；
 * 内容超长时滑块缩成一小段，很难拖。这里把下限提到 {@value #MIN_THUMB_LENGTH}px，
 * 但最多占轨道的 50%——很短的轨道仍保留可见的行程。
 * </p>
 *
 * <p>
 * 皮肤不画两端箭头（基类本来就在 CSS 里隐藏）；滑块位置按
 * {@code value / (max - min)} 映射到剩余行程，拖动 1px 对应轨道行程的 1px，
 * 点击轨道则直接跳到点击位置。只依赖 ScrollBar 公开属性，不复制 JavaFX 皮肤源码。
 * </p>
 */
public class FScrollBarSkin extends SkinBase<ScrollBar> {

  /** 滑块最小长度（逻辑像素）。 */
  private static final double MIN_THUMB_LENGTH = 40;

  /** 无内容溢出时的默认细条宽度 / 高度。 */
  private static final double BREADTH = 10;

  /** 透明轨道背景。 */
  private final StackPane trackBackground = new StackPane();

  /** 可点击轨道。 */
  private final StackPane track = new StackPane();

  /** 可拖拽滑块。 */
  private final StackPane thumb = new StackPane();

  /** 轨道可滚动长度。 */
  private double trackLength;

  /** 当前滑块长度。 */
  private double thumbLength;

  /** 拖动起点（场景坐标）。 */
  private double dragStart;

  /** 拖动起点对应的 value。 */
  private double dragStartValue;

  /** 是否正在拖滑块。 */
  private boolean dragging;

  /** 键盘处理器；随皮肤销毁一起摘掉。 */
  private final EventHandler<KeyEvent> keyHandler = this::handleKey;

  /** 值变化监听；随皮肤销毁一起摘掉，避免旧皮肤被控件引用。 */
  private final ChangeListener<Number> valueListener = (observable, oldValue, newValue) ->
      positionThumb();

  /**
   * 创建皮肤。
   *
   * @param control 滚动条
   */
  public FScrollBarSkin(ScrollBar control) {
    super(control);

    trackBackground.getStyleClass().setAll("track-background");
    track.getStyleClass().setAll("track");
    thumb.getStyleClass().setAll("thumb");
    thumb.setAccessibleRole(AccessibleRole.THUMB);

    trackBackground.setManaged(false);
    track.setManaged(false);
    thumb.setManaged(false);
    thumb.setAccessibleText("");

    getChildren().setAll(trackBackground, track, thumb);

    control.minProperty().addListener((observable, oldValue, newValue) -> control.requestLayout());
    control.maxProperty().addListener((observable, oldValue, newValue) -> control.requestLayout());
    control.visibleAmountProperty()
        .addListener((observable, oldValue, newValue) -> control.requestLayout());
    control.valueProperty().addListener(valueListener);
    control.orientationProperty()
        .addListener((observable, oldValue, newValue) -> control.requestLayout());

    installTrackPress();
    installThumbDrag();
    control.addEventHandler(KeyEvent.KEY_PRESSED, keyHandler);
  }

  /** {@inheritDoc} */
  @Override
  public void dispose() {
    getSkinnable().removeEventHandler(KeyEvent.KEY_PRESSED, keyHandler);
    getSkinnable().valueProperty().removeListener(valueListener);
    super.dispose();
  }

  /** {@inheritDoc} */
  @Override
  protected void layoutChildren(double x, double y, double w, double h) {
    final ScrollBar bar = getSkinnable();
    final double width = snapSizeX(w);
    final double height = snapSizeY(h);
    trackLength = bar.getOrientation() == Orientation.VERTICAL ? height : width;

    trackBackground.resizeRelocate(x, y, width, height);
    track.resizeRelocate(x, y, width, height);

    double visiblePortion = bar.getMax() > bar.getMin()
        ? bar.getVisibleAmount() / (bar.getMax() - bar.getMin())
        : 1.0;
    visiblePortion = clamp(visiblePortion, 0, 1);
    if (trackLength <= 0) {
      thumbLength = 0;
    } else {
      double floor = Math.min(MIN_THUMB_LENGTH, trackLength * 0.5);
      thumbLength = clamp(trackLength * visiblePortion, floor, trackLength);
    }

    if (bar.getOrientation() == Orientation.VERTICAL) {
      thumb.resize(width, thumbLength);
    } else {
      thumb.resize(thumbLength, height);
    }
    positionThumb();
  }

  /** 滑块位置：值比例映射到「轨道长度 − 滑块长度」。 */
  private void positionThumb() {
    ScrollBar bar = getSkinnable();
    double travel = Math.max(0, trackLength - thumbLength);
    double ratio = bar.getMax() > bar.getMin()
        ? (bar.getValue() - bar.getMin()) / (bar.getMax() - bar.getMin())
        : 0;
    ratio = clamp(ratio, 0, 1);
    if (bar.getOrientation() == Orientation.VERTICAL) {
      thumb.setTranslateX(0);
      thumb.setTranslateY(travel * ratio);
    } else {
      thumb.setTranslateX(travel * ratio);
      thumb.setTranslateY(0);
    }
  }

  /** 点击轨道直接跳到对应位置。 */
  private void installTrackPress() {
    track.setOnMousePressed(event -> {
      if (event.getButton() != MouseButton.PRIMARY || trackLength <= 0) {
        return;
      }
      ScrollBar bar = getSkinnable();
      double position = bar.getOrientation() == Orientation.VERTICAL
          ? event.getY() : event.getX();
      double ratio = clamp(position / trackLength, 0, 1);
      bar.setValue(bar.getMin() + ratio * (bar.getMax() - bar.getMin()));
      event.consume();
    });
  }

  /** 拖动滑块：按轨道剩余行程映射到值域。 */
  private void installThumbDrag() {
    thumb.setOnMousePressed(event -> {
      if (event.getButton() != MouseButton.PRIMARY) {
        return;
      }
      dragging = true;
      dragStart = coordinate(event);
      dragStartValue = getSkinnable().getValue();
      event.consume();
    });
    thumb.setOnMouseDragged(event -> {
      if (!dragging || event.getButton() != MouseButton.PRIMARY) {
        return;
      }
      double travel = trackLength - thumbLength;
      if (travel <= 0) {
        event.consume();
        return;
      }
      ScrollBar bar = getSkinnable();
      double delta = coordinate(event) - dragStart;
      double value = dragStartValue + delta / travel * (bar.getMax() - bar.getMin());
      bar.setValue(clamp(value, bar.getMin(), bar.getMax()));
      event.consume();
    });
    thumb.setOnMouseReleased(event -> {
      dragging = false;
      event.consume();
    });
  }

  /** 键盘：方向键 / Home / End / PageUp / PageDown。 */
  private void handleKey(KeyEvent event) {
    ScrollBar bar = getSkinnable();
    KeyCode code = event.getCode();
    switch (code) {
      case UP, LEFT -> bar.decrement();
      case DOWN, RIGHT -> bar.increment();
      case HOME -> bar.setValue(bar.getMin());
      case END -> bar.setValue(bar.getMax());
      case PAGE_UP -> bar.setValue(clamp(bar.getValue() - bar.getBlockIncrement(),
          bar.getMin(), bar.getMax()));
      case PAGE_DOWN -> bar.setValue(clamp(bar.getValue() + bar.getBlockIncrement(),
          bar.getMin(), bar.getMax()));
      default -> {
        return;
      }
    }
    event.consume();
  }

  /** 事件坐标：垂直看 Y，水平看 X。 */
  private double coordinate(MouseEvent event) {
    return getSkinnable().getOrientation() == Orientation.VERTICAL
        ? event.getSceneY() : event.getSceneX();
  }

  /** 夹到区间。 */
  private static double clamp(double value, double min, double max) {
    return Math.max(min, Math.min(max, value));
  }

  /** {@inheritDoc} */
  @Override
  protected double computeMinWidth(double height, double topInset, double rightInset,
                                   double bottomInset, double leftInset) {
    return BREADTH;
  }

  /** {@inheritDoc} */
  @Override
  protected double computeMinHeight(double width, double topInset, double rightInset,
                                    double bottomInset, double leftInset) {
    return BREADTH;
  }

  /** {@inheritDoc} */
  @Override
  protected double computePrefWidth(double height, double topInset, double rightInset,
                                    double bottomInset, double leftInset) {
    return getSkinnable().getOrientation() == Orientation.VERTICAL ? BREADTH : 240;
  }

  /** {@inheritDoc} */
  @Override
  protected double computePrefHeight(double width, double topInset, double rightInset,
                                     double bottomInset, double leftInset) {
    return getSkinnable().getOrientation() == Orientation.VERTICAL ? 240 : BREADTH;
  }

  /** {@inheritDoc} */
  @Override
  protected double computeMaxWidth(double height, double topInset, double rightInset,
                                   double bottomInset, double leftInset) {
    return getSkinnable().getOrientation() == Orientation.VERTICAL ? BREADTH : Double.MAX_VALUE;
  }

  /** {@inheritDoc} */
  @Override
  protected double computeMaxHeight(double width, double topInset, double rightInset,
                                    double bottomInset, double leftInset) {
    return getSkinnable().getOrientation() == Orientation.VERTICAL ? Double.MAX_VALUE : BREADTH;
  }
}
