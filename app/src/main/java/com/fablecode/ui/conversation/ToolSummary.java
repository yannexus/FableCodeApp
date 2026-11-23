package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.util.ArrayList;
import java.util.List;

/** 工具组摘要：从首个调用开始分类计数，不将运行次数误当作唯一文件数。 */
public final class ToolSummary {
  /** 不实例化纯文本映射器。 */
  private ToolSummary() { }

  /**
   * 实时分类计数；运行状态交给底部活动行与总行扫光，不在计数后重复。
   *
   * @param tools 当前工具组快照
   * @return 已本地化的摘要
   */
  public static String text(List<ToolActivity> tools) {
    List<String> parts = new ArrayList<>();
    for (ToolKind kind : List.of(ToolKind.COMMAND, ToolKind.EDIT, ToolKind.WRITE, ToolKind.READ,
        ToolKind.SEARCH, ToolKind.FETCH, ToolKind.SUBAGENT, ToolKind.OTHER)) {
      long count = tools.stream().filter(tool -> tool.kind() == kind).count();
      if (count == 0) {
        continue;
      }
      String key = switch (kind) {
        case COMMAND -> I18nKeys.UI_TOOLS_SUMMARY_COMMAND;
        case EDIT -> I18nKeys.UI_TOOLS_SUMMARY_EDIT;
        case WRITE -> I18nKeys.UI_TOOLS_SUMMARY_WRITE;
        case READ -> I18nKeys.UI_TOOLS_SUMMARY_READ;
        case SEARCH -> I18nKeys.UI_TOOLS_SUMMARY_SEARCH;
        case FETCH -> I18nKeys.UI_TOOLS_SUMMARY_FETCH;
        case SUBAGENT -> I18nKeys.UI_TOOLS_SUMMARY_SUBAGENT;
        case OTHER -> I18nKeys.UI_TOOLS_SUMMARY_OTHER;
      };
      parts.add(I18n.get(key, count));
    }
    if (parts.isEmpty()) {
      parts.add(I18n.get(I18nKeys.UI_CHAT_TOOL_OTHER));
    }
    long failed = tools.stream().filter(tool -> tool.state() == ToolState.FAILED).count();
    long cancelled = tools.stream().filter(tool -> tool.state() == ToolState.CANCELLED).count();
    boolean running = tools.stream().anyMatch(tool -> tool.state() == ToolState.RUNNING);
    String counts = String.join(I18n.get(I18nKeys.UI_TOOLS_SUMMARY_SEPARATOR), parts);
    List<String> suffixes = new ArrayList<>();
    if (failed > 0) {
      suffixes.add(I18n.get(I18nKeys.UI_TOOLS_SUMMARY_FAILED, failed));
    }
    if (cancelled > 0) {
      suffixes.add(I18n.get(I18nKeys.UI_TOOLS_SUMMARY_CANCELLED, cancelled));
    }
    // 运行中不再追加 `Running`：底部活动行与总行扫光已经表达运行，重复反而抢注意力。
    // 排队仍保留短语（扫光不出现），但同组已有运行工具时以运行为准，不再补 `Queued`。
    if (!running && tools.stream().anyMatch(tool -> tool.state() == ToolState.QUEUED)) {
      suffixes.add(I18n.get(I18nKeys.UI_CHAT_TOOL_STATUS_QUEUED));
    }
    return suffixes.isEmpty() ? counts
        : I18n.get(I18nKeys.UI_TOOLS_SUMMARY_ACTIVE, counts, String.join(I18n.get(I18nKeys.UI_TOOLS_SUMMARY_STATUS_SEPARATOR), suffixes));
  }
}
