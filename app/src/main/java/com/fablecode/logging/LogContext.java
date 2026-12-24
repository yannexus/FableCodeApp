package com.fablecode.logging;

/**
 * 日志结构化上下文：当前线程在日志中自动附加 sessionId / agentId / requestId。
 *
 * <p>典型用法是用 try-with-resources 包住一段会话或回合任务：</p>
 * <pre>{@code
 * try (LogContext.Scope ignored = LogContext.open(sessionId, agentId, requestId)) {
 *     ...
 *     LogContext.setSessionId(newSessionId);
 * }
 * }</pre>
 */
public final class LogContext {

    /** 当前线程上下文；退出作用域时恢复上一层。 */
    private static final ThreadLocal<Context> CURRENT = new ThreadLocal<>();

    /** 工具类禁止实例化。 */
    private LogContext() {
    }

    /**
     * 三个上下文字段的不可变快照。
     *
     * @param sessionId 会话 id；未知为空串
     * @param agentId   Agent id；未知为空串
     * @param requestId 请求 / 回合 id；未知为空串
     */
    public record Context(String sessionId, String agentId, String requestId) {

        /** 空上下文。 */
        public static final Context EMPTY = new Context("", "", "");

        /** 归一化 null 为空白。 */
        public Context {
            sessionId = sessionId == null ? "" : sessionId;
            agentId = agentId == null ? "" : agentId;
            requestId = requestId == null ? "" : requestId;
        }

        /**
         * 是否没有任何上下文。
         *
         * @return 全空时为 {@code true}
         */
        public boolean isEmpty() {
            return sessionId.isEmpty() && agentId.isEmpty() && requestId.isEmpty();
        }
    }

    /**
     * 作用域句柄；关闭时恢复进入前的线程上下文。
     */
    public static final class Scope implements AutoCloseable {

        /** 进入作用域前的上下文。 */
        private final Context previous;

        /** 是否已关闭。 */
        private boolean closed;

        /** 构造。 */
        private Scope(Context previous) {
            this.previous = previous;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            if (previous == null || previous.isEmpty()) {
                CURRENT.remove();
            } else {
                CURRENT.set(previous);
            }
        }
    }

    /**
     * 进入一个日志上下作用域。
     *
     * @param sessionId 会话 id
     * @param agentId   Agent id
     * @param requestId 请求 / 回合 id
     * @return 作用域句柄
     */
    public static Scope open(String sessionId, String agentId, String requestId) {
        Context previous = CURRENT.get();
        Context next = new Context(sessionId, agentId, requestId);
        if (next.isEmpty()) {
            CURRENT.remove();
        } else {
            CURRENT.set(next);
        }
        return new Scope(previous);
    }

    /**
     * 当前线程上下文。
     *
     * @return 上下文快照；未设置时返回空上下文
     */
    public static Context current() {
        Context context = CURRENT.get();
        return context == null ? Context.EMPTY : context;
    }

    /**
     * 当前作用域内更新会话 id。
     *
     * @param sessionId 新会话 id
     */
    public static void setSessionId(String sessionId) {
        Context current = current();
        update(new Context(sessionId, current.agentId(), current.requestId()));
    }

    /**
     * 当前作用域内更新 Agent id。
     *
     * @param agentId 新 Agent id
     */
    public static void setAgentId(String agentId) {
        Context current = current();
        update(new Context(current.sessionId(), agentId, current.requestId()));
    }

    /**
     * 当前作用域内更新请求 / 回合 id。
     *
     * @param requestId 新请求 id
     */
    public static void setRequestId(String requestId) {
        Context current = current();
        update(new Context(current.sessionId(), current.agentId(), requestId));
    }

    /** 写入下一层上下文；空上下文等价于清理。 */
    private static void update(Context next) {
        if (next.isEmpty()) {
            CURRENT.remove();
        } else {
            CURRENT.set(next);
        }
    }
}