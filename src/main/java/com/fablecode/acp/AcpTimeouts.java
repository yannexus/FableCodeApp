package com.fablecode.acp;

/**
 * ACP 请求超时常量（毫秒）。
 *
 * <p>超时只保证不会无限等待；实际耗时随 Agent 与模型变化。</p>
 */
public final class AcpTimeouts {

    /** 普通请求默认超时。 */
    public static final long REQUEST_MS = 30_000L;

    /** {@code initialize} 超时。 */
    public static final long INITIALIZE_MS = 30_000L;

    /** {@code session/new} 超时（Agent 可能连接 MCP 服务器）。 */
    public static final long SESSION_NEW_MS = 60_000L;

    /** {@code session/prompt} 超时（模型推理与工具执行可能较慢）。 */
    public static final long PROMPT_MS = 180_000L;

    /** {@code session/load} 超时（历史回放可能包含大量消息与工具块）。 */
    public static final long SESSION_LOAD_MS = 120_000L;

    /** 关闭子进程时等待正常退出的秒数。 */
    public static final long CLOSE_GRACE_SECONDS = 5L;

    /** 工具类禁止实例化。 */
    private AcpTimeouts() {
    }
}
