package com.fableui.ui.layout;

import java.util.Objects;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.css.PseudoClass;
import javafx.event.EventHandler;
import javafx.scene.Cursor;
import javafx.scene.Scene;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.util.Duration;

/**
 * 可拖拽的分隔条：改的是<b>相邻面板的固定尺寸</b>，不是一个「按比例分两半」的分割器。
 *
 * <p>
 * 这是侧栏 / 抽屉 / 日志区最常用的形态：左侧面板定宽，右侧内容吃掉剩余空间，拖分隔条只动左边。
 * 面板必须放在尊重 {@code prefWidth} / {@code prefHeight} 的容器里（{@code HBox} / {@code VBox} /
 * {@code BorderPane} 的 left/right/top/bottom），放进 {@code StackPane} 这类「子节点总被拉伸」的容器
 * 会被布局打回来。
 * </p>
 *
 * <p>
 * <b>手感全部外置到 {@link SplitterOptions}</b>：跟手比例、命中带宽、实时/松手生效、吸附步长、
 * 双击复位、Esc 取消、键盘步长都能单独调，不用改本类代码。默认档按「1:1 跟手 + 实时改尺寸」
 * 设定；觉得太灵敏就把 {@code followRatio} 调到 0.5，觉得边界难停就设 {@code snapStep}。
 * </p>
 *
 * <p>
 * 用法：
 * </p>
 *
 * <pre>{@code
 * Region side = new Region();
 * FSplitter splitter = new FSplitter(FSplitter.Side.LEFT, side);
 * HBox row = new HBox(side, splitter, content);
 * HBox.setHgrow(content, Priority.ALWAYS);
 *
 * // 想更精细：跟手减半、吸附 8px、最大 420
 * splitter.setOptions(SplitterOptions.defaults().toBuilder()
 *     .followRatio(0.5)
 *     .snapStep(8)
 *     .maxSize(420)
 *     .build());
 * }</pre>
 */
public final class FSplitter extends Region {

  /** 拖动中的伪类（CSS 用它把 1px 线点亮）。 */
  private static final PseudoClass DRAGGING = PseudoClass.getPseudoClass("dragging");

  /** 面板在分隔条的哪一侧（决定拖拽方向与分隔条方向）。 */
  public enum Side {

    /** 面板在左侧：分隔条竖立，向右拖变宽。 */
    LEFT,

    /** 面板在右侧：分隔条竖立，向左拖变宽。 */
    RIGHT,

    /** 面板在上方：分隔条横放，向下拖变高。 */
    TOP,

    /** 面板在下方：分隔条横放，向上拖变高。 */
    BOTTOM
  }

  /** 面板所在侧。 */
  private final Side side;

  /** 被调整尺寸的面板。 */
  private final Region panel;

  /** 视觉线（1px）。 */
  private final Region line = new Region();

  /** 当前参数。 */
  private SplitterOptions options;

  /** 当前尺寸（面板宽或高）。 */
  private double size;

  /** 初始尺寸（双击复位用）。 */
  private final double initialSize;

  /** 按下时的鼠标位置（场景坐标）。 */
  private double dragStartPosition;

  /** 按下时的尺寸。 */
  private double dragStartSize;

  /** 松手才生效时的待应用尺寸。 */
  private double pendingSize;

  /** 是否正在拖动。 */
  private boolean dragging;

  /** 拖动前场景的光标（释放后还原）。 */
  private Cursor previousSceneCursor;

  /** Esc 过滤器（拖动期间挂在场景上）。 */
  private EventHandler<KeyEvent> escapeFilter;

  /** 滚动过滤器（拖动期间挂在场景上）。 */
  private EventHandler<ScrollEvent> scrollFilter;

  /** 双击复位的动画。 */
  private Timeline resetAnimation;

  /**
   * 用默认参数建分隔条。
   *
   * @param side  面板所在侧
   * @param panel 被调整尺寸的面板
   */
  public FSplitter(Side side, Region panel) {
    this(side, panel, SplitterOptions.defaults());
  }

  /**
   * 构造。
   *
   * @param side    面板所在侧
   * @param panel   被调整尺寸的面板
   * @param options 手感参数
   * @throws NullPointerException 任一参数为 null
   */
  public FSplitter(Side side, Region panel, SplitterOptions options) {
    this.side = Objects.requireNonNull(side, "side");
    this.panel = Objects.requireNonNull(panel, "panel");
    this.options = Objects.requireNonNull(options, "options");

    getStyleClass().addAll("f-splitter",
        isVertical() ? "f-splitter-vertical" : "f-splitter-horizontal");
    setCursor(isVertical() ? Cursor.H_RESIZE : Cursor.V_RESIZE);
    setFocusTraversable(true);
    line.getStyleClass().add("f-splitter-line");
    line.setMouseTransparent(true);
    getChildren().add(line);

    double base = initialBase();
    this.size = SplitterMath.clamp(base, options.minSize(), options.maxSize());
    this.initialSize = this.size;

    applyMetrics();
    applyRaw(this.size);

    setOnMousePressed(this::handlePressed);
    setOnMouseDragged(this::handleDragged);
    setOnMouseReleased(this::handleReleased);
    setOnKeyPressed(this::handleKeyPressed);
  }

