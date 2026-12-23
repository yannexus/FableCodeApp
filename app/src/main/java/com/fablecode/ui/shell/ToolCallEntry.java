package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.logging.LogRedactor;
import com.fablecode.text.AnsiText;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolKind;
import com.fablecode.ui.conversation.ToolState;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 一次工具调用在 UI 侧的累积状态。
 *
 * <p>{@code tool_call} 只带标题与分类，{@code tool_call_update} 再逐步补齐状态、位置与结果；
 * 本类负责把这些增量合并成一条可直接渲染的 {@link ToolActivity}，同时记录开始/结束时间。
 * 视图只读合并结果，不再判断协议字段。</p>
 */
final class ToolCallEntry {

    /** 活动抽屉的时间格式。 */
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm:ss");

    /** 详情里原始输入的最大展示长度。 */
    private static final int INPUT_MAX = 300;

    /** 详情里单条内容块的最大展示长度。 */
    private static final int CONTENT_MAX = 300;

    /** 详情里输出摘要的最大展示长度。 */
    private static final int OUTPUT_MAX = 2_000;

    /** 标题里常见的命令输出 / 错误前缀；这类标题不能当任务描述。 */
    private static final List<String> OUTPUT_PREFIXES = List.of(
            "stdout:", "stderr:", "output:", "result:", "exit code", "exited with code", "```");

    /** 命令类标题里只重复动作词的常见前缀；去掉后才是「正在做什么」。 */
    private static final List<String> COMMAND_TITLE_VERBS = List.of(
            "running:", "running ", "run:", "run ", "executing:", "executing ",
            "execute:", "execute ");

    /** 工具调用 ID（会话内唯一）。 */
    private final String toolCallId;

    /** 项目根目录；用于把绝对路径收敛成相对路径，可为 null。 */
    private final Path projectRoot;

    /** 开始时间（第一次收到更新时记录）。 */
    private Instant startedAt;

    /** 终止时间（completed / failed / cancelled）。 */
    private Instant endedAt;

    /** 人类可读标题。 */
    private String title = "";

    /** Agent 给出的任务描述（「正在做什么」）；命令类行优先展示它。 */
    private String description = "";

    /** 工具程序名。 */
    private String name = "";

    /** 目标路径或命令。 */
    private String location = "";

    /** 原始输入摘要。 */
    private String input = "";

    /** 原始输出摘要。 */
    private String output = "";

    /** 内容块摘要。 */
    private List<String> contentLines = List.of();

    /** 图标档位。 */
    private ToolKind kind = ToolKind.OTHER;

    /** 保留协议分类，后续仅补 name 时也能重新映射。 */
    private String protocolKind = "";

    /** 执行状态。 */
    private ToolState state = ToolState.QUEUED;

    /** 状态文案 key；null 表示用状态默认文案。 */
    private String statusKey;

    /** 最近一次合并后的展示模型；合并后失效，避免每次快照重复脱敏与路径归一化。 */
    private ToolActivity activity;

    /** 按原始 toolCallId 保存的增删行统计；同路径合并多次编辑时累加。 */
    private final Map<String, int[]> lineStatsByCall = new LinkedHashMap<>();

    /**
     * 创建一条工具活动。
     *
     * @param toolCallId  工具调用 ID
     * @param projectRoot 项目根目录，可为 null
     */
    ToolCallEntry(String toolCallId, Path projectRoot) {
        this.toolCallId = toolCallId == null ? "" : toolCallId;
        this.projectRoot = projectRoot;
    }

    /**
     * 工具调用 ID。
     *
     * @return ID
     */
    String toolCallId() {
        return toolCallId;
    }

