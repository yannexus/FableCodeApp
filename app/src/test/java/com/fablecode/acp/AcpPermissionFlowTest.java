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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 权限请求与取消的协议流程测试（使用管道模拟 Agent，不启动真实 CLI）。
 */
class AcpPermissionFlowTest {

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
     * 选择 allow_once 时回传 selected + optionId。
     *
     * @throws Exception 读写失败
     */
    @Test
    void returnsSelectedOption() throws Exception {
        AtomicReference<AcpPermissionRequest> received = new AtomicReference<>();
        AcpPermissionHandler handler = request -> {
            received.set(request);
            return AcpPermissionDecision.select("allow-once");
        };
        BufferedReader agentReader = start(handler);

        writeLine(permissionRequest(7, "sess_1", "call_1", true));
        JsonNode response = MAPPER.readTree(readLine(agentReader));

        assertEquals(7L, response.path("id").asLong());
        assertEquals("selected", response.path("result").path("outcome").path("outcome").asText());
        assertEquals("allow-once", response.path("result").path("outcome").path("optionId").asText());
        assertNotNull(received.get());
        assertEquals("sess_1", received.get().sessionId());
        assertEquals("call_1", received.get().toolCallId());
        assertEquals(2, received.get().options().size());
    }

    /**
     * 默认拒绝策略选择 reject_once。
     *
     * @throws Exception 读写失败
     */
    @Test
    void defaultPolicyRejectsToolCall() throws Exception {
        BufferedReader agentReader = start(AcpPermissionHandler.denyAll());

        writeLine(permissionRequest(8, "sess_1", "call_1", true));
        JsonNode response = MAPPER.readTree(readLine(agentReader));

        assertEquals("selected", response.path("result").path("outcome").path("outcome").asText());
        assertEquals("reject-once", response.path("result").path("outcome").path("optionId").asText());
    }

    /**
     * 取消会话时，待处理权限请求回复 cancelled，并发送 session/cancel。
     *
     * @throws Exception 读写失败
     */
    @Test
    void cancelRepliesCancelledToPendingPermission() throws Exception {
        CountDownLatch handlerStarted = new CountDownLatch(1);
        CountDownLatch releaseHandler = new CountDownLatch(1);
        AcpPermissionHandler handler = request -> {
            handlerStarted.countDown();
            try {
                releaseHandler.await(3, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return AcpPermissionDecision.select("allow-once");
        };
        BufferedReader agentReader = start(handler);

        writeLine(permissionRequest(9, "sess_1", "call_1", true));
        assertTrue(handlerStarted.await(2, TimeUnit.SECONDS), "permission handler should start");

        client.cancel("sess_1");

        List<JsonNode> messages = List.of(
                MAPPER.readTree(readLine(agentReader)),
                MAPPER.readTree(readLine(agentReader)));
        boolean cancelNotification = messages.stream().anyMatch(message ->
                "session/cancel".equals(message.path("method").asText())
                        && "sess_1".equals(message.path("params").path("sessionId").asText()));
        boolean cancelledResponse = messages.stream().anyMatch(message ->
                message.path("id").asLong() == 9L
                        && "cancelled".equals(message.path("result").path("outcome").path("outcome").asText()));

        assertTrue(cancelNotification, messages.toString());
        assertTrue(cancelledResponse, messages.toString());

        releaseHandler.countDown();
    }

    /**
     * 未实现的方法回传 METHOD_NOT_FOUND。
     *
     * @throws Exception 读写失败
     */
    @Test
    void unknownClientMethodGetsMethodNotFound() throws Exception {
        BufferedReader agentReader = start(AcpPermissionHandler.denyAll());

        // 用仍未实现的 terminal/create 验证未知方法分支（fs/read_text_file 已支持）。
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":10,\"method\":\"terminal/create\",\"params\":{}}");
        JsonNode response = MAPPER.readTree(readLine(agentReader));

        assertEquals(10L, response.path("id").asLong());
        assertEquals(-32601, response.path("error").path("code").asInt());
    }

    /**
     * 缺少 sessionId 的权限请求回传 INVALID_PARAMS。
     *
     * @throws Exception 读写失败
     */
    @Test
    void invalidPermissionRequestGetsInvalidParams() throws Exception {
        BufferedReader agentReader = start(AcpPermissionHandler.denyAll());

        writeLine("{\"jsonrpc\":\"2.0\",\"id\":11,\"method\":\"session/request_permission\","
                + "\"params\":{\"toolCall\":{\"toolCallId\":\"call_1\"},\"options\":[]}}");
        JsonNode response = MAPPER.readTree(readLine(agentReader));

        assertEquals(11L, response.path("id").asLong());
        assertEquals(-32602, response.path("error").path("code").asInt());
    }

    /**
     * 建立模拟连接并启动客户端。
     *
     * @param handler 权限处理器
     * @return 读取客户端 → Agent 消息的 reader
     * @throws IOException 管道创建失败
     */
    private BufferedReader start(AcpPermissionHandler handler) throws IOException {
        PipedInputStream clientInput = new PipedInputStream();
        agentToClient = new PipedOutputStream(clientInput);
        PipedOutputStream clientOutput = new PipedOutputStream();
        clientToAgent = new PipedInputStream(clientOutput);
        connection = new AcpConnection(clientOutput, clientInput, MAPPER, 2_000L);
        client = new AcpClient(null, connection, update -> {
        }, handler);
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
     * 构造权限请求。
     *
     * @param id        请求 ID
     * @param sessionId 会话 ID
     * @param toolCallId 工具调用 ID
     * @param withReject 是否包含 reject 选项
     * @return JSON 文本
     */
    private static String permissionRequest(long id, String sessionId, String toolCallId, boolean withReject) {
        String reject = withReject
                ? ",{\"optionId\":\"reject-once\",\"name\":\"Reject\",\"kind\":\"reject_once\"}"
                : "";
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id + ",\"method\":\"session/request_permission\","
                + "\"params\":{\"sessionId\":\"" + sessionId + "\","
                + "\"toolCall\":{\"toolCallId\":\"" + toolCallId + "\",\"title\":\"Run command\",\"kind\":\"execute\"},"
                + "\"options\":[{\"optionId\":\"allow-once\",\"name\":\"Allow once\",\"kind\":\"allow_once\"}"
                + reject + "]}}";
    }
}
