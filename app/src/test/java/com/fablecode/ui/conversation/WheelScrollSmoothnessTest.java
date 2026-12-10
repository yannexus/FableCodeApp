package com.fablecode.ui.conversation;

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
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 会话滚轮平滑度回归：每一格滚轮的视觉位移都要接近一格，不能出现回弹或整段跳动。
 *
 * <p>历史缺陷：新物化的行只有估算高度，实测后内容总高突变，位置要等下一帧才被纠正，
 * 表现为「滚一格内容抖一下 / 短暂跳动」（2026-12-08）。</p>
 */
class WheelScrollSmoothnessTest {

    /** 一格滚轮的基准位移。 */
    private static final double NOTCH_PX = 53;

    /** 允许的视觉误差（像素）。 */
    private static final double TOLERANCE_PX = 20;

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
        task.get(30, TimeUnit.SECONDS);
    }

    private static ScrollEvent wheel(double x, double y, double deltaY) {
        return new ScrollEvent(ScrollEvent.SCROLL, x, y, x, y,
            false, false, false, false, false, false,
            0, deltaY, 0, deltaY,
            ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
            ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null);
    }

    /** 取视口下半部的一个非 gap 节点作视觉参照物：上滚时它不会被立刻移出窗口。 */
    private static Node pickProbe(ConversationView view, ScrollPane scroll) {
        Parent thread = (Parent) view.lookup(".fx-thread");
        if (thread == null) {
            return null;
        }
        double viewportTop = scroll.localToScene(0, 0).getY();
        double targetY = viewportTop + scroll.getHeight() * 0.7;
        double viewportBottom = viewportTop + scroll.getHeight();
        Node best = null;
        double bestDistance = Double.MAX_VALUE;
        for (Node child : thread.getChildrenUnmodifiable()) {
            if (child.getStyleClass().contains("fx-thread-gap") || !child.isVisible()) {
                continue;
            }
            double y = child.localToScene(child.getBoundsInLocal()).getMinY();
            double distance = Math.abs(y - targetY);
            if (y >= viewportTop && y < viewportBottom && distance < bestDistance) {
                bestDistance = distance;
                best = child;
            }
        }
        return best;
    }

    private static double sceneY(Node node) {
        Bounds bounds = node.localToScene(node.getBoundsInLocal());
        return bounds.getMinY();
    }

    private void assertSmooth(List<ConversationItem> items, String tag) throws Exception {
        fx(() -> {
            ConversationView view = new ConversationView();
            StackPane root = new StackPane(view);
            new Scene(root, 760, 480);
            view.setItems(new ArrayList<>(items));
            root.applyCss();
            root.layout();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            // 从中间位置开始，避开贴底时第一格的边界情况
            scroll.setVvalue(0.9);
            for (int i = 0; i < 3; i++) {
                root.applyCss();
                root.layout();
                view.runAfterLayoutForTest();
            }

            Bounds box = scroll.localToScene(
                new BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
            Point2D center = new Point2D(box.getCenterX(), box.getCenterY());
            Node viewportNode = scroll.lookup(".viewport");

            int measured = 0;
            double maxDeviation = 0;
            for (int step = 1; step <= 15; step++) {
                Node probe = pickProbe(view, scroll);
                double before = probe == null ? 0 : sceneY(probe);
                viewportNode.fireEvent(wheel(center.getX(), center.getY(), NOTCH_PX));
                root.applyCss();
                root.layout();
                view.runAfterLayoutForTest();
                root.applyCss();
                root.layout();
                if (probe == null || !((Parent) view.lookup(".fx-thread"))
                    .getChildrenUnmodifiable().contains(probe)) {
                    continue;
                }
                // 上滚时内容整体下移，节点 sceneY 变大，位移取正值便于比较
                double moved = sceneY(probe) - before;
                double deviation = Math.abs(moved - NOTCH_PX);
                maxDeviation = Math.max(maxDeviation, deviation);
                measured++;
                assertTrue(deviation <= TOLERANCE_PX,
                    tag + " 第 " + step + " 格视觉位移 " + Math.round(moved) + "px，偏离一格超过 "
                        + Math.round(TOLERANCE_PX) + "px");
            }
            assertFalse(measured < 10, tag + " 可测量的格数太少（" + measured + "），用例不可信");
            assertTrue(maxDeviation <= TOLERANCE_PX,
                tag + " 最大视觉偏差 " + Math.round(maxDeviation) + "px 超过阈值");
        });
    }

    @Test
    void textHistoryStaysSmooth() throws Exception {
        List<ConversationItem> items = new ArrayList<>();
        for (int index = 0; index < 300; index++) {
            String body = index % 5 == 0
                ? String.join("\n\n", java.util.Collections.nCopies(12,
                    "para " + index + " lorem ipsum dolor sit amet"))
                : "message " + index;
            items.add(ChatMessage.agent(body, ""));
        }
        assertSmooth(items, "纯文本");
    }

    @Test
    void codeBlocksStaySmooth() throws Exception {
        List<ConversationItem> items = new ArrayList<>();
        for (int index = 0; index < 200; index++) {
            String body = index % 3 == 0
                ? "说明 " + index + "\n\n```java\n" + "int n = " + index + ";\n".repeat(18) + "```"
                : "message " + index;
            items.add(ChatMessage.agent(body, ""));
        }
        assertSmooth(items, "代码块");
    }

    /**
     * 连续上滚的<b>累计</b>位移必须正好等于格数 × 一格：任何一次「反弹 / 补正过头」都会在
     * 累计值里留下痕迹（逐格断言只看单步偏差，会被先跳后回的两次误差抵消掉）。
     *
     * <p>量的是消息列节点在场景里的位置——它只随滚动平移，不依赖某一行的节点是否还在窗口里。</p>
     */
    @Test
    void wheelUpDoesNotDriftAcrossNotches() throws Exception {
        List<ConversationItem> items = new ArrayList<>();
        for (int index = 0; index < 300; index++) {
            String body = index % 3 == 0
                ? "说明 " + index + "\n\n```java\n" + "int n = " + index + ";\n".repeat(16) + "```"
                : String.join("\n\n", java.util.Collections.nCopies(4,
                    "message " + index + " lorem ipsum dolor sit amet"));
            items.add(ChatMessage.agent(body, ""));
        }
        fx(() -> {
            ConversationView view = new ConversationView();
            StackPane root = new StackPane(view);
            new Scene(root, 760, 480);
            view.setItems(items);
            root.applyCss();
            root.layout();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            Parent thread = (Parent) view.lookup(".fx-thread");
            scroll.setVvalue(0.9);
            for (int i = 0; i < 3; i++) {
                root.applyCss();
                root.layout();
                view.runAfterLayoutForTest();
            }
            Bounds box = scroll.localToScene(
                new BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
            Point2D center = new Point2D(box.getCenterX(), box.getCenterY());
            Node viewportNode = scroll.lookup(".viewport");

            int notches = 12;
            double start = thread.localToScene(0, 0).getY();
            for (int step = 1; step <= notches; step++) {
                viewportNode.fireEvent(wheel(center.getX(), center.getY(), NOTCH_PX));
                root.applyCss();
                root.layout();
                view.runAfterLayoutForTest();
                root.applyCss();
                root.layout();
                view.runAfterLayoutForTest();
            }
            double total = thread.localToScene(0, 0).getY() - start;
            double expected = notches * NOTCH_PX;
            assertTrue(Math.abs(total - expected) <= NOTCH_PX * 1.5,
                "连续上滚 " + notches + " 格累计位移 " + Math.round(total) + "px，应接近 "
                    + Math.round(expected) + "px（累计漂移说明中途有反弹或补正过头）");
        });
    }
}