package com.fablecode.ui.font;

import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import javafx.scene.text.Font;

/**
 * 会话字体目录：启动时注册内置字体，并把内置 / 系统字体合成一份可选列表。
 *
 * <p>只使用 JavaFX 自己的字体枚举，避免列出 AWT 能识别但 JavaFX 渲染不了的字体。
 * 列表在首次请求时缓存，设置页反复打开不会重复扫描系统字体。</p>
 */
public final class FontCatalog {

  /** 内置字体资源根。 */
  private static final String BUNDLED_ROOT = "/fonts/jetbrains-mono/";

  /** 随应用分发的 JetBrains Mono 字面文件。 */
  private static final List<String> BUNDLED_FILES = List.of(
      "JetBrainsMono-Regular.ttf",
      "JetBrainsMono-Italic.ttf",
      "JetBrainsMono-Medium.ttf",
      "JetBrainsMono-Medium-Italic.ttf",
      "JetBrainsMono-Bold.ttf",
      "JetBrainsMono-Bold-Italic.ttf",
      "JetBrainsMono-ExtraBold.ttf",
      "JetBrainsMono-ExtraBold-Italic.ttf");

  /** 内置字体族名（JetBrains Mono 所有字面共用）。 */
  public static final String BUNDLED_FAMILY = "JetBrains Mono";

  /** 已注册的内置族。 */
  private static final Set<String> loadedBundled = new LinkedHashSet<>();

  /** 缓存的可选字体。 */
  private static volatile List<Family> cached;

  /** 内置字体是否已经尝试注册。 */
  private static boolean loaded;

  /** 工具类禁止实例化。 */
  private FontCatalog() {
  }

  /**
   * 注册随应用分发的字体；重复调用只执行一次。
   *
   * <p>某个字面损坏或重复安装只记 WARN，不让字体问题阻断启动。</p>
   */
  public static synchronized void loadBundled() {
    if (loaded) {
      return;
    }
    loaded = true;
    for (String file : BUNDLED_FILES) {
      try (InputStream stream = FontCatalog.class.getResourceAsStream(BUNDLED_ROOT + file)) {
        if (stream == null) {
          AppLog.warn(LogChannel.APP, "bundled_font_missing file={0}", file);
          continue;
        }
        Font font = Font.loadFont(stream, 12);
        if (font == null) {
          AppLog.warn(LogChannel.APP, "bundled_font_load_failed file={0}", file);
          continue;
        }
        loadedBundled.add(font.getFamily());
      } catch (IOException | RuntimeException error) {
        AppLog.warn(LogChannel.APP, "bundled_font_load_error file={0} error={1}",
            file, error.getClass().getSimpleName());
      }
    }
    cached = null;
  }

  /**
   * 内置字体是否可用。
   *
   * @return true 表示至少成功注册了一个内置字面
   */
  public static synchronized boolean hasBundled() {
    loadBundled();
    return !loadedBundled.isEmpty();
  }

  /**
   * 全部可选字体，内置字体排在系统字体前面。
   *
   * @return 不可变列表
   */
  public static List<Family> families() {
    loadBundled();
    List<Family> value = cached;
    if (value != null) {
      return value;
    }
    Set<String> bundled = new LinkedHashSet<>(loadedBundled);
    // 系统里已经装了 JetBrains Mono 时 Font.loadFont 可能返回 null，但族仍然可用。
    if (bundled.isEmpty() && hasFamily(BUNDLED_FAMILY)) {
      bundled.add(BUNDLED_FAMILY);
    }
    List<Family> builtIn = new ArrayList<>();
    List<Family> system = new ArrayList<>();
    for (String family : Font.getFamilies()) {
      if (family == null || family.isBlank()) {
        continue;
      }
      if (bundled.contains(family)) {
        builtIn.add(new Family(family, true));
      } else {
        system.add(new Family(family, false));
      }
    }
    builtIn.sort(Comparator.comparing(Family::name, String.CASE_INSENSITIVE_ORDER));
    system.sort(Comparator.comparing(Family::name, String.CASE_INSENSITIVE_ORDER));
    List<Family> all = new ArrayList<>(builtIn.size() + system.size());
    all.addAll(builtIn);
    all.addAll(system);
    cached = List.copyOf(all);
    return cached;
  }

  /**
   * 字体族是否当前可用。
   *
   * @param family 族名
   * @return true 表示 JavaFX 能解析
   */
  public static boolean hasFamily(String family) {
    if (family == null || family.isBlank()) {
      return false;
    }
    for (String candidate : Font.getFamilies()) {
      if (candidate.equalsIgnoreCase(family)) {
        return true;
      }
    }
    return false;
  }

  /**
   * 与保存值最接近的可用族；找不到时返回空串（表示系统默认栈）。
   *
   * @param family 保存的族名
   * @return 可用族名或空串
   */
  public static String resolveFamily(String family) {
    if (family == null || family.isBlank()) {
      return "";
    }
    for (String candidate : Font.getFamilies()) {
      if (candidate.equalsIgnoreCase(family)) {
        return candidate;
      }
    }
    AppLog.warn(LogChannel.APP, "font_family_missing family={0}", family);
    return "";
  }

  /**
   * 可选字体项。
   *
   * @param name    字体族
   * @param bundled 是否随应用分发
   */
  public record Family(String name, boolean bundled) {

    /**
     * 下拉列表展示文案。
     *
     * @return 名称 + 来源
     */
    public String label() {
      return name + "  ·  " + (bundled ? "Bundled" : "System");
    }

    @Override
    public String toString() {
      return label();
    }
  }

  /**
   * 大小写不敏感搜索，供设置页筛选。
   *
   * @param families 全量列表
   * @param query    搜索词
   * @return 过滤后的列表
   */
  public static List<Family> filter(List<Family> families, String query) {
    String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
    if (needle.isEmpty()) {
      return families;
    }
    List<Family> out = new ArrayList<>();
    for (Family family : families) {
      if (family.name().toLowerCase(Locale.ROOT).contains(needle)) {
        out.add(family);
      }
    }
    return out;
  }
}
