package com.fablecode.logging;

/**
 * 日志事件监听器；回调发生在产生日志的线程，不得直接操作 JavaFX 节点。
 */
@FunctionalInterface
public interface LogListener {

    /**
     * 收到一条已进入内存缓冲的日志。
     *
     * @param event 日志事件
     */
    void onLog(LogEvent event);
}
