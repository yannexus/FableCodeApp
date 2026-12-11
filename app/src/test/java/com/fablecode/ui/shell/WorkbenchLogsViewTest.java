package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.runtime.AppPaths;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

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
