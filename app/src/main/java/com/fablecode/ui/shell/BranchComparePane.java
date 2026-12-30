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
import com.fableui.ui.components.FPopover;
import com.fableui.ui.components.FScrollPane;
import com.fableui.ui.components.FSegmentedControl;
import com.fableui.ui.components.FTextField;
import com.fableui.ui.components.FTextSelection;
import com.fableui.ui.components.PopoverItem;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import javafx.application.Platform;
import javafx.beans.value.ChangeListener;
import javafx.css.PseudoClass;
import javafx.event.Event;
import javafx.event.EventHandler;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.TextAlignment;
import javafx.stage.Window;

/**
 * 分支比较页签：顶部摘要与工具条 + 左侧提交 / 变更文件列表 + 右侧并排 / 统一 diff。
 */
final class BranchComparePane extends VBox {

    /** 可比较的 ref（本地分支 / 标签 / 提交）。 */
    record RefOption(String kind, String ref, String label) {
        RefOption {
            kind = kind == null ? "branch" : kind;
            ref = ref == null ? "" : ref;
            label = label == null || label.isBlank() ? ref : label;
        }
    }

    /** ref 列表读取器。 */
    @FunctionalInterface
    interface RefLoader {
        List<RefOption> load();
    }

    /** 比较结果读取器：刷新与交换分支时重新读取两侧提交与差异文件。 */
    @FunctionalInterface
    interface CompareLoader {
        GitBranchCompare load(String base, String target);
    }

    /** 单个变更文件的 diff 读取器。 */
    @FunctionalInterface
    interface DiffLoader {
        GitService.DiffResult load(String base, String target, String path,
                                   boolean ignoreWhitespace, int contextLines);
    }

    private static final int DEFAULT_CONTEXT_LINES = 3;
    private static final int EXPANDED_CONTEXT_LINES = 10;
    private static final double MIN_SIDEBAR_WIDTH = 200;
    private static final double DEFAULT_SIDEBAR_WIDTH = 260;
    private static final double MAX_SIDEBAR_WIDTH = 440;
    /** 分隔手柄宽度：贴面板右缘，只压住 6px 滑块的外侧 2px，余 4px 仍可拖滚动条。 */
    private static final double SIDEBAR_HANDLE_WIDTH = 4;
    private static final PseudoClass RESIZING = PseudoClass.getPseudoClass("resizing");

    private String base;
    private String target;
    private GitBranchCompare data;
    private final CompareLoader compareLoader;
    private final DiffLoader diffLoader;
    private final ExecutorService executor;
    private final Consumer<GitHistory.Commit> onOpenCommit;
    private BiConsumer<String, String> onRefsChanged = (from, to) -> { };
    private BiConsumer<String, String> onOpenRefFile = (ref, path) -> { };
    private Consumer<String> onOpenWorkingFile = path -> { };
    private BiConsumer<String, String> onOpenRefWorkingDiff = (ref, path) -> { };
    private RefLoader refLoader = () -> List.of();

    private final Label fromLabel = new Label();
    private final Label toLabel = new Label();
    private final Label aheadBadge = new Label();
    private final Label behindBadge = new Label();
    private final FButton swapButton;
    private final FSegmentedControl viewMode;
    private final FButton ignoreWsButton;
    private final FButton moreContextButton;
    private final FButton refreshButton;

    private final VBox side = new VBox(10) {
        @Override
        protected double computePrefWidth(double height) {
            double natural = super.computePrefWidth(height);
            return Math.max(natural, sideViewportWidth());
        }
    };
    private final FScrollPane sideScroll;
    private final StackPane sideWrap;
    private final Region sideHandle;
    private final Map<String, GitBranchCompare.ChangedFile> files = new LinkedHashMap<>();
    private final Map<String, HBox> fileRows = new LinkedHashMap<>();
    private final Map<String, VBox> sectionBodies = new LinkedHashMap<>();
    private final Set<String> collapsedSections = new HashSet<>();

    private final HBox diffHeader = new HBox(6);
    private final Label pathLabel = new Label();
    private final Label fileStatus = new Label();
    private final Label fileAdded = new Label();
    private final Label fileRemoved = new Label();
    private final FButton copyPathButton;
    private final FTextField searchField = new FTextField();
    private final Label searchStatus = new Label();
    private final HBox navBox = new HBox(4);
    private final FButton prevChangeButton;
    private final FButton nextChangeButton;
    private final Label changePosition = new Label();

    private final FScrollPane diffScroll;
    private final SideBySideDiffView diffView;
    private final DiffLinesView unifiedView;
    private final StackPane contentBox = new StackPane();
    private final VBox stateBox = new VBox();
    private final Label stateLabel = new Label();

    private final FPopover refPopover = new FPopover().group("compare-ref").width(340);
    private final FPopover fileMenu = new FPopover().group("compare-file");
    private List<RefOption> refOptions = List.of();
    private boolean refOptionsLoaded;
    private boolean refPickerForBase;
    private String refQuery = "";

