package com.fablecode.acp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AcpConfigRepository;
import com.fablecode.agent.AgentProfile;
import com.fablecode.logging.LogConfig;
import com.fablecode.logging.LogSystem;
import com.fablecode.runtime.PlatformCommandResolver;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * OpenCode ACP v1 实测。
 *
 * <p>默认仅验证 {@code initialize} 与 {@code session/new}（不产生模型费用）；需要完整
 * 提示词往返时设置环境变量 {@code FABLECODE_LIVE_PROMPT=true}；question 工具真机端到端
 * （elicitation → 应答 → 收尾）时设置 {@code FABLECODE_LIVE_QUESTION=true}。未安装 {@code opencode}
 * 的开发机自动跳过，避免不同开发环境互相阻塞。</p>
 */
@Tag("live")
class OpenCodeAcpLiveTest {

    /** 实测使用的工作目录：项目根目录。 */
    private static final Path PROJECT_DIR = Path.of(System.getProperty("user.dir")).toAbsolutePath();

    /** 实测日志目录：target 下，不进入仓库。 */
    private static final Path LOG_DIR = PROJECT_DIR.resolve("target").resolve("test-logs").resolve("acp-live");

    /** 不需要工具的简单提示词，便于验证消息往返。 */
    private static final String PROMPT =
            "Reply with exactly the single word PONG. Do not use any tools.";

    /** 触发 question 工具的提示词：让 Agent 先发起结构化提问，等待答案后停止。 */
    private static final String QUESTION_PROMPT =
            "Use the question tool to ask me one question: which database should we use for the new service, "
                    + "PostgreSQL or MySQL? Wait for my answer and then stop.";

    /** 每个测试独立的临时目录。 */
    @TempDir
    Path tempDir;

    /**
     * 启动文件日志，验证 ACP 流程真实落盘。
     *
     * @throws IOException 清理旧日志失败
     */
    @BeforeAll
    static void startLogging() throws IOException {
        deleteRecursively(LOG_DIR);
        LogSystem.initialize(LogConfig.defaults(LOG_DIR));
    }

    /**
     * 关闭日志子系统。
     */
    @AfterAll
    static void stopLogging() {
        LogSystem.shutdown();
    }

    /**
     * 验证协议握手、会话创建与实际模式切换；不发送提示词、不产生模型费用。
     */
    @Test
    void initializesAndCreatesSession() throws Exception {
        AgentProfile agent = defaultAgent();
        Assumptions.assumeTrue(
                PlatformCommandResolver.findExecutable(agent.command()).isPresent(),
                "opencode CLI not found on PATH; skipping live ACP test");

        List<AcpModeState> modeUpdates = new CopyOnWriteArrayList<>();
        LinkedBlockingQueue<AcpModeState> confirmedModes = new LinkedBlockingQueue<>();
        try (AcpClient client = AcpClient.launch(agent, PROJECT_DIR, update -> {
            if ("config_option_update".equals(update.kind())) {
                AcpModeState state = AcpModeState.parse(update.update().get("configOptions"), null);
                modeUpdates.add(state);
                confirmedModes.offer(state);
            }
        })) {
            AcpInitializeResult initialize = client.initialize();
            assertEquals(1, initialize.protocolVersion(), "ACP protocol version");
            assertNotNull(initialize.agentInfo(), "agentInfo");
            assertFalse(initialize.agentInfo().name().isBlank(), "agent name");

            AcpSession session = client.newSession(PROJECT_DIR);
            assertFalse(session.sessionId().isBlank(), "sessionId");
            assertNotNull(session.configOptions(), "configOptions");
            AcpModeState initial = AcpModeState.parse(session.configOptions(), session.modes());
            assertFalse(initial.modes().isEmpty(), "OpenCode should advertise its session modes");
            String alternate = initial.modes().stream().map(mode -> mode.id())
                    .filter(id -> !id.equals(initial.current())).findFirst().orElseThrow();
            AcpModeState changed;
            AcpModeState restored;
            AcpModeState confirmed;
            try {
                changed = switchMode(client, session.sessionId(), initial, alternate);
                assertEquals(alternate, changed.current(), "agent-confirmed mode");
            } finally {
                restored = switchMode(client, session.sessionId(), initial, initial.current());
                confirmed = initial.current().equals(restored.current()) ? restored
                        : awaitMode(confirmedModes, initial.current());
            }
            Files.createDirectories(LOG_DIR);
            new ObjectMapper().writeValue(LOG_DIR.resolve("session-modes.json").toFile(),
                    Map.of("initial", initial, "changed", changed, "restored", restored,
                            "notifications", modeUpdates));
            assertEquals(initial.current(), confirmed.current(), "restored mode notification");
        }

        assertTrue(LogSystem.awaitIdle(3_000L), "log writer should drain");
        String acpLog = readNewestLog("acp");
        assertTrue(acpLog.contains("request_sent"), acpLog);
        assertTrue(acpLog.contains("method=initialize"), acpLog);
        assertTrue(acpLog.contains("response_matched"), acpLog);
        String processLog = readNewestLog("process");
        assertTrue(processLog.contains("process_started"), processLog);
    }

