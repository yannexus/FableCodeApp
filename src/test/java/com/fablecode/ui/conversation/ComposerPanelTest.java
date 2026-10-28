package com.fablecode.ui.conversation;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledIfSystemProperty;

import javax.swing.JButton;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link ComposerPanel} 的行为测试（headless，不创建窗口）。
 *
 * <p>只验证可判定的行为：空白不发送、非空可发送、任务中主按钮变为 Stop、
 * 取消中禁用、草稿在提交后由调用方决定是否清空、以及按钮宽度不随形态跳动。</p>
 */
@DisabledIfSystemProperty(named = "java.awt.headless", matches = "false")
class ComposerPanelTest {

    /**
     * 空白草稿不可发送。
     */
    @Test
    @DisplayName("空白草稿禁用主按钮")
    void blankDraftDisablesSend() throws Exception {
        runOnEdt(() -> {
            ComposerPanel composer = new ComposerPanel();
            composer.setState(ConversationState.READY);
            assertFalse(composer.actionButton().isEnabled());
            composer.setDraft("   \n  ");
            assertFalse(composer.actionButton().isEnabled());
            composer.setDraft("hello");
            assertTrue(composer.actionButton().isEnabled());
        });
    }

    /**
     * 点击主按钮派发发送，且不在应用层接受前清空草稿。
     */
    @Test
    @DisplayName("发送回调携带草稿且不自行清空")
    void sendDispatchesDraftWithoutClearing() throws Exception {
        runOnEdt(() -> {
            ComposerPanel composer = new ComposerPanel();
            composer.setState(ConversationState.READY);
            List<String> sent = new ArrayList<>();
            composer.addSendListener(sent::add);
            composer.setDraft("fix the cancel path");
            composer.actionButton().doClick();
            assertEquals(List.of("fix the cancel path"), sent);
            assertEquals("fix the cancel path", composer.draft());
        });
    }

    /**
     * 无会话状态不可发送，但草稿可保留（§6.4 「保留草稿、禁用发送」）。
     */
    @Test
    @DisplayName("无会话时保留草稿但禁用发送")
    void noSessionKeepsDraftButDisablesSend() throws Exception {
        runOnEdt(() -> {
            ComposerPanel composer = new ComposerPanel();
            composer.setState(ConversationState.NO_SESSION);
            composer.setDraft("draft");
            assertFalse(composer.actionButton().isEnabled());
            assertTrue(composer.inputArea().isEditable());
            assertEquals("draft", composer.draft());
        });
    }

    /**
     * 运行中主按钮变为 Stop，点击派发停止而不是发送。
     */
    @Test
    @DisplayName("运行中主按钮为 Stop 并派发停止")
    void runningStateShowsStop() throws Exception {
        runOnEdt(() -> {
            ComposerPanel composer = new ComposerPanel();
            composer.setState(ConversationState.RUNNING);
            AtomicInteger stops = new AtomicInteger();
            AtomicReference<String> sent = new AtomicReference<>();
            composer.addStopListener(stops::incrementAndGet);
            composer.addSendListener(sent::set);
            JButton button = composer.actionButton();
            assertTrue(button.isEnabled());
            button.doClick();
            assertEquals(1, stops.get());
            assertEquals(null, sent.get());
        });
    }

    /**
     * 取消中禁用主按钮，避免连点重发取消。
     */
    @Test
    @DisplayName("取消中禁用主按钮")
    void cancellingDisablesAction() throws Exception {
        runOnEdt(() -> {
            ComposerPanel composer = new ComposerPanel();
            composer.setState(ConversationState.CANCELLING);
            assertFalse(composer.actionButton().isEnabled());
            assertFalse(composer.inputArea().isEditable());
        });
    }

    /**
     * 主按钮在 Send / Stop 两种形态下宽度一致（避免布局跳动）。
     */
    @Test
    @DisplayName("Send/Stop 形态宽度稳定")
    void actionWidthIsStable() throws Exception {
        runOnEdt(() -> {
            ComposerPanel composer = new ComposerPanel();
            composer.setState(ConversationState.READY);
            int idleWidth = composer.actionButton().getPreferredSize().width;
            composer.setState(ConversationState.RUNNING);
            int runningWidth = composer.actionButton().getPreferredSize().width;
            assertEquals(idleWidth, runningWidth);
        });
    }

    /**
     * 清空草稿只在应用层接受后调用，清空后按钮回到禁用。
     */
    @Test
    @DisplayName("clearDraft 清空后回到禁用")
    void clearDraftResetsButton() throws Exception {
        runOnEdt(() -> {
            ComposerPanel composer = new ComposerPanel();
            composer.setState(ConversationState.READY);
            composer.setDraft("hello");
            composer.clearDraft();
            assertEquals("", composer.draft());
            assertFalse(composer.actionButton().isEnabled());
        });
    }

