package com.fablecode.ui.shell;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 工作区打开判定：空文件夹也是有效工作区，不能因为没有文件就显示 No folder open。
 */
class WorkbenchWorkspaceStateTest {

    /** 临时空文件夹。 */
    @TempDir
    Path emptyFolder;

    /** 有根目录即算打开；只有既无根目录又无预览文件时才进入空态。 */
    @Test
    void emptyFolderCountsAsOpenWorkspace() {
        assertTrue(Workbench.hasOpenWorkspace(emptyFolder, false, true),
            "an empty folder should be treated as an open root");
        assertFalse(Workbench.hasOpenWorkspace(null, false, true),
            "no root and no preview file means No folder open");
        assertFalse(Workbench.hasOpenWorkspace(emptyFolder.resolve("missing"), false, true),
            "deleted directory should not be treated as open");
        assertTrue(Workbench.hasOpenWorkspace(null, true, true),
            "preview fixture injected file should still be treated as open");
        assertFalse(Workbench.hasOpenWorkspace(emptyFolder, false, false),
            "scan failure should not treat an empty tree as a valid workspace");
    }
}
