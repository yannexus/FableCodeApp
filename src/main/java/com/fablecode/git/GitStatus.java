package com.fablecode.git;

import java.util.List;

/**
 * 只读 Git 状态快照。
 *
 * @param branch  当前分支；无法解析时为空字符串
 * @param clean   工作区是否干净
 * @param changes 变更行（{@code git status --porcelain} 原样）
 * @param error   失败原因；成功时为 {@code null}
 */
public record GitStatus(String branch, boolean clean, List<String> changes, String error) {

    /**
     * 归一化集合与空值。
     */
    public GitStatus {
        branch = branch == null ? "" : branch;
        changes = changes == null ? List.of() : List.copyOf(changes);
    }

    /**
     * 是否读取成功。
     *
     * @return 成功为 {@code true}
     */
    public boolean available() {
        return error == null;
    }
}
