package com.fablecode.ui.shell;

import com.fablecode.git.DiffText;
import com.fablecode.git.GitBranchCompare;
import com.fablecode.git.GitHistory;
import com.fablecode.git.GitService;
import com.fablecode.git.SideBySideDiff;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * 分支比较页签：顶部摘要 + 左侧提交 / 变更文件列表 + 右侧并排 diff。
 */
final class BranchComparePane extends VBox {

    /** 单个变更文件的 diff 读取器（生产走 Git，预览走 fixture）。 */
    @FunctionalInterface
    interface DiffLoader {
        GitService.DiffResult load(String path);
    }

    private final String base;
    private final String target;
    private final DiffLoader diffLoader;
    private final ExecutorService executor;
    private final SideBySideDiffView diffView;
    private final FScrollPane diffScroll;
    private final Label pathHeader = new Label();
    private final Label notice = new Label();
    private final Map<String, Label> fileRows = new LinkedHashMap<>();
    private String selectedFile = "";

    BranchComparePane(String base, String target, GitBranchCompare data,
                      DiffLoader diffLoader, ExecutorService executor,
                      FTextSelection.KeyMatcher keyMatcher) {
        this.base = base;
        this.target = target;
        this.diffLoader = diffLoader;
        this.executor = executor;
        getStyleClass().add("fx-compare-pane");

        Label from = new Label(base);
        from.getStyleClass().add("fx-branch-compare-from");
        Label arrow = new Label("↔");
        arrow.getStyleClass().add("fx-compare-arrow");
        Label to = new Label(target);
        to.getStyleClass().add("fx-branch-compare-to");
        Label summary = new Label(I18n.get(I18nKeys.UI_GIT_COMPARE_SUMMARY,
                data.ahead(), data.behind()));
        summary.getStyleClass().add("fx-branch-note");
        HBox header = new HBox(8, from, arrow, to, summary);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("fx-compare-header");

        VBox side = new VBox(10);
        side.getStyleClass().add("fx-compare-sidebar");
        side.getChildren().add(section(I18n.get(I18nKeys.UI_GIT_COMPARE_AHEAD, base),
                data.aheadCommits(), true));
        side.getChildren().add(section(I18n.get(I18nKeys.UI_GIT_COMPARE_BEHIND, target),
                data.behindCommits(), false));
        side.getChildren().add(fileSection(data.changedFiles()));

        FScrollPane sideScroll = FScrollPane.of(side);
        sideScroll.fitToWidth(true);
        sideScroll.setPrefWidth(260);
        sideScroll.setMinWidth(200);
        sideScroll.setMaxWidth(340);
        sideScroll.getStyleClass().add("fx-compare-side-scroll");

        pathHeader.getStyleClass().add("fx-compare-file-header");
        pathHeader.setMaxWidth(Double.MAX_VALUE);
        notice.getStyleClass().add("fx-diff-notice");
        notice.getStyleClass().add(FTextSelection.IGNORE_CLASS);
        notice.setWrapText(true);
        notice.setVisible(false);
        notice.setManaged(false);
        diffScroll = FScrollPane.of(null).bothDirections().fitToWidth(false);
        diffScroll.getStyleClass().add("fx-diff-scroll");
        VBox.setVgrow(diffScroll, Priority.ALWAYS);
        diffView = new SideBySideDiffView(diffScroll);
        diffView.setKeyMatcher(keyMatcher);
        diffScroll.setContent(diffView);

        VBox right = new VBox(pathHeader, notice, diffScroll);
        right.getStyleClass().add("fx-compare-diff");
        HBox.setHgrow(right, Priority.ALWAYS);

        HBox body = new HBox(sideScroll, right);
        VBox.setVgrow(body, Priority.ALWAYS);
        getChildren().addAll(header, body);

        if (data.changedFiles().isEmpty()) {
            showMessage(I18n.get(I18nKeys.UI_GIT_COMPARE_EMPTY));
        } else {
            selectFile(data.changedFiles().get(0));
        }
    }

