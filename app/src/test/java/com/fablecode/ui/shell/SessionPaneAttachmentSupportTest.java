package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Control;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 文件附件入口随 Agent 能力收起：禁用 + 原因 tooltip + 拖拽层文案，不让用户发完才吃 -32602。 */
class SessionPaneAttachmentSupportTest {

    /** 初始化 JavaFX 工具包（离屏，不显示窗口）。 */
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

    /** 默认可用；Agent 声明不可用后按钮禁用并说明原因，恢复能力后再放开。 */
    @Test
    void fileAttachmentEntryFollowsAgentCapability() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            SessionPane pane = new SessionPane("Test");
            new Scene(new StackPane(pane), 900, 640);

            Control attach = (Control) pane.lookup(".fx-composer-attach");
            assertNotNull(attach, "附件按钮要在输入器里");
            assertFalse(attach.isDisabled(), "默认 Agent 可收文件引用");
            assertEquals(I18n.get(I18nKeys.UI_FILE_ATTACH_HINT), attach.getTooltip().getText());

            pane.setFileAttachmentsSupported(false);
            assertTrue(attach.isDisabled(), "不支持时禁用，避免挂上发不出去");
            assertEquals(I18n.get(I18nKeys.UI_FILE_UNSUPPORTED_HINT), attach.getTooltip().getText());
            javafx.scene.control.Label hint = (javafx.scene.control.Label) pane.lookup(".fx-composer-drop-hint");
            assertNotNull(hint);
            assertEquals(I18n.get(I18nKeys.UI_FILE_UNSUPPORTED), hint.getText(),
                "拖拽层改为说明，而不是仍提示「拖进来」");

            pane.setFileAttachmentsSupported(true);
            assertFalse(attach.isDisabled());
            assertEquals(I18n.get(I18nKeys.UI_FILE_ATTACH_HINT), attach.getTooltip().getText());
            assertEquals(I18n.get(I18nKeys.UI_FILE_DROP_HINT), hint.getText());
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }
}
