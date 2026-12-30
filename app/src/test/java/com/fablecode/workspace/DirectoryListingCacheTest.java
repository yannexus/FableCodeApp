package com.fablecode.workspace;

import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 目录列举缓存：有容量上限并按最近使用淘汰，mtime 变化时丢弃旧值。 */
class DirectoryListingCacheTest {

    /** 超过上限后最旧条目被淘汰，最近访问的条目保留。 */
    @Test
    void evictsLeastRecentlyUsedEntries() {
        DirectoryListingCache cache = new DirectoryListingCache();
        FileTime mtime = FileTime.fromMillis(1_000);
        WorkspaceService.DirectoryListing listing = WorkspaceService.DirectoryListing.empty();
        Path first = Path.of("dir-0");
        for (int i = 0; i < 300; i++) {
            Path dir = Path.of("dir-" + i);
            cache.store(dir, mtime, listing);
        }
        assertTrue(cache.size() <= 256, "缓存必须有容量上限");
        assertNull(cache.lookup(first, mtime), "最旧条目应被淘汰");
        Path newest = Path.of("dir-299");
        assertNotNull(cache.lookup(newest, mtime));
        assertEquals(listing, cache.lookup(newest, mtime));
    }

    /** mtime 变化时返回 null 并移除陈旧条目。 */
    @Test
    void staleMtimeDropsEntry() {
        DirectoryListingCache cache = new DirectoryListingCache();
        Path dir = Path.of("dir");
        FileTime old = FileTime.fromMillis(1_000);
        cache.store(dir, old, WorkspaceService.DirectoryListing.empty());

        assertNull(cache.lookup(dir, FileTime.fromMillis(2_000)));
        assertEquals(0, cache.size());
    }
}
