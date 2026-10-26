package com.fablecode.logging;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * 日志目录清理：保留期与总量上限。
 *
 * <p>在日志子系统启动时执行；删除失败不阻塞启动。</p>
 */
final class LogStorageCleaner {

    /** 工具类禁止实例化。 */
    private LogStorageCleaner() {
    }

    /**
     * 清理超过保留期或目录总量上限的日志文件。
     *
     * @param directory 日志目录
     * @param config    日志配置
     */
    static void cleanup(Path directory, LogConfig config) {
        if (directory == null || !Files.isDirectory(directory)) {
            return;
        }
        long cutoff = System.currentTimeMillis() - (long) config.retainDays() * 24L * 60L * 60L * 1000L;
        try {
            List<Path> files = listLogFiles(directory);
            for (Path file : files) {
                if (lastModified(file) < cutoff) {
                    Files.deleteIfExists(file);
                }
            }
            List<Path> remaining = listLogFiles(directory);
            long total = remaining.stream().mapToLong(LogStorageCleaner::sizeOf).sum();
            if (total <= config.maxTotalBytes()) {
                return;
            }
            List<Path> oldestFirst = remaining.stream()
                    .sorted(Comparator.comparingLong(LogStorageCleaner::lastModified))
                    .toList();
            for (Path file : oldestFirst) {
                if (total <= config.maxTotalBytes()) {
                    return;
                }
                long size = sizeOf(file);
                Files.deleteIfExists(file);
                total -= size;
            }
        } catch (IOException ignored) {
            // 清理失败不阻塞日志子系统启动
        }
    }

    /**
     * 列出日志文件。
     *
     * @param directory 目录
     * @return 日志文件列表
     * @throws IOException 列出失败
     */
    private static List<Path> listLogFiles(Path directory) throws IOException {
        try (Stream<Path> stream = Files.list(directory)) {
            return stream.filter(Files::isRegularFile)
                    .filter(LogStorageCleaner::isLogFile)
                    .toList();
        }
    }

    /**
     * 判断是否为日志文件。
     *
     * @param file 文件
     * @return 日志文件为 {@code true}
     */
    private static boolean isLogFile(Path file) {
        String name = file.getFileName().toString();
        return name.endsWith(".log") || name.contains(".log.");
    }

    /**
     * 获取文件大小。
     *
     * @param file 文件
     * @return 字节数；失败返回 0
     */
    private static long sizeOf(Path file) {
        try {
            return Files.size(file);
        } catch (IOException e) {
            return 0L;
        }
    }

    /**
     * 获取最后修改时间。
     *
     * @param file 文件
     * @return 毫秒时间戳；失败返回 0
     */
    private static long lastModified(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (IOException e) {
            return 0L;
        }
    }
}
