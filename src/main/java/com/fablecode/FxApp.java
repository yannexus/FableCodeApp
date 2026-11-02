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
import javafx.scene.Scene;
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
    window.content(new Workbench(System.getProperty("fablecode.preview", "")));
    // 应用级样式表挂在主题之后：里面的 .fx-* 类才能覆盖框架默认
    String appCss = FxApp.class.getResource("/com/fablecode/ui/fx-app.css").toExternalForm();
    window.scene().getStylesheets().add(appCss);
    window.show();

    // 界面验收入口：-Dfablecode.shot=<png> 直接把场景渲染成图片后退出。
    // 走 scene.snapshot 而不是抓屏：截图工具会被窗口前后叠放、最小化、DPI 缩放干扰
    // （实测抓到过别的窗口、也抓到过被吸附成 974×1039 的窗口），而场景图导出拿到的是
    // 确定的 CSS 像素，坐标可直接和原型量出的数值对齐。
    String shot = System.getProperty("fablecode.shot", "");
    if (!shot.isBlank()) {
      Platform.runLater(() -> Platform.runLater(() -> {
        writeScenePng(window.scene(), shot);
        Platform.exit();
      }));
    }
  }

  /**
   * 把场景渲染成 PNG（界面验收用）。
   *
   * <p>
   * 只在 {@code -Dfablecode.shot} 下调用，生产启动不走这里。
   * </p>
   *
   * @param scene 场景
   * @param path  输出路径
   */
  private static void writeScenePng(Scene scene, String path) {
    WritableImage image = scene.snapshot(null);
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
