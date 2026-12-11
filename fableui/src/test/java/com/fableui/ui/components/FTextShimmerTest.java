package com.fableui.ui.components;

import com.fableui.ui.testing.FxTestHarness;
import javafx.geometry.Point2D;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.scene.paint.LinearGradient;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文字流光：基色必须取 CSS 解析后的颜色，不能是行刚建好时的默认黑。
 */
class FTextShimmerTest {

    /** 初始化工具包，不显示窗口。 */
    @BeforeAll
    static void startFx() throws Exception {
        FxTestHarness.startFx();
    }

    /**
     * 流光高光 / 底带与呼吸最暗值共用同一幅度：同屏出现「运行中」与「思考中」时明暗落差一致。
     */
    @Test
    void toneIsUnifiedWithPulse() {
        assertTrue(FMotion.SHIFT > 0.2 && FMotion.SHIFT <= 0.35,
            "dark / light amplitude should be perceptible but not too strong: " + FMotion.SHIFT);
        assertEquals(1 - FMotion.SHIFT, FMotion.MIN_OPACITY, 1e-9,
            "the weakest breathing value must be derived from the same amplitude");

        Color dark = Color.web("#A2A6B0");
        assertEquals(dark.interpolate(Color.WHITE, FMotion.SHIFT), FTextShimmer.peakOf(dark),
            "dark background highlight shifts to white by the same amplitude");
        assertEquals(dark.interpolate(Color.BLACK, FMotion.SHIFT), FTextShimmer.dimOf(dark),
            "dark background shadow shifts to black by the same amplitude");

        Color light = Color.web("#6C6F76");
        assertEquals(light.interpolate(Color.BLACK, FMotion.SHIFT), FTextShimmer.peakOf(light),
            "light background highlight shifts to black by the same amplitude");
        assertEquals(light.interpolate(Color.WHITE, FMotion.SHIFT), FTextShimmer.dimOf(light),
            "light background shadow shifts to white by the same amplitude");

        // 峰值不能回到纯白 / 纯黑：那正是之前「色差太大」的来源。
        assertNotEquals(Color.WHITE, FTextShimmer.peakOf(dark));
        assertNotEquals(Color.BLACK, FTextShimmer.peakOf(light));
    }

    /** 激活发生在入场景之前时，也要等到 CSS 生效后再记录基色。 */
    @Test
    void baseColorIsCssResolvedNotDefaultBlack() throws Exception {
        FTextShimmer[] holder = new FTextShimmer[1];

        FxTestHarness.run(() -> {
            Label label = new Label("Audit the UI against the prototype");
            label.getStyleClass().add("f-status-row-name");

            FTextShimmer shimmer = new FTextShimmer(label);
            holder[0] = shimmer;
            // 模拟 FStatusRow：先开流光，再挂进场景（此时场景还没有样式表）。
            shimmer.setActive(true);

            StackPane root = new StackPane(label);
            FxTestHarness.scene(root, 600, 200);
            root.applyCss();
            root.layout();
        });

        // 等待几帧：样式落地后的第一帧才记录基色并开始染色。
        Thread.sleep(300);

        FxTestHarness.run(() -> {
            FTextShimmer shimmer = holder[0];
            assertTrue(shimmer.isRunning(), "should start playing after being added to the scene");
            Color base = assertInstanceOf(Color.class, shimmer.basePaint(),
                "should record the text color resolved from CSS");
            assertNotEquals(Color.BLACK, base, "base color must not be the default black");
            assertTrue(base.getBrightness() > 0.5, "dark theme text color should be bright: " + base);
        });
    }

