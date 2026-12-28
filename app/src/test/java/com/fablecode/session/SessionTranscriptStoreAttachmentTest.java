package com.fablecode.session;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.attachment.AttachmentStore;
import com.fablecode.attachment.FileAttachment;
import com.fablecode.attachment.ImageAttachment;
import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 图片附件随会话快照持久化，且不在 JSON 里嵌 base64。 */
class SessionTranscriptStoreAttachmentTest {

    @TempDir
    Path tempDir;

    /** 保存后重新加载：字节与展示名一致。 */
    @Test
    void roundTripsImageAttachment() throws Exception {
        AttachmentStore store = new AttachmentStore(tempDir.resolve("attachments"));
        SessionTranscriptStore transcripts = new SessionTranscriptStore(
                new ObjectMapper(), tempDir.resolve("sessions"), store);
        byte[] png = new byte[] {1, 2, 3, 4, 5};
        ImageAttachment image = new ImageAttachment(null, "image/png", png, 3, 3, "shot.png");
        ChatMessage message = ChatMessage.user("look", "10:24", List.of(image));

        transcripts.save("s-1", List.of(message));
        List<ConversationItem> loaded = transcripts.load("s-1");

        assertEquals(1, loaded.size());
        assertTrue(loaded.get(0) instanceof ChatMessage);
        ChatMessage restored = (ChatMessage) loaded.get(0);
        assertEquals(1, restored.attachments().size());
        ImageAttachment copy = restored.attachments().get(0);
        assertArrayEquals(png, copy.bytes());
        assertEquals("shot.png", copy.name());
        assertEquals(image.id(), copy.id());
    }

    /** 快照里只存摘要与元数据，不存 base64。 */
    @Test
    void transcriptStoresReferenceNotBase64() throws Exception {
        AttachmentStore store = new AttachmentStore(tempDir.resolve("attachments"));
        SessionTranscriptStore transcripts = new SessionTranscriptStore(
                new ObjectMapper(), tempDir.resolve("sessions"), store);
        ImageAttachment image = new ImageAttachment(null, "image/png",
                new byte[] {9, 8, 7}, 1, 1, "x.png");
        transcripts.save("s-2", List.of(ChatMessage.user("", "10:24", List.of(image))));

        java.nio.file.Path snapshot = transcripts.fileFor("s-2");
        String json;
        try (java.util.zip.GZIPInputStream gzip = new java.util.zip.GZIPInputStream(
                java.nio.file.Files.newInputStream(snapshot))) {
            json = new String(gzip.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        assertTrue(json.contains("\"images\""));
        assertTrue(json.contains(image.id()));
        assertTrue(!json.contains("CQcH"), "base64 payload must not land in the transcript");
    }

    /** 文件引用只存路径与元数据；文件删除后仍能还原成 File unavailable。 */
    @Test
    void roundTripsFileAttachmentMetadata() throws Exception {
        AttachmentStore store = new AttachmentStore(tempDir.resolve("attachments"));
        SessionTranscriptStore transcripts = new SessionTranscriptStore(
                new ObjectMapper(), tempDir.resolve("sessions"), store);
        Path file = Files.writeString(tempDir.resolve("notes.txt"), "hello");
        FileAttachment attachment = FileAttachment.of(file, tempDir);
        ChatMessage message = ChatMessage.user("", "10:24", List.of(), List.of(attachment));

        transcripts.save("s-3", List.of(message));
        List<ConversationItem> loaded = transcripts.load("s-3");

        assertEquals(1, loaded.size());
        ChatMessage restored = (ChatMessage) loaded.get(0);
        assertEquals(1, restored.files().size());
        assertEquals("notes.txt", restored.files().get(0).name());
        assertEquals("notes.txt", restored.files().get(0).displayPath());
        assertTrue(restored.files().get(0).isAvailable());

        Files.delete(file);
        ChatMessage afterDelete = (ChatMessage) transcripts.load("s-3").get(0);
        assertEquals(1, afterDelete.files().size());
        assertTrue(!afterDelete.files().get(0).isAvailable(),
                "deleted files keep their metadata but report unavailable");
    }
}
