package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.List;

/**
 * CodeBuddy {@code AskUserQuestion} 的编解码器。
 *
 * <p>该工具走 ACP {@code session/request_permission}，问题本体在
 * {@code toolCall.rawInput.questions[]}：每项含 {@code question} / {@code header} /
 * {@code options[].label|description} / {@code multiSelect}。答案必须经扩展方法
 * {@code _codebuddy.ai/resolveInterruption} 回传（见 {@link AcpClient#resolveInterruption}）。</p>
 */
final class CodeBuddyQuestionCodec implements QuestionCodec {

    /** 字段键前缀（按序号生成，答案再映射回问题原文）。 */
    private static final String FIELD_PREFIX = "q_";

    @Override
    public String id() {
        return "codebuddy";
    }

    @Override
    public boolean supports(JsonNode payload) {
        return payload != null && payload.isObject() && payload.path("questions").isArray();
    }

    @Override
    public String parseQuestion(JsonNode payload) {
        List<String> texts = new ArrayList<>();
        if (payload == null) {
            return "";
        }
        JsonNode questions = payload.path("questions");
        if (questions.isArray()) {
            for (JsonNode question : questions) {
                String text = question.path("question").asText("");
                if (!text.isBlank()) {
                    texts.add(text);
                }
            }
        }
        return String.join(" · ", texts);
    }

    @Override
    public List<AcpSessionService.QuestionField> parseFields(JsonNode payload) {
        List<AcpSessionService.QuestionField> fields = new ArrayList<>();
        if (!supports(payload)) {
            return fields;
        }
        JsonNode questions = payload.path("questions");
        int index = 0;
        for (JsonNode question : questions) {
            String text = question.path("question").asText("");
            String key = FIELD_PREFIX + index++;
            boolean multi = question.path("multiSelect").asBoolean(false);
            String title = question.path("header").asText("");
            if (title.isBlank()) {
                title = text;
            }
            List<AcpSessionService.QuestionOption> options = new ArrayList<>();
            JsonNode optionNodes = question.path("options");
            if (optionNodes.isArray()) {
                for (JsonNode option : optionNodes) {
                    // CodeBuddy 的 answers 用选项文案作值，故 value = label。
                    String label = option.path("label").asText("");
                    options.add(new AcpSessionService.QuestionOption(
                            label, label, option.path("description").asText("")));
                }
            }
            fields.add(new AcpSessionService.QuestionField(
                    key,
                    title,
                    text,
                    multi ? "multiselect" : "string",
                    List.copyOf(options),
                    true,
                    false,
                    0));
        }
        return fields;
    }

    /**
     * 把 UI 回传的字段答案映射成 CodeBuddy 的 answers（键 = 问题原文，值 = 选项文案 / 文案数组）。
     *
     * @param payload  原始 questions 报文（用于取问题原文）
     * @param content  UI 的字段答案（q_0 / q_1 → 值）
     * @return answers 映射
     */
    java.util.Map<String, Object> toAnswers(JsonNode payload, java.util.Map<String, Object> content) {
        java.util.Map<String, Object> answers = new java.util.LinkedHashMap<>();
        if (payload == null || !supports(payload) || content == null) {
            return answers;
        }
        JsonNode questions = payload.path("questions");
        int index = 0;
        for (JsonNode question : questions) {
            String text = question.path("question").asText("");
            Object value = content.get(FIELD_PREFIX + index++);
            if (value != null) {
                answers.put(text, value);
            }
        }
        return answers;
    }
}
