package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;

/**
 * ACP 工具调用更新解析：把协议的 {@code session/update} 节点压成展示用的
 * {@link AcpSessionService.ToolCallState}（描述、目标、输入 / 输出摘要、增删行统计）。
 *
 * <p>从 {@code AcpSessionService} 按「纯静态解析」接缝提取（2026-12-28）；
 * 全部为无状态纯函数，原包内测试钩子 {@code AcpSessionService.describeToolCall}
 * 保留为委托门面，行为不变。</p>
 */
final class AcpToolCallParser {

    /** 未知的增删行统计。 */
    private static final AcpSessionService.ToolCallState EMPTY_STATE = new AcpSessionService.ToolCallState(
            "", "", "", "", "", "", "", "", "", List.of(), 0, 0);

    /** 未知的增删行统计。 */
    private static final LineStats UNKNOWN_LINE_STATS = new LineStats(-1, -1);

    /** 工具类禁止实例化。 */
    private AcpToolCallParser() {
    }

    /**
     * 解析一次工具调用更新。
     *
     * <p>字段缺失保留空串；只有显式出现的字段才覆盖上一次的值，由 UI 侧合并。</p>
     *
     * @param update 协议更新内容
     * @return 快照
     */
    static AcpSessionService.ToolCallState describeToolCall(JsonNode update) {
        if (update == null || !update.isObject()) {
            return EMPTY_STATE;
        }
        String location = "";
        JsonNode locations = update.get("locations");
        if (locations != null && locations.isArray() && !locations.isEmpty()) {
            location = text(locations.get(0), "path");
        }
        JsonNode rawInput = update.get("rawInput");
        if (location.isBlank()) {
            location = inputTarget(rawInput);
        }
        LineStats stats = describeLineStats(update, rawInput);
        return new AcpSessionService.ToolCallState(
                text(update, "toolCallId"),
                text(update, "title"),
                inputDescription(rawInput),
                text(update, "name"),
                text(update, "kind"),
                text(update, "status"),
                location,
                summarizeInput(rawInput),
                summarizeOutput(update.get("rawOutput")),
                contentLines(update.get("content")),
                stats.additions(),
                stats.deletions());
    }

    /**
     * 增删行统计：优先内容块 diff，其次 rawOutput 的统一 diff，再从编辑输入估算，
     * 最后兼容 write 工具的整段内容。拿不到就返回未知，不显示伪造的 0/0。
     */
    private static LineStats describeLineStats(JsonNode update, JsonNode rawInput) {
        if (!mayCarryLineStats(update)) {
            return UNKNOWN_LINE_STATS;
        }
        LineStats stats = contentDiffStats(update.get("content"));
        if (stats.known()) {
            return stats;
        }
        JsonNode rawOutput = update.get("rawOutput");
        if (rawOutput != null && rawOutput.isObject()) {
            JsonNode metadata = rawOutput.get("metadata");
            if (metadata != null && metadata.isObject()) {
                String diff = text(metadata, "diff");
                if (!diff.isBlank()) {
                    stats = unifiedDiffStats(diff);
                    if (stats.known()) {
                        return stats;
                    }
                }
            }
        }
        stats = rawInputStats(rawInput);
        if (stats.known()) {
            return stats;
        }
        if (rawInput != null && rawInput.isObject()
                && isWriteTool(text(update, "kind"), text(update, "name"))) {
            JsonNode content = rawInput.get("content");
            if (content != null && content.isTextual()) {
                return lineDiffStats("", content.asText(""));
            }
        }
        return UNKNOWN_LINE_STATS;
    }

