package com.fablecode.attachment;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 一条随提示词发送的图片附件。
 *
 * <p>字节在构造时做防御性拷贝；ACP 与持久化都通过 {@link #bytes()} 取副本，
 * 避免外部改动影响已入队的消息。日志只记录 mime / 尺寸 / 字节数，不记录 base64。</p>
 *
 * @param id       内容摘要（SHA-256）；缺失图片时用空串
 * @param mimeType 图片 MIME
 * @param bytes    编码后的图片字节
 * @param width    像素宽
 * @param height   像素高
 * @param name     展示名（不翻译）
 */
public record ImageAttachment(String id, String mimeType, byte[] bytes,
                              int width, int height, String name) {

    /** 单条提示词最多携带的图片数。 */
    public static final int MAX_IMAGES = 4;

    /** 单张图片编码后的字节上限。 */
    public static final int MAX_BYTES = 2 * 1024 * 1024;

    /** 缩放后的长边上限（像素）。 */
    public static final int MAX_DIMENSION = 2048;

    /**
     * 规范化字段并按内容计算摘要。
     */
    public ImageAttachment {
        mimeType = mimeType == null || mimeType.isBlank() ? "image/png" : mimeType;
        bytes = bytes == null ? new byte[0] : bytes.clone();
        name = name == null ? "" : name;
        width = Math.max(0, width);
        height = Math.max(0, height);
        id = id == null || id.isBlank() ? sha256(bytes) : id;
    }

    /**
     * 创建一张占位附件（本地文件已丢失时用于展示）。
     *
     * @param name     原文件名
     * @param mimeType 原 MIME
     * @param width    原宽
     * @param height   原高
     * @return 占位附件
     */
    public static ImageAttachment missing(String name, String mimeType, int width, int height) {
        return new ImageAttachment("", mimeType, new byte[0], width, height, name);
    }

    /**
     * 图片字节是否可用。
     *
     * @return 可用为 {@code true}
     */
    public boolean isAvailable() {
        return bytes.length > 0;
    }

    /**
     * 字节副本（防御性拷贝）。
     *
     * @return 图片字节
     */
    @Override
    public byte[] bytes() {
        return bytes.clone();
    }

    /**
     * 以只读流方式读取图片字节，不复制底层数组；供缩略图渲染 / 落盘等高频读取使用。
     *
     * @return 字节输入流（调用方关闭，且不得改写读到的内容）
     */
    public InputStream openStream() {
        return new ByteArrayInputStream(bytes);
    }

    /**
     * 用于落盘的文件扩展名（含点）。
     *
     * @return 扩展名
     */
    public String extension() {
        return extensionOf(mimeType);
    }

    /**
     * 按 MIME 取扩展名。
     *
     * @param mime MIME 类型
     * @return 扩展名（含点）
     */
    public static String extensionOf(String mime) {
        if (mime == null) return ".png";
        return switch (mime.toLowerCase(java.util.Locale.ROOT)) {
            case "image/jpeg", "image/jpg" -> ".jpg";
            case "image/gif" -> ".gif";
            case "image/bmp" -> ".bmp";
            case "image/webp" -> ".webp";
            default -> ".png";
        };
    }

    /**
     * 计算内容摘要。
     *
     * @param data 字节
     * @return SHA-256 十六进制
     */
    public static String sha256(byte[] data) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(data == null ? new byte[0] : data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

}
