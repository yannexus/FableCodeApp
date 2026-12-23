package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.acp.protocol.AcpNotification;
import com.fablecode.acp.protocol.AcpRequest;
import com.fablecode.acp.protocol.AcpRequestException;
import com.fablecode.acp.protocol.AcpResponse;
import com.fablecode.acp.protocol.AcpErrorCodes;
import com.fablecode.acp.protocol.JsonRpcError;
import com.fablecode.acp.protocol.JsonRpcMessage;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * ACP 连接：按行收发 JSON-RPC 消息并分发。
 *
 * <p>stdout 只承载协议；解析失败记录诊断信息后继续读取。所有写操作串行化，避免多线程
 * 交错导致报文损坏。</p>
 */
public final class AcpConnection implements AutoCloseable {

    /** 解析失败时日志样本的最大长度。 */
    private static final int SAMPLE_MAX_LENGTH = 256;

    /** JSON 解析器。 */
    private final ObjectMapper objectMapper;

    /** 子进程标准输入。 */
    private final OutputStream stdin;

    /** 会话协议读取线程。 */
    private final Thread readerThread;

    /** 请求匹配器。 */
    private final AcpRequestManager requestManager;

    /** 默认请求超时。 */
    private final long defaultTimeoutMs;

    /** 写锁：保证一条消息完整写入后再写下一条。 */
    private final Object writeLock = new Object();

    /** 是否已开始读取。 */
    private final AtomicBoolean started = new AtomicBoolean(false);

    /** 是否正在关闭。 */
    private final AtomicBoolean closing = new AtomicBoolean(false);

    /** 通知处理器；默认为空操作。 */
    private volatile Consumer<AcpNotification> notificationHandler = notification -> {
    };

    /** 通知日志聚合器：同一方法的连续通知合并输出，避免回放刷屏。 */
    private final NotificationLogAggregator notificationLog = new NotificationLogAggregator();

    /** Agent 请求处理器；默认回复方法不支持。 */
    private volatile AcpIncomingRequestHandler requestHandler =
            (request, connection) -> connection.respondError(
                    request.id(), AcpErrorCodes.METHOD_NOT_FOUND, "Method not supported");

    /**
     * 创建连接。
     *
     * @param stdin           子进程标准输入
     * @param stdout          子进程标准输出
     * @param objectMapper    JSON 解析器
     * @param defaultTimeoutMs 默认请求超时
     */
    public AcpConnection(OutputStream stdin, InputStream stdout,
                         ObjectMapper objectMapper, long defaultTimeoutMs) {
        this.stdin = stdin;
        this.objectMapper = objectMapper;
        this.defaultTimeoutMs = defaultTimeoutMs;
        this.requestManager = new AcpRequestManager();
        this.readerThread = new Thread(() -> readLoop(stdout), "fablecode-acp-reader");
        this.readerThread.setDaemon(true);
    }

    /**
     * 开始读取 stdout。
     */
    public void start() {
        if (started.compareAndSet(false, true)) {
            readerThread.start();
        }
    }

    /**
     * 设置通知处理器。
     *
     * @param handler 通知处理器
     */
    public void setNotificationHandler(Consumer<AcpNotification> handler) {
        this.notificationHandler = handler == null ? notification -> {
        } : handler;
    }

    /**
     * 设置 Agent 请求处理器。
     *
     * @param handler 请求处理器
     */
    public void setRequestHandler(AcpIncomingRequestHandler handler) {
        this.requestHandler = handler == null
                ? (request, connection) -> connection.respondError(
                        request.id(), AcpErrorCodes.METHOD_NOT_FOUND, "Method not supported")
                : handler;
    }

    /**
     * 发送请求。
     *
     * @param method 方法名
     * @param params 参数
     * @return 响应 future
     */
    public CompletableFuture<AcpResponse> request(String method, Object params) {
        return request(method, params, defaultTimeoutMs);
    }

