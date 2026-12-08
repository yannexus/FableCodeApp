package com.fablecode.workspace;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 目录列举的 mtime 缓存：命中、失效、切换工作区清空。
 */
class WorkspaceDirectoryCacheTest {

    /** 固定的旧时间戳：远早于「刚改过」的判定窗口，保证缓存可命中。 */
    private static final FileTime SETTLED = FileTime.fromMillis(1_700_000_000_000L);

    /** 临时项目根。 */
    @TempDir
    Path root;

    /** 第一次列举会把结果写进缓存，第二次内容不变时原样返回。 */
    @Test
    void cachesSettledListingAndReturnsItAgain() throws IOException {
        Files.writeString(root.resolve("a.txt"), "a");
        Files.createDirectories(root.resolve("sub"));
        Files.setLastModifiedTime(root, SETTLED);

        WorkspaceService service = new WorkspaceService();
        WorkspaceService.DirectoryListing first = service.listDirectory(root, "");
        assertEquals(List.of("a.txt"), names(first));
        assertEquals(List.of("sub"), first.folders());
        assertEquals(1, service.cachedDirectoryCount());

        WorkspaceService.DirectoryListing second = service.listDirectory(root, "");
        assertEquals(first, second, "mtime 未变时应返回同一份结果");
        assertEquals(1, service.cachedDirectoryCount(), "重复列举不应重复缓存");
    }

    /** mtime 没变就命中缓存：即便磁盘上其实多了文件，也返回缓存（证明走的是缓存路径）。 */
    @Test
    void servesCachedListingWhenMtimeUnchanged() throws IOException {
        Files.writeString(root.resolve("a.txt"), "a");
        Files.setLastModifiedTime(root, SETTLED);

        WorkspaceService service = new WorkspaceService();
        assertEquals(List.of("a.txt"), names(service.listDirectory(root, "")));

        Files.writeString(root.resolve("b.txt"), "b");
        Files.setLastModifiedTime(root, SETTLED);
        assertEquals(List.of("a.txt"), names(service.listDirectory(root, "")),
            "mtime 未变时应命中缓存，而不是重新遍历");
    }

    /** mtime 变了就重新遍历，新文件必须出现。 */
    @Test
    void refreshesWhenMtimeChanges() throws IOException {
        Files.writeString(root.resolve("a.txt"), "a");
        Files.setLastModifiedTime(root, SETTLED);

        WorkspaceService service = new WorkspaceService();
        service.listDirectory(root, "");

        Files.writeString(root.resolve("b.txt"), "b");
        Files.setLastModifiedTime(root, FileTime.fromMillis(SETTLED.toMillis() + 1_000));

        assertEquals(List.of("a.txt", "b.txt"), names(service.listDirectory(root, "")),
            "目录时间变了必须重新列举");
        assertEquals(1, service.cachedDirectoryCount(), "同一目录仍只占一条缓存");
    }

    /** 刚变过的目录不信任缓存：同一时间片里的新增必须立刻可见。 */
    @Test
    void skipsCacheForFreshlyChangedDirectory() throws IOException {
        Files.writeString(root.resolve("a.txt"), "a");

        WorkspaceService service = new WorkspaceService();
        service.listDirectory(root, "");

        Files.writeString(root.resolve("b.txt"), "b");
        assertEquals(List.of("a.txt", "b.txt"), names(service.listDirectory(root, "")),
            "刚改过的目录不能返回旧缓存");
    }

    /** 切换项目根时清空缓存，旧仓库的条目不会常驻。 */
    @Test
    void clearsCacheWhenWorkspaceChanges() throws IOException {
        Path other = Files.createDirectories(root.resolve("other-root"));
        Files.writeString(other.resolve("x.txt"), "x");
        Files.setLastModifiedTime(other, SETTLED);
        Files.createDirectories(root.resolve("sub"));
        Files.setLastModifiedTime(root, SETTLED);

        WorkspaceService service = new WorkspaceService();
        service.listDirectory(root, "");
        assertEquals(1, service.cachedDirectoryCount());

        assertEquals(List.of("x.txt"), names(service.listDirectory(other, "")));
        assertEquals(1, service.cachedDirectoryCount(), "切换根目录后旧条目应被清掉");
    }

    /** 结果里的文件名。 */
    private static List<String> names(WorkspaceService.DirectoryListing listing) {
        return listing.files().stream().map(WorkspaceFile::path).toList();
    }
}