  /**
   * 面板所在侧。
   *
   * @return 侧
   */
  public Side side() {
    return side;
  }

  /**
   * 被调整尺寸的面板。
   *
   * @return 面板
   */
  public Region panel() {
    return panel;
  }

  /**
   * 当前参数。
   *
   * @return 参数（不可变）
   */
  public SplitterOptions options() {
    return options;
  }

  /**
   * 换一套参数（运行期可换）。
   *
   * @param value 新参数
   * @throws NullPointerException 为 null
   */
  public void setOptions(SplitterOptions value) {
    this.options = Objects.requireNonNull(value, "options");
    stopResetAnimation();
    applyMetrics();
    // 参数可能把 min 抬到当前尺寸之上，必须重新夹一次
    applyRaw(SplitterMath.clamp(size, value.minSize(), value.maxSize()));
  }

  /**
   * 当前尺寸（面板宽或高）。
   *
   * @return 逻辑像素
   */
  public double size() {
    return size;
  }

  /**
   * 直接设置尺寸（会夹到 min/max，不走动画）。
   *
   * @param value 尺寸
   */
  public void setSize(double value) {
    stopResetAnimation();
    applyRaw(SplitterMath.clamp(value, options.minSize(), options.maxSize()));
  }

  /**
   * 在当前尺寸上增减（键盘与程序化调整用）。
   *
   * @param delta 增量（正数变大）
   */
  public void adjust(double delta) {
    setSize(SplitterMath.snap(size + delta, options.snapStep()));
  }

  /**
   * 复位到初始尺寸（双击与程序化复位用）。
   */
  public void resetSize() {
    if (options.resetAnimationMillis() <= 0 || getScene() == null) {
      setSize(resetTargetSize());
      return;
    }
    stopResetAnimation();
    double from = size;
    double to = SplitterMath.clamp(resetTargetSize(), options.minSize(), options.maxSize());
    int frames = 8;
    Timeline timeline = new Timeline();
    for (int index = 0; index <= frames; index++) {
      double fraction = (double) index / frames;
      double value = from + (to - from) * fraction;
      timeline.getKeyFrames().add(new KeyFrame(
          Duration.millis(options.resetAnimationMillis() * fraction),
          event -> applyRaw(value)));
    }
    timeline.setOnFinished(event -> applyRaw(to));
    resetAnimation = timeline;
    timeline.play();
  }

  /**
   * 解绑：停动画、摘掉拖动期间挂的过滤器。
   */
  public void dispose() {
    stopResetAnimation();
    if (dragging) {
      finishDrag();
    }
  }

  @Override
  protected void layoutChildren() {
    double width = getWidth();
    double height = getHeight();
    if (isVertical()) {
      double thickness = Math.min(options.lineThickness(), width);
      line.resizeRelocate((width - thickness) / 2, 0, thickness, height);
    } else {
      double thickness = Math.min(options.lineThickness(), height);
      line.resizeRelocate(0, (height - thickness) / 2, width, thickness);
    }
  }

  /**
   * 复位目标：参数里给了 {@code initialSize} 就用它，否则用构造时捕获的尺寸。
   *
   * @return 复位目标
   */
  private double resetTargetSize() {
    return Double.isNaN(options.initialSize()) ? initialSize : options.initialSize();
  }

  /**
   * 是否竖直站立（调宽度）。
   *
   * @return true 表示 LEFT / RIGHT
   */
  private boolean isVertical() {
    return side == Side.LEFT || side == Side.RIGHT;
  }

  /**
   * 拖拽方向：鼠标正向移动时尺寸增加为 +1，减少为 -1。
   *
   * @return +1 / -1
   */
  private double direction() {
    return switch (side) {
      case LEFT, TOP -> 1;
      case RIGHT, BOTTOM -> -1;
    };
  }

  /**
   * 取初始尺寸：优先用参数里的 initialSize，其次面板 pref，最后 min。
   *
   * @return 未夹取的尺寸
   */
  private double initialBase() {
    if (!Double.isNaN(options.initialSize())) {
      return options.initialSize();
    }
    double computed = isVertical() ? panel.prefWidth(-1) : panel.prefHeight(-1);
    if (computed > 0) {
      return computed;
    }
    double actual = isVertical() ? panel.getWidth() : panel.getHeight();
    if (actual > 0) {
      return actual;
    }
    return options.minSize();
  }

  /**
   * 按参数设置分隔条自身的命中带尺寸。
   */
  private void applyMetrics() {
    double hit = options.hitThickness();
    if (isVertical()) {
      setMinWidth(hit);
      setPrefWidth(hit);
      setMaxWidth(hit);
      setMinHeight(0);
      setMaxHeight(Double.MAX_VALUE);
    } else {
      setMinHeight(hit);
      setPrefHeight(hit);
      setMaxHeight(hit);
      setMinWidth(0);
      setMaxWidth(Double.MAX_VALUE);
    }
  }

