package com.fablecode.attachment;

import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 只有文件也能发送；载荷字段统一不可变。 */
class ComposerPayloadFileTest {

    /** 空文本 + 文件不算空载荷。 */
    @Test
    void filesOnlyIsSendable() {
        FileAttachment file = FileAttachment.missing(
                Path.of("notes.txt"), "notes.txt", "notes.txt", true);

        ComposerPayload payload = new ComposerPayload("", List.of(), List.of(file));

        assertFalse(payload.isEmpty());
        assertEquals(1, payload.files().size());
        assertTrue(payload.images().isEmpty());
    }

    /** 纯文本载荷的文件列表为空，不是 null；旧的双参数构造仍然可用。 */
    @Test
    void keepsLegacyConstructors() {
        assertTrue(ComposerPayload.text("hi").files().isEmpty());
        assertEquals(0, new ComposerPayload("hi", List.of()).files().size());
        assertTrue(ComposerPayload.text("   ").isEmpty());
    }

    /** 列表参数为 null 时归一为空表。 */
    @Test
    void normalizesNulls() {
        ComposerPayload payload = new ComposerPayload(null, null, null);
        assertEquals("", payload.text());
        assertTrue(payload.images().isEmpty());
        assertTrue(payload.files().isEmpty());
        assertTrue(payload.isEmpty());
    }
}