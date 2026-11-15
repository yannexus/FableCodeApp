package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FPopover;
import com.fablecode.ui.components.FPulse;
import com.fablecode.ui.components.FTextArea;
import com.fablecode.ui.conversation.ApprovalOption;
import com.fablecode.ui.conversation.ApprovalRequest;
import com.fablecode.ui.conversation.ApprovalResult;
import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.ConversationView;
import com.fablecode.ui.conversation.ErrorActionKind;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolState;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.AgentActivity;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.beans.binding.Bindings;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 会话页签：状态头 + 会话正文 + 输入器（原型 {@code .session-head} / {@code .chat-view} / {@code .composer}）。
 *
 * <p>
 * 视图只呈现传入的展示模型；发送、取消、审批应答都通过回调交给应用层。预览场景下回调为空实现，
 * 生产接线时替换成真实会话服务即可。
 * </p>
 */
public final class SessionPane extends VBox {

  /**
   * 会话级权限档位（来自 Agent 的 mode 列表，§7.3）。
   */
  public enum PermissionMode {
    /** 逐次询问。 */
    ASK(I18nKeys.UI_CHAT_PERMISSION_ASK, I18nKeys.UI_CHAT_PERMISSION_ASK_DESC,
        "fx-perm-guarded", LucideIcon.Glyph.LOCK),
    /** 允许文件编辑。 */
    EDITS(I18nKeys.UI_CHAT_PERMISSION_EDITS, I18nKeys.UI_CHAT_PERMISSION_EDITS_DESC,
        "fx-perm-guarded", LucideIcon.Glyph.PENCIL),
    /** 全部放行。 */
    ALL(I18nKeys.UI_CHAT_PERMISSION_ALL, I18nKeys.UI_CHAT_PERMISSION_ALL_DESC,
        "fx-perm-open", LucideIcon.Glyph.ALERT),
    /** 仅计划。 */
    PLAN(I18nKeys.UI_CHAT_PERMISSION_PLAN, I18nKeys.UI_CHAT_PERMISSION_PLAN_DESC,
        "fx-perm-guarded", LucideIcon.Glyph.SCROLL);

    /** 文案 key。 */
    private final String labelKey;

    /** 行为说明文案 key（两行版式的第二行）。 */
    private final String descKey;

    /** 视觉档位样式类。 */
    private final String styleClass;

    /** 图标。 */
    private final LucideIcon.Glyph glyph;

    PermissionMode(String labelKey, String descKey, String styleClass,
        LucideIcon.Glyph glyph) {
      this.labelKey = labelKey;
      this.descKey = descKey;
      this.styleClass = styleClass;
      this.glyph = glyph;
    }
  }

  /** 会话标题。 */
  private final Label titleLabel = new Label();

  /** 状态点。 */
  private final Region statusDot = new Region();

  /** 会话头「状态点 + 文案」成组，等待类状态整组呼吸。 */
  private final HBox statusGroup = new HBox(7);

  /** 会话头呼吸：连接 / 思考 / 等待审批 / 取消中。 */
  private final FPulse statusPulse = new FPulse(statusGroup);

  /** Agent · 状态。 */
  private final Label metaLabel = new Label();

  /** 详情按钮。 */
  private final FButton detailsButton;

  /** 待审批跳转。 */
  private final FButton approvalJump;

  /** 会话正文。 */
  private final ConversationView conversation = new ConversationView();

  /** 输入区。 */
  private final FTextArea input = new FTextArea();

  /** 输入提示。 */
  private final Label hint = new Label();

  /** Agent 选择器。 */
  private final FButton agentChip = new FButton();

  /** 权限档位选择器。 */
  private final FButton permissionChip = new FButton();

  /** 模型选择器：与 Agent / 权限档位共用 .fx-chip-button，不另造组件。 */
  private final FButton modelChip = new FButton();

  /** 模型选择浮层。 */
  private final FPopover modelPopover = new FPopover();

  /** 当前模型 id（不翻译，来自 Agent 声明）；未连接时为空串，芯片隐藏。 */
  private String modelName = "";

  /** 可选模型；由服务层从 session/new 的 configOptions 注入，预览由 fixture 注入。 */
  private List<String> modelOptions = List.of();

  /** 用户选择模型动作；服务回填不触发，防止循环请求。 */
  private Consumer<String> onModelSelected = model -> {};

  /** 注册真实模型切换回调。 */
  public void setOnModelSelected(Consumer<String> handler) {
    onModelSelected = handler == null ? model -> {} : handler;
  }

  /** 发送按钮。 */
  private final FButton send = FButton.of(I18n.get(I18nKeys.UI_CHAT_SEND), FButton.Variant.PRIMARY)
      .icon(LucideIcon.create(LucideIcon.Glyph.ARROW_UP, 15, "fx-send-icon"))
      .size(FButton.Size.COMPACT);

  /** 停止按钮。 */
  private final FButton stop = FButton.of(I18n.get(I18nKeys.UI_CHAT_STOP), FButton.Variant.DANGER)
      .icon(LucideIcon.create(LucideIcon.Glyph.SQUARE, 13, "fx-stop-icon"))
      .size(FButton.Size.COMPACT);

  /** 当前状态。 */
  private SessionState state = SessionState.IDLE;

