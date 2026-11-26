package com.fablecode.settings;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 文件树视图状态：按工作区记住展开的目录、选中文件、打开的文件页签与激活页签。
 *
 * <p>写在 {@code data/workspace-tree.json}，最多保留 {@value #MAX_ENTRIES} 个工作区（最近写入的在前）。
 * 读失败一律降级为空表——状态文件损坏不该让界面起不来；写用 {@code .tmp} 原子替换。</p>
 */
public final class WorkspaceTreeStateStore {

    /** 最多保留的工作区数量。 */
    public static final int MAX_ENTRIES = 10;

    /** JSON 序列化器（全项目唯一 JSON 库）。 */
    private final ObjectMapper objectMapper;

    /** 状态文件。 */
    private final Path file;

    /**
     * 创建存储。
     *
     * @param objectMapper JSON 序列化器
     * @param file         状态文件路径
     */
    public WorkspaceTreeStateStore(ObjectMapper objectMapper, Path file) {
        this.objectMapper = objectMapper;
        this.file = file;
    }

    /**
     * 一个工作区的视图状态。
     *
     * @param expanded   展开的目录路径
     * @param selected   选中的文件路径；空串表示未选
     * @param openFiles  打开的文件页签路径（按页签顺序）
     * @param activeFile 激活的文件页签路径；空串表示激活的是会话 / 设置页
     */
    public record State(List<String> expanded, String selected, List<String> openFiles,
                        String activeFile) {

        /** 规范化：去空、去重、保序。 */
        public State {
            expanded = normalize(expanded);
            selected = selected == null ? "" : selected;
            openFiles = normalize(openFiles);
            activeFile = activeFile == null ? "" : activeFile;
        }

        /** 空状态。 */
        public static State empty() {
            return new State(List.of(), "", List.of(), "");
        }

        /** 去空白、去重、保序。 */
        private static List<String> normalize(List<String> values) {
            if (values == null || values.isEmpty()) {
                return List.of();
            }
            LinkedHashSet<String> unique = new LinkedHashSet<>();
            for (String value : values) {
                if (value != null && !value.isBlank()) {
                    unique.add(value);
                }
            }
            return List.copyOf(unique);
        }
    }

    /**
     * 读取指定工作区的状态。
     *
     * @param workspace 工作区绝对路径
     * @return 状态；没有记录或文件损坏时为空状态
     */
    public State load(String workspace) {
        if (workspace == null || workspace.isBlank()) {
            return State.empty();
        }
        for (Stored entry : loadAll()) {
            if (workspace.equals(entry.workspace)) {
                return new State(entry.expanded, entry.selected, entry.openFiles, entry.activeFile);
            }
        }
        return State.empty();
    }

    /**
     * 写入（或更新）一个工作区的状态，并裁剪到上限。
     *
     * @param workspace 工作区绝对路径
     * @param state     状态
     */
    public void save(String workspace, State state) {
        if (workspace == null || workspace.isBlank() || state == null) {
            return;
        }
        List<Stored> entries = new ArrayList<>(loadAll());
        entries.removeIf(entry -> workspace.equals(entry.workspace));
        Stored stored = new Stored();
        stored.workspace = workspace;
        stored.expanded = state.expanded();
        stored.selected = state.selected();
        stored.openFiles = state.openFiles();
        stored.activeFile = state.activeFile();
        entries.add(0, stored);
        if (entries.size() > MAX_ENTRIES) {
            entries = new ArrayList<>(entries.subList(0, MAX_ENTRIES));
        }
        write(entries);
    }

    /** 读取全部条目；文件缺失或损坏时为空表。 */
    private List<Stored> loadAll() {
        if (file == null || !Files.isRegularFile(file)) {
            return List.of();
        }
        try {
            Stored[] stored = objectMapper.readValue(file.toFile(), Stored[].class);
            List<Stored> entries = new ArrayList<>(stored.length);
            for (Stored item : stored) {
                if (item != null && item.workspace != null && !item.workspace.isBlank()) {
                    entries.add(item);
                }
            }
            return entries;
        } catch (IOException | RuntimeException e) {
            AppLog.warn(LogChannel.APP, "workspace_tree_state_unreadable path={0} error={1}",
                    file, e.getMessage());
            return List.of();
        }
    }

    /** 原子写回。 */
    private void write(List<Stored> entries) {
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Path tmp = parent == null
                    ? Path.of(file.getFileName() + ".tmp")
                    : parent.resolve(file.getFileName() + ".tmp");
            objectMapper.writeValue(tmp.toFile(), entries);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException | RuntimeException e) {
            AppLog.warn(LogChannel.APP, "workspace_tree_state_unwritable path={0} error={1}",
                    file, e.getMessage());
        }
    }

    /** JSON 条目（Jackson 直接读写字段，避免 record 反序列化的参数名依赖）。 */
    public static final class Stored {

        /** 工作区绝对路径。 */
        public String workspace;

        /** 展开的目录路径。 */
        public List<String> expanded;

        /** 选中的文件路径。 */
        public String selected;

        /** 打开的文件页签路径。 */
        public List<String> openFiles;

        /** 激活的文件页签路径。 */
        public String activeFile;
    }
}
