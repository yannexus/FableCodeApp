package com.fablecode.ui.conversation;

/**
 * 工具活动行的图标档位（原型里 Edit 用铅笔、Run 用终端）。
 *
 * <p>只做「看起来是什么操作」的分类，不携带工具协议名——ACP 的工具名到本枚举的映射
 * 属于适配层职责，视图不认识 {@code run_command} 这类字符串。</p>
 */
public enum ToolKind {

    /** 文件编辑。 */
    EDIT("ui.chat.tool.edit"),

    /** 新建文件（写入 / 创建）。 */
    WRITE("ui.chat.tool.write"),

    /** 命令执行。 */
    COMMAND("ui.chat.tool.command"),

    /** 文件读取。 */
    READ("ui.chat.tool.read"),

    /** 文件/内容搜索。 */
    SEARCH("ui.chat.tool.search"),

    /** 网页 / 远程资源抓取。 */
    FETCH("ui.chat.tool.fetch"),

    /** 子代理任务。 */
    SUBAGENT("ui.chat.tool.subagent"),

    /** 其他工具（未知类型按此显示，不推断安全性）。 */
    OTHER("ui.chat.tool.other");

    /** 默认工具名 key（模型未给出具体名称时使用）。 */
    private final String defaultNameKey;

    /**
     * 绑定默认工具名 key。
     *
     * @param defaultNameKey message key
     */
    ToolKind(String defaultNameKey) {
        this.defaultNameKey = defaultNameKey;
    }

    /**
     * 默认工具名 key。
     *
     * @return message key
     */
    public String defaultNameKey() {
        return defaultNameKey;
    }
}
