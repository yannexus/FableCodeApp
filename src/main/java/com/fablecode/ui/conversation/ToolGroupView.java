package com.fablecode.ui.conversation;

import com.fablecode.ui.components.FButton;
import com.fablecode.ui.components.FStatusRow;
import com.fablecode.ui.icon.LucideIcon;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javafx.animation.Interpolator;
import javafx.animation.RotateTransition;
import javafx.util.Duration;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;

/** 默认收起的连续工具组：汇总计数实时更新，总组和子行的展开状态各自保留。 */
public final class ToolGroupView extends VBox {
  /** 可键盘操作的汇总按钮。 */
  private final FButton summary = FButton.of("", FButton.Variant.BARE);

  /** 子工具列表，收起时不参与布局。 */
  private final VBox rows = new VBox();

  /** 展开箭头，不使用文本字符模拟图标。 */
  private final javafx.scene.shape.SVGPath chevron = new javafx.scene.shape.SVGPath();

  /** 当前组内子项展开状态按首次出现的序号保存，目标/标题变化不重置。 */
  private final Map<Integer, Boolean> expandedRows = new LinkedHashMap<>();

  /** 总组是否展开，增量更新不修改它。 */
  private boolean expanded;

  /** 新建默认收起的工具组。 */
  public ToolGroupView() {
    getStyleClass().add("fx-tool-group");
    summary.getStyleClass().addAll("fx-tool-summary", "f-tool-summary");
    // 总行使用原分项的 4×8 实际路径；分项改用较小的 13px Lucide chevron。
    chevron.setContent("M0 0 L4 4 L0 8");
    chevron.setFill(javafx.scene.paint.Color.TRANSPARENT);
    chevron.setStrokeWidth(1.2);
    chevron.getStyleClass().add("fx-tool-summary-icon");
    javafx.scene.layout.StackPane arrowSlot = new javafx.scene.layout.StackPane(chevron);
    arrowSlot.setMinSize(14, 14);
    arrowSlot.setPrefSize(14, 14);
    arrowSlot.setMaxSize(14, 14);
    summary.setGraphic(arrowSlot);
    summary.setWrapText(false);
    summary.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
    summary.setAlignment(Pos.CENTER_LEFT);
    summary.setMaxWidth(Double.MAX_VALUE);
    summary.setOnAction(event -> setExpanded(!expanded));
    rows.getStyleClass().add("fx-tool-rows");
    getChildren().addAll(summary, rows);
    setExpanded(false);
  }

  /**
   * 更新快照：保留总组展开状态，子行按调用次序保留。
   *
   * @param tools 当前组工具（顺序稳定）
   */
  public void update(List<ToolActivity> tools) {
    String text = ToolSummary.text(tools);
    summary.setText(text);
    summary.setAccessibleText(text);
    summary.setTooltip(new Tooltip(text));
    rows.getChildren().clear();
    for (int index = 0; index < tools.size(); index++) {
      ToolActivity tool = tools.get(index);
      int rowIndex = index;
      FStatusRow row = FStatusRow.of(tool.displayName()).argument(tool.target()).compact();
      row.getStyleClass().add("fx-tool-row");
      if (tool.kind() == ToolKind.SUBAGENT && tool.state() == ToolState.RUNNING) {
        row.trailing(subagentLoader());
      }
      if (!tool.detailLines().isEmpty()) {
        row.detail(String.join("\n", tool.detailLines()));
        // detail 自身边框与上方工具行之间必须有真实外间距。
        VBox.setMargin(row.detailContainer(), new Insets(8, 0, 10, 0));
        row.setExpanded(expandedRows.getOrDefault(index, false));
      }
      row.onExpanded(value -> expandedRows.put(rowIndex, value));
      rows.getChildren().add(row);
    }
  }

  /** 子代理加载动效仅在总组展开且节点挂载时运行；移除子行时自动停表。 */
  private Node subagentLoader() {
    Node icon = LucideIcon.create(LucideIcon.Glyph.LOADER, 12, "fx-tool-loader");
    RotateTransition spin = new RotateTransition(Duration.millis(900), icon);
    spin.setByAngle(360);
    spin.setCycleCount(RotateTransition.INDEFINITE);
    spin.setInterpolator(Interpolator.LINEAR);
    Runnable update = () -> {
      if (rows.isVisible() && icon.getScene() != null) {
        spin.play();
      } else {
        spin.stop();
      }
    };
    javafx.beans.value.ChangeListener<Boolean> listener = (obs, oldValue, newValue) -> update.run();
    rows.visibleProperty().addListener(listener);
    icon.sceneProperty().addListener((obs, oldScene, newScene) -> {
      if (newScene == null) {
        rows.visibleProperty().removeListener(listener);
      }
      update.run();
    });
    return icon;
  }

  /** 设置总组展开状态；不会重置组内详情。 */
  public void setExpanded(boolean value) {
    expanded = value;
    rows.setVisible(value);
    rows.setManaged(value);
    chevron.setRotate(value ? 90 : 0);
    summary.setAccessibleHelp(com.fablecode.i18n.I18n.get(value
        ? com.fablecode.i18n.I18nKeys.UI_TOOLS_COLLAPSE : com.fablecode.i18n.I18nKeys.UI_TOOLS_EXPAND));
  }

  /** 是否展开（用于验收及调用方恢复状态）。 */
  public boolean isExpanded() {
    return expanded;
  }
}
