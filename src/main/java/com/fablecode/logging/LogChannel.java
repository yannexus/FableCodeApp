package com.fablecode.logging;

/**
 * 日志通道。
 *
 * <p>每个通道最终对应一个独立日志文件；{@link #ERROR} 是所有 WARNING 及以上级别的汇总副本。</p>
 */
public enum LogChannel {
    /** 应用生命周期、配置加载、i18n 与 UI 关键操作。 */
    APP,
    /** JSON-RPC 收发元数据（不记录密钥与用户消息）。 */
    ACP,
    /** CLI 子进程标准错误原样内容。 */
    AGENT_STDERR,
    /** 子进程启动、退出、PID 与强制终止记录。 */
    PROCESS,
    /** Git 探测、分支刷新与切换审计。 */
    GIT,
    /** 所有通道 WARNING 及以上的汇总。 */
    ERROR
}
