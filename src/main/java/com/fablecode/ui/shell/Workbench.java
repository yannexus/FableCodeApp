package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FActivityBar;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FSidePanel;
import com.fablecode.ui.components.FStatusBar;
import com.fablecode.ui.components.FTabBar;
import com.fablecode.ui.components.FTabItem;
import com.fablecode.ui.components.FTextArea;
import com.fablecode.ui.conversation.ConversationView;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;

/**
 * 工作台主体：活动栏 + 左右面板 + 中央页签区 + 状态栏（原型 {@code .workbench} 一行）。
 *
 * <p>
 * 这一步只搭**结构**与**空态**：没有会话、没有打开目录时，界面如实显示空态，
 * 不放演示用的假会话 / 假文件（{@code UI_DESIGN.md} §12：模拟数据不得进生产路径）。
 * 数据接线留给后续切片，届时替换各面板的内容即可，几何不用动。
 * </p>
 *
 * <p>
 * 几何全部来自原型：活动栏 48、左面板 256、右面板 288、页签栏 36、状态栏 24；
 * 默认左开、右收（§3.2 默认开合）。
 * </p>
 */
public final class Workbench extends VBox {

  /** 左面板：工作区。 */
  private static final String PANEL_WORKSPACE = "workspace";

  /** 左面板：会话列表。 */
  private static final String PANEL_SESSIONS = "sessions";

  /** 右面板：源码管理。 */
  private static final String PANEL_GIT = "git";

  /** 底部活动栏入口：设置。 */
  private static final String ITEM_SETTINGS = "settings";

  /** 文件夹图标（工作区空态）。 */
  private static final String ICON_FOLDER = "M1.5 3.5 h4 l1.5 2 h7.5 v7 h-13 z";

  /** 会话气泡图标（会话空态 / 活动栏）。 */
  private static final String ICON_SESSION = "M2 2 h12 a1 1 0 0 1 1 1 v8 a1 1 0 0 1 -1 1 h-7 l-3.2 3 v-3 h-1.8 "
      + "a1 1 0 0 1 -1 -1 v-8 a1 1 0 0 1 1 -1 z";

  /** 左侧活动栏。 */
  private final FActivityBar leftBar = new FActivityBar(FActivityBar.Side.LEFT);

  /** 右侧活动栏。 */
  private final FActivityBar rightBar = new FActivityBar(FActivityBar.Side.RIGHT);

  /** 左内容面板。 */
  private final FSidePanel leftPanel = new FSidePanel(FSidePanel.Side.LEFT);

  /** 右内容面板（默认收起）。 */
  private final FSidePanel rightPanel = new FSidePanel(FSidePanel.Side.RIGHT);

  /** 中央页签栏。 */
  private final FTabBar tabBar = new FTabBar();

  /** 状态栏。 */
  private final FStatusBar statusBar = new FStatusBar();

  /** 会话正文（消息列 + 空态 + 滚动）。 */
  private final ConversationView conversation = new ConversationView();

  /**
   * 搭工作台（生产路径：没有会话，显示空态）。
   */
  public Workbench() {
    this(null);
  }

  /**
   * 搭工作台，可选装预览 fixture。
   *
   * @param preview {@code standard} / {@code long}；其他值为空态
   */
  public Workbench(String preview) {
    getStyleClass().add("fx-workbench");

    VBox center = buildCenter();
    HBox main = new HBox(leftBar, leftPanel, center, rightPanel, rightBar);
    HBox.setHgrow(center, Priority.ALWAYS);
    VBox.setVgrow(main, Priority.ALWAYS);

    getChildren().addAll(main, statusBar);

    initActivityBars();
    showLeftPanel(PANEL_WORKSPACE);
    initRightPanel();
    initStatusBar();
    applyPreview(preview);
  }

  /**
   * 中央区：页签栏 → 会话区 → 输入器（原型 {@code .center} 的三段）。
   *
   * @return 中央列
   */
  private VBox buildCenter() {
    tabBar.addTab(new FTabItem("session", I18n.get(I18nKeys.SESSIONS_NEW)));

    conversation.showEmpty(emptyState(I18n.get(I18nKeys.CONVERSATION_EMPTY_TITLE),
        I18n.get(I18nKeys.CONVERSATION_EMPTY_BODY, I18n.get(I18nKeys.APP_NAME))));
    VBox.setVgrow(conversation, Priority.ALWAYS);

    VBox center = new VBox(tabBar, conversation, buildComposer());
    center.getStyleClass().add("fx-center");
    return center;
  }

