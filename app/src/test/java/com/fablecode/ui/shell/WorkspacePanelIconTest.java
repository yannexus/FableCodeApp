package com.fablecode.ui.shell;

import com.fablecode.ui.TestStylesheets;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 行图标共享位图：同一目录 / 文件类型复用同一张 Image，且位图不是空白。
 */
class WorkspacePanelIconTest {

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
}
