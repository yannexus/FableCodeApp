package com.fablecode.acp;

/**
 * Agent 实现信息。
 *
 * @param name    程序化名称
 * @param title   展示名称；缺失时为空串
 * @param version 版本号；缺失时为空串
 */
public record AcpAgentInfo(String name, String title, String version) {
}
