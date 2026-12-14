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

    /**
     * Agent 是否吃 {@code resource_link} 文件引用。
     *
     * <p>ACP 把 {@code resource_link} 算 baseline，所以正常实现都能收；但 doubao 2.40.x 的
     * ACP 适配层加了两道本地限制：{@code file:} URI 必须落在会话工作区内（否则
     * {@code -32602 File resource must be inside the session working directory.}），并且内容要
     * 由客户端 {@code fs/read_text_file} 代读（本客户端未实现，于是
     * {@code File references on this host require client fs/read_text_file support.}）。
     * 两条叠加的结果是「任何文件都发不出去」，与其让用户发完吃错，不如在添加附件时就说明。</p>
     *
     * <p>这是 UI 层的可解释性降级，不是协议能力探测：真要有客户端代读能力（见 §2.65 未做的 B 方案），
     * 这里要改成读 {@code fs.readTextFile} 是否声明。</p>
     *
     * @return true 表示可以把文件作为 {@code resource_link} 发送
     */
    public boolean supportsFileReferences() {
        return !requiresLocalFileLimits();
    }

    /** 已知对本机文件有额外限制的 Agent 实现。 */
    private boolean requiresLocalFileLimits() {
        String name = agentInfo == null ? "" : agentInfo.name();
        return "doubao".equalsIgnoreCase(name);
    }
}
