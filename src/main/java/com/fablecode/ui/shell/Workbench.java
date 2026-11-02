package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FActivityBar;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FDrawer;
import com.fablecode.ui.components.FSidePanel;
import com.fablecode.ui.components.FStatusBar;
import com.fablecode.ui.components.FTabBar;
import com.fablecode.ui.components.FTabItem;
import com.fablecode.ui.components.FTextArea;
import com.fablecode.ui.conversation.ConversationView;
import com.fablecode.ui.icon.LucideIcon;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.Map;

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

  /** 抽屉页签 id：活动。 */
  private static final String DRAWER_ICON_ACTIVITY = "activity";

  /** 抽屉页签 id：输出。 */
  private static final String DRAWER_ICON_OUTPUT = "output";

  /** 抽屉页签 id：日志。 */
  private static final String DRAWER_ICON_LOGS = "logs";

  /** 状态栏按钮的 {@code .on} 样式类（原型 .sb-btn.on）。 */
  private static final String STATUS_ON = "on";

  /** 状态栏按钮图标边长（原型 .sb-btn svg 13）。 */
  private static final double STATUS_ICON_SIZE = 13;

  /** 抽屉内图标边长（原型 .dtab svg 14）。 */
  private static final double DRAWER_ICON_SIZE = 14;

  /** 活动栏图标边长（原型 .act-btn svg 20）。 */
  private static final double ACTIVITY_ICON = 20;

  /** 面板空态图标边长（原型 .panel-empty .pe-ic 24）。 */
  private static final double PANEL_ICON = 24;

  /** 会话空态图标边长（原型 .empty .e-ic svg 28）。 */
  private static final double EMPTY_ICON = 28;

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

  /** 底部抽屉（原型 .drawer：200 高，默认折叠＝完全隐藏，由状态栏 Logs 打开）。 */
  private final FDrawer drawer = new FDrawer();

  /** 抽屉各页签的内容（切页签只换内容，不重建）。 */
  private final Map<String, Node> drawerPanes = new LinkedHashMap<>();

  /** 抽屉当前页签 id（原型 {@code switchTab} 的状态）。 */
  private String activeDrawerTab = DRAWER_ICON_ACTIVITY;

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
    // 中央区的 pref 归零：它的宽度永远等于「剩余空间」，pref 不参与分配。
    // 不归零的话会话正文（ScrollPane fitToWidth + TextFlow）会把 pref 撑到当前分配宽度（实测 1083），
    // HBox 于是判定总 pref 超宽、开始按比例收缩所有子项 —— 左右面板跟着变窄（HB-031）。
    center.setPrefWidth(0);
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

    VBox center = new VBox(tabBar, conversation, buildComposer(), buildDrawer());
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
   * 底部抽屉：三个页签 + 折叠按钮（原型 {@code .drawer}）。
   *
   * <p>
   * 折叠态按原型 {@code .drawer.collapsed{display:none}}——完全隐藏，不是留一条标签条；
   * 入口是状态栏的 {@code Logs} 按钮（原型 {@code .sb-btn}），所以这里默认折叠、不占高度。
   * </p>
   *
   * @return 抽屉节点
   */
  private Node buildDrawer() {
    drawer.addTab(DRAWER_ICON_ACTIVITY, I18n.get(I18nKeys.DRAWER_ACTIVITY),
        lucide(LucideIcon.Glyph.CLOCK, DRAWER_ICON_SIZE, "fx-drawer-tab-icon"));
    drawer.addTab(DRAWER_ICON_OUTPUT, I18n.get(I18nKeys.DRAWER_OUTPUT),
        lucide(LucideIcon.Glyph.TERMINAL, DRAWER_ICON_SIZE, "fx-drawer-tab-icon"));
    drawer.addTab(DRAWER_ICON_LOGS, I18n.get(I18nKeys.DRAWER_LOGS),
        lucide(LucideIcon.Glyph.SCROLL, DRAWER_ICON_SIZE, "fx-drawer-tab-icon"));

    com.fablecode.ui.components.FIconButton collapse = new com.fablecode.ui.components.FIconButton(
        lucide(LucideIcon.Glyph.CHEVRON_DOWN, DRAWER_ICON_SIZE, "fx-activity-icon"),
        com.fablecode.ui.components.FIconButton.Size.TOOL);
    collapse.tooltip(I18n.get(I18nKeys.DRAWER_COLLAPSE));
    collapse.setOnAction(event -> drawer.setCollapsed(true));
    drawer.tools().getChildren().add(collapse);

    drawerPanes.put(DRAWER_ICON_ACTIVITY, drawerEmpty(I18n.get(I18nKeys.DRAWER_ACTIVITY_EMPTY)));
    drawerPanes.put(DRAWER_ICON_OUTPUT, drawerEmpty(I18n.get(I18nKeys.DRAWER_OUTPUT_EMPTY)));
    drawerPanes.put(DRAWER_ICON_LOGS, drawerEmpty(I18n.get(I18nKeys.DRAWER_LOGS_EMPTY)));

    drawer.setOnTabSelected(id -> {
      activeDrawerTab = id;
      drawer.setContent(drawerPanes.get(id));
    });
    drawer.tabStrip().select(DRAWER_ICON_ACTIVITY);
    drawer.setContent(drawerPanes.get(DRAWER_ICON_ACTIVITY));
    drawer.setCollapsed(true);
    return drawer;
  }

  /**
   * 状态栏内联按钮（原型 {@code .sb-btn}）。
   *
   * <p>
   * 取值全部照 CSS 原文：高 20 / 字号 11.5（{@link FButton.Size#TINY}）、图标 13、
   * 图标与文字间距 5、左右内边距 7、圆角 4、常态无底无边、悬停出 {@code --raised} 底。
   * 字号只能靠尺寸档：{@code FButton.applySize} 把字号写成行内样式，CSS 盖不住（HB-027）。
   * </p>
   *
   * @param glyph  图标
   * @param text   文案
   * @param action 点击动作
   * @return 按钮
   */
  private FButton statusButton(LucideIcon.Glyph glyph, String text, Runnable action) {
    FButton button = FButton.of(text, FButton.Variant.BARE)
        .icon(lucide(glyph, STATUS_ICON_SIZE, "fx-status-icon"))
        .size(FButton.Size.TINY);
    button.getStyleClass().add("fx-status-btn");
    button.setOnAction(event -> action.run());
    return button;
  }

  /**
   * 切换状态栏按钮的 {@code .on}（选中）态。
   *
   * @param button 按钮
   * @param on     是否选中
   */
  private void setOn(FButton button, boolean on) {
    if (on) {
      if (!button.getStyleClass().contains(STATUS_ON)) {
        button.getStyleClass().add(STATUS_ON);
      }
    } else {
      button.getStyleClass().remove(STATUS_ON);
    }
  }

  /**
   * 开合抽屉（原型 {@code setDrawer(tab|null)}）。
   *
   * @param open {@code true} 打开并停在上次用的页签，{@code false} 折叠
   */
  private void setDrawerOpen(boolean open) {
    if (!open) {
      drawer.setCollapsed(true);
      return;
    }
    openDrawer(activeDrawerTab);
  }

  /**
   * 打开抽屉并切到指定页签（状态栏 Logs / Activity 入口用）。
   *
   * @param id 页签 id
   */
  private void openDrawer(String id) {
    activeDrawerTab = id;
    drawer.tabStrip().select(id);
    drawer.setContent(drawerPanes.get(id));
    drawer.setCollapsed(false);
  }

  /**
   * 抽屉空态一行（原型 {@code .drawer-empty}）。
   *
   * @param text 文案
   * @return 节点
   */
  private Node drawerEmpty(String text) {
    Label label = new Label(text);
    label.getStyleClass().add("fx-drawer-empty");
    label.setWrapText(true);
    VBox box = new VBox(label);
    box.getStyleClass().add("fx-drawer-pane");
    return box;
  }

  /**
   * 空态：图标 + 标题 + 一句说明，垂直居中（原型 {@code .empty}）。
   *
   * @param title 标题
   * @param body  说明
   * @return 空态节点
   */
  private Node emptyState(String title, String body) {
    Node icon = lucide(LucideIcon.Glyph.MESSAGE, EMPTY_ICON, "fx-empty-icon");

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
    leftBar.addItem(PANEL_WORKSPACE, lucide(LucideIcon.Glyph.FOLDER, ACTIVITY_ICON),
        I18n.get(I18nKeys.ACTIVITY_WORKSPACE));
    leftBar.addItem(PANEL_SESSIONS, lucide(LucideIcon.Glyph.MESSAGE, ACTIVITY_ICON),
        I18n.get(I18nKeys.ACTIVITY_SESSIONS));
    leftBar.addBottomItem(ITEM_SETTINGS, lucide(LucideIcon.Glyph.SETTINGS, ACTIVITY_ICON),
        I18n.get(I18nKeys.ACTIVITY_SETTINGS));
    leftBar.setOnSelected(id -> {
      // 设置页还没做（下一步），先不让它把左栏切走，否则点一下界面就空掉
      if (!ITEM_SETTINGS.equals(id)) {
        showLeftPanel(id);
      }
    });

    rightBar.addItem(PANEL_GIT, lucide(LucideIcon.Glyph.GIT, ACTIVITY_ICON),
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
      leftPanel.setContent(panelEmpty(LucideIcon.Glyph.MESSAGE,
          I18n.get(I18nKeys.SESSIONS_EMPTY_TITLE), I18n.get(I18nKeys.SESSIONS_EMPTY_BODY)));
      return;
    }
    leftPanel.setTitle(I18n.get(I18nKeys.WORKSPACE_TITLE));
    // Open folder 等打开目录的流程接上再放按钮：不放点了没反应的入口（原型 #no-project）
    leftPanel.setContent(panelEmpty(LucideIcon.Glyph.FOLDER,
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
   * @param glyph 图标
   * @param title 标题
   * @param body  说明
   * @return 空态节点
   */
  private Node panelEmpty(LucideIcon.Glyph glyph, String title, String body) {
    Node icon = lucide(glyph, PANEL_ICON, "fx-panel-empty-icon");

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
    // 右侧活动栏默认收起（原型 §3.2），要看右栏选中态必须显式展开
    if ("git".equals(preview)) {
      rightPanel.setCollapsed(false);
    }
    // 抽屉默认折叠（原型 .drawer.collapsed{display:none}）；要看它得显式展开
    if ("standard".equals(preview) || "drawer".equals(preview)) {
      fillDrawerPreview();
    }
    if ("drawer".equals(preview)) {
      openDrawer(DRAWER_ICON_ACTIVITY);
    }
  }

  /**
   * 预览：把抽屉三个页签填成原型 {@code #standard} 的内容。
   *
   * <p>只在 {@code -Dfablecode.preview} 下调用；生产启动抽屉保持空态（真实数据在阶段 B 接）。</p>
   */
  private void fillDrawerPreview() {
    VBox activity = new VBox();
    activity.getStyleClass().add("fx-drawer-pane");
    activity.getChildren().addAll(
        activityRow("10:24:03", LucideIcon.Glyph.CHECK_CIRCLE, "fx-act-ok", "Read",
            "src/main/java/com/fablecode/ui/ChatPanel.java", "0.4s"),
        activityRow("10:24:05", LucideIcon.Glyph.CHECK_CIRCLE, "fx-act-ok", "Edit",
            "src/main/java/com/fablecode/acp/AcpClient.java", "1.1s"),
        activityRow("10:24:08", LucideIcon.Glyph.CHECK_CIRCLE, "fx-act-ok", "Run",
            "mvn -q -DskipTests compile", "12.4s"),
        activityRow("10:24:21", LucideIcon.Glyph.ALERT_CIRCLE, "fx-act-fail", "Run",
            "mvn -q -DskipTests compile", "0.9s"));
    drawerPanes.put(DRAWER_ICON_ACTIVITY, activity);

    Label note = new Label(I18n.get(I18nKeys.DRAWER_OUTPUT_NOTE));
    note.getStyleClass().add("fx-drawer-note");
    note.setWrapText(true);
    Label output = new Label("[opencode] warn  MCP server \"filesystem\" did not respond within 5000ms\n"
        + "[opencode] info  retrying model request (1/3)\n"
        + "[opencode] error process exited with code 1\n"
        + "[opencode] hint  check the model key configured by the CLI");
    output.getStyleClass().add("fx-drawer-output");
    VBox outputPane = new VBox(note, output);
    outputPane.getStyleClass().add("fx-drawer-pane");
    drawerPanes.put(DRAWER_ICON_OUTPUT, outputPane);

    VBox logs = new VBox();
    logs.getStyleClass().add("fx-drawer-pane");
    logs.getChildren().addAll(
        logRow("10:24:03.412", "INFO", "[acp]", "session/prompt id=7 status=started"),
        logRow("10:24:03.418", "DEBUG", "[acp]", "session/update agent_message_chunk"),
        logRow("10:24:08.120", "INFO", "[process]", "spawn command=mvn args=6 pid=24155"),
        logRow("10:24:20.114", "ERROR", "[agent-stderr]", "process exited with code 1"),
        logRow("10:24:21.004", "INFO", "[audit]", "acp.cancel promptId=7 decision=sent"));
    drawerPanes.put(DRAWER_ICON_LOGS, logs);
  }

  /**
   * 抽屉活动行（原型 {@code .act-line}）。
   *
   * @param time    时间
   * @param glyph   状态图标
   * @param state   状态样式类
   * @param tool    工具名
   * @param arg     参数（路径 / 命令）
   * @param duration 耗时
   * @return 行节点
   */
  private Node activityRow(String time, LucideIcon.Glyph glyph, String state, String tool,
      String arg, String duration) {
    Label timeLabel = new Label(time);
    timeLabel.getStyleClass().add("fx-act-time");

    Label toolLabel = new Label(tool);
    toolLabel.getStyleClass().add("fx-act-tool");

    Label argLabel = new Label(arg);
    argLabel.getStyleClass().add("fx-act-arg");
    HBox.setHgrow(argLabel, Priority.ALWAYS);
    argLabel.setMaxWidth(Double.MAX_VALUE);

    Label durationLabel = new Label(duration);
    durationLabel.getStyleClass().add("fx-act-dur");

    HBox row = new HBox(timeLabel, lucide(glyph, 13, state), toolLabel, argLabel, durationLabel);
    row.getStyleClass().add("fx-act-line");
    row.setAlignment(Pos.CENTER_LEFT);
    return row;
  }

  /**
   * 抽屉日志行（原型 {@code .log-line}）。
   *
   * @param time    时间戳
   * @param level   级别
   * @param channel 通道
   * @param message 消息
   * @return 行节点
   */
  private Node logRow(String time, String level, String channel, String message) {
    Label timeLabel = new Label(time);
    timeLabel.getStyleClass().add("fx-log-time");
    Label levelLabel = new Label(level);
    levelLabel.getStyleClass().add("fx-log-level");
    Label channelLabel = new Label(channel);
    channelLabel.getStyleClass().add("fx-log-channel");
    Label messageLabel = new Label(message);
    messageLabel.getStyleClass().add("fx-log-msg");
    HBox row = new HBox(timeLabel, levelLabel, channelLabel, messageLabel);
    row.getStyleClass().add("fx-log-line");
    row.setAlignment(Pos.CENTER_LEFT);
    return row;
  }

  /**
   * 状态栏：左侧一句状态，右侧环境信息。
   */
  private void initStatusBar() {
    statusBar.setStatus(FStatusBar.Status.READY, I18n.get(I18nKeys.STATUS_NO_PROJECT));

    // 原型 .statusbar 右侧三个 .sb-btn：Logs / Activity / Git（图标 13 + gap 5 + 高 20 + 字号 11.5）。
    // 三者行为照原型 js/04-shell.js：Logs＝打开抽屉并切到 Logs；Activity＝开合抽屉（开时停在 Activity）；
    // Git＝开合右侧源码管理面板。
    FButton logs = statusButton(LucideIcon.Glyph.SCROLL, I18n.get(I18nKeys.UI_STATUS_LOGS),
        () -> openDrawer(DRAWER_ICON_LOGS));
    FButton activity = statusButton(LucideIcon.Glyph.CLOCK, I18n.get(I18nKeys.UI_STATUS_ACTIVITY),
        () -> setDrawerOpen(drawer.isCollapsed()));
    FButton git = statusButton(LucideIcon.Glyph.GIT, I18n.get(I18nKeys.UI_STATUS_GIT),
        () -> rightPanel.setCollapsed(!rightPanel.isCollapsed()));

    // .on 态跟「真实可见性」走，不跟点击动作走：别处关掉面板时按钮不能还亮着
    // （原型 setDrawer / setPanelRight 也是只读可见性去 toggle .on）。
    drawer.collapsedProperty().addListener((obs, oldValue, collapsed) ->
        setOn(activity, !collapsed));
    rightPanel.collapsedProperty().addListener((obs, oldValue, collapsed) ->
        setOn(git, !collapsed));
    setOn(activity, !drawer.isCollapsed());
    setOn(git, !rightPanel.isCollapsed());
    statusBar.addRight(logs, activity, git);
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
  private Node lucide(LucideIcon.Glyph glyph, double size) {
    return lucide(glyph, size, "fx-activity-icon");
  }

  /**
   * 造一个 Lucide 图标（几何照抄原型 sprite，颜色由样式类决定）。
   *
   * @param glyph 图标
   * @param size  边长
   * @param style 形状上的样式类
   * @return 图标节点
   */
  private Node lucide(LucideIcon.Glyph glyph, double size, String style) {
    return LucideIcon.create(glyph, size, style);
  }

  /**
   * 右面板内容：源码管理的空态。接 Git 服务前先挂空态，避免面板一片空白。
   */
  private void initRightPanel() {
    rightPanel.setTitle(I18n.get(I18nKeys.GIT_TITLE));
    rightPanel.setContent(panelEmpty(LucideIcon.Glyph.GIT, I18n.get(I18nKeys.GIT_NO_REPO), ""));
    rightPanel.setCollapsed(true);
  }
}
