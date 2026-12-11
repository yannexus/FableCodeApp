package com.fablecode.ui.conversation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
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

            int checked = 0;
            for (int step = 1; step <= 40; step++) {
                var positions = visibleRows(view, viewportNode);
                viewportNode.fireEvent(wheel(center.getX(), center.getY(), NOTCH_PX));
                root.applyCss();
                root.layout();
                var after = visibleRows(view, viewportNode);
                for (var entry : after.entrySet()) {
                    Double before = positions.get(entry.getKey());
                    if (before != null) {
                        checked++;
                        assertEquals(NOTCH_PX, entry.getValue() - before,
                            1, "第 " + step + " 格上滚的视觉位移");
                    }
                }
                view.runAfterLayoutForTest();
                root.layout();
                assertEquals(after, visibleRows(view, viewportNode),
                    "没有新输入时，同一可见行不能继续移动");
            }
            assertTrue(checked >= 40, "必须跟踪足够多的可见行");
        });
    }

    /** 记录实际视口里的消息节点与场景位置。 */
    private static Map<Node, Double> visibleRows(ConversationView view, Node viewport) {
        Map<Node, Double> positions = new HashMap<>();
        Bounds clip = viewport.localToScene(viewport.getLayoutBounds());
        for (Node row : view.lookupAll(".f-message-assistant")) {
            Bounds bounds = row.localToScene(row.getLayoutBounds());
            if (bounds.getMaxY() > clip.getMinY() && bounds.getMinY() < clip.getMaxY()) {
                positions.put(row, bounds.getMinY());
            }
        }
        assertFalse(positions.isEmpty(), "滚动过程中视口不能没有消息");
        return positions;
    }

    /** 滑块经由真实皮肤处理拖动事件，停顿与松手后也保持抓点和可见行。 */
    @Test
    void thumbDragKeepsGrabPointAcrossLayoutPasses() throws Exception {
        fx(() -> {
            Scene[] holder = new Scene[1];
            ConversationView view = mixedHistory(520, holder);
            Scene scene = holder[0];
            StackPane root = (StackPane) scene.getRoot();
            com.fableui.ui.theme.FxThemes.DARK.apply(scene);
            for (String css : List.of("components/components.css", "pages/shell.css",
                    "pages/conversation.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(css));
            }
            pulse(root, view);
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            Node bar = scroll.getChildrenUnmodifiable().stream()
                .filter(n -> n instanceof javafx.scene.control.ScrollBar)
                .filter(n -> ((javafx.scene.control.ScrollBar) n).getOrientation()
                    == javafx.geometry.Orientation.VERTICAL)
                .findFirst().orElseThrow();
            Node thumb = bar.lookup(".thumb");
            Node viewport = scroll.lookup(".viewport");
            assertNotNull(thumb);
            Bounds bounds = thumb.localToScene(thumb.getLayoutBounds());
            double x = bounds.getCenterX();
            double start = bounds.getCenterY();
            double y = start;
            thumb.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, x, y));
            Map<Node, Double> previous = visibleRows(view, viewport);
            for (int step = 1; step <= 20; step++) {
                y = start - (step <= 12 ? step * 13 : 156 - (step - 12) * 13);
                thumb.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, x, y));
                root.applyCss();
                root.layout();
                Map<Node, Double> current = visibleRows(view, viewport);
                assertFalse(previous.equals(current), "拖动应推动会话内容");
                assertEquals(y, thumb.localToScene(thumb.getLayoutBounds()).getCenterY(), 1);
                view.runAfterLayoutForTest();
                root.layout();
                assertEquals(current, visibleRows(view, viewport), "指针停住后内容必须保持原位");
                assertEquals(y, thumb.localToScene(thumb.getLayoutBounds()).getCenterY(), 1);
                previous = current;
            }
            thumb.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, x, y));
            pulse(root, view);
            assertEquals(previous, visibleRows(view, viewport), "松手不能使内容回弹");
            assertEquals(y, thumb.localToScene(thumb.getLayoutBounds()).getCenterY(), 1);
        });
    }

    /** 在场景坐标上模拟滑块输入。 */
    private static MouseEvent mouse(javafx.event.EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1, false, false, false, false,
            type != MouseEvent.MOUSE_RELEASED, false, false, false, false, false, null);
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
