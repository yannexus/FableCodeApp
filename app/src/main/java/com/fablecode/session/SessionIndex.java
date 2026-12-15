package com.fablecode.session;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * 会话索引：{@code data/sessions.json} 的读写。
 *
 * <p>
 * 只记「列表要显示什么」与会话自己的配置选择（{@link SessionRecord}），不存对话正文——正文由
 * 独立的 {@link SessionTranscriptStore} 保存为本地快照，索引本身保持小而稳定。
 * </p>
 *
 * <p>
 * 读：文件缺失或损坏都**不抛异常**，返回空表并记一条日志——索引坏了不该让界面起不来，
 * 下一个会话开始时会用有效内容覆盖它。
 * 写：同目录 {@code .tmp} 后原子替换，避免写到一半崩溃留下半个 JSON。
 * 写入发生在会话开始 / 结束时（一天几十次量级，文件上限 200 条 ≈ 20 KB），因此同步写、不排线程池。
 * </p>
 */
public final class SessionIndex {

    /** 保留的最大条目数；超出时丢最久未活动的。 */
    public static final int MAX_ENTRIES = 200;

    /** 序列化器（全项目唯一 JSON 库）。 */
    private final ObjectMapper objectMapper;

    /** 索引文件。 */
    private final Path file;

    /**
     * 创建索引。
     *
     * @param objectMapper JSON 序列化器
     * @param file         索引文件路径
     */
    public SessionIndex(ObjectMapper objectMapper, Path file) {
        this.objectMapper = objectMapper;
        this.file = file;
    }

    /**
     * 索引文件路径。
     *
     * @return 路径
     */
    public Path file() {
        return file;
    }

    /**
     * 读取全部记录，按最近活动时间倒序。
     *
     * @return 记录列表；文件缺失或损坏时为空表
     */
    public List<SessionRecord> load() {
        if (file == null || !Files.isRegularFile(file)) {
            return List.of();
        }
        try {
            StoredSession[] stored = objectMapper.readValue(file.toFile(), StoredSession[].class);
            List<SessionRecord> records = new ArrayList<>(stored.length);
            for (StoredSession item : stored) {
                if (item != null && item.id != null && !item.id.isBlank()) {
                    records.add(item.toRecord());
                }
            }
            records.sort((left, right) -> right.updatedAt().compareTo(left.updatedAt()));
            return List.copyOf(records);
        } catch (IOException | RuntimeException e) {
            AppLog.warn(LogChannel.APP, "session_index_unreadable path={0} error={1}",
                    file, e.getMessage());
            return List.of();
        }
    }

    /**
     * 记录一次会话活动（新建或刷新时间），并落盘。
     *
     * <p>
     * 已存在的 id 只更新标题（非空时）/ Agent（非空时）/ {@code updatedAt}，{@code createdAt} 保持不变。
     * </p>
     *
     * @param id    会话 id（空白时直接返回 {@code null}，不写盘）
     * @param title 标题（首条提示词首行；空串表示保留原值）
     * @param agent Agent 显示名
     * @param cwd   工作目录
     * @param at    活动时间
     * @return 写入后的记录；{@code id} 为空时返回 {@code null}
     */
    public SessionRecord record(String id, String title, String agent, String cwd, Instant at) {
        if (id == null || id.isBlank()) {
            return null;
        }
        Instant now = at == null ? Instant.now() : at;
        List<SessionRecord> records = new ArrayList<>(load());
        String key = id.trim();
        SessionRecord existing = null;
        for (int i = 0; i < records.size(); i++) {
            if (records.get(i).id().equals(key)) {
                existing = records.get(i);
                records.remove(i);
                break;
            }
        }
        SessionRecord next = existing == null
                ? new SessionRecord(key, SessionRecord.truncateTitle(title), agent, cwd,
                        now, now, SessionSelection.EMPTY)
                : existing.touched(title, agent, now).adoptCwd(cwd);
        records.add(next);
        records.sort((left, right) -> right.updatedAt().compareTo(left.updatedAt()));
        if (records.size() > MAX_ENTRIES) {
            records = new ArrayList<>(records.subList(0, MAX_ENTRIES));
        }
        save(records);
        return next;
    }

    /**
     * 把会话自己的配置选择写进已有记录（不改变标题 / Agent / 活动时间）。
     *
     * <p>选择只对已经在索引里的会话生效：还没有正文 / 活动记录的会话不会凭空创建一条
     * 空标题行。首次提示词写索引时由调用方再把选择补上。</p>
     *
     * @param id        会话 id
     * @param selection 选择
     * @return 更新后的记录；会话不在索引中或选择为空时返回 {@code null}
     */
    public SessionRecord updateSelection(String id, SessionSelection selection) {
        if (id == null || id.isBlank() || selection == null || selection.isBlank()) {
            return null;
        }
        String key = id.trim();
        List<SessionRecord> records = new ArrayList<>(load());
        for (int i = 0; i < records.size(); i++) {
            SessionRecord record = records.get(i);
            if (record.id().equals(key)) {
                SessionRecord next = record.withSelection(selection);
                records.set(i, next);
                save(records);
                return next;
            }
        }
        return null;
    }

