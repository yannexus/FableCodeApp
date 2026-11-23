package com.fablecode.ui.components;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;

/**
 * 图片预览内容：随预览窗口尺寸等比适应。
 *
 * <p>
 * 预览窗口本身可拖拽边缘缩放（{@code FxDialog.resizable(true)}），图片按可用区域等比缩放，
 * 不放大超过 100% —— 小图保持原始像素，避免放大糊掉；窗口比图片小时缩到能看全。
 * 缩放由窗口负责，图片自己不提供滚轮 / 按钮缩放。
 * </p>
 */
public final class FImagePreview extends StackPane {

    /** 预览内容首选宽。 */
    public static final double PREF_WIDTH = 560;

    /** 预览内容首选高。 */
    public static final double PREF_HEIGHT = 430;

    /** 原图。 */
    private final Image image;

    /** 图片节点：fit 尺寸随窗口变化。 */
    private final ImageView view = new ImageView();

    /** 图片是否可用。 */
    private final boolean usable;

    /**
     * 构造。
     *
     * @param image 图片；为 null 或尺寸无效时显示占位文字
     */
    public FImagePreview(Image image) {
        this.image = image;
        usable = image != null && image.getWidth() > 0 && image.getHeight() > 0;
        getStyleClass().add("fx-image-preview");
        setPrefSize(PREF_WIDTH, PREF_HEIGHT);
        setMaxSize(Double.MAX_VALUE, Double.MAX_VALUE);
        // 允许窗口缩小时压到 0：图片由 fit 自己缩，不需要外层滚动条。
        setMinSize(0, 0);
        setAlignment(Pos.CENTER);

        if (usable) {
            view.setImage(image);
            view.setPreserveRatio(true);
            view.setSmooth(true);
            view.getStyleClass().add("fx-image-preview-view");
            getChildren().add(view);
        } else {
            Label missing = new Label(I18n.get(I18nKeys.UI_IMAGE_UNAVAILABLE));
            missing.getStyleClass().add("fx-image-thumb-missing");
            getChildren().add(missing);
        }
    }

    /**
     * 当前显示的图片（测试与截图断言用）。
     *
     * @return 图片；不可用时为 null
     */
    public Image image() {
        return usable ? image : null;
    }

    /**
     * 图片节点（测试断言 fit 尺寸用）。
     *
     * @return 图片节点
     */
    public ImageView imageView() {
        return view;
    }

    /** 按当前可用区域重算图片显示尺寸；先于子节点定位执行，居中才准确。 */
    @Override
    protected void layoutChildren() {
        fitToArea();
        super.layoutChildren();
    }

    /** 等比缩放到可用区域，且不超过 100%。 */
    private void fitToArea() {
        if (!usable) {
            return;
        }
        double width = getWidth() - snappedLeftInset() - snappedRightInset();
        double height = getHeight() - snappedTopInset() - snappedBottomInset();
        if (width <= 0 || height <= 0) {
            return;
        }
        double scale = Math.min(1.0, Math.min(width / image.getWidth(), height / image.getHeight()));
        double fitWidth = Math.max(1, image.getWidth() * scale);
        double fitHeight = Math.max(1, image.getHeight() * scale);
        // 只有数值真的变化才写回：避免每次布局都触发一次无效的重新布局。
        if (Math.abs(view.getFitWidth() - fitWidth) > 0.01) {
            view.setFitWidth(fitWidth);
        }
        if (Math.abs(view.getFitHeight() - fitHeight) > 0.01) {
            view.setFitHeight(fitHeight);
        }
    }
}
