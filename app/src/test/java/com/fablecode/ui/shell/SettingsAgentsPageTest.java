package com.fablecode.ui.shell;

import com.fablecode.agent.AcpConfig;
import com.fablecode.agent.AgentProfile;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Agents 路径行：去掉固定的 User file 徽标，Open 真正打开配置文件。 */
class SettingsAgentsPageTest {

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
        task.get(15, TimeUnit.SECONDS);
    }

    /** 路径行不再显示来源徽标，Open 把真实配置路径交给打开动作。 */
    @Test
    void openUsesConfigPathWithoutUserFileBadge() throws Exception {
        fx(() -> {
            AcpConfig config = new AcpConfig(1, "opencode",
                List.of(new AgentProfile("opencode", "OpenCode", "opencode", List.of("acp"),
                    true, null)));
            SettingsAgentsPage page = new SettingsAgentsPage(config, "C:/profile/acp.json");
            AtomicReference<String> opened = new AtomicReference<>();
            page.setConfigOpener(opened::set);
            StackPane root = new StackPane(page);
            new Scene(root, 900, 700);
            root.applyCss();
            root.layout();

            assertNull(page.lookup(".f-badge"), "Agents 路径行不应再显示 User file 徽标");
            Button open = button(page, I18n.get(I18nKeys.UI_SETTINGS_AGENTS_OPEN));
            assertNotNull(open.getOnAction(), "Open 按钮必须绑定动作");
            open.getOnAction().handle(new ActionEvent());
            assertEquals("C:/profile/acp.json", opened.get(), "Open 应使用当前配置路径");

            page.setState("readonly");
            assertEquals(I18n.get(I18nKeys.UI_SETTINGS_AGENTS_COPY_PATH), open.getText(),
                "只读时按钮降级为 Copy path");
            assertFalse(open.isDisabled(), "Copy path 不依赖系统文件管理器");
        });
    }

    /** 按文字找页面里的按钮。 */
    private static Button button(Node root, String text) {
        for (Node node : root.lookupAll(".f-button")) {
            if (node instanceof Button candidate && text.equals(candidate.getText())) {
                return candidate;
            }
        }
        throw new AssertionError("找不到按钮: " + text);
    }
}
