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
 * Agents 目录映射测试：配置（真源）→ 表格行的投影。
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
        assertEquals("acp", first.protocol());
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
     * 投影不改配置：profiles() 就是配置里的定义，command / args / env 一个字节都不动。
     */
    @Test
    void profilesAreTheSourceOfTruth() {
        AcpConfig config = config();
        AgentCatalog catalog = new AgentCatalog(config);

        assertEquals(config.agents(), catalog.profiles());
        assertEquals(config, catalog.config());

        AgentProfile openCode = catalog.profiles().get(0);
        assertEquals("opencode", openCode.command());
        assertEquals(List.of("acp", "--verbose"), openCode.args());
        assertEquals(Map.of("KEY", "value"), openCode.env());
    }

    /**
     * rowsOf 只做投影：空列表给空行，默认 id 为空时不点亮任何行，未知 id 同。
     */
    @Test
    void rowsOfHandlesEmptyAndUnknownDefault() {
        assertTrue(AgentCatalog.rowsOf(List.of(), "opencode").isEmpty());
        assertTrue(AgentCatalog.rowsOf(null, "opencode").isEmpty());

        List<Agent> noDefault = AgentCatalog.rowsOf(config().agents(), "");
        assertEquals(2, noDefault.size());
        assertTrue(noDefault.stream().noneMatch(Agent::isDefault));

        List<Agent> unknown = AgentCatalog.rowsOf(config().agents(), "ghost");
        assertTrue(unknown.stream().noneMatch(Agent::isDefault));
    }

    /**
     * 没有 command 的条目只留空串，不会抛异常（预览 fixture 里 http 条目就是这样）。
     */
    @Test
    void endpointToleratesBlankCommandAndArgs() {
        AgentProfile bare = new AgentProfile("bare", "Bare", null, List.of("", "  "), true, Map.of());

        assertEquals("", AgentCatalog.endpointOf(bare));
        assertEquals(1, AgentCatalog.rowsOf(List.of(bare), "bare").size());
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
     * 空配置（内置模板都读不到时的兜底）给出空目录，不抛异常。
     */
    @Test
    void nullConfigBecomesEmptyCatalog() {
        AgentCatalog catalog = new AgentCatalog(null);

        assertTrue(catalog.rows().isEmpty());
        assertEquals("", catalog.defaultAgentId());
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
