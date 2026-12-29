package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.ui.conversation.ApprovalDecision;
import com.fablecode.ui.conversation.ApprovalOption;
import com.fablecode.ui.conversation.ApprovalOptionKind;
import com.fablecode.ui.conversation.ApprovalRequest;
import com.fablecode.ui.conversation.ApprovalResult;
import com.fablecode.ui.conversation.QuestionField;
import com.fablecode.ui.conversation.QuestionOption;
import com.fablecode.ui.conversation.QuestionRequest;
import com.fablecode.ui.conversation.QuestionResult;

import java.util.ArrayList;
import java.util.List;

/**
 * 协议权限 / 提问事件与界面审批 / 提问模型的映射。
 *
 * <p>只做字段转换与结果语义映射，不持有状态；等待态与条目更新仍由
 * {@link SessionController} 管理。</p>
 */
final class SessionRequestMappings {

    private SessionRequestMappings() {
    }

    /** 权限事件 → 审批请求（选项顺序与协议一致）。 */
    static ApprovalRequest approvalRequest(AcpSessionService.Event.PermissionRequested event) {
        List<ApprovalOption> options = new ArrayList<>();
        for (AcpSessionService.PermissionOption option : event.options()) {
            options.add(new ApprovalOption(option.optionId(), option.label(),
                    optionKind(option.kind())));
        }
        return new ApprovalRequest(event.requestId(), event.toolName(),
                event.target(), event.requestText(), options, event.pendingCount());
    }

    /** 用户选择 → 审批结果；自定义选项按原文回传。 */
    static ApprovalResult approvalResult(ApprovalRequest request, ApprovalOption option) {
        ApprovalDecision decision = decisionOf(option.kind());
        return decision == null
                ? ApprovalResult.custom(request.toolName(), request.target(), option.label())
                : ApprovalResult.of(request.toolName(), request.target(), decision);
    }

    /** 审批被取消（整条请求取消，对话里落成取消结果行）。 */
    static ApprovalResult cancelledApproval(ApprovalRequest request) {
        return ApprovalResult.of(request.toolName(), request.target(), ApprovalDecision.CANCELLED);
    }

    /**
     * 协议 kind → 视觉语义。
     *
     * @param kind 协议 kind
     * @return 语义档位
     */
    static ApprovalOptionKind optionKind(String kind) {
        return switch (kind == null ? "" : kind) {
            case "allow_once" -> ApprovalOptionKind.ALLOW_ONCE;
            case "allow_always" -> ApprovalOptionKind.ALLOW_ALWAYS;
            case "reject_once", "reject_always" -> ApprovalOptionKind.REJECT;
            default -> ApprovalOptionKind.OTHER;
        };
    }

    /**
     * 视觉语义 → 结果语义；自定义选项返回 {@code null}（按原文展示）。
     *
     * @param kind 选项语义
     * @return 结果语义
     */
    static ApprovalDecision decisionOf(ApprovalOptionKind kind) {
        return switch (kind) {
            case ALLOW_ONCE -> ApprovalDecision.ALLOWED_ONCE;
            case ALLOW_ALWAYS -> ApprovalDecision.ALWAYS_ALLOWED;
            case REJECT -> ApprovalDecision.REJECTED;
            case OTHER -> null;
        };
    }

    /** 提问事件 → 提问请求（字段与选项按协议原文保留）。 */
    static QuestionRequest questionRequest(AcpSessionService.Event.QuestionAsked event) {
        List<QuestionField> fields = new ArrayList<>();
        for (AcpSessionService.QuestionField source : event.fields()) {
            List<QuestionOption> options = new ArrayList<>();
            for (AcpSessionService.QuestionOption option : source.options()) {
                options.add(new QuestionOption(option.value(), option.label(),
                        option.description()));
            }
            fields.add(new QuestionField(source.key(), source.title(), source.description(),
                    source.type(), options, source.required(), source.custom(), source.minItems()));
        }
        return new QuestionRequest(event.requestId(), event.toolName(),
                event.question(), fields, event.pendingCount());
    }

    /** 提问被取消 / 未接受（不自动作答）。 */
    static QuestionResult dismissedQuestion(QuestionRequest request) {
        return new QuestionResult(request.toolName(), request.question(), false);
    }

    /** 用户提交提问答案后的结果行。 */
    static QuestionResult questionResult(QuestionRequest request, boolean accepted) {
        return new QuestionResult(request.toolName(), request.question(), accepted);
    }
}
