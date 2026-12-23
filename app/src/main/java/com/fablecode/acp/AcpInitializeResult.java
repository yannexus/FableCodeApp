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
     * 解析后的认证方式列表（{@code authMethods} 为空或格式不符时为空列表）。
     *
     * @return 认证方式
     */
    public java.util.List<AcpAuthMethod> parsedAuthMethods() {
        return AcpAuthMethod.parseList(authMethods);
    }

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
     * <p>ACP 把 {@code resource_link} 算 baseline，正常实现都能收。doubao 2.40.x 的 ACP 适配层
     * 另加两道本地限制：{@code file:} URI 必须落在会话工作区内，内容要由客户端
     * {@code fs/read_text_file} 代读。第二项本客户端已实现（{@link AcpFileReader}：只读、限会话
     * 工作目录、限 4 MB、拒绝二进制），所以文件引用整体可用；第一项由
     * {@link #requiresCwdOnlyFileReferences()} 交给界面在添加附件时拦截。</p>
     *
     * @return true 表示可以把文件作为 {@code resource_link} 发送
     */
    public boolean supportsFileReferences() {
        return true;
    }

    /**
     * 当前 Agent 是否要求文件引用落在会话工作目录内（doubao）。
     *
     * <p>为 true 时，界面在添加附件阶段拒绝工作区外的文件，避免整轮请求被一条越界引用拖垮。</p>
     *
     * @return 只接受工作目录内文件时为 {@code true}
     */
    public boolean requiresCwdOnlyFileReferences() {
        String name = agentInfo == null ? "" : agentInfo.name();
        return "doubao".equalsIgnoreCase(name);
    }
}
