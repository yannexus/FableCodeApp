package com.fablecode.ui.conversation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 滚轮手势冻结内容高度的回归。
 *
 * <p>历史缺陷：上滚一次后内容高度被固定为当时的像素值且没有任何解冻路径。
 * 会话继续流式输出时新正文落在滚动范围之外，底部看起来「贴死」；活动行也被排在
 * 固定高度之外，Agent 状态随之消失。内容整体替换时还会把冻结高度带到下一个会话。</p>
 */
class ConversationScrollFreezeTest {

    private static final double NOTCH_PX = 53;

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

    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }

    private static void pulse(StackPane root, ConversationView view) {
        root.applyCss();
        root.layout();
        view.runAfterLayoutForTest();
        root.applyCss();
        root.layout();
    }

    private static ScrollEvent wheel(double x, double y, double deltaY) {
        return new ScrollEvent(ScrollEvent.SCROLL, x, y, x, y,
            false, false, false, false, false, false,
            0, deltaY, 0, deltaY,
            ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
            ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null);
    }

    private static ConversationView history(int count, Scene[] sceneHolder) {
        ConversationView view = new ConversationView();
        StackPane root = new StackPane(view);
        sceneHolder[0] = new Scene(root, 760, 480);
        List<ConversationItem> items = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            items.add(ChatMessage.agent("message " + index, ""));
        }
        view.setItems(items);
        root.applyCss();
        root.layout();
        return view;
    }

    private static void wheelUp(ConversationView view, ScrollPane scroll) {
        Bounds box = scroll.localToScene(
            new javafx.geometry.BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
        Point2D center = new Point2D(box.getCenterX(), box.getCenterY());
        Node viewport = scroll.lookup(".viewport");
        viewport.fireEvent(wheel(center.getX(), center.getY(), NOTCH_PX));
    }

    /** 上滚冻结后即使 Agent 停止输出，也要靠停止计时解冻并把后续正文纳入滚动范围。 */
    @Test
    void wheelUpFreezeIsReleasedWithoutFurtherLayoutPulses() throws Exception {
        ConversationView[] holder = new ConversationView[1];
        StackPane[] rootHolder = new StackPane[1];
        ScrollPane[] scrollHolder = new ScrollPane[1];

        fx(() -> {
            Scene[] scene = new Scene[1];
            ConversationView view = history(200, scene);
            holder[0] = view;
            rootHolder[0] = (StackPane) scene[0].getRoot();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            scrollHolder[0] = scroll;
            for (int index = 0; index < 3; index++) {
                pulse(rootHolder[0], view);
            }
            // 先开始流式输出，再上滚：后续 chunk 不会经过 leaveEmptyState，只能靠解冻恢复。
            view.beginStreaming();
            view.appendStreamingChunk("first partial");
            view.setActivity("Thinking...", true);
            for (int index = 0; index < 2; index++) {
                pulse(rootHolder[0], view);
            }

            wheelUp(view, scroll);
            view.appendStreamingChunk(" and the rest");
            assertTrue(view.isContentHeightFrozen(), "上滚后应进入手势冻结");
        });

        // 不制造额外布局脉冲：滚动停止计时器必须自己解冻。
        Thread.sleep(400);

        fx(() -> {
            ConversationView view = holder[0];
            assertFalse(view.isContentHeightFrozen(), "滚轮停止后必须解冻内容高度");
            VBox thread = (VBox) view.lookup(".fx-thread");
            assertNotNull(thread);
            assertEquals(Region.USE_PREF_SIZE, thread.getMaxHeight(), 1e-9,
                "解冻后必须恢复按内容测量，不能留在冻结像素值");
            Node activity = view.lookup(".fx-conversation-activity");
            assertNotNull(activity, "活动行必须仍然挂载");
            assertTrue(activity.getBoundsInParent().getMaxY() <= thread.getHeight() + 1.0,
                "活动行必须落在解冻后的消息列高度内");
        });
    }

    /**
     * 消息列还停在过渡高度（视口高度）时不能冻结内容高度。
     *
     * <p>回归（2026-12-09 用户复现）：刚打开长会话的那一帧消息列还停在视口高度（实测 752），
     * 此时上滚把它冻结成 752，整段历史被压进几百像素，之后滚动整片空白。
     * 现在只在「消息列确实是内容高度」时冻结，过渡帧直接跳过。</p>
     */
    @Test
    void freezeSkippedWhileThreadHoldsTransientViewportHeight() throws Exception {
        fx(() -> {
            Scene[] scene = new Scene[1];
            ConversationView view = history(200, scene);
            StackPane root = (StackPane) scene[0].getRoot();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            for (int index = 0; index < 3; index++) {
                pulse(root, view);
            }
            VBox thread = (VBox) view.lookup(".fx-thread");
            double settled = thread.getHeight();
            double viewportHeight = scroll.getViewportBounds().getHeight();
            assertTrue(settled > viewportHeight * 2,
                "长会话的消息列应明显高于视口，实际 " + settled);

            // 过渡帧：消息列暂时只有视口那么高（刚 attach / fitToHeight 切换的瞬间）。
            thread.resize(thread.getWidth(), viewportHeight);
            wheelUp(view, scroll);

            assertFalse(view.isContentHeightFrozen(),
                "消息列还没按模型排好时不能冻结，否则整段历史会被压成视口高度");
            assertEquals(Region.USE_PREF_SIZE, thread.getMaxHeight(), 1e-9,
                "没冻结就不能留下固定像素高度");
        });
    }

    /** 切会话 / 换内容时不能把上一段手势的冻结高度带过去。 */
    @Test
    void replacingItemsClearsFrozenHeight() throws Exception {
        fx(() -> {
            Scene[] scene = new Scene[1];
            ConversationView view = history(200, scene);
            StackPane root = (StackPane) scene[0].getRoot();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            for (int index = 0; index < 3; index++) {
                pulse(root, view);
            }
            wheelUp(view, scroll);
            assertTrue(view.isContentHeightFrozen());

            List<ConversationItem> next = List.of(
                ChatMessage.agent("another session", ""),
                ChatMessage.agent("with fresh content", ""));
            view.setItems(next);

            assertFalse(view.isContentHeightFrozen(), "替换内容必须清除冻结状态");
            VBox thread = (VBox) view.lookup(".fx-thread");
            assertNotNull(thread);
            assertEquals(Region.USE_PREF_SIZE, thread.getMaxHeight(), 1e-9);
        });
    }
}