  /**
   * 输入器：输入区 + 操作行（原型 {@code .composer}）。
   *
   * <p>
   * 只有排版，没有发送逻辑：会话服务接上后再接 Enter / IME / Send ↔ Stop。
   * </p>
   *
   * @return 输入器
   */
  private Node buildComposer() {
    FTextArea input = new FTextArea();
    input.setPromptText(I18n.get(I18nKeys.COMPOSER_PLACEHOLDER, I18n.get(I18nKeys.APP_NAME)));
    input.autoGrow(52, 200);
    input.borderless();

    Label hint = new Label(I18n.get(I18nKeys.COMPOSER_HINT));
    hint.getStyleClass().add("fx-composer-hint");

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    FButton send = FButton.of(I18n.get(I18nKeys.COMPOSER_SEND), FButton.Variant.PRIMARY);
    send.setDisable(true);

    HBox bar = new HBox(hint, spacer, send);
    bar.getStyleClass().add("fx-composer-bar");

    VBox composer = new VBox(input, bar);
    composer.getStyleClass().add("fx-composer");
    composer.setMaxWidth(840);

    // 输入器与消息列同宽（840），外层负责居中与底部留白（原型 .composer-wrap）
    StackPane wrap = new StackPane(composer);
    wrap.getStyleClass().add("fx-composer-wrap");
    return wrap;
  }

  /**
   * 空态：图标 + 标题 + 一句说明，垂直居中（原型 {@code .empty}）。
   *
   * @param title 标题
   * @param body  说明
   * @return 空态节点
   */
  private Node emptyState(String title, String body) {
    SVGPath icon = new SVGPath();
    icon.setContent("M2 2 h12 a1 1 0 0 1 1 1 v8 a1 1 0 0 1 -1 1 h-7 l-3.2 3 v-3 h-1.8 "
        + "a1 1 0 0 1 -1 -1 v-8 a1 1 0 0 1 1 -1 z");
    icon.getStyleClass().add("fx-empty-icon");

    Label titleLabel = new Label(title);
    titleLabel.getStyleClass().add("fx-empty-title");

    Label bodyLabel = new Label(body);
    bodyLabel.getStyleClass().add("fx-empty-body");
    bodyLabel.setWrapText(true);

    VBox box = new VBox(icon, titleLabel, bodyLabel);
    box.getStyleClass().add("fx-empty");
    box.setAlignment(Pos.CENTER);
    return box;
  }

  /**
   * 活动栏：左栏两个面板入口 + 底部设置，右栏一个源码管理入口。
   */
  private void initActivityBars() {
    leftBar.addItem(PANEL_WORKSPACE, icon(ICON_FOLDER), I18n.get(I18nKeys.ACTIVITY_WORKSPACE));
    leftBar.addItem(PANEL_SESSIONS, icon(ICON_SESSION), I18n.get(I18nKeys.ACTIVITY_SESSIONS));
    leftBar.addBottomItem(ITEM_SETTINGS, icon("M8 5.2 a2.8 2.8 0 1 0 0 5.6 a2.8 2.8 0 1 0 0 -5.6 z "
        + "M8 1.5 v1.6 M8 12.9 v1.6 M1.5 8 h1.6 M12.9 8 h1.6"), I18n.get(I18nKeys.ACTIVITY_SETTINGS));
    leftBar.setOnSelected(id -> {
      // 设置页还没做（下一步），先不让它把左栏切走，否则点一下界面就空掉
      if (!ITEM_SETTINGS.equals(id)) {
        showLeftPanel(id);
      }
    });

    rightBar.addItem(PANEL_GIT, icon("M5 3.5 a1.5 1.5 0 1 0 0 3 a1.5 1.5 0 1 0 0 -3 z "
        + "M11 9.5 a1.5 1.5 0 1 0 0 3 a1.5 1.5 0 1 0 0 -3 z M5 6.5 v5 a1.5 1.5 0 0 0 1.5 1.5 h3"),
        I18n.get(I18nKeys.ACTIVITY_GIT));
    rightBar.setOnSelected(id -> rightPanel.setCollapsed(!rightPanel.isCollapsed()));
  }

