package com.fablecode.ui.shell;

import com.fablecode.git.DiffText;
import com.fablecode.git.GitBranchCompare;
import com.fablecode.git.GitHistory;
import com.fablecode.git.GitService;
import com.fablecode.git.SideBySideDiff;
import com.fablecode.i18n.I18n;
import com.fablecode.i18n.I18nKeys;
import com.fablecode.ui.components.FIcon;
import com.fablecode.ui.components.FileActions;
import com.fablecode.ui.icon.LucideIcon;
import com.fableui.ui.components.FButton;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FTextSelection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.event.Event;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;

/**
 * 分支比较页签：顶部摘要与工具条 + 左侧提交 / 变更文件列表 + 右侧并排 diff。
 */
final class BranchComparePane extends VBox {

    /** 比较结果读取器：刷新与交换分支时重新读取两侧提交与差异文件。 */
    @FunctionalInterface
    interface CompareLoader {
        GitBranchCompare load(String base, String target);
    }

    /** 单个变更文件的 diff 读取器。 */
    @FunctionalInterface
    interface DiffLoader {
        GitService.DiffResult load(String base, String target, String path);
    }

    private String base;
    private String target;
    private GitBranchCompare data;
    private final CompareLoader compareLoader;
    private final DiffLoader diffLoader;
    private final ExecutorService executor;
    private final Consumer<GitHistory.Commit> onOpenCommit;
    private BiConsumer<String, String> onRefsChanged = (from, to) -> { };

    private final Label fromLabel = new Label();
    private final Label toLabel = new Label();
    private final Label summaryLabel = new Label();
    private final FButton swapButton;
    private final FButton refreshButton;

    private final VBox side = new VBox(10);
    private final FScrollPane sideScroll;
    private final VBox fileBox = new VBox(2);
    private final Map<String, GitBranchCompare.ChangedFile> files = new LinkedHashMap<>();
    private final Map<String, HBox> fileRows = new LinkedHashMap<>();

    private final HBox diffHeader = new HBox(6);
    private final Label pathLabel = new Label();
    private final Label fileStatus = new Label();
    private final Label fileAdded = new Label();
    private final Label fileRemoved = new Label();
    private final HBox navBox = new HBox(4);
    private final FButton prevChangeButton;
    private final FButton nextChangeButton;
    private final Label changePosition = new Label();

    private final FScrollPane diffScroll;
    private final SideBySideDiffView diffView;
    private final StackPane contentBox = new StackPane();
    private final VBox stateBox = new VBox();
    private final Label stateLabel = new Label();

    private String selectedFile = "";
    private int diffRequest;
    private int compareRequest;

