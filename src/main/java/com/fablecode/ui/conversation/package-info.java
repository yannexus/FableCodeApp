/**
 * 对话视图（{@code docs/UI_DESIGN.md} §6）。
 *
 * <p>职责边界：只接收 {@link com.fablecode.ui.conversation.ChatMessage} 这类类型化展示
 * 模型并渲染；不解析 ACP/JSON、不执行 Git、不读写配置或日志、不硬编码任何用户可见文案。
 * 流式追加、自动跟随、行内审批（M3）都落在这里。</p>
 */
package com.fablecode.ui.conversation;
