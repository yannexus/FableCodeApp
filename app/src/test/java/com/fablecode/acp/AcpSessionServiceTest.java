package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AgentProfile;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.session.SessionMode;
import com.fablecode.session.SessionThoughtLevel;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话服务的往返测试：用内存管道充当 ACP 对端，不启动真实 Agent 子进程。
 *
 * <p>
 * 覆盖阶段 B 第 1 项的三条闭环：启动 → 流式文本 → 完成；取消只给一个终态；无可用 Agent 时失败。
 * </p>
 */
@Timeout(20)
class AcpSessionServiceTest {

    /** JSON 解析器。 */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 单个用例的临时目录：会话级选择存储写到这里，不污染真实 app home。 */
    @TempDir
    Path tempDir;

    /** 收集服务事件。 */
    private final BlockingQueue<AcpSessionService.Event> events = new LinkedBlockingQueue<>();

    /** 假 Agent → 客户端。 */
    private PipedOutputStream agentToClient;

    /** 客户端 → 假 Agent 的读取端。 */
    private PipedInputStream clientToAgent;

    /** 客户端 → 假 Agent 的写入端（交给 AcpConnection 作 stdin）。 */
    private PipedOutputStream clientOutput;

    /** 假 Agent 读请求。 */
    private BufferedReader agentReader;

    /** 内存 ACP 连接。 */
    private AcpConnection connection;

    /** 被测服务。 */
    private AcpSessionService service;

    /**
     * 关闭服务（连带关闭连接）。
     */
    @AfterEach
    void tearDown() {
        if (service != null) {
            service.close();
        } else if (connection != null) {
            connection.close();
        }
    }

    /**
     * 一次完整往返：initialize → session/new → session/prompt，中间推两段流式文本。
     *
     * @throws Exception 读写失败
     */
    @Test
    void preparesModelsBeforePromptAndWritesSelection() throws Exception {
        startConnection();
        newService();
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[{\"id\":\"model\",\"options\":[{\"value\":\"a\"},{\"value\":\"b\"}],\"currentValue\":\"a\"}]}");
        assertEquals(new AcpSessionService.Event.Models(List.of("a", "b"), "a"), take());
        assertNull(events.poll(100, TimeUnit.MILLISECONDS), "preload should not emit Started or a terminal chat state");
        service.prepareAgent("");
        assertEquals(new AcpSessionService.Event.Models(List.of("a", "b"), "a"), take(),
                "re-selecting should reuse the empty session instead of creating a new one");
        service.selectModel("b");
        JsonNode change = request("session/set_config_option");
        assertEquals("s1", change.path("params").path("sessionId").asText());
        assertEquals("model", change.path("params").path("configId").asText());
        assertEquals("b", change.path("params").path("value").asText());
        respond(change, "{\"configOptions\":[{\"id\":\"model\",\"options\":[{\"value\":\"a\"},{\"value\":\"b\"}],\"currentValue\":\"b\"}]}");
        assertEquals(new AcpSessionService.Event.Models(List.of("a", "b"), "b"), take());
        service.send("hello");
        JsonNode prompt = request("session/prompt");
        assertEquals("s1", prompt.path("params").path("sessionId").asText());
        respond(prompt, "{\"stopReason\":\"end_turn\"}");
        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Completed("end_turn"), take());
    }

    /**
     * 首次使用即被 auth_required 挡住：保留连接、发出登录事件；authenticate 成功后自动重发提示词。
     *
     * @throws Exception 读写失败
     */
    @Test
    void authRequiredOnPromptRetriesAfterAuthenticate() throws Exception {
        startConnection();
        newService();
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{},\"authMethods\":[{\"id\":\"chat-gpt\",\"name\":\"ChatGPT\"}]}");
        // prepare 阶段 session/new 就被挡：模型列表回落为空并立即发出 AuthRequired（用户无需先发消息）；连接保留。
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request("session/new").path("id").asLong()
                + ",\"error\":{\"code\":-32000,\"message\":\"Authentication required\","
                + "\"data\":{\"authMethods\":[{\"id\":\"api-key\",\"name\":\"API key\"}]}}}");
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());
        assertTrue(take() instanceof AcpSessionService.Event.AuthRequired);

        // 用户仍发提示词：同一连接再次 session/new，仍被挡住 → 再次 AuthRequired。
        service.send("hello");
        JsonNode create = request("session/new");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + create.path("id").asLong()
                + ",\"error\":{\"code\":-32000,\"message\":\"Authentication required\","
                + "\"data\":{\"authMethods\":[{\"id\":\"api-key\",\"name\":\"API key\"}]}}}");
        AcpSessionService.Event.AuthRequired required =
                (AcpSessionService.Event.AuthRequired) take();
        assertEquals("api-key", required.methods().get(0).id());
        assertEquals("API key", required.methods().get(0).name());
        assertTrue(required.detail().contains("Authentication required"));
        assertEquals("api-key", service.authMethods().get(0).id());

        // 登录：同一个连接上发 authenticate；成功后自动重试 session/new 与 session/prompt。
        service.authenticate("api-key");
        JsonNode authRequest = request("authenticate");
        assertEquals("api-key", authRequest.path("params").path("methodId").asText());
        respond(authRequest, "{}");

        assertEquals(new AcpSessionService.Event.Authenticated(AcpSessionService.AuthResume.PROMPT), take());
        respond(request("session/new"), "{\"sessionId\":\"s1\"}");
        JsonNode prompt = request("session/prompt");
        assertEquals("s1", prompt.path("params").path("sessionId").asText());
        respond(prompt, "{\"stopReason\":\"end_turn\"}");
        assertTrue(take() instanceof AcpSessionService.Event.Models);
        assertEquals(new AcpSessionService.Event.Completed("end_turn"), take());
    }

    /**
     * 非终端型 authenticate 失败：发出 AuthFailed，连接与待重试提示词仍保留。
     *
     * @throws Exception 读写失败
     */
    @Test
    void authenticateFailureEmitsAuthFailedAndKeepsPendingPrompt() throws Exception {
        startConnection();
        newService();
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request("session/new").path("id").asLong()
                + ",\"error\":{\"code\":-32000,\"message\":\"login first\","
                + "\"data\":{\"authMethods\":[{\"id\":\"chat-gpt\",\"name\":\"ChatGPT\"}]}}}");
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());
        assertTrue(take() instanceof AcpSessionService.Event.AuthRequired);
        service.send("hello");
        JsonNode create = request("session/new");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + create.path("id").asLong()
                + ",\"error\":{\"code\":-32000,\"message\":\"login first\","
                + "\"data\":{\"authMethods\":[{\"id\":\"chat-gpt\",\"name\":\"ChatGPT\"}]}}}");
        assertTrue(take() instanceof AcpSessionService.Event.AuthRequired);

        service.authenticate("chat-gpt");
        JsonNode authRequest = request("authenticate");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + authRequest.path("id").asLong()
                + ",\"error\":{\"code\":-32603,\"message\":\"browser closed\"}}");
        AcpSessionService.Event.AuthFailed failed = (AcpSessionService.Event.AuthFailed) take();
        assertTrue(failed.detail().contains("browser closed"));

        // 再次尝试登录成功后仍会续跑原提示词。
        service.authenticate("chat-gpt");
        respond(request("authenticate"), "{}");
        assertEquals(new AcpSessionService.Event.Authenticated(AcpSessionService.AuthResume.PROMPT), take());
        respond(request("session/new"), "{\"sessionId\":\"s1\"}");
        JsonNode prompt = request("session/prompt");
        respond(prompt, "{\"stopReason\":\"end_turn\"}");
        assertTrue(take() instanceof AcpSessionService.Event.Models);
        assertEquals(new AcpSessionService.Event.Completed("end_turn"), take());
    }

    /**
     * 恢复历史会话时被 auth_required 挡住：登录成功后自动重试 session/load。
     *
     * @throws Exception 读写失败
     */
    @Test
    void restoreAuthRequiredRetriesAfterAuthenticate() throws Exception {
        startConnection();
        newService();

        service.restore("sess_old");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{\"loadSession\":true},"
                + "\"authMethods\":[{\"id\":\"chat-gpt\",\"name\":\"ChatGPT\"}]}");
        JsonNode load = request("session/load");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + load.path("id").asLong()
                + ",\"error\":{\"code\":-32000,\"message\":\"login first\","
                + "\"data\":{\"authMethods\":[{\"id\":\"chat-gpt\",\"name\":\"ChatGPT\"}]}}}");
        AcpSessionService.Event.AuthRequired required =
                (AcpSessionService.Event.AuthRequired) take();
        assertEquals("chat-gpt", required.methods().get(0).id());
        assertTrue(required.detail().contains("login first"));

        service.authenticate("chat-gpt");
        respond(request("authenticate"), "{}");
        assertEquals(new AcpSessionService.Event.Authenticated(AcpSessionService.AuthResume.RESTORE), take());

        JsonNode retried = request("session/load");
        assertEquals("sess_old", retried.path("params").path("sessionId").asText());
        respond(retried, "{\"configOptions\":[]}");
        AcpSessionService.Event event = take();
        for (int i = 0; i < 6 && !(event instanceof AcpSessionService.Event.HistoryLoaded
                || event instanceof AcpSessionService.Event.Failed); i++) {
            event = take();
        }
        assertTrue(event instanceof AcpSessionService.Event.HistoryLoaded,
                "restore should complete after re-login, got " + event);
    }

/**
     * 准备阶段（模型列表加载）即检测到未登录：直接发 AuthRequired；登录后自动重跑准备并加载模型。
     *
     * @throws Exception 读写失败
     */
    @Test
    void authRequiredDetectedDuringPrepareAndResumesAfterAuthenticate() throws Exception {
        startConnection();
        newService();
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{},\"authMethods\":[{\"id\":\"chat-gpt\",\"name\":\"ChatGPT\"}]}");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request("session/new").path("id").asLong()
                + ",\"error\":{\"code\":-32000,\"message\":\"login first\","
                + "\"data\":{\"authMethods\":[{\"id\":\"chat-gpt\",\"name\":\"ChatGPT\"}]}}}");
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());
        AcpSessionService.Event.AuthRequired required =
                (AcpSessionService.Event.AuthRequired) take();
        assertEquals("chat-gpt", required.methods().get(0).id());

        // 登录后自动重新准备：同一连接创建会话并发布模型列表。
        service.authenticate("chat-gpt");
        respond(request("authenticate"), "{}");
        assertEquals(new AcpSessionService.Event.Authenticated(AcpSessionService.AuthResume.PREPARE), take());
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[{\"id\":\"model\","
                + "\"type\":\"select\",\"options\":[{\"value\":\"m1\"}],\"currentValue\":\"m1\"}]}");
        assertEquals(new AcpSessionService.Event.Models(List.of("m1"), "m1"), take());

        // 之后发送提示词直接复用已有会话，且补发 Started。
        service.send("hello");
        JsonNode prompt = request("session/prompt");
        assertEquals("s1", prompt.path("params").path("sessionId").asText());
        respond(prompt, "{\"stopReason\":\"end_turn\"}");
        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Completed("end_turn"), take());
    }

