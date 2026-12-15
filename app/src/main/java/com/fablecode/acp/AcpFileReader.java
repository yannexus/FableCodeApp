package com.fablecode.acp;

import com.fablecode.acp.protocol.AcpErrorCodes;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/**
 * ACP 客户端 {@code fs/read_text_file} 的读取实现。
 *
 * <p>
 * Agent 发来的路径可以是绝对路径，也可以是相对会话工作目录的路径；两者都会先规范化、
 * 再用 {@link Path#toRealPath} 解开符号链接，最后必须仍落在会话工作目录内。这样 Agent
 * 无法借文件引用读到工作区之外的用户文件（例如 {@code ~/.ssh}），也挡住了 {@code ..}
 * 与符号链接两种逃逸。
 * </p>
 *
 * <p>
 * 只读文本：二进制（含 NUL 字节）与超过 {@link #MAX_BYTES} 的文件直接拒绝，不把整份
 * 日志或数据文件塞进协议消息。{@code line} / {@code limit} 按 ACP 规范从 1 起算，
 * 只有显式给出时才按行切片；不给时返回文件原文（保留原换行，不做归一化）。
 * </p>
 */
final class AcpFileReader {

    /** 单次代读的字节上限：超过时让 Agent 自己走 shell / 分段读。 */
    static final long MAX_BYTES = 4L * 1024 * 1024;

    /** 判二进制时最多扫描的字节数。 */
    private static final int BINARY_PROBE = 8 * 1024;

    /** 工具类禁止实例化。 */
    private AcpFileReader() {
    }

    /**
     * 读取会话工作目录内的文本文件。
     *
     * @param workspace 会话工作目录；null 表示客户端没有可用目录
     * @param rawPath   Agent 给的路径（绝对或相对工作目录）
     * @param line      起始行（1 起）；null 表示从头读
     * @param limit     最多读多少行；null 表示读到末尾
     * @return 文本内容
     * @throws AcpFileAccessException 路径非法、越界、文件缺失 / 非普通文件 / 过大 / 二进制
     */
    static String read(Path workspace, String rawPath, Integer line, Integer limit) {
        if (workspace == null) {
            throw invalid("No workspace is open for this session.");
        }
        if (rawPath == null || rawPath.isBlank()) {
            throw invalid("Missing path.");
        }
        if (line != null && line < 1) {
            throw invalid("line must be 1 or greater.");
        }
        if (limit != null && limit < 0) {
            throw invalid("limit must not be negative.");
        }
        Path root;
        Path target;
        try {
            root = workspace.toAbsolutePath().normalize().toRealPath();
            Path candidate = Path.of(rawPath);
            if (!candidate.isAbsolute()) {
                candidate = root.resolve(candidate);
            }
            target = candidate.toAbsolutePath().normalize().toRealPath();
        } catch (InvalidPathException e) {
            throw invalid("Invalid path.");
        } catch (IOException e) {
            throw invalid("File not found.");
        }
        if (!target.startsWith(root)) {
            throw invalid("File is outside the session working directory.");
        }
        if (!Files.isRegularFile(target)) {
            throw invalid("Not a regular file.");
        }
        long size;
        try {
            size = Files.size(target);
        } catch (IOException e) {
            throw invalid("File not readable.");
        }
        if (size > MAX_BYTES) {
            throw invalid("File is larger than " + (MAX_BYTES / (1024 * 1024)) + " MB.");
        }
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(target);
        } catch (IOException e) {
            throw invalid("File not readable.");
        }
        if (isBinary(bytes)) {
            throw invalid("Cannot read a binary file.");
        }
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (line == null && limit == null) {
            return text;
        }
        return sliceLines(text, line == null ? 1 : line, limit);
    }

    /**
     * 按行切片；行号越界时返回空串。
     *
     * @param text  原文
     * @param line  起始行（1 起）
     * @param limit 最多行数；null 表示到末尾
     * @return 切片，行间统一用 {@code \n}
     */
    static String sliceLines(String text, int line, Integer limit) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String[] lines = text.split("\\R", -1);
        int start = Math.min(line - 1, lines.length);
        int count = limit == null ? lines.length - start : Math.min(limit, lines.length - start);
        if (count <= 0) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                builder.append('\n');
            }
            builder.append(lines[start + i]);
        }
        return builder.toString();
    }

    /**
     * 粗略判定二进制：前 8 KB 里出现 NUL 字节。
     *
     * @param bytes 文件内容
     * @return true 表示按二进制拒绝
     */
    private static boolean isBinary(byte[] bytes) {
        int probe = Math.min(bytes.length, BINARY_PROBE);
        for (int i = 0; i < probe; i++) {
            if (bytes[i] == 0) {
                return true;
            }
        }
        return false;
    }

    /**
     * 构造参数错误。
     *
     * @param message 说明
     * @return 异常
     */
    private static AcpFileAccessException invalid(String message) {
        return new AcpFileAccessException(AcpErrorCodes.INVALID_PARAMS, message);
    }
}
