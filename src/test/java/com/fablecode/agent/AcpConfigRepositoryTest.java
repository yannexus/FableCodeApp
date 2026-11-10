package com.fablecode.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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

    /**
     * 首次保存：建目录、写文件、不留 {@code .bak}（没有旧文件可备份），并能原样读回。
     *
     * @throws IOException 读写失败
     */
    @Test
    void firstSaveCreatesFileWithoutBackup() throws IOException {
        Path target = tempDir.resolve("acp").resolve("acp.json");
        AcpConfigRepository repository = new AcpConfigRepository(new ObjectMapper());

        AcpConfigRepository.SaveResult result = repository.save(target, config("custom", true, "custom"));

        assertTrue(Files.isRegularFile(target));
        assertNull(result.backup());
        assertFalse(Files.exists(target.resolveSibling("acp.json.bak")));
        assertEquals(result.modifiedAt(), AcpConfigRepository.lastModified(target));

        AcpConfig loaded = repository.load(target);
        assertEquals("custom", loaded.defaultAgent());
        AgentProfile agent = loaded.selectAgent().orElseThrow();
        assertEquals("custom-cli", agent.command());
        assertEquals(java.util.List.of("--acp"), agent.args());
        assertTrue(agent.isEnabled());
    }

    /**
     * 二次保存：先备份旧文件，再把新内容原子替换进去。
     *
     * @throws IOException 读写失败
     */
    @Test
    void secondSaveKeepsBackupAndReplacesContent() throws IOException {
        Path target = tempDir.resolve("acp").resolve("acp.json");
        AcpConfigRepository repository = new AcpConfigRepository(new ObjectMapper());
        AcpConfigRepository.SaveResult first = repository.save(target, config("custom", true, "custom"));

        AcpConfigRepository.SaveResult second =
                repository.save(target, config("custom", false, "custom"), first.modifiedAt());

        Path backup = target.resolveSibling("acp.json.bak");
        assertTrue(Files.isRegularFile(backup));
        assertEquals(backup, second.backup());
        // .bak 是上一版（enabled=true），目标文件是新版（enabled=false）
        assertTrue(repository.load(backup).agents().get(0).isEnabled());
        assertFalse(repository.load(target).agents().get(0).isEnabled());
    }

    /**
     * mtime 与期望不一致时拒绝保存，且不动原文件。
     *
     * @throws IOException 读写失败
     */
    @Test
    void rejectsSaveWhenFileChangedOnDisk() throws IOException {
        Path target = tempDir.resolve("acp").resolve("acp.json");
        AcpConfigRepository repository = new AcpConfigRepository(new ObjectMapper());
        AcpConfigRepository.SaveResult first = repository.save(target, config("custom", true, "custom"));

        Files.setLastModifiedTime(target,
                java.nio.file.attribute.FileTime.fromMillis(first.modifiedAt().toEpochMilli() + 5000));
        String before = Files.readString(target);

        AcpConfigConflictException conflict = assertThrows(AcpConfigConflictException.class,
                () -> repository.save(target, config("custom", false, "custom"), first.modifiedAt()));

        assertEquals(target.toAbsolutePath().normalize(), conflict.file());
        assertEquals(before, Files.readString(target));
    }

    /**
     * 期望值为 {@code null} 时跳过冲突检测（用户选择覆盖 / 首次创建）。
     *
     * @throws IOException 读写失败
     */
    @Test
    void skipsConflictCheckWhenExpectedModifiedAtIsNull() throws IOException {
        Path target = tempDir.resolve("acp").resolve("acp.json");
        AcpConfigRepository repository = new AcpConfigRepository(new ObjectMapper());
        AcpConfigRepository.SaveResult first = repository.save(target, config("custom", true, "custom"));

        Files.setLastModifiedTime(target,
                java.nio.file.attribute.FileTime.fromMillis(first.modifiedAt().toEpochMilli() + 5000));
        repository.save(target, config("custom", false, "custom"), null);

        assertFalse(repository.load(target).agents().get(0).isEnabled());
    }

    /**
     * 校验失败不落盘：重复 id / 缺 command / 默认项不存在。
     *
     * @throws IOException 读写失败
     */
    @Test
    void rejectsInvalidConfigWithoutTouchingFile() throws IOException {
        Path target = tempDir.resolve("acp").resolve("acp.json");
        AcpConfigRepository repository = new AcpConfigRepository(new ObjectMapper());

        AcpConfig duplicate = new AcpConfig(1, "a", java.util.List.of(
                new AgentProfile("a", "A", "cli", java.util.List.of(), true, java.util.Map.of()),
                new AgentProfile("a", "A2", "cli", java.util.List.of(), true, java.util.Map.of())));
        assertThrows(AcpConfigException.class, () -> repository.save(target, duplicate));

        AcpConfig noCommand = new AcpConfig(1, "a", java.util.List.of(
                new AgentProfile("a", "A", "  ", java.util.List.of(), true, java.util.Map.of())));
        assertThrows(AcpConfigException.class, () -> repository.save(target, noCommand));

        AcpConfig missingDefault = new AcpConfig(1, "zzz", java.util.List.of(
                new AgentProfile("a", "A", "cli", java.util.List.of(), true, java.util.Map.of())));
        assertThrows(AcpConfigException.class, () -> repository.save(target, missingDefault));

        AcpConfig badId = new AcpConfig(1, "A B", java.util.List.of(
                new AgentProfile("A B", "A", "cli", java.util.List.of(), true, java.util.Map.of())));
        assertThrows(AcpConfigException.class, () -> repository.save(target, badId));

        assertFalse(Files.exists(target));
    }

    /**
     * 可写判断：已存在目录可写；路径为空时不可写。
     */
    @Test
    void detectsWritableDirectory() {
        assertTrue(AcpConfigRepository.isWritable(tempDir.resolve("acp").resolve("acp.json")));
        assertFalse(AcpConfigRepository.isWritable(null));
        assertNull(AcpConfigRepository.lastModified(tempDir.resolve("missing.json")));
    }

    /**
     * 构造一个单 Agent 的配置。
     */
    private static AcpConfig config(String id, boolean enabled, String defaultAgent) {
        return new AcpConfig(1, defaultAgent, java.util.List.of(
                new AgentProfile(id, "Custom Agent", "custom-cli", java.util.List.of("--acp"), enabled,
                        java.util.Map.of())));
    }
}
