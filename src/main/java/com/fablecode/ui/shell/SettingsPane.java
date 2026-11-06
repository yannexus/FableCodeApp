package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FBadge;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FField;
import com.fablecode.ui.components.FKeyValueList;
import com.fablecode.ui.components.FModal;
import com.fablecode.ui.components.FNavList;
import com.fablecode.ui.components.FRadioDot;
import com.fablecode.ui.components.FScrollPane;
import com.fablecode.ui.components.FSegmentedControl;
import com.fablecode.ui.components.FSwitch;
import com.fablecode.ui.components.FTextField;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.Agent;
import java.util.List;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 设置页签（原型 {@code .settings-view}）：左侧分区导航 + 右侧 Agents / Logging / About。
 *
 * <p>
 * 三种分区共用同一套「标题 + 说明 + 配置行 + 设置行 + 页脚」排版。Agents 的只读、脏、校验、
 * 空列表四个状态都在这里落地；校验态会用 {@link FModal} 叠在宿主窗口上。
 * </p>
 */
public final class SettingsPane extends HBox {

  /** Agents 分区 id。 */
  public static final String PANE_AGENTS = "agents";

  /** Logging 分区 id。 */
  public static final String PANE_LOGGING = "logging";

  /** About 分区 id。 */
  public static final String PANE_ABOUT = "about";

  /** 分区导航。 */
  private final FNavList nav = new FNavList();

  /** 内容滚动。 */
  private final FScrollPane scroll = new FScrollPane();

  /** 三个分区页。 */
  private final VBox agentsPage;

  /** 日志分区页。 */
  private final VBox loggingPage;

  /** 关于分区页。 */
  private final VBox aboutPage;

  /** Agents 表格。 */
  private final VBox agentTable = new VBox();

  /** Agents 空态。 */
  private final VBox agentEmpty = new VBox();

  /** Agents 工具栏。 */
  private final HBox agentToolbar = new HBox(6);

  /** 只读横幅。 */
  private final HBox readonlyBanner = new HBox(8);

  /** 未保存提示（Agents 页专用）。 */
  private Label unsaved;

  /** 保存按钮（Agents 页专用）。 */
  private FButton saveAgents;

  /** 配置来源徽标。 */
  private final FBadge sourceBadge = FBadge.of(I18n.get(I18nKeys.UI_SETTINGS_CONFIG_USER),
      FBadge.Variant.USER);

