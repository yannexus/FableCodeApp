package com.fablecode.logging;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日志目录清理：按总量淘汰最旧文件，并保护当前打开的文件。
 */
class LogStorageCleanerTest {

    /**
     * 超过目录总量上限时删除最旧的非活动文件，跳过活动文件。
     *
     * @throws IOException 测试文件操作失败
     */
    @Test
    void trimsOldestAndSkipsActiveFiles() throws IOException {
        Path directory = Files.createTempDirectory("fablecode-cleaner-");
        try {
            LogConfig defaults = LogConfig.defaults(directory);
            LogConfig config = new LogConfig(directory, defaults.level(), defaults.acpProtocolLevel(),
                    defaults.logAcpPayload(), defaults.maxPayloadLogKb(), defaults.logUserContent(),
                    defaults.jsonLines(), defaults.maxFileSizeMb(), defaults.maxRollFiles(),
                    defaults.retainDays(), 1, defaults.queueCapacity(), defaults.uiBufferLines(),
                    defaults.stderrMaxTotalMb());

            Path oldestActive = writeFile(directory.resolve("app-2026-12-20.log"), 400);
            Path middle = writeFile(directory.resolve("app-2026-12-21.log"), 400);
            Path newest = writeFile(directory.resolve("app-2026-12-22.log"), 400);
            long now = System.currentTimeMillis();
            Files.setLastModifiedTime(oldestActive, FileTime.fromMillis(now - 3_000L));
            Files.setLastModifiedTime(middle, FileTime.fromMillis(now - 2_000L));
            Files.setLastModifiedTime(newest, FileTime.fromMillis(now - 1_000L));

            LogStorageCleaner.cleanup(directory, config, Set.of(oldestActive));

            assertTrue(Files.exists(oldestActive), "正在写入的文件不能被清理");
            assertFalse(Files.exists(middle), "总量超限时应删除最旧的非活动文件");
            assertTrue(Files.exists(newest), "删除一个文件后总量回到上限内，不应继续删除");
            assertEquals(2L, listLogFiles(directory).size());
        } finally {
            deleteRecursively(directory);
        }
    }

    /** 创建指定 KB 大小的测试日志文件。 */
    private static Path writeFile(Path file, int kb) throws IOException {
        Files.write(file, new byte[kb * 1024]);
        return file;
    }

    /** 列出目录中的日志文件。 */
    private static List<Path> listLogFiles(Path directory) throws IOException {
        try (Stream<Path> stream = Files.list(directory)) {
            return stream.collect(Collectors.toList());
        }
    }

    /** 递归删除临时目录。 */
    private static void deleteRecursively(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            return;
        }
        try (Stream<Path> stream = Files.walk(directory)) {
            List<Path> paths = stream.sorted((left, right) -> right.compareTo(left))
                    .collect(Collectors.toList());
            for (Path path : paths) {
                Files.deleteIfExists(path);
            }
        }
    }
}