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