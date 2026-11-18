package com.fableui.ui.layout;

import java.util.Objects;

/**
 * {@link FSplitter} 的手感参数（不可变）。
 *
 * <p>
 * 拖拽「跟不跟手」不是靠调代码里的魔数，而是靠这份参数：{@link #builder()} 建一份、
 * {@link FSplitter#setOptions(SplitterOptions)} 换上去，运行期也能改。默认值就是推荐的跟手档，
 * 只有「需要更精细」或「需要更跟手」时才动它。
 * </p>
 *
 * <p>
 * 所有尺寸都是<b>逻辑像素</b>。参数一旦越界（负数、上限小于下限、线宽大于命中带宽）就在
 * {@code build()} 时抛 {@link IllegalArgumentException}，不做静默纠正——静默纠正会让
 * 「我明明设了 0」这类问题查很久。
 * </p>
 */
public final class SplitterOptions {

  /** 默认命中带宽：5px（视觉线只有 1px，但别要求用户精确压线）。 */
  private static final double DEFAULT_HIT_THICKNESS = 5;

  /** 默认视觉线宽：1px。 */
  private static final double DEFAULT_LINE_THICKNESS = 1;

  /** 默认跟手比例：1.0（鼠标移多少，分隔条移多少）。 */
  private static final double DEFAULT_FOLLOW_RATIO = 1;

  /** 默认最小尺寸：120px。 */
  private static final double DEFAULT_MIN_SIZE = 120;

  /** 默认双击复位动画时长：120ms（唯一允许动画的地方）。 */
  private static final int DEFAULT_RESET_MILLIS = 120;

  /** 默认键盘步长：8px。 */
  private static final double DEFAULT_KEYBOARD_STEP = 8;

  /** 默认键盘加速步长（按住 Shift）：32px。 */
  private static final double DEFAULT_KEYBOARD_FAST_STEP = 32;

  /** 命中带宽。 */
  private final double hitThickness;

  /** 视觉线宽。 */
  private final double lineThickness;

  /** 跟手比例。 */
  private final double followRatio;

  /** 拖动过程中是否实时改尺寸。 */
  private final boolean liveResize;

  /** 最小尺寸。 */
  private final double minSize;

  /** 最大尺寸。 */
  private final double maxSize;

  /** 初始尺寸；{@link Double#NaN} 表示取面板当时的 prefWidth / prefHeight。 */
  private final double initialSize;

  /** 双击是否复位。 */
  private final boolean doubleClickReset;

  /** 拖动中按 Esc 是否取消。 */
  private final boolean escCancel;

  /** 拖动中是否吃掉相邻控件的滚动事件。 */
  private final boolean blockAdjacentScroll;

  /** 键盘步长。 */
  private final double keyboardStep;

  /** 键盘加速步长。 */
  private final double keyboardFastStep;

  /** 吸附步长；0 表示不吸附。 */
  private final double snapStep;

  /** 双击复位的动画时长（毫秒）；0 表示瞬时。 */
  private final int resetAnimationMillis;

  /**
   * 构造（只由 Builder 调用，参数已校验）。
   *
   * @param builder 构造器
   */
  private SplitterOptions(Builder builder) {
    this.hitThickness = builder.hitThickness;
    this.lineThickness = builder.lineThickness;
    this.followRatio = builder.followRatio;
    this.liveResize = builder.liveResize;
    this.minSize = builder.minSize;
    this.maxSize = builder.maxSize;
    this.initialSize = builder.initialSize;
    this.doubleClickReset = builder.doubleClickReset;
    this.escCancel = builder.escCancel;
    this.blockAdjacentScroll = builder.blockAdjacentScroll;
    this.keyboardStep = builder.keyboardStep;
    this.keyboardFastStep = builder.keyboardFastStep;
    this.snapStep = builder.snapStep;
    this.resetAnimationMillis = builder.resetAnimationMillis;
  }