    private boolean ignoreWhitespace;
    private int contextLines = DEFAULT_CONTEXT_LINES;
    private boolean unifiedMode;
    private List<DiffText.Line> lastLines = List.of();
    private List<SideBySideDiff.Row> lastRows = List.of();
    private List<Integer> searchMatches = List.of();
    private int searchCursor = -1;
    private String searchQuery = "";

    private String selectedFile = "";
    private int diffRequest;
    private int compareRequest;

    private boolean sideDragging;
    private double sideDragStartX;
    private double sideDragStartWidth;
    private EventHandler<MouseEvent> sideDragFilter;
    private EventHandler<MouseEvent> sideReleaseFilter;
    private Window sideDragWindow;
    private ChangeListener<Boolean> sideFocusListener;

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
        this.refLoader = () -> List.of(new RefOption("branch", this.base, this.base),
            new RefOption("branch", this.target, this.target));
        getStyleClass().add("fx-compare-pane");

        diffScroll = FScrollPane.of(null).bothDirections().fitToWidth(false);
        diffScroll.getStyleClass().add("fx-diff-scroll");
        diffView = new SideBySideDiffView(diffScroll);
        diffView.setKeyMatcher(keyMatcher);
        diffView.setOnNavigationChanged(this::updateNavigation);
        unifiedView = new DiffLinesView(diffScroll);
        unifiedView.setKeyMatcher(keyMatcher);
        unifiedView.setOnNavigationChanged(this::updateNavigation);
        diffScroll.setContent(diffView);

