package com.fablecode.acp;

import com.fablecode.acp.protocol.AcpRequestException;
import com.fablecode.i18n.I18nKeys;

/**
 * 失败信息的纯映射辅助：协议错误摘要 key 与可展示原始详情。
 */
final class AcpFailureSupport {

    /** 工具类禁止实例化。 */
    private AcpFailureSupport() {
    }

    /**
     * 附件被 Agent 拒绝时换成可读摘要（保持原文进 detail，不吞诊断信息）。
     *
     * <p>这类 {@code -32602} 的措辞是 Agent 实现细节（例如 doubao 的
     * {@code File resource must be inside the session working directory.}），直接当标题显示对用户
     * 没有意义。UI 已按能力提前禁用附件，这里只是兜底：Agent 中途换了、或版本行为变了时不至于
     * 只看到一句 Invalid params。</p>
     *
     * @param error 协议错误
     * @return 摘要文案 key
     */
    static String promptFailureKey(AcpRequestException error) {
        String message = error.getMessage() == null ? "" : error.getMessage();
        if (message.contains("File resource must be inside the session working directory")) {
            return I18nKeys.UI_FILE_DENIED_OUTSIDE;
        }
        if (message.contains("requires client fs/read_text_file support")) {
            return I18nKeys.UI_FILE_DENIED_CLIENT_READ;
        }
        if (message.contains("Unsupported prompt content: image")) {
            return I18nKeys.UI_IMAGE_UNSUPPORTED;
        }
        return I18nKeys.ACP_ERROR_PROMPT;
    }

    /**
     * 提取可展示给用户的原始错误信息：协议错误带 code，其它异常回退到 message / 类型名。
     *
     * @param error 异常，可为 null
     * @return 原始错误文本，无信息时为空串
     */
    static String failureDetail(Throwable error) {
        if (error == null) {
            return "";
        }
        String message = error.getMessage();
        if (error instanceof AcpRequestException acp && acp.code() != -1) {
            return "code=" + acp.code() + (message == null || message.isBlank() ? "" : " " + message);
        }
        if (message != null && !message.isBlank()) {
            return message;
        }
        return error.getClass().getSimpleName();
    }
}
