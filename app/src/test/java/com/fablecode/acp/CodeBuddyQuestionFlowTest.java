package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * CodeBuddy {@code AskUserQuestion} 端到端协议回归：权限请求被转成提问，答案经
 * {@code _codebuddy.ai/resolveInterruption} 回传。用内存管道模拟 Agent，不启动真实 CLI。
 */
class CodeBuddyQuestionFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private PipedOutputStream agentToClient;
    private PipedInputStream clientToAgent;
    private AcpConnection connection;
    private AcpClient client;
    private ExecutorService readerExecutor;

    @AfterEach
    void tearDown() throws IOException {
        if (client != null) client.close();
        if (connection != null) connection.close();
        if (agentToClient != null) agentToClient.close();
        if (clientToAgent != null) clientToAgent.close();
        if (readerExecutor != null) readerExecutor.shutdownNow();
    }

    /** 用户作答：先回权限 allow，再发 resolveInterruption(allow, answers)。 */
    @Test
    void answeredQuestionSendsResolveInterruptionAfterPermission() throws Exception {
        BufferedReader reader = start(request -> {
            // 模拟 UI 作答：走 QuestionView 回传的 content（q_0 → 文案）。
            return AcpPermissionDecision.codeBuddyQuestion(
                    "allow", request.toolCallId(), "allow", java.util.Map.of("Which DB?", "MySQL"));
        });

        writeLine(permissionRequest(30, "sess_cb", "chatcmpl-tool-q1"));
        // CodeBuddy 在 resolveInterruption 里同时完成 doneAsk + approval，
        // 因此必须先发扩展请求，再回权限；否则 interruption 被清空、答案丢失。
        JsonNode interruption = MAPPER.readTree(readLine(reader));
        assertEquals("_codebuddy.ai/resolveInterruption", interruption.path("method").asText());
        JsonNode params = interruption.path("params");
        assertEquals("sess_cb", params.path("sessionId").asText());
        assertEquals("chatcmpl-tool-q1", params.path("toolCallId").asText());
        assertEquals("allow", params.path("decision").asText());
        assertEquals("MySQL", params.path("answers").path("Which DB?").asText());
        // Agent 回应该请求（agent → client 方向），让 awaitResult 完成。
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + interruption.path("id").asLong()
                + ",\"result\":{}}");

        // 随后才回权限响应（读取方向：client → agent）。
        JsonNode permissionResponse = MAPPER.readTree(readLine(reader));
        assertEquals(30L, permissionResponse.path("id").asLong());
        assertEquals("selected",
                permissionResponse.path("result").path("outcome").path("outcome").asText());
        assertEquals("allow",
                permissionResponse.path("result").path("outcome").path("optionId").asText());
    }

    /** 用户取消：权限回 reject，resolveInterruption 发 deny 且不带 answers。 */
    @Test
    void cancelledQuestionSendsDeny() throws Exception {
        BufferedReader reader = start(request ->
                AcpPermissionDecision.codeBuddyQuestion("reject", request.toolCallId(), "deny", null));

        writeLine(permissionRequest(31, "sess_cb", "chatcmpl-tool-q2"));
        JsonNode interruption = MAPPER.readTree(readLine(reader));
        assertEquals("_codebuddy.ai/resolveInterruption", interruption.path("method").asText());
        assertEquals("deny", interruption.path("params").path("decision").asText());
        assertTrue(interruption.path("params").path("answers").isMissingNode());
        writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + interruption.path("id").asLong()
                + ",\"result\":{}}");

        JsonNode permissionResponse = MAPPER.readTree(readLine(reader));
        assertEquals(31L, permissionResponse.path("id").asLong());
        assertEquals("reject",
                permissionResponse.path("result").path("outcome").path("optionId").asText());
    }

    private BufferedReader start(AcpPermissionHandler handler) throws IOException {
        PipedInputStream clientInput = new PipedInputStream();
        agentToClient = new PipedOutputStream(clientInput);
        PipedOutputStream clientOutput = new PipedOutputStream();
        clientToAgent = new PipedInputStream(clientOutput);
        connection = new AcpConnection(clientOutput, clientInput, MAPPER, 2_000L);
        client = new AcpClient(null, connection, update -> {
        }, handler, AcpQuestionHandler.cancelledAll());
        connection.start();
        readerExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "test-agent-reader-cb");
            thread.setDaemon(true);
            return thread;
        });
        return new BufferedReader(new InputStreamReader(clientToAgent, StandardCharsets.UTF_8));
    }

    private void writeLine(String line) throws IOException {
        agentToClient.write(line.getBytes(StandardCharsets.UTF_8));
        agentToClient.write('\n');
        agentToClient.flush();
    }

    private String readLine(BufferedReader reader) throws Exception {
        Future<String> task = readerExecutor.submit(reader::readLine);
        return task.get(5, TimeUnit.SECONDS);
    }

    private static String permissionRequest(long id, String sessionId, String toolCallId) {
        return "{\"jsonrpc\":\"2.0\",\"id\":" + id
                + ",\"method\":\"session/request_permission\",\"params\":{\"sessionId\":\"" + sessionId
                + "\",\"toolCall\":{\"toolCallId\":\"" + toolCallId
                + "\",\"_meta\":{\"codebuddy.ai/toolName\":\"AskUserQuestion\"},"
                + "\"rawInput\":{\"questions\":[{\"question\":\"Which DB?\",\"header\":\"Database\","
                + "\"multiSelect\":false,\"options\":[{\"label\":\"PostgreSQL\"},{\"label\":\"MySQL\"}]}]}},"
                + "\"options\":[{\"optionId\":\"allow\",\"name\":\"Allow\",\"kind\":\"allow_once\"},"
                + "{\"optionId\":\"reject\",\"name\":\"Reject\",\"kind\":\"reject_once\"}]}}";
    }
}
