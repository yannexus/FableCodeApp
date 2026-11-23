package com.fablecode.attachment;

import com.fablecode.i18n.I18nKeys;
import javafx.application.Platform;
import javafx.scene.image.WritableImage;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 剪贴板图片的缩放、编码与限额。 */
class ClipboardImagesTest {

    /** 初始化 JavaFX 工具包（离屏，不显示窗口）。 */
    @BeforeAll
    static void startFx() throws Exception {
        FutureTask<Void> ready = new FutureTask<>(() -> null);
        try {
            Platform.startup(ready);
        } catch (IllegalStateException alreadyStarted) {
            Platform.runLater(ready);
        }
        ready.get(15, TimeUnit.SECONDS);
    }

    /** 普通位图编码为 PNG，并计算内容摘要。 */
    @Test
    void encodesBitmapAsPng() {
        WritableImage image = new WritableImage(8, 6);
        for (int y = 0; y < 6; y++) {
            for (int x = 0; x < 8; x++) {
                image.getPixelWriter().setArgb(x, y, 0xFF112233);
            }
        }
        ClipboardImages.Result result = ClipboardImages.fromFx(image);
        assertTrue(result.ok());
        assertEquals("image/png", result.image().mimeType());
        assertEquals(8, result.image().width());
        assertEquals(6, result.image().height());
        assertNull(result.errorKey());
        byte[] bytes = result.image().bytes();
        assertEquals(0x89, bytes[0] & 0xFF, "PNG magic");
        assertEquals(ImageAttachment.sha256(bytes), result.image().id());
    }

    /** 超大图片按长边缩放到上限。 */
    @Test
    void downscalesToMaxDimension() {
        WritableImage image = new WritableImage(3000, 1000);
        ClipboardImages.Result result = ClipboardImages.fromFx(image);
        assertTrue(result.ok());
        assertEquals(ImageAttachment.MAX_DIMENSION, result.image().width());
        assertEquals(683, result.image().height());
        assertTrue(result.image().bytes().length <= ImageAttachment.MAX_BYTES);
    }

    /** 空图片返回 i18n 错误 key，不进入输入器。 */
    @Test
    void invalidImageReturnsI18nKey() {
        ClipboardImages.Result result = ClipboardImages.fromFx(null);
        assertFalse(result.ok());
        assertEquals(I18nKeys.UI_IMAGE_UNSUPPORTED, result.errorKey());
    }
}
