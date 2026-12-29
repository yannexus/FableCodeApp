package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code session/update} 的无状态映射：把通知内容解析成 UI 无关事件或事件字段。
 *
 * <p>涉及当前会话过滤、状态锁、模型 / 模式状态更新与事件发出的流程仍留在
 * {@code AcpSessionService}，本类只做纯数据转换。</p>
 */
final class AcpSessionUpdateMapper {

    /** 工具类禁止实例化。 */
    private AcpSessionUpdateMapper() {
    }

    /**
     * 把内容增量通知映射成文本事件。
     *
     * @param update 原始会话更新
     * @return 事件；非内容增量或正文为空时为 {@code null}
     */
    static AcpSessionService.Event mapContentUpdate(AcpSessionUpdate update) {
        String kind = update.kind();
        if (!"agent_message_chunk".equals(kind) && !"agent_thought_chunk".equals(kind)
                && !"user_message_chunk".equals(kind)) {
            return null;
        }
        String text = update.update().path("content").path("text").asText("");
        if (text.isEmpty()) {
            return null;
        }
        return switch (kind) {
            case "agent_message_chunk" -> new AcpSessionService.Event.TextChunk(text);
            case "agent_thought_chunk" -> new AcpSessionService.Event.ThoughtChunk(text);
            case "user_message_chunk" -> new AcpSessionService.Event.UserMessageChunk(text);
            default -> null;
        };
    }

    /**
     * 把 {@code usage_update} 映射成上下文用量事件；窗口未知时返回 {@code null}。
     *
     * @param update 更新内容 JSON
     * @return 用量事件或 null
     */
    static AcpSessionService.Event.Usage mapUsageUpdate(JsonNode update) {
        int size = update.path("size").asInt(0);
        if (size <= 0) {
            return null;
        }
        return new AcpSessionService.Event.Usage(update.path("used").asInt(0), size);
    }

    /**
     * 解析 {@code available_commands_update} 的命令列表。
     *
     * @param update 更新内容 JSON
     * @return 命令列表；{@code availableCommands} 缺失或非数组时返回 {@code null}
     */
    static List<AcpSessionService.SessionCommand> parseCommands(JsonNode update) {
        JsonNode list = update.get("availableCommands");
        if (list == null || !list.isArray()) {
            return null;
        }
        List<AcpSessionService.SessionCommand> commands = new ArrayList<>();
        for (JsonNode item : list) {
            if (item == null || !item.isObject()) continue;
            String name = item.path("name").asText("").trim();
            if (name.isEmpty()) continue;
            String hint = "";
            JsonNode input = item.get("input");
            if (input != null && input.isObject()) {
                hint = input.path("hint").asText("");
            }
            commands.add(new AcpSessionService.SessionCommand(
                    name, item.path("description").asText(""), hint));
        }
        return commands;
    }

    /**
     * {@code session/update} 中的对话内容类增量（会话加载时会整段重放）。
     *
     * @param kind 更新类型
     * @return true 表示属于回放内容
     */
    static boolean isReplayContent(String kind) {
        return "agent_message_chunk".equals(kind) || "agent_thought_chunk".equals(kind)
                || "user_message_chunk".equals(kind)
                || "tool_call".equals(kind) || "tool_call_update".equals(kind);
    }
}
