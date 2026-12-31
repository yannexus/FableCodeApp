package com.fablecode.session;

import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.conversation.ApprovalDecision;
import com.fablecode.ui.conversation.ApprovalRequest;
import com.fablecode.ui.conversation.ApprovalResult;
import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.ErrorAction;
import com.fablecode.ui.conversation.ErrorNotice;
import com.fablecode.ui.conversation.ErrorSeverity;
import com.fablecode.ui.conversation.MessageRole;
import com.fablecode.ui.conversation.SystemNote;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolKind;
import com.fablecode.ui.conversation.ToolState;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 本地会话快照：完整往返、时间保留、缺失与损坏文件降级。
 */
class SessionTranscriptStoreTest {

    /** 临时快照目录。 */
    @TempDir
    Path directory;

    /** 消息、工具、系统提示、错误块与审批结果都能还原。 */
    @Test
    void roundTripsConversationItems() {
        SessionTranscriptStore store = store();
        List<ConversationItem> items = List.of(
                ChatMessage.user("hello", "09:42"),
                ChatMessage.agent("done", "09:43", List.of(new ToolActivity(
                        "Edit", "", "src/Main.java", ToolKind.EDIT, ToolState.COMPLETED,
                        null, "1.1s", List.of("line"), "", 5, 2)), false),
                SystemNote.warning(I18nKeys.UI_CHAT_MODE_CHANGE_FAILED),
                ErrorNotice.of(ErrorSeverity.ERROR, I18nKeys.UI_ERROR_PROMPT,
                        I18nKeys.UI_ERROR_NATIVE_DETAIL)
                    .withImpactArgs("boom")
                    .withAction(ErrorAction.openLogs(I18nKeys.UI_ERROR_OPEN_LOGS)),
                ApprovalResult.of("shell", "git status", ApprovalDecision.ALLOWED_ONCE),
                ApprovalResult.custom("shell", "rm", "custom"));

        store.save("ses_test", items);
        assertTrue(store.exists("ses_test"));

        List<ConversationItem> loaded = store.load("ses_test");
        assertEquals(items.size(), loaded.size());
        ChatMessage user = (ChatMessage) loaded.get(0);
        assertEquals(MessageRole.USER, user.role());
        assertEquals("09:42", user.time());
        ChatMessage agent = (ChatMessage) loaded.get(1);
        assertEquals("09:43", agent.time());
        assertEquals(1, agent.tools().size());
        assertEquals("1.1s", agent.tools().get(0).duration());
        assertEquals(5, agent.tools().get(0).additions());
        assertEquals(2, agent.tools().get(0).deletions());
        assertEquals(ErrorSeverity.WARNING, ((SystemNote) loaded.get(2)).severity());
        ErrorNotice error = (ErrorNotice) loaded.get(3);
        assertEquals(I18nKeys.UI_ERROR_PROMPT, error.titleKey());
        assertEquals("boom", error.impactArgs()[0]);
        assertEquals(1, error.actions().size());
        assertEquals(ApprovalDecision.ALLOWED_ONCE,
                ((ApprovalResult) loaded.get(4)).decision());
        assertTrue(((ApprovalResult) loaded.get(5)).isCustom());
    }

    /** 失败态登录入口不随快照落盘：重启后同一错误块只保留日志动作。 */
    @Test
    void dropsAuthActionOnSaveAndLoad() {
        SessionTranscriptStore store = store();
        store.save("ses_auth", List.of(
                ErrorNotice.of(ErrorSeverity.ERROR, I18nKeys.ACP_ERROR_AUTH_REQUIRED, "")
                    .withAction(ErrorAction.auth(I18nKeys.UI_ERROR_SIGN_IN))
                    .withAction(ErrorAction.openLogs(I18nKeys.UI_ERROR_OPEN_LOGS))));

        ErrorNotice restored = (ErrorNotice) store.load("ses_auth").get(0);
        assertEquals(1, restored.actions().size());
        assertEquals(com.fablecode.ui.conversation.ErrorActionKind.OPEN_LOGS,
                restored.actions().get(0).kind());
    }