  /**
   * 是否正在回放历史会话。
   *
   * <p>回放期间数据仍在陆续到达，不能当作「运行中的任务」：显示可用的发送位但禁用，
   * 不提供 Stop（此时点击 Stop 也不会生效）。</p>
   */
  private boolean restoring;

  /** 是否已经选定工作区；便携版首次启动为空工作区，此时不能发送。 */
  private boolean workspaceReady = true;

  /** 状态变化回调（状态栏用）。 */
  private Runnable onStateChanged = () -> {
  };

  /** 当前权限档位。 */
  private PermissionMode permissionMode = PermissionMode.EDITS;

  /** Agent 名称（不翻译）。 */
  private String agentName = "";

  /** 可选 Agent（来自 acp/acp.json；预览由 fixture 注入）。 */
  private List<WorkbenchModel.Agent> agents = List.of();

  /** 选中 Agent 回调（参数是配置 id）。 */
  private Consumer<String> onAgentSelected = id -> {
  };

  /** 详情浮层里的会话 id（不翻译）。 */
  private String sessionId = "";

  /** 工作目录（不翻译）。 */
  private String sessionCwd = "";

  /** 创建时间展示值（不翻译）。 */
  private String sessionCreated = "";

  /** 会话 id 变化回调（左栏会话列表同步选中态）。 */
  private Consumer<String> onSessionIdChanged = id -> {
  };

  /** 发送回调。 */
  private Consumer<String> onSend = text -> {
  };

  /** 停止回调。 */
  private Runnable onStop = () -> {
  };

  /** 错误动作回调。 */
  private Consumer<ErrorActionKind> onErrorAction = kind -> {
  };

  /** 权限档位变化回调（由应用层接到真实审批策略）。 */
  private Consumer<PermissionMode> onPermissionModeChanged = mode -> {
  };

  /** 上次已渲染的输入器展示签名；只有它变化才重建芯片。 */
  private String composerSignature = "";

  /** 待审批状态属性（状态栏 / 页签点用）。 */
  private final BooleanProperty approvalPending = new SimpleBooleanProperty(this, "approvalPending");

  /** 会话流是否为空（用于状态栏「no messages yet」）。 */
  private boolean emptyThread = true;

  /** 正在运行的工具摘要（状态栏用）。 */
  private String runningSummary = "";

  /** Agent 细粒度活动（Thinking / tool / approval）。 */
  private AgentActivity agentActivity = AgentActivity.READY;

  /** 运行中工具的状态短语（如 Running command / Editing file）。 */
  private String activityPhrase = "";

  /** 待审批的工具名（状态栏用）。 */
  private String pendingTool = "";

  /** 详情浮层。 */
  private final FPopover detailsPopover = new FPopover();

  /** Agent 浮层。 */
  private final FPopover agentPopover = new FPopover();

  /** 权限浮层。 */
  private final FPopover permissionPopover = new FPopover();

  /**
   * 构造会话页签。
   *
   * @param title 会话标题
   */
  public SessionPane(String title) {
    getStyleClass().add("fx-session-pane");
    titleLabel.setText(title == null ? "" : title);
    titleLabel.getStyleClass().add("fx-session-title");

    detailsButton = FButton.of(I18n.get(I18nKeys.UI_SESSION_DETAILS), FButton.Variant.BARE)
        .icon(LucideIcon.create(LucideIcon.Glyph.CHEVRON_DOWN, 13, "fx-session-details-icon"))
        .size(FButton.Size.MINI);
    detailsButton.getStyleClass().add("fx-session-details");
    // 位置 / 开关都交给组件：这里只声明「向下展开」和「展开前重建内容」
    detailsPopover.attach(detailsButton, FPopover.Placement.BELOW)
        .onBeforeShow(this::rebuildDetails);

    approvalJump = FButton.of(I18n.get(I18nKeys.UI_APPROVAL_REVIEW), FButton.Variant.BARE)
        .icon(LucideIcon.create(LucideIcon.Glyph.ALERT, 13, "fx-approval-jump-icon"))
        .size(FButton.Size.TINY);
    approvalJump.getStyleClass().add("fx-approval-jump");
    approvalJump.setOnAction(event -> conversation.scrollToApproval());

    VBox.setVgrow(conversation, Priority.ALWAYS);
    conversation.setOnErrorAction(kind -> onErrorAction.accept(kind));

    getChildren().addAll(buildHeader(), conversation, buildComposer());

    configureComposer();
    configurePickers();
    rebuildPickers();
    updateComposer();
  }

  /**
   * 状态头（原型 {@code .session-head}）。
   */
  private Node buildHeader() {
    statusDot.getStyleClass().add("fx-session-dot");
    statusDot.setMinSize(6, 6);
    statusDot.setPrefSize(6, 6);
    statusDot.setMaxSize(6, 6);

    metaLabel.getStyleClass().add("fx-session-meta");

    // 状态点与状态文案成组：等待类状态整组呼吸，右侧按钮不跟着闪。
    statusGroup.setAlignment(Pos.CENTER_LEFT);
    statusGroup.getChildren().addAll(statusDot, metaLabel);

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    HBox meta = new HBox(7, statusGroup, spacer, approvalJump, detailsButton);
    meta.getStyleClass().add("fx-session-head");
    meta.setAlignment(Pos.CENTER_LEFT);

    VBox.setMargin(meta, javafx.geometry.Insets.EMPTY);
    return meta;
  }

