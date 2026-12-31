package com.fablecode.session;

import com.fablecode.attachment.AttachmentStore;
import com.fablecode.attachment.FileAttachment;
import com.fablecode.attachment.ImageAttachment;
import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;
import com.fablecode.ui.conversation.ApprovalDecision;
import com.fablecode.ui.conversation.ApprovalOption;
import com.fablecode.ui.conversation.ApprovalOptionKind;
import com.fablecode.ui.conversation.ApprovalRequest;
import com.fablecode.ui.conversation.ApprovalResult;
import com.fablecode.ui.conversation.ChatMessage;
import com.fablecode.ui.conversation.ConversationItem;
import com.fablecode.ui.conversation.ErrorAction;
import com.fablecode.ui.conversation.ErrorActionKind;
import com.fablecode.ui.conversation.ErrorNotice;
import com.fablecode.ui.conversation.ErrorSeverity;
import com.fablecode.ui.conversation.MessageRole;
import com.fablecode.ui.conversation.QuestionRequest;
import com.fablecode.ui.conversation.QuestionResult;
import com.fablecode.ui.conversation.SystemNote;
import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolDetailBudget;
import com.fablecode.ui.conversation.ToolKind;
import com.fablecode.ui.conversation.ToolState;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.zip.GZIPInputStream;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * 本地会话正文存储：{@code data/sessions/<16 位 sha256 前缀>.json} 的读写。
 *
 * <p>
 * 每个 ACP 会话保存一份完整快照，而不是逐事件追加。快照只在回合结束、发送、
 * 失败或审批状态变化时写入，避免高频工具更新产生大量磁盘操作。恢复时先读本地快照，
 * 让长会话无需等待 Agent 重放即可显示；ACP 仍会在后台恢复连接，供后续继续对话。
 * </p>
 *
 * <p>
 * 文件名使用会话 ID 的 SHA-256，文件内保留原始 ID，避免路径注入。写入采用同目录临时文件
 * 加原子替换：读到损坏文件时返回空表并记日志，不阻塞界面。
 * </p>
 */
public final class SessionTranscriptStore {

    /** 快照格式版本；字段变化时递增，旧版本按损坏数据忽略。 */
    private static final int FORMAT_VERSION = 1;

    /** 快照文件名使用的 SHA-256 前缀长度：64 位摘要足够避免 1000 条内的碰撞，文件名仅 20 字符。 */
    private static final int FILE_HASH_LENGTH = 16;

    /** JSON 序列化器。 */
    private final ObjectMapper objectMapper;

    /** 快照目录。 */
    private final Path directory;

    /** 图片附件存储。 */
    private final AttachmentStore attachments;

    /**
     * 创建本地会话正文存储（附件写到默认应用目录）。
     *
     * @param objectMapper JSON 序列化器
     * @param directory    快照目录
     */
    public SessionTranscriptStore(ObjectMapper objectMapper, Path directory) {
        this(objectMapper, directory, new AttachmentStore(
                com.fablecode.runtime.AppPaths.attachmentsDirectory()));
    }

    /**
     * 创建本地会话正文存储（测试可注入临时附件目录）。
     *
     * @param objectMapper JSON 序列化器
     * @param directory    快照目录
     * @param attachments  图片附件存储
     */
    public SessionTranscriptStore(ObjectMapper objectMapper, Path directory,
                                  AttachmentStore attachments) {
        this.objectMapper = objectMapper;
        this.directory = directory;
        this.attachments = attachments;
    }

    /**
     * 快照目录。
     *
     * @return 目录
     */
    public Path directory() {
        return directory;
    }

    /**
     * 指定会话是否存在本地快照。
     *
     * @param sessionId 会话 ID
     * @return true 表示存在可读取的文件
     */
    public boolean exists(String sessionId) {
        Path file = existingFile(sessionId);
        return file != null && Files.isRegularFile(file);
    }

