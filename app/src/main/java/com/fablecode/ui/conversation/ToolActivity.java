package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18n;
import java.util.List;

/**
 * 一条工具活动的展示模型。
 *
 * <p>字段全部是「已翻译好/已脱敏的展示值」或 message key，视图层不再做任何判断：
 * 名称与目标的差异（{@code Edit} / {@code src/...}）来自 Agent 数据，不翻译；
 * 状态文案走 key，便于后续语言扩展。</p>
 *
 * @param name          工具显示名（来自 Agent 或 {@link ToolKind#defaultNameKey()} 的翻译结果），
 *                      可为空串表示用默认文案
 * @param nameKey       默认工具名 message key，{@code name} 为空时使用
 * @param target        目标展示值（路径/命令），可为空串
 * @param kind          图标档位
 * @param state         状态
 * @param statusKey 状态文案 message key；为 null 时用 {@link ToolState#defaultStatusKey()}
 * @param duration   耗时展示值（如 {@code 1.1s}），可为空串表示不显示
 * @param detailLines 展开后的详情行（已脱敏、已截断的原始输入/结果摘要）
 * @param command    行尾的次级命令文本（有任务描述时才显示），可为空串
 * @param additions  新增行数；未知为 {@code -1}
 * @param deletions  删除行数；未知为 {@code -1}
 */
public record ToolActivity(String name, String nameKey, String target, ToolKind kind,
                           ToolState state, String statusKey, String duration,
                           List<String> detailLines, String command,
                           int additions, int deletions) {

    /**
     * 规范化可选集合字段，避免视图层出现 null 分支。
     */
    public ToolActivity {
        target = target == null ? "" : target;
        duration = duration == null ? "" : duration;
        detailLines = detailLines == null ? List.of() : List.copyOf(detailLines);
        command = command == null ? "" : command;
        if (additions < 0 || deletions < 0) {
            additions = -1;
            deletions = -1;
        }
    }

    /**
     * 没有增删行统计时的便捷构造。
     */
    public ToolActivity(String name, String nameKey, String target, ToolKind kind,
                        ToolState state, String statusKey, String duration,
                        List<String> detailLines, String command) {
        this(name, nameKey, target, kind, state, statusKey, duration, detailLines, command,
                -1, -1);
    }

    /**
     * 没有次级命令文本与增删行统计时的便捷构造。
     *
     * @param name        工具显示名
     * @param nameKey     默认工具名 key
     * @param target      目标展示值
     * @param kind        图标档位
     * @param state       状态
     * @param statusKey   状态文案 key
     * @param duration    耗时展示值
     * @param detailLines 详情行
     */
    public ToolActivity(String name, String nameKey, String target, ToolKind kind,
                        ToolState state, String statusKey, String duration,
                        List<String> detailLines) {
        this(name, nameKey, target, kind, state, statusKey, duration, detailLines, "",
                -1, -1);
    }

    /**
     * 当前详情字符数（各行长度之和）；用于会话级详情预算。
     *
     * @return 字符数
     */
    public int detailChars() {
        int total = 0;
        for (String line : detailLines) {
            if (line != null) {
                total += line.length();
            }
        }
        return total;
    }

    /**
     * 去掉展开详情、保留摘要字段的副本。
     *
     * @return 无详情的活动；本来就没有详情时返回自身
     */
    public ToolActivity withoutDetails() {
        if (detailLines.isEmpty()) {
            return this;
        }
        return new ToolActivity(name, nameKey, target, kind, state, statusKey, duration,
                List.of(), command, additions, deletions);
    }

    /**
     * 是否存在可展示的增删行统计。
     *
     * <p>只有编辑 / 写入类工具才展示 {@code +N -N}；读取文本、命令输出里恰好出现
     * {@code +}/{@code -} 开头的行，不能被误当成 diff 统计显示在 Read 等行尾。</p>
     *
     * @return true 表示编辑类工具且新增 / 删除行数均已知
     */
    public boolean hasLineStats() {
        return (kind == ToolKind.EDIT || kind == ToolKind.WRITE)
                && additions >= 0 && deletions >= 0;
    }

    /**
     * 是否存在可展开的详情。
     *
     * @return true 表示可展开
     */
    public boolean hasDetail() {
        return !detailLines.isEmpty();
    }

    /**
     * 工具显示名：优先 Agent 给出的名称，否则用类型默认文案。
     *
     * @return 可直接展示的名称
     */
    public String displayName() {
        if (name != null && !name.isBlank()) {
            return name;
        }
        String key = nameKey == null || nameKey.isBlank() ? kind.defaultNameKey() : nameKey;
        return I18n.get(key);
    }
}
