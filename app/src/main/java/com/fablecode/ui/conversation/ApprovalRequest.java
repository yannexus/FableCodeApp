package com.fablecode.ui.conversation;

import java.util.List;

/**
 * 一条待处理的权限请求（原型 {@code .approval}，{@code UI_DESIGN.md} §7）。
 *
 * <p>它是<b>应用层条目</b>，插在触发它的工具活动之后，既不并入 Agent 正文，也不冒充
 * Agent 消息。字段全部是已脱敏的展示值或 message key：{@code toolName} / {@code target} /
 * {@code requestText} 来自 Agent 数据，<b>不翻译</b>；标题、说明、按钮里只有应用自带的
 * 部分走 i18n。</p>
 *
 * <p>{@code options} 必须是协议实际给出的选项：视图不得自行补出 allow/reject 按钮，
 * 没有对应选项时就只留「取消」。</p>
 *
 * @param requestId    请求 ID（应答时定位请求，不展示）
 * @param toolName     工具名（如 {@code run_command}）
 * @param target       目标（工作目录/文件路径），空串表示未指定
 * @param requestText  请求原文（命令/代码，等宽展示，可为空串）
 * @param options      协议给出的选项（顺序即展示顺序）
 * @param pendingCount 除本条之外仍在排队的请求数（0 表示没有）
 */
public record ApprovalRequest(String requestId, String toolName, String target, String requestText,
                              List<ApprovalOption> options, int pendingCount)
        implements ConversationItem {

    /**
     * 规范化字段：文本不为 null，选项不可变，计数不为负。
     */
    public ApprovalRequest {
        requestId = requestId == null ? "" : requestId;
        toolName = toolName == null ? "" : toolName;
        target = target == null ? "" : target;
        requestText = requestText == null ? "" : requestText;
        options = options == null ? List.of() : List.copyOf(options);
        pendingCount = Math.max(0, pendingCount);
    }

    /**
     * 是否还有排队的请求。
     *
     * @return true 表示存在额外待处理请求
     */
    public boolean hasPendingMore() {
        return pendingCount > 0;
    }

    /**
     * 是否存在可展示的请求原文。
     *
     * @return true 表示有原文
     */
    public boolean hasRequestText() {
        return !requestText.isBlank();
    }

    /**
     * 是否提供了任何协议选项（没有时只能取消）。
     *
     * @return true 表示至少有一个选项
     */
    public boolean hasOptions() {
        return !options.isEmpty();
    }
}