    /**
     * 读取指定会话的完整历史。
     *
     * @param sessionId 会话 ID
     * @return 条目列表；文件缺失、损坏或版本不匹配时为空表
     */
    public List<ConversationItem> load(String sessionId) {
        Path canonical = fileFor(sessionId);
        Path file = existingFile(sessionId);
        if (file == null || !Files.isRegularFile(file)) {
            return List.of();
        }
        List<ConversationItem> result;
        try (InputStream input = openSnapshot(file)) {
            StoredTranscript stored = objectMapper.readValue(input, StoredTranscript.class);
            if (stored == null || stored.version != FORMAT_VERSION
                    || !sessionId.trim().equals(stored.sessionId)) {
                AppLog.warn(LogChannel.APP, "session_transcript_version_mismatch path={0}",
                        file);
                return List.of();
            }
            List<ConversationItem> items = new ArrayList<>();
            if (stored.items != null) {
                for (StoredItem item : stored.items) {
                    ConversationItem restored = item == null ? null : item.toItem(attachments);
                    if (restored != null) {
                        items.add(restored);
                    }
                }
            }
            // 读入时先按会话预算裁剪旧工具详情，避免超大历史一打开就常驻几十 MB 字符串。
            ToolDetailBudget.trimInPlace(items, ToolDetailBudget.MAX_RETAINED_DETAIL_CHARS);
            result = List.copyOf(items);
        } catch (IOException | RuntimeException e) {
            AppLog.warn(LogChannel.APP, "session_transcript_unreadable path={0} error={1}",
                    file, e.getMessage());
            return List.of();
        }
        // 旧版 64 位长文件名在读成功后就地迁到短名，用户下次看目录不再是一排长串。
        if (canonical != null && !file.equals(canonical)) {
            migrateLegacy(file, canonical);
        }
        return result;
    }

    /**
     * 原子写入一份完整快照。
     *
     * @param sessionId 会话 ID
     * @param items     条目；空列表或空白会话 ID 时直接返回
     */
    public void save(String sessionId, List<ConversationItem> items) {
        Path target = fileFor(sessionId);
        if (target == null || items == null || items.isEmpty()) {
            return;
        }
        List<StoredItem> payload = new ArrayList<>(items.size());
        for (ConversationItem item : items) {
            StoredItem stored = StoredItem.of(item, attachments);
            if (stored != null) {
                payload.add(stored);
            }
        }
        if (payload.isEmpty()) {
            return;
        }
        StoredTranscript transcript = new StoredTranscript(FORMAT_VERSION, sessionId.trim(),
                Instant.now().toString(), payload);
        try {
            Files.createDirectories(target.getParent());
            Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
            try (OutputStream output = Files.newOutputStream(tmp)) {
                // 标准 UTF-8（无 BOM）紧凑 JSON：Jackson 对 OutputStream 默认按 UTF-8 编码，
                // 可直接用文本编辑器查看，也避免 BOM 干扰严格的 JSON 解析器。
                objectMapper.writeValue(output, transcript);
            }
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            Path legacy = legacyFileFor(sessionId);
            if (legacy != null && !legacy.equals(target) && Files.isRegularFile(legacy)) {
                Files.deleteIfExists(legacy);
            }
        } catch (IOException e) {
            AppLog.warn(LogChannel.APP, "session_transcript_write_failed path={0} error={1}",
                    target, e.getMessage());
        }
    }

    /**
     * 打开快照输入流：新快照是 UTF-8（无 BOM）明文 JSON；旧快照可能是 gzip 压缩的紧凑 JSON
     * 或未压缩 JSON，按魔数兼容读取。
     *
     * @param file 快照文件
     * @return 输入流（调用方关闭）
     * @throws IOException 打开失败
     */
    private static InputStream openSnapshot(Path file) throws IOException {
        BufferedInputStream buffered = new BufferedInputStream(Files.newInputStream(file), 64 * 1024);
        buffered.mark(2);
        int first = buffered.read();
        int second = buffered.read();
        buffered.reset();
        if (first == 0x1f && second == 0x8b) {
            return new GZIPInputStream(buffered, 64 * 1024);
        }
        return buffered;
    }

    /**
     * 删除某个会话的本地快照（索引记录由 {@link SessionIndex#delete(String)} 负责）。
     *
     * <p>附件按内容寻址、可能被别的会话共用，因此这里只删快照文件本身。</p>
     *
     * @param sessionId 会话 ID
     * @return true 表示删掉了一个存在的快照
     */
    public boolean delete(String sessionId) {
        Path canonical = fileFor(sessionId);
        Path legacy = legacyFileFor(sessionId);
        boolean removed = false;
        for (Path file : new Path[] {canonical, legacy}) {
            if (file == null || !Files.isRegularFile(file)) {
                continue;
            }
            try {
                Files.delete(file);
                removed = true;
                AppLog.info(LogChannel.APP, "session_transcript_deleted path={0}", file);
            } catch (IOException e) {
                AppLog.warn(LogChannel.APP, "session_transcript_delete_failed path={0} error={1}",
                        file, e.getMessage());
            }
        }
        return removed;
    }

