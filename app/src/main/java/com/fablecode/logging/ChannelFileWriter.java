package com.fablecode.logging;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * 单通道日志文件写入器。
 *
 * <p>负责按日切分、按大小滚动、保留期清理与 stderr 总量上限。所有 IO 只在日志 writer
 * 线程或同步降级路径中执行。</p>
 */
final class ChannelFileWriter implements AutoCloseable {

    /** 日志目录。 */
    private final Path directory;

    /** 文件名前缀，如 {@code app}、{@code agent-stderr}。 */
    private final String prefix;

    /** 是否按日期切分；{@code error.log} 不按日切分。 */
    private final boolean dated;

    /** 单文件滚动字节阈值。 */
    private final long maxFileBytes;

    /** 单通道滚动文件数。 */
    private final int maxRollFiles;

    /** 保留天数。 */
    private final int retainDays;

    /** 单通道总量上限；0 表示不额外限制。 */
    private final long maxChannelBytes;

    /** 本地时区。 */
    private final ZoneId zoneId;

    /** 当前文件日期。 */
    private LocalDate currentDate;

    /** 当前文件路径。 */
    private Path currentFile;

    /** 当前文件写入器。 */
    private BufferedWriter writer;

    /** 当前文件大小。 */
    private long currentSize;

    /** 是否可写；创建/写入失败后降级。 */
    private boolean available = true;

    /** 因降级丢弃的字节数。 */
    private long suppressedBytes;

    /** 首次降级后的重试间隔（纳秒）。 */
    private static final long INITIAL_RETRY_NANOS = 1_000_000_000L;

    /** 降级重试的最大退避间隔（纳秒）。 */
    private static final long MAX_RETRY_NANOS = 30_000_000_000L;

    /** 当前退避间隔（纳秒）。 */
    private long retryDelayNanos = INITIAL_RETRY_NANOS;

    /** 下次允许尝试恢复的时间（纳秒）。 */
    private long degradedUntilNanos;

    /**
     * 创建通道文件写入器。
     *
     * @param directory       日志目录
     * @param prefix          文件名前缀
     * @param dated           是否按日期切分
     * @param maxFileBytes    单文件滚动字节阈值
     * @param maxRollFiles    滚动文件数
     * @param retainDays      保留天数
     * @param maxChannelBytes 单通道总量上限；0 表示不限制
     */
    ChannelFileWriter(Path directory, String prefix, boolean dated, long maxFileBytes,
                      int maxRollFiles, int retainDays, long maxChannelBytes) {
        this.directory = directory;
        this.prefix = prefix;
        this.dated = dated;
        this.maxFileBytes = Math.max(1L, maxFileBytes);
        this.maxRollFiles = Math.max(0, maxRollFiles);
        this.retainDays = Math.max(1, retainDays);
        this.maxChannelBytes = Math.max(0L, maxChannelBytes);
        this.zoneId = ZoneId.systemDefault();
    }

    /**
     * 为通道创建写入器。
     *
     * @param channel 日志通道
     * @param config  日志配置
     * @return 写入器
     */
    static ChannelFileWriter forChannel(LogChannel channel, LogConfig config) {
        boolean dated = channel != LogChannel.ERROR;
        String prefix = switch (channel) {
            case APP -> "app";
            case ACP -> "acp";
            case AGENT_STDERR -> "agent-stderr";
            case PROCESS -> "process";
            case GIT -> "git";
            case ERROR -> "error";
        };
        long channelLimit = channel == LogChannel.AGENT_STDERR ? config.stderrMaxBytes() : 0L;
        return new ChannelFileWriter(config.logDirectory(), prefix, dated,
                config.maxFileBytes(), config.maxRollFiles(), config.retainDays(), channelLimit);
    }

    /**
     * 写入一条已格式化的日志。
     *
     * @param event     日志事件
     * @param formatted 已格式化并脱敏的文本
     */
    synchronized void write(LogEvent event, String formatted) {
        if (formatted == null || formatted.isEmpty()) {
            return;
        }
        if (!available) {
            if (System.nanoTime() < degradedUntilNanos) {
                suppressedBytes += bytesOf(formatted);
                return;
            }
            // 退避到期后尝试恢复：后续 ensureOpen 失败会重新进入降级。
            available = true;
        }
        LocalDate date = event.timestamp().atZone(zoneId).toLocalDate();
        try {
            ensureOpen(date);
            long bytes = formatted.getBytes(StandardCharsets.UTF_8).length;
            if (currentSize > 0 && currentSize + bytes > maxFileBytes) {
                rollBySize();
            }
            writer.write(formatted);
            currentSize += bytes;
            retryDelayNanos = INITIAL_RETRY_NANOS;
            degradedUntilNanos = 0L;
        } catch (IOException e) {
            degrade(bytesOf(formatted));
        }
    }

    /**
     * 刷新缓冲区。
     */
    synchronized void flush() {
        if (writer == null) {
            return;
        }
        try {
            writer.flush();
        } catch (IOException e) {
            degrade(0L);
        }
    }

    /**
     * 关闭当前文件。
     */
    @Override
    public synchronized void close() {
        closeWriter();
    }

    /**
     * 是否仍可写。
     *
     * @return 可写为 {@code true}
     */
    synchronized boolean isAvailable() {
        return available;
    }

    /**
     * 降级丢弃的字节数。
     *
     * @return 字节数
     */
    synchronized long suppressedBytes() {
        return suppressedBytes;
    }

