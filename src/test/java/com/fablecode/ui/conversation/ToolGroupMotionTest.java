package com.fablecode.ui.conversation;

import com.fablecode.ui.components.FStatusRow;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 工具组动效：运行中扫光、排队 / 等待 / 思考呼吸，完成与失败静止。
 */
class ToolGroupMotionTest {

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

    /** 造一个已挂到场景并展开的工具组。 */
    private static ToolGroupView mounted() {
        ToolGroupView group = new ToolGroupView();
        StackPane root = new StackPane(group);
        new Scene(root, 900, 400);
        root.applyCss();
        root.layout();
        group.setExpanded(true);
        return group;
    }

    /** 一个工具活动。 */
    private static ToolActivity tool(ToolState state) {
        return new ToolActivity("", "", "mvn test", ToolKind.COMMAND, state, "", "", List.of());
    }

    /** 运行中：总行与分项都扫光，不呼吸。 */
    @Test
    void runningShimmers() throws Exception {
        fx(() -> {
            ToolGroupView group = mounted();
            group.update(List.of(tool(ToolState.RUNNING)));

            assertTrue(group.isShimmering(), "运行中总行应扫光");
            assertFalse(group.isPulsing(), "运行中总行不应呼吸");
            FStatusRow row = (FStatusRow) group.rowAt(0);
            assertTrue(row.isShimmering(), "运行中的分项应扫光");
            assertFalse(row.isPulsing(), "运行中的分项不应呼吸");
        });
    }

    /** 排队 / 等待审批：总行与分项都呼吸，不扫光。 */
    @Test
    void queuedAndWaitingPulse() throws Exception {
        fx(() -> {
            ToolGroupView group = mounted();
            group.update(List.of(tool(ToolState.QUEUED)));
            assertFalse(group.isShimmering(), "排队不应扫光");
            assertTrue(group.isPulsing(), "排队应呼吸");
            FStatusRow queued = (FStatusRow) group.rowAt(0);
            assertTrue(queued.isPulsing(), "排队分项应呼吸");
            assertFalse(queued.isShimmering(), "排队分项不应扫光");

            group.update(List.of(tool(ToolState.WAITING_APPROVAL)));
            assertTrue(group.isPulsing(), "等待审批应呼吸");
            FStatusRow waiting = (FStatusRow) group.rowAt(0);
            assertTrue(waiting.isPulsing(), "等待审批分项应呼吸");
        });
    }

    /** 思考态：只呼吸，不扫光；文案不再带 Thinking 前缀与省略号。 */
    @Test
    void thinkingPulsesWithoutLabelOrEllipsis() throws Exception {
        fx(() -> {
            ToolGroupView group = mounted();
            group.update(List.of(tool(ToolState.COMPLETED)));
            group.setThinking("Checking the failing assertion first.");

            assertTrue(group.isPulsing(), "思考中总行应呼吸");
            assertFalse(group.isShimmering(), "思考中总行不应扫光");

            var summary = (javafx.scene.control.Button) group.lookup(".fx-tool-summary");
            assertFalse(summary.getText().contains("Thinking"), "不应再显示 Thinking 字样");
            assertFalse(summary.getText().contains("\u2026"), "前后都不应出现省略号");
            assertTrue(summary.getText().startsWith("Checking the failing assertion"));
        });
    }

    /** 完成 / 失败：两种效果都停。 */
    @Test
    void completedAndFailedAreStatic() throws Exception {
        fx(() -> {
            ToolGroupView group = mounted();
            group.update(List.of(tool(ToolState.COMPLETED)));
            assertFalse(group.isShimmering(), "完成后不应扫光");
            assertFalse(group.isPulsing(), "完成后不应呼吸");
            FStatusRow row = (FStatusRow) group.rowAt(0);
            assertFalse(row.isShimmering());
            assertFalse(row.isPulsing());

            group.update(List.of(tool(ToolState.FAILED)));
            assertFalse(group.isShimmering(), "失败后不应扫光");
            assertFalse(group.isPulsing(), "失败后不应呼吸");
        });
    }

    /** 摘下场景后动画必须停，避免后台空跑。 */
    @Test
    void detachStopsMotion() throws Exception {
        fx(() -> {
            ToolGroupView group = mounted();
            group.update(List.of(tool(ToolState.RUNNING)));
            assertTrue(group.isShimmering());

            StackPane root = (StackPane) group.getParent();
            root.getChildren().remove(group);
            assertFalse(group.isShimmering(), "离开场景后扫光应停止");
        });
    }
}
