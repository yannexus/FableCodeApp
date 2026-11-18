package com.fablecode.ui.icon;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import javafx.scene.Group;
import javafx.scene.paint.Color;

/**
 * SVG 图标注册表（框架唯一的图标入口）。
 *
 * <p>
 * <b>框架不内置任何图标集</b> —— 版权留在使用方。使用方把 SVG（文本 / 流 / URL / 类路径资源）注册进来，
 * 再按 id 取节点。二方自绘图标与三方图标（Lucide / Font Awesome / Bootstrap Icons / Tabler …）走同一套 API。
 * </p>
 *
 * <p>
 * <b>JPMS 陷阱</b>：命名模块里 {@code ClassLoader#getResource} 看不到别的模块里的非 class 资源，
 * 所以类路径入口必须带「锚点类」—— {@link #registerResource(String, Class, String)} 会先试
 * {@code anchor.getResourceAsStream}，失败再试 {@code anchor.getModule().getResourceAsStream}。
 * 这不是冗余设计，是命名模块下的必需品。
 * </p>
 *
 * <p>
 * <b>缓存与实例</b>：注册时只解析成不可变模型（{@link SvgSpec}），取用时才建节点 —— 一个节点只能有一个父，
 * 所以 {@link #of} 每次返回新实例。模型可跨线程共享；建节点请在 JavaFX Application Thread 上做。
 * </p>
 *
 * <pre>{@code
 * FIconRegistry.registerResource("lucide-settings", MyIcons.class, "/icons/settings.svg");
 * Node icon = FIconRegistry.of("lucide-settings", 16);              // 跟随主题
 * Node red = FIconRegistry.of("lucide-settings", 16, Color.ORANGERED); // 单色覆盖
 * }</pre>
 */
public final class FIconRegistry {

  /** id → 不可变模型。 */
  private static final Map<String, SvgSpec> ICONS = new ConcurrentHashMap<>();

  /** 工具类。 */
  private FIconRegistry() {
  }

  /**
   * 注册 SVG 文本。
   *
   * @param id      图标 id（同一 id 重复注册会覆盖）
   * @param svgText SVG 文本
   * @throws UnsupportedSvgException 文本不合法或用了不支持的写法
   */
  public static void register(String id, String svgText) {
    requireId(id);
    ICONS.put(id, SvgParser.parse(svgText));
  }

  /**
   * 注册 SVG 流（UTF-8；读完即关闭）。
   *
   * @param id  图标 id
   * @param svg SVG 输入流
   * @throws UnsupportedSvgException 文本不合法或用了不支持的写法
   */
  public static void register(String id, InputStream svg) {
    if (svg == null) {
      throw new IllegalArgumentException("SVG input stream must not be null");
    }
    try (InputStream stream = svg) {
      register(id, readText(stream));
    } catch (IOException exception) {
      throw new UnsupportedSvgException("failed to read SVG stream: " + exception.getMessage(), exception);
    }
  }

  /**
   * 注册 SVG URL（{@code file:} / {@code jar:} / {@code https:} 都行）。
   *
   * @param id  图标 id
   * @param url SVG 地址
   * @throws UnsupportedSvgException 读取失败、文本不合法或用了不支持的写法
   */
  public static void register(String id, URL url) {
    if (url == null) {
      throw new IllegalArgumentException("SVG URL must not be null");
    }
    try (InputStream stream = url.openStream()) {
      register(id, readText(stream));
    } catch (IOException exception) {
      throw new UnsupportedSvgException("failed to read SVG: " + url + " (" + exception.getMessage() + ")",
          exception);
    }
  }

  /**
   * 注册类路径资源（**命名模块下唯一可靠的读法**）。
   *
   * @param id     图标 id
   * @param anchor 锚点类（资源相对它解析，且用于定位所属模块）
   * @param path   资源路径（以 {@code /} 开头表示绝对路径）
   * @throws UnsupportedSvgException 找不到资源、或文本不合法 / 用了不支持的写法
   */
  public static void registerResource(String id, Class<?> anchor, String path) {
    if (anchor == null) {
      throw new IllegalArgumentException("anchor class must not be null");
    }
    InputStream stream = anchor.getResourceAsStream(path);
    if (stream == null && anchor.getModule() != null) {
      // 命名模块里 Class#getResourceAsStream 与 ClassLoader#getResource 都看不到非 class 资源，
      // 必须走 Module#getResourceAsStream（见迁移文档 §4.5.3）。注意它会抛 IOException。
      try {
        stream = anchor.getModule().getResourceAsStream(path);
      } catch (IOException exception) {
        throw new UnsupportedSvgException("failed to read module resource " + path + ": "
            + exception.getMessage(), exception);
      }
    }
    if (stream == null) {
      throw new UnsupportedSvgException("icon resource not found: " + path + " (anchor "
          + anchor.getName() + "): make sure the resource is packaged, and use the anchor parameter to locate it under the module");
    }
    register(id, stream);
  }

  /**
   * 是否注册过该 id。
   *
   * @param id 图标 id
   * @return true 表示已注册
   */
  public static boolean contains(String id) {
    return id != null && ICONS.containsKey(id);
  }

  /**
   * 按 viewBox 原始尺寸建节点（跟随主题着色）。
   *
   * @param id 图标 id
   * @return 图标节点（{@code Group}，已带 {@code f-icon} class）
   * @throws IllegalArgumentException 未注册
   */
  public static Group of(String id) {
    return of(id, 0, null);
  }

  /**
   * 按目标边长等比缩放建节点（跟随主题着色）。
   *
   * @param id   图标 id
   * @param size 目标边长（逻辑像素）
   * @return 图标节点（{@code Group}，已带 {@code f-icon} class）
   * @throws IllegalArgumentException 未注册
   */
  public static Group of(String id, double size) {
    return of(id, size, null);
  }

  /**
   * 建节点并做单色覆盖。
   *
   * @param id    图标 id
   * @param size  目标边长（逻辑像素；{@code <= 0} 表示原始尺寸）
   * @param color 单色（{@code null} 表示跟随主题）
   * @return 图标节点（{@code Group}，已带 {@code f-icon} class）
   * @throws IllegalArgumentException 未注册
   */
  public static Group of(String id, double size, Color color) {
    SvgSpec spec = id == null ? null : ICONS.get(id);
    if (spec == null) {
      throw new IllegalArgumentException("unregistered icon id: " + id
          + " (call FIconRegistry.register / registerResource first)");
    }
    return SvgNodeBuilder.build(spec, size, color);
  }

  /**
   * 清空注册表（测试与热重载用）。
   */
  public static void clear() {
    ICONS.clear();
  }

  /**
   * 校验 id。
   *
   * @param id 图标 id
   */
  private static void requireId(String id) {
    if (id == null || id.isBlank()) {
      throw new IllegalArgumentException("icon id must not be blank");
    }
  }

  /**
   * 读 UTF-8 文本。
   *
   * @param stream 输入流
   * @return 文本
   * @throws IOException 读失败
   */
  private static String readText(InputStream stream) throws IOException {
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    stream.transferTo(buffer);
    return buffer.toString(StandardCharsets.UTF_8);
  }
}
