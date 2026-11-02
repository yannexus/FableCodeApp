package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FErrorBlock;
import com.fablecode.ui.components.FMessage;
import com.fablecode.ui.components.FScrollPane;
import com.fablecode.ui.components.FSystemNote;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * 会话正文：可滚动的消息列 + 空态（原型 {@code .chat-scroll} / {@code .thread} / {@code .empty}）。
 *
 * <p>
 * 只认 {@link ConversationItem} 展示模型，不认协议：条目怎么来的由调用方决定。
 * 消息列限宽 840 居中，与输入器同轴（原型 §6.1）。
 * </p>
 *
 * <p>
 * <b>本切片只渲染三种条目</b>：消息、系统提示行、错误块。行内审批与审批结果
 * （{@link ApprovalRequest} / {@link ApprovalResult}）的视图还没做，遇到时跳过并记一次日志——
 * 宁可少画，也不发明一套原型里没有的审批样式。
 * </p>
 */
public final class ConversationView extends StackPane {

  /** 消息列（限宽 840）。 */
  private final VBox thread = new VBox();

  /** 滚动容器。 */
  private final FScrollPane scroll = new FScrollPane();

  /**
   * 建一个空会话视图。
   */
  public ConversationView() {
    getStyleClass().add("fx-conversation");

    thread.getStyleClass().add("fx-thread");
    thread.setFillWidth(true);
    thread.setAlignment(Pos.TOP_LEFT);

    scroll.setContent(thread);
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
    thread.getChildren().setAll(empty);
  }

  /**
   * 渲染条目列表。
   *
   * @param items 条目
   */
  public void setItems(List<ConversationItem> items) {
    thread.getChildren().clear();
    for (ConversationItem item : items) {
      Node node = render(item);
      if (node != null) {
        thread.getChildren().add(node);
      }
    }
    scroll.setVvalue(0);
  }

  /**
   * 渲染单条条目。
   *
   * @param item 条目
   * @return 节点；当前切片不支持的条目返回 {@code null}
   */
  private Node render(ConversationItem item) {
    return switch (item) {
      case ChatMessage message -> renderMessage(message);
      case SystemNote note -> note.severity() == com.fablecode.ui.conversation.ErrorSeverity.WARNING
          ? FSystemNote.warn(I18n.get(note.messageKey(), note.arguments()))
          : FSystemNote.info(I18n.get(note.messageKey(), note.arguments()));
      case ErrorNotice error -> FErrorBlock.of(I18n.get(error.titleKey(), error.titleArgs()),
          I18n.get(error.impactKey()));
      // 审批块与审批结果行还没做视图：不渲染，也不临时造一个样式（原型 §7 的形态另行实现）
      case ApprovalRequest ignored -> null;
      case ApprovalResult ignored -> null;
    };
  }

  /**
   * 渲染一条消息：身份行 + 正文段落。
   *
   * @param message 消息
   * @return 节点
   */
  private Node renderMessage(ChatMessage message) {
    String author = message.author().isBlank() ? defaultAuthor(message) : message.author();
    FMessage view = message.role() == MessageRole.USER
        ? FMessage.user(author, message.time())
        : FMessage.assistant(author, message.time());
    for (String paragraph : message.markdown().split("\\n\\s*\\n")) {
      if (!paragraph.isBlank()) {
        view.paragraph(paragraph.strip());
      }
    }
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
