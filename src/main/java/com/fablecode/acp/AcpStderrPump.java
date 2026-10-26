package com.fablecode.acp;

import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

/**
 * 子进程 stderr 泵。
 *
 * <p>stderr 必须独立、持续读取，否则缓冲区写满会导致子进程挂起；内容按行原样写入
 * {@code AGENT_STDERR} 通道，不混入 ACP 协议流。</p>
 */
final class AcpStderrPump implements AutoCloseable {

    /** 读取线程。 */
    private final Thread thread;

    /**
     * 创建 stderr 泵。
     *
     * @param stderr   子进程标准错误流
     * @param consumer 每行消费者；为 null 时只读取不处理
     */
    AcpStderrPump(InputStream stderr, Consumer<String> consumer) {
        Consumer<String> lineConsumer = consumer == null
                ? line -> AppLog.infoRaw(LogChannel.AGENT_STDERR, line)
                : consumer;
        this.thread = new Thread(() -> pump(stderr, lineConsumer), "fablecode-agent-stderr");
        this.thread.setDaemon(true);
    }

    /**
     * 启动读取线程。
     */
    void start() {
        thread.start();
    }

    /**
     * 读取循环；进程退出或流关闭时结束。
     *
     * @param stderr   标准错误流
     * @param consumer 行消费者
     */
    private void pump(InputStream stderr, Consumer<String> consumer) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stderr, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                consumer.accept(line);
            }
        } catch (IOException e) {
            AppLog.warn(LogChannel.AGENT_STDERR, "stderr_pump_io_error type={0}", e.getClass().getSimpleName());
        }
    }

    /**
     * 等待读取线程结束；不阻塞进程关闭流程。
     */
    @Override
    public void close() {
        try {
            thread.join(1_000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
