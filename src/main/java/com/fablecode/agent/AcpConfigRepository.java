package com.fablecode.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Agent 配置的读写入口：内置模板、指定文件加载、原子保存。
 *
 * <p>
 * 读：文件缺失或非法时回退内置默认，启动路径**不创建目录、不写文件**。
 * 写（{@link #save}）：校验 → mtime 冲突检测 → 写临时文件并原子替换 → 覆盖前留 {@code acp.json.bak}。
 * 冲突不覆盖，抛 {@link AcpConfigConflictException} 让调用方决定 Overwrite / Reload / Cancel（UI_DESIGN §9.3）。
 * </p>
 */
public final class AcpConfigRepository {

    /** 内置默认模板的 classpath 路径。 */
    private static final String BUILTIN_RESOURCE = "/acp.default.json";

    /** id 允许的形态（DESIGN.md §9.1）。 */
    private static final Pattern ID_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9_-]{0,63}$");

    /** args 单项长度上限（DESIGN.md §9.1）。 */
    private static final int ARG_MAX_LENGTH = 512;

    /** JSON 解析器（全项目唯一 JSON 库）。 */
    private final ObjectMapper objectMapper;

    /**
     * 一次保存的结果。
     *
     * @param file       配置文件路径
     * @param modifiedAt 保存后的 mtime（调用方下次保存的期望值）
     * @param backup     备份文件；首次创建时为 {@code null}
     */
    public record SaveResult(Path file, Instant modifiedAt, Path backup) {
    }

    /**
     * 创建配置仓库。
     *
     * @param objectMapper JSON 解析器
     */
    public AcpConfigRepository(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    /**
     * 加载 classpath 内置默认模板。
     *
     * @return 内置配置
     */
    public AcpConfig loadBuiltin() {
        try (InputStream input = AcpConfigRepository.class.getResourceAsStream(BUILTIN_RESOURCE)) {
            if (input == null) {
                throw new AcpConfigException("missing builtin resource " + BUILTIN_RESOURCE, null);
            }
            AcpConfig config = objectMapper.readValue(input, AcpConfig.class);
            AppLog.info(LogChannel.APP, "acp_config_loaded source=builtin agents={0} default={1}",
                    config.agents().size(), config.defaultAgent());
            return config;
        } catch (IOException e) {
            throw new AcpConfigException("failed to read builtin resource " + BUILTIN_RESOURCE, e);
        }
    }

    /**
     * 从应用根目录加载配置：{@code <appRoot>/acp/acp.json}；缺失或非法时回退内置默认。
     *
     * @param appRoot 应用根目录
     * @return 用户配置或内置默认
     */
    public AcpConfig loadFromAppRoot(Path appRoot) {
        return load(appRoot.resolve("acp").resolve("acp.json"));
    }

    /**
     * 从指定文件加载配置；文件不存在时回退内置默认。
     *
     * @param configFile {@code acp.json} 路径
     * @return 用户配置或内置默认
     */
    public AcpConfig load(Path configFile) {
        if (configFile == null || !Files.isRegularFile(configFile)) {
            return loadBuiltin();
        }
        try (InputStream input = Files.newInputStream(configFile)) {
            AcpConfig config = objectMapper.readValue(input, AcpConfig.class);
            AppLog.info(LogChannel.APP, "acp_config_loaded source=user path={0} agents={1} default={2}",
                    configFile, config.agents().size(), config.defaultAgent());
            return config;
        } catch (IOException e) {
            AppLog.warn(LogChannel.APP, "acp_config_invalid path={0} fallback=builtin", configFile);
            return loadBuiltin();
        }
    }

    /**
     * 保存配置（不检测外部修改）。
     *
     * @param configFile 目标文件
     * @param config     配置
     * @return 保存结果
     */
    public SaveResult save(Path configFile, AcpConfig config) {
        return save(configFile, config, null);
    }

    /**
     * 保存配置：校验 → mtime 冲突检测 → 临时文件 + 原子替换 → 覆盖前留 {@code .bak}。
     *
     * @param configFile         目标文件
     * @param config             配置
     * @param expectedModifiedAt 加载时记下的 mtime；{@code null} 表示跳过冲突检测（首次创建或用户选择覆盖）
     * @return 保存结果
     * @throws AcpConfigException         校验失败或写入失败
     * @throws AcpConfigConflictException 文件已被外部修改
     */
    public SaveResult save(Path configFile, AcpConfig config, Instant expectedModifiedAt) {
        if (configFile == null) {
            throw new AcpConfigException("config file path is null", null);
        }
        validate(config);

        Path target = configFile.toAbsolutePath().normalize();
        Path dir = target.getParent();
        try {
            Files.createDirectories(dir);
            if (expectedModifiedAt != null && Files.isRegularFile(target)) {
                Instant actual = Files.getLastModifiedTime(target).toInstant();
                if (!actual.equals(expectedModifiedAt)) {
                    throw new AcpConfigConflictException(target, expectedModifiedAt, actual);
                }
            }

            Path tmp = dir.resolve(target.getFileName() + ".tmp");
            Path backup = dir.resolve(target.getFileName() + ".bak");
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), config);

            if (Files.isRegularFile(target)) {
                Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
            }
            move(tmp, target);

            Instant savedAt = Files.getLastModifiedTime(target).toInstant();
            AppLog.info(LogChannel.APP, "acp_config_saved path={0} agents={1} default={2} backup={3}",
                    target, config.agents().size(), config.defaultAgent(),
                    Files.isRegularFile(backup) ? backup.getFileName() : "-");
            return new SaveResult(target, savedAt, Files.isRegularFile(backup) ? backup : null);
        } catch (AcpConfigConflictException e) {
            throw e;
        } catch (IOException e) {
            throw new AcpConfigException("failed to write " + target, e);
        }
    }

    /**
     * id 是否合法（DESIGN.md §9.1）。
     *
     * <p>界面在保存前用它做行内校验，与 {@link #save} 走同一个正则——两处各写一份迟早会分叉。</p>
     *
     * @param id 待校验的 id
     * @return {@code true} 表示合法
     */
    public static boolean isValidId(String id) {
        return id != null && ID_PATTERN.matcher(id).matches();
    }

    /**
     * 单个启动参数的长度上限（DESIGN.md §9.1）。
     *
     * @return 字符数上限
     */
    public static int argMaxLength() {
        return ARG_MAX_LENGTH;
    }

    /**
     * 文件 mtime；文件不存在时返回 {@code null}。
     *
     * @param configFile 配置文件
     * @return 时间戳或 {@code null}
     */
    public static Instant lastModified(Path configFile) {
        if (configFile == null || !Files.isRegularFile(configFile)) {
            return null;
        }
        try {
            return Files.getLastModifiedTime(configFile).toInstant();
        } catch (IOException e) {
            return null;
        }
    }

    /**
     * 目标目录是否可写：沿父链找到第一个已存在的目录再判断，用于禁用编辑与保存（只读降级）。
     *
     * @param configFile 配置文件
     * @return {@code true} 表示可以保存
     */
    public static boolean isWritable(Path configFile) {
        if (configFile == null) {
            return false;
        }
        Path dir = configFile.toAbsolutePath().getParent();
        while (dir != null && !Files.exists(dir)) {
            dir = dir.getParent();
        }
        return dir != null && Files.isDirectory(dir) && Files.isWritable(dir);
    }

    /**
     * 原子替换：不支持原子移动的文件系统退化为普通替换。
     */
    private static void move(Path tmp, Path target) throws IOException {
        try {
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * 校验配置（DESIGN.md §9.1）。GUI 校验不能替代这一层。
     *
     * @param config 配置
     */
    private static void validate(AcpConfig config) {
        if (config == null) {
            throw new AcpConfigException("config is null", null);
        }
        List<AgentProfile> agents = config.agents();
        Set<String> ids = new HashSet<>();
        for (AgentProfile agent : agents) {
            String id = agent.id();
            if (id == null || !ID_PATTERN.matcher(id).matches()) {
                throw new AcpConfigException("invalid agent id: " + id, null);
            }
            if (!ids.add(id)) {
                throw new AcpConfigException("duplicate agent id: " + id, null);
            }
            if (agent.command() == null || agent.command().isBlank()) {
                throw new AcpConfigException("missing command for agent: " + id, null);
            }
            for (String arg : agent.args()) {
                if (arg == null) {
                    throw new AcpConfigException("null arg for agent: " + id, null);
                }
                if (arg.length() > ARG_MAX_LENGTH) {
                    throw new AcpConfigException("arg too long for agent: " + id, null);
                }
            }
        }
        String defaultAgent = config.defaultAgent();
        if (defaultAgent != null && !defaultAgent.isBlank() && !ids.contains(defaultAgent)) {
            throw new AcpConfigException("default agent not found: " + defaultAgent, null);
        }
    }
}
