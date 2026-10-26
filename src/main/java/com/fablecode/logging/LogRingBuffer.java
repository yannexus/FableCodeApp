package com.fablecode.logging;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * 日志内存环形缓冲。
 *
 * <p>供 UI 日志面板读取，也在磁盘写入不可用时作为降级保存点。不直接读文件。</p>
 */
public final class LogRingBuffer {

    /** 环形缓冲容量。 */
    private final int capacity;

    /** 事件队列，按时间顺序保存。 */
    private final Deque<LogEvent> events;

    /**
     * 创建环形缓冲。
     *
     * @param capacity 容量
     */
    public LogRingBuffer(int capacity) {
        this.capacity = Math.max(1, capacity);
        this.events = new ArrayDeque<>(this.capacity);
    }

    /**
     * 追加事件；超出容量时丢弃最旧事件。
     *
     * @param event 日志事件
     */
    public synchronized void add(LogEvent event) {
        if (event == null) {
            return;
        }
        if (events.size() >= capacity) {
            events.removeFirst();
        }
        events.addLast(event);
    }

    /**
     * 获取当前快照。
     *
     * @return 按时间顺序的事件列表
     */
    public synchronized List<LogEvent> snapshot() {
        return new ArrayList<>(events);
    }

    /**
     * 当前事件数。
     *
     * @return 数量
     */
    public synchronized int size() {
        return events.size();
    }

    /**
     * 清空缓冲。
     */
    public synchronized void clear() {
        events.clear();
    }
}
