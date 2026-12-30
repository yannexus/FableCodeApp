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
 * @param changedFiles  两侧差异文件列表（含状态与增删行数）
 */
public record GitBranchCompare(boolean ok, String error, int ahead, int behind,
                               List<GitHistory.Commit> aheadCommits,
                               List<GitHistory.Commit> behindCommits,
                               List<ChangedFile> changedFiles) {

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
     * 一个差异文件。
     *
     * @param path      仓库内相对路径（{@code /} 分隔）；重命名 / 复制取新路径
     * @param status    单字母状态：{@code A} 新增 / {@code M} 修改 / {@code D} 删除 /
     *                  {@code R} 重命名 / {@code C} 复制 / {@code T} 类型变化
     * @param additions 新增行数；{@code -1} 表示二进制或拿不到计数
     * @param deletions 删除行数；{@code -1} 表示二进制或拿不到计数
     */
    public record ChangedFile(String path, String status, int additions, int deletions) {

        /** 规范字段。 */
        public ChangedFile {
            status = status == null || status.isBlank() ? "M" : status.substring(0, 1);
            path = path == null ? "" : path;
        }

        /** 是否为二进制文件（git 在 {@code --numstat} 里把行数写成 {@code -}）。 */
        public boolean binary() {
            return additions < 0 || deletions < 0;
        }

        /** 是否重命名 / 复制。 */
        public boolean renamed() {
            return "R".equals(status) || "C".equals(status);
        }

        /** 文件名（路径最后一段）。 */
        public String fileName() {
            int slash = path.lastIndexOf('/');
            return slash < 0 ? path : path.substring(slash + 1);
        }

        /** 父目录（不含结尾斜杠）；空串表示文件在仓库根。 */
        public String directory() {
            int slash = path.lastIndexOf('/');
            return slash < 0 ? "" : path.substring(0, slash);
        }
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