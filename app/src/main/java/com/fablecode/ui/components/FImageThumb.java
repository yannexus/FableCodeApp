package com.fablecode.ui.components;

import com.fablecode.attachment.ImageAttachment;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.icon.LucideIcon;
import com.fableui.ui.components.FButton;
import com.fableui.ui.dialog.FxDialog;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.StackPane;
import javafx.stage.Window;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

/**
 * 图片附件缩略图：输入器待发送条与已发送用户消息共用。
 *
 * <p>双击打开只读预览；{@code onRemove} 为 null 时不画删除按钮（历史消息只读）。
 * 删除按钮用 BARE 变体，与状态栏的 Git / Drawer 按钮同一套无边无底外观。</p>
 */
public final class FImageThumb extends StackPane {

    /** 当前展示的附件（双击预览用）。 */
    private final ImageAttachment attachment;

    /** 删除按钮（用来判断双击目标是否落在按钮上）。 */
    private FButton removeButton;

    /**
     * 构造。
     *
     * @param attachment 图片
     * @param width      显示宽
     * @param height     显示高
     * @param onRemove   删除回调；null 表示不可删除
     */
    public FImageThumb(ImageAttachment attachment, double width, double height,
                       Runnable onRemove) {
        this.attachment = attachment;
        getStyleClass().add("fx-image-thumb");
        setMinSize(width, height);
        setPrefSize(width, height);
        setMaxSize(width, height);

        if (attachment == null || !attachment.isAvailable()) {
            Label missing = new Label(I18n.get(I18nKeys.UI_IMAGE_UNAVAILABLE));
            missing.getStyleClass().add("fx-image-thumb-missing");
            missing.setWrapText(true);
            missing.setAlignment(Pos.CENTER);
            getChildren().add(missing);
        } else {
            try (InputStream input = new ByteArrayInputStream(attachment.bytes())) {
                ImageView view = new ImageView(new javafx.scene.image.Image(input));
                view.setFitWidth(width);
                view.setFitHeight(height);
                view.setPreserveRatio(true);
                view.setSmooth(true);
                view.getStyleClass().add("fx-image-thumb-view");
                getChildren().add(view);
            } catch (Exception e) {
                Label missing = new Label(I18n.get(I18nKeys.UI_IMAGE_UNAVAILABLE));
                missing.getStyleClass().add("fx-image-thumb-missing");
                getChildren().add(missing);
            }
        }

        if (onRemove != null) {
            // BARE = 无边无底、hover 微亮、按下内凹，与 statusbar 的 Git 按钮一致。
            removeButton = FButton.of("", FButton.Variant.BARE)
                .icon(FIcon.of(LucideIcon.Glyph.X, "fx-status-icon"));
            removeButton.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            removeButton.getStyleClass().addAll("fx-status-btn", "fx-image-thumb-remove");
            removeButton.setAccessibleText(I18n.get(I18nKeys.UI_IMAGE_REMOVE));
            removeButton.setOnAction(event -> onRemove.run());
            StackPane.setAlignment(removeButton, Pos.TOP_RIGHT);
            // 角标离缩略图边缘留 2px，避免紧贴边框显得过大。
            StackPane.setMargin(removeButton, new Insets(2));
            getChildren().add(removeButton);
        }

        setOnMouseClicked(this::onMouseClicked);
    }

    /** 双击缩略图打开预览；删除按钮上的点击不触发。 */
    private void onMouseClicked(MouseEvent event) {
        if (event.getButton() != MouseButton.PRIMARY || event.getClickCount() != 2
                || attachment == null || !attachment.isAvailable()) {
            return;
        }
        if (removeButton != null && event.getTarget() instanceof Node target) {
            for (Node node = target; node != null; node = node.getParent()) {
                if (node == removeButton) {
                    return;
                }
            }
        }
        preview();
    }

    /** 打开只读大图预览（模态，继承宿主样式）。 */
    private void preview() {
        Window owner = getScene() == null ? null : getScene().getWindow();
        showPreview(attachment, owner);
    }

    /**
     * 打开图片预览窗口（可缩放）。
     *
     * <p>抽成静态方法是为了让预览场景（离屏截图 / 验收）复用同一套窗口与缩放组件，
     * 不在别处另拼一个只有静态图片的弹窗。</p>
     *
     * @param attachment 图片附件
     * @param owner      宿主窗口，可为 null
     */
    public static void showPreview(ImageAttachment attachment, Window owner) {
        if (attachment == null || !attachment.isAvailable()) {
            return;
        }
        Image image;
        try (InputStream input = new ByteArrayInputStream(attachment.bytes())) {
            image = new Image(input);
        } catch (Exception e) {
            return;
        }
        FxDialog dialog = FxDialog.of(I18n.get(I18nKeys.UI_IMAGE_PREVIEW_TITLE), null)
            .size(FxDialog.Size.WIDE)
            .resizable(true)
            .minSize(360, 260)
            .contentFill(true)
            .setContent(new FImagePreview(image));
        // 文件名只进标题栏中部，正文不再显示文件名副标题。center content 用裸 Label（Pane 包一层后
        // HeaderBar 不按 CENTER 居中，裸 Label 才会被正确置中）。
        Label fileName = new Label(attachment.name());
        fileName.getStyleClass().add("f-title-text");
        dialog.window().titleBar().setCenterContent(fileName);
        dialog.show(owner);
    }
}
