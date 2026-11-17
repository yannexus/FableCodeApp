package com.fablecode.ui;

import com.fablecode.ui.theme.FxTheme;
import com.fablecode.ui.theme.FxThemeResources;
import com.fablecode.ui.theme.FxThemes;
import com.fablecode.ui.titlebar.FTitleBar;
import java.util.List;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/**
 * 一个装好「自绘标题栏」的窗口：既是创建入口（{@link #attach(Stage)}），也是操作句柄。
 *
 * <p>
 * <b>它取代了什么</b>：旧实现里 {@code FableCode} / {@code WindowController} / {@code WindowActions} /
 * {@code WindowState} / {@code NativeWindowSupport}（2,830 行 JNA）一共约 4,900 行，干的事是
 * 「撤掉系统标题栏、接管命中测试、自己实现拖动 / 缩放 / 最大化 / Snap」。JavaFX 27 的
 * {@link StageStyle#EXTENDED} + {@code HeaderBar} 把这些全包了，所以这里只剩四件事：
 * </p>
 * <ol>
 *   <li>在 {@code show()} 之前把窗口设成 {@link StageStyle#EXTENDED}；</li>
 *   <li>把场景根包成 {@link BorderPane}（{@link FTitleBar} 放顶部），并挂 {@code f-window-root}；</li>
 *   <li>按 <b>token → 组件样式 → 主题</b> 的顺序挂样式表；</li>
 *   <li>把窗口状态接到标题栏（最大化时换图标）。</li>
 * </ol>
 *
 * <p>
 * 这四件事任意一条漏掉都会出「看起来像别的问题」的故障，所以集中在这里、不放给调用方：
 * 样式表顺序反了组件会拿到上一套变量；根节点不挂 {@code f-window-root} 深色主题下内容区露白；
 * {@code EXTENDED} 设晚了系统标题栏会一直留着。
 * </p>
 *
 * <p>
 * <b>为什么没有单独的「Shell」类</b>：创建窗口从 500 行降到 10 行之后，再拆一层工厂 + 句柄只是
 * 旧 Swing 时代（{@code FableCode.attach} + {@code WindowController}）的仪式感。同时这也去掉了那份
 * 「静态的 mainWindow / 静态的 theme」—— 它只能记住最后一个窗口，多窗口时换主题会静默漏掉。
 * </p>
 */
public final class FxWindow {

  /** 宿主窗口。 */
  private final Stage stage;

  /** 自绘标题栏。 */
  private final FTitleBar titleBar;

  /** 场景根（标题栏在上，内容在中间）。 */
  private final BorderPane root;

  /**
   * 构造窗口句柄。
   *
   * @param stage    宿主窗口
   * @param titleBar 标题栏
   * @param root     场景根
   */
  private FxWindow(Stage stage, FTitleBar titleBar, BorderPane root) {
    this.stage = stage;
    this.titleBar = titleBar;
    this.root = root;
    this.titleBar.bindStageState();
  }

  /**
   * 把一个普通 {@link Stage} 变成「自绘标题栏」窗口，用深色主题。
   *
   * <p>
   * 必须在 {@code stage.show()} 之前调用（本类会代劳 {@link StageStyle#EXTENDED} 的设置）。
   * </p>
   *
   * @param stage 窗口，不能为 {@code null}
   * @return 窗口句柄
   */
  public static FxWindow attach(Stage stage) {
    return attach(stage, FxThemes.dark());
  }

  /**
   * 把一个普通 {@link Stage} 变成「自绘标题栏」窗口，并指定初始主题。
   *
   * @param stage 窗口，不能为 {@code null}
   * @param theme 初始主题，不能为 {@code null}
   * @return 窗口句柄
   */
  public static FxWindow attach(Stage stage, FxTheme theme) {
    if (stage == null) {
      throw new IllegalArgumentException("stage 不能为 null");
    }
    if (theme == null) {
      throw new IllegalArgumentException("theme 不能为 null");
    }
    checkUiThread();

    // EXTENDED 必须在 show 之前设，否则窗口按 DECORATED 建出来，系统标题栏会一直留着
    stage.initStyle(StageStyle.EXTENDED);

    FTitleBar titleBar = new FTitleBar(stage);
    BorderPane root = new BorderPane();
    // 背景色挂在 root 上（base.css 的 .f-window-root）。不挂的话场景是 JavaFX 默认白底，
    // 深色主题会在内容区露出一块白
    root.getStyleClass().add("f-window-root");
    root.setTop(titleBar);
    stage.setScene(new Scene(root, 960, 640));

    FxWindow window = new FxWindow(stage, titleBar, root);
    window.applyTheme(theme);
    return window;
  }

  /**
   * 宿主窗口。
   *
   * @return Stage
   */
  public Stage stage() {
    return stage;
  }

  /**
   * 标题栏。
   *
   * @return 标题栏
   */
  public FTitleBar titleBar() {
    return titleBar;
  }

  /**
   * 场景。
   *
   * @return 场景
   */
  public Scene scene() {
    return stage.getScene();
  }

  /**
   * 设置内容区。
   *
   * @param content 内容节点；{@code null} 表示清空
   */
  public void content(Node content) {
    root.setCenter(content);
  }

  /**
   * 取内容区。
   *
   * @return 当前内容节点；没有返回 {@code null}
   */
  public Node content() {
    return root.getCenter();
  }

  /**
   * 设置标题（同时改 Stage 标题，任务栏与迷你预览会用到）。
   *
   * @param text 标题
   */
  public void title(String text) {
    stage.setTitle(text);
    titleBar.setTitleText(text);
  }

  /**
   * 显示窗口（{@code attach} 之后调）。
   *
   * <p>
   * 这里**不**做预热窗口那一套：{@code EXTENDED} 的首帧仍会先露一次系统底色（实测与旧方案同为
   * 2 帧异常），预热只能缩短不能消除；要优化就在这一点上做。
   * </p>
   */
  public void show() {
    checkUiThread();
    stage.show();
  }

  /**
   * 原地替换主题样式表（不重建场景）。
   *
   * <p>
   * 用 {@code setAll} 而不是「先 clear 再 add」：后者会把应用自己挂的样式表挤到框架之前，
   * 覆盖关系静默失效。
   * </p>
   *
   * @param theme 新主题
   */
  public void applyTheme(FxTheme theme) {
    if (theme == null) {
      throw new IllegalArgumentException("theme 不能为 null");
    }
    Scene scene = stage.getScene();
    if (scene == null) {
      return;
    }
    scene.getStylesheets().setAll(stylesheetsOf(theme));
  }

  /**
   * 主题样式表顺序：token → 排版 → 组件样式 → 主题覆盖。
   *
   * <p>
   * 顺序不能乱：{@code tokens.css} 定义变量，{@code typography.css} 定字体与字号档，
   * {@code base.css} 用变量写组件样式，主题文件只覆盖变量值。
   * </p>
   *
   * @param theme 主题
   * @return 样式表 URL 列表
   */
  private static List<String> stylesheetsOf(FxTheme theme) {
    return List.of(FxThemeResources.TOKENS, FxThemeResources.TYPOGRAPHY, FxThemeResources.BASE,
        theme.stylesheets().get(0));
  }

  /**
   * 断言当前在 JavaFX 线程（UI 变更只能在这里做）。
   */
  private static void checkUiThread() {
    if (!Platform.isFxApplicationThread()) {
      throw new IllegalStateException("必须在 JavaFX Application Thread 上调用");
    }
  }
}
