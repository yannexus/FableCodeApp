package com.fablecode.ui.shell;

import com.fablecode.git.GitStatus;
import com.fablecode.workspace.WorkspaceFile;
import com.fablecode.workspace.WorkspaceSnapshot;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 工作区服务结果 → 界面展示模型。
 */
class WorkspaceModelMapperTest {

    /**
     * porcelain 变更按暂存 / 未暂存 / 未跟踪分组。
     */
    @Test
    void snapshotGroupsPorcelainChanges() {
        GitStatus status = new GitStatus("main", false, List.of(
                "M  src/A.java",
                " A src/B.java",
                " D src/C.java",
                "?? docs/new.md"), null, 1, 2);
        WorkspaceSnapshot workspace = snapshot(status);

        WorkbenchModel.GitSnapshot result = WorkspaceModelMapper.snapshot(workspace);
        assertEquals("main", result.branch());
        assertEquals(1, result.ahead());
        assertEquals(2, result.behind());
        assertEquals(WorkbenchModel.GitState.CHANGES, result.state());
        assertEquals(1, result.staged().size());
        assertEquals("src/A.java", result.staged().get(0).path());
        assertEquals(2, result.unstaged().size());
        assertEquals("A", result.unstaged().get(0).status());
        assertEquals("D", result.unstaged().get(1).status());
        assertEquals(1, result.untracked().size());
        assertEquals("U", result.untracked().get(0).status());
    }

    /**
     * 无变更时是干净工作区，而不是「有变更但列表为空」。
     */
    @Test
    void snapshotCleanWhenNoChanges() {
        WorkbenchModel.GitSnapshot result = WorkspaceModelMapper
                .snapshot(snapshot(new GitStatus("main", true, List.of(), null)));
        assertEquals(WorkbenchModel.GitState.CLEAN, result.state());
        assertTrue(result.staged().isEmpty());
        assertTrue(result.unstaged().isEmpty());
        assertTrue(result.untracked().isEmpty());
    }

    /**
     * git 读取失败时落到非仓库态。
     */
    @Test
    void snapshotNoRepoWhenGitFailed() {
        WorkbenchModel.GitSnapshot result = WorkspaceModelMapper
                .snapshot(snapshot(new GitStatus("", true, List.of(), "not a git repository")));
        assertEquals(WorkbenchModel.GitState.NO_REPO, result.state());
    }

    /**
     * 分支列表只把当前分支标为选中。
     */
    @Test
    void branchesMarksCurrentBranch() {
        List<WorkbenchModel.Branch> branches = WorkspaceModelMapper
                .branches(List.of("main", "dev"), "dev");
        assertEquals(2, branches.size());
        assertFalse(branches.get(0).current());
        assertTrue(branches.get(1).current());
    }

    /**
     * 文件列表保留路径与变更标记。
     */
    @Test
    void filesKeepsPathAndMark() {
        List<String[]> rows = WorkspaceModelMapper.files(List.of(
                new WorkspaceFile("src/A.java", "M"),
                new WorkspaceFile("README.md", "")));
        assertEquals(2, rows.size());
        assertArrayEquals(new String[] {"src/A.java", "M"}, rows.get(0));
        assertArrayEquals(new String[] {"README.md", ""}, rows.get(1));
    }

    /**
     * 构造只带 Git 状态的工作区快照。
     *
     * @param status Git 状态
     * @return 快照
     */
    private static WorkspaceSnapshot snapshot(GitStatus status) {
        return new WorkspaceSnapshot(Path.of("."), List.of(), List.of(), List.of(), status, null);
    }
}
