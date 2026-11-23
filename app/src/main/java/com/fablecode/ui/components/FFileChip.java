package com.fablecode.ui.components;

import com.fablecode.attachment.FileAttachment;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.icon.LucideIcon;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FTooltip;
import javafx.geometry.Pos;
import javafx.scene.control.ContentDisplay;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;

import java.util.Locale;

/**
 * 文件附件 chip：输入器待发送条与历史用户消息共用。
 *
 * <p>文件只传引用，因此 chip 只展示文件名、大小与工作区相对路径；双击不打开预览。
 * {@code removable} 为 false 时（历史消息）不画删除角标。</p>
 */
public final class FFileChip extends HBox {

    /** 文件名最大宽度；超出省略，完整路径放在 tooltip。 */
    private static final double MAX_NAME_WIDTH = 160;

    /** chip 固定高度：与 96×64 图片缩略图的上下留白协调。 */
    private static final double CHIP_HEIGHT = 26;

    /**
     * 构造。
     *
     * @param attachment 文件引用
     * @param removable  是否显示删除角标
     * @param onRemove   删除回调，可为 null
     */
    public FFileChip(FileAttachment attachment, boolean removable, Runnable onRemove) {
        getStyleClass().add("fx-file-chip");
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(6);
        setMinHeight(CHIP_HEIGHT);
        setPrefHeight(CHIP_HEIGHT);
        setMaxHeight(CHIP_HEIGHT);

        boolean available = attachment != null && attachment.isAvailable();
        String nameText = attachment == null ? "" : attachment.name();
        if (nameText.isBlank()) {
            nameText = I18n.get(I18nKeys.UI_FILE_UNAVAILABLE);
        }

        FIcon icon = FIcon.of(LucideIcon.Glyph.FILE, "fx-file-chip-icon");
        Label name = new Label(nameText);
        name.getStyleClass().add("fx-file-chip-name");
        name.setMinWidth(0);
        name.setMaxWidth(MAX_NAME_WIDTH);
        name.setTextOverrun(OverrunStyle.ELLIPSIS);

        Label detail = new Label();
        detail.getStyleClass().add("fx-file-chip-size");
        if (!available) {
            detail.setText(I18n.get(I18nKeys.UI_FILE_UNAVAILABLE));
            detail.getStyleClass().add("fx-file-chip-missing");
        } else if (attachment.size() > 0) {
            detail.setText(formatSize(attachment.size()));
        }
        detail.setVisible(!detail.getText().isBlank());
        detail.setManaged(detail.isVisible());

        getChildren().addAll(icon, name, detail);

        String tooltip = tooltipText(attachment, available);
        Tooltip.install(this, FTooltip.of(tooltip));
        setAccessibleText(tooltip);

        if (removable && onRemove != null) {
            FButton remove = FButton.of("", FButton.Variant.BARE)
                    .icon(FIcon.of(LucideIcon.Glyph.X, "fx-status-icon"));
            remove.setContentDisplay(ContentDisplay.GRAPHIC_ONLY);
            remove.getStyleClass().addAll("fx-status-btn", "fx-file-chip-remove");
            remove.setAccessibleText(I18n.get(I18nKeys.UI_FILE_REMOVE, nameText));
            remove.setOnAction(event -> onRemove.run());
            getChildren().add(remove);
        }
    }

    /**
     * tooltip：路径 + 大小 + 「只发引用」提示；丢失文件只报状态。
     *
     * @param attachment 文件
     * @param available  当前是否仍存在
     * @return tooltip 文本
     */
    private static String tooltipText(FileAttachment attachment, boolean available) {
        if (attachment == null) {
            return I18n.get(I18nKeys.UI_FILE_UNAVAILABLE);
        }
        String name = attachment.name().isBlank()
                ? I18n.get(I18nKeys.UI_FILE_UNAVAILABLE) : attachment.name();
        if (!available) {
            return name + " · " + I18n.get(I18nKeys.UI_FILE_UNAVAILABLE);
        }
        StringBuilder text = new StringBuilder();
        if (!attachment.insideWorkspace()) {
            text.append(I18n.get(I18nKeys.UI_FILE_OUTSIDE_WORKSPACE)).append(" · ");
        }
        text.append(attachment.displayPath().isBlank() ? name : attachment.displayPath());
        if (attachment.size() > 0) {
            text.append(" · ").append(formatSize(attachment.size()));
        }
        text.append(" · ").append(I18n.get(I18nKeys.UI_FILE_REFERENCE));
        return text.toString();
    }

    /**
     * 字节数转可读大小（1024 进制，最多一位小数）。
     *
     * @param bytes 字节数
     * @return 如 {@code 812 B} / {@code 1.2 KB} / {@code 3 MB}
     */
    public static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double value = bytes / 1024.0;
        String unit = "KB";
        if (value >= 1024) {
            value /= 1024.0;
            unit = "MB";
        }
        if (value >= 1024) {
            value /= 1024.0;
            unit = "GB";
        }
        String text = String.format(Locale.ROOT, "%.1f", value);
        if (text.endsWith(".0")) {
            text = text.substring(0, text.length() - 2);
        }
        return text + " " + unit;
    }
}