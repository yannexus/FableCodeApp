package com.fablecode.ui.brand;

import com.fablecode.ui.icon.FIconRegistry;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.image.Image;
import javafx.scene.layout.Pane;

/**
 * 应用品牌图标。
 *
 * <p>
 * 位图资源统一放在 {@code /com/fablecode/ui/brand/}，由 {@code fablecode-<size>.png} 与
 * {@code fablecode.ico} 组成。窗口图标需要多档尺寸（标题栏 / 任务栏 / Alt+Tab 会按 DPI
 * 和场景挑最合适的一张），托盘只取 32px，打包脚本则直接引用 {@code .ico}。
 * 标题栏内的品牌标记不取位图，直接用同一份 SVG 画成矢量节点（见 {@link #brandMark(double)}）。
 * </p>
 *
 * <p>
 * 资源缺失属于构建错误，这里直接抛出 {@link IllegalStateException}，避免发布出去一个
 * 只有默认 JavaFX 图标的包。
 * </p>
 */
public final class AppIcon {

  /** 资源目录。 */
  private static final String DIR = "/com/fablecode/ui/brand/";

  /** 标题栏品牌 SVG（与 {@code design/brand/fablecode-f-block-squircle.svg} 同源）。 */
  private static final String BRAND_SVG = DIR + "fablecode-f-block-squircle.svg";

  /** 标题栏品牌在图标注册表里的 id。 */
  private static final String BRAND_ID = "brand.fablecode";

  /** 窗口图标档位；与生成脚本里的尺寸列表保持一致。 */
  private static final int[] WINDOW_SIZES = {16, 24, 32, 48, 64, 128, 256};

  /** 托盘图标尺寸。 */
  private static final int TRAY_SIZE = 32;

  static {
    FIconRegistry.registerResource(BRAND_ID, AppIcon.class, BRAND_SVG);
  }

  private AppIcon() {
  }

  /**
   * 窗口图标组（16 / 24 / 32 / 48 / 64 / 128 / 256）。
   *
   * <p>
   * 必须在 {@code Stage.show()} 之前塞进 {@code stage.getIcons()}，否则任务栏会先用默认图标。
   * </p>
   *
   * @return 不可变图标列表
   */
  public static List<Image> windowImages() {
    List<Image> images = new ArrayList<>(WINDOW_SIZES.length);
    for (int size : WINDOW_SIZES) {
      images.add(fxImage(size));
    }
    return List.copyOf(images);
  }

  /**
   * 标题栏品牌标记（矢量）。
   *
   * <p>
   * 16px 位图在 125% / 150% 这类非整数 DPI 下会被线性插值放大（16 逻辑像素 → 20 物理像素），
   * 边缘因此发糊。这里直接把同一份 SVG 画成 {@code SVGPath}，由 Prism 按当前缩放重新光栅化，
   * 所以 100% / 125% / 200% 都是清晰的。
   * </p>
   *
   * <p>
   * 外层包一个固定 {@code size} 的 {@code Pane}：{@code Group} 的布局尺寸是内容包围盒
   * （比 viewBox 小），直接放进 HBox 会让图标和后面的项目按钮错位。
   * </p>
   *
   * @param size 逻辑边长
   * @return 固定尺寸节点
   */
  public static Node brandMark(double size) {
    Group glyph = FIconRegistry.of(BRAND_ID, size);
    Pane viewport = new Pane(glyph);
    viewport.setMinSize(size, size);
    viewport.setPrefSize(size, size);
    viewport.setMaxSize(size, size);
    viewport.setMouseTransparent(true);
    return viewport;
  }

  /**
   * AWT 托盘图标。
   *
   * @return 32px 的 ARGB 位图
   */
  public static BufferedImage trayImage() {
    try (InputStream in = open(TRAY_SIZE)) {
      BufferedImage image = ImageIO.read(in);
      if (image == null) {
        throw new IllegalStateException("无法解析应用图标: " + resource(TRAY_SIZE));
      }
      return image;
    } catch (IOException e) {
      throw new UncheckedIOException("读取应用图标失败: " + resource(TRAY_SIZE), e);
    }
  }

  /** 读取一档 JavaFX 图像。 */
  private static Image fxImage(int size) {
    try (InputStream in = open(size)) {
      return new Image(in);
    } catch (IOException e) {
      throw new UncheckedIOException("读取应用图标失败: " + resource(size), e);
    }
  }

  /** 打开资源流；缺失时明确指出是哪一档。 */
  private static InputStream open(int size) {
    InputStream in = AppIcon.class.getResourceAsStream(resource(size));
    if (in == null) {
      throw new IllegalStateException("缺少应用图标资源: " + resource(size));
    }
    return in;
  }

  /** 某档 PNG 的类路径。 */
  private static String resource(int size) {
    return DIR + "fablecode-" + size + ".png";
  }
}
