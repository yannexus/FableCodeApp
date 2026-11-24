package com.fablecode.ui.conversation;

/**
 * 提问字段中的一个可选答案。
 *
 * @param value 选项值（应答时原样回传）
 * @param label 选项展示文案（Agent 提供，不翻译）
 */
public record QuestionOption(String value, String label) {

    /**
     * 规范化字段，避免视图层出现 null 分支。
     */
    public QuestionOption {
        value = value == null ? "" : value;
        label = label == null ? "" : label;
    }
}
