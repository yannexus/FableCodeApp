package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * {@code session/update} 通知。
 *
 * @param sessionId 会话 ID
 * @param kind      {@code update.sessionUpdate}，如 {@code agent_message_chunk}
 * @param update    更新内容原始 JSON
 */
public record AcpSessionUpdate(String sessionId, String kind, JsonNode update) {
}
