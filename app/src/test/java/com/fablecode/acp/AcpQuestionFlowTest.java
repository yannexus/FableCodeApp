package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 提问（ACP {@code elicitation/create}，OpenCode {@code question} 工具）协议流程测试。
 *
 * <p>用内存管道模拟 Agent，不启动真实 CLI；覆盖能力声明、回答回传、取消与参数校验。</p>
 */
class AcpQuestionFlowTest {

    /** JSON 解析器。 */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 模拟 Agent → 客户端。 */
    private PipedOutputStream agentToClient;

    /** 模拟客户端 → Agent。 */
    private PipedInputStream clientToAgent;

    /** 连接。 */
    private AcpConnection connection;

    /** 客户端。 */
    private AcpClient client;

    /**
     * 清理管道与客户端。
     *
     * @throws IOException 关闭失败
     */
    @AfterEach
    void tearDown() throws IOException {
        if (client != null) {
            client.close();
        }
        if (connection != null) {
            connection.close();
        }
        if (agentToClient != null) {
            agentToClient.close();
        }
        if (clientToAgent != null) {
            clientToAgent.close();
        }
    }

    /**
     * 用户作答：回传 action=accept 与字段内容（含自定义答案键）。
     *
     * @throws Exception 读写失败
     */
    @Test
    void returnsAcceptedAnswer() throws Exception {
        AtomicReference<AcpElicitationRequest> received = new AtomicReference<>();
        AcpQuestionHandler handler = request -> {
            received.set(request);
            return AcpQuestionAnswer.accepted(Map.of("choice", "b", "choice_custom", "Other"));
        };
        BufferedReader agentReader = start(handler);

        writeLine(elicitationRequest(21, "sess_1", "Choice?"));
        JsonNode response = MAPPER.readTree(readLine(agentReader));

        assertEquals(21L, response.path("id").asLong());
        assertEquals("accept", response.path("result").path("action").asText());
        assertEquals("b", response.path("result").path("content").path("choice").asText());
        assertEquals("Other", response.path("result").path("content").path("choice_custom").asText());
        assertNotNull(received.get());
        assertEquals("sess_1", received.get().sessionId());
        assertEquals("Choice?", received.get().message());
        assertTrue(received.get().requestedSchema().has("properties"));
    }

    /**
     * 用户取消：回传非 accept 动作，Agent 据此取消提问。
     *
     * @throws Exception 读写失败
     */
    @Test
    void returnsDeclineWhenCancelled() throws Exception {
        BufferedReader agentReader = start(AcpQuestionHandler.cancelledAll());

        writeLine(elicitationRequest(22, "sess_1", "Choice?"));
        JsonNode response = MAPPER.readTree(readLine(agentReader));

        assertEquals(22L, response.path("id").asLong());
        assertTrue(!"accept".equals(response.path("result").path("action").asText()));
    }

