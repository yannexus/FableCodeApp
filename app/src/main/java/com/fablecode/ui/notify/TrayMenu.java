package com.fablecode.ui.notify;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.PopoverItem;
import com.fableui.ui.theme.FxThemeColors;
import com.fableui.ui.theme.FxThemes;
import java.util.ArrayList;
import java.util.List;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.effect.DropShadow;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/**
 * 托盘图标的右键菜单：独立无边框透明窗口，复用应用弹层（FPopover / PopoverItem）风格。
 *
 * <p>
 * AWT 的 {@code PopupMenu} 只能由系统原生绘制，颜色、圆角、图标和深色风格都改不了；
 * 这里改由托盘右键事件触发一个透明的 JavaFX Stage，用与主界面相同的主题样式表、
 * 卡片边框、投影与悬停高亮；不放标题行和菜单图标，只保留「Show / Exit」两项文字。
 * 位置在指针附近按显示器可视区域（扣除任务栏）向上弹出并自动夹取；
 * 按 Esc、点击别处（失焦）或选中菜单项后收起。
 * </p>
 */
final class TrayMenu {

    /** 卡片固定宽度（无图标、无标题行，只放两行文字菜单项）。 */
    private static final double MENU_WIDTH = 168;

    /** 阴影留白：透明窗口四周给 DropShadow 留出的空间（不小于阴影扩散半径）。 */
    private static final double SHADOW_PAD = 22;

    /** 指针到卡片边缘的偏移。 */
    private static final double POINTER_OFFSET = 12;

    /** 与屏幕可视区域边缘的最小距离。 */
    private static final double EDGE_MARGIN = 6;

    /** 透明窗口。 */
    private final Stage stage = new Stage(StageStyle.TRANSPARENT);

    /** 透明根容器：内边距留给阴影。 */
    private final StackPane root = new StackPane();

    /** 菜单卡片（f-popover 外观）。 */
    private final VBox card = new VBox();

    /** 菜单项（键盘上下键导航用）。 */
    private final List<PopoverItem> items = new ArrayList<>();

    /** 「Show」菜单项。 */
    private final PopoverItem showItem;

    /** 「Exit」菜单项。 */
    private final PopoverItem exitItem;

    /**
     * 构造（必须在 JavaFX 线程调用）。
     *
     * @param stylesheets 主窗口场景的样式表列表；空时退回内置暗色主题 + 应用样式
     * @param onShow      点击「Show」后的回调
     * @param onExit      点击「Exit」后的回调
     */
    TrayMenu(List<String> stylesheets, Runnable onShow, Runnable onExit) {
        Scene scene = new Scene(root);
        scene.setFill(Color.TRANSPARENT);
        applyStylesheets(scene, stylesheets);
        stage.setScene(scene);
        stage.setAlwaysOnTop(true);
        stage.setResizable(false);
        stage.setTitle(I18n.get(I18nKeys.APP_NAME));

        root.setPadding(new Insets(SHADOW_PAD));
        // 场景根会自动带上 JavaFX 默认的 "root" 样式类；Modena 给 .root 画了 -fx-background-color，
        // 不显式置透明的话透明窗口四周会被刷成浅灰/白色底。类样式定义在 shell.css。
        root.getStyleClass().add("fx-tray-menu-root");
        root.setPickOnBounds(false);

        card.getStyleClass().addAll("root", "f-popover", "fx-tray-menu");
        card.setMinWidth(MENU_WIDTH);
        card.setPrefWidth(MENU_WIDTH);
        card.setMaxWidth(MENU_WIDTH);
        card.setFocusTraversable(false);

        DropShadow shadow = new DropShadow();
        shadow.setRadius(22);
        shadow.setOffsetY(6);
        shadow.setSpread(0.06);
        shadow.setColor(FxThemeColors.color(scene, "-fx-fableui-card-shadow", Color.rgb(0, 0, 0, 0.55)));
        card.setEffect(shadow);

        VBox body = new VBox();
        body.getStyleClass().add("f-popover-body");
        body.setFillWidth(true);

        showItem = PopoverItem.of(I18n.get(I18nKeys.UI_TRAY_SHOW));
        showItem.setOnAction(event -> {
            hide();
            if (onShow != null) {
                onShow.run();
            }
        });

        exitItem = PopoverItem.of(I18n.get(I18nKeys.UI_TRAY_EXIT));
        exitItem.getStyleClass().add("fx-tray-menu-exit");
        exitItem.setOnAction(event -> {
            hide();
            if (onExit != null) {
                onExit.run();
            }
        });

        items.add(showItem);
        items.add(exitItem);
        body.getChildren().addAll(showItem, separator(), exitItem);
        card.getChildren().add(body);
        root.getChildren().add(card);

        card.setOnKeyPressed(event -> {
            KeyCode code = event.getCode();
            if (code == KeyCode.ESCAPE) {
                hide();
                event.consume();
            } else if (code == KeyCode.DOWN) {
                focusRelative(1);
                event.consume();
            } else if (code == KeyCode.UP) {
                focusRelative(-1);
                event.consume();
            }
        });
        stage.focusedProperty().addListener((observable, wasFocused, focused) -> {
            if (wasFocused && !focused) {
                hide();
            }
        });
    }

