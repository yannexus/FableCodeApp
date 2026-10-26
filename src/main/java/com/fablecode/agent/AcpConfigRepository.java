package com.fablecode.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Agent 配置加载入口。
 *
 * <p>M1 先实现「内置默认模板」与「指定文件加载」；用户目录定位、校验、原子保存与外部修改
 * 检测在 M4 补齐。启动加载不创建目录、不写文件。</p>
 */
public final class AcpConfigRepository {

    /** 内置默认模板的 classpath 路径。 */
    private static final String BUILTIN_RESOURCE = "/acp.default.json";

    /** JSON 解析器（全项目唯一 JSON 库）。 */
    private final ObjectMapper objectMapper;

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
        Path configFile = appRoot.resolve("acp").resolve("acp.json");
        return load(configFile);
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
}
