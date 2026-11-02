package com.fablecode.fx.config;

/**
 * 窗口与标题栏的几何常量（逻辑像素，与 DPI 无关）。
 *
 * <p>
 * 数值全部沿用旧 Swing 实现的 {@code WindowConstants}（0.1.2 的实测视觉），不做重新设计——
 * 迁移文档 §4.3 要求「视觉与现有 {@code FTitleBar} 逐像素一致」，所以这里只搬不改。
 * </p>
 *
 * <p>
 * <b>为什么几何量仍在 Java 而不是 CSS</b>：迁移文档 §5 定的分工是「随主题 / 品牌变的进 CSS，
 * 随布局 / DPI / 平台变、且互相有推导关系的留在 Java」。标题栏高度与按钮宽高是布局基准
 * （{@code BUTTON_HEIGHT = TITLE_HEIGHT} 这种推导关系写进 CSS 会丢），所以留在常量类；
 * 颜色一律在 CSS 的 looked-up color 里。
 * </p>
 */
public final class WindowConstants {

  /**
   * 工具类不允许实例化。
   */
  private WindowConstants() {
  }

  // ===================== 标题栏 =====================

  /** 标题栏高度（逻辑像素）；系统按钮高度与它相等。 */
  public static final int TITLE_HEIGHT = 38;

  /** 系统按钮宽度（最小化 / 最大化 / 关闭）。 */
  public static final int BUTTON_WIDTH = 44;

  /** 系统按钮高度：与标题栏等高，保证整条可点。 */
  public static final int BUTTON_HEIGHT = TITLE_HEIGHT;

  /** 标题图标宽度。 */
  public static final int TITLE_ICON_WIDTH = 16;

  /** 标题图标高度。 */
  public static final int TITLE_ICON_HEIGHT = 16;

  /** 标题图标与标题文字的间距。 */
  public static final int TITLE_ICON_TEXT_GAP = 8;

  /** 标题栏左内边距（左侧插槽起点）。 */
  public static final int TITLE_LEADING_GAP = 12;

  /** 插槽之间的最小间距（左槽右缘 ↔ 中槽、中槽 ↔ 右槽）。 */
  public static final int TITLE_SLOT_GAP = 8;

  /** 系统按钮图标边长（最小化 / 最大化 / 关闭的图形本体）。 */
  public static final int SYSTEM_BUTTON_ICON_WIDTH = 18;

  /** 系统按钮图标高度。 */
  public static final int SYSTEM_BUTTON_ICON_HEIGHT = 18;

  /** 标题栏插槽内业务控件之间的水平间距。 */
  public static final int TITLE_ACCESSORY_HORIZONTAL_GAP = 6;

  /** 标题栏插槽内业务控件之间的垂直间距。 */
  public static final int TITLE_ACCESSORY_VERTICAL_GAP = 2;

  // ===================== 窗口 =====================

  /** 窗口最小宽度（逻辑像素），与原生 {@code WM_GETMINMAXINFO} 的跟踪下限保持一致。 */
  public static final int WINDOW_MIN_WIDTH = 320;

  /** 窗口最小高度（逻辑像素）。 */
  public static final int WINDOW_MIN_HEIGHT = 200;
}
