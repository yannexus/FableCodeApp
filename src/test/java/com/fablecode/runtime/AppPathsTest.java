package com.fablecode.runtime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 应用路径解析测试。
 */
class AppPathsTest {

    /** 临时回退目录。 */
    @TempDir
    Path tempDir;

    /**
     * 无覆盖值时使用回退目录。
     */
    @Test
    void usesFallbackWhenOverrideMissing() {
        assertEquals(tempDir.toAbsolutePath().normalize(), AppPaths.resolve(null, tempDir));
        assertEquals(tempDir.toAbsolutePath().normalize(), AppPaths.resolve(" ", tempDir));
    }

    /**
     * 覆盖值优先，并归一化为绝对路径。
     */
    @Test
    void usesOverrideWhenPresent() {
        Path override = tempDir.resolve("portable").resolve("..").resolve("app");
        assertEquals(override.toAbsolutePath().normalize(), AppPaths.resolve(override.toString(), tempDir));
    }
}
