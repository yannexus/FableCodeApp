package com.fablecode.attachment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/**
 * 一条随提示词发送的文件引用。
 *
 * <p>文件内容不复制、不内嵌、不读进内存：消息里只带 {@code resource_link}
 * （URI + 名称 + 可选 MIME / 大小），由 Agent 自行读取工作区。因此大小没有
 * 客户端上限，只有数量上限；文件被删除后 {@link #isAvailable()} 会变为
 * {@code false}，历史消息据此显示 {@code File unavailable}。</p>
 *
 * @param path           绝对规范化路径；纯占位（无路径）时可为 {@code null}
 * @param name           展示名（文件名，不翻译）
 * @param mimeType       探测到的 MIME，可为空串
 * @param size           字节数，未知时为 0
 * @param displayPath    展示路径：工作区内用相对路径，否则用绝对路径
 * @param insideWorkspace 是否位于当前会话工作区内
 */
public record FileAttachment(Path path, String name, String mimeType, long size,
                             String displayPath, boolean insideWorkspace) {

    /** 单条提示词最多携带的文件数。 */
    public static final int MAX_FILES = 8;

    /**
     * 规范化字段：路径统一为绝对规范化形式，文案字段不留 null。
     */
    public FileAttachment {
        path = path == null ? null : normalize(path);
        name = name == null || name.isBlank() ? fileName(path) : name;
        mimeType = mimeType == null ? "" : mimeType;
        size = Math.max(0L, size);
        displayPath = displayPath == null || displayPath.isBlank()
                ? (path == null ? "" : path.toString()) : displayPath;
    }

    /**
     * 从磁盘路径构造引用（不读取内容）。
     *
     * @param file      文件路径
     * @param workspace 工作区根目录，可为 null
     * @return 引用；路径非法时为 {@code null}
     */
    public static FileAttachment of(Path file, Path workspace) {
        if (file == null) {
            return null;
        }
        Path absolute;
        try {
            absolute = normalize(file);
        } catch (InvalidPathException e) {
            return null;
        }
        Path root = workspace == null ? null : normalize(workspace);
        boolean inside = root != null && absolute.startsWith(root);
        String display = inside ? relative(root, absolute) : absolute.toString();
        return new FileAttachment(absolute, fileName(absolute), probeMime(absolute),
                sizeOf(absolute), display, inside);
    }

    /**
     * 构造一个已丢失文件的引用（历史恢复 / 删除后展示）。
     *
     * @param file            原路径
     * @param name            展示名
     * @param displayPath     展示路径
     * @param insideWorkspace 是否位于工作区内
     * @return 引用
     */
    public static FileAttachment missing(Path file, String name, String displayPath,
                                         boolean insideWorkspace) {
        return new FileAttachment(file, name, "", 0L, displayPath, insideWorkspace);
    }

    /**
     * 文件当前是否仍存在且为普通文件。
     *
     * @return true 表示可发送 / 可读取
     */
    public boolean isAvailable() {
        if (path == null) {
            return false;
        }
        try {
            return Files.isRegularFile(path);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * ACP {@code resource_link} 使用的 URI。
     *
     * @return {@code file:} URI；无路径时为空串
     */
    public String uri() {
        return path == null ? "" : path.toUri().toString();
    }

    /**
     * 路径规范化；非法路径抛出 {@link InvalidPathException}。
     *
     * @param value 路径
     * @return 绝对规范化路径
     */
    private static Path normalize(Path value) {
        return value.toAbsolutePath().normalize();
    }

    /** 取文件名；根路径没有文件名时回退到完整路径。 */
    private static String fileName(Path path) {
        if (path == null) {
            return "";
        }
        Path name = path.getFileName();
        return name == null ? path.toString() : name.toString();
    }

    /** 相对工作区路径；无法相对化时回退绝对路径。 */
    private static String relative(Path root, Path file) {
        try {
            return root.relativize(file).toString();
        } catch (IllegalArgumentException e) {
            return file.toString();
        }
    }

    /** 探测 MIME；失败返回空串（协议字段可选）。 */
    private static String probeMime(Path file) {
        try {
            String value = Files.probeContentType(file);
            return value == null ? "" : value;
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    /** 取字节数；失败返回 0。 */
    private static long sizeOf(Path file) {
        try {
            return Files.size(file);
        } catch (IOException | RuntimeException e) {
            return 0L;
        }
    }
}