    /** OpenCode 的 RPC 可能返回旧快照，等待后续配置通知确认实际模式。 */
    private static AcpModeState awaitMode(LinkedBlockingQueue<AcpModeState> updates, String expected)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            AcpModeState state = updates.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
            if (state == null) break;
            if (expected.equals(state.current())) return state;
        }
        throw new AssertionError("Agent did not confirm mode: " + expected);
    }

    /** 按 Agent 声明的协议来源切换，不猜测模式或配置 ID。 */
    private static AcpModeState switchMode(AcpClient client, String sessionId, AcpModeState state, String mode) {
        if (state.configId().isEmpty()) {
            client.setMode(sessionId, mode);
            return state.withCurrent(mode);
        }
        return AcpModeState.parse(client.setConfigOption(sessionId, state.configId(), mode), null);
    }

    /**
     * 验证权限请求往返（需显式开启）。
     *
     * <p>在临时目录写入 {@code opencode.json}，把 bash 权限设为 {@code ask}，只允许
     * {@code echo permission-check}，确保真实 Agent 必须经过本客户端的审批回调。</p>
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "FABLECODE_LIVE_PERMISSION", matches = "true")
    void permissionRoundTrip() throws Exception {
        AgentProfile agent = defaultAgent();
        Assumptions.assumeTrue(
                PlatformCommandResolver.findExecutable(agent.command()).isPresent(),
                "opencode CLI not found on PATH; skipping live ACP permission test");

        Path permissionDir = tempDir.resolve("permission-project");
        writeAskBashConfig(permissionDir);

        List<AcpPermissionRequest> requests = new CopyOnWriteArrayList<>();
        AtomicBoolean allowed = new AtomicBoolean(false);
        AcpPermissionHandler handler = request -> {
            requests.add(request);
            String toolCall = request.toolCall() == null ? "" : request.toolCall().toString();
            if (toolCall.contains("permission-check")) {
                allowed.set(true);
                return request.firstOption("allow_once")
                        .map(option -> AcpPermissionDecision.select(option.optionId()))
                        .orElseGet(AcpPermissionDecision::cancelled);
            }
            return AcpPermissionHandler.denyAll().decide(request);
        };

        try (AcpClient client = AcpClient.launch(agent, permissionDir, update -> {
        }, handler)) {
            client.initialize();
            AcpSession session = client.newSession(permissionDir);
            AcpPromptResult result = client.prompt(session.sessionId(),
                    "Run the shell command `echo permission-check` and report its output. "
                            + "Do not modify any files.");
            assertNotNull(result.stopReason(), "stopReason");
        }

        assertFalse(requests.isEmpty(), "agent should request permission for a shell command");
        assertTrue(allowed.get(), "echo permission-check should be approved once");
        assertTrue(LogSystem.awaitIdle(3_000L), "log writer should drain");
        String acpLog = readNewestLog("acp");
        assertTrue(acpLog.contains("permission_request"), "permission request should be logged");
        assertTrue(acpLog.contains("permission_decision"), "permission decision should be logged");
    }

    /**
     * 验证真实会话取消：Agent 等待权限审批时发送 {@code session/cancel}，本轮应以
     * {@code cancelled} 结束（需显式开启）。
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "FABLECODE_LIVE_CANCEL", matches = "true")
    void cancelRoundTrip() throws Exception {
        AgentProfile agent = defaultAgent();
        Assumptions.assumeTrue(
                PlatformCommandResolver.findExecutable(agent.command()).isPresent(),
                "opencode CLI not found on PATH; skipping live ACP cancel test");

        Path cancelDir = tempDir.resolve("cancel-project");
        writeAskBashConfig(cancelDir);

        CountDownLatch permissionSeen = new CountDownLatch(1);
        CountDownLatch releaseHandler = new CountDownLatch(1);
        AcpPermissionHandler handler = request -> {
            permissionSeen.countDown();
            try {
                releaseHandler.await(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return request.firstOption("allow_once")
                    .map(option -> AcpPermissionDecision.select(option.optionId()))
                    .orElseGet(AcpPermissionDecision::cancelled);
        };

        try (AcpClient client = AcpClient.launch(agent, cancelDir, update -> {
        }, handler)) {
            client.initialize();
            AcpSession session = client.newSession(cancelDir);
            CompletableFuture<AcpPromptResult> prompt = CompletableFuture.supplyAsync(() ->
                    client.prompt(session.sessionId(),
                            "Run the shell command `echo cancel-check` and report its output. "
                                    + "Do not modify any files."));

            assertTrue(permissionSeen.await(30, TimeUnit.SECONDS),
                    "agent should request permission before cancel");
            client.cancel(session.sessionId());
            AcpPromptResult result = prompt.get(30, TimeUnit.SECONDS);
            assertEquals("cancelled", result.stopReason(), "cancelled turn");
            releaseHandler.countDown();
        } finally {
            releaseHandler.countDown();
        }

        assertTrue(LogSystem.awaitIdle(3_000L), "log writer should drain");
        String acpLog = readNewestLog("acp");
        assertTrue(acpLog.contains("method=session/cancel"), "cancel notification should be logged");
    }

    /**
     * 端到端验收：让 Agent 读取项目文件并解释用途，同时验证日志能定位完整往返与配置来源
     * （需显式开启）。
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "FABLECODE_LIVE_E2E", matches = "true")
    void readsProjectFileAndExplains() throws Exception {
        Path appRoot = tempDir.resolve("app-root");
        writeOpenCodeConfig(appRoot);
        AcpConfig config = new AcpConfigRepository(new ObjectMapper()).loadFromAppRoot(appRoot);
        AgentProfile agent = config.selectAgent().orElseThrow();
        Assumptions.assumeTrue(
                PlatformCommandResolver.findExecutable(agent.command()).isPresent(),
                "opencode CLI not found on PATH; skipping live ACP end-to-end test");

        AcpPermissionHandler handler = request -> {
            String toolCall = request.toolCall() == null ? "" : request.toolCall().toString();
            if (toolCall.contains("AcpClient.java") || toolCall.contains("read")) {
                return request.firstOption("allow_once")
                        .map(option -> AcpPermissionDecision.select(option.optionId()))
                        .orElseGet(AcpPermissionDecision::cancelled);
            }
            return AcpPermissionHandler.denyAll().decide(request);
        };
        List<AcpSessionUpdate> updates = new CopyOnWriteArrayList<>();
        try (AcpClient client = AcpClient.launch(agent, PROJECT_DIR, updates::add, handler)) {
            client.initialize();
            AcpSession session = client.newSession(PROJECT_DIR);
            AcpPromptResult result = client.prompt(session.sessionId(),
                    "Read the file `src/main/java/com/fablecode/acp/AcpClient.java` and explain in one sentence "
                            + "what this class is responsible for. Use your file reading tool. "
                            + "Do not modify any files.");
            assertNotNull(result.stopReason(), "stopReason");
        }

        String text = updates.stream()
                .filter(update -> "agent_message_chunk".equals(update.kind()))
                .map(update -> update.update().path("content").path("text").asText(""))
                .collect(Collectors.joining());
        assertFalse(text.isBlank(), "agent response text");
        assertTrue(text.toUpperCase(Locale.ROOT).contains("ACP"),
                "agent should explain the ACP client class but said: " + text);
        assertTrue(updates.stream().anyMatch(update -> update.kind().contains("tool_call")),
                "agent should use a tool to read the file");

        assertTrue(LogSystem.awaitIdle(3_000L), "log writer should drain");
        String acpLog = readNewestLog("acp");
        assertTrue(acpLog.contains("method=initialize"), "initialize should be logged");
        assertTrue(acpLog.contains("method=session/prompt"), "prompt should be logged");
        assertTrue(acpLog.contains("response_matched"), "round trip should be logged");
        String appLog = readNewestLog("app");
        assertTrue(appLog.contains("acp_config_loaded source=user"),
                "user config source should be logged");
    }

    /**
     * 验证一次完整的提示词往返（需显式开启）。
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "FABLECODE_LIVE_PROMPT", matches = "true")
    void promptRoundTrip() throws Exception {
        AgentProfile agent = defaultAgent();
        Assumptions.assumeTrue(
                PlatformCommandResolver.findExecutable(agent.command()).isPresent(),
                "opencode CLI not found on PATH; skipping live ACP prompt test");

        List<AcpSessionUpdate> updates = new CopyOnWriteArrayList<>();
        try (AcpClient client = AcpClient.launch(agent, PROJECT_DIR, updates::add)) {
            client.initialize();
            AcpSession session = client.newSession(PROJECT_DIR);

            AcpPromptResult result = client.prompt(session.sessionId(), PROMPT);
            assertNotNull(result.stopReason(), "stopReason");
            assertFalse(result.stopReason().isBlank(), "stopReason");

            String text = updates.stream()
                    .filter(update -> "agent_message_chunk".equals(update.kind()))
                    .map(update -> update.update().path("content").path("text").asText(""))
                    .collect(Collectors.joining());
            assertFalse(text.isBlank(), "agent response text");
            assertTrue(text.toUpperCase(Locale.ROOT).contains("PONG"),
                    "agent response should contain PONG but was: " + text);
        }

        assertTrue(LogSystem.awaitIdle(3_000L), "log writer should drain");
        assertTrue(readNewestLog("acp").contains("method=session/prompt"), "prompt should be logged");
    }

    /**
     * 端到端验收：真实 OpenCode Agent 通过 question 工具发起 elicitation 提问，客户端
     * 脚本化应答后让 Agent 收尾（需显式开启）。验证 {@code elicitation/create} → 客户端决策 →
     * accept 回传 → Agent 继续 → {@code session/prompt} 收尾的完整真机链路。
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "FABLECODE_LIVE_QUESTION", matches = "true")
    void questionRoundTrip() throws Exception {
        AgentProfile agent = defaultAgent();
        Assumptions.assumeTrue(
                PlatformCommandResolver.findExecutable(agent.command()).isPresent(),
                "opencode CLI not found on PATH; skipping live ACP question test");

        Path questionDir = tempDir.resolve("question-project");
        Files.createDirectories(questionDir);

        CountDownLatch questionSeen = new CountDownLatch(1);
        AtomicReference<AcpElicitationRequest> seenQuestion = new AtomicReference<>();
        AcpQuestionHandler questionHandler = request -> {
            seenQuestion.set(request);
            questionSeen.countDown();
            List<AcpSessionService.QuestionField> fields =
                    AcpSessionService.parseQuestionFields(request.requestedSchema());
            if (fields.isEmpty()) {
                return AcpQuestionAnswer.cancelled();
            }
            AcpSessionService.QuestionField field = fields.get(0);
            Map<String, Object> content = new LinkedHashMap<>();
            if (!field.options().isEmpty()) {
                String value = field.options().get(0).value();
                content.put(field.key(),
                        "multiselect".equalsIgnoreCase(field.type()) ? List.of(value) : value);
            } else {
                content.put(field.key(), "auto_answered");
            }
            return AcpQuestionAnswer.accepted(content);
        };

        try (AcpClient client = AcpClient.launch(agent, questionDir, update -> {
        }, AcpPermissionHandler.denyAll(), questionHandler)) {
            client.initialize();
            AcpSession session = client.newSession(questionDir);
            AcpPromptResult result = client.prompt(session.sessionId(), QUESTION_PROMPT);
            assertNotNull(result.stopReason(), "stopReason");
            assertFalse(result.stopReason().isBlank(), "stopReason");
        }

        assertTrue(questionSeen.await(90, TimeUnit.SECONDS),
                "agent should send elicitation/create through the question tool");
        AcpElicitationRequest question = seenQuestion.get();
        assertNotNull(question, "elicitation request should be captured");
        List<AcpSessionService.QuestionField> fields = AcpSessionService.parseQuestionFields(question.requestedSchema());
        assertFalse(fields.isEmpty(), "question schema should carry at least one field");
        assertFalse(question.toolCallId().isBlank(), "question should be triggered by a tool call");

        assertTrue(LogSystem.awaitIdle(3_000L), "log writer should drain");
        String acpLog = readNewestLog("acp");
        assertTrue(acpLog.contains("method=initialize"), acpLog);
        assertTrue(acpLog.contains("method=session/prompt"), acpLog);
        assertTrue(acpLog.contains("response_matched"), acpLog);
        assertTrue(acpLog.contains("method=elicitation/create"), acpLog);
        assertTrue(acpLog.contains("question_answer"), acpLog);
    }

    /**
     * 在临时应用根目录写入 {@code acp/acp.json}，用于验证用户配置来源。
     *
     * @param appRoot 应用根目录
     * @throws IOException 写入失败
     */
    private static void writeOpenCodeConfig(Path appRoot) throws IOException {
        Path acpDirectory = appRoot.resolve("acp");
        Files.createDirectories(acpDirectory);
        Files.writeString(acpDirectory.resolve("acp.json"), """
                {
                  "version": 1,
                  "defaultAgent": "opencode",
                  "agents": [
                    {
                      "id": "opencode",
                      "displayName": "OpenCode",
                      "command": "opencode",
                      "args": ["acp"],
                      "enabled": true,
                      "env": {}
                    }
                  ]
                }
                """);
    }

    /**
     * 在临时项目写入 ``opencode.json``，把所有 bash 命令设为需要审批。
     *
     * @param directory 项目目录
     * @throws IOException 写入失败
     */
    private static void writeAskBashConfig(Path directory) throws IOException {
        Files.createDirectories(directory);
        Files.writeString(directory.resolve("opencode.json"), """
                {
                  "$schema": "https://opencode.ai/config.json",
                  "permission": {
                    "bash": {
                      "*": "ask"
                    }
                  }
                }
                """);
    }

    /**
     * 读取指定通道最新的非滚动日志文件。
     *
     * @param prefix 文件名前缀
     * @return 文件内容
     * @throws IOException 读取失败
     */
    private static String readNewestLog(String prefix) throws IOException {
        try (Stream<Path> stream = Files.list(LOG_DIR)) {
            Path file = stream.filter(path -> {
                        String name = path.getFileName().toString();
                        return name.startsWith(prefix + "-") && name.endsWith(".log");
                    })
                    .max(Comparator.comparingLong(OpenCodeAcpLiveTest::lastModified))
                    .orElseThrow(() -> new IllegalStateException("missing log file for " + prefix));
            return Files.readString(file);
        }
    }

    /**
     * 获取文件最后修改时间。
     *
     * @param path 文件
     * @return 毫秒时间戳
     */
    private static long lastModified(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException e) {
            return 0L;
        }
    }

    /**
     * 递归删除旧日志目录。
     *
     * @param directory 目录
     * @throws IOException 删除失败
     */
    private static void deleteRecursively(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (Stream<Path> stream = Files.walk(directory)) {
            List<Path> paths = stream.sorted((left, right) -> right.compareTo(left))
                    .collect(Collectors.toList());
            for (Path path : paths) {
                Files.deleteIfExists(path);
            }
        }
    }

    /**
     * 实测用的 OpenCode Agent 定义（测试夹具，不再依赖已删除的内置配置）。
     *
     * @return 默认 Agent 配置
     */
    private static AgentProfile defaultAgent() {
        return new AgentProfile("opencode", "OpenCode", "opencode",
                List.of("acp"), true, Map.of());
    }
}
