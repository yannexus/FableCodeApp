package com.fablecode.ui.shell;

import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.icon.LucideIcon;
import com.fablecode.ui.shell.WorkbenchModel.FilePreview;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * 文件页签（原型 {@code .file-view}）：文本走行号 + 轻语法着色，可按需启用编辑与保存；
 * 图片支持等比适应与放大缩小。
 */
public final class FilePane extends VBox {

  /** 图片最小缩放比例。 */
  private static final double MIN_ZOOM = 0.05;

  /** 图片最大缩放比例。 */
  private static final double MAX_ZOOM = 8.0;

  /** 按钮 / 键盘单次缩放倍率。 */
  private static final double ZOOM_STEP = 1.25;

  /** 虚拟化的代码行容器：只建视口附近的行，文件再大也不全量建节点。 */
  private final CodeLinesView code;

  /** 代码滚动区。 */
  private final FScrollPane codeScroll;

  /** 图片区域（滚动区 + 悬浮缩放工具条）。 */
  private final StackPane imageArea;

  /** 图片滚动容器。 */
  private final FScrollPane imageScroll;

  /** 图片居中舞台：尺寸随缩放与视口变化。 */
  private final StackPane imageStage;

  /** 图片节点。 */
  private final ImageView imageView = new ImageView();

  /** 图片无法预览时的提示。 */
  private final Label imageNotice = new Label();

  /** 缩放工具条。 */
  private final HBox zoomBar;

  /** 缩小按钮。 */
  private final FButton zoomOutButton;

  /** 放大按钮。 */
  private final FButton zoomInButton;

  /** 当前缩放百分比（点击恢复到适应窗口）。 */
  private final FButton zoomLabelButton;

  /** 当前预览。 */
  private FilePreview preview;

  /** 当前是否处于图片预览模式。 */
  private boolean imageMode;

  /** 文本页签是否允许编辑。 */
  private boolean editable;

  /** 保存回调。 */
  private Runnable onSaveRequested;

  /** 脏状态回调。 */
  private Consumer<Boolean> onDirtyChanged;

  /** 当前显示的图片（用于刷新比较与回归断言）。 */
  private Image image;

  /** 是否处于「适应窗口」模式；手动放大 / 缩小后为 false。 */
  private boolean fitZoom = true;

  /** 手动缩放比例（1.0 = 图片原始像素 1:1）。 */
  private double zoom = 1.0;

  /** 当前实际显示比例（适应模式下为计算出的 fit 比例）。 */
  private double displayedScale = 1.0;

  /** 当前工作区根；复制路径时要给出绝对路径，而不是仓库内相对路径。 */
  private java.nio.file.Path root;