    /**
     * 合并一次协议更新；只覆盖本次实际出现的字段。
     *
     * <p>命令输出常带 ANSI 颜色码与光标控制序列，进入展示模型前统一交给
     * {@link AnsiText#strip(String)} 清洗；清洗后变空的字段视为「本次没有值」，
     * 不覆盖已有内容。</p>
     *
     * @param update 已解析快照
     * @param now    本次更新时间
     */
    void merge(AcpSessionService.ToolCallState update, Instant now) {
        activity = null;
        if (startedAt == null) {
            startedAt = now;
        }
        String cleanTitle = AnsiText.strip(update.title());
        if (!cleanTitle.isBlank()) {
            title = cleanTitle;
        }
        String cleanDescription = AnsiText.strip(update.description());
        if (!cleanDescription.isBlank()) {
            description = cleanDescription;
        }
        String cleanName = AnsiText.strip(update.name());
        if (!cleanName.isBlank()) {
            name = cleanName;
        }
        String cleanLocation = AnsiText.strip(update.location());
        if (!cleanLocation.isBlank()) {
            location = cleanLocation;
        }
        String cleanInput = AnsiText.strip(update.input());
        if (!cleanInput.isBlank()) {
            input = cleanInput;
        }
        String cleanOutput = AnsiText.strip(update.output());
        if (!cleanOutput.isBlank()) {
            output = cleanOutput;
        }
        List<String> cleanLines = AnsiText.stripAll(update.contentLines());
        if (!cleanLines.isEmpty()) {
            contentLines = cleanLines;
        }
        if (!update.kind().isBlank()) {
            protocolKind = update.kind();
        }
        kind = kindOf(protocolKind, name);
        if (update.hasLineStats() && (kind == ToolKind.EDIT || kind == ToolKind.WRITE)) {
            String callId = update.toolCallId().isBlank() ? toolCallId : update.toolCallId();
            lineStatsByCall.put(callId, new int[] {update.additions(), update.deletions()});
        }
        if (!update.status().isBlank()) {
            applyStatus(update.status(), now);
        }
    }

    /** 合计当前合并行内所有调用的增删行；没有任何已知统计时返回 -1/-1。 */
    private int[] lineStats() {
        if (lineStatsByCall.isEmpty()) {
            return new int[] {-1, -1};
        }
        int additions = 0;
        int deletions = 0;
        for (int[] stats : lineStatsByCall.values()) {
            additions += stats[0];
            deletions += stats[1];
        }
        return new int[] {additions, deletions};
    }

    /**
     * 把仍在排队 / 运行 / 等待审批的调用强制落到取消态。
     *
     * <p>回合被用户取消（Stop / 立即发送插队）后，协议可能不再为在途工具补发终态；
     * 若不在这里收口，行内扫光会一直转下去。已处于终态的行不受影响。</p>
     *
     * @param now 结束时间
     * @return true 表示本次确实从活跃态改为取消
     */
    boolean cancelIfActive(Instant now) {
        if (!state.isActive()) {
            return false;
        }
        state = ToolState.CANCELLED;
        statusKey = null;
        markEnded(now);
        activity = null;
        return true;
    }

    /**
     * 合并后的展示模型。
     *
     * @return 工具活动
     */
    ToolActivity toActivity() {
        if (activity == null) {
            int[] stats = lineStats();
            activity = new ToolActivity(displayName(), nameKey(), target(), kind, state,
                    statusKey, duration(), details(), commandHint(), stats[0], stats[1]);
        }
        return activity;
    }

    /**
     * 协议分类是否会被合并成「编辑」行；只有编辑行才参与同路径合并探测。
     *
     * @param protocolKind 协议 kind
     * @param toolName     工具程序名
     * @return true 表示编辑类工具
     */
    static boolean isEditKind(String protocolKind, String toolName) {
        return kindOf(protocolKind, toolName) == ToolKind.EDIT;
    }

    /**
     * 行标签 key：命令类用「Ran」，其它沿用分类默认标签。
     *
     * @return message key
     */
    private String nameKey() {
        return kind == ToolKind.COMMAND ? I18nKeys.UI_CHAT_TOOL_COMMAND_RAN : kind.defaultNameKey();
    }

    /**
     * 活动抽屉使用的时间（开始时间）。
     *
     * @return HH:mm:ss；未开始时为空串
     */
    String time() {
        return startedAt == null ? "" : LocalTime.ofInstant(startedAt, ZoneId.systemDefault())
                .format(TIME_FORMAT);
    }

    /**
     * 工具显示名统一使用分类的 i18n 标签；Agent 标题只能作为描述。
     *
     * @return 显示名
     */
    private String displayName() {
        return "";
    }

