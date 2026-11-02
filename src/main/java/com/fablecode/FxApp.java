package com.fablecode;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.FxWindow;
import com.fablecode.ui.shell.Workbench;
import javafx.application.Application;
import javafx.stage.Stage;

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
