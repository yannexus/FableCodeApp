package com.fablecode.attachment;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import javafx.scene.image.Image;
import javafx.scene.image.PixelReader;
import javafx.scene.input.Clipboard;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;

/**
 * 系统剪贴板图片读取与规范化。
 *
 * <p>优先读 AWT {@code imageFlavor}——截图工具通常放的是 Windows DIB / 位图，
 * 这条路拿到的 {@link BufferedImage} 像素最可靠；取不到时再退回 JavaFX
 * {@link Clipboard#getImage()}。纯文本粘贴仍走输入框默认行为。</p>
 */
public final class ClipboardImages {

    /** 可通过按钮 / 拖拽加入图片链路的扩展名。 */
    private static final Set<String> IMAGE_EXTENSIONS =
            Set.of("png", "jpg", "jpeg", "webp", "gif", "bmp");

    /** 从磁盘读图前的体积闸门，避免把超大文件整张读进内存。 */
    private static final long MAX_SOURCE_BYTES = 40L * 1024 * 1024;

    /** 工具结果：图片或 i18n 错误 key。 */
    public record Result(ImageAttachment image, String errorKey) {

        /**
         * 成功结果。
         *
         * @param image 图片
         * @return 结果
         */
        public static Result of(ImageAttachment image) {
            return new Result(image, null);
        }

        /**
         * 失败结果（含 i18n key）。
         *
         * @param errorKey 文案 key
         * @return 结果
         */
        public static Result error(String errorKey) {
            return new Result(null, errorKey);
        }

        /**
         * 剪贴板里没有图片，调用方应保留默认文本粘贴。
         *
         * @return 空结果
         */
        public static Result none() {
            return new Result(null, null);
        }

        /**
         * 是否读到图片。
         *
         * @return 成功为 {@code true}
         */
        public boolean ok() {
            return image != null;
        }
    }

    /** 工具类禁止实例化。 */
    private ClipboardImages() {
    }

    /**
     * 从系统剪贴板读取图片；没有图片时返回 {@link Result#none()}。
     *
     * @return 读取结果
     */
    public static Result read() {
        BufferedImage awt = readAwtImage();
        if (awt != null) {
            return fromBuffered(awt);
        }
        Clipboard clipboard = Clipboard.getSystemClipboard();
        if (!clipboard.hasImage()) {
            return Result.none();
        }
        return fromFx(clipboard.getImage());
    }

    /**
     * 路径是否看起来是图片文件（只按扩展名判断，不读内容）。
     *
     * @param path 文件路径
     * @return 图片扩展名为 {@code true}
     */
    public static boolean isImageFile(Path path) {
        if (path == null) {
            return false;
        }
        Path fileName = path.getFileName();
        if (fileName == null) {
            return false;
        }
        String name = fileName.toString().toLowerCase(Locale.ROOT);
        int dot = name.lastIndexOf('.');
        return dot >= 0 && IMAGE_EXTENSIONS.contains(name.substring(dot + 1));
    }

    /**
     * 读取磁盘上的图片文件：与剪贴板图片共用同一套缩放、PNG/JPEG 编码与体积上限。
     *
     * @param path 图片路径
     * @return 读取结果
     */
    public static Result fromPath(Path path) {
        if (path == null) {
            return Result.error(I18nKeys.UI_IMAGE_READ_FAILED);
        }
        try {
            if (Files.size(path) > MAX_SOURCE_BYTES) {
                return Result.error(I18nKeys.UI_IMAGE_TOO_LARGE);
            }
            BufferedImage source = ImageIO.read(path.toFile());
            if (source == null) {
                return Result.error(I18nKeys.UI_IMAGE_READ_FAILED);
            }
            return fromBuffered(source);
        } catch (IOException | RuntimeException e) {
            return Result.error(I18nKeys.UI_IMAGE_READ_FAILED);
        }
    }

