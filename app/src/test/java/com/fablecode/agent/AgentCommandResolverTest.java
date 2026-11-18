package com.fablecode.agent;

import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.file.Path;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 命令解析测试：只查文件，不执行。
 */
class AgentCommandResolverTest {

    /**
     * 空值与空白直接返回空，不去碰 PATH。
     */
    @Test
    void rejectsBlankCommand() {
        assertTrue(AgentCommandResolver.resolve(null).isEmpty());
        assertTrue(AgentCommandResolver.resolve("").isEmpty());
        assertTrue(AgentCommandResolver.resolve("   ").isEmpty());
    }

    /**
     * 找不到的命令返回空，不抛异常。
     */
    @Test
    void returnsEmptyForUnknownCommand() {
        assertTrue(AgentCommandResolver.resolve("definitely-not-a-command-9c1f3a").isEmpty());
        assertTrue(AgentCommandResolver.resolve("/no/such/dir/agent-cli").isEmpty());
    }

    /**
     * 绝对路径命中当前 JVM 自身（一定有这个可执行文件）。
     */
    @Test
    void resolvesAbsolutePath() {
        String exe = System.getProperty("java.home") + File.separator + "bin" + File.separator
                + (isWindows() ? "java.exe" : "java");
        Path expected = Path.of(exe).toAbsolutePath().normalize();

        assertEquals(expected, AgentCommandResolver.resolve(exe).orElseThrow());
    }

    /**
     * 带引号的路径按去掉引号后的内容判定。
     */
    @Test
    void stripsQuotes() {
        String exe = System.getProperty("java.home") + File.separator + "bin" + File.separator
                + (isWindows() ? "java.exe" : "java");

        assertTrue(AgentCommandResolver.resolve("\"" + exe + "\"").isPresent());
    }

    /**
     * 是否 Windows。
     */
    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }
}
