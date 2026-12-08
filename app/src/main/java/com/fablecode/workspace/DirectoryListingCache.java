package com.fablecode.workspace;

import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 目录列举结果的 mtime 缓存。
 *
 * <p>
 * 周期刷新会重复列每个已加载目录，内容没变也至少一次目录句柄 + 每个直接子项一次 stat。
 * NTFS 在子项新增 / 删除 / 改名时会更新目录 mtime，因此 mtime 未变就可以直接复用上次
 * 列举结果，把「打开目录 + 逐项 stat」压成一次 `getLastModifiedTime`。
 * </p>
 *
 * <p>
 * 只在 mtime 可读时使用：列出前后 mtime 不等（目录正在被改动）不写缓存，避免把旧内容
 * 记到新时间戳上。FAT 之类 mtime 粒度较粗的文件系统（2 秒）在同一时间戳内增删仍可能漏判，
 * 因此手动刷新走 {@code fresh} 路径绕过缓存。
 * </p>
 */
final class DirectoryListingCache {

    private final Map<Path, Entry> entries = new HashMap<>();

    /** 一条缓存：目录 mtime + 当时列出的直接子项。 */
    private record Entry(FileTime mtime, WorkspaceService.DirectoryListing listing) {
    }

    /** 查缓存；mtime 不一致或没记录时返回 {@code null}。 */
    synchronized WorkspaceService.DirectoryListing lookup(Path dir, FileTime mtime) {
        Entry entry = entries.get(dir);
        return entry != null && entry.mtime().equals(mtime) ? entry.listing() : null;
    }

    /** 记录一次列举结果。 */
    synchronized void store(Path dir, FileTime mtime, WorkspaceService.DirectoryListing listing) {
        entries.put(dir, new Entry(mtime, listing));
    }

    /** 清空缓存（切项目时调用，避免旧工作区的条目常驻）。 */
    synchronized void clear() {
        entries.clear();
    }

    /** 当前缓存条目数（测试断言用）。 */
    synchronized int size() {
        return entries.size();
    }
}