  /**
   * 输入器（原型 {@code .composer}）。
   */
  private Node buildComposer() {
    input.setPromptText(I18n.get(agentName.isBlank()
        ? I18nKeys.UI_CHAT_PLACEHOLDER : I18nKeys.UI_CHAT_PLACEHOLDER_AGENT, agentName));
    input.autoGrow(52, 200);
    input.borderless();
    input.setAccessibleText(I18n.get(I18nKeys.UI_CHAT_INPUT_LABEL));

    hint.getStyleClass().add("fx-composer-hint");
    // 快捷键说明从操作栏移到 Send：空闲时操作栏不再和输入区抢宽度。
    send.tooltip(I18n.get(I18nKeys.UI_COMPOSER_HINT_IDLE));

    agentChip.size(FButton.Size.MINI);
    permissionChip.size(FButton.Size.MINI);
    agentChip.getStyleClass().addAll("fx-chip-button", "fx-agent-chip");
    permissionChip.getStyleClass().addAll("fx-chip-button", "fx-perm-chip");
    modelChip.size(FButton.Size.MINI);
    modelChip.getStyleClass().add("fx-chip-button");
    // 原型 .btn-chip 的箭头是 SVG chevron-down，不是文本尖括号；三个芯片统一用 graphic 承载内容
    for (FButton chip : new FButton[] {agentChip, modelChip, permissionChip}) {
      chip.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
    }

    // 960 宽时操作栏只有 558px（内容需要 566），HBox 会按比例压缩每个子节点，
    // 结果连 Send 都被省略成「Se…」。芯片与按钮是固定文案的控件，不允许被压。
    for (javafx.scene.control.Control fixed : new javafx.scene.control.Control[] {
        agentChip, permissionChip, modelChip, send, stop}) {
      fixed.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
    }
    hint.setMinWidth(0);

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    HBox bar = new HBox(8, agentChip, modelChip, permissionChip, hint, spacer, send, stop);
    bar.getStyleClass().add("fx-composer-bar");
    bar.setAlignment(Pos.CENTER_LEFT);

    // 空闲快捷键提示已移到 Send 的 tooltip；这里只保留运行 / 恢复 / 失败等状态说明。
    // 操作栏放不下时整条省掉辅助信息（UI_DESIGN §3 降级规则），
    // 半截的「Task running · Stop to can…」比不显示更难读。
    // 960 操作栏 558、1440 是 840；600 这一档留出了 Claude Code 这类更宽芯片的余量。
    hint.visibleProperty().bind(Bindings.createBooleanBinding(
        () -> !hint.getText().isBlank() && bar.getWidth() > 600,
        hint.textProperty(), bar.widthProperty()));
    hint.managedProperty().bind(hint.visibleProperty());

    VBox composer = new VBox(input, bar);
    composer.getStyleClass().add("fx-composer");
    composer.setMaxWidth(840);
    // 原型 .composer:focus-within 把外框染成半透明主色；JavaFX 无此伪类，手工按输入框焦点置位
    PseudoClass focusWithin = PseudoClass.getPseudoClass("focus-within");
    input.focusedProperty().addListener((obs, wasFocused, focused) ->
        composer.pseudoClassStateChanged(focusWithin, focused));

    StackPane wrap = new StackPane(composer);
    wrap.getStyleClass().add("fx-composer-wrap");
    return wrap;
  }

  /**
   * 芯片内容：可选前置图标 + 文字 + 下拉 chevron（原型 {@code .btn-chip svg}）。
   *
   * @param text    芯片文字
   * @param leading 前置图标（权限档位用，其余为 null）
   * @return 内容节点
   */
  private static Node chipContent(String text, Node leading) {
    HBox box = new HBox(5);
    box.setAlignment(Pos.CENTER_LEFT);
    if (leading != null) {
      box.getChildren().add(leading);
    }
    Label label = new Label(text);
    label.getStyleClass().add("fx-chip-label");
    box.getChildren().addAll(label,
        LucideIcon.create(LucideIcon.Glyph.CHEVRON_DOWN, 13, "fx-chip-chevron"));
    return box;
  }

  /**
   * 输入与发送 / 停止联动。
   */
  private void configureComposer() {
    input.textProperty().addListener((obs, oldValue, value) -> updateComposer());
    send.setOnAction(event -> {
      String text = input.getText();
      // 没有工作区就没有 ACP 会话；输入框虽可编辑，但发送必须在这里也拦一道。
      if (!workspaceReady || restoring || text == null || text.isBlank()
          || (state != SessionState.IDLE && state != SessionState.FAILED)) {
        return;
      }
      onSend.accept(text);
      input.clear();
    });
    stop.setOnAction(event -> onStop.run());
    input.setOnKeyPressed(event -> {
      if (event.getCode() == javafx.scene.input.KeyCode.ENTER
          && !event.isShiftDown()
          && workspaceReady
          && !restoring
          && (state == SessionState.IDLE || state == SessionState.FAILED)) {
        send.fire();
        event.consume();
      }
    });
  }

