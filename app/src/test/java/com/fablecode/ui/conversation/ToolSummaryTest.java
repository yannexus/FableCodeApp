package com.fablecode.ui.conversation;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 总行只显示当前运行工具与状态词，不显示任何统计数字。 */
class ToolSummaryTest {
  private static ToolActivity tool(ToolKind kind, ToolState state) {
    return tool(kind, state, "");
  }

  private static ToolActivity tool(ToolKind kind, ToolState state, String target) {
    return new ToolActivity("", "", target, kind, state, "", "", List.of());
  }

  private static ToolActivity named(String name, ToolKind kind, ToolState state, String target) {
    return new ToolActivity(name, "", target, kind, state, "", "", List.of());
  }

  /** 完成 / 空闲只显示中性的 Tools 标签，不附带任何计数。 */
  @Test
  void completedGroupShowsOnlyGenericLabel() {
    List<ToolActivity> tools = List.of(
        tool(ToolKind.READ, ToolState.COMPLETED, "src/A.java"),
        tool(ToolKind.EDIT, ToolState.COMPLETED, "src/B.java"),
        tool(ToolKind.COMMAND, ToolState.COMPLETED));
    String text = ToolSummary.text(tools);
    assertEquals("Tools", text);
    assertFalse(text.matches(".*\\d.*"), "总行不应出现统计数字: " + text);
  }

  /** 运行中显示当前工具标签与目标，不附带计数。 */
  @Test
  void runningToolShowsTargetWithoutCounts() {
    String text = ToolSummary.text(List.of(
        tool(ToolKind.READ, ToolState.COMPLETED, "src/A.java"),
        named("Edit", ToolKind.EDIT, ToolState.RUNNING, "src/Main.java")));
    assertEquals("Edit src/Main.java", text);
    assertFalse(text.matches(".*\\d.*"), "总行不应出现统计数字: " + text);
  }

  /** 长目标保留尾部文件名。 */
  @Test
  void activeToolKeepsTailOfLongTarget() {
    String longPath = "src/main/java/com/fablecode/" + "nested/".repeat(8)
        + "VeryLongFileName.java";
    String text = ToolSummary.text(List.of(
        named("Edit", ToolKind.EDIT, ToolState.RUNNING, longPath)));
    assertTrue(text.startsWith("Edit "), text);
    assertTrue(text.contains("VeryLongFileName.java"), text);
  }

  /** 失败 / 取消 / 排队只显示状态词，不显示数量。 */
  @Test
  void statusWordsHaveNoNumbers() {
    assertEquals("Tools \u00b7 Failed \u00b7 Cancelled", ToolSummary.text(List.of(
        tool(ToolKind.COMMAND, ToolState.FAILED), tool(ToolKind.COMMAND, ToolState.CANCELLED))));
    assertEquals("Tools \u00b7 Queued",
        ToolSummary.text(List.of(tool(ToolKind.COMMAND, ToolState.QUEUED))));
    // 同组已有运行工具时以当前工具为准，不再补 Queued；状态词仍保留。
    String running = ToolSummary.text(List.of(
        named("Run", ToolKind.COMMAND, ToolState.RUNNING, "mvn test"),
        tool(ToolKind.COMMAND, ToolState.QUEUED),
        tool(ToolKind.COMMAND, ToolState.FAILED)));
    assertEquals("Run mvn test \u00b7 Failed", running);
  }

  /** 多次编辑同一文件 / 不同文件或多类别都不再生成统计数字。 */
  @Test
  void repeatedEditsNoLongerProduceStatistics() {
    List<ToolActivity> tools = List.of(
        tool(ToolKind.EDIT, ToolState.COMPLETED, "src/Main.java"),
        tool(ToolKind.EDIT, ToolState.COMPLETED, "./src\\Main.java"),
        new ToolActivity("", "", "src/New.java", ToolKind.WRITE, ToolState.COMPLETED, null, "",
            List.of(), "", 12, 3),
        tool(ToolKind.READ, ToolState.COMPLETED, "src/Main.java"),
        tool(ToolKind.SEARCH, ToolState.COMPLETED),
        tool(ToolKind.FETCH, ToolState.COMPLETED, "https://example.com/doc"));
    assertEquals("Tools", ToolSummary.text(tools));
  }

  /** 空列表也回退到中性标签。 */
  @Test
  void emptyToolsFallbackToLabel() {
    assertEquals("Tools", ToolSummary.text(List.of()));
  }

  /** 长目标尾部截断不会切开 UTF-16 代理对（emoji 等）。 */
  @Test
  void longTargetTruncationKeepsSurrogatePairsIntact() {
    String target = "src/" + "\uD83D\uDE00" + "y".repeat(58);
    String text = ToolSummary.text(List.of(
        named("Edit", ToolKind.EDIT, ToolState.RUNNING, target)));
    assertEquals("Edit \u2026" + "y".repeat(58), text);
  }

  /** 多行命令目标折叠为单个空格，总行摘要始终只有一行。 */
  @Test
  void multilineTargetCollapsesToSingleLine() {
    String script = "$a = Get-Content README.md\r\nWrite-Output $a\n\tgit status";
    String text = ToolSummary.text(List.of(
        tool(ToolKind.COMMAND, ToolState.RUNNING, script)));
    assertFalse(text.contains("\n"), text);
    assertFalse(text.contains("\r"), text);
    assertFalse(text.contains("\t"), text);
    assertTrue(text.contains("Write-Output $a git status"), text);
  }
}