  /**
   * 推荐默认值。
   *
   * @return 默认参数
   */
  public static SplitterOptions defaults() {
    return builder().build();
  }

  /**
   * 新建构造器。
   *
   * @return 构造器
   */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * 命中带宽（逻辑像素）。
   *
   * @return 宽度
   */
  public double hitThickness() {
    return hitThickness;
  }

  /**
   * 视觉线宽（逻辑像素）。
   *
   * @return 宽度
   */
  public double lineThickness() {
    return lineThickness;
  }

  /**
   * 跟手比例：1.0 = 鼠标移多少、面板变多少；0.5 = 拖一半得到一倍效果（更省力但更难精调）。
   *
   * @return 比例
   */
  public double followRatio() {
    return followRatio;
  }

  /**
   * 拖动过程中是否实时改尺寸。
   *
   * @return true 表示实时
   */
  public boolean liveResize() {
    return liveResize;
  }

  /**
   * 最小尺寸。
   *
   * @return 尺寸
   */
  public double minSize() {
    return minSize;
  }

  /**
   * 最大尺寸。
   *
   * @return 尺寸（{@link Double#MAX_VALUE} 表示不限制）
   */
  public double maxSize() {
    return maxSize;
  }

  /**
   * 初始尺寸。
   *
   * @return 尺寸；{@link Double#NaN} 表示取面板当时的 prefWidth / prefHeight
   */
  public double initialSize() {
    return initialSize;
  }

  /**
   * 双击是否复位到初始尺寸。
   *
   * @return true 表示启用
   */
  public boolean doubleClickReset() {
    return doubleClickReset;
  }

  /**
   * 拖动中按 Esc 是否取消（回到按下瞬间的尺寸）。
   *
   * @return true 表示启用
   */
  public boolean escCancel() {
    return escCancel;
  }

  /**
   * 拖动中是否吃掉滚动事件（防止相邻列表跟着滚）。
   *
   * @return true 表示吃掉
   */
  public boolean blockAdjacentScroll() {
    return blockAdjacentScroll;
  }

  /**
   * 键盘步长。
   *
   * @return 像素
   */
  public double keyboardStep() {
    return keyboardStep;
  }

  /**
   * 键盘加速步长（按住 Shift）。
   *
   * @return 像素
   */
  public double keyboardFastStep() {
    return keyboardFastStep;
  }

  /**
   * 吸附步长。
   *
   * @return 像素；0 表示不吸附
   */
  public double snapStep() {
    return snapStep;
  }

  /**
   * 双击复位动画时长。
   *
   * @return 毫秒；0 表示瞬时
   */
  public int resetAnimationMillis() {
    return resetAnimationMillis;
  }

  /**
   * 从当前参数派生一个构造器（改一两个参数时不用从头写）。
   *
   * @return 构造器
   */
  public Builder toBuilder() {
    return new Builder()
        .hitThickness(hitThickness)
        .lineThickness(lineThickness)
        .followRatio(followRatio)
        .liveResize(liveResize)
        .minSize(minSize)
        .maxSize(maxSize)
        .initialSize(initialSize)
        .doubleClickReset(doubleClickReset)
        .escCancel(escCancel)
        .blockAdjacentScroll(blockAdjacentScroll)
        .keyboardStep(keyboardStep)
        .keyboardFastStep(keyboardFastStep)
        .snapStep(snapStep)
        .resetAnimationMillis(resetAnimationMillis);
  }

  @Override
  public String toString() {
    return "SplitterOptions{hit=" + hitThickness + ", line=" + lineThickness
        + ", followRatio=" + followRatio + ", liveResize=" + liveResize
        + ", min=" + minSize + ", max=" + maxSize + ", initial=" + initialSize
        + ", doubleClickReset=" + doubleClickReset + ", escCancel=" + escCancel
        + ", blockAdjacentScroll=" + blockAdjacentScroll
        + ", keyboardStep=" + keyboardStep + ", keyboardFastStep=" + keyboardFastStep
        + ", snapStep=" + snapStep + ", resetAnimationMillis=" + resetAnimationMillis + '}';
  }