    /** 待审批请求重启后按已取消保留，避免恢复出无法应答的按钮。 */
    @Test
    void convertsPendingApprovalToCancelledResult() {
        SessionTranscriptStore store = store();
        store.save("ses_approval", List.of(new ApprovalRequest(
                "req", "shell", "git status", "git status", List.of(), 0)));

        ConversationItem restored = store.load("ses_approval").get(0);
        ApprovalResult result = (ApprovalResult) restored;
        assertEquals(ApprovalDecision.CANCELLED, result.decision());
        assertEquals("shell", result.toolName());
    }

    /** 落盘时仍在 running / queued 的工具，恢复后必须收敛为已取消，否则行内扫光会一直转。 */
    @Test
    void convertsActiveToolToCancelledOnLoad() {
        SessionTranscriptStore store = store();
        store.save("ses_tool", List.of(ChatMessage.agent("", "", List.of(
                new ToolActivity("Bash", "", "mvn test", ToolKind.COMMAND,
                        ToolState.RUNNING, null, "", List.of()),
                new ToolActivity("Task", "", "worker", ToolKind.SUBAGENT,
                        ToolState.QUEUED, null, "", List.of())), false)));

        ChatMessage restored = (ChatMessage) store.load("ses_tool").get(0);
        assertEquals(ToolState.CANCELLED, restored.tools().get(0).state());
        assertEquals(ToolState.CANCELLED, restored.tools().get(1).state());
    }

    /** 缺失文件与非法会话 ID 都返回空表。 */
    @Test
    void returnsEmptyForMissingOrBlankSession() {
        SessionTranscriptStore store = store();
        assertFalse(store.exists("ses_missing"));
        assertEquals(List.of(), store.load("ses_missing"));
        assertEquals(List.of(), store.load("  "));
        store.save("  ", List.of(ChatMessage.user("x", "")));
        assertFalse(store.exists("  "));
    }

    /** 损坏文件不向界面抛异常。 */
    @Test
    void ignoresCorruptFile() throws Exception {
        SessionTranscriptStore store = store();
        store.save("ses_corrupt", List.of(ChatMessage.user("x", "10:00")));
        Files.writeString(store.fileFor("ses_corrupt"), "{not json");

        assertEquals(List.of(), store.load("ses_corrupt"));
    }

    /** 旧版快照没有增删行字段时按未知处理，不误显示 +0 -0。 */
    @Test
    void legacySnapshotWithoutLineStatsLoadsAsUnknown() throws Exception {
        SessionTranscriptStore store = store();
        Files.writeString(store.fileFor("ses_legacy"), """
                {"version":1,"sessionId":"ses_legacy","savedAt":"2026-12-01T00:00:00Z",
                 "items":[{"type":"message","role":"AGENT","time":"09:43","markdown":"",
                           "streaming":false,"tools":[{"name":"Edit","nameKey":"",
                           "target":"src/Main.java","kind":"EDIT","state":"COMPLETED",
                           "duration":"1.0s","detailLines":[],"command":""}]}]}
                """);
        ChatMessage restored = (ChatMessage) store.load("ses_legacy").get(0);
        assertEquals(1, restored.tools().size());
        ToolActivity tool = restored.tools().get(0);
        assertTrue(!tool.hasLineStats());
        assertEquals(-1, tool.additions());
        assertEquals(-1, tool.deletions());
    }

