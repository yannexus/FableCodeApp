package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * OpenCode {@code question} 工具的编解码器：ACP {@code elicitation/create} 表单提问。
 *
 * <p>报文是标准 JSON Schema，但叠了 OpenCode 的约定：{@code oneOf[].const} 当选项值、
 * 多选为 {@code items.anyOf}、根级 {@code required} 数组、{@code <key>_custom} 派生键。</p>
 */
final class OpenCodeQuestionCodec implements QuestionCodec {

    @Override
    public String id() {
        return "opencode";
    }

    @Override
    public boolean supports(JsonNode payload) {
        return payload != null && payload.isObject() && payload.has("properties");
    }

    @Override
    public String parseQuestion(JsonNode payload) {
        // elicitation/create 的文案在 params.message，不在 schema 里；由调用方透传。
        return "";
    }

    @Override
    public List<AcpSessionService.QuestionField> parseFields(JsonNode schema) {
        List<AcpSessionService.QuestionField> fields = new ArrayList<>();
        if (schema == null || !schema.isObject()) {
            return fields;
        }
        JsonNode properties = schema.get("properties");
        if (properties == null || !properties.isObject()) {
            return fields;
        }
        Set<String> requiredKeys = new HashSet<>();
        JsonNode requiredNode = schema.get("required");
        if (requiredNode != null && requiredNode.isArray()) {
            for (JsonNode key : requiredNode) {
                if (key != null && key.isTextual()) {
                    requiredKeys.add(key.asText());
                }
            }
        }
        Iterator<Map.Entry<String, JsonNode>> iterator = properties.properties().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, JsonNode> entry = iterator.next();
            String key = entry.getKey();
            JsonNode property = entry.getValue();
            if (key.endsWith("_custom")) {
                continue;
            }
            String type = property.path("type").asText("string");
            boolean multi = "array".equals(type);
            List<AcpSessionService.QuestionOption> options = new ArrayList<>();
            if (multi) {
                JsonNode items = property.get("items");
                JsonNode anyOf = items == null ? null : items.get("anyOf");
                if (anyOf != null && anyOf.isArray()) {
                    for (JsonNode option : anyOf) {
                        if (option == null || !option.isObject()) {
                            continue;
                        }
                        options.add(new AcpSessionService.QuestionOption(
                                option.path("const").asText(""), option.path("title").asText(""),
                                option.path("description").asText("")));
                    }
                }
            } else {
                JsonNode oneOf = property.get("oneOf");
                if (oneOf != null && oneOf.isArray()) {
                    for (JsonNode option : oneOf) {
                        if (option == null || !option.isObject()) {
                            continue;
                        }
                        options.add(new AcpSessionService.QuestionOption(
                                option.path("const").asText(""), option.path("title").asText(""),
                                option.path("description").asText("")));
                    }
                }
            }
            boolean custom = properties.has(key + "_custom");
            boolean required = requiredKeys.contains(key) || property.path("required").asBoolean(false);
            fields.add(new AcpSessionService.QuestionField(
                    key,
                    property.path("title").asText(key),
                    property.path("description").asText(""),
                    multi ? "multiselect" : type,
                    List.copyOf(options),
                    required,
                    custom,
                    property.path("minItems").asInt(0)));
        }
        return fields;
    }
}
