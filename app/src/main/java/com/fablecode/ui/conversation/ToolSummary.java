package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.util.ArrayList;
import java.util.List;

/**
 * 工具组总行摘要：只显示当前运行工具与非数字状态，不再展示任何分类计数或增删汇总。
 *
 * <p>不同 Agent 实现的工具语义不一致（例如通过生成脚本编辑文件），统计数字无法保证准确，
 * 因此总行只保留与协议无关、可直接确认的信息。</p>
 */
public final class ToolSummary {
  /** 当前工具目标展示上限；超长时保留尾部，避免主状态被截断后看不出文件。 */
  private static final int ACTIVE_TARGET_MAX = 60;

  /** 不实例化纯文本映射器。 */
  private ToolSummary() { }

  /**
   * 生成总行文本：运行中显示当前工具，否则显示中性 {@code Tools}，并附带失败 / 取消 / 排队状态词。
   *
   * @param tools 当前工具组快照
   * @return 已本地化的摘要
   */
  public static String text(List<ToolActivity> tools) {
    if (tools == null || tools.isEmpty()) {
      return I18n.get(I18nKeys.UI_TOOLS_SUMMARY_LABEL);
    }
    List<String> parts = new ArrayList<>();
    ToolActivity active = activeTool(tools);
    parts.add(active != null
        ? activeText(active)
        : I18n.get(I18nKeys.UI_TOOLS_SUMMARY_LABEL));
    boolean running = active != null;
    if (tools.stream().anyMatch(tool -> tool.state() == ToolState.FAILED)) {
      parts.add(I18n.get(I18nKeys.UI_TOOLS_SUMMARY_STATUS_FAILED));
    }
    if (tools.stream().anyMatch(tool -> tool.state() == ToolState.CANCELLED)) {
      parts.add(I18n.get(I18nKeys.UI_TOOLS_SUMMARY_STATUS_CANCELLED));
    }
    // 运行中不再追加 `Running`：底部活动行与总行扫光已经表达运行，重复反而抢注意力。
    // 排队仍保留状态词（扫光不出现），但同组已有运行工具时以运行为准，不再补 `Queued`。
    if (!running && tools.stream().anyMatch(tool -> tool.state() == ToolState.QUEUED)) {
      parts.add(I18n.get(I18nKeys.UI_CHAT_TOOL_STATUS_QUEUED));
    }
    return String.join(I18n.get(I18nKeys.UI_TOOLS_SUMMARY_STATUS_SEPARATOR), parts);
  }

  /**
   * 当前主工具：最靠后的运行中工具；没有运行中工具返回 {@code null}。
   *
   * <p>总行与底部活动行共用这一选择规则，避免并行工具时两处显示不同目标。</p>
   *
   * @param tools 工具列表；可为 null
   * @return 当前运行中的工具，或 null
   */
  public static ToolActivity activeTool(List<ToolActivity> tools) {
    if (tools == null) {
      return null;
    }
    for (int index = tools.size() - 1; index >= 0; index--) {
      ToolActivity tool = tools.get(index);
      if (tool != null && tool.state() == ToolState.RUNNING) {
        return tool;
      }
    }
    return null;
  }

  /** 当前工具展示为「标签 + 目标」；长目标的省略号保留尾部文件名。 */
  private static String activeText(ToolActivity tool) {
    String label = tool.displayName();
    String target = normalizeTarget(tool.target());
    if (target.isEmpty()) {
      return label;
    }
    if (target.length() > ACTIVE_TARGET_MAX) {
      int start = target.length() - (ACTIVE_TARGET_MAX - 1);
      if (start > 0 && Character.isLowSurrogate(target.charAt(start))) {
        start++;
      }
      target = "\u2026" + target.substring(start);
    }
    return label + " " + target;
  }

  /** 目标归一化：统一斜杠、去首尾空白与开头的 {@code ./}。 */
  private static String normalizeTarget(String target) {
    if (target == null) {
      return "";
    }
    String value = target.trim().replace('\\', '/').replaceAll("\\s+", " ");
    while (value.startsWith("./")) {
      value = value.substring(2);
    }
    return value;
  }
}
