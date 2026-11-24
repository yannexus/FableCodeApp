package com.fablecode.ui.conversation;

/**
 * 提问字段中的一个可选答案。
 *
 * @param value       选项值（应答时原样回传）
 * @param label       选项展示文案（Agent 提供，不翻译）
 * @param description 选项说明（Agent 提供，不翻译；可为空）
 */
public record QuestionOption(String value, String label, String description) {

    /**
     * 规范化字段，避免视图层出现 null 分支。
     */
    public QuestionOption {
        value = value == null ? "" : value;
        label = label == null ? "" : label;
        description = description == null ? "" : description;
    }

    /**
     * 兼容无说明的调用点。
     *
     * @param value 选项值
     * @param label 选项展示文案
     */
    public QuestionOption(String value, String label) {
        this(value, label, "");
    }
}
