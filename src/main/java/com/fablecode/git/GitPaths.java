package com.fablecode.git;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/**
 * 解析 Git porcelain 路径段，供 Git 状态与工作区标记共用。
 *
 * <p>
 * porcelain v1 在 {@code core.quotePath=true}（默认）时会把非 ASCII 路径输出成
 * C 风格八进制转义，例如中文文件是 {@code "\344\270\255.md"}。旧实现只去掉首尾引号
 * 再把反斜线换成分隔符，结果路径完全错位。这里按字节解码，再把分隔符统一成 {@code /}。
 * </p>
 */
public final class GitPaths {

    private GitPaths() {
    }

    /**
     * 取 porcelain 行路径段中的真实路径。
     *
     * <p>支持重命名 {@code old -> new}（取新路径）、带引号的转义路径与普通路径。</p>
     *
     * @param raw 路径段（{@code XY} 之后的部分）
     * @return 相对路径；空输入返回空串
     */
    public static String parse(String raw) {
        String path = raw == null ? "" : raw.strip();
        if (path.isEmpty()) {
            return "";
        }
        path = renamedTarget(path);
        path = unquote(path);
        path = path.replace('\\', '/');
        // 未跟踪目录在 porcelain 里可能带尾斜杠；去掉它，文件名 / 父目录才能正确切分。
        while (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }
        return path;
    }

    /** 重命名行取箭头后的新路径；引号内的 {@code -> } 属于文件名，不能截断。 */
    private static String renamedTarget(String value) {
        if (value.startsWith("\"")) {
            int close = closingQuote(value, 0);
            if (close > 0 && value.startsWith(" -> ", close + 1)) {
                return value.substring(close + 5);
            }
            return value;
        }
        int arrow = value.indexOf(" -> ");
        return arrow >= 0 ? value.substring(arrow + 4) : value;
    }

    /** 去掉包裹引号并解码 C 风格转义；没有引号时只解码反斜线转义。 */
    private static String unquote(String value) {
        if (value.length() >= 2 && value.startsWith("\"") && value.endsWith("\"")) {
            return decodeEscapes(value.substring(1, value.length() - 1));
        }
        return value;
    }

    /** 引号内路径的结束引号位置；{@code \"} 不算结束。 */
    private static int closingQuote(String value, int from) {
        for (int index = from + 1; index < value.length(); index++) {
            char current = value.charAt(index);
            if (current == '\\') {
                index++;
            } else if (current == '"') {
                return index;
            }
        }
        return -1;
    }

    /**
     * 解码 git 的 C 风格转义：{@code \NNN} 是 UTF-8 字节，其余是单字符转义。
     *
     * @param value 引号内的原始内容
     * @return 解码后的文本
     */
    private static String decodeEscapes(String value) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(value.length());
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            if (current != '\\' || index + 1 >= value.length()) {
                writeUtf8(bytes, current);
                continue;
            }
            char next = value.charAt(index + 1);
            if (next >= '0' && next <= '7') {
                int end = index + 1;
                while (end < value.length() && end <= index + 3
                        && value.charAt(end) >= '0' && value.charAt(end) <= '7') {
                    end++;
                }
                bytes.write(Integer.parseInt(value.substring(index + 1, end), 8));
                index = end - 1;
                continue;
            }
            index++;
            switch (next) {
                case 'n' -> bytes.write('\n');
                case 't' -> bytes.write('\t');
                case 'r' -> bytes.write('\r');
                case 'b' -> bytes.write('\b');
                case 'f' -> bytes.write('\f');
                case 'v' -> bytes.write(11);
                case '\\' -> bytes.write('\\');
                case '"' -> bytes.write('"');
                default -> writeUtf8(bytes, next);
            }
        }
        return bytes.toString(StandardCharsets.UTF_8);
    }

    /** 原样写入一个 UTF-16 码元对应的 UTF-8 字节（代理对由字符串编码处理）。 */
    private static void writeUtf8(ByteArrayOutputStream bytes, char value) {
        byte[] encoded = String.valueOf(value).getBytes(StandardCharsets.UTF_8);
        bytes.write(encoded, 0, encoded.length);
    }
}
