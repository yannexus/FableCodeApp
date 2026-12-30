package com.fablecode.workspace;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 工作区文件 / 文件夹复制、移动（文件树粘贴的数据层）。
 */
class WorkspaceFileOpsTest {

    @TempDir
    Path root;

    /** 复制单个文件到目标目录：内容一致，源文件保留。 */
    @Test
    void copyFileIntoFolder() throws IOException {
        file("notes.txt", "hello");
        Files.createDirectories(root.resolve("dst"));

        WorkspaceFileOps.Result result = WorkspaceFileOps.copy(root, List.of("notes.txt"), "dst");

        assertTrue(result.ok(), "复制应成功");
        assertEquals(WorkspaceFileOps.Error.NONE, result.error());
        assertEquals(List.of("dst/notes.txt"), result.paths());
        assertEquals("hello", Files.readString(root.resolve("dst/notes.txt")));
        assertEquals("hello", Files.readString(root.resolve("notes.txt")), "复制不应移除源文件");
    }

    /** 复制到同一个目录：不覆盖，自动追加 (2)、(3) 编号并保留扩展名。 */
    @Test
    void copyIntoOwnFolderAppendsNumber() throws IOException {
        file("notes.txt", "v1");

        WorkspaceFileOps.Result second = WorkspaceFileOps.copy(root, List.of("notes.txt"), "");
        WorkspaceFileOps.Result third = WorkspaceFileOps.copy(root, List.of("notes.txt"), "");

        assertTrue(second.ok());
        assertTrue(third.ok());
        assertEquals(List.of("notes (2).txt"), second.paths());
        assertEquals(List.of("notes (3).txt"), third.paths());
        assertEquals("v1", Files.readString(root.resolve("notes.txt")), "原文件不被覆盖");
        assertEquals("v1", Files.readString(root.resolve("notes (2).txt")));
        assertEquals("v1", Files.readString(root.resolve("notes (3).txt")));
    }

    /** 复制文件夹：递归复制子目录与文件，目标已有同名文件夹时整体加编号。 */
    @Test
    void copyFolderRecursively() throws IOException {
        file("src/A.java", "class A {}");
        file("src/lib/Util.java", "class Util {}");
        file("dst/src/A.java", "existing");

        WorkspaceFileOps.Result result = WorkspaceFileOps.copy(root, List.of("src"), "dst");

        assertTrue(result.ok());
        assertEquals(List.of("dst/src (2)"), result.paths());
        assertEquals("class A {}", Files.readString(root.resolve("dst/src (2)/A.java")));
        assertEquals("class Util {}", Files.readString(root.resolve("dst/src (2)/lib/Util.java")));
        assertEquals("existing", Files.readString(root.resolve("dst/src/A.java")), "已有目录不被覆盖");
    }

    /** 点开头的隐藏文件视为无扩展名，重名时整体追加编号。 */
    @Test
    void copyDotfileAppendsNumber() throws IOException {
        file(".gitignore", "target/");
        Files.createDirectories(root.resolve("dst"));

        WorkspaceFileOps.Result result = WorkspaceFileOps.copy(root, List.of(".gitignore"), "dst");
        WorkspaceFileOps.Result again = WorkspaceFileOps.copy(root, List.of(".gitignore"), "dst");

        assertTrue(result.ok());
        assertEquals(List.of("dst/.gitignore"), result.paths());
        assertEquals(List.of("dst/.gitignore (2)"), again.paths());
    }

    /** 移动单个文件到另一目录：源消失，目标存在。 */
    @Test
    void moveFileBetweenFolders() throws IOException {
        Path source = file("notes.txt", "hello");
        Files.createDirectories(root.resolve("dst"));

        WorkspaceFileOps.Result result = WorkspaceFileOps.move(root, List.of("notes.txt"), "dst");

        assertTrue(result.ok());
        assertEquals(List.of("dst/notes.txt"), result.paths());
        assertFalse(Files.exists(source), "移动后源文件应消失");
        assertEquals("hello", Files.readString(root.resolve("dst/notes.txt")));
    }

