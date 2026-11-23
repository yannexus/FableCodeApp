package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.attachment.ImageAttachment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 图片提示词在 ACP 里被构造成 text + image ContentBlock。 */
class AcpPromptImageTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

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

    /** 文本 + 图片：text 块在前，image 块带 base64 与 mime。 */
    @Test
    void promptCarriesTextAndImageBlocks() throws Exception {
        byte[] png = new byte[] {1, 2, 3, 4};
        ImageAttachment image = new ImageAttachment(null, "image/png", png, 2, 2, "shot.png");
        CompletableFuture<AcpPromptResult> future = CompletableFuture.supplyAsync(
                () -> client.prompt("s1", "look at this", List.of(image)));

        JsonNode request = requestLine();
        assertEquals("session/prompt", request.path("method").asText());
        assertEquals("s1", request.path("params").path("sessionId").asText());
        JsonNode prompt = request.path("params").path("prompt");
        assertEquals(2, prompt.size());
        assertEquals("text", prompt.get(0).path("type").asText());
        assertEquals("look at this", prompt.get(0).path("text").asText());
        assertEquals("image", prompt.get(1).path("type").asText());
        assertEquals("image/png", prompt.get(1).path("mimeType").asText());
        assertTrue(java.util.Arrays.equals(png,
                Base64.getDecoder().decode(prompt.get(1).path("data").asText())));

        respond(request);
        assertEquals("end_turn", future.get(5, TimeUnit.SECONDS).stopReason());
    }

    /** 文本为空时只发图片块。 */
    @Test
    void imageOnlyPromptHasSingleBlock() throws Exception {
        ImageAttachment image = new ImageAttachment(null, "image/png", new byte[] {9}, 1, 1, "i.png");
        CompletableFuture<AcpPromptResult> future = CompletableFuture.supplyAsync(
                () -> client.prompt("s2", "", List.of(image)));

        JsonNode request = requestLine();
        JsonNode prompt = request.path("params").path("prompt");
        assertEquals(1, prompt.size());
        assertEquals("image", prompt.get(0).path("type").asText());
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
