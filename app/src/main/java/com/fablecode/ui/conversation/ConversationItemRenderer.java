package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FFileChip;
import com.fablecode.ui.components.FImageThumb;
import com.fablecode.ui.components.FMessage;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FSystemNote;
import com.fablecode.ui.components.FErrorBlock;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.icon.LucideIcon;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.layout.VBox;

/**
 * 会话条目的节点渲染与纯文本格式化：消息、系统提示、错误、审批、提问与结果行。
 *
 * <p>节点结构、CSS 样式类与交互回调保持原样；工具段登记写回调用方共享的
 * {@code toolGroups} 映射，保证窗口回收后仍按模型重建。</p>
 */
final class ConversationItemRenderer {

  /** 快照里保存的完整时间格式。 */
  private static final DateTimeFormatter STORED_MESSAGE_TIME =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

  /** 当年非当天：省略年份。 */
  private static final DateTimeFormatter SAME_YEAR_MESSAGE_TIME =
      DateTimeFormatter.ofPattern("MM-dd HH:mm");

  /** 当天：只显示时分。 */
  private static final DateTimeFormatter TODAY_MESSAGE_TIME =
      DateTimeFormatter.ofPattern("HH:mm");

  private final Map<ChatMessage, ToolGroupView> toolGroups;
  private final Consumer<ErrorActionKind> errorAction;
  private final BiConsumer<ApprovalRequest, ApprovalOption> approvalDecision;
  private final Consumer<ApprovalRequest> approvalCancel;
  private final BiConsumer<QuestionRequest, Map<String, Object>> questionAnswer;
  private final Consumer<QuestionRequest> questionCancel;
  private final Consumer<String> quoteMessage;
  private final Consumer<ChatMessage> resendMessage;
  private final Supplier<String> agentDisplayName;
  private final Supplier<String> userDisplayName;

  ConversationItemRenderer(
      Map<ChatMessage, ToolGroupView> toolGroups,
      Consumer<ErrorActionKind> errorAction,
      BiConsumer<ApprovalRequest, ApprovalOption> approvalDecision,
      Consumer<ApprovalRequest> approvalCancel,
      BiConsumer<QuestionRequest, Map<String, Object>> questionAnswer,
      Consumer<QuestionRequest> questionCancel,
      Consumer<String> quoteMessage,
      Consumer<ChatMessage> resendMessage,
      Supplier<String> agentDisplayName,
      Supplier<String> userDisplayName) {
    this.toolGroups = toolGroups;
    this.errorAction = errorAction;
    this.approvalDecision = approvalDecision;
    this.approvalCancel = approvalCancel;
    this.questionAnswer = questionAnswer;
    this.questionCancel = questionCancel;
    this.quoteMessage = quoteMessage;
    this.resendMessage = resendMessage;
    this.agentDisplayName = agentDisplayName;
    this.userDisplayName = userDisplayName;
  }

  /**
   * 渲染单条条目。
   *
   * @param item 条目
   * @return 节点
   */
  Node render(ConversationItem item) {
    return switch (item) {
      case ChatMessage message -> renderMessage(message);
      case SystemNote note -> switch (note.severity()) {
        case WARNING -> FSystemNote.warn(I18n.get(note.messageKey(), note.arguments()));
        case ERROR -> FSystemNote.error(I18n.get(note.messageKey(), note.arguments()));
        case INFO -> FSystemNote.info(I18n.get(note.messageKey(), note.arguments()));
      };
      case ErrorNotice error -> renderError(error);
      case ApprovalRequest request -> renderApproval(request);
      case ApprovalResult result -> ApprovalView.result(result);
      case QuestionRequest question -> renderQuestion(question);
      case QuestionResult result -> QuestionView.result(result);
    };
  }

  /**
   * 渲染行内提问块。
   *
   * @param request 提问
   * @return 节点
   */
  private Node renderQuestion(QuestionRequest request) {
    QuestionView view = new QuestionView(request)
        .onAnswer((pending, content) -> questionAnswer.accept(pending, content))
        .onCancel(pending -> questionCancel.accept(pending));
    return view;
  }

  /**
   * 消息身份行显示时间：当天只显示 {@code HH:mm}，当年显示 {@code MM-dd HH:mm}，
   * 跨年保留 {@code yyyy-MM-dd HH:mm}；旧快照只有时分时原样返回。
   *
   * @param stored 快照里保存的时间文本
   * @return 展示文本
   */
  static String displayMessageTime(String stored) {
    return formatMessageTime(stored, LocalDateTime.now());
  }

  /**
   * 按给定“现在”格式化消息时间，便于测试。
   *
   * @param stored 快照里保存的时间文本
   * @param now    当前时间
   * @return 展示文本
   */
  static String formatMessageTime(String stored, LocalDateTime now) {
    if (stored == null || stored.isBlank()) {
      return stored == null ? "" : stored;
    }
    LocalDateTime moment;
    try {
      moment = LocalDateTime.parse(stored.strip(), STORED_MESSAGE_TIME);
    } catch (DateTimeParseException legacyOrInvalid) {
      return stored;
    }
    LocalDateTime current = now == null ? LocalDateTime.now() : now;
    if (moment.toLocalDate().equals(current.toLocalDate())) {
      return TODAY_MESSAGE_TIME.format(moment);
    }
    if (moment.getYear() == current.getYear()) {
      return SAME_YEAR_MESSAGE_TIME.format(moment);
    }
    return STORED_MESSAGE_TIME.format(moment);
  }