/**
     * 终端型登录成功：丢弃旧连接、重新 initialize / session/new，并续跑被挡提示词。
     *
     * @throws Exception 读写失败
     */
    @Test
    void terminalAuthCompleteReconnectsAndRetriesPrompt() throws Exception {
        startConnection();
        AcpConfig config = new AcpConfig(1, "test", List.of(
                new AgentProfile("test", "Test Agent", "java", List.of(), true, Map.of())));
        int[] created = {0};
        java.util.concurrent.CountDownLatch reconnected = new java.util.concurrent.CountDownLatch(1);
        service = new AcpSessionService(events::add, () -> config,
                Path.of(".").toAbsolutePath().normalize(),
                (profile, cwd, updates, permissions, questions, stderr) -> {
                    if (created[0]++ > 0) {
                        try {
                            tearDownPipes();
                            startConnection();
                        } catch (IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                        reconnected.countDown();
                    }
                    AcpClient client = new AcpClient(null, connection, updates, permissions, questions);
                    connection.start();
                    return client;
                }, false, EffortMemory.NONE, ModeMemory.NONE, null);
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request("session/new").path("id").asLong()
                + ",\"error\":{\"code\":-32000,\"message\":\"login first\","
                + "\"data\":{\"authMethods\":[{\"id\":\"opencode-login\",\"type\":\"terminal\","
                + "\"name\":\"Login\",\"args\":[\"--login\"],\"env\":{\"LOGIN_MODE\":\"1\"}}]}}}");
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());
        assertTrue(take() instanceof AcpSessionService.Event.AuthRequired);
        service.send("hello");
        JsonNode create = request("session/new");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + create.path("id").asLong()
                + ",\"error\":{\"code\":-32000,\"message\":\"login first\","
                + "\"data\":{\"authMethods\":[{\"id\":\"opencode-login\",\"type\":\"terminal\","
                + "\"name\":\"Login\",\"args\":[\"--login\"],\"env\":{\"LOGIN_MODE\":\"1\"}}]}}}");
        AcpSessionService.Event.AuthRequired required =
                (AcpSessionService.Event.AuthRequired) take();
        assertTrue(required.methods().get(0).terminal());
        assertEquals(List.of("--login"), required.methods().get(0).args());
        assertEquals(Map.of("LOGIN_MODE", "1"), required.methods().get(0).env());

        AcpSessionService.TerminalAuthSpec spec = service.terminalAuthSpec(required.methods().get(0));
        assertNotNull(spec);
        assertTrue(spec.command().contains("--login"), "terminal args must follow agent args: " + spec.command());
        assertEquals("1", spec.environment().get("LOGIN_MODE"));

        service.completeTerminalAuth();
        assertEquals(new AcpSessionService.Event.Authenticated(AcpSessionService.AuthResume.PROMPT), take());
        assertTrue(reconnected.await(5, TimeUnit.SECONDS), "terminal login must reconnect with a fresh client");
        // 新连接重新握手、建会话并重发提示词。
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s2\"}");
        JsonNode prompt = request("session/prompt");
        assertEquals("s2", prompt.path("params").path("sessionId").asText());
        respond(prompt, "{\"stopReason\":\"end_turn\"}");
        AcpSessionService.Event last = take();
        for (int i = 0; i < 4 && !(last instanceof AcpSessionService.Event.Completed); i++) {
            last = take();
        }
        assertEquals(new AcpSessionService.Event.Completed("end_turn"), last);
    }

    /**
     * 终端型登录成功（准备阶段被挡）：重连后重新 session/new 并发布模型列表。
     *
     * @throws Exception 读写失败
     */
    @Test
    void terminalAuthCompleteReconnectsAndRetriesPrepare() throws Exception {
        startConnection();
        AcpConfig config = new AcpConfig(1, "test", List.of(
                new AgentProfile("test", "Test Agent", "java", List.of(), true, Map.of())));
        int[] created = {0};
        java.util.concurrent.CountDownLatch reconnected = new java.util.concurrent.CountDownLatch(1);
        service = new AcpSessionService(events::add, () -> config,
                Path.of(".").toAbsolutePath().normalize(),
                (profile, cwd, updates, permissions, questions, stderr) -> {
                    if (created[0]++ > 0) {
                        try {
                            tearDownPipes();
                            startConnection();
                        } catch (IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                        reconnected.countDown();
                    }
                    AcpClient client = new AcpClient(null, connection, updates, permissions, questions);
                    connection.start();
                    return client;
                }, false, EffortMemory.NONE, ModeMemory.NONE, null);
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request("session/new").path("id").asLong()
                + ",\"error\":{\"code\":-32000,\"message\":\"login first\","
                + "\"data\":{\"authMethods\":[{\"id\":\"doubao-login\",\"type\":\"terminal\","
                + "\"name\":\"Login with Doubao\",\"args\":[\"login\"]}]}}}");
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());
        assertTrue(take() instanceof AcpSessionService.Event.AuthRequired);

        service.completeTerminalAuth();
        assertEquals(new AcpSessionService.Event.Authenticated(AcpSessionService.AuthResume.PREPARE), take());
        assertTrue(reconnected.await(5, TimeUnit.SECONDS), "terminal login must reconnect with a fresh client");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s2\",\"configOptions\":["
                + "{\"id\":\"model\",\"type\":\"select\",\"currentValue\":\"m1\","
                + "\"options\":[{\"value\":\"m1\"}]}]}");
        assertEquals(new AcpSessionService.Event.Models(List.of("m1"), "m1"), take());
    }

    /**
     * 终端型登录成功（恢复阶段被挡）：重连后重新 session/load 并发布模型列表。
     *
     * @throws Exception 读写失败
     */
    @Test
    void terminalAuthCompleteReconnectsAndRetriesRestore() throws Exception {
        startConnection();
        AcpConfig config = new AcpConfig(1, "test", List.of(
                new AgentProfile("test", "Test Agent", "java", List.of(), true, Map.of())));
        int[] created = {0};
        java.util.concurrent.CountDownLatch reconnected = new java.util.concurrent.CountDownLatch(1);
        service = new AcpSessionService(events::add, () -> config,
                Path.of(".").toAbsolutePath().normalize(),
                (profile, cwd, updates, permissions, questions, stderr) -> {
                    if (created[0]++ > 0) {
                        try {
                            tearDownPipes();
                            startConnection();
                        } catch (IOException e) {
                            throw new java.io.UncheckedIOException(e);
                        }
                        reconnected.countDown();
                    }
                    AcpClient client = new AcpClient(null, connection, updates, permissions, questions);
                    connection.start();
                    return client;
                }, false, EffortMemory.NONE, ModeMemory.NONE, null);
        service.restore("sess_old");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{\"loadSession\":true}}");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request("session/load").path("id").asLong()
                + ",\"error\":{\"code\":-32000,\"message\":\"login first\","
                + "\"data\":{\"authMethods\":[{\"id\":\"doubao-login\",\"type\":\"terminal\","
                + "\"name\":\"Login with Doubao\",\"args\":[\"login\"]}]}}}");
        assertTrue(take() instanceof AcpSessionService.Event.AuthRequired);

        service.completeTerminalAuth();
        assertEquals(new AcpSessionService.Event.Authenticated(AcpSessionService.AuthResume.RESTORE), take());
        assertTrue(reconnected.await(5, TimeUnit.SECONDS), "terminal login must reconnect with a fresh client");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{\"loadSession\":true}}");
        respond(request("session/load"), "{\"configOptions\":["
                + "{\"id\":\"model\",\"type\":\"select\",\"currentValue\":\"m1\","
                + "\"options\":[{\"value\":\"m1\"}]}]}");
        List<AcpSessionService.Event> seen = new ArrayList<>();
        AcpSessionService.Event last = take();
        seen.add(last);
        for (int i = 0; i < 6 && !(last instanceof AcpSessionService.Event.HistoryLoaded); i++) {
            last = take();
            seen.add(last);
        }
        assertTrue(seen.contains(new AcpSessionService.Event.Models(List.of("m1"), "m1")),
                "restore after terminal login must publish models: " + seen);
        assertTrue(last instanceof AcpSessionService.Event.HistoryLoaded,
                "restore after terminal login must finish: " + seen);
    }

    /** 关闭本用例创建的管道（终端登录重连测试用）。 */
    private void tearDownPipes() throws IOException {
        if (agentToClient != null) agentToClient.close();
        if (clientToAgent != null) clientToAgent.close();
        if (clientOutput != null) clientOutput.close();
    }

    /**
     * 无 id 的 Parse error 丢弃了 prompt 报文时自动重发一次。
     *
     * @throws Exception 读写失败
     */
    @Test
    void retriesPromptOnceWhenAgentReportsParseError() throws Exception {
        startConnection();
        newService();
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\"}");
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());

        service.send("hello");
        request("session/prompt");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":null,\"error\":{\"code\":-32700,\"message\":\"Parse error\"}}");

        JsonNode retried = request("session/prompt");
        assertEquals("s1", retried.path("params").path("sessionId").asText());
        respond(retried, "{\"stopReason\":\"end_turn\"}");

        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Completed("end_turn"), take());
    }

    /**
     * 已经收到本轮 session/update 时不重发，避免重复提交已开始的回合。
     *
     * @throws Exception 读写失败
     */
    @Test
    void doesNotRetryPromptAfterRoundAlreadyProducedUpdates() throws Exception {
        startConnection();
        newService();
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\"}");
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());

        service.send("hello");
        request("session/prompt");
        notifyChunk("working");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":null,\"error\":{\"code\":-32700,\"message\":\"Parse error\"}}");

        List<AcpSessionService.Event> seen = new ArrayList<>();
        boolean failed = false;
        while (!failed) {
            AcpSessionService.Event event = take();
            seen.add(event);
            failed = event instanceof AcpSessionService.Event.Failed;
        }
        assertTrue(seen.stream().anyMatch(event -> event instanceof AcpSessionService.Event.TextChunk),
                "the streamed text must still reach the UI: " + seen);
        assertTrue(seen.get(seen.size() - 1) instanceof AcpSessionService.Event.Failed);

        Thread.sleep(300L);
        assertTrue(!agentReader.ready(), "prompt must not be resent once the round already produced updates");
    }

    /** 输入器模式来自 category=mode，切换使用真实配置 ID，拒绝时回填确认值。 */
    @Test
    void preparesAgentModesAndWritesConfigSelection() throws Exception {
        startConnection();
        newService();
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":" + modeConfig("review") + "}");
        var initial = (AcpSessionService.Event.Models) take();
        assertEquals(List.of(new SessionMode("review", "Review", "Review before editing"),
                new SessionMode("implement", "Implement", "Make changes")), initial.modes());
        assertEquals("review", initial.currentMode());

        service.selectMode("implement");
        JsonNode change = request("session/set_config_option");
        assertEquals("s1", change.at("/params/sessionId").asText());
        assertEquals("team-mode", change.at("/params/configId").asText());
        assertEquals("implement", change.at("/params/value").asText());
        respond(change, "{\"configOptions\":" + modeConfig("implement") + "}");
        assertEquals("implement", ((AcpSessionService.Event.Models) take()).currentMode());

        service.selectMode("review");
        JsonNode denied = request("session/set_config_option");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + denied.path("id")
                + ",\"error\":{\"code\":-32602,\"message\":\"Mode unavailable\"}}");
        assertEquals("implement", ((AcpSessionService.Event.Models) take()).currentMode());
        assertEquals(new AcpSessionService.Event.ModeChangeFailed(), take());
    }

    /** 旧 Agent 的 availableModes 通过 session/set_mode 切换，并接受主动模式通知。 */
    @Test
    void legacyModesUseSetModeAndFollowAgentNotifications() throws Exception {
        startConnection();
        newService();
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"modes\":{\"currentModeId\":\"plan\","
                + "\"availableModes\":[{\"id\":\"plan\",\"name\":\"Plan\"},{\"id\":\"build\",\"name\":\"Build\"}]}}");
        assertEquals("plan", ((AcpSessionService.Event.Models) take()).currentMode());
        service.selectMode("build");
        JsonNode change = request("session/set_mode");
        assertEquals("build", change.at("/params/modeId").asText());
        respond(change, "{}");
        assertEquals("build", ((AcpSessionService.Event.Models) take()).currentMode());
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"s1\","
                + "\"update\":{\"sessionUpdate\":\"current_mode_update\",\"currentModeId\":\"plan\"}}}");
        assertEquals("plan", ((AcpSessionService.Event.Models) take()).currentMode());
    }

    /** 完整配置通知替换模式列表；空列表清除控件，其他会话的通知不得污染当前值。 */
    @Test
    void configModeUpdatesReplaceDeclaredChoices() throws Exception {
        startConnection();
        newService();
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":" + modeConfig("review") + "}");
        take();
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"other\","
                + "\"update\":{\"sessionUpdate\":\"config_option_update\",\"configOptions\":[]}}}");
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"s1\","
                + "\"update\":{\"sessionUpdate\":\"config_option_update\",\"configOptions\":" + modeConfig("implement") + "}}}");
        assertEquals("implement", ((AcpSessionService.Event.Models) take()).currentMode());
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"s1\","
                + "\"update\":{\"sessionUpdate\":\"config_option_update\",\"configOptions\":[]}}}");
        assertTrue(((AcpSessionService.Event.Models) take()).modes().isEmpty());
    }

    /** {@code usage_update} 透传为上下文用量事件；窗口未知时不下发。 */
    @Test
    void reportsContextUsageFromUsageUpdate() throws Exception {
        startConnection();
        newService();
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\"}");
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());

        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"s1\","
                + "\"update\":{\"sessionUpdate\":\"usage_update\",\"used\":53000,\"size\":200000,"
                + "\"cost\":{\"amount\":0.045,\"currency\":\"USD\"}}}}");
        assertEquals(new AcpSessionService.Event.Usage(53_000, 200_000), take());

        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"s1\","
                + "\"update\":{\"sessionUpdate\":\"usage_update\",\"used\":120,\"size\":0}}}");
        assertNull(events.poll(100, TimeUnit.MILLISECONDS), "unknown window size should be ignored");
    }

    /** {@code available_commands_update} 整表替换命令列表；空数组清空，其他会话的通知不得混入。 */
    @Test
    void reportsAvailableCommandsWithWholeListReplacement() throws Exception {
        startConnection();
        newService();
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\"}");
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());

        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"s1\","
                + "\"update\":{\"sessionUpdate\":\"available_commands_update\",\"availableCommands\":["
                + "{\"name\":\"compact\",\"description\":\"Compress the conversation\"},"
                + "{\"name\":\"init\",\"description\":\"Create AGENTS.md\","
                + "\"input\":{\"hint\":\"directory\"}}]}}}");
        assertEquals(new AcpSessionService.Event.Commands(List.of(
                new AcpSessionService.SessionCommand("compact", "Compress the conversation", ""),
                new AcpSessionService.SessionCommand("init", "Create AGENTS.md", "directory"))), take());

        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"other\","
                + "\"update\":{\"sessionUpdate\":\"available_commands_update\",\"availableCommands\":["
                + "{\"name\":\"leak\",\"description\":\"\"}]}}}");
        assertNull(events.poll(100, TimeUnit.MILLISECONDS), "other sessions must not leak commands");

        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"s1\","
                + "\"update\":{\"sessionUpdate\":\"available_commands_update\",\"availableCommands\":[]}}}");
        assertEquals(new AcpSessionService.Event.Commands(List.of()), take());
    }

    /**
     * 命令通知先于 {@code session/new} 的响应处理时也不能丢。
     *
     * <p>OpenCode 在响应之后立刻发 {@code available_commands_update}，而该通知由读线程
     * 直接分发，{@code sessionId} 却要等 worker 拿到响应后才发布；真实运行时通知几乎
     * 总是先到。按会话过滤必须容忍「会话 id 尚未落库」的窗口。</p>
     *
     * @throws Exception 读写失败
     */
    @Test
    void reportsAvailableCommandsBeforeSessionIdIsPublished() throws Exception {
        startConnection();
        newService();
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        JsonNode create = request("session/new");
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"s1\","
                + "\"update\":{\"sessionUpdate\":\"available_commands_update\",\"availableCommands\":["
                + "{\"name\":\"compact\",\"description\":\"Compact the session\"}]}}}");
        respond(create, "{\"sessionId\":\"s1\"}");
        assertEquals(new AcpSessionService.Event.Commands(List.of(
                new AcpSessionService.SessionCommand("compact", "Compact the session", ""))), take());
    }

    /**
     * doubao 形态：权限档只在旧版 {@code modes} 里声明一次，config_options 里没有它。
     *
     * <p>
     * 这类 Agent 每次改模型 / 思考强度 / {@code _permissions} 都会发
     * {@code config_option_update}，报文里不再带 mode 项。不能把权限列表当「Agent 撤回了
     * 声明」清掉，否则 chip 立刻消失，用户的选择也记不下来（真机 2026-12-10 复现）。
     * </p>
     *
     * @throws Exception 读写失败
     */
    @Test
    void legacyModeListSurvivesConfigOnlyUpdates() throws Exception {
        startConnection();
        Map<String, com.fablecode.session.SessionSelection> selections = new java.util.HashMap<>();
        newService(EffortMemory.NONE, ModeMemory.NONE, memory(selections));
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"1\"," + doubaoModes("default")
                + ",\"configOptions\":" + doubaoOptions("ask_always") + "}");
        AcpSessionService.Event.Models initial = (AcpSessionService.Event.Models) take();
        assertEquals(4, initial.modes().size());
        assertEquals("default", initial.currentMode());

        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"1\","
                + "\"update\":{\"sessionUpdate\":\"config_option_update\",\"configOptions\":"
                + doubaoOptions("ask_risky") + "}}}");
        AcpSessionService.Event.Models unchanged = (AcpSessionService.Event.Models) take();
        assertEquals(4, unchanged.modes().size(), "增量更新不能清掉旧版声明的权限档");
        assertEquals("default", unchanged.currentMode());

        service.selectMode("bypass_permissions");
        JsonNode change = request("session/set_mode");
        assertEquals("1", change.at("/params/sessionId").asText());
        assertEquals("bypass_permissions", change.at("/params/modeId").asText());
        // 真机顺序：current_mode_update → config_option_update → 响应。
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"1\","
                + "\"update\":{\"sessionUpdate\":\"current_mode_update\",\"currentModeId\":\"bypass_permissions\"}}}");
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"1\","
                + "\"update\":{\"sessionUpdate\":\"config_option_update\",\"configOptions\":"
                + doubaoOptions("always_allow") + "}}}");
        respond(change, "{}");

        AcpSessionService.Event.Models changed = null;
        AcpSessionService.Event event;
        do {
            event = take();
            if (event instanceof AcpSessionService.Event.Models models) {
                changed = models;
            }
        } while (changed == null || !"bypass_permissions".equals(changed.currentMode()));
        assertEquals(4, changed.modes().size());

        com.fablecode.session.SessionSelection saved = selections.get("1");
        for (int i = 0; i < 100 && (saved == null || !"bypass_permissions".equals(saved.mode())); i++) {
            Thread.sleep(20L);
            saved = selections.get("1");
        }
        assertNotNull(saved, "切换确认后应写下会话选择");
        assertEquals("bypass_permissions", saved.mode());
        assertEquals(4, saved.modes().size());
    }

    /**
     * 恢复历史会话时按会话自己的记录补写旧版权限档（{@code session/set_mode}）。
     *
     * <p>
     * 这类 Agent 的列表不在 configOptions 里，配置项补写路径看不到它；不补写就只能
     * 停在 Agent 加载回放时的默认档上。
     * </p>
     *
     * @throws Exception 读写失败
     */
    @Test
    void restoresLegacyModeFromSessionSelection() throws Exception {
        startConnection();
        Map<String, com.fablecode.session.SessionSelection> selections = new java.util.HashMap<>();
        selections.put("sess_old", new com.fablecode.session.SessionSelection(
                "9", List.of("9"), "low",
                List.of(new com.fablecode.session.SessionThoughtLevel("low", "Low", "")),
                "bypass_permissions",
                List.of(new SessionMode("default", "Always ask", ""),
                        new SessionMode("auto", "Ask when risky", ""),
                        new SessionMode("bypass_permissions", "Allow all", ""),
                        new SessionMode("plan", "Plan", ""))));
        newService(EffortMemory.NONE, ModeMemory.NONE, memory(selections));

        service.restore("sess_old");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{\"loadSession\":true}}");
        respond(request("session/load"), "{\"sessionId\":\"sess_old\"," + doubaoModes("default")
                + ",\"configOptions\":" + doubaoOptions("ask_always") + "}");

        JsonNode change = request("session/set_mode");
        assertEquals("sess_old", change.at("/params/sessionId").asText());
        assertEquals("bypass_permissions", change.at("/params/modeId").asText());
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"sess_old\","
                + "\"update\":{\"sessionUpdate\":\"current_mode_update\",\"currentModeId\":\"bypass_permissions\"}}}");
        respond(change, "{}");

        AcpSessionService.Event.Models models = null;
        AcpSessionService.Event event;
        do {
            event = take();
            if (event instanceof AcpSessionService.Event.Models value) {
                models = value;
            }
        } while (!(event instanceof AcpSessionService.Event.HistoryLoaded));
        assertNotNull(models, "restore should publish models");
        assertEquals("bypass_permissions", models.currentMode());
        assertEquals(4, models.modes().size());
    }

    /** doubao 四档权限：只在旧版 modes 里声明，包含 Plan。 */
    private static String doubaoModes(String current) {
        return "\"modes\":{\"currentModeId\":\"" + current + "\",\"availableModes\":["
                + "{\"id\":\"default\",\"name\":\"Always ask\"},"
                + "{\"id\":\"auto\",\"name\":\"Ask when risky\"},"
                + "{\"id\":\"bypass_permissions\",\"name\":\"Allow all\"},"
                + "{\"id\":\"plan\",\"name\":\"Plan\"}]}";
    }

    /** doubao 的 configOptions：权限是 {@code _permissions}，没有 category=mode 的选项。 */
    private static String doubaoOptions(String permissions) {
        return "[{\"id\":\"_permissions\",\"type\":\"select\",\"currentValue\":\"" + permissions + "\","
                + "\"options\":[{\"value\":\"ask_always\",\"name\":\"Always ask\"},"
                + "{\"value\":\"ask_risky\",\"name\":\"Ask when risky\"},"
                + "{\"value\":\"always_allow\",\"name\":\"Allow all\"}]},"
                + "{\"id\":\"model\",\"category\":\"model\",\"type\":\"select\",\"currentValue\":\"9\","
                + "\"options\":[{\"value\":\"9\",\"name\":\"Auto\"}]},"
                + "{\"id\":\"effort\",\"category\":\"thought_level\",\"type\":\"select\","
                + "\"currentValue\":\"low\",\"options\":[{\"value\":\"low\",\"name\":\"Low\"}]}]";
    }

    /** 模拟 Agent 的自定义模式列表，ID 不采用客户端原四档名称。 */
    private static String modeConfig(String current) {
        return "[{\"id\":\"team-mode\",\"name\":\"Team mode\",\"category\":\"mode\",\"type\":\"select\","
                + "\"currentValue\":\"" + current + "\",\"options\":["
                + "{\"value\":\"review\",\"name\":\"Review\",\"description\":\"Review before editing\"},"
                + "{\"value\":\"implement\",\"name\":\"Implement\",\"description\":\"Make changes\"}]}]";
    }

    /** Agent 声明的思考强度按 thought_level 解析，切换使用真实配置 ID 并记住确认值。 */
    @Test
    void parsesThoughtLevelsAndWritesSelection() throws Exception {
        startConnection();
        Map<String, String> memory = new java.util.HashMap<>();
        newService(new EffortMemory() {
            @Override
            public String find(String agentId, String model) {
                return memory.getOrDefault(agentId + "|" + model, "");
            }

            @Override
            public void remember(String agentId, String model, String value) {
                memory.put(agentId + "|" + model, value);
            }
        });
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":" + effortConfig("a", "low") + "}");
        var initial = (AcpSessionService.Event.Models) take();
        assertEquals(List.of(new SessionThoughtLevel("low", "Low", ""),
                new SessionThoughtLevel("high", "High", ""),
                new SessionThoughtLevel("max", "Max", ""),
                new SessionThoughtLevel("default", "Default", "")), initial.thoughtLevels());
        assertEquals("low", initial.currentThoughtLevel());

        service.selectThoughtLevel("max");
        JsonNode change = request("session/set_config_option");
        assertEquals("s1", change.at("/params/sessionId").asText());
        assertEquals("effort", change.at("/params/configId").asText());
        assertEquals("max", change.at("/params/value").asText());
        respond(change, "{\"configOptions\":" + effortConfig("a", "max") + "}");
        assertEquals("max", ((AcpSessionService.Event.Models) take()).currentThoughtLevel());
        assertEquals("max", memory.get("test|a"));

        service.selectThoughtLevel("high");
        JsonNode denied = request("session/set_config_option");
        respondError(denied, -32602, "Effort unavailable");
        assertEquals("max", ((AcpSessionService.Event.Models) take()).currentThoughtLevel());
        assertEquals(new AcpSessionService.Event.EffortChangeFailed(), take());
        assertEquals("max", memory.get("test|a"), "failed change must keep the last confirmed value");
    }

    /** 新会话与模型切换后按「Agent + 模型」补写上次确认的档位。 */
    @Test
    void restoresRememberedThoughtLevelForNewSessionAndModel() throws Exception {
        startConnection();
        Map<String, String> memory = new java.util.HashMap<>();
        memory.put("test|a", "max");
        memory.put("test|b", "high");
        newService(new EffortMemory() {
            @Override
            public String find(String agentId, String model) {
                return memory.getOrDefault(agentId + "|" + model, "");
            }

            @Override
            public void remember(String agentId, String model, String value) {
                memory.put(agentId + "|" + model, value);
            }
        });
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":" + effortConfig("a", "low") + "}");
        JsonNode restore = request("session/set_config_option");
        assertEquals("max", restore.at("/params/value").asText());
        assertEquals("effort", restore.at("/params/configId").asText());
        respond(restore, "{\"configOptions\":" + effortConfig("a", "max") + "}");
        assertEquals("max", ((AcpSessionService.Event.Models) take()).currentThoughtLevel());

        service.selectModel("b");
        JsonNode changeModel = request("session/set_config_option");
        assertEquals("model", changeModel.at("/params/configId").asText());
        assertEquals("b", changeModel.at("/params/value").asText());
        respond(changeModel, "{\"configOptions\":" + effortConfig("b", "low") + "}");
        JsonNode restoreB = request("session/set_config_option");
        assertEquals("effort", restoreB.at("/params/configId").asText());
        assertEquals("high", restoreB.at("/params/value").asText());
        respond(restoreB, "{\"configOptions\":" + effortConfig("b", "high") + "}");
        var switched = (AcpSessionService.Event.Models) take();
        assertEquals("b", switched.current());
        assertEquals("high", switched.currentThoughtLevel());
    }

    /** 模拟 Agent 为模型声明的思考强度；值是 Agent 原值，不补本地枚举。 */
    private static String effortConfig(String model, String current) {
        return "[{\"id\":\"model\",\"type\":\"select\",\"currentValue\":\"" + model + "\",\"options\":["
                + "{\"value\":\"a\"},{\"value\":\"b\"}]},"
                + "{\"id\":\"effort\",\"name\":\"Effort\",\"category\":\"thought_level\",\"type\":\"select\","
                + "\"currentValue\":\"" + current + "\",\"options\":["
                + "{\"value\":\"low\",\"name\":\"Low\"},{\"value\":\"high\",\"name\":\"High\"},"
                + "{\"value\":\"max\",\"name\":\"Max\"},{\"value\":\"default\",\"name\":\"Default\"}]}]";
    }

    /** 同时声明模型、思考强度与权限模式的完整配置。 */
    private static String fullConfig(String model, String effort, String mode) {
        return "[{\"id\":\"model\",\"type\":\"select\",\"currentValue\":\"" + model + "\",\"options\":["
                + "{\"value\":\"a\"},{\"value\":\"b\"}]},"
                + "{\"id\":\"effort\",\"name\":\"Effort\",\"category\":\"thought_level\",\"type\":\"select\","
                + "\"currentValue\":\"" + effort + "\",\"options\":["
                + "{\"value\":\"low\",\"name\":\"Low\"},{\"value\":\"high\",\"name\":\"High\"},"
                + "{\"value\":\"max\",\"name\":\"Max\"}]},"
                + "{\"id\":\"team-mode\",\"name\":\"Team mode\",\"category\":\"mode\",\"type\":\"select\","
                + "\"currentValue\":\"" + mode + "\",\"options\":["
                + "{\"value\":\"review\",\"name\":\"Review\"},"
                + "{\"value\":\"implement\",\"name\":\"Implement\"}]}]";
    }

    /**
     * 恢复历史时补写记忆的权限模式与思考强度（CodeBuddy 会在 load 时把两者重置为默认）。
     *
     * @throws Exception 读写失败
     */
    @Test
    void restoresRememberedModeAndThoughtLevelOnLoad() throws Exception {
        startConnection();
        newService(new EffortMemory() {
            @Override
            public String find(String agentId, String model) {
                return "test".equals(agentId) ? "max" : "";
            }

            @Override
            public void remember(String agentId, String model, String value) {
            }
        }, new ModeMemory() {
            @Override
            public String find(String agentId) {
                return "test".equals(agentId) ? "implement" : "";
            }

            @Override
            public void remember(String agentId, String value) {
            }
        });

        service.restore("sess_old");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{\"loadSession\":true}}");
        JsonNode load = request("session/load");
        respond(load, "{\"configOptions\":" + fullConfig("a", "low", "review") + "}");

        JsonNode modeChange = request("session/set_config_option");
        assertEquals("team-mode", modeChange.at("/params/configId").asText());
        assertEquals("implement", modeChange.at("/params/value").asText());
        respond(modeChange, "{\"configOptions\":" + fullConfig("a", "low", "implement") + "}");

        JsonNode effortChange = request("session/set_config_option");
        assertEquals("effort", effortChange.at("/params/configId").asText());
        assertEquals("max", effortChange.at("/params/value").asText());
        respond(effortChange, "{\"configOptions\":" + fullConfig("a", "max", "implement") + "}");

        AcpSessionService.Event.Models models = null;
        AcpSessionService.Event event;
        do {
            event = take();
            if (event instanceof AcpSessionService.Event.Models value) {
                models = value;
            }
        } while (!(event instanceof AcpSessionService.Event.HistoryLoaded));
        assertNotNull(models, "restore should publish models");
        assertEquals("implement", models.currentMode());
        assertEquals("max", models.currentThoughtLevel());
    }

    /**
     * 会话自己记住的模型 / 档位 / 模式优先于跨会话记忆。
     *
     * <p>恢复历史会话要回到它当时的值，不能用「上次在别的会话里用过」的值覆盖。</p>
     *
     * @throws Exception 读写失败
     */
    @Test
    void sessionSelectionWinsOverCrossSessionMemory() throws Exception {
        startConnection();
        Map<String, com.fablecode.session.SessionSelection> selections = new java.util.HashMap<>();
        selections.put("sess_old", new com.fablecode.session.SessionSelection(
                "b", List.of("a", "b"), "high",
                List.of(new com.fablecode.session.SessionThoughtLevel("low", "Low", ""),
                        new com.fablecode.session.SessionThoughtLevel("high", "High", "")),
                "review",
                List.of(new com.fablecode.session.SessionMode("review", "Review", ""),
                        new com.fablecode.session.SessionMode("implement", "Implement", ""))));
        com.fablecode.session.SessionSelectionMemory store = memory(selections);
        newService(new EffortMemory() {
            @Override
            public String find(String agentId, String model) {
                return "max";
            }

            @Override
            public void remember(String agentId, String model, String value) {
            }
        }, new ModeMemory() {
            @Override
            public String find(String agentId) {
                return "implement";
            }

            @Override
            public void remember(String agentId, String value) {
            }
        }, store);

        service.restore("sess_old");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{\"loadSession\":true}}");
        respond(request("session/load"), "{\"configOptions\":" + fullConfig("a", "low", "review") + "}");

        // 先补模型：a -> b（会话自己的值），再不是跨会话记忆能决定的东西。
        JsonNode modelChange = request("session/set_config_option");
        assertEquals("model", modelChange.at("/params/configId").asText());
        assertEquals("b", modelChange.at("/params/value").asText());
        respond(modelChange, "{\"configOptions\":" + fullConfig("b", "low", "review") + "}");

        // 档位用会话记的 high，而不是跨会话记忆的 max。
        JsonNode effortChange = request("session/set_config_option");
        assertEquals("effort", effortChange.at("/params/configId").asText());
        assertEquals("high", effortChange.at("/params/value").asText());
        respond(effortChange, "{\"configOptions\":" + fullConfig("b", "high", "review") + "}");

        // 模式与会话记的一致（review），不发 RPC；等 HistoryLoaded 收尾。
        AcpSessionService.Event.Models models = null;
        AcpSessionService.Event event;
        do {
            event = take();
            if (event instanceof AcpSessionService.Event.Models value) {
                models = value;
            }
        } while (!(event instanceof AcpSessionService.Event.HistoryLoaded));
        assertNotNull(models, "restore should publish models");
        assertEquals("b", models.current());
        assertEquals("high", models.currentThoughtLevel());
        assertEquals("review", models.currentMode());
    }

    /**
     * Agent 在 {@code session/load} 里完全不声明某类配置时，用会话上次见到的列表兜底。
     *
     * <p>这正是 CodeBuddy 类 Agent 的表现：不给模型 / 档位 / 模式列表，芯片就整体消失。
     * 有会话记录时至少要能把列表和当前值显示出来。</p>
     *
     * @throws Exception 读写失败
     */
    @Test
    void fallsBackToStoredListsWhenAgentDeclaresNothing() throws Exception {
        startConnection();
        Map<String, com.fablecode.session.SessionSelection> selections = new java.util.HashMap<>();
        selections.put("sess_bare", new com.fablecode.session.SessionSelection(
                "a", List.of("a", "b"), "high",
                List.of(new com.fablecode.session.SessionThoughtLevel("high", "High", "")),
                "review",
                List.of(new com.fablecode.session.SessionMode("review", "Review", ""))));
        newService(EffortMemory.NONE, ModeMemory.NONE, memory(selections));

        service.restore("sess_bare");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{\"loadSession\":true}}");
        respond(request("session/load"), "{\"configOptions\":[]}");

        AcpSessionService.Event.Models models = null;
        AcpSessionService.Event event;
        do {
            event = take();
            if (event instanceof AcpSessionService.Event.Models value) {
                models = value;
            }
        } while (!(event instanceof AcpSessionService.Event.HistoryLoaded));
        assertNotNull(models, "restore should publish models");
        assertEquals(List.of("a", "b"), models.models(), "模型列表应回落到会话记录");
        assertEquals("a", models.current());
        assertEquals("high", models.currentThoughtLevel(), "档位应回落到会话记录");
        assertEquals("review", models.currentMode(), "权限模式应回落到会话记录");
    }

    /** Agent 通知先到、RPC 响应仍含旧值时，旧响应不能覆盖已确认的新状态。 */
    @Test
    void modeNotificationWinsOverStaleConfigResponse() throws Exception {
        startConnection();
        newService();
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":" + modeConfig("review") + "}");
        take();
        service.selectMode("implement");
        JsonNode change = request("session/set_config_option");
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"s1\","
                + "\"update\":{\"sessionUpdate\":\"config_option_update\",\"configOptions\":" + modeConfig("implement") + "}}}");
        assertEquals("implement", ((AcpSessionService.Event.Models) take()).currentMode());
        respond(change, "{\"configOptions\":" + modeConfig("review") + "}");
        assertEquals("implement", ((AcpSessionService.Event.Models) take()).currentMode());
    }

    /**
     * 用户切换模型 / 权限模式时，即使 Agent 的 config_option_update 通知先到，
     * 也必须把结果写进会话选择，否则下次恢复会回到旧值（HB-080 续）。
     *
     * @throws Exception 读写失败
     */
    @Test
    void notificationFirstStillPersistsSessionSelection() throws Exception {
        startConnection();
        Map<String, com.fablecode.session.SessionSelection> selections = new java.util.HashMap<>();
        com.fablecode.session.SessionSelectionMemory store = memory(selections);
        newService(EffortMemory.NONE, ModeMemory.NONE, store);
        service.prepareAgent("");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":"
                + fullConfig("a", "low", "review") + "}");
        take();

        // 权限模式：通知先落地，RPC 响应仍带旧值。
        service.selectMode("implement");
        JsonNode modeChange = request("session/set_config_option");
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"s1\","
                + "\"update\":{\"sessionUpdate\":\"config_option_update\",\"configOptions\":"
                + fullConfig("a", "low", "implement") + "}}}");
        assertEquals("implement", ((AcpSessionService.Event.Models) take()).currentMode());
        respond(modeChange, "{\"configOptions\":" + fullConfig("a", "low", "review") + "}");
        assertEquals("implement", ((AcpSessionService.Event.Models) take()).currentMode());
        assertEquals("implement", store.find("s1").mode(),
                "通知先到的模式切换必须写进会话选择");

        // 模型：同样的顺序，通知先到、响应是旧模型。
        service.selectModel("b");
        JsonNode modelChange = request("session/set_config_option");
        assertEquals("model", modelChange.at("/params/configId").asText());
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{\"sessionId\":\"s1\","
                + "\"update\":{\"sessionUpdate\":\"config_option_update\",\"configOptions\":"
                + fullConfig("b", "low", "implement") + "}}}");
        assertEquals("b", ((AcpSessionService.Event.Models) take()).current());
        respond(modelChange, "{\"configOptions\":" + fullConfig("a", "low", "implement") + "}");
        assertEquals("b", ((AcpSessionService.Event.Models) take()).current());
        assertEquals("b", store.find("s1").model(),
                "通知先到的模型切换必须写进会话选择");
        assertEquals("implement", store.find("s1").mode(),
                "模型切换不应抹掉已记录的权限模式");
    }

    /** 普通发送路径仍保持原有事件顺序。 */
    @Test
    void streamsChunksAndCompletes() throws Exception {
        startConnection();
        newService();

        service.send("hello");

        JsonNode initialize = request("initialize");
        respond(initialize, "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");

        JsonNode newSession = request("session/new");
        respond(newSession, "{\"sessionId\":\"s1\",\"configOptions\":[{\"id\":\"model\",\"type\":\"select\",\"options\":[{\"value\":\"gpt-4o\"},{\"value\":\"claude-sonnet-4\"}],\"currentValue\":\"gpt-4o\"}]}");

        JsonNode prompt = request("session/prompt");
        notifyChunk("Hello ");
        notifyChunk("world");
        respond(prompt, "{\"stopReason\":\"end_turn\"}");

        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Models(
                List.of("gpt-4o", "claude-sonnet-4"), "gpt-4o"), take());
        assertEquals(new AcpSessionService.Event.TextChunk("Hello "), take());
        assertEquals(new AcpSessionService.Event.TextChunk("world"), take());
        assertEquals(new AcpSessionService.Event.Completed("end_turn"), take());
    }

    /**
     * 推理增量单独成事件，供工具组总行在思考 / 工具统计之间切换。
     *
     * @throws Exception 读写失败
     */
    @Test
    void streamsThoughtChunks() throws Exception {
        startConnection();
        newService();

        service.send("hello");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[{\"id\":\"model\","
                + "\"type\":\"select\",\"options\":[{\"value\":\"gpt-4o\"}],"
                + "\"currentValue\":\"gpt-4o\"}]}");
        JsonNode prompt = request("session/prompt");

        notifyThought("Check the failing test");
        notifyThought(" first.");
        respond(prompt, "{\"stopReason\":\"end_turn\"}");

        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Models(List.of("gpt-4o"), "gpt-4o"), take());
        assertEquals(new AcpSessionService.Event.ThoughtChunk("Check the failing test"), take());
        assertEquals(new AcpSessionService.Event.ThoughtChunk(" first."), take());
        assertEquals(new AcpSessionService.Event.Completed("end_turn"), take());
    }

    /**
     * 提示词被 Agent 拒绝时，Failed 事件带上原生错误码与消息，供错误块展示。
     *
     * @throws Exception 读写失败
     */
    @Test
    void promptErrorCarriesNativeDetail() throws Exception {
        startConnection();
        newService();

        service.send("hello");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[{\"id\":\"model\","
                + "\"type\":\"select\",\"options\":[{\"value\":\"gpt-4o\"}],"
                + "\"currentValue\":\"gpt-4o\"}]}");
        JsonNode prompt = request("session/prompt");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + prompt.path("id").asLong()
                + ",\"error\":{\"code\":-32000,\"message\":\"model not found\"}}");

        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Models(List.of("gpt-4o"), "gpt-4o"), take());
        AcpSessionService.Event event = take();
        assertTrue(event instanceof AcpSessionService.Event.Failed);
        AcpSessionService.Event.Failed failed = (AcpSessionService.Event.Failed) event;
        assertEquals(I18nKeys.ACP_ERROR_PROMPT, failed.messageKey());
        assertTrue(failed.detail().contains("code=-32000"), failed.detail());
        assertTrue(failed.detail().contains("model not found"), failed.detail());
    }

    /**
     * Agent 中途崩溃（stdout EOF）：挂起的 prompt 必须收到一次 Failed 终态，
     * 会话不卡在运行中，也不产生第二个终态。
     *
     * @throws Exception 读写失败
     */
    @Test
    void agentCrashEmitsSingleFailedTerminal() throws Exception {
        startConnection();
        newService();

        service.send("hello");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[]}");
        request("session/prompt");
        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());

        // 模拟 Agent 进程崩溃：关闭它写给客户端的 stdout，会话服务应看到 EOF。
        agentToClient.close();
        AcpSessionService.Event first = take();
        assertTrue(first instanceof AcpSessionService.Event.Failed, "崩溃后应发 Failed 终态");
        assertEquals(I18nKeys.ACP_ERROR_PROMPT, ((AcpSessionService.Event.Failed) first).messageKey());
        assertTrue(((AcpSessionService.Event.Failed) first).detail().contains("connection closed"));
        assertNull(events.poll(300, TimeUnit.MILLISECONDS), "崩溃只应产生一个终态");
    }

    /**
     * 协议层 parse error（-32700）：只重发一次，两次都失败时发 Failed 且不无限重试。
     *
     * @throws Exception 读写失败
     */
    @Test
    void parseErrorRetriesOnceThenFails() throws Exception {
        startConnection();
        newService();
        service.send("hello");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[]}");
        JsonNode first = request("session/prompt");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":null,\"error\":{\"code\":-32700,\"message\":\"Parse error\"}}");
        JsonNode retry = request("session/prompt");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":null,\"error\":{\"code\":-32700,\"message\":\"Parse error\"}}");

        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());
        AcpSessionService.Event failed = take();
        assertTrue(failed instanceof AcpSessionService.Event.Failed);
        assertTrue(((AcpSessionService.Event.Failed) failed).detail().contains("Parse error"));
        assertNull(events.poll(200, TimeUnit.MILLISECONDS));
    }

    /**
     * stopReason=refusal（如 429 配额限流）不能当正常完成静默收尾：必须发 Failed，
     * 并把 errorMessage 里的可读说明带给界面。
     *
     * @throws Exception 读写失败
     */
    @Test
    void promptRefusalBecomesFailureWithAgentMessage() throws Exception {
        startConnection();
        newService();

        service.send("hello");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[]}");
        JsonNode prompt = request("session/prompt");
        // errorMessage 是 CodeBuddy 序列化后的错误对象文本，整体作为 JSON 字符串字段返回。
        String quoted = MAPPER.writeValueAsString(
                "{\"code\":-32003,\"message\":\"429 您的使用量已超出频率限制\","
                        + "\"data\":{\"statusCode\":429,\"code\":6004,\"category\":\"quota\"}}");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + prompt.path("id").asLong()
                + ",\"result\":{\"stopReason\":\"refusal\",\"finishReason\":\"refusal\","
                + "\"errorMessage\":" + quoted + "}}");

        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());
        AcpSessionService.Event event = take();
        assertTrue(event instanceof AcpSessionService.Event.Failed, "refusal 应作为失败事件收尾");
        AcpSessionService.Event.Failed failed = (AcpSessionService.Event.Failed) event;
        assertEquals(I18nKeys.ACP_ERROR_PROMPT_REFUSED, failed.messageKey());
        assertEquals("429 您的使用量已超出频率限制", failed.detail());
        assertNull(events.poll(200, TimeUnit.MILLISECONDS), "失败只应产生一个终态");
    }

    /**
     * 取消只产生一个终态：不额外发 Completed。
     *
     * @throws Exception 读写失败
     */
    @Test
    void cancelEmitsSingleTerminalEvent() throws Exception {        startConnection();
        newService();

        service.send("hello");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[{\"id\":\"model\",\"type\":\"select\",\"options\":[{\"value\":\"gpt-4o\"},{\"value\":\"claude-sonnet-4\"}],\"currentValue\":\"gpt-4o\"}]}");
        JsonNode prompt = request("session/prompt");

        service.cancel();
        // session/cancel 是通知，也要把它从管道读掉
        assertNotNull(agentReader.readLine());
        respond(prompt, "{\"stopReason\":\"cancelled\"}");

        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Models(
                List.of("gpt-4o", "claude-sonnet-4"), "gpt-4o"), take());
        assertEquals(new AcpSessionService.Event.Cancelled(), take());
        assertNull(events.poll(300, TimeUnit.MILLISECONDS), "cancel should not emit Completed");
    }

    /**
     * 取消后立即重发必须排在旧 prompt 真正收尾之后，旧回合不能产生第二个终态。
     *
     * @throws Exception 读写失败
     */
    @Test
    void cancelThenResendKeepsRoundEventsScoped() throws Exception {
        startConnection();
        newService();

        service.send("first");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[]}");
        JsonNode firstPrompt = request("session/prompt");
        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());

        service.cancel();
        assertEquals(new AcpSessionService.Event.Cancelled(), take());
        request("session/cancel");
        service.send("second");
        assertNull(events.poll(100, TimeUnit.MILLISECONDS), "second round should wait for the previous prompt to finish");

        respond(firstPrompt, "{\"stopReason\":\"cancelled\"}");
        JsonNode secondPrompt = request("session/prompt");
        respond(secondPrompt, "{\"stopReason\":\"end_turn\"}");

        assertEquals(new AcpSessionService.Event.Completed("end_turn"), take());
        assertNull(events.poll(300, TimeUnit.MILLISECONDS), "the previous round must not pollute the second round terminal state");
    }

    /**
     * 回合在途（取消 / 重连窗口）时切换权限芯片不能静默丢弃：
     * 必须回填一次当前模式，让 UI 解除 modeChangePending，否则权限芯片与发送按钮永久禁用。
     *
     * @throws Exception 读写失败
     */
    @Test
    void selectModeDuringRoundEmitsOptionsToClearPending() throws Exception {
        startConnection();
        newService();
        service.send("hello");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":" + modeConfig("review") + "}");
        JsonNode prompt = request("session/prompt");
        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals("review", ((AcpSessionService.Event.Models) take()).currentMode());

        service.selectMode("implement");
        AcpSessionService.Event.Models backfill = (AcpSessionService.Event.Models) take();
        assertEquals("review", backfill.currentMode(), "在途回合不得切换模式，只回填当前确认值");

        respond(prompt, "{\"stopReason\":\"end_turn\"}");
        assertEquals(new AcpSessionService.Event.Completed("end_turn"), take());
        assertNull(events.poll(300, TimeUnit.MILLISECONDS));
    }

    /**
     * 取消后旧连接被隔离：此时切换权限芯片不得向旧 client 发 RPC 或静默吞掉，
     * 必须回填当前值解除 UI pending。
     *
     * @throws Exception 读写失败
     */
    @Test
    void selectModeAfterCancelStillBackfillsOptions() throws Exception {
        startConnection();
        newService();
        service.send("first");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":" + modeConfig("review") + "}");
        JsonNode firstPrompt = request("session/prompt");
        take(); // Started
        take(); // Models

        service.cancel();
        assertEquals(new AcpSessionService.Event.Cancelled(), take());
        request("session/cancel");

        service.selectMode("implement");
        AcpSessionService.Event.Models backfill = (AcpSessionService.Event.Models) take();
        assertEquals("review", backfill.currentMode(), "取消窗口回填当前模式以解除 pending");

        respond(firstPrompt, "{\"stopReason\":\"cancelled\"}");
        assertNull(events.poll(300, TimeUnit.MILLISECONDS));
    }

    /**
     * configOptions 数组形状：取 model 项的 option.value 与 currentValue，
     * 缺 value 时回退 name。
     */
    @Test
    void parsesModelOptionsArray() throws Exception {
        JsonNode options = MAPPER.readTree("[{\"id\":\"model\",\"type\":\"select\","
                + "\"options\":[{\"value\":\"gpt-4o\"},{\"name\":\"qwen-coder\"}],"
                + "\"currentValue\":\"gpt-4o\"}]");
        AcpSessionService.ModelOptions parsed = AcpSessionService.parseModelOptions(options);
        assertEquals(List.of("gpt-4o", "qwen-coder"), parsed.models());
        assertEquals("gpt-4o", parsed.current());
    }

    /**
     * configOptions 缺失、不含模型项或选项为空时都返回空列表（UI 隐藏芯片）。
     */
    @Test
    void parsesEmptyModelOptions() throws Exception {
        assertTrue(AcpSessionService.parseModelOptions(null).models().isEmpty());
        assertTrue(AcpSessionService.parseModelOptions(
                MAPPER.readTree("[{\"id\":\"thinking\",\"type\":\"select\"}]"))
                .models().isEmpty());
        assertTrue(AcpSessionService.parseModelOptions(
                MAPPER.readTree("{\"model\":{\"options\":[]}}")).models().isEmpty());
    }

    /**
     * 工具调用通知转成 UI 无关快照：ID / 状态 / 位置 / 输出都到位。
     *
     * @throws Exception 读写失败
     */
    @Test
    void toolCallEmitsParsedState() throws Exception {
        startConnection();
        newService();

        service.send("hello");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[]}");
        JsonNode prompt = request("session/prompt");
        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());

        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{"
                + "\"sessionId\":\"s1\",\"update\":{\"sessionUpdate\":\"tool_call\","
                + "\"toolCallId\":\"call_9\",\"title\":\"Reading file\",\"name\":\"read_file\","
                + "\"kind\":\"read\",\"status\":\"pending\","
                + "\"locations\":[{\"path\":\"C:\\\\work\\\\fablecode\\\\src\\\\Main.java\"}]}}}");

        AcpSessionService.Event event = take();
        assertTrue(event instanceof AcpSessionService.Event.ToolUpdated);
        AcpSessionService.ToolCallState state =
                ((AcpSessionService.Event.ToolUpdated) event).state();
        assertEquals("call_9", state.toolCallId());
        assertEquals("read", state.kind());
        assertEquals("pending", state.status());
        assertEquals("C:\\work\\fablecode\\src\\Main.java", state.location());

        respond(prompt, "{\"stopReason\":\"end_turn\"}");
        assertEquals(new AcpSessionService.Event.Completed("end_turn"), take());
    }

    /**
     * 历史恢复：session/load 回放用户消息 / 文本 / 工具调用，完成后发 HistoryLoaded。
     *
     * @throws Exception 读写失败
     */
    @Test
    void restoreReplaysHistory() throws Exception {
        startConnection();
        newService();

        service.restore("sess_old");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{\"loadSession\":true}}");
        JsonNode load = request("session/load");
        assertEquals("sess_old", load.path("params").path("sessionId").asText());
        assertEquals(Path.of(".").toAbsolutePath().normalize().toString(),
                load.path("params").path("cwd").asText());

        notifyUserChunk("old question");
        notifyChunk("old answer");
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{"
                + "\"sessionId\":\"sess_old\",\"update\":{\"sessionUpdate\":\"tool_call\","
                + "\"toolCallId\":\"call_1\",\"title\":\"Read file\",\"kind\":\"read\","
                + "\"status\":\"in_progress\",\"locations\":[{\"path\":\"/tmp/a.txt\"}]}}}");
        respond(load, "{\"configOptions\":" + modeConfig("implement") + "}");

        List<AcpSessionService.Event> events = new ArrayList<>();
        AcpSessionService.Event event;
        do {
            event = take();
            events.add(event);
        } while (!(event instanceof AcpSessionService.Event.HistoryLoaded));

        // 恢复路径内懒启动客户端时不发 Started（2026-11-27）：连接身份由 HistoryLoaded 承担，
        // 避免 Started 带空 sessionId 在快照先渲染完时清掉页签的会话 id。
        assertTrue(events.stream().noneMatch(e -> e instanceof AcpSessionService.Event.Started),
                "restore must not emit Started");
        assertTrue(events.contains(new AcpSessionService.Event.UserMessageChunk("old question")));
        assertTrue(events.contains(new AcpSessionService.Event.TextChunk("old answer")));
        assertTrue(events.stream().anyMatch(e -> e instanceof AcpSessionService.Event.ToolUpdated));
        assertTrue(events.stream().anyMatch(e -> e instanceof AcpSessionService.Event.Models options
                && options.currentMode().equals("implement") && options.modes().size() == 2));
        assertEquals("sess_old", service.currentSessionId());
    }

    /**
     * Agent 不支持 loadSession 时直接失败，不发 session/load。
     *
     * @throws Exception 读写失败
     */
    @Test
    void restoreWithoutCapabilityFails() throws Exception {
        startConnection();
        newService();

        service.restore("sess_old");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");

        // 恢复路径懒启动客户端不发 Started（2026-11-27）：直接失败并报 load_unsupported。
        assertEquals(new AcpSessionService.Event.Failed(I18nKeys.ACP_ERROR_LOAD_UNSUPPORTED), take());
    }

    /**
     * 恢复仍在进行时发送的提示词先排队，session/load 完成后按顺序执行，不静默丢弃。
     *
     * @throws Exception 读写失败
     */
    @Test
    void sendDuringRestoreQueuesUntilHistoryLoaded() throws Exception {
        startConnection();
        newService();

        service.restore("sess_old");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{\"loadSession\":true}}");
        JsonNode load = request("session/load");

        service.send("queued prompt");

        respond(load, "{\"configOptions\":[]}");

        JsonNode prompt = request("session/prompt");
        assertEquals("queued prompt",
                prompt.path("params").path("prompt").get(0).path("text").asText());

        List<AcpSessionService.Event> seen = new ArrayList<>();
        AcpSessionService.Event event;
        do {
            event = take();
            seen.add(event);
        } while (!(event instanceof AcpSessionService.Event.HistoryLoaded));
        assertTrue(seen.stream().noneMatch(e -> e instanceof AcpSessionService.Event.Started),
                "restore must not emit Started: " + seen);

        respond(prompt, "{\"stopReason\":\"end_turn\"}");
        assertEquals(new AcpSessionService.Event.Completed("end_turn"), take());
    }

    /**
     * 恢复失败时撤销排队提示词并保留目标会话：下一次发送重新 session/load，而不是静默新建会话。
     *
     * @throws Exception 读写失败
     */
    @Test
    void restoreFailureDropsQueuedPromptAndRetriesLoad() throws Exception {
        startConnection();
        newService();

        service.restore("sess_old");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{\"loadSession\":true}}");
        JsonNode load = request("session/load");

        service.send("queued prompt");
        respondError(load, -32002, "session not found");

        AcpSessionService.Event failed;
        do {
            failed = take();
        } while (!(failed instanceof AcpSessionService.Event.Failed));
        assertEquals(I18nKeys.ACP_ERROR_SESSION_LOAD,
                ((AcpSessionService.Event.Failed) failed).messageKey());
        assertEquals("sess_old", service.currentSessionId());

        service.send("retry prompt");
        JsonNode retryLoad = request("session/load");
        assertEquals("sess_old", retryLoad.path("params").path("sessionId").asText());
        respond(retryLoad, "{\"configOptions\":[]}");
        JsonNode prompt = request("session/prompt");
        assertEquals("retry prompt",
                prompt.path("params").path("prompt").get(0).path("text").asText());
        respond(prompt, "{\"stopReason\":\"end_turn\"}");

        AcpSessionService.Event event;
        do {
            event = take();
        } while (!(event instanceof AcpSessionService.Event.Completed));
    }

    /**
     * 取消 / 重连后的发送路径里会静默 session/load 恢复会话：Agent 重放的历史增量
     * 不得作为实时事件发给 UI，否则 sessionView 会把整段旧对话快速回放一遍（并重复写入快照）。
     *
     * @throws Exception 读写失败
     */
    @Test
    void silentRestoreDuringSendDropsReplayedHistory() throws Exception {
        startConnection();
        newService();

        service.restore("sess_old");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{\"loadSession\":true}}");
        respondError(request("session/load"), -32002, "session not found");
        AcpSessionService.Event failed;
        do {
            failed = take();
        } while (!(failed instanceof AcpSessionService.Event.Failed));

        service.send("retry prompt");
        JsonNode retryLoad = request("session/load");
        // Agent 在 session/load 响应前用 session/update 重放整段历史。
        notifyUserChunk("replayed question");
        notifyChunk("replayed answer");
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{"
                + "\"sessionId\":\"sess_old\",\"update\":{\"sessionUpdate\":\"tool_call\","
                + "\"toolCallId\":\"call_1\",\"title\":\"Read\",\"kind\":\"read\","
                + "\"status\":\"completed\"}}}");
        respond(retryLoad, "{\"configOptions\":[]}");
        JsonNode prompt = request("session/prompt");
        assertEquals("retry prompt",
                prompt.path("params").path("prompt").get(0).path("text").asText());
        respond(prompt, "{\"stopReason\":\"end_turn\"}");

        List<AcpSessionService.Event> seen = new ArrayList<>();
        AcpSessionService.Event event;
        do {
            event = take();
            seen.add(event);
        } while (!(event instanceof AcpSessionService.Event.Completed));
        assertTrue(seen.stream().noneMatch(e -> e instanceof AcpSessionService.Event.UserMessageChunk
                        || e instanceof AcpSessionService.Event.TextChunk
                        || e instanceof AcpSessionService.Event.ToolUpdated),
                "静默恢复的会话历史回放不应作为实时事件发给界面: " + seen);
    }

    /**
     * 权限往返：Agent 请求审批 → UI 选择 allow_once → 协议收到 selected 应答，本轮继续。
     *
     * @throws Exception 读写失败
     */
    @Test
    void permissionDecisionRoundTrip() throws Exception {
        startConnection();
        newService();

        service.send("hello");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[]}");
        JsonNode prompt = request("session/prompt");

        notifyPermission(41, "call_1");
        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());
        AcpSessionService.Event event = take();
        assertTrue(event instanceof AcpSessionService.Event.PermissionRequested);
        AcpSessionService.Event.PermissionRequested permission =
                (AcpSessionService.Event.PermissionRequested) event;
        assertEquals("Run command", permission.toolName());
        assertEquals("C:\\work\\fablecode", permission.target());
        assertEquals("mvn -q -DskipTests compile", permission.requestText());
        assertEquals(0, permission.pendingCount());
        assertEquals(List.of(
                new AcpSessionService.PermissionOption("allow-once", "Allow once", "allow_once"),
                new AcpSessionService.PermissionOption("reject-once", "Reject", "reject_once")),
                permission.options());

        assertTrue(service.decidePermission(permission.requestId(), "allow-once"));

        JsonNode permissionResponse = MAPPER.readTree(agentReader.readLine());
        assertEquals(41, permissionResponse.path("id").asLong());
        assertEquals("selected",
                permissionResponse.path("result").path("outcome").path("outcome").asText());
        assertEquals("allow-once",
                permissionResponse.path("result").path("outcome").path("optionId").asText());

        respond(prompt, "{\"stopReason\":\"end_turn\"}");
        assertEquals(new AcpSessionService.Event.Completed("end_turn"), take());
    }

    /**
     * 权限档位落到真实审批：ALL 不打扰用户，直接从协议选项里选 allow。
     *
     * @throws Exception 读写失败
     */
    @Test
    void permissionPolicyAllAutoApproves() throws Exception {
        startConnection();
        newService();
        service.setPermissionPolicy(AcpSessionService.PermissionPolicy.ALL);

        service.send("hello");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[]}");
        JsonNode prompt = request("session/prompt");

        notifyPermission(43, "call_3", "execute");
        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());
        JsonNode response = MAPPER.readTree(agentReader.readLine());
        assertEquals("allow-once",
                response.path("result").path("outcome").path("optionId").asText());
        assertNull(events.poll(200, TimeUnit.MILLISECONDS), "auto-approval should not prompt again");

        respond(prompt, "{\"stopReason\":\"end_turn\"}");
        assertEquals(new AcpSessionService.Event.Completed("end_turn"), take());
    }

    /**
     * PLAN 档位自动拒绝写入，且拒绝仍使用 Agent 提供的 reject 选项。
     *
     * @throws Exception 读写失败
     */
    @Test
    void permissionPolicyPlanRejectsWrites() throws Exception {
        startConnection();
        newService();
        service.setPermissionPolicy(AcpSessionService.PermissionPolicy.PLAN);

        service.send("hello");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[]}");
        JsonNode prompt = request("session/prompt");

        notifyPermission(44, "call_4", "edit");
        assertEquals(new AcpSessionService.Event.Started("Test Agent"), take());
        assertEquals(new AcpSessionService.Event.Models(List.of(), ""), take());
        JsonNode response = MAPPER.readTree(agentReader.readLine());
        assertEquals("reject-once",
                response.path("result").path("outcome").path("optionId").asText());
        assertNull(events.poll(200, TimeUnit.MILLISECONDS), "auto-rejection should not prompt again");

        respond(prompt, "{\"stopReason\":\"end_turn\"}");
        assertEquals(new AcpSessionService.Event.Completed("end_turn"), take());
    }

    /**
     * 取消审批回传 cancelled outcome，而不是伪造一个 reject 选项。
     *
     * @throws Exception 读写失败
     */
    @Test
    void permissionCancelRespondsCancelled() throws Exception {
        startConnection();
        newService();

        service.send("hello");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[]}");
        JsonNode prompt = request("session/prompt");

        notifyPermission(42, "call_2");
        take();
        take();
        AcpSessionService.Event.PermissionRequested permission =
                (AcpSessionService.Event.PermissionRequested) take();

        assertTrue(service.cancelPermission(permission.requestId()));

        JsonNode permissionResponse = MAPPER.readTree(agentReader.readLine());
        assertEquals("cancelled",
                permissionResponse.path("result").path("outcome").path("outcome").asText());

        respond(prompt, "{\"stopReason\":\"cancelled\"}");
        assertEquals(new AcpSessionService.Event.Completed("cancelled"), take());
    }

    /**
     * 取消整轮时唤醒等待中的审批线程，后续请求不会被卡死。
     *
     * @throws Exception 读写失败
     */
    @Test
    void cancelWakesPendingPermission() throws Exception {
        startConnection();
        newService();

        service.send("hello");
        respond(request("initialize"), "{\"protocolVersion\":1,\"agentInfo\":{\"name\":\"test\"},"
                + "\"agentCapabilities\":{}}");
        respond(request("session/new"), "{\"sessionId\":\"s1\",\"configOptions\":[]}");
        JsonNode prompt = request("session/prompt");

        notifyPermission(43, "call_3");
        take();
        take();
        take();

        service.cancel();
        assertEquals(new AcpSessionService.Event.Cancelled(), take());

        // 出站可能是 session/cancel 通知与权限应答，顺序不定：循环读到 id=43 的应答
        boolean sawCancel = false;
        JsonNode permissionResponse = null;
        for (int i = 0; i < 4 && (permissionResponse == null || !sawCancel); i++) {
            JsonNode line = MAPPER.readTree(agentReader.readLine());
            if ("session/cancel".equals(line.path("method").asText())) {
                sawCancel = true;
            }
            if (line.path("id").asLong() == 43) {
                permissionResponse = line;
            }
        }
        assertTrue(sawCancel, "should emit the session/cancel notification");
        assertNotNull(permissionResponse, "permission request should receive the cancelled response");
        assertEquals("cancelled",
                permissionResponse.path("result").path("outcome").path("outcome").asText());
        assertNull(events.poll(300, TimeUnit.MILLISECONDS), "cancel should not produce another terminal state");

        respond(prompt, "{\"stopReason\":\"cancelled\"}");
    }

    /**
     * 配置里没有可用 Agent 时直接失败，且不会启动客户端。
     *
     * @throws Exception 等待失败
     */
    @Test
    void failsWithoutAgent() throws Exception {
        service = new AcpSessionService(events::add,
                () -> new AcpConfig(1, "missing", List.of()),
                Path.of(".").toAbsolutePath().normalize(),
                (profile, cwd, updates, permissions, questions, stderr) -> {
                    throw new AssertionError("should not start client when no agent is available");
                });

        service.send("hello");

        AcpSessionService.Event event = take();
        assertTrue(event instanceof AcpSessionService.Event.Failed);
        assertEquals(I18nKeys.UI_ERROR_NO_AGENT,
                ((AcpSessionService.Event.Failed) event).messageKey());
    }

    /**
     * 建立内存管道连接。
     *
     * @throws IOException 管道创建失败
     */
    private void startConnection() throws IOException {
        PipedInputStream clientInput = new PipedInputStream();
        agentToClient = new PipedOutputStream(clientInput);
        clientOutput = new PipedOutputStream();
        clientToAgent = new PipedInputStream(clientOutput);
        connection = new AcpConnection(clientOutput, clientInput, MAPPER, 5_000L);
        agentReader = new BufferedReader(new InputStreamReader(clientToAgent, StandardCharsets.UTF_8));
    }

    /**
     * 创建被测服务，客户端工厂注入内存连接。
     */
    private void newService() {
        newService(EffortMemory.NONE);
    }

    /**
     * 创建带思考强度记忆的被测服务。
     *
     * @param effortMemory 记忆来源
     */
    private void newService(EffortMemory effortMemory) {
        newService(effortMemory, ModeMemory.NONE);
    }

    /**
     * 创建带思考强度与权限模式记忆的被测服务。
     *
     * @param effortMemory 思考强度记忆
     * @param modeMemory   权限模式记忆
     */
    private void newService(EffortMemory effortMemory, ModeMemory modeMemory) {
        newService(effortMemory, modeMemory, null);
    }

    /**
     * 创建带会话级选择读写的被测服务。
     *
     * @param effortMemory    思考强度记忆
     * @param modeMemory      权限模式记忆
     * @param selectionMemory 会话级选择读写；null 表示不持久化
     */
    private void newService(EffortMemory effortMemory, ModeMemory modeMemory,
                            com.fablecode.session.SessionSelectionMemory selectionMemory) {
        AcpConfig config = new AcpConfig(1, "test", List.of(
                new AgentProfile("test", "Test Agent", "java", List.of(), true, Map.of())));
        service = new AcpSessionService(events::add, () -> config,
                Path.of(".").toAbsolutePath().normalize(),
                (profile, cwd, updates, permissions, questions, stderr) -> {
                    // 包内构造：测试用连接没有子进程管理器
                    AcpClient client = new AcpClient(null, connection, updates, permissions, questions);
                    connection.start();
                    return client;
                }, false, effortMemory, modeMemory, selectionMemory);
    }

    /**
     * 内存版会话选择存储（测试用，行为与 sessions.json 里的记录一致）。
     *
     * @param initial 预置选择：会话 id → 选择
     * @return 读写实现
     */
    private static com.fablecode.session.SessionSelectionMemory memory(
            Map<String, com.fablecode.session.SessionSelection> initial) {
        return new com.fablecode.session.SessionSelectionMemory() {
            @Override
            public com.fablecode.session.SessionSelection find(String sessionId) {
                return initial.getOrDefault(sessionId, com.fablecode.session.SessionSelection.EMPTY);
            }

            @Override
            public void remember(String sessionId, com.fablecode.session.SessionSelection selection) {
                initial.put(sessionId, selection);
            }
        };
    }

    /**
     * 读一条客户端请求并校验方法名。
     *
     * @param method 期望方法
     * @return 请求 JSON
     * @throws IOException 读取失败
     */
    private JsonNode request(String method) throws IOException {
        String line = agentReader.readLine();
        assertNotNull(line, "timed out waiting for " + method + " request");
        JsonNode request = MAPPER.readTree(line);
        assertEquals(method, request.path("method").asText());
        return request;
    }

    /**
     * 回一条成功响应。
     *
     * @param request    请求
     * @param resultJson result 原文
     * @throws IOException 写入失败
     */
    private void respond(JsonNode request, String resultJson) throws IOException {
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request.path("id").asLong()
                + ",\"result\":" + resultJson + "}");
    }

    /**
     * 回一条错误响应。
     *
     * @param request 请求
     * @param code    错误码
     * @param message 错误消息
     * @throws IOException 写入失败
     */
    private void respondError(JsonNode request, int code, String message) throws IOException {
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request.path("id").asLong()
                + ",\"error\":{\"code\":" + code + ",\"message\":\"" + message + "\"}}");
    }

    /**
     * 推一段 agent_message_chunk 通知。
     *
     * @param text 文本片段
     * @throws IOException 写入失败
     */
    private void notifyChunk(String text) throws IOException {
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{"
                + "\"sessionId\":\"s1\",\"update\":{\"sessionUpdate\":\"agent_message_chunk\","
                + "\"content\":{\"type\":\"text\",\"text\":\"" + text + "\"}}}}");
    }

    /**
     * 推一段 agent_thought_chunk 通知。
     *
     * @param text 思考片段
     * @throws IOException 写入失败
     */
    private void notifyThought(String text) throws IOException {
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{"
                + "\"sessionId\":\"s1\",\"update\":{\"sessionUpdate\":\"agent_thought_chunk\","
                + "\"content\":{\"type\":\"text\",\"text\":\"" + text + "\"}}}}");
    }

    /**
     * 推一段 user_message_chunk 通知。
     *
     * @param text 文本片段
     * @throws IOException 写入失败
     */
    private void notifyUserChunk(String text) throws IOException {
        writeLine("{\"jsonrpc\":\"2.0\",\"method\":\"session/update\",\"params\":{"
                + "\"sessionId\":\"sess_old\",\"update\":{\"sessionUpdate\":\"user_message_chunk\","
                + "\"content\":{\"type\":\"text\",\"text\":\"" + text + "\"}}}}");
    }

    /**
     * 推一条权限请求（Agent → 客户端）。
     *
     * @param id          JSON-RPC 请求 id
     * @param toolCallId  工具调用 ID
     * @throws IOException 写入失败
     */
    private void notifyPermission(long id, String toolCallId) throws IOException {
        notifyPermission(id, toolCallId, "execute");
    }

    private void notifyPermission(long id, String toolCallId, String kind) throws IOException {
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + id
                + ",\"method\":\"session/request_permission\",\"params\":{"
                + "\"sessionId\":\"s1\",\"toolCall\":{"
                + "\"toolCallId\":\"" + toolCallId + "\","
                + "\"title\":\"Run command\",\"kind\":\"" + kind + "\","
                + "\"locations\":[{\"path\":\"C:\\\\work\\\\fablecode\"}],"
                + "\"rawInput\":{\"command\":\"mvn -q -DskipTests compile\"}},"
                + "\"options\":["
                + "{\"optionId\":\"allow-once\",\"name\":\"Allow once\",\"kind\":\"allow_once\"},"
                + "{\"optionId\":\"reject-once\",\"name\":\"Reject\",\"kind\":\"reject_once\"}"
                + "]}}");
    }

    /**
     * 写一行 JSON 给客户端。
     *
     * @param line JSON 文本
     * @throws IOException 写入失败
     */
    private void writeLine(String line) throws IOException {
        agentToClient.write(line.getBytes(StandardCharsets.UTF_8));
        agentToClient.write('\n');
        agentToClient.flush();
    }

    /**
     * 取一条事件。
     *
     * @return 事件
     * @throws InterruptedException 等待中断
     */
    private AcpSessionService.Event take() throws InterruptedException {
        AcpSessionService.Event event = events.poll(5, TimeUnit.SECONDS);
        assertNotNull(event, "timed out waiting for service event");
        return event;
    }
}
