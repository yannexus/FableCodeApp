package com.fablecode.ui.shell;

import com.fablecode.ui.TestStylesheets;
import com.fablecode.ui.icon.LucideIcon;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 工作区面板：加载占位、默认折叠 / 展开恢复，以及行图标共享位图。
 */
class WorkspacePanelTest {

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

    /** 加载占位：打开时隐藏树、只显示扫光文字；关闭后树回来。 */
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

    /** 首次装载不给展开状态时全折叠：只渲染顶层目录。 */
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

    /** 传入展开状态时只展开记住的目录；collapsedAll 一次收起。 */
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

    /** 收起上级后，挂在里面的展开态保留但不参与「全折叠」判断：按钮应回到禁用。 */
    @Test
    void allCollapsedIgnoresHiddenExpansion() throws Exception {
        fx(() -> {
            WorkspacePanelView view = new WorkspacePanelView();
            view.setWorkspace(List.of(
                new String[] {"src/main/A.java", ""},
                new String[] {"src/main/B.java", ""},
                new String[] {"docs/README.md", ""}), List.of("empty"),
                List.of("src", "src/main"), "src/main/A.java");
            assertFalse(view.tree().allCollapsed(), "src / src/main 都展开时应可折叠");

            // 只收上级：src/main 仍在展开集合里，但一行都画不出来。
            view.tree().expanded("src", false);
            assertEquals(3, view.tree().visibleRowCount(), "收掉 src 后只剩顶层目录可见");
            assertTrue(view.tree().allCollapsed(), "画面上已全折叠，不应再算作有展开目录");

            view.tree().expanded("src", true);
            assertFalse(view.tree().allCollapsed(), "重新展开 src 后 src/main 的展开态应复原");
        });
    }

    /** 文件图标按类别统一：脚本 square-terminal、代码 file-braces、图片 file-image、二进制 file-digit、文本 file-text、其余 file。 */
    @Test
    void fileGlyphFollowsFileCategory() {
        assertEquals(LucideIcon.Glyph.SQUARE_TERMINAL, WorkspacePanelView.fileGlyph("run.sh"));
        assertEquals(LucideIcon.Glyph.SQUARE_TERMINAL, WorkspacePanelView.fileGlyph("deploy.ps1"));
        assertEquals(LucideIcon.Glyph.SQUARE_TERMINAL, WorkspacePanelView.fileGlyph("build.BAT"));
        assertEquals(LucideIcon.Glyph.FILE_BRACES, WorkspacePanelView.fileGlyph("src/Main.java"));
        assertEquals(LucideIcon.Glyph.FILE_BRACES, WorkspacePanelView.fileGlyph("web/app.ts"));
        assertEquals(LucideIcon.Glyph.FILE_BRACES, WorkspacePanelView.fileGlyph("native/core.c"));
        assertEquals(LucideIcon.Glyph.FILE_IMAGE, WorkspacePanelView.fileGlyph("logo.png"));
        assertEquals(LucideIcon.Glyph.FILE_IMAGE, WorkspacePanelView.fileGlyph("photo.JPG"));
        assertEquals(LucideIcon.Glyph.FILE_IMAGE, WorkspacePanelView.fileGlyph("icons/app.svg"));
        assertEquals(LucideIcon.Glyph.FILE_DIGIT, WorkspacePanelView.fileGlyph("dist/app.jar"));
        assertEquals(LucideIcon.Glyph.FILE_DIGIT, WorkspacePanelView.fileGlyph("bin/tool.exe"));
        assertEquals(LucideIcon.Glyph.FILE_DIGIT, WorkspacePanelView.fileGlyph("lib/native.dll"));
        assertEquals(LucideIcon.Glyph.FILE_TEXT, WorkspacePanelView.fileGlyph("README.md"));
        assertEquals(LucideIcon.Glyph.FILE_TEXT, WorkspacePanelView.fileGlyph("config.properties"));
        assertEquals(LucideIcon.Glyph.FILE_TEXT, WorkspacePanelView.fileGlyph("data.json"));
        assertEquals(LucideIcon.Glyph.FILE_TEXT, WorkspacePanelView.fileGlyph(".gitignore"));
        assertEquals(LucideIcon.Glyph.FILE, WorkspacePanelView.fileGlyph("Makefile"));
        assertEquals(LucideIcon.Glyph.FILE, WorkspacePanelView.fileGlyph("mystery.xyz"));
        assertEquals(LucideIcon.Glyph.FILE, WorkspacePanelView.fileGlyph(null));
    }

