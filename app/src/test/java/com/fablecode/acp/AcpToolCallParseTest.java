package com.fablecode.acp;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code tool_call} / {@code tool_call_update} 的解析：位置、输入输出摘要与内容块。
 */
class AcpToolCallParseTest {

    /** JSON 解析器。 */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /**
     * 创建事件：位置取 locations[0].path。
     *
     * @throws Exception JSON 解析失败
     */
    @Test
    void createUsesFirstLocation() throws Exception {
        AcpSessionService.ToolCallState state = AcpSessionService.describeToolCall(MAPPER.readTree("""
                {"sessionUpdate":"tool_call","toolCallId":"call_1","title":"Reading file",
                 "name":"read_file","kind":"read","status":"pending",
                 "locations":[{"path":"D:\\\\work\\\\fablecode\\\\src\\\\Main.java"}]}
                """));

        assertEquals("call_1", state.toolCallId());
        assertEquals("read_file", state.name());
        assertEquals("read", state.kind());
        assertEquals("D:\\work\\fablecode\\src\\Main.java", state.location());
        assertTrue(state.input().isEmpty());
    }

    /**
     * 更新事件：没有 locations 时从 rawInput 取命令，并带上输出与内容块。
     *
     * @throws Exception JSON 解析失败
     */
    @Test
    void updateFallsBackToRawInputAndSummarizesOutput() throws Exception {
        AcpSessionService.ToolCallState state = AcpSessionService.describeToolCall(MAPPER.readTree("""
                {"sessionUpdate":"tool_call_update","toolCallId":"call_2","status":"completed",
                 "rawInput":{"command":"mvn -q -DskipTests compile"},
                 "rawOutput":{"output":"[INFO] BUILD SUCCESS"},
                 "content":[{"type":"content","content":{"type":"text","text":"compiled"}},
                            {"type":"diff","path":"src/Main.java","additions":2,"deletions":1},
                            {"type":"terminal","terminalId":"term-1"}]}
                """));

        assertEquals("mvn -q -DskipTests compile", state.location());
        assertEquals("mvn -q -DskipTests compile", state.input());
        assertEquals("[INFO] BUILD SUCCESS", state.output());
        assertEquals(List.of("compiled", "src/Main.java (+2/-1)", "terminal: term-1"),
                state.contentLines());
    }

    /**
     * 真实 OpenCode shell 同时返回 cwd location 和 command，输入不能被 cwd 遮掉。
     *
     * @throws Exception JSON 解析失败
     */
    @Test
    void shellKeepsCommandAlongsideWorkingDirectory() throws Exception {
        AcpSessionService.ToolCallState state = AcpSessionService.describeToolCall(MAPPER.readTree("""
                {"sessionUpdate":"tool_call","toolCallId":"functions.shell:0","name":"shell",
                 "title":"Get-Content README.md","kind":"execute","status":"pending",
                 "locations":[{"path":"D:/work/fablecode"}],
                 "rawInput":{"command":"Get-Content README.md","cwd":"D:/work/fablecode",
                             "description":"Read the README"}}
                """));
        assertEquals("D:/work/fablecode", state.location());
        assertEquals("Get-Content README.md", state.input());
        assertEquals("Read the README", state.description());
    }

    /**
     * 缺 toolCallId 的更新不会生成可合并快照（上层据此丢弃）。
     *
     * @throws Exception JSON 解析失败
     */
    @Test
    void missingIdYieldsBlankId() throws Exception {
        AcpSessionService.ToolCallState state = AcpSessionService.describeToolCall(
                MAPPER.readTree("{\"sessionUpdate\":\"tool_call_update\",\"status\":\"running\"}"));

        assertEquals("", state.toolCallId());
        assertEquals("running", state.status());
    }

    /**
     * OpenCode 把命令结果放在 rawOutput.metadata.output。
     *
     * @throws Exception JSON 解析失败
     */
    @Test
    void completedShellUsesMetadataOutput() throws Exception {
        AcpSessionService.ToolCallState state = AcpSessionService.describeToolCall(MAPPER.readTree("""
                {"sessionUpdate":"tool_call_update","toolCallId":"call_3","status":"completed",
                 "rawOutput":{"metadata":{"output":"BUILD SUCCESS","exit":0,"truncated":false}}}
                """));

        assertEquals("BUILD SUCCESS", state.output());
        assertTrue(state.input().isEmpty());
    }

    /**
     * 编辑工具的 diff 压成路径与增删行数，不倾倒整段补丁。
     *
     * @throws Exception JSON 解析失败
     */
    @Test
    void editDiffIsSummarized() throws Exception {
        AcpSessionService.ToolCallState state = AcpSessionService.describeToolCall(MAPPER.readTree("""
                {"sessionUpdate":"tool_call_update","toolCallId":"call_4","status":"completed",
                 "rawOutput":{"metadata":{"diff":"--- b/src/Main.java\\n+++ b/src/Main.java\\n@@ -1 +1 @@\\n-old\\n+new\\n"}}}
                """));

        assertEquals("src/Main.java (+1/-1)", state.output());
        assertEquals(1, state.additions());
        assertEquals(1, state.deletions());
    }

