package com.fablecode.attachment;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 系统剪贴板文件列表读写：AWT javaFileListFlavor（Windows CF_HDROP）与 JavaFX 两条路径互通。
 */
class ClipboardFilesTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    @AfterEach
    void clearClipboard() {
        ClipboardFiles.clear();
    }

    /** 外部程序（资源管理器）通过 AWT 文件列表放进剪贴板的文件应能读到。 */
    @Test
    void readsFilesFromAwtFileListFlavor() throws Exception {
        Path file = Files.writeString(tempDir.resolve("desktop.txt"), "hello").toAbsolutePath().normalize();
        setAwtFiles(List.of(file.toFile()));

        assertEquals(List.of(file), ClipboardFiles.read(), "应通过 AWT 文件列表读取外部文件");
    }

    /** 写入的文件应同时能被 AWT 文件列表读到（资源管理器粘贴路径），且清除后为空。 */
    @Test
    void writesFilesReadableFromAwtAndClears() throws Exception {
        Path file = Files.writeString(tempDir.resolve("app.txt"), "world").toAbsolutePath().normalize();

        assertTrue(ClipboardFiles.write(List.of(file)), "写入文件列表应成功");

        Object awtData = Toolkit.getDefaultToolkit().getSystemClipboard()
            .getData(DataFlavor.javaFileListFlavor);
        assertNotNull(awtData, "AWT 文件列表应可读");
        assertTrue(awtData instanceof List<?>);
        assertEquals(List.of(file.toFile()), awtData, "AWT 应拿到写入的文件");
        assertEquals(List.of(file), ClipboardFiles.read());

        ClipboardFiles.clear();
        assertTrue(ClipboardFiles.read().isEmpty(), "清空后不应再有文件");
    }

    /** 多个文件与目录保持原顺序。 */
    @Test
    void preservesFileAndFolderOrder() throws Exception {
        Path folder = Files.createDirectory(tempDir.resolve("dir")).toAbsolutePath().normalize();
        Path file = Files.writeString(tempDir.resolve("a.txt"), "a").toAbsolutePath().normalize();
        setAwtFiles(List.of(folder.toFile(), file.toFile()));

        assertEquals(List.of(folder, file), ClipboardFiles.read());
    }

    /** 没有文件内容时返回空列表而不是抛异常。 */
    @Test
    void emptyClipboardReturnsEmptyList() {
        ClipboardFiles.clear();
        assertFalse(ClipboardFiles.read().iterator().hasNext());
    }

    /** 直接向系统剪贴板写入 AWT javaFileListFlavor，模拟资源管理器 Ctrl+C 的文件列表。 */
    private static void setAwtFiles(List<File> files) {
        Transferable transferable = new Transferable() {
            @Override
            public DataFlavor[] getTransferDataFlavors() {
                return new DataFlavor[]{DataFlavor.javaFileListFlavor};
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
        // Windows 系统剪贴板是全局资源：全量跑时其他测试可能瞬时持有锁，
        // 短暂退避重试即可，避免环境级偶发 IllegalStateException。
        IllegalStateException last = null;
        for (int attempt = 0; attempt < 10; attempt++) {
            try {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(transferable, null);
                return;
            } catch (IllegalStateException e) {
                last = e;
                try {
                    Thread.sleep(50);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw last;
                }
            }
        }
        throw last;
    }
}