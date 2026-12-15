package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import javafx.event.EventType;
import javafx.geometry.BoundingBox;
import javafx.geometry.Bounds;
import javafx.geometry.Point2D;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 拖选自动滚动：指针越出视口边缘时按超出距离滚动容器，选区终点跟到最近可见文字。
 */
class FTextSelectionAutoScrollTest {

    /** 初始化工具包，不显示窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FxTestHarness.startFx();
    }

    /** 构造一个鼠标事件；坐标用场景坐标。 */
    private static MouseEvent mouse(EventType<MouseEvent> type, double x, double y) {
        return new MouseEvent(type, x, y, x, y, MouseButton.PRIMARY, 1,
            false, false, false, false, true, false, false, false, false, true, null);
    }

    /** 一段可滚动的多行文字。 */
    private static final class Fixture {

        final VBox content;
        final ScrollPane pane;
        final FTextSelection selection;

        Fixture(int lines) {
            content = new VBox(4);
            for (int index = 0; index < lines; index++) {
                content.getChildren().add(new Label("line " + index));
            }
            pane = new ScrollPane(content);
            pane.setFitToWidth(true);
            StackPane root = new StackPane(pane);
            Scene scene = FxTestHarness.scene(root, 320, 180);
            selection = FTextSelection.install(content).autoScroll(pane);
            root.applyCss();
            root.layout();
            assertNotNull(scene);
        }

        /** 刷新布局；测试里改内容后必须先调用。 */
        void layout() {
            content.getScene().getRoot().applyCss();
            content.getScene().getRoot().layout();
        }

        /** 视口下沿的场景 y。 */
        double viewportBottom() {
            Bounds view = pane.localToScene(new BoundingBox(0, 0, pane.getWidth(), pane.getHeight()));
            return view.getMaxY();
        }

        /** 某个 Label 内文字起点的场景坐标。 */
        Point2D startOf(int index) {
            Label label = (Label) content.getChildren().get(index);
            return label.localToScene(1, 2);
        }

        /** 某个 Label 内文字末端的场景坐标。 */
        Point2D endOf(int index) {
            Label label = (Label) content.getChildren().get(index);
            return label.localToScene(
                label.getLayoutBounds().getWidth() - 1,
                label.getLayoutBounds().getHeight() - 1);
        }
    }

    /** 外层会话列 + 内层「工具详情」式滚动块（内容宽高都可能超出各自的视口）。 */
    private static final class Nested {

        final VBox outerContent;
        final ScrollPane outer;
        final Label innerLabel;
        final ScrollPane inner;
        final FTextSelection selection;

        /**
         * 构造。
         *
         * @param innerText   内层文字（用 \n 造多行、用长串造横向溢出）
         * @param outerRows   外层行数（够多才能让外层纵向可滚）
         * @param innerIndex  内层块插在外层的第几行
         * @param innerHeight 内层滚动块高度
         */
        Nested(String innerText, int outerRows, int innerIndex, double innerHeight) {
            outerContent = new VBox(4);
            for (int index = 0; index < outerRows; index++) {
                outerContent.getChildren().add(new Label("row " + index));
            }
            innerLabel = new Label(innerText);
            innerLabel.setWrapText(false);
            innerLabel.setMaxWidth(Region.USE_PREF_SIZE);
            StackPane host = new StackPane(innerLabel);
            host.setAlignment(Pos.TOP_LEFT);
            host.setMaxWidth(Region.USE_PREF_SIZE);
            inner = new ScrollPane(host);
            inner.setHbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
            inner.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
            inner.setFitToWidth(false);
            inner.setMinHeight(innerHeight);
            inner.setPrefHeight(innerHeight);
            inner.setMaxHeight(innerHeight);
            outerContent.getChildren().add(innerIndex, inner);
            outer = new ScrollPane(outerContent);
            outer.setFitToWidth(true);
            StackPane root = new StackPane(outer);
            FxTestHarness.scene(root, 320, 200);
            selection = FTextSelection.install(outerContent).autoScroll(outer);
            root.applyCss();
            root.layout();
        }

        /** 某个滚动容器视口的场景矩形。 */
        private static Bounds viewportOf(ScrollPane pane) {
            var insets = pane.getInsets();
            return pane.localToScene(new BoundingBox(insets.getLeft(), insets.getTop(),
                pane.getViewportBounds().getWidth(), pane.getViewportBounds().getHeight()));
        }

        /** 内层视口的场景矩形。 */
        Bounds innerViewport() {
            return viewportOf(inner);
        }

        /** 外层视口的场景矩形。 */
        Bounds outerViewport() {
            return viewportOf(outer);
        }
    }

