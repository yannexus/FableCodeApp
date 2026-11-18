package com.fablecode.runtime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 应用路径解析与根目录创建测试。
 */
class AppPathsTest {

    /** 临时回退目录。 */
    @TempDir
    Path tempDir;

    /** 记录原始 {@code fablecode.home}。 */
    private final String originalHome = System.getProperty(AppPaths.HOME_PROPERTY);

    /** 记录原始 {@code user.home}。 */
    private final String originalUserHome = System.getProperty("user.home");

    /**
     * 恢复系统属性，避免污染其它测试。
     */
    @AfterEach
    void tearDown() {
        restore(AppPaths.HOME_PROPERTY, originalHome);
        restore("user.home", originalUserHome);
    }

    private static void restore(String key, String value) {
        if (value == null) {
            System.clearProperty(key);
        } else {
            System.setProperty(key, value);
        }
    }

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

    /**
     * 无显式覆盖时默认根目录为 {@code user.home/.fablecode}。
     */
    @Test
    void defaultAppRootIsUserHomeFablecode() {
        System.clearProperty(AppPaths.HOME_PROPERTY);
        System.setProperty("user.home", tempDir.toString());

        assertEquals(tempDir.resolve(".fablecode").toAbsolutePath().normalize(), AppPaths.appRoot());
    }

    /**
     * 显式 {@code fablecode.home} 覆盖优先于默认的 {@code user.home/.fablecode}。
     */
    @Test
    void explicitHomeOverridesDefault() {
        Path override = tempDir.resolve("portable-home");
        System.setProperty(AppPaths.HOME_PROPERTY, override.toString());
        System.setProperty("user.home", tempDir.toString());

        assertEquals(override.toAbsolutePath().normalize(), AppPaths.appRoot());
    }

    /**
     * 首次运行只创建空目录：root、acp、data、data/logs。
     */
    @Test
    void ensureAppRootCreatesDirectories() {
        Path fakeHome = tempDir.resolve("fake-home");
        System.clearProperty(AppPaths.HOME_PROPERTY);
        System.setProperty("user.home", fakeHome.toString());

        AppPaths.ensureAppRoot();

        assertTrue(Files.isDirectory(AppPaths.appRoot()));
        assertTrue(Files.isDirectory(AppPaths.appRoot().resolve(AppPaths.ACP_DIRECTORY)));
        assertTrue(Files.isDirectory(AppPaths.dataDirectory()));
        assertTrue(Files.isDirectory(AppPaths.logsDirectory()));
        assertFalse(Files.exists(AppPaths.acpConfigFile()), "acp.json should not be created");
    }
}
