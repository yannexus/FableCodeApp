package com.fablecode.fx.components;

import javafx.animation.Interpolator;
import javafx.animation.TranslateTransition;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Region;
import javafx.scene.shape.Circle;
import javafx.util.Duration;

/**
 * 开关：30×17 的轨道 + 13px 圆钮，位移 13px，切换动画 120ms。
 *
 * <p>
 * <b>开关用于「立刻生效」的二元设置</b>；需要用户再点一次确认的，用 {@link FCheckBox}。
 * 语义走 {@link #selectedProperty()}，和 JavaFX 其他控件一致。
 * </p>
 *
 * <pre>{@code
 * FSwitch follow = new FSwitch();
 * follow.selectedProperty().bindBidirectional(model.followProperty());
 * }</pre>
 */
public class FSwitch extends Region {

  /** 打开伪类。 */
  private static final PseudoClass ON = PseudoClass.getPseudoClass("on");

  /** 轨道宽。 */
  private static final double TRACK_WIDTH = 30;

  /** 轨道高。 */
  private static final double TRACK_HEIGHT = 17;

  /** 圆钮直径。 */
  private static final double KNOB_SIZE = 13;

  /** 圆钮与轨道边的距离。 */
  private static final double KNOB_INSET = 2;

  /** 圆钮位移。 */
  private static final double KNOB_TRAVEL = TRACK_WIDTH - KNOB_SIZE - KNOB_INSET * 2;

  /** 是否打开。 */
  private final BooleanProperty selected = new SimpleBooleanProperty(this, "selected");

  /** 圆钮。 */
  private final Circle knob = new Circle(KNOB_SIZE / 2);

  /** 位移动画。 */
  private final TranslateTransition slide =
      new TranslateTransition(Duration.millis(120), knob);

  /**
   * 构造（默认关）。
   */
  public FSwitch() {
    getStyleClass().add("f-switch");
    setFocusTraversable(true);
    setMinSize(TRACK_WIDTH, TRACK_HEIGHT);
    setPrefSize(TRACK_WIDTH, TRACK_HEIGHT);
    setMaxSize(TRACK_WIDTH, TRACK_HEIGHT);

    knob.getStyleClass().add("f-switch-knob");
    knob.setLayoutX(KNOB_SIZE / 2 + KNOB_INSET);
    knob.setLayoutY(TRACK_HEIGHT / 2);
    getChildren().add(knob);

    slide.setInterpolator(Interpolator.EASE_BOTH);
    slide.setToX(0);

    selected.addListener((observable, oldValue, newValue) -> {
      pseudoClassStateChanged(ON, newValue);
      animateKnob(newValue);
    });

    setOnMouseClicked(event -> {
      if (isDisabled()) {
        return;
      }
      requestFocus();
      setSelected(!isSelected());
      event.consume();
    });
    setOnKeyPressed(event -> {
      if (isDisabled()) {
        return;
      }
      if (event.getCode() == KeyCode.SPACE || event.getCode() == KeyCode.ENTER) {
        setSelected(!isSelected());
        event.consume();
      }
    });
  }

  @Override
  protected void layoutChildren() {
    // 圆钮始终竖直居中；横向靠 translateX 做位移（打开时滑到右侧）
    knob.setLayoutX(KNOB_SIZE / 2 + KNOB_INSET);
    knob.setLayoutY(getHeight() / 2);
  }

  /**
   * 快捷构造。
   *
   * @param value 初始是否打开
   * @return 开关
   */
  public static FSwitch of(boolean value) {
    FSwitch toggle = new FSwitch();
    toggle.setSelected(value);
    return toggle;
  }

  /**
   * 是否打开。
   *
   * @return 是否打开
   */
  public boolean isSelected() {
    return selected.get();
  }

  /**
   * 设置是否打开。
   *
   * @param value 是否打开
   */
  public void setSelected(boolean value) {
    selected.set(value);
  }

  /**
   * 选中属性（可绑定）。
   *
   * @return 属性
   */
  public BooleanProperty selectedProperty() {
    return selected;
  }

  /**
   * 圆钮滑动。
   *
   * @param on 是否打开
   */
  private void animateKnob(boolean on) {
    slide.stop();
    if (getScene() == null) {
      // 还没上场景（构造期）直接落位，别做动画
      knob.setTranslateX(on ? KNOB_TRAVEL : 0);
      return;
    }
    slide.setFromX(knob.getTranslateX());
    slide.setToX(on ? KNOB_TRAVEL : 0);
    slide.play();
  }
}