    /** 移动文件夹：整体搬到目标目录，源目录消失，内部结构保留。 */
    @Test
    void moveFolderBetweenFolders() throws IOException {
        file("src/A.java", "class A {}");
        file("src/lib/Util.java", "class Util {}");
        Files.createDirectories(root.resolve("dst"));

        WorkspaceFileOps.Result result = WorkspaceFileOps.move(root, List.of("src"), "dst");

        assertTrue(result.ok());
        assertEquals(List.of("dst/src"), result.paths());
        assertFalse(Files.exists(root.resolve("src")), "移动后源目录应消失");
        assertEquals("class A {}", Files.readString(root.resolve("dst/src/A.java")));
        assertEquals("class Util {}", Files.readString(root.resolve("dst/src/lib/Util.java")));
    }

    /** 移动到同一目录：自动落成 name (2)，不覆盖自己。 */
    @Test
    void moveIntoOwnFolderAppendsNumber() throws IOException {
        file("notes.txt", "hello");

        WorkspaceFileOps.Result result = WorkspaceFileOps.move(root, List.of("notes.txt"), "");

        assertTrue(result.ok());
        assertEquals(List.of("notes (2).txt"), result.paths());
        assertFalse(Files.exists(root.resolve("notes.txt")));
        assertEquals("hello", Files.readString(root.resolve("notes (2).txt")));
    }

    /** 目录不能复制 / 移动到自己或自己的子目录。 */
    @Test
    void rejectsFolderIntoItself() throws IOException {
        file("src/A.java", "class A {}");
        file("src/lib/keep.txt", "keep");

        WorkspaceFileOps.Result self = WorkspaceFileOps.copy(root, List.of("src"), "src");
        WorkspaceFileOps.Result child = WorkspaceFileOps.copy(root, List.of("src"), "src/lib");
        WorkspaceFileOps.Result moved = WorkspaceFileOps.move(root, List.of("src"), "src/lib");

        assertEquals(WorkspaceFileOps.Error.INTO_SELF, self.error());
        assertFalse(self.ok());
        assertEquals(WorkspaceFileOps.Error.INTO_SELF, child.error());
        assertEquals(WorkspaceFileOps.Error.INTO_SELF, moved.error());
        assertTrue(Files.exists(root.resolve("src/A.java")), "被拒绝的操作不应改动源目录");
        assertFalse(Files.exists(root.resolve("src (2)")), "被拒绝的操作不应创建副本");
        assertFalse(Files.exists(root.resolve("src/lib/src")), "被拒绝的操作不应复制到子目录");
    }

    /** 源不存在、越出工作区、为空白或为工作区根时拒绝。 */
    @Test
    void rejectsInvalidSources() throws IOException {
        Files.createDirectories(root.resolve("dst"));
        file("outside.txt", "x");
        Path outsideParent = root.getParent();

        for (String source : List.of("missing.txt", "../outside.txt", "", "   ")) {
            assertEquals(WorkspaceFileOps.Error.INVALID_SOURCE,
                WorkspaceFileOps.copy(root, List.of(source), "dst").error(), "source=" + source);
        }
        WorkspaceFileOps.Result parentEscape = WorkspaceFileOps.copy(
            root, List.of(root.relativize(outsideParent).toString()), "dst");
        assertEquals(WorkspaceFileOps.Error.INVALID_SOURCE, parentEscape.error());
        assertEquals(WorkspaceFileOps.Error.INVALID_SOURCE,
            WorkspaceFileOps.copy(root, List.of("."), "dst").error(), "工作区根不能作为源");
    }

    /** 目标目录不存在、是文件或越出工作区时拒绝。 */
    @Test
    void rejectsInvalidTargets() throws IOException {
        file("notes.txt", "hello");
        file("plain.txt", "x");

        assertEquals(WorkspaceFileOps.Error.INVALID_TARGET,
            WorkspaceFileOps.copy(root, List.of("notes.txt"), "missing-dir").error());
        assertEquals(WorkspaceFileOps.Error.INVALID_TARGET,
            WorkspaceFileOps.copy(root, List.of("notes.txt"), "plain.txt").error());
        assertEquals(WorkspaceFileOps.Error.INVALID_TARGET,
            WorkspaceFileOps.copy(root, List.of("notes.txt"), "../escape").error());
        assertFalse(Files.exists(root.resolve("notes (2).txt")), "校验失败不应执行任何复制");
    }

