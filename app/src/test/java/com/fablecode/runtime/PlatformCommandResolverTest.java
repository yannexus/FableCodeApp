package com.fablecode.runtime;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
     * npm 的 cmd shim 只是转发器：应拆出它真正执行的 exe 直接起，不再经过 cmd.exe。
     *
     * @throws IOException 创建临时文件失败
     */
    @Test
    void unwrapsNpmBatchShimToItsExecutable() throws IOException {
        Assumptions.assumeTrue(isWindows(), "Windows-only test");

        Path directory = Files.createTempDirectory("fablecode-unwrap-");
        Path executable = directory.resolve("real-agent.exe");
        Files.writeString(executable, "MZ");
        Path shim = directory.resolve("agent.cmd");
        Files.writeString(shim, "@ECHO off\r\nGOTO start\r\n:find_dp0\r\nSET dp0=%~dp0\r\n"
                + "EXIT /b\r\n:start\r\nSETLOCAL\r\nCALL :find_dp0\r\n"
                + "\"%~dp0\\real-agent.exe\"   %*\r\n");
        try {
            List<String> resolved = PlatformCommandResolver.resolve(shim.toString(), List.of("acp"));

            assertEquals(2, resolved.size(), "应直接起 exe：<exe> acp");
            assertEquals(executable.toAbsolutePath().toString(), resolved.get(0));
            assertEquals("acp", resolved.get(1));
        } finally {
            deleteAll(directory, executable, shim);
        }
    }

    /**
     * npm 用 {@code SET "_prog=..."} 转发 node 脚本时，也要拆出 node.exe 与脚本本身。
     *
     * <p>回归：豆包 CLI 的 cmd 壳就是这种形态；落到 PowerShell runner 后，pwsh 的
     * {@code $input |} 管道按系统代码页解码标准输入，中文提示词被破坏成非法 JSON，
     * 第二轮提示词直接收到 {@code -32700 Parse error}。</p>
     *
     * @throws IOException 创建临时文件失败
     */
    @Test
    void unwrapsNpmNodeShimToNodeAndScript() throws IOException {
        Assumptions.assumeTrue(isWindows(), "Windows-only test");

        Path directory = Files.createTempDirectory("fablecode-node-shim-");
        Path node = directory.resolve("node.exe");
        Files.writeString(node, "MZ");
        Path script = directory.resolve("run.cjs");
        Files.writeString(script, "// stub\n");
        Path shim = directory.resolve("agent.cmd");
        Files.writeString(shim, "@ECHO off\r\nGOTO start\r\n:find_dp0\r\nSET dp0=%~dp0\r\n"
                + "EXIT /b\r\n:start\r\nSETLOCAL\r\nCALL :find_dp0\r\n\r\n"
                + "IF EXIST \"%dp0%\\node.exe\" (\r\n"
                + "  SET \"_prog=%dp0%\\node.exe\"\r\n"
                + ") ELSE (\r\n"
                + "  SET \"_prog=node\"\r\n"
                + "  SET PATHEXT=%PATHEXT:;.JS;=;%\r\n"
                + ")\r\n\r\n"
                + "endLocal & goto #_undefined_# 2>NUL || title %COMSPEC% & "
                + "\"%_prog%\"  \"%dp0%\\run.cjs\" %*\r\n");
        try {
            List<String> resolved = PlatformCommandResolver.resolve(shim.toString(), List.of("--acp"));

            assertEquals(3, resolved.size(), "应直接起 node：<node> <script> --acp");
            assertEquals(node.toAbsolutePath().toString(), resolved.get(0));
            assertEquals(script.toAbsolutePath().toString(), resolved.get(1));
            assertEquals("--acp", resolved.get(2));
        } finally {
            deleteAll(directory, node, script, shim);
        }
    }

    /**
     * npm 的 {@code _prog=node} 回退项要能在 PATH 里找到真实的 node 可执行文件。
     *
     * @throws IOException 创建临时文件失败
     */
    @Test
    void unwrapsNpmNodeShimWhenNodeComesFromPath() throws IOException {
        Assumptions.assumeTrue(isWindows(), "Windows-only test");
        Optional<Path> node = PlatformCommandResolver.findExecutable("node");
        Assumptions.assumeTrue(node.isPresent(), "node not on PATH");

        Path directory = Files.createTempDirectory("fablecode-node-path-");
        Path script = directory.resolve("run.cjs");
        Files.writeString(script, "// stub\n");
        Path shim = directory.resolve("agent.cmd");
        Files.writeString(shim, "@ECHO off\r\n"
                + "SET \"_prog=node\"\r\n"
                + "endLocal & title %COMSPEC% & \"%_prog%\" \"%~dp0\\run.cjs\" %*\r\n");
        try {
            List<String> resolved = PlatformCommandResolver.resolve(shim.toString(), List.of("--acp"),
                    "C:/tools/pwsh.exe");

            assertEquals(3, resolved.size(), "<node> <script> --acp");
            assertEquals(node.get().toAbsolutePath().toString(), resolved.get(0));
            assertEquals(script.toAbsolutePath().toString(), resolved.get(1));
            assertEquals("--acp", resolved.get(2));
        } finally {
            deleteAll(directory, script, shim);
        }
    }

    /**
     * 壳里没有 exe 目标时（跑的是 node script.js）不能瞎拆，仍走解释器包装。
     *
     * @throws IOException 创建临时文件失败
     */
    @Test
    void keepsShellWrapWhenBatchHasNoExecutableTarget() throws IOException {
        Assumptions.assumeTrue(isWindows(), "Windows-only test");

        Path directory = Files.createTempDirectory("fablecode-noexe-");
        Path script = directory.resolve("agent.cmd");
        Files.writeString(script, "@echo off\r\nnode server.js %*\r\n");
        try {
            List<String> resolved = PlatformCommandResolver.resolve(script.toString(), List.of("acp"));

            assertEquals(5, resolved.size(), "cmd.exe /d /c <script> acp");
            assertTrue(resolved.get(0).toLowerCase(Locale.ROOT).endsWith("cmd.exe"),
                    "拆不出 exe 时仍应由 cmd.exe 解释");
            assertEquals(script.toString(), resolved.get(3));
        } finally {
            deleteAll(directory, script);
        }
    }

    /**
     * npm shim 转发**无扩展名**的 bin 入口（CodeBuddy）时，同样要拆出 node 与目标脚本。
     *
     * <p>回归：此前只认 {@code .js/.cjs/.mjs} 后缀，这种壳拆不开，落到配置的 PowerShell
     * runner 后 {@code pwsh} 的 {@code $input |} 管道按系统代码页（简中 GBK）解码标准输入：
     * 中文提示词变成 {@code 鐔熸倝褰撳墠椤圭洰} 这类乱码，带字母的报文还会因尾字节吞掉引号
     * 变成非法 JSON，对端只回 {@code -32700 Parse error}。拆出 node 后运行时不再是
     * PowerShell，字节原样过管道。</p>
     *
     * @throws IOException 创建临时文件失败
     */
    @Test
    void unwrapsNpmShimWithExtensionLessBinTarget() throws IOException {
        Assumptions.assumeTrue(isWindows(), "Windows-only test");

        Path directory = Files.createTempDirectory("fablecode-bin-shim-");
        Path bin = Files.createDirectories(directory.resolve("bin"));
        Path node = directory.resolve("node.exe");
        Files.writeString(node, "MZ");
        Path target = bin.resolve("agent");
        Files.writeString(target, "#!/usr/bin/env node\n// stub\n");
        Path runner = directory.resolve("pwsh.exe");
        Files.writeString(runner, "MZ");
        Path shim = directory.resolve("agent.cmd");
        Files.writeString(shim, "@ECHO off\r\nGOTO start\r\n:find_dp0\r\nSET dp0=%~dp0\r\n"
                + "EXIT /b\r\n:start\r\nSETLOCAL\r\nCALL :find_dp0\r\n\r\n"
                + "IF EXIST \"%dp0%\\node.exe\" (\r\n"
                + "  SET \"_prog=%dp0%\\node.exe\"\r\n"
                + ") ELSE (\r\n"
                + "  SET \"_prog=node\"\r\n"
                + "  SET PATHEXT=%PATHEXT:;.JS;=;%\r\n"
                + ")\r\n\r\n"
                + "endLocal & goto #_undefined_# 2>NUL || title %COMSPEC% & "
                + "\"%_prog%\"  \"%dp0%\\bin\\agent\" %*\r\n");
        try {
            List<String> resolved = PlatformCommandResolver.resolve(
                    shim.toString(), List.of("--acp"), runner.toString());

            assertEquals(3, resolved.size(), "应直接起 node：<node> <bin/agent> --acp");
            assertEquals(node.toAbsolutePath().toString(), resolved.get(0));
            assertEquals(target.toAbsolutePath().toString(), resolved.get(1));
            assertEquals("--acp", resolved.get(2));
            assertFalse(resolved.get(0).toLowerCase(Locale.ROOT).contains("pwsh"),
                    "ACP 报文不能交给 PowerShell 转发（会按代码页重编码 stdin）");
        } finally {
            deleteAll(bin, target);
            deleteAll(directory, node, runner, shim);
        }
    }

    /**
     * 转发目标不存在时不瞎拆，仍交给解释器执行批处理本身。
     *
     * @throws IOException 创建临时文件失败
     */
    @Test
    void keepsShellWrapWhenForwardedTargetIsMissing() throws IOException {
        Assumptions.assumeTrue(isWindows(), "Windows-only test");

        Path directory = Files.createTempDirectory("fablecode-missing-target-");
        Path shim = directory.resolve("agent.cmd");
        Files.writeString(shim, "@ECHO off\r\n"
                + "SET \"_prog=node\"\r\n"
                + "endLocal & title %COMSPEC% & \"%_prog%\" \"%dp0%\\bin\\agent\" %*\r\n");
        try {
            List<String> resolved = PlatformCommandResolver.resolve(shim.toString(), List.of("--acp"));

            assertEquals(5, resolved.size(), "目标不存在时应 cmd.exe /d /c <shim> acp");
            assertTrue(resolved.get(0).toLowerCase(Locale.ROOT).endsWith("cmd.exe"),
                    "拆不出真实目标时仍由 cmd.exe 解释批处理");
            assertEquals(shim.toString(), resolved.get(3));
        } finally {
            deleteAll(directory, shim);
        }
    }

    /**
     * 绝对路径指向 exe 时直接执行，不套任何 shell。
     *
     * @throws IOException 创建临时文件失败
     */
    @Test
    void runsAbsoluteExecutablePathDirectly() throws IOException {
        Path directory = Files.createTempDirectory("fablecode-direct-");
        Path executable = directory.resolve("agent.exe");
        Files.writeString(executable, "MZ");
        try {
            List<String> resolved = PlatformCommandResolver.resolve(
                    executable.toString(), List.of("acp"), "C:/tools/pwsh.exe");

            assertEquals(2, resolved.size(), "<exe> acp");
            assertEquals(executable.toAbsolutePath().toString(), resolved.get(0));
            assertEquals("acp", resolved.get(1));
        } finally {
            deleteAll(directory, executable);
        }
    }

    /**
     * 配了 PowerShell runner 时，批处理改用同名 .ps1 壳，走 {@code pwsh -NoProfile -File}。
     *
     * @throws IOException 创建临时文件失败
     */
    @Test
    void usesConfiguredPowerShellRunnerForPs1Sibling() throws IOException {
        Assumptions.assumeTrue(isWindows(), "Windows-only test");

        Path directory = Files.createTempDirectory("fablecode-pwsh-");
        Path runner = directory.resolve("pwsh.exe");
        Files.writeString(runner, "MZ");
        Path ps1 = directory.resolve("agent.ps1");
        Files.writeString(ps1, "& \"$basedir/real.exe\" $args\r\n");
        Path shim = directory.resolve("agent.cmd");
        Files.writeString(shim, "@echo off\r\nnode server.js %*\r\n");
        try {
            List<String> resolved = PlatformCommandResolver.resolve(
                    shim.toString(), List.of("acp"), runner.toString());

            assertEquals(5, resolved.size(), "<pwsh> -NoProfile -File <ps1> acp");
            assertEquals(runner.toString(), resolved.get(0));
            assertEquals("-NoProfile", resolved.get(1));
            assertEquals("-File", resolved.get(2));
            assertEquals(ps1.toString(), resolved.get(3));
            assertEquals("acp", resolved.get(4));
        } finally {
            deleteAll(directory, runner, ps1, shim);
        }
    }

    /**
     * 配了 cmd 类 runner 时用它解释批处理（参数模板与平台默认一致）。
     *
     * @throws IOException 创建临时文件失败
     */
    @Test
    void usesConfiguredCmdRunnerForBatch() throws IOException {
        Assumptions.assumeTrue(isWindows(), "Windows-only test");

        Path directory = Files.createTempDirectory("fablecode-cmdrunner-");
        Path runner = directory.resolve("mycmd.exe");
        Files.writeString(runner, "MZ");
        Path shim = directory.resolve("agent.cmd");
        Files.writeString(shim, "@echo off\r\nnode server.js %*\r\n");
        try {
            List<String> resolved = PlatformCommandResolver.resolve(
                    shim.toString(), List.of("acp"), runner.toString());

            assertEquals(5, resolved.size(), "<runner> /d /c <script> acp");
            assertEquals(runner.toString(), resolved.get(0));
            assertEquals("/d", resolved.get(1));
            assertEquals("/c", resolved.get(2));
            assertEquals(shim.toString(), resolved.get(3));
            assertEquals("acp", resolved.get(4));
        } finally {
            deleteAll(directory, runner, shim);
        }
    }

    /**
     * 配了 POSIX shell runner 时改用同名的无扩展名 sh 壳。
     *
     * @throws IOException 创建临时文件失败
     */
    @Test
    void usesConfiguredPosixRunnerWithShSibling() throws IOException {
        Assumptions.assumeTrue(isWindows(), "Windows-only test");

        Path directory = Files.createTempDirectory("fablecode-bash-");
        Path runner = directory.resolve("bash.exe");
        Files.writeString(runner, "MZ");
        Path sh = directory.resolve("agent");
        Files.writeString(sh, "#!/bin/sh\nexec real-agent \"$@\"\n");
        Path shim = directory.resolve("agent.cmd");
        Files.writeString(shim, "@echo off\r\nnode server.js %*\r\n");
        try {
            List<String> resolved = PlatformCommandResolver.resolve(
                    shim.toString(), List.of("acp"), runner.toString());

            assertEquals(3, resolved.size(), "<bash> <sh> acp");
            assertEquals(runner.toString(), resolved.get(0));
            assertEquals(sh.toString(), resolved.get(1));
            assertEquals("acp", resolved.get(2));
        } finally {
            deleteAll(directory, runner, sh, shim);
        }
    }

    /**
     * 配了 POSIX shell 但没有对应 sh 壳时，批处理只有 cmd.exe 能解释，回退平台默认。
     *
     * @throws IOException 创建临时文件失败
     */
    @Test
    void fallsBackToCmdWhenPosixRunnerHasNoShSibling() throws IOException {
        Assumptions.assumeTrue(isWindows(), "Windows-only test");

        Path directory = Files.createTempDirectory("fablecode-nosh-");
        Path runner = directory.resolve("bash.exe");
        Files.writeString(runner, "MZ");
        Path shim = directory.resolve("agent.cmd");
        Files.writeString(shim, "@echo off\r\nnode server.js %*\r\n");
        try {
            List<String> resolved = PlatformCommandResolver.resolve(
                    shim.toString(), List.of("acp"), runner.toString());

            assertEquals(5, resolved.size(), "cmd.exe /d /c <script> acp");
            assertTrue(resolved.get(0).toLowerCase(Locale.ROOT).endsWith("cmd.exe"),
                    "批处理只有 cmd.exe 能解释");
            assertEquals(shim.toString(), resolved.get(3));
        } finally {
            deleteAll(directory, runner, shim);
        }
    }

    /**
     * 删除临时文件；失败不掩盖断言结果。
     */
    private static void deleteAll(Path directory, Path... files) {
        for (Path file : files) {
            try {
                Files.deleteIfExists(file);
            } catch (IOException e) {
                // 临时文件清理失败不影响测试结论。
            }
        }
        try {
            Files.deleteIfExists(directory);
        } catch (IOException e) {
            // 临时目录清理失败不影响测试结论。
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
