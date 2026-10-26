package com.fablecode.git;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 只读 Git 状态服务。
 *
 * <p>UI 层不直接执行 git 命令；本服务固定参数、限定超时，返回 {@link GitStatus}。
 * 首期只读取分支与工作区变更，不提供暂存、提交或分支切换。</p>
 */
public final class GitService {

    /** git 命令超时秒数。 */
    private static final long TIMEOUT_SECONDS = 5L;

    /**
     * 读取指定目录的 Git 状态。
     *
     * @param directory 工作目录
     * @return 状态快照；非 Git 仓库或 git 不可用时返回带错误信息的快照
     */
    public GitStatus readStatus(Path directory) {
        ProcessBuilder builder = new ProcessBuilder(
                "git", "status", "--porcelain=v1", "--branch");
        builder.directory(directory.toFile());
        builder.redirectErrorStream(true);
        Process process;
        try {
            process = builder.start();
        } catch (IOException e) {
            return new GitStatus("", true, List.of(), e.getMessage());
        }
        try {
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return new GitStatus("", true, List.of(), "git status timed out");
            }
            String output = new String(process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8).strip();
            if (process.exitValue() != 0) {
                return new GitStatus("", true, List.of(),
                        output.isEmpty() ? "git exited with " + process.exitValue() : output);
            }
            return parse(output);
        } catch (IOException e) {
            return new GitStatus("", true, List.of(), e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return new GitStatus("", true, List.of(), "git status interrupted");
        }
    }

    /**
     * 解析 {@code --porcelain=v1 --branch} 输出。
     *
     * @param output 命令输出
     * @return 状态快照
     */
    private static GitStatus parse(String output) {
        if (output.isEmpty()) {
            return new GitStatus("", true, List.of(), null);
        }
        String[] lines = output.split("\\R");
        String branch = parseBranch(lines[0]);
        List<String> changes = new ArrayList<>();
        for (int index = 1; index < lines.length; index++) {
            if (!lines[index].isBlank()) {
                changes.add(lines[index]);
            }
        }
        return new GitStatus(branch, changes.isEmpty(), changes, null);
    }

    /**
     * 从分支行解析当前分支名。
     *
     * @param header 形如 {@code ## main...origin/main [ahead 1]} 的行
     * @return 分支名；无法解析时为空字符串
     */
    private static String parseBranch(String header) {
        if (header == null || !header.startsWith("## ")) {
            return "";
        }
        String value = header.substring(3);
        int upstream = value.indexOf("...");
        if (upstream >= 0) {
            value = value.substring(0, upstream);
        }
        int space = value.indexOf(' ');
        if (space >= 0) {
            value = value.substring(0, space);
        }
        return value;
    }
}

