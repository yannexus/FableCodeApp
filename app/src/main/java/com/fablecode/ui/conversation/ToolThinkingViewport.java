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

  private final Label text = new Label();
  private final Rectangle clip = new Rectangle();
  private final Timeline timeline = new Timeline();

  /** 滑动缓冲窗口时新增的文本片段；非空表示这次更新靠新增片段高度计算滚动距离。 */
  private String appendedSuffix = "";

  /** 测量新增片段高度用的离屏文本节点（复用，不挂场景）。 */
  private final javafx.scene.text.Text measureProbe = new javafx.scene.text.Text();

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
    measureProbe.setLineSpacing(0);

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
    String delta = appendedDelta(previous, next);
    boolean appended = !previous.isEmpty() && !delta.isEmpty();
    boolean prefixAppend = appended && next.startsWith(previous);
    text.setText(next);
    textChanged = true;
    // 缓冲截头（滑动窗口）时整体高度基本不变，需要按新增片段高度补出一段向上滚动距离。
    appendedSuffix = appended && !prefixAppend ? delta : "";
    animateNext = appended && positioned;
    requestLayout();
  }

  /**
   * 计算新文本相对旧文本追加的片段；无法判断为追加（内容被替换）时返回空串。
   *
   * <p>除直接前缀追加外，也识别缓冲截头后的滑动窗口：新文本以旧文本的后缀开头，
   * 尾部多出新片段。</p>
   *
   * @param previous 旧文本
   * @param next     新文本
   * @return 追加片段；替换时为空串
   */
  static String appendedDelta(String previous, String next) {
    if (next.startsWith(previous)) {
      return next.substring(previous.length());
    }
    int probeLength = Math.min(24, next.length());
    if (probeLength < 4 || previous.length() < probeLength) {
      return "";
    }
    String probe = next.substring(0, probeLength);
    int index = previous.indexOf(probe);
    while (index >= 0) {
      int overlap = previous.length() - index;
      if (overlap >= probeLength && overlap < next.length()
          && next.regionMatches(0, previous, index, overlap)) {
        return next.substring(overlap);
      }
      index = previous.indexOf(probe, index + 1);
    }
    return "";
  }

  /** 清空文本、停止动画并复位偏移。 */
  void clear() {
    timeline.stop();
    text.setText("");
    text.setTranslateY(0);
    targetOffset = 0;
    appendedSuffix = "";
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
    String pendingSuffix = appendedSuffix;
    appendedSuffix = "";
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
    boolean animate = animateNext;
    animateNext = false;
    if (animate && !pendingSuffix.isEmpty()) {
      // 滑动窗口整体高度基本不变：从「新增片段藏在视口下方」的偏移平滑滚到底部锚点。
      // 起点不得小于当前偏移，否则每个分片都会先向下回跳一段再向上滚，表现为自身抖动。
      double extra = measureHeight(pendingSuffix, width);
      double from = slideStartOffset(current, target, extra);
      if (target - from > 0.5) {
        animateTo(from, target);
      } else {
        snapTo(target);
      }
    } else if (animate && target >= current && target - current > 0.5) {
      animateTo(current, target);
    } else {
      snapTo(target);
    }
  }

  /**
   * 滑动窗口追加时的动画起点：从当前偏移或「底部锚点减去新增片段高度」中取较大者，
   * 且不超过目标偏移；保证流式追加期间偏移单调向上，不会先向下跳。
   *
   * @param current 当前偏移
   * @param target  新的底部锚点
   * @param extra   新增片段的换行高度
   * @return 动画起点偏移
   */
  static double slideStartOffset(double current, double target, double extra) {
    if (target < current) {
      return target;
    }
    return Math.min(target, Math.max(current, target - extra));
  }

  /** 测量一段文本在当前可用宽度下的换行高度。 */
  private double measureHeight(String value, double width) {
    double available = width - text.getInsets().getLeft() - text.getInsets().getRight();
    if (value.isEmpty() || available <= 0) {
      return 0;
    }
    measureProbe.setFont(text.getFont());
    measureProbe.setWrappingWidth(available);
    measureProbe.setText(value);
    return Math.max(0, measureProbe.getLayoutBounds().getHeight());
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
    // 固定速度连续追底：时长只由距离 / 速度决定，不做上下限截断，避免高频分片时忽快忽慢。
    double millis = scrollMillis(distance);
    timeline.stop();
    timeline.getKeyFrames().setAll(
        new KeyFrame(Duration.ZERO,
            new KeyValue(text.translateYProperty(), -from, Interpolator.LINEAR)),
        new KeyFrame(Duration.millis(millis),
            new KeyValue(text.translateYProperty(), -to, Interpolator.LINEAR)));
    timeline.playFromStart();
  }

  /** 按固定滚动速度换算距离对应的动画时长（毫秒）。 */
  static double scrollMillis(double distance) {
    return distance / SCROLL_SPEED;
  }

  private void stopForDetach() {
    if (timeline.getStatus() == Animation.Status.RUNNING) {
      timeline.stop();
    }
    resync = true;
  }
}