  /**
   * 构造。
   */
  public FilePane() {
    getStyleClass().add("fx-file-pane");

    // 长行不折行、不裁切：内容保持自己的宽度（FScrollPane 默认 fitToWidth=true 会把它
    // 拉回视口宽、长行只能被裁掉），超出视口时出现横向滚动条。
    codeScroll = FScrollPane.of(null).bothDirections().fitToWidth(false);
    codeScroll.getStyleClass().add("fx-file-scroll");
    VBox.setVgrow(codeScroll, Priority.ALWAYS);
    code = new CodeLinesView(codeScroll);
    code.setOnSaveRequested(() -> {
      if (onSaveRequested != null) {
        onSaveRequested.run();
      }
    });
    code.setOnDirtyChanged(() -> {
      if (onDirtyChanged != null) {
        onDirtyChanged.accept(code.isDirty());
      }
    });
    codeScroll.setContent(code);

    // 图片预览：舞台尺寸随视口 / 缩放更新，未放大时由舞台居中，放大后滚筒式滚动。
    imageStage = new StackPane();
    imageStage.getStyleClass().add("fx-file-image-stage");
    imageView.setPreserveRatio(true);
    imageView.setSmooth(true);
    imageNotice.getStyleClass().add("fx-file-notice");
    imageNotice.setWrapText(true);
    imageNotice.setVisible(false);
    imageNotice.setManaged(false);
    imageStage.getChildren().addAll(imageView, imageNotice);
    imageScroll = FScrollPane.of(imageStage).bothDirections().fitToWidth(false).fitToHeight(false);
    imageScroll.getStyleClass().addAll("fx-file-scroll", "fx-file-image-scroll");
    imageScroll.viewportBoundsProperty()
        .addListener((observable, oldBounds, bounds) -> updateImageLayout());
    imageScroll.addEventFilter(ScrollEvent.SCROLL, this::handleImageScroll);
    imageScroll.addEventFilter(MouseEvent.MOUSE_PRESSED, event -> imageScroll.requestFocus());

    zoomOutButton = FButton.iconOnly(FIcon.of(LucideIcon.Glyph.MINUS, "fx-file-zoom-icon"))
        .tooltip(I18n.get(I18nKeys.UI_FILE_IMAGE_ZOOM_OUT));
    zoomOutButton.getStyleClass().add("fx-file-zoom-btn");
    zoomOutButton.setOnAction(event -> zoomOut());
    zoomInButton = FButton.iconOnly(FIcon.of(LucideIcon.Glyph.PLUS, "fx-file-zoom-icon"))
        .tooltip(I18n.get(I18nKeys.UI_FILE_IMAGE_ZOOM_IN));
    zoomInButton.getStyleClass().add("fx-file-zoom-btn");
    zoomInButton.setOnAction(event -> zoomIn());
    zoomLabelButton = FButton.of("100%", FButton.Variant.BARE)
        .tooltip(I18n.get(I18nKeys.UI_FILE_IMAGE_ZOOM_FIT));
    zoomLabelButton.getStyleClass().add("fx-file-zoom-label");
    zoomLabelButton.setOnAction(event -> resetZoom());
    zoomBar = new HBox(2, zoomOutButton, zoomLabelButton, zoomInButton);
    zoomBar.getStyleClass().add("fx-file-zoom-bar");
    zoomBar.setAlignment(Pos.CENTER);
    zoomBar.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
    zoomBar.setVisible(false);
    zoomBar.setManaged(false);

    imageArea = new StackPane(imageScroll, zoomBar);
    imageArea.getStyleClass().add("fx-file-image-area");
    StackPane.setAlignment(zoomBar, Pos.BOTTOM_RIGHT);
    StackPane.setMargin(zoomBar, new Insets(0, 12, 12, 0));
    VBox.setVgrow(imageArea, Priority.ALWAYS);
    imageArea.setVisible(false);
    imageArea.setManaged(false);

    // 快捷键：Ctrl+= / Ctrl+- / Ctrl+0（焦点在页签内任意节点时生效）。
    addEventFilter(KeyEvent.KEY_PRESSED, event -> {
      if (!imageMode || !canZoom()
          || !(event.isShortcutDown() || event.isControlDown())) {
        return;
      }
      boolean handled = true;
      switch (event.getCode()) {
        case EQUALS, PLUS, ADD -> zoomIn();
        case MINUS, SUBTRACT -> zoomOut();
        case DIGIT0, NUMPAD0 -> resetZoom();
        default -> handled = false;
      }
      if (handled) {
        event.consume();
      }
    });

    getChildren().addAll(codeScroll, imageArea);
  }

  /** 鼠标 Ctrl+滚轮缩放。 */
  private void handleImageScroll(ScrollEvent event) {
    if (!imageMode || !canZoom()
        || !(event.isControlDown() || event.isShortcutDown())) {
      return;
    }
    double delta = event.getDeltaY();
    if (delta == 0) {
      return;
    }
    event.consume();
    zoomBy(Math.pow(1.15, delta > 0 ? 1 : -1));
  }

  /** 当前图片是否可用。 */
  private boolean canZoom() {
    return image != null && image.getWidth() > 0 && image.getHeight() > 0
        && imageNotice.getText().isBlank();
  }

