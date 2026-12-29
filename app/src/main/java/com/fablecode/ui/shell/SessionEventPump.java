package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import javafx.animation.AnimationTimer;
import javafx.application.Platform;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * 服务事件的串行缓冲与按帧排空驱动。
 *
 * <p>服务回调线程只把事件放进无锁队列并投递一次 JavaFX 任务；帧驱动启动后每个脉冲
 * 最多消费一批事件，相邻同类增量先合并，避免同一帧内反复重建正文。</p>
 */
final class SessionEventPump {

    /** 串行事件缓冲：后台线程只入队，FX 每脉冲批量消费一次。 */
    private final Queue<AcpSessionService.Event> pendingEvents = new ConcurrentLinkedQueue<>();

    /** 是否已经安排启动帧驱动，避免每个事件都投递 runLater。 */
    private final AtomicBoolean frameScheduled = new AtomicBoolean(false);

    /** 消费单条事件的处理器（JavaFX 线程调用）。 */
    private final Consumer<AcpSessionService.Event> eventHandler;

    /** 控制器是否已关闭。 */
    private final BooleanSupplier isClosed;

    /** 是否仍在忙（发送中或恢复中）；空闲且队列排空后停止帧驱动。 */
    private final BooleanSupplier isBusy;

    /** 帧驱动：每脉冲最多排空一批事件，避免同一帧内反复重建正文。 */
    private AnimationTimer frameDriver;

    /** 帧驱动是否正在运行（只在 FX 线程读写）。 */
    private boolean frameDriverRunning;

    SessionEventPump(Consumer<AcpSessionService.Event> eventHandler,
            BooleanSupplier isClosed, BooleanSupplier isBusy) {
        this.eventHandler = eventHandler;
        this.isClosed = isClosed;
        this.isBusy = isBusy;
    }

    /** 入队一条事件并确保帧驱动会被唤醒。 */
    void offer(AcpSessionService.Event event) {
        pendingEvents.add(event);
        scheduleFrame();
    }

    /** 清空待处理事件。 */
    void clear() {
        pendingEvents.clear();
    }

    /** 按条件丢弃尚未处理的事件。 */
    void removeIf(Predicate<AcpSessionService.Event> filter) {
        pendingEvents.removeIf(filter);
    }

    /** 安排一次帧驱动启动；驱动启动后每脉冲只消费一批事件。 */
    private void scheduleFrame() {
        if (frameScheduled.compareAndSet(false, true)) {
            Platform.runLater(this::startFrameDriver);
        }
    }

    /** 在 FX 线程启动帧驱动；驱动运行期间不再为每个事件投递 runLater。 */
    private void startFrameDriver() {
        if (isClosed.getAsBoolean()) {
            frameScheduled.set(false);
            return;
        }
        if (frameDriver == null) {
            frameDriver = new AnimationTimer() {
                @Override
                public void handle(long now) {
                    drainFrame();
                }
            };
        }
        if (!frameDriverRunning) {
            frameDriver.start();
            frameDriverRunning = true;
        }
    }

    /**
     * 排空当前脉冲的一批事件。
     *
     * <p>与旧实现不同：本帧未排空的事件留到下一个脉冲继续，不再用
     * {@code Platform.runLater} 自己续跑。这样同一帧内不会连续执行多个批次，
     * 每批的全量 Markdown 重建与滚动布局都有机会被脉冲分开。</p>
     *
     * @return 本帧处理的事件数（回归用）
     */
    int drainFrame() {
        int processed = 0;
        int budget = 256;
        long deadline = System.nanoTime() + 6_000_000L;
        while (!isClosed.getAsBoolean() && budget-- > 0) {
            AcpSessionService.Event event = coalesceNext(pendingEvents);
            if (event == null) {
                break;
            }
            eventHandler.accept(event);
            processed++;
            if (System.nanoTime() >= deadline) {
                break;
            }
        }
        if (isClosed.getAsBoolean()) {
            pendingEvents.clear();
            stop();
            return processed;
        }
        if (pendingEvents.isEmpty() && !isBusy.getAsBoolean()) {
            stop();
            // 清掉标记后可能刚好有新事件入队，补一次调度，避免丢唤醒。
            if (!pendingEvents.isEmpty()) {
                scheduleFrame();
            }
        }
        return processed;
    }

    /** 停止帧驱动并释放调度标记。 */
    void stop() {
        if (frameDriver != null && frameDriverRunning) {
            frameDriver.stop();
            frameDriverRunning = false;
        }
        frameScheduled.set(false);
    }

    /**
     * 取出下一个事件；相邻同类增量合并为一个，不跨事件边界。
     *
     * @param queue 事件缓冲
     * @return 事件；队列为空时 {@code null}
     */
    static AcpSessionService.Event coalesceNext(Queue<AcpSessionService.Event> queue) {
        AcpSessionService.Event first = queue.poll();
        if (first == null) {
            return null;
        }
        if (first instanceof AcpSessionService.Event.TextChunk chunk) {
            StringBuilder merged = new StringBuilder(chunk.text());
            while (queue.peek() instanceof AcpSessionService.Event.TextChunk next) {
                queue.poll();
                merged.append(next.text());
            }
            return new AcpSessionService.Event.TextChunk(merged.toString());
        }
        if (first instanceof AcpSessionService.Event.ThoughtChunk chunk) {
            StringBuilder merged = new StringBuilder(chunk.text());
            while (queue.peek() instanceof AcpSessionService.Event.ThoughtChunk next) {
                queue.poll();
                merged.append(next.text());
            }
            return new AcpSessionService.Event.ThoughtChunk(merged.toString());
        }
        return first;
    }
}