  /**
   * Agent / 权限选择浮层。
   *
   * <p>
   * 三个浮层都从**芯片正上方**展开、卡片左缘与芯片左缘对齐，并且互斥展开（原型 06-agent-picker.js）。
   * 位置、互斥、开关全部由 {@code FPopover} 统一处理：调用点只声明「绑哪个按钮、朝哪边开」，
   * 不写 {@code setOnAction}、不判断 {@code isShowing()}、不留任何「关掉又弹回来」的时序分支。
   * </p>
   */
  private void configurePickers() {
    // 同组互斥：打开一个，另外两个自动收起（不再在调用点手动 hide）
    agentPopover.group("composer").attach(agentChip, FPopover.Placement.ABOVE)
        .onBeforeShow(this::rebuildPickers);
    permissionPopover.group("composer").attach(permissionChip, FPopover.Placement.ABOVE)
        .onBeforeShow(this::rebuildPickers);
    modelPopover.group("composer").attach(modelChip, FPopover.Placement.ABOVE)
        .onBeforeShow(this::rebuildPickers);

    rebuildDetails();
    rebuildPickers();
  }

  /**
   * 重建详情浮层：只展示服务层实际给出的值，不编造会话 id / 目录 / 时间。
   */
  private void rebuildDetails() {
    detailsPopover.clear();
    detailsPopover.addTitle(I18n.get(I18nKeys.UI_SESSION_DETAILS_TITLE));
    if (!sessionId.isBlank()) {
      detailsPopover.addNode(detailsRow(I18n.get(I18nKeys.UI_SESSION_ID), sessionId));
    }
    detailsPopover.addNode(detailsRow(I18n.get(I18nKeys.UI_SESSION_AGENT), agentName));
    if (!sessionCwd.isBlank()) {
      detailsPopover.addNode(detailsRow(I18n.get(I18nKeys.UI_SESSION_CWD), sessionCwd));
    }
    if (!sessionCreated.isBlank()) {
      detailsPopover.addNode(detailsRow(I18n.get(I18nKeys.UI_SESSION_CREATED), sessionCreated));
    }
  }

  /**
   * 重建 Agent / 权限浮层内容。
   */
  private void rebuildPickers() {
    // 三个浮层是同一个 FPopover 组件，统一宽度 240；不设会被长脚注撑到 500px 以上。
    // 原型 .perm-pop 的 336 是给两行描述预留的，Java 侧 D-022 未实现两行，无需加宽。
    agentPopover.clear();
    agentPopover.width(240);
    agentPopover.addTitle(I18n.get(I18nKeys.UI_COMPOSER_AGENT_TITLE));
    for (WorkbenchModel.Agent agent : agents) {
      if (!agent.enabled()) {
        continue;
      }
      agentPopover.addItem(agent.name(), null, () -> selectAgent(agent))
          .checked(agent.name().equals(agentName));
    }
    agentPopover.addSeparator();
    agentPopover.addItem(I18n.get(I18nKeys.UI_COMPOSER_MANAGE_AGENTS),
        LucideIcon.create(LucideIcon.Glyph.SETTINGS, 14, "fx-popover-icon"), () -> {
        });

    permissionPopover.clear();
    permissionPopover.width(240);
    permissionPopover.addTitle(I18n.get(I18nKeys.UI_CHAT_PERMISSION_PICKER));
    for (PermissionMode mode : PermissionMode.values()) {
      permissionPopover.addItem(I18n.get(mode.labelKey),
              LucideIcon.create(mode.glyph, 15, "fx-popover-icon"),
              () -> setPermissionMode(mode))
          .description(I18n.get(mode.descKey))
          .checked(mode.equals(permissionMode));
    }
    Label foot = new Label(I18n.get(permissionMode == PermissionMode.ALL
        ? I18nKeys.UI_CHAT_PERMISSION_FOOT_OPEN : I18nKeys.UI_CHAT_PERMISSION_FOOT));
    foot.getStyleClass().add("fx-perm-foot");
    foot.setWrapText(true);
    permissionPopover.addNode(foot);

    modelPopover.clear();
    modelPopover.width(240);
    modelPopover.addTitle(I18n.get(I18nKeys.UI_COMPOSER_MODEL_TITLE));
    for (String model : modelOptions) {
      modelPopover.addItem(model, null, () -> setModelName(model))
          .checked(model.equals(modelName));
    }
    Label modelFoot = new Label(I18n.get(I18nKeys.UI_COMPOSER_MODEL_FOOT));
    modelFoot.getStyleClass().add("fx-model-foot");
    modelFoot.setWrapText(true);
    modelPopover.addNode(modelFoot);
  }

  /**
   * 一行详情键值。
   */
  private static Node detailsRow(String key, String value) {
    Label keyLabel = new Label(key);
    keyLabel.getStyleClass().add("fx-session-details-key");
    keyLabel.setMinWidth(92);
    Label valueLabel = new Label(value);
    valueLabel.getStyleClass().add("fx-session-details-value");
    valueLabel.setWrapText(true);
    HBox.setHgrow(valueLabel, Priority.ALWAYS);
    HBox row = new HBox(10, keyLabel, valueLabel);
    row.getStyleClass().add("fx-session-details-row");
    row.setAlignment(Pos.TOP_LEFT);
    return row;
  }

  /**
   * 按状态刷新输入器。
   */
  private void updateComposer() {
    updateComposerAvailability();
    updateComposerPresentation();
  }

