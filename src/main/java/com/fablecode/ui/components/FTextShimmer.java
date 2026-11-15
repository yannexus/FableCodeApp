package com.fablecode.ui.components;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import javafx.animation.Animation;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.beans.property.DoubleProperty;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.scene.control.Labeled;
import javafx.scene.paint.Color;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.Stop;
import javafx.util.Duration;

/**
 * 文字渐变流光：同一文字色的明暗带沿文字横向扫过。
 *
 * <p>不引入第二种颜色：高光由原文字色向白（深色底）或向黑（浅色底）偏移得到，
 * 观感是“亮 → 暗 → 亮”的流光。每帧把进度换算成一个移动的 {@link LinearGradient}
 * 写进 {@code textFill}；只在节点处于场景中且可见时播放，停止时还原原始填充色。</p>
 *
 * <p>为什么不用 CSS 覆盖：{@code -fx-text-fill} 会在每次样式重算时把代码设的值冲掉，
 * 而动画每帧重设一次，因此这里允许 CSS 与动画交替，视觉上只可能在悬停那一帧闪回底色。</p>
 */
public final class FTextShimmer {

  /** 一次流光周期。 */
  private static final Duration PERIOD = Duration.millis(1000);

  /** 高光带的明暗偏移：亮文字压到纯白、暗文字压到纯黑。 */
  private static final double PEAK_SHIFT = 1.0;

  /** 非高光段压暗 / 提亮更多，让流光有足够落差。 */
  private static final double TROUGH_SHIFT = 0.4;

  /** 被流光的文字节点。 */
  private final List<Labeled> targets;

  /** 流光进度 0..1。 */
  private final DoubleProperty progress = new SimpleDoubleProperty();

  /** 循环时间线。 */
  private final Timeline timeline;

  /** 激活前的填充色（停止时还原）。 */
  private final Map<Labeled, Paint> originals = new IdentityHashMap<>();

  /** 已经主动补跑过样式的目标（避免每帧重复 applyCss）。 */
  private final java.util.Set<Labeled> cssNudged =
      java.util.Collections.newSetFromMap(new IdentityHashMap<>());

  /** 本次激活使用的高光色（激活时解析一次，避免每帧读主题）。 */
  /** 是否处于活动状态（还需场景与可见性满足才会播放）。 */
  private boolean active;

  /**
   * 构造。
   *
   * @param targets 需要流光的文字节点
   */
  public FTextShimmer(Labeled... targets) {
    this.targets = new ArrayList<>(List.of(targets));
    timeline = new Timeline(
        new KeyFrame(Duration.ZERO, new KeyValue(progress, 0, Interpolator.LINEAR)),
        new KeyFrame(PERIOD, new KeyValue(progress, 1, Interpolator.LINEAR)));
    timeline.setCycleCount(Animation.INDEFINITE);
    progress.addListener((obs, oldValue, newValue) -> apply());
    for (Labeled target : this.targets) {
      target.sceneProperty().addListener((obs, oldScene, newScene) -> sync());
      target.visibleProperty().addListener((obs, oldValue, newValue) -> sync());
    }
  }

  /**
   * 开关流光。
   *
   * @param value true 表示该行正在运行
   */
  public void setActive(boolean value) {
    if (active == value) {
      return;
    }
    active = value;
    sync();
  }

  /**
   * 是否处于活动状态。
   *
   * @return true 表示已开启
   */
  public boolean isActive() {
    return active;
  }

  /**
   * 动画是否真正在跑。
   *
   * @return true 表示正在播放
   */
  public boolean isRunning() {
    return timeline.getStatus() == Animation.Status.RUNNING;
  }

  /**
   * 第一个目标激活前记录的填充色（回归用：必须是 CSS 解析后的颜色，不能是默认黑）。
   *
   * @return 原始填充色；尚未激活时为 null
   */
  Paint basePaint() {
    return targets.isEmpty() ? null : originals.get(targets.get(0));
  }