    /** 同一类别的文件行共享一张位图，不同类别分开；六类图标各占一张位图。 */
    @Test
    void fileRowsShareIconImagesByCategory() throws Exception {
        fx(() -> {
            WorkspacePanelView view = new WorkspacePanelView();
            StackPane root = new StackPane(view);
            Scene scene = new Scene(root, 320, 300);
            for (String css : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/shell.css",
                "pages/panels.css")) {
                scene.getStylesheets().add(TestStylesheets.url(css));
            }
            view.setWorkspace(List.of(
                new String[] {"run.sh", ""},
                new String[] {"build.ps1", ""},
                new String[] {"Main.java", ""},
                new String[] {"logo.png", ""},
                new String[] {"tool.exe", ""},
                new String[] {"README.md", ""},
                new String[] {"mystery.xyz", ""}), List.of(), List.of(), null);
            root.applyCss();
            root.layout();

            List<Image> images = new java.util.ArrayList<>();
            for (Node slot : view.lookupAll(".f-tree-icon")) {
                Node child = ((StackPane) slot).getChildren().get(0);
                assertTrue(child instanceof ImageView, "行图标应使用共享 ImageView");
                images.add(((ImageView) child).getImage());
            }
            assertEquals(7, images.size(), "根目录 7 个文件都应渲染图标");
            java.util.Map<Image, Integer> counts = new java.util.IdentityHashMap<>();
            for (Image image : images) {
                counts.merge(image, 1, Integer::sum);
            }
            assertEquals(6, counts.size(), "脚本 / 代码 / 图片 / 二进制 / 文本 / 其余六类应各有一张位图");
            List<Integer> sizes = new java.util.ArrayList<>(counts.values());
            sizes.sort(Integer::compareTo);
            assertEquals(List.of(1, 1, 1, 1, 1, 2), sizes,
                "两个脚本共享，代码、图片、二进制、文本、其余各占一张位图");
        });
    }

    /** 同一 glyph 的多行共享一张位图，且位图里有可见像素。 */
    @Test
    void rowsShareCachedIconImages() throws Exception {
        fx(() -> {
            WorkspacePanelView view = new WorkspacePanelView();
            StackPane root = new StackPane(view);
            Scene scene = new Scene(root, 320, 300);
            for (String css : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/shell.css",
                "pages/panels.css")) {
                scene.getStylesheets().add(TestStylesheets.url(css));
            }
            view.setWorkspace(List.of(
                new String[] {"docs/README.md", ""},
                new String[] {"docs/USAGE.md", ""},
                new String[] {"src/A.java", ""}), List.of("docs", "src"));
            root.applyCss();
            root.layout();

            var icons = view.lookupAll(".f-tree-icon");
            assertTrue(icons.size() >= 2, "docs / src 两个目录行应有图标");
            Image shared = null;
            for (Node slot : icons) {
                assertTrue(slot instanceof StackPane, "图标槽保持 StackPane");
                Node child = ((StackPane) slot).getChildren().get(0);
                assertTrue(child instanceof ImageView, "行图标应使用共享 ImageView");
                Image image = ((ImageView) child).getImage();
                assertNotNull(image, "共享位图不应为空");
                assertTrue(image.getWidth() > 0 && image.getHeight() > 0, "位图尺寸应有效");
                assertEquals(16, ((ImageView) child).getFitWidth(), 0.01);
                if (shared == null) {
                    shared = image;
                } else {
                    assertEquals(shared, image, "同类型行应共享同一张 Image");
                }
            }
            assertTrue(hasVisiblePixel(shared), "位图不能全透明（CSS 描边色需生效）");
        });
    }

    /** 位图里是否存在非零 alpha 像素。 */
    private static boolean hasVisiblePixel(Image image) {
        var reader = image.getPixelReader();
        if (reader == null) {
            return false;
        }
        int width = (int) image.getWidth();
        int height = (int) image.getHeight();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                if (((reader.getArgb(x, y) >>> 24) & 0xFF) > 0) {
                    return true;
                }
            }
        }
        return false;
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
}