    /**
     * 用户重命名：标题落盘为手工标题，之后的回合不再覆盖。
     *
     * @param id    会话 id
     * @param title 新标题；空白时返回 {@code null} 且不写盘
     * @return 更新后的记录；会话不在索引中时为 {@code null}
     */
    public SessionRecord rename(String id, String title) {
        if (id == null || id.isBlank() || title == null || title.isBlank()) {
            return null;
        }
        String key = id.trim();
        List<SessionRecord> records = new ArrayList<>(load());
        for (int i = 0; i < records.size(); i++) {
            SessionRecord record = records.get(i);
            if (record.id().equals(key)) {
                SessionRecord next = record.renamed(title);
                records.set(i, next);
                save(records);
                return next;
            }
        }
        return null;
    }

    /**
     * 归档 / 取消归档。
     *
     * @param id       会话 id
     * @param archived true 表示归档
     * @return 更新后的记录；会话不在索引中时为 {@code null}
     */
    public SessionRecord setArchived(String id, boolean archived) {
        if (id == null || id.isBlank()) {
            return null;
        }
        String key = id.trim();
        List<SessionRecord> records = new ArrayList<>(load());
        for (int i = 0; i < records.size(); i++) {
            SessionRecord record = records.get(i);
            if (record.id().equals(key)) {
                SessionRecord next = record.withArchived(archived);
                if (next == record) {
                    return record;
                }
                records.set(i, next);
                save(records);
                return next;
            }
        }
        return null;
    }

    /**
     * 从索引里删除一条会话记录（会话正文由 {@link SessionTranscriptStore#delete} 负责）。
     *
     * @param id 会话 id
     * @return true 表示确实删掉了一条
     */
    public boolean delete(String id) {
        if (id == null || id.isBlank()) {
            return false;
        }
        String key = id.trim();
        List<SessionRecord> records = new ArrayList<>(load());
        boolean removed = records.removeIf(record -> record.id().equals(key));
        if (removed) {
            save(records);
        }
        return removed;
    }

    /**
     * 覆盖写整份索引（原子替换）。
     *
     * @param records 记录
     */
    public void save(List<SessionRecord> records) {
        if (file == null) {
            return;
        }
        List<StoredSession> payload = new ArrayList<>(records.size());
        for (SessionRecord record : records) {
            payload.add(StoredSession.of(record));
        }
        Path target = file.toAbsolutePath().normalize();
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), payload);
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            AppLog.info(LogChannel.APP, "session_index_saved path={0} records={1}",
                    target, records.size());
        } catch (IOException e) {
            // 索引写不进去不该打断会话：记一条，下次活动再试
            AppLog.warn(LogChannel.APP, "session_index_write_failed path={0} error={1}",
                    target, e.getMessage());
        }
    }

    /**
     * 落盘格式：时间用 ISO-8601 字符串。
     *
     * <p>不让 Jackson 直接序列化 {@link Instant}——那需要额外的 jsr310 模块，为一个字段引依赖不划算。</p>
     */
    private record StoredSession(
            String id,
            String title,
            String agent,
            String cwd,
            String createdAt,
            String updatedAt,
            SessionSelection selection,
            boolean customTitle,
            boolean archived) {

        /**
         * 记录 → 落盘形态。
         */
        static StoredSession of(SessionRecord record) {
            return new StoredSession(record.id(), record.title(), record.agent(), record.cwd(),
                    record.createdAt().toString(), record.updatedAt().toString(), record.selection(),
                    record.customTitle(), record.archived());
        }

        /**
         * 落盘形态 → 记录；时间解析失败按 epoch 处理，不让一条坏记录拖垮整份索引。
         */
        SessionRecord toRecord() {
            return new SessionRecord(id, title, agent, cwd, parse(createdAt), parse(updatedAt),
                    selection == null ? SessionSelection.EMPTY : selection, customTitle, archived);
        }

        /**
         * 解析 ISO 时间。
         */
        private static Instant parse(String value) {
            if (value == null || value.isBlank()) {
                return Instant.EPOCH;
            }
            try {
                return Instant.parse(value);
            } catch (DateTimeParseException e) {
                return Instant.EPOCH;
            }
        }
    }
}