  /** 适应窗口时的缩放比例：等比缩到可用区域，且不超过 100%。 */
  private double fitScale() {
    if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
      return 1.0;
    }
    double padW = imageStage.snappedLeftInset() + imageStage.snappedRightInset();
    double padH = imageStage.snappedTopInset() + imageStage.snappedBottomInset();
    double availableWidth = imageScroll.getViewportBounds().getWidth() - padW;
    double availableHeight = imageScroll.getViewportBounds().getHeight() - padH;
    if (availableWidth <= 0 || availableHeight <= 0) {
      return 1.0;
    }
    return Math.min(1.0,
        Math.min(availableWidth / image.getWidth(), availableHeight / image.getHeight()));
  }

  /** 当前实际显示比例（显示像素 / 图片像素）。 */
  private double currentScale() {
    return fitZoom ? fitScale() : zoom;
  }

  /** 图片尺寸变化 / 缩放 / 视口变化后重算舞台与图片显示尺寸。 */
  private void updateImageLayout() {
    double viewportWidth = imageScroll.getViewportBounds().getWidth();
    double viewportHeight = imageScroll.getViewportBounds().getHeight();
    if (image == null || image.getWidth() <= 0 || image.getHeight() <= 0) {
      displayedScale = 1.0;
      double width = Math.max(viewportWidth, 1);
      double height = Math.max(viewportHeight, 1);
      imageStage.setPrefSize(width, height);
      imageStage.setMinSize(width, height);
      imageStage.requestLayout();
      updateZoomControls();
      return;
    }
    double scale = currentScale();
    displayedScale = scale;
    double scaledWidth = Math.max(1, image.getWidth() * scale);
    double scaledHeight = Math.max(1, image.getHeight() * scale);
    imageView.setFitWidth(scaledWidth);
    imageView.setFitHeight(scaledHeight);
    double padW = imageStage.snappedLeftInset() + imageStage.snappedRightInset();
    double padH = imageStage.snappedTopInset() + imageStage.snappedBottomInset();
    double stageWidth = Math.max(Math.max(viewportWidth, 1), scaledWidth + padW);
    double stageHeight = Math.max(Math.max(viewportHeight, 1), scaledHeight + padH);
    if (Math.abs(imageStage.getPrefWidth() - stageWidth) > 0.01) {
      imageStage.setPrefWidth(stageWidth);
    }
    if (Math.abs(imageStage.getPrefHeight() - stageHeight) > 0.01) {
      imageStage.setPrefHeight(stageHeight);
    }
    if (Math.abs(imageStage.getMinWidth() - stageWidth) > 0.01) {
      imageStage.setMinWidth(stageWidth);
    }
    if (Math.abs(imageStage.getMinHeight() - stageHeight) > 0.01) {
      imageStage.setMinHeight(stageHeight);
    }
    imageStage.requestLayout();
    updateZoomControls();
  }

  /** 刷新工具条百分比与按钮禁用态。 */
  private void updateZoomControls() {
    long percent = Math.max(1, Math.round(displayedScale * 100));
    String label = percent + "%";
    zoomLabelButton.setText(label);
    zoomLabelButton.setAccessibleText(label + " " + I18n.get(I18nKeys.UI_FILE_IMAGE_ZOOM_FIT));
    boolean usable = canZoom();
    zoomOutButton.setDisable(!usable || displayedScale <= MIN_ZOOM + 0.0001);
    zoomInButton.setDisable(!usable || displayedScale >= MAX_ZOOM - 0.0001);
    zoomLabelButton.setDisable(!usable);
    zoomBar.setVisible(usable);
    zoomBar.setManaged(usable);
  }

  /** 放大一档（至少从当前适应比例放大）。 */
  void zoomIn() {
    zoomBy(ZOOM_STEP);
  }

  /** 缩小一档。 */
  void zoomOut() {
    zoomBy(1.0 / ZOOM_STEP);
  }

  /** 以当前实际显示比例为基础缩放，并尽量保持视口中心。 */
  private void zoomBy(double factor) {
    if (!canZoom()) {
      return;
    }
    double oldH = imageScroll.getHvalue();
    double oldV = imageScroll.getVvalue();
    boolean fitsWidth = imageStage.getWidth()
        <= imageScroll.getViewportBounds().getWidth() + 0.5;
    boolean fitsHeight = imageStage.getHeight()
        <= imageScroll.getViewportBounds().getHeight() + 0.5;
    fitZoom = false;
    zoom = clamp(currentScale() * factor, MIN_ZOOM, MAX_ZOOM);
    updateImageLayout();
    imageScroll.setHvalue(fitsWidth ? 0.5 : oldH);
    imageScroll.setVvalue(fitsHeight ? 0.5 : oldV);
  }

  /** 恢复「适应窗口」缩放。 */
  void resetZoom() {
    if (!canZoom()) {
      return;
    }
    fitZoom = true;
    zoom = 1.0;
    updateImageLayout();
    imageScroll.setHvalue(0.5);
    imageScroll.setVvalue(0.5);
  }

  /** 限制缩放比例到允许区间。 */
  private static double clamp(double value, double min, double max) {
    return Math.max(min, Math.min(max, value));
  }

  /**
   * 绑定工作区根目录；没有根时复制相对路径。
   *
   * @param root 工作区根
   */
  public void setRoot(java.nio.file.Path root) {
    this.root = root;
  }

  /**
   * 当前预览的绝对路径（状态栏 Copy path 用）；无预览时为空串。
   *
   * @return 绝对路径
   */
  public String absolutePath() {
    if (preview == null) {
      return "";
    }
    if (root == null) {
      return preview.path();
    }
    return root.resolve(preview.path()).toAbsolutePath().normalize().toString();
  }

  /**
   * 装载文件预览。
   *
   * @param value 预览
   */
  public void setFile(FilePreview value) {
    preview = value;
    setImageMode(false);
    applyImage(null, "");
    editable = false;
    code.setEditable(false);
    code.setContent(value == null ? "" : value.content());
  }

  /**
   * 是否允许编辑当前文本页签（图片页签永远只读）。
   *
   * @param value 是否允许编辑
   */
  public void setEditable(boolean value) {
    editable = value && !imageMode;
    code.setEditable(editable);
  }

  /** 当前页签是否可编辑。 */
  public boolean isEditable() {
    return editable && !imageMode && code.isEditable();
  }

  /**
   * 应用文件编辑器行高倍率（独立于会话字体）。
   *
   * @param value 行高倍率
   */
  public void setEditorLineHeight(double value) {
    code.setLineHeight(value);
  }

  /** 当前页签是否有未保存改动。 */
  public boolean isDirty() {
    return !imageMode && code.isDirty();
  }

  /** 当前编辑后的完整正文（保留原换行风格与末尾换行）。 */
  public String editedText() {
    return code.text();
  }

  /** 保存成功后把当前正文标记为新的干净基线。 */
  public void markSaved() {
    markSaved(code.text());
  }

  /**
   * 保存成功后按写盘快照标记干净基线；写盘期间的新输入仍保持未保存状态。
   *
   * @param savedText 已成功写入磁盘的正文
   */
  public void markSaved(String savedText) {
    String snapshot = savedText == null ? "" : savedText;
    code.markSaved(snapshot);
    if (preview != null) {
      preview = new FilePreview(preview.path(), preview.language(), snapshot,
          preview.modified(), preview.encoding(), preview.editable());
    }
  }

  /**
   * Ctrl/Cmd+S 保存请求回调。
   *
   * @param action 回调
   */
  public void setOnSaveRequested(Runnable action) {
    onSaveRequested = action;
  }

  /**
   * 脏状态回调。
   *
   * @param listener 回调
   */
  public void setOnDirtyChanged(Consumer<Boolean> listener) {
    onDirtyChanged = listener;
  }

  /**
   * 装载图片预览。
   *
   * @param value        预览元数据（路径 / 修改标记等）
   * @param image        已解码图片；加载失败时为 null
   * @param errorMessage 图片不可预览的提示；成功时为空串
   */
  public void setImage(FilePreview value, Image image, String errorMessage) {
    preview = value;
    setImageMode(true);
    applyImage(image, errorMessage);
  }

  /**
   * 刷新已打开的图片页签：图片内容或错误提示已变时替换显示。
   *
   * @param value        最新预览元数据
   * @param image        最新图片；加载失败时为 null
   * @param errorMessage 最新错误提示；成功时为空串
   * @return true 表示图片显示发生了变化
   */
  public boolean updateImage(FilePreview value, Image image, String errorMessage) {
    if (value == null) {
      return false;
    }
    String nextError = errorMessage == null ? "" : errorMessage;
    boolean changed = !imageMode || preview == null
        || !Objects.equals(preview.content(), value.content())
        || !Objects.equals(preview.encoding(), value.encoding())
        || this.image != image || !nextError.equals(imageNotice.getText());
    preview = value;
    if (changed) {
      setImageMode(true);
      applyImage(image, nextError);
    }
    return changed;
  }

  /** 切换文本 / 图片显示区域。 */
  private void setImageMode(boolean value) {
    if (imageMode == value) {
      return;
    }
    imageMode = value;
    codeScroll.setVisible(!value);
    codeScroll.setManaged(!value);
    imageArea.setVisible(value);
    imageArea.setManaged(value);
  }

  /** 应用图片与错误提示：两者互斥，有错误时只显示提示行；换图后回到适应窗口。 */
  private void applyImage(Image value, String errorMessage) {
    image = value;
    fitZoom = true;
    zoom = 1.0;
    String error = errorMessage == null ? "" : errorMessage;
    boolean usable = value != null && error.isBlank();
    imageView.setImage(usable ? value : null);
    imageView.setVisible(usable);
    imageView.setManaged(usable);
    imageNotice.setText(usable ? "" : error);
    imageNotice.setVisible(!usable);
    imageNotice.setManaged(!usable);
    updateImageLayout();
  }

  /**
   * 刷新已打开文件的预览：内容或语言变化时才重建代码行，避免每轮扫描都重置滚动位置。
   *
   * @param value 最新预览
   * @return true 表示正文发生了变化
   */
  public boolean updateFile(FilePreview value) {
    if (value == null) {
      return false;
    }
    // 用户改过的页签不被磁盘扫描结果覆盖；保存后 markSaved 更新基线再继续同步。
    if (code.isDirty()) {
      return false;
    }
    if (imageMode) {
      setImageMode(false);
      applyImage(null, "");
    }
    FilePreview previous = preview;
    preview = value;
    boolean changed = previous == null
        || !java.util.Objects.equals(previous.language(), value.language())
        || !java.util.Objects.equals(previous.content(), value.content());
    if (changed) {
      code.setContent(value.content());
    }
    return changed;
  }

  /**
   * 设置正文选区的键位（复制 / 取消）；由应用层把用户改过的 {@code key_set.json} 接进来。
   *
   * @param matcher 键位匹配回调
   */
  public void setKeyMatcher(FTextSelection.KeyMatcher matcher) {
    code.setKeyMatcher(matcher);
  }

  /** 正文选区控制器（回归用）。 */
  FTextSelection textSelection() {
    return code.textSelection();
  }

  /** 已渲染的代码行数（回归用）：只统计视口附近的行，不是文件总行数。 */
  int renderedLineCount() {
    return code.renderedLineCount();
  }

  /** 第一个已渲染行的行号（回归用）。 */
  int firstRenderedLine() {
    return code.firstRenderedLine();
  }

  /** 最后一个已渲染行的行号（回归用）。 */
  int lastRenderedLine() {
    return code.lastRenderedLine();
  }

  /** 文件总行数（回归用）。 */
  int totalLineCount() {
    return code.totalLineCount();
  }

  /** 代码行容器（编辑回归用）。 */
  CodeLinesView codeView() {
    return code;
  }

  /** 代码滚动容器（回归用）。 */
  FScrollPane codeScroll() {
    return codeScroll;
  }

  /** 图片滚动容器（回归用）。 */
  FScrollPane imageScroll() {
    return imageScroll;
  }

  /** 图片当前实际显示比例（回归断言缩放用）。 */
  double imageZoom() {
    return displayedScale;
  }

  /** 是否处于适应窗口模式（回归用）。 */
  boolean isFitZoom() {
    return fitZoom;
  }

  /** 缩放百分比按钮文案（回归用）。 */
  String zoomLabelText() {
    return zoomLabelButton.getText();
  }

  /**
   * 当前路径。
   *
   * @return 路径
   */
  public String path() {
    return preview == null ? "" : preview.path();
  }

  /** 当前是否处于图片预览模式（回归用）。 */
  boolean isImageMode() {
    return imageMode;
  }

  /** 当前图片（回归用）；文本模式或加载失败时为 null。 */
  Image currentImage() {
    return image;
  }

  /** 图片预览的提示文案（回归用）；正常显示图片时为空串。 */
  String imageNoticeText() {
    return imageNotice.getText();
  }

  /** 图片节点（回归断言显示尺寸用）。 */
  ImageView imageView() {
    return imageView;
  }

  /**
   * 当前预览。
   *
   * @return 预览
   */
  public FilePreview preview() {
    return preview;
  }
}