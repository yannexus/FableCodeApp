package com.fablecode.ui.conversation;

import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.theme.FableCodeTheme;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;

import javax.swing.JButton;
import javax.swing.SwingUtilities;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ErrorNoticeBlock} 的行为测试（headless，不创建窗口）。
 *
 * <p>只验证能从模型判定的事实：动作完全来自模型（视图不发明按钮）、点击回传正确的动作种类、
 * 技术详情默认折叠且可展开、没有详情时不留一个点不动的入口
 * （{@code UI_DESIGN.md} §10 / §12）。</p>
 */
@DisabledIfSystemProperty(named = "java.awt.headless", matches = "false")
class ErrorNoticeBlockTest {

    /**
     * 构造一条带技术详情与两个安全动作的错误。
     *
     * @return 错误模型
     */
    private static ErrorNotice notice() {
        return ErrorNotice.of(ErrorSeverity.ERROR, I18nKeys.UI_ERROR_CONNECTION_LOST,
                        I18nKeys.UI_ERROR_CONNECTION_LOST_IMPACT)
                .withTechnicalDetail("code acp.process_exited\nexit 1")
                .withAction(ErrorAction.openLogs(I18nKeys.UI_ERROR_OPEN_LOGS))
                .withAction(ErrorAction.reconnect(I18nKeys.UI_ERROR_RECONNECT));
    }

    /**
     * 动作行只渲染模型给出的动作，且主行动排在最后（与审批块的顺序约定一致）。
     */
    @Test
    @DisplayName("动作按钮完全来自模型：次要动作在前，主行动在后")
    void buttonsComeFromModel() throws Exception {
        runOnEdt(() -> {
            FableCodeTheme.install();
            ErrorNoticeBlock block = new ErrorNoticeBlock(notice());
            List<String> labels = block.actionButtons().stream().map(JButton::getText).toList();
            assertEquals(List.of("Open logs", "Reconnect"), labels);
        });
    }

    /**
     * 没有动作时不留任何按钮：视图不虚构「重试」这类能力。
     */
    @Test
    @DisplayName("无动作时不渲染按钮")
    void withoutActionsNoButtons() throws Exception {
        runOnEdt(() -> {
            FableCodeTheme.install();
            ErrorNoticeBlock block = new ErrorNoticeBlock(ErrorNotice.of(ErrorSeverity.WARNING,
                    I18nKeys.UI_ERROR_CONNECTION_LOST,
                    I18nKeys.UI_ERROR_CONNECTION_LOST_IMPACT));
            assertTrue(block.actionButtons().isEmpty());
        });
    }

    /**
     * 点击动作回传对应的种类（应用层据此决定是否真的重连）。
     */
    @Test
    @DisplayName("点击动作回传正确种类")
    void actionCarriesKind() throws Exception {
        runOnEdt(() -> {
            FableCodeTheme.install();
            ErrorNoticeBlock block = new ErrorNoticeBlock(notice());
            AtomicReference<ErrorAction> fired = new AtomicReference<>();
            block.onAction(fired::set);

            block.actionButtons().stream()
                    .filter(button -> "Reconnect".equals(button.getText()))
                    .findFirst().orElseThrow().doClick();

            assertNotNull(fired.get());
            assertEquals(ErrorActionKind.RECONNECT, fired.get().kind());
        });
    }

    /**
     * 技术详情默认折叠：错误摘要先说话，细节按需展开（§10）。
     */
    @Test
    @DisplayName("技术详情默认折叠，可展开可收起")
    void detailsToggle() throws Exception {
        runOnEdt(() -> {
            FableCodeTheme.install();
            ErrorNoticeBlock block = new ErrorNoticeBlock(notice());
            JButton toggle = block.detailsToggleButton();
            assertNotNull(toggle);
            assertFalse(block.isDetailsExpanded());
            assertEquals("Show details", toggle.getText());

            toggle.doClick();
            assertTrue(block.isDetailsExpanded());
            assertEquals("Hide details", toggle.getText());

            toggle.doClick();
            assertFalse(block.isDetailsExpanded());
            assertEquals("Show details", toggle.getText());
        });
    }

    /**
     * 没有技术详情时不留详情入口（点了也没内容的按钮比没有更糟）。
     */
    @Test
    @DisplayName("无技术详情时没有详情入口")
    void withoutDetailNoToggle() throws Exception {
        runOnEdt(() -> {
            FableCodeTheme.install();
            ErrorNoticeBlock block = new ErrorNoticeBlock(ErrorNotice.of(ErrorSeverity.ERROR,
                    I18nKeys.UI_ERROR_CONNECTION_LOST,
                    I18nKeys.UI_ERROR_CONNECTION_LOST_IMPACT));
            assertNull(block.detailsToggleButton());
            // 无详情时「展开」是空操作，不能把状态翻成已展开。
            block.expandDetails();
            assertFalse(block.isDetailsExpanded());
        });
    }

    /**
     * 同级重复提示按内容判定为同一条，便于追加前去重。
     */
    @Test
    @DisplayName("同内容提示判为同一条，级别不同则不是")
    void sameAsComparesContent() {
        ErrorNotice first = notice();
        ErrorNotice second = notice();
        assertTrue(first.sameAs(second), "内容一致应判为同一条");
        assertFalse(first.sameAs(new ErrorNotice(ErrorSeverity.WARNING, first.titleKey(),
                first.titleArgs(), first.impactKey(), first.technicalDetail(), first.actions())),
                "级别不同不能当成同一条");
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
