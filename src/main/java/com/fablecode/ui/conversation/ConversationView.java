package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FErrorBlock;
import com.fablecode.ui.components.FMessage;
import com.fablecode.ui.components.FScrollPane;
import com.fablecode.ui.components.FStatusRow;
import com.fablecode.ui.components.FSystemNote;
import com.fablecode.ui.icon.LucideIcon;
import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 会话正文：可滚动的消息列 + 空态（原型 {@code .chat-scroll} / {@code .thread} / {@code .empty}）。
 *
 * <p>
 * 只认 {@link ConversationItem} 展示模型，不认协议：条目怎么来的由调用方决定。
 * 消息列限宽 840 居中，与输入器同轴（原型 §6.1）。消息内的工具活动、流式光标，
 * 应用层错误块，以及行内审批与审批结果都在这里落地。
 * </p>
 */
public final class ConversationView extends StackPane {

  /** 消息列（限宽 840）。 */
  private final VBox thread = new VBox();

  /**
   * 消息列宿主：ScrollPane 会把内容放在左上角，原型 `.thread{margin:0 auto}` 的水平居中
   * 在 JavaFX 里要靠外面这层 StackPane 才能成立（否则消息列贴着左缘，和输入器不同轴）。
   */
  private final StackPane holder = new StackPane(thread);

  /** 滚动容器。 */
  private final FScrollPane scroll = new FScrollPane();

  /** 错误动作回调（接抽屉 / 重连等）。 */
  private Consumer<ErrorActionKind> onErrorAction = kind -> {
  };

  /** 审批选择回调。 */
  private java.util.function.BiConsumer<ApprovalRequest, ApprovalOption> onApprovalDecision =
      (request, option) -> {
      };

  /** 审批取消回调。 */
  private Consumer<ApprovalRequest> onApprovalCancel = request -> {
  };

  /** 当前审批块节点（滚动定位用）。 */
  private Node approvalNode;

  /** 当前流式助手消息节点（只重渲染它的正文，不重建整棵会话树）。 */
  private FMessage streamingView;

  /** 当前流式消息已累积的 Markdown 原文。 */
  private final StringBuilder streamingText = new StringBuilder();

  /**
   * 建一个空会话视图。
   */
  public ConversationView() {
    getStyleClass().add("fx-conversation");

    thread.getStyleClass().add("fx-thread");
    thread.setFillWidth(true);
    thread.setAlignment(Pos.TOP_LEFT);

    holder.setAlignment(Pos.TOP_CENTER);
    scroll.setContent(holder);
    scroll.getStyleClass().add("fx-conversation-scroll");
    scroll.setFitToWidth(true);

    getChildren().add(scroll);
    StackPane.setAlignment(scroll, Pos.CENTER);
  }

  /**
   * 换成空态（原型 {@code .empty}）：消息列让位给空态块。
   *
   * @param empty 空态节点
   */
  public void showEmpty(Node empty) {
    resetStreaming();
    // 原型 .empty 是 flex:1 + justify-content:center：空态要把消息区撑满再居中，
    // 只塞进 thread 会贴在顶部（滚动态内容高度 = 内容 pref）。
    thread.setAlignment(Pos.CENTER);
    // 让消息列自身也能被拉满：StackPane 只有在子节点 maxHeight 允许时才会把它撑到宿主高度
    thread.setMaxHeight(Double.MAX_VALUE);
    thread.getChildren().setAll(empty);
    VBox.setVgrow(empty, Priority.ALWAYS);
    if (empty instanceof Region region) {
      region.setMaxHeight(Double.MAX_VALUE);
    }
    // 让内容高度跟随视口，空态才有「一整块可居中的高度」
    scroll.setFitToHeight(true);
  }

  /**
   * 追加一个条目，不清空已有内容（保留正在流式的消息节点）。
   *
   * <p>
   * 权限请求到达时不能走 {@link #setItems(List)}：那会重建整条会话、丢掉流式状态。
   * 这里只把新节点挂到末尾，并记录审批块位置供 {@link #scrollToApproval()} 使用。
   * </p>
   *
   * @param item 条目
   */
  public void appendItem(ConversationItem item) {
    Node node = render(item);
    if (node == null) {
      return;
    }
    scroll.setFitToHeight(false);
    thread.setAlignment(Pos.TOP_LEFT);
    thread.setMaxHeight(Region.USE_PREF_SIZE);
    thread.getChildren().add(node);
    if (item instanceof ApprovalRequest) {
      approvalNode = node;
    }
    scroll.setVvalue(1.0);
  }

  /**
   * 把待审批块就地替换成结果行（原型 {@code .approval-result}）。
   *
   * @param request 已决定的请求
   * @param result  结果
   */
  public void resolveApproval(ApprovalRequest request, ApprovalResult result) {
    Node node = render(result);
    int index = approvalNode == null ? -1 : thread.getChildren().indexOf(approvalNode);
    if (index >= 0) {
      thread.getChildren().set(index, node);
    } else {
      thread.getChildren().add(node);
    }
    approvalNode = null;
    scroll.setVvalue(1.0);
  }