    private VBox section(String title, List<GitHistory.Commit> commits, boolean leftSide) {
        VBox box = new VBox(3);
        Label head = new Label(title);
        head.getStyleClass().add("fx-git-group-title");
        box.getChildren().add(head);
        if (commits.isEmpty()) {
            Label empty = new Label(I18n.get(I18nKeys.UI_GIT_COMPARE_EMPTY));
            empty.getStyleClass().add("fx-branch-note");
            box.getChildren().add(empty);
        } else {
            for (GitHistory.Commit commit : commits) {
                Label row = new Label(commit.shortHash() + "  " + commit.subject());
                row.getStyleClass().add(leftSide ? "fx-branch-compare-from" : "fx-branch-compare-to");
                row.setWrapText(true);
                box.getChildren().add(row);
            }
        }
        return box;
    }

    private VBox fileSection(List<String> files) {
        VBox box = new VBox(2);
        Label head = new Label(I18n.get(I18nKeys.UI_GIT_COMPARE_FILES));
        head.getStyleClass().add("fx-git-group-title");
        box.getChildren().add(head);
        if (files.isEmpty()) {
            Label empty = new Label(I18n.get(I18nKeys.UI_GIT_COMPARE_EMPTY));
            empty.getStyleClass().add("fx-branch-note");
            box.getChildren().add(empty);
            return box;
        }
        for (String file : files) {
            Label row = new Label(file);
            row.getStyleClass().add("fx-compare-file-row");
            row.setWrapText(true);
            row.setCursor(Cursor.HAND);
            row.setOnMouseClicked(event -> selectFile(file));
            fileRows.put(file, row);
            box.getChildren().add(row);
        }
        return box;
    }

    private void selectFile(String path) {
        selectedFile = path;
        for (Map.Entry<String, Label> entry : fileRows.entrySet()) {
            entry.getValue().getStyleClass().remove("fx-compare-file-row-selected");
            if (entry.getKey().equals(path)) {
                entry.getValue().getStyleClass().add("fx-compare-file-row-selected");
            }
        }
        pathHeader.setText(path);
        showMessage(I18n.get(I18nKeys.UI_GIT_COMPARE_LOADING));
        diffView.setRows(List.of());
        executor.execute(() -> {
            GitService.DiffResult result = diffLoader.load(path);
            Platform.runLater(() -> {
                if (!path.equals(selectedFile)) {
                    return;
                }
                applyResult(result);
            });
        });
    }

    private void applyResult(GitService.DiffResult result) {
        String message = diffMessage(result);
        List<SideBySideDiff.Row> rows = result.error() == null || result.error().isEmpty()
                ? SideBySideDiff.align(DiffText.parse(result.text())) : List.of();
        diffView.setRows(rows);
        if (message.isEmpty() && rows.isEmpty()) {
            message = I18n.get(I18nKeys.UI_GIT_DIFF_EMPTY);
        }
        boolean hasMessage = !message.isEmpty();
        notice.setText(message);
        notice.setVisible(hasMessage);
        notice.setManaged(hasMessage);
        diffScroll.setVisible(!hasMessage);
        diffScroll.setManaged(!hasMessage);
    }

    private void showMessage(String message) {
        notice.setText(message);
        notice.setVisible(!message.isEmpty());
        notice.setManaged(!message.isEmpty());
        diffScroll.setVisible(false);
        diffScroll.setManaged(false);
    }

    private static String diffMessage(GitService.DiffResult result) {
        if (result.error() != null && !result.error().isEmpty()) {
            return I18n.get(I18nKeys.UI_GIT_DIFF_FAILED, result.error());
        }
        if (result.binary()) {
            return I18n.get(I18nKeys.UI_GIT_DIFF_BINARY);
        }
        if (result.truncated()) {
            return I18n.get(I18nKeys.UI_GIT_DIFF_TRUNCATED);
        }
        return "";
    }

    /** 当前选中文件（回归用）。 */
    String selectedFile() {
        return selectedFile;
    }

    /** 并排 diff 行数（回归用）。 */
    int totalRowCount() {
        return diffView.totalRowCount();
    }

    /** 当前提示文案（回归用）。 */
    String noticeText() {
        return notice.isVisible() ? notice.getText() : "";
    }

    /** 选择文件（回归用）。 */
    void selectFileForTest(String path) {
        selectFile(path);
    }
}