  /**
   * 参数构造器：每个 setter 都只做赋值，校验集中在 {@link #build()}。
   */
  public static final class Builder {

    /** 命中带宽。 */
    private double hitThickness = DEFAULT_HIT_THICKNESS;

    /** 视觉线宽。 */
    private double lineThickness = DEFAULT_LINE_THICKNESS;

    /** 跟手比例。 */
    private double followRatio = DEFAULT_FOLLOW_RATIO;

    /** 是否实时改尺寸。 */
    private boolean liveResize = true;

    /** 最小尺寸。 */
    private double minSize = DEFAULT_MIN_SIZE;

    /** 最大尺寸。 */
    private double maxSize = Double.MAX_VALUE;

    /** 初始尺寸。 */
    private double initialSize = Double.NaN;

    /** 双击复位。 */
    private boolean doubleClickReset = true;

    /** Esc 取消。 */
    private boolean escCancel = true;

    /** 吃掉相邻滚动。 */
    private boolean blockAdjacentScroll = true;

    /** 键盘步长。 */
    private double keyboardStep = DEFAULT_KEYBOARD_STEP;

    /** 键盘加速步长。 */
    private double keyboardFastStep = DEFAULT_KEYBOARD_FAST_STEP;

    /** 吸附步长。 */
    private double snapStep;

    /** 复位动画时长。 */
    private int resetAnimationMillis = DEFAULT_RESET_MILLIS;

    /**
     * 构造（只由 {@link SplitterOptions#builder()} 调用）。
     */
    private Builder() {
    }

    /**
     * 设置命中带宽。
     *
     * @param value 像素（&gt; 0）
     * @return this
     */
    public Builder hitThickness(double value) {
      this.hitThickness = value;
      return this;
    }

    /**
     * 设置视觉线宽。
     *
     * @param value 像素（&gt;= 0 且 &lt;= 命中带宽）
     * @return this
     */
    public Builder lineThickness(double value) {
      this.lineThickness = value;
      return this;
    }

    /**
     * 设置跟手比例。
     *
     * @param value 比例（&gt; 0）
     * @return this
     */
    public Builder followRatio(double value) {
      this.followRatio = value;
      return this;
    }

    /**
     * 设置拖动中是否实时改尺寸。
     *
     * @param value true 表示实时
     * @return this
     */
    public Builder liveResize(boolean value) {
      this.liveResize = value;
      return this;
    }

    /**
     * 设置最小尺寸。
     *
     * @param value 像素（&gt;= 0）
     * @return this
     */
    public Builder minSize(double value) {
      this.minSize = value;
      return this;
    }

    /**
     * 设置最大尺寸。
     *
     * @param value 像素（&gt;= 最小尺寸）
     * @return this
     */
    public Builder maxSize(double value) {
      this.maxSize = value;
      return this;
    }

    /**
     * 设置初始尺寸。
     *
     * @param value 像素（&gt;= 0）；{@link Double#NaN} 表示取面板当时的尺寸
     * @return this
     */
    public Builder initialSize(double value) {
      this.initialSize = value;
      return this;
    }

    /**
     * 设置双击是否复位。
     *
     * @param value true 表示启用
     * @return this
     */
    public Builder doubleClickReset(boolean value) {
      this.doubleClickReset = value;
      return this;
    }

    /**
     * 设置拖动中按 Esc 是否取消。
     *
     * @param value true 表示启用
     * @return this
     */
    public Builder escCancel(boolean value) {
      this.escCancel = value;
      return this;
    }

    /**
     * 设置拖动中是否吃掉滚动事件。
     *
     * @param value true 表示吃掉
     * @return this
     */
    public Builder blockAdjacentScroll(boolean value) {
      this.blockAdjacentScroll = value;
      return this;
    }

