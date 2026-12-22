package com.fablecode.workspace;

/**
 * 只读文件内容。
 *
 * @param path      相对路径
 * @param language  语言展示值（不翻译，如 {@code Java} / {@code Markdown}）
 * @param content   正文（二进制 / 超长时按规则处理）
 * @param modified  是否有未提交变更
 * @param binary    是否二进制文件
 * @param truncated 是否因体积截断
 * @param encoding  文本编码展示值（如 {@code UTF-8} / {@code UTF-16 LE} / {@code GBK}）；二进制为空串
 */
public record FileContent(String path, String language, String content, boolean modified,
                          boolean binary, boolean truncated, String encoding) {

    /**
     * 旧六参构造：默认按 UTF-8 展示。
     */
    public FileContent(String path, String language, String content, boolean modified,
                       boolean binary, boolean truncated) {
        this(path, language, content, modified, binary, truncated, "UTF-8");
    }

    /** 编码为空时统一成空串，避免调用方拿到 null。 */
    public FileContent {
        encoding = encoding == null ? "" : encoding;
    }
}
