package com.fablecode.workspace;

import com.fablecode.git.GitService;
import com.fablecode.git.GitStatus;

import java.nio.file.Path;
import java.util.List;

/**
 * 一次工作区扫描的结果。
 *
 * <p>
 * 服务层只返回路径、变更标记、分支与 Git 状态；展示值（省略、图标、状态文案）由 UI 适配层决定。
 * </p>
 *
 * @param root     项目根目录（绝对路径）
 * @param files    文件列表（相对路径 + 变更标记）
 * @param folders  目录列表（相对路径）；没有文件的空目录也在这里，避免文件树漏掉它们
 * @param branches 本地分支名
 * @param remoteBranches 远程分支名（带远程名前缀，如 {@code origin/main}）
 * @param git      Git 状态
 * @param merge    合并态（进行中 / 冲突文件）
 * @param error    扫描失败原因；成功时为 {@code null}
 */
public record WorkspaceSnapshot(Path root, List<WorkspaceFile> files, List<String> folders,
                                List<String> branches, List<String> remoteBranches, GitStatus git,
                                GitService.MergeState merge, String error) {

    /**
     * 不带远程分支与合并态的快照（扫描失败等场景）。
     *
     * @param root     项目根目录
     * @param files    文件列表
     * @param folders  目录列表
     * @param branches 本地分支
     * @param git      Git 状态
     * @param error    失败原因
     */
    public WorkspaceSnapshot(Path root, List<WorkspaceFile> files, List<String> folders,
                             List<String> branches, GitStatus git, String error) {
        this(root, files, folders, branches, List.of(), git, GitService.MergeState.none(), error);
    }

    /**
     * 带远程分支、但没有合并态的快照。
     *
     * @param root           项目根目录
     * @param files          文件列表
     * @param folders        目录列表
     * @param branches       本地分支
     * @param remoteBranches 远程分支
     * @param git            Git 状态
     * @param error          失败原因
     */
    public WorkspaceSnapshot(Path root, List<WorkspaceFile> files, List<String> folders,
                             List<String> branches, List<String> remoteBranches, GitStatus git,
                             String error) {
        this(root, files, folders, branches, remoteBranches, git, GitService.MergeState.none(),
                error);
    }

    /**
     * 规范化集合，避免 UI 出现 null 分支。
     */
    public WorkspaceSnapshot {
        files = files == null ? List.of() : List.copyOf(files);
        folders = folders == null ? List.of() : List.copyOf(folders);
        branches = branches == null ? List.of() : List.copyOf(branches);
        remoteBranches = remoteBranches == null ? List.of() : List.copyOf(remoteBranches);
        git = git == null ? new GitStatus("", true, List.of(), null) : git;
        merge = merge == null ? GitService.MergeState.none() : merge;
    }

    /**
     * 扫描是否成功。
     *
     * @return 成功为 {@code true}
     */
    public boolean available() {
        return error == null;
    }

    /**
     * 当前分支名。
     *
     * @return 分支名；非仓库时为空串
     */
    public String branch() {
        return git.branch();
    }

    /**
     * 按相对路径查变更标记。
     *
     * @param path 相对路径
     * @return 标记字母；没有变更时为空串
     */
    public String markOf(String path) {
        if (path == null) {
            return "";
        }
        String normalized = path.replace('\\', '/');
        for (WorkspaceFile file : files) {
            if (file.path().equals(normalized)) {
                return file.mark();
            }
        }
        return "";
    }

    /**
     * 是否修改过（用于文件页签的 Modified 徽标）。
     *
     * @param path 相对路径
     * @return 有变更标记时为 {@code true}
     */
    public boolean modified(String path) {
        return !markOf(path).isBlank();
    }

    /**
     * 文件总数。
     *
     * @return 数量
     */
    public int fileCount() {
        return files.size();
    }
}
