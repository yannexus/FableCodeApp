package com.fablecode.ui.shell;

import com.fablecode.git.DiffText;
import com.fablecode.git.SideBySideDiff;
import com.fableui.ui.components.FScrollPane;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 并排 diff 行视图：行数映射与长 diff 虚拟化。
 */
class SideBySideDiffViewTest {

    /** 初始化 JavaFX（离屏）。 */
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

    /** hunk / 配对修改 / 多出的新增行都映射为并排行。 */
    @Test
    void rowsMatchAlignedDiff() throws Exception {
        fx(() -> {
            SideBySideDiffView view = mount();
            String diff = """
                    diff --git a/a.txt b/a.txt
                    --- a/a.txt
                    +++ b/a.txt
                    @@ -1,3 +1,4 @@
                     keep
                     second
                    -old
                    +new
                    +extra
                    """;
            view.setRows(SideBySideDiff.align(DiffText.parse(diff)));
            settle(view);
            assertEquals(5, view.totalRowCount());
            assertEquals(5, view.renderedRowCount());
        });
    }

    /** 超长 diff 只创建视口附近的行节点。 */
    @Test
    void virtualizesLargeDiff() throws Exception {
        fx(() -> {
            SideBySideDiffView view = mount();
            StringBuilder text = new StringBuilder("@@ -1,1 +1,5000 @@\n");
            for (int i = 0; i < 5_000; i++) {
                text.append('+').append("line ").append(i).append('\n');
            }
            view.setRows(SideBySideDiff.align(DiffText.parse(text.toString())));
            settle(view);
            assertEquals(5_001, view.totalRowCount());
            assertTrue(view.renderedRowCount() < 200, "渲染行数应受视口限制：" + view.renderedRowCount());
            assertEquals(1, view.firstRenderedRow());
        });
    }

    /** 差异导航按变更块逐处移动并滚动到目标行附近。 */
    @Test
    void changeNavigationMovesBetweenChangeBlocks() throws Exception {
        fx(() -> {
            FScrollPane scroll = FScrollPane.of(null).bothDirections().fitToWidth(false);
            SideBySideDiffView view = new SideBySideDiffView(scroll);
            scroll.setContent(view);
            StackPane root = new StackPane(scroll);
            Scene scene = new Scene(root, 900, 260);
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/file.css")) {
                scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
            }
            root.applyCss();
            root.layout();

            StringBuilder text = new StringBuilder("@@ -1,1 +1,1 @@\n-old\n+new\n");
            text.append("@@ -2,300 +2,300 @@\n");
            for (int i = 0; i < 300; i++) {
                text.append(" line ").append(i).append('\n');
            }
            text.append("-old2\n+new2\n");
            view.setRows(SideBySideDiff.align(DiffText.parse(text.toString())));
            settle(view);

            assertEquals(2, view.changeCount());
            assertEquals(-1, view.changeCursor());
            assertTrue(view.nextChange());
            assertEquals(0, view.changeCursor());
            assertTrue(view.nextChange());
            assertEquals(1, view.changeCursor());
            assertTrue(scroll.getVvalue() > 0.5, "应滚动到第二处差异：" + scroll.getVvalue());
            assertTrue(view.previousChange());
            assertEquals(0, view.changeCursor());
        });
    }

    private static SideBySideDiffView mount() {
        FScrollPane scroll = FScrollPane.of(null).bothDirections().fitToWidth(false);
        SideBySideDiffView view = new SideBySideDiffView(scroll);
        scroll.setContent(view);
        StackPane root = new StackPane(scroll);
        Scene scene = new Scene(root, 900, 400);
        for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
            "theme/theme-dark.css", "components/components.css", "pages/file.css")) {
            scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
        }
        root.applyCss();
        root.layout();
        return view;
    }

    private static void settle(SideBySideDiffView view) {
        for (int round = 0; round < 3; round++) {
            if (view.getParent() != null) {
                view.getParent().applyCss();
                view.getParent().layout();
            }
            view.requestLayout();
            view.layout();
        }
    }

    private static void fx(Runnable action) throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            action.run();
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }
}