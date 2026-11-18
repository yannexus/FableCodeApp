package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolGroupView;
import com.fablecode.ui.conversation.ToolKind;
import com.fablecode.ui.conversation.ToolState;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 同一工具组内同一路径的连续编辑合并到一行。
 */
class SessionToolMergeTest {

    /** 项目根目录。 */
    private static final Path ROOT = Path.of("D:\\work\\fablecode");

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

    /**
     * 控制器把同一文件的连续编辑折叠成一行；更新既有 id 不会误并到别的行。
     */
    @Test
    void controllerCollapsesRepeatedEditsOfOneFile() throws Exception {
        fx(() -> {
            SessionPane pane = new SessionPane("");
            SessionController controller = new SessionController(pane, ROOT);
            try {
                StackPane root = new StackPane(pane);
                new Scene(root, 900, 700);
                controller.onToolUpdated(edit("e1", "in_progress", "src/Main.java"));
                controller.onToolUpdated(edit("e2", "completed", "src/Main.java"));
                controller.onToolUpdated(edit("e3", "in_progress", "src/Main.java"));
                root.applyCss();
                root.layout();

                ToolGroupView group = (ToolGroupView) pane.conversation().lookup(".fx-tool-group");
                assertNotNull(group);
                group.setExpanded(true);
                assertEquals(1, group.lookupAll(".f-status-row").size());
            } finally {
                controller.close();
            }
        });
    }

    /**
     * 同一路径的编辑返回既有行序号。
     */
    @Test
    void mergesSameFileEdits() {
        List<ToolActivity> existing = List.of(
                tool(ToolKind.EDIT, ToolState.COMPLETED, "src/Main.java"),
                tool(ToolKind.EDIT, ToolState.COMPLETED, "src/Other.java"));

        assertEquals(0, SessionController.mergeTargetIndex(existing,
                tool(ToolKind.EDIT, ToolState.RUNNING, "src/Main.java")));
    }

    /**
     * 不同路径、不同工具类型不合并。
     */
    @Test
    void keepsDifferentTargetsAndKindsSeparate() {
        List<ToolActivity> existing = List.of(
                tool(ToolKind.EDIT, ToolState.COMPLETED, "src/Main.java"));

        assertEquals(-1, SessionController.mergeTargetIndex(existing,
                tool(ToolKind.EDIT, ToolState.RUNNING, "src/Other.java")));
        assertEquals(-1, SessionController.mergeTargetIndex(existing,
                tool(ToolKind.READ, ToolState.RUNNING, "src/Main.java")));
        assertEquals(-1, SessionController.mergeTargetIndex(existing,
                tool(ToolKind.FETCH, ToolState.RUNNING, "src/Main.java")));
    }

    /**
     * 失败 / 取消行保持独立，后续编辑另起一行，失败始终可见。
     */
    @Test
    void failedOrCancelledRowsDoNotAbsorbLaterEdits() {
        List<ToolActivity> failed = List.of(
                tool(ToolKind.EDIT, ToolState.FAILED, "src/Main.java"));
        assertEquals(-1, SessionController.mergeTargetIndex(failed,
                tool(ToolKind.EDIT, ToolState.RUNNING, "src/Main.java")));

        List<ToolActivity> cancelled = List.of(
                tool(ToolKind.EDIT, ToolState.CANCELLED, "src/Main.java"));
        assertEquals(-1, SessionController.mergeTargetIndex(cancelled,
                tool(ToolKind.EDIT, ToolState.RUNNING, "src/Main.java")));
    }

    /**
     * 没有目标路径的编辑不合并，避免把不同文件误并成一行。
     */
    @Test
    void blankTargetNeverMerges() {
        List<ToolActivity> existing = List.of(
                tool(ToolKind.EDIT, ToolState.COMPLETED, ""));

        assertEquals(-1, SessionController.mergeTargetIndex(existing,
                tool(ToolKind.EDIT, ToolState.RUNNING, "")));
    }

    /**
     * 构造一条工具活动。
     *
     * @param kind   分类
     * @param state  状态
     * @param target 目标
     * @return 工具活动
     */
    private static ToolActivity tool(ToolKind kind, ToolState state, String target) {
        return new ToolActivity("", "", target, kind, state, null, "", List.of());
    }

    /**
     * 构造一次编辑快照。
     *
     * @param id     调用 id
     * @param status 协议状态
     * @param path   目标路径
     * @return 快照
     */
    private static AcpSessionService.ToolCallState edit(String id, String status, String path) {
        return new AcpSessionService.ToolCallState(id, "Edit " + path, "", "edit", "edit", status,
                path, "", "", List.of());
    }
}