    /** 指针在视口内时返回 0，向上为负、向下为正。 */
    @Test
    void overshootIsZeroInsideAndSignedOutside() {
        assertEquals(0, FTextSelection.verticalOvershoot(50, 0, 100));
        assertEquals(-20, FTextSelection.verticalOvershoot(-20, 0, 100), 1e-9);
        assertEquals(35, FTextSelection.verticalOvershoot(135, 0, 100), 1e-9);
    }

    /** 越界越远滚得越快，速度封顶；方向跟随越界方向。 */
    @Test
    void scrollPixelsGrowWithOvershootAndCapAtMaxSpeed() {
        assertEquals(0, FTextSelection.autoScrollPixels(0, 0.1), 1e-9);
        double justOutside = FTextSelection.autoScrollPixels(1, 0.1);
        double further = FTextSelection.autoScrollPixels(40, 0.1);
        double capped = FTextSelection.autoScrollPixels(1000, 0.1);
        assertTrue(justOutside > 0, "向下越界必须得到正向滚动");
        assertTrue(further > justOutside, "越界越远应滚得更快");
        assertEquals(capped, FTextSelection.autoScrollPixels(5000, 0.1), 1e-9,
            "超过边缘距离后不能继续加速");
        assertEquals(-justOutside, FTextSelection.autoScrollPixels(-1, 0.1), 1e-9,
            "向上越界必须得到反向滚动");
    }

