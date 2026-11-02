package com.fablecode;

import com.fablecode.ui.FxShell;
import com.fablecode.ui.FxWindow;
import com.fablecode.ui.components.FActivityBar;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FNavList;
import com.fablecode.ui.components.FSidePanel;
import com.fablecode.ui.components.FStatusBar;
import com.fablecode.ui.components.FTabBar;
import com.fablecode.ui.components.FTabItem;
import com.fablecode.ui.components.FToolbar;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.stage.Stage;

/**
 * FableCode 的 JavaFX 入口：新窗口层 + 工作台骨架。
 *
 * <p>
 * <b>这一步做什么</b>：把启动路径从 Swing 切到 JavaFX，窗口壳换成
 * {@code StageStyle.EXTENDED} + {@code HeaderBar}（见 {@link FxShell}），
 * 工作台用新组件搭出与 Swing 版一致的分区（活动栏 / 侧栏 / 页签 / 状态栏）。
 * </p>
 *
 * <p>
 * <b>这一步不做什么</b>：会话、设置、日志抽屉这些**具体界面**还是 Swing 实现，尚未迁移；
 * 所以现在中间区是占位内容，不是可用的对话界面。旧入口保留在 {@link App}，
 * 用 {@code -Dfablecode.ui=swing} 仍可启动，直到逐屏迁移完成。
 * </p>
 */
public final class FxApp extends Application {

  /** 窗口宽（与 Swing 版 {@code WorkbenchMetrics.WINDOW_WIDTH} 对齐）。 */
  private static final int WINDOW_WIDTH = 1440;

  /** 窗口高。 */
  private static final int WINDOW_HEIGHT = 900;

  /** 最小窗口宽（与 Swing 版一致）。 */
  private static final int MIN_WINDOW_WIDTH = 960;

  /** 最小窗口高。 */
  private static final int MIN_WINDOW_HEIGHT = 600;

  @Override
  public void start(Stage stage) {
    // 与 Swing 入口共用同一套运行时就绪动作（日志 / 未捕获异常 / 退出排空），幂等
    App.initRuntime();
    FxWindow window = FxShell.attach(stage);
    window.title(I18n.get(I18nKeys.APP_NAME));

    // 尺寸要在 show 之前设：EXTENDED 下 setWidth/setHeight 是**含边框**的窗口尺寸，
    // 比场景大一圈（实测 960×640 的场景对应 976×648 的窗口），这里直接给窗口尺寸。
    stage.setWidth(WINDOW_WIDTH);
    stage.setHeight(WINDOW_HEIGHT);
    stage.setMinWidth(MIN_WINDOW_WIDTH);
    stage.setMinHeight(MIN_WINDOW_HEIGHT);

    window.content(buildWorkbench());
    // 应用级样式表挂在主题之后：里面的 .fx-* 类才能覆盖框架默认
    String appCss = FxApp.class.getResource("/com/fablecode/ui/fx-app.css").toExternalForm();
    window.scene().getStylesheets().add(appCss);
    FxShell.show(stage);
  }

  /**
   * 搭工作台骨架：左「活动栏 + 侧栏」，中「页签 + 内容」，下「状态栏」。
   *
   * @return 内容节点
   */
  private VBox buildWorkbench() {
    VBox root = new VBox();
    HBox main = new HBox(buildActivityBar(), buildSidePanel(), buildCenter());
    HBox.setHgrow(main.getChildren().get(2), Priority.ALWAYS);
    VBox.setVgrow(main, Priority.ALWAYS);

    FStatusBar statusBar = new FStatusBar();
    statusBar.setStatus(FStatusBar.Status.READY, "JavaFX 内核就绪 · 界面迁移中");
    statusBar.addRight(new Label("JavaFX 27 · 无 JNA"));

    root.getChildren().addAll(main, statusBar);
    return root;
  }

