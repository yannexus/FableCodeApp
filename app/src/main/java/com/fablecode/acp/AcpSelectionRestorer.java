package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.session.SessionSelection;

/**
 * 历史会话 / 新会话 / 模型切换后的配置补写：按会话记录或跨会话记忆恢复模型、思考强度与权限模式。
 *
 * <p>本类只执行配置 RPC 与记忆读写，不持有也不修改 {@code AcpSessionService} 的状态锁字段；
 * 调用方传入当前 Agent id 并负责把返回的 configOptions 应用到共享状态。</p>
 */
final class AcpSelectionRestorer {

    /** 思考强度跨会话记忆。 */
    private final EffortMemory effortMemory;

    /** 权限模式跨会话记忆。 */
    private final ModeMemory modeMemory;

    /**
     * @param effortMemory 思考强度记忆
     * @param modeMemory   权限模式记忆
     */
    AcpSelectionRestorer(EffortMemory effortMemory, ModeMemory modeMemory) {
        this.effortMemory = effortMemory;
        this.modeMemory = modeMemory;
    }

    /**
     * 恢复历史会话时的配置补写：会话记录优先，缺失类别退回跨会话记忆。
     *
     * @param target    协议客户端
     * @param sessionId 会话 id
     * @param options   当前 configOptions
     * @param local     会话记住的选择
     * @param agentId   当前 Agent 配置 id
     * @return 更新后的 configOptions
     */
    JsonNode applyRestoredSelection(AcpClient target, String sessionId, JsonNode options,
                                    SessionSelection local, String agentId) {
        JsonNode current = applySessionSelection(target, sessionId, options, local);
        // 会话没记录该类别时才用跨会话记忆（老数据兼容：升级前保存的会话没有选择文件）。
        if (local.mode().isBlank()) {
            current = applyRememberedMode(target, sessionId, current, agentId);
        }
        if (local.effort().isBlank()) {
            current = applyRememberedEffort(target, sessionId, current, agentId);
        }
        return current;
    }

    /**
     * 按「这个会话自己的选择」补写模型 / 思考强度 / 权限模式。
     *
     * <p>
     * 顺序固定为 模型 → 思考强度 → 权限模式：模型切换会重建思考强度选项，先定模型再补档位
     * 才不会把档位写进一张即将失效的选项表。每个类别都要求 Agent 仍声明该值，否则跳过
     * （旧值可能已被 Agent 下线）。
     * </p>
     *
     * @param target   协议客户端
     * @param sessionId 会话 id
     * @param options  当前 configOptions
     * @param local    该会话记住的选择
     * @return 更新后的 configOptions
     */
    private JsonNode applySessionSelection(AcpClient target, String sessionId, JsonNode options,
                                           SessionSelection local) {
        if (target == null || sessionId == null || local == null || local.isBlank()) {
            return options;
        }
        JsonNode current = options;
        // 1) 模型：只接受 Agent 当前声明列表中的值。
        if (!local.model().isBlank()) {
            AcpSessionService.ModelOptions models = AcpModelOptionsParser.parse(current);
            if (models.models().contains(local.model()) && !local.model().equals(models.current())) {
                JsonNode updated = writeOption(target, sessionId, AcpModelOptionsParser.configId(current),
                        local.model(), "session_model_restored");
                if (updated != null) {
                    current = updated;
                }
            }
        }
        // 2) 思考强度：档位列表可能刚被模型切换重建，重新解析。
        if (!local.effort().isBlank()) {
            AcpThoughtLevelState effort = AcpThoughtLevelState.parse(current);
            if (!effort.configId().isEmpty()
                    && effort.levels().stream().anyMatch(level -> level.value().equals(local.effort()))
                    && !local.effort().equals(effort.current())) {
                JsonNode updated = writeOption(target, sessionId, effort.configId(),
                        local.effort(), "session_effort_restored");
                if (updated != null) {
                    current = updated;
                }
            }
        }
        // 3) 权限模式：与思考强度互不影响，最后补。
        if (!local.mode().isBlank()) {
            AcpModeState mode = AcpModeState.parse(current, null);
            if (!mode.configId().isEmpty()
                    && mode.modes().stream().anyMatch(item -> item.id().equals(local.mode()))
                    && !local.mode().equals(mode.current())) {
                JsonNode updated = writeOption(target, sessionId, mode.configId(),
                        local.mode(), "session_mode_restored");
                if (updated != null) {
                    current = updated;
                }
            }
        }
        return current;
    }

