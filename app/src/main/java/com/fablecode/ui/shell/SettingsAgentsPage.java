package com.fablecode.ui.shell;

import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AgentProfile;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FileActions;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.Agent;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FField;
import com.fableui.ui.components.FRadioDot;
import com.fableui.ui.components.FSwitch;
import com.fableui.ui.components.FTable;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.dialog.FMessageBox;
import com.fableui.ui.dialog.FxDialog;
import com.fableui.ui.layout.FFlex;
import com.fableui.ui.layout.FGrid;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

/**
 * 设置页 Agents 分区：表格、增删改、默认项、只读 / 脏 / 校验态与 Shell runner。
 *
 * <p>
 * 分区页自己持有草稿 {@link #draft} 与已保存快照 {@link #saved}：表格行只是草稿的投影，
 * 所有编辑先留在草稿里，Save 才调用注入的 {@link SettingsPane.AgentSaver}；Cancel 回滚到快照。
 * 模态弹窗优先落在工作台注入的压暗层上。
 * </p>
 */
final class SettingsAgentsPage extends VBox {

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

  /** 配置文件展示路径。 */
  private final String configPath;

  /** 打开配置按钮。 */
  private final FButton openConfig = FButton.of(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_OPEN))
      .buttonHeight(24);

  /** 打开配置文件的动作；测试可替换，生产路径打开文件失败时退回所在目录。 */
  private Consumer<String> configOpener = path -> {
    if (!FileActions.open(path)) {
      FileActions.reveal(path);
    }
  };

  /** Agent 开关（只读时统一禁用）。 */
  private final List<FSwitch> switches = new ArrayList<>();

  /** 每行的 Default 单选钮（id → 圆点）；切换默认时统一刷新选中态。 */
  private final Map<String, FRadioDot> radios = new LinkedHashMap<>();

  /** 页脚。 */
  private final SettingsFooter footer;

  /** 编辑中的配置草稿（真源）：开关 / 单选 / 增删改都改它，表格行是它的投影。 */
  private AcpConfig draft = new AcpConfig(1, "", List.of());

  /** 最近一次成功保存（或重新载入）的配置，Cancel 用它回退。 */
  private AcpConfig saved = new AcpConfig(1, "", List.of());

  /** 保存回调；预览场景为 {@code null}（不落盘，只清状态）。 */
  private SettingsPane.AgentSaver saver;

  /** 回读磁盘回调；返回 {@code null} 表示失败。 */
  private Supplier<AcpConfig> reloader;

  /** 模态弹窗的压暗层（工作台覆盖层）；没注入时退化成最近的 StackPane 祖先。 */
  private StackPane modalHost;

  /** 当前状态（normal / readonly / dirty / invalid / empty / check-ok / check-fail）。 */
  private String state = "normal";

  /** 命令行解释器路径（只读展示，由文件选择框写入）。 */
  private FTextField commandRunnerField;

  /** 解释器保存失败提示。 */
  private Label commandRunnerError;

  /** 命令行解释器保存回调；返回 false 表示落盘失败。 */
  private Predicate<String> commandRunnerSaver;

  /** 最近一次成功保存的 Shell runner；Cancel 与未保存判断都以它为准。 */
  private String savedCommandRunner = "";

  /**
   * 构造。
   *
   * @param config     Agent 配置（编辑草稿的起点）
   * @param configPath 配置文件展示路径
   */
  SettingsAgentsPage(AcpConfig config, String configPath) {
    getStyleClass().add("fx-settings-inner");
    setPrefWidth(840);
    setMaxWidth(840);
    this.configPath = configPath == null ? "" : configPath;

    // 先建页脚对象，后面 applyConfig 清错误时才有落点；节点按原型顺序最后挂上。
    footer = new SettingsFooter(I18nKeys.UI_SETTINGS_AGENTS_FOOT_NOTE,
        this::revertDraft, this::save);

    FButton reloadButton = SettingsChrome.mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RELOAD));
    reloadButton.setOnAction(event -> reloadFromDisk());
    openConfig.setOnAction(event -> openConfiguration());
    Node configCard = SettingsChrome.configRow(LucideIcon.Glyph.FILE, this.configPath, null,
        reloadButton, openConfig);
    VBox.setMargin(configCard, new Insets(16, 0, 0, 0));
    getChildren().addAll(
        SettingsChrome.heading(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_TITLE),
            I18n.get(I18nKeys.UI_SETTINGS_AGENTS_DESC)),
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
    VBox.setMargin(readonlyBanner, new Insets(10, 0, 0, 0));
    getChildren().add(readonlyBanner);

    buildAgentTable();
    // 原型 .agent-table-wrap{margin-top:16px}
    VBox.setMargin(agentTable, new Insets(16, 0, 0, 0));
    getChildren().add(agentTable);

    agentEmpty.getStyleClass().add("fx-agent-empty");
    Label emptyTitle = new Label(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_EMPTY_TITLE));
    emptyTitle.getStyleClass().add("fx-agent-empty-title");
    Label emptyBody = new Label(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_EMPTY_BODY));
    emptyBody.getStyleClass().add("fx-agent-empty-body");
    emptyBody.setWrapText(true);
    agentEmpty.getChildren().addAll(emptyTitle, emptyBody);
    agentEmpty.setVisible(false);
    agentEmpty.setManaged(false);
    getChildren().add(agentEmpty);

    // 表格与空态都就位后再装草稿：refreshRows 会按配置里的条目数决定显示哪个
    applyConfig(config);

    agentToolbar.getStyleClass().add("fx-settings-toolbar");
    FButton addButton = SettingsChrome.mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_ADD));
    addButton.setOnAction(event -> addAgent());
    FButton editButton = SettingsChrome.mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_EDIT));
    editButton.setOnAction(event -> editAgent());
    FButton deleteButton = SettingsChrome.mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_DELETE));
    deleteButton.setOnAction(event -> deleteAgent());
    FButton defaultButton = SettingsChrome.mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_SET_DEFAULT));
    defaultButton.setOnAction(event -> {
      Agent row = agentTable.selectedItem();
      if (row == null) {
        showError(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_SELECT_FIRST));
      } else {
        selectDefault(row.id());
      }
    });
    FButton checkButton = SettingsChrome.mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK));
    checkButton.setOnAction(event -> checkSelectedCommand());
    agentToolbar.getChildren().addAll(addButton, editButton, deleteButton, defaultButton,
        checkButton);
    getChildren().add(agentToolbar);

    // 原型 .check-result{margin-top:5px}：结果行紧贴工具栏下方，默认不占布局。
    agentCheckText.getStyleClass().add("fx-check-result-text");
    agentCheckResult.getStyleClass().add("fx-check-result");
    agentCheckResult.setVisible(false);
    agentCheckResult.setManaged(false);
    VBox.setMargin(agentCheckResult, new Insets(5, 0, 0, 0));
    getChildren().add(agentCheckResult);
    // 换选中行后上一次探测结果不再对应当前 Agent，先收起。
    agentTable.selectedItemProperty().addListener((obs, oldValue, value) -> hideAgentCheckResult());

    // 原型 .settings-foot{margin-top:16px}：JavaFX 没有 -fx-margin，
    // 用 VBox 布局约束把整个节点（含 border-top 横线）下移 16px；
    // 改成 -fx-padding 只会拉大「线 → 内容」，横线本身不会动。
    buildCommandRunnerSection(this);

    VBox.setMargin(footer, new Insets(16, 0, 0, 0));
    getChildren().add(footer);
  }

  /**
   * 设置保存回调（生产路径）；预览场景不设置。
   *
   * @param handler 回调
   */
  void setSaver(SettingsPane.AgentSaver handler) {
    saver = handler;
  }

  /**
   * 设置回读回调（Reload / 冲突时使用）。
   *
   * @param handler 返回磁盘上的新配置；失败返回 {@code null}
   */
  void setReloader(Supplier<AcpConfig> handler) {
    reloader = handler;
  }

  /**
   * 注入模态弹窗的压暗层（工作台覆盖层）。
   *
   * @param host 铺满内容区的覆盖层
   */
  void setModalHost(StackPane host) {
    modalHost = host;
  }

  /**
   * 替换打开配置文件的动作（测试 / 预览可注入，避免真的拉起系统程序）。
   *
   * @param handler 接收配置路径的回调；{@code null} 恢复默认
   */
  void setConfigOpener(Consumer<String> handler) {
    configOpener = handler == null ? path -> {
      if (!FileActions.open(path)) {
        FileActions.reveal(path);
      }
    } : handler;
  }

  /**
   * 配置目录不可写时降级为只读（禁用编辑与保存，仍可查看 / 复制路径）。
   *
   * @param writable 是否可写
   */
  void setConfigWritable(boolean writable) {
    if (!writable) {
      setState("readonly");
    }
  }

  /** 打开配置文件；只读时按按钮文案复制路径。 */
  private void openConfiguration() {
    if ("readonly".equals(state)) {
      FileActions.copy(configPath);
      return;
    }
    configOpener.accept(configPath);
  }

  /**
   * 回填命令行解释器路径。
   *
   * @param value 解释器路径；空串表示用平台默认
   */
  void setCommandRunner(String value) {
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
   * 设置命令行解释器保存回调。
   *
   * @param handler 回调；返回 false 表示落盘失败
   */
  void setCommandRunnerSaver(Predicate<String> handler) {
    commandRunnerSaver = handler;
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
    return footer.isSaveEnabled();
  }

  /**
   * 保存草稿（UI_DESIGN §9.3：校验 → 冲突检测 → 原子保存 + .bak → 更新来源 / 未保存状态）。
   *
   * <p>预览场景没有 saver：只清未保存状态，不写盘。</p>
   */
  void save() {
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
   * 从磁盘重新载入 Agents（Reload 按钮与冲突弹窗共用）：丢弃本地草稿。
   */
  void reloadFromDisk() {
    if (reloader == null) {
      return;
    }
    AcpConfig fresh = reloader.get();
    if (fresh == null) {
      showError(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RELOAD_FAILED));
      return;
    }
    applyConfig(fresh);
    setState("normal");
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
   * 设置 Agents 状态：normal / readonly / dirty / invalid / empty / check-ok / check-fail。
   *
   * @param next 状态
   */
  void setState(String next) {
    state = next == null || next.isBlank() ? "normal" : next;
    boolean readOnly = "readonly".equals(state);
    // 「empty」是预览场景显式指定的空态；生产路径上删到最后一个 Agent 也要切空态
    boolean empty = "empty".equals(state) || draft.agents().isEmpty();
    boolean dirty = "dirty".equals(state) || "invalid".equals(state)
        || !draft.equals(saved) || !runnerValue().equals(savedCommandRunner);
    boolean checkOk = "check-ok".equals(state);
    boolean checkFail = "check-fail".equals(state);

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

    openConfig.setText(I18n.get(readOnly
        ? I18nKeys.UI_SETTINGS_AGENTS_COPY_PATH : I18nKeys.UI_SETTINGS_AGENTS_OPEN));
    openConfig.setDisable(!readOnly && !FileActions.canReveal());

    footer.showUnsaved(dirty);
    footer.setSaveEnabled(dirty && !readOnly);

    // 预览场景：结果行状态由场景参数直接给，生产路径只在点 Check command 时出现。
    if (checkOk) {
      showAgentCheckResult(true, I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK_OK,
          "C:\\FableCode\\opencode.cmd"));
    } else if (checkFail) {
      showAgentCheckResult(false, I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK_MISSING,
          "opencode"));
    } else {
      hideAgentCheckResult();
    }
  }

  /**
   * 当前 Agents 状态。
   *
   * @return 状态名
   */
  String state() {
    return state;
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
  void showEditInvalid(StackPane host) {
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
   * 处理保存结果：成功清状态；冲突弹三选一；失败保留草稿并显示原因。
   */
  private void handleOutcome(SettingsPane.SaveOutcome outcome) {
    if (outcome == null) {
      outcome = SettingsPane.SaveOutcome.FAILED;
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
        setState("normal");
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
   * 命令行解释器分区：路径只读展示，靠文件选择框写入。
   *
   * <p>解释器只在 Agent 命令是脚本、且脚本里拆不出真实 exe 时才用得上
   * （见 {@code PlatformCommandResolver}）；可执行文件与 npm 批处理壳都直接起 exe，
   * 不经过任何 shell。</p>
   */
  private void buildCommandRunnerSection(VBox page) {
    VBox section = SettingsChrome.section(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER_SECTION));

    commandRunnerField = new FTextField("").mono();
    commandRunnerField.setEditable(false);
    commandRunnerField.setPrefWidth(300);
    commandRunnerField.setPromptText(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER_DEFAULT));

    FButton browse = SettingsChrome.mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER_BROWSE));
    browse.setOnAction(event -> chooseCommandRunner());
    FButton clear = SettingsChrome.mini(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER_CLEAR));
    clear.setOnAction(event -> stageCommandRunner(""));

    FFlex control = FFlex.row().gap(6).align(FFlex.Align.CENTER);
    control.add(commandRunnerField, browse, clear);

    section.getChildren().add(SettingsChrome.setRow(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_RUNNER),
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
      } catch (RuntimeException error) {
        // 路径不可用时用系统默认目录，不影响选择。
      }
    }
    File chosen = chooser.showOpenDialog(getScene() == null ? null : getScene().getWindow());
    if (chosen == null) {
      return;
    }
    stageCommandRunner(chosen.getAbsolutePath());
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
      Agent next = rows.stream().filter(row -> row.id().equals(keep)).findFirst()
          .orElse(rows.get(0));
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
    List<AgentProfile> agents = new ArrayList<>(draft.agents());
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
    List<AgentProfile> agents = new ArrayList<>(draft.agents());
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
    if ("readonly".equals(state)) {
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
    if ("readonly".equals(state) || id == null || id.isBlank()) {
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
      showAgentCheckResult(true, I18n.get(I18nKeys.UI_SETTINGS_AGENTS_CHECK_OK,
          hit.get().toString()));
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
    Node icon = LucideIcon.create(
        ok ? LucideIcon.Glyph.CHECK_CIRCLE : LucideIcon.Glyph.ALERT_CIRCLE,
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
   * 标记有未保存改动（只读时忽略）。
   */
  private void markDirty() {
    if ("readonly".equals(state)) {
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
    if ("readonly".equals(state)) {
      return;
    }
    boolean forced = "dirty".equals(state) || "invalid".equals(state);
    boolean dirty = forced || !draft.equals(saved) || !runnerValue().equals(savedCommandRunner);
    footer.showUnsaved(dirty);
    footer.setSaveEnabled(dirty);
  }

  /**
   * 清掉未保存提示并禁用保存按钮。
   */
  private void hideDirty() {
    footer.showUnsaved(false);
    footer.setSaveEnabled(false);
  }

  /**
   * 页脚错误提示（失败 / 冲突后保留草稿，只报原因）。
   */
  private void showError(String message) {
    footer.showError(message);
  }

  /**
   * 清掉页脚错误。
   */
  private void clearError() {
    footer.clearError();
  }

  /**
   * 弹窗宿主：优先用工作台覆盖层（压暗整个内容区），没有注入时退回最近的 StackPane 祖先。
   */
  private StackPane hostStack() {
    // 优先用工作台注入的覆盖层：模态弹窗要压暗**整个内容区**，
    // 退到「父节点」只会压暗设置页这张页签，左边栏与页签条还亮着。
    if (modalHost != null) {
      return modalHost;
    }
    Node node = getParent();
    while (node != null) {
      if (node instanceof StackPane stack) {
        return stack;
      }
      node = node.getParent();
    }
    return new StackPane();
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
}
