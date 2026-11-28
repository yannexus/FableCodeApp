package com.fablecode.session;

import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;

/**
 * 会话级选择存储：{@code data/sessions/<sha256>.selection.json}。
 *
 * <p>
 * 与 {@link SessionTranscriptStore} 同目录、同哈希命名，但**单独一个文件**——正文快照在
 * 会话没有正文时不会写盘（{@code save} 遇到空条目直接返回），把选择塞进同一个文件会导致
 * 「只有选择、没有正文」的会话丢配置；分开存也让两者的写入时机互不牵制。
 * </p>
 *
 * <p>
 * 读失败、文件缺失、版本不符都返回 {@link SessionSelection#EMPTY}，不抛异常：
 * 恢复会话是主流程，配置记不住最多是芯片回落默认，不能因此打不开会话。
 * </p>
 */
public final class SessionSelectionStore {

    /** 选择文件格式版本；字段变化时递增。 */
    private static final int FORMAT_VERSION = 1;

    /** 选择文件后缀（与正文快照区分）。 */
    private static final String FILE_SUFFIX = ".selection.json";

    /** JSON 序列化器。 */
    private final ObjectMapper objectMapper;

    /** 快照目录。 */
    private final Path directory;

    /**
     * 创建会话选择存储。
     *
     * @param objectMapper JSON 序列化器
     * @param directory    快照目录（与正文快照同一目录）
     */
    public SessionSelectionStore(ObjectMapper objectMapper, Path directory) {
        this.objectMapper = objectMapper;
        this.directory = directory;
    }

    /**
     * 读取某个会话记住的选择。
     *
     * @param sessionId 会话 ID
     * @return 选择；没有记录或读取失败时为空记录
     */
    public SessionSelection load(String sessionId) {
        Path file = fileFor(sessionId);
        if (file == null || !Files.isRegularFile(file)) {
            return SessionSelection.EMPTY;
        }
        try {
            StoredSelection stored = objectMapper.readValue(file.toFile(), StoredSelection.class);
            if (stored == null || stored.version != FORMAT_VERSION
                    || !sessionId.trim().equals(stored.sessionId)) {
                AppLog.warn(LogChannel.APP, "session_selection_version_mismatch path={0}", file);
                return SessionSelection.EMPTY;
            }
            return new SessionSelection(stored.model, stored.models, stored.effort,
                    stored.effortLevels, stored.mode, stored.modes);
        } catch (IOException | RuntimeException e) {
            AppLog.warn(LogChannel.APP, "session_selection_unreadable path={0} error={1}",
                    file, e.getMessage());
            return SessionSelection.EMPTY;
        }
    }

    /**
     * 写入某个会话的选择；空记录不落盘。
     *
     * @param sessionId 会话 ID
     * @param selection 选择
     */
    public void save(String sessionId, SessionSelection selection) {
        Path target = fileFor(sessionId);
        if (target == null || selection == null || selection.isBlank()) {
            return;
        }
        StoredSelection stored = new StoredSelection(FORMAT_VERSION, sessionId.trim(),
                selection.model(), selection.models(), selection.effort(),
                selection.effortLevels(), selection.mode(), selection.modes());
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(tmp.toFile(), stored);
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            AppLog.warn(LogChannel.APP, "session_selection_write_failed path={0} error={1}",
                    target, e.getMessage());
        }
    }

    /**
     * 计算某个会话的选择文件路径。
     *
     * @param sessionId 会话 ID
     * @return 文件路径；空白 ID 返回 {@code null}
     */
    Path fileFor(String sessionId) {
        if (directory == null || sessionId == null || sessionId.isBlank()) {
            return null;
        }
        return directory.resolve(SessionTranscriptStore.hash(sessionId.trim()) + FILE_SUFFIX);
    }

    /**
     * 落盘格式：选择文件的顶层对象。
     *
     * @param version      格式版本
     * @param sessionId    原始会话 ID
     * @param model        选中的模型 id
     * @param models       上次见到的模型列表
     * @param effort       选中的思考强度值
     * @param effortLevels 上次见到的思考强度档位
     * @param mode         选中的权限模式 id
     * @param modes        上次见到的权限模式列表
     */
    private record StoredSelection(int version, String sessionId, String model,
                                   List<String> models, String effort,
                                   List<SessionThoughtLevel> effortLevels,
                                   String mode, List<SessionMode> modes) {
    }
}