  /**
   * 渲染一条历史消息：身份行 + 正文 + 工具活动，不包含临时请求状态。
   *
   * @param message 消息
   * @return 节点
   */
  private Node renderMessage(ChatMessage message) {
    if (message.role() == MessageRole.AGENT && message.markdown().isBlank() && !message.tools().isEmpty()) {
      ToolGroupView group = new ToolGroupView();
      group.update(message.tools());
      toolGroups.put(message, group);
      return group;
    }
    String author = message.author().isBlank() ? defaultAuthor(message) : message.author();
    String shownTime = displayMessageTime(message.time());
    FMessage view = message.role() == MessageRole.USER
        ? FMessage.user(author, shownTime)
        : FMessage.assistant(author, shownTime);
    // 段落 / 标题 / 列表 / 围栏代码块走 Markdown 渲染（原型 #standard 的正文就含列表与代码块）
    MarkdownRenderer.render(view.body(), message.markdown());
    // 附件在文字之前，且图片在文件之前：倒序插入保证组内顺序与发送顺序一致。
    for (int index = message.files().size() - 1; index >= 0; index--) {
      Node chip = new FFileChip(message.files().get(index), false, null);
      VBox.setMargin(chip, new Insets(0, 0, 6, 0));
      view.body().addNodeFirst(chip);
    }
    for (int index = message.attachments().size() - 1; index >= 0; index--) {
      Node thumb = new FImageThumb(message.attachments().get(index), 160, 100, null);
      VBox.setMargin(thumb, new Insets(0, 0, 8, 0));
      view.body().addNodeFirst(thumb);
    }
    if (!message.tools().isEmpty()) {
      ToolGroupView group = new ToolGroupView();
      group.update(message.tools());
      toolGroups.put(message, group);
      view.body().addNode(group);
    }
    // 请求状态由末尾临时活动行负责，不再绘制正文光标。
    String quoteText = messageQuoteText(message);
    attachMessageActions(view, message, !quoteText.isBlank(), () -> quoteText);
    return view;
  }

  /**
   * 给消息身份行挂菜单按钮（…）和整条消息右键菜单，提供引用 / 再次发送动作。
   *
   * @param view       消息视图
   * @param message    消息模型（流式占位传 null）
   * @param canQuote   是否提供「引用」
   * @param quoteText  点击引用时读取文本（流式消息需要延迟读取）
   */
  void attachMessageActions(FMessage view, ChatMessage message, boolean canQuote,
      Supplier<String> quoteText) {
    boolean canResend = message != null && message.role() == MessageRole.USER
        && !message.isEmpty();
    if (!canQuote && !canResend) {
      return;
    }
    FPopover popover = new FPopover();
    popover.group("message-actions");
    if (canResend) {
      popover.addItem(I18n.get(I18nKeys.CONVERSATION_MESSAGE_RESEND), null,
          () -> resendMessage.accept(message));
    }
    if (canQuote) {
      popover.addItem(I18n.get(I18nKeys.CONVERSATION_MESSAGE_QUOTE), null, () -> {
        String text = quoteText == null ? "" : quoteText.get();
        if (text != null && !text.isBlank()) {
          quoteMessage.accept(text);
        }
      });
    }
    FButton menuButton = FButton.iconOnly(
        FIcon.of(LucideIcon.Glyph.MORE, "f-message-menu-icon").size(12)).boxSize(16);
    menuButton.getStyleClass().add("f-message-menu");
    menuButton.setFocusTraversable(false);
    popover.attach(menuButton, FPopover.Placement.BELOW);
    view.action(menuButton);
    view.setOnContextMenuRequested(event -> {
      if (event.isConsumed()) {
        return;
      }
      popover.showAt(view, event.getScreenX(), event.getScreenY());
      event.consume();
    });
  }

  /**
   * 消息可引用的文本：正文优先；纯附件消息给出附件占位描述，空消息返回空串。
   *
   * @param message 消息
   * @return 引用文本
   */
  static String messageQuoteText(ChatMessage message) {
    if (message == null) {
      return "";
    }
    if (!message.markdown().isBlank()) {
      return message.markdown();
    }
    List<String> parts = new ArrayList<>();
    for (var image : message.attachments()) {
      String name = image.name() == null ? "" : image.name().strip();
      parts.add(name.isEmpty() ? "[Image]" : "[Image: " + name + "]");
    }
    for (var file : message.files()) {
      String name = file.name() == null ? "" : file.name().strip();
      parts.add(name.isEmpty() ? "[File]" : "[File: " + name + "]");
    }
    return String.join("\n", parts);
  }

  /**
   * 渲染应用层错误块（摘要 → 影响 → 技术详情 → 动作行）。
   *
   * @param error 错误
   * @return 节点
   */
  private Node renderError(ErrorNotice error) {
    String impact = error.impactKey().isBlank()
        ? "" : I18n.get(error.impactKey(), error.impactArgs());
    FErrorBlock block = FErrorBlock.of(I18n.get(error.titleKey(), error.titleArgs()), impact);
    if (error.severity() == ErrorSeverity.WARNING) {
      block.warn(true);
    }
    for (ErrorAction action : error.actions()) {
      FButton button = FButton.of(I18n.get(action.labelKey()), FButton.Variant.DEFAULT)
          .buttonHeight(24);
      button.setOnAction(event -> errorAction.accept(action.kind()));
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
        .onDecision(option -> approvalDecision.accept(request, option))
        .onCancel(() -> approvalCancel.accept(request));
    return view;
  }

  /**
   * 没有作者名时的默认称呼（用户消息不显示名称，助手消息用 Agent 名）。
   *
   * @param message 消息
   * @return 名称
   */
  private String defaultAuthor(ChatMessage message) {
    return message.role() == MessageRole.USER ? userDisplayName.get() : agentDisplayName.get();
  }
}
