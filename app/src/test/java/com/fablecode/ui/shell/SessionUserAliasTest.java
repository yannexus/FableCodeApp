package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.settings.AppSettings;
import com.fablecode.ui.conversation.ChatMessage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 用户消息别名 / 昵称：默认显示 You，设置后立即刷新已渲染消息。
 */
class SessionUserAliasTest {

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

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /** 设置别名后用户消息身份行立即改名；清空恢复默认 You。 */
    @Test
    void userAliasAppliesAndRefreshesRenderedMessages() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("Test");
            new Scene(new StackPane(pane), 900, 640);
            pane.setUserAlias("小明");
            pane.setItems(List.of(ChatMessage.user("hello", "12:00")));
            pane.getScene().getRoot().applyCss();
            pane.getScene().getRoot().layout();

            List<String> authors = authors(pane);
            assertTrue(authors.contains("小明"), "用户消息身份行应显示别名");
            assertFalse(authors.contains(I18n.get(I18nKeys.CONVERSATION_YOU)),
                "设置别名后不应再显示默认 You");

            pane.setUserAlias("Xiao Ming");
            authors.clear();
            authors.addAll(authors(pane));
            assertTrue(authors.contains("Xiao Ming"), "改名后已渲染消息应同步更新");
            assertFalse(authors.contains("小明"), "旧别名不应残留");

            pane.setUserAlias("");
            authors.clear();
            authors.addAll(authors(pane));
            assertTrue(authors.contains(I18n.get(I18nKeys.CONVERSATION_YOU)),
                "清空别名应回到默认 You");
            pane.dispose();
        });
    }

    /** 设置值去空白并截断过长昵称，空值回到空串。 */
    @Test
    void aliasSettingIsNormalizedAndBounded() {
        assertEquals("张三", AppSettings.Ui.defaults().withUserAlias("  张三  ").userAlias());
        assertEquals("", AppSettings.Ui.defaults().withUserAlias(null).userAlias());
        String longAlias = "x".repeat(200);
        assertEquals(AppSettings.Ui.MAX_USER_ALIAS_LENGTH,
            AppSettings.Ui.defaults().withUserAlias(longAlias).userAlias().length());
    }

    /** 收集已渲染消息的身份行作者名。 */
    private static List<String> authors(SessionPane pane) {
        List<String> names = new ArrayList<>();
        for (Node node : pane.lookupAll(".f-message-who")) {
            if (node instanceof Label label) {
                names.add(label.getText());
            }
        }
        return names;
    }
}
