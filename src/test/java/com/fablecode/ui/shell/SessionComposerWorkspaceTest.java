package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 空工作区时输入器必须禁用并说明原因，不能允许在没有 cwd 的情况下发送。
 */
class SessionComposerWorkspaceTest {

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

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /** 没有工作区时提示先打开文件夹；选定后恢复常规提示。 */
    @Test
    void workspaceReadyTogglesComposerHint() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            StackPane root = new StackPane(pane);
            new Scene(root, 900, 640);
            root.applyCss();
            root.layout();

            pane.setWorkspaceReady(false);
            assertFalse(pane.isWorkspaceReady());
            Label hint = (Label) pane.lookup(".fx-composer-hint");
            assertEquals(I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY), hint.getText());

            pane.setWorkspaceReady(true);
            assertTrue(pane.isWorkspaceReady());
            assertFalse(I18n.get(I18nKeys.WORKSPACE_EMPTY_BODY).equals(hint.getText()));
        });
    }
}
