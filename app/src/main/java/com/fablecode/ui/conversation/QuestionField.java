package com.fablecode.ui.conversation;

import java.util.List;

/**
 * 提问中的一个字段。
 *
 * <p>字段来自 Agent 的表单提问（OpenCode {@code question} 工具）；{@code key} 是应答时回传
 * 内容的字段键，{@code options} 为空时表示自由文本，{@code custom} 表示允许自定义答案。</p>
 *
 * @param key     字段键
 * @param title   字段标题
 * @param description 字段说明
 * @param type    字段类型：{@code string} / {@code multiselect}
 * @param options 可选答案；空列表表示自由文本
 * @param required 是否必填
 * @param custom  是否允许自定义答案
 * @param minItems 多选字段的最少选中数量；0 / 负数表示未约束
 */
public record QuestionField(String key, String title, String description, String type,
                            List<QuestionOption> options, boolean required, boolean custom, int minItems) {

    /**
     * 规范化字段，避免视图层出现 null 分支。
     */
    public QuestionField {
        key = key == null ? "" : key;
        title = title == null ? "" : title;
        description = description == null ? "" : description;
        type = type == null ? "string" : type;
        options = options == null ? List.of() : List.copyOf(options);
        // required / custom / minItems 为原始类型，不需要 null 归一化。
    }

    /**
     * 是否允许自由文本答案。
     *
     * @return true 表示允许
     */
    public boolean allowsCustomAnswer() {
        return custom || options.isEmpty();
    }

    /**
     * 多选字段所需的最少选中数量：必填时至少要选一项，否则按约束值。
     *
     * @return 所需数量；未约束时为 0
     */
    public int neededSelections() {
        if (!required) {
            return 0;
        }
        return Math.max(1, minItems);
    }
}
