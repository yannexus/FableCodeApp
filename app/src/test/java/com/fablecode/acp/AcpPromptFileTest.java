package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.attachment.FileAttachment;
import com.fablecode.attachment.ImageAttachment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 文件引用在 ACP 里被构造成 resource_link ContentBlock。 */
class AcpPromptFileTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @TempDir
    Path workspace;

    private PipedOutputStream agentToClient;
    private PipedInputStream clientToAgent;
    private AcpConnection connection;
    private AcpClient client;
    private BufferedReader agentReader;

    /** 建立模拟 ACP 连接。 */
    @BeforeEach
    void start() throws Exception {
        PipedInputStream clientInput = new PipedInputStream();
        agentToClient = new PipedOutputStream(clientInput);
        PipedOutputStream clientOutput = new PipedOutputStream();
        clientToAgent = new PipedInputStream(clientOutput);
        connection = new AcpConnection(clientOutput, clientInput, MAPPER, 2_000L);
        connection.start();
        agentReader = new BufferedReader(new InputStreamReader(clientToAgent, StandardCharsets.UTF_8));
        client = new AcpClient(null, connection, update -> { }, AcpPermissionHandler.denyAll());
    }

    /** 释放连接。 */
    @AfterEach
    void tearDown() throws Exception {
        if (client != null) client.close();
        if (connection != null) connection.close();
        if (agentToClient != null) agentToClient.close();
        if (clientToAgent != null) clientToAgent.close();
    }

    /** 发送顺序固定为 text → image → resource_link，文件只带元数据。 */
    @Test
    void promptOrdersTextImageAndFileBlocks() throws Exception {
        Path file = Files.writeString(workspace.resolve("notes.txt"), "hello");
        FileAttachment attachment = FileAttachment.of(file, workspace);
        ImageAttachment image = new ImageAttachment(null, "image/png",
                new byte[] {1, 2}, 1, 1, "shot.png");

        CompletableFuture<AcpPromptResult> future = CompletableFuture.supplyAsync(
                () -> client.prompt("s1", "look", List.of(image), List.of(attachment)));

        JsonNode request = requestLine();
        JsonNode prompt = request.path("params").path("prompt");
        assertEquals(3, prompt.size());
        assertEquals("text", prompt.get(0).path("type").asText());
        assertEquals("image", prompt.get(1).path("type").asText());
        JsonNode link = prompt.get(2);
        assertEquals("resource_link", link.path("type").asText());
        assertEquals(attachment.uri(), link.path("uri").asText());
        assertEquals("notes.txt", link.path("name").asText());
        assertEquals("notes.txt", link.path("title").asText());
        assertEquals(5L, link.path("size").asLong());
        assertFalse(link.has("data"), "file content must not be embedded");

        respond(request);
        assertEquals("end_turn", future.get(5, TimeUnit.SECONDS).stopReason());
    }

    /** 空文本 + 只有文件时也能发送，且不产生空文本块。 */
    @Test
    void fileOnlyPromptHasSingleLinkBlock() throws Exception {
        Path file = Files.writeString(workspace.resolve("a.md"), "x");
        FileAttachment attachment = FileAttachment.of(file, workspace);

        CompletableFuture<AcpPromptResult> future = CompletableFuture.supplyAsync(
                () -> client.prompt("s2", "  ", List.of(), List.of(attachment)));

        JsonNode request = requestLine();
        JsonNode prompt = request.path("params").path("prompt");
        assertEquals(1, prompt.size());
        assertEquals("resource_link", prompt.get(0).path("type").asText());
        assertEquals("a.md", prompt.get(0).path("name").asText());
        respond(request);
        future.get(5, TimeUnit.SECONDS);
    }

    /** 读取客户端发出的一行 JSON-RPC 请求。 */
    private JsonNode requestLine() throws Exception {
        return MAPPER.readTree(agentReader.readLine());
    }

    /** 回复当前请求。 */
    private void respond(JsonNode request) throws Exception {
        agentToClient.write(("{\"jsonrpc\":\"2.0\",\"id\":" + request.path("id").asLong()
                + ",\"result\":{\"stopReason\":\"end_turn\"}}\n").getBytes(StandardCharsets.UTF_8));
        agentToClient.flush();
    }
}