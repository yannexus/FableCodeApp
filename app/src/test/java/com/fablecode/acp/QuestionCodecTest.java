package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 提问编解码策略回归：OpenCode JSON Schema 不回归；CodeBuddy AskUserQuestion 解析与答案映射。
 */
class QuestionCodecTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** OpenCode：根级 required + oneOf const/title + _custom 派生键。 */
    @Test
    void openCodeSchemaStillParses() throws Exception {
        JsonNode schema = MAPPER.readTree("""
                {
                  "type":"object",
                  "required":["choice","tags"],
                  "properties":{
                    "choice":{"type":"string","title":"Pick one","description":"Choose",
                      "oneOf":[{"const":"a","title":"A"},{"const":"b","title":"B"}]},
                    "choice_custom":{"type":"string","title":"Other"},
                    "tags":{"type":"array","title":"Tags","minItems":2,
                      "items":{"anyOf":[{"const":"x","title":"X"},{"const":"y","title":"Y"}]}}
                  }
                }
                """);
        assertTrue(QuestionCodec.OPENCODE.supports(schema));
        assertFalse(QuestionCodec.CODEBUDDY.supports(schema));
        assertEquals("opencode", QuestionCodec.forPayload(schema).id());

        List<AcpSessionService.QuestionField> fields = QuestionCodec.OPENCODE.parseFields(schema);
        assertEquals(2, fields.size());
        assertEquals("choice", fields.get(0).key());
        assertTrue(fields.get(0).required());
        assertTrue(fields.get(0).custom());
        assertEquals("Choose", fields.get(0).description());
        assertEquals("B", fields.get(0).options().get(1).label());
        assertEquals("multiselect", fields.get(1).type());
        assertEquals(2, fields.get(1).minItems());
    }

    /** CodeBuddy：questions[] 解析为字段，含单选 / 多选；答案映射回问题原文 → 文案。 */
    @Test
    void codeBuddyQuestionsParseAndMapAnswers() throws Exception {
        JsonNode rawInput = MAPPER.readTree("""
                {
                  "questions":[
                    {"question":"Which DB?","header":"Database","multiSelect":false,
                     "options":[{"label":"PostgreSQL","description":"Recommended"},{"label":"MySQL"}]},
                    {"question":"Environments?","header":"Env","multiSelect":true,
                     "options":[{"label":"Dev"},{"label":"Prod"}]}
                  ]
                }
                """);
        assertTrue(QuestionCodec.CODEBUDDY.supports(rawInput));
        assertEquals("codebuddy", QuestionCodec.forPayload(rawInput).id());
        assertEquals("Which DB? · Environments?", QuestionCodec.CODEBUDDY.parseQuestion(rawInput));

        List<AcpSessionService.QuestionField> fields = QuestionCodec.CODEBUDDY.parseFields(rawInput);
        assertEquals(2, fields.size());
        assertEquals("q_0", fields.get(0).key());
        assertEquals("Database", fields.get(0).title());
        assertEquals("Which DB?", fields.get(0).description());
        assertEquals("string", fields.get(0).type());
        assertTrue(fields.get(0).required());
        assertEquals("PostgreSQL", fields.get(0).options().get(0).value());
        assertEquals("multiselect", fields.get(1).type());

        Map<String, Object> content = Map.of(
                "q_0", "MySQL",
                "q_1", List.of("Dev"));
        Map<String, Object> answers =
                ((CodeBuddyQuestionCodec) QuestionCodec.CODEBUDDY).toAnswers(rawInput, content);
        assertEquals(2, answers.size());
        assertEquals("MySQL", answers.get("Which DB?"));
        assertEquals(List.of("Dev"), answers.get("Environments?"));
    }

    /** 形状探测：无 questions、无 properties 时默认按 OpenCode 处理。 */
    @Test
    void unknownPayloadFallsBackToOpenCode() throws Exception {
        JsonNode empty = MAPPER.readTree("{}");
        assertEquals("opencode", QuestionCodec.forPayload(empty).id());
    }
}