    /**
     * 统一流光：名称与参数共用一条光带，两个渐变起点之差等于它们的场景横坐标差。
     *
     * <p>光带必须共用同一组 Stop 颜色：名称是主文字色、参数是次级色，如果各自按自己的
     * 文字色算明暗，即使坐标对齐也会看成两道独立的扫光。</p>
     */
    @Test
    void unifiedGradientSharesOneCoordinateSpace() throws Exception {
        FTextShimmer[] holder = new FTextShimmer[1];
        Label[] labels = new Label[2];

        FxTestHarness.run(() -> {
            Label name = new Label("Ran");
            name.getStyleClass().add("f-status-row-name");
            Label argument = new Label("mvn -pl app test");
            argument.getStyleClass().add("f-status-row-argument");
            labels[0] = name;
            labels[1] = argument;

            HBox root = new HBox(8, name, argument);
            FTextShimmer shimmer = FTextShimmer.unified(name, argument);
            holder[0] = shimmer;
            // 与 FStatusRow 一致：先激活，再入场景（样式随后落地）。
            shimmer.setActive(true);

            FxTestHarness.scene(root, 600, 200);
            root.applyCss();
            root.layout();
        });

        // 等 CSS 解析出基色并跑过几帧渐变。
        Thread.sleep(300);

        FxTestHarness.run(() -> {
            FTextShimmer shimmer = holder[0];
            assertTrue(shimmer.isRunning(), "unified shimmer should be running after CSS settles");
            Label name = labels[0];
            Label argument = labels[1];
            LinearGradient nameFill = assertInstanceOf(LinearGradient.class, name.getTextFill(),
                "name should carry a moving gradient");
            LinearGradient argumentFill = assertInstanceOf(LinearGradient.class,
                argument.getTextFill(), "argument should carry a moving gradient");
            // 同一次 run 内读取，避免帧间进度漂移。
            double startName = shimmer.gradientStart(0);
            double startArgument = shimmer.gradientStart(1);
            double offset = argument.localToScene(Point2D.ZERO).getX()
                - name.localToScene(Point2D.ZERO).getX();
            assertEquals(offset, startName - startArgument, 1.0,
                "gradient start difference should equal the x offset between the two labels");
            assertEquals(nameFill.getStops(), argumentFill.getStops(),
                "both labels must share one set of stops, otherwise the band splits in two");
            assertEquals(nameFill.getEndX() - nameFill.getStartX(),
                argumentFill.getEndX() - argumentFill.getStartX(), 0.001,
                "one band means one span for every target");
            assertEquals(peakOfLocked(shimmer), nameFill.getStops().get(2).getColor(),
                "the band highlight must be derived from the single shared base color");
        });
    }

    /**
     * 静止行不染色：统一流光的布局监听只负责重算光带坐标，
     * 未激活时不能在 textFill 上留下某一帧的渐变。
     *
     * <p>回归场景：完成 / 排队的工具行没有流光，但布局依然发生。旧实现会在 layoutX
     * 变化时无条件调用 {@code apply()}，于是名称被压在渐变的暗端，悬停触发一次
     * 样式重算才短暂「变亮」。</p>
     */
    @Test
    void inactiveUnifiedShimmerNeverTintsOnLayout() throws Exception {
        FxTestHarness.run(() -> {
            Label name = new Label("Ran");
            name.getStyleClass().add("f-status-row-name");
            Label argument = new Label("grep -n \"# \" docs/HARD-BUGS.md");
            argument.getStyleClass().add("f-status-row-argument");

            HBox root = new HBox(6, name, argument);
            // 只建流光、不激活：完成的行就是这个状态。
            FTextShimmer.unified(name, argument);
            FxTestHarness.scene(root, 600, 120);
            root.applyCss();
            root.layout();

            assertInstanceOf(Color.class, name.getTextFill(),
                "a finished row must keep its CSS text color");
            assertInstanceOf(Color.class, argument.getTextFill(),
                "argument must not be painted by an inactive shimmer");

            // 参数变长会再次布局、再次触发 layoutX 监听：仍然不能染色。
            argument.setText("grep -n \"# \" docs/HARD-BUGS.md | tail -30");
            root.layout();
            assertInstanceOf(Color.class, name.getTextFill(),
                "re-layout must not paint an inactive shimmer");
            assertInstanceOf(Color.class, argument.getTextFill(),
                "re-layout must not paint an inactive shimmer");
            assertNotEquals(name.getTextFill(), argument.getTextFill(),
                "name and argument must keep their own CSS colors");

            // 悬停只会改变行的底色（.f-status-line-expandable:hover → background），
            // 触发样式重算后文字仍是同一纯色；旧实现会在这里把名称“修”成更亮的主文字色。
            javafx.scene.paint.Paint nameBefore = name.getTextFill();
            javafx.scene.paint.Paint argumentBefore = argument.getTextFill();
            root.getStyleClass().add("f-status-line-expandable");
            root.pseudoClassStateChanged(
                javafx.css.PseudoClass.getPseudoClass("hover"), true);
            root.applyCss();
            assertInstanceOf(Color.class, name.getTextFill(),
                "hover must not repaint an inactive shimmer");
            assertEquals(nameBefore, name.getTextFill(),
                "hover must not change the name color");
            assertEquals(argumentBefore, argument.getTextFill(),
                "hover must not change the argument color");
        });
    }

