package com.fablecode.agent;

import java.util.List;
import java.util.Optional;

/**
 * {@code acp/acp.json} 的内存模型。
 *
 * @param version      配置格式版本，首期固定为 1
 * @param defaultAgent 默认 Agent id；缺失时取第一个启用的条目
 * @param agents       Agent 启动定义列表
 */
public record AcpConfig(int version, String defaultAgent, List<AgentProfile> agents) {

    /**
     * 归一化列表，避免下游出现 null。
     */
    public AcpConfig {
        agents = agents == null ? List.of() : List.copyOf(agents);
    }

    /**
     * 按 id 查找 Agent。
     *
     * @param id Agent 标识
     * @return 匹配的 Agent；不存在时为空
     */
    public Optional<AgentProfile> findAgent(String id) {
        if (id == null || id.isBlank()) {
            return Optional.empty();
        }
        return agents.stream().filter(agent -> id.equals(agent.id())).findFirst();
    }

    /**
     * 选择启动用的 Agent：优先 {@code defaultAgent}，否则取第一个启用的条目。
     *
     * @return 选中的 Agent；没有可用条目时为空
     */
    public Optional<AgentProfile> selectAgent() {
        return findAgent(defaultAgent)
                .filter(AgentProfile::isEnabled)
                .or(() -> agents.stream().filter(AgentProfile::isEnabled).findFirst());
    }
}
