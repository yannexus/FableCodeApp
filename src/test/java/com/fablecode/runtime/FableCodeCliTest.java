package com.fablecode.runtime;

import com.fablecode.logging.LogSystem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 命令行原型参数处理测试（不触发真实模型调用）。
 */
class FableCodeCliTest {

    /** 临时应用根目录。 */
    @TempDir
    Path tempDir;

    /** 记录原始 {@code fablecode.home}。 */
    private final String originalHome = System.getProperty(AppPaths.HOME_PROPERTY);

    /**
     * 恢复系统属性并关闭日志。
     */
    @AfterEach
    void tearDown() {
        if (originalHome == null) {
            System.clearProperty(AppPaths.HOME_PROPERTY);
        } else {
            System.setProperty(AppPaths.HOME_PROPERTY, originalHome);
        }
        LogSystem.shutdown();
    }

    /**
     * {@code --help} 输出用法并零退出，不初始化日志。
     */
    @Test
    void helpPrintsUsageWithoutLogging() {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        FableCodeCli cli = new FableCodeCli(
                new BufferedReader(new StringReader("")),
                new PrintStream(output, true, StandardCharsets.UTF_8),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8));

        assertEquals(0, cli.run(new String[]{"--help"}));
        assertTrue(output.toString(StandardCharsets.UTF_8).contains("Usage:"));
        assertFalse(LogSystem.isInitialized());
    }

    /**
     * 未知选项返回参数错误退出码。
     */
    @Test
    void unknownOptionReturnsUsageError() {
        ByteArrayOutputStream error = new ByteArrayOutputStream();
        FableCodeCli cli = new FableCodeCli(
                new BufferedReader(new StringReader("")),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8),
                new PrintStream(error, true, StandardCharsets.UTF_8));

        assertEquals(2, cli.run(new String[]{"--unknown"}));
        assertTrue(error.toString(StandardCharsets.UTF_8).contains("Unknown option"));
    }

    /**
     * 选项缺少值返回参数错误退出码。
     */
    @Test
    void missingOptionValueReturnsUsageError() {
        ByteArrayOutputStream error = new ByteArrayOutputStream();
        FableCodeCli cli = new FableCodeCli(
                new BufferedReader(new StringReader("")),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8),
                new PrintStream(error, true, StandardCharsets.UTF_8));

        assertEquals(2, cli.run(new String[]{"--cwd"}));
        assertTrue(error.toString(StandardCharsets.UTF_8).contains("Missing value"));
    }

    /**
     * 指定的 Agent 不存在时返回参数错误，并正常关闭日志。
     */
    @Test
    void missingAgentReturnsUsageError() {
        System.setProperty(AppPaths.HOME_PROPERTY, tempDir.toString());
        ByteArrayOutputStream error = new ByteArrayOutputStream();
        FableCodeCli cli = new FableCodeCli(
                new BufferedReader(new StringReader("")),
                new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8),
                new PrintStream(error, true, StandardCharsets.UTF_8));

        assertEquals(2, cli.run(new String[]{"--agent", "missing", "--prompt", "hello"}));
        assertTrue(error.toString(StandardCharsets.UTF_8).contains("Agent is not configured"));
        assertFalse(LogSystem.isInitialized());
    }
}
