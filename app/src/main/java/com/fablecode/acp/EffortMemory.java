package com.fablecode.acp;

/**
 * 思考强度的跨会话记忆：按 Agent + 模型保存用户上次确认的档位。
 *
 * <p>
 * 新建会话与恢复历史会话时都会补写记忆值：先确认 Agent 仍声明该档位、且当前值与记忆值
 * 不同才发一次 RPC。部分 Agent（如 CodeBuddy）在 {@code session/load} 会把档位重置为
 * 默认值，只信任 Agent 返回值会让恢复后的思考强度丢失。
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