  /**
   * 渲染条目列表。
   *
   * @param items 条目
   */
  public void setItems(List<ConversationItem> items) {
    resetStreaming();
    // 有消息时按内容高度滚动，不再拉满视口
    scroll.setFitToHeight(false);
    thread.setAlignment(Pos.TOP_LEFT);
    thread.setMaxHeight(Region.USE_PREF_SIZE);
    thread.getChildren().clear();
    approvalNode = null;
    for (ConversationItem item : items) {
      Node node = render(item);
      if (node != null) {
        thread.getChildren().add(node);
        if (item instanceof ApprovalRequest) {
          approvalNode = node;
        }
      }
    }
    scroll.setVvalue(0);
  }

  /**
   * 直接替换消息列内容（调用方自带空态 / 自定义节点）。
   *
   * @param nodes 节点
   */
  public void setContent(Node... nodes) {
    resetStreaming();
    approvalNode = null;
    thread.getChildren().setAll(nodes);
    scroll.setVvalue(0);
  }

  /**
   * 开始一轮流式输出：在会话流末尾追加一条空的助手消息并显示尾部光标。
   *
   * <p>
   * 原型里流式消息是「一条随文本增长的消息」，不是每来一个 chunk 多一条；
   * 这里只建一次节点，后续 {@link #appendStreamingChunk(String)} 只重渲染它的正文，
   * 避免高频 chunk 把整棵会话树重建一遍（DESIGN.md M2「高频输出下 UI 不卡顿」）。
   * </p>
   */
  public void beginStreaming() {
    resetStreaming();
    scroll.setFitToHeight(false);
    thread.setAlignment(Pos.TOP_LEFT);
    thread.setMaxHeight(Region.USE_PREF_SIZE);
    FMessage view = FMessage.assistant(I18n.get(I18nKeys.CONVERSATION_AGENT), "");
    view.body().streaming(true);
    thread.getChildren().add(view);
    streamingView = view;
    scroll.setVvalue(1.0);
  }

  /**
   * 追加一段流式文本。
   *
   * @param chunk 文本片段
   */
  public void appendStreamingChunk(String chunk) {
    if (chunk == null || chunk.isEmpty()) {
      return;
    }
    if (streamingView == null) {
      beginStreaming();
    }
    streamingText.append(chunk);
    streamingView.body().clear();
    MarkdownRenderer.render(streamingView.body(), streamingText.toString());
    streamingView.body().streaming(true);
    scroll.setVvalue(1.0);
  }

  /**
   * 结束流式输出：去掉尾部光标并返回本轮完整正文。
   *
   * @return 累积的 Markdown 原文
   */
  public String endStreaming() {
    String text = streamingText.toString();
    if (streamingView != null) {
      streamingView.body().streaming(false);
    }
    streamingView = null;
    streamingText.setLength(0);
    return text;
  }

  /**
   * 丢弃流式状态（整表重建 / 切空态时调用）。
   */
  private void resetStreaming() {
    streamingView = null;
    streamingText.setLength(0);
  }

  /**
   * 设置错误动作回调。
   *
   * @param callback 回调
   */
  public void setOnErrorAction(Consumer<ErrorActionKind> callback) {
    onErrorAction = callback == null ? kind -> {
    } : callback;
  }

  /**
   * 设置审批回调。
   *
   * @param decision 选择回调
   * @param cancel   取消回调
   */
  public void setOnApproval(
      java.util.function.BiConsumer<ApprovalRequest, ApprovalOption> decision,
      Consumer<ApprovalRequest> cancel) {
    onApprovalDecision = decision == null ? (request, option) -> {
    } : decision;
    onApprovalCancel = cancel == null ? request -> {
    } : cancel;
  }

  /**
   * 是否存在待处理审批。
   *
   * @return true 表示有
   */
  public boolean hasApproval() {
    return approvalNode != null;
  }

  /**
   * 滚动到行内审批块。
   */
  public void scrollToApproval() {
    if (approvalNode == null) {
      return;
    }
    // 审批块固定在会话流末尾：滚到底即可完整露出，不需要按像素算 y。
    scroll.setVvalue(1.0);
  }

  /**
   * 渲染单条条目。
   *
   * @param item 条目
   * @return 节点
   */
  private Node render(ConversationItem item) {
    return switch (item) {
      case ChatMessage message -> renderMessage(message);
      case SystemNote note -> note.severity() == ErrorSeverity.WARNING
          ? FSystemNote.warn(I18n.get(note.messageKey(), note.arguments()))
          : FSystemNote.info(I18n.get(note.messageKey(), note.arguments()));
      case ErrorNotice error -> renderError(error);
      case ApprovalRequest request -> renderApproval(request);
      case ApprovalResult result -> ApprovalView.result(result);
    };
  }

