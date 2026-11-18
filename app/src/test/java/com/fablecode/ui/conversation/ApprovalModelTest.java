package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18n;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 审批显示模型的测试：字段规范化、结果语义、以及「不能凭空造出协议选项」这条约束。
 *
 * <p>这些规则来自 {@code UI_DESIGN.md} §7.2：选项保留 optionId、Cancel 与 Reject 是不同语义、
 * 未知选项按原文展示而不是猜一个 allow/reject。</p>
 */
class ApprovalModelTest {

    /**
     * 请求的 null 字段被规范化，负的待处理计数归零。
     */
    @Test
    @DisplayName("Request fields are normalized")
    void requestNormalizesNulls() {
        ApprovalRequest request = new ApprovalRequest(null, null, null, null, null, -3);
        assertEquals("", request.requestId());
        assertEquals("", request.toolName());
        assertEquals("", request.target());
        assertEquals("", request.requestText());
        assertTrue(request.options().isEmpty());
        assertEquals(0, request.pendingCount());
        assertFalse(request.hasPendingMore());
        assertFalse(request.hasRequestText());
        assertFalse(request.hasOptions());
    }

    /**
     * 选项列表不可变，调用方改不到模型内部。
     */
    @Test
    @DisplayName("Options list is immutable")
    void requestCopiesOptions() {
        java.util.List<ApprovalOption> mutable = new java.util.ArrayList<>();
        mutable.add(ApprovalOption.allowOnce("allow_once", "Allow once"));
        ApprovalRequest request = new ApprovalRequest("r", "run_command", "cwd", "ls",
                mutable, 0);
        mutable.clear();
        assertEquals(1, request.options().size());
    }

    /**
     * 选项文案保持 Agent 原文（应用不翻译也不改写）。
     */
    @Test
    @DisplayName("Options keep protocol id and original text")
    void optionKeepsProtocolValues() {
        ApprovalOption option = ApprovalOption.allowAlways("always_allow_tool", "Immer erlauben");
        assertEquals("always_allow_tool", option.optionId());
        assertEquals("Immer erlauben", option.label());
        assertEquals(ApprovalOptionKind.ALLOW_ALWAYS, option.kind());
    }

    /**
     * 已知语义的结果带上对应 message key，且允许态可判定。
     */
    @Test
    @DisplayName("Result semantics and copy key")
    void decisionMapsToLabelKey() {
        assertTrue(ApprovalDecision.ALLOWED_ONCE.isAllowed());
        assertTrue(ApprovalDecision.ALWAYS_ALLOWED.isAllowed());
        assertFalse(ApprovalDecision.REJECTED.isAllowed());
        assertFalse(ApprovalDecision.CANCELLED.isAllowed());
        assertEquals(I18n.get(ApprovalDecision.CANCELLED.labelKey()),
                I18n.get("ui.approval.cancelled"));
    }

    /**
     * 自定义选项的结果没有 allow/reject 语义，只保留原文。
     */
    @Test
    @DisplayName("Custom option result does not impersonate allow/reject")
    void customResultHasNoDecision() {
        ApprovalResult result = ApprovalResult.custom("run_command", "cwd", "Retry with sudo");
        assertTrue(result.isCustom());
        assertNull(result.decision());
        assertEquals("Retry with sudo", result.label());
    }

    /**
     * 既没有语义也没有文案时退回「已取消」，避免出现无标题的结果行。
     */
    @Test
    @DisplayName("Empty result falls back to cancelled")
    void emptyResultFallsBackToCancelled() {
        ApprovalResult result = new ApprovalResult(null, null, null, null);
        assertEquals(ApprovalDecision.CANCELLED, result.decision());
        assertEquals("", result.label());
    }

    /**
     * 副标题在目标缺失时不留下多余分隔符。
     */
    @Test
    @DisplayName("Subtitle concatenation")
    void summaryJoinsToolAndTarget() {
        assertEquals("run_command \u00b7 C:\\work",
                ApprovalResult.of("run_command", "C:\\work", ApprovalDecision.REJECTED)
                        .summary(" \u00b7 "));
        assertEquals("run_command",
                ApprovalResult.of("run_command", "", ApprovalDecision.REJECTED)
                        .summary(" \u00b7 "));
        assertEquals("C:\\work",
                ApprovalResult.of("", "C:\\work", ApprovalDecision.REJECTED)
                        .summary(" \u00b7 "));
    }

    /**
     * 审批请求与结果都是对话条目，能被 sealed 层级覆盖（编译期约束的运行时体现）。
     */
    @Test
    @DisplayName("Approval entry belongs to the conversation stream")
    void approvalItemsAreConversationItems() {
        List<ConversationItem> items = List.of(
                new ApprovalRequest("r", "t", "g", "cmd", List.of(), 0),
                ApprovalResult.of("t", "g", ApprovalDecision.ALLOWED_ONCE));
        assertEquals(2, items.size());
    }
}