    /** 多选源逐个落盘，结果按顺序返回相对路径。 */
    @Test
    void copiesMultipleSources() throws IOException {
        file("a.txt", "a");
        file("b.txt", "b");
        Files.createDirectories(root.resolve("dst"));

        WorkspaceFileOps.Result result =
            WorkspaceFileOps.copy(root, List.of("a.txt", "b.txt"), "dst");

        assertTrue(result.ok());
        assertEquals(List.of("dst/a.txt", "dst/b.txt"), result.paths());
        assertEquals("a", Files.readString(root.resolve("dst/a.txt")));
        assertEquals("b", Files.readString(root.resolve("dst/b.txt")));
    }

    /** WorkspaceService 委托门面：复制与移动都能经由服务调用完成。 */
    @Test
    void workspaceServiceDelegatesCopyAndMove() throws IOException {
        file("a.txt", "a");
        Files.createDirectories(root.resolve("dst"));
        WorkspaceService service = new WorkspaceService();

        WorkspaceFileOps.Result copied = service.copyPaths(root, List.of("a.txt"), "dst");
        WorkspaceFileOps.Result moved = service.movePaths(root, List.of("dst/a.txt"), "");

        assertTrue(copied.ok());
        assertTrue(moved.ok());
        assertEquals(List.of("a (2).txt"), moved.paths());
        assertFalse(Files.exists(root.resolve("dst/a.txt")));
        assertEquals("a", Files.readString(root.resolve("a (2).txt")));
    }

    /** 重命名文件与文件夹：只在原目录内改名，内容保留。 */
    @Test
    void renameFileAndFolder() throws IOException {
        file("notes.txt", "hello");
        file("src/A.java", "class A {}");

        WorkspaceFileOps.Result fileRenamed = WorkspaceFileOps.rename(root, "notes.txt", "readme.md");
        WorkspaceFileOps.Result folderRenamed = WorkspaceFileOps.rename(root, "src", "lib");
        WorkspaceFileOps.Result nestedRenamed = WorkspaceFileOps.rename(root, "lib/A.java", "Main.java");

        assertTrue(fileRenamed.ok());
        assertEquals(List.of("readme.md"), fileRenamed.paths());
        assertFalse(Files.exists(root.resolve("notes.txt")));
        assertEquals("hello", Files.readString(root.resolve("readme.md")));
        assertTrue(folderRenamed.ok());
        assertEquals(List.of("lib"), folderRenamed.paths());
        assertFalse(Files.exists(root.resolve("src")));
        assertTrue(nestedRenamed.ok());
        assertEquals(List.of("lib/Main.java"), nestedRenamed.paths());
        assertEquals("class A {}", Files.readString(root.resolve("lib/Main.java")));
    }

    /** 同名重命名视为无操作成功；目标已存在时拒绝且不覆盖。 */
    @Test
    void renameRejectsTakenNameAndAllowsSameName() throws IOException {
        file("a.txt", "a");
        file("b.txt", "b");
        file("dir/keep.txt", "k");

        WorkspaceFileOps.Result same = WorkspaceFileOps.rename(root, "a.txt", "a.txt");
        assertTrue(same.ok());
        assertEquals(List.of("a.txt"), same.paths());
        assertEquals("a", Files.readString(root.resolve("a.txt")));

        WorkspaceFileOps.Result taken = WorkspaceFileOps.rename(root, "a.txt", "b.txt");
        assertEquals(WorkspaceFileOps.Error.NAME_TAKEN, taken.error());
        assertEquals("a", Files.readString(root.resolve("a.txt")), "重名时源文件保持不变");
        assertEquals("b", Files.readString(root.resolve("b.txt")), "重名时已有文件不被覆盖");

        WorkspaceFileOps.Result folder = WorkspaceFileOps.rename(root, "dir", "a.txt");
        assertEquals(WorkspaceFileOps.Error.NAME_TAKEN, folder.error());
    }

