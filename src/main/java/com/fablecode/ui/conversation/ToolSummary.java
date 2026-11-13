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
   * 实时分类计数 + 当前操作；计数包括排队、运行、终态调用。
   *
   * @param tools 当前工具组快照
   * @return 已本地化的摘要
   */
  public static String text(List<ToolActivity> tools) {
    List<String> parts = new ArrayList<>();
    for (ToolKind kind : List.of(ToolKind.COMMAND, ToolKind.EDIT, ToolKind.READ,
        ToolKind.SEARCH, ToolKind.SUBAGENT, ToolKind.OTHER)) {
      long count = tools.stream().filter(tool -> tool.kind() == kind).count();
      if (count == 0) {
        continue;
      }
      String key = switch (kind) {
        case COMMAND -> I18nKeys.UI_TOOLS_SUMMARY_COMMAND;
        case EDIT -> I18nKeys.UI_TOOLS_SUMMARY_EDIT;
        case READ -> I18nKeys.UI_TOOLS_SUMMARY_READ;
        case SEARCH -> I18nKeys.UI_TOOLS_SUMMARY_SEARCH;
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
    ToolActivity active = tools.stream().filter(tool -> tool.state() == ToolState.RUNNING)
        .findFirst().orElse(null);
    String counts = String.join(I18n.get(I18nKeys.UI_TOOLS_SUMMARY_SEPARATOR), parts);
    List<String> suffixes = new ArrayList<>();
    if (failed > 0) {
      suffixes.add(I18n.get(I18nKeys.UI_TOOLS_SUMMARY_FAILED, failed));
    }
    if (cancelled > 0) {
      suffixes.add(I18n.get(I18nKeys.UI_TOOLS_SUMMARY_CANCELLED, cancelled));
    }
    if (active != null) {
      suffixes.add(activityText(active));
    } else if (tools.stream().anyMatch(tool -> tool.state() == ToolState.QUEUED)) {
      suffixes.add(I18n.get(I18nKeys.UI_CHAT_TOOL_STATUS_QUEUED));
    }
    return suffixes.isEmpty() ? counts
        : I18n.get(I18nKeys.UI_TOOLS_SUMMARY_ACTIVE, counts, String.join(I18n.get(I18nKeys.UI_TOOLS_SUMMARY_STATUS_SEPARATOR), suffixes));
  }

  /** 当前操作只使用固定工具标签，不使用自由任务标题。 */
  private static String activityText(ToolActivity tool) {
    return switch (tool.kind()) {
      case COMMAND -> I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_COMMAND);
      case READ -> I18n.get(I18nKeys.UI_AGENT_STATUS_READING);
      case EDIT -> I18n.get(I18nKeys.UI_AGENT_STATUS_EDITING);
      default -> I18n.get(I18nKeys.UI_AGENT_STATUS_RUNNING_TOOL, I18n.get(tool.kind().defaultNameKey()));
    };
  }
}
