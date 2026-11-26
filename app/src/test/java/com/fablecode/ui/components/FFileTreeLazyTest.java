package com.fablecode.ui.components;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 浅扫描 + 按需加载：顶层先出，展开目录后异步补子项。
 */
class FFileTreeLazyTest {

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

    /** 展开未加载目录时只显示已知子项，扫描结果回来后再补齐。 */
    @Test
    void expandsDirectoryFromLoader() throws Exception {
        FFileTree tree = new FFileTree();
        fx(() -> {
            tree.setDirectoryLoader(path -> path.equals("src")
                ? List.of(new FFileTree.DirEntry("main", true),
                    new FFileTree.DirEntry("A.java", false))
                : List.of(), Runnable::run);
            tree.setWorkspace(List.of("README.md"), null, List.of("src"),
                null, null, true);
            assertEquals(2, tree.visibleRowCount(), "浅扫描只应渲染顶层两项");

            tree.expanded("src", true);
        });
        fx(() -> {
            assertEquals(4, tree.visibleRowCount(), "展开后应补上 src 的两个子项");
            assertEquals("src", tree.loadedDirectoryPaths().get(0),
                "src 的子项已经加载，用于周期重扫");
            assertTrue(tree.captureViewState().expanded().containsKey("src"),
                "展开态应进入持久化状态");
        });
    }

    /** 周期刷新用新扫描结果替换子项，节点按名称复用。 */
    @Test
    void replacesChildrenInPlace() throws Exception {
        FFileTree tree = new FFileTree();
        fx(() -> {
            tree.setDirectoryLoader(path -> List.of(new FFileTree.DirEntry("old.java", false)),
                Runnable::run);
            tree.setWorkspace(List.of(), null, List.of("src"), null, null, true);
            tree.expanded("src", true);
        });
        fx(() -> {
            assertEquals(2, tree.visibleRowCount(), "src + old.java");
            tree.setChildren("src", List.of(new FFileTree.DirEntry("new.java", false)));
            assertEquals(2, tree.visibleRowCount(), "替换后 src + new.java");
            assertEquals("", tree.selectedPath(), "替换不应改动选择");
        });
    }
}
