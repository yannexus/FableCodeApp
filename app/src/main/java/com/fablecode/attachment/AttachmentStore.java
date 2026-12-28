package com.fablecode.attachment;

import com.fablecode.logging.AppLog;
import com.fablecode.logging.LogChannel;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 图片附件的本地存储：按内容摘要写入 {@code data/attachments/}，
 * 会话快照只保存引用，避免把 base64 塞进 sessions 文件。
 */
public final class AttachmentStore {

    /** 附件目录。 */
    private final Path directory;

    /**
     * 构造。
     *
     * @param directory 附件目录
     */
    public AttachmentStore(Path directory) {
        this.directory = directory;
    }

    /**
     * 保存一张图片（同内容不重复写）。
     *
     * @param image 图片
     * @return 可写入会话快照的引用
     * @throws IOException 写盘失败
     */
    public StoredImage save(ImageAttachment image) throws IOException {
        Files.createDirectories(directory);
        Path file = directory.resolve(image.id() + image.extension());
        if (!Files.isRegularFile(file)) {
            try (InputStream input = image.openStream()) {
                Files.copy(input, file);
            }
        }
        return new StoredImage(image.id(), image.mimeType(), image.width(), image.height(),
                image.name());
    }

    /**
     * 读取会话快照里的图片引用。文件丢失时返回占位附件，不阻断历史加载。
     *
     * @param stored 快照引用
     * @return 图片；引用为 null 时返回 null
     */
    public ImageAttachment load(StoredImage stored) {
        if (stored == null) {
            return null;
        }
        Path file = directory.resolve(stored.sha256() + ImageAttachment.extensionOf(stored.mimeType()));
        if (!Files.isRegularFile(file)) {
            return ImageAttachment.missing(stored.name(), stored.mimeType(),
                    stored.width(), stored.height());
        }
        try {
            byte[] bytes = Files.readAllBytes(file);
            return new ImageAttachment(stored.sha256(), stored.mimeType(), bytes,
                    stored.width(), stored.height(), stored.name());
        } catch (IOException e) {
            AppLog.warn(LogChannel.APP, "attachment_read_failed path={0} error={1}",
                    file, e.getMessage());
            return ImageAttachment.missing(stored.name(), stored.mimeType(),
                    stored.width(), stored.height());
        }
    }

    /** 会话快照里的附件引用。 */
    public record StoredImage(String sha256, String mimeType, int width, int height, String name) {
    }
}
