package com.fablecode.acp;

import com.fablecode.session.SessionThoughtLevel;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;

/**
 * Agent 思考强度声明与切换来源。
 *
 * <p>
 * 数据源是 ACP {@code configOptions} 中 {@code category=thought_level} 的 select 项；
 * 只有缺少 category 时才兼容真实 OpenCode 的 {@code id=effort} 形态。
 * 不按名称猜测档位，也不补本地枚举。
 * </p>
 *
 * @param levels   可选档位
 * @param current  Agent 确认的当前值
 * @param configId 切换时使用的配置项 ID；空串表示未声明
 */
record AcpThoughtLevelState(List<SessionThoughtLevel> levels, String current, String configId) {

    /** 未声明思考强度时不产生默认档位。 */
    static AcpThoughtLevelState empty() {
        return new AcpThoughtLevelState(List.of(), "", "");
    }

    /**
     * 从 configOptions 解析思考强度；没有声明时返回空状态。
     *
     * @param configOptions 原始配置选项
     * @return 解析结果
     */
    static AcpThoughtLevelState parse(JsonNode configOptions) {
        if (configOptions == null || !configOptions.isArray()) {
            return empty();
        }
        for (JsonNode option : configOptions) {
            if ("thought_level".equals(option.path("category").asText())
                    && "select".equals(option.path("type").asText())
                    && !option.path("id").asText("").isBlank()) {
                return fromConfig(option);
            }
        }
        for (JsonNode option : configOptions) {
            if (!option.hasNonNull("category") && "effort".equalsIgnoreCase(option.path("id").asText())
                    && "select".equals(option.path("type").asText())) {
                return fromConfig(option);
            }
        }
        return empty();
    }

    /** 展开 select 分组，值与名称保持 Agent 原文。 */
    private static AcpThoughtLevelState fromConfig(JsonNode option) {
        List<SessionThoughtLevel> levels = new ArrayList<>();
        JsonNode values = option.path("options");
        if (values.isArray()) {
            for (JsonNode value : values) {
                if (value.has("group") && value.path("options").isArray()) {
                    for (JsonNode member : value.path("options")) {
                        add(levels, member.path("value").asText(""), member);
                    }
                } else {
                    add(levels, value.path("value").asText(""), value);
                }
            }
        }
        return new AcpThoughtLevelState(List.copyOf(levels), option.path("currentValue").asText(""),
                option.path("id").asText());
    }

    /** 忽略空值与重复值，不替 Agent 添加任何档位。 */
    private static void add(List<SessionThoughtLevel> levels, String value, JsonNode node) {
        if (!value.isBlank() && levels.stream().noneMatch(level -> value.equals(level.value()))) {
            levels.add(new SessionThoughtLevel(value, node.path("name").asText(""),
                    node.path("description").asText("")));
        }
    }
}