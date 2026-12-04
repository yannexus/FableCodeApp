package com.fablecode.ui.shell;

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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * diff 页签：行渲染、提示条、虚拟化窗口。
 */
class DiffPaneTest {

    /** 大 diff 的行数：远大于视口，用来验证只渲染窗口。 */
    private static final int LARGE_DIFF_LINES = 5_000;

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

    /** 普通 diff：隐藏提示、显示行，行数等于解析结果（去掉文件头）。 */
    @Test
    void rendersDiffLinesWithoutNotice() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff(sampleDiff(), false, false, "");
            assertEquals("", pane.noticeText());
            assertTrue(pane.showingLines());
            assertEquals(6, pane.totalLineCount(), "hunk + 2 上下文 + 1 删除 + 2 新增");
        });
    }

    /** 二进制文件只给提示，不渲染行。 */
    @Test
    void binaryShowsNoticeWithoutLines() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff("Binary files a/x.bin and b/x.bin differ", true, false, "");
            assertTrue(pane.noticeText().startsWith("Binary file"), pane.noticeText());
            assertFalse(pane.showingLines());
        });
    }

    /** 工作区没有改动时给空态提示。 */
    @Test
    void emptyDiffShowsNotice() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff("", false, false, "");
            assertEquals("No changes in the working tree", pane.noticeText());
            assertFalse(pane.showingLines());
        });
    }

    /** 超限截断：提示与内容同时存在。 */
    @Test
    void truncatedDiffKeepsLinesAndNotice() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff(sampleDiff(), false, true, "");
            assertTrue(pane.noticeText().startsWith("Diff is too large"), pane.noticeText());
            assertTrue(pane.showingLines());
            assertTrue(pane.totalLineCount() > 0);
        });
    }

    /** 读取失败：提示里带上 git 的错误信息。 */
    @Test
    void failureShowsErrorText() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff("", false, false, "not a git repository");
            assertTrue(pane.noticeText().contains("not a git repository"), pane.noticeText());
            assertFalse(pane.showingLines());
        });
    }

    /** 大 diff 只渲染视口窗口；滚到底能看到最后一行。 */
    @Test
    void largeDiffRendersOnlyVisibleWindow() throws Exception {
        fx(() -> {
            DiffPane pane = mount();
            pane.setDiff(largeDiff(), false, false, "");
            pane.diffScroll().layout();
            pane.getParent().layout();
            assertEquals(LARGE_DIFF_LINES + 1, pane.totalLineCount(), "hunk + 5000 行");
            assertEquals(1, pane.firstRenderedLine());
            assertTrue(pane.renderedLineCount() < 60,
                "视口约 30 行 + overscan，实际 " + pane.renderedLineCount());

            pane.diffScroll().setVvalue(1);
            pane.diffScroll().layout();
            pane.getParent().layout();
            assertEquals(LARGE_DIFF_LINES + 1, pane.lastRenderedLine());
            assertTrue(pane.renderedLineCount() < 60,
                "滚动后仍只保留窗口行，实际 " + pane.renderedLineCount());
        });
    }

    /** 把面板挂到 900x600 的场景里并加载主题样式。 */
    private static DiffPane mount() {
        DiffPane pane = new DiffPane();
        StackPane root = new StackPane(pane);
        Scene scene = new Scene(root, 900, 600);
        for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
            "theme/theme-dark.css", "components/components.css", "pages/file.css")) {
            scene.getStylesheets().add(com.fablecode.ui.TestStylesheets.url(path));
        }
        root.applyCss();
        root.layout();
        return pane;
    }

    /** 固定样例：一个 hunk、两行上下文、一行删除、一行新增。 */
    private static String sampleDiff() {
        return "diff --git a/a.txt b/a.txt\n"
            + "index 111..222 100644\n"
            + "--- a/a.txt\n"
            + "+++ b/a.txt\n"
            + "@@ -1,3 +1,4 @@\n"
            + " keep\n"
            + " second\n"
            + "-old\n"
            + "+new\n"
            + "+extra\n";
    }

    /** 大 diff：一个超长 hunk，行号连续。 */
    private static String largeDiff() {
        StringBuilder text = new StringBuilder();
        text.append("diff --git a/big.txt b/big.txt\n");
        text.append("--- a/big.txt\n");
        text.append("+++ b/big.txt\n");
        text.append("@@ -1,").append(LARGE_DIFF_LINES).append(" +1,")
            .append(LARGE_DIFF_LINES).append(" @@\n");
        List<String> lines = new ArrayList<>();
        for (int index = 0; index < LARGE_DIFF_LINES; index++) {
            lines.add("+" + index);
        }
        text.append(String.join("\n", lines)).append('\n');
        return text.toString();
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