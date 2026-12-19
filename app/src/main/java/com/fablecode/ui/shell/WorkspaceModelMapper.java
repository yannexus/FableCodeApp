package com.fablecode.ui.shell;

import com.fablecode.git.GitService;
import com.fablecode.git.GitStatus;
import com.fablecode.workspace.WorkspaceFile;
import com.fablecode.workspace.WorkspaceSnapshot;

import java.util.ArrayList;
import java.util.List;

/**
 * 工作区服务结果 → 界面展示模型。
 *
 * <p>
 * UI 不解析 porcelain 输出，也不接触文件系统：所有「字母 / 分组 / 相对路径」的整理都在这里完成，
 * 视图只拿到 {@link WorkbenchModel} 类型。
 * </p>
 */
final class WorkspaceModelMapper {

    /** 工具类禁止实例化。 */
    private WorkspaceModelMapper() {
    }

    /**
     * 文件树条目（路径 + 标记）。
     *
     * @param files 服务结果
     * @return {path, mark} 列表
     */
    static List<String[]> files(List<WorkspaceFile> files) {
        List<String[]> rows = new ArrayList<>();
        for (WorkspaceFile file : files) {
            rows.add(new String[] {file.path(), file.mark()});
        }
        return rows;
    }

    /**
     * 本地分支 → 分支条浮层。
     *
     * @param branches 分支名
     * @param current  当前分支
     * @return 分支模型
     */
    static List<WorkbenchModel.Branch> branches(List<String> branches, String current) {
        return branches(branches, List.of(), current);
    }

    /**
     * 本地 + 远程分支 → 分支条浮层（本地在前、远程在后，各自保持服务层顺序）。
     *
     * @param branches       本地分支名
     * @param remoteBranches 远程分支名（带远程前缀）
     * @param current        当前分支
     * @return 分支模型
     */
    static List<WorkbenchModel.Branch> branches(List<String> branches, List<String> remoteBranches,
                                                String current) {
        List<WorkbenchModel.Branch> result = new ArrayList<>();
        String active = current == null ? "" : current;
        if (branches != null) {
            for (String branch : branches) {
                result.add(new WorkbenchModel.Branch(branch, branch.equals(active), false));
            }
        }
        if (remoteBranches != null) {
            for (String branch : remoteBranches) {
                result.add(new WorkbenchModel.Branch(branch, false, true));
            }
        }
        return result;
    }

    /**
     * Git 状态 → 右栏快照。
     *
     * @param workspace 工作区快照
     * @return 快照（非仓库 / 干净 / 有变更）
     */
    static WorkbenchModel.GitSnapshot snapshot(WorkspaceSnapshot workspace) {
        GitStatus status = workspace.git();
        if (!status.available()) {
            return new WorkbenchModel.GitSnapshot("", 0, 0, List.of(), List.of(), List.of(),
                    WorkbenchModel.GitState.NO_REPO, false, List.of(), List.of(), List.of(),
                    GitService.MergeState.Operation.NONE);
        }
        List<WorkbenchModel.GitChange> staged = new ArrayList<>();
        List<WorkbenchModel.GitChange> unstaged = new ArrayList<>();
        List<WorkbenchModel.GitChange> untracked = new ArrayList<>();
        for (String line : status.changes()) {
            if (line == null || line.length() < 3) {
                continue;
            }
            String xy = line.substring(0, 2);
            String path = pathOf(line.substring(2));
            if (path.isBlank()) {
                continue;
            }
            if ("??".equals(xy)) {
                untracked.add(new WorkbenchModel.GitChange(path, "U"));
                continue;
            }
            char index = xy.charAt(0);
            char worktree = xy.charAt(1);
            if (index != ' ' && index != '?') {
                staged.add(new WorkbenchModel.GitChange(path, letter(index)));
            }
            if (worktree != ' ' && worktree != '?') {
                unstaged.add(new WorkbenchModel.GitChange(path, letter(worktree)));
            }
        }
        boolean clean = staged.isEmpty() && unstaged.isEmpty() && untracked.isEmpty();
        return new WorkbenchModel.GitSnapshot(status.branch(), status.ahead(), status.behind(),
                staged, unstaged, untracked,
                clean ? WorkbenchModel.GitState.CLEAN : WorkbenchModel.GitState.CHANGES,
                workspace.merge().merging(), workspace.merge().conflicts(),
                status.stashes(), status.tags(), workspace.merge().operation());
    }

    /**
     * 协议状态字母 → 面板支持的四种字母。
     *
     * @param value 状态字母
     * @return M / A / D / U
     */
    private static String letter(char value) {
        return switch (value) {
            case 'A', 'C' -> "A";
            case 'D' -> "D";
            case 'U' -> "U";
            default -> "M";
        };
    }

    /**
     * 从 porcelain 行的路径段取真实路径（处理重命名与引号）。
     *
     * @param raw 路径段
     * @return 相对路径
     */
    private static String pathOf(String raw) {
        return com.fablecode.git.GitPaths.parse(raw);
    }
}
