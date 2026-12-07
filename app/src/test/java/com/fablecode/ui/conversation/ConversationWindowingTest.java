package com.fablecode.ui.conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 长会话窗口化的实时尾部约束：审批 / 提问 / 流式 / 工具段即使滚出视口也必须有节点，
 * 否则原位更新与主动跳转都会落到已回收的节点上。
 */
class ConversationWindowingTest {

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

    /** 在 JavaFX 线程执行断言，并将异常传回测试线程。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /** 造一段长历史并把视口停在顶部。 */
    private static ConversationView longHistoryAtTop(int count) {
        ConversationView view = new ConversationView();
        StackPane root = new StackPane(view);
        new Scene(root, 700, 420);
        List<ConversationItem> items = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            items.add(ChatMessage.agent("message " + index, ""));
        }
        view.setItems(items);
        root.applyCss();
        root.layout();
        ((ScrollPane) view.lookup(".fx-conversation-scroll")).setVvalue(0);
        root.applyCss();
        root.layout();
        return view;
    }

    /** 视口在顶部时追加的审批仍要有节点，结果行也能就地替换。 */
    @Test
    void requestRowStaysMountedOutsideViewport() throws Exception {
        AtomicReference<ConversationView> reference = new AtomicReference<>();
        fx(() -> reference.set(longHistoryAtTop(120)));

        fx(() -> {
            ConversationView view = reference.get();
            ApprovalRequest request = new ApprovalRequest("r1", "run_command", "C:/work",
                    "mvn compile",
                    List.of(new ApprovalOption("allow", "Allow once", ApprovalOptionKind.ALLOW_ONCE)),
                    0);
            view.appendItem(request);
            view.applyCss();
            view.layout();

            assertTrue(view.hasApproval(), "视口外的待审批块也必须保持挂载");
            assertNotNull(view.lookup(".fx-approval"), "审批节点应在场景图里");
            assertTrue(view.materializedItemCount() < 30,
                    "窗口化状态不能因审批退化成全量物化，实际 " + view.materializedItemCount());

            view.resolveApproval(request,
                    ApprovalResult.of("run_command", "C:/work", ApprovalDecision.ALLOWED_ONCE));
            assertFalse(view.hasApproval());
            // 无窗口的测试场景没有布局脉冲，直接按像素滚到底再重算窗口。
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            scroll.setVvalue(1);
            view.applyCss();
            view.layout();
            assertNotNull(view.lookup(".fx-approval-result"), "结果行应在底部窗口中");
            assertTrue(view.materializedItemCount() < 30,
                    "原位替换后仍应是窗口化物化，实际 " + view.materializedItemCount());
        });
    }

    /** 视口在顶部时流式追加的消息仍要有节点，跟底后仍只物化一个窗口。 */
    @Test
    void streamingTailStaysMountedOutsideViewport() throws Exception {
        AtomicReference<ConversationView> reference = new AtomicReference<>();
        fx(() -> reference.set(longHistoryAtTop(120)));

        fx(() -> {
            ConversationView view = reference.get();
            int before = view.lookupAll(".f-message-assistant").size();
            view.appendStreamingChunk("streamed tail");
            view.applyCss();
            view.layout();

            assertEquals(before + 1, view.lookupAll(".f-message-assistant").size(),
                    "视口外的流式 Agent 消息也必须挂载");
            assertTrue(view.materializedItemCount() < 30,
                    "流式行不能把整段历史拉回场景，实际 " + view.materializedItemCount());

            view.scrollToLatest();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            scroll.setVvalue(1);
            view.applyCss();
            view.layout();
            assertTrue(view.materializedItemCount() < 30,
                    "回到最新后仍应是窗口化物化，实际 " + view.materializedItemCount());
        });
    }
}
