package com.fablecode.ui.shell;

import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationItem;

import java.util.List;

/**
 * 预览用的会话 fixture。
 *
 * <p>
 * <b>只允许出现在预览入口</b>（{@code -Dfablecode.preview=standard|long}）：
 * 生产启动读不到这里，界面上一旦出现假会话就说明有人把 fixture 接到了真实路径上
 * （{@code UI_DESIGN.md} §12）。
 * </p>
 */
public final class PreviewFixtures {

  /**
   * 工具类不允许实例化。
   */
  private PreviewFixtures() {
  }

  /**
   * 标准对话：一问一答，对应原型 {@code #standard} 的前两段。
   *
   * @return 条目
   */
  public static List<ConversationItem> standard() {
    return List.of(
        ChatMessage.user("Add a cancel button to the ACP session and wire it to session/cancel. "
            + "Only enable it while a task is running, and don't send duplicate cancels.", "10:23"),
        ChatMessage.agent("I'll guard the cancel path in AcpClient and expose one action to the composer. "
            + "Three changes:\n\n"
            + "Track the active prompt id and ignore repeated cancels.\n\n"
            + "Show Stop only while a task is running.\n\n"
            + "Write an audit entry for every cancel decision.", "10:24"),
        ChatMessage.user("Go ahead.", "10:25"),
        ChatMessage.agent("Done. cancelCurrentTask() clears the active prompt id first, so a second click "
            + "returns false instead of sending another frame.", "10:26"));
  }

  /**
   * 长消息：验证限宽 840 下的换行与段落间距，对应原型 {@code #long}。
   *
   * @return 条目
   */
  public static List<ConversationItem> longThread() {
    return List.of(
        ChatMessage.user("Walk me through how the permission round-trip works, including what happens "
            + "when the window loses focus while a request is pending.", "09:40"),
        ChatMessage.agent("The request is created by the agent, not by the UI: session/request_permission "
            + "arrives on the same line-delimited JSON-RPC stream as everything else.\n\n"
            + "The client parks it in a map keyed by toolCallId and hands the UI a typed ApprovalRequest. "
            + "Nothing is answered until a button is pressed, and the request is removed from the map "
            + "before the future completes, so a second click cannot answer it twice.\n\n"
            + "Focus does not matter: the pending request stays alive while the window is in the background. "
            + "When the window comes back the block is still there with the same options.",
            "09:41"));
  }
}