    /** 内容块 diff 只有旧 / 新文本时按行 diff 统计增删。 */
    @Test
    void contentDiffCountsOldAndNewText() throws Exception {
        AcpSessionService.ToolCallState state = AcpSessionService.describeToolCall(MAPPER.readTree("""
                {"sessionUpdate":"tool_call_update","toolCallId":"call_5","kind":"edit","status":"completed",
                 "content":[{"type":"diff","path":"src/Main.java",
                             "oldText":"a\\nb\\nc\\n","newText":"a\\nx\\ny\\nc\\n"}]}
                """));
        assertEquals(2, state.additions());
        assertEquals(1, state.deletions());
    }

    /** 内容块里以普通文本返回的统一 diff 也要能统计增删行。 */
    @Test
    void contentTextUnifiedDiffCountsAdditionsAndDeletions() throws Exception {
        AcpSessionService.ToolCallState state = AcpSessionService.describeToolCall(MAPPER.readTree("""
                {"sessionUpdate":"tool_call_update","toolCallId":"call_9","kind":"edit","status":"completed",
                 "content":[{"type":"content","content":{"type":"text",
                   "text":"--- D:\\\\work\\\\a.txt\\n+++ D:\\\\work\\\\a.txt\\n@@ -1,2 +1,2 @@\\n-old\\n-removed\\n+new\\n+added\\n"}}]}
                """));
        assertEquals(2, state.additions());
        assertEquals(2, state.deletions());
    }

    /** 编辑工具 rawInput 的 oldString / newString 也能估算增删。 */
    @Test
    void editRawInputEstimatesLineStats() throws Exception {
        AcpSessionService.ToolCallState state = AcpSessionService.describeToolCall(MAPPER.readTree("""
                {"sessionUpdate":"tool_call","toolCallId":"call_6","name":"edit","kind":"edit",
                 "status":"in_progress","rawInput":{"filePath":"src/Main.java",
                 "oldString":"a\\nb\\n","newString":"a\\nc\\n"}}
                """));
        assertEquals(1, state.additions());
        assertEquals(1, state.deletions());
    }

    /** write 工具按整段内容计新增行，删除为 0。 */
    @Test
    void writeRawInputCountsAddedLines() throws Exception {
        AcpSessionService.ToolCallState state = AcpSessionService.describeToolCall(MAPPER.readTree("""
                {"sessionUpdate":"tool_call","toolCallId":"call_7","name":"write_file","kind":"write",
                 "status":"in_progress","rawInput":{"filePath":"src/New.java",
                 "content":"one\\ntwo\\n"}}
                """));
        assertEquals(2, state.additions());
        assertEquals(0, state.deletions());
    }

    /** 读取类工具的输出即使出现 +/- 行，也不能被误统计成 diff 增删行。 */
    @Test
    void readContentWithPlusMinusLinesHasNoLineStats() throws Exception {
        AcpSessionService.ToolCallState state = AcpSessionService.describeToolCall(MAPPER.readTree("""
                {"sessionUpdate":"tool_call_update","toolCallId":"call_read_diff","kind":"read",
                 "status":"completed","content":[{"type":"content","content":{"type":"text",
                   "text":"--- a.txt\\n+++ b.txt\\n@@ -1 +1 @@\\n-old\\n+new\\n"}}]}
                """));
        assertEquals(-1, state.additions());
        assertEquals(-1, state.deletions());
        assertTrue(!state.hasLineStats());
    }

    /** 没有 diff 线索时统计保持未知，界面不显示伪造的 +0 -0。 */
    @Test
    void missingDiffLeavesLineStatsUnknown() throws Exception {
        AcpSessionService.ToolCallState state = AcpSessionService.describeToolCall(MAPPER.readTree("""
                {"sessionUpdate":"tool_call_update","toolCallId":"call_8","status":"completed"}
                """));
        assertEquals(-1, state.additions());
        assertEquals(-1, state.deletions());
        assertTrue(!state.hasLineStats());
    }

    /**
     * 空 rawInput / rawOutput 不能被序列化成 {@code {}} / {@code []} 当参数或详情。
     *
     * @throws Exception JSON 解析失败
     */
    @Test
    void emptyRawContainersAreNotSerialized() throws Exception {
        AcpSessionService.ToolCallState state = AcpSessionService.describeToolCall(MAPPER.readTree("""
                {"sessionUpdate":"tool_call","toolCallId":"call_5","name":"edit","kind":"edit",
                 "status":"in_progress","rawInput":{},"rawOutput":[]}
                """));

        assertTrue(state.location().isEmpty());
        assertTrue(state.input().isEmpty());
        assertTrue(state.output().isEmpty());
    }
}
