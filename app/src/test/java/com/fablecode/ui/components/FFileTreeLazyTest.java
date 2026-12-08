package com.fablecode.ui.components;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

    /** 在 JavaFX 线程轮询条件：按需加载是多层 runLater，不能假设一层脉冲就全部回填。 */
    private static void fxAwait(java.util.function.BooleanSupplier condition, String message)
        throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            FutureTask<Boolean> task = new FutureTask<>(condition::getAsBoolean);
            Platform.runLater(task);
            if (task.get(15, TimeUnit.SECONDS)) {
                return;
            }
            Thread.sleep(10);
        }
        throw new AssertionError(message);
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
        fxAwait(() -> tree.visibleRowCount() == 4, "展开后应补上 src 的两个子项");
        fx(() -> {
            assertEquals("src", tree.loadedDirectoryPaths().get(0),
                "src 的子项已经加载，用于周期重扫");
            assertTrue(tree.captureViewState().expanded().containsKey("src"),
                "展开态应进入持久化状态");
        });
    }

    /** 恢复的展开路径比浅扫描更深时，应按层触发扫描并最终展开，而不是把目录当成空目录。 */
    @Test
    void restoresDeepExpandedPathsThroughLoader() throws Exception {
        FFileTree tree = new FFileTree();
        fx(() -> {
            tree.setDirectoryLoader(path -> switch (path) {
                case "target" -> List.of(new FFileTree.DirEntry("classes", true),
                    new FFileTree.DirEntry("a.txt", false));
                case "target/classes" -> List.of(new FFileTree.DirEntry("App.class", false));
                default -> List.of();
            }, Runnable::run);
            tree.setWorkspace(List.of(), null, List.of("target"),
                List.of("target", "target/classes"), null, true);
        });
        fxAwait(() -> tree.visibleRowCount() == 4,
            "target + classes + a.txt + App.class");
        fx(() -> {
            assertTrue(tree.captureViewState().expanded().containsKey("target/classes"),
                "深层展开态应在目录加载后恢复");
            assertTrue(tree.loadedDirectoryPaths().contains("target/classes"),
                "深层目录应真正走加载器");
        });
    }

    /** 周期刷新重建整棵树后，之前展开的深层目录仍应按层恢复，不能只剩顶层。 */
    @Test
    void rebuildKeepsDeepExpandedRows() throws Exception {
        FFileTree tree = new FFileTree();
        fx(() -> {
            tree.setDirectoryLoader(path -> switch (path) {
                case "target" -> List.of(new FFileTree.DirEntry("classes", true));
                case "target/classes" -> List.of(new FFileTree.DirEntry("App.class", false));
                default -> List.of();
            }, Runnable::run);
            tree.setWorkspace(List.of(), null, List.of("target"),
                List.of("target", "target/classes"), null, true);
        });
        fxAwait(() -> tree.visibleRowCount() == 3, "首次展开");
        fx(() -> {
            // 刷新时调用方会带着当前展开态重新 setWorkspace。
            List<String> expanded = new java.util.ArrayList<>(
                tree.captureViewState().expanded().keySet());
            tree.setWorkspace(List.of(), null, List.of("target"), expanded, null, true);
        });
        fxAwait(() -> tree.visibleRowCount() == 3,
            "重建后 target + classes + App.class 都应恢复");
        fx(() -> assertTrue(
            tree.captureViewState().expanded().containsKey("target/classes")));
    }

    /** 懒加载出来的二级目录仍要保留展开入口，不能因为还没有索引就当成空目录。 */
    @Test
    void secondLevelDirectoryStaysExpandable() throws Exception {
        FFileTree tree = new FFileTree();
        fx(() -> {
            tree.setDirectoryLoader(path -> switch (path) {
                case "target" -> List.of(new FFileTree.DirEntry("classes", true));
                case "target/classes" -> List.of(new FFileTree.DirEntry("App.class", false));
                default -> List.of();
            }, Runnable::run);
            tree.setWorkspace(List.of(), null, List.of("target"), List.of("target"), null, true);
        });
        fxAwait(() -> tree.visibleRowCount() == 2, "target + classes");
        fx(() -> {
            FFileTree.Item target = tree.roots().get(0);
            FFileTree.Item classes = target.children().stream()
                .filter(item -> "classes".equals(item.name()))
                .findFirst()
                .orElseThrow();
            assertTrue(classes.hasChildren(),
                "二级目录还没扫描也要保留展开入口，否则鼠标 / 键盘都进不去");
            tree.expanded("target/classes", true);
        });
        fxAwait(() -> tree.visibleRowCount() == 3, "二级目录展开后应补上 App.class");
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
        fxAwait(() -> tree.visibleRowCount() == 2, "src + old.java");
        fx(() -> {
            tree.setChildren("src", List.of(new FFileTree.DirEntry("new.java", false)));
            assertEquals(2, tree.visibleRowCount(), "替换后 src + new.java");
            assertEquals("", tree.selectedPath(), "替换不应改动选择");
        });
    }

    /** 周期刷新内容没变时不能重建行，也不应触发可见行刷新。 */
    @Test
    void unchangedChildrenSkipRefresh() throws Exception {
        int[] refreshes = {0};
        FFileTree tree = new FFileTree() {
            @Override
            public void refresh() {
                refreshes[0]++;
                super.refresh();
            }
        };
        fx(() -> {
            tree.setDirectoryLoader(path -> List.of(new FFileTree.DirEntry("a.java", false)),
                Runnable::run);
            tree.setWorkspace(List.of(), null, List.of("src"), null, null, true);
            tree.expanded("src", true);
        });
        fxAwait(() -> tree.visibleRowCount() == 2, "src + a.java");
        fx(() -> {
            refreshes[0] = 0;
            tree.setChildren("src", List.of(new FFileTree.DirEntry("a.java", false)));
            assertEquals(0, refreshes[0], "内容一致时不应刷新");
            assertEquals(2, tree.visibleRowCount(), "行仍在，不因刷新消失");
        });
    }

    /** 多个已加载目录一起回填时，只做一次可见行刷新。 */
    @Test
    void multipleDirectoriesRefreshOnce() throws Exception {
        int[] refreshes = {0};
        FFileTree tree = new FFileTree() {
            @Override
            public void refresh() {
                refreshes[0]++;
                super.refresh();
            }
        };
        fx(() -> {
            tree.setDirectoryLoader(path -> switch (path) {
                case "a" -> List.of(new FFileTree.DirEntry("a1.java", false));
                case "b" -> List.of(new FFileTree.DirEntry("b1.java", false));
                default -> List.of();
            }, Runnable::run);
            tree.setWorkspace(List.of(), null, List.of("a", "b"),
                List.of("a", "b"), null, true);
        });
        fxAwait(() -> tree.visibleRowCount() == 4, "a + b + 两个文件");
        fx(() -> {
            refreshes[0] = 0;
            Map<String, List<FFileTree.DirEntry>> listings = new LinkedHashMap<>();
            listings.put("a", List.of(new FFileTree.DirEntry("a2.java", false)));
            listings.put("b", List.of(new FFileTree.DirEntry("b2.java", false)));
            tree.setChildren(listings);
            assertEquals(1, refreshes[0], "多个目录应合并成一次刷新");
            assertEquals(4, tree.visibleRowCount(), "两棵子树都应更新");
        });
    }
}
