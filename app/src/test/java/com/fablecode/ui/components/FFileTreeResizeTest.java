package com.fablecode.ui.components;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fablecode.ui.TestStylesheets;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollBar;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * 文件树宽度调整：横向滚动条只在真正放不下内容时出现，缩放过程不闪。
 */
class FFileTreeResizeTest {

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

    /** 短文件名在连续缩窄时不应冒出横向滚动条；行仍要撑满视口让底色整行覆盖。 */
    @Test
    void shrinkingShortTreeNeverFlashesHorizontalBar() throws Exception {
        fx(() -> {
            StackPane root = new StackPane();
            FFileTree tree = new FFileTree();
            root.getChildren().add(tree);
            Scene scene = new Scene(root, 300, 600);
            for (String css : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css")) {
                scene.getStylesheets().add(TestStylesheets.url(css));
            }
            tree.setWorkspace(List.of("a.txt", "b.txt"), null, List.of(), null, null, false);
            root.applyCss();
            root.layout();
            assertFalse(horizontalBarVisible(tree), "初始宽度下内容放得下，不应有横向滚动条");

            // 逐像素缩窄：每步只排一版，横向条都不该出现（以前每步都会闪出来一帧）。
            for (int width = 299; width >= 240; width--) {
                root.resize(width, 600);
                root.applyCss();
                root.layout();
                assertFalse(horizontalBarVisible(tree), "缩窄到 " + width + " 时横向条闪现了");
            }
            // 行宽度跟随视口（悬停 / 选中底色铺满整行）。
            Node firstRow = tree.lookup(".f-tree-row");
            assertEquals(240, firstRow.getLayoutBounds().getWidth(), 1.0,
                "内容比视口窄时行应撑满视口宽");
        });
    }

    /** 长文件名放不下时出现横向滚动条，拉宽到放得下后收起。 */
    @Test
    void longNameShowsBarOnlyWhenItDoesNotFit() throws Exception {
        fx(() -> {
            StackPane root = new StackPane();
            FFileTree tree = new FFileTree();
            root.getChildren().add(tree);
            Scene scene = new Scene(root, 300, 600);
            for (String css : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css")) {
                scene.getStylesheets().add(TestStylesheets.url(css));
            }
            tree.setWorkspace(List.of("a-very-long-file-name-that-overflows-narrow-panel.txt"),
                null, List.of(), null, null, false);
            root.applyCss();
            root.layout();
            assertTrue(horizontalBarVisible(tree), "长文件名放不下，应有横向滚动条");

            root.resize(600, 600);
            root.applyCss();
            root.layout();
            assertFalse(horizontalBarVisible(tree), "拉宽到放得下后横向滚动条应收起");
        });
    }

    /** 横向滚动条当前是否可见。 */
    private static boolean horizontalBarVisible(FFileTree tree) {
        Node bar = tree.lookup(".scroll-bar:horizontal");
        return bar instanceof ScrollBar scrollBar && scrollBar.isVisible() && scrollBar.isManaged();
    }

    /** 在 JavaFX 线程执行断言。 */
    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }
}