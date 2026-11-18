package com.fablecode.workspace;

import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

/** 无计时等待的扫描调度测试，覆盖合并、目录竞态和关闭。 */
class WorkspaceRefreshGateTest {
    /** 定时 tick 不积压，手动连点最多补刷一次。 */
    @Test void coalescesRequests() {
        var gate = new WorkspaceRefreshGate();
        gate.switchRoot(Path.of("a"));
        var ticket = gate.request(false);
        assertNotNull(ticket);
        for (int i = 0; i < 100; i++) assertNull(gate.request(false));
        assertFalse(gate.complete());
        assertNotNull(gate.request(true));
        for (int i = 0; i < 100; i++) assertNull(gate.request(true));
        assertTrue(gate.complete());
        assertNotNull(gate.request(true));
        assertFalse(gate.complete());
    }

    /** A→B→A 也不能接受第一次 A 的旧结果。 */
    @Test void rejectsStaleWorkspaceEvenAfterReturning() {
        var gate = new WorkspaceRefreshGate();
        gate.switchRoot(Path.of("a"));
        var old = gate.request(true);
        gate.switchRoot(Path.of("b"));
        gate.switchRoot(Path.of("a"));
        assertFalse(gate.accepts(old));
        assertNull(gate.request(true));
        assertTrue(gate.complete());
        var current = gate.request(true);
        assertTrue(gate.accepts(current));
        assertEquals(Path.of("a"), current.root());
    }

    /** 关闭时丢弃在途结果和补刷，不允许重新启动。 */
    @Test void closeInvalidatesEverything() {
        var gate = new WorkspaceRefreshGate();
        gate.switchRoot(Path.of("a"));
        var ticket = gate.request(true);
        gate.request(true);
        gate.close();
        assertFalse(gate.accepts(ticket));
        assertFalse(gate.complete());
        assertNull(gate.request(true));
    }

    /** 同目录重复设置不会误伤当前扫描。 */
    @Test void sameRootKeepsTicketValid() {
        var gate = new WorkspaceRefreshGate();
        assertNull(gate.request(true));
        gate.switchRoot(Path.of("a"));
        var ticket = gate.request(true);
        gate.switchRoot(Path.of("a"));
        assertTrue(gate.accepts(ticket));
        assertFalse(gate.complete());
    }
}
