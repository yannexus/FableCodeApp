package com.fableui.ui.components;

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
import javafx.geometry.Point2D;
import javafx.scene.control.Labeled;
import javafx.scene.paint.Color;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Paint;
import javafx.scene.paint.Stop;
import javafx.util.Duration;

/**
 * 文字渐变流光：同一文字色的明暗带沿文字横向扫过。
 *
 * <p>不引入第二种颜色：高光由原文字色向白（深色底）或向黑（浅色底）偏移
 * {@link FMotion#SHIFT} 得到，两侧底带反向偏移同一幅度，观感是“亮 → 暗 → 亮”的流光。
 * 每帧把进度换算成一个移动的 {@link LinearGradient} 写进 {@code textFill}；只在节点
 * 处于场景中且可见时播放，停止时还原原始填充色。</p>
 *
 * <p>为什么不用 CSS 覆盖：{@code -fx-text-fill} 会在每次样式重算时把代码设的值冲掉，
 * 而动画每帧重设一次，因此这里允许 CSS 与动画交替，视觉上只可能在悬停那一帧闪回底色。</p>
 */
public final class FTextShimmer {

  /** 一次流光周期。 */
  private static final Duration PERIOD = Duration.millis(1000);

  /** 统一模式在未入场景时估算目标间距用的兜底间隔（与 {@code f-status-row-body} 的 6px 间距一致）。 */
  private static final double UNIFIED_GAP = 6;

  /** 被流光的文字节点。 */
  private final List<Labeled> targets;

  /** 是否让多个目标共用一条连续光带（默认 false：每个目标各扫各的）。 */
  private final boolean unified;

  /** 统一模式的光带基色：只取一次，所有目标共用同一条明暗基准。 */
  private Color unifiedBase;

  /** 流光进度 0..1。 */
  private final DoubleProperty progress = new SimpleDoubleProperty();

  /** 循环时间线。 */
  private final Timeline timeline;

  /** 激活前的填充色（停止时还原）。 */
  private final Map<Labeled, Paint> originals = new IdentityHashMap<>();

  /** 已经主动补跑过样式的目标（避免每帧重复 applyCss）。 */
  private final java.util.Set<Labeled> cssNudged =
      java.util.Collections.newSetFromMap(new IdentityHashMap<>());

  /** 是否处于活动状态（还需场景与可见性满足才会播放）。 */
  private boolean active;

  /**
   * 构造。
   *
   * @param targets 需要流光的文字节点
   */
  public FTextShimmer(Labeled... targets) {
    this(false, targets);
  }

  /**
   * 统一流光：多个目标共用一条连续光带，名称与参数之间不会出现两道独立的扫光。
   *
   * @param targets 共享同一光带的文字节点
   * @return 统一流光实例
   */
  public static FTextShimmer unified(Labeled... targets) {
    return new FTextShimmer(true, targets);
  }

