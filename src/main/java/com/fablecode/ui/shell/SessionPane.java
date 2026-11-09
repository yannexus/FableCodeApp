package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FIconButton;
import com.fablecode.ui.components.FPopover;
import com.fablecode.ui.components.FTextArea;
import com.fablecode.ui.conversation.ApprovalOption;
import com.fablecode.ui.conversation.ApprovalRequest;
import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.ConversationView;
import com.fablecode.ui.conversation.ErrorActionKind;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolState;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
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

  /** 当前模型 id（不翻译，来自 Agent 声明）。 */
  private String modelName = "gpt-4o";

  /** 可选模型；后续由服务层从 session/new 的 configOptions 注入。 */
  private List<String> modelOptions = List.of("gpt-4o", "claude-sonnet-4", "qwen-coder");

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

  /** 当前权限档位。 */
  private PermissionMode permissionMode = PermissionMode.EDITS;

  /** Agent 名称（不翻译）。 */
  private String agentName = "OpenCode";

  /** 发送回调。 */
  private Consumer<String> onSend = text -> {
  };

  /** 停止回调。 */
  private Runnable onStop = () -> {
  };

  /** 错误动作回调。 */
  private Consumer<ErrorActionKind> onErrorAction = kind -> {
  };

  /** 待审批状态属性（状态栏 / 页签点用）。 */
  private final BooleanProperty approvalPending = new SimpleBooleanProperty(this, "approvalPending");

  /** 会话流是否为空（用于状态栏「no messages yet」）。 */
  private boolean emptyThread = true;

  /** 正在运行的工具摘要（状态栏用）。 */
  private String runningSummary = "";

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
    detailsButton.setOnAction(event -> detailsPopover.show(detailsButton));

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

    Region spacer = new Region();
    HBox.setHgrow(spacer, Priority.ALWAYS);

    HBox meta = new HBox(7, statusDot, metaLabel, spacer, approvalJump, detailsButton);
    meta.getStyleClass().add("fx-session-head");
    meta.setAlignment(Pos.CENTER_LEFT);

    VBox.setMargin(meta, javafx.geometry.Insets.EMPTY);
    return meta;
  }

  /**
   * 输入器（原型 {@code .composer}）。
   */
  private Node buildComposer() {
    input.setPromptText(I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_AGENT, agentName));
    input.autoGrow(52, 200);
    input.borderless();
    input.setAccessibleText(I18n.get(I18nKeys.UI_CHAT_INPUT_LABEL));

    hint.getStyleClass().add("fx-composer-hint");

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

    // 操作栏放不下时整条省掉快捷键提示（UI_DESIGN §3 降级规则：空间不足先丢辅助信息），
    // 半截的「Enter to send · Shift+Enter for new…」比不显示更难读。
    // 960 操作栏 558、1440 是 840；600 这一档留出了 Claude Code 这类更宽芯片的余量。
    hint.visibleProperty().bind(bar.widthProperty().greaterThan(600));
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
      if (text == null || text.isBlank() || state != SessionState.IDLE) {
        return;
      }
      onSend.accept(text);
      input.clear();
    });
    stop.setOnAction(event -> onStop.run());
    input.setOnKeyPressed(event -> {
      if (event.getCode() == javafx.scene.input.KeyCode.ENTER
          && !event.isShiftDown() && state == SessionState.IDLE) {
        send.fire();
        event.consume();
      }
    });
  }

  /**
   * Agent / 权限选择浮层。
   */
  private void configurePickers() {
    // 三个浮层锚在输入器同一角落，互斥展开（原型 06-agent-picker.js）
    agentChip.setOnAction(event -> {
      permissionPopover.hide();
      modelPopover.hide();
      agentPopover.show(agentChip);
    });
    permissionChip.setOnAction(event -> {
      agentPopover.hide();
      modelPopover.hide();
      permissionPopover.show(permissionChip);
    });
    modelChip.setOnAction(event -> {
      agentPopover.hide();
      permissionPopover.hide();
      modelPopover.show(modelChip);
    });

    detailsPopover.addTitle(I18n.get(I18nKeys.UI_SESSION_DETAILS_TITLE));
    detailsPopover.addNode(detailsRow(I18n.get(I18nKeys.UI_SESSION_ID), "ses_01J8Z6QK3"));
    detailsPopover.addNode(detailsRow(I18n.get(I18nKeys.UI_SESSION_AGENT),
        I18n.get(I18nKeys.UI_SESSION_AGENT_VALUE, agentName, "1.4.2")));
    detailsPopover.addNode(detailsRow(I18n.get(I18nKeys.UI_SESSION_CWD), "C:\\work\\fablecode"));
    detailsPopover.addNode(detailsRow(I18n.get(I18nKeys.UI_SESSION_PROTOCOL), "ACP v1"));
    detailsPopover.addNode(detailsRow(I18n.get(I18nKeys.UI_SESSION_CREATED), "2026-11-02 10:21"));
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
    for (String name : List.of("OpenCode", "Qwen Code", "Claude Code")) {
      agentPopover.addItem(name, null, () -> setAgentName(name))
          .checked(name.equals(agentName));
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
    boolean idle = state == SessionState.IDLE;
    boolean running = state == SessionState.RUNNING || state == SessionState.WAITING;
    boolean failed = state == SessionState.FAILED;

    send.setVisible(idle);
    send.setManaged(idle);
    send.setDisable(!idle || input.getText() == null || input.getText().isBlank());
    stop.setVisible(running);
    stop.setManaged(running);

    input.setDisable(failed);
    input.setEditable(!failed);
    agentChip.setDisable(running);
    permissionChip.setDisable(running);
    modelChip.setDisable(running);

    String hintText = switch (state) {
      case IDLE -> I18n.get(I18nKeys.UI_COMPOSER_HINT_IDLE);
      case RUNNING -> I18n.get(I18nKeys.UI_CHAT_COMPOSER_RUNNING);
      case WAITING -> I18n.get(I18nKeys.UI_CHAT_COMPOSER_WAITING);
      case FAILED -> I18n.get(I18nKeys.UI_COMPOSER_HINT_ERROR);
    };
    hint.setText(hintText);

    statusDot.getStyleClass().removeAll("fx-session-dot-ready", "fx-session-dot-busy",
        "fx-session-dot-wait", "fx-session-dot-error");
    metaLabel.setText(agentName + " \u00b7 " + switch (state) {
      case IDLE -> I18n.get(I18nKeys.UI_SESSION_IDLE);
      case RUNNING -> I18n.get(I18nKeys.UI_SESSION_WORKING);
      case WAITING -> I18n.get(I18nKeys.UI_SESSION_WAITING_APPROVAL);
      case FAILED -> I18n.get(I18nKeys.UI_SESSION_FAILED);
    });
    statusDot.getStyleClass().add(switch (state) {
      case IDLE -> "fx-session-dot-ready";
      case RUNNING -> "fx-session-dot-busy";
      case WAITING -> "fx-session-dot-wait";
      case FAILED -> "fx-session-dot-error";
    });

    agentChip.setGraphic(chipContent(agentName, null));
    agentChip.setAccessibleText(agentName);
    modelChip.setGraphic(chipContent(modelName, null));
    modelChip.setAccessibleText(modelName);
    // 能力未声明 / 服务层未透出模型列表时隐藏（UI_DESIGN §6）
    boolean modelsReady = !modelOptions.isEmpty();
    modelChip.setVisible(modelsReady);
    modelChip.setManaged(modelsReady);
    permissionChip.setGraphic(chipContent(I18n.get(permissionMode.labelKey),
        LucideIcon.create(permissionMode.glyph, 13, "fx-perm-chip-icon")));
    permissionChip.setAccessibleText(I18n.get(permissionMode.labelKey));
    permissionChip.getStyleClass().removeAll("fx-perm-guarded", "fx-perm-open");
    permissionChip.getStyleClass().add(permissionMode.styleClass);

    input.setPromptText(switch (state) {
      case IDLE -> I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_AGENT, agentName);
      case RUNNING -> I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_RUNNING);
      case WAITING -> I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_WAITING);
      case FAILED -> I18n.get(I18nKeys.UI_CHAT_PLACEHOLDER_WAITING);
    });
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
    agentName = name == null || name.isBlank() ? "OpenCode" : name;
    updateComposer();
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
    return agentName + " \u00b7 " + switch (state) {
      case IDLE -> I18n.get(I18nKeys.UI_SESSION_IDLE);
      case RUNNING -> I18n.get(I18nKeys.UI_SESSION_WORKING);
      case WAITING -> I18n.get(I18nKeys.UI_SESSION_WAITING_APPROVAL);
      case FAILED -> I18n.get(I18nKeys.UI_SESSION_FAILED);
    };
  }

  /**
   * 设置状态。
   *
   * @param value 状态
   */
  public void setState(SessionState value) {
    state = value == null ? SessionState.IDLE : value;
    updateComposer();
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
   * 装载条目。
   *
   * @param items 条目
   */
  public void setItems(List<ConversationItem> items) {
    conversation.setItems(items);
    emptyThread = items.isEmpty();
    runningSummary = "";
    pendingTool = "";
    for (ConversationItem item : items) {
      if (item instanceof ApprovalRequest request) {
        pendingTool = request.toolName();
      } else if (item instanceof ChatMessage message) {
        for (ToolActivity tool : message.tools()) {
          if (tool.state() == ToolState.RUNNING || tool.state() == ToolState.QUEUED) {
            runningSummary = tool.target().isBlank()
                ? tool.name() : tool.name() + " " + tool.target();
          }
        }
      }
    }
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
   * 用空态替换正文。
   *
   * @param empty 空态节点
   */
  public void showEmpty(Node empty) {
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
