package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import java.util.concurrent.atomic.AtomicReference;
import javafx.event.Event;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Pane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 浮层高度上限与滚动：
 *
 * <ul>
 *   <li>长列表最多铺满锚点可用方向的空间，其余在浮层内部滚动，不再顶出窗口；</li>
 *   <li>首选方向放不下时翻到空间更大的一侧；</li>
 *   <li>靠近右缘时右缘对齐锚点，而不是硬夹到窗口边；</li>
 *   <li>展开时滚到当前勾选行，键盘导航把高亮行滚进视口。</li>
 * </ul>
 */
class FPopoverOverflowTest {

    /** 初始化工具包，不显示窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FxTestHarness.startFx();
    }

    /** 40 个选项：高度铺满上方可用空间（不再被 60% 截断），内容可滚动，展开时滚到勾选行。 */
    @Test
    void longListIsCappedAndScrollsToCheckedItem() throws Exception {
        AtomicReference<FPopover> ref = new AtomicReference<>();
        FxTestHarness.run(() -> {
            Pane root = new Pane();
            FxTestHarness.scene(root, 800, 600);
            Button trigger = anchor(root, 300, 500);
            FPopover popover = longPopover(trigger, FPopover.Placement.ABOVE, 40, 39);

            popover.toggle();
            root.applyCss();
            root.layout();

            double cap = 500 - 4 - 8; // 锚点上方可用空间
            assertTrue(popover.getHeight() <= cap + 0.5,
                "popover height " + popover.getHeight() + " should stay within " + cap);
            assertTrue(popover.getHeight() > cap - 40,
                "long content should use the full available side height");
            assertTrue(popover.getHeight() > 600 * 0.6,
                "popover should no longer be artificially capped at 60% of window height");
            assertTrue(popover.getLayoutY() >= 7.5, "popover should keep an edge margin");
            assertTrue(popover.getLayoutY() + popover.getHeight() <= 600 - 7.5,
                "popover should stay inside the window");
            assertNotNull(popover.lookup(".f-popover-scroll"), "overflow should use a scroll layer");
            ref.set(popover);
        });

        FxTestHarness.run(() -> {
            FPopover popover = ref.get();
            ScrollPane scroll = (ScrollPane) popover.lookup(".f-popover-scroll");
            assertTrue(scroll.getVvalue() > 0.5,
                "checked (last) item should be scrolled into view, vvalue=" + scroll.getVvalue());
            popover.dispose();
        });
    }

    /** 首选向上但上方没空间时翻到下方；短内容不被强行拉高。 */
    @Test
    void flipsToSideWithMoreRoomAndKeepsShortListsCompact() throws Exception {
        FxTestHarness.run(() -> {
            Pane root = new Pane();
            FxTestHarness.scene(root, 800, 600);
            Button trigger = anchor(root, 300, 10);

            FPopover tall = longPopover(trigger, FPopover.Placement.ABOVE, 40, -1);
            tall.toggle();
            root.applyCss();
            root.layout();
            assertTrue(tall.getLayoutY() >= trigger.getLayoutY() + trigger.getHeight(),
                "no room above: popover should flip below the anchor");
            double belowCap = 600 - (trigger.getLayoutY() + trigger.getHeight()) - 4 - 8;
            assertTrue(tall.getHeight() <= belowCap + 0.5,
                "popover should stay inside the window, got " + tall.getHeight());
            assertTrue(tall.getLayoutY() + tall.getHeight() <= 600 - 7.5);
            tall.dispose();

            FPopover shortList = new FPopover();
            shortList.attach(trigger, FPopover.Placement.BELOW).width(240);
            shortList.addItem("one");
            shortList.addItem("two");
            shortList.toggle();
            root.applyCss();
            root.layout();
            assertTrue(shortList.getHeight() < 120,
                "short menus should size to content, got " + shortList.getHeight());
            shortList.dispose();
        });
    }

