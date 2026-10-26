package com.fablecode.acp;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * {@code session/prompt} 结果。
 *
 * @param stopReason 停止原因，如 {@code end_turn}、{@code cancelled}
 * @param raw        完整响应结果
 */
public record AcpPromptResult(String stopReason, JsonNode raw) {
}
