package com.fablecode.ui.conversation;

/**
 * 错误块上的动作种类。
 *
 * <p>种类只表达「这是哪种安全动作」，具体做不做、怎么做由应用层决定：
 * 视图层不得因为画了一个按钮就假定能力存在（{@code UI_DESIGN.md} §12）。
 * 重试语义只覆盖安全动作，不用于自动重放可能已执行的工具命令（§10）。</p>
 */
public enum ErrorActionKind {

    /** 重新建立连接（会话已失效时使用）。 */
    RECONNECT,

    /** 重发上一次请求（必须由用户明确点击触发）。 */
    RETRY,

    /** 打开日志/诊断抽屉，用于查看技术详情。 */
    OPEN_LOGS,

    /** 打开 ACP 认证入口（Agent 返回 auth_required 时使用；不随会话快照落盘）。 */
    AUTH
}