  /**
   * 渲染一条消息：身份行 + 正文 + 工具活动 + 流式光标。
   *
   * @param message 消息
   * @return 节点
   */
  private Node renderMessage(ChatMessage message) {
    String author = message.author().isBlank() ? defaultAuthor(message) : message.author();
    FMessage view = message.role() == MessageRole.USER
        ? FMessage.user(author, message.time())
        : FMessage.assistant(author, message.time());
    // 段落 / 标题 / 列表 / 围栏代码块走 Markdown 渲染（原型 #standard 的正文就含列表与代码块）
    MarkdownRenderer.render(view.body(), message.markdown());
    if (!message.tools().isEmpty()) {
      view.body().addNode(toolRows(message.tools()));
    }
    view.body().streaming(message.streaming());
    return view;
  }

  /**
   * 工具活动行容器（原型 {@code .tool-rows}）。
   *
   * @param tools 工具活动
   * @return 节点
   */
  private Node toolRows(List<ToolActivity> tools) {
    VBox rows = new VBox();
    rows.getStyleClass().add("fx-tool-rows");
    VBox.setMargin(rows, new javafx.geometry.Insets(12, 0, 2, 0));
    for (ToolActivity tool : tools) {
      FStatusRow row = FStatusRow.of(toolName(tool))
          .argument(tool.target())
          .status(statusOf(tool.state()), statusText(tool))
          .duration(tool.duration())
          .icon(LucideIcon.create(iconOf(tool.kind()), 15, "fx-tool-row-icon"));
      if (!tool.detailLines().isEmpty()) {
        row.detail(String.join("\n", tool.detailLines()));
      }
      row.getStyleClass().add("fx-tool-row");
      rows.getChildren().add(row);
    }
    return rows;
  }

  /**
   * 工具显示名：优先 Agent 给出的名称，否则用类型默认文案。
   */
  private static String toolName(ToolActivity tool) {
    if (!tool.name().isBlank()) {
      return tool.name();
    }
    return I18n.get(tool.nameKey().isBlank()
        ? tool.kind().defaultNameKey() : tool.nameKey());
  }

  /**
   * 状态文字：优先模型给出的 key，否则用状态默认文案。
   */
  private static String statusText(ToolActivity tool) {
    String key = tool.statusKey();
    if (key != null && !key.isBlank()) {
      return I18n.get(key);
    }
    return I18n.get(tool.state().defaultStatusKey());
  }

  /**
   * 模型状态到视觉状态。
   */
  private static FStatusRow.Status statusOf(ToolState state) {
    return switch (state) {
      case QUEUED -> FStatusRow.Status.IDLE;
      case RUNNING -> FStatusRow.Status.RUN;
      case WAITING_APPROVAL -> FStatusRow.Status.WAIT;
      case COMPLETED -> FStatusRow.Status.OK;
      case FAILED -> FStatusRow.Status.FAIL;
    };
  }

  /**
   * 工具类型到图标。
   */
  private static LucideIcon.Glyph iconOf(ToolKind kind) {
    return switch (kind) {
      case EDIT -> LucideIcon.Glyph.PENCIL;
      case COMMAND -> LucideIcon.Glyph.TERMINAL;
      case READ -> LucideIcon.Glyph.FILE;
      case OTHER -> LucideIcon.Glyph.CODE;
    };
  }

  /**
   * 渲染应用层错误块（摘要 → 影响 → 技术详情 → 动作行）。
   *
   * @param error 错误
   * @return 节点
   */
  private Node renderError(ErrorNotice error) {
    FErrorBlock block = FErrorBlock.of(I18n.get(error.titleKey(), error.titleArgs()),
        I18n.get(error.impactKey()));
    if (error.severity() == ErrorSeverity.WARNING) {
      block.warn(true);
    }
    if (error.hasTechnicalDetail()) {
      block.detail(error.technicalDetail());
    }
    for (ErrorAction action : error.actions()) {
      FButton button = FButton.of(I18n.get(action.labelKey()), FButton.Variant.DEFAULT)
          .size(FButton.Size.MINI);
      button.setOnAction(event -> onErrorAction.accept(action.kind()));
      block.addAction(button);
    }
    return block;
  }

  /**
   * 渲染行内审批块。
   *
   * @param request 请求
   * @return 节点
   */
  private Node renderApproval(ApprovalRequest request) {
    ApprovalView view = new ApprovalView(request)
        .onDecision(option -> onApprovalDecision.accept(request, option))
        .onCancel(() -> onApprovalCancel.accept(request));
    return view;
  }

  /**
   * 没有作者名时的默认称呼（用户消息不显示名称，助手消息用 Agent 名）。
   *
   * @param message 消息
   * @return 名称
   */
  private String defaultAuthor(ChatMessage message) {
    return message.role() == MessageRole.USER
        ? I18n.get(I18nKeys.CONVERSATION_YOU)
        : I18n.get(I18nKeys.CONVERSATION_AGENT);
  }
}
