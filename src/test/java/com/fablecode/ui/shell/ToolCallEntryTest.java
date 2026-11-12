package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolKind;
import com.fablecode.ui.conversation.ToolState;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 工具调用增量合并：状态推进、目标相对化、耗时与详情脱敏。
 */
class ToolCallEntryTest {

    /** 项目根目录。 */
    private static final Path ROOT = Path.of("D:\\work\\fablecode");

    /** 起始时间。 */
    private static final Instant START = Instant.parse("2026-11-11T10:24:03Z");

    /**
     * 首次调用只带标题 / 分类 / 状态，目标取绝对路径并收敛成相对路径。
     */
    @Test
    void firstCallQueuesWithRelativeTarget() {
        ToolCallEntry entry = new ToolCallEntry("call_1", ROOT);
        entry.merge(state("", "Reading file", "read_file", "read", "pending",
                "D:\\work\\fablecode\\src\\Main.java", "", "", List.of()), START);

        ToolActivity activity = entry.toActivity();
        assertEquals(ToolState.QUEUED, activity.state());
        assertEquals(ToolKind.READ, activity.kind());
        assertEquals("src/Main.java", activity.target());
        assertEquals(I18n.get(I18nKeys.UI_CHAT_TOOL_READ), activity.displayName());
        assertEquals("", activity.duration());
        assertFalse(activity.hasDetail());
    }

    /**
     * 状态推进到完成：补上耗时，输出进入详情且保留换行。
     */
    @Test
    void completedCallComputesDurationAndDetails() {
        ToolCallEntry entry = new ToolCallEntry("call_2", ROOT);
        entry.merge(state("", "Run build", "run_command", "execute", "in_progress",
                "mvn -q -DskipTests compile", "mvn -q -DskipTests compile", "", List.of()), START);
        entry.merge(state("", "", "", "", "completed", "",
                "", "[INFO] BUILD SUCCESS", List.of()), START.plusMillis(2_500));

        ToolActivity activity = entry.toActivity();
        assertEquals(ToolState.COMPLETED, activity.state());
        assertEquals(ToolKind.COMMAND, activity.kind());
        assertEquals("2.5s", activity.duration());
        assertEquals("mvn -q -DskipTests compile", activity.target());
        assertTrue(activity.detailLines().stream().anyMatch(line -> line.contains("BUILD SUCCESS")));
        assertTrue(activity.detailLines().stream().anyMatch(line -> line.startsWith("input  ")));
    }

    /**
     * 命令没有 location 时，目标回退到 rawInput 摘要，不显示空白的 Run。
     */
    @Test
    void commandTargetFallsBackToInput() {
        ToolCallEntry entry = new ToolCallEntry("call_cmd", ROOT);
        entry.merge(state("", "Run", "", "execute", "in_progress",
                "", "pnpm test", "", List.of()), START);

        ToolActivity activity = entry.toActivity();
        assertEquals(I18n.get(I18nKeys.UI_CHAT_TOOL_COMMAND), activity.displayName());
        assertEquals("pnpm test", activity.target());
    }

    /**
     * 真实 shell 的 location 是项目根目录，目标必须取 command；完成更新不能再用 cwd 覆盖它。
     */
    @Test
    void commandSurvivesWorkingDirectoryLocationAndCompletion() {
        ToolCallEntry entry = new ToolCallEntry("functions.shell:0", ROOT);
        String command = "Get-Content .agents\\\\TODO.md";
        entry.merge(state("functions.shell:0", command, "shell", "execute", "pending",
                ROOT.toString(), command, "", List.of()), START);
        assertEquals(command, entry.toActivity().target());
        entry.merge(state("functions.shell:0", "", "", "", "completed",
                ROOT.toString(), "", "done", List.of()), START.plusSeconds(1));
        assertEquals(command, entry.toActivity().target());
        assertEquals(ToolState.COMPLETED, entry.toActivity().state());
    }

    /**
     * subagent 的标题与显示名相同，目标不应重复显示标题，而应取具体输入。
     */
    @Test
    void subagentTargetUsesSpecificInput() {
        ToolCallEntry entry = new ToolCallEntry("call_sub", ROOT);
        entry.merge(state("subagent", "subagent", "subagent", "other", "in_progress",
                "", "Review workspace services", "", List.of()), START);

        ToolActivity activity = entry.toActivity();
        assertEquals("subagent", activity.displayName());
        assertEquals("Review workspace services", activity.target());
    }

    /**
     * 取消是中性终态，不带失败语义，右侧文案走 Cancelled。
     */
    @Test
    void cancelledCallUsesCancelledStatus() {
        ToolCallEntry entry = new ToolCallEntry("call_3", ROOT);
        entry.merge(state("", "", "", "edit", "in_progress", "", "", "", List.of()), START);
        entry.merge(state("", "", "", "", "cancelled", "", "", "", List.of()), START.plusMillis(900));

        ToolActivity activity = entry.toActivity();
        assertEquals(ToolState.CANCELLED, activity.state());
        assertEquals(I18nKeys.UI_CHAT_TOOL_STATUS_CANCELLED, activity.state().defaultStatusKey());
        assertEquals("0.9s", activity.duration());
    }

    /**
     * 未知分类用标题当显示名，避免出现协议程序名。
     */
    @Test
    void otherKindUsesTitleAsName() {
        ToolCallEntry entry = new ToolCallEntry("call_4", ROOT);
        entry.merge(state("", "Fetch docs", "fetch", "fetch", "pending", "", "", "", List.of()), START);

        ToolActivity activity = entry.toActivity();
        assertEquals(ToolKind.OTHER, activity.kind());
        assertEquals("Fetch docs", activity.displayName());
    }

    /**
     * 输入与输出中的密钥在进入详情前被脱敏。
     */
    @Test
    void detailsAreRedacted() {
        ToolCallEntry entry = new ToolCallEntry("call_5", ROOT);
        entry.merge(state("", "", "", "execute", "completed", "",
                "curl -H 'Authorization: Bearer abcdef123456789'",
                "api_key=sk-1234567890abcdef", List.of()), START);

        ToolActivity activity = entry.toActivity();
        String detail = String.join("\n", activity.detailLines());
        assertFalse(detail.contains("abcdef123456789"));
        assertFalse(detail.contains("sk-1234567890abcdef"));
        assertTrue(detail.contains("****"));
    }

    /**
     * 构造一份解析快照。
     */
    private static AcpSessionService.ToolCallState state(String id, String title, String name,
                                                         String kind, String status, String location,
                                                         String input, String output,
                                                         List<String> content) {
        return new AcpSessionService.ToolCallState(id, title, name, kind, status, location,
                input, output, content);
    }
}