  /**
   * 内部构造入口：保留公开构造器的单目标默认行为。
   *
   * @param unified 是否多目标共享光带
   * @param targets 需要流光的文字节点
   */
  private FTextShimmer(boolean unified, Labeled... targets) {
    this.unified = unified;
    this.targets = new ArrayList<>(List.of(targets));
    timeline = new Timeline(
        new KeyFrame(Duration.ZERO, new KeyValue(progress, 0, Interpolator.LINEAR)),
        new KeyFrame(PERIOD, new KeyValue(progress, 1, Interpolator.LINEAR)));
    timeline.setCycleCount(Animation.INDEFINITE);
    progress.addListener((obs, oldValue, newValue) -> apply());
    for (Labeled target : this.targets) {
      target.sceneProperty().addListener((obs, oldScene, newScene) -> sync());
      target.visibleProperty().addListener((obs, oldValue, newValue) -> sync());
      // 统一模式的光带跨度由两个目标的场景坐标差决定：布局一变（参数变长、窗口缩放）
      // 必须立刻按新坐标重算，否则下一帧到来前光带会错位。
      // 但静止行也会经历布局：流光没跑时绝不能染色，否则完成的行会永久停在
      // 某一帧的渐变截图上（名称被压在暗端，悬停触发一次样式重算才“变亮”）。
      if (unified) {
        target.layoutXProperty().addListener((obs, oldValue, newValue) -> {
          if (timeline.getStatus() == Animation.Status.RUNNING) {
            apply();
          }
        });
      }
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
    unifiedBase = null;
  }

  /**
   * 按当前进度把每个目标染成移动的渐变。
   *
   * <p>基色在**第一帧**才记录：行刚建好时还没跑样式，{@code getTextFill()} 是 Label 的默认黑，
   * 提前记录会把整行文字染黑。遇到默认黑就先跳过这一帧，等 CSS 生效后再记录并开始流光。</p>
   *
   * <p>统一模式下所有目标共用同一个基色（取可见目标里第一个可用的），明暗基准一致，
   * 名称与参数才是同一条光带；非统一模式仍按各自基色扫光。</p>
   */
  private void apply() {
    double from = -1 + 2 * progress.get();
    if (unified && targets.size() > 1) {
      // 统一坐标系：同一行里各目标的 localToScene(0,0) 差值就是文字原点的间距（含 HBox 间距）。
      // 一条光带位于 from*band，落到第 i 个目标本地就是 from*band - offset_i，视觉上连续扫过。
      // 跨度算到最后一个**可见**目标为止：末尾隐藏的 hint 不参与布局，不能把光带拉长。
      double firstX = targets.get(0).getScene() != null
          ? targets.get(0).localToScene(Point2D.ZERO).getX() : 0;
      int size = targets.size();
      double[] offsets = new double[size];
      double band = 0;
      double cumulativeFallback = 0;
      for (int i = 0; i < size; i++) {
        Labeled target = targets.get(i);
        double span = spanOf(target);
        // 早期帧尚未入场景时才用累计宽度兜底，避免整段光带都挤在 0。
        double x = target.getScene() != null
            ? target.localToScene(Point2D.ZERO).getX() : cumulativeFallback;
        double offset = x - firstX;
        offsets[i] = offset;
        if (target.isVisible()) {
          band = Math.max(band, offset + span);
        }
        cumulativeFallback += span + UNIFIED_GAP;
      }
      // 逐个记录可见目标自己的原始文字色：共享光带只有一个基色，但**还原**必须按目标各回各的
      // CSS 色。只记共享基色的那个目标，其余目标停止后会永久卡在最后一帧的渐变上。
      for (Labeled target : targets) {
        if (target.isVisible()) {
          baseOf(target);
        }
      }
      Color base = unifiedBase();
      if (base == null) {
        return;
      }
      Color peak = peakOf(base);
      Color dim = dimOf(base);
      for (int i = 0; i < size; i++) {
        Labeled target = targets.get(i);
        if (!target.isVisible()) {
          continue;
        }
        double offset = offsets[i];
        target.setTextFill(new LinearGradient(from * band - offset, 0,
            (from + 1) * band - offset, 0, false, javafx.scene.paint.CycleMethod.NO_CYCLE,
            unifiedStops(peak, dim)));
      }
      return;
    }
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

  /**
   * 统一光带的明暗渐变：一条光带里高光位置固定，各目标按同一套 Stop 着色。
   *
   * @param peak 高光色
   * @param dim  底带色
   * @return 渐变 Stop 列表
   */
  private static List<Stop> unifiedStops(Color peak, Color dim) {
    return List.of(new Stop(0, dim), new Stop(0.4, dim),
        new Stop(0.46, peak), new Stop(0.54, peak),
        new Stop(0.6, dim), new Stop(1, dim));
  }

  /**
   * 统一模式的基色：取第一个可见目标已解析出的文字色，之后不再变。
   *
   * <p>不能让各目标用自己的文字色：名称是主文字色、参数是次级色，两者明暗基准不同，
   * 即使共享一条渐变坐标，看起来仍是两道独立的扫光。基色一次锁定也保证中途换主题时，
   * 同一条光带内的两个目标不会一先一后跳色。</p>
   *
   * @return 基色；样式尚未就绪时为 null
   */
  private Color unifiedBase() {
    if (unifiedBase != null) {
      return unifiedBase;
    }
    for (Labeled target : targets) {
      Color base = baseOf(target);
      // 跳过样式还没落地（默认黑）的目标，等可见目标的颜色就绪再锁定。
      if (base != null && target.isVisible()) {
        unifiedBase = base;
        return unifiedBase;
      }
    }
    return null;
  }

  /**
   * 测试钩子：目标当前渐变的起点（统一模式下反映各目标在同一坐标系的偏移）。
   *
   * @param index 目标序号
   * @return 渐变起点；尚未被染色时为 NaN
   */
  double gradientStart(int index) {
    Paint fill = targets.get(index).getTextFill();
    return fill instanceof LinearGradient gradient ? gradient.getStartX() : Double.NaN;
  }

  /**
   * 测试钩子：统一模式锁定的光带基色。
   *
   * @return 基色；尚未锁定或非统一模式时为 null
   */
  Color unifiedBasePaint() {
    return unifiedBase;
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
  static Color peakOf(Color base) {
    return base.getBrightness() > 0.5
        ? base.interpolate(Color.WHITE, FMotion.SHIFT)
        : base.interpolate(Color.BLACK, FMotion.SHIFT);
  }

  /** 高光两侧的底带：与高光同一幅度反向偏移，平均亮度接近基色。 */
  static Color dimOf(Color base) {
    return base.getBrightness() > 0.5
        ? base.interpolate(Color.BLACK, FMotion.SHIFT)
        : base.interpolate(Color.WHITE, FMotion.SHIFT);
  }
}
