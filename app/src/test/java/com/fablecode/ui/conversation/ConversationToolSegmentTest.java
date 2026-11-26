package com.fablecode.ui.conversation;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 已定稿工具段可就地更新：跨正文迟到的事件不能另起一组。
 */
class ConversationToolSegmentTest {

    /** 初始化工具包，不显示窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FutureTask<Void> ready = new FutureTask<>(() -> null);
        try {
            Platform.startup(ready);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(ready);
        }
        ready.get(15, TimeUnit.SECONDS);
    }

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /** 渲染一条工具段后，用更新后的消息替换原节点；旧键随即失效。 */
    @Test
    void updatesRenderedToolSegmentInPlace() throws Exception {
        fx(() -> {
            ChatMessage original = ChatMessage.agent("", "", List.of(tool(ToolState.RUNNING)), false);
            ConversationView view = new ConversationView();
            view.setItems(List.of(original));

            ChatMessage updated = original.withTools(List.of(tool(ToolState.COMPLETED)));
            assertTrue(view.updateToolMessage(original, updated));
            assertFalse(view.updateToolMessage(original, updated), "old message key should only take effect once");
        });
    }

    /** 实时工具段收尾后仍能接收迟到更新：视图必须先登记这条消息对应的节点。 */
    @Test
    void realtimeToolSegmentAcceptsLateUpdate() throws Exception {
        fx(() -> {
            ConversationView view = new ConversationView();
            view.updateToolSegment(List.of(tool(ToolState.RUNNING)));
            ChatMessage settled = ChatMessage.agent("", "", List.of(tool(ToolState.RUNNING)), false);
            view.bindToolSegment(settled);
            view.endToolSegment();

            ChatMessage updated = settled.withTools(List.of(tool(ToolState.COMPLETED)));
            assertTrue(view.updateToolMessage(settled, updated),
                    "late update after endToolSegment must reach the live node");
        });
    }

    /** 没有对应节点时返回 false，让调用方忽略而不是重建整表。 */
    @Test
    void reportsMissingSegment() throws Exception {
        fx(() -> {
            ConversationView view = new ConversationView();
            view.setItems(List.of());
            ChatMessage message = ChatMessage.agent("", "", List.of(tool(ToolState.RUNNING)), false);
            assertFalse(view.updateToolMessage(message, message.withTools(List.of())));
        });
    }

    /** 构建一条工具活动。 */
    private static ToolActivity tool(ToolState state) {
        return new ToolActivity("Run", "", "mvn -q test", ToolKind.COMMAND, state, null, "", List.of());
    }
}
