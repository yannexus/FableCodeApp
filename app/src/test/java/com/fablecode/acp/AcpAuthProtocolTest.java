package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.acp.protocol.AcpErrorCodes;
import com.fablecode.acp.protocol.AcpRequestException;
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
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ACP 标准认证的协议层测试：authMethods 解析、能力声明、authenticate RPC 与错误 data 透传。
 */
class AcpAuthProtocolTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private PipedOutputStream agentToClient;
    private PipedInputStream clientToAgent;
    private AcpConnection connection;
    private AcpClient client;
    private ExecutorService reader;

    @AfterEach
    void tearDown() throws IOException {
        if (reader != null) {
            reader.shutdownNow();
        }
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

    /** 解析 Agent 认证方式与终端型扩展字段；损坏条目跳过、未知 type 按 Agent 方式处理。 */
    @Test
    void parsesAuthMethodsAndTerminalExtension() throws Exception {
        JsonNode raw = MAPPER.readTree("["
                + "{\"id\":\"api-key\",\"name\":\"API key\",\"description\":\"Use an API key\",\"type\":\"agent\"},"
                + "{\"id\":\"opencode-login\",\"type\":\"terminal\",\"name\":\"Login with opencode\","
                + "\"description\":\"Run opencode auth login\",\"args\":[\"--login\"],"
                + "\"env\":{\"OPENCODE_LOGIN\":\"1\"}},"
                + "{\"id\":\"  \"},"
                + "\"bad\""
                + "]");

        List<AcpAuthMethod> methods = AcpAuthMethod.parseList(raw);

        assertEquals(2, methods.size());
        AcpAuthMethod apiKey = methods.get(0);
        assertEquals("api-key", apiKey.id());
        assertEquals("API key", apiKey.name());
        assertEquals("Use an API key", apiKey.description());
        assertFalse(apiKey.terminal());
        assertTrue(apiKey.args().isEmpty());
        assertTrue(apiKey.env().isEmpty());

        AcpAuthMethod terminal = methods.get(1);
        assertEquals("opencode-login", terminal.id());
        assertTrue(terminal.terminal());
        assertEquals(List.of("--login"), terminal.args());
        assertEquals(Map.of("OPENCODE_LOGIN", "1"), terminal.env());
    }

    /** 错误 data 两种形状都能取出认证方式；空 data 返回空列表。 */
    @Test
    void extractsAuthMethodsFromErrorData() throws Exception {
        JsonNode wrapped = MAPPER.readTree(
                "{\"authMethods\":[{\"id\":\"chatgpt\",\"name\":\"ChatGPT\"}]}");
        JsonNode array = MAPPER.readTree("[{\"id\":\"remote\",\"name\":\"Remote\"}]");

        assertEquals("chatgpt", AcpAuthMethod.fromErrorData(wrapped).get(0).id());
        assertEquals("remote", AcpAuthMethod.fromErrorData(array).get(0).id());
        assertTrue(AcpAuthMethod.fromErrorData(null).isEmpty());
        assertTrue(AcpAuthMethod.fromErrorData(MAPPER.readTree("{}")).isEmpty());
    }

    /** 名称缺省回退 id；名称 / 说明 / id 去掉首尾空白。 */
    @Test
    void normalizesNameAndText() throws Exception {
        JsonNode raw = MAPPER.readTree("[{\"id\":\" login \",\"name\":\"\",\"description\":\"  \"}]");

        AcpAuthMethod method = AcpAuthMethod.parseList(raw).get(0);

        assertEquals("login", method.id());
        assertEquals("login", method.name());
        assertEquals("", method.description());
    }

    /** initialize 请求必须声明 auth.terminal=true，并解析返回的 authMethods。 */
    @Test
    void initializeAdvertisesTerminalAuthAndParsesMethods() throws Exception {
        assertEquals(true, ((Map<?, ?>) AcpClient.clientCapabilities().get("auth")).get("terminal"));

        BufferedReader agentReader = start();
        ExecutorService caller = Executors.newSingleThreadExecutor();
        try {
            Future<AcpInitializeResult> pending = caller.submit(() -> client.initialize());
            JsonNode request = MAPPER.readTree(readLine(agentReader));
            assertEquals("initialize", request.path("method").asText());
            JsonNode auth = request.path("params").path("clientCapabilities").path("auth");
            assertTrue(auth.path("terminal").asBoolean(false));

            writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request.path("id").asLong()
                    + ",\"result\":{\"protocolVersion\":1,\"agentCapabilities\":{},"
                    + "\"authMethods\":[{\"id\":\"opencode-login\",\"type\":\"terminal\","
                    + "\"name\":\"Login with opencode\",\"args\":[\"--login\"]}]}}");
            AcpInitializeResult result = pending.get(5, TimeUnit.SECONDS);
            assertEquals(1, result.parsedAuthMethods().size());
            assertEquals("opencode-login", result.parsedAuthMethods().get(0).id());
            assertTrue(result.parsedAuthMethods().get(0).terminal());
        } finally {
            caller.shutdownNow();
        }
    }

    /** authenticate 发送 methodId，成功后正常返回。 */
    @Test
    void authenticateSendsMethodId() throws Exception {
        BufferedReader agentReader = start();
        ExecutorService caller = Executors.newSingleThreadExecutor();
        try {
            Future<?> pending = caller.submit(() -> {
                client.authenticate("chat-gpt");
                return null;
            });
            JsonNode request = MAPPER.readTree(readLine(agentReader));
            assertEquals("authenticate", request.path("method").asText());
            assertEquals("chat-gpt", request.path("params").path("methodId").asText());
            writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request.path("id").asLong() + ",\"result\":{}}");
            pending.get(5, TimeUnit.SECONDS);
        } finally {
            caller.shutdownNow();
        }
    }

    /** auth_required 错误的 code 与 data 必须原样透传给上层。 */
    @Test
    void propagatesAuthRequiredCodeAndData() throws Exception {
        BufferedReader agentReader = start();
        ExecutorService caller = Executors.newSingleThreadExecutor();
        try {
            Future<?> pending = caller.submit(() -> {
                client.authenticate("api-key");
                return null;
            });
            JsonNode request = MAPPER.readTree(readLine(agentReader));
            writeLine("{\"jsonrpc\":\"2.0\",\"id\":" + request.path("id").asLong()
                    + ",\"error\":{\"code\":-32000,\"message\":\"Authentication required\","
                    + "\"data\":{\"authMethods\":[{\"id\":\"api-key\",\"name\":\"API key\"}]}}}");
            ExecutionException failure = assertThrows(ExecutionException.class,
                    () -> pending.get(5, TimeUnit.SECONDS));
            AcpRequestException exception = (AcpRequestException) failure.getCause();
            assertEquals(AcpErrorCodes.AUTH_REQUIRED, exception.code());
            assertNotNull(exception.data());
            assertEquals("api-key",
                    AcpAuthMethod.fromErrorData(exception.data()).get(0).id());
        } finally {
            caller.shutdownNow();
        }
    }

    private BufferedReader start() throws IOException {
        PipedInputStream clientInput = new PipedInputStream();
        agentToClient = new PipedOutputStream(clientInput);
        PipedOutputStream clientOutput = new PipedOutputStream();
        clientToAgent = new PipedInputStream(clientOutput);
        connection = new AcpConnection(clientOutput, clientInput, MAPPER, 2_000L);
        client = new AcpClient(null, connection, update -> {
        }, AcpPermissionHandler.denyAll());
        connection.start();
        return new BufferedReader(new InputStreamReader(clientToAgent, StandardCharsets.UTF_8));
    }

    private void writeLine(String line) throws IOException {
        agentToClient.write(line.getBytes(StandardCharsets.UTF_8));
        agentToClient.write('\n');
        agentToClient.flush();
    }

    private static String readLine(BufferedReader reader) throws Exception {
        FutureTask<String> task = new FutureTask<>(reader::readLine);
        Thread thread = new Thread(task, "test-agent-reader");
        thread.setDaemon(true);
        thread.start();
        return task.get(5, TimeUnit.SECONDS);
    }
}