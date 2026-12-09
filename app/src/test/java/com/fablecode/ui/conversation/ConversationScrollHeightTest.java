package com.fablecode.ui.conversation;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
 * 会话滚动期间内容高度的回归。
 *
 * <p>历史缺陷（2026-12-09 用户两次复现）：滚轮上翻时把「当时的消息列高度」钉成 min/pref/max，
 * 而会话刚打开 / 刚切换的那一帧消息列可能只有视口高度（752），冻结后整段历史被压成几百像素，
 * 滚动范围随之外错，视口整片落在占位块上；即使冻对了高度，窗口重建后子节点总高变化也会让
 * VBox 多出一块空带，把行拉高、把实测行高写脏，锚点定位退到「最后一行」。</p>
 *
 * <p>现在不再冻结内容高度：内容始终按模型滚动，位置由行锚点校正。本类守住这条不变量。</p>
 */
class ConversationScrollHeightTest {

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

    private static void wheelUp(ScrollPane scroll) {
        Bounds box = scroll.localToScene(
            new javafx.geometry.BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
        Point2D center = new Point2D(box.getCenterX(), box.getCenterY());
        Node viewport = scroll.lookup(".viewport");
        viewport.fireEvent(wheel(center.getX(), center.getY(), NOTCH_PX));
    }

    /** 上滚不再把消息列高度钉死：min 保持按内容计算，max 保持跟随 pref。 */
    @Test
    void wheelUpDoesNotPinContentHeight() throws Exception {
        fx(() -> {
            Scene[] scene = new Scene[1];
            ConversationView view = history(200, scene);
            StackPane root = (StackPane) scene[0].getRoot();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            for (int index = 0; index < 3; index++) {
                pulse(root, view);
            }
            VBox thread = (VBox) view.lookup(".fx-thread");
            assertNotNull(thread);
            double settled = thread.getHeight();
            assertTrue(settled > scroll.getViewportBounds().getHeight() * 2,
                "长会话的消息列应明显高于视口，实际 " + settled);

            wheelUp(scroll);
            root.applyCss();
            root.layout();

            assertEquals(Region.USE_COMPUTED_SIZE, thread.getMinHeight(), 1e-9,
                "上滚不能把消息列高度钉死");
            assertEquals(Region.USE_PREF_SIZE, thread.getMaxHeight(), 1e-9,
                "消息列上限必须继续跟随内容 pref");
            assertTrue(thread.getHeight() > scroll.getViewportBounds().getHeight() * 2,
                "消息列高度不能被压成视口高度，实际 " + thread.getHeight());
        });
    }

    /** 上滚后继续流式输出：新内容与活动行都要落在消息列高度之内。 */
    @Test
    void streamingAfterWheelUpStaysInsideContentHeight() throws Exception {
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
            wheelUp(scroll);
            view.beginStreaming();
            view.appendStreamingChunk("first partial");
            view.setActivity("Thinking...", true);
            for (int index = 0; index < 2; index++) {
                pulse(rootHolder[0], view);
            }
            view.appendStreamingChunk(" and the rest");
            for (int index = 0; index < 2; index++) {
                pulse(rootHolder[0], view);
            }
        });

        fx(() -> {
            ConversationView view = holder[0];
            VBox thread = (VBox) view.lookup(".fx-thread");
            Node activity = view.lookup(".fx-conversation-activity");
            assertNotNull(activity, "活动行必须仍然挂载");
            assertTrue(activity.getBoundsInParent().getMaxY() <= thread.getHeight() + 1.0,
                "活动行必须落在消息列高度内");
            double content = ((ScrollPane) view.lookup(".fx-conversation-scroll"))
                .getContent().getBoundsInLocal().getHeight();
            assertTrue(content >= thread.getHeight() - 1.0,
                "内容高度必须覆盖消息列（" + content + " vs " + thread.getHeight() + "）");
        });
    }

    /** 换内容后消息列只按内容高度滚动，不会留下上一段的固定高度。 */
    @Test
    void replacingItemsKeepsContentHeightInSync() throws Exception {
        fx(() -> {
            Scene[] scene = new Scene[1];
            ConversationView view = history(200, scene);
            StackPane root = (StackPane) scene[0].getRoot();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            for (int index = 0; index < 3; index++) {
                pulse(root, view);
            }
            wheelUp(scroll);

            List<ConversationItem> next = List.of(
                ChatMessage.agent("another session", ""),
                ChatMessage.agent("with fresh content", ""));
            view.setItems(next);
            root.applyCss();
            root.layout();

            VBox thread = (VBox) view.lookup(".fx-thread");
            assertNotNull(thread);
            assertEquals(Region.USE_PREF_SIZE, thread.getMaxHeight(), 1e-9);
            assertTrue(thread.getMinHeight() <= 0 || thread.getMinHeight() == Region.USE_COMPUTED_SIZE,
                "替换内容后不能留下固定最小高度");
            double content = scroll.getContent().getBoundsInLocal().getHeight();
            assertTrue(content <= view.modelContentHeightForTest() + 2,
                "替换内容后内容高度不能超过模型，实际 " + content
                    + " vs " + view.modelContentHeightForTest());
        });
    }
}