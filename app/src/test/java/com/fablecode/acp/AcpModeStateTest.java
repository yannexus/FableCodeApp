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

    /** configOptions 里有 mode 选项时以它为准，忽略旧版 modes。 */
    @Test
    void configOptionsTakePrecedenceOverLegacyModes() throws Exception {
        var legacy = MAPPER.readTree("""
                {"currentModeId":"legacy","availableModes":[{"id":"legacy","name":"Legacy"}]}
                """);
        var config = MAPPER.readTree("""
                [{"id":"mode","type":"select","currentValue":"build",
                  "options":[{"value":"build","name":"Build"}]}]
                """);
        assertEquals("build", AcpModeState.parse(config, legacy).modes().getFirst().id());
        assertEquals("mode", AcpModeState.parse(config, legacy).configId(), "configOptions 有 mode 时以它为准");
        assertEquals("legacy", AcpModeState.parse(null, legacy).modes().getFirst().id());
        assertEquals("", AcpModeState.parse(null, legacy).configId());
    }

    /** 空 configOptions 回退旧版 modes：不能因为「声明了配置项」就把模式列表清空。 */
    @Test
    void emptyConfigOptionsFallBackToLegacyModes() throws Exception {
        var legacy = MAPPER.readTree("""
                {"currentModeId":"legacy","availableModes":[{"id":"legacy","name":"Legacy"}]}
                """);
        AcpModeState state = AcpModeState.parse(MAPPER.readTree("[]"), legacy);
        assertEquals("legacy", state.modes().getFirst().id());
        assertEquals("legacy", state.current());
        assertEquals("", state.configId(), "旧版模式下切换走 session/set_mode");
    }

    /** doubao 形态：configOptions 只有模型 / 推理强度 / 权限策略，权限模式仍在旧版 modes。 */
    @Test
    void doubaoPermissionsFromLegacyModes() throws Exception {
        var config = MAPPER.readTree("""
                [{"type":"select","id":"_permissions","name":"Permissions",
                  "description":"Bash with valid risk metadata and supported Write/Edit use runtime permission checks.",
                  "currentValue":"ask_always",
                  "options":[{"value":"ask_always","name":"Always ask"},
                             {"value":"ask_risky","name":"Ask when risky"},
                             {"value":"always_allow","name":"Allow all"}]},
                 {"type":"select","id":"model","name":"Model","category":"model","currentValue":"9",
                  "options":[{"value":"9","name":"Auto"}]},
                 {"type":"select","id":"effort","name":"Reasoning effort","category":"thought_level",
                  "currentValue":"low","options":[{"value":"low","name":"Low"}]}]
                """);
        var legacy = MAPPER.readTree("""
                {"currentModeId":"default","availableModes":[
                  {"id":"default","name":"Always ask"},
                  {"id":"auto","name":"Ask when risky"},
                  {"id":"bypass_permissions","name":"Allow all"},
                  {"id":"plan","name":"Plan"}]}
                """);
        AcpModeState state = AcpModeState.parse(config, legacy);
        assertEquals(List.of("default", "auto", "bypass_permissions", "plan"),
                state.modes().stream().map(mode -> mode.id()).toList());
        assertEquals("default", state.current());
        assertEquals("", state.configId(), "没有 configId 时切换走 session/set_mode");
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
