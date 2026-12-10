package com.fablecode.ui.conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.event.EventType;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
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

    /** 构造一个鼠标事件；坐标用场景坐标。 */
    private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null);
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
        ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
        // 首次布局时内容从「不溢出」变成「溢出」，皮肤会把 vvalue 从 1 修正到 0（保持旧偏移 0）。
        // 直接 setVvalue(0) 与这次修正无法区分，会按「内容变高」被忽略；
        // 先发一次滚轮上翻，让视图明确按用户滚动处理这次跳转。
        scroll.fireEvent(wheel(0, 0, 40));
        scroll.setVvalue(0);
        root.applyCss();
        root.layout();
        return view;
    }

    /** 构造一次滚轮事件（正 deltaY 为上翻）。 */
    private static ScrollEvent wheel(double x, double y, double deltaY) {
        return new ScrollEvent(ScrollEvent.SCROLL, x, y, x, y,
            false, false, false, false, false, false,
            0, deltaY, 0, deltaY,
            ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
            ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null);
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

    /** 拖选自动滚动时，起点所在行不能被窗口重建回收，选区要能继续扩展。 */
    @Test
    void dragSelectionPinsRowsWhileScrolling() throws Exception {
        AtomicReference<ConversationView> reference = new AtomicReference<>();
        fx(() -> reference.set(longHistoryAtTop(200)));

        fx(() -> {
            ConversationView view = reference.get();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            Node thread = view.lookup(".fx-thread");
            // 远端固定物化的待处理行（实时尾部 / 审批）与视口之间的空白不属于选区跨度，
            // 不能因为它让钉住失效。
            ApprovalRequest request = new ApprovalRequest("r1", "run_command", "C:/work",
                    "mvn compile",
                    List.of(new ApprovalOption("allow", "Allow once", ApprovalOptionKind.ALLOW_ONCE)),
                    0);
            view.appendItem(request);
            view.applyCss();
            view.layout();
            TextFlow paragraph = (TextFlow) view.lookup(".f-message-paragraph");
            assertNotNull(paragraph, "首条消息的正文应已物化");
            Text text = (Text) paragraph.getChildren().get(0);

            Point2D start = text.localToScene(1, 2);
            Bounds viewport = scroll.localToScene(
                new javafx.geometry.BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
            thread.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            thread.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED,
                start.getX() + 20, viewport.getMaxY() + 40));

            assertTrue(view.textSelection().isDragging(), "越过阈值后应进入拖选");
            assertTrue(view.textSelection().hasSelection(), "拖到视口外也必须已有选区");
            int before = view.materializedItemCount();

            // 模拟自动滚动推进一小段：窗口连续扩展，不能因为重建把起点行回收掉。
            scroll.setVvalue(0.02);
            view.applyCss();
            view.layout();

            assertTrue(view.textSelection().hasSelection(),
                "拖选期间滚动不能清掉选区：" + view.textSelection().debugState());
            assertTrue(view.materializedItemCount() > before,
                "已物化行应随滚动连续扩展：" + before + " -> "
                    + view.materializedItemCount());
            assertTrue(view.textSelection().selectedText().contains("message 0"),
                "选区起点应仍在首条消息：" + view.textSelection().selectedText());

            thread.fireEvent(mouse(MouseEvent.MOUSE_RELEASED,
                start.getX() + 20, viewport.getMaxY() + 40));
            assertFalse(view.textSelection().isDragging(), "抬起后必须结束拖选");

            // 松手后窗口会从钉住块缩回常规窗口；选区不能在这个重建里被清掉。
            view.appendItem(ChatMessage.agent("after release", ""));
            view.applyCss();
            view.layout();
            assertTrue(view.textSelection().hasSelection(),
                "松手后的窗口重建不能立即清掉选区：" + view.textSelection().debugState());
            assertTrue(view.textSelection().selectedText().contains("message 0"),
                "松手后选区起点应仍在首条消息：" + view.textSelection().selectedText());
        });
    }

    /** 首次打开在底部拖选：不能把顶部旧窗口重新物化，否则内容高度变化会让区域抖动。 */
    @Test
    void dragSelectionAtBottomKeepsWindowAnchored() throws Exception {
        AtomicReference<ConversationView> reference = new AtomicReference<>();
        fx(() -> reference.set(longHistoryAtTop(200)));

        fx(() -> {
            ConversationView view = reference.get();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            scroll.setVvalue(1);
            view.applyCss();
            view.layout();
            int before = view.materializedItemCount();
            Node thread = view.lookup(".fx-thread");
            Text text = visibleText(view, scroll);
            Point2D start = text.localToScene(1, 2);

            thread.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            thread.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, start.getX() + 20, start.getY() - 40));
            view.applyCss();
            view.layout();

            assertTrue(view.textSelection().hasSelection(),
                "底部拖选必须立即有选区：" + view.textSelection().debugState());
            assertTrue(view.materializedItemCount() <= before + 4,
                "底部拖选不应把远端窗口重新物化：" + before + " -> "
                    + view.materializedItemCount());
            assertFalse(hasMessage(view, "message 0"),
                "顶部第 0 行不能被拉回场景图，否则滚动位置会来回跳");

            thread.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, start.getX() + 20, start.getY() - 40));
        });
    }

    /** 向上跨页拖选：窗口向上补行后选区仍连续，不能被窗口重建清空。 */
    @Test
    void dragSelectionUpwardsKeepsSelectionContiguous() throws Exception {
        AtomicReference<ConversationView> reference = new AtomicReference<>();
        fx(() -> reference.set(longHistoryAtTop(200)));

        fx(() -> {
            ConversationView view = reference.get();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            scroll.setVvalue(0.5);
            view.applyCss();
            view.layout();
            Node thread = view.lookup(".fx-thread");
            Text text = visibleText(view, scroll);
            String pressed = text.getText();
            Point2D start = text.localToScene(text.getLayoutBounds().getWidth() - 1, 2);
            Bounds viewport = scroll.localToScene(
                new javafx.geometry.BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));

            thread.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            thread.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED,
                start.getX() + 10, viewport.getMinY() - 30));
            assertTrue(view.textSelection().isDragging(), "越过阈值后应进入拖选");
            assertTrue(view.textSelection().hasSelection(), "向上拖到视口外也必须已有选区");

            // 模拟向上自动滚动：窗口逐帧向上补行，选区起点不能被回收。
            for (int frame = 1; frame <= 10; frame++) {
                scroll.setVvalue(0.5 - frame * 0.02);
                view.applyCss();
                view.layout();
                assertTrue(view.textSelection().isDragging(),
                    "第 " + frame + " 帧拖选被打断：" + view.textSelection().debugState());
                assertTrue(view.textSelection().hasSelection(),
                    "第 " + frame + " 帧选区被清空：" + view.textSelection().debugState());
            }

            String selected = view.textSelection().selectedText();
            assertTrue(selected.contains(pressed),
                "起点消息必须仍在选区里：[" + pressed + "] 实际=" + selected);
            thread.fireEvent(mouse(MouseEvent.MOUSE_RELEASED,
                start.getX() + 10, viewport.getMinY() - 30));
        });
    }

    /** 视口内完整可见、且最靠下的一段正文文字。 */
    private static Text visibleText(ConversationView view, ScrollPane scroll) {
        Bounds viewport = scroll.localToScene(
            new javafx.geometry.BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
        Text best = null;
        double bestBottom = -Double.MAX_VALUE;
        for (Node node : view.lookupAll(".f-message-paragraph")) {
            Text candidate = (Text) ((TextFlow) node).getChildren().get(0);
            Bounds bounds = candidate.localToScene(candidate.getLayoutBounds());
            if (bounds.getMinY() >= viewport.getMinY()
                && bounds.getMaxY() <= viewport.getMaxY() - 20
                && bounds.getMaxY() > bestBottom) {
                best = candidate;
                bestBottom = bounds.getMaxY();
            }
        }
        assertNotNull(best, "视口里应有完整可见的正文段");
        return best;
    }

    /** 场景图里是否还挂着指定文字的段落。 */
    private static boolean hasMessage(ConversationView view, String expected) {
        for (Node node : view.lookupAll(".f-message-paragraph")) {
            Text text = (Text) ((TextFlow) node).getChildren().get(0);
            if (expected.equals(text.getText())) {
                return true;
            }
        }
        return false;
    }

    /** 长历史 + 每行多行正文，方便制造行高实测与估算不一致。 */
    private static List<ConversationItem> longParagraphHistory(int count) {
        List<ConversationItem> items = new ArrayList<>();
        for (int index = 0; index < count; index++) {
            StringBuilder body = new StringBuilder("message " + index);
            for (int line = 0; line < 20; line++) {
                body.append("\nline ").append(line).append(" of message ").append(index);
            }
            items.add(ChatMessage.agent(body.toString(), ""));
        }
        return items;
    }

    /**
     * 拖动滚动条（直接 setVvalue，没有滚轮时间戳）翻页时视口必须始终有内容。
     *
     * <p>回归：窗口重建只对滚轮滚动按行锚点落位，拖动滚动条时按比例换算落点，
     * 行高实测与估算不一致会落进占位块，整屏空白（用户 2026-12-09 反馈）。</p>
     */
    @Test
    void scrollbarJumpKeepsViewportFilled() throws Exception {
        AtomicReference<ConversationView> reference = new AtomicReference<>();
        fx(() -> {
            ConversationView view = new ConversationView();
            StackPane root = new StackPane(view);
            new Scene(root, 700, 420);
            view.setItems(longParagraphHistory(200));
            root.applyCss();
            root.layout();
            reference.set(view);
        });
        fx(() -> {
            ConversationView view = reference.get();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            // 真实拖动滚动条 = 按住滑块再移动：按下事件让视图识别「这是用户输入」，
            // 期间的 setVvalue 才会被当作用户翻页（而不是皮肤的比例修正）。
            Node vsb = scroll.lookup(".scroll-bar:vertical");
            assertNotNull(vsb, "应能找到纵向滚动条");
            vsb.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, 5, 5));
            for (int step = 0; step <= 20; step++) {
                double v = 0.2 + step * 0.03;
                scroll.setVvalue(v);
                view.applyCss();
                view.layout();
                if (step % 4 == 0) {
                    view.runAfterLayoutForTest();
                    view.applyCss();
                    view.layout();
                }
                assertEquals("none", gapsInViewport(view, scroll),
                    "拖动滚动条到 v=" + v + " 时视口出现空白占位块");
            }
            vsb.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, 5, 5));
        });
    }

    /**
     * 行高实测后占位块高度必须跟着模型走：内容总高不能比模型高出一块空带。
     *
     * <p>回归（2026-12-09 用户日志）：占位块是建的时候算好的一次性高度，行高实测让模型变矮后
     * 没有同步，内容总高比模型多出几百像素；锚点定位按实际几何找不到落点就退到「最后一行」，
     * 每帧把视口拽向底部，滚动反复空白。</p>
     */
    @Test
    void measuredRowsKeepGapHeightsInSync() throws Exception {
        AtomicReference<ConversationView> reference = new AtomicReference<>();
        fx(() -> {
            ConversationView view = new ConversationView();
            StackPane root = new StackPane(view);
            new Scene(root, 700, 420);
            view.setItems(longParagraphHistory(120));
            root.applyCss();
            root.layout();
            // 停在顶部：首次布局内容从「不溢出」变「溢出」，先发一次滚轮上翻再设 0。
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            scroll.fireEvent(wheel(0, 0, 40));
            scroll.setVvalue(0);
            root.applyCss();
            root.layout();
            reference.set(view);
        });
        fx(() -> {
            ConversationView view = reference.get();
            StackPane root = (StackPane) view.getScene().getRoot();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            Node viewport = scroll.lookup(".viewport");
            Bounds box = scroll.localToScene(
                new javafx.geometry.BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
            for (int step = 1; step <= 30; step++) {
                viewport.fireEvent(wheel(box.getCenterX(), box.getCenterY(), -60));
                root.applyCss();
                root.layout();
                view.runAfterLayoutForTest();
                root.applyCss();
                root.layout();
                double content = scroll.getContent().getBoundsInLocal().getHeight();
                assertTrue(content <= view.modelContentHeightForTest() + 2,
                    "第 " + step + " 步内容总高 " + content + " 超过模型 "
                        + view.modelContentHeightForTest() + "，占位块没跟上实测行高");
            }
        });
    }

    /**
     * 滚轮下翻（行高估算与实测差距很大的长段落）时视口必须始终有内容。
     *
     * <p>回归：窗口挑选用模型高度、视口偏移用 content bounds，两套坐标偏大时整屏落进占位块，
     * 表现为「滚着滚着一片空白」。{@code coverViewport} 按实际几何把视口下的行补进窗口。</p>
     */
    @Test
    void wheelScrollKeepsViewportFilled() throws Exception {
        AtomicReference<ConversationView> reference = new AtomicReference<>();
        fx(() -> reference.set(longHistoryAtTop(120)));
        fx(() -> {
            ConversationView view = reference.get();
            StackPane root = (StackPane) view.getScene().getRoot();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            Node viewport = scroll.lookup(".viewport");
            Bounds box = scroll.localToScene(
                new javafx.geometry.BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
            for (int step = 1; step <= 40; step++) {
                viewport.fireEvent(wheel(box.getCenterX(), box.getCenterY(), -40));
                root.applyCss();
                root.layout();
                view.runAfterLayoutForTest();
                root.applyCss();
                root.layout();
                assertEquals("none", gapsInViewport(view, scroll),
                    "滚轮下翻第 " + step + " 步视口出现空白占位块");
            }
        });
    }

    /** 首次打开长会话必须直接显示内容，不能停在占位块上等一次滚轮。 */
    @Test
    void initialOpenShowsContent() throws Exception {
        fx(() -> {
            ConversationView view = new ConversationView();
            StackPane root = new StackPane(view);
            new Scene(root, 700, 420);
            view.setItems(longParagraphHistory(200));
            root.applyCss();
            root.layout();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            assertEquals("none", gapsInViewport(view, scroll), "打开后首帧视口出现空白占位块");
            view.runAfterLayoutForTest();
            root.applyCss();
            root.layout();
            assertEquals("none", gapsInViewport(view, scroll), "打开后首个布局脉冲视口出现空白占位块");
            view.runAfterLayoutForTest();
            root.applyCss();
            root.layout();
            assertEquals("none", gapsInViewport(view, scroll), "打开后第二个布局脉冲视口出现空白占位块");
        });
    }

    private static String gapsInViewport(ConversationView view, ScrollPane scroll) {
        Bounds viewport = scroll.localToScene(
            new javafx.geometry.BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
        StringBuilder out = new StringBuilder();
        for (Node node : view.lookupAll(".fx-thread-gap")) {
            Bounds b = node.localToScene(node.getLayoutBounds());
            if (b.getMaxY() > viewport.getMinY() && b.getMinY() < viewport.getMaxY()) {
                out.append(String.format("[%.0f..%.0f]",
                    Math.max(b.getMinY(), viewport.getMinY()) - viewport.getMinY(),
                    Math.min(b.getMaxY(), viewport.getMaxY()) - viewport.getMinY()));
            }
        }
        return out.length() == 0 ? "none" : out.toString();
    }
}
