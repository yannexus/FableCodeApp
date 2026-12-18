package com.fablecode.git;

import java.util.List;

/**
 * 当前分支与目标分支的比较结果。
 *
 * @param ok            是否成功
 * @param error         失败原因；成功时为空串
 * @param ahead         当前分支领先目标的提交数
 * @param behind        当前分支落后目标的提交数
 * @param aheadCommits  仅当前分支有的提交（新→旧）
 * @param behindCommits 仅目标分支有的提交（新→旧）
 * @param changedFiles  两侧差异文件列表
 */
public record GitBranchCompare(boolean ok, String error, int ahead, int behind,
                               List<GitHistory.Commit> aheadCommits,
                               List<GitHistory.Commit> behindCommits,
                               List<String> changedFiles) {

    /** 规范化集合与空值。 */
    public GitBranchCompare {
        error = error == null ? "" : error;
        ahead = Math.max(0, ahead);
        behind = Math.max(0, behind);
        aheadCommits = aheadCommits == null ? List.of() : List.copyOf(aheadCommits);
        behindCommits = behindCommits == null ? List.of() : List.copyOf(behindCommits);
        changedFiles = changedFiles == null ? List.of() : List.copyOf(changedFiles);
    }

    /**
     * 失败结果。
     *
     * @param error 原因
     * @return 失败比较结果
     */
    public static GitBranchCompare failed(String error) {
        return new GitBranchCompare(false, error, 0, 0, List.of(), List.of(), List.of());
    }
}