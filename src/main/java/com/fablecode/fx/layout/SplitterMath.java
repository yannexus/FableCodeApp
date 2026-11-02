package com.fablecode.fx.layout;

/**
 * {@link FSplitter} 的纯数学部分（不碰节点，方便单测）。
 *
 * <p>
 * 拖拽结果只由「按下时尺寸 + 鼠标位移 + 跟手比例 + 吸附步长 + 上下限」决定，与布局、事件顺序无关；
 * 把这四个式子单独放一处，是为了能直接断言「拖 200px 就变 200px」这类手感约定，
 * 而不是靠人眼拖一遍。
 * </p>
 */
final class SplitterMath {

  /**
   * 工具类，不实例化。
   */
  private SplitterMath() {
  }

  /**
   * 夹到 {@code [min, max]}。
   *
   * @param value 原始值
   * @param min   下限
   * @param max   上限
   * @return 夹取后的值
   */
  static double clamp(double value, double min, double max) {
    if (value < min) {
      return min;
    }
    if (value > max) {
      return max;
    }
    return value;
  }

  /**
   * 按步长吸附（0 表示不吸附）。
   *
   * @param value 原始值
   * @param step  步长
   * @return 吸附后的值
   */
  static double snap(double value, double step) {
    if (step <= 0) {
      return value;
    }
    return Math.round(value / step) * step;
  }

  /**
   * 算拖拽后的目标尺寸。
   *
   * @param startSize  按下时的尺寸
   * @param delta      鼠标位移（已按面板所在侧折算方向）
   * @param followRatio 跟手比例
   * @param min        下限
   * @param max        上限
   * @param snapStep   吸附步长（0 表示不吸附）
   * @return 目标尺寸
   */
  static double target(double startSize, double delta, double followRatio,
      double min, double max, double snapStep) {
    double raw = startSize + delta * followRatio;
    return clamp(snap(raw, snapStep), min, max);
  }
}
