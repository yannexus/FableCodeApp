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

    /** 用户停止回合时，仍在运行的工具必须本地收口为取消；已完成的不受影响。 */
    @Test
    void cancelIfActiveStopsRunningTool() {
        ToolCallEntry running = new ToolCallEntry("call_run", ROOT);
        running.merge(state("", "Run build", "run_command", "execute", "in_progress",
                "mvn -q compile", "", "", List.of()), START);
        assertTrue(running.cancelIfActive(START.plusSeconds(2)));
        assertEquals(ToolState.CANCELLED, running.toActivity().state());

        ToolCallEntry done = new ToolCallEntry("call_done", ROOT);
        done.merge(state("", "Read", "read_file", "read", "completed",
                "a.txt", "", "", List.of()), START);
        assertFalse(done.cancelIfActive(START.plusSeconds(2)));
        assertEquals(ToolState.COMPLETED, done.toActivity().state());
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
        assertEquals("build", activity.target(), "command segments should show the task description, not the command line");
        assertTrue(activity.detailLines().stream().anyMatch(line -> line.contains("BUILD SUCCESS")));
        assertEquals("mvn -q -DskipTests compile", activity.detailLines().getFirst(),
            "the command text only appears in detail and is not prefixed with input");
    }

    /**
     * 没有描述、标题也只是命令原文时，目标回退到命令原文。
     */
    @Test
    void commandTargetFallsBackToCommand() {
        ToolCallEntry entry = new ToolCallEntry("call_cmd", ROOT);
        entry.merge(state("", "Run", "", "execute", "in_progress",
                "", "pnpm test", "", List.of()), START);

        ToolActivity activity = entry.toActivity();
        assertEquals(I18n.get(I18nKeys.UI_CHAT_TOOL_COMMAND_RAN), activity.displayName());
        assertEquals("pnpm test", activity.target(), "without a description, Ran should show the command text");
        assertTrue(activity.detailLines().contains("pnpm test"));
    }

    /**
     * 真实 shell 的 location 是项目根目录，标题就是命令：行上显示命令，完成后也不能丢。
     */
    @Test
    void commandStaysInRowWhenTitleIsTheCommand() {
        ToolCallEntry entry = new ToolCallEntry("functions.shell:0", ROOT);
        String command = "Get-Content .agents\\\\TODO.md";
        entry.merge(state("functions.shell:0", command, "shell", "execute", "pending",
                ROOT.toString(), command, "", List.of()), START);
        assertEquals(command, entry.toActivity().target());
        assertEquals(command, entry.toActivity().detailLines().getFirst());
        entry.merge(state("functions.shell:0", "", "", "", "completed",
                ROOT.toString(), "", "done", List.of()), START.plusSeconds(1));
        assertEquals(command, entry.toActivity().target());
        assertEquals(ToolState.COMPLETED, entry.toActivity().state());
    }

    /**
     * 读取工作区根目录：相对化结果是空串，行上要显示根目录名而不是空白。
     */
    @Test
    void directoryReadAtProjectRootShowsRootName() {
        ToolCallEntry entry = new ToolCallEntry("call_dir", ROOT);
        entry.merge(state("call_dir", "", "", "read", "completed",
                ROOT.toString(), ROOT.toString(), "", List.of()), START);

        assertEquals(ROOT.getFileName() + "/", entry.toActivity().target());
        assertEquals(ROOT.toString(), entry.toActivity().detailLines().getFirst());
    }

    /**
     * 有任务描述时行上显示任务，命令作为次级文本挂在行尾。
     */
    @Test
    void commandRowKeepsTaskAndCommand() {
        ToolCallEntry entry = new ToolCallEntry("both", ROOT);
        entry.merge(state("both", "Run command", "删除截断文案与多余空行", "shell", "execute",
                "completed", ROOT.toString(), "python - <<'EOF' ...", "", List.of()), START);

        ToolActivity activity = entry.toActivity();
        assertEquals("删除截断文案与多余空行", activity.target(), "task description should be shown on the row");
        assertEquals("python - <<'EOF' ...", activity.command(), "command should be kept as secondary text");
        assertEquals("python - <<'EOF' ...", activity.detailLines().getFirst());
    }

    /**
     * 标题其实是命令输出时不能当任务，行上回退命令原文、不再挂次级文本。
     */
    @Test
    void outputLikeTitleFallsBackToCommand() {
        ToolCallEntry entry = new ToolCallEntry("out", ROOT);
        entry.merge(state("out", "Stdout: BUILD SUCCESS", "shell", "execute", "completed",
                ROOT.toString(), "mvn -q compile", "", List.of()), START);

        ToolActivity activity = entry.toActivity();
        assertEquals("mvn -q compile", activity.target());
        assertEquals("", activity.command(), "command already shown on the row, no need to repeat");
    }

    /**
     * 行上就是命令时，次级文本必须为空，避免同一命令显示两遍。
     */
    @Test
    void commandHintIsEmptyWhenRowShowsTheCommand() {
        ToolCallEntry entry = new ToolCallEntry("one", ROOT);
        entry.merge(state("one", "git status --short", "shell", "execute", "completed",
                ROOT.toString(), "git status --short", "", List.of()), START);

        assertEquals("git status --short", entry.toActivity().target());
        assertEquals("", entry.toActivity().command());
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
        assertEquals(I18n.get(I18nKeys.UI_CHAT_TOOL_SUBAGENT), activity.displayName());
        assertEquals(ToolKind.SUBAGENT, activity.kind());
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
     * fetch 协议分类使用固定 Fetch 标签，行上显示抓取 URL，不再落到 Tool。
     */
    @Test
    void fetchKindUsesFixedLabelAndUrlTarget() {
        ToolCallEntry entry = new ToolCallEntry("call_fetch", ROOT);
        entry.merge(state("call_fetch", "Fetch docs", "webfetch", "fetch", "in_progress",
                "https://docs.example.com/guide", "", "", List.of()), START);

        ToolActivity activity = entry.toActivity();
        assertEquals(ToolKind.FETCH, activity.kind());
        assertEquals(I18n.get(I18nKeys.UI_CHAT_TOOL_FETCH), activity.displayName());
        assertEquals("https://docs.example.com/guide", activity.target());
    }

    /**
     * 协议 kind 缺失或仍是 other 时，后续明确的 webfetch name 也能归到 Fetch。
     */
    @Test
    void webfetchNameMapsWithoutProtocolKind() {
        ToolCallEntry entry = new ToolCallEntry("late_fetch", ROOT);
        entry.merge(state("late_fetch", "Fetch docs", "", "other", "pending",
                "https://docs.example.com/guide", "", "", List.of()), START);
        assertEquals(ToolKind.OTHER, entry.toActivity().kind());

        entry.merge(state("late_fetch", "", "webfetch", "", "in_progress",
                "", "", "", List.of()), START.plusSeconds(1));
        assertEquals(ToolKind.FETCH, entry.toActivity().kind());
        assertEquals(I18n.get(I18nKeys.UI_CHAT_TOOL_FETCH), entry.toActivity().displayName());
    }

    /**
     * 自由任务标题不覆盖固定搜索标签；后续 title 更新也不污染运行状态使用的名称。
     */
    @Test
    void auditTitleDoesNotBecomeToolLabel() {
        ToolCallEntry entry = new ToolCallEntry("call_search", ROOT);
        String title = "架构边界与代码卫生审计: grep";
        entry.merge(state("call_search", title, "grep", "other", "in_progress",
                "src/main/java", "pattern", "", List.of()), START);
        assertEquals(ToolKind.SEARCH, entry.toActivity().kind());
        assertEquals(I18n.get(I18nKeys.UI_CHAT_TOOL_SEARCH), entry.toActivity().displayName());
        assertFalse(entry.toActivity().detailLines().stream().anyMatch(line -> line.startsWith("title  ")));
        entry.merge(state("call_search", "另一项审计: grep", "", "", "in_progress",
                "", "", "", List.of()), START.plusSeconds(1));
        assertEquals(I18n.get(I18nKeys.UI_CHAT_TOOL_SEARCH), entry.toActivity().displayName());
    }

    /** 协议 search 分类和后补 name 都使用固定类别，不依赖 title。 */
    @Test
    void searchKindAndLateNameAreMappedWithoutGuessingTitle() {
        ToolCallEntry entry = new ToolCallEntry("search", ROOT);
        entry.merge(state("search", "架构边界: grep", "", "search", "pending",
                "", "query", "", List.of()), START);
        assertEquals(ToolKind.SEARCH, entry.toActivity().kind());
        ToolCallEntry late = new ToolCallEntry("late", ROOT);
        late.merge(state("late", "架构边界: grep", "", "other", "pending",
                "", "query", "", List.of()), START);
        assertEquals(I18n.get(I18nKeys.UI_CHAT_TOOL_OTHER), late.toActivity().displayName());
        late.merge(state("late", "", "grep", "", "in_progress",
                "", "", "", List.of()), START);
        assertEquals(ToolKind.SEARCH, late.toActivity().kind());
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

    /** 多行命令完整留在详情，不能为了摘要单行而改坏原始输入。 */
    @Test
    void multilineInputIsPreservedInDetailsWithoutTitleMetadata() {
        String command = "$a = Get-Content README.md\r\nWrite-Output $a\n\tgit status";
        String normalized = "$a = Get-Content README.md\nWrite-Output $a\n\tgit status";
        ToolCallEntry entry = new ToolCallEntry("multi", ROOT);
        entry.merge(state("multi", "Inspect repository status", "shell", "execute", "in_progress",
                ROOT.toString(), command, "output", List.of()), START);
        assertEquals("Inspect repository status", entry.toActivity().target());
        assertEquals(normalized, entry.toActivity().detailLines().getFirst(),
                "多行与制表符保留，CRLF 归一为 LF");
        assertFalse(entry.toActivity().detailLines().stream().anyMatch(line -> line.startsWith("title  ")));
    }

    /**
     * 命令输出的 ANSI 颜色码不能进入展示文本。
     *
     * <p>终端输出常带 SGR 序列；若原样交给 Label，会画出 {@code [32;1m} 并让控制字符进入
     * DirectWrite 排版。清洗落在合并入口，行目标、次级文本与详情一起受益。</p>
     */
    @Test
    void toolOutputDropsAnsiEscapeSequences() {
        String output = "\u001B[32;1mName\u001B[0m  \u001B[32;1m----\u001B[0m\r\n"
                + "pwsh.exe  \u001B[31;1merror\u001B[0m";
        ToolCallEntry entry = new ToolCallEntry("ansi", ROOT);
        entry.merge(state("ansi", "Run", "shell", "execute", "completed",
                ROOT.toString(), "Get-ChildItem", output, List.of()), START);

        ToolActivity activity = entry.toActivity();
        String detail = activity.detailLines().getLast();
        assertFalse(detail.contains("\u001B"), "详情里残留 ESC");
        assertFalse(detail.contains("[32;1m"), "详情里残留 SGR 参数");
        assertTrue(detail.startsWith("Name"), "颜色码移除后保留原始文字");
        assertTrue(detail.contains("pwsh.exe"));
        assertTrue(detail.contains("error"));
    }

    /** 命令分项显示「Ran + 正在做什么」；没有描述时回退命令原文，详情仍保留命令。 */
    @Test
    void commandRowShowsRanAndAgentDescription() {
        ToolCallEntry entry = new ToolCallEntry("ran", ROOT);
        entry.merge(state("ran", "Run command", "Build frontend to verify no errors",
                "shell", "execute", "completed", ROOT.toString(), "npm run build 2>&1",
                "", List.of()), START);

        ToolActivity activity = entry.toActivity();
        assertEquals("Ran", activity.displayName());
        assertEquals("Build frontend to verify no errors", activity.target());
        assertEquals("npm run build 2>&1", activity.detailLines().getFirst());
    }

    /** 有描述用描述；没有描述时标题去动词后仍可用则用标题，否则回退命令原文。 */
    @Test
    void commandRowFallsBackFromDescriptionToTitleThenCommand() {
        ToolCallEntry titled = new ToolCallEntry("title", ROOT);
        titled.merge(state("title", "Run the full test suite", "shell", "execute", "completed",
                ROOT.toString(), "mvn test", "", List.of()), START);
        assertEquals("Ran", titled.toActivity().displayName());
        assertEquals("the full test suite", titled.toActivity().target());

        ToolCallEntry bare = new ToolCallEntry("bare", ROOT);
        bare.merge(state("bare", "Run command", "shell", "execute", "completed",
                ROOT.toString(), "mvn test", "", List.of()), START);
        assertEquals("Ran", bare.toActivity().displayName());
        assertEquals("mvn test", bare.toActivity().target());
    }

    /** 同一行合并后续编辑时，重新进入运行要清掉上一轮结束时间。 */
    @Test
    void reenteringRunningClearsPreviousEnd() {
        ToolCallEntry entry = new ToolCallEntry("re", ROOT);
        entry.merge(state("re", "Edit Main", "edit", "edit", "in_progress",
                "src/Main.java", "", "", List.of()), START);
        entry.merge(state("", "", "", "", "completed", "", "", "", List.of()), START.plusSeconds(1));
        assertEquals("1.0s", entry.toActivity().duration());

        entry.merge(state("", "", "", "", "in_progress", "", "", "", List.of()), START.plusSeconds(5));
        assertEquals("", entry.toActivity().duration());
    }

    /**
     * 同一调用更新覆盖统计；同路径合并的后续调用累加统计。
     */
    @Test
    void mergesLineStatsPerCallAndAccumulatesAcrossCalls() {
        ToolCallEntry entry = new ToolCallEntry("e1", ROOT);
        entry.merge(new AcpSessionService.ToolCallState("e1", "Edit", "", "edit", "edit",
                "in_progress", "src/Main.java", "", "", List.of(), 2, 1), START);
        assertEquals(2, entry.toActivity().additions());
        assertEquals(1, entry.toActivity().deletions());

        entry.merge(new AcpSessionService.ToolCallState("e1", "", "", "", "", "completed",
                "", "", "", List.of(), 4, 1), START.plusSeconds(1));
        assertEquals(4, entry.toActivity().additions());
        assertEquals(1, entry.toActivity().deletions());

        entry.merge(new AcpSessionService.ToolCallState("e2", "Edit", "", "edit", "edit",
                "completed", "src/Main.java", "", "", List.of(), 3, 2), START.plusSeconds(2));
        assertEquals(7, entry.toActivity().additions());
        assertEquals(3, entry.toActivity().deletions());
        assertTrue(entry.toActivity().hasLineStats());
    }

    /** 读取类工具即使上游误带增删统计，也不应进入合并结果或显示 +N -N。 */
    @Test
    void readToolIgnoresLineStats() {
        ToolCallEntry entry = new ToolCallEntry("r1", ROOT);
        entry.merge(new AcpSessionService.ToolCallState("r1", "Read", "", "read", "read",
                "completed", "src/Main.java", "", "", List.of(), 3, 1), START);
        assertTrue(!entry.toActivity().hasLineStats());
        assertEquals(-1, entry.toActivity().additions());
        assertEquals(-1, entry.toActivity().deletions());
    }

    /**
     * 构造一份解析快照。
     */
    private static AcpSessionService.ToolCallState state(String id, String title, String name,
                                                         String kind, String status, String location,
                                                         String input, String output,
                                                         List<String> content) {
        return state(id, title, "", name, kind, status, location, input, output, content);
    }

    /**
     * 构造一份带任务描述的解析快照。
     */
    private static AcpSessionService.ToolCallState state(String id, String title, String description,
                                                         String name, String kind, String status,
                                                         String location, String input,
                                                         String output, List<String> content) {
        return new AcpSessionService.ToolCallState(id, title, description, name, kind, status,
                location, input, output, content);
    }
}
