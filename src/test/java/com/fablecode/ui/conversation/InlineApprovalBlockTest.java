package com.fablecode.ui.conversation;

import com.fablecode.ui.theme.FableCodeTheme;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;

import javax.swing.JButton;
import javax.swing.SwingUtilities;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link InlineApprovalBlock} 的行为测试（headless，不创建窗口）。
 *
 * <p>只验证能从模型判定的事实：按钮集合完全由协议选项决定、视觉顺序（= Tab 顺序）是
 * 「取消 → 拒绝 → 自定义 → 始终允许 → 允许一次」、没有选项时只剩取消。</p>
 */
@DisabledIfSystemProperty(named = "java.awt.headless", matches = "false")
class InlineApprovalBlockTest {

    /**
     * 构造一个带四种断言的请求：拒绝、自定义、始终允许、允许一次（乱序给出）。
     *
     * @param pending 额外待处理数
     * @return 请求
     */
    private static ApprovalRequest request(int pending) {
        return new ApprovalRequest("req-1", "run_command", "C:\\work", "mvn -q compile",
                List.of(ApprovalOption.allowOnce("allow_once", "Allow once"),
                        new ApprovalOption("custom_choice", "Run in sandbox",
                                ApprovalOptionKind.OTHER),
                        ApprovalOption.allowAlways("allow_always", "Always allow"),
                        ApprovalOption.reject("reject_once", "Reject")),
                pending);
    }

    /**
     * 视觉顺序 = Tab 顺序：取消在最前，主按钮在最后。
     */
    @Test
    @DisplayName("按钮顺序：取消 → 拒绝 → 自定义 → 始终允许 → 允许一次")
    void buttonsFollowSafeTabOrder() throws Exception {
        runOnEdt(() -> {
            FableCodeTheme.install();
            InlineApprovalBlock block = new InlineApprovalBlock(request(1), "OpenCode");
            List<String> labels = block.actionButtons().stream().map(JButton::getText).toList();
            assertEquals(List.of("Cancel request", "Reject", "Run in sandbox",
                    "Always allow", "Allow once"), labels);
        });
    }

    /**
     * 没有协议选项时只留取消，不虚构批准按钮。
     */
    @Test
    @DisplayName("无选项时只有取消")
    void withoutOptionsOnlyCancel() throws Exception {
        runOnEdt(() -> {
            FableCodeTheme.install();
            ApprovalRequest empty = new ApprovalRequest("req-2", "read_file", "", "",
                    List.of(), 0);
            InlineApprovalBlock block = new InlineApprovalBlock(empty, "OpenCode");
            assertEquals(1, block.actionButtons().size());
            assertEquals("Cancel request", block.actionButtons().get(0).getText());
        });
    }

    /**
     * 点协议选项时回调带回原始 optionId（应用层据此应答，不能改写）。
     */
    @Test
    @DisplayName("回调保留协议 optionId")
    void decisionCarriesProtocolId() throws Exception {
        runOnEdt(() -> {
            FableCodeTheme.install();
            InlineApprovalBlock block = new InlineApprovalBlock(request(0), "OpenCode");
            AtomicReference<ApprovalOption> picked = new AtomicReference<>();
            block.onDecision(picked::set);

            block.actionButtons().stream()
                    .filter(button -> "Always allow".equals(button.getText()))
                    .findFirst().orElseThrow().doClick();

            assertEquals("allow_always", picked.get().optionId());
            assertEquals(ApprovalOptionKind.ALLOW_ALWAYS, picked.get().kind());
        });
    }

    /**
     * 取消走独立回调，不混进选项决策。
     */
    @Test
    @DisplayName("取消走独立回调")
    void cancelIsSeparateFromDecision() throws Exception {
        runOnEdt(() -> {
            FableCodeTheme.install();
            InlineApprovalBlock block = new InlineApprovalBlock(request(0), "OpenCode");
            java.util.concurrent.atomic.AtomicBoolean decided =
                    new java.util.concurrent.atomic.AtomicBoolean();
            java.util.concurrent.atomic.AtomicBoolean cancelled =
                    new java.util.concurrent.atomic.AtomicBoolean();
            block.onDecision(option -> decided.set(true));
            block.onCancel(() -> cancelled.set(true));

            block.actionButtons().get(0).doClick();

            assertTrue(cancelled.get());
            assertTrue(!decided.get(), "取消不应触发选项回调");
        });
    }

    /**
     * 在 EDT 上执行（Swing 组件必须在 EDT 创建）。
     *
     * @param block 待执行代码
     * @throws Exception EDT 上的异常
     */
    private static void runOnEdt(Runnable block) throws Exception {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> {
            try {
                block.run();
            } catch (Throwable error) {
                failure.set(error);
            }
        });
        if (failure.get() instanceof RuntimeException runtime) {
            throw runtime;
        }
        if (failure.get() instanceof Error error) {
            throw error;
        }
    }
}
