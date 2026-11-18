package com.fableui.ui.layout;

/**
 * 布局计算的公共数学：夹取、按权重分配、交叉轴偏移。
 *
 * <p>
 * 只服务于 {@code layout} 包内的弹性容器；不对外暴露，避免把内部算法变成公共 API。
 * </p>
 */
final class FlexMath {

  /** 工具类不允许实例化。 */
  private FlexMath() {
  }

  /**
   * 把尺寸夹到 min / max 之间；max 小于 min 时以 min 为准。
   *
   * @param value 原值
   * @param min   最小尺寸
   * @param max   最大尺寸
   * @return 夹取后的尺寸
   */
  static double clamp(double value, double min, double max) {
    if (max < min) {
      max = min;
    }
    return Math.max(min, Math.min(max, value));
  }

  /**
   * 按权重分配多余空间或不足空间。
   *
   * @param sizes   当前尺寸（原地修改）
   * @param mins    最小尺寸
   * @param maxes   最大尺寸
   * @param weights 权重
   * @param amount  待分配量
   * @param grow    {@code true} 加空间，{@code false} 减空间
   */
  static void distribute(double[] sizes, double[] mins, double[] maxes,
                         double[] weights, double amount, boolean grow) {
    double remaining = amount;
    boolean[] finished = new boolean[sizes.length];
    for (int pass = 0; pass <= sizes.length && remaining > 0.0001; pass++) {
      double totalWeight = 0;
      for (int i = 0; i < sizes.length; i++) {
        if (!finished[i] && weights[i] > 0) {
          totalWeight += weights[i];
        }
      }
      if (totalWeight <= 0) {
        return;
      }
      double consumed = 0;
      for (int i = 0; i < sizes.length; i++) {
        if (finished[i] || weights[i] <= 0) {
          continue;
        }
        double share = remaining * weights[i] / totalWeight;
        double capacity = grow ? maxes[i] - sizes[i] : sizes[i] - mins[i];
        double delta = Math.min(share, Math.max(0, capacity));
        sizes[i] += grow ? delta : -delta;
        consumed += delta;
        if (delta < share - 0.0001) {
          finished[i] = true;
        }
      }
      if (consumed <= 0.0001) {
        return;
      }
      remaining -= consumed;
    }
  }

  /**
   * 先按 pref 起始，再按 grow / shrink 权重分配，返回最终尺寸。
   *
   * @param prefs     首选尺寸
   * @param mins      最小尺寸
   * @param maxes     最大尺寸
   * @param grows     grow 权重
   * @param shrinks   shrink 权重
   * @param available 可用空间；{@code -1} 表示不做分配
   * @return 最终尺寸
   */
  static double[] allocate(double[] prefs, double[] mins, double[] maxes,
                           double[] grows, double[] shrinks, double available) {
    double[] sizes = new double[prefs.length];
    double total = 0;
    for (int i = 0; i < prefs.length; i++) {
      sizes[i] = clamp(prefs[i], mins[i], maxes[i]);
      total += sizes[i];
    }
    if (available < 0) {
      return sizes;
    }
    if (total < available) {
      distribute(sizes, mins, maxes, grows, available - total, true);
    } else if (total > available) {
      distribute(sizes, mins, maxes, shrinks, total - available, false);
    }
    return sizes;
  }

  /**
   * 交叉轴偏移；子节点大于可用空间时允许负偏移，与 HBox / VBox 的居中 / 靠尾行为一致。
   *
   * @param align     对齐方式
   * @param available 可用尺寸
   * @param size      子节点尺寸
   * @return 偏移
   */
  static double crossOffset(FFlex.Align align, double available, double size) {
    return switch (align) {
      case START, STRETCH -> 0;
      case CENTER -> (available - size) / 2;
      case END -> available - size;
    };
  }
}
