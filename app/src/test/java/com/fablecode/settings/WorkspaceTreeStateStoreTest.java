package com.fablecode.settings;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 文件树视图状态存储：按工作区存取、去重、裁剪上限，损坏文件降级为空表。
 */
class WorkspaceTreeStateStoreTest {

    /** 临时目录。 */
    @TempDir
    Path temp;

    /**
     * 存取往返：展开 / 选中 / 页签顺序与激活页都保留。
     *
     * @throws Exception IO
     */
    @Test
    void savesAndLoadsPerWorkspace() throws Exception {
        Path file = temp.resolve("workspace.json");
        WorkspaceTreeStateStore store = new WorkspaceTreeStateStore(new ObjectMapper(), file);
        WorkspaceTreeStateStore.State state = new WorkspaceTreeStateStore.State(
            List.of("src", "src/main", "src"), "src/main/A.java",
            List.of("src/main/A.java", "docs/README.md"), "docs/README.md",
            List.of("ses_1", "ses_2", "ses_1"), "ses_2");

        store.save("D:/work/one", state);
        store.save("D:/work/two", WorkspaceTreeStateStore.State.empty());

        WorkspaceTreeStateStore.State loaded = store.load("D:/work/one");
        assertEquals(List.of("src", "src/main"), loaded.expanded(), "展开目录应去重保序");
        assertEquals("src/main/A.java", loaded.selected(), "选中文件应保留");
        assertEquals(List.of("src/main/A.java", "docs/README.md"), loaded.openFiles(), "页签顺序应保留");
        assertEquals("docs/README.md", loaded.activeFile(), "激活页签应保留");
        assertEquals(List.of("ses_1", "ses_2"), loaded.openSessions(), "会话页签应去重保序");
        assertEquals("ses_2", loaded.activeSession(), "激活会话应保留");
        assertEquals(WorkspaceTreeStateStore.State.empty(), store.load("D:/work/absent"), "未记录的工作区应为空状态");
    }

    /**
     * 旧版 workspace.json 没有会话字段：按空表 / 空串读入，不抛异常。
     *
     * @throws Exception IO
     */
    @Test
    void legacyFileWithoutSessionFieldsLoadsEmptySessions() throws Exception {
        Path file = temp.resolve("workspace.json");
        Files.writeString(file, "[{\"workspace\":\"D:/work/old\",\"expanded\":[\"src\"],"
            + "\"selected\":\"src/A.java\",\"openFiles\":[\"src/A.java\"],"
            + "\"activeFile\":\"src/A.java\"}]");
        WorkspaceTreeStateStore store = new WorkspaceTreeStateStore(new ObjectMapper(), file);
        WorkspaceTreeStateStore.State loaded = store.load("D:/work/old");
        assertEquals(List.of("src/A.java"), loaded.openFiles(), "旧字段应继续生效");
        assertEquals("src/A.java", loaded.activeFile(), "旧激活文件应继续生效");
        assertEquals(List.of(), loaded.openSessions(), "缺失的会话列表应为空");
        assertEquals("", loaded.activeSession(), "缺失的激活会话应为空串");
    }

    /**
     * 第一个条目就是上次打开的工作区；remember 只改变顺序，不覆盖已保存的树状态。
     *
     * @throws Exception IO
     */
    @Test
    void currentWorkspaceFollowsMostRecentUse() throws Exception {
        Path file = temp.resolve("workspace.json");
        WorkspaceTreeStateStore store = new WorkspaceTreeStateStore(new ObjectMapper(), file);
        store.save("D:/work/one", new WorkspaceTreeStateStore.State(
            List.of("src"), "src/A.java", List.of("src/A.java"), "src/A.java"));
        store.save("D:/work/two", WorkspaceTreeStateStore.State.empty());
        assertEquals("D:/work/two", store.currentWorkspace(), "最新写入的工作区应在最前");

        store.remember("D:/work/one");
        assertEquals("D:/work/one", store.currentWorkspace(), "remember 应把工作区置顶");
        assertEquals(List.of("src"), store.load("D:/work/one").expanded(),
            "remember 不能清掉已有展开状态");
        assertEquals(List.of("src/A.java"), store.load("D:/work/one").openFiles(),
            "remember 不能清掉已保存的页签");
    }

    /**
     * 超过上限时按最近写入裁剪。
     *
     * @throws Exception IO
     */
    @Test
    void trimsToMaxEntries() throws Exception {
        Path file = temp.resolve("workspace.json");
        WorkspaceTreeStateStore store = new WorkspaceTreeStateStore(new ObjectMapper(), file);
        for (int index = 0; index <= WorkspaceTreeStateStore.MAX_ENTRIES; index++) {
            store.save("D:/work/" + index, WorkspaceTreeStateStore.State.empty());
        }
        assertTrue(Files.isRegularFile(file), "状态文件应已写出");
        assertEquals(WorkspaceTreeStateStore.State.empty(), store.load("D:/work/0"),
            "最旧的条目应被裁剪");
        assertEquals(List.of(), store.load("D:/work/" + WorkspaceTreeStateStore.MAX_ENTRIES).expanded(),
            "最新条目应仍可读");
    }

    /**
     * 文件损坏时降级为空状态，不抛异常。
     *
     * @throws Exception IO
     */
    @Test
    void corruptFileDegradesToEmpty() throws Exception {
        Path file = temp.resolve("workspace.json");
        Files.writeString(file, "{ not json");
        WorkspaceTreeStateStore store = new WorkspaceTreeStateStore(new ObjectMapper(), file);
        assertEquals(WorkspaceTreeStateStore.State.empty(), store.load("D:/work/one"));
    }
}
