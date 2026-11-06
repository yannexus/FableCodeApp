package com.fablecode;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.FxWindow;
import com.fablecode.ui.shell.Workbench;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;

import javax.imageio.ImageIO;

/**
 * FableCode 的 JavaFX 入口：窗口层 + 工作台主体。
 *
 * <p>
 * 启动路径只有这一条：{@link FxWindow} 负责窗口壳（EXTENDED + HeaderBar），
 * {@link Workbench} 负责主体（活动栏 / 左右面板 / 中央页签区 / 状态栏）。
 * 壳里不放任何演示数据——没有会话、没有打开目录时一律显示空态。
 * </p>
 */
public final class FxApp extends Application {

  /** 窗口宽（原型默认 1440）。 */
  private static final int WINDOW_WIDTH = 1440;

  /** 窗口高（原型默认 900）。 */
  private static final int WINDOW_HEIGHT = 900;

  /** 最小窗口宽（原型 §3.2）。 */
  private static final int MIN_WINDOW_WIDTH = 960;

  /** 最小窗口高（原型 §3.2）。 */
  private static final int MIN_WINDOW_HEIGHT = 640;

  @Override
  public void start(Stage stage) {
    try {
      startUi(stage);
    } catch (RuntimeException | Error failure) {
      failure.printStackTrace();
      System.exit(1);
    }
  }

  /**
   * 实际界面启动（异常由 {@link #start} 打栈后重抛，便于离屏截图定位）。
   */
  private void startUi(Stage stage) {
    // 与命令行入口共用同一套运行时就绪动作（日志 / 未捕获异常 / 退出排空），幂等
    App.initRuntime();
    FxWindow window = FxWindow.attach(stage);
    window.title(I18n.get(I18nKeys.APP_NAME));

    // 尺寸要在 show 之前设：EXTENDED 下 setWidth/setHeight 是**含边框**的窗口尺寸，
    // 比场景大一圈（实测 960×640 的场景对应 976×648 的窗口），这里直接给窗口尺寸。
    stage.setWidth(WINDOW_WIDTH);
    stage.setHeight(WINDOW_HEIGHT);
    stage.setMinWidth(MIN_WINDOW_WIDTH);
    stage.setMinHeight(MIN_WINDOW_HEIGHT);

    // 预览入口：只为截图评审装载 fixture，生产启动不传该属性
    Workbench workbench = new Workbench(System.getProperty("fablecode.preview", ""));
    window.content(workbench);
    // 标题栏左侧放项目 / 会话信息（原型 .project-btn + .tb-session），应用名仍保留在 Stage 标题上
    window.titleBar().setLeadingContent(workbench.titleBarContent());
    window.titleBar().setTitleText("");
    // 应用级样式表挂在主题之后：里面的 .fx-* 类才能覆盖框架默认
    String appCss = FxApp.class.getResource("/com/fablecode/ui/fx-app.css").toExternalForm();
    window.scene().getStylesheets().add(appCss);

    // 界面验收入口：-Dfablecode.shot=<png> 走**离屏渲染**，不显示窗口、直接出图后退出。
    //
    // 为什么必须离屏：抓屏会被窗口前后叠放 / 最小化 / DPI 缩放 / 窗口吸附干扰
    // （实测抓到过别的窗口、抓到过被吸附成 974×1039 的窗口、最小化时 GetWindowRect 返回 -32000），
    // 而且会抢焦点、在别人的桌面上闪一下。离屏渲染拿到的是确定的 CSS 像素，坐标能直接和原型量出的数值对。
    // 实现上不用 Stage：根节点的 applyCss + layout + snapshot 就足够，全程不碰窗口层。
    String shot = System.getProperty("fablecode.shot", "");
    if (shot.isBlank()) {
      window.show();
    } else {
      renderOffscreen(window.scene(), shot);
    }
  }