    /**
     * 取消会话时，待处理提问回复 decline，并发送 session/cancel。
     *
     * @throws Exception 读写失败
     */
    @Test
    void cancelSessionRepliesDeclineToPendingQuestion() throws Exception {
        CountDownLatch handlerStarted = new CountDownLatch(1);
        CountDownLatch releaseHandler = new CountDownLatch(1);
        AcpQuestionHandler handler = request -> {
            handlerStarted.countDown();
            try {
                releaseHandler.await(3, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return AcpQuestionAnswer.cancelled();
        };
        BufferedReader agentReader = start(handler);

        writeLine(elicitationRequest(23, "sess_1", "Choice?"));
        assertTrue(handlerStarted.await(2, TimeUnit.SECONDS), "question handler should start");

        client.cancel("sess_1");

        List<JsonNode> messages = List.of(
                MAPPER.readTree(readLine(agentReader)),
                MAPPER.readTree(readLine(agentReader)));
        boolean cancelNotification = messages.stream().anyMatch(message ->
                "session/cancel".equals(message.path("method").asText())
                        && "sess_1".equals(message.path("params").path("sessionId").asText()));
        boolean declinedResponse = messages.stream().anyMatch(message ->
                message.path("id").asLong() == 23L
                        && !"accept".equals(message.path("result").path("action").asText()));

        assertTrue(cancelNotification, messages.toString());
        assertTrue(declinedResponse, messages.toString());

        releaseHandler.countDown();
    }

    /**
     * 缺少 sessionId 的 elicitation 请求回传 INVALID_PARAMS。
     *
     * @throws Exception 读写失败
     */
    @Test
    void invalidElicitationGetsInvalidParams() throws Exception {
        BufferedReader agentReader = start(AcpQuestionHandler.cancelledAll());

        writeLine("{\"jsonrpc\":\"2.0\",\"id\":24,\"method\":\"elicitation/create\","
                + "\"params\":{\"message\":\"Choice?\"}}");
        JsonNode response = MAPPER.readTree(readLine(agentReader));

        assertEquals(24L, response.path("id").asLong());
        assertEquals(-32602, response.path("error").path("code").asInt());
    }

    /**
     * 初始化时声明表单提问能力；OpenCode 据此改用 elicitation/create 展示 question 工具。
     *
     * @throws Exception 读写失败
     */
    @Test
    void advertisesFormElicitationCapability() throws Exception {
        BufferedReader agentReader = start(AcpQuestionHandler.cancelledAll());

        CompletableFuture<Void> init = CompletableFuture.runAsync(() -> client.initialize());
        JsonNode request = MAPPER.readTree(readLine(agentReader));

        assertEquals("initialize", request.path("method").asText());
        JsonNode elicitation = request.path("params").path("clientCapabilities").path("elicitation");
        // ACP SDK 1.6.0：form 是 ElicitationFormCapabilities 对象，{} 表示支持表单提问；
        // 布尔 true 会被 Agent 端 zod 反序列化成 undefined，等同于未声明。
        assertTrue(elicitation.path("form").isObject(), request.toString());
        assertTrue(init.isDone() || !init.isCompletedExceptionally());

        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request.path("id").asLong()
                + ",\"result\":{\"protocolVersion\":1,\"serverInfo\":{\"name\":\"stub\",\"version\":\"1\"},"
                + "\"capabilities\":{}}}");
        init.get(2, TimeUnit.SECONDS);
    }

    /**
     * schema → UI 字段：根级 required、选项、自定义标记、多选约束与说明都要保留。
     */
    @Test
    void parsesRequestedSchema() throws Exception {
        com.fasterxml.jackson.databind.node.ObjectNode schema = MAPPER.createObjectNode();
        schema.putArray("required").add("choice").add("tags");
        schema.set("properties", MAPPER.readTree("""
                {
                  "choice": {"type":"string","title":"Pick one","description":"Choose exactly one",
                    "oneOf":[{"const":"a","title":"A","description":"Option A"},
                             {"const":"b","title":"B","description":"Option B"}]},
                  "choice_custom": {"type":"string","title":"Pick one (other)"},
                  "tags": {"type":"array","title":"Pick tags","minItems":2,
                    "items":{"anyOf":[{"const":"x","title":"X","description":"Tag X"},
                                      {"const":"y","title":"Y"}]}}
                }
                """));

        List<AcpSessionService.QuestionField> fields = AcpSessionService.parseQuestionFields(schema);

        assertEquals(2, fields.size());
        assertEquals("choice", fields.get(0).key());
        assertTrue(fields.get(0).custom());
        assertTrue(fields.get(0).required());
        assertEquals("Choose exactly one", fields.get(0).description());
        assertEquals(2, fields.get(0).options().size());
        assertEquals("Option A", fields.get(0).options().get(0).description());
        assertEquals("tags", fields.get(1).key());
        assertEquals("multiselect", fields.get(1).type());
        assertTrue(fields.get(1).required());
        assertEquals(2, fields.get(1).minItems());
        assertEquals(2, fields.get(1).options().size());
        assertEquals("Tag X", fields.get(1).options().get(0).description());
    }

    /**
     * 兼容字段级 required 布尔值（早期实现 / 第三方 Agent 的非标准形态）。
     */
    @Test
    void parsesLegacyPerPropertyRequired() throws Exception {
        JsonNode schema = MAPPER.createObjectNode()
                .set("properties", MAPPER.readTree("""
                        {
                          "choice": {"type":"string","title":"Pick one","required":true,
                            "oneOf":[{"const":"a","title":"A"}]},
                          "note": {"type":"string","title":"Note"}
                        }
                        """));

        List<AcpSessionService.QuestionField> fields = AcpSessionService.parseQuestionFields(schema);

        assertTrue(fields.get(0).required());
        assertFalse(fields.get(1).required());
    }

    /**
     * 建立模拟连接并启动客户端。
     *
     * @param handler 提问处理器
     * @return 读取客户端 → Agent 消息的 reader
     * @throws IOException 管道创建失败
     */
    private BufferedReader start(AcpQuestionHandler handler) throws IOException {
        PipedInputStream clientInput = new PipedInputStream();
        agentToClient = new PipedOutputStream(clientInput);
        PipedOutputStream clientOutput = new PipedOutputStream();
        clientToAgent = new PipedInputStream(clientOutput);
        connection = new AcpConnection(clientOutput, clientInput, MAPPER, 2_000L);
        client = new AcpClient(null, connection, update -> {
        }, AcpPermissionHandler.denyAll(), handler);
        connection.start();
        return new BufferedReader(new InputStreamReader(clientToAgent, StandardCharsets.UTF_8));
    }

    /**
     * 写入一行 JSON。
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
     * 读取一行，带超时。
     *
     * @param reader reader
     * @return 文本行
     * @throws Exception 读取失败或超时
     */
    private static String readLine(BufferedReader reader) throws Exception {
        FutureTask<String> task = new FutureTask<>(reader::readLine);
        Thread thread = new Thread(task, "test-agent-reader");
        thread.setDaemon(true);
        thread.start();
        return task.get(2, TimeUnit.SECONDS);
    }

    /**
     * 构造表单提问请求（一个单选项字段）。
     *
     * @param id        请求 ID
     * @param sessionId 会话 ID
     * @param message   提问文案
     * @return JSON 文本
     */
    private static String elicitationRequest(long id, String sessionId, String message) {
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"elicitation/create\","
                + "\"params\":{\"mode\":\"form\",\"sessionId\":\"" + sessionId + "\","
                + "\"message\":\"" + message + "\",\"requestedSchema\":{\"type\":\"object\","
                + "\"properties\":{\"choice\":{\"type\":\"string\",\"title\":\"Pick one\","
                + "\"oneOf\":[{\"const\":\"a\",\"title\":\"A\"},{\"const\":\"b\",\"title\":\"B\"}]},"
                + "\"choice_custom\":{\"type\":\"string\",\"title\":\"Pick one (other)\"}}}}}";
    }
}
