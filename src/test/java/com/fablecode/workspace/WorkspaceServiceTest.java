package com.fablecode.workspace;

import com.fablecode.git.GitStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 工作区服务：真实目录扫描与只读文件读取。
 *
 * <p>扫描里的 git 状态由 {@link com.fablecode.git.GitService} 提供；临时目录不是仓库时
 * 服务会返回带 error 的 GitStatus，但文件列表仍然正常，所以这里不依赖 git 是否安装。</p>
 */
class WorkspaceServiceTest {

    /** 临时项目根目录。 */
    @TempDir
    Path tempDir;

    /**
     * 扫描返回真实文件，跳过构建产物与版本库元数据。
     */
    @Test
    void scanReturnsRealFilesAndSkipsIgnoredDirectories() throws IOException {
        Files.createDirectories(tempDir.resolve("src/main/java"));
        Files.createDirectories(tempDir.resolve("target/classes"));
        Files.createDirectories(tempDir.resolve(".git"));
        Files.writeString(tempDir.resolve("README.md"), "# demo");
        Files.writeString(tempDir.resolve("src/main/java/Main.java"), "class Main {}");
        Files.writeString(tempDir.resolve("target/classes/Main.class"), "ignored");
        Files.writeString(tempDir.resolve(".git/config"), "ignored");

        WorkspaceSnapshot snapshot = new WorkspaceService().scan(tempDir);
        List<String> paths = snapshot.files().stream().map(WorkspaceFile::path).toList();
        assertTrue(paths.contains("README.md"));
        assertTrue(paths.contains("src/main/java/Main.java"));
        assertFalse(paths.contains("target/classes/Main.class"));
        assertFalse(paths.contains(".git/config"));
        assertEquals(tempDir.toAbsolutePath().normalize(), snapshot.root());
        assertTrue(snapshot.available());
    }

    /**
     * 取消后不再收集文件：旧工作区扫描要能尽快让位给新请求。
     */
    @Test
    void cancelledScanStopsCollectingFiles() throws IOException {
        Files.writeString(tempDir.resolve("README.md"), "# demo");
        Files.writeString(tempDir.resolve("Main.java"), "class Main {}");

        WorkspaceSnapshot snapshot = new WorkspaceService().scan(tempDir, () -> true);
        assertTrue(snapshot.files().isEmpty());
    }

    /**
     * 读取文件返回正文、语言与变更标记。
     */
    @Test
    void readFileReturnsContentLanguageAndModifiedFlag() throws IOException {
        Files.createDirectories(tempDir.resolve("src"));
        Files.writeString(tempDir.resolve("src/Main.java"), "class Main {}");

        Optional<FileContent> result = new WorkspaceService().readFile(tempDir, "src/Main.java", true);
        assertTrue(result.isPresent());
        FileContent content = result.get();
        assertEquals("src/Main.java", content.path());
        assertEquals("Java", content.language());
        assertEquals("class Main {}", content.content());
        assertTrue(content.modified());
        assertFalse(content.binary());
        assertFalse(content.truncated());
    }

    /**
     * 越出项目根目录的路径必须拒绝，避免读到工作区之外的文件。
     */
    @Test
    void readFileRejectsPathOutsideRoot() throws IOException {
        Path outside = tempDir.resolveSibling("outside-" + System.nanoTime() + ".txt");
        Files.writeString(outside, "secret");
        try {
            String relative = "../" + outside.getFileName();
            assertTrue(new WorkspaceService().readFile(tempDir, relative, false).isEmpty());
        } finally {
            Files.deleteIfExists(outside);
        }
    }

    /**
     * 含 NUL 字节的文件按二进制处理，不把乱码塞进代码页签。
     */
    @Test
    void readFileMarksBinaryContent() throws IOException {
        Files.write(tempDir.resolve("image.bin"), new byte[] {1, 0, 2, 3});
        FileContent content = new WorkspaceService()
                .readFile(tempDir, "image.bin", false).orElseThrow();
        assertTrue(content.binary());
        assertEquals("", content.content());
    }

    /**
     * 扩展名到展示语言的映射。
     */
    @Test
    void languageOfCoversCommonExtensions() {
        assertEquals("Java", WorkspaceService.languageOf(Path.of("A.java")));
        assertEquals("Markdown", WorkspaceService.languageOf(Path.of("README.md")));
        assertEquals("JSON", WorkspaceService.languageOf(Path.of("acp.json")));
        assertEquals("PowerShell", WorkspaceService.languageOf(Path.of("run.ps1")));
        assertEquals("Text", WorkspaceService.languageOf(Path.of("no-extension")));
    }

    /**
     * porcelain 行解析：状态字母、重命名、引号路径。
     */
    @Test
    void marksParsesPorcelainIncludingRenameAndQuotedPaths() {
        GitStatus status = new GitStatus("main", false, List.of(
                "M  src/Changed.java",
                "A  src/Added.java",
                " D src/Deleted.java",
                "?? docs/new.md",
                "R  old.txt -> docs/renamed.txt",
                "M  \"src/with space.java\""), null);

        Map<String, String> marks = WorkspaceService.marks(status);
        assertEquals("M", marks.get("src/Changed.java"));
        assertEquals("A", marks.get("src/Added.java"));
        assertEquals("D", marks.get("src/Deleted.java"));
        assertEquals("U", marks.get("docs/new.md"));
        assertEquals("M", marks.get("docs/renamed.txt"));
        assertEquals("M", marks.get("src/with space.java"));
        assertEquals(6, marks.size());
    }

    /**
     * 忽略目录判断覆盖任意层级。
     */
    @Test
    void ignoredPathCoversNestedSegments() {
        assertTrue(WorkspaceService.ignoredPath("target/classes/Main.class"));
        assertTrue(WorkspaceService.ignoredPath("module/.git/config"));
        assertTrue(WorkspaceService.ignoredPath(""));
        assertFalse(WorkspaceService.ignoredPath("src/main/java/Main.java"));
    }
}