    /** 靠近右缘时右缘对齐锚点，不被硬夹到窗口边后与触发按钮脱节。 */
    @Test
    void alignsRightEdgeWhenAnchorIsNearWindowEdge() throws Exception {
        FxTestHarness.run(() -> {
            Pane root = new Pane();
            FxTestHarness.scene(root, 800, 600);
            Button trigger = anchor(root, 670, 300);

            FPopover popover = longPopover(trigger, FPopover.Placement.BELOW, 3, -1);
            popover.toggle();
            root.applyCss();
            root.layout();

            double anchorRight = trigger.getLayoutX() + trigger.getWidth();
            assertEquals(anchorRight - popover.getWidth(), popover.getLayoutX(), 1.0,
                "popover right edge should follow the anchor's right edge");
            popover.dispose();
        });
    }

    /** 键盘 END 选中最后一行时，滚动层自动跟到视口底部。 */
    @Test
    void keyboardNavigationScrollsActiveItemIntoView() throws Exception {
        AtomicReference<FPopover> ref = new AtomicReference<>();
        FxTestHarness.run(() -> {
            Pane root = new Pane();
            Scene scene = FxTestHarness.scene(root, 800, 600);
            Button trigger = anchor(root, 300, 500);
            FPopover popover = longPopover(trigger, FPopover.Placement.ABOVE, 40, -1);
            popover.toggle();
            root.applyCss();
            root.layout();
            Event.fireEvent(scene, new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.END,
                false, false, false, false));
            ref.set(popover);
        });

        FxTestHarness.run(() -> {
            FPopover popover = ref.get();
            ScrollPane scroll = (ScrollPane) popover.lookup(".f-popover-scroll");
            assertTrue(scroll.getVvalue() > 0.9,
                "END should scroll the last row into view, vvalue=" + scroll.getVvalue());
            popover.dispose();
        });
    }

    /** 短菜单不出现滚动条：内容没超过上限时不能被「强制高度 + 取整」误判为溢出。 */
    @Test
    void shortMenusDoNotShowScrollBars() throws Exception {
        AtomicReference<FPopover> ref = new AtomicReference<>();
        FxTestHarness.run(() -> {
            Pane root = new Pane();
            FxTestHarness.scene(root, 800, 600);
            Button trigger = anchor(root, 300, 500);

            FPopover popover = new FPopover();
            popover.attach(trigger, FPopover.Placement.ABOVE).width(240);
            popover.addTitle("Agent mode");
            popover.addItem("Build");
            popover.addItem("Plan");
            javafx.scene.control.Label foot = new javafx.scene.control.Label(
                "Modes are provided by the agent. Changes apply after the agent confirms.");
            foot.setWrapText(true);
            popover.addNode(foot);
            popover.toggle();
            root.applyCss();
            root.layout();
            ref.set(popover);
        });

        FxTestHarness.run(() -> {
            FPopover popover = ref.get();
            ScrollPane scroll = (ScrollPane) popover.lookup(".f-popover-scroll");
            double contentHeight = scroll.getContent().getBoundsInLocal().getHeight();
            double viewportHeight = scroll.getViewportBounds().getHeight();
            assertTrue(contentHeight <= viewportHeight + 0.5,
                "short menu should not overflow its viewport: content=" + contentHeight
                    + " viewport=" + viewportHeight);
            assertTrue(scroll.lookupAll(".scroll-bar").stream().noneMatch(Node::isVisible),
                "short menu should not show any visible scroll bar");
            popover.dispose();
        });
    }

    /** 在指定位置放一个固定尺寸的触发按钮。 */
    private static Button anchor(Pane root, double x, double y) {
        Button trigger = new Button("anchor");
        trigger.setLayoutX(x);
        trigger.setLayoutY(y);
        trigger.setPrefSize(120, 28);
        root.getChildren().add(trigger);
        root.applyCss();
        root.layout();
        return trigger;
    }

    /** 造一个长列表浮层；checkedIndex &lt; 0 表示不勾选。 */
    private static FPopover longPopover(Button trigger, FPopover.Placement placement,
                                        int count, int checkedIndex) {
        FPopover popover = new FPopover();
        popover.attach(trigger, placement).width(240);
        for (int i = 0; i < count; i++) {
            PopoverItem item = popover.addItem("model-" + i);
            if (i == checkedIndex) {
                item.checked(true);
            }
        }
        return popover;
    }
}
