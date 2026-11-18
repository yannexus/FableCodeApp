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
            "空文件夹有真实根目录，必须视为已打开");
        assertFalse(Workbench.hasOpenWorkspace(null, false, true),
            "没有根目录且没有预览文件时才显示 No folder open");
        assertFalse(Workbench.hasOpenWorkspace(emptyFolder.resolve("missing"), false, true),
            "目录已被删除时不能继续按已打开处理");
        assertTrue(Workbench.hasOpenWorkspace(null, true, true),
            "预览 fixture 已注入文件时仍按已打开处理");
        assertFalse(Workbench.hasOpenWorkspace(emptyFolder, false, false),
            "扫描失败时不能把空树当成有效工作区");
    }
}
