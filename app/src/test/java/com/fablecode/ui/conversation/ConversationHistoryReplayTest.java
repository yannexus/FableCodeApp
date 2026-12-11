package com.fablecode.ui.conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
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
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 历史回放批处理：回放期间不创建消息节点，完成后一次按最终模型重建。
 */
class ConversationHistoryReplayTest {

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

    /** 大量回放增量只累积正文，收尾时一次生成节点。 */
    @Test
    void defersNodeCreationUntilHistoryIsLoaded() throws Exception {
        fx(() -> {
            ConversationView view = new ConversationView();
            StackPane root = new StackPane(view);
            new Scene(root, 700, 420);
            view.setItems(List.of());
            view.beginHistoryReplay();

            for (int index = 0; index < 2_000; index++) {
                view.appendStreamingChunk("line " + index + "\n", "");
            }
            view.appendItem(ChatMessage.user("old question", ""));
            List<ToolActivity> tools = List.of(new ToolActivity(
                    "Read", "", "src/Main.java", ToolKind.READ,
                    ToolState.COMPLETED, null, "", List.of()));
            view.updateToolSegment(tools);

            root.applyCss();
            root.layout();
            assertEquals(0, view.lookupAll(".f-message").size());
            assertEquals(0, view.lookupAll(".fx-tool-group").size());

            String markdown = view.endStreaming();
            view.setItems(List.of(
                    ChatMessage.user("old question", ""),
                    ChatMessage.agent(markdown, ""),
                    ChatMessage.agent("", "", tools, false)));
            root.applyCss();
            root.layout();

            assertEquals(2, view.lookupAll(".f-message").size());
            assertEquals(1, view.lookupAll(".fx-tool-group").size());
        });
    }

    /** 长历史列表分批挂节点，全部完成后才回调，避免单个脉冲长时间占住 FX 线程。 */
    @Test
    void rendersLongHistoryAcrossPulses() throws Exception {
        AtomicReference<ConversationView> reference = new AtomicReference<>();
        AtomicReference<StackPane> rootReference = new AtomicReference<>();
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            ConversationView view = new ConversationView();
            StackPane root = new StackPane(view);
            new Scene(root, 700, 420);
            view.setItems(List.of());
            reference.set(view);
            rootReference.set(root);
            List<ConversationItem> items = new ArrayList<>();
            for (int index = 0; index < 40; index++) {
                items.add(ChatMessage.agent("message " + index, ""));
            }
            view.setItemsProgressive(items, done::countDown);
        });

        assertTrue(done.await(15, TimeUnit.SECONDS));
        FutureTask<Integer> count = new FutureTask<>(
                () -> {
                    // 窗口化物化发生在布局里（HB-097）：渐进回放结束后先跑一次布局再数。
                    StackPane root = rootReference.get();
                    root.applyCss();
                    root.layout();
                    return reference.get().materializedItemCount();
                });
        Platform.runLater(count);
        int materialized = count.get(15, TimeUnit.SECONDS);
        assertTrue(materialized > 0, "底部窗口至少要物化可见行");
        assertTrue(materialized < 40, "长历史不应把全部 40 条都建成节点");
    }

    /** 长历史只保留视口附近的行，滚动后也不会退化成全量物化。 */
    @Test
    void longHistoryKeepsOnlyViewportWindowMaterialized() throws Exception {
        AtomicReference<ConversationView> reference = new AtomicReference<>();
        fx(() -> {
            ConversationView view = new ConversationView();
            StackPane root = new StackPane(view);
            new Scene(root, 700, 420);
            reference.set(view);
            List<ConversationItem> items = new ArrayList<>();
            for (int index = 0; index < 200; index++) {
                items.add(ChatMessage.agent("message " + index, ""));
            }
            view.setItems(items);
            root.applyCss();
            root.layout();
        });

        fx(() -> {
            ConversationView view = reference.get();
            assertTrue(view.materializedItemCount() > 0);
            assertTrue(view.materializedItemCount() < 30,
                    "初始窗口只应物化视口附近的行，实际 " + view.materializedItemCount());
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            scroll.setVvalue(0.5);
            view.applyCss();
            view.layout();
            assertTrue(view.materializedItemCount() < 30,
                    "滚到中段仍应是窗口化物化，实际 " + view.materializedItemCount());
            scroll.setVvalue(1);
            view.applyCss();
            view.layout();
            assertTrue(view.materializedItemCount() < 30,
                    "滚到底仍应是窗口化物化，实际 " + view.materializedItemCount());
        });
    }

    /**
     * 渐进渲染期间消息列摘离宿主，完成后一次性挂回并直接停在底部，不产生滚动过程。
     */
    @Test
    void progressiveRenderAttachesOnceAtBottom() throws Exception {
        AtomicReference<ConversationView> reference = new AtomicReference<>();
        AtomicReference<StackPane> rootReference = new AtomicReference<>();
        AtomicReference<Boolean> frozenDuringRender = new AtomicReference<>(false);
        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(1);
        Platform.runLater(() -> {
            ConversationView view = new ConversationView();
            StackPane root = new StackPane(view);
            new Scene(root, 700, 420);
            view.setItems(List.of());
            reference.set(view);
            rootReference.set(root);
            List<ConversationItem> items = new ArrayList<>();
            for (int index = 0; index < 60; index++) {
                items.add(ChatMessage.agent("message " + index, ""));
            }
            view.setItemsProgressive(items, done::countDown);
            frozenDuringRender.set(view.isThreadFrozen());
            started.countDown();
        });

        assertTrue(started.await(15, TimeUnit.SECONDS));
        assertTrue(frozenDuringRender.get(), "消息列应在批次渲染期间退出布局与显示");
        assertTrue(done.await(15, TimeUnit.SECONDS), "渐进渲染应在超时前完成");

        FutureTask<Double> bottomTask = new FutureTask<>(
                () -> ((ScrollPane) reference.get().lookup(".fx-conversation-scroll")).getVvalue());
        Platform.runLater(bottomTask);
        assertEquals(1.0, bottomTask.get(15, TimeUnit.SECONDS), 0.001, "首帧应直接停在底部");

        FutureTask<String> count = new FutureTask<>(
                () -> {
                    StackPane root = rootReference.get();
                    root.applyCss();
                    root.layout();
                    return reference.get().materializedItemCount() + "/"
                            + !reference.get().isThreadFrozen();
                });
        Platform.runLater(count);
        String state = count.get(15, TimeUnit.SECONDS);
        assertTrue(state.endsWith("/true"), "渐进渲染完成后应恢复布局：" + state);
        int materialized = Integer.parseInt(state.split("/")[0]);
        assertTrue(materialized > 0 && materialized < 60,
                "60 条历史只应物化视口附近的行，实际 " + materialized);
    }
}
