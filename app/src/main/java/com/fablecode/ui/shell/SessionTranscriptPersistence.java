package com.fablecode.ui.shell;

import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.session.SessionTranscriptStore;
import com.fablecode.ui.conversation.ConversationItem;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.util.Duration;

import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * 会话正文快照的异步读写与节流落盘。
 *
 * <p>快照序列化在 JavaFX 线程由 {@link #snapshotSupplier} 完成，磁盘写入与读取各走一条
 * 单线程守护线程；写线程只保留最新一份待写快照，避免流式期间堆积任务。所有公开方法
 * 都在 JavaFX 线程调用（除写线程内部回调）。</p>
 */
final class SessionTranscriptPersistence {

    /** 流式期间快照节流间隔：约 1 秒写一次，崩溃时最多丢最后一段增量。 */
    private static final long SAVE_INTERVAL_NANOS = 1_000_000_000L;

    /** 长会话条目阈值：超过后整份快照序列化成本较高，降低流式落盘频率。 */
    private static final int LARGE_ITEM_THRESHOLD = 400;

    /** 长会话流式落盘最低间隔：约 5 秒一次，仍会在最后一次分片后补写。 */
    private static final long LARGE_SAVE_INTERVAL_NANOS = 5_000_000_000L;

    /** 关闭时等待快照落盘的上限；超时只记日志，不能阻塞退出。 */
    private static final long FLUSH_TIMEOUT_MS = 2_000;

    /** 本地会话正文快照存储；为 null 表示禁用持久化。 */
    private final SessionTranscriptStore store;

    /** 当前会话 id 来源；新会话在 Started 后回填。 */
    private final Supplier<String> sessionIdSupplier;

    /** 当前条目快照来源（在 JavaFX 线程调用）。 */
    private final Supplier<List<ConversationItem>> snapshotSupplier;

    /** 快照串行写入线程：磁盘 IO 不占 JavaFX 应用线程。 */
    private final ExecutorService writer;

    /** 快照串行读取线程：长会话 JSON 解析不占 JavaFX 应用线程。 */
    private final ExecutorService loader;

    /** 待写入快照：写线程只取最新一份，避免长会话序列化堆积。 */
    private final AtomicReference<TranscriptSnapshot> pending = new AtomicReference<>();

    /** 是否已有一个写任务在队列里（保证同一时刻只排一个）。 */
    private final AtomicBoolean writeScheduled = new AtomicBoolean(false);

    /** 流式尾段补写定时器：节流窗口内的分片在最后一次之后 1 秒补写。 */
    private final PauseTransition saveDelay = new PauseTransition(Duration.seconds(1));

    /** 上次快照时间（{@link System#nanoTime()}）。 */
    private long lastSaveNanos;

    SessionTranscriptPersistence(SessionTranscriptStore store,
            Supplier<String> sessionIdSupplier,
            Supplier<List<ConversationItem>> snapshotSupplier) {
        this.store = store;
        this.sessionIdSupplier = sessionIdSupplier;
        this.snapshotSupplier = snapshotSupplier;
        this.writer = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "fablecode-session-transcript");
            thread.setDaemon(true);
            return thread;
        });
        this.loader = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "fablecode-session-snapshot");
            thread.setDaemon(true);
            return thread;
        });
        this.saveDelay.setOnFinished(event -> save());
    }

    /**
     * 本地是否有可读取的会话快照。
     *
     * @param sessionId 会话 id
     * @return true 表示存储可用且快照存在
     */
    boolean hasSnapshot(String sessionId) {
        return store != null && sessionId != null && !sessionId.isBlank()
                && store.exists(sessionId);
    }

    /**
     * 后台读取本地快照，并在 JavaFX 线程回调结果。
     *
     * @param sessionId 会话 id
     * @param onLoaded  快照就绪回调（JavaFX 线程）
     * @return true 表示已接受读取任务
     */
    boolean loadAsync(String sessionId, Consumer<List<ConversationItem>> onLoaded) {
        if (!hasSnapshot(sessionId) || loader.isShutdown()) {
            return false;
        }
        loader.execute(() -> {
            List<ConversationItem> local = store.load(sessionId);
            Platform.runLater(() -> onLoaded.accept(local));
        });
        return true;
    }

    /**
     * 提交一份当前条目的本地快照。
     *
     * <p>在 JavaFX 线程复制不可变条目列表，实际 JSON 写入由单线程执行器串行完成；
     * 写线程只保留最新一份，避免长会话在流式期间堆积序列化任务。会话 ID 尚未拿到
     * （首次启动前）或尚未产生正文时跳过。</p>
     */
    void save() {
        if (store == null || writer.isShutdown()) {
            return;
        }
        String sessionId = sessionIdSupplier.get();
        if (sessionId == null || sessionId.isBlank()) {
            return;
        }
        List<ConversationItem> snapshot = snapshotSupplier.get();
        if (snapshot.isEmpty()) {
            return;
        }
        lastSaveNanos = System.nanoTime();
        saveDelay.stop();
        pending.set(new TranscriptSnapshot(sessionId, snapshot));
        scheduleWrite();
    }

    /**
     * 流式期间节流落盘：距上次快照满 1 秒立即写；否则在最后一次分片后补写一次，
     * 保证流式停止时尾段正文不会只留在内存里。
     *
     * @param itemCount 当前条目数
     */
    void saveThrottled(int itemCount) {
        long now = System.nanoTime();
        long interval = itemCount > LARGE_ITEM_THRESHOLD
                ? LARGE_SAVE_INTERVAL_NANOS : SAVE_INTERVAL_NANOS;
        long elapsed = now - lastSaveNanos;
        if (elapsed >= interval) {
            save();
        } else {
            long remainingMillis = Math.max(500L, (interval - elapsed) / 1_000_000L);
            saveDelay.setDuration(Duration.millis(remainingMillis));
            saveDelay.playFromStart();
        }
    }

    /**
     * 退出前同步落盘：先提交当前快照，再用空任务作为屏障等待写线程排空。
     * 超时只记日志，不阻塞退出。
     */
    void flush() {
        if (store == null || writer.isShutdown()) {
            return;
        }
        save();
        if (writer.isShutdown()) {
            return;
        }
        try {
            writer.submit(() -> {
            }).get(FLUSH_TIMEOUT_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (TimeoutException | ExecutionException e) {
            AppLog.warn(LogChannel.APP, "session_transcript_flush_failed error={0}", e.getMessage());
        }
    }

    /** 停止补写定时器、尽力落盘并关闭读写线程。 */
    void close() {
        saveDelay.stop();
        flush();
        writer.shutdown();
        loader.shutdownNow();
    }

    /** 排一个写任务；已有任务在跑时只更新待写快照。 */
    private void scheduleWrite() {
        if (writer.isShutdown()) {
            return;
        }
        if (writeScheduled.compareAndSet(false, true)) {
            writer.execute(this::drainWrites);
        }
    }

    /** 串行写线程：反复取最新快照，直到没有新的待写内容。 */
    private void drainWrites() {
        try {
            TranscriptSnapshot next;
            while ((next = pending.getAndSet(null)) != null) {
                store.save(next.sessionId(), next.items());
            }
        } finally {
            writeScheduled.set(false);
            // 与 save 的竞态：设置 false 前刚到的快照可能没排上任务。
            if (pending.get() != null) {
                scheduleWrite();
            }
        }
    }

    /**
     * 待写快照。
     *
     * @param sessionId 会话 ID
     * @param items     条目
     */
    private record TranscriptSnapshot(String sessionId, List<ConversationItem> items) {
    }
}