    /** 拖到视口下方后推进一帧会自动滚动，选区终点跟到新内容。 */
    @Test
    void dragBelowViewportScrollsAndExtendsSelection() throws Exception {
        FxTestHarness.run(() -> {
            Fixture fixture = new Fixture(40);
            Point2D start = fixture.startOf(0);
            fixture.content.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            fixture.content.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED,
                start.getX() + 20, fixture.viewportBottom() + 40));

            assertTrue(fixture.selection.isDragging(), "越过阈值后应进入拖选");
            assertTrue(fixture.selection.hasSelection(), "拖到视口外也必须已有选区");

            double before = fixture.pane.getVvalue();
            assertTrue(fixture.selection.tickAutoScroll(0.05),
                "指针在视口外时这一帧应该滚动");
            assertTrue(fixture.pane.getVvalue() > before,
                "vvalue 应向下增加：" + before + " -> " + fixture.pane.getVvalue());

            for (int frame = 0; frame < 5; frame++) {
                fixture.selection.tickAutoScroll(0.05);
            }
            assertTrue(fixture.selection.selectedText().contains("line 0"),
                "选区起点不能丢：" + fixture.selection.selectedText());

            fixture.content.fireEvent(mouse(MouseEvent.MOUSE_RELEASED,
                start.getX() + 20, fixture.viewportBottom() + 40));
            assertFalse(fixture.selection.isDragging(), "抬起后必须结束拖选");
        });
    }

    /** 指针在视口内时不应自动滚动。 */
    @Test
    void pointerInsideViewportDoesNotScroll() throws Exception {
        FxTestHarness.run(() -> {
            Fixture fixture = new Fixture(40);
            Point2D start = fixture.startOf(0);
            Point2D inside = fixture.startOf(3);
            fixture.content.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            fixture.content.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, inside.getX(), inside.getY()));

            assertTrue(fixture.selection.isDragging());
            assertFalse(fixture.selection.tickAutoScroll(0.05),
                "视口内不应滚动");
            assertEquals(0, fixture.pane.getVvalue(), 1e-9);
        });
    }

    /** 拖到内层滚动块右边缘外时，滚动的是内层（横向），选区跟着延伸到新滚出的字。 */
    @Test
    void dragPastNestedPaneRightEdgeScrollsItHorizontally() throws Exception {
        FxTestHarness.run(() -> {
            Nested nested = new Nested("0123456789".repeat(60), 5, 2, 60);
            Point2D start = nested.innerLabel.localToScene(1, 2);
            nested.outerContent.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            Bounds inner = nested.innerViewport();
            nested.outerContent.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED,
                inner.getMaxX() + 40, inner.getMinY() + 6));

            assertTrue(nested.selection.isDragging(), "越过阈值后应进入拖选");
            double before = nested.inner.getHvalue();
            assertTrue(nested.selection.tickAutoScroll(0.05),
                "指针越过内层右边缘时这一帧必须滚动");
            assertTrue(nested.inner.getHvalue() > before,
                "hvalue 应向右增加：" + before + " -> " + nested.inner.getHvalue());
            assertEquals(0, nested.outer.getVvalue(), 1e-9, "外层的纵向位置不能被动过");

            int firstLength = nested.selection.selectedText().length();
            for (int frame = 0; frame < 8; frame++) {
                nested.selection.tickAutoScroll(0.05);
            }
            assertTrue(nested.selection.selectedText().length() > firstLength,
                "横向滚动后选区终点应继续延伸");
            assertTrue(nested.selection.selectedText().startsWith("0123"),
                "起点不能丢：" + nested.selection.selectedText());

            nested.outerContent.fireEvent(mouse(MouseEvent.MOUSE_RELEASED,
                inner.getMaxX() + 40, inner.getMinY() + 6));
            assertFalse(nested.selection.isDragging());
        });
    }

    /** 指针同时越出内外两层视口时，先滚内层；内层到底才接力外层。 */
    @Test
    void nestedPaneScrollsFirstThenHandsOverToOuter() throws Exception {
        FxTestHarness.run(() -> {
            StringBuilder text = new StringBuilder();
            for (int index = 0; index < 30; index++) {
                text.append("detail line ").append(index).append('\n');
            }
            Nested nested = new Nested(text.toString(), 40, 2, 60);
            Point2D start = nested.innerLabel.localToScene(1, 2);
            nested.outerContent.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));

            Bounds outer = nested.outerViewport();
            double endX = start.getX() + 10;
            double endY = outer.getMaxY() + 40;
            nested.outerContent.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, endX, endY));
            assertTrue(nested.selection.isDragging());

            double innerBefore = nested.inner.getVvalue();
            double outerBefore = nested.outer.getVvalue();
            assertTrue(nested.selection.tickAutoScroll(0.05), "越界后这一帧必须滚动");
            assertTrue(nested.inner.getVvalue() > innerBefore,
                "内层还有余量时应当由内层滚");
            assertEquals(outerBefore, nested.outer.getVvalue(), 1e-9,
                "内层能滚时外层不能同时滚（否则内容会跳两倍）");

            for (int frame = 0; frame < 200 && nested.inner.getVvalue() < 1 - 1e-6; frame++) {
                nested.selection.tickAutoScroll(0.05);
            }
            assertEquals(1, nested.inner.getVvalue(), 1e-6, "内层应能滚到底");

            assertTrue(nested.selection.tickAutoScroll(0.05), "内层到底后这一帧仍应滚动");
            assertTrue(nested.outer.getVvalue() > outerBefore,
                "内层到底后应接力外层：" + outerBefore + " -> " + nested.outer.getVvalue());

            nested.outerContent.fireEvent(mouse(MouseEvent.MOUSE_RELEASED, endX, endY));
        });
    }

    /** 松开事件落在消息列之外时也要结束拖选，避免自动滚动一直跑。 */
    @Test
    void releaseOutsideContentEndsDrag() throws Exception {
        FxTestHarness.run(() -> {
            Fixture fixture = new Fixture(40);
            Point2D start = fixture.startOf(0);
            Point2D inside = fixture.startOf(3);
            fixture.content.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            fixture.content.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, inside.getX(), inside.getY()));
            assertTrue(fixture.selection.isDragging());

            // 模拟事件没有落到内容节点：只发给场景根，场景级过滤器仍应收尾。
            fixture.content.getScene().getRoot().fireEvent(
                mouse(MouseEvent.MOUSE_RELEASED, inside.getX(), inside.getY()));
            assertFalse(fixture.selection.isDragging(), "场景根收到松开也必须结束拖选");
        });
    }

    /** 窗口在拖选期间向上补行时，选区起点必须仍落在原文字上。 */
    @Test
    void anchorKeepsItsTextWhenRowsAreInsertedAbove() throws Exception {
        FxTestHarness.run(() -> {
            Fixture fixture = new Fixture(3);
            Point2D start = fixture.startOf(1);
            Point2D end = fixture.endOf(2);
            fixture.content.fireEvent(mouse(MouseEvent.MOUSE_PRESSED, start.getX(), start.getY()));
            fixture.content.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, end.getX(), end.getY()));
            assertTrue(fixture.selection.selectedText().startsWith("line 1"),
                "初次拖选应从头选中第二行：" + fixture.selection.selectedText());

            fixture.content.getChildren().add(0, new Label("inserted row"));
            fixture.layout();

            Point2D newEnd = fixture.endOf(3);
            fixture.content.fireEvent(mouse(MouseEvent.MOUSE_DRAGGED, newEnd.getX(), newEnd.getY()));

            assertTrue(fixture.selection.selectedText().startsWith("line 1"),
                "上方插入行后选区起点不能漂移：" + fixture.selection.selectedText());
        });
    }
}