    /**
     * 该工具更新是否可能携带编辑增删行统计。
     *
     * <p>读文件、命令输出、搜索等工具的结果正文可能包含以 {@code +}/{@code -} 开头的行，
     * 不能按 diff 解析；只有编辑 / 写入类，或协议未给出类型线索（旧测试与部分 Agent）
     * 时才继续尝试。明确标成 {@code read}/{@code execute}/{@code search}/{@code fetch}
     * 等非编辑类型时直接返回未知。</p>
     *
     * @param update 协议更新
     * @return true 表示可以尝试统计增删行
     */
    private static boolean mayCarryLineStats(JsonNode update) {
        String kind = text(update, "kind").trim().toLowerCase(java.util.Locale.ROOT);
        if ("edit".equals(kind) || "write".equals(kind) || "create".equals(kind)
                || "replace".equals(kind)) {
            return true;
        }
        if (!kind.isBlank() && !"other".equals(kind)) {
            return false;
        }
        String name = text(update, "name").trim().toLowerCase(java.util.Locale.ROOT);
        if (name.isBlank()) {
            // 没有任何类型线索时保留旧行为，避免误伤只发 diff 内容的 Agent / 测试。
            return true;
        }
        int separator = Math.max(name.lastIndexOf('.'), Math.max(name.lastIndexOf('/'),
                name.lastIndexOf(':')));
        if (separator >= 0 && separator + 1 < name.length()) {
            name = name.substring(separator + 1);
        }
        return switch (name) {
            case "edit", "edit_file", "editfile", "write", "write_file", "writefile",
                 "create", "create_file", "replace", "strreplace", "apply_patch" -> true;
            default -> false;
        };
    }

    /**
     * 内容块中的增删行统计：兼容 {@code type=diff}（显式 additions/deletions、
     * ACP 标准的 oldText/newText）以及 {@code type=content} 文本里内嵌的
     * 统一 diff（有些 Agent 把完整 diff 当作普通文本内容返回）；同一次更新求和。
     */
    private static LineStats contentDiffStats(JsonNode content) {
        if (content == null || !content.isArray() || content.isEmpty()) {
            return UNKNOWN_LINE_STATS;
        }
        int additions = 0;
        int deletions = 0;
        boolean found = false;
        for (JsonNode item : content) {
            if (item == null) {
                continue;
            }
            if (!"diff".equals(text(item, "type"))) {
                String body = itemText(item);
                if (!body.isBlank()) {
                    LineStats stats = unifiedDiffStats(body);
                    if (stats.known()) {
                        additions += stats.additions();
                        deletions += stats.deletions();
                        found = true;
                    }
                }
                continue;
            }
            JsonNode add = item.get("additions");
            JsonNode del = item.get("deletions");
            if (add != null && del != null && add.isNumber() && del.isNumber()
                    && add.asInt(-1) >= 0 && del.asInt(-1) >= 0) {
                additions += add.asInt();
                deletions += del.asInt();
                found = true;
                continue;
            }
            if (item.has("oldText") || item.has("newText")) {
                LineStats stats = lineDiffStats(nullableText(item, "oldText"),
                        nullableText(item, "newText"));
                additions += stats.additions();
                deletions += stats.deletions();
                found = true;
            } else if (item.has("old_text") || item.has("new_text")) {
                LineStats stats = lineDiffStats(nullableText(item, "old_text"),
                        nullableText(item, "new_text"));
                additions += stats.additions();
                deletions += stats.deletions();
                found = true;
            }
        }
        return found ? new LineStats(additions, deletions) : UNKNOWN_LINE_STATS;
    }

    /** 内容块条目的文本正文：优先 content.text（标准 content 块），回退 text。 */
    private static String itemText(JsonNode item) {
        String direct = text(item, "text");
        if (!direct.isBlank()) {
            return direct;
        }
        JsonNode body = item.get("content");
        if (body == null || body.isNull()) {
            return "";
        }
        if (body.isTextual()) {
            return body.asText("");
        }
        if (body.isObject()) {
            String nested = text(body, "text");
            return nested.isBlank() ? text(body, "content") : nested;
        }
        return "";
    }

