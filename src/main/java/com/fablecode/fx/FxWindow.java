package com.fablecode.fx;

import com.fablecode.fx.theme.FxTheme;
import com.fablecode.fx.titlebar.FTitleBar;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;

/**
 * 一个已经装好自绘标题栏的窗口句柄。
 *
 * <p>
 * 只做三件事：换主题、换内容、改标题。窗口行为（拖动 / 缩放 / 最大化 / Snap）全在
 * {@code HeaderBar} 与 {@code StageStyle.EXTENDED} 里，这里不碰。
 * </p>
 */
public final class FxWindow {

  /** 宿主窗口。 */
  private final Stage stage;

  /** 自绘标题栏。 */
  private final FTitleBar titleBar;

  /** 场景根（标题栏在上，内容在中间）。 */
  private final BorderPane root;

  /**
   * 构造窗口句柄。
   *
   * @param stage    宿主窗口
   * @param titleBar 标题栏
   * @param root     场景根
   */
  FxWindow(Stage stage, FTitleBar titleBar, BorderPane root) {
    this.stage = stage;
    this.titleBar = titleBar;
    this.root = root;
    this.titleBar.bindStageState();
  }

  /**
   * 宿主窗口。
   *
   * @return Stage
   */
  public Stage stage() {
    return stage;
  }

  /**
   * 标题栏。
   *
   * @return 标题栏
   */
  public FTitleBar titleBar() {
    return titleBar;
  }

  /**
   * 场景。
   *
   * @return 场景
   */
  public Scene scene() {
    return stage.getScene();
  }

  /**
   * 设置内容区。
   *
   * @param content 内容节点
   */
  public void content(Node content) {
    root.setCenter(content);
  }

  /**
   * 取内容区。
   *
   * @return 当前内容节点；没有返回 {@code null}
   */
  public Node content() {
    return root.getCenter();
  }

  /**
   * 设置标题（同时改 Stage 标题，任务栏与迷你预览会用到）。
   *
   * @param text 标题
   */
  public void title(String text) {
    stage.setTitle(text);
    titleBar.setTitleText(text);
  }

  /**
   * 原地替换主题样式表。
   *
   * <p>
   * 用 {@code setAll} 而不是「先 clear 再 add」：后者会让应用自己挂的样式表被挤到框架之前，
   * 覆盖关系静默失效（FableUI 的 B 记录里踩过）。
   * </p>
   *
   * @param theme 主题
   */
  void applyTheme(FxTheme theme) {
    Scene scene = stage.getScene();
    if (scene == null) {
      return;
    }
    scene.getStylesheets().setAll(FxShell.stylesheetsOf(theme));
  }
}