  /**
   * 活动栏：只放三个入口占位（图标暂用文本字形，图标栈迁移时再接 {@code FIconRegistry}）。
   *
   * @return 活动栏
   */
  private FActivityBar buildActivityBar() {
    FActivityBar bar = new FActivityBar(FActivityBar.Side.LEFT);
    bar.addItem("conversation", icon("M2 2 h12 a1 1 0 0 1 1 1 v8 a1 1 0 0 1 -1 1 h-7 l-3.2 3 v-3 h-1.8 "
        + "a1 1 0 0 1 -1 -1 v-8 a1 1 0 0 1 1 -1 z"), "会话");
    bar.addItem("source", icon("M5.5 3 L1.5 8 L5.5 13 M10.5 3 L14.5 8 L10.5 13"), "源码");
    bar.addItem("diagnostics", icon("M8 2.2 L15 14 H1 Z"), "诊断");
    bar.addBottomItem("settings", icon("M8 5.2 a2.8 2.8 0 1 0 0 5.6 a2.8 2.8 0 1 0 0 -5.6 z "
        + "M8 1.5 v1.6 M8 12.9 v1.6 M1.5 8 h1.6 M12.9 8 h1.6"), "设置");
    return bar;
  }

  /**
   * 侧栏：给一份导航列表占位，说明这里将挂会话列表 / 文件树。
   *
   * @return 侧栏
   */
  private FSidePanel buildSidePanel() {
    FSidePanel panel = new FSidePanel(FSidePanel.Side.LEFT);
    panel.setTitle("工作区");
    FNavList nav = new FNavList();
    nav.addSection("会话");
    nav.addItem("c1", "迁移 JavaFX 窗口层");
    nav.addItem("c2", "合并组件库");
    nav.addSection("源码");
    nav.addItem("s1", "src/main/java/com/fablecode/ui");
    panel.setContent(nav);
    return panel;
  }

  /**
   * 中间区：页签条 + 占位说明。
   *
   * @return 中间区
   */
  private VBox buildCenter() {
    FTabBar tabs = new FTabBar();
    tabs.addTab(new FTabItem("t1", "迁移 JavaFX 窗口层"));
    tabs.addTab(new FTabItem("t2", "合并组件库"), false);

    FToolbar toolbar = new FToolbar();
    Label toolbarHint = new Label("页签区（FTabBar + 拖动排序）");
    toolbarHint.getStyleClass().add("fx-toolbar-hint");
    toolbar.addLeft(toolbarHint);
    toolbar.addRight(FButton.of("新建会话", FButton.Variant.PRIMARY).mini());

    Label headline = new Label("窗口层已换成 EXTENDED + HeaderBar");
    headline.getStyleClass().add("fx-heading");
    Label detail = new Label("""
        可以试：拖动标题栏移动窗口、双击标题栏最大化、拉窗口边缘缩放、悬停最大化按钮看 Snap 浮出。
        旧 Swing 实现已整体删除，组件全部在 com.fablecode.ui 下；
        下一步是把这个骨架换成真正的会话界面（对话流 / 输入器 / 权限审批 / 设置 / 日志抽屉）。""");
    detail.setWrapText(true);
    detail.getStyleClass().add("fx-body");

    VBox placeholder = new VBox(12, headline, detail);
    placeholder.setPadding(new Insets(24));
    placeholder.setAlignment(Pos.TOP_LEFT);

    StackPane center = new StackPane(placeholder);
    StackPane.setAlignment(placeholder, Pos.TOP_LEFT);
    VBox.setVgrow(center, Priority.ALWAYS);

    VBox column = new VBox(tabs, toolbar, center);
    HBox.setHgrow(column, Priority.ALWAYS);
    return column;
  }

  /**
   * 造一个矢量图标。
   *
   * <p>
   * 为什么不用 unicode 字形：第一版用的是 {@code ▤ / ⚙} 这类字符，实际渲染出来是**空白 + 一个点**
   * （默认字体没有这些字形，只有豆腐块）。矢量路径不依赖字体。
   * 图标栈接上后换成 {@code FIconRegistry} 注册的 SVG。
   * </p>
   *
   * @param pathData SVG 路径
   * @return 图标节点
   */
  private SVGPath icon(String pathData) {
    SVGPath icon = new SVGPath();
    icon.setContent(pathData);
    icon.getStyleClass().add("f-activity-icon");
    // 描边型图标（源码 / 齿轮）需要 stroke；填充型（气泡 / 三角）用 fill。
    // 统一按「先填充再描边」交给 CSS 决定，这里只给一个合理默认。
    icon.setStroke(javafx.scene.paint.Color.web("#A3A6AD"));
    icon.setStrokeWidth(1.4);
    icon.setFill(javafx.scene.paint.Color.TRANSPARENT);
    return icon;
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
