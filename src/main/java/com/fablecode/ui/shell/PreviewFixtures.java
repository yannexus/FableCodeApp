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
 *
 * <p>
 * 内容对着原型 {@code #standard} / {@code #long} 的正文抄：段落里带行内代码与加粗、一组列表、
 * 一个围栏代码块——这四样正好覆盖 Markdown 渲染器支持的全部块级语法。
 * </p>
 */
public final class PreviewFixtures {

  /**
   * 工具类不允许实例化。
   */
  private PreviewFixtures() {
  }

  /**
   * 标准对话：一问一答，含列表与代码块（原型 {@code #standard} 的前几段）。
   *
   * @return 条目
   */
  public static List<ConversationItem> standard() {
    return List.of(
        ChatMessage.user("Add a cancel button to the ACP session and wire it to `session/cancel`. "
            + "Only enable it while a task is running, and don't send duplicate cancels.", "10:23"),
        ChatMessage.agent("I'll guard the cancel path in **AcpClient** and expose one action to the "
            + "composer. Three changes:\n"
            + "\n"
            + "- Track the active prompt id and ignore repeated cancels.\n"
            + "- Show **Stop** only while a task is running.\n"
            + "- Write an audit entry for every cancel decision.\n"
            + "\n"
            + "Build passes. The composer now reflects task state:\n"
            + "\n"
            + "```java\n"
            + "// Composer reflects the session state.\n"
            + "stopButton.setOnAction(e -> {\n"
            + "    if (client.cancelCurrentTask()) {\n"
            + "        appendSystemNote(i18n.get(I18nKeys.CHAT_TASK_CANCELLED));\n"
            + "    }\n"
            + "});\n"
            + "\n"
            + "refreshComposer(client.isBusy() ? State.RUNNING : State.READY);\n"
            + "```\n", "10:24"),
        ChatMessage.user("Go ahead.", "10:25"),
        ChatMessage.agent("Done. `cancelCurrentTask()` clears the active prompt id first, so a second "
            + "click returns false instead of sending another frame.", "10:26"));
  }

  /**
   * 长消息：验证限宽 840 下的换行、小标题、有序列表与段落间距，对应原型 {@code #long}。
   *
   * @return 条目
   */
  public static List<ConversationItem> longThread() {
    return List.of(
        ChatMessage.user("Walk me through how the permission round-trip works, including what happens "
            + "when the window loses focus while a request is pending.", "09:40"),
        ChatMessage.agent("### Where the boundary sits\n"
            + "\n"
            + "The request is created by the agent, not by the UI: `session/request_permission` "
            + "arrives on the same line-delimited JSON-RPC stream as everything else.\n"
            + "\n"
            + "1. The client parks it in a map keyed by `toolCallId`.\n"
            + "2. The UI gets a typed **ApprovalRequest** and shows it inline.\n"
            + "3. Nothing is answered until a button is pressed; the request is removed from the map "
            + "before the future completes, so a second click cannot answer it twice.\n"
            + "\n"
            + "Focus does not matter: the pending request stays alive while the window is in the "
            + "background. When the window comes back the block is still there with the same options.",
            "09:41"));
  }
}