    /**
     * 把旧版 64 位 SHA-256 文件名的快照批量迁为 16 位短名；幂等，可安全重复调用。
     *
     * <p>新旧文件名共享同一摘要前缀，无需读取文件内容即可直接重命名。</p>
     */
    public void migrateLegacyFileNames() {
        if (directory == null || !Files.isDirectory(directory)) {
            return;
        }
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, "*.json")) {
            for (Path file : stream) {
                String name = file.getFileName().toString();
                String stem = name.substring(0, name.length() - ".json".length());
                if (stem.length() != 64 || !isHex(stem)) {
                    continue;
                }
                Path target = directory.resolve(
                        stem.substring(0, FILE_HASH_LENGTH) + ".json");
                if (Files.exists(target)) {
                    continue;
                }
                migrateLegacy(file, target);
            }
        } catch (IOException e) {
            AppLog.warn(LogChannel.APP, "session_transcript_migrate_failed error={0}",
                    e.getMessage());
        }
    }

    /** 旧文件名 → 短名；目标已存在或移动失败时保留旧文件。 */
    private static void migrateLegacy(Path legacy, Path target) {
        if (legacy == null || target == null || legacy.equals(target)
                || !Files.isRegularFile(legacy) || Files.exists(target)) {
            return;
        }
        try {
            Files.move(legacy, target);
            AppLog.info(LogChannel.APP, "session_transcript_renamed to={0}",
                    target.getFileName());
        } catch (IOException e) {
            AppLog.warn(LogChannel.APP, "session_transcript_rename_failed error={0}",
                    e.getMessage());
        }
    }

    /** 目录下 64 位十六进制摘要。 */
    private static boolean isHex(String value) {
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (!((ch >= '0' && ch <= '9') || (ch >= 'a' && ch <= 'f'))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 计算会话快照路径（16 位 SHA-256 前缀 + {@code .json}）。
     *
     * @param sessionId 会话 ID
     * @return 文件路径；空白 ID 返回 {@code null}
     */
    Path fileFor(String sessionId) {
        if (directory == null || sessionId == null || sessionId.isBlank()) {
            return null;
        }
        return directory.resolve(
                hash(sessionId.trim()).substring(0, FILE_HASH_LENGTH) + ".json");
    }

    /** 旧版 64 位完整摘要文件名，只用于兼容读取与迁移。 */
    private Path legacyFileFor(String sessionId) {
        if (directory == null || sessionId == null || sessionId.isBlank()) {
            return null;
        }
        return directory.resolve(hash(sessionId.trim()) + ".json");
    }

    /** 优先返回已存在的短名文件；只有旧长名文件时回退到旧路径。 */
    private Path existingFile(String sessionId) {
        Path canonical = fileFor(sessionId);
        if (canonical != null && Files.isRegularFile(canonical)) {
            return canonical;
        }
        Path legacy = legacyFileFor(sessionId);
        if (legacy != null && Files.isRegularFile(legacy)) {
            return legacy;
        }
        return canonical;
    }

    /**
     * 会话快照文件的绝对路径，供「复制会话文件路径」使用。
     *
     * <p>优先返回磁盘上真实存在的文件路径：旧版 64 位长文件名尚未迁移时返回旧路径，
     * 避免复制到尚不存在的短路径；短名与旧长名都不存在时返回规范短名路径。</p>
     *
     * @param sessionId 会话 ID
     * @return 绝对路径；空白 ID 返回 {@code null}
     */
    public Path snapshotPath(String sessionId) {
        Path file = existingFile(sessionId);
        return file == null ? null : file.toAbsolutePath().normalize();
    }

    /**
     * 会话 ID 的 SHA-256 十六进制摘要。
     *
     * <p>会话快照文件名用它，保证同一个会话 id 始终落在同一个文件上。</p>
     *
     * @param value 会话 ID
     * @return 摘要
     */
    static String hash(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /**
     * 落盘格式：顶层快照。
     *
     * @param version   格式版本
     * @param sessionId 原始会话 ID
     * @param savedAt   保存时间
     * @param items     条目
     */
    private record StoredTranscript(int version, String sessionId, String savedAt,
                                    List<StoredItem> items) {
    }

    /** 落盘格式：用户消息的图片附件引用（字节在 data/attachments）。 */
    private record StoredImage(String sha256, String mimeType, int width, int height,
                               String name) {

        /** 把附件存储的引用转成快照字段。 */
        static StoredImage of(AttachmentStore.StoredImage stored) {
            return new StoredImage(stored.sha256(), stored.mimeType(), stored.width(),
                    stored.height(), stored.name());
        }

        /** 还原成附件存储可读取的引用。 */
        AttachmentStore.StoredImage toStore() {
            return new AttachmentStore.StoredImage(sha256, mimeType, width, height, name);
        }
    }

    /** 落盘格式：用户消息的文件引用（只存路径与元数据，不复制内容）。 */
    private record StoredFile(String path, String name, String mimeType, long size,
                              String displayPath, boolean insideWorkspace) {

        /** 文件引用 → 落盘形态。 */
        static StoredFile of(FileAttachment file) {
            return new StoredFile(file.path() == null ? null : file.path().toString(),
                    file.name(), file.mimeType(), file.size(), file.displayPath(),
                    file.insideWorkspace());
        }

        /**
         * 还原成文件引用；路径不可解析时返回 {@code null}。
         *
         * <p>只还原元数据，存在性等到展示时由 {@link FileAttachment#isAvailable()} 判断，
         * 文件被删除后仍显示 {@code File unavailable}，而不是整条消息消失。</p>
         */
        FileAttachment toAttachment() {
            if (path == null || path.isBlank()) {
                return null;
            }
            try {
                return new FileAttachment(Path.of(path), name, mimeType, size, displayPath,
                        insideWorkspace);
            } catch (RuntimeException e) {
                return null;
            }
        }
    }

    /**
     * 落盘格式：一条会话条目。
     *
     * <p>用单一记录承载七种条目，读取时按 {@code type} 还原；未知类型返回 {@code null}，
     * 让旧版本新增的条目不会拖垮整份历史。</p>
     */
    private record StoredItem(
            String type,
            String role,
            String author,
            String time,
            String markdown,
            List<StoredTool> tools,
            boolean streaming,
            String severity,
            String messageKey,
            Object[] messageArgs,
            String titleKey,
            Object[] titleArgs,
            String impactKey,
            Object[] impactArgs,
            List<StoredAction> actions,
            String requestId,
            String toolName,
            String target,
            String requestText,
            List<StoredOption> options,
            int pendingCount,
            String decision,
            String label,
            List<StoredImage> images,
            List<StoredFile> files,
            String question,
            boolean questionAnswered) {

        /**
         * 条目 → 落盘形态。
         *
         * @param item 条目
         * @return 落盘形态；未知条目返回 {@code null}
         */
        static StoredItem of(ConversationItem item, AttachmentStore attachments) {
            if (item instanceof ChatMessage message) {
                List<StoredTool> tools = new ArrayList<>();
                for (ToolActivity tool : message.tools()) {
                    tools.add(StoredTool.of(tool));
                }
                List<StoredImage> images = new ArrayList<>();
                for (ImageAttachment image : message.attachments()) {
                    if (!image.isAvailable()) {
                        continue;
                    }
                    try {
                        images.add(StoredImage.of(attachments.save(image)));
                    } catch (IOException e) {
                        AppLog.warn(LogChannel.APP, "attachment_write_failed id={0} error={1}",
                                image.id(), e.getMessage());
                    }
                }
                List<StoredFile> files = new ArrayList<>();
                for (FileAttachment file : message.files()) {
                    if (file != null) {
                        files.add(StoredFile.of(file));
                    }
                }
                return new StoredItem("message", message.role().name(), message.author(),
                        message.time(), message.markdown(), tools, message.streaming(),
                        null, null, null, null, null, null, null, null,
                        null, null, null, null, null, 0, null, null, images, files, null, false);
            }
            if (item instanceof SystemNote note) {
                return new StoredItem("note", null, null, null, null, null, false,
                        note.severity().name(), note.messageKey(), note.arguments(),
                        null, null, null, null, null,
                        null, null, null, null, null, 0, null, null, null, null, null, false);
            }
            if (item instanceof ErrorNotice error) {
                List<StoredAction> actions = new ArrayList<>();
                for (ErrorAction action : error.actions()) {
                    // 登录入口依赖当前连接状态：重启后必然失效，不随快照落盘。
                    if (action.kind() == ErrorActionKind.AUTH) {
                        continue;
                    }
                    actions.add(new StoredAction(action.kind().name(), action.labelKey()));
                }
                return new StoredItem("error", null, null, null, null, null, false,
                        error.severity().name(), null, null,
                        error.titleKey(), error.titleArgs(), error.impactKey(),
                        error.impactArgs(), actions,
                        null, null, null, null, null, 0, null, null, null, null, null, false);
            }
            if (item instanceof ApprovalRequest request) {
                List<StoredOption> options = new ArrayList<>();
                for (ApprovalOption option : request.options()) {
                    options.add(new StoredOption(option.optionId(), option.label(),
                            option.kind().name()));
                }
                return new StoredItem("approval", null, null, null, null, null, false,
                        null, null, null, null, null, null, null, null,
                        request.requestId(), request.toolName(), request.target(),
                        request.requestText(), options, request.pendingCount(), null, null, null, null, null, false);
            }
            if (item instanceof ApprovalResult result) {
                return new StoredItem("approval_result", null, null, null, null, null, false,
                        null, null, null, null, null, null, null, null,
                        null, result.toolName(), result.target(), null, null, 0,
                        result.decision() == null ? null : result.decision().name(),
                        result.label(), null, null, null, false);
            }
            // 提问块在重启后无法继续作答：与审批一致，按「已取消」保留一行事实。
            if (item instanceof QuestionRequest question) {
                return new StoredItem("question", null, null, null, null, null, false,
                        null, null, null, null, null, null, null, null,
                        question.requestId(), question.toolName(), null, null, null,
                        question.pendingCount(), null, null, null, null,
                        question.question(), false);
            }
            if (item instanceof QuestionResult result) {
                return new StoredItem("question_result", null, null, null, null, null, false,
                        null, null, null, null, null, null, null, null,
                        null, result.toolName(), null, null, null, 0, null, null, null, null,
                        result.question(), result.answered());
            }
            return null;
        }

        /**
         * 落盘形态 → 条目。
         *
         * @return 条目；未知类型或字段损坏时返回 {@code null}
         */
        ConversationItem toItem(AttachmentStore attachments) {
            return switch (type == null ? "" : type) {
                case "message" -> {
                    List<ImageAttachment> loaded = new ArrayList<>();
                    if (images != null) {
                        for (StoredImage image : images) {
                            ImageAttachment attachment = attachments.load(image.toStore());
                            if (attachment != null) {
                                loaded.add(attachment);
                            }
                        }
                    }
                    List<FileAttachment> restoredFiles = new ArrayList<>();
                    if (files != null) {
                        for (StoredFile file : files) {
                            FileAttachment attachment = file == null ? null : file.toAttachment();
                            if (attachment != null) {
                                restoredFiles.add(attachment);
                            }
                        }
                    }
                    yield new ChatMessage(role(role), author, time, markdown,
                            toolItems(), streaming, loaded, restoredFiles);
                }
                case "note" -> new SystemNote(severity(severity), messageKey, messageArgs);
                case "error" -> new ErrorNotice(severity(severity), titleKey, titleArgs,
                        impactKey, impactArgs, errorActions());
                // 待审批请求在重启后已无法应答：按「已取消」保留一行事实，而不是伪装成可操作块。
                case "approval" -> new ApprovalResult(toolName, target,
                        ApprovalDecision.CANCELLED, "");
                case "approval_result" -> new ApprovalResult(toolName, target,
                        decision(decision), label);
                case "question", "question_result" -> new QuestionResult(toolName, question,
                        questionAnswered);
                default -> null;
            };
        }

        /** 读取消息角色；未知值按 Agent 处理。 */
        private static MessageRole role(String value) {
            try {
                return value == null ? MessageRole.AGENT : MessageRole.valueOf(value);
            } catch (IllegalArgumentException e) {
                return MessageRole.AGENT;
            }
        }

        /** 读取严重级别；未知值按信息级处理。 */
        private static ErrorSeverity severity(String value) {
            try {
                return value == null ? ErrorSeverity.INFO : ErrorSeverity.valueOf(value);
            } catch (IllegalArgumentException e) {
                return ErrorSeverity.INFO;
            }
        }

        /** 读取审批结果；自定义结果保留 null。 */
        private static ApprovalDecision decision(String value) {
            if (value == null || value.isBlank()) {
                return null;
            }
            try {
                return ApprovalDecision.valueOf(value);
            } catch (IllegalArgumentException e) {
                return null;
            }
        }

        /** 读取工具活动。 */
        private List<ToolActivity> toolItems() {
            if (tools == null || tools.isEmpty()) {
                return List.of();
            }
            List<ToolActivity> values = new ArrayList<>(tools.size());
            for (StoredTool tool : tools) {
                if (tool != null) {
                    values.add(tool.toTool());
                }
            }
            return List.copyOf(values);
        }

        /** 读取错误动作。 */
        private List<ErrorAction> errorActions() {
            if (actions == null || actions.isEmpty()) {
                return List.of();
            }
            List<ErrorAction> values = new ArrayList<>(actions.size());
            for (StoredAction action : actions) {
                if (action == null) {
                    continue;
                }
                ErrorAction restored = action.toAction();
                if (restored.kind() == ErrorActionKind.AUTH) {
                    continue;
                }
                values.add(restored);
            }
            return List.copyOf(values);
        }
    }

    /**
     * 落盘格式：一条工具活动。
     */
    private record StoredTool(
            String name,
            String nameKey,
            String target,
            String kind,
            String state,
            String statusKey,
            String duration,
            List<String> detailLines,
            String command,
            Integer additions,
            Integer deletions) {

        /** 工具活动 → 落盘形态。 */
        static StoredTool of(ToolActivity tool) {
            return new StoredTool(tool.name(), tool.nameKey(), tool.target(),
                    tool.kind().name(), tool.state().name(), tool.statusKey(), tool.duration(),
                    tool.detailLines(), tool.command(),
                    tool.hasLineStats() ? tool.additions() : null,
                    tool.hasLineStats() ? tool.deletions() : null);
        }

        /** 落盘形态 → 工具活动；未知枚举按中性值处理。 */
        ToolActivity toTool() {
            int add = additions == null ? -1 : additions;
            int del = deletions == null ? -1 : deletions;
            return new ToolActivity(name, nameKey, target, kind(kind), state(state), statusKey,
                    duration, detailLines, command, add, del);
        }

        /** 读取工具类型。 */
        private static ToolKind kind(String value) {
            try {
                return value == null ? ToolKind.OTHER : ToolKind.valueOf(value);
            } catch (IllegalArgumentException e) {
                return ToolKind.OTHER;
            }
        }

        /**
         * 读取工具状态。
         *
         * <p>快照是落盘那一刻的静止画面：恢复时不可能还有真正在跑的工具。历史快照里残留的
         * {@code QUEUED} / {@code RUNNING} / {@code WAITING_APPROVAL} 必须收敛为取消态，否则
         * 恢复后行内扫光会永久扫描（会话已经不在运行，也不会再有终态补发）。</p>
         */
        private static ToolState state(String value) {
            try {
                ToolState parsed = value == null ? ToolState.COMPLETED : ToolState.valueOf(value);
                return parsed.isActive() ? ToolState.CANCELLED : parsed;
            } catch (IllegalArgumentException e) {
                return ToolState.COMPLETED;
            }
        }
    }

    /**
     * 落盘格式：错误块动作。
     *
     * @param kind     动作类型
     * @param labelKey 文案 key
     */
    private record StoredAction(String kind, String labelKey) {

        /** 动作 → 落盘形态。 */
        ErrorAction toAction() {
            ErrorActionKind value;
            try {
                value = kind == null ? ErrorActionKind.RETRY : ErrorActionKind.valueOf(kind);
            } catch (IllegalArgumentException e) {
                value = ErrorActionKind.RETRY;
            }
            return new ErrorAction(value, labelKey);
        }
    }

    /**
     * 落盘格式：审批选项。
     *
     * @param optionId 协议选项 ID
     * @param label    原始文案
     * @param kind     语义档位
     */
    private record StoredOption(String optionId, String label, String kind) {

        /** 落盘形态 → 选项。 */
        ApprovalOption toOption() {
            ApprovalOptionKind value;
            try {
                value = kind == null ? ApprovalOptionKind.OTHER
                        : ApprovalOptionKind.valueOf(kind);
            } catch (IllegalArgumentException e) {
                value = ApprovalOptionKind.OTHER;
            }
            return new ApprovalOption(optionId, label, value);
        }
    }
}
