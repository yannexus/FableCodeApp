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
 */
public record FileContent(String path, String language, String content, boolean modified,
                          boolean binary, boolean truncated) {
}
