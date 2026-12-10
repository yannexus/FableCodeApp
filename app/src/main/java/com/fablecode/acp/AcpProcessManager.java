package com.fablecode.acp;

import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.runtime.PlatformCommandResolver;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * Agent 子进程管理器：启动、stdin/stdout 暴露、stderr 泵与资源回收。
 *
 * <p>stdout 只承载 ACP 协议，任何调试输出都不得混入；stderr 由 {@link AcpStderrPump}
 * 异步读取。</p>
 */
public final class AcpProcessManager implements AutoCloseable {

    /** 子进程。 */
    private final Process process;

    /** stderr 读取泵。 */
    private final AcpStderrPump stderrPump;

    /** 关闭幂等标记。 */
    private final AtomicBoolean closed = new AtomicBoolean(false);

    /**
     * 创建进程管理器并启动 stderr 泵。
     *
     * @param process    已启动的子进程
     * @param stderrPump stderr 泵
     */
    private AcpProcessManager(Process process, AcpStderrPump stderrPump) {
        this.process = process;
        this.stderrPump = stderrPump;
        this.stderrPump.start();
    }

    /**
     * 启动 Agent 子进程。
     *
     * @param spec          启动参数
     * @param stderrConsumer stderr 每行消费者；为 null 时写入 AGENT_STDERR 日志
     * @return 进程管理器
     * @throws IOException 启动失败
     */
    public static AcpProcessManager start(AcpLaunchSpec spec, Consumer<String> stderrConsumer)
            throws IOException {
        Path workingDirectory = spec.workingDirectory() == null
                ? Path.of("").toAbsolutePath()
                : spec.workingDirectory().toAbsolutePath().normalize();
        List<String> command = PlatformCommandResolver.resolve(spec.command(), spec.args(),
                spec.commandRunner());
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(workingDirectory.toFile());
        builder.environment().putAll(spec.environment());
        builder.redirectErrorStream(false);
        Process process = builder.start();
        AppLog.info(LogChannel.PROCESS,
                "process_started command={0} resolved={1} pid={2} cwd={3} envKeys={4}",
                spec.command(), command, process.pid(), workingDirectory, spec.environment().keySet());
        return new AcpProcessManager(process, new AcpStderrPump(process.getErrorStream(), stderrConsumer));
    }

    /**
     * 子进程标准输出（ACP 协议流）。
     *
     * @return 标准输出流
     */
    public InputStream stdout() {
        return process.getInputStream();
    }

    /**
     * 子进程标准输入（ACP 协议流）。
     *
     * @return 标准输入流
     */
    public OutputStream stdin() {
        return process.getOutputStream();
    }

    /**
     * 子进程 PID。
     *
     * @return PID
     */
    public long pid() {
        return process.pid();
    }

    /**
     * 子进程是否仍在运行。
     *
     * @return 运行中为 {@code true}
     */
    public boolean isAlive() {
        return process.isAlive();
    }

    /** 取消超时兜底：只发终止信号，不在调用线程等待进程退出。 */
    public void terminateNow() {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }

    /**
     * 关闭子进程：先关闭 stdin 等其自行退出，超时后 destroy，再超时强制终止。
     */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        try {
            process.getOutputStream().close();
        } catch (IOException e) {
            AppLog.warn(LogChannel.PROCESS, "process_stdin_close_failed pid={0}", process.pid());
        }
        boolean exited = waitForExit(AcpTimeouts.CLOSE_GRACE_SECONDS);
        if (!exited) {
            AppLog.warn(LogChannel.PROCESS, "process_destroy pid={0}", process.pid());
            process.destroy();
            exited = waitForExit(2L);
        }
        if (!exited) {
            AppLog.warn(LogChannel.PROCESS, "process_destroy_forced pid={0}", process.pid());
            process.destroyForcibly();
            waitForExit(2L);
        }
        stderrPump.close();
        String exitCode = process.isAlive() ? "alive" : Integer.toString(process.exitValue());
        AppLog.info(LogChannel.PROCESS, "process_stopped pid={0} exit={1}", process.pid(), exitCode);
    }

    /**
     * 等待进程退出。
     *
     * @param timeoutSeconds 超时秒数
     * @return 已退出为 {@code true}
     */
    private boolean waitForExit(long timeoutSeconds) {
        try {
            return process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
