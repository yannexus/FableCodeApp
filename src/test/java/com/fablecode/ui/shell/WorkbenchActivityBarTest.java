package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.FxWindow;
import com.fablecode.ui.components.FActivityBar;
import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FSidePanel;
import com.fablecode.ui.components.FTabBar;
import com.fablecode.ui.components.FTabItem;
import com.fablecode.ui.dialog.FxDialog;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 活动栏选中态必须反映真实面板状态：
 * 右侧 Git 面板默认收起时图标不能亮，展开后才选中，再次收起后清空。
 */
class WorkbenchActivityBarTest {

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

    /** 无工作区预览：右侧面板收起，Git 图标不选中；点开再点关，选中态跟随。 */
    @Test
    void rightActivityBarTracksCollapsedPanel() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("no-project");
            FActivityBar right = (FActivityBar) workbench.lookup(".f-activity-bar-right");
            FActivityBar left = (FActivityBar) workbench.lookup(".f-activity-bar-left");
            FTabBar tabBar = (FTabBar) workbench.lookup(".f-tab-bar");
            assertNotNull(right, "找不到右侧活动栏");
            assertNotNull(left, "找不到左侧活动栏");
            assertNotNull(tabBar, "找不到页签栏");
            assertTrue(tabBar.tools().getChildren().isEmpty(), "页签栏不应再有常驻工具按钮");

            // 添加按钮不再自动选中第一项：右侧面板收起时不应亮 Git。
            assertNull(right.selectedId(), "右侧面板收起时 Git 不能处于选中态");
            assertEquals("workspace", left.selectedId(), "左侧应显示当前工作区面板");

            // 第一次点击：展开 Git 面板，图标选中。
            right.item("git").fire();
            assertEquals("git", right.selectedId(), "展开 Git 面板后图标应选中");

            // 第二次点击：收起面板，图标必须同步熄灭。
            right.item("git").fire();
            assertNull(right.selectedId(), "收起 Git 面板后图标应取消选中");
        });
    }

    /** Agent sessions 面板标题行的 + 新建会话页签，且不关闭已打开的会话页签。 */
    @Test
    void sessionsPanelPlusCreatesNewSession() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("no-sessions");
            FSidePanel leftPanel = (FSidePanel) workbench.lookup(".f-side-panel-left");
            FTabBar tabBar = (FTabBar) workbench.lookup(".f-tab-bar");
            assertNotNull(leftPanel, "找不到左侧面板");
            assertNotNull(tabBar, "找不到页签栏");

            FButton add = (FButton) leftPanel.tools().getChildren().get(0);
            assertEquals(I18n.get(I18nKeys.UI_PANEL_NEW_SESSION),
                ((Tooltip) add.getTooltip()).getText(), "会话面板的 + 应提示新建会话");
            assertNotNull(add.getOnAction(), "会话面板的 + 必须挂新建动作");

            tabBar.item("session").title("Changed");
            add.fire();
            assertEquals("Changed", tabBar.item("session").title(),
                "新建会话不能关掉或改写已打开的会话页签");
            assertEquals(2, tabBar.tabs().size(), "新建会话应额外打开一个页签");
            FTabItem created = tabBar.selectedItem();
            assertNotNull(created, "新建后应选中新页签");
            assertEquals(I18n.get(I18nKeys.SESSIONS_NEW), created.title(),
                "新页签标题应为 New session");
            assertNotEquals("session", created.id(), "新页签不能复用旧页签 id");
        });
    }

    /**
     * 宽度真源统一：主窗 / 子窗关闭按钮、左右活动栏都是 44；活动栏按钮盒 32、图标 20。
     *
     * <p>样式表必须真实应用（AUTHOR 规则会覆盖 Java setter），所以每个场景都走 applyCss + 布局。</p>
     */
    @Test
    void activityBarsAndCloseButtonsShareWidth44() throws Exception {
        fx(() -> {
            final double width = 44;

            // 主窗口：复用生产的 FxWindow（自带 tokens / base / theme 样式表与自绘标题栏）。
            Stage mainStage = new Stage();
            FxWindow mainWindow = FxWindow.attach(mainStage);
            Parent mainRoot = mainWindow.scene().getRoot();
            mainRoot.applyCss();
            ((Region) mainRoot).resize(1200, 800);
            mainRoot.layout();
            assertEquals(width, mainWindow.titleBar().closeButton().getWidth(), 0.01,
                "主窗口关闭按钮宽应为 44");

            // 活动栏：Workbench 本身没有 Scene，挂一张同款样式表的场景再量。
            Workbench workbench = new Workbench("no-project");
            Scene scene = new Scene(workbench, 1200, 800);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                    "theme/theme-dark.css")) {
                scene.getStylesheets()
                    .add(getClass().getResource("/com/fablecode/ui/" + path).toExternalForm());
            }
            workbench.applyCss();
            workbench.resize(1200, 800);
            workbench.layout();
            FActivityBar left = (FActivityBar) workbench.lookup(".f-activity-bar-left");
            FActivityBar right = (FActivityBar) workbench.lookup(".f-activity-bar-right");
            assertNotNull(left, "找不到左侧活动栏");
            assertNotNull(right, "找不到右侧活动栏");
            assertEquals(width, left.getWidth(), 0.01, "左侧活动栏宽应为 44");
            assertEquals(width, right.getWidth(), 0.01, "右侧活动栏宽应为 44");
            assertEquals(mainWindow.titleBar().closeButton().getWidth(), left.getWidth(), 0.01,
                "左活动栏应与主窗关闭按钮同宽");
            assertEquals(mainWindow.titleBar().closeButton().getWidth(), right.getWidth(), 0.01,
                "右活动栏应与主窗关闭按钮同宽");

            // 按钮盒 32（FButton.IconSize.ACTIVITY）与图标 20（FButton.IconSize.ACTIVITY.iconSize）。
            FButton workspace = left.item("workspace");
            assertNotNull(workspace, "找不到工作区按钮");
            assertEquals(32, workspace.getWidth(), 0.01, "活动栏按钮盒应为 32");
            assertEquals(32, workspace.getHeight(), 0.01, "活动栏按钮盒应为 32");
            assertEquals(FButton.IconSize.ACTIVITY.boxSize(), workspace.getWidth(), 0.01);
            assertEquals(20, FButton.IconSize.ACTIVITY.iconSize(), 0.01,
                "活动栏图标档应为 20");
            Node icon = workspace.getGraphic();
            assertNotNull(icon, "工作区按钮应有图标");
            assertEquals(20, icon.getLayoutBounds().getWidth(), 0.01, "活动栏图标视口应为 20");
            assertEquals(20, icon.getLayoutBounds().getHeight(), 0.01, "活动栏图标视口应为 20");

            // 子窗口：FxDialog 与主窗共用 FTitleBarButton / .f-title-button，关闭按钮同宽 44。
            FxDialog dialog = FxDialog.of("Dialog", "subtitle");
            Parent dialogRoot = dialog.window().scene().getRoot();
            dialogRoot.applyCss();
            ((Region) dialogRoot).resize(560, 400);
            dialogRoot.layout();
            assertEquals(width, dialog.window().titleBar().closeButton().getWidth(), 0.01,
                "子窗口关闭按钮宽应为 44");
        });
    }
}