    BranchComparePane(String base, String target, GitBranchCompare data,
                      CompareLoader compareLoader, DiffLoader diffLoader,
                      ExecutorService executor, FTextSelection.KeyMatcher keyMatcher,
                      Consumer<GitHistory.Commit> onOpenCommit) {
        this.base = base == null ? "" : base;
        this.target = target == null ? "" : target;
        this.data = data == null ? GitBranchCompare.failed("") : data;
        this.compareLoader = compareLoader;
        this.diffLoader = diffLoader;
        this.executor = executor;
        this.onOpenCommit = onOpenCommit == null ? commit -> { } : onOpenCommit;
        getStyleClass().add("fx-compare-pane");

        fromLabel.getStyleClass().addAll("fx-compare-branch", "fx-compare-branch-base");
        toLabel.getStyleClass().addAll("fx-compare-branch", "fx-compare-branch-target");
        summaryLabel.getStyleClass().add("fx-compare-summary");
        swapButton = FButton.of("⇄", FButton.Variant.BARE).buttonHeight(24)
            .tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_SWAP));
        swapButton.getStyleClass().add("fx-compare-swap");
        swapButton.setOnAction(event -> swapBranches());
        refreshButton = FButton.iconOnly(
                FIcon.of(LucideIcon.Glyph.REFRESH, "fx-compare-tool-icon"))
            .boxSize(24).tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_REFRESH));
        refreshButton.getStyleClass().add("fx-compare-refresh");
        refreshButton.setOnAction(event -> refresh());
        HBox header = new HBox(8, fromLabel, swapButton, toLabel, summaryLabel,
            spacer(), refreshButton);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("fx-compare-header");

        side.getStyleClass().add("fx-compare-sidebar");
        sideScroll = FScrollPane.of(side);
        sideScroll.fitToWidth(true);
        sideScroll.setPrefWidth(260);
        sideScroll.setMinWidth(200);
        sideScroll.setMaxWidth(340);
        sideScroll.getStyleClass().add("fx-compare-side-scroll");

        diffHeader.setAlignment(Pos.CENTER_LEFT);
        diffHeader.getStyleClass().add("fx-compare-file-header");
        fileStatus.getStyleClass().addAll("fx-compare-file-badge", "fx-compare-status-m");
        fileStatus.setVisible(false);
        fileStatus.setManaged(false);
        pathLabel.getStyleClass().add("fx-compare-path");
        pathLabel.setMinWidth(0);
        pathLabel.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(pathLabel, Priority.ALWAYS);
        fileAdded.getStyleClass().addAll("fx-compare-stat", "fx-compare-added");
        fileRemoved.getStyleClass().addAll("fx-compare-stat", "fx-compare-removed");
        setStat(fileAdded, "");
        setStat(fileRemoved, "");
        prevChangeButton = FButton.iconOnly(
                FIcon.of(LucideIcon.Glyph.CHEVRON_UP, "fx-compare-nav-icon"))
            .boxSize(22).tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_PREV_CHANGE));
        prevChangeButton.getStyleClass().add("fx-compare-nav-button");
        nextChangeButton = FButton.iconOnly(
                FIcon.of(LucideIcon.Glyph.CHEVRON_DOWN, "fx-compare-nav-icon"))
            .boxSize(22).tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_NEXT_CHANGE));
        nextChangeButton.getStyleClass().add("fx-compare-nav-button");
        changePosition.getStyleClass().add("fx-compare-change-position");
        navBox.getChildren().addAll(prevChangeButton, changePosition, nextChangeButton);
        navBox.setAlignment(Pos.CENTER_RIGHT);
        navBox.setVisible(false);
        navBox.setManaged(false);
        diffHeader.getChildren().addAll(fileStatus, pathLabel, fileAdded, fileRemoved, navBox);

        diffScroll = FScrollPane.of(null).bothDirections().fitToWidth(false);
        diffScroll.getStyleClass().add("fx-diff-scroll");
        diffView = new SideBySideDiffView(diffScroll);
        diffView.setKeyMatcher(keyMatcher);
        diffView.setOnNavigationChanged(this::updateNavigation);
        prevChangeButton.setOnAction(event -> diffView.previousChange());
        nextChangeButton.setOnAction(event -> diffView.nextChange());
        diffScroll.setContent(diffView);

        stateLabel.getStyleClass().add("fx-compare-state-text");
        stateLabel.setWrapText(true);
        stateLabel.setMaxWidth(520);
        stateLabel.setAlignment(Pos.CENTER);
        stateLabel.setTextAlignment(TextAlignment.CENTER);
        stateBox.getChildren().add(stateLabel);
        stateBox.setAlignment(Pos.CENTER);
        stateBox.getStyleClass().add("fx-compare-state-box");
        stateBox.setVisible(false);
        stateBox.setManaged(false);
        contentBox.getChildren().addAll(diffScroll, stateBox);
        VBox.setVgrow(contentBox, Priority.ALWAYS);

        VBox right = new VBox(diffHeader, contentBox);
        right.getStyleClass().add("fx-compare-diff");
        HBox.setHgrow(right, Priority.ALWAYS);
        HBox body = new HBox(sideScroll, right);
        VBox.setVgrow(body, Priority.ALWAYS);
        getChildren().addAll(header, body);

        applyHeader();
        populateSidebar();
        if (data.changedFiles().isEmpty()) {
            selectedFile = "";
            updateDiffHeader("");
            showState(I18n.get(I18nKeys.UI_GIT_COMPARE_EMPTY));
        } else {
            selectFile(data.changedFiles().get(0).path());
        }
    }

    /** 设置两侧分支变化（交换）后的页签标题同步回调。 */
    void setOnRefsChanged(BiConsumer<String, String> value) {
        onRefsChanged = value == null ? (from, to) -> { } : value;
    }

    private static Region spacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        spacer.setMinWidth(0);
        return spacer;
    }

    private void applyHeader() {
        fromLabel.setText(base);
        toLabel.setText(target);
        summaryLabel.setText(I18n.get(I18nKeys.UI_GIT_COMPARE_SUMMARY,
            data.ahead(), data.behind()));
    }

    private void populateSidebar() {
        side.getChildren().clear();
        fileRows.clear();
        files.clear();
        List<GitBranchCompare.ChangedFile> changed = data.changedFiles();
        for (GitBranchCompare.ChangedFile file : changed) {
            files.put(file.path(), file);
        }
        side.getChildren().add(commitSection(I18n.get(I18nKeys.UI_GIT_COMPARE_AHEAD, base),
            data.aheadCommits()));
        side.getChildren().add(commitSection(I18n.get(I18nKeys.UI_GIT_COMPARE_BEHIND, target),
            data.behindCommits()));
        side.getChildren().add(fileSection(changed));
    }

    private HBox sectionHead(String title, int count) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("fx-git-group-title");
        Label countLabel = new Label(String.valueOf(count));
        countLabel.getStyleClass().add("fx-git-group-count");
        HBox head = new HBox(6, titleLabel, countLabel, spacer());
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().add("fx-compare-section-head");
        return head;
    }

    private VBox commitSection(String title, List<GitHistory.Commit> commits) {
        VBox box = new VBox(2);
        box.getChildren().add(sectionHead(title, commits.size()));
        if (commits.isEmpty()) {
            Label empty = new Label(I18n.get(I18nKeys.UI_GIT_COMPARE_EMPTY));
            empty.getStyleClass().add("fx-compare-empty");
            box.getChildren().add(empty);
        } else {
            for (GitHistory.Commit commit : commits) {
                box.getChildren().add(commitRow(commit));
            }
        }
        return box;
    }

    private VBox commitRow(GitHistory.Commit commit) {
        Label hash = new Label(commit.shortHash());
        hash.getStyleClass().add("fx-compare-commit-hash");
        Label subject = new Label(commit.subject());
        subject.getStyleClass().add("fx-compare-commit-subject");
        subject.setWrapText(true);
        subject.setMinWidth(0);
        subject.setMaxWidth(Double.MAX_VALUE);
        FButton copy = FButton.iconOnly(
                FIcon.of(LucideIcon.Glyph.COPY, "fx-compare-copy-icon"))
            .boxSize(20).tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_COPY_HASH));
        copy.getStyleClass().add("fx-compare-commit-copy");
        copy.setOnAction(event -> FileActions.copy(commit.shortHash()));
        copy.addEventFilter(MouseEvent.MOUSE_CLICKED, Event::consume);
        HBox top = new HBox(6, hash, spacer(), copy);
        top.setAlignment(Pos.CENTER_LEFT);
        VBox row = new VBox(1, top, subject);
        row.getStyleClass().add("fx-compare-commit-row");
        row.setCursor(Cursor.HAND);
        Tooltip.install(row, new Tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_OPEN_COMMIT)));
        row.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                onOpenCommit.accept(commit);
            }
        });
        return row;
    }

    private VBox fileSection(List<GitBranchCompare.ChangedFile> changed) {
        VBox box = new VBox(2);
        box.getChildren().add(sectionHead(I18n.get(I18nKeys.UI_GIT_COMPARE_FILES), changed.size()));
        if (changed.isEmpty()) {
            Label empty = new Label(I18n.get(I18nKeys.UI_GIT_COMPARE_EMPTY));
            empty.getStyleClass().add("fx-compare-empty");
            box.getChildren().add(empty);
            return box;
        }
        fileBox.getChildren().clear();
        for (GitBranchCompare.ChangedFile file : changed) {
            fileBox.getChildren().add(fileRow(file));
        }
        box.getChildren().add(fileBox);
        return box;
    }

    private HBox fileRow(GitBranchCompare.ChangedFile file) {
        Label badge = new Label(file.status());
        badge.getStyleClass().addAll("fx-compare-file-badge",
            "fx-compare-status-" + file.status().toLowerCase(Locale.ROOT));
        badge.setMinWidth(14);
        badge.setAlignment(Pos.CENTER);
        Label path = new Label(file.path());
        path.getStyleClass().add("fx-compare-file-path");
        path.setWrapText(true);
        path.setMinWidth(0);
        path.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(path, Priority.ALWAYS);

        HBox stats = new HBox(4);
        stats.getStyleClass().add("fx-compare-file-stats");
        stats.setAlignment(Pos.CENTER_RIGHT);
        stats.setMinWidth(Region.USE_PREF_SIZE);
        if (!file.binary()) {
            if (file.additions() > 0) {
                stats.getChildren().add(stat("+" + file.additions(), "fx-compare-added"));
            }
            if (file.deletions() > 0) {
                stats.getChildren().add(stat("-" + file.deletions(), "fx-compare-removed"));
            }
        }

        HBox row = new HBox(6, badge, path, stats);
        row.getStyleClass().add("fx-compare-file-row");
        row.setAlignment(Pos.CENTER_LEFT);
        row.setCursor(Cursor.HAND);
        row.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                selectFile(file.path());
            }
        });
        fileRows.put(file.path(), row);
        return row;
    }

    private static Label stat(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().addAll("fx-compare-stat", styleClass);
        return label;
    }

    private void selectFile(String path) {
        String value = path == null ? "" : path;
        selectedFile = value;
        for (Map.Entry<String, HBox> entry : fileRows.entrySet()) {
            entry.getValue().getStyleClass().remove("fx-compare-file-row-selected");
            if (entry.getKey().equals(value)) {
                entry.getValue().getStyleClass().add("fx-compare-file-row-selected");
            }
        }
        updateDiffHeader(value);
        diffScroll.setVvalue(0);
        diffScroll.setHvalue(0);
        int request = ++diffRequest;
        showState(I18n.get(I18nKeys.UI_GIT_COMPARE_LOADING));
        diffView.setRows(List.of());
        Platform.runLater(() -> revealFile(value));
        String requestedBase = base;
        String requestedTarget = target;
        executor.execute(() -> {
            GitService.DiffResult result;
            try {
                result = diffLoader.load(requestedBase, requestedTarget, value);
            } catch (RuntimeException failure) {
                result = new GitService.DiffResult("", false, false,
                    failure.getMessage() == null ? failure.getClass().getSimpleName()
                        : failure.getMessage());
            }
            GitService.DiffResult loaded = result == null
                ? new GitService.DiffResult("", false, false, "") : result;
            Platform.runLater(() -> {
                if (request != diffRequest || !value.equals(selectedFile)) {
                    return;
                }
                applyResult(loaded);
            });
        });
    }

    private void updateDiffHeader(String path) {
        pathLabel.setText(path == null ? "" : path);
        GitBranchCompare.ChangedFile file = files.get(path);
        if (file == null) {
            fileStatus.setVisible(false);
            fileStatus.setManaged(false);
            setStat(fileAdded, "");
            setStat(fileRemoved, "");
            return;
        }
        fileStatus.setText(file.status());
        fileStatus.getStyleClass().removeIf(style -> style.startsWith("fx-compare-status-"));
        fileStatus.getStyleClass().add("fx-compare-status-"
            + file.status().toLowerCase(Locale.ROOT));
        fileStatus.setVisible(true);
        fileStatus.setManaged(true);
        if (file.binary()) {
            setStat(fileAdded, "");
            setStat(fileRemoved, "");
        } else {
            setStat(fileAdded, file.additions() > 0 ? "+" + file.additions() : "");
            setStat(fileRemoved, file.deletions() > 0 ? "-" + file.deletions() : "");
        }
    }

    private static void setStat(Label label, String text) {
        label.setText(text);
        boolean visible = !text.isEmpty();
        label.setVisible(visible);
        label.setManaged(visible);
    }

    private void applyResult(GitService.DiffResult result) {
        String message = diffMessage(result);
        List<SideBySideDiff.Row> rows = result.error() == null || result.error().isEmpty()
            ? SideBySideDiff.align(DiffText.parse(result.text())) : List.of();
        if (!message.isEmpty()) {
            diffView.setRows(List.of());
            showState(message);
            return;
        }
        diffView.setRows(rows);
        if (rows.isEmpty()) {
            showState(I18n.get(I18nKeys.UI_GIT_DIFF_EMPTY));
        } else {
            showState("");
        }
    }

    private void showState(String message) {
        boolean hasMessage = message != null && !message.isEmpty();
        if (hasMessage) {
            stateLabel.setText(message);
        }
        stateBox.setVisible(hasMessage);
        stateBox.setManaged(hasMessage);
        diffScroll.setVisible(!hasMessage);
        diffScroll.setManaged(!hasMessage);
        updateNavigation();
    }

    private void updateNavigation() {
        int count = diffView.changeCount();
        boolean visible = !stateBox.isVisible() && count > 0;
        navBox.setVisible(visible);
        navBox.setManaged(visible);
        if (!visible) {
            return;
        }
        int cursor = diffView.changeCursor();
        prevChangeButton.setDisable(cursor <= 0);
        nextChangeButton.setDisable(cursor >= count - 1);
        changePosition.setText(cursor < 0
            ? I18n.get(I18nKeys.UI_GIT_COMPARE_CHANGE_COUNT, count)
            : I18n.get(I18nKeys.UI_GIT_COMPARE_CHANGE_POSITION, cursor + 1, count));
    }

    private void reload(String newBase, String newTarget, String preferFile) {
        int request = ++compareRequest;
        diffRequest++;
        showState(I18n.get(I18nKeys.UI_GIT_COMPARE_LOADING));
        diffView.setRows(List.of());
        executor.execute(() -> {
            GitBranchCompare result;
            try {
                result = compareLoader.load(newBase, newTarget);
            } catch (RuntimeException failure) {
                result = GitBranchCompare.failed(failure.getMessage() == null
                    ? failure.getClass().getSimpleName() : failure.getMessage());
            }
            GitBranchCompare loaded = result == null ? GitBranchCompare.failed("") : result;
            Platform.runLater(() -> {
                if (request != compareRequest) {
                    return;
                }
                if (!loaded.ok()) {
                    showState(I18n.get(I18nKeys.UI_GIT_COMPARE_FAILED, loaded.error()));
                    return;
                }
                boolean refsChanged = !base.equals(newBase) || !target.equals(newTarget);
                base = newBase;
                target = newTarget;
                data = loaded;
                applyHeader();
                if (refsChanged) {
                    onRefsChanged.accept(base, target);
                }
                populateSidebar();
                if (loaded.changedFiles().isEmpty()) {
                    selectedFile = "";
                    updateDiffHeader("");
                    diffView.setRows(List.of());
                    showState(I18n.get(I18nKeys.UI_GIT_COMPARE_EMPTY));
                    return;
                }
                String next = files.containsKey(preferFile)
                    ? preferFile : loaded.changedFiles().get(0).path();
                selectFile(next);
            });
        });
    }

    private void refresh() {
        reload(base, target, selectedFile);
    }

    private void swapBranches() {
        reload(target, base, selectedFile);
    }

    private void revealFile(String path) {
        HBox row = fileRows.get(path);
        if (row == null) {
            return;
        }
        double viewportHeight = sideScroll.getViewportBounds().getHeight();
        double max = side.getHeight() - viewportHeight;
        if (max <= 0) {
            return;
        }
        Bounds bounds = row.getBoundsInParent();
        double offset = sideScroll.getVvalue() * max;
        double target = offset;
        if (bounds.getMinY() < offset) {
            target = bounds.getMinY();
        } else if (bounds.getMaxY() > offset + viewportHeight) {
            target = bounds.getMaxY() - viewportHeight;
        }
        if (Math.abs(target - offset) > 0.5) {
            sideScroll.setVvalue(Math.max(0, Math.min(1, target / max)));
        }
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

    /** 当前基准分支（回归用）。 */
    String baseForTest() {
        return base;
    }

    /** 当前目标分支（回归用）。 */
    String targetForTest() {
        return target;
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
        return stateBox.isVisible() ? stateLabel.getText() : "";
    }

    /** 选择文件（回归用）。 */
    void selectFileForTest(String path) {
        selectFile(path);
    }

    /** 刷新比较结果（回归用）。 */
    void refreshForTest() {
        refresh();
    }

    /** 交换两侧分支（回归用）。 */
    void swapForTest() {
        swapBranches();
    }

    /** 文件行数（回归用）。 */
    int fileRowCount() {
        return fileRows.size();
    }

    /** 文件行节点（回归用）。 */
    HBox fileRowForTest(String path) {
        return fileRows.get(path);
    }

    /** 当前路径头（回归用）。 */
    String pathHeaderText() {
        return pathLabel.getText();
    }

    /** 当前差异导航位置文案（回归用）。 */
    String changePositionText() {
        return navBox.isVisible() ? changePosition.getText() : "";
    }

    /** 当前导航按钮是否禁用：返回 {上一处, 下一处}（回归用）。 */
    boolean[] navDisabledForTest() {
        return new boolean[] {prevChangeButton.isDisabled(), nextChangeButton.isDisabled()};
    }

    /** 并排 diff 视图（回归用）。 */
    SideBySideDiffView diffViewForTest() {
        return diffView;
    }

    /** 并排 diff 滚动条纵向位置（回归用）。 */
    double diffScrollVvalue() {
        return diffScroll.getVvalue();
    }
}
