package com.fablecode.ui.theme;

import java.util.List;
import java.util.Optional;

/**
 * 内置主题注册表（暗 / 亮两套）。
 *
 * <p>
 * 两套主题的差别<b>只有 CSS</b>：`theme-dark.css` / `theme-light.css` 各自覆盖同一批 token。
 * 这是迁移文档 §4.4 的验收要求（「新增一个内置主题必须只写 CSS、不改任何 Java 代码」）——
 * 想看范例，直接对照这两个文件，它们的键完全一致、只有值不同。
 * </p>
 */
public final class FxThemes {

  /** 内置暗色主题。 */
  public static final FxTheme DARK =
      FxTheme.of("dark", true, List.of(FxThemeResources.THEME_DARK));

  /** 内置亮色主题。 */
  public static final FxTheme LIGHT =
      FxTheme.of("light", false, List.of(FxThemeResources.THEME_LIGHT));

  /** 全部内置主题（顺序即文档与菜单里的顺序）。 */
  private static final List<FxTheme> BUILTINS = List.of(DARK, LIGHT);

  /**
   * 工具类不允许实例化。
   */
  private FxThemes() {
  }

  /**
   * 取内置暗色主题。
   *
   * @return 主题
   */
  public static FxTheme dark() {
    return DARK;
  }

  /**
   * 取内置亮色主题。
   *
   * @return 主题
   */
  public static FxTheme light() {
    return LIGHT;
  }

  /**
   * 按明暗档取内置主题。
   *
   * @param mode 明暗档
   * @return 主题
   */
  public static FxTheme of(ThemeMode mode) {
    return mode == ThemeMode.DARK ? DARK : LIGHT;
  }

  /**
   * 按 id 取内置主题。
   *
   * @param id 主题 id（大小写不敏感）
   * @return 主题；没有则空
   */
  public static Optional<FxTheme> byId(String id) {
    if (id == null) {
      return Optional.empty();
    }
    return BUILTINS.stream().filter(theme -> theme.id().equalsIgnoreCase(id)).findFirst();
  }

  /**
   * 全部内置主题。
   *
   * @return 不可变列表
   */
  public static List<FxTheme> builtins() {
    return BUILTINS;
  }
}
