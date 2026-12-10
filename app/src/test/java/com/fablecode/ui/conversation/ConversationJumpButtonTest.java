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
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 「Jump to latest」按钮的可见性回归（2026-12-10 用户反馈「有时候还不出现」）。
 *
 * <p>可见性只在滚动回调里更新时，窗口重建 / 行高结算让内容高度小幅变化后状态会停在过期值：
 * 已经离底却因为上一次判定失败而继续隐藏。用例要求每趟布局都按最终几何重算。</p>
 */
class ConversationJumpButtonTest {

    /** 一格滚轮的基准位移。 */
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
        task.get(30, TimeUnit.SECONDS);
    }

    private static ScrollEvent wheel(double x, double y, double deltaY) {
        return new ScrollEvent(ScrollEvent.SCROLL, x, y, x, y,
            false, false, false, false, false, false,
            0, deltaY, 0, deltaY,
            ScrollEvent.HorizontalTextScrollUnits.NONE, 0,
            ScrollEvent.VerticalTextScrollUnits.NONE, 0, 0, null);
    }

    private static List<ConversationItem> longHistory(int size) {
        List<ConversationItem> items = new ArrayList<>();
        for (int index = 0; index < size; index++) {
            String body = index % 3 == 0
                ? "说明 " + index + "\n\n```java\n" + "int n = " + index + ";\n".repeat(16) + "```"
                : "message " + index;
            items.add(ChatMessage.agent(body, ""));
        }
        return items;
    }

    private static boolean jumpVisible(ConversationView view) {
        Node button = view.lookup(".fx-jump-latest");
        assertTrue(button != null, "找不到 Jump to latest 按钮");
        return button.isVisible() && button.isManaged();
    }

    /** 上滚后按钮出现，并在后续多趟布局（内容高度继续微调）后保持出现；回到最新后消失。 */
    @Test
    void jumpButtonAppearsAndSurvivesLayoutPasses() throws Exception {
        fx(() -> {
            ConversationView view = new ConversationView();
            StackPane root = new StackPane(view);
            new Scene(root, 760, 480);
            view.setItems(longHistory(300));
            root.applyCss();
            root.layout();
            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            for (int i = 0; i < 3; i++) {
                root.applyCss();
                root.layout();
                view.runAfterLayoutForTest();
            }
            assertFalse(jumpVisible(view), "贴底时按钮不应出现");

            Bounds box = scroll.localToScene(
                new BoundingBox(0, 0, scroll.getWidth(), scroll.getHeight()));
            Point2D center = new Point2D(box.getCenterX(), box.getCenterY());
            Node viewportNode = scroll.lookup(".viewport");
            for (int step = 0; step < 3; step++) {
                viewportNode.fireEvent(wheel(center.getX(), center.getY(), NOTCH_PX));
                root.applyCss();
                root.layout();
                view.runAfterLayoutForTest();
            }
            assertTrue(jumpVisible(view), "上滚后按钮应出现");

            // 后续布局趟里内容高度会继续小幅结算（新物化行的实测高度），可见性不能因此回落。
            for (int i = 0; i < 5; i++) {
                root.applyCss();
                root.layout();
                view.runAfterLayoutForTest();
                assertTrue(jumpVisible(view), "第 " + (i + 1) + " 趟布局后按钮消失了");
            }

            view.scrollToLatest();
            for (int i = 0; i < 3; i++) {
                root.applyCss();
                root.layout();
                view.runAfterLayoutForTest();
            }
            assertFalse(jumpVisible(view), "回到最新后按钮应消失");
        });
    }
}
