package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.session.SessionMode;
import com.fablecode.session.SessionThoughtLevel;
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.PopoverItem;
import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Agent 配置变更后清空会话配置芯片。
 *
 * <p>删除 / 禁用当前 Agent 时，旧 Agent 声明的模型、思考强度、模式与上下文都不再成立，
 * 必须整体收起，否则输入器会继续显示已经不存在的选项。</p>
 */
class SessionPaneAgentConfigTest {

    /** 初始化工具箱，不显示真实窗口。 */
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

    /** 清空后四类芯片全部隐藏且不占位。 */
    @Test
    void clearAgentConfigHidesModelEffortModeAndContext() throws Exception {
        fx(() -> {
            SessionPane pane = pane();
            assertNotNull(pane.lookup(".fx-model-chip"), "model chip should exist");
            pane.setModelOptions(List.of("gpt-5", "claude-4"), "gpt-5");
            pane.setThoughtLevels(List.of(
                    new SessionThoughtLevel("low", "Low", ""),
                    new SessionThoughtLevel("high", "High", "")), "high");
            pane.setSessionModes(List.of(
                    new SessionMode("build", "Build", ""),
                    new SessionMode("plan", "Plan", "")), "build");
            pane.setContextUsage(1200, 128000);

            assertTrue(visible(pane.lookup(".fx-model-chip")), "模型芯片应可见");
            assertTrue(visible(pane.lookup(".fx-effort-chip")), "思考强度芯片应可见");
            assertTrue(visible(pane.lookup(".fx-mode-chip")), "模式芯片应可见");
            assertTrue(visible(pane.lookup(".fx-context-meter")), "上下文计量应可见");

            pane.clearAgentConfig();

            // 模型芯片按设计始终占位（无模型时显示 No model 文案），关键是旧模型名不再残留。
            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_MODEL_UNKNOWN),
                ((Button) pane.lookup(".fx-model-chip")).getAccessibleText(),
                "清空后模型芯片应回到占位文案");
            assertFalse(visible(pane.lookup(".fx-effort-chip")), "清空后思考强度芯片应隐藏");
            assertFalse(visible(pane.lookup(".fx-mode-chip")), "清空后模式芯片应隐藏");
            assertFalse(visible(pane.lookup(".fx-context-meter")), "清空后上下文计量应隐藏");
            pane.dispose();
        });
    }

    /** Manage agents 菜单项无前置图标，点击触发注入的回调。 */
    @Test
    void manageAgentsItemHasNoIconAndRunsCallback() throws Exception {
        fx(() -> {
            SessionPane pane = pane();
            AtomicBoolean fired = new AtomicBoolean();
            pane.setOnManageAgents(() -> fired.set(true));
            pane.setAgents(PreviewFixtures.agentPicker());
            FPopover popover = popoverOf(pane);
            List<PopoverItem> items = popover.items();
            PopoverItem manage = items.get(items.size() - 1);
            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_MANAGE_AGENTS),
                manage.label().getText(), "最后一项应为 Manage agents");
            Node iconSlot = iconSlotOf(manage);
            assertFalse(iconSlot.isManaged(), "Manage agents 不应有前置图标");
            assertFalse(iconSlot.isVisible(), "Manage agents 的图标槽位应隐藏");
            manage.fire();
            assertTrue(fired.get(), "点击 Manage agents 应执行注入回调");
            pane.dispose();
        });
    }

    /** 取私有的 Agent 选择浮层。 */
    private static FPopover popoverOf(SessionPane pane) {
        try {
            Field field = SessionPane.class.getDeclaredField("agentPopover");
            field.setAccessible(true);
            return (FPopover) field.get(pane);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    /** 取菜单项的图标槽位。 */
    private static Node iconSlotOf(PopoverItem item) {
        try {
            Field field = PopoverItem.class.getDeclaredField("iconSlot");
            field.setAccessible(true);
            return (Node) field.get(item);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError(error);
        }
    }

    /** 可见 = visible 且参与布局（隐藏芯片不能留占位）。 */
    private static boolean visible(Node node) {
        return node != null && node.isVisible() && node.isManaged();
    }

    /** 构造带场景的会话页（lookup 需要先完成 CSS 与布局）。 */
    private static SessionPane pane() {
        SessionPane pane = new SessionPane("Test");
        StackPane root = new StackPane(pane);
        new Scene(root, 900, 640);
        root.applyCss();
        root.layout();
        return pane;
    }

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }
}