    /**
     * 发送请求并指定超时。
     *
     * @param method    方法名
     * @param params    参数
     * @param timeoutMs 超时毫秒数
     * @return 响应 future
     */
    public CompletableFuture<AcpResponse> request(String method, Object params, long timeoutMs) {
        AcpRequestManager.PendingRequest pending = requestManager.newRequest(method, params, timeoutMs);
        AppLog.info(LogChannel.ACP, "request_sent id={0} method={1}", pending.request().id(), method);
        try {
            write(pending.request());
        } catch (IOException e) {
            AppLog.error(LogChannel.ACP, "request_write_failed id={0} method={1}", e,
                    pending.request().id(), method);
            requestManager.fail(pending.request().id(), new AcpRequestException("failed to write request", e));
        }
        return pending.future();
    }

    /**
     * 发送通知（无 id，不等待响应）。
     *
     * @param method 方法名
     * @param params 参数
     */
    public void notify(String method, Object params) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("jsonrpc", JsonRpcMessage.JSON_RPC_VERSION);
        message.put("method", method);
        message.put("params", params);
        AppLog.info(LogChannel.ACP, "notification_sent method={0}", method);
        try {
            write(message);
        } catch (IOException e) {
            AppLog.error(LogChannel.ACP, "notification_write_failed method={0}", e, method);
        }
    }

    /**
     * 回复 Agent 请求成功结果。
     *
     * @param id     请求 ID
     * @param result 结果对象
     */
    public void respondResult(JsonNode id, Object result) {
        Map<String, Object> message = new LinkedHashMap<>();
        message.put("jsonrpc", JsonRpcMessage.JSON_RPC_VERSION);
        message.put("id", id);
        message.put("result", result);
        try {
            write(message);
        } catch (IOException e) {
            AppLog.error(LogChannel.ACP, "response_write_failed id={0}", e, id);
        }
    }

    /**
     * 回复 Agent 请求错误。
     *
     * @param id      请求 ID
     * @param code    JSON-RPC 错误码
     * @param message 错误消息
     */
    public void respondError(JsonNode id, int code, String message) {
        Map<String, Object> error = new LinkedHashMap<>();
        error.put("code", code);
        error.put("message", message);
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("jsonrpc", JsonRpcMessage.JSON_RPC_VERSION);
        response.put("id", id);
        response.put("error", error);
        try {
            write(response);
        } catch (IOException e) {
            AppLog.error(LogChannel.ACP, "error_response_write_failed id={0}", e, id);
        }
    }

    /**
     * 关闭连接：标记关闭并让所有待处理请求失败。
     */
    @Override
    public void close() {
        if (!closing.compareAndSet(false, true)) {
            return;
        }
        requestManager.failAll(new AcpRequestException("ACP connection closed", null));
        readerThread.interrupt();
    }

    /**
     * 串行写入一条换行分隔的 JSON 消息。
     *
     * @param message 消息对象
     * @throws IOException 写入失败
     */
    private void write(Object message) throws IOException {
        // 报文与换行拼成单个字节数组一次写出：读侧按「一次写入」切分时不会看到孤立的换行符。
        byte[] payload = (objectMapper.writeValueAsString(message) + "\n")
                .getBytes(StandardCharsets.UTF_8);
        synchronized (writeLock) {
            stdin.write(payload);
            stdin.flush();
        }
    }

    /**
     * stdout 读取循环。
     *
     * @param stdout 子进程标准输出
     */
    private void readLoop(InputStream stdout) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stdout, StandardCharsets.UTF_8))) {
            String line;
            while (!closing.get() && (line = reader.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                dispatch(line);
            }
        } catch (IOException e) {
            if (!closing.get()) {
                AppLog.error(LogChannel.ACP, "read_loop_io_error", e);
            }
        } finally {
            flushNotificationLog();
            requestManager.failAll(new AcpRequestException("ACP connection closed", null));
            if (!closing.get()) {
                AppLog.warn(LogChannel.ACP, "stdout_eof pending={0}", requestManager.pendingCount());
            }
        }
    }

    /**
     * 分发单行消息。
     *
     * @param line JSON 文本
     */
    private void dispatch(String line) {
        JsonNode node;
        try {
            node = objectMapper.readTree(line);
        } catch (IOException e) {
            AppLog.warn(LogChannel.ACP, "parse_failed sample={0}", sample(line));
            return;
        }
        if (!node.isObject()) {
            AppLog.warn(LogChannel.ACP, "parse_failed reason=not_object sample={0}", sample(line));
            return;
        }
        JsonNode method = node.get("method");
        JsonNode id = node.get("id");
        if (method != null && method.isTextual()) {
            if (id != null && !id.isNull()) {
                handleIncomingRequest(id, method.asText(), node.get("params"));
            } else {
                handleNotification(method.asText(), node.get("params"));
            }
            return;
        }
        if (id != null && !id.isNull()) {
            handleResponse(node);
            return;
        }
        JsonNode error = node.get("error");
        if (error != null && error.isObject()) {
            handleProtocolError(error);
            return;
        }
        AppLog.warn(LogChannel.ACP, "message_unrecognized sample={0}", sample(line));
    }

    /**
     * 处理不带 id 的 JSON-RPC 错误响应。
     *
     * <p>对端只能对「无法解析的一行报文」回这种响应（典型是 {@code Parse error}）。报文已被
     * 丢弃，id 又是 {@code null}，无法与任何请求匹配；继续等待会让请求永久挂起（2026-12-10
     * 豆包 ACP 实测：prompt 发出 2ms 后收到 Parse error，界面一直停在运行中）。因此让所有
     * 待处理请求失败，由上层提示失败或重试。</p>
     *
     * @param error 错误对象
     */
    private void handleProtocolError(JsonNode error) {
        int code = error.path("code").asInt(AcpErrorCodes.PARSE_ERROR);
        String message = error.path("message").asText("");
        AppLog.warn(LogChannel.ACP,
                "protocol_error_response code={0} message={1} pending={2}",
                code, message, requestManager.pendingCount());
        requestManager.failAll(new AcpRequestException(code, message, error.get("data")));
    }

    /**
     * 处理通知。
     *
     * @param method 方法名
     * @param params 参数
     */
    private void handleNotification(String method, JsonNode params) {
        String line = notificationLog.record(method, System.nanoTime());
        if (line != null) {
            AppLog.infoRaw(LogChannel.ACP, line);
        }
        notificationHandler.accept(new AcpNotification(JsonRpcMessage.JSON_RPC_VERSION, method, params));
    }

    /**
     * 结算通知日志窗口：读取线程在处理请求 / 响应或退出前调用。
     */
    private void flushNotificationLog() {
        String line = notificationLog.flush();
        if (line != null) {
            AppLog.infoRaw(LogChannel.ACP, line);
        }
    }

    /**
     * 处理 Agent 发起的请求。
     *
     * @param id     请求 ID
     * @param method 方法名
     * @param params 参数
     */
    private void handleIncomingRequest(JsonNode id, String method, JsonNode params) {
        // 请求插在通知流中间：先结算已聚合的通知，保证日志顺序。
        flushNotificationLog();
        AppLog.info(LogChannel.ACP, "incoming_request id={0} method={1}", id, method);
        try {
            requestHandler.handle(new AcpIncomingRequest(id, method, params), this);
        } catch (RuntimeException e) {
            AppLog.error(LogChannel.ACP, "incoming_request_failed id={0} method={1}", e, id, method);
            respondError(id, AcpErrorCodes.INTERNAL_ERROR, "Internal error");
        }
    }

    /**
     * 处理响应并匹配待处理请求。
     *
     * @param node 响应节点
     */
    private void handleResponse(JsonNode node) {
        // 响应意味着通知流告一段落：先输出最后一段聚合结果。
        flushNotificationLog();
        long id = node.get("id").asLong();
        JsonNode result = node.get("result");
        JsonNode errorNode = node.get("error");
        JsonRpcError error = null;
        if (errorNode != null && errorNode.isObject()) {
            error = new JsonRpcError(
                    errorNode.path("code").asInt(),
                    errorNode.path("message").asText(""),
                    errorNode.get("data"));
        }
        AcpResponse response = new AcpResponse(JsonRpcMessage.JSON_RPC_VERSION, id, result, error);
        boolean matched = requestManager.complete(response);
        if (matched) {
            AppLog.info(LogChannel.ACP, "response_matched id={0} success={1}", id, response.isSuccess());
        } else {
            AppLog.warn(LogChannel.ACP, "response_unmatched id={0}", id);
        }
    }

    /**
     * 截断日志样本，避免单行过长。
     *
     * @param line 原始文本
     * @return 截断后的样本
     */
    private static String sample(String line) {
        return line.length() <= SAMPLE_MAX_LENGTH ? line : line.substring(0, SAMPLE_MAX_LENGTH);
    }
}
