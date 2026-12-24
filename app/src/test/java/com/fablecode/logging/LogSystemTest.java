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
     * DEBUG 级别会输出 AppLog.debug，TRACE 仍被过滤。
     *
     * @throws IOException 读取日志失败
     */
    @Test
    void debugLevelEmitsDebugAndFiltersTrace() throws IOException {
        logDirectory = Files.createTempDirectory("fablecode-log-debug-");
        LogConfig defaults = LogConfig.defaults(logDirectory);
        LogConfig config = new LogConfig(
                defaults.logDirectory(),
                LogLevel.DEBUG,
                LogLevel.DEBUG,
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

        AppLog.debug(LogChannel.APP, "debug_visible value={0}", 7);
        AppLog.trace(LogChannel.APP, "trace_hidden");
        LogSystem.flush();
        LogSystem.shutdown();

        String appLog = readChannel("app");
        assertTrue(appLog.contains("DEBUG") && appLog.contains("debug_visible value=7"), appLog);
        assertFalse(appLog.contains("trace_hidden"), appLog);
    }

    /**
     * 关闭后的提交不会悄悄丢失，必须计入 droppedCount。
     *
     * @throws IOException 测试目录创建失败
     */
    @Test
    void countsSubmissionsAfterWriterClosed() throws IOException {
        logDirectory = Files.createTempDirectory("fablecode-log-closed-");
        AsyncLogWriter writer = new AsyncLogWriter(LogConfig.defaults(logDirectory));
        writer.close();

        writer.submit(new LogEvent(java.time.Instant.now(), LogLevel.ERROR, LogChannel.APP,
                "test", "test.logger", "after_close", null));

        assertEquals(1L, writer.droppedCount());
    }

    /**
     * 日志上下文自动附加 session / agent / request，并在作用域结束后清理。
     *
     * @throws IOException 读取日志失败
     */
    @Test
    void attachesAndRestoresThreadLogContext() throws IOException {
        logDirectory = Files.createTempDirectory("fablecode-log-context-");
        LogSystem.initialize(LogConfig.defaults(logDirectory));

        try (LogContext.Scope ignored = LogContext.open("session-1", "agent-1", "req-1")) {
            AppLog.info(LogChannel.ACP, "with_context");
            LogContext.setSessionId("session-2");
            AppLog.info(LogChannel.ACP, "updated_context");
        }
        AppLog.info(LogChannel.ACP, "without_context");
        LogSystem.flush();
        LogSystem.shutdown();

        String acpLog = readChannel("acp");
        assertTrue(acpLog.contains("[session=session-1 agent=agent-1 request=req-1]"), acpLog);
        assertTrue(acpLog.contains("[session=session-2 agent=agent-1 request=req-1]"), acpLog);
        for (String line : acpLog.split("\\R")) {
            if (line.contains("without_context")) {
                assertFalse(line.contains("session="), "退出作用域后不能残留上下文：" + line);
            }
        }
    }

    /**
     * 第三方 JUL 日志桥接到 APP 通道，应用自身日志不会被重复桥接。
     *
     * @throws IOException 读取日志失败
     */
    @Test
    void bridgesThirdPartyJulLogsWithoutRecursing() throws IOException {
        logDirectory = Files.createTempDirectory("fablecode-log-bridge-");
        LogSystem.initialize(LogConfig.defaults(logDirectory));
        java.util.logging.Handler bridge = ThirdPartyLogBridge.createHandler();
        java.util.logging.Logger third = java.util.logging.Logger.getLogger("third.party.sample");
        java.util.logging.Logger own = java.util.logging.Logger.getLogger("fablecode.sample");
        third.setUseParentHandlers(false);
        own.setUseParentHandlers(false);
        third.setLevel(java.util.logging.Level.ALL);
        own.setLevel(java.util.logging.Level.ALL);
        third.addHandler(bridge);
        own.addHandler(bridge);
        try {
            third.warning("third_party_problem token=supersecret1234");
            own.info("self_should_not_bridge");
        } finally {
            third.removeHandler(bridge);
            own.removeHandler(bridge);
        }
        LogSystem.flush();
        LogSystem.shutdown();

        String appLog = readChannel("app");
        assertTrue(appLog.contains("third_party_log logger=third.party.sample"), appLog);
        assertFalse(appLog.contains("supersecret1234"), appLog);
        assertFalse(appLog.contains("self_should_not_bridge"), appLog);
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