  /** 只改「能不能发 / 能不能停」：每次按键都要跑，不重建任何芯片内容。 */
  private void updateComposerAvailability() {
    boolean idle = state == SessionState.IDLE;
    boolean running = state == SessionState.RUNNING || state == SessionState.WAITING;
    boolean failed = state == SessionState.FAILED;
    // 运行/审批期间允许编辑下一条草稿，只限制发送，不给输入区套禁用样式。
    // 历史回放是「连接中」而不是「运行中」：保留发送位但禁用，不显示 Stop。
    // 没有工作区时不创建 ACP 会话，发送必须禁掉，避免 Agent 用错 cwd。
    boolean canSend = workspaceReady && !restoring && (idle || failed);
    boolean showSend = !running || restoring;

    send.setVisible(showSend);
    send.setManaged(showSend);
    send.setDisable(!canSend || input.getText() == null || input.getText().isBlank());
    stop.setVisible(running && !restoring);
    stop.setManaged(running && !restoring);

    // 输入区始终保留常规外观与可编辑状态：borderless TextArea 一旦 :disabled，
    // 内层 scroll-pane / content 会露出凹陷底色，和 composer 外壳之间出现一道断层。
    // 没有工作区时只禁用 Send（canSend 为 false），让按钮表达「现在不能发」。
    agentChip.setDisable(running || !workspaceReady);
    permissionChip.setDisable(running || !workspaceReady);
    modelChip.setDisable(running || !workspaceReady);
  }

  /**
   * 设置工作区是否已就绪；未就绪时只禁用发送，输入区保持常规外观并提示先打开文件夹。
   *
   * @param value true 表示已有工作区
   */
  public void setWorkspaceReady(boolean value) {
    if (workspaceReady == value) {
      return;
    }
    workspaceReady = value;
    updateComposer();
  }

  /**
   * 工作区是否已就绪。
   *
   * @return true 表示可以开始对话
   */
  public boolean isWorkspaceReady() {
    return workspaceReady;
  }

  /** 状态 / Agent / 模型 / 权限 / 活动变化时才重建芯片，避免每个按键重排输入器。 */
  private void updateComposerPresentation() {
    String signature = state + "|" + restoring + "|" + workspaceReady + "|" + agentName + "|"
        + modelName + "|" + permissionMode + "|" + agentActivity;
    if (signature.equals(composerSignature)) {
      return;
    }
    composerSignature = signature;

    String hintText = !workspaceReady
        ? I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY)
        : restoring
            ? I18n.get(I18nKeys.UI_CHAT_COMPOSER_RESTORING)
            : switch (state) {
              case IDLE -> "";
              case RUNNING -> I18n.get(I18nKeys.UI_CHAT_COMPOSER_RUNNING);
              case WAITING -> I18n.get(I18nKeys.UI_CHAT_COMPOSER_WAITING);
              case FAILED -> I18n.get(I18nKeys.UI_COMPOSER_HINT_ERROR);
            };
    hint.setText(hintText);

    statusDot.getStyleClass().removeAll("fx-session-dot-ready", "fx-session-dot-busy",
        "fx-session-dot-wait", "fx-session-dot-error");
    statusDot.getStyleClass().add(switch (state) {
      case IDLE -> "fx-session-dot-ready";
      case RUNNING -> "fx-session-dot-busy";
      case WAITING -> "fx-session-dot-wait";
      case FAILED -> "fx-session-dot-error";
    });

    // 三个芯片是输入器的固定结构，不因数据未到而整个消失（用户会以为组件被删了）。
    // 数据缺席时只写占位文案，不编造 Agent / 模型名：真实列表分别来自 acp.json
    // 与 ACP session/new 的 configOptions，连接后由 setAgents / setModelOptions 覆盖。
    boolean hasAgent = !agentName.isBlank();
    String agentLabel = hasAgent ? agentName : I18n.get(I18nKeys.UI_SESSION_AGENT_UNKNOWN);
    agentChip.setGraphic(chipContent(agentLabel, null));
    agentChip.setAccessibleText(agentLabel);
    agentChip.setVisible(true);
    agentChip.setManaged(true);
    metaLabel.setText(hasAgent
        ? agentName + " \u00b7 " + stateText()
        : stateText());
    // 会话级等待：连接 / 思考 / 等待审批 / 取消中让状态组呼吸；工具运行交给行内扫光。
    statusPulse.setActive(agentActivity == AgentActivity.CONNECTING
        || agentActivity == AgentActivity.THINKING
        || agentActivity == AgentActivity.WAITING_APPROVAL
        || agentActivity == AgentActivity.CANCELLING);
    boolean active = agentActivity != AgentActivity.READY && agentActivity != AgentActivity.FAILED;
    // 底部活动行与页签共用同一份状态文案，避免 Working / Thinking 两套措辞。
    conversation.setActivity(active ? stateText() : "",
        agentActivity != AgentActivity.WAITING_APPROVAL);
    String modelLabel = modelName == null || modelName.isBlank()
        ? I18n.get(I18nKeys.UI_COMPOSER_MODEL_UNKNOWN) : modelName;
    modelChip.setGraphic(chipContent(modelLabel, null));
    modelChip.setAccessibleText(modelLabel);
    modelChip.setVisible(true);
    modelChip.setManaged(true);
    permissionChip.setGraphic(chipContent(I18n.get(permissionMode.labelKey),
        LucideIcon.create(permissionMode.glyph, 13, "fx-perm-chip-icon")));
    permissionChip.setAccessibleText(I18n.get(permissionMode.labelKey));
    permissionChip.getStyleClass().removeAll("fx-perm-guarded", "fx-perm-open");
    permissionChip.getStyleClass().add(permissionMode.styleClass);