    /** 新快照用无 BOM 的 UTF-8 明文 JSON 落盘供直接查看；旧版 gzip / 明文快照仍兼容读取。 */
    @Test
    void snapshotUsesReadableUtf8JsonAndStillLoadsLegacyGzip() throws Exception {
        SessionTranscriptStore store = store();
        String content = "你好，世界";
        store.save("ses_utf8", List.of(ChatMessage.user(content, "10:00")));

        byte[] raw = Files.readAllBytes(store.fileFor("ses_utf8"));
        assertEquals('{', (char) raw[0], "快照应为无 BOM 的明文 JSON");
        assertFalse(raw.length >= 3 && (raw[0] & 0xFF) == 0xEF && (raw[1] & 0xFF) == 0xBB
                && (raw[2] & 0xFF) == 0xBF, "快照不应包含 UTF-8 BOM");
        String json = new String(raw, java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(json.contains(content), "快照应为可直接查看的 UTF-8 明文");
        ChatMessage loaded = (ChatMessage) store.load("ses_utf8").get(0);
        assertEquals(content, loaded.markdown());

        String legacyJson = """
                {"version":1,"sessionId":"ses_gzip_legacy","savedAt":"2026-12-01T00:00:00Z",
                 "items":[{"type":"message","role":"USER","time":"09:42","markdown":"gzip legacy",
                           "streaming":false,"tools":[]}]}
                """;
        try (java.util.zip.GZIPOutputStream gzip = new java.util.zip.GZIPOutputStream(
                Files.newOutputStream(store.fileFor("ses_gzip_legacy")))) {
            gzip.write(legacyJson.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        }
        ChatMessage legacy = (ChatMessage) store.load("ses_gzip_legacy").get(0);
        assertEquals("gzip legacy", legacy.markdown());

        Files.writeString(store.fileFor("ses_plain"), """
                {"version":1,"sessionId":"ses_plain","savedAt":"2026-12-01T00:00:00Z",
                 "items":[{"type":"message","role":"USER","time":"09:42","markdown":"legacy",
                           "streaming":false,"tools":[]}]}
                """);
        ChatMessage plain = (ChatMessage) store.load("ses_plain").get(0);
        assertEquals("legacy", plain.markdown());
    }

    /** 旧版 64 位长文件名可读取，读取后自动迁成 16 位短名；批量迁移扫描也能处理未打开文件。 */
    @Test
    void shortFileNameAndLegacyMigration() throws Exception {
        SessionTranscriptStore store = store();
        Path legacy = directory.resolve(store.hash("ses_long") + ".json");
        Files.writeString(legacy, """
                {"version":1,"sessionId":"ses_long","savedAt":"2026-12-01T00:00:00Z",
                 "items":[{"type":"message","role":"USER","time":"09:42","markdown":"old",
                           "streaming":false,"tools":[]}]}
                """);

        assertTrue(store.exists("ses_long"), "旧长名文件应仍可识别");
        ChatMessage loaded = (ChatMessage) store.load("ses_long").get(0);
        assertEquals("old", loaded.markdown());
        assertFalse(Files.exists(legacy), "读取后旧长名文件应迁走");
        Path shortFile = store.fileFor("ses_long");
        assertTrue(Files.isRegularFile(shortFile));
        assertEquals(16, shortFile.getFileName().toString().length() - ".json".length());

        Path batchLegacy = directory.resolve(store.hash("ses_batch") + ".json");
        Files.writeString(batchLegacy, "{}");
        store.migrateLegacyFileNames();
        assertFalse(Files.exists(batchLegacy));
        assertTrue(Files.exists(store.fileFor("ses_batch")));
    }

    /** 复制快照路径：旧长名文件尚未迁移时返回真实存在的旧路径，短名存在后优先短名。 */
    @Test
    void snapshotPathPrefersExistingLegacyFileUntilMigration() throws Exception {
        SessionTranscriptStore store = store();
        Path legacy = directory.resolve(store.hash("ses_legacy_path") + ".json");
        Files.writeString(legacy, "{}");
        assertEquals(legacy.toAbsolutePath().normalize(),
                store.snapshotPath("ses_legacy_path"),
                "旧长名尚未迁移时复制路径必须指向真实存在的文件");

        Path shortFile = store.fileFor("ses_legacy_path");
        Files.writeString(shortFile, "{}");
        assertEquals(shortFile.toAbsolutePath().normalize(),
                store.snapshotPath("ses_legacy_path"),
                "短名已存在时优先返回短名路径");
    }

    /** 删除快照：文件消失、再读为空；不存在的会话返回 false。 */
    @Test
    void deletesSnapshotFile() {
        SessionTranscriptStore store = store();
        store.save("ses_delete", List.of(ChatMessage.user("x", "10:00")));
        assertTrue(store.exists("ses_delete"));

        assertTrue(store.delete("ses_delete"));

        assertFalse(store.exists("ses_delete"));
        assertEquals(List.of(), store.load("ses_delete"));
        assertFalse(store.delete("ses_delete"));
    }

    /** 创建指向临时目录的存储。 */
    private SessionTranscriptStore store() {
        return new SessionTranscriptStore(new ObjectMapper(), directory);
    }
}
