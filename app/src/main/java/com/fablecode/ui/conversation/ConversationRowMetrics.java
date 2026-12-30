package com.fablecode.ui.conversation;

/** 会话行模型的估算与权重辅助。 */
final class ConversationRowMetrics {

  private ConversationRowMetrics() {
  }

  /**
   * 行高估算：只用于尚未进入视口的行；进入视口后立即换成实测值。
   * 估算误差只影响滚动条比例，不影响可见行的布局。
   */
  static double estimateHeight(ConversationItem item) {
    if (item instanceof ChatMessage message) {
      String markdown = message.markdown();
      int textLines = 0;
      int codeLines = 0;
      boolean inFence = false;
      int cursor = 0;
      while (cursor <= markdown.length()) {
        int end = markdown.indexOf('\n', cursor);
        if (end < 0) {
          end = markdown.length();
        }
        if (markdown.startsWith("```", cursor)) {
          inFence = !inFence;
        } else if (inFence) {
          codeLines++;
        } else {
          textLines++;
        }
        if (end >= markdown.length()) {
          break;
        }
        cursor = end + 1;
      }
      // 估计值只影响未物化行的高度：普通行按实测校准（单行 ≈39px、12 段长消息 ≈215px），
      // 代码块是横向滚动容器、实测 ≈18.5px/行，单独算，否则物化瞬间会跳一百多像素。
      double body = Math.max(0, textLines - 1) * 7.5 + codeLines * 18.5
          + (markdown.length() / 80) * 4.0;
      double tools = message.tools().isEmpty() ? 0 : 28 + message.tools().size() * 30.0;
      double media = message.attachments().size() * 108.0 + message.files().size() * 28.0;
      return Math.max(40, 40 + body + tools + media);
    }
    if (item instanceof ApprovalRequest) {
      return 260;
    }
    if (item instanceof QuestionRequest) {
      return 220;
    }
    if (item instanceof ErrorNotice) {
      return 140;
    }
    if (item instanceof ApprovalResult || item instanceof QuestionResult) {
      return 44;
    }
    return 44;
  }

  /**
   * 条目占用的展示行数：消息本体 + 工具行；其它条目按一行计。
   *
   * @param item 条目
   * @return 行数权重
   */
  static int rowsOf(ConversationItem item) {
    if (item instanceof ChatMessage message) {
      return 1 + message.tools().size();
    }
    return 1;
  }
}
