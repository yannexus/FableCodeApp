package com.fablecode.ui.components;

import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationView;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.theme.FxTheme;
import com.fableui.ui.theme.FxThemes;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.event.EventType;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.text.Text;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 临时探针：复现长消息选区高亮缺失 / 错位。 */
class SelectionProbeTest {

    private static final String MARKDOWN = """
        接入与排除

        - `ConversationView`：安装控制器，流式增量 / 工具段更新 / 审批提问结果后 `refresh()`，重建、空态、历史回放、`setContent` / `setItems` 时 `clear()`。
        - `SessionPane`：`add to chat input` 追加纯文本，已有内容时空一行分隔，光标移到末尾。
        - 作者名 / 时间、代码块头部、徽标、审批与提问的界面标签、工具行状态与耗时、系统提示标记、活动行、错误图标、列表圆点等均标 `f-selection-ignore`。

        文案

        - `I18nKeys` + 两份 `messages*.properties` 新增 `conversation.selection.copy` / `conversation.selection.add_to_chat`。

        文档

        - `docs/UI_DESIGN.md` §6.2、`docs/DESIGN.md` 消息模型段、`.mem/DOC-REVISIONS.md` 均已留痕。

        测试

        - 新增 `app/src/test/java/com/fablecode/ui/components/FTextSelectionTest.java`（8 项：跨块高亮、Ctrl+C、点击抑制、单击不选、点按钮不清选区、右键追加、Esc 取消、文字色不变、会话视图共享选区并在重建时清空）。
        - 删除旧的 `FMessageBodySelectionTest`（选区逻辑已从 `FMessageBody` 移除）。
        - 最终定向运行 51 项，全部通过：
        """;

    private static final String CSS = "/com/fablecode/ui/components/components.css";
    private static final String SHELL_CSS = "/com/fablecode/ui/pages/shell.css";
    private static final String CONVERSATION_CSS = "/com/fablecode/ui/pages/conversation.css";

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

