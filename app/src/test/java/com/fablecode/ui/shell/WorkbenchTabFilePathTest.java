package com.fablecode.ui.shell;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/**
 * 页签 id 解析：文件预览 / 工作区 diff / 提交 diff 页签都能取到文件相对路径。
 */
class WorkbenchTabFilePathTest {

    /** 三类文件页签都解析出文件路径。 */
    @Test
    void fileTabIdsResolvePath() {
        assertEquals("src/A.java", Workbench.tabFilePath("file:src/A.java"));
        assertEquals("src/A.java", Workbench.tabFilePath("diff:src/A.java"));
        assertEquals("src/A.java", Workbench.tabFilePath("commit:abc1234:src/A.java"));
    }

    /** 会话 / 设置等非文件页签返回 null。 */
    @Test
    void nonFileTabsReturnNull() {
        assertNull(Workbench.tabFilePath("session"));
        assertNull(Workbench.tabFilePath("settings"));
        assertNull(Workbench.tabFilePath("file:"));
        assertNull(Workbench.tabFilePath("commit:abc1234"));
        assertNull(Workbench.tabFilePath(null));
    }
}