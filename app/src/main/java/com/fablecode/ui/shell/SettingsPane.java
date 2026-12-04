package com.fablecode.ui.shell;

import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AgentProfile;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.settings.AppSettings;
import com.fablecode.ui.font.FontCatalog;
import com.fablecode.ui.font.SessionFontStyles;
import com.fableui.ui.components.FBadge;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FField;
import com.fableui.ui.components.FKeyValueList;
import com.fableui.ui.dialog.FMessageBox;
import com.fableui.ui.dialog.FxDialog;
import com.fableui.ui.components.FNavList;
import com.fableui.ui.components.FRadioDot;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FSegmentedControl;
import com.fableui.ui.components.FSelect;
import com.fableui.ui.components.FSwitch;
import com.fableui.ui.components.FTable;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.layout.FGrid;
import com.fableui.ui.layout.FFlex;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.Agent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.stage.FileChooser;

/**
 * 设置页签（原型 {@code .settings-view}）：左侧分区导航 + 右侧 Agents / Logging / Git / About。
 *
 * <p>
 * 四种分区共用同一套「标题 + 说明 + 配置行 + 设置行 + 页脚」排版。Agents 的只读、脏、校验、
 * 空列表四个状态都在这里落地；校验态会用 {@link FxDialog} 作为模态子窗口弹出。
 * </p>
 */
public final class SettingsPane extends HBox {

  /** Agents 分区 id。 */
  public static final String PANE_AGENTS = "agents";

  /** Logging 分区 id。 */
  public static final String PANE_LOGGING = "logging";

  /** Git 分区 id。 */
  public static final String PANE_GIT = "git";

  /** Appearance 分区 id。 */
  public static final String PANE_APPEARANCE = "appearance";

  /** About 分区 id。 */
  public static final String PANE_ABOUT = "about";

  /** 分区导航。 */
  private final FNavList nav = new FNavList();

  /** 内容滚动。 */
  private final FScrollPane scroll = new FScrollPane();

  /** 四个分区页。 */
  private final VBox agentsPage;

  /** 日志分区页。 */
  private final VBox loggingPage;

  /** Git 分区页。 */
  private final VBox gitPage;

  /** Appearance 分区页。 */
  private final VBox appearancePage;

  /** 关于分区页。 */
  private final VBox aboutPage;

  /** Agents 表格（外框 + 列网格 + 可调列宽，原型 .agent-table）。 */
  private final FTable<Agent> agentTable = new FTable<>();

  /** Agents 空态。 */
  private final VBox agentEmpty = new VBox();

  /** Agents 工具栏。 */
  private final FFlex agentToolbar = FFlex.row().gap(6);

  /** Check command 结果行（图标 + 文案，默认隐藏）。 */
  private final FFlex agentCheckResult = FFlex.row().gap(6).align(FFlex.Align.CENTER);

  /** Check command 结果文案。 */
  private final Label agentCheckText = new Label();

  /** 只读横幅。 */
  private final FFlex readonlyBanner = FFlex.row().gap(8).align(FFlex.Align.CENTER);

  /** 未保存提示（Agents 页专用）。 */
  private Label unsaved;

  /** 保存按钮（Agents 页专用）。 */
  private FButton saveAgents;

  /** Logging 页：级别分段。 */
  private FSegmentedControl loggingLevel;

  /** Logging 页：ACP 通道级别。 */
  private FSegmentedControl loggingAcpLevel;

  /** Logging 页：UI 缓冲行数。 */
  private FTextField loggingBuffer;

  /** Logging 页：记录协议报文。 */
  private FSwitch loggingPayload;

  /** Logging 页：记录用户内容。 */
  private FSwitch loggingContent;

  /** Logging 页：保留天数。 */
  private FTextField loggingDays;

  /** Logging 页：单文件大小。 */
  private FTextField loggingSize;

  /** Logging 页：未保存提示。 */
  private Label loggingUnsaved;

  /** Logging 页：保存按钮。 */
  private FButton loggingSave;

  /** Logging 页当前值（不含未暴露的字段）。 */
  private AppSettings.Logging loggingValue = AppSettings.Logging.defaults();

  /** Logging 保存回调；返回 false 表示落盘失败。 */
  private java.util.function.Predicate<AppSettings.Logging> loggingSaver;

  /** 回填控件时抑制脏标记。 */
  private boolean loggingSilent;

  /** Git 页：自动刷新开关。 */
  private FSwitch gitEnabled;

  /** Git 页：刷新间隔（秒）。 */
  private FTextField gitInterval;

  /** Git 页：Agent 任务中允许切换分支开关。 */
  private FSwitch gitAllowSwitch;

  /** Git 页：未保存提示。 */
  private Label gitUnsaved;

  /** Git 页：保存失败提示。 */
  private Label gitError;

  /** Git 页：保存按钮。 */
  private FButton gitSave;

  /** Git 页当前值。 */
  private AppSettings.Git gitValue = AppSettings.Git.defaults();

  /** Git 保存回调；返回 false 表示落盘失败。 */
  private java.util.function.Predicate<AppSettings.Git> gitSaver;

  /** 回填 Git 控件时抑制脏标记。 */
  private boolean gitSilent;

  /** Appearance 页：正文字体。 */
  private FSelect<FontCatalog.Family> bodyFont;

  /** Appearance 页：正文字号。 */
  private FTextField bodySize;

  /** Appearance 页：等宽字体。 */
  private FSelect<FontCatalog.Family> monoFont;

  /** Appearance 页：等宽字号。 */
  private FTextField monoSize;

  /** Appearance 页：字体平滑（Gray / LCD）。 */
  private FSegmentedControl smoothing;

  /** Appearance 页：字体过滤输入。 */
  private FTextField fontFilter;

  /** Appearance 页：预览容器。 */
  private VBox fontPreview;

  /** Appearance 页：未保存提示。 */
  private Label fontsUnsaved;

  /** Appearance 页：错误提示。 */
  private Label fontsError;

  /** Appearance 页：保存按钮。 */
  private FButton fontsSave;

  /** Appearance 页当前值（最近一次保存或载入）。 */
  private AppSettings.Fonts fontsValue = AppSettings.Fonts.defaults();

  /** Appearance 保存回调；返回 false 表示落盘失败。 */
  private Predicate<AppSettings.Fonts> fontSaver;

  /** 回填字体控件时抑制脏标记。 */
  private boolean fontsSilent;

  /** 全量字体选项（含系统默认项）。 */
  private List<FontCatalog.Family> allFamilies = List.of();

  /** 系统默认项：空族名表示沿用原有字体栈。 */
  private static final FontCatalog.Family DEFAULT_FAMILY = new FontCatalog.Family("", false);

  /** Agents 页：命令行解释器路径（只读展示，由文件选择框写入）。 */
  private FTextField commandRunnerField;

  /** Agents 页：解释器保存失败提示。 */
  private Label commandRunnerError;

  /** 命令行解释器保存回调；返回 false 表示落盘失败。 */
  private java.util.function.Predicate<String> commandRunnerSaver;

  /** 最近一次成功保存的 Shell runner；Cancel 与未保存判断都以它为准。 */
  private String savedCommandRunner = "";

  /** 配置来源徽标。 */
  private final FBadge sourceBadge = FBadge.of(I18n.get(I18nKeys.UI_SETTINGS_CONFIG_USER),
      FBadge.Variant.USER);