    /**
     * 读 AWT 剪贴板的位图。截图工具（Snipaste / Windows 截图等）通常走这条路。
     *
     * @return BufferedImage；不可用返回 null
     */
    private static BufferedImage readAwtImage() {
        try {
            java.awt.datatransfer.Clipboard clipboard =
                    Toolkit.getDefaultToolkit().getSystemClipboard();
            if (!clipboard.isDataFlavorAvailable(DataFlavor.imageFlavor)) {
                return null;
            }
            Object data = clipboard.getData(DataFlavor.imageFlavor);
            if (data instanceof BufferedImage image) {
                return image;
            }
            if (data instanceof java.awt.Image image
                    && image.getWidth(null) > 0 && image.getHeight(null) > 0) {
                BufferedImage copy = new BufferedImage(image.getWidth(null),
                        image.getHeight(null), BufferedImage.TYPE_INT_ARGB);
                Graphics2D graphics = copy.createGraphics();
                try {
                    graphics.drawImage(image, 0, 0, null);
                } finally {
                    graphics.dispose();
                }
                return copy;
            }
        } catch (Exception e) {
            // 无头环境 / 剪贴板被占用：退回 JavaFX 路径，不打断粘贴。
        }
        return null;
    }

    /**
     * 把 JavaFX 图片转成 BufferedImage 后走统一编码。
     *
     * @param fx 剪贴板图片
     * @return 读取结果
     */
    public static Result fromFx(Image fx) {
        if (fx == null || fx.getWidth() <= 0 || fx.getHeight() <= 0) {
            return Result.error(I18nKeys.UI_IMAGE_UNSUPPORTED);
        }
        int width = (int) Math.round(fx.getWidth());
        int height = (int) Math.round(fx.getHeight());
        PixelReader reader = fx.getPixelReader();
        if (reader == null) {
            return Result.error(I18nKeys.UI_IMAGE_UNSUPPORTED);
        }
        BufferedImage source = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                source.setRGB(x, y, reader.getArgb(x, y));
            }
        }
        return fromBuffered(source);
    }

    /**
     * 缩放并编码：长边 ≤2048，PNG 优先，超 2MB 退回 JPEG。
     *
     * @param source 原始位图
     * @return 读取结果
     */
    public static Result fromBuffered(BufferedImage source) {
        if (source == null || source.getWidth() <= 0 || source.getHeight() <= 0) {
            return Result.error(I18nKeys.UI_IMAGE_UNSUPPORTED);
        }
        int width = source.getWidth();
        int height = source.getHeight();
        try {
            double scale = Math.min(1.0,
                    (double) ImageAttachment.MAX_DIMENSION / Math.max(width, height));
            int targetWidth = Math.max(1, (int) Math.round(width * scale));
            int targetHeight = Math.max(1, (int) Math.round(height * scale));
            BufferedImage scaled = new BufferedImage(targetWidth, targetHeight,
                    BufferedImage.TYPE_INT_ARGB);
            Graphics2D graphics = scaled.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                        RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics.drawImage(source, 0, 0, targetWidth, targetHeight, null);
            } finally {
                graphics.dispose();
            }
            byte[] bytes = encode(scaled, "png");
            String mime = "image/png";
            if (bytes.length > ImageAttachment.MAX_BYTES) {
                // 截图转 PNG 常超 2MB：退回有损 JPEG，仍然守住体积上限。
                BufferedImage rgb = new BufferedImage(targetWidth, targetHeight,
                        BufferedImage.TYPE_INT_RGB);
                Graphics2D rgbGraphics = rgb.createGraphics();
                try {
                    rgbGraphics.drawImage(scaled, 0, 0, null);
                } finally {
                    rgbGraphics.dispose();
                }
                bytes = encode(rgb, "jpg");
                mime = "image/jpeg";
            }
            if (bytes.length > ImageAttachment.MAX_BYTES) {
                return Result.error(I18nKeys.UI_IMAGE_TOO_LARGE);
            }
            String name = I18n.get(I18nKeys.UI_IMAGE_CLIPBOARD_NAME)
                    + ImageAttachment.extensionOf(mime);
            return Result.of(new ImageAttachment(null, mime, bytes,
                    targetWidth, targetHeight, name));
        } catch (IOException | RuntimeException e) {
            return Result.error(I18nKeys.UI_IMAGE_UNSUPPORTED);
        }
    }

    /** 把 BufferedImage 编码为字节；失败时返回空数组。 */
    private static byte[] encode(BufferedImage image, String format) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!ImageIO.write(image, format, out)) {
            return new byte[0];
        }
        return out.toByteArray();
    }
}
