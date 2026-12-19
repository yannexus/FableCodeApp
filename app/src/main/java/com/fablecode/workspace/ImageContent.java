package com.fablecode.workspace;

/**
 * 图片文件原始字节及其磁盘签名。
 *
 * @param path         相对路径
 * @param bytes        原始字节（超过预览上限时为空）
 * @param lastModified 最后修改时间（毫秒）
 * @param size         文件大小（字节）
 * @param tooLarge     是否超过预览上限
 */
public record ImageContent(String path, byte[] bytes, long lastModified, long size,
                           boolean tooLarge) {

    /** 数组字段归一化为空数组，避免调用方拿到 null。 */
    public ImageContent {
        bytes = bytes == null ? new byte[0] : bytes;
    }

    /**
     * 常规构造：默认没有超过预览上限。
     */
    public ImageContent(String path, byte[] bytes, long lastModified, long size) {
        this(path, bytes, lastModified, size, false);
    }
}