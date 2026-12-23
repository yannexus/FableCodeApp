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

    /**
     * 不设超时：用于 {@code session/prompt} 这类时长完全由 Agent 决定的长请求。
     *
     * <p>固定截止时间会在正常的慢推理 / 长工具执行时误判失败，而超时并不会终止 Agent 回合，
     * 于是界面进入 Failed、会话却继续产出。改用显式取消（{@code session/cancel}）或连接关闭
     * （子进程退出会失败所有待处理请求）作为终止条件。</p>
     */
    public static final long NO_TIMEOUT = 0L;

    /** {@code session/load} 超时（历史回放可能包含大量消息与工具块）。 */
    public static final long SESSION_LOAD_MS = 120_000L;

    /**
     * {@code authenticate} 超时：可能触发浏览器 / 设备码登录，由用户完成，给足 5 分钟。
     * 超时不会撤销 Agent 侧登录流程，用户重新触发即可。
     */
    public static final long AUTHENTICATE_MS = 300_000L;

    /** 用户取消后等待 Agent 协议收尾的宽限期；不是正常 prompt 截止时间。 */
    public static final long CANCEL_GRACE_MS = 2_000L;

    /** 关闭子进程时等待正常退出的秒数。 */
    public static final long CLOSE_GRACE_SECONDS = 5L;

    /** 工具类禁止实例化。 */
    private AcpTimeouts() {
    }
}
