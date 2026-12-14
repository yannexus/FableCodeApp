package com.fablecode.ui.shell;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fableui.ui.components.FActivityBar;
import com.fableui.ui.components.FSidePanel;
import com.fableui.ui.titlebar.FTitleBar;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.geometry.Bounds;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Region;
import javafx.stage.Stage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 最小窗口宽度下打开右栏，标题栏不能被撑出场景。
 *
 * <p>回归的历史缺陷：右栏展开时工作台最小布局宽度（≈1026）大于最小窗口的内容区（944），
 * {@code BorderPane} 按最小宽度布局，标题栏跟着变宽，三枚系统按钮落在窗口右边界之外，
 * 一直不可见（2026-12-08）。</p>
 */
class WorkbenchNarrowWindowTest {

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

    /**
     * 右栏展开时中央区必须真正收窄：输入器（含操作栏）不能撑出中央区压到右栏下面。
     *
     * <p>历史缺陷（HB-101）：操作栏给芯片设了 {@code USE_PREF_SIZE}，会话页最小宽约 480，
     * 而面板预算按硬编码 320 算，窗口窄于约 1210 时中央区被分到 328～468，输入器却按 480
     * 布局并向右溢出，被右栏盖住，看起来像「中间区域没有压缩」。</p>
     */
    @Test
    void rightPanelCompressesCenterWithoutOverflow() throws Exception {
        for (double width : new double[] {1280, 1100, 946}) {
            FutureTask<Void> task = new FutureTask<>(() -> {
                Workbench workbench = new Workbench("no-project");
                BorderPane root = new BorderPane();
                root.setCenter(workbench);
                Scene scene = new Scene(root, width, 760);
                root.applyCss();
                root.layout();
                workbench.newSession();
                root.applyCss();
                root.layout();
                FActivityBar right = (FActivityBar) workbench.lookup(".f-activity-bar-right");
                right.item("git").fire();
                root.applyCss();
                root.layout();
                root.applyCss();
                root.layout();

                Region center = (Region) workbench.lookup(".fx-center");
                Region host = (Region) workbench.lookup(".fx-panes");
                System.out.println("[center] w=" + width
                    + " center=" + Math.round(center.getWidth())
                    + " host=" + Math.round(host.getWidth())
                    + " hostMin=" + Math.round(host.minWidth(-1)));
                assertTrue(host.getWidth() <= center.getWidth() + 0.5,
                    "输入器不能溢出中央区（w=" + width + ", host=" + Math.round(host.getWidth())
                        + ", center=" + Math.round(center.getWidth()) + "）");
                assertTrue(center.getWidth() >= 396,
                    "中央区不应被面板压到 400 以下（w=" + width + ", center="
                        + Math.round(center.getWidth()) + "）");
                return null;
            });
            Platform.runLater(task);
            task.get(20, TimeUnit.SECONDS);
        }
    }

    /**
     * 真实文案的输入器也必须完整落在中央区内：芯片、附件、发送都不能溢出输入器或被右栏盖住。
     *
     * <p>历史的「中央区无法压缩」有三条根因：①会话页把自己的子树最小宽（含四枚固定文案芯片，
     * 约 650）报到外层，中央区只能按这个最小宽溢出；②紧凑模式的阈值（540/560）又低于常规最小宽，
     * 宽度落在 560～650 之间时既不紧凑、也放不下常规；③模型名是无界文本，长 id
     * （{@code person-deepseek-v4-1-flash-261017} 约 227px）会把 Send 顶出输入器。前两条按几何修，
     * 第三条让模型芯片单独可缩、用中间省略保留版本号，动作按钮永远固定宽。</p>
     */
    @Test
    void realChipsStayInsideCenter() throws Exception {
        for (double width : new double[] {944, 1000, 1100, 1200, 1280}) {
            FutureTask<Void> task = new FutureTask<>(() -> {
                Workbench workbench = new Workbench("standard");
                BorderPane root = new BorderPane();
                root.setCenter(workbench);
                Scene scene = new Scene(root, width, 760);
                for (String path : java.util.List.of("theme/tokens.css", "theme/typography.css",
                    "theme/base.css", "theme/theme-dark.css", "components/components.css",
                    "pages/panels.css", "pages/shell.css")) {
                    scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
                }
                root.applyCss();
                root.layout();
                workbench.newSession();
                root.applyCss();
                root.layout();
                SessionPane pane = (SessionPane) workbench.lookup(".fx-session-pane");
                pane.setAgentName("doubao");
                pane.setModelOptions(
                    java.util.List.of("person-deepseek-v4-1-flash-261017"),
                    "person-deepseek-v4-1-flash-261017");
                pane.setThoughtLevels(java.util.List.of(
                    new com.fablecode.session.SessionThoughtLevel("high", "High", "")), "high");
                pane.setSessionModes(java.util.List.of(
                    new com.fablecode.session.SessionMode("allow", "Allow all", "")), "allow");
                pane.setContextUsage(48_200, 200_000);
                FActivityBar rightBar = (FActivityBar) workbench.lookup(".f-activity-bar-right");
                rightBar.item("git").fire();
                for (int i = 0; i < 4; i++) {
                    root.applyCss();
                    root.layout();
                }

                Region center = (Region) workbench.lookup(".fx-center");
                Region composer = (Region) workbench.lookup(".fx-composer-wrap");
                Region bar = (Region) workbench.lookup(".fx-composer-bar");
                Bounds centerBounds = center.localToScene(center.getLayoutBounds());
                Bounds composerBounds = composer.localToScene(composer.getLayoutBounds());
                double barRight = 0;
                for (Node child : ((javafx.scene.layout.Pane) bar).getChildren()) {
                    if (child.isManaged()) {
                        barRight = Math.max(barRight,
                            child.localToScene(child.getLayoutBounds()).getMaxX());
                    }
                }
                double barBoundsRight = bar.localToScene(bar.getLayoutBounds()).getMaxX();
                Node send = workbench.lookup(".fx-composer-send");
                System.out.println("[center-fit] w=" + width
                    + " center=" + Math.round(center.getWidth())
                    + " composerOverflow=" + Math.round(composerBounds.getMaxX()
                        - centerBounds.getMaxX())
                    + " barOverflow=" + Math.round(barRight - barBoundsRight)
                    + " sendGap=" + Math.round(composerBounds.getMaxX()
                        - send.localToScene(send.getLayoutBounds()).getMaxX()));
                assertTrue(composerBounds.getMaxX() <= centerBounds.getMaxX() + 0.5,
                    "输入器不能溢出中央区（w=" + width + "）");
                assertTrue(barRight <= barBoundsRight + 0.5,
                    "操作栏控件不能溢出输入器（w=" + width + "）");
                assertTrue(send.localToScene(send.getLayoutBounds()).getMaxX()
                        <= composerBounds.getMaxX() - 8,
                    "Send 必须完整落在输入器内（w=" + width + "）");
                assertTrue(center.getWidth() >= 540,
                    "中央区不应低于输入器真实最小宽（w=" + width + ", center="
                        + Math.round(center.getWidth()) + "）");
                return null;
            });
            Platform.runLater(task);
            task.get(20, TimeUnit.SECONDS);
        }
    }

