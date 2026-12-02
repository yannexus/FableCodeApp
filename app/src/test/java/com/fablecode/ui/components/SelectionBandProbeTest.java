package com.fablecode.ui.components;

import com.fablecode.ui.TestStylesheets;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;
import javafx.application.Platform;
import javafx.event.EventType;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.ClosePath;
import javafx.scene.shape.HLineTo;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.PathElement;
import javafx.scene.shape.QuadCurveTo;
import javafx.scene.shape.CubicCurveTo;
import javafx.scene.shape.VLineTo;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;
import javafx.scene.transform.Transform;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** 临时探针：量混排行内代码的选区带与文字墨迹位置。用完即删。 */
class SelectionBandProbeTest {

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
            run();
            return null;
        });
        Platform.runLater(task);
        task.get(30, TimeUnit.SECONDS);
    }

    private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null);
    }

    private static Bounds pathBounds(PathElement[] elements) {
        double minX = Double.MAX_VALUE;
        double minY = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE;
        double maxY = -Double.MAX_VALUE;
        for (PathElement e : elements) {
            if (e instanceof MoveTo m) {
                minX = Math.min(minX, m.getX());
                maxX = Math.max(maxX, m.getX());
                minY = Math.min(minY, m.getY());
                maxY = Math.max(maxY, m.getY());
            } else if (e instanceof LineTo l) {
                minX = Math.min(minX, l.getX());
                maxX = Math.max(maxX, l.getX());
                minY = Math.min(minY, l.getY());
                maxY = Math.max(maxY, l.getY());
            } else if (e instanceof HLineTo l) {
                minX = Math.min(minX, l.getX());
                maxX = Math.max(maxX, l.getX());
            } else if (e instanceof VLineTo l) {
                minY = Math.min(minY, l.getY());
                maxY = Math.max(maxY, l.getY());
            } else if (e instanceof QuadCurveTo c) {
                minX = Math.min(minX, Math.min(c.getControlX(), c.getX()));
                maxX = Math.max(maxX, Math.max(c.getControlX(), c.getX()));
                minY = Math.min(minY, Math.min(c.getControlY(), c.getY()));
                maxY = Math.max(maxY, Math.max(c.getControlY(), c.getY()));
            } else if (e instanceof CubicCurveTo c) {
                minX = Math.min(minX, Math.min(c.getControlX1(), Math.min(c.getControlX2(), c.getX())));
                maxX = Math.max(maxX, Math.max(c.getControlX1(), Math.max(c.getControlX2(), c.getX())));
                minY = Math.min(minY, Math.min(c.getControlY1(), Math.min(c.getControlY2(), c.getY())));
                maxY = Math.max(maxY, Math.max(c.getControlY1(), Math.max(c.getControlY2(), c.getY())));
            }
        }
        return new BoundingBox(minX, minY, maxX - minX, maxY - minY);
    }

    private static void run() {
        try {
            VBox root = new VBox(10);
            root.setStyle("-fx-padding: 10; -fx-background-color: #17181c;");
            FMessage message = FMessage.assistant("Claude", "10:24")
                .paragraph("纯正文测试 plain text line")
                .paragraph("`Node.buildEventDispatchChain` 会给每个节点插入 preprocess 派发器；")
                .bullet("`Node.buildEventDispatchChain` 会给每个节点插入 preprocess 派发器；");
            root.getChildren().add(message);
            var selection = com.fableui.ui.components.FTextSelection.install(root);
            Scene scene = new Scene(root, 900, 320);
            scene.setFill(Color.rgb(23, 24, 28));
            for (String path : List.of("theme/tokens.css", "theme/typography.css", "theme/base.css",
                "theme/theme-dark.css", "components/components.css", "pages/conversation.css")) {
                scene.getStylesheets().add(TestStylesheets.url(path));
            }
            root.applyCss();
            root.layout();

            List<TextFlow> flows = root.lookupAll(".f-message-paragraph").stream()
                .filter(n -> n instanceof TextFlow)
                .map(n -> (TextFlow) n)
                .toList();
            System.out.println("PROBE flows=" + flows.size());
            for (TextFlow flow : flows) {
                System.out.println("PROBE flow classes=" + flow.getStyleClass()
                    + " bounds=" + flow.getBoundsInLocal() + " insets=" + flow.getInsets()
                    + " baselineOffset=" + flow.getBaselineOffset());
                for (Node child : flow.getChildren()) {
                    if (child instanceof Text t) {
                        Bounds lb = t.getLayoutBounds();
                        System.out.println("PROBE   text=[" + t.getText() + "] font=" + t.getFont()
                            + " lb=" + lb + " minY=" + lb.getMinY()
                            + " height=" + lb.getHeight()
                            + " translateY=" + t.getTranslateY()
                            + " baselineOffset=" + t.getBaselineOffset()
                            + " fill=" + t.getFill() + " classes=" + t.getStyleClass());
                    }
                }
                String text = flow.getChildren().stream()
                    .filter(Text.class::isInstance).map(n -> ((Text) n).getText())
                    .reduce("", String::concat);
                Bounds line = pathBounds(flow.getRangeShape(0, text.length(), false));
                Bounds lineSpacing = pathBounds(flow.getRangeShape(0, text.length(), true));
                System.out.println("PROBE   rangeShape(no spacing)=" + line
                    + " rangeShape(with spacing)=" + lineSpacing);
            }

            // 分别选中三条，打印图层包围盒
            int index = 0;
            for (TextFlow flow : flows) {
                index++;
                selection.clear();
                root.applyCss();
                root.layout();
                double y = flow.getHeight() / 2;
                Point2D a = flow.localToScene(1, y);
                Point2D b = flow.localToScene(Math.max(2, flow.getWidth() - 1), y);
                root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, a.getX(), a.getY()));
                root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, b.getX(), b.getY()));
                root.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, b.getX(), b.getY()));
                root.applyCss();
                root.layout();
                List<Node> layers = root.lookupAll(".f-text-selection-layer").stream().toList();
                System.out.println("PROBE select#" + index
                    + " selected=[" + selection.selectedText() + "] layers=" + layers.size());
                for (Node layer : layers) {
                    Bounds lb = layer.getBoundsInLocal();
                    System.out.println("PROBE   layer local=" + lb
                        + " inParent=" + layer.getBoundsInParent()
                        + " scene=" + layer.localToScene(lb));
                    if (layer instanceof javafx.scene.shape.Path p) {
                        System.out.println("PROBE   layer elements=" + p.getElements().size()
                            + " first=" + (p.getElements().isEmpty() ? "-" : p.getElements().getFirst()));
                    }
                }
                snapshot(root, "selection-band-probe-" + index + ".png");
            }

            // 最后选中第三条（bullet），截图
            selection.clear();
            root.applyCss();
            root.layout();
            TextFlow bullet = flows.get(flows.size() - 1);
            double y = bullet.getHeight() / 2;
            Point2D a = bullet.localToScene(1, y);
            Point2D b = bullet.localToScene(Math.max(2, bullet.getWidth() - 1), y);
            root.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, a.getX(), a.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, b.getX(), b.getY()));
            root.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, b.getX(), b.getY()));
            root.applyCss();
            root.layout();

            snapshot(root, "selection-band-probe.png");
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    private static void snapshot(Node root, String name) throws Exception {
        var params = new javafx.scene.SnapshotParameters();
        params.setTransform(Transform.scale(4, 4));
        WritableImage img = root.snapshot(params, null);
        File out = new File(System.getProperty("java.io.tmpdir"), "opencode/" + name);
        out.getParentFile().mkdirs();
        BufferedImage bi = new BufferedImage((int) img.getWidth(), (int) img.getHeight(),
            BufferedImage.TYPE_INT_ARGB);
        PixelReader pr = img.getPixelReader();
        for (int yy = 0; yy < bi.getHeight(); yy++) {
            for (int xx = 0; xx < bi.getWidth(); xx++) {
                bi.setRGB(xx, yy, pr.getArgb(xx, yy));
            }
        }
        ImageIO.write(bi, "png", out);
        System.out.println("PROBE snapshot=" + out.getAbsolutePath());
    }
}
