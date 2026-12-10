package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.acp.protocol.AcpRequestException;
import com.fablecode.acp.protocol.AcpResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ACP 连接异常路径测试：无效 JSON、stdout EOF、超时与未知方法。
 */
class AcpConnectionTest {

    /** JSON 解析器。 */
    private static final ObjectMapper MAPPER = new ObjectMapper();

    /** 模拟 Agent → 客户端。 */
    private PipedOutputStream agentToClient;

    /** 客户端 → Agent 的读取端。 */
    private PipedInputStream clientToAgent;

    /** 连接。 */
    private AcpConnection connection;

    /** 客户端 → Agent 的 reader。 */
    private BufferedReader agentReader;

    /**
     * 清理管道与连接。
     *
     * @throws IOException 关闭失败
     */
    @AfterEach
    void tearDown() throws IOException {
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
     * 无效 JSON 行不破坏后续响应匹配。
     *
     * @throws Exception 读写失败
     */
    @Test
    void recoversAfterInvalidJson() throws Exception {
        start();
        CompletableFuture<AcpResponse> future = connection.request("initialize", Map.of(), 2_000L);
        JsonNode request = MAPPER.readTree(readLine());
        writeLine("this-is-not-json");
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request.path("id").asLong()
                + ",\"result\":{\"protocolVersion\":1}}");

        AcpResponse response = future.get(2, TimeUnit.SECONDS);
        assertEquals(request.path("id").asLong(), response.id());
        assertEquals(1, response.result().path("protocolVersion").asInt());
    }

    /**
     * stdout EOF 时待处理请求失败。
     *
     * @throws Exception 读写失败
     */
    @Test
    void eofFailsPendingRequest() throws Exception {
        start();
        CompletableFuture<AcpResponse> future = connection.request("initialize", Map.of(), 2_000L);
        readLine();
        agentToClient.close();

        ExecutionException failure = assertThrows(ExecutionException.class,
                () -> future.get(2, TimeUnit.SECONDS));
        assertTrue(failure.getCause() instanceof AcpRequestException, failure.getCause().toString());
    }

    /**
     * 请求超时后 future 失败。
     */
    @Test
    void timeoutFailsRequest() throws Exception {
        start();
        CompletableFuture<AcpResponse> future = connection.request("initialize", Map.of(), 50L);

        ExecutionException failure = assertThrows(ExecutionException.class,
                () -> future.get(2, TimeUnit.SECONDS));
        assertTrue(failure.getCause() instanceof TimeoutException, failure.getCause().toString());
    }

    /**
     * 不设超时的请求（session/prompt）只能由响应、取消或连接关闭结束。
     *
     * @throws Exception 读写失败
     */
    @Test
    void zeroTimeoutKeepsRequestPendingUntilResponse() throws Exception {
        start();
        CompletableFuture<AcpResponse> future = connection.request("session/prompt", Map.of(), 0L);
        JsonNode request = MAPPER.readTree(readLine());

        Thread.sleep(150L);
        assertTrue(!future.isDone(), "zero-timeout request must not expire on its own");

        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request.path("id").asLong()
                + ",\"result\":{\"stopReason\":\"end_turn\"}}");
        AcpResponse response = future.get(2, TimeUnit.SECONDS);
        assertEquals("end_turn", response.result().path("stopReason").asText());
    }

    /**
     * 默认请求处理器回传 METHOD_NOT_FOUND。
     *
     * @throws Exception 读写失败
     */
    @Test
    void unknownIncomingRequestGetsMethodNotFound() throws Exception {
        start();
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":3,\"method\":\"unknown/method\",\"params\":{}}");
        JsonNode response = MAPPER.readTree(readLine());

        assertEquals(3L, response.path("id").asLong());
        assertEquals(-32601, response.path("error").path("code").asInt());
    }

    /**
     * JSON-RPC 错误响应按请求 ID 匹配并保留错误码与消息。
     *
     * @throws Exception 读写失败
     */
    @Test
    void errorResponseCompletesRequestWithProtocolError() throws Exception {
        start();
        CompletableFuture<AcpResponse> future = connection.request("initialize", Map.of(), 2_000L);
        JsonNode request = MAPPER.readTree(readLine());
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request.path("id").asLong()
                + ",\"error\":{\"code\":-32000,\"message\":\"boom\"}}");

        AcpResponse response = future.get(2, TimeUnit.SECONDS);
        assertEquals(-32000, response.error().code());
        assertEquals("boom", response.error().message());
    }

    /**
     * 无 id 的 Parse error 表示发出去的报文已被对端丢弃：待处理请求必须失败，不能永久挂起。
     *
     * @throws Exception 读写失败
     */
    @Test
    void parseErrorWithoutIdFailsPendingRequest() throws Exception {
        start();
        CompletableFuture<AcpResponse> future = connection.request("session/prompt", Map.of(), 0L);
        readLine();
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":null,\"error\":{\"code\":-32700,\"message\":\"Parse error\"}}");

        ExecutionException failure = assertThrows(ExecutionException.class,
                () -> future.get(2, TimeUnit.SECONDS));
        assertTrue(failure.getCause() instanceof AcpRequestException, failure.getCause().toString());
        assertEquals(-32700, ((AcpRequestException) failure.getCause()).code());
    }

    /**
     * 建立模拟连接。
     *
     * @throws IOException 管道创建失败
     */
    private void start() throws IOException {
        PipedInputStream clientInput = new PipedInputStream();
        agentToClient = new PipedOutputStream(clientInput);
        PipedOutputStream clientOutput = new PipedOutputStream();
        clientToAgent = new PipedInputStream(clientOutput);
        connection = new AcpConnection(clientOutput, clientInput, MAPPER, 2_000L);
        connection.start();
        agentReader = new BufferedReader(new InputStreamReader(clientToAgent, StandardCharsets.UTF_8));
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
     * @return 文本行
     * @throws Exception 读取失败或超时
     */
    private String readLine() throws Exception {
        FutureTask<String> task = new FutureTask<>(agentReader::readLine);
        Thread thread = new Thread(task, "test-agent-reader");
        thread.setDaemon(true);
        thread.start();
        return task.get(2, TimeUnit.SECONDS);
    }
}
