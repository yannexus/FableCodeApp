package com.fablecode.ui;

import com.fablecode.ui.theme.FxTheme;
import com.fablecode.ui.theme.FxThemeResources;
import com.fablecode.ui.theme.FxThemes;
import com.fablecode.ui.titlebar.FTitleBar;
import java.util.List;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/**
 * 窗口外壳：把一个普通 {@link Stage} 变成「自绘标题栏 + 无系统标题栏」的窗口。
 *
 * <p>
 * <b>这个类取代了什么</b>：旧实现里 {@code FableX} / {@code WindowController} / {@code WindowActions} /
 * {@code WindowState} / {@code NativeWindowSupport}（2,830 行 JNA）+ {@code HwndResolver} 一共约 4,900 行，
 * 干的事是「撤掉系统标题栏、接管命中测试、自己实现拖动/缩放/最大化/Snap」。
 * JavaFX 27 的 {@link StageStyle#EXTENDED} 把这些全包了，所以这里只剩「挂样式表 + 装标题栏 + 记住主题」。
 * </p>
 *
 * <p>
 * <b>用法的变化（迁移必读）</b>：
 * </p>
 * <ul>
 * <li>窗口必须用 {@link StageStyle#EXTENDED} 创建，由 {@link #attach(Stage)} 代劳。</li>
 * <li>场景根会被包进一个 {@link BorderPane}，标题栏放顶部 —— 调用方传的是**内容区**，
 * 和旧 {@code FableX.attach} 的行为一致。</li>
 * <li>标题栏里的业务控件**不需要**再 {@code markInteractive}：{@code HeaderBar} 的内容节点本来就不可拖。</li>
 * <li>切主题走 {@link #setTheme(FxTheme)}，它只换样式表，不重建场景。</li>
 * </ul>
 */
public final class FxShell {

  /** 当前主题（全局一份：框架只有一个应用实例）。 */
  private static FxTheme theme = FxThemes.dark();

  /** 已挂载的窗口。 */
  private static FxWindow mainWindow;

  private FxShell() {
  }

  /**
   * 把一个 Stage 变成自绘标题栏窗口，返回可继续配置的句柄。
   *
   * <p>
   * 必须在 {@code stage.show()} 之前调用。
   * </p>
   *
   * @param stage 窗口
   * @return 窗口句柄（标题栏、场景、主题都在上面）
   */
  public static FxWindow attach(Stage stage) {
    if (stage == null) {
      throw new IllegalArgumentException("stage 不能为 null");
    }
    checkUiThread();
    FxWindow window = create(stage, theme);
    mainWindow = window;
    return window;
  }

  /**
   * 取主窗口（{@link #attach(Stage)} 最后一次挂的那个）。
   *
   * @return 主窗口；还没挂过返回 {@code null}
   */
  public static FxWindow mainWindow() {
    return mainWindow;
  }

  /**
   * 切主题：所有已挂载窗口的样式表原地替换。
   *
   * @param next 新主题
   */
  public static void setTheme(FxTheme next) {
    if (next == null) {
      throw new IllegalArgumentException("theme 不能为 null");
    }
    checkUiThread();
    theme = next;
    if (mainWindow != null) {
      mainWindow.applyTheme(next);
    }
  }

  /**
   * 取当前主题。
   *
   * @return 主题
   */
  public static FxTheme theme() {
    return theme;
  }

  /**
   * 显示窗口（{@code attach} 之后调）。
   *
   * <p>
   * 这里**不**做预热窗口那一套：{@code EXTENDED} 的首帧仍然会先露一次系统底色（实测与旧方案同为
   * 2 帧异常，见 {@code docs/EXPERIMENT-EXTENDED-RESULT.md}），预热只能缩短不能消除，
   * 与其留一套复杂机制，不如先保持简单；要再优化时在这一点上做。
   * </p>
   *
   * @param stage 已 attach 的窗口
   */
  public static void show(Stage stage) {
    checkUiThread();
    stage.show();
  }

  /**
   * 断言当前在 JavaFX 线程（UI 变更只能在这里做）。
   */
  private static void checkUiThread() {
    if (!Platform.isFxApplicationThread()) {
      throw new IllegalStateException("必须在 JavaFX Application Thread 上调用");
    }
  }

  /**
   * 组装窗口：换创建样式、包一层 BorderPane、装标题栏、挂样式表。
   *
   * @param stage 窗口
   * @param theme 初始主题
   * @return 窗口句柄
   */
  static FxWindow create(Stage stage, FxTheme theme) {
    // EXTENDED 必须在 show 之前设，否则窗口按 DECORATED 建出来，系统标题栏会一直留着
    stage.initStyle(StageStyle.EXTENDED);

    FTitleBar titleBar = new FTitleBar(stage);
    BorderPane root = new BorderPane();
    // 背景色挂在 root 上（base.css 的 .f-window-root）—— 不挂的话场景是 JavaFX 默认白底，
    // 深色主题会在内容区露出一块白（冒烟时第一眼就是这个）
    root.getStyleClass().add("f-window-root");
    root.setTop(titleBar);
    Scene scene = new Scene(root, 960, 640);
    stage.setScene(scene);

    FxWindow window = new FxWindow(stage, titleBar, root);
    window.applyTheme(theme);
    return window;
  }

  /**
   * 主题样式表顺序：token → 组件样式 → 主题覆盖。
   *
   * <p>
   * 顺序不能乱：`tokens.css` 定义变量，`base.css` 用变量写组件样式，主题文件只覆盖变量值。
   * 反过来的话组件样式拿到的还是上一套变量。
   * </p>
   *
   * @param theme 主题
   * @return 样式表 URL 列表
   */
  static List<String> stylesheetsOf(FxTheme theme) {
    return List.of(FxThemeResources.TOKENS, FxThemeResources.BASE, theme.stylesheets().get(0));
  }
}
