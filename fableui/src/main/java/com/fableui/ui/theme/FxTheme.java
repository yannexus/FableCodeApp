package com.fableui.ui.theme;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import javafx.scene.Scene;

/**
 * 主题描述：id、明暗档、要加载的 CSS 资源路径。
 *
 * <p>
 * 一个主题<b>只是若干张 CSS</b>——这是迁移文档决策 3 的直接结果：框架不再解析 CSS，
 * 所以「主题」这个概念在 Java 侧退化成一个「标记 + 资源清单」。
 * </p>
 *
 * <p>
 * 内置两套见 {@link FxThemes}；应用侧自定义主题走 {@link #custom(String, String, boolean)}，
 * 只需提供一张覆盖同一批 looked-up color 的 CSS，**不需要任何框架 API 调用**：
 * </p>
 *
 * <pre>{@code
 * FxTheme brand = FxTheme.custom("brand", "/com/myapp/brand.css", true);
 * brand.apply(scene);          // 或在窗口层：window.applyTheme(brand)
 * }</pre>
 */
public final class FxTheme {

  /** 主题 id（用于日志与查找）。 */
  private final String id;

  /** 是否深色档（决定 DWM 沉浸式暗色边框与 `-fx-fableui-scheme` 的期望值）。 */
  private final boolean dark;

  /** 该主题要加载的 CSS 资源路径（顺序即加载顺序，后面的覆盖前面的）。 */
  private final List<String> stylesheets;

  /**
   * 构造主题。
   *
   * @param id          主题 id
   * @param dark        是否深色
   * @param stylesheets CSS 资源路径列表
   */
  private FxTheme(String id, boolean dark, List<String> stylesheets) {
    this.id = id;
    this.dark = dark;
    this.stylesheets = List.copyOf(stylesheets);
  }

  /**
   * 构造一个主题。
   *
   * @param id          主题 id
   * @param dark        是否深色
   * @param stylesheets CSS 资源路径列表（以 {@code /} 开头表示模块内资源，否则按 URL 处理）
   * @return 主题
   */
  public static FxTheme of(String id, boolean dark, List<String> stylesheets) {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("theme id must not be blank");
    }
    Objects.requireNonNull(stylesheets, "stylesheets must not be null");
    return new FxTheme(id, dark, stylesheets);
  }

  /**
   * 构造应用侧自定义主题（一张 CSS 即可）。
   *
   * @param id          主题 id
   * @param stylesheet  CSS 资源路径或 URL
   * @param dark        是否深色
   * @return 主题
   */
  public static FxTheme custom(String id, String stylesheet, boolean dark) {
    if (stylesheet == null || stylesheet.isBlank()) {
      throw new IllegalArgumentException("custom theme must provide a stylesheet");
    }
    return new FxTheme(id, dark, List.of(stylesheet));
  }

  /**
   * 主题 id。
   *
   * @return id
   */
  public String id() {
    return id;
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
   * 要加载的 CSS 资源路径列表。
   *
   * @return 不可变列表
   */
  public List<String> stylesheets() {
    return stylesheets;
  }

  /**
   * 把本主题装到场景：框架样式（tokens → 排版 → 组件）+ 本主题的覆盖样式。
   *
   * <p>
   * 这是组件之外的唯一主题入口。页面级样式由应用在调用本方法之后自行追加，
   * 顺序仍然是「主题在前、页面在后」。
   * </p>
   *
   * @param scene 目标场景，不能为 {@code null}
   */
  public void apply(Scene scene) {
    install(scene, this);
  }

  /**
   * 把指定主题装到场景。
   *
   * @param scene 目标场景，不能为 {@code null}
   * @param theme 主题，不能为 {@code null}
   */
  public static void install(Scene scene, FxTheme theme) {
    Objects.requireNonNull(scene, "scene");
    Objects.requireNonNull(theme, "theme");
    List<String> all = new ArrayList<>(List.of(
        FxThemeResources.TOKENS, FxThemeResources.TYPOGRAPHY, FxThemeResources.BASE));
    all.addAll(theme.stylesheets);
    scene.getStylesheets().setAll(all);
  }

  /**
   * 判断是否同一个主题（id + 明暗 + 资源清单）。
   *
   * @param other 另一个对象
   * @return true 表示相同
   */
  @Override
  public boolean equals(Object other) {
    if (this == other) {
      return true;
    }
    if (!(other instanceof FxTheme theme)) {
      return false;
    }
    return dark == theme.dark && id.equals(theme.id) && stylesheets.equals(theme.stylesheets);
  }

  /**
   * 哈希值。
   *
   * @return 哈希
   */
  @Override
  public int hashCode() {
    return Objects.hash(id, dark, stylesheets);
  }

  /**
   * 调试输出。
   *
   * @return 形如 {@code FxTheme{id=dark, dark=true, sheets=[…]}}
   */
  @Override
  public String toString() {
    return "FxTheme{id=" + id + ", dark=" + dark + ", sheets=" + stylesheets + '}';
  }
}
