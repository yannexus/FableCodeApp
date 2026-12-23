package com.fablecode.attachment;

import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

import java.awt.GraphicsEnvironment;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 系统剪贴板文件列表（Windows {@code CF_HDROP}）的统一读写。
 *
 * <p>Windows 资源管理器用 Ctrl+C / Ctrl+X 复制的文件只提供原生 {@code CF_HDROP}，
 * JavaFX {@link Clipboard#hasFiles()} 在部分环境下读不到；AWT
 * {@link DataFlavor#javaFileListFlavor} 直接映射 {@code CF_HDROP}，因此读写都优先走 AWT，
 * 不可用（无头环境 / 剪贴板被占用）时再退回 JavaFX。</p>
 */
public final class ClipboardFiles {

    /** 剪贴板被其它进程占用时的重试次数。 */
    private static final int BUSY_RETRIES = 3;

    /** 工具类禁止实例化。 */
    private ClipboardFiles() {
    }

    /**
     * 读取系统剪贴板里的文件列表（绝对路径）；没有文件或剪贴板不可用时返回空列表。
     *
     * @return 文件路径（已规范化）
     */
    public static List<Path> read() {
        List<Path> awt = readAwt();
        if (!awt.isEmpty()) {
            return awt;
        }
        return readFx();
    }

    /**
     * 把文件列表写入系统剪贴板（与资源管理器共用的文件剪贴板）。
     *
     * @param files 文件或目录路径
     * @return true 表示写入成功
     */
    public static boolean write(List<Path> files) {
        if (files == null || files.isEmpty()) {
            return false;
        }
        List<File> asFiles = new ArrayList<>(files.size());
        for (Path path : files) {
            if (path != null) {
                asFiles.add(path.toFile());
            }
        }
        if (asFiles.isEmpty()) {
            return false;
        }
        if (writeAwt(asFiles)) {
            return true;
        }
        return writeFx(asFiles);
    }

    /** 清空系统剪贴板。 */
    public static void clear() {
        try {
            Clipboard.getSystemClipboard().setContent(new ClipboardContent());
            return;
        } catch (RuntimeException unavailable) {
            // 退回 AWT 清空。
        }
        if (GraphicsEnvironment.isHeadless()) {
            return;
        }
        try {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                .setContents(new StringSelection(""), null);
        } catch (RuntimeException unavailable) {
            // 剪贴板不可用时忽略：调用方内部状态已经清空。
        }
    }

    /** 读 JavaFX 剪贴板文件列表。 */
    private static List<Path> readFx() {
        try {
            Clipboard system = Clipboard.getSystemClipboard();
            if (system == null || !system.hasFiles()) {
                return List.of();
            }
            List<File> files = system.getFiles();
            if (files == null || files.isEmpty()) {
                return List.of();
            }
            return toPaths(files);
        } catch (RuntimeException unavailable) {
            return List.of();
        }
    }

    /** 读 AWT 剪贴板文件列表（Windows CF_HDROP）。 */
    private static List<Path> readAwt() {
        if (GraphicsEnvironment.isHeadless()) {
            return List.of();
        }
        java.awt.datatransfer.Clipboard clipboard;
        try {
            clipboard = Toolkit.getDefaultToolkit().getSystemClipboard();
        } catch (RuntimeException | LinkageError unavailable) {
            return List.of();
        }
        for (int attempt = 0; attempt < BUSY_RETRIES; attempt++) {
            try {
                if (!clipboard.isDataFlavorAvailable(DataFlavor.javaFileListFlavor)) {
                    return List.of();
                }
                Object data = clipboard.getData(DataFlavor.javaFileListFlavor);
                if (data instanceof List<?> list && !list.isEmpty()) {
                    List<File> files = new ArrayList<>(list.size());
                    for (Object item : list) {
                        if (item instanceof File file) {
                            files.add(file);
                        }
                    }
                    return toPaths(files);
                }
                return List.of();
            } catch (IllegalStateException busy) {
                if (attempt + 1 >= BUSY_RETRIES || !sleepBriefly()) {
                    return List.of();
                }
            } catch (IOException | UnsupportedFlavorException | RuntimeException
                     | LinkageError unavailable) {
                return List.of();
            }
        }
        return List.of();
    }

    /** 通过 AWT javaFileListFlavor 写入文件（Windows 下即 CF_HDROP，可供资源管理器粘贴）。 */
    private static boolean writeAwt(List<File> files) {
        if (GraphicsEnvironment.isHeadless()) {
            return false;
        }
        Transferable transferable = new Transferable() {
            private final DataFlavor[] flavors = {DataFlavor.javaFileListFlavor};

            @Override
            public DataFlavor[] getTransferDataFlavors() {
                return flavors.clone();
            }

            @Override
            public boolean isDataFlavorSupported(DataFlavor flavor) {
                return DataFlavor.javaFileListFlavor.equals(flavor);
            }

            @Override
            public Object getTransferData(DataFlavor flavor) throws UnsupportedFlavorException {
                if (!isDataFlavorSupported(flavor)) {
                    throw new UnsupportedFlavorException(flavor);
                }
                return files;
            }
        };
        try {
            java.awt.datatransfer.Clipboard clipboard =
                Toolkit.getDefaultToolkit().getSystemClipboard();
            for (int attempt = 0; attempt < BUSY_RETRIES; attempt++) {
                try {
                    clipboard.setContents(transferable, null);
                    return true;
                } catch (IllegalStateException busy) {
                    if (attempt + 1 >= BUSY_RETRIES || !sleepBriefly()) {
                        return false;
                    }
                }
            }
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
        return false;
    }

    /** 退回 JavaFX 写入文件列表。 */
    private static boolean writeFx(List<File> files) {
        try {
            ClipboardContent content = new ClipboardContent();
            content.putFiles(files);
            return Clipboard.getSystemClipboard().setContent(content);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    /** File 列表转规范化的绝对路径列表。 */
    private static List<Path> toPaths(List<File> files) {
        List<Path> paths = new ArrayList<>(files.size());
        for (File file : files) {
            if (file != null) {
                paths.add(file.toPath().toAbsolutePath().normalize());
            }
        }
        return paths;
    }

    /** 短暂退避后重试；被中断时恢复中断标记并返回 false。 */
    private static boolean sleepBriefly() {
        try {
            Thread.sleep(15);
            return true;
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}