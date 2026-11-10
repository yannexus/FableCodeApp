package com.fablecode.ui.shell;

import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AgentProfile;
import com.fablecode.ui.shell.WorkbenchModel.Agent;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Agents 目录映射测试：表格行 ↔ 配置的双向转换。
 */
class AgentCatalogTest {

    /**
     * 行映射：transport 固定 stdio，Endpoint 由 command + args 拼出，默认项跟着 selectAgent 走。
     */
    @Test
    void mapsProfilesToRows() {
        AgentCatalog catalog = new AgentCatalog(config());

        List<Agent> rows = catalog.rows();

        assertEquals(2, rows.size());
        Agent first = rows.get(0);
        assertEquals("opencode", first.id());
        assertEquals("OpenCode", first.name());
        assertEquals("stdio", first.transport());
        assertEquals("opencode acp --verbose", first.endpoint());
        assertTrue(first.isDefault());
        assertTrue(first.enabled());

        Agent second = rows.get(1);
        assertEquals("qwen", second.id());
        assertEquals("qwen", second.endpoint());
        assertFalse(second.isDefault());
        assertFalse(second.enabled());
    }

    /**
     * 回写只改 displayName / enabled / defaultAgent，command / args / env 原样保留。
     */
    @Test
    void editsOnlyTouchEditableFields() {
        AgentCatalog catalog = new AgentCatalog(config());
        List<Agent> rows = List.of(
                new Agent("opencode", "OpenCode Renamed", "stdio", "opencode acp --verbose", false, false),
                new Agent("qwen", "Qwen Code", "stdio", "qwen", true, true));

        AcpConfig edited = catalog.withEdits(rows, "qwen");

        assertEquals("qwen", edited.defaultAgent());
        AgentProfile openCode = edited.findAgent("opencode").orElseThrow();
        assertEquals("OpenCode Renamed", openCode.displayName());
        // 表格里的 Endpoint 是展示串，不能反解成启动参数
        assertEquals("opencode", openCode.command());
        assertEquals(List.of("acp", "--verbose"), openCode.args());
        assertEquals(Map.of("KEY", "value"), openCode.env());
        assertFalse(openCode.isEnabled());

        AgentProfile qwen = edited.findAgent("qwen").orElseThrow();
        assertTrue(qwen.isEnabled());
        assertEquals("qwen", qwen.command());
    }

    /**
     * 默认项为空或指向不存在的 id 时保留原值；未知行被忽略。
     */
    @Test
    void keepsDefaultWhenSelectionIsInvalid() {
        AgentCatalog catalog = new AgentCatalog(config());
        List<Agent> rows = List.of(
                new Agent("opencode", "OpenCode", "stdio", "opencode acp", true, true),
                new Agent("ghost", "Ghost", "stdio", "ghost", false, true));

        assertEquals("opencode", catalog.withEdits(rows, "").defaultAgent());
        assertEquals("opencode", catalog.withEdits(rows, "ghost").defaultAgent());
        assertEquals("opencode", catalog.withEdits(rows, null).defaultAgent());
        assertEquals(2, catalog.withEdits(rows, "").agents().size());
    }

    /**
     * 默认项被禁用时，启动选择回退到第一个启用的条目。
     */
    @Test
    void defaultAgentFallsBackToFirstEnabled() {
        AgentCatalog catalog = new AgentCatalog(new AcpConfig(1, "qwen", List.of(
                new AgentProfile("qwen", "Qwen", "qwen", List.of(), false, Map.of()),
                new AgentProfile("claude", "Claude", "claude", List.of(), true, Map.of()))));

        assertEquals("claude", catalog.defaultAgentId());
        assertTrue(catalog.rows().get(1).isDefault());
    }

    /**
     * 测试配置：两个 Agent，一个带 env。
     */
    private static AcpConfig config() {
        return new AcpConfig(1, "opencode", List.of(
                new AgentProfile("opencode", "OpenCode", "opencode", List.of("acp", "--verbose"), true,
                        Map.of("KEY", "value")),
                new AgentProfile("qwen", "Qwen Code", "qwen", List.of(), false, Map.of())));
    }
}
