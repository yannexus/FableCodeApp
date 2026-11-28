package com.fablecode.acp;

/**
 * 权限模式（Agent 的 {@code category=mode} 配置项）的跨会话记忆。
 *
 * <p>部分 Agent（如 CodeBuddy）在 {@code session/load} 时会把模式重置回默认值，
 * 只在新建会话里生效的「Agent 返回值为准」策略会导致恢复后权限模式丢失。这里按 Agent
 * 记住用户上次成功切换的模式，恢复时在 Agent 声明该模式的前提下补写。</p>
 */
public interface ModeMemory {

    /**
     * 读取某个 Agent 上次确认的权限模式。
     *
     * @param agentId Agent 配置 id
     * @return 模式 id；没有记忆时为空串
     */
    String find(String agentId);

    /**
     * 记录用户确认的权限模式。
     *
     * @param agentId Agent 配置 id
     * @param value   模式 id
     */
    void remember(String agentId, String value);

    /** 不持久化的空实现（测试与无偏好场景）。 */
    ModeMemory NONE = new ModeMemory() {
        @Override
        public String find(String agentId) {
            return "";
        }

        @Override
        public void remember(String agentId, String value) {
        }
    };
}
