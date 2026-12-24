package com.fablecode;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.logging.LogSystem;
import com.fablecode.runtime.AppPaths;
import com.fablecode.settings.AppSettings;
import com.fablecode.settings.SettingsRuntime;
import com.fablecode.ui.brand.AppIcon;
import com.fablecode.ui.font.EditorFontStyles;
import com.fablecode.ui.font.FontCatalog;
import com.fablecode.ui.font.SessionFontStyles;
import com.fableui.ui.FxWindow;
import com.fableui.ui.core.FxStrings;
import com.fableui.ui.core.FxTestMode;
import com.fablecode.ui.shell.Workbench;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.List;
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

  /**
   * 应用侧组件样式（会话消息 / 代码块 / 错误块 / 文件树 / 底部抽屉 / 图标资源）。
   *
   * <p>这些组件认识产品语义，不属于可复用框架；加载顺序在框架主题之后、页面样式之前。</p>
   */
  private static final String COMPONENT_STYLESHEET =
      "/com/fablecode/ui/components/components.css";

  /**
   * 页面级样式表（顺序 = 加载顺序）。
   *
   * <p>
   * 只放 `.fx-*` 页面栅格与区块排布；组件外观在 {@code theme/base.css}（框架）与
   * {@code components/components.css}（应用），字体字号在 {@code theme/typography.css}。
   * 新增页面时只加这里的一个文件，不要回头往组件样式里塞页面规则。
   * </p>
   */
  private static final List<String> PAGE_STYLESHEETS = List.of(
      // 外壳：工作台栅格、标题栏、状态栏按钮、空态
      "/com/fablecode/ui/pages/shell.css",
      // 会话：会话头、输入器芯片、工具行、行内审批、无页签空态
      "/com/fablecode/ui/pages/conversation.css",
      // 文件页签：面包屑、代码行、语法着色
      "/com/fablecode/ui/pages/file.css",
      // 左栏与右栏：文件树、会话列表、分支条、Git 面板
      "/com/fablecode/ui/pages/panels.css",
      // 设置页
      "/com/fablecode/ui/pages/settings.css",
      // 底部抽屉：Activity / Output / Logs
      "/com/fablecode/ui/pages/drawer.css",
      // 交互态必须最后：按下态要压住各页面的悬停底色
      "/com/fablecode/ui/pages/interactions.css");

  /** 当前工作台；退出时用于关闭会话服务。 */
  private Workbench workbench;

  /** 宿主窗口；退出时读取几何。 */
  private Stage stage;

  /** 是否持久化界面状态（预览 / 离屏截图不写盘）。 */
  private boolean persistLayout;

  @Override
  public void start(Stage stage) {
    try {
      startUi(stage);
    } catch (RuntimeException | Error failure) {
      failure.printStackTrace();
      AppLog.error(LogChannel.APP, "ui_start_failed", failure);
      LogSystem.awaitIdle(1_500L);
      System.exit(1);
    }
  }

  @Override
  public void stop() {
    AppLog.info(LogChannel.APP, "app_stopping");
    saveWindowState();
    if (workbench != null) {
      workbench.close();
    }
    AppLog.info(LogChannel.APP, "app_stopped");
  }

  /**
   * 实际界面启动（异常由 {@link #start} 打栈后重抛，便于离屏截图定位）。
   */
  private void startUi(Stage stage) {
    this.stage = stage;
    // 与命令行入口共用同一套运行时就绪动作（日志 / 未捕获异常 / 退出排空），幂等
    App.initRuntime();
    // JavaFX 事件派发异常单独兜底，避免只依赖平台默认的 printStackTrace。
    Thread.currentThread().setUncaughtExceptionHandler((thread, failure) ->
        AppLog.error(LogChannel.APP, "fx_thread_uncaught thread={0}", failure, thread.getName()));
    // 组件不依赖应用的 i18n：启动时把应用实现注入框架文本入口。
    FxStrings.set(I18n::get);
    AppSettings settings = App.settings();
    // 内置字体必须在首个 Scene 之前注册：设置页列表与启动样式都要能看到 JetBrains Mono。
    FontCatalog.loadBundled();
    String preview = System.getProperty("fablecode.preview", "");
    String shot = System.getProperty("fablecode.shot", "");
    // 预览 / 离屏截图必须保持固定场景，不读也不写用户布局
    persistLayout = preview.isBlank() && shot.isBlank();
    FxTestMode.setOffscreen(!shot.isBlank());

    FxWindow window = FxWindow.attach(stage);
    // 必须在 show 之前挂：任务栏 / Alt+Tab 会缓存第一次拿到的窗口图标。
    stage.getIcons().setAll(AppIcon.windowImages());
    window.title(I18n.get(I18nKeys.APP_NAME));

    // 尺寸要在 show 之前设：EXTENDED 下 setWidth/setHeight 是**含边框**的窗口尺寸，
    // 比场景大一圈（实测 960×640 的场景对应 976×648 的窗口），这里直接给窗口尺寸。
    AppSettings.Window geometry = settings.ui().window();
    stage.setWidth(geometry.width());
    stage.setHeight(geometry.height());
    stage.setMinWidth(MIN_WINDOW_WIDTH);
    stage.setMinHeight(MIN_WINDOW_HEIGHT);

    // 预览入口：只为截图评审装载 fixture，生产启动不传该属性
    workbench = new Workbench(preview);
    if (persistLayout) {
      // 真实启动：等首个工作区扫描完成后，按偏好自动 fetch 一次；预览 / 离屏截图不执行。
      workbench.scheduleStartupAutoFetch();
    }
    window.content(workbench);
    if (persistLayout) {
      workbench.applyLayout(settings.ui().layout());
    }
    // 标题栏左侧放项目 / 会话信息（原型 .project-btn + .tb-session），应用名仍保留在 Stage 标题上
    window.titleBar().setLeadingContent(workbench.titleBarContent());
    window.titleBar().setTitleText("");
    // 应用侧组件样式在框架主题之后、页面样式之前：组件外观先定，页面只补栅格。
    window.scene().getStylesheets()
        .add(FxApp.class.getResource(COMPONENT_STYLESHEET).toExternalForm());
    // 页面级样式表挂在主题之后：只放布局与区块排布，组件外观仍由 theme/base.css 决定。
    // 顺序 = 页面出现顺序，同一元素上的跨文件覆盖按这个顺序生效（调整顺序前先看截图）。
    for (String page : PAGE_STYLESHEETS) {
      window.scene().getStylesheets().add(FxApp.class.getResource(page).toExternalForm());
    }
    // 托盘右键菜单是独立透明窗口：记下主题 + 组件 + 页面样式，弹出时复用同一套外观。
    List<String> trayMenuStylesheets = List.copyOf(window.scene().getStylesheets());
    // 会话字体覆盖必须最后加载，才能压过组件 / 页面样式里的显式字号。
    SessionFontStyles.apply(window.scene(), settings.ui().fonts());
    EditorFontStyles.apply(window.scene(), settings.ui().editorFont(), settings.ui().fonts());

    // 界面验收入口：-Dfablecode.shot=<png> 走**离屏渲染**，不显示窗口、直接出图后退出。
    //
    // 为什么必须离屏：抓屏会被窗口前后叠放 / 最小化 / DPI 缩放 / 窗口吸附干扰
    // （实测抓到过别的窗口、抓到过被吸附成 974×1039 的窗口、最小化时 GetWindowRect 返回 -32000），
    // 而且会抢焦点、在别人的桌面上闪一下。离屏渲染拿到的是确定的 CSS 像素，坐标能直接和原型量出的数值对。
    // 实现上不用 Stage：根节点的 applyCss + layout + snapshot 就足够，全程不碰窗口层。
    if (shot.isBlank()) {
      window.show();
      if (persistLayout && geometry.maximized()) {
        // 先按普通尺寸 show，再最大化：部分平台在 show 之前设置会被忽略
        stage.setMaximized(true);
      }
      if (persistLayout) {
        // 生产入口：常驻托盘，点击图标 / 气泡回窗，右键可退出。
        workbench.setWindowActions(this::restoreWindow, this::exitApp, trayMenuStylesheets);
      }
    } else {
      renderOffscreen(window.scene(), shot);
    }
    if (shot.isBlank()) {
      AppLog.info(LogChannel.APP, "ui_started root={0} logs={1}",
          AppPaths.appRoot(), AppPaths.logsDirectory());
    }
  }

  /**
   * 托盘图标 / 系统气泡点击：把窗口从最小化或后台拉回前台。
   */
  private void restoreWindow() {
    if (stage == null) {
      return;
    }
    if (stage.isIconified()) {
      stage.setIconified(false);
    }
    if (!stage.isShowing()) {
      stage.show();
    }
    stage.toFront();
    stage.requestFocus();
  }

  /**
   * 托盘右键「退出」：走 JavaFX 正常退出，触发 {@link #stop()} 保存界面状态。
   */
  private void exitApp() {
    Platform.exit();
  }


  /**
   * 退出前保存窗口几何与面板布局；预览 / 截图路径不写盘。
   */
  private void saveWindowState() {
    if (!persistLayout || stage == null || workbench == null) {
      return;
    }
    boolean maximized = stage.isMaximized();
    AppSettings.Window current = App.settings().ui().window();
    // 最大化时 stage 尺寸是屏幕尺寸，保留上一次的还原尺寸，避免下次启动「未最大化但满屏」
    double width = maximized ? current.width() : stage.getWidth();
    double height = maximized ? current.height() : stage.getHeight();
    AppSettings.Window geometry = new AppSettings.Window(width, height, maximized);
    // 工作区路径单独记在 data/workspace.json，settings.json 只保留窗口 / 布局。
    SettingsRuntime.store().update(settings -> settings.withWindow(geometry)
        .withLayout(workbench.layoutSnapshot()));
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
    // 生产路径的工作区扫描在后台线程，结果经 Platform.runLater 回填。不能在 JavaFX
    // 线程上阻塞等它（同线程会死锁），所以把出图排到延迟之后的事件里：
    // -Dfablecode.shot.wait=1200 只用于生产态验收，默认 0 保持原来的同步出图。
    long waitMs = Long.parseLong(System.getProperty("fablecode.shot.wait", "0"));
    if (waitMs > 0) {
      java.util.Timer timer = new java.util.Timer("fablecode-shot-wait", true);
      timer.schedule(new java.util.TimerTask() {
        @Override
        public void run() {
          Platform.runLater(() -> finishShot(root, path));
        }
      }, waitMs);
      return;
    }
    finishShot(root, path);
  }

  /**
   * 布局后的强制伪类 + 出图 + 退出（只有离屏截图会调用）。
   *
   * @param root 场景根
   * @param path 输出路径
   */
  private static void finishShot(Parent root, String path) {
    // 伪类钩子放在第一次布局之后：页签 / 列表的行是布局期才生成的，提前找会 0 命中
    applyForcedPseudoClasses(root);
    root.applyCss();
    root.layout();
    writeScenePng(root, path);
    // 模态子窗口是独立的 owned 窗口，不在主场景里：单独再出一张图（设置页校验态会用到）
    writeDialogShots(path);
    Platform.exit();
  }

  /**
   * 把离屏模式下「只排版未上屏」的模态子窗口逐张出图，文件名加 {@code -dialog} 后缀。
   *
   * @param mainPath 主图路径（用它推同目录的同名前缀）
   */
  private static void writeDialogShots(String mainPath) {
    String base = mainPath.toLowerCase(java.util.Locale.ROOT).endsWith(".png")
        ? mainPath.substring(0, mainPath.length() - 4) : mainPath;
    int index = 1;
    for (com.fableui.ui.dialog.FxDialog dialog : com.fableui.ui.dialog.FxDialog.headless()) {
      writeScenePng(dialog.sceneRoot(), base + "-dialog" + index + ".png");
      index++;
    }
  }

  /**
   * 验收钩子：把指定伪类强制打到匹配的节点上（仅离屏截图生效）。
   *
   * <p>
   * 悬停 / 按下这类状态拍不到——离屏渲染没有真实鼠标。需要验收行按下态时用
   * {@code -Dfablecode.shot.force=.fx-session-row:pressed}（多个用英文逗号分隔），
   * 布局完成后再置伪类，随后 snapshot 就能看到深一档的底色。
   * </p>
   *
   * @param root 场景根
   */
  private static void applyForcedPseudoClasses(Parent root) {
    String spec = System.getProperty("fablecode.shot.force", "");
    if (spec.isBlank()) {
      return;
    }
    for (String item : spec.split(",")) {
      String[] parts = item.trim().split(":");
      if (parts.length != 2) {
        continue;
      }
      javafx.css.PseudoClass pseudo = javafx.css.PseudoClass.getPseudoClass(parts[1].trim());
      for (Node node : root.lookupAll(parts[0].trim())) {
        node.pseudoClassStateChanged(pseudo, true);
      }
    }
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