    /**
     * 目标展示值。
     *
     * <p>命令类工具优先显示 Agent 的任务描述，没有描述（或标题其实是输出文本）时回退命令原文；
     * 有描述时命令原文另作次级文本挂在行尾，并同时保留在展开后的 detail 里。</p>
     *
     * @return 目标
     */
    private String target() {
        if (kind == ToolKind.COMMAND) {
            String task = commandTask();
            return LogRedactor.redact(task.isBlank() ? commandText() : task);
        }
        String value = location;
        if (value.isBlank() && !input.isBlank()) {
            value = input;
        }
        String shown = shownName();
        if (value.isBlank() && !title.isBlank() && !title.equals(shown)) {
            value = title;
        }
        if (value.isBlank() && !name.isBlank() && !name.equals(shown)) {
            value = name;
        }
        return relativize(value);
    }

    /**
     * 命令类工具的任务描述：description 优先，其次从 title 去掉动作词后得到的短语。
     *
     * <p>标题经常被 Agent 填成命令本身或命令输出（{@code Stdout: ...}、{@code ```Command rejected...}），
     * 这类值不能当任务描述，一律返回空串交给命令回退。</p>
     *
     * @return 任务描述；没有时为空串
     */
    private String commandTask() {
        String summary = description.isBlank() ? commandTitle() : description;
        return summary.isBlank() || looksLikeOutput(summary) ? "" : summary;
    }

    /**
     * 命令原文：优先 rawInput 里的命令，缺失时用标题（标题本身可能就是命令）。
     *
     * @return 命令文本；没有时为空串
     */
    private String commandText() {
        if (!input.isBlank()) {
            return input;
        }
        return title.isBlank() || looksLikeOutput(title) ? "" : title;
    }

    /**
     * 行尾次级文本：只有行上已经显示任务描述时才需要再挂一遍命令。
     *
     * @return 命令文本；行上已是命令时为空串
     */
    private String commandHint() {
        if (kind != ToolKind.COMMAND) {
            return "";
        }
        String task = commandTask();
        if (task.isBlank()) {
            return "";
        }
        String command = commandText();
        return command.equals(task) ? "" : LogRedactor.redact(command);
    }

