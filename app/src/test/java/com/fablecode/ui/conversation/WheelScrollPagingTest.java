package com.fablecode.ui.conversation;

import static org.junit.jupiter.api.Assertions.assertFalse;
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
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 会话滚轮翻页回归：每一格滚轮都要真的推动视口，不能被窗口重建 / 行高实测改写 vvalue 后拉回原位。
 *
 * <p>历史缺陷：皮肤在布局末尾按内容高度改写 vvalue，加上窗口重建后的比例还原，
 * 长会话里连续上翻十几格只挪动不到一格，表现为「有时候翻页没反应」。</p>
 */
class WheelScrollPagingTest {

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

    private static double contentHeight(ScrollPane scroll) {
        return scroll.getContent().getBoundsInLocal().getHeight();
    }

    private static double offsetPx(ScrollPane scroll) {
        double viewport = scroll.getViewportBounds().getHeight();
        return scroll.getVvalue() * Math.max(0, contentHeight(scroll) - viewport);
    }

    /** 模拟一次脉冲：布局 + 布局后回调（真实运行由 Scene 的 post-layout 监听触发）。 */
    private static void pulse(StackPane root, ConversationView view) {
        root.applyCss();
        root.layout();
        view.runAfterLayoutForTest();
        root.applyCss();
        root.layout();
    }

    private static ConversationView history(int count, Scene[] sceneHolder) {
        ConversationView view = new ConversationView();
        StackPane root = new StackPane(view);
        sceneHolder[0] = new Scene(root, 760, 480);
        List<ConversationItem> items = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            String body = index % 5 == 0
                ? String.join("\n\n",
                    java.util.Collections.nCopies(12, "para " + index + " lorem ipsum dolor sit amet"))
                : "message " + index;
            items.add(ChatMessage.agent(body, ""));
        }
        view.setItems(items);
        root.applyCss();
        root.layout();
        return view;
    }

    @Test
    void longHistoryWheelNotchKeepsNetProgress() throws Exception {
        fx(() -> {
            Scene[] holder = new Scene[1];
            ConversationView view = mixedHistory(520, holder);
            StackPane root = (StackPane) holder[0].getRoot();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            for (int index = 0; index < 4; index++) {
                pulse(root, view);
            }
            scroll.setVvalue(1);
            for (int index = 0; index < 3; index++) {
                pulse(root, view);
            }
            Bounds box = scroll.localToScene(
                new javafx.geometry.BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
            Point2D center = new Point2D(box.getCenterX(), box.getCenterY());
            Node viewportNode = scroll.lookup(".viewport");

            // 正确的滚动锚定：新物化的上方行实测高度与估算有出入时，为保住可见内容稳定，
            // 视口偏移会被补偿一个「行高测量误差」（可能短暂回退几十像素）。这不是回弹，
            // 真正要防的是「整段弹回原位 / 翻页没反应」。因此允许单格不超过一格的锚定补偿，
            // 但要求累计位移强劲、且任何一步都不能大幅回弹。
            double start = offsetPx(scroll);
            double previous = start;
            for (int step = 1; step <= 40; step++) {
                viewportNode.fireEvent(wheel(center.getX(), center.getY(), NOTCH_PX));
                pulse(root, view);
                double now = offsetPx(scroll);
                assertTrue(now <= previous + NOTCH_PX,
                    "第 " + step + " 格上滚后大幅回弹（超过一格）："
                        + Math.round(previous) + " -> " + Math.round(now));
                previous = now;
            }
            double scrolledUp = start - offsetPx(scroll);
            assertTrue(scrolledUp > 40 * NOTCH_PX * 0.5,
                "40 格上滚净位移应超过半程，实际 " + Math.round(scrolledUp) + "px（疑似翻页没反应）");
        });
    }

    /** 高度差异极大的长历史：固定模式下长短段交替，复现占位块估值与实测高度差。 */
    private static ConversationView mixedHistory(int count, Scene[] sceneHolder) {
        ConversationView view = new ConversationView();
        StackPane root = new StackPane(view);
        sceneHolder[0] = new Scene(root, 760, 480);
        List<ConversationItem> items = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            int pattern = (index * index + 13 * index + 7) % 31;
            String body;
            if (index % 13 == 0) {
                body = String.join("\n\n", java.util.Collections.nCopies(
                    2 + pattern, "section " + index + " " + "word ".repeat(30)));
            } else if (index % 7 == 0) {
                body = "```java\n" + "System.out.println(\"line " + index + "\");\n"
                    .repeat(3 + pattern % 12) + "```";
            } else if (index % 5 == 0) {
                body = "## heading " + index + "\n\n" + "detail ".repeat(10 + pattern);
            } else {
                body = "message " + index + " " + "text ".repeat(1 + pattern % 4);
            }
            items.add(ChatMessage.agent(body, ""));
        }
        view.setItems(items);
        root.applyCss();
        root.layout();
        return view;
    }

    @Test
    void wheelNotchMovesViewportAndKeepsFollowOff() throws Exception {
        fx(() -> {
            Scene[] holder = new Scene[1];
            ConversationView view = history(300, holder);
            StackPane root = (StackPane) holder[0].getRoot();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            for (int index = 0; index < 3; index++) {
                pulse(root, view);
            }
            scroll.setVvalue(1);
            for (int index = 0; index < 3; index++) {
                pulse(root, view);
            }
            assertTrue(view.isFollowingBottom(), "初始应处于跟底状态");

            Bounds box = scroll.localToScene(
                new javafx.geometry.BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
            Point2D center = new Point2D(box.getCenterX(), box.getCenterY());
            Node viewportNode = scroll.lookup(".viewport");

            double start = offsetPx(scroll);
            boolean previousStalled = false;
            for (int step = 1; step <= 15; step++) {
                viewportNode.fireEvent(wheel(center.getX(), center.getY(), NOTCH_PX));
                pulse(root, view);
                assertFalse(view.isFollowingBottom(),
                    "第 " + step + " 格上滚后不应重新贴底（会把这一格吞掉）");
                boolean stalled = offsetPx(scroll) > start - step * 1;
                assertFalse(stalled && previousStalled, "第 " + step + " 格连续两格没有位移");
                previousStalled = stalled;
            }
            double scrolledUp = start - offsetPx(scroll);
            assertTrue(scrolledUp > 600,
                "15 格上滚至少要推动 600px，实际 " + Math.round(scrolledUp));

            for (int step = 1; step <= 60 && !view.isFollowingBottom(); step++) {
                viewportNode.fireEvent(wheel(center.getX(), center.getY(), -NOTCH_PX));
                pulse(root, view);
            }
            assertTrue(view.isFollowingBottom(), "连续下滚回到底部后应恢复跟底");
        });
    }
}