    input.setPromptText(!workspaceReady
        ? I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY)
        : restoring
            ? I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_RESTORING)
            : switch (state) {
              case IDLE, FAILED -> agentName.isBlank()
                  ? I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER)
                  : I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_AGENT, agentName);
              case RUNNING -> I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_RUNNING);
              case WAITING -> I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_WAITING);
            });
  }

  /**
   * 当前状态文案（不翻译 Agent 名）。
   *
   * @return 展示文案
   */
  private String stateText() {
    return switch (agentActivity) {
      case READY -> I18n.get(I18nKeys.UI_AGENT_STATUS_READY);
      case CONNECTING -> I18n.get(I18nKeys.UI_AGENT_STATUS_CONNECTING);
      // 与底部活动行共用 Working：会话页签 / 标题 / 活动行不能再各叫一个名字。
      case THINKING -> I18n.get(I18nKeys.UI_CHAT_ACTIVITY_WORKING);
      case RUNNING_TOOL -> activityPhrase.isBlank()
          ? I18n.get(I18nKeys.UI_SESSION_BUSY)
          : activityPhrase;
      case WAITING_APPROVAL -> I18n.get(I18nKeys.UI_AGENT_STATUS_WAITING_APPROVAL);
      case CANCELLING -> I18n.get(I18nKeys.UI_AGENT_STATUS_CANCELLING);
      case FAILED -> I18n.get(I18nKeys.UI_SESSION_FAILED);
    };
  }

  /**
   * 设置标题。
   *
   * @param title 标题
   */
  public void setSessionTitle(String title) {
    titleLabel.setText(title == null ? "" : title);
  }

  /**
   * 取标题。
   *
   * @return 标题
   */
  public String sessionTitle() {
    return titleLabel.getText();
  }

  /**
   * 设置 Agent 名。
   *
   * @param name 名称（不翻译）
   */
  public void setAgentName(String name) {
    agentName = name == null ? "" : name;
    rebuildDetails();
    updateComposer();
  }

  /**
   * 当前 Agent 名。
   *
   * @return 名称；未连接时为空串
   */
  public String agentName() {
    return agentName;
  }

  /**
   * 注入可选 Agent（来自 acp/acp.json；预览由 fixture 注入）。
   *
   * @param values Agent 列表
   */
  public void setAgents(List<WorkbenchModel.Agent> values) {
    agents = values == null ? List.of() : List.copyOf(values);
    if (agentName.isBlank()) {
      agents.stream()
          .filter(WorkbenchModel.Agent::enabled)
          .findFirst()
          .ifPresent(agent -> agentName = agent.name());
    }
    rebuildPickers();
    updateComposer();
  }

  /**
   * 选中 Agent：更新展示名并交给控制器切换到下一个会话。
   *
   * @param agent Agent
   */
  private void selectAgent(WorkbenchModel.Agent agent) {
    agentName = agent.name();
    agentPopover.hide();
    rebuildPickers();
    updateComposer();
    onAgentSelected.accept(agent.id());
  }

  /**
   * 选中 Agent 回调。
   *
   * @param callback 回调（参数是配置 id）
   */
  public void setOnAgentSelected(Consumer<String> callback) {
    onAgentSelected = callback == null ? id -> {
    } : callback;
  }

  /**
   * 设置详情浮层里的会话信息。
   *
   * @param id      会话 id（不翻译，空串表示尚未建会话）
   * @param cwd     工作目录（不翻译）
   * @param created 创建时间展示值（不翻译）
   */
  public void setSessionDetails(String id, String cwd, String created) {
    applySessionId(id);
    sessionCwd = cwd == null ? "" : cwd;
    sessionCreated = created == null ? "" : created;
    rebuildDetails();
  }

  /**
   * 更新详情里的会话 id（服务层建会话后回填）。
   *
   * @param id 会话 id
   */
  public void setSessionId(String id) {
    applySessionId(id);
    rebuildDetails();
  }

  /**
   * 当前 ACP 会话 id（会话列表合并运行态时用）。
   *
   * @return 会话 id；未建立时为空串
   */
  public String sessionId() {
    return sessionId;
  }

  /**
   * 会话 id 变化回调：历史回放 / 新建会话拿到真实 id 后，左栏列表据此同步选中态。
   *
   * @param callback 回调；null 表示清空
   */
  public void setOnSessionIdChanged(Consumer<String> callback) {
    onSessionIdChanged = callback == null ? id -> {
    } : callback;
  }

  /**
   * 只在一个会话 id 真正变化时通知外部，避免重复重建列表。
   *
   * @param id 会话 id
   */
  private void applySessionId(String id) {
    String next = id == null ? "" : id;
    if (next.equals(sessionId)) {
      return;
    }
    sessionId = next;
    onSessionIdChanged.accept(next);
  }

  /**
   * 设置当前模型 id（不翻译）。
   *
   * @param name 模型 id
   */
  private void setModelName(String name) {
    modelName = name == null || name.isBlank() ? "" : name;
    rebuildPickers();
    updateComposer();
    onModelSelected.accept(modelName);
  }

  /**
   * 由服务层注入可选模型（来源：session/new 的 configOptions）。
   *
   * @param models 模型 id 列表
   */
  public void setModelOptions(List<String> models) {
    applyModelOptions(models, null);
  }

  /**
   * 由服务层注入可选模型与 Agent 声明的当前值。
   *
   * <p>
   * 空列表表示能力未就绪，芯片隐藏。current 有效时优先用它，否则当前值不在新列表里时取第一项。
   * </p>
   *
   * @param models  模型 id 列表
   * @param current Agent 声明的当前模型 id
   */
  public void setModelOptions(List<String> models, String current) {
    applyModelOptions(models, current);
  }

  private void applyModelOptions(List<String> models, String current) {
    modelOptions = models == null || models.isEmpty() ? List.of() : List.copyOf(models);
    if (current != null && !current.isBlank() && modelOptions.contains(current)) {
      modelName = current;
    } else if (!modelOptions.contains(modelName)) {
      modelName = modelOptions.isEmpty() ? "" : modelOptions.get(0);
    }
    rebuildPickers();
    updateComposer();
  }

  /**
   * 当前模型 id。
   *
   * @return 模型 id；能力未就绪时为空串
   */
  public String modelName() {
    return modelName;
  }

  /**
   * 标题栏用的「Agent · 状态」文本。
   *
   * @return 文本
   */
  public String metaText() {
    return agentName.isBlank() ? stateText() : agentName + " \u00b7 " + stateText();
  }

  /**
   * 设置历史回放状态。
   *
   * @param value true 表示正在回放；此时发送位保留但禁用，Stop 隐藏
   */
  public void setRestoring(boolean value) {
    if (restoring == value) {
      return;
    }
    restoring = value;
    updateComposer();
  }

  /**
   * 是否正在回放历史。
   *
   * @return true 表示回放中
   */
  public boolean isRestoring() {
    return restoring;
  }

  /**
   * 设置状态。
   *
   * @param value 状态
   */
  public void setState(SessionState value) {
    state = value == null ? SessionState.IDLE : value;
    if (state == SessionState.IDLE) {
      agentActivity = AgentActivity.READY;
      activityPhrase = "";
    } else if (state == SessionState.RUNNING) {
      if (agentActivity == AgentActivity.READY || agentActivity == AgentActivity.FAILED) {
        agentActivity = AgentActivity.THINKING;
      }
    } else if (state == SessionState.WAITING) {
      agentActivity = AgentActivity.WAITING_APPROVAL;
    } else if (state == SessionState.FAILED) {
      agentActivity = AgentActivity.FAILED;
    }
    updateComposer();
    onStateChanged.run();
  }

  /**
   * 设置 Agent 细粒度活动。
   *
   * @param activity 活动阶段
   * @param phrase   运行中工具的状态短语，可为空
   */
  public void setAgentActivity(AgentActivity activity, String phrase) {
    agentActivity = activity == null ? AgentActivity.READY : activity;
    activityPhrase = phrase == null ? "" : phrase;
    updateComposer();
    onStateChanged.run();
  }

  /** 当前 Agent 活动阶段。 */
  public AgentActivity agentActivity() {
    return agentActivity;
  }

  /**
   * 会话头状态是否在呼吸（验收用）。
   *
   * @return true 表示正在播放
   */
  public boolean isStatusPulsing() {
    return statusPulse.isRunning();
  }

  /** 状态栏使用的 Agent 活动文案。 */
  public String activityText() {
    return stateText();
  }

  /**
   * 状态变化回调（用于状态栏跟着 Running / Waiting / Failed 更新）。
   *
   * @param callback 回调；null 表示清空
   */
  public void setOnStateChanged(Runnable callback) {
    onStateChanged = callback == null ? () -> {
    } : callback;
  }

  /**
   * 取状态。
   *
   * @return 状态
   */
  public SessionState state() {
    return state;
  }

  /**
   * 设置权限档位。
   *
   * @param mode 档位
   */
  public void setPermissionMode(PermissionMode mode) {
    permissionMode = mode == null ? PermissionMode.EDITS : mode;
    updateComposer();
    onPermissionModeChanged.accept(permissionMode);
  }

  /**
   * 订阅权限档位变化；调用方负责把它落到真实审批策略上。
   *
   * @param callback 回调；{@code null} 表示取消订阅
   */
  public void setOnPermissionModeChanged(Consumer<PermissionMode> callback) {
    onPermissionModeChanged = callback == null ? mode -> {
    } : callback;
  }

  /**
   * 取权限档位。
   *
   * @return 档位
   */
  public PermissionMode permissionMode() {
    return permissionMode;
  }

  /**
   * 永久销毁会话页：解除浮层的场景过滤器与触发绑定，避免场景强引用整棵会话树。
   */
  public void dispose() {
    modelPopover.dispose();
    detailsPopover.dispose();
    agentPopover.dispose();
    permissionPopover.dispose();
  }

  /**
   * 装载条目。
   *
   * @param items 条目
   */
  public void setItems(List<ConversationItem> items) {
    conversation.setItems(items);
    emptyThread = items.isEmpty();
    runningSummary = "";
    pendingTool = "";
    String running = "";
    String queued = "";
    for (ConversationItem item : items) {
      if (item instanceof ApprovalRequest request) {
        pendingTool = request.toolName();
      } else if (item instanceof ChatMessage message) {
        for (ToolActivity tool : message.tools()) {
          String summary = tool.target().isBlank()
              ? tool.name() : tool.name() + " " + tool.target();
          if (tool.state() == ToolState.RUNNING) {
            running = summary;
          } else if (tool.state() == ToolState.QUEUED) {
            queued = summary;
          }
        }
      }
    }
    runningSummary = running.isBlank() ? queued : running;
    boolean pending = items.stream().anyMatch(ApprovalRequest.class::isInstance);
    approvalPending.set(pending);
    approvalJump.setVisible(pending);
    approvalJump.setManaged(pending);
    if (pending) {
      conversation.scrollToApproval();
    }
  }

  /**
   * 会话流是否为空。
   *
   * @return 没有任何条目时为 true
   */
  public boolean isEmpty() {
    return emptyThread;
  }

  /**
   * 正在运行的工具摘要。
   *
   * @return 形如 {@code Run mvn -q ...}；没有运行中的工具时为空串
   */
  public String runningSummary() {
    return runningSummary;
  }

  /**
   * 待审批的工具名。
   *
   * @return 工具名；没有待审批请求时为空串
   */
  public String pendingTool() {
    return pendingTool;
  }

  /**
   * 追加一个条目（保留流式节点），用于运行中插入审批块。
   *
   * @param item 条目
   */
  public void addItem(ConversationItem item) {
    conversation.appendItem(item);
    emptyThread = false;
    if (item instanceof ApprovalRequest request) {
      pendingTool = request.toolName();
      approvalPending.set(true);
      approvalJump.setVisible(true);
      approvalJump.setManaged(true);
      conversation.scrollToApproval();
    }
  }

  /**
   * 把审批块就地替换成结果行。
   *
   * @param request 已决定的请求
   * @param result  结果
   */
  public void resolveApproval(ApprovalRequest request, ApprovalResult result) {
    conversation.resolveApproval(request, result);
    pendingTool = "";
    approvalPending.set(false);
    approvalJump.setVisible(false);
    approvalJump.setManaged(false);
  }

  /**
   * 更新当前工具段（运行中实时刷新，不重建消息列）。
   *
   * @param tools 工具活动（顺序即执行顺序）
   */
  public void updateTools(List<ToolActivity> tools) {
    conversation.updateToolSegment(tools);
    emptyThread = false;
    String running = "";
    String queued = "";
    for (ToolActivity tool : tools) {
      String summary = tool.target().isBlank()
          ? tool.displayName() : tool.displayName() + " " + tool.target();
      if (tool.state() == ToolState.RUNNING) {
        running = summary;
      } else if (tool.state() == ToolState.QUEUED) {
        queued = summary;
      }
    }
    runningSummary = running.isBlank() ? queued : running;
  }

  /**
   * 更新当前工具段的临时思考文本；没有工具段时无效果。
   *
   * @param text 推理全文；空串表示退出思考态
   */
  public void setToolThinking(String text) {
    conversation.setToolThinking(text);
  }

  /**
   * 工具段收尾：后续正文另起一条消息。
   */
  public void endToolSegment() {
    conversation.endToolSegment();
  }

  /**
   * 用空态替换正文。
   *
   * @param empty 空态节点
   */
  public void showEmpty(Node empty) {
    emptyThread = true;
    conversation.showEmpty(empty);
    approvalPending.set(false);
    approvalJump.setVisible(false);
    approvalJump.setManaged(false);
  }

  /**
   * 会话正文。
   *
   * @return 正文
   */
  public ConversationView conversation() {
    return conversation;
  }

  /**
   * 输入框。
   *
   * @return 输入区
   */
  public FTextArea input() {
    return input;
  }

  /**
   * 发送回调。
   *
   * @param callback 回调
   */
  public void setOnSend(Consumer<String> callback) {
    onSend = callback == null ? text -> {
    } : callback;
  }

  /**
   * 停止回调。
   *
   * @param callback 回调
   */
  public void setOnStop(Runnable callback) {
    onStop = callback == null ? () -> {
    } : callback;
  }

  /**
   * 错误动作回调。
   *
   * @param callback 回调
   */
  public void setOnErrorAction(Consumer<ErrorActionKind> callback) {
    onErrorAction = callback == null ? kind -> {
    } : callback;
    conversation.setOnErrorAction(onErrorAction);
  }

  /**
   * 审批回调。
   *
   * @param decision 选择
   * @param cancel   取消
   */
  public void setOnApproval(BiConsumer<ApprovalRequest, ApprovalOption> decision,
                            Consumer<ApprovalRequest> cancel) {
    conversation.setOnApproval(decision, cancel);
  }

  /**
   * 待审批属性。
   *
   * @return 属性
   */
  public BooleanProperty approvalPendingProperty() {
    return approvalPending;
  }

  /**
   * 重建选择器（Agent 列表 / 档位文案随语言可能变化）。
   */
  public void refreshPickers() {
    rebuildPickers();
    updateComposer();
  }

  /**
   * 让输入框获得焦点。
   */
  public void focusInput() {
    input.requestFocus();
  }
}
