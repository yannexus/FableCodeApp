package com.fablecode.acp;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * {@code fs/read_text_file} 的读取规则：限会话目录、限大小、拒二进制、按行切片。
 */
class AcpFileReaderTest {

    /** 临时工作目录。 */
    @TempDir
    Path workspace;

    /** 绝对路径与相对路径都能读，UTF-8 原样返回。 */
    @Test
    void readsAbsoluteAndRelativePaths() throws Exception {
        Path file = workspace.resolve("src/Main.java");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "class Main {}\n// 中文注释\n", StandardCharsets.UTF_8);

        assertEquals("class Main {}\n// 中文注释\n",
            AcpFileReader.read(workspace, file.toString(), null, null));
        assertEquals("class Main {}\n// 中文注释\n",
            AcpFileReader.read(workspace, "src/Main.java", null, null));
    }

    /** 显式 line / limit 按 1 起算并归一化成 \n。 */
    @Test
    void slicesLinesByLineAndLimit() throws Exception {
        Path file = workspace.resolve("a.txt");
        Files.writeString(file, "one\r\ntwo\r\nthree\r\nfour", StandardCharsets.UTF_8);

        assertEquals("two\nthree", AcpFileReader.read(workspace, "a.txt", 2, 2));
        assertEquals("four", AcpFileReader.read(workspace, "a.txt", 4, 10));
        assertEquals("", AcpFileReader.read(workspace, "a.txt", 99, 1));
    }

    /** line 非法 / limit 为负回 INVALID_PARAMS。 */
    @Test
    void rejectsInvalidLineWindow() throws Exception {
        Files.writeString(workspace.resolve("a.txt"), "x");
        AcpFileAccessException line = assertThrows(AcpFileAccessException.class,
            () -> AcpFileReader.read(workspace, "a.txt", 0, 1));
        assertEquals(-32602, line.code());
        AcpFileAccessException limit = assertThrows(AcpFileAccessException.class,
            () -> AcpFileReader.read(workspace, "a.txt", 1, -1));
        assertEquals(-32602, limit.code());
    }

    /** 工作目录外的绝对路径与 .. 逃逸都被拒。 */
    @Test
    void rejectsPathsOutsideWorkspace() throws Exception {
        Path outside = Files.createTempDirectory("fablecode-outside");
        Path secret = Files.writeString(outside.resolve("secret.txt"), "top secret");

        AcpFileAccessException absolute = assertThrows(AcpFileAccessException.class,
            () -> AcpFileReader.read(workspace, secret.toString(), null, null));
        assertTrue(absolute.getMessage().contains("outside"));

        AcpFileAccessException relative = assertThrows(AcpFileAccessException.class,
            () -> AcpFileReader.read(workspace, "../" + outside.getFileName() + "/secret.txt",
                null, null));
        assertEquals(-32602, relative.code());
    }

    /** 目录内的符号链接若指向工作区外，解链后仍按越界拒绝。 */
    @Test
    void rejectsSymlinkEscape() throws Exception {
        Path outside = Files.createTempDirectory("fablecode-outside-link");
        Path secret = Files.writeString(outside.resolve("secret.txt"), "top secret");
        Path link = workspace.resolve("link.txt");
        try {
            Files.createSymbolicLink(link, secret);
        } catch (IOException | UnsupportedOperationException e) {
            assumeTrue(false, "symlinks unavailable: " + e.getMessage());
        }

        AcpFileAccessException error = assertThrows(AcpFileAccessException.class,
            () -> AcpFileReader.read(workspace, "link.txt", null, null));
        assertEquals(-32602, error.code());
    }

    /** 缺失文件 / 目录 / 空路径都是 INVALID_PARAMS。 */
    @Test
    void rejectsMissingBlankAndDirectory() throws Exception {
        Files.createDirectories(workspace.resolve("nested"));
        assertEquals(-32602, assertThrows(AcpFileAccessException.class,
            () -> AcpFileReader.read(workspace, "missing.txt", null, null)).code());
        assertEquals(-32602, assertThrows(AcpFileAccessException.class,
            () -> AcpFileReader.read(workspace, "  ", null, null)).code());
        AcpFileAccessException directory = assertThrows(AcpFileAccessException.class,
            () -> AcpFileReader.read(workspace, "nested", null, null));
        assertTrue(directory.getMessage().contains("regular file"));
    }

    /** 二进制（含 NUL）与超大文件被拒，不把内容塞进协议消息。 */
    @Test
    void rejectsBinaryAndOversizedFiles() throws Exception {
        Files.write(workspace.resolve("bin.dat"), new byte[] {'a', 0, 'b', 1});
        assertTrue(assertThrows(AcpFileAccessException.class,
            () -> AcpFileReader.read(workspace, "bin.dat", null, null))
            .getMessage().contains("binary"));

        Files.write(workspace.resolve("huge.log"), new byte[(int) AcpFileReader.MAX_BYTES + 1]);
        assertTrue(assertThrows(AcpFileAccessException.class,
            () -> AcpFileReader.read(workspace, "huge.log", null, null))
            .getMessage().contains("larger"));
    }

    /** 没有工作目录时直接拒绝，不做任何磁盘访问。 */
    @Test
    void rejectsWhenNoWorkspace() {
        AcpFileAccessException error = assertThrows(AcpFileAccessException.class,
            () -> AcpFileReader.read(null, "/etc/passwd", null, null));
        assertTrue(error.getMessage().contains("No workspace"));
    }
}
