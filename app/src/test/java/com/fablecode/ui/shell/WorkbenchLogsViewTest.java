package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.runtime.AppPaths;
import com.fablecode.ui.shell.WorkbenchModel.LogEntry;
import com.fableui.ui.components.FTextSelection;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Logs 抽屉工具条：打开日志目录必须是真实动作，且不再保留禁用的导出占位。 */
class WorkbenchLogsViewTest {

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

    /** 日志正文可拖选：跨行选中的是完整日志行，不含工具条与计数。 */
    @Test
    void dragSelectsLogLines() throws Exception {
        fx(() -> {
            WorkbenchLogsView view = new WorkbenchLogsView(() -> false);
            Node pane = view.build(List.of(
                new LogEntry("10:00:00", "INFO", "[app]", "first message"),
                new LogEntry("10:00:01", "WARN", "[acp]", "second message")));
            StackPane root = new StackPane(pane);
            new Scene(root, 900, 500);
            root.applyCss();
            root.layout();

            List<Label> messages = pane.lookupAll(".fx-log-msg").stream()
                .filter(node -> node instanceof Label)
                .map(node -> (Label) node)
                .sorted(Comparator.comparingDouble(node -> node.localToScene(0, 0).getY()))
                .toList();
            assertEquals(2, messages.size(), "两行日志都应渲染");

            List<Label> times = pane.lookupAll(".fx-log-time").stream()
                .filter(node -> node instanceof Label)
                .map(node -> (Label) node)
                .sorted(Comparator.comparingDouble(node -> node.localToScene(0, 0).getY()))
                .toList();
            assertEquals(2, times.size(), "两行日志都应有时间列");

            dragSelect(times.getFirst(), messages.getLast());

            FTextSelection selection = view.textSelection();
            assertNotNull(selection, "Logs 抽屉应装选区控制器");
            assertTrue(selection.hasSelection(), selection.debugState());
            String selected = selection.selectedText();
            assertTrue(selected.contains("first message"), selected);
            assertTrue(selected.contains("second message"), selected);
            assertFalse(selected.contains("Open directory"), "工具条不能进入选区");
            assertTrue(selected.lines().anyMatch(line -> line.startsWith("10:00:00")),
                "整行日志应从时间开始：" + selected);
        });
    }

    /** 从第一段文本开头拖到最后一段文本末尾。 */
    private static void dragSelect(Label start, Label end) {
        Point2D from = start.localToScene(1, start.getLayoutBounds().getHeight() / 2);
        Point2D to = end.localToScene(
            end.getLayoutBounds().getWidth() - 1, end.getLayoutBounds().getHeight() / 2);
        start.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, from.getX(), from.getY()));
        end.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, to.getX(), to.getY()));
        end.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, to.getX(), to.getY()));
    }

    /** 主键鼠标事件。 */
    private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, true, false, true, null);
    }

    /** 打开日志目录按钮发出真实路径，而且工具条里没有禁用的导出按钮。 */
    @Test
    void openDirectoryRevealsLogsAndDropsDisabledExport() throws Exception {
        fx(() -> {
            WorkbenchLogsView view = new WorkbenchLogsView(() -> false);
            AtomicReference<String> opened = new AtomicReference<>();
            view.setDirectoryOpener(opened::set);
            Node pane = view.build(List.of());
            StackPane root = new StackPane(pane);
            new Scene(root, 900, 500);
            root.applyCss();
            root.layout();

            Button open = (Button) pane.lookup(".fx-log-open-button");
            assertNotNull(open, "Logs 工具条应有打开日志目录按钮");
            assertNotNull(open.getOnAction(), "按钮必须绑定动作，不能只留图标");
            open.getOnAction().handle(new ActionEvent());
            assertEquals(AppPaths.logsDirectory().toString(), opened.get(),
                "应打开当前日志目录");

            for (Node node : pane.lookupAll(".fx-log-tools .f-button")) {
                if (node instanceof Button button && button.getTooltip() != null) {
                    assertNotEquals(I18n.get(I18nKeys.UI_LOG_EXPORT), button.getTooltip().getText(),
                        "禁用的导出占位按钮应删除");
                }
            }
        });
    }
}