    /** 非法名称、越界或缺失的源被拒绝。 */
    @Test
    void renameRejectsInvalidNamesAndSources() throws IOException {
        file("a.txt", "a");
        for (String name : List.of("", "  ", ".", "..", "a/b", "a\\b", "bad:name",
                "trail.", "trail ", "CON", "con.txt", "COM1")) {
            assertEquals(WorkspaceFileOps.Error.INVALID_NAME,
                WorkspaceFileOps.rename(root, "a.txt", name).error(), "name=" + name);
        }
        assertEquals(WorkspaceFileOps.Error.INVALID_SOURCE,
            WorkspaceFileOps.rename(root, "missing.txt", "x.txt").error());
        assertEquals(WorkspaceFileOps.Error.INVALID_SOURCE,
            WorkspaceFileOps.rename(root, "../a.txt", "x.txt").error());
        assertEquals(WorkspaceFileOps.Error.INVALID_SOURCE,
            WorkspaceFileOps.rename(root, "", "x.txt").error());
        assertTrue(Files.exists(root.resolve("a.txt")), "被拒绝的重命名不应改动磁盘");
    }

    /** 名称校验：常规名、中文名与隐藏文件合法；空、超长、非法字符与保留设备名被拒。 */
    @Test
    void validatesEntryNames() {
        assertTrue(WorkspaceFileOps.isValidName("notes.txt"));
        assertTrue(WorkspaceFileOps.isValidName("笔记.md"));
        assertTrue(WorkspaceFileOps.isValidName(".gitignore"));
        assertTrue(WorkspaceFileOps.isValidName("console.txt"), "仅整段为保留名才拒绝");
        assertFalse(WorkspaceFileOps.isValidName(null));
        assertFalse(WorkspaceFileOps.isValidName(""));
        assertFalse(WorkspaceFileOps.isValidName("x".repeat(256)));
        assertFalse(WorkspaceFileOps.isValidName("con.txt"));
        assertFalse(WorkspaceFileOps.isValidName("LPT9"));
        assertFalse(WorkspaceFileOps.isValidName("a*b"));
    }

    /** 绝对路径来源（系统剪贴板）：外部文件与文件夹可复制进工作区，重名自动编号。 */
    @Test
    void copiesExternalAbsoluteSources() throws IOException {
        Path outside = Files.createTempDirectory("fable-ext");
        try {
            Files.writeString(outside.resolve("ext.txt"), "outside");
            Files.createDirectories(outside.resolve("pkg/sub"));
            Files.writeString(outside.resolve("pkg/sub/Inner.java"), "class Inner {}");

            WorkspaceFileOps.Result first =
                WorkspaceFileOps.copy(root, List.of(outside.resolve("ext.txt").toString()), "");
            WorkspaceFileOps.Result second =
                WorkspaceFileOps.copy(root, List.of(outside.resolve("ext.txt").toString()), "");
            WorkspaceFileOps.Result folder =
                WorkspaceFileOps.copy(root, List.of(outside.resolve("pkg").toString()), "");

            assertTrue(first.ok());
            assertEquals(List.of("ext.txt"), first.paths());
            assertEquals("outside", Files.readString(root.resolve("ext.txt")));
            assertTrue(Files.exists(outside.resolve("ext.txt")), "外部源文件应保留");
            assertTrue(second.ok());
            assertEquals(List.of("ext (2).txt"), second.paths());
            assertTrue(folder.ok());
            assertEquals(List.of("pkg"), folder.paths());
            assertEquals("class Inner {}", Files.readString(root.resolve("pkg/sub/Inner.java")));
            assertEquals(WorkspaceFileOps.Error.INVALID_SOURCE,
                WorkspaceFileOps.copy(root, List.of(outside.resolve("nope.txt").toString()), "").error());
        } finally {
            deleteRecursively(outside);
        }
    }

