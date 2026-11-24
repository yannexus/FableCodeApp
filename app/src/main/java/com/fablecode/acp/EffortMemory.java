package com.fablecode.acp;

/**
 * 思考强度的跨会话记忆：按 Agent + 模型保存用户上次确认的档位。
 *
 * <p>
 * 记忆只在 {@code session/new} 后自动补写；{@code session/load} 始终以 Agent 返回的
 * {@code currentValue} 为准，不用本地偏好覆盖历史会话。
 * </p>
 */
public interface EffortMemory {

    /**
     * 读取上次确认的档位。
     *
     * @param agentId Agent 配置 id
     * @param model   模型 id
     * @return 档位值；没有记忆时为空串
     */
    String find(String agentId, String model);

    /**
     * 记录用户确认的档位。
     *
     * @param agentId Agent 配置 id
     * @param model   模型 id
     * @param value   档位值
     */
    void remember(String agentId, String model, String value);

    /** 不持久化的空实现（测试与无偏好场景）。 */
    EffortMemory NONE = new EffortMemory() {
        @Override
        public String find(String agentId, String model) {
            return "";
        }

        @Override
        public void remember(String agentId, String model, String value) {
        }
    };
}