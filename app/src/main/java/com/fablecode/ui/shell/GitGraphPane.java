package com.fablecode.ui.shell;

import com.fablecode.git.CommitGraph;
import com.fablecode.git.GitHistory;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FScrollPane;
import java.util.List;
import javafx.scene.control.Label;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * 提交图面板（P1）：泳道图 + 提交列表，挂在右侧活动栏的独立面板里。
 *
 * <p>本类只管把 {@link GitHistory.Snapshot} 翻译成界面状态（加载 / 空仓库 / 非仓库 / 失败 /
 * 正常），读盘由 {@code Workbench} 在后台线程完成。面板头部（状态文案与刷新按钮）由
 * {@code FSidePanel} 承载：{@link #summary()} 交给头部左侧，刷新按钮由调用方加进工具组。</p>
 *
 * <p>P1 不做提交详情与 diff：点行只选中高亮。</p>
 */
public final class GitGraphPane extends VBox {

  /** 头部状态：提交数 / 加载中。 */
  private final Label summary = new Label();

  /** 空 / 加载 / 非仓库 / 失败提示。 */
  private final Label notice = new Label();

  /** 提交列表滚动容器。 */
  private final FScrollPane scroll;

  /** 列表本体。 */
  private final GraphLinesView lines;

  /** 构造。 */
  public GitGraphPane() {
    getStyleClass().add("fx-graph-pane");

    summary.getStyleClass().add("fx-graph-status");
    summary.setMinWidth(0);
    summary.setMaxWidth(Double.MAX_VALUE);

    notice.getStyleClass().add("fx-graph-notice");
    notice.setWrapText(true);
    notice.setVisible(false);
    notice.setManaged(false);

    scroll = FScrollPane.of(null);
    scroll.getStyleClass().add("fx-graph-scroll");
    VBox.setVgrow(scroll, Priority.ALWAYS);
    lines = new GraphLinesView(scroll);
    scroll.setContent(lines);

    getChildren().addAll(notice, scroll);
  }

  /**
   * 头部左侧的状态节点（由 {@code Workbench} 提升到右栏 head）。
   *
   * @return 状态标签
   */
  public Label summary() {
    return summary;
  }

  /** 进入加载态：保留列表内容，只在顶部提示，避免每次刷新都闪一下空态。 */
  public void setLoading() {
    summary.setText(I18n.get(I18nKeys.UI_GIT_GRAPH_LOADING));
  }

  /**
   * 装载一次历史结果。
   *
   * @param snapshot 快照；{@code null} 按空仓库处理
   */
  public void setHistory(GitHistory.Snapshot snapshot) {
    GitHistory.Snapshot value = snapshot == null ? GitHistory.Snapshot.empty() : snapshot;
    if (value.state() == GitHistory.State.NO_REPO) {
      showNotice(I18n.get(I18nKeys.UI_GIT_GRAPH_NO_REPO), "", false);
      return;
    }
    if (value.state() == GitHistory.State.ERROR) {
      // 刷新失败时保留上一份图，只在顶部说明读到的是旧数据；首次就失败才收起列表。
      showNotice(I18n.get(I18nKeys.UI_GIT_GRAPH_FAILED, value.error()), "",
          lines.totalRowCount() > 0);
      return;
    }
    if (value.commits().isEmpty()) {
      showNotice(I18n.get(I18nKeys.UI_GIT_GRAPH_EMPTY), "", false);
      return;
    }
    hideNotice();
    summary.setText(I18n.get(value.truncated() ? I18nKeys.UI_GIT_GRAPH_COUNT_MORE
        : I18nKeys.UI_GIT_GRAPH_COUNT, value.commits().size()));
    List<CommitGraph.Row> rows = CommitGraph.layout(value.commits());
    lines.setRows(rows);
    // 刷新后 selection 归零：P1 没有详情面板，保留旧行号反而会指到另一条提交上。
    lines.select(rows.isEmpty() ? -1 : 0);
  }

  /**
   * 显示提示。
   *
   * @param text       提示文案
   * @param statusText 头部状态文案；空串表示不写
   * @param keepRows   是否保留已加载的列表（刷新失败时保留旧图）
   */
  private void showNotice(String text, String statusText, boolean keepRows) {
    summary.setText(statusText);
    notice.setText(text);
    notice.setVisible(true);
    notice.setManaged(true);
    if (!keepRows) {
      lines.setRows(List.of());
    }
    scroll.setVisible(keepRows);
    scroll.setManaged(keepRows);
  }

  /** 收起提示、露出列表。 */
  private void hideNotice() {
    notice.setText("");
    notice.setVisible(false);
    notice.setManaged(false);
    scroll.setVisible(true);
    scroll.setManaged(true);
  }

  /** 当前提示文案（回归用）；没有提示时为空串。 */
  String noticeText() {
    return notice.isVisible() ? notice.getText() : "";
  }

  /** 头部状态文案（回归用）。 */
  String statusText() {
    return summary.getText();
  }

  /** 当前提交行数（回归用）。 */
  int rowCount() {
    return lines.totalRowCount();
  }

  /** 已物化的行数（回归用）。 */
  int renderedRowCount() {
    return lines.renderedRowCount();
  }

  /** 选中行（回归用）。 */
  int selectedIndex() {
    return lines.selectedIndex();
  }

  /** 选中一行（回归用）。 */
  void select(int index) {
    lines.select(index);
  }

  /** 列表本体（回归用）。 */
  GraphLinesView lines() {
    return lines;
  }

  /** 滚动容器（回归用）。 */
  FScrollPane graphScroll() {
    return scroll;
  }
}