    /**
     * 当前正在写入的文件；尚未打开时返回 {@code null}。
     *
     * @return 当前文件绝对路径
     */
    synchronized Path activeFile() {
        return currentFile == null ? null : currentFile.toAbsolutePath().normalize();
    }

    /**
     * 确保当前文件已打开且日期匹配。
     *
     * @param date 事件日期
     * @throws IOException 打开失败
     */
    private void ensureOpen(LocalDate date) throws IOException {
        if (writer == null) {
            open(date);
            return;
        }
        if (dated && !date.equals(currentDate)) {
            closeWriter();
            open(date);
        }
    }

    /**
     * 打开指定日期的文件。
     *
     * @param date 日期
     * @throws IOException 打开失败
     */
    private void open(LocalDate date) throws IOException {
        Files.createDirectories(directory);
        currentDate = date;
        currentFile = directory.resolve(fileName(date));
        writer = Files.newBufferedWriter(currentFile, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        currentSize = Files.size(currentFile);
        cleanupOldFiles();
        enforceChannelLimit();
    }

    /**
     * 按大小滚动当前文件。
     *
     * @throws IOException 滚动失败
     */
    private void rollBySize() throws IOException {
        closeWriter();
        if (maxRollFiles > 0) {
            Files.deleteIfExists(rollPath(maxRollFiles));
            for (int index = maxRollFiles - 1; index >= 1; index--) {
                Path from = rollPath(index);
                if (Files.exists(from)) {
                    Files.move(from, rollPath(index + 1), StandardCopyOption.REPLACE_EXISTING);
                }
            }
            if (Files.exists(currentFile)) {
                Files.move(currentFile, rollPath(1), StandardCopyOption.REPLACE_EXISTING);
            }
        } else {
            Files.deleteIfExists(currentFile);
        }
        open(currentDate);
    }

    /**
     * 清理超过保留期或通道总量上限的旧文件。
     */
    private void cleanupOldFiles() {
        long cutoff = System.currentTimeMillis() - (long) retainDays * 24L * 60L * 60L * 1000L;
        try (Stream<Path> stream = Files.list(directory)) {
            List<Path> files = stream.filter(Files::isRegularFile)
                    .filter(this::belongsToChannel)
                    .toList();
            for (Path file : files) {
                if (!file.equals(currentFile) && lastModified(file) < cutoff) {
                    Files.deleteIfExists(file);
                }
            }
            trimToChannelLimit(files);
        } catch (IOException ignored) {
            // 清理失败不影响主写入路径
        }
    }

    /**
     * 按通道总量上限删除最旧文件。
     *
     * @param files 候选文件
     */
    private void trimToChannelLimit(List<Path> files) {
        if (maxChannelBytes <= 0) {
            return;
        }
        List<Path> sorted = files.stream()
                .filter(file -> !file.equals(currentFile))
                .sorted(Comparator.comparingLong(this::lastModified))
                .toList();
        long total = files.stream().mapToLong(this::sizeOf).sum();
        for (Path file : sorted) {
            if (total <= maxChannelBytes) {
                return;
            }
            long size = sizeOf(file);
            try {
                Files.deleteIfExists(file);
                total -= size;
            } catch (IOException ignored) {
                return;
            }
        }
    }

    /**
     * 滚动后再次检查通道总量。
     */
    private void enforceChannelLimit() {
        if (maxChannelBytes <= 0) {
            return;
        }
        try (Stream<Path> stream = Files.list(directory)) {
            trimToChannelLimit(stream.filter(Files::isRegularFile)
                    .filter(this::belongsToChannel)
                    .toList());
        } catch (IOException ignored) {
            // 忽略清理失败
        }
    }

    /**
     * 判断文件是否属于当前通道。
     *
     * @param file 文件
     * @return 属于当前通道为 {@code true}
     */
    private boolean belongsToChannel(Path file) {
        String name = file.getFileName().toString();
        if (dated) {
            return name.startsWith(prefix + "-");
        }
        return name.equals(prefix + ".log") || name.startsWith(prefix + ".log.");
    }

    /**
     * 生成文件名。
     *
     * @param date 日期
     * @return 文件名
     */
    private String fileName(LocalDate date) {
        return dated ? prefix + "-" + date + ".log" : prefix + ".log";
    }

    /**
     * 生成滚动文件路径。
     *
     * @param index 滚动序号
     * @return 路径
     */
    private Path rollPath(int index) {
        return currentFile.resolveSibling(currentFile.getFileName() + "." + index);
    }

    /**
     * 关闭当前写入器。
     */
    private void closeWriter() {
        if (writer == null) {
            return;
        }
        try {
            writer.flush();
            writer.close();
        } catch (IOException ignored) {
            // 关闭失败不再抛给调用方
        } finally {
            writer = null;
        }
    }

    /**
     * 标记不可写并累计丢弃字节。
     *
     * @param bytes 丢弃字节数
     */
    private void degrade(long bytes) {
        available = false;
        suppressedBytes += Math.max(0L, bytes);
        degradedUntilNanos = System.nanoTime() + retryDelayNanos;
        retryDelayNanos = Math.min(MAX_RETRY_NANOS, retryDelayNanos * 2L);
        closeWriter();
    }

    /**
     * 获取文件大小。
     *
     * @param file 文件
     * @return 字节数；失败返回 0
     */
    private long sizeOf(Path file) {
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
    private long lastModified(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (IOException e) {
            return 0L;
        }
    }

    /**
     * 计算文本 UTF-8 字节数。
     *
     * @param text 文本
     * @return 字节数
     */
    private static long bytesOf(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }
}
