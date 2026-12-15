package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code fs/read_text_file} 的协议流程：Agent 发请求，客户端回内容或 INVALID_PARAMS。
 *
 * <p>用管道模拟 Agent，不启动真实 CLI；同时校验 initialize 声明的客户端能力。</p>
 */
class AcpFileReadFlowTest {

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

    /** 临时工作目录。 */
    @TempDir
    Path workspace;

    /** 清理管道与客户端。 */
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

    /** 读取会话工作目录内的文件并把内容回给 Agent。 */
    @Test
    void respondsWithFileContent() throws Exception {
        BufferedReader agent = start();
        Path file = Files.writeString(workspace.resolve("README.md"), "# Hello\nBody\n");

        write("{\"jsonrpc\":\"2.0\",\"id\":20,\"method\":\"fs/read_text_file\","
            + "\"params\":{\"sessionId\":\"ses_1\",\"path\":\"" + escape(file) + "\"}}");
        JsonNode response = MAPPER.readTree(read(agent));

        assertEquals(20L, response.path("id").asLong());
        assertEquals("# Hello\nBody\n", response.path("result").path("content").asText());
    }

    /** line / limit 透传到读取层。 */
    @Test
    void honoursLineWindow() throws Exception {
        BufferedReader agent = start();
        Files.writeString(workspace.resolve("a.txt"), "1\n2\n3\n4\n");

        write("{\"jsonrpc\":\"2.0\",\"id\":21,\"method\":\"fs/read_text_file\","
            + "\"params\":{\"sessionId\":\"ses_1\",\"path\":\"a.txt\",\"line\":2,\"limit\":2}}");
        JsonNode response = MAPPER.readTree(read(agent));

        assertEquals("2\n3", response.path("result").path("content").asText());
    }

    /** 越界路径回 -32602，且不泄露内容。 */
    @Test
    void rejectsEscapeWithInvalidParams() throws Exception {
        BufferedReader agent = start();
        Path outside = Files.createTempDirectory("fablecode-outside-flow");
        Path secret = Files.writeString(outside.resolve("secret.txt"), "nope");

        write("{\"jsonrpc\":\"2.0\",\"id\":22,\"method\":\"fs/read_text_file\","
            + "\"params\":{\"sessionId\":\"ses_1\",\"path\":\"" + escape(secret) + "\"}}");
        JsonNode response = MAPPER.readTree(read(agent));

        assertEquals(-32602, response.path("error").path("code").asInt());
        assertTrue(response.path("result").isMissingNode());
    }

    /** initialize 声明 fs.readTextFile=true、writeTextFile=false。 */
    @Test
    @SuppressWarnings("unchecked")
    void advertisesReadOnlyFileCapability() {
        Map<String, Object> capabilities = AcpClient.clientCapabilities();
        Map<String, Object> fs = (Map<String, Object>) capabilities.get("fs");
        assertEquals(true, fs.get("readTextFile"));
        assertEquals(false, fs.get("writeTextFile"));
        assertEquals(false, capabilities.get("terminal"));
    }

    /** 建立模拟连接：会话目录登记为临时工作目录。 */
    private BufferedReader start() throws IOException {
        PipedInputStream clientInput = new PipedInputStream();
        agentToClient = new PipedOutputStream(clientInput);
        PipedOutputStream clientOutput = new PipedOutputStream();
        clientToAgent = new PipedInputStream(clientOutput);
        connection = new AcpConnection(clientOutput, clientInput, MAPPER, 2_000L);
        client = new AcpClient(null, connection, update -> {
        }, AcpPermissionHandler.denyAll());
        client.workspaceRoot(workspace);
        client.registerSessionRoot("ses_1", workspace);
        connection.start();
        return new BufferedReader(new InputStreamReader(clientToAgent, StandardCharsets.UTF_8));
    }

    /** 路径转 JSON 字符串内容（Windows 反斜杠要转义）。 */
    private static String escape(Path path) {
        return path.toString().replace("\\", "\\\\");
    }

    /** 写一行 JSON。 */
    private void write(String line) throws IOException {
        agentToClient.write(line.getBytes(StandardCharsets.UTF_8));
        agentToClient.write('\n');
        agentToClient.flush();
    }

    /** 读一行，带超时。 */
    private static String read(BufferedReader reader) throws Exception {
        FutureTask<String> task = new FutureTask<>(reader::readLine);
        Thread thread = new Thread(task, "test-agent-reader");
        thread.setDaemon(true);
        thread.start();
        return task.get(3, TimeUnit.SECONDS);
    }
}