    /**
     * 停止流光时每个目标都回到自己的 CSS 文字色：共享基色只是一个光带颜色，
     * 不能拿来当所有目标的还原值。
     */
    @Test
    void stoppingShimmerRestoresEveryTarget() throws Exception {
        Label[] labels = new Label[2];
        javafx.scene.paint.Paint[] base = new javafx.scene.paint.Paint[2];
        FTextShimmer[] holder = new FTextShimmer[1];

        FxTestHarness.run(() -> {
            Label name = new Label("Ran");
            name.getStyleClass().add("f-status-row-name");
            Label argument = new Label("mvn -pl app test");
            argument.getStyleClass().add("f-status-row-argument");
            labels[0] = name;
            labels[1] = argument;

            HBox root = new HBox(6, name, argument);
            FxTestHarness.scene(root, 600, 120);
            root.applyCss();
            root.layout();
            base[0] = name.getTextFill();
            base[1] = argument.getTextFill();

            FTextShimmer shimmer = FTextShimmer.unified(name, argument);
            holder[0] = shimmer;
            shimmer.setActive(true);
        });

        // 等光带真正跑起来。
        Thread.sleep(300);

        FxTestHarness.run(() -> {
            assertInstanceOf(LinearGradient.class, labels[0].getTextFill(),
                "running shimmer should tint the name");
            assertInstanceOf(LinearGradient.class, labels[1].getTextFill(),
                "running shimmer should tint the argument");
            holder[0].setActive(false);
            assertEquals(base[0], labels[0].getTextFill(),
                "name must return to its own CSS color");
            assertEquals(base[1], labels[1].getTextFill(),
                "argument must not stay on the last gradient frame");
        });
    }

    /** 统一基色推出的高光：把测试与产品的明暗推导绑在一起，避免测试里重算一套。 */
    private static Color peakOfLocked(FTextShimmer shimmer) {
        return FTextShimmer.peakOf(shimmer.unifiedBasePaint());
    }

