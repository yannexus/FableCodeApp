package com.fablecode.ui.conversation;

import com.fablecode.ui.TestStylesheets;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.components.FIcon;
import com.fableui.ui.components.FButton;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Jump to latest 按钮的命中区必须就是那枚 36×36 的圆形。
 *
 * <p>
 * 曾经的 bug：阴影写在按钮自己的 CSS 上，{@code dropshadow(18, offset 6)} 把
 * {@code boundsInLocal} 从按钮尺寸撑到 72×72，而 Region 的命中判定走 bounds，
 * 于是图标四周多出一大圈看不见的可点区域，还盖住了右侧面板分隔条的拖拽带。
 * </p>
 */
class JumpLatestHitAreaTest {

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
        Platform.setImplicitExit(false);
    }

    /** 按钮命中区严格等于自身布局尺寸，阴影不再撑大它。 */
    @Test
    void hitAreaMatchesButtonSize() throws Exception {
        fx(() -> {
            StackPane root = mount();
            FButton button = (FButton) root.lookup(".fx-jump-latest");
            assertNotNull(button, "jump button not found");

            assertEquals(ConversationView.JUMP_BUTTON_SIZE, button.getLayoutBounds().getWidth(),
                0.01, "按钮应为 36×36");
            assertEquals(ConversationView.JUMP_BUTTON_SIZE, button.getLayoutBounds().getHeight(),
                0.01, "按钮应为 36×36");
            assertEquals(button.getLayoutBounds(), button.getBoundsInLocal(),
                "boundsInLocal 不得被投影撑大，否则命中区会大于圆形");

            // 圆形之外（右上 / 右下 / 正下方）都不该命中。
            double outsideX = ConversationView.JUMP_BUTTON_SIZE + 4;
            double center = ConversationView.JUMP_BUTTON_SIZE / 2;
            assertFalse(button.contains(outsideX, center), "图标右侧 4px 处不应命中");
            assertFalse(button.contains(center, outsideX), "图标下方 4px 处不应命中");
            assertFalse(button.contains(-4, center), "图标左侧 4px 处不应命中");
            // 圆心仍然可点。
            assertTrue(button.contains(center, center), "圆心必须可点");
        });
    }

    /** 投影由独立的鼠标穿透装饰层承担，视觉保留、事件不吃。 */
    @Test
    void shadowLayerIsMouseTransparent() throws Exception {
        fx(() -> {
            StackPane root = mount();
            Node shadow = root.lookup(".fx-jump-latest-shadow");
            assertNotNull(shadow, "shadow layer not found");
            assertTrue(shadow.isMouseTransparent(), "投影层必须鼠标穿透");
            Region region = (Region) shadow;
            assertEquals(ConversationView.JUMP_BUTTON_SIZE, region.getLayoutBounds().getWidth(),
                0.01, "投影层与按钮同尺寸");
            assertEquals(ConversationView.JUMP_BUTTON_SIZE, region.getLayoutBounds().getHeight(),
                0.01, "投影层与按钮同尺寸");
        });
    }

    /** 造一个与真实布局一致的挂载环境（右下角、右 16 / 下 14）。 */
    private static StackPane mount() {
        FButton button = FButton.iconOnly(
            FIcon.of(LucideIcon.Glyph.ARROW_DOWN, "fx-jump-latest-icon")
                .size(ConversationView.JUMP_ICON_SIZE))
            .boxSize(ConversationView.JUMP_BUTTON_SIZE);
        button.getStyleClass().add("fx-jump-latest");
        Region shadow = new Region();
        shadow.getStyleClass().add("fx-jump-latest-shadow");
        shadow.setMouseTransparent(true);
        shadow.setMinSize(ConversationView.JUMP_BUTTON_SIZE, ConversationView.JUMP_BUTTON_SIZE);
        shadow.setPrefSize(ConversationView.JUMP_BUTTON_SIZE, ConversationView.JUMP_BUTTON_SIZE);
        shadow.setMaxSize(ConversationView.JUMP_BUTTON_SIZE, ConversationView.JUMP_BUTTON_SIZE);

        StackPane root = new StackPane(shadow, button);
        Scene scene = new Scene(root, 400, 300);
        for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
            "theme/theme-dark.css", "components/components.css", "pages/panels.css",
            "pages/shell.css", "pages/conversation.css")) {
            scene.getStylesheets().add(TestStylesheets.url(path));
        }
        StackPane.setAlignment(shadow, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(shadow, new javafx.geometry.Insets(0, 16, 14, 0));
        StackPane.setAlignment(button, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(button, new javafx.geometry.Insets(0, 16, 14, 0));

        Stage stage = new Stage();
        stage.setScene(scene);
        stage.show();
        root.applyCss();
        root.layout();
        return root;
    }

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }
}