    /**
     * 在指针坐标附近弹出菜单（JavaFX 屏幕坐标）。
     *
     * @param anchorX 指针屏幕 X
     * @param anchorY 指针屏幕 Y
     */
    void showAt(double anchorX, double anchorY) {
        if (stage.isShowing()) {
            stage.hide();
        }
        root.applyCss();
        double width = Math.ceil(root.prefWidth(-1));
        double height = Math.ceil(root.prefHeight(width));
        Rectangle2D visual = screenFor(anchorX, anchorY).getVisualBounds();

        // 夹取按「可见卡片」而不是整个透明窗口算：窗口四周的阴影留白可以伸到任务栏 / 屏幕外，
        // 否则卡片会被额外抬高 SHADOW_PAD，看起来悬在半空。
        double cardWidth = width - SHADOW_PAD * 2;
        double cardHeight = height - SHADOW_PAD * 2;
        // 默认卡片右缘靠近指针、底边贴指针（托盘在任务栏上时再被可视区下沿压住）。
        double cardLeft = anchorX + POINTER_OFFSET - cardWidth;
        double cardTop = anchorY - cardHeight;
        double minLeft = visual.getMinX() + EDGE_MARGIN;
        double maxLeft = visual.getMaxX() - cardWidth - EDGE_MARGIN;
        double minTop = visual.getMinY() + EDGE_MARGIN;
        double maxTop = visual.getMaxY() - cardHeight - EDGE_MARGIN;
        cardLeft = maxLeft >= minLeft ? Math.max(minLeft, Math.min(maxLeft, cardLeft)) : visual.getMinX();
        cardTop = maxTop >= minTop ? Math.max(minTop, Math.min(maxTop, cardTop)) : visual.getMinY();

        stage.setX(cardLeft - SHADOW_PAD);
        stage.setY(cardTop - SHADOW_PAD);
        stage.show();
        stage.toFront();
        Platform.runLater(showItem::requestFocus);
    }

    /** 收起菜单。 */
    void hide() {
        if (stage.isShowing()) {
            stage.hide();
        }
    }

    /**
     * 菜单当前是否展开。
     *
     * @return true 表示展开中
     */
    boolean isShowing() {
        return stage.isShowing();
    }

    /**
     * 当前整个菜单窗口（测试定位用）。
     *
     * @return 透明窗口
     */
    Stage stage() {
        return stage;
    }

    /**
     * 菜单卡片（测试查节点用）。
     *
     * @return 卡片
     */
    Node card() {
        return card;
    }

    /**
     * 「Show」项（测试用）。
     *
     * @return 菜单项
     */
    PopoverItem showItem() {
        return showItem;
    }

    /**
     * 「Exit」项（测试用）。
     *
     * @return 菜单项
     */
    PopoverItem exitItem() {
        return exitItem;
    }

    /** 应用主窗口样式表；空时退回内置暗色主题 + 应用样式表，保证独立可用。 */
    private static void applyStylesheets(Scene scene, List<String> stylesheets) {
        if (stylesheets != null && !stylesheets.isEmpty()) {
            scene.getStylesheets().setAll(stylesheets);
            return;
        }
        FxThemes.dark().apply(scene);
        addResource(scene, "/com/fablecode/ui/components/components.css");
        addResource(scene, "/com/fablecode/ui/pages/shell.css");
    }

    /** 把 classpath 资源加入样式表（缺失时忽略）。 */
    private static void addResource(Scene scene, String path) {
        var url = TrayMenu.class.getResource(path);
        if (url != null) {
            scene.getStylesheets().add(url.toExternalForm());
        }
    }

    /** 指针所在显示器；取不到时退回主显示器。 */
    private static Screen screenFor(double x, double y) {
        List<Screen> screens = Screen.getScreensForRectangle(x, y, 1, 1);
        return screens.isEmpty() ? Screen.getPrimary() : screens.get(0);
    }

    /** 上下键在当前菜单项之间循环移动焦点。 */
    private void focusRelative(int delta) {
        if (items.isEmpty()) {
            return;
        }
        Node focused = stage.getScene().getFocusOwner();
        int index = items.indexOf(focused instanceof PopoverItem item ? item : null);
        int next = index < 0 ? 0 : (index + delta + items.size()) % items.size();
        items.get(next).requestFocus();
    }

    /** 菜单分隔线（与 FPopover.addSeparator 同规格）。 */
    private static Region separator() {
        Region separator = new Region();
        separator.getStyleClass().add("f-popover-separator");
        separator.setMinHeight(1);
        separator.setPrefHeight(1);
        separator.setMaxHeight(1);
        VBox.setMargin(separator, new Insets(5, 2, 5, 2));
        return separator;
    }
}