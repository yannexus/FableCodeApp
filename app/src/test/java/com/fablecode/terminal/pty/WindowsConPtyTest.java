package com.fablecode.terminal.pty;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Windows ConPTY FFM 后端冒烟测试（P0）。
 *
 * <p>原生伪终端在受限 Job（沙箱 / 部分 IDE 启动方式）里可能被系统拒绝创建，
 * 所以默认跳过；需要验证时在普通终端运行：
 * {@code mvn -o -pl app -am test -Dfablecode.pty.integration=true -Dtest=WindowsConPtyTest}。</p>
 */
@EnabledIfSystemProperty(named = "fablecode.pty.integration", matches = "true")
class WindowsConPtyTest {

    private static boolean windows;

    @BeforeAll
    static void checkPlatform() {
        windows = System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    /** 启动一次性命令，能从 ConPTY 输出读到结果。 */
    @Test
    void spawnsAndReadsOutput() throws Exception {
        assumeTrue(windows, "仅 Windows 运行");
        assumeTrue(PtyBackends.isSupported(), "当前系统不支持 ConPTY");
        PtySession session = PtyBackends.open(PtySpec.of(
            List.of("cmd.exe", "/d", "/c", "echo CONPTY_SMOKE_OK"),
            Path.of("C:\\Windows"), new PtySize(80, 24)));
        try {
            AtomicReference<String> output = new AtomicReference<>("");
            Thread reader = startReader(session, output);
            assertTrue(waitForText(output, "CONPTY_SMOKE_OK", 3000),
                () -> "未在 ConPTY 输出中看到标记，alive=" + session.isAlive()
                    + " exit=" + session.exitCode() + " 当前输出：" + escape(output.get()));
            session.close();
            reader.join(3000);
        } finally {
            session.close();
        }
    }

    /** 交互写入、调整尺寸、exit 退出。 */
    @Test
    void interactiveWriteResizeAndExit() throws Exception {
        assumeTrue(windows, "仅 Windows 运行");
        assumeTrue(PtyBackends.isSupported(), "当前系统不支持 ConPTY");
        PtySession session = PtyBackends.open(PtySpec.of(
            List.of("cmd.exe", "/d", "/k"),
            Path.of("C:\\Windows"), new PtySize(80, 24)));
        try {
            AtomicReference<String> output = new AtomicReference<>("");
            Thread reader = startReader(session, output);
            // 先等 ConPTY 初始化序列输出完，再写入命令。
            assertTrue(waitForText(output, "1004h", 3000),
                () -> "未收到 ConPTY 初始化序列：" + escape(output.get()));
            Thread.sleep(400);
            session.write("echo INTERACTIVE_OK\r\n".getBytes(StandardCharsets.UTF_8));
            assertTrue(waitForText(output, "INTERACTIVE_OK", 3000),
                () -> "交互写入无回显，alive=" + session.isAlive() + " exit=" + session.exitCode()
                    + " 当前输出：" + escape(output.get()));

            assertDoesNotThrow(() -> session.resize(120, 40));

            session.write("exit\r\n".getBytes(StandardCharsets.UTF_8));
            assertTrue(waitForExit(session, 5000), "exit 后进程应退出");
            session.close();
            reader.join(3000);
        } finally {
            session.close();
        }
    }

    /** 强停后进程不再存活，close 可重复调用。 */
    @Test
    void terminateKillsProcessAndCloseIsIdempotent() throws Exception {
        assumeTrue(windows, "仅 Windows 运行");
        assumeTrue(PtyBackends.isSupported(), "当前系统不支持 ConPTY");
        PtySession session = PtyBackends.open(PtySpec.of(
            List.of("cmd.exe", "/d", "/k"),
            Path.of("C:\\Windows"), new PtySize(80, 24)));
        try {
            assertTrue(session.isAlive(), "新建会话应处于运行状态");
            session.terminate();
            assertTrue(waitForExit(session, 5000), "terminate 后进程应退出");
            session.close();
            assertDoesNotThrow(session::close);
            assertFalse(session.isAlive());
        } finally {
            session.close();
        }
    }

    /** 后台读取线程：持续追加输出，EOF / 关闭时退出。 */
    private static Thread startReader(PtySession session, AtomicReference<String> output) {
        Thread thread = new Thread(() -> {
            while (true) {
                try {
                    byte[] chunk = session.read();
                    if (chunk == null) {
                        return;
                    }
                    if (chunk.length == 0) {
                        continue;
                    }
                    synchronized (output) {
                        output.set(output.get() + new String(chunk, StandardCharsets.UTF_8));
                    }
                } catch (IOException error) {
                    return;
                }
            }
        }, "conpty-test-reader");
        thread.setDaemon(true);
        thread.start();
        return thread;
    }

    private static boolean waitForPrompt(AtomicReference<String> output, long timeoutMs)
        throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            synchronized (output) {
                if (output.get().contains(">")) {
                    return true;
                }
            }
            Thread.sleep(30);
        }
        return false;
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

    private static boolean waitForExit(PtySession session, long timeoutMs) throws InterruptedException {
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