package com.fablecode.logging;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 异步日志 writer。
 *
 * <p>调用线程只做入队；单 writer 线程负责格式化、脱敏、分通道落盘、滚动与清理。
 * 队列满时 TRACE/DEBUG/INFO 丢弃并计数，WARN/ERROR 短超时后同步写 ERROR 通道。</p>
 */
public final class AsyncLogWriter implements AutoCloseable {

    /** WARN/ERROR 入队等待时间（毫秒）。 */
    private static final long WARN_ENQUEUE_TIMEOUT_MS = 200L;

    /** writer 线程 poll 超时（毫秒）。 */
    private static final long POLL_TIMEOUT_MS = 200L;

    /** 最大批量写入条数。 */
    private static final int MAX_BATCH = 256;

    /** 刷新间隔（纳秒）。 */
    private static final long FLUSH_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(1);

    /** 配置。 */
    private final LogConfig config;

    /** 有界队列。 */
    private final BlockingQueue<LogEvent> queue;

    /** 通道 → 文件写入器。 */
    private final Map<LogChannel, ChannelFileWriter> writers;

    /** ERROR 汇总写入器。 */
    private final ChannelFileWriter errorWriter;

    /** 格式化器。 */
    private final LogFormatter formatter;

    /** 内存环形缓冲。 */
    private final LogRingBuffer ringBuffer;

    /** writer 线程。 */
    private final Thread writerThread;

    /** 运行标记。 */
    private final AtomicBoolean running = new AtomicBoolean(true);

    /** 低级别丢弃计数。 */
    private final AtomicLong droppedCount = new AtomicLong();

    /** 已写入条数。 */
    private final AtomicLong writtenCount = new AtomicLong();

    /** 内存日志订阅者；回调不得阻塞 writer 线程。 */
    private final CopyOnWriteArrayList<LogListener> listeners = new CopyOnWriteArrayList<>();

    /** 同步降级写锁。 */
    private final Object syncWriteLock = new Object();

    /** 最近一次实际写入的时间（纳秒），用于测试/退出前等待队列排空。 */
    private volatile long lastWriteNanos = System.nanoTime();

    /**
     * 创建并启动异步 writer。
     *
     * @param config 日志配置
     */
    public AsyncLogWriter(LogConfig config) {
        this.config = config;
        this.queue = new ArrayBlockingQueue<>(config.queueCapacity());
        this.formatter = new LogFormatter(config.jsonLines());
        this.ringBuffer = new LogRingBuffer(config.uiBufferLines());
        this.writers = new EnumMap<>(LogChannel.class);
        LogStorageCleaner.cleanup(config.logDirectory(), config);
        for (LogChannel channel : LogChannel.values()) {
            writers.put(channel, ChannelFileWriter.forChannel(channel, config));
        }
        this.errorWriter = writers.get(LogChannel.ERROR);
        this.writerThread = new Thread(this::drainLoop, "fablecode-log-writer");
        this.writerThread.setDaemon(true);
        this.writerThread.start();
    }

