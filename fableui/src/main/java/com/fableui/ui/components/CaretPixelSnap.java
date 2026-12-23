package com.fableui.ui.components;

import java.lang.reflect.Field;
import javafx.beans.InvalidationListener;
import javafx.beans.value.ChangeListener;
import javafx.collections.ListChangeListener;
import javafx.geometry.Point2D;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Skin;
import javafx.scene.control.SkinBase;
import javafx.scene.control.TextInputControl;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.PathElement;
import javafx.stage.Window;

/**
 * 输入框光标像素对齐。
 *
 * <p>
 * JavaFX 原生光标是一条 1 逻辑像素宽的竖线，x 坐标直接取文本排版结果，没有对齐设备像素。
 * 比例字体下位置带小数，1px 竖线落在不同子像素相位上时，抗锯齿后会出现一列或两列覆盖，
 * 看起来就是同一输入框里光标时粗时细，单行和多行输入框也对不上。
 * </p>
 *
 * <p>
 * 这里监听皮肤里的 {@code caretPath}，把光标中心对齐到设备像素网格，并把描边宽度换算成
 * 整数物理像素：100% 下是清晰的 1px，150% 下是清晰的 2px，而不是 1.5px 的灰边。
 * </p>
 */
final class CaretPixelSnap {

  /** 皮肤里的光标节点。 */
  private final Path caretPath;

  /** 所属输入控件。 */
  private final TextInputControl control;

  /** 当前绑定的场景，用来挂载布局后的脉冲对齐与窗口缩放监听。 */
  private Scene scene;

  /** 当前绑定的窗口，用来监听 DPI 变化。 */
  private Window window;

  /** 场景时钟每帧布局后对齐一次，覆盖父容器小数像素平移等不触发布局的情况。 */
  private final Runnable pulseListener = this::align;

  /** 是否已释放。 */
  private boolean disposed;

  /** 防止自己改 translateX 时重入。 */
  private boolean aligning;

  /** 光标路径元素变化（光标移动、输入、换行、滚动）。 */
  private final ListChangeListener<PathElement> elementsListener = change -> align();

  /** 光标路径自身位置或父级变换变化。 */
  private final InvalidationListener geometryListener = observable -> align();

  /** 场景所在窗口切换。 */
  private final ChangeListener<Window> sceneWindowListener =
      (observable, oldWindow, newWindow) -> updateWindow(newWindow);

  /** 场景切换。 */
  private final ChangeListener<Scene> sceneListener =
      (observable, oldScene, newScene) -> updateScene(newScene);

  /** 窗口渲染缩放变化（窗口拖到不同 DPI 显示器）。 */
  private final InvalidationListener scaleListener = observable -> align();

  /**
   * 为指定控件的皮肤安装光标对齐。
   *
   * @param control 输入控件
   * @param skin    输入控件皮肤
   * @return 安装结果；找不到光标节点时返回 null
   */
  static CaretPixelSnap install(TextInputControl control, SkinBase<?> skin) {
    Path caretPath = caretPathOf(skin);
    if (caretPath == null) {
      return null;
    }
    return new CaretPixelSnap(control, caretPath);
  }

  /**
   * 从皮肤里取原生光标路径。
   *
   * <p>
   * JavaFX 没有公开访问器，且 {@code caretPath} 在 {@code TextInputControlSkin} 里是包私有的。
   * 当前应用以 classpath 方式运行 JavaFX，反射可直接读取；字段不存在时静默退回原生行为。
   * </p>
   *
   * @param skin 皮肤
   * @return 光标路径，找不到时为 null
   */
  private static Path caretPathOf(Skin<?> skin) {
    for (Class<?> type = skin.getClass(); type != null; type = type.getSuperclass()) {
      try {
        Field field = type.getDeclaredField("caretPath");
        field.setAccessible(true);
        Object value = field.get(skin);
        return value instanceof Path path ? path : null;
      } catch (NoSuchFieldException ignored) {
        // 继续向父类找
      } catch (RuntimeException | IllegalAccessException inaccessible) {
        return null;
      }
    }
    return null;
  }

  private CaretPixelSnap(TextInputControl control, Path caretPath) {
    this.control = control;
    this.caretPath = caretPath;

    caretPath.getElements().addListener(elementsListener);
    caretPath.layoutXProperty().addListener(geometryListener);
    caretPath.localToSceneTransformProperty().addListener(geometryListener);
    control.sceneProperty().addListener(sceneListener);

    Scene currentScene = control.getScene();
    if (currentScene != null) {
      updateScene(currentScene);
    }
    align();
  }

  /**
   * 解除全部监听。
   */
  void dispose() {
    if (disposed) {
      return;
    }
    disposed = true;
    caretPath.getElements().removeListener(elementsListener);
    caretPath.layoutXProperty().removeListener(geometryListener);
    caretPath.localToSceneTransformProperty().removeListener(geometryListener);
    control.sceneProperty().removeListener(sceneListener);
    updateScene(null);
  }

