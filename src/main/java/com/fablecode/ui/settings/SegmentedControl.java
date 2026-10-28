package com.fablecode.ui.settings;

import com.fable.components.FButtonUI;
import com.fable.config.FControlColors;
import com.fable.config.FControlMetrics;
import com.fable.layout.FStack;
import com.fable.layout.FStackDirection;
import com.fablecode.ui.theme.FableCodeTokens;
import com.fablecode.ui.workbench.WorkbenchMetrics;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * 分段选择控件（原型 {@code .segmented}：外框圆角 6、按钮高 26、选中用强调柔和底）。
 *
 * <p>用于「几选一且少于 5 个」的场景（日志级别、协议级别）。不用 {@code JComboBox}：
 * 选项少且都需要常驻可见——下拉会让用户为了看一眼当前级别而先展开一层。
 * 也不用一组 {@code JRadioButton}：那是表单语义（带说明、可空），这里是即时切换的档位。</p>
 *
 * <p>选中态用 {@code aria-pressed} 语义表达（{@link JButton#setSelected} + 可访问描述），
 * 不只靠底色区分。</p>
 */
public final class SegmentedControl extends FStack {

    /** 分段按钮。 */
    private final transient List<Segment> segments = new ArrayList<>();

    /** 选中项变化回调。 */
    private transient Consumer<String> listener;

    /** 当前选中的取值。 */
    private String selectedValue;

    /**
     * 创建分段控件。
     *
     * @param values     选项取值（同时作为显示文案；调用方负责本地化）
     * @param selected   初始选中值，可为 null
     * @param accessible 控件整体的可访问名称（已本地化）
     */
    public SegmentedControl(List<String> values, String selected, String accessible) {
        super(FStackDirection.HORIZONTAL, 0);
        setOpaque(false);
        setBorder(BorderFactory.createLineBorder(FableCodeTokens.borderStrong(), 1,
                true));
        getAccessibleContext().setAccessibleName(accessible);
        for (String value : values) {
            Segment segment = new Segment(value);
            segments.add(segment);
            add(segment);
        }
        applySelection(selected == null && !values.isEmpty() ? values.get(0) : selected);
    }

    /**
     * 注册选中项变化回调。
     *
     * @param listener 回调（参数为选中的取值）
     */
    public void onSelected(Consumer<String> listener) {
        this.listener = listener;
    }

    /**
     * 取当前选中的取值。
     *
     * @return 取值；无选项时为 null
     */
    public String selectedValue() {
        return selectedValue;
    }

    /**
     * 程序化设置选中项（不触发回调，避免「初始化又被当成用户修改」）。
     *
     * @param value 取值
     */
    public void setSelectedValue(String value) {
        applySelection(value);
    }

    /**
     * 应用选中态并刷新配色。
     *
     * @param value 取值
     */
    private void applySelection(String value) {
        selectedValue = value;
        for (Segment segment : segments) {
            segment.applySelected(segment.value.equals(value));
        }
    }

    /**
     * 单个分段按钮。
     */
    private final class Segment extends JButton {

        /** 取值。 */
        private final transient String value;

        /**
         * 创建分段按钮。
         *
         * @param value 取值
         */
        private Segment(String value) {
            super(value);
            this.value = value;
            setFocusable(true);
            // 段与段之间只靠 1px 竖线分隔（原型 button + button 的 border-left）。
            FButtonUI.setMetrics(this, new FControlMetrics(
                    WorkbenchMetrics.SEGMENTED_HEIGHT, WorkbenchMetrics.SEGMENTED_PADDING,
                    12, 0, 0));
            addActionListener(event -> {
                if (value.equals(selectedValue)) {
                    return;
                }
                applySelection(value);
                if (listener != null) {
                    listener.accept(value);
                }
            });
        }

        /**
         * 应用选中态配色。
         *
         * @param selected 是否选中
         */
        private void applySelected(boolean selected) {
            setSelected(selected);
            getAccessibleContext().setAccessibleDescription(selected ? value + " (selected)" : value);
            FButtonUI.setColors(this, FControlColors.builder()
                    .normal(selected ? FableCodeTokens.accentSoft() : null, null,
                            selected ? FableCodeTokens.accentContrast() : FableCodeTokens.textSecondary())
                    .hover(selected ? FableCodeTokens.accentSoft() : FableCodeTokens.raised(), null,
                            selected ? FableCodeTokens.accentContrast() : FableCodeTokens.text())
                    .pressed(selected ? FableCodeTokens.accentSoft() : FableCodeTokens.raised(), null,
                            selected ? FableCodeTokens.accentContrast() : FableCodeTokens.text())
                    .build());
            repaint();
        }
    }
}
