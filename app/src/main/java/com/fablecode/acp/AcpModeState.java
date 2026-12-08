package com.fablecode.acp;

import com.fablecode.session.SessionMode;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;

/** Agent 模式声明与切换来源；configId 为空时使用旧版 session/set_mode。 */
record AcpModeState(List<SessionMode> modes, String current, String configId) {

    /** 未声明模式时不产生默认档位。 */
    static AcpModeState empty() {
        return new AcpModeState(List.of(), "", "");
    }

    /** 优先使用配置选项；configOptions 里没有 mode 选项时回退旧版 modes。 */
    static AcpModeState parse(JsonNode configOptions, JsonNode legacyModes) {
        if (configOptions != null && configOptions.isArray()) {
            for (JsonNode option : configOptions) {
                if ("mode".equals(option.path("category").asText())
                        && "select".equals(option.path("type").asText())
                        && !option.path("id").asText("").isBlank()) {
                    return fromConfig(option);
                }
            }
            for (JsonNode option : configOptions) {
                if (!option.hasNonNull("category") && "mode".equals(option.path("id").asText())
                        && "select".equals(option.path("type").asText())) {
                    return fromConfig(option);
                }
            }
            // 有些 Agent（doubao）把权限模式放在旧版 modes 里，configOptions 只带模型 /
            // 推理强度 / 权限策略；这时不能当成「没有模式」，继续看旧版声明。
        }
        if (legacyModes == null || !legacyModes.path("availableModes").isArray()) {
            return empty();
        }
        List<SessionMode> modes = new ArrayList<>();
        for (JsonNode mode : legacyModes.path("availableModes")) {
            add(modes, mode.path("id").asText(""), mode);
        }
        return new AcpModeState(List.copyOf(modes), legacyModes.path("currentModeId").asText(""), "");
    }

    /** 展开 select 分组，值与名称保持 Agent 原文。 */
    private static AcpModeState fromConfig(JsonNode option) {
        List<SessionMode> modes = new ArrayList<>();
        JsonNode values = option.path("options");
        if (values.isArray()) {
            for (JsonNode value : values) {
                if (value.has("group") && value.path("options").isArray()) {
                    for (JsonNode member : value.path("options")) {
                        add(modes, member.path("value").asText(""), member);
                    }
                } else {
                    add(modes, value.path("value").asText(""), value);
                }
            }
        }
        return new AcpModeState(List.copyOf(modes), option.path("currentValue").asText(""),
                option.path("id").asText());
    }

    /** 忽略无 ID 与重复值，不替 Agent 添加任何模式。 */
    private static void add(List<SessionMode> modes, String id, JsonNode value) {
        if (!id.isBlank() && modes.stream().noneMatch(mode -> id.equals(mode.id()))) {
            modes.add(new SessionMode(id, value.path("name").asText(""), value.path("description").asText("")));
        }
    }

    /** 当前模式更新不改变列表或切换方法。 */
    AcpModeState withCurrent(String id) {
        return new AcpModeState(modes, id, configId);
    }
}
