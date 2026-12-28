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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
 * 写入发生在会话开始 / 结束时（一天几十次量级），因此同步写、不排线程池。代价是每次活动都全表
 * 「读 → 排序 → 写」：满 1000 条、且带选择列表的记录（约 1~2 KB/条）时文件约 1~2 MB，单次写几毫秒到几十毫秒，
 * 仍在可接受范围；真要再放大上限，应改为增量写或拆表，而不是继续加大这个数。
 * </p>
 */
public final class SessionIndex {

    /**
     * 保留的最大条目数；超出时**先淘汰最久未活动的已归档会话**，不够再淘汰最久未活动的未归档会话。
     *
     * <p>淘汰只是把记录移出索引；对应的正文快照由调用方（{@code Workbench}）按
     * {@link RecordResult#evicted()} 一并删除，避免在 {@code data/sessions} 里留孤儿文件。
     * 正在页签里打开的会话由调用方通过 {@code protectedIds} 保护，永远不会被淘汰。</p>
     */
    public static final int MAX_ENTRIES = 1000;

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
        return record(id, title, agent, cwd, at, Set.of()).record();
    }

    /**
     * 记录一次会话活动，并告知哪些会话因超出上限被淘汰。
     *
     * @param id           会话 id（空白时不写盘）
     * @param title        标题（首条提示词首行；空串表示保留原值）
     * @param agent        Agent 显示名
     * @param cwd          工作目录
     * @param at           活动时间
     * @param protectedIds 不允许淘汰的会话 id（例如仍有页签打开的），可为 {@code null}
     * @return 写入的记录与被淘汰的会话 id
     */
    public RecordResult record(String id, String title, String agent, String cwd, Instant at,
            Set<String> protectedIds) {
        if (id == null || id.isBlank()) {
            return new RecordResult(null, List.of());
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
        List<String> evicted = new ArrayList<>();
        if (records.size() > MAX_ENTRIES) {
            records = trim(records, protectedIds == null ? Set.of() : protectedIds, evicted);
        }
        save(records);
        return new RecordResult(next, List.copyOf(evicted));
    }

    /**
     * 淘汰超出上限的条目：先丢最久未活动的已归档会话，再丢最久未活动的；受保护的一律保留。
     *
     * @param sorted       按活动时间倒序的记录
     * @param protectedIds 不允许淘汰的会话 id
     * @param evicted      输出：被淘汰的会话 id（按记录顺序）
     * @return 保留的记录
     */
    private static List<SessionRecord> trim(List<SessionRecord> sorted, Set<String> protectedIds,
            List<String> evicted) {
        int need = sorted.size() - MAX_ENTRIES;
        Set<Integer> drop = new HashSet<>();
        // 第一轮只挑已归档的：它们平时就在折叠分组里，最久没用过，优先让位给正在用的会话。
        for (int i = sorted.size() - 1; i >= 0 && drop.size() < need; i--) {
            SessionRecord record = sorted.get(i);
            if (record.archived() && !protectedIds.contains(record.id())) {
                drop.add(i);
            }
        }
        // 第二轮兜底：归档的不够就按最久未活动丢，但仍不碰受保护的。
        for (int i = sorted.size() - 1; i >= 0 && drop.size() < need; i--) {
            SessionRecord record = sorted.get(i);
            if (!drop.contains(i) && !protectedIds.contains(record.id())) {
                drop.add(i);
            }
        }
        // 极端情况（受保护的会话本身超过上限）允许暂时超标：宁可临时超限，也不淘汰正在用的会话。
        List<SessionRecord> kept = new ArrayList<>(sorted.size() - drop.size());
        List<String> dropped = new ArrayList<>(drop.size());
        for (int i = 0; i < sorted.size(); i++) {
            if (drop.contains(i)) {
                dropped.add(sorted.get(i).id());
            } else {
                kept.add(sorted.get(i));
            }
        }
        // 记录按下标升序（新→旧）遍历，反转后即「最久未活动在前」，日志更好读。
        for (int i = dropped.size() - 1; i >= 0; i--) {
            evicted.add(dropped.get(i));
        }
        return kept;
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
     * 批量归档 / 取消归档；一次读表、一次写盘。
     *
     * @param ids      会话 id 集合
     * @param archived true 表示归档
     * @return 实际找到并更新后的记录（目标状态未变化的记录也包含在内）
     */
    public List<SessionRecord> setArchived(java.util.Collection<String> ids, boolean archived) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<String> keys = new HashSet<>();
        for (String id : ids) {
            if (id != null && !id.isBlank()) {
                keys.add(id.trim());
            }
        }
        if (keys.isEmpty()) {
            return List.of();
        }
        List<SessionRecord> records = new ArrayList<>(load());
        List<SessionRecord> updated = new ArrayList<>();
        boolean changed = false;
        for (int i = 0; i < records.size(); i++) {
            SessionRecord record = records.get(i);
            if (!keys.contains(record.id())) {
                continue;
            }
            SessionRecord next = record.withArchived(archived);
            if (next != record) {
                records.set(i, next);
                changed = true;
            }
            updated.add(next);
        }
        if (changed) {
            save(records);
        }
        return List.copyOf(updated);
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
     * 一次记录的结果。
     *
     * @param record  写入的记录；会话 id 为空时为 {@code null}
     * @param evicted 因超出上限被移出索引的会话 id（调用方负责删掉它们的正文快照）
     */
    public record RecordResult(SessionRecord record, List<String> evicted) {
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
