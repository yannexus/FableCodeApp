package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;

/**
 * 权限请求的纯解析与自动决策辅助：权限档位判断、协议选项挑选与审批块展示字段提取。
 *
 * <p>全部为无状态纯函数；原包内测试钩子 {@code AcpSessionService.describePermission}
 * 保留为委托门面，阻塞等待用户的流程仍留在 {@code AcpSessionService}。</p>
 */
final class AcpPermissionSupport {

    /** 工具类禁止实例化。 */
    private AcpPermissionSupport() {
    }

    /**
     * 按当前策略尝试自动决策。
     *
     * @param policy  审批策略
     * @param request 协议权限请求
     * @return 决策；{@code null} 表示仍需展示给用户
     */
    static AcpPermissionDecision autoDecision(AcpSessionService.PermissionPolicy policy,
                                              AcpPermissionRequest request) {
        if (policy == AcpSessionService.PermissionPolicy.ASK) {
            return null;
        }
        String kind = toolKind(request.toolCall());
        boolean write = switch (kind) {
            case "edit", "delete", "move", "write", "create", "patch" -> true;
            default -> false;
        };
        boolean execute = switch (kind) {
            case "execute", "shell", "bash", "run", "command" -> true;
            default -> false;
        };
        return switch (policy) {
            case ASK -> null;
            case ALL -> pickOption(request, "allow_always", "allow_once");
            case EDITS -> write ? pickOption(request, "allow_always", "allow_once") : null;
            case PLAN -> write || execute ? pickOption(request, "reject_always", "reject_once") : null;
        };
    }

    /** 读取协议 toolCall 的 kind；缺失时返回空串，不按标题猜测安全性。 */
    private static String toolKind(JsonNode toolCall) {
        return toolCall == null || !toolCall.isObject()
                ? "" : toolCall.path("kind").asText("").toLowerCase(java.util.Locale.ROOT);
    }

    /** 按协议 kind 顺序挑第一个存在的选项；没有匹配项时不自动决策。 */
    private static AcpPermissionDecision pickOption(AcpPermissionRequest request, String... kinds) {
        for (String kind : kinds) {
            var option = request.firstOption(kind);
            if (option.isPresent()) {
                return AcpPermissionDecision.select(option.get().optionId());
            }
        }
        return null;
    }

    /**
     * 把协议权限选项转换成 UI 无关事件使用的不可变列表。
     *
     * @param source 协议选项
     * @return 事件选项列表
     */
    static List<AcpSessionService.PermissionOption> options(List<AcpPermissionOption> source) {
        List<AcpSessionService.PermissionOption> options = new ArrayList<>();
        for (AcpPermissionOption option : source) {
            options.add(new AcpSessionService.PermissionOption(
                    option.optionId(), option.name(), option.kind()));
        }
        return List.copyOf(options);
    }

    /**
     * 把协议 {@code toolCall} 映射成审批块要展示的三段文本。
     *
     * <p>
     * 只读取结构化字段（title / kind / locations / rawInput 的常见键），不把整棵 JSON
     * 倒进界面；请求原文截断到 2000 字符，避免超长脚本撑破会话。
     * </p>
     *
     * @param toolCall 协议工具调用
     * @return 展示字段
     */
    static AcpSessionService.PermissionDetails describePermission(JsonNode toolCall) {
        if (toolCall == null || !toolCall.isObject()) {
            return new AcpSessionService.PermissionDetails("", "", "");
        }
        String toolName = text(toolCall, "toolName");
        if (toolName.isBlank()) {
            toolName = text(toolCall, "title");
        }
        if (toolName.isBlank()) {
            toolName = text(toolCall, "kind");
        }

        String target = "";
        JsonNode locations = toolCall.get("locations");
        if (locations != null && locations.isArray()) {
            for (JsonNode location : locations) {
                target = text(location, "path");
                if (!target.isBlank()) {
                    break;
                }
            }
        }

        JsonNode rawInput = toolCall.get("rawInput");
        if (target.isBlank() && rawInput != null && rawInput.isObject()) {
            for (String key : List.of("path", "filePath", "file", "cwd")) {
                target = text(rawInput, key);
                if (!target.isBlank()) {
                    break;
                }
            }
        }

        String requestText = "";
        if (rawInput != null && rawInput.isTextual()) {
            requestText = rawInput.asText("");
        } else if (rawInput != null && rawInput.isObject()) {
            for (String key : List.of("command", "cmd", "script", "query")) {
                requestText = text(rawInput, key);
                if (!requestText.isBlank()) {
                    break;
                }
            }
        }
        if (requestText.isBlank()) {
            JsonNode content = toolCall.get("content");
            if (content != null && content.isArray()) {
                for (JsonNode block : content) {
                    String text = block.path("content").path("text").asText("");
                    if (text.isBlank()) {
                        text = block.path("text").asText("");
                    }
                    if (!text.isBlank()) {
                        requestText = text;
                        break;
                    }
                }
            }
        }
        return new AcpSessionService.PermissionDetails(toolName.trim(), clip(target.trim(), 500),
                clip(requestText.trim(), 2000));
    }

    /**
     * 读取文本字段；缺失或非文本时返回空串。
     *
     * @param node 对象
     * @param key  字段名
     * @return 文本
     */
    private static String text(JsonNode node, String key) {
        JsonNode value = node == null ? null : node.get(key);
        return value == null || !value.isTextual() ? "" : value.asText("");
    }

    /**
     * 截断过长文本（按 Java 字符计），保留前缀。
     *
     * @param value 原文
     * @param max   最大长度
     * @return 截断结果
     */
    private static String clip(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
