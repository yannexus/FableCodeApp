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
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javafx.scene.text.Font;
import javafx.scene.text.Text;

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

  /** 缓存的等宽可选字体（控制台下拉用）。 */
  private static volatile List<Family> monospaceCached;

  /** 各字体族是否自带常用中文字形的检测缓存。 */
  private static final Map<String, Boolean> CJK_SUPPORT = new ConcurrentHashMap<>();

  /** 会话中文字形缺失时统一回退的字体族。 */
  public static final String CJK_FALLBACK_FAMILY = "Microsoft YaHei";

  /** 判定等宽用的采样字符串：宽度必须与 M 一致，否则在固定格宽终端里会忽宽忽窄。 */
  private static final List<String> MONOSPACE_SAMPLES = List.of(
      "MMMMMMMMMM", "iiiiiiiiii", "WWWWWWWWWW", "0000000000",
      "..........", "||||||||||", "aaaaaaaaaa");

  /** 图标 / 符号字体虽然等宽，但 ASCII 码位是图标而不是字母，不能作为控制台字体。 */
  private static final List<String> ICON_FONT_MARKERS = List.of(
      "symbol", "icon", "asset", "wingding", "webding", "marlett", "mt extra",
      "dingbat", "emoji", "fluent", "mdl2", "extb", "extg", "hkscs", "ffont");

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
    monospaceCached = null;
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
   * 适合控制台 / 终端的等宽字体列表，内置字体排在系统字体前面。
   *
   * <p>终端画布按固定格宽铺字，比例字体（如 Microsoft YaHei、Arial、Segoe UI 等）的
   * 拉丁字母宽度不一致，会被渲染成字距夸张、格线错位的效果，因此设置页只能从等宽族里选。
   * 判定用 JavaFX 实际文本 advance 比较 M / i / W / 数字 / 标点，避免仅靠字体名字猜测。</p>
   *
   * @return 不可变列表
   */
  public static List<Family> monospaceFamilies() {
    loadBundled();
    List<Family> value = monospaceCached;
    if (value != null) {
      return value;
    }
    List<Family> mono = new ArrayList<>();
    for (Family family : families()) {
      if (isMonospace(family.name())) {
        mono.add(family);
      }
    }
    monospaceCached = List.copyOf(mono);
    return monospaceCached;
  }

  /**
   * 指定字体族是否是等宽字体。
   *
   * <p>只接受 JavaFX 当前可解析的族；测量宽度在 16px 字号下比较，比例字体的窄字符
   * （i / .）与宽字符（M / W）差距远大于容差。</p>
   *
   * @param family 族名
   * @return true 表示可作为终端等宽字体
   */
  public static boolean isMonospace(String family) {
    if (family == null || family.isBlank()) {
      return false;
    }
    String lower = family.toLowerCase(Locale.ROOT);
    for (String marker : ICON_FONT_MARKERS) {
      if (lower.contains(marker)) {
        return false;
      }
    }
    try {
      Font font = Font.font(family, 16);
      if (font == null || !font.getFamily().equalsIgnoreCase(family)) {
        return false;
      }
      Text probe = new Text();
      probe.setFont(font);
      double baseWidth = -1;
      for (String sample : MONOSPACE_SAMPLES) {
        probe.setText(sample);
        double width = probe.getLayoutBounds().getWidth();
        if (width <= 0.5) {
          return false;
        }
        if (baseWidth < 0) {
          baseWidth = width;
        } else if (Math.abs(width - baseWidth) > Math.max(0.75, baseWidth * 0.02)) {
          return false;
        }
      }
      return true;
    } catch (RuntimeException measurementFailed) {
      return false;
    }
  }

  /**
   * 校验控制台字体设置：只接受等宽族，比例字体 / 不存在时返回空串（回到默认等宽栈）。
   *
   * @param family 配置里的族名
   * @return 规范化后的等宽族名，或空串
   */
  public static String resolveMonospaceFamily(String family) {
    if (family == null || family.isBlank()) {
      return "";
    }
    for (Family candidate : monospaceFamilies()) {
      if (candidate.name().equalsIgnoreCase(family.trim())) {
        return candidate.name();
      }
    }
    return "";
  }

  /**
   * 字体族是否自带常用中文字形。
   *
   * <p>JavaFX 的字体回退链在 Windows 上会先落到 SimSun；会话只保留一套正文字体后，
   * 若用户选到不含 CJK 的字体（如 JetBrains Mono / Segoe UI），样式层需要把正文整体
   * 回退到 {@link #CJK_FALLBACK_FAMILY}，避免中文变回宋体。内置字体 JBM 本身不含 CJK，
   * 直接返回 false；系统字体用 AWT 的字形覆盖检测判断，结果按族名缓存。</p>
   *
   * @param family 字体族
   * @return true 表示该字体可显示常用中文
   */
  public static boolean supportsCjk(String family) {
    if (family == null || family.isBlank()) {
      return false;
    }
    String trimmed = family.trim();
    if (BUNDLED_FAMILY.equalsIgnoreCase(trimmed)) {
      return false;
    }
    return CJK_SUPPORT.computeIfAbsent(trimmed.toLowerCase(Locale.ROOT), key -> {
      try {
        java.awt.Font font = new java.awt.Font(trimmed, java.awt.Font.PLAIN, 12);
        return font.canDisplay('中') && font.canDisplay('文');
      } catch (RuntimeException failed) {
        return false;
      }
    });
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
