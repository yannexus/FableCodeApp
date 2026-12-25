package com.fablecode.workspace;

import com.fablecode.git.GitStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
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

    /** 把条目设为系统隐藏：Windows 写 DOS hidden 属性；Unix / macOS 用点号名称即可。 */
    private static void hide(Path path) throws IOException {
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win")) {
            Files.setAttribute(path, "dos:hidden", true);
        }
    }

    /**
     * 扫描跳过系统隐藏条目，但构建产物与非隐藏空目录仍要显示。
     */
    @Test
    void scanSkipsSystemHiddenEntriesButKeepsBuildDirectories() throws IOException {
        Files.createDirectories(tempDir.resolve("src/main/java"));
        Files.createDirectories(tempDir.resolve("target/classes"));
        Path git = tempDir.resolve(".git");
        Files.createDirectories(git);
        hide(git);
        Files.createDirectories(tempDir.resolve("empty-folder"));
        Files.writeString(tempDir.resolve("README.md"), "# demo");
        Files.writeString(tempDir.resolve("src/main/java/Main.java"), "class Main {}");
        Files.writeString(tempDir.resolve("target/classes/Main.class"), "ignored");
        Files.writeString(tempDir.resolve(".git/config"), "ignored");
        Path env = tempDir.resolve(".env");
        Files.writeString(env, "SECRET=1");
        hide(env);

        WorkspaceSnapshot snapshot = new WorkspaceService().scan(tempDir);
        List<String> paths = snapshot.files().stream().map(WorkspaceFile::path).toList();
        assertTrue(paths.contains("README.md"));
        assertTrue(paths.contains("src/main/java/Main.java"));
        // 只跳过系统隐藏条目，不按目录名剪枝：target 里的文件仍要返回。
        assertTrue(paths.contains("target/classes/Main.class"));
        assertFalse(paths.contains(".git/config"));
        assertFalse(paths.contains(".env"));
        // 空目录没有文件，也必须出现在目录列表里，否则文件树会比资源管理器少一层。
        assertTrue(snapshot.folders().contains("empty-folder"));
        assertTrue(snapshot.folders().contains("src/main"));
        assertTrue(snapshot.folders().contains("target"));
        assertFalse(snapshot.folders().contains(".git"));
        assertEquals(tempDir.toAbsolutePath().normalize(), snapshot.root());
        assertTrue(snapshot.available());
    }

    /**
     * 不限制文件数与目录深度：磁盘上有什么就返回什么。
     */
    @Test
    void scanHasNoFileCountOrDepthLimit() throws IOException {
        Path deep = tempDir;
        StringBuilder relative = new StringBuilder();
        for (int level = 0; level < 16; level++) {
            deep = deep.resolve("d" + level);
            relative.append(relative.length() == 0 ? "" : "/").append("d").append(level);
        }
        Files.createDirectories(deep);
        Files.writeString(deep.resolve("deep.txt"), "deep");
        Files.createDirectories(tempDir.resolve("many"));
        for (int index = 0; index < 2050; index++) {
            Files.writeString(tempDir.resolve("many").resolve("f" + index + ".txt"), "");
        }

        WorkspaceSnapshot snapshot = new WorkspaceService().scan(tempDir);
        List<String> paths = snapshot.files().stream().map(WorkspaceFile::path).toList();
        assertTrue(paths.contains(relative + "/deep.txt"), "deep files must not be dropped");
        assertEquals(2051, paths.size(), "file count must not be capped");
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
        assertEquals("UTF-8", content.encoding());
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
        assertEquals("", content.encoding(), "二进制文件不显示编码");
    }

    /**
     * 编码识别：UTF-8 BOM、UTF-16 LE BOM 与非法 UTF-8 回退 GBK。
     */
    @Test
    void readFileDetectsBomAndGbkEncodings() throws IOException {
        byte[] utf8Bom = concat(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF},
                "hi".getBytes(StandardCharsets.UTF_8));
        Files.write(tempDir.resolve("bom.txt"), utf8Bom);
        FileContent bom = new WorkspaceService().readFile(tempDir, "bom.txt", false).orElseThrow();
        assertEquals("UTF-8 BOM", bom.encoding());
        assertEquals("hi", bom.content(), "BOM 不应留在正文首字符");
        assertFalse(bom.binary());

        byte[] utf16Le = concat(new byte[] {(byte) 0xFF, (byte) 0xFE},
                "hi".getBytes(StandardCharsets.UTF_16LE));
        Files.write(tempDir.resolve("utf16.txt"), utf16Le);
        FileContent le = new WorkspaceService().readFile(tempDir, "utf16.txt", false).orElseThrow();
        assertEquals("UTF-16 LE", le.encoding());
        assertEquals("hi", le.content());
        assertFalse(le.binary(), "UTF-16 BOM 文本不应被 NUL 字节误判为二进制");

        byte[] gbkBytes = "中文".getBytes(Charset.forName("GBK"));
        Files.write(tempDir.resolve("gbk.txt"), gbkBytes);
        FileContent gbk = new WorkspaceService().readFile(tempDir, "gbk.txt", false).orElseThrow();
        assertEquals("GBK", gbk.encoding());
        assertEquals("中文", gbk.content());
        assertFalse(gbk.binary());
    }

    /**
     * 超过读取上限被截断的 GBK / UTF-8 文件仍按原编码解码，不能因末尾半个字符误判。
     */
    @Test
    void readFileKeepsEncodingWhenTruncated() throws IOException {
        assertEquals(10 * 1024 * 1024, WorkspaceService.MAX_FILE_BYTES,
            "文本读取上限应为 10 MB");
        // 前缀长度让上限切口正好落在多字节字符中间：开头放中文（用于编码识别），
        // 其余用 ASCII 填到 MAX-1，再追加一个中文的首字节，验证截断时仍能识别编码。
        byte[] utf8Prefix = new byte[WorkspaceService.MAX_FILE_BYTES - 1];
        java.util.Arrays.fill(utf8Prefix, (byte) 'a');
        byte[] utf8Head = "中文".getBytes(StandardCharsets.UTF_8);
        System.arraycopy(utf8Head, 0, utf8Prefix, 0, utf8Head.length);
        Files.write(tempDir.resolve("big-utf8.txt"),
            concat(utf8Prefix, "中文".getBytes(StandardCharsets.UTF_8)));
        FileContent utf8 = new WorkspaceService().readFile(tempDir, "big-utf8.txt", false).orElseThrow();
        assertTrue(utf8.truncated());
        assertEquals("UTF-8", utf8.encoding());
        assertTrue(utf8.content().startsWith("中文"), "UTF-8 截断文件不应被误判成 GBK");
        assertEquals('\uFFFD', utf8.content().charAt(utf8.content().length() - 1),
            "切口落在半个 UTF-8 字符上时末尾应替换为 U+FFFD");

        byte[] gbkPrefix = new byte[WorkspaceService.MAX_FILE_BYTES - 1];
        java.util.Arrays.fill(gbkPrefix, (byte) 'a');
        byte[] gbkHead = "中文".getBytes(Charset.forName("GBK"));
        System.arraycopy(gbkHead, 0, gbkPrefix, 0, gbkHead.length);
        Files.write(tempDir.resolve("big-gbk.html"),
            concat(gbkPrefix, "中文".getBytes(Charset.forName("GBK"))));
        FileContent gbk = new WorkspaceService().readFile(tempDir, "big-gbk.html", false).orElseThrow();
        assertTrue(gbk.truncated());
        assertEquals("GBK", gbk.encoding());
        assertTrue(gbk.content().startsWith("中文"), "截断的 GBK 文件不应按 UTF-8 解成乱码");
        assertTrue(gbk.content().chars().noneMatch(cp -> cp > 0x7F && cp < 0x3000),
                "正确 GBK 解码后不应出现希腊 / 西里尔等缺字回退码位");
    }

    /** 图片扩展名识别：常见位图与 svg 走图片预览，.bin 等仍按文本 / 二进制读取。 */
    @Test
    void isImageFileRecognizesCommonExtensions() {
        assertTrue(WorkspaceService.isImageFile("a.png"));
        assertTrue(WorkspaceService.isImageFile("assets/photo.JPG"));
        assertTrue(WorkspaceService.isImageFile("dir\\pic.JPEG"));
        assertTrue(WorkspaceService.isImageFile("icon.svg"));
        assertFalse(WorkspaceService.isImageFile("image.bin"));
        assertFalse(WorkspaceService.isImageFile("archive.png.zip"));
        assertFalse(WorkspaceService.isImageFile("trailing."));
        assertFalse(WorkspaceService.isImageFile("png"));
        assertFalse(WorkspaceService.isImageFile(null));
    }

    /** 读取图片原始字节与磁盘签名，并拒绝越界路径。 */
    @Test
    void readImageReturnsBytesAndSignature() throws IOException {
        byte[] bytes = new byte[] {(byte) 0x89, 'P', 'N', 'G', 0, 1, 2, 3};
        Files.createDirectories(tempDir.resolve("assets"));
        Path file = tempDir.resolve("assets/a.png");
        Files.write(file, bytes);
        WorkspaceService service = new WorkspaceService();

        ImageContent content = service.readImage(tempDir, "assets/a.png").orElseThrow();
        assertEquals("assets/a.png", content.path());
        assertArrayEquals(bytes, content.bytes());
        assertFalse(content.tooLarge());
        assertEquals(bytes.length, content.size());
        assertEquals(Files.getLastModifiedTime(file).toMillis(), content.lastModified());

        WorkspaceService.ImageSignature signature =
            service.imageSignature(tempDir, "assets/a.png").orElseThrow();
        assertEquals(content.lastModified(), signature.lastModified());
        assertEquals(content.size(), signature.size());

        assertTrue(service.readImage(tempDir, "../outside.png").isEmpty());
        assertTrue(service.imageSignature(tempDir, "missing.png").isEmpty());
    }

    /** 拼接字节数组。 */
    private static byte[] concat(byte[] head, byte[] tail) {
        byte[] result = new byte[head.length + tail.length];
        System.arraycopy(head, 0, result, 0, head.length);
        System.arraycopy(tail, 0, result, head.length, tail.length);
        return result;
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
     * 浅扫描只返回顶层条目：深层文件交给展开时的按需扫描。
     */
    @Test
    void scanShallowReturnsOnlyTopLevelEntries() throws IOException {
        Files.createDirectories(tempDir.resolve("src/main/java"));
        Path git = tempDir.resolve(".git");
        Files.createDirectories(git);
        hide(git);
        Path env = tempDir.resolve(".env");
        Files.writeString(env, "SECRET=1");
        hide(env);
        Files.writeString(tempDir.resolve("README.md"), "# demo");
        Files.writeString(tempDir.resolve("src/main/java/Main.java"), "class Main {}");

        WorkspaceSnapshot snapshot = new WorkspaceService().scanShallow(tempDir);
        assertTrue(snapshot.available());
        assertEquals(1, snapshot.files().size(), "顶层只有一个非隐藏文件");
        assertEquals("README.md", snapshot.files().get(0).path());
        assertEquals(List.of("src"), snapshot.folders(), "深层目录与隐藏目录都不在浅快照里");
    }

    /**
     * 按需列目录只给直接子项，并区分文件与目录。
     */
    @Test
    void listDirectoryReturnsDirectChildren() throws IOException {
        Files.createDirectories(tempDir.resolve("src/main"));
        Files.createDirectories(tempDir.resolve("src/empty"));
        Path hiddenDir = tempDir.resolve("src/.hidden");
        Files.createDirectories(hiddenDir);
        hide(hiddenDir);
        Path hiddenFile = tempDir.resolve("src/.secret");
        Files.writeString(hiddenFile, "secret");
        hide(hiddenFile);
        Files.writeString(tempDir.resolve("src/A.java"), "class A {}");

        WorkspaceService.DirectoryListing listing =
            new WorkspaceService().listDirectory(tempDir, "src");
        assertTrue(listing.folders().contains("main"));
        assertTrue(listing.folders().contains("empty"));
        assertFalse(listing.folders().contains(".hidden"));
        assertEquals(List.of("A.java"), listing.files().stream().map(WorkspaceFile::path).toList());
        assertTrue(new WorkspaceService().listDirectory(tempDir, "missing").files().isEmpty());
        assertTrue(new WorkspaceService().listDirectory(tempDir, "src/.hidden").files().isEmpty());
    }

    /** 保存按原编码写回并保留 BOM，且不留临时文件。 */
    @Test
    void saveTextFilePreservesEncodingAndLeavesNoTempFiles() throws IOException {
        WorkspaceService service = new WorkspaceService();
        Files.writeString(tempDir.resolve("plain.txt"), "old");
        Files.writeString(tempDir.resolve("bom.txt"), "old");
        Files.writeString(tempDir.resolve("gbk.txt"), "old");

        assertTrue(service.saveTextFile(tempDir, "plain.txt", "new 中文", "UTF-8"));
        assertTrue(service.saveTextFile(tempDir, "bom.txt", "new 中文", "UTF-8 BOM"));
        assertTrue(service.saveTextFile(tempDir, "gbk.txt", "中文", "GBK"));

        assertEquals("new 中文", Files.readString(tempDir.resolve("plain.txt"), StandardCharsets.UTF_8));
        byte[] bom = Files.readAllBytes(tempDir.resolve("bom.txt"));
        assertArrayEquals(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF},
                java.util.Arrays.copyOf(bom, 3));
        assertEquals("new 中文", new String(bom, 3, bom.length - 3, StandardCharsets.UTF_8));
        assertArrayEquals("中文".getBytes(Charset.forName("GB18030")),
                Files.readAllBytes(tempDir.resolve("gbk.txt")));
        assertEquals(List.of("bom.txt", "gbk.txt", "plain.txt"),
                Files.list(tempDir).map(p -> p.getFileName().toString()).sorted().toList(),
                "原子替换不应在目录里留下 .tmp 临时文件");
    }

    /** 保存失败（越界路径 / 未知编码）不得破坏原文件。 */
    @Test
    void saveTextFileRejectsInvalidTargetsWithoutTouchingOriginal() throws IOException {
        WorkspaceService service = new WorkspaceService();
        Path file = tempDir.resolve("keep.txt");
        Files.writeString(file, "original");

        assertFalse(service.saveTextFile(tempDir, "../outside.txt", "bad", "UTF-8"));
        assertFalse(service.saveTextFile(tempDir, "missing.txt", "bad", "UTF-8"));
        assertEquals("original", Files.readString(file), "失败保存不得影响其他文件");
    }
}
