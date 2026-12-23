package com.fablecode.ui.conversation;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** 汇总的计数从首个调用开始出现，与是否完成无关。 */
class ToolSummaryTest {
  /** 构造只包含分类/状态的测试调用。 */
  private static ToolActivity tool(ToolKind kind, ToolState state) {
    return tool(kind, state, "");
  }

  /** 构造带目标的测试调用。 */
  private static ToolActivity tool(ToolKind kind, ToolState state, String target) {
    return new ToolActivity("", "", target, kind, state, "", "", List.of());
  }

  /** 队列、运行、结束时计数一致，活动后缀随状态变化。 */
  @Test
  void countsAppearBeforeCompletion() {
    assertEquals("ran 1 command · Queued", ToolSummary.text(List.of(tool(ToolKind.COMMAND, ToolState.QUEUED))));
    assertEquals("ran 1 command", ToolSummary.text(List.of(tool(ToolKind.COMMAND, ToolState.RUNNING))));
    assertEquals("ran 1 command", ToolSummary.text(List.of(tool(ToolKind.COMMAND, ToolState.COMPLETED))));
    // 同组已有运行工具时不补 `Queued`：运行扫光优先，避免状态堆叠。
    assertEquals("ran 2 commands", ToolSummary.text(List.of(
        tool(ToolKind.COMMAND, ToolState.RUNNING), tool(ToolKind.COMMAND, ToolState.QUEUED))));
  }

  /** 分类实时累加，尚未出现的分类不显示；完成前就有完整分类计数。 */
  @Test
  void mixedCountsAccumulateWhileRunning() {
    List<ToolActivity> tools = List.of(tool(ToolKind.READ, ToolState.COMPLETED),
        tool(ToolKind.COMMAND, ToolState.COMPLETED), tool(ToolKind.READ, ToolState.COMPLETED),
        tool(ToolKind.EDIT, ToolState.RUNNING));
    assertEquals("ran 1 command, edited 1 file, read 2 files", ToolSummary.text(tools));
    assertFalse(ToolSummary.text(tools).contains("searched"));
  }

  /** 失败和取消不伪装成成功，计数说明保留。 */
  @Test
  void failuresAndCancellationAreExplicit() {
    assertEquals("ran 2 commands · 1 failed · 1 cancelled", ToolSummary.text(List.of(
        tool(ToolKind.COMMAND, ToolState.FAILED), tool(ToolKind.COMMAND, ToolState.CANCELLED))));
  }

  /** Search/Fetch/Subagent/Other 分类与复数格式。 */
  @Test
  void otherCategoriesUseFixedLocalizedLabels() {
    assertEquals("searched 1 time, fetched 1 resource, used 1 subagent, used 2 tools",
        ToolSummary.text(List.of(
        tool(ToolKind.SEARCH, ToolState.COMPLETED), tool(ToolKind.FETCH, ToolState.COMPLETED),
        tool(ToolKind.SUBAGENT, ToolState.COMPLETED),
        tool(ToolKind.OTHER, ToolState.COMPLETED), tool(ToolKind.OTHER, ToolState.COMPLETED))));
  }

  /** 同一文件 / 资源重复操作只计一次；没有目标路径的调用仍逐个计数。 */
  @Test
  void dedupesRepeatedFileTargetsButKeepsUntargetedCalls() {
    String text = ToolSummary.text(List.of(
        tool(ToolKind.EDIT, ToolState.COMPLETED, "src/Main.java"),
        tool(ToolKind.EDIT, ToolState.COMPLETED, "./src\\Main.java"),
        tool(ToolKind.WRITE, ToolState.COMPLETED, "src/New.java"),
        tool(ToolKind.WRITE, ToolState.COMPLETED, "src/New.java"),
        tool(ToolKind.READ, ToolState.COMPLETED, "src/Main.java"),
        tool(ToolKind.READ, ToolState.COMPLETED, "src/Main.java"),
        tool(ToolKind.READ, ToolState.COMPLETED, ""),
        tool(ToolKind.READ, ToolState.COMPLETED, ""),
        tool(ToolKind.FETCH, ToolState.COMPLETED, "https://example.com/doc"),
        tool(ToolKind.FETCH, ToolState.COMPLETED, "https://example.com/doc")));
    assertEquals("edited 1 file, wrote 1 file, read 3 files, fetched 1 resource", text);
  }
}
