package com.fablecode.git;

import java.util.List;

/**
 * 只读 Git 状态快照。
 *
 * @param branch  当前分支；无法解析时为空字符串
 * @param clean   工作区是否干净
 * @param changes 变更行（{@code git status --porcelain} 原样）
 * @param error   失败原因；成功时为 {@code null}
 * @param ahead   待推送的提交数：有上游时是领先上游的提交数，没有上游时是不在任何远端跟踪分支上的本地提交数
 * @param behind  落后上游的提交数（没有上游时为 0）
 * @param stashes 本地 stash 列表（按 git stash list 顺序）
 * @param tags    本地 tag 列表（按创建时间倒序）
 */
public record GitStatus(String branch, boolean clean, List<String> changes, String error,
                        int ahead, int behind, List<GitStash> stashes, List<GitTag> tags) {

    /**
     * 归一化集合与空值。
     */
    public GitStatus {
        branch = branch == null ? "" : branch;
        changes = changes == null ? List.of() : List.copyOf(changes);
        ahead = Math.max(0, ahead);
        behind = Math.max(0, behind);
        stashes = stashes == null ? List.of() : List.copyOf(stashes);
        tags = tags == null ? List.of() : List.copyOf(tags);
    }

    /**
     * 六参构造：没有 stash / tag 列表时为空。
     *
     * @param branch  当前分支
     * @param clean   工作区是否干净
     * @param changes 变更行
     * @param error   失败原因
     * @param ahead   待推送提交数
     * @param behind  落后提交数
     */
    public GitStatus(String branch, boolean clean, List<String> changes, String error,
                     int ahead, int behind) {
        this(branch, clean, changes, error, ahead, behind, List.of(), List.of());
    }

    /**
     * 四参构造：没有上游计数与 stash / tag 列表。
     *
     * @param branch  当前分支
     * @param clean   工作区是否干净
     * @param changes 变更行
     * @param error   失败原因
     */
    public GitStatus(String branch, boolean clean, List<String> changes, String error) {
        this(branch, clean, changes, error, 0, 0, List.of(), List.of());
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