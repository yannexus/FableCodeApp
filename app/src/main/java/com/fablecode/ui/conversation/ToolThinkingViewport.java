package com.fablecode.ui.conversation;

import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.layout.Region;
import javafx.scene.shape.Rectangle;
import javafx.util.Duration;

/**
 * 思考态的三行滚动视口：文本超出视口时向上平滑滚动，始终显示最新的尾部内容。
 *
 * <p>只负责视口内部的文本排版、裁剪与滚动动画；固定高度与所在行的一致性由
 * {@link ToolGroupView} 管理。新文本追加时从当前偏移平滑滚到新的底部锚点，
 * 文本被替换或视口尺寸变化时直接对齐，避免回弹或残留偏移。</p>
 */
final class ToolThinkingViewport extends Region {

  /** 滚动速度（像素 / 毫秒），约 220px/s，接近常用阅读节奏。 */
  private static final double SCROLL_SPEED = 0.22;

  /** 单次滚动最短时长，避免极小增量看起来像瞬间跳变。 */
  private static final double MIN_SCROLL_MILLIS = 90;

  /** 单次滚动最长时长；高频流式更新时不断从当前位置接续。 */
  private static final double MAX_SCROLL_MILLIS = 520;

  private final Label text = new Label();
  private final Rectangle clip = new Rectangle();
  private final Timeline timeline = new Timeline();

  private boolean textChanged;
  private boolean animateNext;
  private boolean positioned;
  private boolean resync;
  private double laidOutWidth = -1;
  private double laidOutHeight = -1;
  private double targetOffset;

  /** 构造空视口；字体与文字颜色由宿主绑定到总行按钮。 */
  ToolThinkingViewport() {
    getStyleClass().add("fx-tool-summary-thinking");
    setMinWidth(0);
    setMaxWidth(Double.MAX_VALUE);
    setMinHeight(0);

    text.getStyleClass().add("fx-tool-summary-thinking-text");
    text.setWrapText(true);
    text.setAlignment(Pos.TOP_LEFT);
    text.setTextOverrun(OverrunStyle.CLIP);
    text.setMinWidth(0);
    text.setMaxWidth(Double.MAX_VALUE);
    text.setMouseTransparent(true);
    getChildren().add(text);

    clip.widthProperty().bind(widthProperty());
    clip.heightProperty().bind(heightProperty());
    setClip(clip);

    sceneProperty().addListener((obs, oldScene, newScene) -> {
      if (newScene == null) {
        stopForDetach();
      } else {
        requestLayout();
      }
    });
    visibleProperty().addListener((obs, wasVisible, visible) -> {
      if (!visible) {
        stopForDetach();
      } else {
        requestLayout();
      }
    });
  }

  /** 供宿主绑定字体与文字颜色，以及测试检查内容。 */
  Label textNode() {
    return text;
  }

  /** 更新思考文本；追加内容时触发向上滚动，替换内容时直接对齐。 */
  void setText(String value) {
    String next = value == null ? "" : value;
    String previous = text.getText() == null ? "" : text.getText();
    if (next.equals(previous)) {
      return;
    }
    boolean appended = !previous.isEmpty() && next.startsWith(previous);
    text.setText(next);
    textChanged = true;
    animateNext = appended && positioned;
    requestLayout();
  }

  /** 清空文本、停止动画并复位偏移。 */
  void clear() {
    timeline.stop();
    text.setText("");
    text.setTranslateY(0);
    targetOffset = 0;
    textChanged = false;
    animateNext = false;
    positioned = false;
    resync = false;
    laidOutWidth = -1;
    laidOutHeight = -1;
  }

  /** 当前是否正在播放滚动动画（测试钩子）。 */
  boolean isScrolling() {
    return timeline.getStatus() == Animation.Status.RUNNING;
  }

  /** 当前滚动偏移（文本向上移动的像素数，测试钩子）。 */
  double scrollOffset() {
    return -text.getTranslateY();
  }

  /** 当前应到达的底部锚点偏移（测试钩子）。 */
  double targetOffset() {
    return targetOffset;
  }

  @Override
  protected double computePrefWidth(double height) {
    return 0;
  }

  @Override
  protected double computePrefHeight(double width) {
    return 0;
  }

  @Override
  protected void layoutChildren() {
    double width = getWidth();
    double height = getHeight();
    if (width <= 0 || height <= 0) {
      return;
    }
    double contentHeight = text.prefHeight(width);
    text.resizeRelocate(0, 0, width, contentHeight);

    boolean changed = textChanged || resync || !positioned;
    textChanged = false;
    boolean sizeChanged = Math.abs(width - laidOutWidth) > 0.5
        || Math.abs(height - laidOutHeight) > 0.5;
    laidOutWidth = width;
    laidOutHeight = height;

    double target = Math.max(0, contentHeight - height);
    targetOffset = target;
    if (!positioned || resync || (sizeChanged && !changed)) {
      snapTo(target);
      positioned = true;
      resync = false;
      animateNext = false;
      return;
    }
    if (!changed) {
      return;
    }
    double current = -text.getTranslateY();
    boolean animate = animateNext && target >= current;
    animateNext = false;
    if (animate && target - current > 0.5) {
      animateTo(current, target);
    } else {
      snapTo(target);
    }
  }

  private void snapTo(double target) {
    timeline.stop();
    text.setTranslateY(-target);
  }

  private void animateTo(double from, double to) {
    double distance = to - from;
    if (distance <= 0.5) {
      snapTo(to);
      return;
    }
    double millis = Math.max(MIN_SCROLL_MILLIS, Math.min(MAX_SCROLL_MILLIS,
        distance / SCROLL_SPEED));
    timeline.stop();
    timeline.getKeyFrames().setAll(
        new KeyFrame(Duration.ZERO,
            new KeyValue(text.translateYProperty(), -from, Interpolator.LINEAR)),
        new KeyFrame(Duration.millis(millis),
            new KeyValue(text.translateYProperty(), -to, Interpolator.LINEAR)));
    timeline.playFromStart();
  }

  private void stopForDetach() {
    if (timeline.getStatus() == Animation.Status.RUNNING) {
      timeline.stop();
    }
    resync = true;
  }
}
