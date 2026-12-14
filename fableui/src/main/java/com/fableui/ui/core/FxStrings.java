package com.fableui.ui.core;

import java.text.MessageFormat;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 框架文本入口：组件默认文案的唯一依赖，可被宿主替换。
 *
 * <p>
 * 组件不应该知道应用的国际化实现。这里用一个可替换的函数式接口把「取文案」反转出去：
 * </p>
 *
 * <ul>
 *   <li>宿主启动时调用 {@link #set(Provider)}，把应用自己的 i18n 接进来（例如 {@code FxStrings.set(I18n::get)}）；</li>
 *   <li>没有注入时使用内置英文默认值，组件单独运行也不会出现空文案；</li>
 *   <li>{@link #reset()} 恢复默认，便于测试隔离。</li>
 * </ul>
 *
 * <p>
 * key 的取值与常见 i18n 资源键一致（见 {@link Keys}），宿主可以原样转交自己的资源包；
 * 未识别的 key 原样返回，不抛异常。
 * </p>
 */
public final class FxStrings {

  /** 内置英文默认值：只覆盖框架组件自己会用到的键。 */
  private static final Map<String, String> DEFAULTS = Map.ofEntries(
      Map.entry(Keys.COPY, "Copy"),
      Map.entry(Keys.COPIED, "Copied"),
      Map.entry(Keys.PASTE, "Paste"),
      Map.entry(Keys.UNDO, "Undo"),
      Map.entry(Keys.SELECT_ALL, "Select all"),
      Map.entry(Keys.DELETE, "Delete"),
      Map.entry(Keys.NO_FILES, "No files"),
      Map.entry(Keys.NO_OPTIONS, "No options"),
      Map.entry(Keys.NO_DATA, "No data"),
      Map.entry(Keys.RESIZE_COLUMN, "Resize column"),
      Map.entry(Keys.CLOSE, "Close"),
      Map.entry(Keys.SCROLL_TABS_LEFT, "Scroll tabs left"),
      Map.entry(Keys.SCROLL_TABS_RIGHT, "Scroll tabs right"),
      Map.entry(Keys.OK, "OK"),
      Map.entry(Keys.CANCEL, "Cancel"));

  /** 默认提供者：查内置表，带参数时按 {@link MessageFormat} 格式化。 */
  private static final Provider DEFAULT = (key, args) -> {
    String pattern = DEFAULTS.getOrDefault(key, key);
    return args == null || args.length == 0 ? pattern : MessageFormat.format(pattern, args);
  };

  /** 当前提供者（可运行时替换）。 */
  private static final AtomicReference<Provider> PROVIDER = new AtomicReference<>(DEFAULT);

  /** 工具类不允许实例化。 */
  private FxStrings() {
  }

  /**
   * 取文案。
   *
   * @param key  message key，推荐使用 {@link Keys} 中的常量
   * @param args 格式化参数，可为空
   * @return 文案；提供者缺失该 key 时由提供者决定（默认原样返回 key）
   */
  public static String get(String key, Object... args) {
    return PROVIDER.get().lookup(key, args);
  }

  /**
   * 替换文案提供者。
   *
   * @param provider 提供者；{@code null} 表示恢复内置默认
   */
  public static void set(Provider provider) {
    PROVIDER.set(provider == null ? DEFAULT : provider);
  }

  /**
   * 恢复内置默认文案（测试隔离用）。
   */
  public static void reset() {
    PROVIDER.set(DEFAULT);
  }

  /**
   * 文案提供者。
   *
   * <p>
   * 用函数式接口而不是静态工具类，是为了让组件只依赖抽象；应用侧一个方法引用即可接入，
   * 例如 {@code FxStrings.set(I18n::get)}。
   * </p>
   */
  @FunctionalInterface
  public interface Provider {

    /**
     * 取文案。
     *
     * @param key  message key
     * @param args 格式化参数
     * @return 文案
     */
    String lookup(String key, Object... args);
  }

  /**
   * 框架内置 key。
   *
   * <p>
   * 值与常见资源包命名保持一致，宿主可以直接把这些 key 放进自己的资源文件；
   * 新增内置文案时，同时补 {@code DEFAULTS} 里的英文默认值。
   * </p>
   */
  public static final class Keys {

    /** 复制。 */
    public static final String COPY = "action.copy";
    /** 已复制。 */
    public static final String COPIED = "action.copied";
    /** 粘贴。 */
    public static final String PASTE = "action.paste";
    /** 撤销。 */
    public static final String UNDO = "action.undo";
    /** 全选。 */
    public static final String SELECT_ALL = "action.select_all";
    /** 删除。 */
    public static final String DELETE = "action.delete";
    /** 空文件树。 */
    public static final String NO_FILES = "ui.common.no_files";
    /** 空选项。 */
    public static final String NO_OPTIONS = "ui.common.no_options";
    /** 空表格。 */
    public static final String NO_DATA = "ui.common.no_data";
    /** 拖拽列宽的无障碍名称。 */
    public static final String RESIZE_COLUMN = "ui.common.resize_column";
    /** 关闭页签。 */
    public static final String CLOSE = "ui.tab.close";
    /** 页签溢出：向左翻页。 */
    public static final String SCROLL_TABS_LEFT = "ui.tab.scroll_left";
    /** 页签溢出：向右翻页。 */
    public static final String SCROLL_TABS_RIGHT = "ui.tab.scroll_right";
    /** 确认。 */
    public static final String OK = "ui.common.ok";
    /** 取消。 */
    public static final String CANCEL = "ui.common.cancel";

    /** 工具类不允许实例化。 */
    private Keys() {
    }
  }
}
