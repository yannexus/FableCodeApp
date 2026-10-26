package com.fablecode.runtime;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 平台命令解析测试。
 */
class PlatformCommandResolverTest {

    /**
     * Windows 批处理入口应包装为 {@code cmd.exe /d /c}，参数保持原样。
     *
     * @throws IOException 创建临时文件失败
     */
    @Test
    void wrapsWindowsBatchFileWithoutSplittingArguments() throws IOException {
        Assumptions.assumeTrue(isWindows(), "Windows-only test");

        Path directory = Files.createTempDirectory("fablecode-resolver-");
        Path script = directory.resolve("fake tool.cmd");
        Files.writeString(script, "@echo off\r\nexit /b 0\r\n");
        try {
            String argumentWithSpace = "two words";
            List<String> resolved = PlatformCommandResolver.resolve(
                    script.toString(), List.of(argumentWithSpace));

            assertEquals(5, resolved.size(), "cmd.exe /d /c <script> <arg>");
            assertTrue(resolved.get(0).toLowerCase(Locale.ROOT).endsWith("cmd.exe"),
                    "first element should be cmd.exe");
            assertEquals(script.toString(), resolved.get(3));
            assertEquals(argumentWithSpace, resolved.get(4));
        } finally {
            Files.deleteIfExists(script);
            Files.deleteIfExists(directory);
        }
    }

    /**
     * 当前平台是否为 Windows。
     *
     * @return Windows 为 {@code true}
     */
    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows");
    }
}
