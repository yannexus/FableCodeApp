package com.fablecode.ui.conversation;

import com.fablecode.attachment.FileAttachment;
import com.fablecode.attachment.ImageAttachment;

import java.util.List;

/**
 * 一条对话消息的展示模型。
 *
 * <p>结构对齐原型 {@code .msg}：角色行（who + time）→ 图片 → 文件 → 正文 → 工具活动行。
 * 正文是 Markdown 原文而不是已渲染的组件，渲染交给 {@link RichTextView} 与
 * {@link CodeBlock}，这样流式追加时只换文本、不重建整棵组件树。</p>
 *
 * @param role        角色
 * @param author      角色行显示名；Agent 消息传 Agent 名称（来自配置，不翻译），
 *                    空串表示用角色标签
 * @param time        时间展示值（如 {@code 10:24}），空串表示不显示
 * @param markdown    正文 Markdown 原文
 * @param tools       本条消息内的工具活动（顺序即执行顺序）
 * @param streaming   是否仍在流式输出（请求活动由会话末尾临时状态行独立呈现）
 * @param attachments 用户消息附带的图片（顺序即展示顺序）
 * @param files       用户消息附带的文件引用（顺序即展示顺序）
 */
public record ChatMessage(MessageRole role, String author, String time, String markdown,
                          List<ToolActivity> tools, boolean streaming,
                          List<ImageAttachment> attachments,
                          List<FileAttachment> files) implements ConversationItem {

    /**
     * 规范化字段：正文与列表不为 null，避免视图层判空。
     */
    public ChatMessage {
        author = author == null ? "" : author;
        markdown = markdown == null ? "" : markdown;
        time = time == null ? "" : time;
        tools = tools == null ? List.of() : List.copyOf(tools);
        attachments = attachments == null ? List.of() : List.copyOf(attachments);
        files = files == null ? List.of() : List.copyOf(files);
    }

    /**
     * 兼容构造：不带文件引用。
     *
     * @param role        角色
     * @param author      显示名
     * @param time        时间
     * @param markdown    正文
     * @param tools       工具活动
     * @param streaming   是否流式
     * @param attachments 图片
     */
    public ChatMessage(MessageRole role, String author, String time, String markdown,
                       List<ToolActivity> tools, boolean streaming,
                       List<ImageAttachment> attachments) {
        this(role, author, time, markdown, tools, streaming, attachments, List.of());
    }

    /**
     * 兼容旧调用：不带图片与文件的消息。
     */
    public ChatMessage(MessageRole role, String author, String time, String markdown,
                       List<ToolActivity> tools, boolean streaming) {
        this(role, author, time, markdown, tools, streaming, List.of(), List.of());
    }

    /**
     * 创建不带工具活动、已结束的用户消息。
     *
     * @param markdown 正文
     * @param time     时间展示值
     * @return 消息模型
     */
    public static ChatMessage user(String markdown, String time) {
        return user(markdown, time, List.of(), List.of());
    }

    /**
     * 创建带图片的用户消息。
     *
     * @param markdown    正文
     * @param time        时间展示值
     * @param attachments 图片
     * @return 消息模型
     */
    public static ChatMessage user(String markdown, String time,
                                   List<ImageAttachment> attachments) {
        return user(markdown, time, attachments, List.of());
    }

    /**
     * 创建带图片与文件引用的用户消息。
     *
     * @param markdown    正文
     * @param time        时间展示值
     * @param attachments 图片
     * @param files       文件引用
     * @return 消息模型
     */
    public static ChatMessage user(String markdown, String time,
                                   List<ImageAttachment> attachments,
                                   List<FileAttachment> files) {
        return new ChatMessage(MessageRole.USER, "", time, markdown, List.of(), false,
                attachments, files);
    }

    /**
     * 创建不带工具活动、已结束的 Agent 消息。
     *
     * @param markdown 正文
     * @param time     时间展示值
     * @return 消息模型
     */
    public static ChatMessage agent(String markdown, String time) {
        return new ChatMessage(MessageRole.AGENT, "", time, markdown, List.of(), false);
    }

    /**
     * 创建带工具活动与流式标记的 Agent 消息。
     *
     * @param markdown  正文
     * @param time      时间展示值
     * @param tools     工具活动
     * @param streaming 是否仍在输出
     * @return 消息模型
     */
    public static ChatMessage agent(String markdown, String time, List<ToolActivity> tools,
                                    boolean streaming) {
        return new ChatMessage(MessageRole.AGENT, "", time, markdown, tools, streaming);
    }

    /**
     * 替换正文（流式追加用），其余字段保持不变。
     *
     * @param newMarkdown 新正文
     * @return 新消息模型
     */
    public ChatMessage withMarkdown(String newMarkdown) {
        return new ChatMessage(role, author, time, newMarkdown, tools, streaming, attachments, files);
    }

    /**
     * 替换工具活动，其余字段保持不变。
     *
     * @param newTools 新工具活动列表
     * @return 新消息模型
     */
    public ChatMessage withTools(List<ToolActivity> newTools) {
        return new ChatMessage(role, author, time, markdown, newTools, streaming, attachments, files);
    }

    /**
     * 判断正文、工具、图片与文件是否都为空（空消息不占视觉位置）。
     *
     * @return true 表示没有任何可显示内容
     */
    public boolean isEmpty() {
        return markdown.isBlank() && tools.isEmpty() && attachments.isEmpty() && files.isEmpty();
    }
}
