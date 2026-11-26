package com.fablecode.ui.components;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 批量装载整棵工作区树：内层 addFiles / addFolders 不得提前放开刷新。
 *
 * <p>真实仓库有上千个文件、上百个目录；外层 batch 中途只要刷新一次，就会按
 * 「目录默认全展开」渲染上万行，启动时把 FX 线程卡住数秒。</p>
 */
class FFileTreeBatchTest {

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

    /** 嵌套批量：内层 addFiles / addFolders / sort 期间不渲染任何行，结束后只渲染一次。 */
    @Test
    void nestedBatchRendersOnlyOnce() throws Exception {
        fx(() -> {
            FFileTree tree = new FFileTree();
            List<String> paths = new ArrayList<>();
            for (int index = 0; index < 200; index++) {
                paths.add("src/main/java/pkg" + (index % 20) + "/A" + index + ".java");
            }
            List<String> folders = new ArrayList<>();
            for (int index = 0; index < 20; index++) {
                folders.add("src/main/java/pkg" + index + "/empty");
            }

            tree.batch(() -> {
                tree.clear();
                tree.addFiles(paths, null);
                assertEquals(0, tree.visibleRowCount(),
                    "addFiles must not render inside an outer batch");
                tree.addFolders(folders);
                assertEquals(0, tree.visibleRowCount(),
                    "addFolders must not render inside an outer batch");
                tree.sort();
                assertEquals(0, tree.visibleRowCount(),
                    "sort must not render inside an outer batch");
                tree.collapseAll();
                for (FFileTree.Item root : tree.roots()) {
                    if (root.isDirectory()) {
                        root.expanded(true);
                    }
                }
            });

            // 只展开顶层根：可见行 = src 与其直接子级 main（main 收起后不再往下展开）
            assertEquals(2, tree.visibleRowCount(),
                "outer batch should render the final tree exactly once");
        });
    }
}
