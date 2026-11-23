package com.fablecode.attachment;

import java.util.List;

/**
 * 输入器一次提交的载荷：文本 + 可选图片 + 可选文件引用。
 *
 * <p>文本可为空，只要带图片或文件也允许发送；ACP 侧会把三部分拆成 ContentBlock：
 * 文本 → {@code text}，图片 → {@code image}，文件 → {@code resource_link}。</p>
 *
 * @param text   用户文本（可为空串）
 * @param images 随附图片（顺序即发送顺序）
 * @param files  随附文件引用（顺序即发送顺序）
 */
public record ComposerPayload(String text, List<ImageAttachment> images,
                              List<FileAttachment> files) {

    /**
     * 规范化字段，避免 UI 层判空。
     */
    public ComposerPayload {
        text = text == null ? "" : text;
        images = images == null ? List.of() : List.copyOf(images);
        files = files == null ? List.of() : List.copyOf(files);
    }

    /**
     * 兼容构造：只有文本与图片。
     *
     * @param text   文本
     * @param images 图片
     */
    public ComposerPayload(String text, List<ImageAttachment> images) {
        this(text, images, List.of());
    }

    /**
     * 构造纯文本载荷。
     *
     * @param text 用户文本
     * @return 载荷
     */
    public static ComposerPayload text(String text) {
        return new ComposerPayload(text, List.of(), List.of());
    }

    /**
     * 是否没有任何可发送内容。
     *
     * @return 文本空白且没有图片、文件时为 {@code true}
     */
    public boolean isEmpty() {
        return text.isBlank() && images.isEmpty() && files.isEmpty();
    }
}