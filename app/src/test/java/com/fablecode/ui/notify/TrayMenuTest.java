package com.fablecode.ui.notify;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Rectangle2D;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 托盘右键菜单：透明窗口弹出、位置夹取到可视区域、Show / Exit 回调、Esc 收起。
 */
class TrayMenuTest {

    /** 当前测试创建的菜单（每个用例结束收起窗口，避免残留遮住别的测试）。 */
    private TrayMenu menu;

    /** 初始化工具包，不让最后一个窗口关闭后退出 FX 线程。 */
    @BeforeAll
    static void startFx() throws Exception {
        Platform.setImplicitExit(false);
        FutureTask<Void> ready = new FutureTask<>(() -> null);
        try {
            Platform.startup(ready);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(ready);
        }
        ready.get(15, TimeUnit.SECONDS);
    }

    /** 每个用例结束收起菜单窗口。 */
    @AfterEach
    void cleanup() throws Exception {
        if (menu != null) {
            fx(() -> menu.hide());
            menu = null;
        }
    }

    /** 在 JavaFX 线程执行动作并等待完成。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /**
     * 弹出菜单位于当前显示器可视区域内（贴屏幕右下角也自动收进来），并带弹层样式。
     */
    @Test
    void showsInsideVisualBoundsWithPopoverStyles() throws Exception {
        fx(() -> {
            menu = new TrayMenu(null, () -> {
            }, () -> {
            });
            Rectangle2D visual = Screen.getPrimary().getVisualBounds();
            // 模拟任务栏上的托盘指针：在可视区域右下角之外点击。
            menu.showAt(visual.getMaxX() - 4, visual.getMaxY() + 24);

            assertTrue(menu.isShowing(), "菜单应当弹出");
            assertEquals(I18n.get(I18nKeys.APP_NAME), menu.stage().getTitle());
            assertTrue(menu.card().getStyleClass().contains("f-popover"));
            assertTrue(menu.card().getStyleClass().contains("fx-tray-menu"));
            assertTrue(menu.stage().isAlwaysOnTop());
            // 透明窗口的场景根必须清掉 Modena `.root` 默认背景，否则卡片四周会出现浅灰/白色矩形底。
            Region sceneRoot = (Region) menu.stage().getScene().getRoot();
            assertTrue(sceneRoot.getStyleClass().contains("fx-tray-menu-root"));
            assertTrue(sceneRoot.getBackground() == null || sceneRoot.getBackground().getFills().stream()
                    .allMatch(fill -> fill.getFill().equals(Color.TRANSPARENT)),
                "场景根背景应为透明：" + sceneRoot.getBackground());

            // 可见卡片（不含四周阴影留白）应完整落在可视区域内，并尽量贴近指针。
            javafx.geometry.Bounds card = menu.card().localToScreen(menu.card().getLayoutBounds());
            assertTrue(card.getMinX() >= visual.getMinX() && card.getMaxX() <= visual.getMaxX(),
                "卡片水平方向应完整落在可视区域内：" + card + " vs " + visual);
            assertTrue(card.getMinY() >= visual.getMinY() && card.getMaxY() <= visual.getMaxY(),
                "卡片垂直方向应完整落在可视区域内：" + card + " vs " + visual);
            assertTrue(Math.abs(card.getMaxY() - (visual.getMaxY() - 6)) < 1.5,
                "托盘在任务栏上时卡片底边应贴近任务栏上沿而不是被阴影留白抬高：" + card.getMaxY());
        });
    }

    /** 指针在屏幕中部时，菜单应贴着指针位置弹出，而不是被夹取到屏幕角落。 */
    @Test
    void showsNearPointerInsteadOfScreenCorner() throws Exception {
        fx(() -> {
            menu = new TrayMenu(null, () -> {
            }, () -> {
            });
            menu.showAt(600, 500);
            javafx.geometry.Bounds card = menu.card().localToScreen(menu.card().getLayoutBounds());
            assertTrue(Math.abs(card.getMaxX() - 612) < 1.5,
                "卡片右缘应靠近指针 +12px，实际 " + card);
            assertTrue(Math.abs(card.getMaxY() - 500) < 1.5,
                "卡片底边应贴近指针 Y，实际 " + card);
        });
    }

    /** 点击「Show」先收起菜单，再触发回窗回调。 */
    @Test
    void showItemHidesAndInvokesActivate() throws Exception {
        AtomicInteger activated = new AtomicInteger();
        fx(() -> {
            menu = new TrayMenu(null, activated::incrementAndGet, () -> {
            });
            menu.showAt(420, 420);
            assertTrue(menu.isShowing());
            assertEquals(I18n.get(I18nKeys.UI_TRAY_SHOW), menu.showItem().label().getText());
            menu.showItem().fire();
            assertFalse(menu.isShowing(), "选中后菜单应收起");
            assertEquals(1, activated.get());
        });
    }

    /** 点击「Exit」先收起菜单，再触发退出回调。 */
    @Test
    void exitItemHidesAndInvokesExit() throws Exception {
        AtomicInteger exited = new AtomicInteger();
        fx(() -> {
            menu = new TrayMenu(null, () -> {
            }, exited::incrementAndGet);
            menu.showAt(420, 420);
            assertEquals(I18n.get(I18nKeys.UI_TRAY_EXIT), menu.exitItem().label().getText());
            assertTrue(menu.exitItem().getStyleClass().contains("fx-tray-menu-exit"));
            menu.exitItem().fire();
            assertFalse(menu.isShowing(), "选中后菜单应收起");
            assertEquals(1, exited.get());
        });
    }

    /** 按 Esc 收起菜单且不触发任何回调。 */
    @Test
    void escapeHidesMenuWithoutInvokingCallbacks() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        fx(() -> {
            menu = new TrayMenu(null, calls::incrementAndGet, calls::incrementAndGet);
            menu.showAt(420, 420);
            assertTrue(menu.isShowing());
            Event.fireEvent(menu.card(), new KeyEvent(KeyEvent.KEY_PRESSED, "", "", KeyCode.ESCAPE,
                false, false, false, false));
            assertFalse(menu.isShowing(), "Esc 应收起菜单");
            assertEquals(0, calls.get());
        });
    }
}