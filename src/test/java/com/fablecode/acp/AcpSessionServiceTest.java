package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AgentProfile;
import com.fablecode.i18n.I18nKeys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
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
     * 取消只产生一个终态：不额外发 Completed。
     *
     * @throws Exception 读写失败
     */
    @Test
    void cancelEmitsSingleTerminalEvent() throws Exception {
        startConnection();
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
        assertNull(events.poll(300, TimeUnit.MILLISECONDS), "取消后不应再发 Completed");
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
     * 配置里没有可用 Agent 时直接失败，且不会启动客户端。
     *
     * @throws Exception 等待失败
     */
    @Test
    void failsWithoutAgent() throws Exception {
        service = new AcpSessionService(events::add,
                () -> new AcpConfig(1, "missing", List.of()),
                Path.of(".").toAbsolutePath().normalize(),
                (profile, cwd, updates) -> {
                    throw new AssertionError("无 Agent 时不应启动客户端");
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
        AcpConfig config = new AcpConfig(1, "test", List.of(
                new AgentProfile("test", "Test Agent", "java", List.of(), true, Map.of())));
        service = new AcpSessionService(events::add, () -> config,
                Path.of(".").toAbsolutePath().normalize(),
                (profile, cwd, updates) -> {
                    // 包内构造：测试用连接没有子进程管理器
                    AcpClient client = new AcpClient(null, connection, updates,
                            AcpPermissionHandler.denyAll());
                    connection.start();
                    return client;
                });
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
        assertNotNull(line, "等待 " + method + " 请求超时");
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
        assertNotNull(event, "等待服务事件超时");
        return event;
    }
}