    /**
     * 提交日志事件。
     *
     * @param event 日志事件
     */
    public void submit(LogEvent event) {
        if (event == null) {
            return;
        }
        ringBuffer.add(event);
        for (LogListener listener : listeners) {
            try {
                listener.onLog(event);
            } catch (RuntimeException ignored) {
                // UI / diagnostics listener must never break logging.
            }
        }
        if (queue.offer(event)) {
            return;
        }
        if (event.level().isAtLeast(LogLevel.WARN)) {
            try {
                if (queue.offer(event, WARN_ENQUEUE_TIMEOUT_MS, TimeUnit.MILLISECONDS)) {
                    return;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            writeSynchronously(event);
            return;
        }
        droppedCount.incrementAndGet();
    }

    /**
     * 注册内存日志监听器。
     *
     * @param listener 监听器
     */
    public void addListener(LogListener listener) {
        if (listener != null) {
            listeners.addIfAbsent(listener);
        }
    }

    /**
     * 注销内存日志监听器。
     *
     * @param listener 监听器
     */
    public void removeListener(LogListener listener) {
        listeners.remove(listener);
    }

    /**
     * 刷新所有通道。
     */
    public void flush() {
        writers.values().forEach(ChannelFileWriter::flush);
    }

    /**
     * 等待队列排空并刷新，用于测试与退出前确认。
     *
     * @param timeoutMs 超时毫秒数
     * @return 在超时前排空为 {@code true}
     */
    public boolean awaitIdle(long timeoutMs) {
        long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(Math.max(1L, timeoutMs));
        while (System.nanoTime() < deadline) {
            if (queue.isEmpty() && System.nanoTime() - lastWriteNanos > TimeUnit.MILLISECONDS.toNanos(100L)) {
                flush();
                return true;
            }
            try {
                Thread.sleep(20L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        flush();
        return false;
    }

    /**
     * 当前是否所有通道都可写。
     *
     * @return 可写为 {@code true}
     */
    public boolean isAvailable() {
        return writers.values().stream().allMatch(ChannelFileWriter::isAvailable);
    }

    /**
     * 内存环形缓冲。
     *
     * @return 环形缓冲
     */
    public LogRingBuffer ringBuffer() {
        return ringBuffer;
    }

    /**
     * 低级别日志丢弃计数。
     *
     * @return 条数
     */
    public long droppedCount() {
        return droppedCount.get();
    }

    /**
     * 已写入条数。
     *
     * @return 条数
     */
    public long writtenCount() {
        return writtenCount.get();
    }

    /**
     * 降级丢弃字节数合计。
     *
     * @return 字节数
     */
    public long suppressedBytes() {
        return writers.values().stream().mapToLong(ChannelFileWriter::suppressedBytes).sum();
    }

    /**
     * 关闭 writer：等待队列排空、刷新并关闭文件。
     */
    @Override
    public void close() {
        if (!running.compareAndSet(true, false)) {
            return;
        }
        try {
            writerThread.join(5_000L);
            if (writerThread.isAlive()) {
                writerThread.interrupt();
                writerThread.join(1_000L);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        LogEvent remaining;
        while ((remaining = queue.poll()) != null) {
            write(remaining);
        }
        flush();
        writers.values().forEach(ChannelFileWriter::close);
        listeners.clear();
    }

    /**
     * writer 线程主循环。
     */
    private void drainLoop() {
        List<LogEvent> batch = new ArrayList<>(MAX_BATCH);
        long lastFlush = System.nanoTime();
        while (running.get() || !queue.isEmpty()) {
            try {
                LogEvent first = queue.poll(POLL_TIMEOUT_MS, TimeUnit.MILLISECONDS);
                if (first != null) {
                    batch.add(first);
                    queue.drainTo(batch, MAX_BATCH - 1);
                    for (LogEvent event : batch) {
                        write(event);
                    }
                    batch.clear();
                }
                long now = System.nanoTime();
                if (now - lastFlush >= FLUSH_INTERVAL_NANOS) {
                    flush();
                    lastFlush = now;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        flush();
    }

    /**
     * 写入单条事件。
     *
     * @param event 日志事件
     */
    private void write(LogEvent event) {
        String line = formatter.format(event);
        ChannelFileWriter channelWriter = writers.get(event.channel());
        if (channelWriter != null) {
            channelWriter.write(event, line);
        }
        if (event.level().isAtLeast(LogLevel.WARN) && event.channel() != LogChannel.ERROR) {
            errorWriter.write(event, line);
        }
        writtenCount.incrementAndGet();
        lastWriteNanos = System.nanoTime();
    }

    /**
     * 队列满时同步写入 ERROR 通道。
     *
     * @param event 日志事件
     */
    private void writeSynchronously(LogEvent event) {
        synchronized (syncWriteLock) {
            errorWriter.write(event, formatter.format(event));
            writtenCount.incrementAndGet();
            lastWriteNanos = System.nanoTime();
        }
    }
}
