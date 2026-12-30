package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;

/**
 * 提问报文的纯解析辅助：表单字段解析、CodeBuddy {@code AskUserQuestion} 形状识别与 JSON 解包。
 *
 * <p>原包内测试钩子 {@code AcpSessionService.parseQuestionFields} 保留为委托门面；
 * 提问登记、事件发出与阻塞等待仍留在 {@code AcpSessionService}。</p>
 */
final class AcpQuestionSupport {

    /** 工具类禁止实例化。 */
    private AcpQuestionSupport() {
    }

    /**
     * 把提问表单 schema 解析成 UI 字段列表。
     *
     * <p>OpenCode 会在自定义答案字段上追加 {@code <key>_custom} 形态的属性；这里整体跳过该类派生字段，
     * 由所属字段承载「自定义答案」。</p>
     *
     * @param schema 表单 schema（JSON Schema 对象形态）
     * @return 字段列表；schema 缺失时返回空列表
     */
    static List<AcpSessionService.QuestionField> parseQuestionFields(JsonNode schema) {
        return QuestionCodec.OPENCODE.parseFields(schema);
    }

    /**
     * 识别 CodeBuddy {@code AskUserQuestion}：它借 {@code session/request_permission} 提问，
     * 但答案必须走 {@code resolveInterruption}，所以按提问链路走 UI 的 {@code QuestionView}。
     *
     * <p>返回 {@code null} 表示不是该工具，调用方继续常规权限流程。</p>
     *
     * @param request 权限请求
     * @return 匹配结果；非 AskUserQuestion 时为 {@code null}
     */
    static CodeBuddyQuestionMatch matchCodeBuddyQuestion(AcpPermissionRequest request) {
        JsonNode toolCall = request.toolCall();
        JsonNode raw = request.raw();
        // 报文形状在不同 CodeBuddy 版本里可能不同：工具名可能在 toolCall._meta、toolCall.toolName
        // 或请求顶层；questions 可能在 rawInput / input / params（还可能是 JSON 字符串）。
        // 这里逐层探测，任一处命中即识别为提问；正常权限请求不含 questions 数组，不会误伤。
        String toolName = firstText(
                toolCall == null ? null : toolCall.path("_meta").path("codebuddy.ai/toolName"),
                toolCall == null ? null : toolCall.path("toolName"),
                toolCall == null ? null : toolCall.path("name"),
                // CodeBuddy Code Mode：外层是 DeferExecuteTool，真工具名在 rawInput.toolName。
                toolCall == null ? null : toolCall.path("rawInput").path("toolName"),
                raw == null ? null : raw.path("toolName"),
                raw == null ? null : raw.path("_meta").path("codebuddy.ai/toolName"));
        JsonNode rawInput = firstQuestionPayload(
                toolCall == null ? null : toolCall.path("rawInput"),
                toolCall == null ? null : toolCall.path("input"),
                toolCall == null ? null : toolCall.path("params"),
                raw == null ? null : raw.path("rawInput"),
                raw == null ? null : raw.path("input"),
                raw == null ? null : raw.path("params"),
                raw);
        boolean named = toolName.toLowerCase(java.util.Locale.ROOT).contains("askuserquestion");
        boolean shaped = rawInput != null && rawInput.path("questions").size() > 0;
        if ((!named && !shaped) || rawInput == null) {
            return null;
        }
        String toolCallId = request.toolCallId();
        if (toolCallId.isBlank() && toolCall != null) {
            toolCallId = toolCall.path("id").asText("");
        }
        if (toolCallId.isBlank() && raw != null) {
            toolCallId = raw.path("toolCallId").asText("");
        }
        return new CodeBuddyQuestionMatch(rawInput, toolCallId);
    }

    /**
     * 匹配到的 CodeBuddy 提问载荷。
     *
     * @param rawInput   含 questions 的载荷
     * @param toolCallId 工具调用 ID
     */
    record CodeBuddyQuestionMatch(JsonNode rawInput, String toolCallId) {
    }

    /** 返回第一个非空文本节点。 */
    private static String firstText(JsonNode... nodes) {
        for (JsonNode node : nodes) {
            if (node != null && node.isTextual() && !node.asText("").isBlank()) {
                return node.asText("");
            }
        }
        return "";
    }

    /** 把文本节点当 JSON 再解析一次；已是对象则原样返回。 */
    private static JsonNode asObject(JsonNode node) {
        if (node == null) {
            return null;
        }
        if (node.isObject()) {
            return node;
        }
        if (node.isTextual()) {
            try {
                return new ObjectMapper().readTree(node.asText(""));
            } catch (Exception ignored) {
                return null;
            }
        }
        return null;
    }

    /** 返回第一个含 questions 数组的 payload（支持 JSON 字符串 / Code Mode 的 params 包装）。 */
    private static JsonNode firstQuestionPayload(JsonNode... nodes) {
        for (JsonNode node : nodes) {
            JsonNode payload = unwrapQuestions(node);
            if (payload != null) {
                return payload;
            }
        }
        return null;
    }

    /** 解开一层 params / input 包装，直到找到 questions 数组。 */
    private static JsonNode unwrapQuestions(JsonNode node) {
        JsonNode object = asObject(node);
        if (object == null) {
            return null;
        }
        if (object.path("questions").isArray()) {
            return object;
        }
        JsonNode params = asObject(object.path("params"));
        if (params != null && params.path("questions").isArray()) {
            return params;
        }
        JsonNode input = asObject(object.path("input"));
        if (input != null && input.path("questions").isArray()) {
            return input;
        }
        return null;
    }
}
