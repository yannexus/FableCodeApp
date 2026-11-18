package com.fablecode.ui.conversation;

import com.fableui.ui.components.FStatusRow;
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

            assertTrue(group.isShimmering(), "running group should shimmer");
            assertFalse(group.isPulsing(), "running group should not pulse");
            FStatusRow row = (FStatusRow) group.rowAt(0);
            assertTrue(row.isShimmering(), "running sub-item should shimmer");
            assertFalse(row.isPulsing(), "running sub-item should not pulse");
        });
    }

    /** 排队 / 等待审批：总行与分项都呼吸，不扫光。 */
    @Test
    void queuedAndWaitingPulse() throws Exception {
        fx(() -> {
            ToolGroupView group = mounted();
            group.update(List.of(tool(ToolState.QUEUED)));
            assertFalse(group.isShimmering(), "queued group should not shimmer");
            assertTrue(group.isPulsing(), "queued group should pulse");
            FStatusRow queued = (FStatusRow) group.rowAt(0);
            assertTrue(queued.isPulsing(), "queued sub-item should pulse");
            assertFalse(queued.isShimmering(), "queued sub-item should not shimmer");

            group.update(List.of(tool(ToolState.WAITING_APPROVAL)));
            assertTrue(group.isPulsing(), "waiting-for-approval group should pulse");
            FStatusRow waiting = (FStatusRow) group.rowAt(0);
            assertTrue(waiting.isPulsing(), "waiting-for-approval sub-item should pulse");
        });
    }

    /** 思考态：只呼吸，不扫光；文案不再带 Thinking 前缀与省略号。 */
    @Test
    void thinkingPulsesWithoutLabelOrEllipsis() throws Exception {
        fx(() -> {
            ToolGroupView group = mounted();
            group.update(List.of(tool(ToolState.COMPLETED)));
            group.setThinking("Checking the failing assertion first.");

            assertTrue(group.isPulsing(), "thinking group should pulse");
            assertFalse(group.isShimmering(), "thinking group should not shimmer");

            var summary = (javafx.scene.control.Button) group.lookup(".fx-tool-summary");
            assertFalse(summary.getText().contains("Thinking"), "Thinking should not be shown");
            assertFalse(summary.getText().contains("\u2026"), "ellipsis should not appear before or after");
            assertTrue(summary.getText().startsWith("Checking the failing assertion"));
        });
    }

    /** 完成 / 失败：两种效果都停。 */
    @Test
    void completedAndFailedAreStatic() throws Exception {
        fx(() -> {
            ToolGroupView group = mounted();
            group.update(List.of(tool(ToolState.COMPLETED)));
            assertFalse(group.isShimmering(), "completed group should not shimmer");
            assertFalse(group.isPulsing(), "completed group should not pulse");
            FStatusRow row = (FStatusRow) group.rowAt(0);
            assertFalse(row.isShimmering());
            assertFalse(row.isPulsing());

            group.update(List.of(tool(ToolState.FAILED)));
            assertFalse(group.isShimmering(), "failed group should not shimmer");
            assertFalse(group.isPulsing(), "failed group should not pulse");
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
            assertFalse(group.isShimmering(), "shimmer should stop after leaving the scene");
        });
    }
}
