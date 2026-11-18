package com.fablecode.ui;

/**
 * 测试用样式表解析：框架主题 CSS 在 fableui 模块（{@code /com/fableui/ui/}），
 * 应用侧组件与页面 CSS 在本模块（{@code /com/fablecode/ui/}）。
 *
 * <p>2026-11-18 包名中性化后两者不再同根，测试里别再手拼 {@code /com/fablecode/ui/ + path}。</p>
 */
public final class TestStylesheets {

  /** 框架资源根。 */
  private static final String FRAMEWORK_ROOT = "/com/fableui/ui/";

  /** 应用资源根。 */
  private static final String APP_ROOT = "/com/fablecode/ui/";

  /** 工具类不允许实例化。 */
  private TestStylesheets() {
  }

  /**
   * 解析样式表的 classpath URL。
   *
   * @param path 逻辑路径，例如 {@code theme/base.css} / {@code components/components.css}
   * @return 可直接交给 {@code Scene#getStylesheets()} 的 URL
   */
  public static String url(String path) {
    String base = path.startsWith("theme/") ? FRAMEWORK_ROOT : APP_ROOT;
    var resource = TestStylesheets.class.getResource(base + path);
    if (resource == null) {
      throw new IllegalStateException("stylesheet not found: " + base + path);
    }
    return resource.toExternalForm();
  }
}
