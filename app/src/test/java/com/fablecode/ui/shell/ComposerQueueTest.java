package com.fablecode.ui.shell;

import com.fablecode.attachment.ComposerPayload;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 输入器待发送队列：上限、顺序、按 id 删除与清空。 */
class ComposerQueueTest {

    /** 入队按先进先出，快照保留原始载荷。 */
    @Test
    void keepsFifoOrderAndPayload() {
        ComposerQueue queue = new ComposerQueue();
        ComposerQueue.Entry first = queue.add(new ComposerPayload("first", List.of()));
        ComposerQueue.Entry second = queue.add(new ComposerPayload("second", List.of()));

        assertNotNull(first);
        assertNotNull(second);
        assertTrue(first.id() < second.id());
        assertEquals(List.of(first, second), queue.snapshot());

        assertEquals(first, queue.pollFirst());
        assertEquals(List.of(second), queue.snapshot());
        assertEquals(second, queue.pollFirst());
        assertNull(queue.pollFirst());
        assertTrue(queue.isEmpty());
    }

    /** 满 10 条后拒绝入队，删除一条后可以继续加。 */
    @Test
    void rejectsWhenFull() {
        ComposerQueue queue = new ComposerQueue();
        for (int i = 0; i < ComposerQueue.MAX_SIZE; i++) {
            assertNotNull(queue.add(new ComposerPayload("message " + i, List.of())));
        }
        assertTrue(queue.isFull());
        assertNull(queue.add(new ComposerPayload("overflow", List.of())));
        assertEquals(ComposerQueue.MAX_SIZE, queue.size());

        assertTrue(queue.remove(queue.snapshot().get(3).id()));
        assertFalse(queue.isFull());
        assertNotNull(queue.add(new ComposerPayload("after remove", List.of())));
    }

    /** 空载荷不接收；按 id 删除对重复文本也生效。 */
    @Test
    void ignoresEmptyPayloadAndRemovesById() {
        ComposerQueue queue = new ComposerQueue();
        assertNull(queue.add(null));
        assertNull(queue.add(new ComposerPayload("   ", List.of())));

        ComposerQueue.Entry first = queue.add(new ComposerPayload("same", List.of()));
        ComposerQueue.Entry second = queue.add(new ComposerPayload("same", List.of()));
        assertTrue(queue.remove(second.id()));

        assertEquals(List.of(first), queue.snapshot());
        assertFalse(queue.remove(second.id()));
    }

    /** 清空后快照为空。 */
    @Test
    void clearDropsEverything() {
        ComposerQueue queue = new ComposerQueue();
        queue.add(new ComposerPayload("one", List.of()));
        queue.add(new ComposerPayload("two", List.of()));

        queue.clear();

        assertTrue(queue.isEmpty());
        assertTrue(queue.snapshot().isEmpty());
    }
}
