package com.fablecode.acp;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Agent 子进程启动参数。
 *
 * @param command          可执行文件名或绝对路径
 * @param args             启动参数
 * @param workingDirectory 子进程工作目录（会话目录仍由 {@code session/new} 的 cwd 指定）
 * @param environment      追加环境变量；值不写入日志
 * @param commandRunner    命令行解释器路径；空串表示用平台默认（Windows 为 cmd.exe）
 */
public record AcpLaunchSpec(
        String command,
        List<String> args,
        Path workingDirectory,
        Map<String, String> environment,
        String commandRunner) {

    /**
     * 归一化参数与空值。
     */
    public AcpLaunchSpec {
        args = args == null ? List.of() : List.copyOf(args);
        environment = environment == null ? Map.of() : Map.copyOf(environment);
        commandRunner = commandRunner == null ? "" : commandRunner.trim();
    }

    /**
     * 兼容构造：使用平台默认解释器。
     *
     * @param command          可执行文件名或绝对路径
     * @param args             启动参数
     * @param workingDirectory 子进程工作目录
     * @param environment      追加环境变量
     */
    public AcpLaunchSpec(String command, List<String> args, Path workingDirectory,
                          Map<String, String> environment) {
        this(command, args, workingDirectory, environment, "");
    }
}