  /**
   * 离屏渲染：不显示窗口，把根节点渲染成 PNG（界面验收用）。
   *
   * <p>
   * 尺寸默认按「窗口 1440×900 减去 EXTENDED 的隐形边框」算成 **1424×892**——与真实窗口里的
   * 场景尺寸一致，所以坐标可以和以前的场景图、以及原型量出的数值直接对照。需要别的尺寸时用
   * {@code -Dfablecode.shot.size=WxH} 覆盖（例如 960×640 的小窗验收）。
   * </p>
   *
   * @param scene 场景（只读，不会被显示）
   * @param path  输出路径
   */
  private static void renderOffscreen(Scene scene, String path) {
    Parent root = scene.getRoot();
    // 根节点不在窗口里，Scene 不会替它定尺寸，这里显式铺到目标大小再布局
    root.applyCss();
    double[] size = sceneSize(scene);
    if (root instanceof Region region) {
      region.setPrefSize(size[0], size[1]);
      region.resize(size[0], size[1]);
    }
    root.layout();
    writeScenePng(root, path);
    Platform.exit();
  }

  /**
   * 取离屏渲染的目标尺寸。
   *
   * @param scene 场景（取窗口尺寸兜底）
   * @return {宽, 高}
   */
  private static double[] sceneSize(Scene scene) {
    String override = System.getProperty("fablecode.shot.size", "");
    if (!override.isBlank()) {
      String[] parts = override.toLowerCase(java.util.Locale.ROOT).split("x");
      return new double[] {Double.parseDouble(parts[0].trim()), Double.parseDouble(parts[1].trim())};
    }
    // EXTENDED 窗口带 8px 隐形边框（左右各 8、上下各 4）：1440×900 的窗口对应 1424×892 的场景。
    // 这里不能读 scene.getWidth()——窗口没显示过，Scene 还是构造时的默认尺寸。
    javafx.stage.Window window = scene.getWindow();
    double windowWidth = window == null ? WINDOW_WIDTH : window.getWidth();
    double windowHeight = window == null ? WINDOW_HEIGHT : window.getHeight();
    return new double[] {windowWidth - 16, windowHeight - 8};
  }

  /**
   * 把节点渲染成 PNG。
   *
   * <p>
   * 只在 {@code -Dfablecode.shot} 下调用，生产启动不走这里。
   * </p>
   *
   * @param node 根节点
   * @param path 输出路径
   */
  private static void writeScenePng(Node node, String path) {
    // 高 DPI 验收：-Dfablecode.shot.scale=1.25 按缩放后的像素出图。
    // 逻辑布局不变（JavaFX 的 layout 始终按 CSS 像素算），变的只有栅格化密度——
    // 与 Windows 125% / 150% 下把场景画到更大 backing store 是同一件事，用来查发虚、缺线、半像素缝。
    double scale = Double.parseDouble(System.getProperty("fablecode.shot.scale", "1"));
    javafx.scene.SnapshotParameters parameters = new javafx.scene.SnapshotParameters();
    parameters.setTransform(new javafx.scene.transform.Scale(scale, scale));
    WritableImage image = node.snapshot(parameters, null);
    int width = (int) Math.round(image.getWidth());
    int height = (int) Math.round(image.getHeight());
    BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
    PixelReader reader = image.getPixelReader();
    int[] row = new int[width];
    for (int y = 0; y < height; y++) {
      reader.getPixels(0, y, width, 1, PixelFormat.getIntArgbInstance(), row, 0, width);
      out.setRGB(0, y, width, 1, row, 0, width);
    }
    try {
      ImageIO.write(out, "png", new File(path));
      System.out.println("scene shot " + path + " " + width + "x" + height);
    } catch (IOException e) {
      System.err.println("scene shot failed: " + e.getMessage());
    }
  }

  /**
   * 程序入口（单独跑 JavaFX 界面时用）。
   *
   * @param args 忽略
   */
  public static void main(String[] args) {
    launch(args);
  }
}
