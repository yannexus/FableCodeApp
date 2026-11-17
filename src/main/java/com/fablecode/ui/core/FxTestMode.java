package com.fablecode.ui.core;

/**
 * 框架测试模式开关：离屏渲染 / 无窗口运行时需要跳过真实弹窗与焦点抢占。
 *
 * <p>
 * 框架不认识应用自己的启动参数。宿主在解析完命令行后调用 {@link #setOffscreen(boolean)}，
 * 组件（例如 {@code FxDialog}）只问这个开关；也可以用系统属性
 * {@code -Dfableui.test.offscreen=true} 直接打开，便于独立测试。
 * </p>
 */
public final class FxTestMode {

  /** 通用系统属性：{@code -Dfableui.test.offscreen=true}。 */
  public static final String OFFSCREEN_PROPERTY = "fableui.test.offscreen";

  /** 宿主显式设置的离屏开关。 */
  private static volatile boolean offscreen;

  /** 工具类不允许实例化。 */
  private FxTestMode() {
  }

  /**
   * 是否处于离屏（无窗口）测试模式。
   *
   * @return true 表示只排版、不 show 真实窗口
   */
  public static boolean isOffscreen() {
    return offscreen || Boolean.getBoolean(OFFSCREEN_PROPERTY);
  }

  /**
   * 设置离屏模式（宿主启动时调用）。
   *
   * @param value true 表示离屏
   */
  public static void setOffscreen(boolean value) {
    offscreen = value;
  }

  /**
   * 恢复默认（测试隔离用）。
   */
  public static void reset() {
    offscreen = false;
  }
}
