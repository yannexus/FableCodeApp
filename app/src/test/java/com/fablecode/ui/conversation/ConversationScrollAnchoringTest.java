package com.fablecode.ui.conversation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 会话滚动两个用户反馈缺陷的回归（2026-12-10）：
 * <ol>
 *   <li>虚拟化滚动弹跳 / 弹回原点：锚点校正被启发式守卫跳过、无锚点时按比例（而非像素）还原。</li>
 *   <li>正常流式会话中滚动条偶尔不再贴底：皮肤在布局守卫之外做的比例修正被误判成用户上滚，
 *       清除了跟底意图，且没有每脉冲置底兜底。</li>
 * </ol>
 *
 * <p>核心不变量：跟底意图只能由真实用户输入改变；用户停驻的位置由行锚点如实维护，
 * 内容在下方增长不得拖动视口。</p>
 */
class ConversationScrollAnchoringTest {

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

    private static ScrollEvent wheel(double x, double y, double deltaY) {
        return new ScrollEvent(ScrollEvent.SCROLL, x, y, x, y,
            false, false, false, false, false, false,
            0, deltaY, 0, deltaY,
            ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
            ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null);
    }

    private static MouseEvent mouse(javafx.event.EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null);
    }

    private static double offsetPx(ScrollPane scroll) {
        double viewport = scroll.getViewportBounds().getHeight();
        double content = scroll.getContent().getBoundsInLocal().getHeight();
        return scroll.getVvalue() * Math.max(0, content - viewport);
    }

    private static void pulse(StackPane root, ConversationView view) {
        root.applyCss();
        root.layout();
        view.runAfterLayoutForTest();
        root.applyCss();
        root.layout();
    }

    /** 长短交替的长历史，制造行高实测与估算的显著差额。 */
    private static ConversationView mixedHistory(int count, Scene[] sceneHolder) {
        ConversationView view = new ConversationView();
        StackPane root = new StackPane(view);
        sceneHolder[0] = new Scene(root, 760, 480);
        List<ConversationItem> items = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            String body;
            if (index % 11 == 0) {
                body = "```java\n" + "System.out.println(\"line " + index + "\");\n".repeat(20) + "```";
            } else if (index % 5 == 0) {
                body = String.join("\n\n", java.util.Collections.nCopies(10, "para " + index + " lorem"));
            } else {
                body = "message " + index;
            }
            items.add(ChatMessage.agent(body, ""));
        }
        view.setItems(items);
        root.applyCss();
        root.layout();
        return view;
    }

    /**
     * 缺陷 2 核心：非用户输入引起的 vvalue 改写（皮肤在内容变高后按旧像素做的比例修正，
     * 发生在 layoutChildren 的 programmatic 守卫之外）不得清除跟底；布局后仍应贴底。
     */
    @Test
    void nonUserVvalueChangeKeepsFollowing() throws Exception {
        fx(() -> {
            Scene[] holder = new Scene[1];
            ConversationView view = mixedHistory(300, holder);
            StackPane root = (StackPane) holder[0].getRoot();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            for (int i = 0; i < 4; i++) {
                pulse(root, view);
            }
            assertTrue(view.isFollowingBottom(), "初始应跟底");

            // 模拟皮肤的比例修正：没有任何用户输入，直接把 vvalue 拨离底部。
            scroll.setVvalue(0.5);
            pulse(root, view);

            assertTrue(view.isFollowingBottom(),
                "非用户输入的 vvalue 改写不应清除跟底（流式贴底丢失的根源）");
            double viewport = scroll.getViewportBounds().getHeight();
            double content = scroll.getContent().getBoundsInLocal().getHeight();
            double distanceToBottom = (1 - scroll.getVvalue()) * Math.max(0, content - viewport);
            assertTrue(distanceToBottom <= 2,
                "跟底状态下布局后应贴底，实际离底 " + Math.round(distanceToBottom) + "px");
        });
    }

    /**
     * 缺陷 1/2：用户上滚停驻在历史中段后，底部继续流式输出（内容在视口下方增长）
     * 不得把视口拽走——停驻位置由行锚点 / 像素还原维护。
     */
    @Test
    void streamingWhileParkedDoesNotDragViewport() throws Exception {
        fx(() -> {
            Scene[] holder = new Scene[1];
            ConversationView view = mixedHistory(400, holder);
            StackPane root = (StackPane) holder[0].getRoot();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            for (int i = 0; i < 4; i++) {
                pulse(root, view);
            }
            Bounds box = scroll.localToScene(
                new BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
            Point2D center = new Point2D(box.getCenterX(), box.getCenterY());
            Node viewportNode = scroll.lookup(".viewport");
            // 上滚若干格停驻在中段。
            for (int i = 0; i < 20; i++) {
                viewportNode.fireEvent(wheel(center.getX(), center.getY(), NOTCH_PX));
                pulse(root, view);
            }
            assertFalse(view.isFollowingBottom(), "上滚后应退出跟底");
            Bounds viewport = viewportNode.localToScene(viewportNode.getLayoutBounds());
            Node probe = view.lookupAll(".f-message-assistant").stream().filter(row -> {
                Bounds bounds = row.localToScene(row.getLayoutBounds());
                return bounds.getMaxY() > viewport.getMinY() && bounds.getMinY() < viewport.getMaxY();
            }).findFirst().orElseThrow();
            double parked = probe.localToScene(0, 0).getY();

            // 底部持续流式输出大段代码（内容在视口下方显著增长）。
            view.beginStreaming();
            for (int chunk = 0; chunk < 12; chunk++) {
                view.appendStreamingChunk("```java\n"
                    + "int value = " + chunk + ";\n".repeat(15) + "```\n\n");
                pulse(root, view);
                assertTrue(probe.getScene() != null, "停驻消息必须继续物化");
                double now = probe.localToScene(0, 0).getY();
                assertTrue(Math.abs(now - parked) <= 1,
                    "第 " + chunk + " 段流式输出把停驻视口拽走了："
                        + Math.round(parked) + " -> " + Math.round(now));
            }
            assertFalse(view.isFollowingBottom(), "停驻期间不应被流式输出重新拉回跟底");
        });
    }

    /**
     * 缺陷 1：拖动滚动条翻页后停驻，位置应稳定保持，不弹回底部 / 原点，视口不空白。
     */
    @Test
    void scrollbarDragHoldsParkedPosition() throws Exception {
        fx(() -> {
            Scene[] holder = new Scene[1];
            ConversationView view = mixedHistory(400, holder);
            StackPane root = (StackPane) holder[0].getRoot();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            for (int i = 0; i < 4; i++) {
                pulse(root, view);
            }
            Node vsb = scroll.lookup(".fx-conversation-scroll > .scroll-bar:vertical");
            vsb.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, 5, 5));
            scroll.setVvalue(0.3);
            pulse(root, view);
            vsb.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, 5, 5));
            assertFalse(view.isFollowingBottom(), "拖动滚动条离开底部后应退出跟底");
            double parked = offsetPx(scroll);
            for (int i = 0; i < 6; i++) {
                pulse(root, view);
                double now = offsetPx(scroll);
                assertTrue(Math.abs(now - parked) <= 24,
                    "拖动停驻后第 " + i + " 帧位置弹走：" + Math.round(parked) + " -> " + Math.round(now));
            }
        });
    }
}
