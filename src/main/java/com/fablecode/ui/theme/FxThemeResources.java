package com.fablecode.ui.theme;

/**
 * 主题资源路径常量（框架内置 CSS）。
 *
 * <p>
 * 四个文件分工（迁移文档决策 3 / §5）：
 * </p>
 *
 * <ul>
 *   <li>{@link #TOKENS} —— 所有主题共用的 token 定义（looked-up color 与度量）。</li>
 *   <li>{@link #TYPOGRAPHY} —— 字体族与字号阶梯；全项目唯一写 {@code -fx-font-family} 的地方。</li>
 *   <li>{@link #BASE} —— 结构性样式（节点怎么摆、哪里画背景），只引用 token，不写死颜色。</li>
 *   <li>{@link #THEME_DARK} / {@link #THEME_LIGHT} —— 只覆盖 token 的明暗两套。</li>
 * </ul>
 *
 * <p>
 * 资源路径以 {@code /} 开头（相对模块根），由 {@code Class#getResource} 解析。
 * </p>
 */
public final class FxThemeResources {

  /** 共用 token 定义（几何无关的颜色与度量）。 */
  public static final String TOKENS = "/com/fablecode/ui/theme/tokens.css";

  /** 排版层（字体族 + 字号阶梯）。 */
  public static final String TYPOGRAPHY = "/com/fablecode/ui/theme/typography.css";

  /** 结构性样式（标题栏、窗口根等）。 */
  public static final String BASE = "/com/fablecode/ui/theme/base.css";

  /** 暗色主题（只覆盖 token）。 */
  public static final String THEME_DARK = "/com/fablecode/ui/theme/theme-dark.css";

  /** 亮色主题（只覆盖 token）。 */
  public static final String THEME_LIGHT = "/com/fablecode/ui/theme/theme-light.css";

  /**
   * 工具类不允许实例化。
   */
  private FxThemeResources() {
  }
}
