package com.fablecode.ui.shell;

import com.fablecode.git.CommitDetail;
import com.fablecode.git.GitHistory;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.components.FileActions;
import com.fablecode.ui.icon.LucideIcon;
import com.fableui.ui.components.FButton;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * 提交详情页签：顶部短 hash 与提交主题，下面复用提交图面板的 {@link CommitDetailView}。
 *
 * <p>分支比较侧栏点击一条独有提交时打开本页签；详情里双击变更文件继续复用现有的提交内
 * diff 页签。</p>
 */
final class CommitDetailPane extends VBox {

    private final Label hashLabel = new Label();
    private final Label subjectLabel = new Label();
    private final FButton copyButton;
    private final CommitDetailView detail = new CommitDetailView();
    private GitHistory.Commit commit;

    CommitDetailPane() {
        getStyleClass().add("fx-commit-detail-pane");

        hashLabel.getStyleClass().add("fx-commit-detail-hash");
        subjectLabel.getStyleClass().add("fx-commit-detail-subject");
        subjectLabel.setWrapText(true);
        subjectLabel.setMinWidth(0);
        subjectLabel.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(subjectLabel, Priority.ALWAYS);

        copyButton = FButton.iconOnly(FIcon.of(LucideIcon.Glyph.COPY, "fx-graph-detail-icon"))
                .boxSize(22).tooltip(I18n.get(I18nKeys.UI_GIT_GRAPH_COPY_HASH));
        copyButton.setOnAction(event -> copyHash());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(8, hashLabel, subjectLabel, spacer, copyButton);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("fx-commit-detail-header");

        VBox.setVgrow(detail, Priority.ALWAYS);
        getChildren().addAll(header, detail);
    }

    /** 切到一条提交并进入加载态。 */
    void setCommit(GitHistory.Commit value) {
        commit = value;
        hashLabel.setText(value == null ? "" : value.shortHash());
        subjectLabel.setText(value == null ? "" : value.subject());
        detail.setLoading(value);
    }

    /** 填入一次提交详情读取结果。 */
    void setDetail(CommitDetail value) {
        detail.setDetail(value);
    }

    /** 双击详情里的变更文件时回调（参数是仓库内相对路径）。 */
    void setOnOpenFile(Consumer<String> value) {
        detail.setOnOpenFile(value);
    }

    /** 当前提交 hash；尚未装载时为空串。 */
    String hashValue() {
        return commit == null ? "" : commit.hash();
    }

    /** 详情正文视图（回归用）。 */
    CommitDetailView detailView() {
        return detail;
    }

    private void copyHash() {
        if (commit != null && !commit.hash().isBlank()) {
            FileActions.copy(commit.hash());
        }
    }
}