    /** WorkspaceService 委托门面：重命名可经由服务调用完成。 */
    @Test
    void workspaceServiceDelegatesRename() throws IOException {
        file("a.txt", "a");
        WorkspaceService service = new WorkspaceService();

        WorkspaceFileOps.Result renamed = service.renamePath(root, "a.txt", "b.txt");

        assertTrue(renamed.ok());
        assertEquals(List.of("b.txt"), renamed.paths());
        assertEquals("a", Files.readString(root.resolve("b.txt")));
    }

    /** 删除文件：移除源文件，同级其它文件不受影响，返回被删条目的相对路径。 */
    @Test
    void deletesFile() throws IOException {
        file("a.txt", "a");
        file("keep.txt", "keep");

        WorkspaceFileOps.Result result = WorkspaceFileOps.delete(root, "a.txt");

        assertTrue(result.ok());
        assertEquals(WorkspaceFileOps.Error.NONE, result.error());
        assertEquals(List.of("a.txt"), result.paths());
        assertFalse(Files.exists(root.resolve("a.txt")));
        assertEquals("keep", Files.readString(root.resolve("keep.txt")), "同级其它文件应保留");
    }

    /** 删除文件夹：递归删除子目录与文件，文件夹本身消失。 */
    @Test
    void deletesFolderRecursively() throws IOException {
        file("src/A.java", "class A {}");
        file("src/lib/Util.java", "class Util {}");
        file("other.txt", "other");

        WorkspaceFileOps.Result result = WorkspaceFileOps.delete(root, "src");

        assertTrue(result.ok());
        assertEquals(List.of("src"), result.paths());
        assertFalse(Files.exists(root.resolve("src")), "整个文件夹应被删除");
        assertEquals("other", Files.readString(root.resolve("other.txt")), "外部文件应保留");
    }

    /** 删除拒绝工作区根、越界路径与不存在的条目，磁盘保持不变。 */
    @Test
    void deleteRejectsInvalidSources() throws IOException {
        file("a.txt", "a");

        assertEquals(WorkspaceFileOps.Error.INVALID_SOURCE,
            WorkspaceFileOps.delete(root, "").error());
        assertEquals(WorkspaceFileOps.Error.INVALID_SOURCE,
            WorkspaceFileOps.delete(root, ".").error());
        assertEquals(WorkspaceFileOps.Error.INVALID_SOURCE,
            WorkspaceFileOps.delete(root, "../outside.txt").error());
        assertEquals(WorkspaceFileOps.Error.INVALID_SOURCE,
            WorkspaceFileOps.delete(root, "missing.txt").error());
        assertTrue(Files.exists(root.resolve("a.txt")), "被拒绝的删除不应改动磁盘");
    }

    /** WorkspaceService 委托门面：删除可经由服务调用完成并清空目录缓存。 */
    @Test
    void workspaceServiceDelegatesDelete() throws IOException {
        file("a.txt", "a");
        WorkspaceService service = new WorkspaceService();

        WorkspaceFileOps.Result deleted = service.deletePath(root, "a.txt");

        assertTrue(deleted.ok());
        assertEquals(List.of("a.txt"), deleted.paths());
        assertFalse(Files.exists(root.resolve("a.txt")));
    }

    /** 新建空文件：落到指定目录，内容为空，返回相对路径。 */
    @Test
    void createsEmptyFileInTargetDirectory() throws IOException {
        Files.createDirectories(root.resolve("src"));

        WorkspaceFileOps.Result rootFile = WorkspaceFileOps.create(root, "", "notes.txt", false);
        WorkspaceFileOps.Result nested = WorkspaceFileOps.create(root, "src", "Main.java", false);

        assertTrue(rootFile.ok());
        assertEquals(List.of("notes.txt"), rootFile.paths());
        assertEquals("", Files.readString(root.resolve("notes.txt")), "新建文件应为空文件");
        assertTrue(nested.ok());
        assertEquals(List.of("src/Main.java"), nested.paths());
        assertTrue(Files.isRegularFile(root.resolve("src/Main.java")));
        assertFalse(Files.isDirectory(root.resolve("src/Main.java")));
    }

