package com.fablecode.ui.conversation;

import java.util.List;
import java.util.Objects;

/**
 * 对话流内的错误/降级提示（{@code UI_DESIGN.md} §10）。
 *
 * <p>与 {@link SystemNote} 的分工：系统通知是「一行事实」，错误块是「需要用户处理的故障」。
 * 错误块带影响说明、明确的安全动作与可复制的技术详情，并且<b>不会自动消失</b>——
 * 一闪而过的错误等于没提示（§10）。</p>
 *
 * <p>动作由调用方按故障类型给出：视图不发明按钮，{@code actions} 为空时只展示说明与详情。
 * 技术详情只放错误码、关联 ID 与脱敏后的消息，不放令牌、路径外的敏感值（§10）。</p>
 *
 * @param severity     语义级别
 * @param titleKey     摘要文案 key（一句话说清发生了什么）
 * @param titleArgs    {@link java.text.MessageFormat} 参数，可为空
 * @param impactKey    影响与下一步文案 key
 * @param technicalDetail 技术详情原文（已脱敏，可为空串）
 * @param actions      安全动作列表，可为空
 */
public record ErrorNotice(ErrorSeverity severity, String titleKey, Object[] titleArgs,
                          String impactKey, String technicalDetail, List<ErrorAction> actions)
        implements ConversationItem {

    /**
     * 规范化字段：数组与列表都不暴露可变引用。
     */
    public ErrorNotice {
        severity = severity == null ? ErrorSeverity.ERROR : severity;
        titleKey = titleKey == null ? "" : titleKey;
        titleArgs = titleArgs == null ? new Object[0] : titleArgs.clone();
        impactKey = impactKey == null ? "" : impactKey;
        technicalDetail = technicalDetail == null ? "" : technicalDetail;
        actions = actions == null ? List.of() : List.copyOf(actions);
    }

    /**
     * 创建一条只有摘要与影响说明的错误。
     *
     * @param severity  语义级别
     * @param titleKey  摘要文案 key
     * @param impactKey 影响与下一步文案 key
     * @return 错误块模型
     */
    public static ErrorNotice of(ErrorSeverity severity, String titleKey, String impactKey) {
        return new ErrorNotice(severity, titleKey, new Object[0], impactKey, "", List.of());
    }

    /**
     * 复制并追加一个动作。
     *
     * @param action 动作
     * @return 新的错误块模型
     */
    public ErrorNotice withAction(ErrorAction action) {
        if (action == null) {
            return this;
        }
        List<ErrorAction> merged = new java.util.ArrayList<>(actions);
        merged.add(action);
        return new ErrorNotice(severity, titleKey, titleArgs, impactKey, technicalDetail, merged);
    }

    /**
     * 复制并设置技术详情。
     *
     * @param detail 已脱敏的技术详情
     * @return 新的错误块模型
     */
    public ErrorNotice withTechnicalDetail(String detail) {
        return new ErrorNotice(severity, titleKey, titleArgs, impactKey, detail, actions);
    }

    /**
     * 是否带技术详情（决定详情入口是否出现）。
     *
     * @return true 表示有详情可看
     */
    public boolean hasTechnicalDetail() {
        return !technicalDetail.isBlank();
    }

    /**
     * 参数副本。
     *
     * @return 参数副本
     */
    @Override
    public Object[] titleArgs() {
        return titleArgs.clone();
    }

    /**
     * 判断两条提示是否是同一个故障（按内容比对，用于去重避免同一错误重复堆叠）。
     *
     * @param other 另一条
     * @return true 表示摘要、影响与技术详情都一致
     */
    public boolean sameAs(ErrorNotice other) {
        return other != null
                && severity == other.severity
                && Objects.equals(titleKey, other.titleKey)
                && Objects.equals(impactKey, other.impactKey)
                && Objects.equals(technicalDetail, other.technicalDetail);
    }
}
