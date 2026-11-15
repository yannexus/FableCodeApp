package com.fablecode.git;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * porcelain 路径解析：中文、引号转义、重命名与特殊字符。
 */
class GitPathsTest {

    /** 普通路径只统一分隔符。 */
    @Test
    void keepsPlainPath() {
        assertEquals("src/main/App.java", GitPaths.parse(" src/main/App.java"));
        assertEquals("C:/work/a.txt", GitPaths.parse("C:\\work\\a.txt"));
    }

    /** 默认 core.quotePath 下的中文路径按 UTF-8 字节解码。 */
    @Test
    void decodesOctalUtf8Path() {
        assertEquals("中文文件.md", GitPaths.parse("\"\\344\\270\\255\\346\\226\\207\\346\\226\\207\\344\\273\\266.md\""));
    }

    /** 重命名只取新路径，且新路径仍可能是转义形式。 */
    @Test
    void takesRenamedTarget() {
        assertEquals("new name.txt", GitPaths.parse("old name.txt -> new name.txt"));
        assertEquals("中文.txt", GitPaths.parse("\"old.txt\" -> \"\\344\\270\\255\\346\\226\\207.txt\""));
    }

    /** 引号内包含箭头时不当作重命名分隔符。 */
    @Test
    void keepsArrowInsideQuotedName() {
        assertEquals("a -> b.txt", GitPaths.parse("\"a -> b.txt\""));
    }

    /** 常见单字符转义；解码后的分隔符统一为 /。 */
    @Test
    void decodesSingleCharEscapes() {
        assertEquals("a\tb.txt", GitPaths.parse("\"a\\tb.txt\""));
        assertEquals("a/b.txt", GitPaths.parse("\"a\\\\b.txt\""));
        assertEquals("quote\"name", GitPaths.parse("\"quote\\\"name\""));
    }

    /** 未跟踪目录可能带尾斜杠：去掉后才能切出文件名与父目录。 */
    @Test
    void stripsTrailingSlashOfDirectoryEntry() {
        assertEquals("src/ui/components", GitPaths.parse("src/ui/components/"));
        assertEquals("/", GitPaths.parse("/"));
    }
}