  /**
   * 直接改面板尺寸（不做动画、不夹取）。
   *
   * @param value 尺寸
   */
  private void applyRaw(double value) {
    size = value;
    if (isVertical()) {
      panel.setMinWidth(value);
      panel.setPrefWidth(value);
      panel.setMaxWidth(value);
    } else {
      panel.setMinHeight(value);
      panel.setPrefHeight(value);
      panel.setMaxHeight(value);
    }
  }

  /**
   * 按下：双击复位，否则开始拖动。
   *
   * @param event 鼠标事件
   */
  private void handlePressed(MouseEvent event) {
    if (event.getButton() != MouseButton.PRIMARY) {
      return;
    }
    requestFocus();
    if (event.getClickCount() == 2 && options.doubleClickReset()) {
      resetSize();
      event.consume();
      return;
    }
    stopResetAnimation();
    dragging = true;
    dragStartPosition = isVertical() ? event.getSceneX() : event.getSceneY();
    dragStartSize = size;
    pendingSize = size;
    pseudoClassStateChanged(DRAGGING, true);

    Scene scene = getScene();
    if (scene != null) {
      previousSceneCursor = scene.getCursor();
      // 光标设在场景上：拖出分隔条边界也不会变回箭头（旧版「闪」的主因）
      scene.setCursor(isVertical() ? Cursor.H_RESIZE : Cursor.V_RESIZE);
      if (options.escCancel()) {
        escapeFilter = this::handleEscape;
        scene.addEventFilter(KeyEvent.KEY_PRESSED, escapeFilter);
      }
      if (options.blockAdjacentScroll()) {
        scrollFilter = scrollEvent -> {
          if (dragging) {
            scrollEvent.consume();
          }
        };
        scene.addEventFilter(ScrollEvent.SCROLL, scrollFilter);
      }
    }
    event.consume();
  }

  /**
   * 拖动：位移 × 跟手比例 × 方向，吸附后夹取。
   *
   * @param event 鼠标事件
   */
  private void handleDragged(MouseEvent event) {
    if (!dragging) {
      return;
    }
    double position = isVertical() ? event.getSceneX() : event.getSceneY();
    double delta = (position - dragStartPosition) * direction();
    double target = SplitterMath.target(dragStartSize, delta,
        options.followRatio(), options.minSize(), options.maxSize(), options.snapStep());
    pendingSize = target;
    if (options.liveResize()) {
      applyRaw(target);
    }
    event.consume();
  }

  /**
   * 松手：非实时模式下在这里落位。
   *
   * @param event 鼠标事件
   */
  private void handleReleased(MouseEvent event) {
    if (!dragging) {
      return;
    }
    if (!options.liveResize()) {
      applyRaw(pendingSize);
    }
    finishDrag();
    event.consume();
  }

  /**
   * Esc：回到按下瞬间的尺寸。
   *
   * @param event 键盘事件
   */
  private void handleEscape(KeyEvent event) {
    if (event.getCode() == KeyCode.ESCAPE && dragging) {
      applyRaw(dragStartSize);
      finishDrag();
      event.consume();
    }
  }

  /**
   * 结束拖动：摘过滤器、还原光标与伪类。
   */
  private void finishDrag() {
    dragging = false;
    pseudoClassStateChanged(DRAGGING, false);
    Scene scene = getScene();
    if (scene != null) {
      // 必须恢复成 null（交还给节点自己的 cursor），不能恢复成 DEFAULT：
      // 场景级 DEFAULT 会一直压住可选文字的 TEXT，整个应用只剩箭头。
      scene.setCursor(previousSceneCursor);
      previousSceneCursor = null;
      if (escapeFilter != null) {
        scene.removeEventFilter(KeyEvent.KEY_PRESSED, escapeFilter);
        escapeFilter = null;
      }
      if (scrollFilter != null) {
        scene.removeEventFilter(ScrollEvent.SCROLL, scrollFilter);
        scrollFilter = null;
      }
    }
  }

  /**
   * 键盘：方向键按步长调整，Shift 加速，Home/End 到两端。
   *
   * @param event 键盘事件
   */
  private void handleKeyPressed(KeyEvent event) {
    double step = event.isShiftDown() ? options.keyboardFastStep() : options.keyboardStep();
    KeyCode code = event.getCode();
    boolean handled = true;
    if (isVertical() && code == KeyCode.LEFT) {
      adjust(-step);
    } else if (isVertical() && code == KeyCode.RIGHT) {
      adjust(step);
    } else if (!isVertical() && code == KeyCode.UP) {
      adjust(-step);
    } else if (!isVertical() && code == KeyCode.DOWN) {
      adjust(step);
    } else if (code == KeyCode.HOME) {
      setSize(options.minSize());
    } else if (code == KeyCode.END && options.maxSize() != Double.MAX_VALUE) {
      setSize(options.maxSize());
    } else {
      handled = false;
    }
    if (handled) {
      event.consume();
    }
  }

  /**
   * 停掉正在跑的复位动画。
   */
  private void stopResetAnimation() {
    if (resetAnimation != null) {
      resetAnimation.stop();
      resetAnimation = null;
    }
  }
}
