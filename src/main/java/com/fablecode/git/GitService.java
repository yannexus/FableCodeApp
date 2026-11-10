package com.fablecode.git;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 只读 Git 服务。
 *
 * <p>UI 层不直接执行 git 命令；本服务固定参数、限定超时，返回 {@link GitStatus}。
 * 当前只读取分支、上游计数、工作区变更与本地分支列表，不提供暂存、提交或分支切换。</p>
 */
public final class GitService {

    /** git 命令超时秒数。 */
    private static final long TIMEOUT_SECONDS = 5L;

    /** 上游计数段，如 {@code [ahead 1, behind 2]}。 */
    private static final Pattern TRACKING = Pattern.compile("\\[([^\\]]*)]");

    /** {@code ahead N} 计数。 */
    private static final Pattern AHEAD = Pattern.compile("ahead (\\d+)");

    /** {@code behind N} 计数。 */
    private static final Pattern BEHIND = Pattern.compile("behind (\\d+)");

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
            return parseStatus(output);
        } catch (IOException e) {
            return new GitStatus("", true, List.of(), e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            return new GitStatus("", true, List.of(), "git status interrupted");
        }
    }

    /**
     * 读取本地分支名（排序后返回）。
     *
     * @param directory 工作目录
     * @return 分支名列表；非仓库或 git 不可用时为空
     */
    public List<String> listBranches(Path directory) {
        List<String> output = run(directory, "git", "for-each-ref", "--format=%(refname:short)",
                "refs/heads");
        if (output == null) {
            return List.of();
        }
        return output.stream().filter(line -> !line.isBlank()).map(String::trim).sorted().toList();
    }

    /**
     * 解析 {@code --porcelain=v1 --branch} 输出（包内可见，便于单测）。
     *
     * @param output 命令输出
     * @return 状态快照
     */
    static GitStatus parseStatus(String output) {
        if (output == null || output.isEmpty()) {
            return new GitStatus("", true, List.of(), null);
        }
        String[] lines = output.split("\\R");
        String header = lines[0];
        String branch = parseBranch(header);
        int ahead = count(AHEAD, header);
        int behind = count(BEHIND, header);
        List<String> changes = new ArrayList<>();
        for (int index = 1; index < lines.length; index++) {
            if (!lines[index].isBlank()) {
                changes.add(lines[index]);
            }
        }
        return new GitStatus(branch, changes.isEmpty(), changes, null, ahead, behind);
    }

    /**
     * 从分支行解析当前分支名。
     *
     * @param header 形如 {@code ## main...origin/main [ahead 1]} 的行
     * @return 分支名；无法解析时为空字符串
     */
    static String parseBranch(String header) {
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

    /**
     * 从上游段解析计数。
     *
     * @param pattern {@code ahead} / {@code behind}
     * @param header  分支行
     * @return 计数；缺失时为 0
     */
    private static int count(Pattern pattern, String header) {
        Matcher tracking = TRACKING.matcher(header);
        if (!tracking.find()) {
            return 0;
        }
        Matcher value = pattern.matcher(tracking.group(1));
        return value.find() ? Integer.parseInt(value.group(1)) : 0;
    }

    /**
     * 运行一条只读 git 命令。
     *
     * @param directory 工作目录
     * @param command   命令与参数
     * @return 输出行；失败时为 {@code null}
     */
    private static List<String> run(Path directory, String... command) {
        ProcessBuilder builder = new ProcessBuilder(command);
        builder.directory(directory.toFile());
        builder.redirectErrorStream(true);
        try {
            Process process = builder.start();
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return null;
            }
            if (process.exitValue() != 0) {
                return null;
            }
            String output = new String(process.getInputStream().readAllBytes(),
                    StandardCharsets.UTF_8);
            return output.lines().toList();
        } catch (IOException e) {
            return null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }
}
