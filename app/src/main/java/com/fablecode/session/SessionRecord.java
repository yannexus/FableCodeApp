package com.fablecode.session;

import java.time.Instant;

/**
 * 一条会话索引记录（{@code data/sessions.json} 的元素）。
 *
 * <p>
 * 只存「列表要显示什么」与会话自己的配置选择，不存对话内容：标题、Agent、工作目录、
 * 时间戳，以及模型 / 思考强度 / 权限模式的选择与上次见到的列表。对话正文由
 * {@link SessionTranscriptStore} 单独保存，恢复时优先读取本地快照。
 * </p>
 *
 * @param id        ACP 会话 ID（{@code session/new} 返回的那个）
 * @param title     列表标题（首条提示词的首行，截断后存）
 * @param agent     Agent 显示名；旧记录可能为空
 * @param cwd       会话工作目录
 * @param createdAt 首次出现时间
 * @param updatedAt 最近一次活动时间
 * @param selection 该会话自己的模型 / 思考强度 / 权限模式选择；旧记录为空
 * @param customTitle 标题是否由用户手工重命名；{@code true} 时后续回合不再用提示词覆盖
 * @param archived 是否已归档；归档只影响主列表可见性，快照与记录都保留
 */
public record SessionRecord(
        String id,
        String title,
        String agent,
        String cwd,
        Instant createdAt,
        Instant updatedAt,
        SessionSelection selection,
        boolean customTitle,
        boolean archived) {

    /** 标题长度上限：列表一行放不下，超出截断并补省略号。 */
    public static final int TITLE_MAX_LENGTH = 80;

    /**
     * 兼容旧调用方的七参构造：未重命名、未归档。
     *
     * @param id        会话 id
     * @param title     标题
     * @param agent     Agent 显示名
     * @param cwd       工作目录
     * @param createdAt 首次出现时间
     * @param updatedAt 最近一次活动时间
     * @param selection 选择
     */
    public SessionRecord(String id, String title, String agent, String cwd, Instant createdAt,
                         Instant updatedAt, SessionSelection selection) {
        this(id, title, agent, cwd, createdAt, updatedAt, selection, false, false);
    }

    /**
     * 规范化字段：去空白、补默认值，避免下游出现 null 分支。
     */
    public SessionRecord {
        id = id == null ? "" : id.trim();
        title = title == null ? "" : title.strip();
        agent = agent == null ? "" : agent.strip();
        cwd = cwd == null ? "" : cwd;
        createdAt = createdAt == null ? Instant.EPOCH : createdAt;
        updatedAt = updatedAt == null ? createdAt : updatedAt;
        selection = selection == null ? SessionSelection.EMPTY : selection;
    }

    /**
     * 截断到标题上限（超长补 {@code …}）。
     *
     * @param raw 原始文本
     * @return 可入库的标题
     */
    public static String truncateTitle(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.strip();
        if (value.length() <= TITLE_MAX_LENGTH) {
            return value;
        }
        return value.substring(0, TITLE_MAX_LENGTH - 1) + "\u2026";
    }

    /**
     * 从提示词取列表标题：第一个非空行，截断。
     *
     * <p>提示词常是多行（贴需求、贴堆栈），整段塞进列表会把一行撑爆，所以只取首行。</p>
     *
     * @param prompt 提示词
     * @return 标题；没有可用内容时为空串
     */
    public static String titleOf(String prompt) {
        if (prompt == null) {
            return "";
        }
        for (String line : prompt.split("\\R")) {
            String value = line.strip();
            if (!value.isEmpty()) {
                return truncateTitle(value);
            }
        }
        return "";
    }

    /**
     * 换标题 / Agent 或刷新时间后的副本。
     *
     * @param nextTitle 新标题；空串表示保留原值
     * @param nextAgent 新 Agent 名；空串表示保留原值
     * @param at        新的活动时间
     * @return 新记录
     */
    public SessionRecord touched(String nextTitle, String nextAgent, Instant at) {
        return new SessionRecord(
                id,
                nextTitle == null || nextTitle.isBlank() || customTitle
                        ? title : truncateTitle(nextTitle),
                nextAgent == null || nextAgent.isBlank() ? agent : nextAgent,
                cwd,
                createdAt,
                at == null ? updatedAt : at,
                selection,
                customTitle,
                archived);
    }

    /**
     * 替换会话自己的配置选择；不改变活动时间与列表顺序。
     *
     * @param value 新选择；null 视为空选择
     * @return 新记录
     */
    public SessionRecord withSelection(SessionSelection value) {
        return new SessionRecord(id, title, agent, cwd, createdAt, updatedAt,
                value == null ? SessionSelection.EMPTY : value, customTitle, archived);
    }

    /**
     * 用户手工重命名：标题按上限截断，并锁住后续提示词对标题的覆盖。
     *
     * <p>活动时间不变——重命名是整理动作，不该把会话顶到列表最前面。</p>
     *
     * @param value 新标题
     * @return 新记录；标题为空时返回自身
     */
    public SessionRecord renamed(String value) {
        if (value == null || value.isBlank()) {
            return this;
        }
        return new SessionRecord(id, truncateTitle(value), agent, cwd, createdAt, updatedAt,
                selection, true, archived);
    }

    /**
     * 归档 / 取消归档；活动时间与标题都不变。
     *
     * @param value true 表示归档
     * @return 新记录；状态未变化时返回自身
     */
    public SessionRecord withArchived(boolean value) {
        if (archived == value) {
            return this;
        }
        return new SessionRecord(id, title, agent, cwd, createdAt, updatedAt, selection,
                customTitle, value);
    }

    /**
     * 补上工作目录：只对还没有 cwd 的旧记录生效，已有目录不被改写。
     *
     * <p>早期版本在「没有打开工作区」时也能建会话，索引里留下 {@code cwd=""}。
     * 这类记录一旦补到第一次真实目录，就能归入对应工作区的列表，不再永久消失。</p>
     *
     * @param value 工作目录
     * @return 新记录；本来就已有目录或新值为空时返回自身
     */
    public SessionRecord adoptCwd(String value) {
        if (cwd != null && !cwd.isBlank()) {
            return this;
        }
        if (value == null || value.isBlank()) {
            return this;
        }
        return new SessionRecord(id, title, agent, value.strip(), createdAt, updatedAt, selection,
                customTitle, archived);
    }
}
