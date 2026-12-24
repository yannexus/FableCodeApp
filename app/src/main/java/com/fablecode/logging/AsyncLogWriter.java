package com.fablecode.logging;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

    /** 紧急降级队列容量：主队列满时 WARN / ERROR 转由独立线程写 ERROR 通道。 */
    private static final int EMERGENCY_QUEUE_CAPACITY = 1024;

    /** 运行期目录清理间隔（纳秒）。 */
    private static final long CLEANUP_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(60);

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

    /** 主队列满时的高优先级降级队列。 */
    private final BlockingQueue<LogEvent> emergencyQueue;

    /** 是否已进入关闭流程；关闭后提交直接计为丢弃。 */
    private final AtomicBoolean closed = new AtomicBoolean();

    /** 入队与关闭互斥，避免关闭排空后仍有并发提交丢失。 */
    private final Object offerLock = new Object();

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

    /** 高优先级降级写入线程。 */
    private final Thread emergencyThread;

    /** 最近一次目录清理时间（纳秒）。 */
    private volatile long lastCleanupNanos = System.nanoTime();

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
        this.emergencyQueue = new ArrayBlockingQueue<>(EMERGENCY_QUEUE_CAPACITY);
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
        this.emergencyThread = new Thread(this::emergencyLoop, "fablecode-log-fallback");
        this.emergencyThread.setDaemon(true);
        this.emergencyThread.start();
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
        if (closed.get()) {
            droppedCount.incrementAndGet();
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
        boolean accepted;
        synchronized (offerLock) {
            if (closed.get()) {
                droppedCount.incrementAndGet();
                return;
            }
            accepted = queue.offer(event);
        }
        if (accepted) {
            return;
        }
        if (event.level().isAtLeast(LogLevel.WARN)) {
            // 不阻塞调用线程（可能是 FX / 协议线程）：交给独立的降级线程写 ERROR 通道。
            if (!emergencyQueue.offer(event)) {
                droppedCount.incrementAndGet();
            }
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
            if (queue.isEmpty() && emergencyQueue.isEmpty()
                    && System.nanoTime() - lastWriteNanos > TimeUnit.MILLISECONDS.toNanos(100L)) {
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
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        running.set(false);
        try {
            writerThread.join(5_000L);
            if (writerThread.isAlive()) {
                writerThread.interrupt();
                writerThread.join(1_000L);
            }
            emergencyThread.join(1_000L);
            if (emergencyThread.isAlive()) {
                emergencyThread.interrupt();
                emergencyThread.join(1_000L);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        // 关闭后 submit 会被 closed 拦截，这里可以安全排空两个队列，不再有新事件进入。
        synchronized (offerLock) {
            LogEvent remaining;
            while ((remaining = queue.poll()) != null) {
                write(remaining);
            }
            while ((remaining = emergencyQueue.poll()) != null) {
                writeSynchronously(remaining);
            }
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
                if (now - lastCleanupNanos >= CLEANUP_INTERVAL_NANOS) {
                    runScheduledCleanup();
                    lastCleanupNanos = now;
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        flush();
    }

    /**
     * 高优先级降级写入循环：只在主队列饱和时使用，避免阻塞日志调用线程。
     */
    private void emergencyLoop() {
        while (running.get() || !emergencyQueue.isEmpty()) {
            try {
                LogEvent event = emergencyQueue.poll(POLL_TIMEOUT_MS, TimeUnit.MILLISECONDS);
                if (event != null) {
                    writeSynchronously(event);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
    }

    /**
     * 运行期按保留期与目录总量上限清理旧日志，跳过当前打开的文件。
     */
    private void runScheduledCleanup() {
        Set<Path> active = new HashSet<>();
        for (ChannelFileWriter channelWriter : writers.values()) {
            Path file = channelWriter.activeFile();
            if (file != null) {
                active.add(file);
            }
        }
        LogStorageCleaner.cleanup(config.logDirectory(), config, active);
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