    /** 新建文件夹：工作区根与子目录均可，不创建多余文件。 */
    @Test
    void createsEmptyFolderInTargetDirectory() throws IOException {
        Files.createDirectories(root.resolve("src"));

        WorkspaceFileOps.Result rootDir = WorkspaceFileOps.create(root, "", "docs", true);
        WorkspaceFileOps.Result nested = WorkspaceFileOps.create(root, "src", "lib", true);

        assertTrue(rootDir.ok());
        assertEquals(List.of("docs"), rootDir.paths());
        assertTrue(Files.isDirectory(root.resolve("docs")));
        assertTrue(nested.ok());
        assertEquals(List.of("src/lib"), nested.paths());
        assertTrue(Files.isDirectory(root.resolve("src/lib")));
        try (var entries = Files.list(root.resolve("src/lib"))) {
            assertEquals(0, entries.count(), "新建文件夹应为空");
        }
    }

    /** 新建拒绝非法名称、同名冲突、非法目标目录与越界目标目录，不覆盖已有条目。 */
    @Test
    void createRejectsTakenNamesInvalidNamesAndTargets() throws IOException {
        Files.createDirectories(root.resolve("src"));
        file("notes.txt", "keep");

        assertEquals(WorkspaceFileOps.Error.NAME_TAKEN,
            WorkspaceFileOps.create(root, "", "notes.txt", false).error());
        assertEquals(WorkspaceFileOps.Error.NAME_TAKEN,
            WorkspaceFileOps.create(root, "", "src", true).error());
        assertTrue(WorkspaceFileOps.create(root, "src", "lib", true).ok());
        assertEquals(WorkspaceFileOps.Error.NAME_TAKEN,
            WorkspaceFileOps.create(root, "src", "lib", true).error());
        assertEquals(WorkspaceFileOps.Error.INVALID_NAME,
            WorkspaceFileOps.create(root, "", "../escape.txt", false).error());
        assertEquals(WorkspaceFileOps.Error.INVALID_NAME,
            WorkspaceFileOps.create(root, "", "bad:name", true).error());
        assertEquals(WorkspaceFileOps.Error.INVALID_TARGET,
            WorkspaceFileOps.create(root, "missing", "x.txt", false).error());
        assertEquals(WorkspaceFileOps.Error.INVALID_TARGET,
            WorkspaceFileOps.create(root, "notes.txt", "x.txt", false).error());
        assertEquals(WorkspaceFileOps.Error.INVALID_TARGET,
            WorkspaceFileOps.create(root, "../outside", "x.txt", false).error());
        assertEquals("keep", Files.readString(root.resolve("notes.txt")), "同名冲突不应覆盖已有文件");
    }

    /** WorkspaceService 委托门面：新建文件 / 文件夹可经由服务调用完成。 */
    @Test
    void workspaceServiceDelegatesCreate() throws IOException {
        Files.createDirectories(root.resolve("src"));
        WorkspaceService service = new WorkspaceService();

        WorkspaceFileOps.Result file = service.createPath(root, "src", "New.java", false);
        WorkspaceFileOps.Result folder = service.createPath(root, "", "assets", true);

        assertTrue(file.ok());
        assertEquals(List.of("src/New.java"), file.paths());
        assertTrue(Files.exists(root.resolve("src/New.java")));
        assertTrue(folder.ok());
        assertEquals(List.of("assets"), folder.paths());
        assertTrue(Files.isDirectory(root.resolve("assets")));
    }

    /** 在临时工作区里写一个文件（自动建父目录）。 */
    private Path file(String relative, String content) throws IOException {
        Path path = root.resolve(relative);
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
        return path;
    }

    /** 删除测试用外部目录。 */
    private static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) {
            return;
        }
        try (var stream = Files.walk(dir)) {
            for (Path path : stream.sorted(java.util.Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }
}