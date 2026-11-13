package com.fablecode.ui.shell;

import com.fablecode.acp.AcpSessionService;
import org.junit.jupiter.api.Test;

import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 服务事件合并：相邻文本只渲染一次，顺序与边界不被改写。
 */
class SessionEventCoalescingTest {

    /**
     * 相邻文本块合并成一个增量，减少重复 Markdown 重建。
     */
    @Test
    void mergesAdjacentTextChunks() {
        Queue<AcpSessionService.Event> queue = new ConcurrentLinkedQueue<>();
        queue.add(new AcpSessionService.Event.TextChunk("Hel"));
        queue.add(new AcpSessionService.Event.TextChunk("lo"));
        queue.add(new AcpSessionService.Event.ThoughtChunk("think"));

        assertEquals(new AcpSessionService.Event.TextChunk("Hello"),
                SessionController.coalesceNext(queue));
        assertEquals(new AcpSessionService.Event.ThoughtChunk("think"),
                SessionController.coalesceNext(queue));
        assertNull(SessionController.coalesceNext(queue));
    }

    /**
     * 文本与工具事件交替时保持原顺序，不把工具事件吞掉。
     */
    @Test
    void keepsBoundaryBetweenTextAndToolEvents() {
        Queue<AcpSessionService.Event> queue = new ConcurrentLinkedQueue<>();
        queue.add(new AcpSessionService.Event.TextChunk("a"));
        queue.add(new AcpSessionService.Event.Completed("end_turn"));
        queue.add(new AcpSessionService.Event.TextChunk("b"));

        assertEquals(new AcpSessionService.Event.TextChunk("a"),
                SessionController.coalesceNext(queue));
        assertEquals(new AcpSessionService.Event.Completed("end_turn"),
                SessionController.coalesceNext(queue));
        assertEquals(new AcpSessionService.Event.TextChunk("b"),
                SessionController.coalesceNext(queue));
    }

    /**
     * 思考块只合并同类，不跨到正文。
     */
    @Test
    void mergesThoughtChunksSeparately() {
        Queue<AcpSessionService.Event> queue = new ConcurrentLinkedQueue<>();
        queue.add(new AcpSessionService.Event.ThoughtChunk("a"));
        queue.add(new AcpSessionService.Event.ThoughtChunk("b"));
        queue.add(new AcpSessionService.Event.TextChunk("c"));

        assertEquals(new AcpSessionService.Event.ThoughtChunk("ab"),
                SessionController.coalesceNext(queue));
        assertEquals(new AcpSessionService.Event.TextChunk("c"),
                SessionController.coalesceNext(queue));
    }
}
