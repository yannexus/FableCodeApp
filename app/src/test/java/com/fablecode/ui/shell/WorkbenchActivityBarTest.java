package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FFileTree;
import com.fableui.ui.FxWindow;
import com.fableui.ui.components.FActivityBar;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FSidePanel;
import com.fableui.ui.components.FTabBar;
import com.fableui.ui.components.FTabItem;
import com.fableui.ui.dialog.FxDialog;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
            assertNotNull(right, "activity bar not found");
            assertNotNull(left, "activity bar not found");
            assertNotNull(tabBar, "tab bar not found");
            assertTrue(tabBar.tools().getChildren().isEmpty(), "tab bar should no longer have a persistent tools button");

            // 添加按钮不再自动选中第一项：右侧面板收起时不应亮 Git。
            assertNull(right.selectedId(), "git panel should not be selected while the right panel is collapsed");
            assertEquals("workspace", left.selectedId(), "left should show the workspace panel");

            // 第一次点击：展开 Git 面板，图标选中。
            right.item("git").fire();
            assertEquals("git", right.selectedId(), "git icon should be selected after expanding the git panel");

            // 第二次点击：收起面板，图标必须同步熄灭。
            right.item("git").fire();
            assertNull(right.selectedId(), "git icon should be deselected after collapsing the git panel");
        });
    }

    /** 工作区面板标题行：打开目录、折叠 / 展开全部、刷新。 */
    @Test
    void workspacePanelToolsOpenFolderAndToggleTree() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("no-project");
            FSidePanel leftPanel = (FSidePanel) workbench.lookup(".f-side-panel-left");
            assertNotNull(leftPanel, "left panel not found");
            assertEquals("workspace", leftPanel.getUserData(), "workspace panel should be open");

            List<Node> tools = leftPanel.tools().getChildren();
            assertEquals(3, tools.size(),
                "workspace header should expose open folder, expand/collapse, refresh");

            FButton open = (FButton) tools.get(0);
            assertEquals(I18n.get(I18nKeys.UI_PANEL_OPEN_WORKSPACE),
                ((Tooltip) open.getTooltip()).getText(),
                "workspace + should be the open folder entry");
            assertNotNull(open.getOnAction(), "open folder button should be wired");

            FButton fold = (FButton) tools.get(1);
            assertEquals(I18n.get(I18nKeys.UI_PANEL_COLLAPSE_ALL),
                ((Tooltip) fold.getTooltip()).getText(),
                "唯一的树工具按钮应只提供折叠全部");
            assertTrue(fold.isDisable(), "折叠按钮在没有文件树时应禁用");

            assertEquals(I18n.get(I18nKeys.UI_PANEL_REFRESH),
                ((Tooltip) ((FButton) tools.get(2)).getTooltip()).getText(),
                "last workspace tool should still be refresh");
        });
    }

    /**
     * 折叠全部按钮必须跟随真实树状态：全折叠时禁用，只要有目录展开就立刻可用。
     *
     * <p>回归场景：用户手动展开目录后按钮仍停在禁用态，因为当时只接了写盘回调，
     * 没有刷新工具栏。</p>
     */
    @Test
    void collapseButtonTracksTreeExpansion() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("empty");
            FSidePanel leftPanel = (FSidePanel) workbench.lookup(".f-side-panel-left");
            assertNotNull(leftPanel, "left panel not found");
            FButton fold = (FButton) leftPanel.tools().getChildren().get(1);
            FFileTree tree = (FFileTree) workbench.lookup(".f-file-tree");
            assertNotNull(tree, "file tree not found");
            // 预览默认全展开：按钮一开始就应该可用。
            assertFalse(fold.isDisable(), "expanded tree should enable collapse-all");

            fold.fire();
            assertTrue(tree.allCollapsed(), "collapse-all should fold every directory");
            assertTrue(fold.isDisable(), "collapse button must disable when nothing is expanded");

            FFileTree.Item dir = tree.roots().stream()
                .filter(FFileTree.Item::isDirectory)
                .filter(item -> !item.children().isEmpty())
                .findFirst()
                .orElseThrow(() -> new AssertionError("preview tree has no expandable directory"));
            tree.expanded(dir.path(), true);
            assertFalse(fold.isDisable(), "expanding a directory must re-enable collapse button");

            // 展开下级再接起上级：下级仍记着展开态，但一行都画不出来 —— 按钮必须回到禁用。
            FFileTree.Item child = dir.children().stream()
                .filter(FFileTree.Item::isDirectory)
                .filter(item -> !item.children().isEmpty())
                .findFirst()
                .orElseThrow(() -> new AssertionError("preview tree has no nested directory"));
            tree.expanded(child.path(), true);
            tree.expanded(dir.path(), false);
            assertTrue(tree.allCollapsed(), "收掉上级后画面上应没有展开目录");
            assertTrue(fold.isDisable(), "藏起来的展开态不应让折叠按钮保持可用");
            tree.expanded(dir.path(), true);
            assertFalse(fold.isDisable(), "重新展开上级即恢复可用");
        });
    }

    /**
     * 标题栏左projec / 分支两枚胶囊必须是同一套尺寸与字色：28 高、13px、主文字色。
     *
     * <p>回归场景：项目胶囊被 HBox 拉满整条标题栏高度，分支胶囊却锁 28 高；
     * 两者字号 13 / 12、颜色 primary / secondary，看起来一大一小。</p>
     */
    @Test
    void titleBarChipsShareHeightAndType() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("empty");
            // 标题栏业务区不在 Workbench 自己的场景里：单独挂进一个 44 高的条里量。
            javafx.scene.layout.StackPane bar = new javafx.scene.layout.StackPane(
                workbench.titleBarContent());
            bar.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
            bar.setPrefHeight(44);
            Scene scene = new Scene(bar, 600, 44);
            for (String path : List.of("theme/tokens.css", "theme/typography.css",
                    "theme/base.css", "theme/theme-dark.css", "components/components.css",
                    "pages/shell.css", "pages/panels.css", "pages/conversation.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            bar.applyCss();
            bar.resize(600, 44);
            bar.layout();

            Region project = (Region) bar.lookup(".fx-title-project");
            Region branch = (Region) bar.lookup(".fx-title-branch");
            assertNotNull(project, "project chip not found");
            assertNotNull(branch, "branch chip not found");
            assertEquals(28, project.getHeight(), 0.5, "project chip height");
            assertEquals(28, branch.getHeight(), 0.5, "branch chip height");
            assertEquals(project.getHeight(), branch.getHeight(), 0.5,
                "both title chips must use the same height");

            javafx.scene.control.Label projectLabel =
                (javafx.scene.control.Label) project.lookup(".label");
            javafx.scene.control.Label branchLabel =
                (javafx.scene.control.Label) branch.lookup(".fx-branch-name");
            assertNotNull(projectLabel, "project label not found");
            assertNotNull(branchLabel, "branch label not found");
            assertEquals(projectLabel.getFont().getSize(), branchLabel.getFont().getSize(), 0.01,
                "both chips must use the same font size");
            assertEquals(13, branchLabel.getFont().getSize(), 0.01,
                "branch name should match the project name at 13px");
            assertEquals(projectLabel.getTextFill(), branchLabel.getTextFill(),
                "both chips must use the same text color");
        });
    }

    /** Agent sessions 面板标题行的 + 新建会话页签，且不关闭已打开的会话页签。 */
    @Test
    void sessionsPanelPlusCreatesNewSession() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("no-sessions");
            FSidePanel leftPanel = (FSidePanel) workbench.lookup(".f-side-panel-left");
            FTabBar tabBar = (FTabBar) workbench.lookup(".f-tab-bar");
            assertNotNull(leftPanel, "left panel not found");
            assertNotNull(tabBar, "tab bar not found");

            FButton add = leftPanel.tools().getChildren().stream()
                .filter(FButton.class::isInstance)
                .map(FButton.class::cast)
                .filter(button -> button.getTooltip() instanceof Tooltip tip
                    && I18n.get(I18nKeys.UI_PANEL_NEW_SESSION).equals(tip.getText()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("new session button not found"));
            assertEquals(I18n.get(I18nKeys.UI_PANEL_NEW_SESSION),
                ((Tooltip) add.getTooltip()).getText(), "conversation panel + should hint at new session");
            assertNotNull(add.getOnAction(), "conversation panel + should attach the new session action");

            tabBar.item("session").title("Changed");
            add.fire();
            assertEquals("Changed", tabBar.item("session").title(),
                "creating a new session should not close or rewrite existing conversation tabs");
            assertEquals(2, tabBar.tabs().size(), "creating a new session should open one more tab");
            FTabItem created = tabBar.selectedItem();
            assertNotNull(created, "newly created tab should be selected");
            assertEquals(I18n.get(I18nKeys.SESSIONS_NEW), created.title(),
                "new tab title should be New session");
            assertNotEquals("session", created.id(), "new tab should not reuse the old session tab id");
        });
    }

    /**
     * 两侧活动栏都支持调整入口顺序，且顺序可通过布局快照保存和恢复。
     */
    @Test
    void bothActivityBarsSupportReorderAndLayoutRoundTrip() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("no-project");
            FActivityBar left = (FActivityBar) workbench.lookup(".f-activity-bar-left");
            FActivityBar right = (FActivityBar) workbench.lookup(".f-activity-bar-right");
            assertNotNull(left, "left activity bar not found");
            assertNotNull(right, "right activity bar not found");
            assertEquals(List.of("sessions", "workspace"), left.topItemIds(),
                "left order default");
            assertEquals(List.of("git", "graph"), right.topItemIds(),
                "right order default");

            assertTrue(left.moveTopItem("workspace", 0), "left move should change order");
            assertFalse(left.moveTopItem("workspace", 0), "same target index is a no-op");
            assertTrue(right.moveTopItem("graph", 0), "right move should change order");
            assertEquals(List.of("workspace", "sessions"), left.topItemIds(), "left reordered");
            assertEquals(List.of("graph", "git"), right.topItemIds(), "right reordered");

            VBox leftTop = (VBox) left.getChildrenUnmodifiable().get(0);
            assertSame(left.item("workspace"),
                ((StackPane) leftTop.getChildren().get(0)).getChildren().get(0),
                "left DOM order should follow topOrder");
            VBox rightTop = (VBox) right.getChildrenUnmodifiable().get(0);
            assertSame(right.item("graph"),
                ((StackPane) rightTop.getChildren().get(0)).getChildren().get(0),
                "right DOM order should follow topOrder");

            com.fablecode.settings.AppSettings.Layout snapshot = workbench.layoutSnapshot();
            assertEquals(List.of("workspace", "sessions"), snapshot.leftActivityOrder(),
                "layout snapshot should keep left order");
            assertEquals(List.of("graph", "git"), snapshot.rightActivityOrder(),
                "layout snapshot should keep right order");

            Workbench restored = new Workbench("no-project");
            restored.applyLayout(snapshot);
            FActivityBar restoredLeft = (FActivityBar) restored.lookup(".f-activity-bar-left");
            FActivityBar restoredRight = (FActivityBar) restored.lookup(".f-activity-bar-right");
            assertNotNull(restoredLeft, "restored left activity bar not found");
            assertNotNull(restoredRight, "restored right activity bar not found");
            assertEquals(List.of("workspace", "sessions"), restoredLeft.topItemIds(),
                "left order should restore from layout");
            assertEquals(List.of("graph", "git"), restoredRight.topItemIds(),
                "right order should restore from layout");
        });
    }

    /**
     * 拖动过程中显示悬浮拖影和占位块；松开后完成换位，并清掉拖影、占位和 pressed 状态。
     */
    @Test
    void dragShowsGhostAndPlaceholderAndClearsPressedState() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("no-project");
            Scene scene = new Scene(workbench, 1200, 800);
            workbench.applyCss();
            workbench.resize(1200, 800);
            workbench.layout();
            FActivityBar left = (FActivityBar) workbench.lookup(".f-activity-bar-left");
            assertNotNull(left, "left activity bar not found");
            FButton sessions = left.item("sessions");
            FButton workspace = left.item("workspace");
            assertNotNull(sessions, "sessions button not found");
            assertNotNull(workspace, "workspace button not found");
            Node sessionsNode = sessions.getParent();
            Bounds start = sessions.localToScene(sessions.getBoundsInLocal());
            Bounds target = workspace.localToScene(workspace.getBoundsInLocal());

            Event.fireEvent(sessions, mouseAt(MouseEvent.MOUSE_PRESSED,
                start.getCenterX(), start.getCenterY(), true));
            Event.fireEvent(sessions, mouseAt(MouseEvent.MOUSE_DRAGGED,
                start.getCenterX(), target.getMaxY() + 4, true));

            assertNotNull(left.lookup(".f-activity-ghost"), "drag ghost should be visible");
            assertNotNull(left.lookup(".f-activity-placeholder"),
                "drag placeholder should be visible");

            Event.fireEvent(sessions, mouseAt(MouseEvent.MOUSE_RELEASED,
                start.getCenterX(), target.getMaxY() + 4, false));

            assertEquals(List.of("workspace", "sessions"), left.topItemIds(),
                "drag should reorder top items");
            assertNull(left.lookup(".f-activity-ghost"), "ghost should be removed after drag");
            assertNull(left.lookup(".f-activity-placeholder"),
                "placeholder should be removed after drag");
            PseudoClass pressed = PseudoClass.getPseudoClass("pressed");
            assertFalse(sessions.getPseudoClassStates().contains(pressed),
                "dragged button must not stay pressed");
            assertFalse(sessionsNode.getPseudoClassStates().contains(pressed),
                "dragged item container must not stay pressed");
        });
    }

    /** 主键鼠标事件，只有场景坐标，没有 pickResult。 */
    private static MouseEvent mouseAt(javafx.event.EventType<MouseEvent> type,
        double sceneX, double sceneY, boolean primaryDown) {
        return new MouseEvent(type, sceneX, sceneY, sceneX, sceneY,
            MouseButton.PRIMARY, 1,
            false, false, false, false, primaryDown, false, false, false, false, true, null);
    }

    /** 左侧活动栏顶部顺序：会话第一，工作区第二。 */
    @Test
    void leftActivityBarOrdersSessionsBeforeWorkspace() throws Exception {
        fx(() -> {
            Workbench workbench = new Workbench("no-project");
            FActivityBar left = (FActivityBar) workbench.lookup(".f-activity-bar-left");
            assertNotNull(left, "left activity bar not found");
            VBox topGroup = (VBox) left.getChildrenUnmodifiable().get(0);
            assertEquals(2, topGroup.getChildren().size(), "left bar should have two top entries");
            StackPane first = (StackPane) topGroup.getChildren().get(0);
            StackPane second = (StackPane) topGroup.getChildren().get(1);
            assertSame(left.item("sessions"), first.getChildren().get(0),
                "sessions should be the first activity bar entry");
            assertSame(left.item("workspace"), second.getChildren().get(0),
                "workspace should be the second activity bar entry");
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
                "main window close button width should be 44");

            // 活动栏：Workbench 本身没有 Scene，挂一张同款样式表的场景再量。
            Workbench workbench = new Workbench("no-project");
            Scene scene = new Scene(workbench, 1200, 800);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                    "theme/theme-dark.css", "components/components.css", "pages/shell.css")) {
                scene.getStylesheets()
                    .add(com.fablecode.ui.TestStylesheets.url(path));
            }
            workbench.applyCss();
            workbench.resize(1200, 800);
            workbench.layout();
            FActivityBar left = (FActivityBar) workbench.lookup(".f-activity-bar-left");
            FActivityBar right = (FActivityBar) workbench.lookup(".f-activity-bar-right");
            assertNotNull(left, "activity bar not found");
            assertNotNull(right, "activity bar not found");
            assertEquals(width, left.getWidth(), 0.01, "left activity bar width should be 44");
            assertEquals(width, right.getWidth(), 0.01, "right activity bar width should be 44");
            assertEquals(mainWindow.titleBar().closeButton().getWidth(), left.getWidth(), 0.01,
                "left activity bar should be the same width as the main window close button");
            assertEquals(mainWindow.titleBar().closeButton().getWidth(), right.getWidth(), 0.01,
                "right activity bar should be the same width as the main window close button");

            // 按钮盒 32（.f-activity-item .f-button-icon-only）与图标 20（活动栏图标常量）。
            FButton workspace = left.item("workspace");
            assertNotNull(workspace, "workspace button not found");
            assertEquals(32, workspace.getWidth(), 0.01, "activity bar button box should be 32");
            assertEquals(32, workspace.getHeight(), 0.01, "activity bar button box should be 32");
            assertEquals(32, workspace.getBoxSize(), 0.01, "activity bar button size should be 32, set by CSS");
            Node icon = workspace.getGraphic();
            assertNotNull(icon, "workspace button should have an icon");
            assertEquals(20, icon.getLayoutBounds().getWidth(), 0.01, "activity bar icon viewport should be 20");
            assertEquals(20, icon.getLayoutBounds().getHeight(), 0.01, "activity bar icon viewport should be 20");

            // 子窗口：FxDialog 与主窗共用 FTitleBarButton / .f-title-button，关闭按钮同宽 44。
            FxDialog dialog = FxDialog.of("Dialog", "subtitle");
            Parent dialogRoot = dialog.window().scene().getRoot();
            dialogRoot.applyCss();
            ((Region) dialogRoot).resize(560, 400);
            dialogRoot.layout();
            assertEquals(width, dialog.window().titleBar().closeButton().getWidth(), 0.01,
                "child window close button should be 44");
        });
    }
}
