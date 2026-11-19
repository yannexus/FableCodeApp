package com.fablecode.acp;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 会话模式按 Agent 实际声明解析，不生成本地权限档位。 */
class AcpModeStateTest {
    /** JSON 解析器。 */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** category 决定位置，任意配置 ID 与分组值仍保持原文。 */
    @Test
    void configModePreservesIdsLabelsAndGroups() throws Exception {
        var config = MAPPER.readTree("""
                [{"id":"agent_profile","category":"mode","type":"select","currentValue":"architect:7",
                  "options":[{"group":"custom","name":"Team","options":[
                    {"value":"architect:7","name":"Architect","description":"Review first"},
                    {"value":"custom:8","name":"团队模式"}]}]}]
                """);
        AcpModeState state = AcpModeState.parse(config, null);
        assertEquals("agent_profile", state.configId());
        assertEquals("architect:7", state.current());
        assertEquals(List.of("architect:7", "custom:8"), state.modes().stream().map(mode -> mode.id()).toList());
        assertEquals("Review first", state.modes().getFirst().description());
        assertEquals("团队模式", state.modes().getLast().name());
    }

    /** 两种声明并存时使用 configOptions，不混入旧 modes 的选项。 */
    @Test
    void configOptionsTakePrecedenceOverLegacyModes() throws Exception {
        var legacy = MAPPER.readTree("""
                {"currentModeId":"legacy","availableModes":[{"id":"legacy","name":"Legacy"}]}
                """);
        assertTrue(AcpModeState.parse(MAPPER.readTree("[]"), legacy).modes().isEmpty());
        assertEquals("legacy", AcpModeState.parse(null, legacy).modes().getFirst().id());
        assertEquals("", AcpModeState.parse(null, legacy).configId());
    }

    /** 无模式声明时为空，不从名称含 permission / mode 的未知字段猜测。 */
    @Test
    void missingModesDoNotBecomeHardcodedChoices() throws Exception {
        assertTrue(AcpModeState.parse(null, null).modes().isEmpty());
        assertTrue(AcpModeState.parse(MAPPER.readTree("""
                [{"id":"permission-looking","type":"select","currentValue":"all",
                  "options":[{"value":"all","name":"All"}]}]
                """), null).modes().isEmpty());
    }

    /** 缺 category 时兼容明确的 mode 配置 ID，未知当前值不擅自改成第一项。 */
    @Test
    void explicitModeIdWorksWithoutCategoryAndKeepsUnknownCurrent() throws Exception {
        var state = AcpModeState.parse(MAPPER.readTree("""
                [{"id":"mode","type":"select","currentValue":"new-agent-mode",
                  "options":[{"value":"build","name":"Build"},{"value":"build","name":"Duplicate"}]}]
                """), null);
        assertEquals("new-agent-mode", state.current());
        assertEquals(1, state.modes().size());
    }
}