    /**
     * 编辑工具 rawInput 里的旧 / 新文本估算增删行数。
     */
    private static LineStats rawInputStats(JsonNode rawInput) {
        if (rawInput == null || !rawInput.isObject()) {
            return UNKNOWN_LINE_STATS;
        }
        for (String[] keys : List.of(
                new String[] {"oldString", "newString"},
                new String[] {"old_string", "new_string"},
                new String[] {"oldText", "newText"},
                new String[] {"old_text", "new_text"},
                new String[] {"old_str", "new_str"})) {
            if (rawInput.has(keys[0]) && rawInput.has(keys[1])) {
                return lineDiffStats(nullableText(rawInput, keys[0]),
                        nullableText(rawInput, keys[1]));
            }
        }
        return UNKNOWN_LINE_STATS;
    }

    /**
     * 是否为写文件工具（用于从 {@code rawInput.content} 推断新增行数）。
     */
    private static boolean isWriteTool(String kind, String name) {
        String tool = name == null ? "" : name.toLowerCase(java.util.Locale.ROOT);
        return "write".equals(kind) || "write".equals(tool) || "write_file".equals(tool)
                || "create_file".equals(tool);
    }

    /**
     * 统一 diff 的增删行数；跳过文件头与 hunk 头。无法识别为 diff 时返回未知。
     */
    private static LineStats unifiedDiffStats(String diff) {
        int additions = 0;
        int deletions = 0;
        boolean found = false;
        for (String line : diff.split("\\R", -1)) {
            if (line.startsWith("+++ ") || line.startsWith("--- ")
                    || line.startsWith("diff --git ") || line.startsWith("index ")
                    || line.startsWith("@@")) {
                continue;
            }
            if (line.startsWith("+")) {
                additions++;
                found = true;
            } else if (line.startsWith("-")) {
                deletions++;
                found = true;
            }
        }
        return found ? new LineStats(additions, deletions) : UNKNOWN_LINE_STATS;
    }

    /**
     * 旧 / 新文本的行级 diff 统计（公共前后缀裁剪 + LCS；超大片段退化为整段替换估算）。
     */
    private static LineStats lineDiffStats(String before, String after) {
        String oldText = before == null ? "" : before;
        String newText = after == null ? "" : after;
        if (oldText.equals(newText)) {
            return new LineStats(0, 0);
        }
        List<String> oldLines = linesOf(oldText);
        List<String> newLines = linesOf(newText);
        int oldStart = 0;
        int newStart = 0;
        while (oldStart < oldLines.size() && newStart < newLines.size()
                && oldLines.get(oldStart).equals(newLines.get(newStart))) {
            oldStart++;
            newStart++;
        }
        int oldEnd = oldLines.size();
        int newEnd = newLines.size();
        while (oldEnd > oldStart && newEnd > newStart
                && oldLines.get(oldEnd - 1).equals(newLines.get(newEnd - 1))) {
            oldEnd--;
            newEnd--;
        }
        int oldCount = oldEnd - oldStart;
        int newCount = newEnd - newStart;
        if (oldCount == 0) {
            return new LineStats(newCount, 0);
        }
        if (newCount == 0) {
            return new LineStats(0, oldCount);
        }
        if ((long) oldCount * newCount > 1_000_000L) {
            return new LineStats(newCount, oldCount);
        }
        int[][] dp = new int[oldCount + 1][newCount + 1];
        for (int i = oldCount - 1; i >= 0; i--) {
            for (int j = newCount - 1; j >= 0; j--) {
                if (oldLines.get(oldStart + i).equals(newLines.get(newStart + j))) {
                    dp[i][j] = dp[i + 1][j + 1] + 1;
                } else {
                    dp[i][j] = Math.max(dp[i + 1][j], dp[i][j + 1]);
                }
            }
        }
        int common = dp[0][0];
        return new LineStats(newCount - common, oldCount - common);
    }

