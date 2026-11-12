package com.fablecode.ui.conversation;

/**
 * 系统提示行（原型 {@code .sys-note}）。
 *
 * <p>表达应用层事件（分支切换、任务取消、会话恢复等），低强调、单行、不冒充 Agent 消息，
 * 也**不会发给 Agent**。图标与文案都由调用方给出：文案一律走 i18n key，
 * 因此本记录只带 key 与格式化参数。</p>
 *
 * <p>{@code severity} 只影响呈现权重（中性 / 警告 / 危险），不改变「一行事实」这一形态：
 * 需要用户动手处理的故障用 {@link ErrorNotice}，不要用一长串更红的通知行代替（§10）。</p>
 *
 * @param severity   语义级别
 * @param messageKey message key（来自 {@code I18nKeys}）
 * @param arguments  {@link java.text.MessageFormat} 参数，可为空
 */
public record SystemNote(ErrorSeverity severity, String messageKey, Object[] arguments)
        implements ConversationItem {

    /**
     * 规范化字段，避免 null 进入视图层。
     */
    public SystemNote {
        severity = severity == null ? ErrorSeverity.INFO : severity;
        arguments = arguments == null ? new Object[0] : arguments.clone();
    }

    /**
     * 兼容构造：默认按信息级别呈现。
     *
     * @param messageKey message key
     * @param arguments  格式化参数
     */
    public SystemNote(String messageKey, Object[] arguments) {
        this(ErrorSeverity.INFO, messageKey, arguments);
    }

    /**
     * 创建无参数的系统提示。
     *
     * @param messageKey message key
     * @return 系统提示
     */
    public static SystemNote of(String messageKey) {
        return new SystemNote(ErrorSeverity.INFO, messageKey, new Object[0]);
    }

    /**
     * 创建带参数的信息级提示。
     *
     * @param messageKey message key
     * @param arguments  格式化参数
     * @return 系统提示
     */
    public static SystemNote info(String messageKey, Object... arguments) {
        return new SystemNote(ErrorSeverity.INFO, messageKey, arguments);
    }

    /**
     * 创建警告级提示（功能降级但可继续，例如日志不可写）。
     *
     * @param messageKey message key
     * @param arguments  格式化参数
     * @return 系统提示
     */
    public static SystemNote warning(String messageKey, Object... arguments) {
        return new SystemNote(ErrorSeverity.WARNING, messageKey, arguments);
    }

    /**
     * 创建错误级提示（失败事实，但还没到需要错误块 + 动作的程度）。
     *
     * @param messageKey message key
     * @param arguments  格式化参数
     * @return 系统提示
     */
    public static SystemNote error(String messageKey, Object... arguments) {
        return new SystemNote(ErrorSeverity.ERROR, messageKey, arguments);
    }

    /**
     * 参数副本（记录内的数组不暴露可变引用）。
     *
     * @return 参数副本
     */
    @Override
    public Object[] arguments() {
        return arguments.clone();
    }
}
