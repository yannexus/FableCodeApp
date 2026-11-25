package com.fablecode.ui.shell;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文件树折叠 / 展开全部：默认只展开顶层，按钮第一次应展开全部，再点收起全部。
 */
class WorkspacePanelViewTest {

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

    /** 默认只展开顶层目录；toggle 在「展开全部 / 收起全部」之间切换。 */
    @Test
    void toggleExpandAllSwitchesBetweenExpandedAndCollapsed() throws Exception {
        fx(() -> {
            WorkspacePanelView view = new WorkspacePanelView();
            view.setWorkspace(List.of(
                new String[] {"src/main/A.java", ""},
                new String[] {"src/main/B.java", ""},
                new String[] {"docs/README.md", ""}), List.of("empty"));

            assertFalse(view.allExpanded(),
                "top-level expansion should leave nested directories collapsed");

            assertTrue(view.toggleExpandAll(), "first toggle should expand every directory");
            assertTrue(view.allExpanded(), "all directories should be expanded after the first toggle");

            assertFalse(view.toggleExpandAll(), "second toggle should collapse every directory");
            assertFalse(view.allExpanded(), "no directory should stay expanded after collapsing all");
        });
    }
}