    @Test
    void probe() throws Exception {
        FutureTask<Void> task = new FutureTask<>(() -> {
            ConversationView view = new ConversationView();
            Scene scene = new Scene(view, 800, 700);
            FxTheme.install(scene, FxThemes.dark());
            scene.getStylesheets().add(SelectionProbeTest.class.getResource(CSS).toExternalForm());
            scene.getStylesheets().add(SelectionProbeTest.class.getResource(SHELL_CSS).toExternalForm());
            scene.getStylesheets()
                .add(SelectionProbeTest.class.getResource(CONVERSATION_CSS).toExternalForm());
            view.setItems(List.of(
                ChatMessage.user("用户气泡里也有很长的一段文字，包含行内代码 `refresh()` 和 `setContent` / `setItems`，用来确认换行后的第二行也有蓝色选区背景，而不是只有第一行有。", "10:23"),
                ChatMessage.agent(MARKDOWN, "10:24")));
            view.applyCss();
            view.layout();

            FTextSelection selection = view.textSelection();
            javafx.scene.Node thread = view.lookup(".fx-thread");
            System.out.println("thread=" + thread);
            List<Node> paragraphs = view.lookupAll(".f-message-paragraph").stream().toList();
            System.out.println("paragraphs=" + paragraphs.size());
            java.util.List<Text> all = new java.util.ArrayList<>();
            collectTexts(thread, all);
            Text first = null;
            Text last = null;
            for (Text text : all) {
                if (text.getText() == null || text.getText().isBlank()) {
                    continue;
                }
                if (first == null) {
                    first = text;
                }
                last = text;
            }
            System.out.println("texts=" + all.size() + " first=" + (first == null ? null : first.getText())
                + " last=" + (last == null ? null : last.getText()));
            Point2D start = first.localToScene(1, 2);
            Point2D end = last.localToScene(
                last.getLayoutBounds().getWidth() - 1,
                last.getLayoutBounds().getHeight() - 1);
            WritableImage base = view.snapshot(null, null);
            writeImage(base, "target/smoke/selection-probe-base.png");
            thread.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            thread.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            thread.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, end.getX(), end.getY()));
            view.applyCss();
            view.layout();
            System.out.println("selected chars=" + selection.selectedText().length());

            WritableImage withSelection = view.snapshot(null, null);
            WritableImage again = view.snapshot(null, null);
            System.out.println("--- first vs second selection snapshot ---");
            printDiff(withSelection, again);
            writeImage(withSelection, "target/smoke/selection-probe.png");
            System.out.println("layers before clear=" + view.lookupAll(".f-text-selection-layer").size());
            System.out.println("selection color=" + com.fableui.ui.theme.FxThemeColors.color(
                scene, "-fx-fableui-text-selection-background", javafx.scene.paint.Color.RED));
            for (Node layer : view.lookupAll(".f-text-selection-layer")) {
                javafx.scene.shape.Path path = (javafx.scene.shape.Path) layer;
                System.out.println("layer parent=" + layer.getParent().getClass().getSimpleName()
                    + layer.getParent().getStyleClass()
                    + " fill=" + path.getFill()
                    + " elements=" + path.getElements().size()
                    + " bounds=" + path.getBoundsInParent()
                    + " visible=" + layer.isVisible()
                    + " opacity=" + layer.getOpacity()
                    + " index=" + ((javafx.scene.Parent) layer.getParent()).getChildrenUnmodifiable().indexOf(layer));
            }
            selection.clear();
            view.applyCss();
            view.layout();
            System.out.println("layers after clear=" + view.lookupAll(".f-text-selection-layer").size());
            WritableImage withoutSelection = view.snapshot(null, null);
            for (int[] point : new int[][] {{400, 153}, {20, 41}, {400, 310}}) {
                System.out.println("compare " + point[0] + "," + point[1]
                    + " with=" + String.format("#%08X", withSelection.getPixelReader().getArgb(point[0], point[1]))
                    + " without=" + String.format("#%08X", withoutSelection.getPixelReader().getArgb(point[0], point[1])));
            }
            printDiff(withoutSelection, withSelection);
            System.out.println("--- base vs selection ---");
            printDiff(base, withSelection);
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    private static void collectTexts(Node node, java.util.List<Text> out) {
        if (node instanceof Text text) {
            out.add(text);
            return;
        }
        if (node instanceof javafx.scene.Parent parent) {
            for (Node child : parent.getChildrenUnmodifiable()) {
                collectTexts(child, out);
            }
        }
    }

    private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null);
    }

    private static void writePng(Node node, String path) {
        writeImage(node.snapshot(null, null), path);
    }

    /** 打印两张快照的差异区域：每行变化的横向区间，连续相同行合并。 */
    private static void printDiff(WritableImage before, WritableImage after) {
        int width = (int) before.getWidth();
        int height = (int) before.getHeight();
        PixelReader a = before.getPixelReader();
        PixelReader b = after.getPixelReader();
        String previousKey = null;
        int groupStart = 0;
        for (int y = 0; y < height; y++) {
            StringBuilder key = new StringBuilder();
            int runStart = -1;
            for (int x = 0; x < width; x++) {
                int p = a.getArgb(x, y);
                int q = b.getArgb(x, y);
                boolean changed = Math.abs(((p >> 16) & 0xFF) - ((q >> 16) & 0xFF)) > 6
                    || Math.abs(((p >> 8) & 0xFF) - ((q >> 8) & 0xFF)) > 6
                    || Math.abs((p & 0xFF) - (q & 0xFF)) > 6;
                if (changed && runStart < 0) {
                    runStart = x;
                } else if (!changed && runStart >= 0) {
                    key.append(runStart).append("..").append(x - 1).append(' ');
                    runStart = -1;
                }
            }
            if (runStart >= 0) {
                key.append(runStart).append("..").append(width - 1);
            }
            String value = key.toString().trim();
            if (!value.equals(previousKey)) {
                if (previousKey != null && !previousKey.isEmpty()) {
                    System.out.println("diff y=" + groupStart + ".." + (y - 1) + " : " + previousKey);
                }
                previousKey = value;
                groupStart = y;
            }
        }
        if (previousKey != null && !previousKey.isEmpty()) {
            System.out.println("diff y=" + groupStart + ".." + (height - 1) + " : " + previousKey);
        }
    }

    private static void writeImage(WritableImage image, String path) {
        int width = (int) Math.round(image.getWidth());
        int height = (int) Math.round(image.getHeight());
        BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        int[] row = new int[width];
        for (int y = 0; y < height; y++) {
            reader.getPixels(0, y, width, 1, PixelFormat.getIntArgbInstance(), row, 0, width);
            out.setRGB(0, y, width, 1, row, 0, width);
        }
        try {
            ImageIO.write(out, "png", new File(path));
            System.out.println("wrote " + path + " " + width + "x" + height);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}