    /** 按行拆分；忽略结尾换行产生的空尾行，兼容 CRLF。 */
    private static List<String> linesOf(String text) {
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        if (normalized.isEmpty()) {
            return List.of();
        }
        String[] parts = normalized.split("\n", -1);
        int length = parts.length;
        if (length > 0 && parts[length - 1].isEmpty()) {
            length--;
        }
        List<String> lines = new ArrayList<>(length);
        for (int index = 0; index < length; index++) {
            lines.add(parts[index]);
        }
        return lines;
    }

    /** 读取可为 null 的文本字段；非文本返回空串。 */
    private static String nullableText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value == null || value.isNull() || !value.isTextual() ? "" : value.asText("");
    }

    /**
     * 从原始输入里取任务描述（Agent 说明「正在做什么」），不取命令本身。
     *
     * @param rawInput 原始输入
     * @return 描述；没有时为空串
     */
    private static String inputDescription(JsonNode rawInput) {
        if (rawInput == null || !rawInput.isObject()) {
            return "";
        }
        for (String key : List.of("description", "intent", "summary")) {
            String value = text(rawInput, key).trim();
            if (!value.isBlank()) {
                return clip(value, 300);
            }
        }
        return "";
    }

    /**
     * 从原始输入里提取可展示的目标（路径 / 命令 / 查询）。
     *
     * @param rawInput 原始输入
     * @return 目标；没有合适字段时为空串
     */
    private static String inputTarget(JsonNode rawInput) {
        if (rawInput == null || rawInput.isNull()) {
            return "";
        }
        if (rawInput.isTextual()) {
            return clip(rawInput.asText(""), 300);
        }
        if (!rawInput.isObject()) {
            return "";
        }
        for (String key : List.of("command", "cmd", "path", "filePath", "file_path",
                "pattern", "query", "url", "description", "prompt")) {
            String value = text(rawInput, key);
            if (!value.isBlank()) {
                return clip(value, 300);
            }
        }
        return "";
    }

    /**
     * 原始输入摘要：常见字段优先，否则压缩 JSON。
     *
     * @param rawInput 原始输入
     * @return 摘要；没有输入时为空串
     */
    private static String summarizeInput(JsonNode rawInput) {
        if (rawInput == null || rawInput.isNull()) {
            return "";
        }
        if (rawInput.isTextual()) {
            return clip(rawInput.asText(""), 400);
        }
        for (String key : List.of("command", "cmd", "path", "filePath", "file_path",
                "pattern", "query", "url", "description", "prompt")) {
            String value = text(rawInput, key);
            if (!value.isBlank()) {
                return clip(value, 400);
            }
        }
        return isEmptyContainer(rawInput) ? "" : clip(rawInput.toString(), 400);
    }

    /**
     * 原始输出摘要：OpenCode 把结果放在 {@code metadata}，优先取 diff / output / exit。
     *
     * @param rawOutput 原始输出
     * @return 摘要；没有输出时为空串
     */
    private static String summarizeOutput(JsonNode rawOutput) {
        if (rawOutput == null || rawOutput.isNull()) {
            return "";
        }
        if (rawOutput.isTextual()) {
            return clip(rawOutput.asText(""), 2_000);
        }
        if (!rawOutput.isObject()) {
            return isEmptyContainer(rawOutput) ? "" : clip(rawOutput.toString(), 800);
        }
        JsonNode metadata = rawOutput.get("metadata");
        if (metadata != null && metadata.isObject()) {
            String diff = text(metadata, "diff");
            if (!diff.isBlank()) {
                return summarizeDiff(diff);
            }
            String output = text(metadata, "output");
            if (!output.isBlank()) {
                return clip(output, 2_000);
            }
            for (String key : List.of("stdout", "stderr", "text")) {
                String value = text(metadata, key);
                if (!value.isBlank()) {
                    return clip(value, 2_000);
                }
            }
        }
        for (String key : List.of("output", "stdout", "stderr", "text", "content", "result")) {
            String value = text(rawOutput, key);
            if (!value.isBlank()) {
                return clip(value, 2_000);
            }
        }
        if (rawOutput.hasNonNull("error")) {
            return clip(rawOutput.path("error").asText(""), 800);
        }
        return isEmptyContainer(rawOutput) ? "" : clip(rawOutput.toString(), 800);
    }

    /**
     * 空对象 / 空数组没有可展示内容；序列化成 {@code {}} / {@code []} 只会污染参数与详情。
     *
     * @param node JSON 节点
     * @return true 表示是空容器
     */
    private static boolean isEmptyContainer(JsonNode node) {
        return node != null && node.isContainerNode() && node.size() == 0;
    }

    /**
     * 统一 diff 压成 {@code path (+N/-M)}，避免把整段补丁倒进详情。
     *
     * @param diff 统一 diff
     * @return 摘要
     */
    private static String summarizeDiff(String diff) {
        String path = "";
        int additions = 0;
        int deletions = 0;
        for (String line : diff.split("\n", -1)) {
            if (line.startsWith("+++ ") || line.startsWith("--- ")) {
                if (path.isBlank()) {
                    path = stripDiffPrefix(line.substring(4).trim());
                }
                continue;
            }
            if (line.startsWith("+")) {
                additions++;
            } else if (line.startsWith("-")) {
                deletions++;
            }
        }
        if (path.isBlank()) {
            return clip(diff.replace('\n', ' '), 500);
        }
        return path + " (+" + additions + "/-" + deletions + ")";
    }

    /**
     * 去掉 diff 路径前缀 {@code a/}、{@code b/} 与时间戳。
     *
     * @param value 原始路径行
     * @return 路径
     */
    private static String stripDiffPrefix(String value) {
        String path = value.split("\t", 2)[0].trim();
        if (path.startsWith("a/") || path.startsWith("b/")) {
            path = path.substring(2);
        }
        return path;
    }

    /**
     * 内容块摘要：文本 / diff / 终端各自压成一行。
     *
     * @param content 内容数组
     * @return 摘要行；没有内容时为空列表
     */
    private static List<String> contentLines(JsonNode content) {
        if (content == null || !content.isArray() || content.isEmpty()) {
            return List.of();
        }
        List<String> lines = new ArrayList<>();
        for (JsonNode item : content) {
            if (lines.size() >= 6) {
                break;
            }
            String type = text(item, "type");
            String line = switch (type) {
                case "content" -> {
                    String value = text(item.path("content"), "text");
                    yield value.isBlank() ? text(item, "text") : value;
                }
                case "diff" -> {
                    String path = text(item, "path");
                    JsonNode additions = item.get("additions");
                    JsonNode deletions = item.get("deletions");
                    // ACP 的 diff 只保证 path；有统计字段时才展示 +N/-M
                    yield path.isBlank() || additions == null || deletions == null
                            ? path
                            : path + " (+" + additions.asInt(0) + "/-" + deletions.asInt(0) + ")";
                }
                case "terminal" -> {
                    String id = text(item, "terminalId");
                    yield id.isBlank() ? "" : "terminal: " + id;
                }
                default -> text(item, "text");
            };
            if (!line.isBlank()) {
                lines.add(clip(line, 300));
            }
        }
        return lines;
    }

    /** 读取文本字段；非文本返回空串。 */
    private static String text(JsonNode node, String key) {
        JsonNode value = node == null ? null : node.get(key);
        return value == null || !value.isTextual() ? "" : value.asText("");
    }

    /** 截断过长文本（按 Java 字符计），保留前缀。 */
    private static String clip(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    /** 一次工具更新的增删行统计；-1 表示未知。 */
    private record LineStats(int additions, int deletions) {
        boolean known() {
            return additions >= 0 && deletions >= 0;
        }
    }
}