  /** 打开配置按钮。 */
  private final FButton openConfig = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_OPEN))
      .size(FButton.Size.MINI);

  /** Agent 开关（只读时统一禁用）。 */
  private final List<FSwitch> switches = new java.util.ArrayList<>();

  /** 当前状态。 */
  private String agentsState = "normal";

  /** 当前分区。 */
  private String pane = PANE_AGENTS;

  /** 程序化切换分区时抑制导航回调。 */
  private boolean syncingNav;

  /**
   * 构造。
   *
   * @param agents      Agent 配置
   * @param configPath  配置文件展示路径
   * @param logPath     日志目录展示路径
   */
  public SettingsPane(List<Agent> agents, String configPath, String logPath) {
    getStyleClass().add("fx-settings");

    nav.getStyleClass().add("fx-settings-nav");
    nav.addSection(I18n.get(I18nKeys.UI_SETTINGS_NAV_TITLE));
    nav.addItem(PANE_AGENTS, I18n.get(I18nKeys.UI_SETTINGS_NAV_AGENTS));
    nav.addItem(PANE_LOGGING, I18n.get(I18nKeys.UI_SETTINGS_NAV_LOGGING));
    nav.addItem(PANE_ABOUT, I18n.get(I18nKeys.UI_SETTINGS_NAV_ABOUT));

    agentsPage = buildAgents(agents, configPath);
    loggingPage = buildLogging(logPath);
    aboutPage = buildAbout(configPath, logPath);

    VBox content = new VBox(agentsPage, loggingPage, aboutPage);
    content.getStyleClass().add("fx-settings-body");
    VBox wrap = new VBox(content);
    wrap.getStyleClass().add("fx-settings-content-wrap");
    wrap.setAlignment(Pos.TOP_CENTER);
    wrap.setFillWidth(false);
    VBox.setVgrow(wrap, Priority.ALWAYS);
    scroll.content(wrap).fitToWidth(true).verticalOnly();
    scroll.getStyleClass().add("fx-settings-scroll");
    VBox.setVgrow(scroll, Priority.ALWAYS);

    nav.setOnSelected(name -> {
      if (syncingNav) {
        return;
      }
      pane = name;
      showPane(name);
    });
    nav.select(PANE_AGENTS);
    showPane(PANE_AGENTS);

    getChildren().addAll(nav, scroll);
    HBox.setHgrow(scroll, Priority.ALWAYS);
  }

  /**
   * Agents 分区。
   */
  private VBox buildAgents(List<Agent> agents, String configPath) {
    VBox page = new VBox();
    page.getStyleClass().add("fx-settings-inner");
    page.setPrefWidth(840);
    page.setMaxWidth(840);

    Node config = configRow(LucideIcon.Glyph.FILE, configPath, sourceBadge,
        mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RELOAD)), openConfig);
    VBox.setMargin(config, new javafx.geometry.Insets(16, 0, 0, 0));
    page.getChildren().addAll(
        heading(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_TITLE), I18n.get(I18nKeys.UI_SETTINGS_AGENTS_DESC)),
        config);

    readonlyBanner.getStyleClass().add("fx-readonly-banner");
    readonlyBanner.setAlignment(Pos.CENTER_LEFT);
    readonlyBanner.setVisible(false);
    readonlyBanner.setManaged(false);
    Label lock = new Label();
    lock.setGraphic(LucideIcon.create(LucideIcon.Glyph.LOCK, 14, "fx-readonly-icon"));
    Label bannerText = new Label(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_READONLY, "C:\\FableCode\\acp"));
    bannerText.setWrapText(true);
    bannerText.getStyleClass().add("fx-readonly-text");
    readonlyBanner.getChildren().addAll(lock, bannerText);
    page.getChildren().add(readonlyBanner);

    buildAgentTable(agents);
    page.getChildren().add(agentTable);

    agentEmpty.getStyleClass().add("fx-agent-empty");
    Label emptyTitle = new Label(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_EMPTY_TITLE));
    emptyTitle.getStyleClass().add("fx-agent-empty-title");
    Label emptyBody = new Label(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_EMPTY_BODY));
    emptyBody.getStyleClass().add("fx-agent-empty-body");
    emptyBody.setWrapText(true);
    agentEmpty.getChildren().addAll(emptyTitle, emptyBody);
    agentEmpty.setVisible(false);
    agentEmpty.setManaged(false);
    page.getChildren().add(agentEmpty);

    agentToolbar.getStyleClass().add("fx-settings-toolbar");
    agentToolbar.getChildren().addAll(
        mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_ADD)),
        mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_EDIT)),
        mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_DELETE)),
        mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_SET_DEFAULT)),
        mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK)));
    page.getChildren().add(agentToolbar);

    page.getChildren().add(foot(true));
    return page;
  }

  /**
   * Agents 表格：表头 + 行（名称 / ID / Endpoint / Default / Enabled）。
   */
  private void buildAgentTable(List<Agent> agents) {
    agentTable.getStyleClass().add("fx-agent-table");

    HBox header = new HBox();
    header.getStyleClass().add("fx-agent-head");
    header.setAlignment(Pos.CENTER_LEFT);
    header.getChildren().addAll(
        cell(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_COL_NAME), true, 0),
        cell(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_COL_ID), true, 140),
        cell(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_COL_ENDPOINT), true, 0),
        cell(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_COL_DEFAULT), true, 72),
        cell(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_COL_ENABLED), true, 72));
    agentTable.getChildren().add(header);

    boolean first = true;
    for (Agent agent : agents) {
      agentTable.getChildren().add(agentRow(agent, first));
      first = false;
    }
  }

  /**
   * 一行 Agent。
   */
  private Node agentRow(Agent agent, boolean selected) {
    Label name = new Label(agent.name());
    name.getStyleClass().add("fx-agent-cell");
    HBox.setHgrow(name, Priority.ALWAYS);
    name.setMaxWidth(Double.MAX_VALUE);

    Label id = new Label(agent.id());
    id.getStyleClass().addAll("fx-agent-cell", "fx-agent-mono");
    id.setMinWidth(140);
    id.setPrefWidth(140);

    Label endpoint = new Label(agent.endpoint());
    endpoint.getStyleClass().addAll("fx-agent-cell", "fx-agent-mono");
    HBox.setHgrow(endpoint, Priority.ALWAYS);
    endpoint.setMaxWidth(Double.MAX_VALUE);

    FRadioDot radio = FRadioDot.of(agent.isDefault());
    HBox def = new HBox(radio);
    def.setMinWidth(72);
    def.setPrefWidth(72);
    def.setAlignment(Pos.CENTER_LEFT);

    FSwitch toggle = new FSwitch();
    toggle.setSelected(agent.enabled());
    switches.add(toggle);
    HBox enabled = new HBox(toggle);
    enabled.setMinWidth(72);
    enabled.setPrefWidth(72);
    enabled.setAlignment(Pos.CENTER_LEFT);

    HBox row = new HBox(name, id, endpoint, def, enabled);
    row.getStyleClass().add("fx-agent-row");
    if (selected) {
      row.getStyleClass().add("fx-agent-row-selected");
    }
    row.setAlignment(Pos.CENTER_LEFT);
    return row;
  }

  /**
   * Logging 分区。
   */
  private VBox buildLogging(String logPath) {
    VBox page = new VBox();
    page.getStyleClass().add("fx-settings-inner");
    page.setPrefWidth(840);
    page.setMaxWidth(840);

    page.getChildren().add(heading(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_TITLE),
        I18n.get(I18nKeys.UI_SETTINGS_LOGGING_DESC)));

    VBox now = section(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_NOW));
    FSegmentedControl level = new FSegmentedControl(
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_ERROR),
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_WARN),
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_INFO),
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_DEBUG));
    level.setSelectedIndex(2);
    now.getChildren().addAll(
        setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_LEVEL),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_LEVEL_DESC), level, true, false),
        setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ACP_LEVEL),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ACP_LEVEL_DESC),
            new FSegmentedControl(I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_OFF),
                I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_INFO),
                I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_DEBUG)), false, false),
        setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_BUFFER),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_BUFFER_DESC),
            new FTextField("2000").mono(), false, true));
    page.getChildren().add(now);

    VBox next = section(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_RESTART));
    FSwitch protocol = new FSwitch();
    FSwitch content = new FSwitch();
    FTextField days = new FTextField("14").mono();
    days.setMaxWidth(64);
    FTextField size = new FTextField("20").mono();
    size.setMaxWidth(64);
    HBox rotation = new HBox(6, unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_KEEP)), days,
        unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_DAYS)), size,
        unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_MB)));
    rotation.setAlignment(Pos.CENTER_LEFT);
    next.getChildren().addAll(
        setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_PROTOCOL),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_PROTOCOL_DESC), protocol, true, false),
        setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_CONTENT),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_CONTENT_DESC), content, false, false),
        setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ROTATION),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ROTATION_DESC), rotation, false, true));
    page.getChildren().add(next);

    FBadge muted = FBadge.of(I18n.get(I18nKeys.UI_SETTINGS_CONFIG_USER), FBadge.Variant.USER);
    Node logConfig = configRow(LucideIcon.Glyph.FOLDER, logPath, muted,
        mini(I18n.get(I18nKeys.UI_COMMON_COPY_PATH)),
        mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_OPEN)));
    VBox.setMargin(logConfig, new javafx.geometry.Insets(16, 0, 0, 0));
    page.getChildren().add(logConfig);

    HBox toolbar = new HBox(6);
    toolbar.getStyleClass().add("fx-settings-toolbar");
    toolbar.getChildren().add(mini(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_OPEN_DIR)));
    page.getChildren().add(toolbar);

    page.getChildren().add(foot(false));
    return page;
  }

  /**
   * About 分区。
   */
  private VBox buildAbout(String configPath, String logPath) {
    VBox page = new VBox();
    page.getStyleClass().add("fx-settings-inner");
    page.setPrefWidth(840);
    page.setMaxWidth(840);
    page.getChildren().add(heading(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_TITLE),
        I18n.get(I18nKeys.UI_SETTINGS_ABOUT_DESC)));

    FKeyValueList facts = new FKeyValueList();
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_VERSION), "0.1.0");
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_RUNTIME), "Java 25.0.1 \u00b7 Eclipse Adoptium");
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_PLATFORM), "Windows 11 \u00b7 x86_64");
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_CONFIG), configPath, true);
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LOGS), logPath, true);
    HBox language = new HBox(8,
        new Label(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LANGUAGE_VALUE)),
        FBadge.of(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_READONLY), FBadge.Variant.MUTED));
    language.setAlignment(Pos.CENTER_LEFT);
    facts.addNode(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LANGUAGE), language);
    page.getChildren().add(facts);

    VBox licenses = section(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LICENSES));
    FKeyValueList list = new FKeyValueList();
    list.add("Lucide", "Icons \u00b7 ISC");
    list.add("Jackson", "2.22.4 \u00b7 Apache-2.0");
    list.add("JUnit", "5.14.4 \u00b7 EPL-2.0");
    list.add("JavaFX", "27 \u00b7 GPL-2.0");
    licenses.getChildren().add(list);
    page.getChildren().add(licenses);

    Label legal = new Label(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_FOOT_NOTE));
    legal.getStyleClass().add("fx-settings-legal");
    HBox footer = new HBox(legal);
    footer.getStyleClass().add("fx-settings-foot");
    footer.setAlignment(Pos.CENTER_RIGHT);
    page.getChildren().add(footer);
    return page;
  }

  /**
   * 页脚：未保存提示 + 说明 + 取消 / 保存。
   */
  private HBox foot(boolean agents) {
    Label unsavedLabel = new Label(I18n.get(I18nKeys.UI_SETTINGS_UNSAVED));
    unsavedLabel.getStyleClass().add("fx-settings-unsaved");
    unsavedLabel.setVisible(false);
    unsavedLabel.setManaged(false);

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    Label legal = new Label(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_FOOT_NOTE));
    legal.getStyleClass().add("fx-settings-legal");

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_CANCEL)).size(FButton.Size.NORMAL);
    FButton save = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_SAVE), FButton.Variant.PRIMARY)
        .size(FButton.Size.NORMAL);
    save.setDisable(true);
    save.setOnAction(event -> {
      unsavedLabel.setVisible(false);
      unsavedLabel.setManaged(false);
      save.setDisable(true);
    });
    cancel.setOnAction(event -> {
      unsavedLabel.setVisible(false);
      unsavedLabel.setManaged(false);
      save.setDisable(true);
    });

    if (agents) {
      unsaved = unsavedLabel;
      saveAgents = save;
    }

    HBox foot = new HBox(8, unsavedLabel, spacer, legal, cancel, save);
    foot.getStyleClass().add("fx-settings-foot");
    foot.setAlignment(Pos.CENTER_LEFT);
    return foot;
  }

  /**
   * 分区标题 + 说明。
   */
  private static Node heading(String title, String description) {
    Label titleLabel = new Label(title);
    titleLabel.getStyleClass().add("fx-settings-title");
    Label desc = new Label(description);
    desc.getStyleClass().add("fx-settings-desc");
    desc.setWrapText(true);
    VBox box = new VBox(4, titleLabel, desc);
    return box;
  }

  /**
   * 配置行：图标 + 路径 + 徽标 + 动作。
   */
  private static Node configRow(LucideIcon.Glyph glyph, String path, Node badge, Node... actions) {
    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    Label pathLabel = new Label(path);
    pathLabel.getStyleClass().add("fx-config-path");
    pathLabel.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(pathLabel, Priority.ALWAYS);
    HBox row = new HBox(8,
        LucideIcon.create(glyph, 14, "fx-config-icon"), pathLabel, badge, spacer);
    row.getChildren().addAll(actions);
    row.getStyleClass().add("fx-config-row");
    row.setAlignment(Pos.CENTER_LEFT);
    return row;
  }

  /**
   * 设置分区容器。
   */
  private static VBox section(String title) {
    Label label = new Label(title);
    label.getStyleClass().add("fx-settings-section-title");
    VBox box = new VBox();
    box.getStyleClass().add("fx-settings-section");
    box.getChildren().add(label);
    return box;
  }

  /**
   * 一行设置：左说明 + 右控件。
   */
  private static Node setRow(String title, String description, Node control, boolean first,
                             boolean last) {
    Label titleLabel = new Label(title);
    titleLabel.getStyleClass().add("fx-set-row-title");
    Label desc = new Label(description);
    desc.getStyleClass().add("fx-set-row-desc");
    desc.setWrapText(true);
    VBox labels = new VBox(2, titleLabel, desc);
    HBox.setHgrow(labels, Priority.ALWAYS);

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);
    // 960 宽时右侧控件会被按比例压缩，分段控件只剩「E… W… I… De…」。
    // 控件是固定文案的可交互元素，宽度不足由左侧可换行的说明承担（UI_DESIGN §3 降级规则）。
    if (control instanceof Region region) {
      region.setMinWidth(Region.USE_PREF_SIZE);
    }
    HBox row = new HBox(16, labels, spacer, control);
    row.getStyleClass().add("fx-set-row");
    if (first) {
      row.getStyleClass().add("fx-set-row-first");
    }
    if (last) {
      row.getStyleClass().add("fx-set-row-last");
    }
    row.setAlignment(Pos.CENTER_LEFT);
    return row;
  }

  /**
   * 说明单位。
   */
  private static Label unit(String text) {
    Label label = new Label(text);
    label.getStyleClass().add("fx-set-row-unit");
    return label;
  }

  /**
   * 表头 / 行单元格的宽度。
   */
  private static Label cell(String text, boolean header, double width) {
    Label label = new Label(text);
    label.getStyleClass().add(header ? "fx-agent-head-cell" : "fx-agent-cell");
    if (width > 0) {
      label.setMinWidth(width);
      label.setPrefWidth(width);
    } else {
      HBox.setHgrow(label, Priority.ALWAYS);
      label.setMaxWidth(Double.MAX_VALUE);
    }
    return label;
  }

  /**
   * 小号工具按钮。
   */
  private static FButton mini(String text) {
    return FButton.of(text).size(FButton.Size.MINI);
  }

  /**
   * 切分区。
   *
   * @param name 分区 id
   */
  public void showPane(String name) {
    pane = name;
    boolean agents = PANE_AGENTS.equals(name);
    boolean logging = PANE_LOGGING.equals(name);
    agentsPage.setVisible(agents);
    agentsPage.setManaged(agents);
    loggingPage.setVisible(logging);
    loggingPage.setManaged(logging);
    aboutPage.setVisible(!agents && !logging);
    aboutPage.setManaged(!agents && !logging);
    syncingNav = true;
    try {
      nav.select(name);
    } finally {
      syncingNav = false;
    }
    scroll.setVvalue(0);
  }

  /**
   * 当前分区。
   *
   * @return 分区 id
   */
  public String pane() {
    return pane;
  }

  /**
   * 设置 Agents 状态：normal / readonly / dirty / invalid / empty。
   *
   * @param state 状态
   */
  public void setAgentsState(String state) {
    agentsState = state == null || state.isBlank() ? "normal" : state;
    boolean readOnly = "readonly".equals(agentsState);
    boolean empty = "empty".equals(agentsState);
    boolean dirty = "dirty".equals(agentsState) || "invalid".equals(agentsState);

    readonlyBanner.setVisible(readOnly);
    readonlyBanner.setManaged(readOnly);
    agentTable.setVisible(!empty);
    agentTable.setManaged(!empty);
    agentEmpty.setVisible(empty);
    agentEmpty.setManaged(empty);

    for (Node node : agentToolbar.getChildren()) {
      node.setDisable(readOnly);
    }
    for (FSwitch toggle : switches) {
      toggle.setDisable(readOnly);
    }

    sourceBadge.setText(I18n.get(readOnly
        ? I18nKeys.UI_SETTINGS_CONFIG_READONLY : I18nKeys.UI_SETTINGS_CONFIG_USER));
    sourceBadge.variant(readOnly ? FBadge.Variant.MUTED : FBadge.Variant.USER);
    openConfig.setText(I18n.get(readOnly
        ? I18nKeys.UI_SETTINGS_AGENTS_COPY_PATH : I18nKeys.UI_SETTINGS_AGENTS_OPEN));

    unsaved.setVisible(dirty);
    unsaved.setManaged(dirty);
    saveAgents.setDisable(!dirty || readOnly);
  }

  /**
   * 当前 Agents 状态。
   *
   * @return 状态名
   */
  public String agentsState() {
    return agentsState;
  }

  /**
   * 校验态弹窗（原型 settings-invalid）：弹窗保持打开、输入保留、错误显示在字段下方。
   *
   * @param host 弹窗宿主
   */
  public void showAgentEditInvalid(StackPane host) {
    FTextField id = new FTextField("").mono();
    id.error(true);
    FField idField = FField.of(I18n.get(I18nKeys.UI_AGENT_EDIT_ID), id)
        .required(true)
        .error("ID is required.");

    FTextField name = new FTextField("OpenCode").mono();
    FField nameField = FField.of(I18n.get(I18nKeys.UI_AGENT_EDIT_NAME), name);

    FTextField command = new FTextField("opencode").mono();
    FField commandField = FField.of(I18n.get(I18nKeys.UI_AGENT_EDIT_COMMAND), command)
        .hint(I18n.get(I18nKeys.UI_AGENT_EDIT_COMMAND_HINT));

    FTextField args = new FTextField("acp").mono();
    FField argsField = FField.of(I18n.get(I18nKeys.UI_AGENT_EDIT_ARGS), args)
        .hint(I18n.get(I18nKeys.UI_AGENT_EDIT_ARGS_HINT));

    FSwitch enabled = new FSwitch();
    enabled.setSelected(true);
    HBox enabledRow = new HBox(8, enabled, new Label(I18n.get(I18nKeys.UI_AGENT_EDIT_ENABLED)));
    enabledRow.setAlignment(Pos.CENTER_LEFT);

    VBox content = new VBox(10, idField, nameField, commandField, argsField, enabledRow);

    FModal modal = FModal.of(I18n.get(I18nKeys.UI_AGENT_EDIT_TITLE),
        I18n.get(I18nKeys.UI_AGENT_EDIT_SUBTITLE)).size(FModal.Size.MEDIUM);
    modal.setContent(content);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_CANCEL));
    cancel.setOnAction(event -> modal.hide());
    FButton add = FButton.of(I18n.get(I18nKeys.UI_AGENT_EDIT_SAVE), FButton.Variant.PRIMARY);
    modal.addAction(cancel);
    modal.addAction(add);
    modal.show(host);
  }

  /**
   * 设置分区状态文案（状态栏用）。
   *
   * @return 分区显示名
   */
  public String paneLabel() {
    return switch (pane) {
      case PANE_LOGGING -> I18n.get(I18nKeys.UI_SETTINGS_NAV_LOGGING);
      case PANE_ABOUT -> I18n.get(I18nKeys.UI_SETTINGS_NAV_ABOUT);
      default -> I18n.get(I18nKeys.UI_SETTINGS_NAV_AGENTS);
    };
  }
}