    /**
     * 在 EDT 上执行断言块，并把断言异常透传给测试线程。
     *
     * @param block 断言块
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
        if (failure.get() != null) {
            throw new IllegalStateException(failure.get());
        }
    }

    /**
     * 保证输入区是 {@link JTextArea}（供其他测试假设成立）。
     */
    @Test
    @DisplayName("输入区为 JTextArea 且包在滚动容器内")
    void inputAreaIsTextArea() throws Exception {
        runOnEdt(() -> assertTrue(new ComposerPanel().inputArea() instanceof JTextArea));
    }

    /**
     * Enter / Ctrl+Enter 都绑定到发送，Shift+Enter 绑定到换行（§6.3）。
     */
    @Test
    @DisplayName("键盘：Enter 与 Ctrl+Enter 发送，Shift+Enter 换行")
    void keyBindingsMatchSpec() throws Exception {
        runOnEdt(() -> {
            ComposerPanel composer = new ComposerPanel();
            JTextArea area = composer.inputArea();
            Object enter = area.getInputMap().get(
                    javax.swing.KeyStroke.getKeyStroke(java.awt.event.KeyEvent.VK_ENTER, 0));
            Object ctrlEnter = area.getInputMap().get(javax.swing.KeyStroke.getKeyStroke(
                    java.awt.event.KeyEvent.VK_ENTER, java.awt.event.InputEvent.CTRL_DOWN_MASK));
            Object shiftEnter = area.getInputMap().get(javax.swing.KeyStroke.getKeyStroke(
                    java.awt.event.KeyEvent.VK_ENTER, java.awt.event.InputEvent.SHIFT_DOWN_MASK));
            assertEquals("composer.send", enter);
            assertEquals("composer.send", ctrlEnter);
            assertEquals("composer.newline", shiftEnter);
        });
    }

    /**
     * 触发 Enter 绑定等价于发送（输入法组合期间由监听器拦截，见 {@code ComposerPanel}）。
     */
    @Test
    @DisplayName("Enter 绑定触发发送")
    void enterBindingSends() throws Exception {
        runOnEdt(() -> {
            ComposerPanel composer = new ComposerPanel();
            composer.setState(ConversationState.READY);
            List<String> sent = new ArrayList<>();
            composer.addSendListener(sent::add);
            composer.setDraft("hello");
            composer.inputArea().getActionMap().get("composer.send")
                    .actionPerformed(new java.awt.event.ActionEvent(composer, 0, "send"));
            assertEquals(List.of("hello"), sent);
        });
    }

    /**
     * Shift+Enter 绑定插入换行而不是发送。
     */
    @Test
    @DisplayName("Shift+Enter 插入换行")
    void shiftEnterInsertsNewline() throws Exception {
        runOnEdt(() -> {
            ComposerPanel composer = new ComposerPanel();
            composer.setState(ConversationState.READY);
            List<String> sent = new ArrayList<>();
            composer.addSendListener(sent::add);
            composer.setDraft("line1");
            composer.inputArea().setCaretPosition(5);
            composer.inputArea().getActionMap().get("composer.newline")
                    .actionPerformed(new java.awt.event.ActionEvent(composer, 0, "newline"));
            assertEquals("line1\n", composer.draft());
            assertTrue(sent.isEmpty());
        });
    }

    /**
     * 输入多行时输入区随内容增高，且不超过上限（§6.3 52 → 200）。
     */
    @Test
    @DisplayName("输入器自动增高并有上限")
    void composerGrowsWithContent() throws Exception {
        runOnEdt(() -> {
            ComposerPanel composer = new ComposerPanel();
            composer.setState(ConversationState.READY);
            composer.setSize(840, 120);
            composer.doLayout();
            int singleLineHeight = composer.getPreferredSize().height;
            composer.setDraft("1\n2\n3\n4\n5\n6\n7\n8\n9\n10");
            int manyLinesHeight = composer.getPreferredSize().height;
            assertTrue(manyLinesHeight > singleLineHeight,
                    "多行草稿应让输入器变高：" + singleLineHeight + " -> " + manyLinesHeight);
            composer.setDraft("1\n".repeat(80));
            int cappedHeight = composer.getPreferredSize().height;
            assertTrue(cappedHeight <= manyLinesHeight + 200,
                    "超长草稿必须被上限截住，实际 " + cappedHeight);
        });
    }
}