        fromLabel.getStyleClass().addAll("fx-compare-branch", "fx-compare-branch-base",
            "fx-compare-ref-trigger");
        toLabel.getStyleClass().addAll("fx-compare-branch", "fx-compare-branch-target",
            "fx-compare-ref-trigger");
        fromLabel.setCursor(Cursor.HAND);
        toLabel.setCursor(Cursor.HAND);
        Tooltip.install(fromLabel, new Tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_PICK_BASE)));
        Tooltip.install(toLabel, new Tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_PICK_TARGET)));
        fromLabel.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                openRefPicker(true, fromLabel);
            }
        });
        toLabel.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                openRefPicker(false, toLabel);
            }
        });
        aheadBadge.getStyleClass().addAll("fx-compare-summary-badge", "fx-compare-badge-ahead");
        behindBadge.getStyleClass().addAll("fx-compare-summary-badge", "fx-compare-badge-behind");
        HBox summaryBox = new HBox(4, aheadBadge, behindBadge);
        summaryBox.setAlignment(Pos.CENTER_LEFT);

        swapButton = FButton.of("⇄", FButton.Variant.BARE).buttonHeight(24)
            .tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_SWAP));
        swapButton.getStyleClass().add("fx-compare-swap");
        swapButton.setOnAction(event -> swapBranches());
        viewMode = new FSegmentedControl(I18n.get(I18nKeys.UI_GIT_COMPARE_VIEW_SPLIT),
            I18n.get(I18nKeys.UI_GIT_COMPARE_VIEW_UNIFIED));
        viewMode.getStyleClass().add("fx-compare-mode");
        viewMode.selectedIndexProperty().addListener((obs, oldValue, value) -> {
            if (value != null && value.intValue() >= 0) {
                setUnifiedMode(value.intValue() == 1);
            }
        });
        ignoreWsButton = FButton.of(I18n.get(I18nKeys.UI_GIT_COMPARE_IGNORE_WS),
                FButton.Variant.BARE)
            .buttonHeight(22).tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_IGNORE_WS_TIP));
        ignoreWsButton.getStyleClass().add("fx-compare-option");
        ignoreWsButton.setOnAction(event -> toggleIgnoreWhitespace());
        moreContextButton = FButton.of(I18n.get(I18nKeys.UI_GIT_COMPARE_MORE_CONTEXT),
                FButton.Variant.BARE)
            .buttonHeight(22).tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_MORE_CONTEXT_TIP));
        moreContextButton.getStyleClass().add("fx-compare-option");
        moreContextButton.setOnAction(event -> toggleMoreContext());
        refreshButton = FButton.iconOnly(
                FIcon.of(LucideIcon.Glyph.REFRESH, "fx-compare-tool-icon"))
            .boxSize(24).tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_REFRESH));
        refreshButton.getStyleClass().add("fx-compare-refresh");
        refreshButton.setOnAction(event -> refresh());
        HBox header = new HBox(8, fromLabel, swapButton, toLabel, summaryBox,
            spacer(), viewMode, ignoreWsButton, moreContextButton, refreshButton);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("fx-compare-header");

        side.getStyleClass().add("fx-compare-sidebar");
        sideScroll = FScrollPane.of(side);
        sideScroll.bothDirections().fitToWidth(false);
        sideScroll.setMinWidth(0);
        sideScroll.setPrefWidth(DEFAULT_SIDEBAR_WIDTH);
        sideScroll.setMaxWidth(Double.MAX_VALUE);
        sideScroll.getStyleClass().add("fx-compare-side-scroll");
        sideScroll.viewportBoundsProperty().addListener((obs, oldValue, value) -> {
            side.requestLayout();
            sideScroll.requestLayout();
        });

        sideHandle = new Region();
        sideHandle.getStyleClass().add("fx-compare-side-handle");
        sideHandle.setMinWidth(SIDEBAR_HANDLE_WIDTH);
        sideHandle.setPrefWidth(SIDEBAR_HANDLE_WIDTH);
        sideHandle.setMaxWidth(SIDEBAR_HANDLE_WIDTH);
        sideHandle.setCursor(Cursor.H_RESIZE);
        sideHandle.setFocusTraversable(true);
        sideHandle.setPickOnBounds(true);
        installSideHandle();
        sideWrap = new StackPane(sideScroll, sideHandle);
        // min 与 pref 同值：HBox 在中央区被两侧面板压窄时不能把侧栏压回 min（否则拖宽看起来无效）
        sideWrap.setMinWidth(DEFAULT_SIDEBAR_WIDTH);
        sideWrap.setPrefWidth(DEFAULT_SIDEBAR_WIDTH);
        sideWrap.setMaxWidth(MAX_SIDEBAR_WIDTH);
        StackPane.setAlignment(sideHandle, Pos.CENTER_RIGHT);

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
        copyPathButton = FButton.iconOnly(
                FIcon.of(LucideIcon.Glyph.COPY, "fx-compare-copy-icon"))
            .boxSize(22).tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_COPY_PATH));
        copyPathButton.getStyleClass().add("fx-compare-copy-path");
        copyPathButton.setOnAction(event -> {
            if (!selectedFile.isBlank()) {
                FileActions.copy(selectedFile);
            }
        });
        searchField.setPromptText(I18n.get(I18nKeys.UI_GIT_COMPARE_SEARCH_PROMPT));
        searchField.setPrefWidth(140);
        searchField.getStyleClass().add("fx-compare-search");
        searchField.setOnAction(event -> findNextMatch());
        searchField.textProperty().addListener((obs, oldValue, value) -> clearSearchState());
        searchField.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ESCAPE) {
                searchField.clear();
                event.consume();
            }
        });
        searchStatus.getStyleClass().add("fx-compare-search-status");
        showSearchStatus("");
        prevChangeButton = FButton.iconOnly(
                FIcon.of(LucideIcon.Glyph.CHEVRON_UP, "fx-compare-nav-icon"))
            .boxSize(22).tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_PREV_CHANGE));
        prevChangeButton.getStyleClass().add("fx-compare-nav-button");
        prevChangeButton.setOnAction(event -> previousChange());
        nextChangeButton = FButton.iconOnly(
                FIcon.of(LucideIcon.Glyph.CHEVRON_DOWN, "fx-compare-nav-icon"))
            .boxSize(22).tooltip(I18n.get(I18nKeys.UI_GIT_COMPARE_NEXT_CHANGE));
        nextChangeButton.getStyleClass().add("fx-compare-nav-button");
        nextChangeButton.setOnAction(event -> nextChange());
        changePosition.getStyleClass().add("fx-compare-change-position");
        navBox.getChildren().addAll(prevChangeButton, changePosition, nextChangeButton);
        navBox.setAlignment(Pos.CENTER_RIGHT);
        navBox.setVisible(false);
        navBox.setManaged(false);
        diffHeader.getChildren().addAll(fileStatus, pathLabel, fileAdded, fileRemoved,
            copyPathButton, searchField, searchStatus, navBox);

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
        HBox body = new HBox(sideWrap, right);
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

    /** 设置两侧分支变化（交换 / 切换 ref）后的页签标题同步回调。 */
    void setOnRefsChanged(BiConsumer<String, String> value) {
        onRefsChanged = value == null ? (from, to) -> { } : value;
    }

    /** 设置打开某个 ref 版本文件页签的回调。 */
    void setOnOpenRefFile(BiConsumer<String, String> value) {
        onOpenRefFile = value == null ? (ref, path) -> { } : value;
    }

    /** 设置打开本地工作区文件页签的回调。 */
    void setOnOpenWorkingFile(Consumer<String> value) {
        onOpenWorkingFile = value == null ? path -> { } : value;
    }

    /** 设置比较某个 ref 与本地工作区 diff 页签的回调。 */
    void setOnOpenRefWorkingDiff(BiConsumer<String, String> value) {
        onOpenRefWorkingDiff = value == null ? (ref, path) -> { } : value;
    }

    /** 设置 ref 列表读取器（分支 / 标签 / 提交）。 */
    void setRefLoader(RefLoader value) {
        refLoader = value == null ? () -> List.of() : value;
        refOptions = List.of();
        refOptionsLoaded = false;
    }

    private double sideViewportWidth() {
        double viewport = sideScroll == null ? 0 : sideScroll.getViewportBounds().getWidth();
        return viewport > 0 ? viewport : sideScroll == null ? 0 : sideScroll.getWidth();
    }

    private void installSideHandle() {
        sideHandle.setOnMousePressed(event -> {
            if (event.getButton() != MouseButton.PRIMARY) {
                return;
            }
            sideDragging = true;
            sideDragStartX = event.getSceneX();
            sideDragStartWidth = sideWrap.getPrefWidth();
            sideHandle.pseudoClassStateChanged(RESIZING, true);
            Scene scene = sideHandle.getScene();
            if (scene != null) {
                detachSideDragFilters();
                sideDragFilter = this::applySideDrag;
                sideReleaseFilter = event2 -> finishSideDrag();
                scene.addEventFilter(MouseEvent.MOUSE_DRAGGED, sideDragFilter);
                scene.addEventFilter(MouseEvent.MOUSE_RELEASED, sideReleaseFilter);
                Window window = scene.getWindow();
                if (window != null) {
                    sideDragWindow = window;
                    sideFocusListener = (obs, wasFocused, focused) -> {
                        if (!focused) {
                            finishSideDrag();
                        }
                    };
                    window.focusedProperty().addListener(sideFocusListener);
                }
            }
            event.consume();
        });
        sideHandle.setOnMouseDragged(this::applySideDrag);
        sideHandle.setOnMouseReleased(event -> {
            finishSideDrag();
            event.consume();
        });
        sideHandle.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2) {
                setSidebarWidth(DEFAULT_SIDEBAR_WIDTH);
                event.consume();
            }
        });
        sideHandle.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.LEFT) {
                setSidebarWidth(sideWrap.getPrefWidth() - 8);
                event.consume();
            } else if (event.getCode() == KeyCode.RIGHT) {
                setSidebarWidth(sideWrap.getPrefWidth() + 8);
                event.consume();
            } else if (event.getCode() == KeyCode.HOME) {
                setSidebarWidth(DEFAULT_SIDEBAR_WIDTH);
                event.consume();
            }
        });
    }

    private void applySideDrag(MouseEvent event) {
        if (!sideDragging) {
            return;
        }
        setSidebarWidth(sideDragStartWidth + event.getSceneX() - sideDragStartX);
        event.consume();
    }

    private void finishSideDrag() {
        if (!sideDragging) {
            return;
        }
        sideDragging = false;
        sideHandle.pseudoClassStateChanged(RESIZING, false);
        detachSideDragFilters();
    }

    private void detachSideDragFilters() {
        Scene scene = sideHandle.getScene();
        if (scene != null) {
            if (sideDragFilter != null) {
                scene.removeEventFilter(MouseEvent.MOUSE_DRAGGED, sideDragFilter);
            }
            if (sideReleaseFilter != null) {
                scene.removeEventFilter(MouseEvent.MOUSE_RELEASED, sideReleaseFilter);
            }
        }
        if (sideDragWindow != null && sideFocusListener != null) {
            sideDragWindow.focusedProperty().removeListener(sideFocusListener);
        }
        sideDragWindow = null;
        sideFocusListener = null;
        sideDragFilter = null;
        sideReleaseFilter = null;
    }

    private void setSidebarWidth(double width) {
        double clamped = Math.max(MIN_SIDEBAR_WIDTH, Math.min(MAX_SIDEBAR_WIDTH, width));
        // min 与 pref 同步：HBox 空间紧张时优先压缩右侧 diff 区，而不是把侧栏缩回 min。
        sideWrap.setMinWidth(clamped);
        sideWrap.setPrefWidth(clamped);
    }

    private static Region spacer() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        spacer.setMinWidth(0);
        return spacer;
    }

    private void applyHeader() {
        fromLabel.setText(base + " ▾");
        toLabel.setText(target + " ▾");
        aheadBadge.setText(I18n.get(I18nKeys.UI_GIT_COMPARE_AHEAD_BADGE, data.ahead()));
        behindBadge.setText(I18n.get(I18nKeys.UI_GIT_COMPARE_BEHIND_BADGE, data.behind()));
    }

    private void populateSidebar() {
        side.getChildren().clear();
        fileRows.clear();
        files.clear();
        sectionBodies.clear();
        List<GitBranchCompare.ChangedFile> changed = data.changedFiles();
        for (GitBranchCompare.ChangedFile file : changed) {
            files.put(file.path(), file);
        }
        List<Node> aheadRows = new ArrayList<>();
        for (GitHistory.Commit commit : data.aheadCommits()) {
            aheadRows.add(commitRow(commit));
        }
        List<Node> behindRows = new ArrayList<>();
        for (GitHistory.Commit commit : data.behindCommits()) {
            behindRows.add(commitRow(commit));
        }
        List<Node> fileNodes = new ArrayList<>();
        for (GitBranchCompare.ChangedFile file : changed) {
            fileNodes.add(fileRow(file));
        }
        side.getChildren().add(section("ahead", I18n.get(I18nKeys.UI_GIT_COMPARE_AHEAD, base),
            aheadRows));
        side.getChildren().add(section("behind", I18n.get(I18nKeys.UI_GIT_COMPARE_BEHIND, target),
            behindRows));
        side.getChildren().add(section("files", I18n.get(I18nKeys.UI_GIT_COMPARE_FILES),
            fileNodes));
    }

    private VBox section(String key, String title, List<Node> rows) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("fx-git-group-title");
        Label countLabel = new Label(String.valueOf(rows.size()));
        countLabel.getStyleClass().add("fx-git-group-count");
        FIcon chevron = FIcon.of(LucideIcon.Glyph.CHEVRON_DOWN,
            "fx-compare-section-chevron");
        HBox head = new HBox(5, chevron, titleLabel, countLabel, spacer());
        head.setAlignment(Pos.CENTER_LEFT);
        head.getStyleClass().add("fx-compare-section-head");
        head.setCursor(Cursor.HAND);
        VBox body = new VBox(2);
        body.getStyleClass().add("fx-compare-section-body");
        if (rows.isEmpty()) {
            Label empty = new Label(I18n.get(I18nKeys.UI_GIT_COMPARE_EMPTY));
            empty.getStyleClass().add("fx-compare-empty");
            body.getChildren().add(empty);
        } else {
            body.getChildren().addAll(rows);
        }
        applyCollapsed(chevron, body, collapsedSections.contains(key));
        head.setOnMouseClicked(event -> {
            if (event.getButton() == MouseButton.PRIMARY) {
                if (collapsedSections.contains(key)) {
                    collapsedSections.remove(key);
                } else {
                    collapsedSections.add(key);
                }
                applyCollapsed(chevron, body, collapsedSections.contains(key));
            }
        });
        sectionBodies.put(key, body);
        VBox wrapper = new VBox(0, head, body);
        wrapper.getStyleClass().add("fx-compare-section");
        return wrapper;
    }

    private static void applyCollapsed(FIcon chevron, VBox body, boolean collapsed) {
        body.setVisible(!collapsed);
        body.setManaged(!collapsed);
        chevron.setRotate(collapsed ? -90 : 0);
    }

    private VBox commitRow(GitHistory.Commit commit) {
        Label hash = new Label(commit.shortHash());
        hash.getStyleClass().add("fx-compare-commit-hash");
        Label subject = new Label(commit.subject());
        subject.getStyleClass().add("fx-compare-commit-subject");
        subject.setWrapText(false);
        subject.setMinWidth(Region.USE_PREF_SIZE);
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

    private HBox fileRow(GitBranchCompare.ChangedFile file) {
        Label badge = new Label(file.status());
        badge.getStyleClass().addAll("fx-compare-file-badge",
            "fx-compare-status-" + file.status().toLowerCase(Locale.ROOT));
        badge.setMinWidth(14);
        badge.setAlignment(Pos.CENTER);
        Label path = new Label(file.path());
        path.getStyleClass().add("fx-compare-file-path");
        path.setWrapText(false);
        path.setMinWidth(Region.USE_PREF_SIZE);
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
        row.setOnContextMenuRequested(event -> showFileMenu(row, file.path(), event));
        fileRows.put(file.path(), row);
        return row;
    }

    private void showFileMenu(Node anchor, String path, ContextMenuEvent event) {
        fileMenu.clear();
        fileMenu.addItem(I18n.get(I18nKeys.UI_GIT_COMPARE_COPY_PATH), null,
            () -> FileActions.copy(path));
        fileMenu.addSeparator();
        fileMenu.addItem(I18n.get(I18nKeys.UI_GIT_COMPARE_OPEN_BASE_VERSION, base), null,
            () -> onOpenRefFile.accept(base, path));
        fileMenu.addItem(I18n.get(I18nKeys.UI_GIT_COMPARE_OPEN_TARGET_VERSION, target), null,
            () -> onOpenRefFile.accept(target, path));
        fileMenu.addItem(I18n.get(I18nKeys.UI_GIT_COMPARE_OPEN_WORKTREE_VERSION), null,
            () -> onOpenWorkingFile.accept(path));
        fileMenu.addSeparator();
        fileMenu.addItem(I18n.get(I18nKeys.UI_GIT_COMPARE_COMPARE_WORKTREE, target), null,
            () -> onOpenRefWorkingDiff.accept(target, path));
        fileMenu.showAt(anchor, event.getScreenX(), event.getScreenY());
        event.consume();
    }

    private static Label stat(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().addAll("fx-compare-stat", styleClass);
        return label;
    }

    private void openRefPicker(boolean forBase, Node anchor) {
        if (refPopover.isShowing()) {
            refPopover.hide();
            return;
        }
        refPickerForBase = forBase;
        refQuery = "";
        rebuildRefPopover();
        refPopover.open(anchor, FPopover.Placement.BELOW);
        if (!refOptionsLoaded) {
            loadRefOptions();
        }
    }

    private void loadRefOptions() {
        executor.execute(() -> {
            List<RefOption> loaded;
            try {
                loaded = refLoader.load();
            } catch (RuntimeException failure) {
                loaded = List.of();
            }
            List<RefOption> value = loaded == null ? List.of() : List.copyOf(loaded);
            Platform.runLater(() -> {
                refOptions = value;
                refOptionsLoaded = true;
                if (refPopover.isShowing()) {
                    rebuildRefPopover();
                    refPopover.refreshLayout();
                }
            });
        });
    }

    private void rebuildRefPopover() {
        refPopover.clear();
        refPopover.width(340);
        FTextField search = new FTextField(refQuery);
        search.setPromptText(I18n.get(I18nKeys.UI_GIT_COMPARE_REF_SEARCH));
        FIcon searchIcon = FIcon.of(LucideIcon.Glyph.SEARCH, "fx-compare-ref-icon");
        HBox searchRow = new HBox(6, searchIcon, search);
        searchRow.setAlignment(Pos.CENTER_LEFT);
        searchRow.getStyleClass().add("fx-compare-ref-search");
        HBox.setHgrow(search, Priority.ALWAYS);
        VBox list = new VBox(1);
        list.getStyleClass().add("fx-compare-ref-list");
        fillRefList(list, refQuery);
        search.textProperty().addListener((obs, oldValue, value) -> {
            refQuery = value == null ? "" : value;
            fillRefList(list, refQuery);
        });
        refPopover.addNode(searchRow);
        refPopover.addNode(list);
    }

    private void fillRefList(VBox list, String query) {
        list.getChildren().clear();
        if (!refOptionsLoaded) {
            Label loading = new Label(I18n.get(I18nKeys.UI_GIT_COMPARE_REF_LOADING));
            loading.getStyleClass().add("fx-compare-ref-empty");
            list.getChildren().add(loading);
            return;
        }
        String current = refPickerForBase ? base : target;
        String needle = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        int shown = 0;
        for (String kind : List.of("branch", "tag", "commit")) {
            List<RefOption> matching = new ArrayList<>();
            for (RefOption option : refOptions) {
                if (!option.kind().equals(kind)) {
                    continue;
                }
                String haystack = (option.label() + " " + option.ref()).toLowerCase(Locale.ROOT);
                if (needle.isEmpty() || haystack.contains(needle)) {
                    matching.add(option);
                }
            }
            if (matching.isEmpty()) {
                continue;
            }
            Label group = new Label(I18n.get(refGroupKey(kind)) + " · " + matching.size());
            group.getStyleClass().add("fx-compare-ref-group");
            list.getChildren().add(group);
            for (RefOption option : matching) {
                PopoverItem item = PopoverItem.of(option.label(),
                    FIcon.of(refGlyph(kind), "fx-compare-ref-icon"));
                item.checkable(true).checked(option.ref().equals(current));
                item.setOnAction(event -> selectRef(option.ref()));
                list.getChildren().add(item);
                shown++;
            }
        }
        if (shown == 0) {
            Label empty = new Label(I18n.get(I18nKeys.UI_GIT_COMPARE_REF_EMPTY));
            empty.getStyleClass().add("fx-compare-ref-empty");
            list.getChildren().add(empty);
        }
    }

    private static String refGroupKey(String kind) {
        return switch (kind) {
            case "tag" -> I18nKeys.UI_GIT_COMPARE_REF_TAGS;
            case "commit" -> I18nKeys.UI_GIT_COMPARE_REF_COMMITS;
            default -> I18nKeys.UI_GIT_COMPARE_REF_BRANCHES;
        };
    }

    private static LucideIcon.Glyph refGlyph(String kind) {
        return switch (kind) {
            case "tag" -> LucideIcon.Glyph.TAG;
            case "commit" -> LucideIcon.Glyph.GIT_COMMIT;
            default -> LucideIcon.Glyph.GIT_FORK;
        };
    }

    private void selectRef(String ref) {
        refPopover.hide();
        if (ref == null || ref.isBlank()) {
            return;
        }
        if (refPickerForBase) {
            if (ref.equals(base)) {
                return;
            }
            if (ref.equals(target)) {
                reload(target, base, selectedFile);
            } else {
                reload(ref, target, selectedFile);
            }
        } else {
            if (ref.equals(target)) {
                return;
            }
            if (ref.equals(base)) {
                reload(target, base, selectedFile);
            } else {
                reload(base, ref, selectedFile);
            }
        }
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
        clearSearchState();
        int request = ++diffRequest;
        showState(I18n.get(I18nKeys.UI_GIT_COMPARE_LOADING));
        clearDiffViews();
        Platform.runLater(() -> revealFile(value));
        String requestedBase = base;
        String requestedTarget = target;
        boolean requestedIgnore = ignoreWhitespace;
        int requestedContext = contextLines;
        executor.execute(() -> {
            GitService.DiffResult result;
            try {
                result = diffLoader.load(requestedBase, requestedTarget, value,
                    requestedIgnore, requestedContext);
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

    private void clearDiffViews() {
        diffView.setRows(List.of());
        unifiedView.setLines(List.of());
    }

    private void renderActiveMode() {
        if (unifiedMode) {
            diffScroll.setContent(unifiedView);
            unifiedView.setLines(lastLines);
        } else {
            diffScroll.setContent(diffView);
            diffView.setRows(lastRows);
        }
        diffScroll.requestLayout();
        updateNavigation();
    }

    private void applyResult(GitService.DiffResult result) {
        String message = diffMessage(result);
        boolean ok = result.error() == null || result.error().isEmpty();
        List<DiffText.Line> parsed = ok ? DiffText.parse(result.text()) : List.of();
        List<SideBySideDiff.Row> rows = ok ? SideBySideDiff.align(parsed) : List.of();
        lastLines = parsed;
        lastRows = rows;
        clearSearchState();
        if (!message.isEmpty()) {
            clearDiffViews();
            showState(message);
            return;
        }
        if (rows.isEmpty()) {
            clearDiffViews();
            showState(I18n.get(I18nKeys.UI_GIT_DIFF_EMPTY));
            return;
        }
        renderActiveMode();
        showState("");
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

    private int activeChangeCount() {
        return unifiedMode ? unifiedView.changeCount() : diffView.changeCount();
    }

    private int activeChangeCursor() {
        return unifiedMode ? unifiedView.changeCursor() : diffView.changeCursor();
    }

    private void previousChange() {
        if (unifiedMode) {
            unifiedView.previousChange();
        } else {
            diffView.previousChange();
        }
    }

    private void nextChange() {
        if (unifiedMode) {
            unifiedView.nextChange();
        } else {
            diffView.nextChange();
        }
    }

    private void updateNavigation() {
        int count = activeChangeCount();
        boolean visible = !stateBox.isVisible() && count > 0;
        navBox.setVisible(visible);
        navBox.setManaged(visible);
        if (!visible) {
            return;
        }
        int cursor = activeChangeCursor();
        prevChangeButton.setDisable(cursor <= 0);
        nextChangeButton.setDisable(cursor >= count - 1);
        changePosition.setText(cursor < 0
            ? I18n.get(I18nKeys.UI_GIT_COMPARE_CHANGE_COUNT, count)
            : I18n.get(I18nKeys.UI_GIT_COMPARE_CHANGE_POSITION, cursor + 1, count));
    }

    private void toggleIgnoreWhitespace() {
        ignoreWhitespace = !ignoreWhitespace;
        applyOptionState(ignoreWsButton, ignoreWhitespace);
        reloadCurrentDiff();
    }

    private void toggleMoreContext() {
        contextLines = contextLines == DEFAULT_CONTEXT_LINES
            ? EXPANDED_CONTEXT_LINES : DEFAULT_CONTEXT_LINES;
        applyOptionState(moreContextButton, contextLines > DEFAULT_CONTEXT_LINES);
        reloadCurrentDiff();
    }

    private void reloadCurrentDiff() {
        if (!selectedFile.isEmpty()) {
            selectFile(selectedFile);
        }
    }

    private static void applyOptionState(FButton button, boolean active) {
        if (active) {
            if (!button.getStyleClass().contains("fx-compare-option-active")) {
                button.getStyleClass().add("fx-compare-option-active");
            }
        } else {
            button.getStyleClass().remove("fx-compare-option-active");
        }
    }

    private void setUnifiedMode(boolean value) {
        if (unifiedMode == value) {
            return;
        }
        unifiedMode = value;
        diffScroll.setVvalue(0);
        diffScroll.setHvalue(0);
        clearSearchState();
        renderActiveMode();
    }

    private void clearSearchState() {
        searchMatches = List.of();
        searchCursor = -1;
        searchQuery = "";
        diffView.setHighlightedRow(-1);
        unifiedView.setHighlightedRow(-1);
        showSearchStatus("");
    }

    private void showSearchStatus(String text) {
        searchStatus.setText(text);
        boolean visible = !text.isEmpty();
        searchStatus.setVisible(visible);
        searchStatus.setManaged(visible);
    }

    private void findNextMatch() {
        String raw = searchField.getText();
        String query = raw == null ? "" : raw.strip();
        if (query.isEmpty()) {
            clearSearchState();
            return;
        }
        if (!query.equals(searchQuery)) {
            searchQuery = query;
            searchCursor = -1;
            diffView.setHighlightedRow(-1);
            unifiedView.setHighlightedRow(-1);
        }
        List<Integer> matches = computeSearchMatches(query);
        searchMatches = matches;
        if (matches.isEmpty()) {
            searchCursor = -1;
            diffView.setHighlightedRow(-1);
            unifiedView.setHighlightedRow(-1);
            showSearchStatus(I18n.get(I18nKeys.UI_GIT_COMPARE_SEARCH_EMPTY));
            return;
        }
        searchCursor = (searchCursor + 1) % matches.size();
        showSearchStatus(I18n.get(I18nKeys.UI_GIT_COMPARE_CHANGE_POSITION,
            searchCursor + 1, matches.size()));
        int row = matches.get(searchCursor);
        if (unifiedMode) {
            unifiedView.setHighlightedRow(row);
            unifiedView.scrollToRow(row);
        } else {
            diffView.setHighlightedRow(row);
            diffView.scrollToRow(row);
        }
    }

    private List<Integer> computeSearchMatches(String query) {
        String needle = query.toLowerCase(Locale.ROOT);
        List<Integer> matches = new ArrayList<>();
        if (unifiedMode) {
            int visibleIndex = 0;
            for (DiffText.Line line : lastLines) {
                if (line.kind() == DiffText.Kind.META) {
                    continue;
                }
                if (line.text().toLowerCase(Locale.ROOT).contains(needle)) {
                    matches.add(visibleIndex);
                }
                visibleIndex++;
            }
            return matches;
        }
        for (int index = 0; index < lastRows.size(); index++) {
            SideBySideDiff.Row row = lastRows.get(index);
            String left = row.left() == null ? "" : row.left().text();
            String right = row.right() == null ? "" : row.right().text();
            if ((left + "\n" + right).toLowerCase(Locale.ROOT).contains(needle)) {
                matches.add(index);
            }
        }
        return matches;
    }

    private void reload(String newBase, String newTarget, String preferFile) {
        int request = ++compareRequest;
        diffRequest++;
        clearSearchState();
        showState(I18n.get(I18nKeys.UI_GIT_COMPARE_LOADING));
        clearDiffViews();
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
                    lastLines = List.of();
                    lastRows = List.of();
                    clearDiffViews();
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
        refOptions = List.of();
        refOptionsLoaded = false;
        reload(base, target, selectedFile);
    }

    private void swapBranches() {
        reload(target, base, selectedFile);
    }

    private void revealFile(String path) {
        HBox row = fileRows.get(path);
        if (row == null || (row.getParent() != null && !row.getParent().isVisible())) {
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

    /** diff 行数（回归用）。 */
    int totalRowCount() {
        return unifiedMode ? unifiedView.totalLineCount() : diffView.totalRowCount();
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

    /** 选择某个 ref（回归用，跳过浮层交互）。 */
    void selectRefForTest(boolean forBase, String ref) {
        refPickerForBase = forBase;
        selectRef(ref);
    }

    /** 切换忽略空白（回归用）。 */
    void toggleIgnoreWhitespaceForTest() {
        toggleIgnoreWhitespace();
    }

    /** 切换更多上下文（回归用）。 */
    void toggleMoreContextForTest() {
        toggleMoreContext();
    }

    /** 切换统一 / 并排视图（回归用）。 */
    void setUnifiedModeForTest(boolean value) {
        viewMode.setSelectedIndex(value ? 1 : 0);
        setUnifiedMode(value);
    }

    /** 是否处于统一视图（回归用）。 */
    boolean unifiedModeForTest() {
        return unifiedMode;
    }

    /** 触发一次搜索定位（回归用）。 */
    void searchForTest(String query) {
        searchField.setText(query);
        findNextMatch();
    }

    /** 当前搜索状态文案（回归用）。 */
    String searchStatusText() {
        return searchStatus.isVisible() ? searchStatus.getText() : "";
    }

    /** 当前高亮行（当前模式，回归用）。 */
    int highlightedRowForTest() {
        return unifiedMode ? unifiedView.highlightedRow() : diffView.highlightedRow();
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

    /** 侧栏某个分组当前是否展开（回归用）。 */
    boolean sectionVisibleForTest(String key) {
        VBox body = sectionBodies.get(key);
        return body != null && body.isVisible();
    }

    /** 侧栏分组头节点（回归用）。 */
    Node sectionHeadForTest(int index) {
        List<Node> heads = new ArrayList<>(side.lookupAll(".fx-compare-section-head"));
        heads.sort((left, right) -> Double.compare(
            left.localToScene(0, 0).getY(), right.localToScene(0, 0).getY()));
        return index >= 0 && index < heads.size() ? heads.get(index) : null;
    }

    /** 当前侧栏宽度（回归用）。 */
    double sidebarWidthForTest() {
        return sideWrap.getPrefWidth();
    }

    /** 设置侧栏宽度（回归用）。 */
    void setSidebarWidthForTest(double width) {
        setSidebarWidth(width);
    }

    /** 侧栏拖拽手柄（回归用）。 */
    Region sidebarHandleForTest() {
        return sideHandle;
    }

    /** 侧栏滚动容器（回归用）。 */
    FScrollPane sideScrollForTest() {
        return sideScroll;
    }

    /** 当前 ref 选择浮层（回归用）。 */
    FPopover refPopoverForTest() {
        return refPopover;
    }

    /** 文件行右键菜单（回归用）。 */
    FPopover fileMenuForTest() {
        return fileMenu;
    }
}
