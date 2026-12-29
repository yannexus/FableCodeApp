package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;

/**
 * 配置选择解析辅助：模型 / 思考强度 / 模式的解析结果组合、增量模式列表保留与结构日志。
 *
 * <p>全部为无状态纯函数（日志除外），不读取也不修改 {@code AcpSessionService} 的字段；
 * 调用方仍需在状态锁内赋值共享状态，保证原有 {@code synchronized(lock)} 语义。</p>
 */
final class AcpSelectionSupport {

    /** 工具类禁止实例化。 */
    private AcpSelectionSupport() {
    }

    /**
     * 一份完整 configOptions 解析出的选择状态快照。
     *
     * @param modelOptions     模型选项
     * @param modelConfigId    真实模型配置项 ID
     * @param thoughtLevelState 思考强度状态
     * @param modeState        模式状态
     */
    record ConfigState(AcpSessionService.ModelOptions modelOptions, String modelConfigId,
                       AcpThoughtLevelState thoughtLevelState, AcpModeState modeState) {
    }

    /**
     * 解析一份完整 configOptions（不保留旧状态）。
     *
     * @param options     原始配置选项
     * @param legacyModes 旧版模式声明；没有时为 null
     * @return 解析结果
     */
    static ConfigState parseConfigOptions(JsonNode options, JsonNode legacyModes) {
        return new ConfigState(
                AcpModelOptionsParser.parse(options),
                AcpModelOptionsParser.configId(options),
                AcpThoughtLevelState.parse(options),
                AcpModeState.parse(options, legacyModes));
    }

    /**
     * 增量配置更新里没有模式声明时保留上一次的列表。
     *
     * <p>
     * 部分 Agent（doubao）只在 {@code session/new} 的旧版 {@code modes} 里声明一次权限档，
     * 之后的 {@code config_option_update}（模型 / 思考强度 / {@code _permissions} 变更）与
     * {@code set_config_option} 响应都不带它。若按「新列表为空」清掉，权限 chip 会立刻消失，
     * 选择也记不下来。反过来，声明放在 configOptions 里的 Agent（{@code category=mode}）
     * 一旦发空列表就是真的没有模式了，必须照旧清空。
     * </p>
     *
     * @param current 当前生效的模式状态
     * @param parsed  这次更新解析出的模式状态
     * @return 最终采用的模式状态
     */
    static AcpModeState keepDeclaredModes(AcpModeState current, AcpModeState parsed) {
        if (!parsed.modes().isEmpty() || current.modes().isEmpty() || !current.configId().isEmpty()) {
            return parsed;
        }
        return current;
    }

    /**
     * 记录一份 configOptions 的结构摘要，用于诊断「恢复后列表为空」这类问题。
     *
     * <p>只记结构不记内容：每个配置项的 id / category / type / 选项数量 / 当前值。
     * 这样能直接看出是哪一类（模型 / 思考强度 / 权限模式）在 {@code session/load} 里
     * 根本没被 Agent 声明，而不是靠界面现象反推。</p>
     *
     * @param phase     阶段标记（load / load_applied / new）
     * @param sessionId 会话 id
     * @param options   原始配置选项
     */
    static void logConfigOptionsShape(String phase, String sessionId, JsonNode options) {
        if (options == null || !options.isArray()) {
            AppLog.info(LogChannel.ACP, "config_options_shape phase={0} sessionId={1} shape={2}",
                    phase, sessionId, options == null ? "null" : options.getNodeType().toString());
            return;
        }
        StringBuilder summary = new StringBuilder();
        for (JsonNode option : options) {
            if (summary.length() > 0) {
                summary.append(' ');
            }
            int count = 0;
            JsonNode values = option.path("options");
            if (values.isArray()) {
                for (JsonNode value : values) {
                    count += value.has("group") && value.path("options").isArray()
                            ? value.path("options").size() : 1;
                }
            }
            summary.append(option.path("id").asText(""))
                    .append('[').append(option.path("category").asText("-")).append(']')
                    .append(':').append(option.path("type").asText("-"))
                    .append('=').append(count)
                    .append('@').append(option.path("currentValue").asText(""));
        }
        AppLog.info(LogChannel.ACP, "config_options_shape phase={0} sessionId={1} items={2} detail={3}",
                phase, sessionId, options.size(), summary.toString());
    }
}
