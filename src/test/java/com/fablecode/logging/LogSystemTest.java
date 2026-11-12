package com.fablecode.logging;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日志子系统落盘、通道隔离与脱敏测试。
 */
class LogSystemTest {

    /** 每个用例独立的临时日志目录。 */
    private Path logDirectory;

    /**
     * 关闭日志子系统并清理临时目录。
     *
     * @throws IOException 清理失败
     */
    @AfterEach
    void tearDown() throws IOException {
        LogSystem.shutdown();
        if (logDirectory != null && Files.isDirectory(logDirectory)) {
            try (Stream<Path> stream = Files.walk(logDirectory)) {
                List<Path> paths = stream.sorted((left, right) -> right.compareTo(left))
                        .collect(Collectors.toList());
                for (Path path : paths) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    /**
     * 四个 M1 通道分别落盘，ERROR 汇总 WARNING 及以上，且不出现明文密钥。
     *
     * @throws IOException 读取日志失败
     */
    @Test
    void writesChannelsAggregatesErrorsAndRedactsSecrets() throws IOException {
        logDirectory = Files.createTempDirectory("fablecode-log-test-");
        LogSystem.initialize(LogConfig.defaults(logDirectory));

        AppLog.info(LogChannel.APP, "app_started version={0}", "0.1.0");
        AppLog.info(LogChannel.ACP, "request_sent method={0}", "initialize");
        AppLog.warn(LogChannel.PROCESS, "process_started envKeys=[OPENAI_API_KEY]");
        AppLog.infoRaw(LogChannel.AGENT_STDERR, "stderr token=supersecret1234");
        AppLog.error(LogChannel.APP, "boom api_key=abcdef1234567890",
                new IllegalStateException("Bearer abc.def.ghi"));

        LogSystem.flush();
        LogSystem.shutdown();

        String appLog = readChannel("app");
        String acpLog = readChannel("acp");
        String processLog = readChannel("process");
        String stderrLog = readChannel("agent-stderr");
        String errorLog = Files.readString(logDirectory.resolve("error.log"));

        assertTrue(appLog.contains("app_started version=0.1.0"), appLog);
        assertTrue(appLog.contains("boom api_key="), appLog);
        assertTrue(acpLog.contains("request_sent method=initialize"), acpLog);
        assertTrue(processLog.contains("process_started envKeys=[OPENAI_API_KEY]"), processLog);
        assertTrue(stderrLog.contains("stderr token="), stderrLog);

        assertTrue(errorLog.contains("process_started"), errorLog);
        assertTrue(errorLog.contains("boom api_key="), errorLog);
        assertTrue(errorLog.contains("IllegalStateException"), errorLog);

        assertFalse(appLog.contains("abcdef1234567890"), appLog);
        assertFalse(errorLog.contains("abcdef1234567890"), errorLog);
        assertFalse(errorLog.contains("abc.def.ghi"), errorLog);
        assertFalse(stderrLog.contains("supersecret1234"), stderrLog);
        assertFalse(LogSystem.isInitialized());
    }

    /**
     * 内存监听器在写入线程实时收到事件，且缓冲清空不影响落盘能力。
     *
     * @throws IOException 测试目录创建失败
     */
    @Test
    void notifiesListenersAndClearsUiBuffer() throws IOException {
        logDirectory = Files.createTempDirectory("fablecode-log-listener-");
        LogSystem.initialize(LogConfig.defaults(logDirectory));
        List<LogEvent> received = new java.util.concurrent.CopyOnWriteArrayList<>();
        LogListener listener = received::add;
        LogSystem.addListener(listener);

        AppLog.info(LogChannel.APP, "live_event");
        assertEquals(1, received.size());
        assertEquals("live_event", received.get(0).message());
        assertTrue(LogSystem.ringBuffer().size() >= 1);

        LogSystem.clearBuffer();
        assertEquals(0, LogSystem.ringBuffer().size());
        LogSystem.removeListener(listener);
    }

    /**
     * 全局级别过滤生效：INFO 不写入 WARN 配置的通道。
     *
     * @throws IOException 读取日志失败
     */
    @Test
    void filtersBelowConfiguredLevel() throws IOException {
        logDirectory = Files.createTempDirectory("fablecode-log-level-");
        LogConfig defaults = LogConfig.defaults(logDirectory);
        LogConfig config = new LogConfig(
                defaults.logDirectory(),
                LogLevel.WARN,
                LogLevel.INFO,
                defaults.logAcpPayload(),
                defaults.maxPayloadLogKb(),
                defaults.logUserContent(),
                defaults.jsonLines(),
                defaults.maxFileSizeMb(),
                defaults.maxRollFiles(),
                defaults.retainDays(),
                defaults.maxTotalSizeMb(),
                defaults.queueCapacity(),
                defaults.uiBufferLines(),
                defaults.stderrMaxTotalMb());
        LogSystem.initialize(config);

        AppLog.info(LogChannel.APP, "should_not_appear");
        AppLog.warn(LogChannel.APP, "should_appear");
        LogSystem.flush();
        LogSystem.shutdown();

        String appLog = readChannel("app");
        assertFalse(appLog.contains("should_not_appear"), appLog);
        assertTrue(appLog.contains("should_appear"), appLog);
    }

    /**
     * 读取指定通道当天的日志文件内容。
     *
     * @param prefix 文件名前缀
     * @return 文件内容
     * @throws IOException 读取失败
     */
    private String readChannel(String prefix) throws IOException {
        try (Stream<Path> stream = Files.list(logDirectory)) {
            Path file = stream.filter(path -> path.getFileName().toString().startsWith(prefix + "-"))
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("missing log file for " + prefix));
            return Files.readString(file);
        }
    }
}
