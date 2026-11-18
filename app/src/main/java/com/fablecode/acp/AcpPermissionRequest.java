package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Optional;

/**
 * Agent 发起的权限请求。
 *
 * @param sessionId 会话 ID
 * @param toolCall  工具调用信息（Agent 原文）
 * @param options   可选决策
 * @param raw       原始 params，便于日志与诊断
 */
public record AcpPermissionRequest(
        String sessionId,
        JsonNode toolCall,
        List<AcpPermissionOption> options,
        JsonNode raw) {

    /**
     * 归一化选项列表。
     */
    public AcpPermissionRequest {
        sessionId = sessionId == null ? "" : sessionId;
        options = options == null ? List.of() : List.copyOf(options);
    }

    /**
     * 按 kind 查找第一个匹配选项。
     *
     * @param kind 选项类型
     * @return 匹配选项
     */
    public Optional<AcpPermissionOption> firstOption(String kind) {
        return options.stream().filter(option -> kind.equals(option.kind())).findFirst();
    }

    /**
     * 工具调用 ID，用于日志定位。
     *
     * @return ID；缺失时为空串
     */
    public String toolCallId() {
        return toolCall == null ? "" : toolCall.path("toolCallId").asText("");
    }
}