    /**
     * 写一个配置项并返回新的 configOptions；失败只记 WARN 并返回 {@code null}。
     *
     * @param target    协议客户端
     * @param sessionId 会话 id
     * @param configId  配置项 id
     * @param value     目标值
     * @param logKey    成功日志 key
     * @return 新的 configOptions；未写成功时为 {@code null}
     */
    private JsonNode writeOption(AcpClient target, String sessionId, String configId,
                                 String value, String logKey) {
        if (configId == null || configId.isBlank()) {
            return null;
        }
        try {
            JsonNode updated = target.setConfigOption(sessionId, configId, value);
            if (updated != null && updated.isArray()) {
                AppLog.info(LogChannel.ACP, logKey + " value={0}", value);
                return updated;
            }
        } catch (RuntimeException e) {
            AppLog.warn(LogChannel.ACP, logKey + "_failed type={0}", e.getClass().getSimpleName());
        }
        return null;
    }

    /**
     * 恢复会话后补写记忆的权限模式。
     *
     * <p>只在 Agent 仍声明该模式且与当前值不同时发一次 RPC；失败只记 WARN，
     * 不影响历史会话本身。</p>
     *
     * @param target          协议客户端
     * @param targetSessionId 会话 id
     * @param options         当前 configOptions
     * @param agentId         当前 Agent 配置 id
     * @return 更新后的 configOptions；未写回或失败时返回入参
     */
    private JsonNode applyRememberedMode(AcpClient target, String targetSessionId, JsonNode options,
                                         String agentId) {
        if (target == null || targetSessionId == null || options == null || !options.isArray()) return options;
        AcpModeState mode = AcpModeState.parse(options, null);
        if (mode.configId().isEmpty() || mode.modes().isEmpty()) return options;
        String remembered = modeMemory.find(agentId);
        if (remembered.isBlank() || remembered.equals(mode.current())
                || mode.modes().stream().noneMatch(item -> item.id().equals(remembered))) {
            return options;
        }
        try {
            JsonNode updated = target.setConfigOption(targetSessionId, mode.configId(), remembered);
            if (updated != null && updated.isArray()) {
                AppLog.info(LogChannel.ACP, "session_mode_restored value={0}", remembered);
                return updated;
            }
        } catch (RuntimeException e) {
            AppLog.warn(LogChannel.ACP, "session_mode_restore_failed type={0}",
                    e.getClass().getSimpleName());
        }
        return options;
    }

    /**
     * 新会话 / 模型切换 / 恢复历史后补写上次确认的思考强度。
     *
     * <p>
     * 只在 Agent 仍声明该档位且与当前值不同时发一次 RPC；失败只记 WARN，
     * 不影响会话创建或模型切换本身。部分 Agent（如 CodeBuddy）在 {@code session/load}
     * 时把档位重置为默认值，因此恢复路径也要调用本方法；Agent 已保留正确档位时
     * 这里因值相同而跳过 RPC。
     * </p>
     *
     * @param target          协议客户端
     * @param targetSessionId 会话 id
     * @param options         当前 configOptions
     * @param agentId         当前 Agent 配置 id
     * @return 更新后的 configOptions；未写回或失败时返回入参
     */
    JsonNode applyRememberedEffort(AcpClient target, String targetSessionId, JsonNode options,
                                   String agentId) {
        if (target == null || targetSessionId == null || options == null || !options.isArray()) return options;
        AcpThoughtLevelState effort = AcpThoughtLevelState.parse(options);
        if (effort.configId().isEmpty() || effort.levels().isEmpty()) return options;
        String model = AcpModelOptionsParser.parse(options).current();
        String remembered = effortMemory.find(agentId, model);
        if (remembered.isBlank() || remembered.equals(effort.current())
                || effort.levels().stream().noneMatch(level -> level.value().equals(remembered))) {
            return options;
        }
        try {
            JsonNode updated = target.setConfigOption(targetSessionId, effort.configId(), remembered);
            if (updated != null && updated.isArray()) {
                AppLog.info(LogChannel.ACP, "session_effort_restored model={0} value={1}", model, remembered);
                return updated;
            }
        } catch (RuntimeException e) {
            AppLog.warn(LogChannel.ACP, "session_effort_restore_failed type={0}",
                    e.getClass().getSimpleName());
        }
        return options;
    }
}
