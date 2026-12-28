package com.fablecode.git;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 解析 {@code git status --porcelain=v1 --branch} 的输出。
 *
 * <p>从 {@code GitService} 按「纯静态解析」接缝提取（2026-12-28）；
 * 无状态纯函数，原包内测试钩子 {@code GitService.parseStatus} / {@code parseBranch}
 * 保留为委托门面，行为不变。</p>
 */
final class GitStatusParser {

    private static final Pattern TRACKING = Pattern.compile("\\[([^\\]]*)]");
    private static final Pattern AHEAD = Pattern.compile("ahead (\\d+)");
    private static final Pattern BEHIND = Pattern.compile("behind (\\d+)");

    /** 工具类禁止实例化。 */
    private GitStatusParser() {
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
        // 空仓库（init 之后还没提交）git 输出的是 "## No commits yet on master" /
        // 老版本 "## Initial commit on master"：去前缀后再按原逻辑截，否则会被截成 "No"。
        if (value.startsWith("No commits yet on ")) {
            value = value.substring("No commits yet on ".length());
        } else if (value.startsWith("Initial commit on ")) {
            value = value.substring("Initial commit on ".length());
        }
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

    /** 从上游段解析 ahead / behind 计数；缺失时为 0。 */
    private static int count(Pattern pattern, String header) {
        Matcher tracking = TRACKING.matcher(header);
        if (!tracking.find()) {
            return 0;
        }
        Matcher value = pattern.matcher(tracking.group(1));
        return value.find() ? Integer.parseInt(value.group(1)) : 0;
    }
}
