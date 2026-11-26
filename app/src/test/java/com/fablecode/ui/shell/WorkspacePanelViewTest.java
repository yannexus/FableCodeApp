package com.fablecode.ui.shell;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文件树折叠语义：默认全折叠，展开状态只由调用方传入或沿用当前视图，
 * 不再有「一键展开全部」的入口。
 */
class WorkspacePanelViewTest {

    /**
     * 初始化工具包，不显示窗口。
     */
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
     * 在 JavaFX 线程执行断言。
     */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(15, TimeUnit.SECONDS);
    }

    /**
     * 加载占位：打开时隐藏树、只显示扫光文字；关闭后树回来。
     */
    @Test
    void loadingPlaceholderReplacesTree() throws Exception {
        fx(() -> {
            WorkspacePanelView view = new WorkspacePanelView();
            assertFalse(view.isLoading(), "默认不显示加载占位");

            view.setLoading(true);
            assertTrue(view.isLoading(), "setLoading(true) 应显示占位");
            assertFalse(view.tree().isVisible(), "加载中应隐藏文件树");
            assertFalse(view.tree().isManaged(), "加载中文件树不占布局");

            view.setLoading(false);
            assertFalse(view.isLoading(), "setLoading(false) 应收起占位");
            assertTrue(view.tree().isVisible(), "加载结束后树应恢复可见");
        });
    }

    /**
     * 首次装载不给展开状态时全折叠：只渲染顶层目录。
     */
    @Test
    void firstLoadKeepsEveryDirectoryCollapsed() throws Exception {
        fx(() -> {
            WorkspacePanelView view = new WorkspacePanelView();
            view.setWorkspace(List.of(
                new String[] {"src/main/A.java", ""},
                new String[] {"src/main/B.java", ""},
                new String[] {"docs/README.md", ""}), List.of("empty"));

            assertTrue(view.tree().allCollapsed(), "首次装载应全部折叠");
            assertEquals(3, view.tree().visibleRowCount(), "只应渲染顶层目录");
        });
    }

    /**
     * 传入展开状态时只展开记住的目录；collapsedAll 一次收起。
     */
    @Test
    void restoresGivenExpandedFoldersAndCollapsesAll() throws Exception {
        fx(() -> {
            WorkspacePanelView view = new WorkspacePanelView();
            view.setWorkspace(List.of(
                new String[] {"src/main/A.java", ""},
                new String[] {"src/main/B.java", ""},
                new String[] {"docs/README.md", ""}), List.of("empty"),
                List.of("src", "src/main"), "src/main/A.java");

            assertFalse(view.tree().allCollapsed(), "传入的目录应处于展开状态");
            assertEquals(6, view.tree().visibleRowCount(), "src 与 src/main 展开后应多出三行");
            assertEquals("src/main/A.java", view.tree().selectedPath(), "选中文件应恢复");

            view.collapseAll();
            assertTrue(view.tree().allCollapsed(), "折叠全部后不应有展开目录");
            assertEquals(3, view.tree().visibleRowCount(), "折叠后只应渲染顶层目录");
        });
    }
}