    /**
     * 设置键盘步长。
     *
     * @param value 像素（&gt; 0）
     * @return this
     */
    public Builder keyboardStep(double value) {
      this.keyboardStep = value;
      return this;
    }

    /**
     * 设置键盘加速步长。
     *
     * @param value 像素（&gt; 0）
     * @return this
     */
    public Builder keyboardFastStep(double value) {
      this.keyboardFastStep = value;
      return this;
    }

    /**
     * 设置吸附步长。
     *
     * @param value 像素（&gt;= 0；0 表示不吸附）
     * @return this
     */
    public Builder snapStep(double value) {
      this.snapStep = value;
      return this;
    }

    /**
     * 设置双击复位动画时长。
     *
     * @param value 毫秒（&gt;= 0）
     * @return this
     */
    public Builder resetAnimationMillis(int value) {
      this.resetAnimationMillis = value;
      return this;
    }

    /**
     * 校验并产出不可变参数。
     *
     * @return 参数
     * @throws IllegalArgumentException 参数越界
     */
    public SplitterOptions build() {
      if (!(hitThickness > 0) || Double.isInfinite(hitThickness)) {
        throw new IllegalArgumentException("hitThickness must be a positive finite number, actual " + hitThickness);
      }
      if (!(lineThickness >= 0) || lineThickness > hitThickness) {
        throw new IllegalArgumentException(
            "lineThickness must be within [0, hitThickness], actual " + lineThickness);
      }
      if (!(followRatio > 0) || Double.isInfinite(followRatio)) {
        throw new IllegalArgumentException("followRatio must be a positive finite number, actual " + followRatio);
      }
      if (!(minSize >= 0)) {
        throw new IllegalArgumentException("minSize must be >= 0, actual " + minSize);
      }
      if (maxSize < minSize) {
        throw new IllegalArgumentException(
            "maxSize(" + maxSize + ") must not be less than minSize(" + minSize + ")");
      }
      if (!Double.isNaN(initialSize) && !(initialSize >= 0)) {
        throw new IllegalArgumentException("initialSize must be NaN or >= 0, actual " + initialSize);
      }
      if (!(keyboardStep > 0) || !(keyboardFastStep > 0)) {
        throw new IllegalArgumentException(
            "keyboard step must be positive: step=" + keyboardStep + ", fast=" + keyboardFastStep);
      }
      if (!(snapStep >= 0)) {
        throw new IllegalArgumentException("snapStep must be >= 0, actual " + snapStep);
      }
      if (resetAnimationMillis < 0) {
        throw new IllegalArgumentException("resetAnimationMillis must be >= 0, actual " + resetAnimationMillis);
      }
      return new SplitterOptions(this);
    }
  }

  @Override
  public boolean equals(Object other) {
    if (this == other) {
      return true;
    }
    if (!(other instanceof SplitterOptions that)) {
      return false;
    }
    return Double.compare(hitThickness, that.hitThickness) == 0
        && Double.compare(lineThickness, that.lineThickness) == 0
        && Double.compare(followRatio, that.followRatio) == 0
        && liveResize == that.liveResize
        && Double.compare(minSize, that.minSize) == 0
        && Double.compare(maxSize, that.maxSize) == 0
        && Double.compare(initialSize, that.initialSize) == 0
        && doubleClickReset == that.doubleClickReset
        && escCancel == that.escCancel
        && blockAdjacentScroll == that.blockAdjacentScroll
        && Double.compare(keyboardStep, that.keyboardStep) == 0
        && Double.compare(keyboardFastStep, that.keyboardFastStep) == 0
        && Double.compare(snapStep, that.snapStep) == 0
        && resetAnimationMillis == that.resetAnimationMillis;
  }

  @Override
  public int hashCode() {
    return Objects.hash(hitThickness, lineThickness, followRatio, liveResize, minSize, maxSize,
        initialSize, doubleClickReset, escCancel, blockAdjacentScroll, keyboardStep,
        keyboardFastStep, snapStep, resetAnimationMillis);
  }
}
