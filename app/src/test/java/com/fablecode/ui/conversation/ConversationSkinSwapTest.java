package com.fablecode.ui.conversation;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.skin.ScrollPaneSkin;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话视图在原生皮肤与窗口化皮肤之间切换时的生命周期回归。
 *
 * <p>恢复会话时视图先以空态挂进场景，原生 {@link ScrollPaneSkin} 已经创建；随后历史到达，
 * 视图切到窗口化皮肤。原生皮肤 dispose 后其内部 viewContent 仍留在消息列宿主的父链上，
 * 会继续响应宿主的 managed / bounds 变化并调用已置空的 {@code getSkinnable()}。</p>
 */
class ConversationSkinSwapTest {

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

    /** 在 JavaFX 线程执行断言，并把异常传回测试线程。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    /** 先显示空态，再分批到达 120 条历史，最后缩回小列表并再次展开。 */
    @Test
    void switchingSkinsAfterSceneAttachDoesNotTouchDisposedSkin() throws Exception {
        fx(() -> {
            ConversationView view = new ConversationView();
            StackPane root = new StackPane(view);
            Scene scene = new Scene(root, 700, 420);
            root.applyCss();
            root.layout();

            ScrollPane scroll = (ScrollPane) view.lookup(".fx-conversation-scroll");
            assertTrue(scroll.getSkin() instanceof ScrollPaneSkin,
                "空态挂进场景后应使用原生皮肤，实际 " + scroll.getSkin());

            // 历史分批到达：第一批跨过窗口化阈值，立即触发原生 → 窗口化切换。
            List<ConversationItem> items = new ArrayList<>();
            for (int index = 0; index < 30; index++) {
                items.add(ChatMessage.agent("message " + index, ""));
            }
            view.setItems(items);
            root.applyCss();
            root.layout();
            assertFalse(scroll.getSkin() instanceof ScrollPaneSkin, "长历史应切换到窗口化皮肤");
            assertSame(scroll, view.lookup(".fx-conversation-scroll"), "滚动控件本身不能重建");
            assertNotNull(scroll.getContent(), "切换后必须重新挂回消息列宿主");
            assertTrue(hasVisibleMessage(view, scroll), "切换后视口必须显示消息");

            for (int index = 30; index < 120; index++) {
                view.appendItem(ChatMessage.agent("message " + index, ""));
            }
            pulse(scene, view);
            assertFalse(scroll.getSkin() instanceof ScrollPaneSkin, "追加历史不能退回原生皮肤");
            assertTrue(hasVisibleMessage(view, scroll), "追加后视口必须显示消息");

            // 换到短会话：窗口化 → 原生，再切回窗口化，两个方向都不能碰到已 dispose 的皮肤。
            view.setItems(List.of(ChatMessage.agent("short", "")));
            pulse(scene, view);
            assertTrue(scroll.getSkin() instanceof ScrollPaneSkin, "短会话应回到原生皮肤");

            view.setItems(items);
            pulse(scene, view);
            assertFalse(scroll.getSkin() instanceof ScrollPaneSkin, "再次展开应回到窗口化皮肤");
            assertTrue(hasVisibleMessage(view, scroll), "再次展开后视口必须显示消息");
        });
    }

    /** 模拟一次布局脉冲并检查视口覆盖。 */
    private static void pulse(Scene scene, ConversationView view) {
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        view.runAfterLayoutForTest();
        scene.getRoot().applyCss();
        scene.getRoot().layout();
    }

    /** 按场景坐标确认有实际消息进入视口。 */
    private static boolean hasVisibleMessage(ConversationView view, ScrollPane scroll) {
        Node clip = scroll.lookup(".viewport");
        Bounds viewport = clip.localToScene(clip.getLayoutBounds());
        return view.lookupAll(".f-message-assistant").stream().anyMatch(node -> {
            Bounds bounds = node.localToScene(node.getLayoutBounds());
            return bounds.getMaxY() > viewport.getMinY() && bounds.getMinY() < viewport.getMaxY();
        });
    }
}