    /**
     * 运行中的光带不能被样式重算冲掉。
     *
     * <p>回归场景：会话流式输出时每一段都会新增节点、触发一次样式重算，样式表里的
     * {@code -fx-text-fill} 会把动画写入的渐变覆盖回纯色。旧实现要到下一次 33ms 刷新才补回来，
     * 于是每次内容变化都闪一下底色；现在在同一个属性监听里立刻补回渐变。</p>
     */
    @Test
    void runningBandSurvivesStyleRecalculation() throws Exception {
        Label[] labels = new Label[2];
        javafx.scene.layout.VBox[] rootHolder = new javafx.scene.layout.VBox[1];
        FTextShimmer[] holder = new FTextShimmer[1];

        FxTestHarness.run(() -> {
            javafx.scene.control.Label name = new javafx.scene.control.Label("Ran");
            name.getStyleClass().add("f-status-row-name");
            javafx.scene.control.Label argument = new javafx.scene.control.Label("mvn -pl app test");
            argument.getStyleClass().add("f-status-row-argument");
            labels[0] = name;
            labels[1] = argument;

            javafx.scene.layout.HBox line = new javafx.scene.layout.HBox(8, name, argument);
            javafx.scene.layout.VBox root = new javafx.scene.layout.VBox(4, line);
            rootHolder[0] = root;
            FxTestHarness.scene(root, 700, 200);
            root.applyCss();
            root.layout();

            FTextShimmer shimmer = FTextShimmer.unified(name, argument);
            holder[0] = shimmer;
            shimmer.setActive(true);
        });

        Thread.sleep(300);

        FxTestHarness.run(() -> {
            assertTrue(holder[0].isRunning(), "shimmer should be running");
            assertInstanceOf(LinearGradient.class, labels[0].getTextFill(),
                "the band should be painted before the style pass");

            // 模拟流式内容：新增一个节点并重跑样式（父节点的 CSS 会重算到子节点）。
            rootHolder[0].getChildren().add(new javafx.scene.control.Label("chunk"));
            rootHolder[0].applyCss();

            assertInstanceOf(LinearGradient.class, labels[0].getTextFill(),
                "a style pass must not leave the row on its flat CSS color");
            assertInstanceOf(LinearGradient.class, labels[1].getTextFill(),
                "every target must stay painted");
        });
    }

    /**
     * 隐藏的目标不参与统一光带：行尾命令文本没显示时不能把光带拉长，
     * 也不能让「谁可见」影响名称与参数共用同一条光带。
     */
    @Test
    void hiddenTargetDoesNotStretchUnifiedBand() throws Exception {
        FTextShimmer[] holder = new FTextShimmer[1];
        Label[] labels = new Label[3];

        FxTestHarness.run(() -> {
            Label name = new Label("Ran");
            name.getStyleClass().add("f-status-row-name");
            Label argument = new Label("mvn -pl app test");
            argument.getStyleClass().add("f-status-row-argument");
            Label hint = new Label("mvn -pl app test -DskipTests");
            hint.getStyleClass().add("f-status-row-hint");
            hint.setVisible(false);
            hint.setManaged(false);
            labels[0] = name;
            labels[1] = argument;
            labels[2] = hint;

            HBox root = new HBox(6, name, argument, hint);
            FTextShimmer shimmer = FTextShimmer.unified(name, argument, hint);
            holder[0] = shimmer;
            shimmer.setActive(true);

            FxTestHarness.scene(root, 600, 200);
            root.applyCss();
            root.layout();
        });

        Thread.sleep(300);

        FxTestHarness.run(() -> {
            FTextShimmer shimmer = holder[0];
            Label name = labels[0];
            Label argument = labels[1];
            Label hint = labels[2];
            LinearGradient nameFill = assertInstanceOf(LinearGradient.class, name.getTextFill());
            LinearGradient argumentFill = assertInstanceOf(LinearGradient.class,
                argument.getTextFill());
            assertEquals(nameFill.getStops(), argumentFill.getStops(),
                "visible targets still share one stop set");
            // 隐藏的目标不参与染色：它的文字色仍是 CSS 解析出的实色。
            assertInstanceOf(Color.class, hint.getTextFill(),
                "a hidden target must not be tinted by the band");
            // 光带跨度只到最后一个可见目标：参数宽度远小于隐藏的 hint 宽度。
            double band = nameFill.getEndX() - nameFill.getStartX();
            double visibleSpan = argument.localToScene(Point2D.ZERO).getX()
                - name.localToScene(Point2D.ZERO).getX() + argument.getWidth();
            // 渐变铺 2× 跨度（高光中心走出去再收尾），有效光带仍是 1× 可见跨度，
            // 隐藏的 hint 不能把它拉长。
            assertTrue(band <= visibleSpan * 2 + 1,
                "band must stop at the last visible target: band=" + band
                    + " visible=" + visibleSpan + " hidden=" + hint.getWidth());
            assertTrue(shimmer.unifiedBasePaint() != null, "unified base should be locked");
        });
    }
}