    /**
     * 标题/描述是否其实是命令输出或错误文本，而不是任务描述。
     *
     * @param value 候选文本
     * @return true 表示应丢弃
     */
    private static boolean looksLikeOutput(String value) {
        String lower = value.strip().toLowerCase(Locale.ROOT);
        if (lower.contains("\n")) {
            return true;
        }
        for (String prefix : OUTPUT_PREFIXES) {
            if (lower.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 命令类工具的标题转描述：去掉「Run / Running / Executing」前缀；
     * 标题就是命令原文、或只剩「command」这类空描述时返回空串，交给命令原文回退。
     *
     * @return 描述短语
     */
    private String commandTitle() {
        String value = title.trim();
        if (value.isBlank() || value.equals(input.trim())) {
            return "";
        }
        boolean stripped = true;
        while (stripped) {
            stripped = false;
            String lower = value.toLowerCase(Locale.ROOT);
            for (String verb : COMMAND_TITLE_VERBS) {
                if (lower.startsWith(verb)) {
                    value = value.substring(verb.length()).trim();
                    stripped = true;
                    break;
                }
            }
        }
        String lower = value.toLowerCase(Locale.ROOT);
        if (value.isBlank() || lower.equals("run") || lower.equals("running")
                || lower.equals("execute") || lower.equals("executing")
                || lower.equals("command") || lower.equals("a command")
                || lower.equals("shell command")) {
            return "";
        }
        return value;
    }

    /**
     * 与 {@link ToolActivity#displayName()} 一致的展示名，用于避免标题与目标重复。
     *
     * @return 展示名
     */
    private String shownName() {
        String value = displayName();
        return value.isBlank() ? I18n.get(kind.defaultNameKey()) : value;
    }

    /**
     * 把项目内绝对路径收敛成相对路径并统一斜杠。
     *
     * @param value 路径或命令
     * @return 展示值
     */
    private String relativize(String value) {
        if (value.isBlank() || projectRoot == null) {
            return value.replace('\\', '/');
        }
        try {
            Path path = Path.of(value);
            if (path.isAbsolute() && path.startsWith(projectRoot)) {
                value = projectRoot.relativize(path).toString();
                if (value.isBlank()) {
                    // 目标就是工作区根：相对路径是空串，用根目录名表示，避免行上空白。
                    value = rootName();
                }
            }
        } catch (RuntimeException e) {
            // 命令、URL 等不是合法路径，按原文展示
        }
        return value.replace('\\', '/');
    }

    /**
     * 工作区根目录的展示名（如 {@code FableCode/}）。
     *
     * @return 根目录名；拿不到名字时退回路径分隔符
     */
    private String rootName() {
        Path name = projectRoot.getFileName();
        return name == null ? "/" : name + "/";
    }

    /**
     * 耗时展示值；未结束时为空串（抽屉改显示状态文案）。
     *
     * @return 形如 {@code 1.1s}
     */
    private String duration() {
        if (startedAt == null || endedAt == null) {
            return "";
        }
        long millis = Math.max(Duration.between(startedAt, endedAt).toMillis(), 100L);
        return String.format(Locale.ROOT, "%.1fs", millis / 1_000.0);
    }

    /**
     * 详情行：输入 → 内容块 → 输出，全部脱敏并按上限截断。
     *
     * @return 详情行
     */
    private List<String> details() {
        List<String> lines = new ArrayList<>();
        if (!input.isBlank()) {
            // 不加 input / argument 之类的前缀：展开后就是命令或参数原文。
            lines.add(clip(LogRedactor.redact(input), INPUT_MAX));
        }
        for (String line : contentLines) {
            if (!line.isBlank()) {
                lines.add(clip(LogRedactor.redact(line), CONTENT_MAX));
            }
        }
        if (!output.isBlank()) {
            lines.add(clip(LogRedactor.redact(output), OUTPUT_MAX));
        }
        return lines;
    }

    /**
     * 状态合并；进入终态时记录结束时间。
     *
     * @param status 协议状态
     * @param now    更新时间
     */
    private void applyStatus(String status, Instant now) {
        switch (status) {
            case "pending" -> {
                state = ToolState.QUEUED;
                statusKey = null;
                reopen(now);
            }
            case "in_progress" -> {
                state = ToolState.RUNNING;
                statusKey = null;
                reopen(now);
            }
            case "completed" -> {
                state = ToolState.COMPLETED;
                statusKey = null;
                markEnded(now);
            }
            case "failed" -> {
                state = ToolState.FAILED;
                statusKey = null;
                markEnded(now);
            }
            case "cancelled" -> {
                state = ToolState.CANCELLED;
                statusKey = null;
                markEnded(now);
            }
            case "rejected" -> {
                state = ToolState.FAILED;
                statusKey = I18nKeys.UI_CHAT_TOOL_STATUS_REJECTED;
                markEnded(now);
            }
            default -> {
                // 未知状态保持上一次的值，避免把运行中的行误判成完成
            }
        }
    }

    /**
     * 记录结束时间（只记第一次）。
     *
     * @param now 更新时间
     */
    private void markEnded(Instant now) {
        if (endedAt == null) {
            endedAt = now;
        }
    }

    /**
     * 重新进入排队 / 运行：合并同一文件的多次编辑时，耗时从本轮重新计算。
     *
     * @param now 更新时间
     */
    private void reopen(Instant now) {
        if (endedAt != null) {
            startedAt = now;
        }
        endedAt = null;
    }

    /**
     * 协议分类 → 图标档位。
     *
     * @param value 协议 kind
     * @return 图标档位
     */
    private static ToolKind kindOf(String value, String toolName) {
        ToolKind category = switch (value) {
            case "read" -> ToolKind.READ;
            case "edit", "delete", "move" -> ToolKind.EDIT;
            case "execute" -> ToolKind.COMMAND;
            case "search" -> ToolKind.SEARCH;
            case "fetch" -> ToolKind.FETCH;
            default -> ToolKind.OTHER;
        };
        if (category != ToolKind.OTHER) {
            return category;
        }
        // 仅匹配明确协议名称，不从自由文本 title 或其后缀猜测类别。
        return switch (toolName.toLowerCase(Locale.ROOT)) {
            case "grep", "glob", "search", "ripgrep" -> ToolKind.SEARCH;
            case "task", "agent", "subagent" -> ToolKind.SUBAGENT;
            case "read", "read_file" -> ToolKind.READ;
            case "webfetch", "fetch", "fetch_url", "web_fetch" -> ToolKind.FETCH;
            case "edit", "edit_file", "apply_patch" -> ToolKind.EDIT;
            case "write", "write_file" -> ToolKind.WRITE;
            case "shell", "bash", "run_command" -> ToolKind.COMMAND;
            default -> ToolKind.OTHER;
        };
    }

    /**
     * 按字符截断。
     *
     * @param value 原文
     * @param max   上限
     * @return 截断结果
     */
    private static String clip(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
