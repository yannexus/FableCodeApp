package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.session.SessionThoughtLevel;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import com.fableui.ui.components.PopoverItem;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 输入框底部思考强度选择器只使用 Agent 声明的档位，并等待协议确认后显示新值。 */
class SessionEffortPickerTest {

    /** 初始化 JavaFX，不显示真实窗口。 */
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

    /** 声明值原样回传、确认前锁定、失败保留确认值、无声明整枚隐藏。 */
    @Test
    void usesDeclaredLevelsAndKeepsConfirmedSelection() throws Exception {
        fx(() -> {
            SessionPane pane = pane();
            Button chip = (Button) pane.lookup(".fx-effort-chip");
            assertFalse(chip.isVisible());
            assertFalse(chip.isManaged());
            List<String> selections = new ArrayList<>();
            pane.setOnThoughtLevelSelected(selections::add);
            List<SessionThoughtLevel> levels = List.of(
                    new SessionThoughtLevel("low", "Low", ""),
                    new SessionThoughtLevel("high", "High", "Deeper reasoning"),
                    new SessionThoughtLevel("max", "Max", ""));
            pane.setThoughtLevels(levels, "high");
            ((TextArea) pane.lookup(".f-text-area")).setText("draft");
            Button send = sendButton(pane);
            assertFalse(send.isDisabled());
            assertTrue(chip.isVisible());
            assertTrue(chip.isManaged());
            assertEquals("High", chip.getAccessibleText());

            // 未声明值与当前值不发请求。
            pane.selectThoughtLevel("invented");
            pane.selectThoughtLevel("high");
            assertTrue(selections.isEmpty());

            chip.fire();
            List<PopoverItem> items = pane.getScene().getRoot().lookupAll(".f-popover-item").stream()
                    .map(PopoverItem.class::cast).toList();
            assertEquals(3, items.size());
            javafx.scene.Parent header =
                    (javafx.scene.Parent) pane.getScene().getRoot().lookup(".f-popover-header");
            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_EFFORT_TITLE),
                    ((Label) header.lookup(".f-popover-title")).getText());
            javafx.scene.Parent menu = items.getFirst().getParent();
            assertEquals(I18n.get(I18nKeys.UI_COMPOSER_EFFORT_FOOT),
                    ((Label) menu.lookup(".fx-effort-foot")).getText());
            assertTrue(items.stream().anyMatch(item -> item.label().getText().equals("High") && item.isChecked()));

            items.stream().filter(item -> item.label().getText().equals("Max")).findFirst().orElseThrow().fire();
            assertEquals(List.of("max"), selections);
            // 确认前保持 Agent 最后确认值，并锁住芯片与发送。
            assertEquals("high", pane.currentThoughtLevel());
            assertEquals("High", chip.getAccessibleText());
            assertTrue(chip.isDisabled());
            assertTrue(send.isDisabled());
            pane.selectThoughtLevel("low");
            assertEquals(1, selections.size());

            // Agent 确认后解锁；只显示 Agent 返回的名称。
            pane.setThoughtLevels(levels, "max");
            assertFalse(chip.isDisabled());
            assertFalse(send.isDisabled());
            assertEquals("Max", chip.getAccessibleText());
            pane.selectThoughtLevel("low");
            pane.setThoughtLevels(levels, "low");
            assertEquals("Low", chip.getAccessibleText());
            assertEquals(2, selections.size());

            // Agent 返回未声明过的值：原样显示，不擅自改成第一项。
            pane.setThoughtLevels(levels, "agent:custom");
            assertEquals("agent:custom", chip.getAccessibleText());

            // 当前模型不再声明思考强度：整枚隐藏且不占位。
            pane.setThoughtLevels(List.of(), "");
            assertFalse(chip.isVisible());
            assertFalse(chip.isManaged());
            assertEquals("", pane.currentThoughtLevel());
            pane.dispose();
        });
    }

    /** 运行、审批、恢复与空工作区不能向 Agent 发出档位修改。 */
    @Test
    void blocksSelectionWhileSessionIsUnavailable() throws Exception {
        fx(() -> {
            SessionPane pane = pane();
            List<SessionThoughtLevel> levels = List.of(
                    new SessionThoughtLevel("low", "Low", ""),
                    new SessionThoughtLevel("high", "High", ""));
            pane.setThoughtLevels(levels, "low");
            List<String> selections = new ArrayList<>();
            pane.setOnThoughtLevelSelected(selections::add);
            for (SessionState state : List.of(SessionState.RUNNING, SessionState.WAITING)) {
                pane.setState(state);
                pane.selectThoughtLevel("high");
            }
            pane.setState(SessionState.IDLE);
            pane.setRestoring(true);
            pane.selectThoughtLevel("high");
            pane.setRestoring(false);
            pane.setWorkspaceReady(false);
            pane.selectThoughtLevel("high");
            assertTrue(selections.isEmpty());
            pane.setWorkspaceReady(true);
            pane.selectThoughtLevel("high");
            assertEquals(List.of("high"), selections);
            pane.dispose();
        });
    }

    /** 找到输入器里的 Send 按钮。 */
    private static Button sendButton(SessionPane pane) {
        return pane.lookupAll(".f-button").stream().filter(Button.class::isInstance)
                .map(Button.class::cast)
                .filter(button -> I18n.get(I18nKeys.UI_CHAT_SEND).equals(button.getText()))
                .findFirst().orElseThrow();
    }

    /** 创建完成离屏布局的会话页。 */
    private static SessionPane pane() {
        SessionPane pane = new SessionPane("Test");
        StackPane root = new StackPane(pane);
        new Scene(root, 900, 640);
        root.applyCss();
        root.layout();
        return pane;
    }

    /** 在 JavaFX 线程执行断言并传回失败原因。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }
}