  /**
   * 切左面板：标题、内容、展开一次改完（原型里同一时刻只有一个左面板）。
   *
   * @param id 面板 id
   */
  private void showLeftPanel(String id) {
    leftPanel.setCollapsed(false);
    if (PANEL_SESSIONS.equals(id)) {
      leftPanel.setTitle(I18n.get(I18nKeys.SESSIONS_TITLE));
      // 新建入口在面板头的 +，空态不再放第二个按钮（原型 #no-sessions）
      leftPanel.setContent(panelEmpty(ICON_SESSION,
          I18n.get(I18nKeys.SESSIONS_EMPTY_TITLE), I18n.get(I18nKeys.SESSIONS_EMPTY_BODY)));
      return;
    }
    leftPanel.setTitle(I18n.get(I18nKeys.WORKSPACE_TITLE));
    // Open folder 等打开目录的流程接上再放按钮：不放点了没反应的入口（原型 #no-project）
    leftPanel.setContent(panelEmpty(ICON_FOLDER,
        I18n.get(I18nKeys.WORKSPACE_EMPTY_TITLE), I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY)));
  }

  /**
   * 面板空态：图标 + 标题 + 一句说明，整体居中（原型 {@code .panel-empty}）。
   *
   * <p>
   * 左面板只有 256 宽，所以不用大图标大标题：图标 24、标题 13、说明 12 且限宽 196，
   * 避免在窄栏里折成四五行的「墙」。
   * </p>
   *
   * @param iconPath SVG 路径
   * @param title    标题
   * @param body     说明
   * @return 空态节点
   */
  private Node panelEmpty(String iconPath, String title, String body) {
    Node icon = icon(iconPath);
    icon.getStyleClass().add("fx-panel-empty-icon");

    Label titleLabel = new Label(title);
    titleLabel.getStyleClass().add("fx-panel-empty-title");

    Label bodyLabel = new Label(body);
    bodyLabel.getStyleClass().add("fx-panel-empty-body");
    bodyLabel.setWrapText(true);
    bodyLabel.setMaxWidth(196);

    VBox box = new VBox(icon, titleLabel, bodyLabel);
    box.getStyleClass().add("fx-panel-empty");
    box.setAlignment(Pos.CENTER);
    return box;
  }

  /**
   * 预览入口：把 fixture 装进会话正文。生产启动不经过这里。
   *
   * @param preview 预览场景名
   */
  private void applyPreview(String preview) {
    if ("standard".equals(preview)) {
      conversation.setItems(PreviewFixtures.standard());
    } else if ("long".equals(preview)) {
      conversation.setItems(PreviewFixtures.longThread());
    }
  }

  /**
   * 状态栏：左侧一句状态，右侧环境信息。
   */
  private void initStatusBar() {
    statusBar.setStatus(FStatusBar.Status.READY, I18n.get(I18nKeys.STATUS_NO_PROJECT));
    Label env = new Label("JavaFX 27");
    env.getStyleClass().add("fx-status-env");
    statusBar.addRight(env);
    rightPanel.setCollapsed(true);
  }

  /**
   * 造一个描边图标。
   *
   * <p>
   * 颜色不写死：{@code .fx-activity-icon} 一类的样式类按主题给描边色。
   * </p>
   *
   * @param pathData SVG 路径
   * @return 图标节点
   */
  private Node icon(String pathData) {
    SVGPath icon = new SVGPath();
    icon.setContent(pathData);
    icon.getStyleClass().add("fx-activity-icon");
    icon.setStrokeWidth(1.4);
    // 描边型图标必须清掉填充：SVGPath 默认填黑，不清就是一团黑方块（样式类名写错时也会这样）
    icon.setFill(Color.TRANSPARENT);
    return icon;
  }

  /**
   * 右面板内容：源码管理的空态。接 Git 服务前先挂空态，避免面板一片空白。
   */
  private void initRightPanel() {
    rightPanel.setTitle(I18n.get(I18nKeys.GIT_TITLE));
    rightPanel.setContent(panelEmpty("M5 3.5 a1.5 1.5 0 1 0 0 3 a1.5 1.5 0 1 0 0 -3 z "
        + "M11 9.5 a1.5 1.5 0 1 0 0 3 a1.5 1.5 0 1 0 0 -3 z M5 6.5 v5 a1.5 1.5 0 0 0 1.5 1.5 h3",
        I18n.get(I18nKeys.GIT_NO_REPO), ""));
    rightPanel.setCollapsed(true);
  }
}
