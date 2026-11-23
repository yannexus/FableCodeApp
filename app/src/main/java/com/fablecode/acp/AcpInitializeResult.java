package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * {@code initialize} 结果。
 *
 * @param protocolVersion    协商后的协议版本
 * @param agentCapabilities  Agent 能力原始 JSON
 * @param agentInfo          Agent 实现信息
 * @param authMethods        认证方式原始 JSON
 * @param raw                完整响应结果
 */
public record AcpInitializeResult(
        int protocolVersion,
        JsonNode agentCapabilities,
        AcpAgentInfo agentInfo,
        JsonNode authMethods,
        JsonNode raw) {

    /**
     * Agent 是否声明支持 {@code session/load}。
     *
     * @return true 表示可恢复历史会话
     */
    public boolean supportsLoadSession() {
        return agentCapabilities != null
                && agentCapabilities.path("loadSession").asBoolean(false);
    }

    /**
     * Agent 是否在 {@code session/prompt} 中接受 {@code image} 内容块。
     *
     * <p>ACP v1 默认 {@code false}，未声明时不能发送图片。</p>
     *
     * @return 支持图片为 {@code true}
     */
    public boolean supportsImagePrompt() {
        return agentCapabilities != null
                && agentCapabilities.path("promptCapabilities").path("image").asBoolean(false);
    }
}
