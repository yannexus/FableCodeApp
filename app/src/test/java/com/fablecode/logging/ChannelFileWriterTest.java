package com.fablecode.logging;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 通道文件写入器的滚动与按日切分测试。
 */
class ChannelFileWriterTest {

    /**
     * 超过单文件阈值时滚动为 {@code .1}。
     *
     * @throws IOException 文件操作失败
     */
    @Test
    void rollsFileWhenSizeExceeded() throws IOException {
        Path directory = Files.createTempDirectory("fablecode-roll-");
        try {
            ChannelFileWriter writer = new ChannelFileWriter(directory, "app", true, 40L, 2, 7, 0L);
            LogEvent event = event(Instant.now());
            writer.write(event, "0123456789012345678901234567890\n");
            writer.write(event, "abcdefghijabcdefghijabcdefghij\n");
            writer.flush();
            writer.close();

            List<String> names = listNames(directory);
            assertTrue(names.stream().anyMatch(name -> name.startsWith("app-") && name.endsWith(".log")), names.toString());
            assertTrue(names.stream().anyMatch(name -> name.endsWith(".log.1")), names.toString());
        } finally {
            deleteRecursively(directory);
        }
    }

    /**
     * 跨日期写入时生成两个按日文件。
     *
     * @throws IOException 文件操作失败
     */
    @Test
    void splitsFilesByDate() throws IOException {
        Path directory = Files.createTempDirectory("fablecode-date-");
        try {
            ChannelFileWriter writer = new ChannelFileWriter(directory, "app", true, 1024L, 5, 7, 0L);
            writer.write(event(Instant.now().minus(1, ChronoUnit.DAYS)), "yesterday\n");
            writer.write(event(Instant.now()), "today\n");
            writer.flush();
            writer.close();

            long fileCount = listNames(directory).stream()
                    .filter(name -> name.startsWith("app-") && name.endsWith(".log"))
                    .count();
            assertEquals(2L, fileCount);
        } finally {
            deleteRecursively(directory);
        }
    }

    /**
     * 写入失败进入降级后，退避到期会自动尝试恢复，不会永久丢弃日志。
     *
     * @throws Exception 测试操作失败
     */
    @Test
    void recoversFromTemporaryWriteFailure() throws Exception {
        Path directory = Files.createTempDirectory("fablecode-recover-");
        try {
            Instant now = Instant.now();
            LocalDate date = now.atZone(ZoneId.systemDefault()).toLocalDate();
            Path blocked = directory.resolve("app-" + date + ".log");
            Files.createDirectory(blocked);
            ChannelFileWriter writer = new ChannelFileWriter(directory, "app", true, 1024L, 5, 7, 0L);
            LogEvent event = event(now);

            writer.write(event, "blocked\n");
            assertFalse(writer.isAvailable(), "目录占位导致打开失败后应进入降级");
            assertTrue(writer.suppressedBytes() > 0L);

            Files.delete(blocked);
            Thread.sleep(1_200L);
            writer.write(event, "recovered\n");
            assertTrue(writer.isAvailable(), "退避到期后应恢复写入");
            writer.flush();
            writer.close();

            String content = Files.readString(blocked);
            assertTrue(content.contains("recovered"), content);
        } finally {
            deleteRecursively(directory);
        }
    }

    /**
     * 构造测试日志事件。
     *
     * @param timestamp 时间
     * @return 日志事件
     */
    private static LogEvent event(Instant timestamp) {
        return new LogEvent(timestamp, LogLevel.INFO, LogChannel.APP, "test", "test.logger", "message", null);
    }

    /**
     * 列出目录中的文件名。
     *
     * @param directory 目录
     * @return 文件名列表
     * @throws IOException 列出失败
     */
    private static List<String> listNames(Path directory) throws IOException {
        try (Stream<Path> stream = Files.list(directory)) {
            return stream.map(path -> path.getFileName().toString()).collect(Collectors.toList());
        }
    }

    /**
     * 递归删除临时目录。
     *
     * @param directory 目录
     * @throws IOException 删除失败
     */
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
