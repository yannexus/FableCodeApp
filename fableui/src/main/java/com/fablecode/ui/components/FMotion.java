package com.fablecode.ui.components;

/**
 * 动效明暗统一值：文字流光的高光 / 底带与呼吸的最暗透明度共用同一幅度。
 *
 * <p>两处动效都只改明暗、不改色相，原来各写一套（流光高光 100%、底带 40%，呼吸 55%），
 * 同屏出现「运行中」与「思考中」时一强一弱。现在统一为 ±30%：流光把文字色向白（深色底）
 * 或向黑（浅色底）偏移 {@link #SHIFT}，呼吸把整行透明度降到 {@link #MIN_OPACITY}，
 * 两者最暗点观感一致。</p>
 */
final class FMotion {

  /** 明暗幅度：流光高光 / 底带各偏移 30%，呼吸最暗 0.70。 */
  static final double SHIFT = 0.3;

  /** 呼吸最暗透明度；由 {@link #SHIFT} 推出，保证两种动效的最暗点一致。 */
  static final double MIN_OPACITY = 1 - SHIFT;

  /** 常量类不实例化。 */
  private FMotion() {
  }
}
