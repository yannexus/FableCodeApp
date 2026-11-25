package com.fablecode.acp;

import java.util.Map;

/**
 * 权限决策。
 *
 * @param optionId 选中的选项 ID；{@code null} 表示取消（cancelled outcome）
 * @param followUp 需在本权限回传完成后再发的厂商扩展请求；普通权限为 {@code null}
 */
public record AcpPermissionDecision(String optionId, CodeBuddyFollowUp followUp) {

    /**
     * CodeBuddy {@code AskUserQuestion} 的答案回传请求。
     *
     * <p>该工具经 {@code session/request_permission} 提问，但答案必须另发
     * {@code _codebuddy.ai/resolveInterruption}；紧跟在本权限决策回传之后发送，顺序不能颠倒。</p>
     *
     * @param toolCallId 工具调用 id
     * @param decision   {@code allow} / {@code deny}
     * @param answers    问题原文 → 答案；取消时为 {@code null}
     */
    public record CodeBuddyFollowUp(String toolCallId, String decision, Map<String, Object> answers) {
    }

    /**
     * 保持原有构造点：无 follow-up 的普通决策。
     *
     * @param optionId 选中的选项 ID
     */
    public AcpPermissionDecision(String optionId) {
        this(optionId, null);
    }

    /**
     * 选择某个选项。
     *
     * @param optionId 选项 ID
     * @return 决策
     */
    public static AcpPermissionDecision select(String optionId) {
        if (optionId == null || optionId.isBlank()) {
            throw new IllegalArgumentException("optionId must not be blank");
        }
        return new AcpPermissionDecision(optionId);
    }

    /**
     * 取消当前权限请求。
     *
     * @return 决策
     */
    public static AcpPermissionDecision cancelled() {
        return new AcpPermissionDecision(null);
    }

    /**
     * CodeBuddy AskUserQuestion：先在权限层回 {@code allow} / {@code reject}，
     * 再由客户端补发 {@code _codebuddy.ai/resolveInterruption}。
     *
     * @param permissionOptionId 权限层选项 ID（allow / reject）
     * @param toolCallId         工具调用 id
     * @param decision           resolveInterruption 的 decision（allow / deny）
     * @param answers            答案映射；取消时传 {@code null}
     * @return 决策
     */
    public static AcpPermissionDecision codeBuddyQuestion(String permissionOptionId, String toolCallId,
        String decision, Map<String, Object> answers) {
        return new AcpPermissionDecision(permissionOptionId,
                new CodeBuddyFollowUp(toolCallId, decision, answers));
    }

    /**
     * 是否取消。
     *
     * @return 取消为 {@code true}
     */
    public boolean isCancelled() {
        return optionId == null;
    }
}
