package com.fablecode.attachment;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 文件引用的路径、展示名与可用性判断。 */
class FileAttachmentTest {

    @TempDir
    Path workspace;

    /** 工作区内文件：展示相对路径，URI 为 file: 形式，大小与名称来自磁盘。 */
    @Test
    void describesFileInsideWorkspace() throws Exception {
        Path file = Files.createFile(workspace.resolve("notes.txt"));
        Files.writeString(file, "hello");

        FileAttachment attachment = FileAttachment.of(file, workspace);

        assertTrue(attachment.isAvailable());
        assertEquals("notes.txt", attachment.name());
        assertEquals("notes.txt", attachment.displayPath());
        assertTrue(attachment.insideWorkspace());
        assertEquals(5L, attachment.size());
        assertTrue(attachment.uri().startsWith("file:"));
    }

    /** 工作区外文件：展示绝对路径并标记 outside。 */
    @Test
    void marksFileOutsideWorkspace() throws Exception {
        Path outsideDir = Files.createTempDirectory("fable-outside");
        Path file = Files.writeString(outsideDir.resolve("secret.txt"), "x");

        FileAttachment attachment = FileAttachment.of(file, workspace);

        assertFalse(attachment.insideWorkspace());
        assertEquals(file.toAbsolutePath().normalize().toString(), attachment.displayPath());
    }

    /** 删除后的占位：不可用但仍保留展示名与路径。 */
    @Test
    void missingFileIsUnavailable() {
        FileAttachment attachment = FileAttachment.missing(
                workspace.resolve("gone.txt"), "gone.txt", "gone.txt", true);

        assertFalse(attachment.isAvailable());
        assertEquals("gone.txt", attachment.name());
        assertEquals("gone.txt", attachment.displayPath());
        assertNull(FileAttachment.of(null, workspace));
    }

    /** 可读大小：B / KB / MB，去掉无意义的 .0。 */
    @Test
    void formatsSizes() {
        assertEquals("512 B", com.fablecode.ui.components.FFileChip.formatSize(512));
        assertEquals("1.5 KB", com.fablecode.ui.components.FFileChip.formatSize(1536));
        assertEquals("2 MB", com.fablecode.ui.components.FFileChip.formatSize(2 * 1024 * 1024));
    }

    /** 图片扩展名识别不读内容。 */
    @Test
    void detectsImageExtensions() {
        assertTrue(ClipboardImages.isImageFile(Path.of("a", "shot.PNG")));
        assertTrue(ClipboardImages.isImageFile(Path.of("a", "photo.jpeg")));
        assertFalse(ClipboardImages.isImageFile(Path.of("a", "README.md")));
        assertFalse(ClipboardImages.isImageFile(null));
    }
}