package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;

/**
 * 模型配置选项解析：从 ACP {@code configOptions} 提取模型列表、当前值与配置项 ID。
 *
 * <p>从 {@code AcpSessionService} 按「纯静态解析」接缝提取；全部为无状态函数，
 * 原包内测试钩子 {@code AcpSessionService.parseModelOptions} 保留为委托门面，行为不变。</p>
 */
final class AcpModelOptionsParser {

    /** 工具类禁止实例化。 */
    private AcpModelOptionsParser() {
    }

    /**
     * 从 {@code session/new} 的 configOptions 里取出模型下拉选项。
     *
     * <p>
     * ACP 的 configOptions 是会话配置选项数组：模型项通常是 {@code id=model}、{@code type=select}，
     * {@code options[].value} 是模型 id，{@code currentValue} 是当前值；也兼容对象形状。
     * 找不到或没有选项时返回空列表，UI 会隐藏模型芯片（UI_DESIGN §6）。
     * </p>
     *
     * @param configOptions 原始 JSON
     * @return 模型选项
     */
    static AcpSessionService.ModelOptions parse(JsonNode configOptions) {
        if (configOptions == null || configOptions.isNull()) {
            return new AcpSessionService.ModelOptions(List.of(), "");
        }
        JsonNode option = null;
        if (configOptions.isArray()) {
            for (JsonNode item : configOptions) {
                String id = item.path("id").asText("");
                if (id.equalsIgnoreCase("model") || id.toLowerCase().contains("model")) {
                    option = item;
                    break;
                }
            }
        } else if (configOptions.isObject()) {
            option = configOptions.get("model");
            if (option == null) {
                option = configOptions.get("models");
            }
        }
        if (option == null) {
            return new AcpSessionService.ModelOptions(List.of(), "");
        }
        JsonNode values = option.isArray() ? option : option.get("options");
        List<String> models = new ArrayList<>();
        if (values != null && values.isArray()) {
            for (JsonNode value : values) {
                String id = value.path("value").asText("");
                if (id.isBlank()) {
                    id = value.path("name").asText("");
                }
                if (!id.isBlank() && !models.contains(id)) {
                    models.add(id);
                }
            }
        }
        String current = option.path("currentValue").asText("");
        return new AcpSessionService.ModelOptions(List.copyOf(models), current);
    }

    /**
     * 读取真实模型配置项 ID，用于 {@code session/set_config_option}。
     *
     * @param options 配置选项
     * @return 配置项 ID；未声明时为 {@code model}
     */
    static String configId(JsonNode options) {
        if (options != null && options.isArray()) {
            for (JsonNode option : options) {
                String id = option.path("id").asText("");
                if (id.toLowerCase(java.util.Locale.ROOT).contains("model")) {
                    return id;
                }
            }
        }
        return "model";
    }
}
