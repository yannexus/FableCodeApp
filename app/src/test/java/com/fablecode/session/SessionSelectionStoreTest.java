package com.fablecode.session;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 会话级选择存储：写读往返、空记录不落盘、损坏文件回退空记录。
 */
class SessionSelectionStoreTest {

    /** 每个用例独立的临时目录。 */
    @TempDir
    Path tempDir;

    /** 写进去的选择必须能原样读回来（含三类列表）。 */
    @Test
    void roundTripsSelection() {
        SessionSelectionStore store = new SessionSelectionStore(new ObjectMapper(), tempDir);
        SessionSelection selection = new SessionSelection(
                "b", List.of("a", "b"), "high",
                List.of(new SessionThoughtLevel("high", "High", "")),
                "review",
                List.of(new SessionMode("review", "Review", "")));

        store.save("sess_1", selection);
        SessionSelection loaded = store.load("sess_1");

        assertEquals("b", loaded.model());
        assertEquals(List.of("a", "b"), loaded.models());
        assertEquals("high", loaded.effort());
        assertEquals(1, loaded.effortLevels().size());
        assertEquals("high", loaded.effortLevels().get(0).value());
        assertEquals("review", loaded.mode());
        assertEquals(1, loaded.modes().size());
        assertEquals("review", loaded.modes().get(0).id());
    }

    /** 空记录不写文件：避免为「什么都没选过」的会话留空壳。 */
    @Test
    void skipsBlankSelection() {
        SessionSelectionStore store = new SessionSelectionStore(new ObjectMapper(), tempDir);
        store.save("sess_blank", SessionSelection.EMPTY);

        assertFalse(Files.exists(store.fileFor("sess_blank")), "空记录不应落盘");
    }

    /** 文件缺失 / 损坏 / 版本不符都回退空记录，不抛异常。 */
    @Test
    void returnsEmptyWhenFileIsMissingOrBroken() throws Exception {
        SessionSelectionStore store = new SessionSelectionStore(new ObjectMapper(), tempDir);
        assertTrue(store.load("never_saved").isBlank(), "缺失文件应回退空记录");

        Path file = store.fileFor("sess_broken");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{ this is not json");
        assertTrue(store.load("sess_broken").isBlank(), "损坏文件应回退空记录");

        Files.writeString(file, "{\"version\":99,\"sessionId\":\"sess_broken\",\"model\":\"a\"}");
        assertTrue(store.load("sess_broken").isBlank(), "版本不符应回退空记录");
    }

    /** 同一会话重复保存覆盖旧值，不追加。 */
    @Test
    void replacesPreviousSelection() {
        SessionSelectionStore store = new SessionSelectionStore(new ObjectMapper(), tempDir);
        store.save("sess_2", new SessionSelection("a", List.of("a"), "", List.of(), "", List.of()));
        store.save("sess_2", new SessionSelection("b", List.of("a", "b"), "", List.of(), "", List.of()));

        assertEquals("b", store.load("sess_2").model());
    }
}