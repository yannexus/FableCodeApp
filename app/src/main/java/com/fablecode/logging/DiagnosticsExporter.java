package com.fablecode.logging;

import com.fablecode.runtime.AppPaths;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 诊断包导出：把运行环境、脱敏后的设置与最近日志打成一个 zip。
 *
 * <p>遵循 {@code docs/DESIGN.md} §10.8：导出前对全部文本统一再过一遍 {@link LogRedactor}，
 * 不收录工作区源码文件，仅包含 {@code ~/.fablecode/data/logs} 下的日志文件与设置快照。</p>
 */
public final class DiagnosticsExporter {

    /** 单个日志文件纳入诊断包的最大字节数（超出时按尾部裁剪）。 */
    private static final long MAX_LOG_BYTES = 2L * 1024 * 1024;

    /** 诊断包最多纳入的日志文件数（按 mtime 取最新）。 */
    private static final int MAX_LOG_FILES = 20;

    /** 诊断包文件名时间戳格式。 */
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    /** 工具类禁止实例化。 */
    private DiagnosticsExporter() {
    }

    /**
     * 导出诊断包到指定 zip 路径。
     *
     * @param target 目标 zip 文件；父目录不存在时会创建
     * @return 写入的字节数
     * @throws IOException 写盘失败
     */
    public static long export(Path target) throws IOException {
        if (target == null) {
            throw new IOException("target is null");
        }
        Path parent = target.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(target))) {
            put(zip, "diagnostics.txt", redact(environmentInfo()));
            putSettings(zip);
            putLogs(zip);
            return Files.size(target);
        }
    }

    /** 默认诊断包文件名（带时间戳）。 */
    public static String suggestedFileName() {
        return "fablecode-diagnostics-" + LocalDateTime.now().format(STAMP) + ".zip";
    }

    /** 运行环境与日志状态摘要。 */
    private static String environmentInfo() {
        StringBuilder info = new StringBuilder();
        info.append("generated=").append(LocalDateTime.now()).append('\n');
        info.append("os=").append(System.getProperty("os.name")).append(' ');
        info.append(System.getProperty("os.version")).append(' ');
        info.append(System.getProperty("os.arch")).append('\n');
        info.append("java=").append(System.getProperty("java.version")).append('\n');
        info.append("locale=").append(Locale.getDefault().toLanguageTag()).append('\n');
        info.append("appRoot=").append(AppPaths.appRoot()).append('\n');
        info.append("logsWritable=").append(LogSystem.isWritable()).append('\n');
        info.append("droppedCount=").append(LogSystem.droppedCount()).append('\n');
        return info.toString();
    }

    /** 写入脱敏后的 settings.json（不直接复制原文件，避免漏脱敏）。 */
    private static void putSettings(ZipOutputStream zip) throws IOException {
        Path settings = AppPaths.settingsFile();
        if (settings == null || !Files.isRegularFile(settings)) {
            put(zip, "settings.json", "(not present)\n");
            return;
        }
        String text = Files.readString(settings, StandardCharsets.UTF_8);
        put(zip, "settings.json", redact(text));
    }

    /** 写入最近日志文件与缓冲里的错误摘要。 */
    private static void putLogs(ZipOutputStream zip) throws IOException {
        Path logsDir = AppPaths.logsDirectory();
        if (logsDir != null && Files.isDirectory(logsDir)) {
            List<Path> files;
            try (Stream<Path> stream = Files.list(logsDir)) {
                files = stream.filter(Files::isRegularFile)
                        .sorted(Comparator.comparingLong(DiagnosticsExporter::mtime).reversed())
                        .limit(MAX_LOG_FILES)
                        .toList();
            }
            for (Path file : files) {
                byte[] bytes = tailBytes(file, MAX_LOG_BYTES);
                put(zip, "logs/" + file.getFileName().toString(),
                        redact(new String(bytes, StandardCharsets.UTF_8)));
            }
        }
        put(zip, "recent-errors.txt", redact(recentErrors()));
    }

    /** 从内存环形缓冲汇总最近 WARN / ERROR 行。 */
    private static String recentErrors() {
        if (!LogSystem.isInitialized()) {
            return "";
        }
        StringBuilder out = new StringBuilder();
        for (LogEvent event : LogSystem.ringBuffer().snapshot()) {
            if (event.level().isAtLeast(LogLevel.WARN)) {
                out.append(event.timestamp()).append(' ')
                        .append(event.level()).append(' ')
                        .append(event.channel()).append(' ')
                        .append(event.message()).append('\n');
                if (event.thrown() != null) {
                    out.append(LogRedactor.redactThrowable(event.thrown())).append('\n');
                }
            }
        }
        return out.toString();
    }

    /** 读取文件末尾最多 maxBytes 字节。 */
    private static byte[] tailBytes(Path file, long maxBytes) throws IOException {
        long size = Files.size(file);
        if (size <= maxBytes) {
            return Files.readAllBytes(file);
        }
        try (var input = Files.newInputStream(file)) {
            long skip = size - maxBytes;
            while (skip > 0) {
                long skipped = input.skip(skip);
                if (skipped <= 0) {
                    break;
                }
                skip -= skipped;
            }
            return input.readNBytes((int) maxBytes);
        }
    }

    private static long mtime(Path path) {
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException e) {
            return 0L;
        }
    }

    private static String redact(String text) {
        return LogRedactor.redact(text == null ? "" : text);
    }

    private static void put(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