  /** 打开配置按钮。 */
  private final FButton openConfig = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_OPEN))
      .buttonHeight(24);

  /** Agent 开关（只读时统一禁用）。 */
  private final List<FSwitch> switches = new java.util.ArrayList<>();

  /** 每行的 Default 单选钮（id → 圆点）；切换默认时统一刷新选中态。 */
  private final java.util.Map<String, FRadioDot> radios = new java.util.LinkedHashMap<>();

  /** 编辑中的配置草稿（真源）：开关 / 单选 / 增删改都改它，表格行是它的投影。 */
  private AcpConfig draft = new AcpConfig(1, "", List.of());

  /** 最近一次成功保存（或重新载入）的配置，Cancel 用它回退。 */
  private AcpConfig saved = new AcpConfig(1, "", List.of());

  /** 保存回调；预览场景为 {@code null}（不落盘，只清状态）。 */
  private AgentSaver saver;

  /** 回读磁盘回调；返回 {@code null} 表示失败。 */
  private java.util.function.Supplier<AcpConfig> reloader;

  /** 模态弹窗的压暗层（工作台覆盖层）；没注入时退化成「父节点」，只压暗所在页签。 */
  private StackPane modalHost;

  /** 保存结果错误提示（Agents 页脚，危险色）。 */
  private Label errorLabel;

  /** 页脚的 Reload 按钮。 */
  private FButton reloadButton;

  /**
   * 保存回调：把草稿写进 {@code acp/acp.json}。
   *
   * <p>返回冲突时不落盘，由设置页弹 Overwrite / Reload / Cancel（UI_DESIGN §9.3）。</p>
   */
  public interface AgentSaver {

    /**
     * 保存草稿。
     *
     * @param draft     编辑中的完整配置（含增删改后的 profile 列表）
     * @param overwrite {@code true} 表示忽略 mtime 冲突直接覆盖
     * @return 保存结果
     */
    SaveOutcome save(AcpConfig draft, boolean overwrite);
  }

  /** 保存结果。 */
  public enum SaveOutcome {
    /** 已写入。 */
    SAVED,
    /** 文件被外部修改。 */
    CONFLICT,
    /** 校验或写入失败。 */
    FAILED
  }

  /** 当前状态。 */
  private String agentsState = "normal";

  /** 当前分区。 */
  private String pane = PANE_AGENTS;

  /** 程序化切换分区时抑制导航回调。 */
  private boolean syncingNav;

  /** 分区变化回调：状态栏据此跟随当前分区。 */
  private Runnable onPaneChanged = () -> { };

  /**
   * 构造。
   *
   * @param config      Agent 配置（编辑草稿的起点）
   * @param configPath  配置文件展示路径
   * @param logPath     日志目录展示路径
   */
  public SettingsPane(AcpConfig config, String configPath, String logPath) {
    getStyleClass().add("fx-settings");

    nav.getStyleClass().add("fx-settings-nav");
    nav.addSection(I18n.get(I18nKeys.UI_SETTINGS_NAV_TITLE));
    nav.addItem(PANE_APPEARANCE, I18n.get(I18nKeys.UI_SETTINGS_NAV_APPEARANCE));
    nav.addItem(PANE_AGENTS, I18n.get(I18nKeys.UI_SETTINGS_NAV_AGENTS));
    nav.addItem(PANE_LOGGING, I18n.get(I18nKeys.UI_SETTINGS_NAV_LOGGING));
    nav.addItem(PANE_GIT, I18n.get(I18nKeys.UI_SETTINGS_NAV_GIT));
    nav.addItem(PANE_ABOUT, I18n.get(I18nKeys.UI_SETTINGS_NAV_ABOUT));

    agentsPage = buildAgents(config, configPath);
    appearancePage = buildAppearance();
    loggingPage = buildLogging(logPath);
    gitPage = buildGit();
    aboutPage = buildAbout(configPath, logPath);

    VBox content = new VBox(appearancePage, agentsPage, loggingPage, gitPage, aboutPage);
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
      showPane(name);
    });
    nav.select(PANE_APPEARANCE);
    showPane(PANE_APPEARANCE);

    getChildren().addAll(nav, scroll);
    HBox.setHgrow(scroll, Priority.ALWAYS);
  }

  /**
   * Agents 分区。
   */
  private VBox buildAgents(AcpConfig config, String configPath) {
    VBox page = new VBox();
    page.getStyleClass().add("fx-settings-inner");
    page.setPrefWidth(840);
    page.setMaxWidth(840);

    reloadButton = mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RELOAD));
    reloadButton.setOnAction(event -> reloadFromDisk());
    Node configCard = configRow(LucideIcon.Glyph.FILE, configPath, sourceBadge, reloadButton, openConfig);
    VBox.setMargin(configCard, new javafx.geometry.Insets(16, 0, 0, 0));
    page.getChildren().addAll(
        heading(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_TITLE), I18n.get(I18nKeys.UI_SETTINGS_AGENTS_DESC)),
        configCard);

    readonlyBanner.getStyleClass().add("fx-readonly-banner");
    readonlyBanner.setVisible(false);
    readonlyBanner.setManaged(false);
    Label lock = new Label();
    lock.setGraphic(LucideIcon.create(LucideIcon.Glyph.LOCK, 14, "fx-readonly-icon"));
    Label bannerText = new Label(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_READONLY,
        parentDirectory(configPath)));
    bannerText.setWrapText(true);
    bannerText.getStyleClass().add("fx-readonly-text");
    readonlyBanner.getChildren().addAll(lock, bannerText);
    // 原型 .readonly-banner{margin-top:10px}
    VBox.setMargin(readonlyBanner, new javafx.geometry.Insets(10, 0, 0, 0));
    page.getChildren().add(readonlyBanner);

    buildAgentTable();
    // 原型 .agent-table-wrap{margin-top:16px}
    VBox.setMargin(agentTable, new javafx.geometry.Insets(16, 0, 0, 0));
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

    // 表格与空态都就位后再装草稿：refreshRows 会按配置里的条目数决定显示哪个
    applyConfig(config);

    agentToolbar.getStyleClass().add("fx-settings-toolbar");
    FButton addButton = mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_ADD));
    addButton.setOnAction(event -> addAgent());
    FButton editButton = mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_EDIT));
    editButton.setOnAction(event -> editAgent());
    FButton deleteButton = mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_DELETE));
    deleteButton.setOnAction(event -> deleteAgent());
    FButton defaultButton = mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_SET_DEFAULT));
    defaultButton.setOnAction(event -> {
      Agent row = agentTable.selectedItem();
      if (row == null) {
        showError(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_SELECT_FIRST));
      } else {
        selectDefault(row.id());
      }
    });
    FButton checkButton = mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK));
    checkButton.setOnAction(event -> checkSelectedCommand());
    agentToolbar.getChildren().addAll(addButton, editButton, deleteButton, defaultButton, checkButton);
    page.getChildren().add(agentToolbar);

    // 原型 .check-result{margin-top:5px}：结果行紧贴工具栏下方，默认不占布局。
    agentCheckText.getStyleClass().add("fx-check-result-text");
    agentCheckResult.getStyleClass().add("fx-check-result");
    agentCheckResult.setVisible(false);
    agentCheckResult.setManaged(false);
    VBox.setMargin(agentCheckResult, new javafx.geometry.Insets(5, 0, 0, 0));
    page.getChildren().add(agentCheckResult);
    // 换选中行后上一次探测结果不再对应当前 Agent，先收起。
    agentTable.selectedItemProperty().addListener((obs, oldValue, value) -> hideAgentCheckResult());

    // 原型 .settings-foot{margin-top:16px}：JavaFX 没有 -fx-margin，
    // 用 VBox 布局约束把整个节点（含 border-top 横线）下移 16px；
    // 改成 -fx-padding 只会拉大「线 → 内容」，横线本身不会动。
    buildCommandRunnerSection(page);

    VBox agentsFoot = foot(PANE_AGENTS);
    VBox.setMargin(agentsFoot, new javafx.geometry.Insets(16, 0, 0, 0));
    page.getChildren().add(agentsFoot);
    return page;
  }

  /**
   * 命令行解释器分区：路径只读展示，靠文件选择框写入。
   *
   * <p>解释器只在 Agent 命令是脚本、且脚本里拆不出真实 exe 时才用得上
   * （见 {@code PlatformCommandResolver}）；可执行文件与 npm 批处理壳都直接起 exe，
   * 不经过任何 shell。</p>
   */
  private void buildCommandRunnerSection(VBox page) {
    VBox section = section(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER_SECTION));

    commandRunnerField = new FTextField("").mono();
    commandRunnerField.setEditable(false);
    commandRunnerField.setPrefWidth(300);
    commandRunnerField.setPromptText(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER_DEFAULT));

    FButton browse = mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER_BROWSE));
    browse.setOnAction(event -> chooseCommandRunner());
    FButton clear = mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER_CLEAR));
    clear.setOnAction(event -> stageCommandRunner(""));

    FFlex control = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    control.add(commandRunnerField, browse, clear);

    section.getChildren().add(setRow(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER),
        I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER_DESC), control, true, true));

    commandRunnerError = new Label();
    commandRunnerError.getStyleClass().add("fx-set-row-desc");
    commandRunnerError.setVisible(false);
    commandRunnerError.setManaged(false);
    section.getChildren().add(commandRunnerError);

    page.getChildren().add(section);
  }

  /**
   * 打开系统文件选择框挑选命令行解释器。
   */
  private void chooseCommandRunner() {
    FileChooser chooser = new FileChooser();
    chooser.setTitle(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER_CHOOSE));
    chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
        I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER_FILTER),
        "*.exe", "*.cmd", "*.bat", "*.com"));
    String current = commandRunnerField == null ? "" : commandRunnerField.getText();
    if (!current.isBlank()) {
      try {
        java.nio.file.Path parent = java.nio.file.Path.of(current).getParent();
        if (parent != null && java.nio.file.Files.isDirectory(parent)) {
          chooser.setInitialDirectory(parent.toFile());
        }
      } catch (RuntimeException e) {
        // 路径不可用时用系统默认目录，不影响选择。
      }
    }
    java.io.File chosen = chooser.showOpenDialog(getScene() == null ? null : getScene().getWindow());
    if (chosen == null) {
      return;
    }
    stageCommandRunner(chosen.getAbsolutePath());
  }

  /**
   * 暂存命令行解释器路径；真正落盘由页脚 {@code Save changes} 统一完成。
   *
   * @param value 解释器路径；空串表示用平台默认
   */
  void stageCommandRunner(String value) {
    String next = value == null ? "" : value.trim();
    if (commandRunnerField != null) {
      commandRunnerField.setText(next);
    }
    hideRunnerError();
    // 与 Agent 草稿共用同一套未保存提示；改回已保存值时不会误点亮 Save。
    markDirty();
  }

  /**
   * 回填命令行解释器路径。
   *
   * @param value 解释器路径；空串表示用平台默认
   */
  public void setCommandRunner(String value) {
    if (commandRunnerField == null) {
      return;
    }
    String next = value == null ? "" : value.trim();
    savedCommandRunner = next;
    commandRunnerField.setText(next);
    commandRunnerField.setPromptText(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER_DEFAULT));
    hideRunnerError();
  }

  /**
   * 当前编辑中的命令行解释器路径。
   *
   * @return 路径；空串表示平台默认
   */
  String runnerValue() {
    if (commandRunnerField == null || commandRunnerField.getText() == null) {
      return "";
    }
    return commandRunnerField.getText().trim();
  }

  /**
   * 当前是否有未保存改动（Agent 草稿或 Shell runner）。
   *
   * @return true 表示页脚 Save 可用
   */
  boolean hasUnsavedChanges() {
    return saveAgents != null && !saveAgents.isDisable();
  }

  /**
   * 把草稿里的 Shell runner 落盘。
   *
   * @return false 表示写盘失败（分区下方已就地报错）
   */
  private boolean persistCommandRunner() {
    String runner = runnerValue();
    if (runner.equals(savedCommandRunner)) {
      return true;
    }
    if (commandRunnerSaver == null) {
      savedCommandRunner = runner;
      hideRunnerError();
      return true;
    }
    if (!commandRunnerSaver.test(runner)) {
      showRunnerError();
      return false;
    }
    savedCommandRunner = runner;
    hideRunnerError();
    return true;
  }

  /** 在 Shell runner 分区下方显示保存失败。 */
  private void showRunnerError() {
    if (commandRunnerError == null) {
      return;
    }
    commandRunnerError.setText(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER_SAVE_FAILED));
    commandRunnerError.setVisible(true);
    commandRunnerError.setManaged(true);
  }

  /** 收起 Shell runner 分区的错误行。 */
  private void hideRunnerError() {
    if (commandRunnerError == null) {
      return;
    }
    commandRunnerError.setText("");
    commandRunnerError.setVisible(false);
    commandRunnerError.setManaged(false);
  }

  /**
   * 设置命令行解释器保存回调。
   *
   * @param handler 回调；返回 false 表示落盘失败
   */
  public void setCommandRunnerSaver(java.util.function.Predicate<String> handler) {
    commandRunnerSaver = handler;
  }

  /**
   * Agents 表格：五列（名称 / ID / Endpoint / Default / Enabled），列宽可调。
   *
   * <p>
   * 默认列宽取原型 `<colgroup>` 的 24 / 14 / 38 / 12 / 12（%）；末列没有把手。
   * 行可点选中，选中态是强调浅底（原型 `tr.on`）。
   * </p>
   */
  private void buildAgentTable() {
    FTable.Column<Agent> name = FTable.Column.text(
        I18n.get(I18nKeys.UI_SETTINGS_AGENTS_COL_NAME), 24, Agent::name);
    FTable.Column<Agent> id = FTable.Column.text(
        I18n.get(I18nKeys.UI_SETTINGS_AGENTS_COL_ID), 14, Agent::id).mono(true);
    FTable.Column<Agent> endpoint = FTable.Column.text(
        I18n.get(I18nKeys.UI_SETTINGS_AGENTS_COL_ENDPOINT), 38, Agent::endpoint).mono(true);
    FTable.Column<Agent> def = FTable.Column.node(
        I18n.get(I18nKeys.UI_SETTINGS_AGENTS_COL_DEFAULT), 12, agent -> {
          // 默认项单选：点谁谁成为 defaultAgent，同一时刻只有一个亮（保存后写入配置）
          FRadioDot radio = FRadioDot.of(agent.isDefault())
              .clickable(true)
              .onSelected(() -> selectDefault(agent.id()));
          radios.put(agent.id(), radio);
          FFlex box = FFlex.row().align(FFlex.Align.CENTER);
          box.add(radio);
          return box;
        });
    FTable.Column<Agent> enabled = FTable.Column.node(
        I18n.get(I18nKeys.UI_SETTINGS_AGENTS_COL_ENABLED), 12, agent -> {
          FSwitch toggle = new FSwitch();
          toggle.setSelected(agent.enabled());
          switches.add(toggle);
          // 只在用户拨动时改草稿：先 setSelected 再挂监听，装载不会误标脏
          toggle.selectedProperty().addListener((observable, was, now) -> setEnabled(agent.id(), now));
          FFlex box = FFlex.row().align(FFlex.Align.CENTER);
          box.add(toggle);
          return box;
        });
    // 列定义只能在构造时给一次：FTable 的列权重决定列宽，运行期不重建列
    agentTable.columns(name, id, endpoint, def, enabled);
  }

  /**
   * 装载配置并重置草稿快照（构造、Reload、Cancel 共用）：{@code saved} 与 {@code draft} 同时指向它。
   *
   * @param config 配置；{@code null} 视为空目录
   */
  private void applyConfig(AcpConfig config) {
    AcpConfig next = config == null ? new AcpConfig(1, "", List.of()) : config;
    saved = next;
    draft = next;
    refreshRows();
    clearError();
  }

  /**
   * 按草稿重建表格行（开关 / 单选 / 增删改都走这里）。
   *
   * <p>
   * 必须先清空 {@code switches} / {@code radios}：{@code FTable.setItems} 会重建单元格，
   * 工厂方法会把新节点重新登记进来，旧节点留着会被只读态误用。
   * </p>
   */
  private void refreshRows() {
    Agent selected = agentTable.selectedItem();
    String keep = selected == null ? "" : selected.id();
    List<Agent> rows = AgentCatalog.rowsOf(draft.agents(), draft.defaultAgent());
    switches.clear();
    radios.clear();
    agentTable.setItems(rows);
    if (!rows.isEmpty()) {
      Agent next = rows.stream().filter(row -> row.id().equals(keep)).findFirst().orElse(rows.get(0));
      agentTable.select(next);
    }
    syncEmptyState();
  }

  /**
   * 表格 / 空态互斥显示（删到最后一个 Agent 时切空态，加回来再切回表格）。
   */
  private void syncEmptyState() {
    boolean empty = draft.agents().isEmpty();
    agentTable.setVisible(!empty);
    agentTable.setManaged(!empty);
    agentEmpty.setVisible(empty);
    agentEmpty.setManaged(empty);
  }

  /**
   * 草稿里替换 / 追加一条 profile（按 id 定位，找不到就追加）。
   *
   * @param profile 新的定义
   * @param oldId   被替换的 id（新增时传 {@code null} 或与 {@code profile.id()} 相同）
   */
  private void putProfile(AgentProfile profile, String oldId) {
    List<AgentProfile> agents = new java.util.ArrayList<>(draft.agents());
    int index = -1;
    for (int i = 0; i < agents.size(); i++) {
      if (agents.get(i).id().equals(oldId == null ? profile.id() : oldId)) {
        index = i;
        break;
      }
    }
    if (index >= 0) {
      agents.set(index, profile);
    } else {
      agents.add(profile);
    }
    String nextDefault = draft.defaultAgent();
    // 改 id 时默认项要跟着走，否则保存会因「默认项不存在」被仓库打回
    if (oldId != null && oldId.equals(nextDefault)) {
      nextDefault = profile.id();
    }
    if (nextDefault == null || nextDefault.isBlank()) {
      nextDefault = profile.id();
    }
    draft = new AcpConfig(draft.version(), nextDefault, agents);
    refreshRows();
    markDirty();
  }

  /**
   * 删除草稿里的一条 profile；被删的正好是默认项时回退到第一个启用的条目。
   *
   * @param id Agent id
   */
  private void removeProfile(String id) {
    List<AgentProfile> agents = new java.util.ArrayList<>(draft.agents());
    agents.removeIf(profile -> profile.id().equals(id));
    String nextDefault = draft.defaultAgent();
    if (id.equals(nextDefault)) {
      nextDefault = agents.stream().filter(AgentProfile::isEnabled)
          .map(AgentProfile::id).findFirst()
          .orElse(agents.isEmpty() ? "" : agents.get(0).id());
    }
    draft = new AcpConfig(draft.version(), nextDefault, agents);
    refreshRows();
    markDirty();
  }

  /**
   * 改 Enabled（草稿）。
   */
  private void setEnabled(String id, boolean enabled) {
    if ("readonly".equals(agentsState)) {
      return;
    }
    for (AgentProfile profile : draft.agents()) {
      if (profile.id().equals(id)) {
        putProfile(new AgentProfile(profile.id(), profile.displayName(), profile.command(),
            profile.args(), enabled, profile.env()), id);
        return;
      }
    }
  }

  /**
   * 选默认 Agent（表格里的单选钮 / 工具栏 Set as default）。
   */
  private void selectDefault(String id) {
    if ("readonly".equals(agentsState) || id == null || id.isBlank()) {
      return;
    }
    draft = new AcpConfig(draft.version(), id, draft.agents());
    for (var entry : radios.entrySet()) {
      entry.getValue().setSelected(entry.getKey().equals(id));
    }
    markDirty();
  }

  /**
   * 工具栏 Add：弹编辑窗，保存后追加进草稿。
   */
  private void addAgent() {
    AgentEditDialog.show(hostStack(), null, draft.agents(),
        profile -> putProfile(profile, null));
  }

  /**
   * 工具栏 Edit：弹编辑窗，保存后替换草稿里的同名条目。
   */
  private void editAgent() {
    AgentProfile profile = selectedProfile();
    if (profile == null) {
      showError(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_SELECT_FIRST));
      return;
    }
    List<AgentProfile> siblings = draft.agents().stream()
        .filter(other -> !other.id().equals(profile.id())).toList();
    AgentEditDialog.show(hostStack(), profile, siblings,
        edited -> putProfile(edited, profile.id()));
  }

  /**
   * 工具栏 Delete：确认后从草稿移除（不立即落盘，仍需 Save）。
   */
  private void deleteAgent() {
    AgentProfile profile = selectedProfile();
    if (profile == null) {
      showError(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_SELECT_FIRST));
      return;
    }
    FMessageBox.of(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_DELETE_TITLE),
            I18n.get(I18nKeys.UI_SETTINGS_AGENTS_DELETE_BODY, profile.displayName()))
        .tone(FxDialog.Tone.DANGER)
        .confirmText(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_DELETE))
        .confirmVariant(FButton.Variant.DANGER)
        .show(hostStack(), result -> {
          if (result == FMessageBox.Result.CONFIRMED) {
            removeProfile(profile.id());
          }
        });
  }

  /**
   * 工具栏 Check command：在 PATH 上找一次，结果写进工具栏下方的结果行（不执行命令）。
   *
   * <p>原型 {@code .check-result}：成功用绿色 + 对勾，失败用危险色 + 警示；不改配置、不弹窗。</p>
   */
  private void checkSelectedCommand() {
    AgentProfile profile = selectedProfile();
    if (profile == null) {
      hideAgentCheckResult();
      showError(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_SELECT_FIRST));
      return;
    }
    String command = profile.command() == null ? "" : profile.command().trim();
    if (command.isEmpty()) {
      showAgentCheckResult(false, I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK_EMPTY));
      return;
    }
    clearError();
    var hit = com.fablecode.agent.AgentCommandResolver.resolve(command);
    if (hit.isPresent()) {
      showAgentCheckResult(true, I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK_OK, hit.get().toString()));
    } else {
      showAgentCheckResult(false, I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK_MISSING, command));
    }
  }

  /**
   * 显示 Check command 结果行。
   *
   * @param ok   {@code true} 表示在 PATH 上找到
   * @param text 结果文案
   */
  private void showAgentCheckResult(boolean ok, String text) {
    agentCheckText.setText(text);
    agentCheckResult.getStyleClass().removeAll("fx-check-result-ok", "fx-check-result-fail");
    agentCheckResult.getStyleClass().add(ok ? "fx-check-result-ok" : "fx-check-result-fail");
    Node icon = LucideIcon.create(ok ? LucideIcon.Glyph.CHECK_CIRCLE : LucideIcon.Glyph.ALERT_CIRCLE,
        12, "fx-check-result-icon");
    agentCheckResult.getChildren().setAll(icon, agentCheckText);
    agentCheckResult.setVisible(true);
    agentCheckResult.setManaged(true);
  }

  /**
   * 收起 Check command 结果行。
   */
  private void hideAgentCheckResult() {
    agentCheckResult.setVisible(false);
    agentCheckResult.setManaged(false);
    agentCheckResult.getChildren().clear();
  }

  /**
   * 当前选中的行对应的 profile；没有选中或行已消失时返回 {@code null}。
   */
  private AgentProfile selectedProfile() {
    Agent row = agentTable.selectedItem();
    if (row == null) {
      return null;
    }
    for (AgentProfile profile : draft.agents()) {
      if (profile.id().equals(row.id())) {
        return profile;
      }
    }
    return null;
  }

  /**
   * Appearance 分区：会话正文字体、代码字体、字号与实时预览。
   *
   * <p>列表同时包含随包分发的 JetBrains Mono 与当前系统字体；空族名代表沿用原有字体栈。
   * 字体族只列出 JavaFX 能解析的项，避免选中后在会话里静默回退。</p>
   */
  private VBox buildAppearance() {
    VBox page = new VBox();
    page.getStyleClass().add("fx-settings-inner");
    page.setPrefWidth(840);
    page.setMaxWidth(840);

    page.getChildren().add(heading(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_TITLE),
        I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_DESC)));

    allFamilies = new ArrayList<>();
    allFamilies.add(DEFAULT_FAMILY);
    allFamilies.addAll(FontCatalog.families());

    VBox text = section(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SECTION_FONTS));
    fontFilter = new FTextField();
    fontFilter.setPromptText(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SEARCH));
    fontFilter.setMaxWidth(320);
    bodyFont = fontSelect();
    monoFont = fontSelect();
    bodySize = new FTextField("13").mono();
    bodySize.setMaxWidth(58);
    monoSize = new FTextField("12.5").mono();
    monoSize.setMaxWidth(58);
    smoothing = new FSegmentedControl(
        I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SMOOTHING_GRAY),
        I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SMOOTHING_LCD));
    smoothing.setSelectedIndex(1);

    FontCatalog.Family defaultFamily = DEFAULT_FAMILY;
    bodyFont.select(defaultFamily);
    monoFont.select(defaultFamily);
    text.getChildren().addAll(
        setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SEARCH),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SEARCH_DESC), fontFilter, true, false),
        setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_BODY_FONT),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_BODY_FONT_DESC), bodyFont, false, false),
        setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_BODY_SIZE),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_BODY_SIZE_DESC),
            sizeControl(bodySize, AppSettings.Fonts.MIN_BODY_SIZE,
                AppSettings.Fonts.MAX_BODY_SIZE), false, false),
        setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_MONO_FONT),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_MONO_FONT_DESC), monoFont, false, false),
        setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_MONO_SIZE),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_MONO_SIZE_DESC),
            sizeControl(monoSize, AppSettings.Fonts.MIN_MONO_SIZE,
                AppSettings.Fonts.MAX_MONO_SIZE), false, false),
        setRow(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SMOOTHING),
            I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SMOOTHING_DESC), smoothing, false, true));
    page.getChildren().add(text);

    VBox previewSection = section(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_PREVIEW));
    Label previewDesc = new Label(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_PREVIEW_DESC));
    previewDesc.getStyleClass().add("fx-settings-desc");
    previewDesc.setWrapText(true);
    fontPreview = buildFontPreview();
    VBox.setMargin(fontPreview, new javafx.geometry.Insets(10, 0, 0, 0));
    previewSection.getChildren().addAll(previewDesc, fontPreview);
    page.getChildren().add(previewSection);
    fontPreview.sceneProperty().addListener((obs, old, scene) -> {
      if (scene != null) {
        updateFontPreview(fontDraft() == null ? fontsValue : fontDraft());
      }
    });

    fontFilter.textProperty().addListener((obs, old, value) -> applyFontFilter());
    wireFontDirty();

    VBox foot = foot(PANE_APPEARANCE);
    VBox.setMargin(foot, new javafx.geometry.Insets(16, 0, 0, 0));
    page.getChildren().add(foot);
    resetFontControls();
    return page;
  }

  /** 字体下拉：统一来源标注与展示宽度。 */
  private FSelect<FontCatalog.Family> fontSelect() {
    FSelect<FontCatalog.Family> select = new FSelect<FontCatalog.Family>()
        .setItems(allFamilies)
        .setTextProvider(this::fontFamilyLabel)
        .promptText(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_DEFAULT_FAMILY));
    select.setPrefWidth(300);
    select.setMaxWidth(300);
    return select;
  }

  /** 下拉项文案：族名 + Bundled / System。 */
  private String fontFamilyLabel(FontCatalog.Family family) {
    if (family == null || family.name() == null || family.name().isBlank()) {
      return I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_DEFAULT_FAMILY);
    }
    String source = I18n.get(family.bundled()
        ? I18nKeys.UI_SETTINGS_APPEARANCE_BUNDLED
        : I18nKeys.UI_SETTINGS_APPEARANCE_SYSTEM);
    return family.name() + "  \u00b7  " + source;
  }

  /** 按搜索词过滤两套列表，同时保留当前选中项，避免输入时选择被清空。 */
  private void applyFontFilter() {
    if (bodyFont == null || monoFont == null) {
      return;
    }
    List<FontCatalog.Family> filtered = new ArrayList<>();
    filtered.add(DEFAULT_FAMILY);
    String query = fontFilter == null ? "" : fontFilter.getText();
    for (FontCatalog.Family family : FontCatalog.filter(allFamilies, query)) {
      if (!family.name().isBlank() && !filtered.contains(family)) {
        filtered.add(family);
      }
    }
    addSelectedIfMissing(filtered, bodyFont.selected());
    addSelectedIfMissing(filtered, monoFont.selected());
    bodyFont.setItems(filtered);
    monoFont.setItems(filtered);
  }

  /** 当前选中项不在过滤结果时补回列表头部。 */
  private static void addSelectedIfMissing(List<FontCatalog.Family> list,
                                           FontCatalog.Family selected) {
    if (selected != null && !selected.name().isBlank() && !list.contains(selected)) {
      list.add(1, selected);
    }
  }

  /** 字号控件：减 / 输入 / 加 / 单位。 */
  private FFlex sizeControl(FTextField field, double min, double max) {
    FButton minus = mini("\u2212");
    minus.setOnAction(event -> nudgeSize(field, -0.5, min, max));
    FButton plus = mini("+");
    plus.setOnAction(event -> nudgeSize(field, 0.5, min, max));
    minus.setMinWidth(44);
    minus.setPrefWidth(44);
    plus.setMinWidth(44);
    plus.setPrefWidth(44);
    FFlex box = FFlex.row().gap(4).align(FFlex.Align.CENTER);
    box.add(minus, field, plus,
        unit(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_PX)));
    return box;
  }

  /** 按步进调整字号并夹到范围。 */
  private static void nudgeSize(FTextField field, double delta, double min, double max) {
    double value;
    try {
      value = Double.parseDouble(field.getText().trim());
    } catch (NumberFormatException error) {
      value = delta < 0 ? max : min;
    }
    value = Math.max(min, Math.min(max, value + delta));
    value = Math.round(value * 2) / 2.0;
    field.setText(sizeText(value));
  }

  /** 预览：正文 + 行内代码、表格、代码块、状态行、系统提示。 */
  private VBox buildFontPreview() {
    VBox preview = new VBox();
    preview.getStyleClass().add("fx-font-preview");
    preview.setSpacing(10);

    TextFlow paragraph = new TextFlow();
    paragraph.getStyleClass().add("f-message-paragraph");
    Text sample = new Text(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SAMPLE));
    sample.getStyleClass().add("f-message-text");
    Text cjk = new Text("  字体设置会立即影响所有已打开的会话。");
    cjk.getStyleClass().add("f-message-text");
    Text code = new Text(" AppSettings.Fonts ");
    code.getStyleClass().add("f-message-inline-code");
    Text tail = new Text("keeps prose and code independent.");
    tail.getStyleClass().add("f-message-text");
    paragraph.getChildren().addAll(sample, cjk, code, tail);

    VBox table = new VBox();
    table.getStyleClass().add("f-message-table");
    table.getChildren().addAll(
        fontTableRow(true, false, "File", "Kind", false),
        fontTableRow(false, true, "SettingsPane.java", "Java", true));

    Label codeLine = new Label("Font font = Font.font(\"JetBrains Mono\", 13);");
    codeLine.getStyleClass().add("f-code-text");
    VBox codeBlock = new VBox(codeLine);
    codeBlock.getStyleClass().add("f-code-block");
    codeBlock.setPadding(new javafx.geometry.Insets(10, 12, 10, 12));

    HBox status = new HBox(8);
    status.getStyleClass().addAll("f-status-row", "f-status-line");
    status.setAlignment(Pos.CENTER_LEFT);
    Label statusName = new Label("Read");
    statusName.getStyleClass().add("f-status-row-name");
    Label statusArg = new Label("SessionPane.java");
    statusArg.getStyleClass().add("f-status-row-argument");
    Label statusDetail = new Label("2.4 KB");
    statusDetail.getStyleClass().add("f-status-detail-text");
    status.getChildren().addAll(statusName, statusArg, statusDetail, FFlex.spacer());

    Label note = new Label("A font without CJK glyphs falls back per character.");
    note.getStyleClass().add("f-system-note-text");
    note.setWrapText(true);

    preview.getChildren().addAll(paragraph, table, codeBlock, status, note);
    return preview;
  }

  /** 预览表格行：单元格文字用 TextFlow，才能吃到 -fx-fill 字号样式。 */
  private HBox fontTableRow(boolean head, boolean last, String left, String right,
                            boolean rightMono) {
    HBox row = new HBox();
    if (head) {
      row.getStyleClass().add("f-message-table-head");
    }
    if (last) {
      row.getStyleClass().add("f-message-table-row-last");
    }
    row.getChildren().addAll(
        fontTableCell(left, head, false),
        fontTableCell(right, head, rightMono));
    return row;
  }

  /** 预览表格单元格。 */
  private StackPane fontTableCell(String value, boolean head, boolean mono) {
    Text text = new Text(value);
    text.getStyleClass().add(head ? "f-message-table-head-text"
        : mono ? "f-message-inline-code" : "f-message-text");
    TextFlow flow = new TextFlow(text);
    StackPane cell = new StackPane(flow);
    cell.getStyleClass().add("f-message-table-cell");
    cell.setAlignment(Pos.CENTER_LEFT);
    cell.setMaxWidth(Double.MAX_VALUE);
    HBox.setHgrow(cell, Priority.ALWAYS);
    return cell;
  }

  /** 解析字号文本；非法返回 null。 */
  private static Double parseSize(FTextField field) {
    try {
      return Double.parseDouble(field.getText().trim());
    } catch (NumberFormatException error) {
      return null;
    }
  }

  /** 当前控件对应的字体草稿；任一字号非法返回 null。 */
  private AppSettings.Fonts fontDraft() {
    Double bodyValue = parseSize(bodySize);
    Double monoValue = parseSize(monoSize);
    if (bodyValue == null || monoValue == null) {
      return null;
    }
    return new AppSettings.Fonts(familyName(bodyFont.selected()), bodyValue,
        familyName(monoFont.selected()), monoValue,
        smoothing != null && smoothing.getSelectedIndex() == 0
            ? AppSettings.Fonts.Smoothing.GRAY
            : AppSettings.Fonts.Smoothing.LCD);
  }

  /** 下拉值转族名；系统默认项为空串。 */
  private static String familyName(FontCatalog.Family family) {
    return family == null ? "" : family.name();
  }

  /** 监听字体控件：改预览、脏标记与保存可用性。 */
  private void wireFontDirty() {
    bodyFont.selectedProperty().addListener((obs, old, value) -> onFontEdited());
    monoFont.selectedProperty().addListener((obs, old, value) -> onFontEdited());
    bodySize.textProperty().addListener((obs, old, value) -> onFontEdited());
    monoSize.textProperty().addListener((obs, old, value) -> onFontEdited());
    smoothing.selectedIndexProperty().addListener((obs, old, value) -> onFontEdited());
  }

  /** 字体控件变化后的统一处理。 */
  private void onFontEdited() {
    if (fontsSilent) {
      return;
    }
    AppSettings.Fonts draft = fontDraft();
    bodySize.error(draft == null);
    monoSize.error(draft == null);
    boolean dirty = draft == null || !draft.equals(fontsValue);
    if (fontsUnsaved != null) {
      fontsUnsaved.setVisible(dirty);
      fontsUnsaved.setManaged(dirty);
    }
    if (fontsSave != null) {
      fontsSave.setDisable(!dirty || draft == null);
    }
    if (draft != null) {
      clearFontsError();
      updateFontPreview(draft);
    }
  }

  /** 回填控件到最近保存值，并刷新预览。 */
  private void resetFontControls() {
    fontsSilent = true;
    try {
      bodyFont.select(findFamily(fontsValue.bodyFamily()));
      monoFont.select(findFamily(fontsValue.monoFamily()));
      bodySize.setText(sizeText(fontsValue.bodySize()));
      monoSize.setText(sizeText(fontsValue.monoSize()));
      smoothing.setSelectedIndex(
          fontsValue.smoothing() == AppSettings.Fonts.Smoothing.GRAY ? 0 : 1);
      bodySize.error(false);
      monoSize.error(false);
      if (fontFilter != null) {
        fontFilter.clear();
      }
    } finally {
      fontsSilent = false;
    }
    clearFontsError();
    if (fontsUnsaved != null) {
      fontsUnsaved.setVisible(false);
      fontsUnsaved.setManaged(false);
    }
    if (fontsSave != null) {
      fontsSave.setDisable(true);
    }
    updateFontPreview(fontsValue);
  }

  /** 按族名找回列表项；缺失或空串回落到系统默认。 */
  private FontCatalog.Family findFamily(String name) {
    String resolved = FontCatalog.resolveFamily(name);
    for (FontCatalog.Family family : allFamilies) {
      if (family.name().equalsIgnoreCase(resolved)) {
        return family;
      }
    }
    return DEFAULT_FAMILY;
  }

  /** 把草稿写进场景预览（只在设置页作用域内生效）。 */
  private void updateFontPreview(AppSettings.Fonts fonts) {
    if (fontPreview != null && fontPreview.getScene() != null) {
      SessionFontStyles.preview(fontPreview.getScene(), fonts);
    }
  }

  /** 清除错误提示。 */
  private void clearFontsError() {
    if (fontsError != null) {
      fontsError.setVisible(false);
      fontsError.setManaged(false);
      fontsError.setText("");
    }
  }

  /** 显示错误提示。 */
  private void showFontsError(String message) {
    if (fontsError != null) {
      fontsError.setText(message);
      fontsError.setVisible(true);
      fontsError.setManaged(true);
    }
  }

  /** 保存字体偏好。 */
  private void saveFonts() {
    AppSettings.Fonts draft = fontDraft();
    if (draft == null) {
      bodySize.error(true);
      monoSize.error(true);
      showFontsError(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SAVE_FAILED));
      return;
    }
    if (fontSaver != null && !fontSaver.test(draft)) {
      showFontsError(I18n.get(I18nKeys.UI_SETTINGS_APPEARANCE_SAVE_FAILED));
      return;
    }
    fontsValue = draft;
    fontsSilent = true;
    try {
      bodySize.setText(sizeText(draft.bodySize()));
      monoSize.setText(sizeText(draft.monoSize()));
      bodySize.error(false);
      monoSize.error(false);
    } finally {
      fontsSilent = false;
    }
    clearFontsError();
    if (fontsUnsaved != null) {
      fontsUnsaved.setVisible(false);
      fontsUnsaved.setManaged(false);
    }
    if (fontsSave != null) {
      fontsSave.setDisable(true);
    }
    updateFontPreview(draft);
  }

  /** 字号文本：13 而不是 13.0，12.5 保留半档。 */
  private static String sizeText(double value) {
    return java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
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
    loggingLevel = new FSegmentedControl(
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_ERROR),
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_WARN),
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_INFO),
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_DEBUG));
    loggingAcpLevel = new FSegmentedControl(I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_OFF),
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_INFO),
        I18n.get(I18nKeys.UI_SETTINGS_LOG_LEVEL_DEBUG));
    loggingBuffer = new FTextField("2000").mono();
    now.getChildren().addAll(
        setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_LEVEL),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_LEVEL_DESC), loggingLevel, true, false),
        setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ACP_LEVEL),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ACP_LEVEL_DESC), loggingAcpLevel, false, false),
        setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_BUFFER),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_BUFFER_DESC), loggingBuffer, false, true));
    page.getChildren().add(now);

    VBox next = section(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_RESTART));
    loggingPayload = new FSwitch();
    loggingContent = new FSwitch();
    loggingDays = new FTextField("14").mono();
    loggingDays.setMaxWidth(64);
    loggingSize = new FTextField("20").mono();
    loggingSize.setMaxWidth(64);
    FFlex rotation = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    rotation.add(unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_KEEP)), loggingDays,
        unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_DAYS)), loggingSize,
        unit(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_MB)));
    next.getChildren().addAll(
        setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_PROTOCOL),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_PROTOCOL_DESC), loggingPayload, true, false),
        setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_CONTENT),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_CONTENT_DESC), loggingContent, false, false),
        setRow(I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ROTATION),
            I18n.get(I18nKeys.UI_SETTINGS_LOGGING_ROTATION_DESC), rotation, false, true));
    page.getChildren().add(next);
    wireLoggingDirty();

    FBadge muted = FBadge.of(I18n.get(I18nKeys.UI_SETTINGS_CONFIG_USER), FBadge.Variant.USER);
    FButton copyLog = mini(I18n.get(I18nKeys.UI_COMMON_COPY_PATH));
    copyLog.setOnAction(event -> com.fablecode.ui.components.FileActions.copy(logPath));
    FButton openLog = mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_OPEN));
    openLog.setOnAction(event -> com.fablecode.ui.components.FileActions.reveal(logPath));
    openLog.setDisable(!com.fablecode.ui.components.FileActions.canReveal());
    Node logConfig = configRow(LucideIcon.Glyph.FOLDER, logPath, muted, copyLog, openLog);
    VBox.setMargin(logConfig, new javafx.geometry.Insets(16, 0, 0, 0));
    page.getChildren().add(logConfig);

    VBox loggingFoot = foot(PANE_LOGGING);
    VBox.setMargin(loggingFoot, new javafx.geometry.Insets(16, 0, 0, 0));
    page.getChildren().add(loggingFoot);
    return page;
  }

  /**
   * 应用版本：优先读 jar 清单，开发 / 测试运行无清单时回退 0.1.0。
   *
   * @return 版本号
   */
  private static String applicationVersion() {
    String version = SettingsPane.class.getPackage() == null
        ? null : SettingsPane.class.getPackage().getImplementationVersion();
    return version == null || version.isBlank() ? "0.1.0" : version;
  }

  /**
   * Git 分区：自动刷新开关 / 间隔 / Agent 任务中是否允许切换分支。
   */
  private VBox buildGit() {
    VBox page = new VBox();
    page.getStyleClass().add("fx-settings-inner");
    page.setPrefWidth(840);
    page.setMaxWidth(840);

    page.getChildren().add(heading(I18n.get(I18nKeys.UI_SETTINGS_GIT_TITLE),
        I18n.get(I18nKeys.UI_SETTINGS_GIT_DESC)));

    VBox refresh = section(I18n.get(I18nKeys.UI_SETTINGS_GIT_SECTION_REFRESH));
    gitEnabled = new FSwitch();
    gitInterval = new FTextField(Integer.toString(AppSettings.Git.DEFAULT_REFRESH_SECONDS)).mono();
    gitInterval.setMaxWidth(64);
    FFlex interval = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    interval.add(gitInterval, unit(I18n.get(I18nKeys.UI_SETTINGS_GIT_SECONDS)));
    // 自动刷新关闭时间隔没有意义，直接禁用，避免误以为仍在定时扫描。
    gitInterval.disableProperty().bind(gitEnabled.selectedProperty().not());
    refresh.getChildren().addAll(
        setRow(I18n.get(I18nKeys.UI_SETTINGS_GIT_ENABLED),
            I18n.get(I18nKeys.UI_SETTINGS_GIT_ENABLED_DESC), gitEnabled, true, false),
        setRow(I18n.get(I18nKeys.UI_SETTINGS_GIT_INTERVAL),
            I18n.get(I18nKeys.UI_SETTINGS_GIT_INTERVAL_DESC), interval, false, true));
    page.getChildren().add(refresh);

    VBox switching = section(I18n.get(I18nKeys.UI_SETTINGS_GIT_SECTION_SWITCH));
    gitAllowSwitch = new FSwitch();
    switching.getChildren().add(setRow(I18n.get(I18nKeys.UI_SETTINGS_GIT_ALLOW_SWITCH),
        I18n.get(I18nKeys.UI_SETTINGS_GIT_ALLOW_SWITCH_DESC), gitAllowSwitch, true, true));
    page.getChildren().add(switching);

    wireGitDirty();

    VBox gitFoot = foot(PANE_GIT);
    VBox.setMargin(gitFoot, new javafx.geometry.Insets(16, 0, 0, 0));
    page.getChildren().add(gitFoot);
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
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_VERSION), applicationVersion());
    // 运行环境从 JVM / 系统读取：硬编码版本与平台在不同机器上会显示错误信息。
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_RUNTIME),
        "Java " + System.getProperty("java.version", "") + " \u00b7 "
            + System.getProperty("java.vendor", ""));
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_PLATFORM),
        System.getProperty("os.name", "") + " \u00b7 " + System.getProperty("os.arch", ""));
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_CONFIG), configPath, true);
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LOGS), logPath, true);
    // 语言值走与其它行相同的 f-key-value-value（text-secondary），不再单独挂 Label
    // 导致颜色回落到默认文字色；Read-only 徽标已取消。
    facts.add(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LANGUAGE),
        I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LANGUAGE_VALUE));
    page.getChildren().add(facts);

    VBox licenses = section(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_LICENSES));
    FKeyValueList list = new FKeyValueList();
    list.add("Lucide", "Icons \u00b7 ISC");
    list.add("JetBrains Mono", "1.0.3 \u00b7 Apache-2.0");
    list.add("Jackson", "2.22.4 \u00b7 Apache-2.0");
    list.add("JUnit", "5.14.4 \u00b7 EPL-2.0");
    list.add("JavaFX", "27 \u00b7 GPL-2.0");
    licenses.getChildren().add(list);
    page.getChildren().add(licenses);

    Label legal = new Label(I18n.get(I18nKeys.UI_SETTINGS_ABOUT_FOOT_NOTE));
    legal.getStyleClass().add("fx-settings-legal");
    FFlex footer = FFlex.row().gap(10)
        .justify(FFlex.Justify.END).align(FFlex.Align.CENTER);
    footer.add(legal);
    footer.getStyleClass().add("fx-settings-foot");
    VBox.setMargin(footer, new javafx.geometry.Insets(16, 0, 0, 0));
    page.getChildren().add(footer);
    return page;
  }

  /**
   * 页脚：未保存提示 + 说明 + 取消 / 保存。
   *
   * @param kind 分区 id（{@link #PANE_AGENTS} / {@link #PANE_LOGGING} / {@link #PANE_GIT}）
   */
  private VBox foot(String kind) {
    boolean agents = PANE_AGENTS.equals(kind);
    boolean git = PANE_GIT.equals(kind);
    boolean appearance = PANE_APPEARANCE.equals(kind);
    Label unsavedLabel = new Label(I18n.get(I18nKeys.UI_SETTINGS_UNSAVED));
    unsavedLabel.getStyleClass().add("fx-settings-unsaved");
    unsavedLabel.setVisible(false);
    unsavedLabel.setManaged(false);

    Label error = new Label();
    error.getStyleClass().add("fx-settings-error");
    error.setVisible(false);
    error.setManaged(false);

    Region spacer = FFlex.spacer();

    String footNote = switch (kind) {
      case PANE_GIT -> I18nKeys.UI_SETTINGS_GIT_FOOT_NOTE;
      case PANE_LOGGING -> I18nKeys.UI_SETTINGS_LOGGING_FOOT_NOTE;
      case PANE_APPEARANCE -> I18nKeys.UI_SETTINGS_APPEARANCE_FOOT_NOTE;
      default -> I18nKeys.UI_SETTINGS_AGENTS_FOOT_NOTE;
    };
    Label legal = new Label(I18n.get(footNote));
    legal.getStyleClass().add("fx-settings-legal");

    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_CANCEL));
    FButton save = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_SAVE), FButton.Variant.PRIMARY);
    save.setDisable(true);
    // 取消 = 丢弃草稿回到上次保存的内容（不写盘）
    cancel.setOnAction(event -> {
      if (agents) {
        revertDraft();
      } else if (git) {
        resetGitControls();
      } else if (appearance) {
        resetFontControls();
      } else {
        resetLoggingControls();
      }
    });

    if (agents) {
      unsaved = unsavedLabel;
      errorLabel = error;
      saveAgents = save;
      save.setOnAction(event -> saveAgents());
    } else if (git) {
      gitUnsaved = unsavedLabel;
      gitError = error;
      gitSave = save;
      save.setOnAction(event -> saveGit());
    } else if (appearance) {
      fontsUnsaved = unsavedLabel;
      fontsError = error;
      fontsSave = save;
      save.setOnAction(event -> saveFonts());
    } else {
      loggingUnsaved = unsavedLabel;
      loggingSave = save;
      save.setOnAction(event -> saveLogging());
    }

    FFlex actions = FFlex.row().gap(10).align(FFlex.Align.CENTER);
    // 页脚只让中间留白伸缩：未保存提示、错误和两个按钮都按内容宽度显示，窗口窄时也不截成省略号。
    unsavedLabel.setMinWidth(Region.USE_PREF_SIZE);
    error.setWrapText(true);
    error.setMaxWidth(Double.MAX_VALUE);
    cancel.setMinWidth(Region.USE_PREF_SIZE);
    save.setMinWidth(Region.USE_PREF_SIZE);
    actions.add(unsavedLabel, spacer, cancel, save);

    // 长说明独占下一行并换行；不再和按钮抢同一行的宽度。
    legal.setWrapText(true);
    legal.setMaxWidth(Double.MAX_VALUE);
    VBox foot = new VBox(8, actions, error, legal);
    foot.getStyleClass().add("fx-settings-foot");
    return foot;
  }

  /**
   * 保存草稿（UI_DESIGN §9.3：校验 → 冲突检测 → 原子保存 + .bak → 更新来源 / 未保存状态）。
   *
   * <p>预览场景没有 saver：只清未保存状态，不写盘。</p>
   */
  void saveAgents() {
    if (saver == null) {
      // 预览场景不落盘：把草稿当作已保存，只清状态
      saved = draft;
      savedCommandRunner = runnerValue();
      hideRunnerError();
      hideDirty();
      return;
    }
    handleOutcome(saver.save(draft, false));
  }

  /**
   * 处理保存结果：成功清状态；冲突弹三选一；失败保留草稿并显示原因。
   */
  private void handleOutcome(SaveOutcome outcome) {
    if (outcome == null) {
      outcome = SaveOutcome.FAILED;
    }
    switch (outcome) {
      case SAVED -> {
        saved = draft;
        if (!persistCommandRunner()) {
          // Agent 配置已保存，但 runner 写盘失败：保留未保存提示，让用户可以直接重试。
          updateDirtyState();
          return;
        }
        clearError();
        setAgentsState("normal");
      }
      case CONFLICT -> showConflictModal();
      case FAILED -> {
        hideDirty();
        showError(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_SAVE_FAILED));
      }
    }
  }

  /**
   * mtime 冲突：Overwrite / Reload / Cancel，默认 Cancel（不覆盖）。
   */
  private void showConflictModal() {
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CONFLICT_TITLE),
        I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CONFLICT_BODY))
        .size(FxDialog.Size.MEDIUM)
        .tone(FxDialog.Tone.WARN);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton reload = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RELOAD));
    reload.setOnAction(event -> {
      dialog.hide();
      reloadFromDisk();
    });
    FButton overwrite = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_OVERWRITE));
    overwrite.setOnAction(event -> {
      dialog.hide();
      if (saver != null) {
        handleOutcome(saver.save(draft, true));
      }
    });
    dialog.addAction(cancel);
    dialog.addAction(reload);
    dialog.addAction(overwrite);
    dialog.show(hostStack());
  }

  /**
   * 从磁盘重新载入 Agents（Reload 按钮与冲突弹窗共用）：丢弃本地草稿。
   */
  public void reloadFromDisk() {
    if (reloader == null) {
      return;
    }
    AcpConfig fresh = reloader.get();
    if (fresh == null) {
      showError(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RELOAD_FAILED));
      return;
    }
    applyConfig(fresh);
    setAgentsState("normal");
  }

  /**
   * 丢弃草稿：回到上次保存的内容。
   */
  void revertDraft() {
    applyConfig(saved);
    if (commandRunnerField != null) {
      commandRunnerField.setText(savedCommandRunner);
    }
    hideRunnerError();
    hideDirty();
  }

  /**
   * 标记有未保存改动（只读时忽略）。
   */
  private void markDirty() {
    if ("readonly".equals(agentsState)) {
      return;
    }
    clearError();
    updateDirtyState();
  }

  /**
   * 按草稿与已保存值重算未保存状态。
   *
   * <p>Agents 草稿与 Shell runner 共用这一份状态：改回已保存值时不误点亮 Save，
   * 任一改动都会在页脚显示 unsaved 并放开 Save。</p>
   */
  private void updateDirtyState() {
    if ("readonly".equals(agentsState)) {
      return;
    }
    boolean forced = "dirty".equals(agentsState) || "invalid".equals(agentsState);
    boolean dirty = forced || !draft.equals(saved) || !runnerValue().equals(savedCommandRunner);
    unsaved.setVisible(dirty);
    unsaved.setManaged(dirty);
    saveAgents.setDisable(!dirty);
  }

  /**
   * 清掉未保存提示并禁用保存按钮。
   */
  private void hideDirty() {
    unsaved.setVisible(false);
    unsaved.setManaged(false);
    saveAgents.setDisable(true);
  }

  /**
   * 页脚错误提示（失败 / 冲突后保留草稿，只报原因）。
   */
  private void showError(String message) {
    if (errorLabel == null) {
      return;
    }
    errorLabel.setText(message);
    errorLabel.setVisible(true);
    errorLabel.setManaged(true);
    unsaved.setVisible(false);
    unsaved.setManaged(false);
  }

  /**
   * 清掉页脚错误。
   */
  private void clearError() {
    if (errorLabel == null) {
      return;
    }
    errorLabel.setText("");
    errorLabel.setVisible(false);
    errorLabel.setManaged(false);
  }

  /**
   * 弹窗宿主：优先用工作台覆盖层（压暗整个内容区），没有注入时退回父节点。
   */
  private StackPane hostStack() {
    // 优先用工作台注入的覆盖层：模态弹窗要压暗**整个内容区**，
    // 退到「父节点」只会压暗设置页这张页签，左边栏与页签条还亮着。
    if (modalHost != null) {
      return modalHost;
    }
    var parent = getParent();
    return parent instanceof StackPane stack ? stack : new StackPane();
  }

  /**
   * 注入模态弹窗的压暗层（工作台覆盖层）。
   *
   * @param host 铺满内容区的覆盖层
   */
  public void setModalHost(StackPane host) {
    modalHost = host;
  }

  /**
   * 设置保存回调（生产路径）；预览场景不设置。
   *
   * @param handler 回调
   */
  public void setAgentSaver(AgentSaver handler) {
    saver = handler;
  }

  /**
   * 设置回读回调（Reload / 冲突时使用）。
   *
   * @param handler 返回磁盘上的新配置；失败返回 {@code null}
   */
  public void setAgentReloader(java.util.function.Supplier<AcpConfig> handler) {
    reloader = handler;
  }

  /**
   * 回填日志偏好（设置页每次打开时调用）。
   *
   * @param value 偏好
   */
  public void setLogging(AppSettings.Logging value) {
    loggingValue = value == null ? AppSettings.Logging.defaults() : value;
    resetLoggingControls();
  }

  /**
   * 设置日志保存回调；返回 {@code false} 表示落盘失败（保留未保存状态）。
   *
   * @param handler 回调
   */
  public void setLoggingSaver(java.util.function.Predicate<AppSettings.Logging> handler) {
    loggingSaver = handler;
  }

  /**
   * 回填 Git 偏好（设置页创建时调用，切换分区不覆盖未保存草稿）。
   *
   * @param value 偏好
   */
  public void setGit(AppSettings.Git value) {
    gitValue = value == null ? AppSettings.Git.defaults() : value;
    resetGitControls();
  }

  /**
   * 设置 Git 保存回调；返回 {@code false} 表示落盘失败（保留未保存状态）。
   *
   * @param handler 回调
   */
  public void setGitSaver(java.util.function.Predicate<AppSettings.Git> handler) {
    gitSaver = handler;
  }

  /**
   * 注入当前会话字体偏好。
   *
   * @param value 偏好
   */
  public void setFonts(AppSettings.Fonts value) {
    fontsValue = value == null ? AppSettings.Fonts.defaults() : value;
    resetFontControls();
  }

  /**
   * 注入字体保存回调。
   *
   * @param handler 回调；返回 false 表示落盘失败
   */
  public void setFontSaver(Predicate<AppSettings.Fonts> handler) {
    fontSaver = handler;
  }

  /**
   * 分区变化回调（状态栏跟随当前设置的显示名）。
   *
   * @param handler 回调；{@code null} 视为空操作
   */
  public void setOnPaneChanged(Runnable handler) {
    onPaneChanged = handler == null ? () -> { } : handler;
  }

  /**
   * Git 控件变化 → 脏标记（回填期间抑制）。
   */
  private void wireGitDirty() {
    gitEnabled.selectedProperty().addListener((obs, oldValue, value) -> markGitDirty());
    gitInterval.textProperty().addListener((obs, oldValue, value) -> markGitDirty());
    gitAllowSwitch.selectedProperty().addListener((obs, oldValue, value) -> markGitDirty());
  }

  /**
   * 显示未保存状态并放开 Save。
   */
  private void markGitDirty() {
    if (gitSilent || gitUnsaved == null) {
      return;
    }
    clearGitError();
    gitUnsaved.setVisible(true);
    gitUnsaved.setManaged(true);
    gitSave.setDisable(false);
  }

  /**
   * 清掉未保存状态。
   */
  private void hideGitDirty() {
    if (gitUnsaved == null) {
      return;
    }
    gitUnsaved.setVisible(false);
    gitUnsaved.setManaged(false);
    gitSave.setDisable(true);
  }

  /**
   * 把 {@link #gitValue} 回填到控件（已是保存后的规范化值）。
   */
  private void resetGitControls() {
    if (gitEnabled == null) {
      return;
    }
    gitSilent = true;
    try {
      gitEnabled.setSelected(gitValue.enabled());
      gitInterval.setText(Integer.toString(gitValue.statusRefreshIntervalSec()));
      gitAllowSwitch.setSelected(gitValue.allowSwitchDuringAgentTask());
    } finally {
      gitSilent = false;
    }
    clearGitError();
    hideGitDirty();
  }

  /**
   * 收集控件值并保存；间隔越界由模型层夹到 2–300 秒，保存后回填夹取结果。
   */
  private void saveGit() {
    AppSettings.Git next = new AppSettings.Git(gitEnabled.isSelected(),
        parseInt(gitInterval, gitValue.statusRefreshIntervalSec()),
        gitAllowSwitch.isSelected());
    if (gitSaver != null && !gitSaver.test(next)) {
      if (gitError != null) {
        gitError.setText(I18n.get(I18nKeys.UI_SETTINGS_GIT_SAVE_FAILED));
        gitError.setVisible(true);
        gitError.setManaged(true);
      }
      if (gitUnsaved != null) {
        gitUnsaved.setVisible(false);
        gitUnsaved.setManaged(false);
      }
      return;
    }
    gitValue = next;
    resetGitControls();
  }

  /**
   * 清掉 Git 页脚错误。
   */
  private void clearGitError() {
    if (gitError == null) {
      return;
    }
    gitError.setText("");
    gitError.setVisible(false);
    gitError.setManaged(false);
  }

  /** 日志级别分段顺序（与界面文案一致）。 */
  private static final String[] LOG_LEVELS = {"ERROR", "WARN", "INFO", "DEBUG"};

  /** ACP 通道级别分段顺序。 */
  private static final String[] ACP_LEVELS = {"OFF", "INFO", "DEBUG"};

  /**
   * 控件变化 → 脏标记（回填期间抑制）。
   */
  private void wireLoggingDirty() {
    loggingLevel.selectedIndexProperty().addListener((obs, oldValue, value) -> markLoggingDirty());
    loggingAcpLevel.selectedIndexProperty().addListener((obs, oldValue, value) -> markLoggingDirty());
    loggingPayload.selectedProperty().addListener((obs, oldValue, value) -> markLoggingDirty());
    loggingContent.selectedProperty().addListener((obs, oldValue, value) -> markLoggingDirty());
    loggingBuffer.textProperty().addListener((obs, oldValue, value) -> markLoggingDirty());
    loggingDays.textProperty().addListener((obs, oldValue, value) -> markLoggingDirty());
    loggingSize.textProperty().addListener((obs, oldValue, value) -> markLoggingDirty());
  }

  /**
   * 显示未保存状态并放开 Save。
   */
  private void markLoggingDirty() {
    if (loggingSilent || loggingUnsaved == null) {
      return;
    }
    loggingUnsaved.setVisible(true);
    loggingUnsaved.setManaged(true);
    loggingSave.setDisable(false);
  }

  /**
   * 清掉未保存状态。
   */
  private void hideLoggingDirty() {
    if (loggingUnsaved == null) {
      return;
    }
    loggingUnsaved.setVisible(false);
    loggingUnsaved.setManaged(false);
    loggingSave.setDisable(true);
  }

  /**
   * 把 {@link #loggingValue} 回填到控件。
   */
  private void resetLoggingControls() {
    if (loggingLevel == null) {
      return;
    }
    loggingSilent = true;
    try {
      loggingLevel.setSelectedIndex(indexOf(LOG_LEVELS, loggingValue.level(), 2));
      loggingAcpLevel.setSelectedIndex(indexOf(ACP_LEVELS, loggingValue.acpProtocolLevel(), 1));
      loggingBuffer.setText(Integer.toString(loggingValue.uiBufferLines()));
      loggingPayload.setSelected(loggingValue.logAcpPayload());
      loggingContent.setSelected(loggingValue.logUserContent());
      loggingDays.setText(Integer.toString(loggingValue.retainDays()));
      loggingSize.setText(Integer.toString(loggingValue.maxFileSizeMb()));
    } finally {
      loggingSilent = false;
    }
    hideLoggingDirty();
  }

  /**
   * 收集控件值并保存；数值非法时用当前值（模型层再做一次范围钳制）。
   */
  private void saveLogging() {
    AppSettings.Logging next = new AppSettings.Logging(
        LOG_LEVELS[loggingLevel.getSelectedIndex()],
        ACP_LEVELS[loggingAcpLevel.getSelectedIndex()],
        loggingPayload.isSelected(),
        loggingContent.isSelected(),
        loggingValue.jsonLines(),
        loggingValue.maxPayloadLogKb(),
        parseInt(loggingSize, loggingValue.maxFileSizeMb()),
        loggingValue.maxRollFiles(),
        parseInt(loggingDays, loggingValue.retainDays()),
        loggingValue.maxTotalSizeMb(),
        loggingValue.queueCapacity(),
        parseInt(loggingBuffer, loggingValue.uiBufferLines()),
        loggingValue.stderrMaxTotalMb());
    if (loggingSaver == null || loggingSaver.test(next)) {
      loggingValue = next;
      hideLoggingDirty();
    }
  }

  /**
   * 在枚举数组中找下标。
   */
  private static int indexOf(String[] values, String value, int fallback) {
    for (int i = 0; i < values.length; i++) {
      if (values[i].equals(value)) {
        return i;
      }
    }
    return fallback;
  }

  /**
   * 解析正整数；空串 / 非数字时回退。
   */
  private static int parseInt(FTextField field, int fallback) {
    try {
      return Integer.parseInt(field.getText().trim());
    } catch (NumberFormatException e) {
      return fallback;
    }
  }

  /**
   * 配置目录不可写时降级为只读（禁用编辑与保存，仍可查看 / 复制路径）。
   *
   * @param writable 是否可写
   */
  public void setConfigWritable(boolean writable) {
    if (!writable) {
      setAgentsState("readonly");
    }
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
    Label pathLabel = new Label(path);
    pathLabel.getStyleClass().add("fx-config-path");
    pathLabel.setMaxWidth(Double.MAX_VALUE);
    FFlex.setGrow(pathLabel, 1);
    FFlex row = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    row.add(LucideIcon.create(glyph, 14, "fx-config-icon"), pathLabel, badge, FFlex.spacer());
    row.getChildren().addAll(actions);
    row.getStyleClass().add("fx-config-row");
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
    FFlex.setGrow(labels, 1);

    // 960 宽时右侧控件会被按比例压缩，分段控件只剩「E… W… I… De…」。
    // 控件是固定文案的可交互元素，宽度不足由左侧可换行的说明承担（UI_DESIGN §3 降级规则）。
    if (control instanceof Region region) {
      region.setMinWidth(Region.USE_PREF_SIZE);
    }
    FFlex row = FFlex.row().gap(16).align(FFlex.Align.CENTER);
    row.add(labels, FFlex.spacer(), control);
    row.getStyleClass().add("fx-set-row");
    if (first) {
      row.getStyleClass().add("fx-set-row-first");
    }
    if (last) {
      row.getStyleClass().add("fx-set-row-last");
    }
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
   * 小号工具按钮。
   */
  private static FButton mini(String text) {
    return FButton.of(text).buttonHeight(24);
  }

  /**
   * 切分区。
   *
   * @param name 分区 id
   */
  public void showPane(String name) {
    // 未知 / 空 id 统一落到 About：导航里没有对应条目，不能再把它传给 nav.select 或让状态栏拿不到显示名。
    String next = name == null || nav.item(name) == null ? PANE_ABOUT : name;
    boolean changed = !next.equals(pane);
    pane = next;
    boolean agents = PANE_AGENTS.equals(next);
    boolean logging = PANE_LOGGING.equals(next);
    boolean git = PANE_GIT.equals(next);
    boolean appearance = PANE_APPEARANCE.equals(next);
    boolean about = !agents && !logging && !git && !appearance;
    agentsPage.setVisible(agents);
    agentsPage.setManaged(agents);
    appearancePage.setVisible(appearance);
    appearancePage.setManaged(appearance);
    loggingPage.setVisible(logging);
    loggingPage.setManaged(logging);
    gitPage.setVisible(git);
    gitPage.setManaged(git);
    aboutPage.setVisible(about);
    aboutPage.setManaged(about);
    if (appearance) {
      updateFontPreview(fontDraft() == null ? fontsValue : fontDraft());
    }
    syncingNav = true;
    try {
      nav.select(next);
    } finally {
      syncingNav = false;
    }
    scroll.setVvalue(0);
    if (changed) {
      onPaneChanged.run();
    }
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
   * 配置文件所在目录（只读横幅里展示）。
   *
   * @param configPath 配置文件展示路径
   * @return 目录
   */
  private static String parentDirectory(String configPath) {
    String value = configPath == null ? "" : configPath;
    int slash = Math.max(value.lastIndexOf('/'), value.lastIndexOf('\\'));
    return slash <= 0 ? value : value.substring(0, slash);
  }

  /**
   * 设置 Agents 状态：normal / readonly / dirty / invalid / empty / check-ok / check-fail。
   *
   * @param state 状态
   */
  public void setAgentsState(String state) {
    agentsState = state == null || state.isBlank() ? "normal" : state;
    boolean readOnly = "readonly".equals(agentsState);
    // 「empty」是预览场景显式指定的空态；生产路径上删到最后一个 Agent 也要切空态
    boolean empty = "empty".equals(agentsState) || draft.agents().isEmpty();
    boolean dirty = "dirty".equals(agentsState) || "invalid".equals(agentsState)
        || !draft.equals(saved) || !runnerValue().equals(savedCommandRunner);
    boolean checkOk = "check-ok".equals(agentsState);
    boolean checkFail = "check-fail".equals(agentsState);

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
    for (FRadioDot radio : radios.values()) {
      radio.setDisable(readOnly);
    }

    sourceBadge.setText(I18n.get(readOnly
        ? I18nKeys.UI_SETTINGS_CONFIG_READONLY : I18nKeys.UI_SETTINGS_CONFIG_USER));
    sourceBadge.variant(readOnly ? FBadge.Variant.MUTED : FBadge.Variant.USER);
    openConfig.setText(I18n.get(readOnly
        ? I18nKeys.UI_SETTINGS_AGENTS_COPY_PATH : I18nKeys.UI_SETTINGS_AGENTS_OPEN));

    unsaved.setVisible(dirty);
    unsaved.setManaged(dirty);
    saveAgents.setDisable(!dirty || readOnly);

    // 预览场景：结果行状态由场景参数直接给，生产路径只在点 Check command 时出现。
    if (checkOk) {
      showAgentCheckResult(true, I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK_OK,
          "C:\\FableCode\\opencode.cmd"));
    } else if (checkFail) {
      showAgentCheckResult(false, I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK_MISSING, "opencode"));
    } else {
      hideAgentCheckResult();
    }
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
   * <p>
   * 只在预览场景用：真实的新增 / 编辑走 {@link AgentEditDialog}，那边的校验是活的
   * （点 Save 才校验，错误挂在同一套字段下方）。
   * </p>
   *
   * @param host 弹窗宿主
   */
  public void showAgentEditInvalid(StackPane host) {
    FTextField id = new FTextField("").mono();
    id.error(true);
    FField idField = FField.of(I18n.get(I18nKeys.UI_AGENT_EDIT_ID), id)
        .required(true)
        .error(I18n.get(I18nKeys.UI_AGENT_EDIT_ERROR_ID_REQUIRED));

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
    FFlex enabledRow = FFlex.row().gap(8).align(FFlex.Align.CENTER);
    enabledRow.add(enabled, new Label(I18n.get(I18nKeys.UI_AGENT_EDIT_ENABLED)));

    FGrid idNameRow = FGrid.of(2).columnWeights(1, 1).columnGap(10);
    idNameRow.add(idField, 0, 0);
    idNameRow.add(nameField, 0, 1);
    VBox content = new VBox(10, idNameRow, commandField, argsField, enabledRow);

    // 与真实的编辑弹窗同一个组件、同一个形态，预览图才能代表实际界面
    FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_AGENT_EDIT_TITLE),
        I18n.get(I18nKeys.UI_AGENT_EDIT_SUBTITLE)).size(FxDialog.Size.MEDIUM);
    dialog.setContent(content);
    FButton cancel = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_CANCEL));
    cancel.setOnAction(event -> dialog.hide());
    FButton add = FButton.of(I18n.get(I18nKeys.UI_AGENT_EDIT_SAVE), FButton.Variant.PRIMARY);
    dialog.addAction(cancel);
    dialog.addAction(add);
    dialog.show(host);
  }

  /**
   * 设置分区状态文案（状态栏用）。
   *
   * @return 分区显示名
   */
  public String paneLabel() {
    return switch (pane) {
      case PANE_APPEARANCE -> I18n.get(I18nKeys.UI_SETTINGS_NAV_APPEARANCE);
      case PANE_LOGGING -> I18n.get(I18nKeys.UI_SETTINGS_NAV_LOGGING);
      case PANE_GIT -> I18n.get(I18nKeys.UI_SETTINGS_NAV_GIT);
      case PANE_ABOUT -> I18n.get(I18nKeys.UI_SETTINGS_NAV_ABOUT);
      default -> I18n.get(I18nKeys.UI_SETTINGS_NAV_AGENTS);
    };
  }
}
