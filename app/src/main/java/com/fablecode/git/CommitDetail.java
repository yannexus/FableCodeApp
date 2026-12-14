package com.fablecode.git;

import java.util.List;

/**
 * 单条提交的详情：完整提交正文 + 变更文件清单（状态字母与增删行数）。
 *
 * <p>列表页只需要一列单行字段，正文与文件清单一律按选中提交单独读取：超大仓库里
 * 「先把所有提交的正文都读出来」既慢又占内存。正文与文件清单来自两条独立命令的合并，
 * 因此解析失败时允许「有正文、没文件」这种半成品状态。</p>
 *
 * @param body      提交正文（{@code %B}，已去掉尾部空行）；空串表示没有正文
 * @param files     变更文件（按 git 输出顺序）；空表示这次提交没有可展示的改动（如合并提交）
 * @param truncated 文件清单是否因超出上限被截断
 * @param error     失败原因；成功时为空串
 */
public record CommitDetail(String body, List<FileChange> files, boolean truncated, String error) {

    /** 规范字段：{@code null} 一律折成空值，避免界面到处判空。 */
    public CommitDetail {
        body = body == null ? "" : body.strip();
        files = files == null ? List.of() : List.copyOf(files);
        error = error == null ? "" : error;
    }

    /**
     * 读取失败的结果。
     *
     * @param error 失败原因
     * @return 详情
     */
    public static CommitDetail failed(String error) {
        return new CommitDetail("", List.of(), false, error);
    }

    /** 读取是否成功。 */
    public boolean available() {
        return error.isEmpty();
    }

    /**
     * 一个变更文件。
     *
     * @param status    单字母状态：{@code A} 新增 / {@code M} 修改 / {@code D} 删除 /
     *                  {@code R} 重命名 / {@code C} 复制 / {@code T} 类型变化
     * @param path      仓库内相对路径（{@code /} 分隔）；重命名 / 复制取新路径
     * @param additions 新增行数；{@code -1} 表示二进制或拿不到计数
     * @param deletions 删除行数；{@code -1} 表示二进制或拿不到计数
     */
    public record FileChange(String status, String path, int additions, int deletions) {

        /** 规范字段。 */
        public FileChange {
            status = status == null || status.isBlank() ? "M" : status.substring(0, 1);
            path = path == null ? "" : path;
        }

        /** 是否为二进制文件（git 在 {@code --numstat} 里把行数写成 {@code -}）。 */
        public boolean binary() {
            return additions < 0 || deletions < 0;
        }

        /** 是否重命名 / 复制：这类条目在 numstat 里的路径形态与 name-status 不同，不做对齐。 */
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
}