  /** 按当前状态启停；停止时还原原始填充色。 */
  private void sync() {
    boolean should = active && targets.stream()
        .anyMatch(target -> target.getScene() != null && target.isVisible());
    if (should) {
      if (timeline.getStatus() != Animation.Status.RUNNING) {
        timeline.play();
      }
    } else {
      timeline.stop();
      restoreOriginals();
    }
  }

  /** 还原原始填充色。 */
  private void restoreOriginals() {
    for (Map.Entry<Labeled, Paint> entry : originals.entrySet()) {
      entry.getKey().setTextFill(entry.getValue());
    }
    originals.clear();
  }

  /**
   * 按当前进度把每个目标染成移动的渐变。
   *
   * <p>基色在**第一帧**才记录：行刚建好时还没跑样式，{@code getTextFill()} 是 Label 的默认黑，
   * 提前记录会把整行文字染黑。遇到默认黑就先跳过这一帧，等 CSS 生效后再记录并开始流光。</p>
   */
  private void apply() {
    double from = -1 + 2 * progress.get();
    for (Labeled target : targets) {
      Color base = baseOf(target);
      if (base == null) {
        continue;
      }
      // 用文字宽度（而不是控件宽度）作为渐变跨度：控件被 HGrow 拉满时，按控件宽度算会让
      // 光带大部分时间扫在空白上，文字只看到缓慢的整体明暗，流光不明显。
      double span = spanOf(target);
      target.setTextFill(new LinearGradient(from * span, 0, (from + 1) * span, 0, false,
          javafx.scene.paint.CycleMethod.NO_CYCLE,
          new Stop(0, dimOf(base)), new Stop(0.4, dimOf(base)),
          new Stop(0.46, peakOf(base)), new Stop(0.54, peakOf(base)),
          new Stop(0.6, dimOf(base)), new Stop(1, dimOf(base))));
    }
  }

  /** 文字实际占用的横向跨度：取内容宽度与实际宽度的较小值。 */
  private static double spanOf(Labeled target) {
    double pref = target.prefWidth(-1);
    double width = target.getWidth();
    double span = width > 0 ? Math.min(pref, width) : pref;
    return Math.max(24, span);
  }

  /** 取目标的原始文字色；尚未跑样式（默认黑）时返回 null，等下一帧。 */
  private Color baseOf(Labeled target) {
    Paint recorded = originals.get(target);
    if (recorded instanceof Color color) {
      return color;
    }
    Color current = colorOf(target.getTextFill());
    if (current != null) {
      originals.put(target, current);
      return current;
    }
    // 行刚挂进场景时样式可能还没跑：主动补一次（每个目标只补一次，避免每帧 applyCss）。
    if (target.getScene() != null && cssNudged.add(target)) {
      target.applyCss();
      current = colorOf(target.getTextFill());
      if (current != null) {
        originals.put(target, current);
        return current;
      }
    }
    return null;
  }

  /** 可用的文字色：默认黑视为“样式未就绪”，返回 null。 */
  private static Color colorOf(Paint paint) {
    return paint instanceof Color color && !Color.BLACK.equals(color) ? color : null;
  }

  /** 高光只改明暗：亮文字向白偏，暗文字向黑偏，不引入第二种色相。 */
  private static Color peakOf(Color base) {
    return base.getBrightness() > 0.5
        ? base.interpolate(Color.WHITE, PEAK_SHIFT)
        : base.interpolate(Color.BLACK, PEAK_SHIFT);
  }

  /** 高光两侧的底带：亮文字略压暗、暗文字略提亮，让明暗落差看得出来。 */
  private static Color dimOf(Color base) {
    return base.getBrightness() > 0.5
        ? base.interpolate(Color.BLACK, TROUGH_SHIFT)
        : base.interpolate(Color.WHITE, TROUGH_SHIFT);
  }
}