    /**
     * 被窗口挤掉的右栏在宽度回来后自动回来；用户手动收起的不回弹（HB-103）。
     *
     * <p>历史缺陷：{@code clampPanelWidths} 只收不放，窗口从窄变宽后右栏永久消失；
     * 离屏预览首帧场景宽 960 就命中过一次，三个 Git 场景全部出不了图。</p>
     */
    @Test
    void rightPanelComesBackWhenWindowWidensAgain() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            Workbench workbench = new Workbench("no-project");
            BorderPane root = new BorderPane();
            root.setCenter(workbench);
            Scene scene = new Scene(root, 944, 624);
            root.applyCss();
            root.layout();
            FSidePanel right = (FSidePanel) workbench.lookup(".f-side-panel-right");
            // 模拟「上次退出时右栏是开着的」：窄窗口下先让它挤掉
            right.setCollapsed(false);
            root.applyCss();
            root.layout();
            assertTrue(right.isCollapsed(), "944 下右栏应先让位");

            scene = resize(scene, root, 1440, 900);
            assertFalse(right.isCollapsed(), "宽度回来后，被挤掉的右栏应自动恢复");

            // 用户手动收起：变窄再变宽也不应替他打开
            FActivityBar rightBar = (FActivityBar) workbench.lookup(".f-activity-bar-right");
            rightBar.item("git").fire();
            root.applyCss();
            root.layout();
            assertTrue(right.isCollapsed(), "活动栏点击应能收起右栏");
            scene = resize(scene, root, 944, 624);
            scene = resize(scene, root, 1440, 900);
            assertTrue(right.isCollapsed(), "用户收起的右栏不应被自动打开");
            return null;
        });
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }

    /** 换一个指定宽度的场景（同一 root 不能同时挂在两个 Scene 上）。 */
    private static Scene resize(Scene old, BorderPane root, double width, double height) {
        old.setRoot(new javafx.scene.layout.StackPane());
        Scene scene = new Scene(root, width, height);
        root.applyCss();
        root.layout();
        root.applyCss();
        root.layout();
        return scene;
    }

    @Test
    void rightPanelYieldsAtMinimumWindowWidth() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            Workbench workbench = new Workbench("no-project");
            FTitleBar bar = new FTitleBar(new Stage());
            bar.setLeadingContent(workbench.titleBarContent());
            BorderPane root = new BorderPane();
            root.setTop(bar);
            root.setCenter(workbench);
            // 主窗口最小 960 → EXTENDED 边框后内容区 944
            Scene scene = new Scene(root, 944, 624);
            root.applyCss();
            root.layout();

            FActivityBar right = (FActivityBar) workbench.lookup(".f-activity-bar-right");
            right.item("git").fire();
            root.applyCss();
            root.layout();
            // 让宽度监听器有机会跑一轮
            root.resize(944, 624);
            root.applyCss();
            root.layout();

            FSidePanel rightPanel = (FSidePanel) workbench.lookup(".f-side-panel-right");
            Bounds close = bar.closeButton().localToScene(bar.closeButton().getBoundsInLocal());
            System.out.println("[narrow] sceneW=" + Math.round(scene.getWidth())
                + " barW=" + Math.round(bar.getWidth())
                + " closeMaxX=" + Math.round(close.getMaxX())
                + " rightCollapsed=" + rightPanel.isCollapsed()
                + " rightWidth=" + Math.round(rightPanel.panelWidth()));
            assertTrue(bar.getWidth() <= scene.getWidth() + 0.5,
                "标题栏不应被撑出场景宽度（barW=" + Math.round(bar.getWidth())
                    + ", sceneW=" + Math.round(scene.getWidth()) + "）");
            assertFalse(close.getMaxX() > scene.getWidth() + 0.5,
                "系统按钮不应落在窗口外（closeMaxX=" + Math.round(close.getMaxX()) + "）");
            return null;
        });
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }
}