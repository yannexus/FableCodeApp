package com.fablecode.fx.theme;

/**
 * 明暗档枚举（沿用旧 Swing 实现的类名与语义）。
 *
 * <p>
 * 它只是「深浅」这一个维度的开关，真正的差异在 CSS 里；需要主题对象时用
 * {@link #theme()} 或 {@link FxThemes#of(ThemeMode)}。
 * </p>
 */
public enum ThemeMode {

  /** 深色档。 */
  DARK(true),

  /** 浅色档。 */
  LIGHT(false);

  /** 是否深色。 */
  private final boolean dark;

  /**
   * 构造。
   *
   * @param dark 是否深色
   */
  ThemeMode(boolean dark) {
    this.dark = dark;
  }

  /**
   * 是否深色档。
   *
   * @return true 表示深色
   */
  public boolean isDark() {
    return dark;
  }

  /**
   * 对应的内置主题。
   *
   * @return 主题
   */
  public FxTheme theme() {
    return FxThemes.of(this);
  }

  /**
   * 由布尔值取档位。
   *
   * @param dark true 表示深色
   * @return 档位
   */
  public static ThemeMode of(boolean dark) {
    return dark ? DARK : LIGHT;
  }
}