  /**
   * 切换监听的场景，并同步挂载/移除其上的布局后监听。
   *
   * @param next 新场景，可为 null
   */
  private void updateScene(Scene next) {
    if (scene == next) {
      return;
    }
    if (scene != null) {
      scene.windowProperty().removeListener(sceneWindowListener);
      scene.removePostLayoutPulseListener(pulseListener);
    }
    scene = next;
    if (scene != null) {
      scene.windowProperty().addListener(sceneWindowListener);
      scene.addPostLayoutPulseListener(pulseListener);
      updateWindow(scene.getWindow());
    } else {
      updateWindow(null);
    }
  }

  /**
   * 切换监听的窗口并立即重新对齐。
   *
   * @param next 新窗口，可为 null
   */
  private void updateWindow(Window next) {
    if (window == next) {
      return;
    }
    if (window != null) {
      window.renderScaleXProperty().removeListener(scaleListener);
      window.renderScaleYProperty().removeListener(scaleListener);
    }
    window = next;
    if (window != null) {
      window.renderScaleXProperty().addListener(scaleListener);
      window.renderScaleYProperty().addListener(scaleListener);
    }
    align();
  }

  /**
   * 把光标对齐到设备像素网格。
   *
   * <p>
   * 每次都从父节点坐标重新计算目标 translateX，而不是基于当前 translateX 做增量修正：
   * JavaFX 的 localToScene 变换在同一个 pulse 内可能尚未刷新，增量修正会被重复叠加，
   * 导致 translateX 越漂越远。直接算绝对目标值即使在同一帧内被多次调用也保持稳定。
   * </p>
   */
  void align() {
    if (disposed || aligning) {
      return;
    }
    double elementX = caretLocalX(caretPath);
    if (Double.isNaN(elementX)) {
      return;
    }
    Parent parent = caretPath.getParent();
    if (parent == null) {
      return;
    }

    // 忽略自身的 translateX，从父坐标系求光标未修正时的位置和父级缩放
    double baseX = elementX + caretPath.getLayoutX();
    Point2D origin = parent.localToScene(baseX, 0);
    Point2D unit = parent.localToScene(baseX + 1, 0);
    double localScaleX = unit.getX() - origin.getX();
    if (!(localScaleX > 0.01) || !Double.isFinite(localScaleX)) {
      return;
    }

    double renderScaleX = renderScaleX();
    double deviceScale = localScaleX * renderScaleX;
    int physicalWidth = physicalWidth(deviceScale);
    double strokeWidth = physicalWidth / deviceScale;

    double centerDevice = origin.getX() * renderScaleX;
    double targetDevice = snappedCenterDevice(centerDevice, physicalWidth);
    double wantedTranslateX = (targetDevice / renderScaleX - origin.getX()) / localScaleX;

    aligning = true;
    try {
      if (Math.abs(caretPath.getStrokeWidth() - strokeWidth) > 1e-6) {
        caretPath.setStrokeWidth(strokeWidth);
      }
      if (Math.abs(caretPath.getTranslateX() - wantedTranslateX) > 1e-6) {
        caretPath.setTranslateX(wantedTranslateX);
      }
    } finally {
      aligning = false;
    }
  }

  /**
   * 当前窗口的渲染缩放；未挂到窗口时按 1 处理，挂上窗口后会重新对齐。
   *
   * @return 水平渲染缩放
   */
  private double renderScaleX() {
    if (window != null) {
      double scale = window.getRenderScaleX();
      if (scale > 0.01 && Double.isFinite(scale)) {
        return scale;
      }
    }
    return 1.0;
  }

  /**
   * 取光标竖线的局部 x 坐标。
   *
   * @param path 光标路径
   * @return 竖线 x 坐标，没有有效元素时为 NaN
   */
  private static double caretLocalX(Path path) {
    for (PathElement element : path.getElements()) {
      if (element instanceof MoveTo move) {
        return move.getX();
      }
      if (element instanceof LineTo line) {
        return line.getX();
      }
    }
    return Double.NaN;
  }

  /**
   * 光标描边应占用的整数物理像素宽度。
   *
   * @param deviceScale 局部坐标到设备像素的总缩放
   * @return 至少 1 个物理像素
   */
  static int physicalWidth(double deviceScale) {
    return Math.max(1, (int) Math.round(deviceScale));
  }

  /**
   * 把光标中心对齐到设备像素网格。
   *
   * <p>
   * 线宽为偶数物理像素时中心落在整像素边界，线宽为奇数时中心落在半像素位置，
   * 这样描边左右边缘都正好落在像素边界上，不会再出现半覆盖导致的粗细变化。
   * </p>
   *
   * @param centerDevice  当前设备坐标下的中心 x
   * @param physicalWidth 物理像素宽度
   * @return 对齐后的设备坐标中心 x
   */
  static double snappedCenterDevice(double centerDevice, int physicalWidth) {
    double half = physicalWidth / 2.0;
    return Math.round(centerDevice - half) + half;
  }
}