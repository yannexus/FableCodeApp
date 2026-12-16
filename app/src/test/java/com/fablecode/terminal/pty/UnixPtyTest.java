package com.fablecode.terminal.pty;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Unix（Linux / macOS）PTY FFM 后端测试（P2）。
 *
 * <p>平台无关的纯逻辑用例在任何系统都会执行；需要真实伪终端的用例只在
 * Linux / macOS 且后端可用时运行，Windows 上自动跳过。</p>
 */
class UnixPtyTest {

    private static final boolean UNIX = isUnix();

    private static boolean isUnix() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        return os.contains("linux") || os.contains("mac") || os.contains("darwin");
    }

    @Test
    void buildEnvironmentMergesOverridesAndSkipsInvalidEntries() {
        List<String> lines = UnixPty.buildEnvironment(Map.of(
            "FABLE_PTY_TEST_KEY", "override-value",
            "FABLE_PTY_TEST_OTHER", "second"));
        assertTrue(lines.contains("FABLE_PTY_TEST_KEY=override-value"), () -> "缺少覆盖的环境变量：" + lines);
        assertTrue(lines.contains("FABLE_PTY_TEST_OTHER=second"), () -> "缺少新增的环境变量：" + lines);
        assertFalse(lines.stream().anyMatch(line -> line.startsWith("FABLE_PTY_TEST_MISSING=")),
            "未设置的变量不应出现");

        List<String> sortedKeys = lines.stream()
            .map(line -> line.substring(0, line.indexOf('=')))
            .sorted()
            .toList();
        List<String> actualKeys = lines.stream()
            .map(line -> line.substring(0, line.indexOf('=')))
            .toList();
        assertEquals(sortedKeys, actualKeys, "环境变量列表应按 key 排序");

        List<String> filtered = UnixPty.buildEnvironment(new LinkedHashMap<>() {{
            put("BAD=KEY", "x");
            put("", "x");
            put("NULL_VALUE", null);
            put("OK_KEY", "v");
        }});
        assertTrue(filtered.contains("OK_KEY=v"));
        assertFalse(filtered.stream().anyMatch(line -> line.startsWith("BAD=KEY=")));
        assertFalse(filtered.stream().anyMatch(line -> line.startsWith("NULL_VALUE=")));
    }

    @Test
    void decodeWaitStatusHandlesExitSignalAndStopped() {
        assertEquals(0, UnixPty.decodeWaitStatus(0));
        assertEquals(7, UnixPty.decodeWaitStatus(7 << 8));
        assertEquals(255, UnixPty.decodeWaitStatus(255 << 8));
        assertEquals(137, UnixPty.decodeWaitStatus(9));
        assertEquals(-1, UnixPty.decodeWaitStatus(0x7f));
    }

    @Test
    void unsupportedOnNonUnixPlatforms() {
        assumeTrue(!UNIX, "仅在非 Unix 平台验证");
        assertFalse(UnixPty.isSupported());
    }

    @Test
    void spawnsWithEnvCwdAndSize(@TempDir Path workDir) throws Exception {
        assumeTrue(UNIX, "仅 Unix 运行");
        assumeTrue(PtyBackends.isSupported(), "当前系统不支持 Unix PTY");
        Path realWorkDir = workDir.toRealPath();
        AtomicReference<String> output = new AtomicReference<>("");
        PtySession session = PtyBackends.open(new PtySpec(
            List.of("/bin/sh", "-c",
                "printf 'UNIX_PTY_OK\\n'; printf 'ENV=%s\\n' \"$FABLE_PTY_TEST\"; "
                    + "pwd -P; stty size"),
            workDir, Map.of("FABLE_PTY_TEST", "probe-value"), new PtySize(80, 24)));
        try {
            Thread reader = startReader(session, output);
            assertTrue(waitForText(output, "UNIX_PTY_OK", 3000),
                () -> "未读到伪终端输出，alive=" + session.isAlive()
                    + " exit=" + session.exitCode() + " 输出：" + escape(output.get()));
            assertTrue(waitForText(output, "ENV=probe-value", 3000),
                () -> "环境变量覆盖未生效：" + escape(output.get()));
            assertTrue(waitForText(output, realWorkDir.toString(), 3000),
                () -> "工作目录未生效：" + escape(output.get()));
            assertTrue(waitForText(output, "24 80", 3000),
                () -> "初始终端尺寸未生效：" + escape(output.get()));
            assertTrue(waitForExit(session, 3000), "一次性命令应退出");
            assertEquals(0, session.exitCode(), "一次性命令退出码应为 0");
            session.close();
            reader.join(2000);
        } finally {
            session.close();
        }
        assertFalse(session.isAlive());
        session.close();
    }

    @Test
    void interactiveWriteResizeAndExit() throws Exception {
        assumeTrue(UNIX, "仅 Unix 运行");
        assumeTrue(PtyBackends.isSupported(), "当前系统不支持 Unix PTY");
        AtomicReference<String> output = new AtomicReference<>("");
        PtySession session = PtyBackends.open(PtySpec.of(
            List.of("/bin/sh"), Path.of(System.getProperty("java.io.tmpdir")), new PtySize(80, 24)));
        try {
            Thread reader = startReader(session, output);
            Thread.sleep(250);
            session.write("echo INTERACTIVE_OK\r".getBytes(StandardCharsets.UTF_8));
            assertTrue(waitForText(output, "INTERACTIVE_OK", 3000),
                () -> "交互写入无回显，alive=" + session.isAlive() + " 输出：" + escape(output.get()));
            session.resize(120, 40);
            session.write("echo RESIZED=$(stty size)\r".getBytes(StandardCharsets.UTF_8));
            assertTrue(waitForText(output, "RESIZED=40 120", 3000),
                () -> "resize 未生效：" + escape(output.get()));
            session.write("exit 7\r".getBytes(StandardCharsets.UTF_8));
            assertTrue(waitForExit(session, 3000), "exit 后进程应退出");
            assertEquals(7, session.exitCode(), "exit 7 退出码应为 7");
            session.close();
            reader.join(2000);
        } finally {
            session.close();
        }
    }

    @Test
    void terminateKillsForegroundJobAndCloseIsIdempotent() throws Exception {
        assumeTrue(UNIX, "仅 Unix 运行");
        assumeTrue(PtyBackends.isSupported(), "当前系统不支持 Unix PTY");
        AtomicReference<String> output = new AtomicReference<>("");
        PtySession session = PtyBackends.open(PtySpec.of(
            List.of("/bin/sh"), Path.of(System.getProperty("java.io.tmpdir")), new PtySize(80, 24)));
        try {
            Thread reader = startReader(session, output);
            Thread.sleep(200);
            session.write("sleep 30\r".getBytes(StandardCharsets.UTF_8));
            Thread.sleep(300);
            assertTrue(session.isAlive(), "运行 sleep 时会话应存活");
            session.terminate();
            assertTrue(waitForExit(session, 3000), "terminate 后进程应退出");
            session.close();
            reader.join(2000);
        } finally {
            session.close();
        }
        session.close();
        assertFalse(session.isAlive());
    }

    @Test
    void closeUnblocksBlockingRead() throws Exception {
        assumeTrue(UNIX, "仅 Unix 运行");
        assumeTrue(PtyBackends.isSupported(), "当前系统不支持 Unix PTY");
        PtySession session = PtyBackends.open(PtySpec.of(
            List.of("/bin/sh"), Path.of(System.getProperty("java.io.tmpdir")), new PtySize(80, 24)));
        AtomicReference<String> output = new AtomicReference<>("");
        Thread reader = startReader(session, output);
        Thread.sleep(200);
        session.close();
        reader.join(2000);
        assertFalse(reader.isAlive(), "close 应唤醒阻塞在 read 的线程");
        assertNull(session.read(), "close 后 read 应返回 null");
    }

    @Test
    void openFailsForMissingCommand() {
        assumeTrue(UNIX, "仅 Unix 运行");
        assumeTrue(PtyBackends.isSupported(), "当前系统不支持 Unix PTY");
        assertThrows(IOException.class, () ->
            PtyBackends.open(PtySpec.of(List.of("/nonexistent/fablecode-pty-missing"), null,
                new PtySize(80, 24))));
    }

    private static Thread startReader(PtySession session, AtomicReference<String> output) {
        Thread thread = new Thread(() -> {
            while (true) {
                try {
                    byte[] chunk = session.read();
                    if (chunk == null) {
                        return;
                    }
                    synchronized (output) {
                        output.set(output.get() + new String(chunk, StandardCharsets.UTF_8));
                    }
                } catch (IOException error) {
                    return;
                }
            }
        }, "unix-pty-test-reader");
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static boolean waitForText(AtomicReference<String> output, String needle, long timeoutMs)
        throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            synchronized (output) {
                if (output.get().contains(needle)) {
                    return true;
                }
            }
            Thread.sleep(30);
        }
        return false;
    }

    private static boolean waitForExit(PtySession session, long timeoutMs)
        throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (!session.isAlive()) {
                return true;
            }
            Thread.sleep(30);
        }
        return !session.isAlive();
    }

    private static String escape(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("\u001b", "<ESC>").replace("\r", "<CR>").replace("\n", "<LF>");
    }
}