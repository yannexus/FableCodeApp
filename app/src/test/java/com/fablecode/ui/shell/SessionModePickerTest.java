package com.fablecode.ui.shell;

import com.fablecode.session.SessionMode;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.shell.WorkbenchModel.SessionState;
import com.fableui.ui.components.PopoverItem;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.TextArea;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 输入框底部模式选择器使用 Agent 数据，并等待协议确认后显示新值。 */
class SessionModePickerTest {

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

    /** 验证真实 ID 回传、等待确认、失败回填与无模式隐藏。 */
    @Test
    void usesDeclaredChoicesAndKeepsConfirmedSelection() throws Exception {
        fx(() -> {
            SessionPane pane = pane();
            Button chip = (Button) pane.lookup(".fx-mode-chip");
            assertFalse(chip.isVisible());
            assertFalse(chip.isManaged());
            List<String> selections = new ArrayList<>();
            pane.setOnModeSelected(selections::add);
            List<SessionMode> modes = List.of(new SessionMode("team:review", "审阅", "Original description"),
                    new SessionMode("custom:implement", "Implement", "Make changes"));
            pane.setSessionModes(modes, "team:review");
            ((TextArea) pane.lookup(".f-text-area")).setText("draft");
            Button send = pane.lookupAll(".f-button").stream().filter(Button.class::isInstance)
                    .map(Button.class::cast).filter(button -> I18n.get(I18nKeys.UI_CHAT_SEND).equals(button.getText()))
                    .findFirst().orElseThrow();
            assertFalse(send.isDisabled());
            assertTrue(chip.isVisible());
            assertEquals("审阅", chip.getAccessibleText());
            assertTrue(selections.isEmpty());
            pane.selectMode("invented");
            pane.selectMode("team:review");
            assertTrue(selections.isEmpty());
            chip.fire();
            List<PopoverItem> items = pane.getScene().getRoot().lookupAll(".f-popover-item").stream()
                    .map(PopoverItem.class::cast).toList();
            assertEquals(2, items.size());
            for (PopoverItem item : items) {
                assertFalse(item.lookup(".f-popover-item-icon").isVisible());
                assertFalse(item.lookup(".f-popover-item-icon").isManaged());
            }
            javafx.scene.Parent menu = items.getFirst().getParent();
            // 标题固定在顶部 header，可滚动 body 里只剩两条模式 + 底部说明。
            assertEquals(3, menu.getChildrenUnmodifiable().size());
            javafx.scene.Parent header =
                    (javafx.scene.Parent) pane.getScene().getRoot().lookup(".f-popover-header");
            assertEquals(I18n.get(I18nKeys.UI_CHAT_MODE_PICKER),
                    ((javafx.scene.control.Label) header.lookup(".f-popover-title")).getText());
            assertEquals(I18n.get(I18nKeys.UI_CHAT_MODE_FOOT),
                    ((javafx.scene.control.Label) menu.lookup(".fx-mode-foot")).getText());
            for (PopoverItem item : items) {
                assertFalse(item.lookup(".f-popover-item-desc").isManaged());
            }
            assertTrue(items.stream().anyMatch(item -> item.label().getText().equals("审阅") && item.isChecked()));
            items.stream().filter(item -> item.label().getText().equals("Implement")).findFirst().orElseThrow().fire();
            assertEquals(List.of("custom:implement"), selections);
            assertEquals("team:review", pane.currentMode());
            assertEquals("审阅", chip.getAccessibleText());
            assertTrue(chip.isDisabled());
            assertTrue(send.isDisabled());
            pane.selectMode("custom:implement");
            assertEquals(1, selections.size());
            pane.setSessionModes(modes, "team:review");
            assertFalse(chip.isDisabled());
            assertFalse(send.isDisabled());
            pane.selectMode("custom:implement");
            pane.setSessionModes(modes, "custom:implement");
            assertEquals("Implement", chip.getAccessibleText());
            assertEquals(2, selections.size());
            pane.setSessionModes(modes, "agent:new-mode");
            assertEquals("agent:new-mode", chip.getAccessibleText());
            pane.setSessionModes(List.of(), "");
            assertFalse(chip.isVisible());
            assertFalse(chip.isManaged());
            assertEquals("", pane.currentMode());
            pane.dispose();
        });
    }

    /** 运行、审批、历史回放与空工作区不能向 Agent 发出模式修改。 */
    @Test
    void blocksSelectionWhileSessionIsUnavailable() throws Exception {
        fx(() -> {
            SessionPane pane = pane();
            pane.setSessionModes(List.of(new SessionMode("review", "Review", ""),
                    new SessionMode("edit", "Edit", "")), "review");
            List<String> selections = new ArrayList<>();
            pane.setOnModeSelected(selections::add);
            for (SessionState state : List.of(SessionState.RUNNING, SessionState.WAITING)) {
                pane.setState(state);
                pane.selectMode("edit");
            }
            pane.setState(SessionState.IDLE);
            pane.setRestoring(true);
            pane.selectMode("edit");
            pane.setRestoring(false);
            pane.setWorkspaceReady(false);
            pane.selectMode("edit");
            assertTrue(selections.isEmpty());
            pane.setWorkspaceReady(true);
            pane.selectMode("edit");
            assertEquals(List.of("edit"), selections);
            pane.dispose();
        });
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
