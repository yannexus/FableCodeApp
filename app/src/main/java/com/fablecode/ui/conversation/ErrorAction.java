package com.fablecode.ui.conversation;

/**
 * 错误块上的一个动作。
 *
 * <p>文案走 i18n key 而不是直接存文本：动作标签随语言切换，模型保持可序列化的纯数据
 * （{@code UI_DESIGN.md} §11.4）。</p>
 *
 * @param kind     动作种类
 * @param labelKey 文案 key（来自 {@code I18nKeys}）
 */
public record ErrorAction(ErrorActionKind kind, String labelKey) {

    /**
     * 规范化字段，避免 null 进入视图层。
     */
    public ErrorAction {
        kind = kind == null ? ErrorActionKind.RETRY : kind;
        labelKey = labelKey == null ? "" : labelKey;
    }

    /**
     * 创建重连动作。
     *
     * @param labelKey 文案 key
     * @return 动作
     */
    public static ErrorAction reconnect(String labelKey) {
        return new ErrorAction(ErrorActionKind.RECONNECT, labelKey);
    }

    /**
     * 创建重试动作。
     *
     * @param labelKey 文案 key
     * @return 动作
     */
    public static ErrorAction retry(String labelKey) {
        return new ErrorAction(ErrorActionKind.RETRY, labelKey);
    }

    /**
     * 创建「查看日志」动作。
     *
     * @param labelKey 文案 key
     * @return 动作
     */
    public static ErrorAction openLogs(String labelKey) {
        return new ErrorAction(ErrorActionKind.OPEN_LOGS, labelKey);
    }

    /**
     * 创建「登录」动作。
     *
     * @param labelKey 文案 key
     * @return 动作
     */
    public static ErrorAction auth(String labelKey) {
        return new ErrorAction(ErrorActionKind.AUTH, labelKey);
    }
}
