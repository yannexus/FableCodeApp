package com.fablecode.ui.brand;

import java.awt.image.BufferedImage;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import javafx.scene.image.Image;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 品牌图标资源守卫。
 *
 * <p>图标是纯资源，代码路径很容易「编译通过、发布少一张」；这里把窗口档位、托盘尺寸和
 * jpackage 用的 ICO 目录都固定下来。</p>
 */
class AppIconTest {

  /** 窗口图标必须覆盖 16–256 的全部档位，且都是正方形。 */
  @Test
  void windowImagesCoverAllBundledSizes() {
    List<Image> images = AppIcon.windowImages();
    double[] widths = images.stream().mapToDouble(Image::getWidth).toArray();
    assertArrayEquals(new double[] {16, 24, 32, 48, 64, 128, 256}, widths, 0.0001);
    assertTrue(images.stream().allMatch(image -> image.getWidth() == image.getHeight()));
  }

  /** 托盘只取 32px。 */
  @Test
  void trayImageIs32Square() {
    BufferedImage image = AppIcon.trayImage();
    assertEquals(32, image.getWidth());
    assertEquals(32, image.getHeight());
  }

  /** ICO 目录必须包含七个尺寸；256 在 ICO 里按规范记作 0。 */
  @Test
  void icoContainsEveryWindowsSize() throws IOException {
    try (InputStream in = AppIcon.class.getResourceAsStream("/com/fablecode/ui/brand/fablecode.ico")) {
      assertNotNull(in);
      DataInputStream data = new DataInputStream(in);
      assertEquals(0, le16(data));
      assertEquals(1, le16(data));
      int count = le16(data);
      assertEquals(7, count);
      int[] expected = {16, 24, 32, 48, 64, 128, 0};
      for (int i = 0; i < count; i++) {
        assertEquals(expected[i], data.readUnsignedByte());
        assertEquals(expected[i], data.readUnsignedByte());
        data.readNBytes(14);
      }
    }
  }

  /** ICO 头按小端存放。 */
  private static int le16(DataInputStream data) throws IOException {
    return data.readUnsignedByte() | (data.readUnsignedByte() << 8);
  }
}
