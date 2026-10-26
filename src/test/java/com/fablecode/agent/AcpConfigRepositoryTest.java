package com.fablecode.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 内置 Agent 配置加载测试。
 */
class AcpConfigRepositoryTest {

    /** 临时应用根目录。 */
    @TempDir
    Path tempDir;

    /**
     * 内置模板必须包含可启动的 OpenCode 条目。
     */
    @Test
    void loadsBuiltinOpenCodeProfile() {
        AcpConfigRepository repository = new AcpConfigRepository(new ObjectMapper());
        AcpConfig config = repository.loadBuiltin();

        assertEquals(1, config.version());
        assertEquals("opencode", config.defaultAgent());

        AgentProfile agent = config.selectAgent().orElseThrow();
        assertEquals("opencode", agent.id());
        assertEquals("OpenCode", agent.displayName());
        assertEquals("opencode", agent.command());
        assertEquals(java.util.List.of("acp"), agent.args());
        assertTrue(agent.isEnabled());
        assertTrue(agent.env().isEmpty());
        assertFalse(agent.displayName().isBlank());
    }

    /**
     * 用户配置文件缺失时回退内置默认。
     */
    @Test
    void fallsBackToBuiltinWhenUserFileMissing() {
        AcpConfigRepository repository = new AcpConfigRepository(new ObjectMapper());
        AcpConfig config = repository.loadFromAppRoot(tempDir);

        assertEquals("opencode", config.selectAgent().orElseThrow().id());
    }

    /**
     * 存在 {@code acp/acp.json} 时加载用户配置。
     *
     * @throws IOException 写入失败
     */
    @Test
    void loadsUserConfigFromAppRoot() throws IOException {
        Path acpDirectory = tempDir.resolve("acp");
        Files.createDirectories(acpDirectory);
        Files.writeString(acpDirectory.resolve("acp.json"), """
                {
                  "version": 1,
                  "defaultAgent": "custom",
                  "agents": [
                    {
                      "id": "custom",
                      "displayName": "Custom Agent",
                      "command": "custom-cli",
                      "args": ["--acp"],
                      "enabled": true,
                      "env": {}
                    }
                  ]
                }
                """);

        AcpConfigRepository repository = new AcpConfigRepository(new ObjectMapper());
        AcpConfig config = repository.loadFromAppRoot(tempDir);

        AgentProfile agent = config.selectAgent().orElseThrow();
        assertEquals("custom", agent.id());
        assertEquals("Custom Agent", agent.displayName());
        assertEquals("custom-cli", agent.command());
        assertEquals(java.util.List.of("--acp"), agent.args());
    }

    /**
     * 用户配置 JSON 非法时回退内置默认。
     *
     * @throws IOException 写入失败
     */
    @Test
    void fallsBackToBuiltinWhenUserConfigIsInvalid() throws IOException {
        Path acpDirectory = tempDir.resolve("acp");
        Files.createDirectories(acpDirectory);
        Files.writeString(acpDirectory.resolve("acp.json"), "{ not valid json");

        AcpConfigRepository repository = new AcpConfigRepository(new ObjectMapper());
        AcpConfig config = repository.loadFromAppRoot(tempDir);

        assertEquals("opencode", config.selectAgent().orElseThrow().id());
    }
}
