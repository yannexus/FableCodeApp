package com.fablecode.ui.components;

import java.awt.Desktop;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

/**
 * 文件 / 目录动作：复制绝对路径、用系统默认程序打开文件、在系统文件管理器中定位。
 *
 * <p>
 * 只由 UI 事件处理器调用（剪贴板与 AWT 都必须在应用线程执行）。
 * 系统不支持时明确返回 {@code false}，调用方据此禁用按钮，而不是留下“点了没反应”的控件。
 * </p>
 */
public final class FileActions {

    private FileActions() {
    }

    /**
     * 复制文本到系统剪贴板。
     *
     * @param text 文本；空白时忽略
     */
    public static void copy(String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        ClipboardContent content = new ClipboardContent();
        content.putString(text);
        Clipboard.getSystemClipboard().setContent(content);
    }

    /**
     * 当前平台是否支持打开文件管理器。
     *
     * @return true 表示可调用 {@link #reveal(Path)}
     */
    public static boolean canReveal() {
        try {
            return Desktop.isDesktopSupported()
                    && Desktop.getDesktop().isSupported(Desktop.Action.OPEN);
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * 用系统默认程序打开文件。
     *
     * @param path 目标文件
     * @return true 表示已发起打开；文件不存在或平台不支持时返回 false
     */
    public static boolean open(Path path) {
        if (path == null || !canReveal()) {
            return false;
        }
        File file = path.toAbsolutePath().toFile();
        if (!file.isFile()) {
            return false;
        }
        try {
            Desktop.getDesktop().open(file);
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * 按文本路径用系统默认程序打开文件。
     *
     * @param path 路径文本
     * @return true 表示已发起打开
     */
    public static boolean open(String path) {
        if (path == null || path.isBlank()) {
            return false;
        }
        try {
            return open(Path.of(path));
        } catch (RuntimeException e) {
            return false;
        }
    }

    /**
     * 在系统文件管理器中打开目录；文件则打开其父目录。
     *
     * @param path 目标路径
     * @return true 表示已发起打开
     */
    public static boolean reveal(Path path) {
        if (path == null || !canReveal()) {
            return false;
        }
        Path target = path.toAbsolutePath();
        File file = target.toFile();
        if (!file.isDirectory()) {
            File parent = file.getParentFile();
            if (parent == null || !parent.isDirectory()) {
                return false;
            }
            target = parent.toPath();
        }
        try {
            Desktop.getDesktop().open(target.toFile());
            return true;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    /**
     * 按文本路径打开；路径非法时返回 {@code false}，不向 UI 抛异常。
     *
     * @param path 路径文本
     * @return true 表示已发起打开
     */
    public static boolean reveal(String path) {
        if (path == null || path.isBlank()) {
            return false;
        }
        try {
            return reveal(Path.of(path));
        } catch (RuntimeException e) {
            return false;
        }
    }
}
