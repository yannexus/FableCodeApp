package com.fablecode.ui.diagnostics;

import com.fablecode.ui.conversation.ToolActivity;
import com.fablecode.ui.conversation.ToolKind;
import com.fablecode.ui.conversation.ToolState;
import com.fablecode.ui.workbench.WorkbenchMetrics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.swing.SwingUtilities;
import java.awt.Dimension;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 抽屉开合与页签切换测试：默认收起、展开高度固定、再次点击同一页签收起。
 */
class DrawerPanelTest {

    /**
     * 在 EDT 上执行并回传结果。
     *
     * @param supplier 逻辑
     * @param <T>      返回类型
     * @return 结果
     * @throws Exception EDT 调度失败
     */
    private static <T> T onEdt(java.util.function.Supplier<T> supplier) throws Exception {
        AtomicReference<T> holder = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> holder.set(supplier.get()));
        return holder.get();
    }

    /**
     * 默认收起：不可见且不占高度（§3.2 抽屉默认收起）。
     *
     * @throws Exception EDT 调度失败
     */
    @Test
    @DisplayName("默认收起且高度为 0")
    void collapsedByDefault() throws Exception {
        Boolean[] state = onEdt(() -> {
            DrawerPanel drawer = new DrawerPanel();
            return new Boolean[] {drawer.isOpen(), drawer.isVisible(),
                    drawer.getPreferredSize().height == 0};
        });
        assertFalse(state[0]);
        assertFalse(state[1]);
        assertTrue(state[2]);
    }

    /**
     * 展开后高度为设计值，激活页签正确。
     *
     * @throws Exception EDT 调度失败
     */
    @Test
    @DisplayName("展开到指定页签并取设计高度")
    void opensToTabWithDesignHeight() throws Exception {
        Boolean[] state = onEdt(() -> {
            DrawerPanel drawer = new DrawerPanel();
            drawer.open(DrawerTab.LOGS);
            Dimension size = drawer.getPreferredSize();
            return new Boolean[] {drawer.isOpen(), drawer.isVisible(),
                    drawer.activeTab() == DrawerTab.LOGS,
                    size.height == WorkbenchMetrics.DRAWER_HEIGHT};
        });
        assertTrue(state[0]);
        assertTrue(state[1]);
        assertTrue(state[2]);
        assertTrue(state[3]);
    }

    /**
     * 再次点击同一页签收起；点击另一页签保持展开并切换。
     *
     * @throws Exception EDT 调度失败
     */
    @Test
    @DisplayName("toggle 语义：同页签收起、异页签切换")
    void togglesSameTabAndSwitchesOther() throws Exception {
        Boolean[] state = onEdt(() -> {
            DrawerPanel drawer = new DrawerPanel();
            drawer.toggle(DrawerTab.ACTIVITY);
            boolean opened = drawer.isOpen() && drawer.activeTab() == DrawerTab.ACTIVITY;
            drawer.toggle(DrawerTab.ACTIVITY);
            boolean closed = !drawer.isOpen();
            drawer.toggle(DrawerTab.OUTPUT);
            boolean switched = drawer.isOpen() && drawer.activeTab() == DrawerTab.OUTPUT;
            return new Boolean[] {opened, closed, switched};
        });
        assertTrue(state[0]);
        assertTrue(state[1]);
        assertTrue(state[2]);
    }

    /**
     * 活动列表写入后行数可读（供应用层接线时断言）。
     *
     * @throws Exception EDT 调度失败
     */
    @Test
    @DisplayName("活动列表写入后条数正确")
    void acceptsActivityItems() throws Exception {
        Integer count = onEdt(() -> {
            DrawerPanel drawer = new DrawerPanel();
            ToolActivity activity = new ToolActivity("", ToolKind.EDIT.defaultNameKey(), "a.java",
                    ToolKind.EDIT, ToolState.COMPLETED, null, "1.0s", List.of());
            drawer.setActivityItems(List.of(new ActivityEntry("10:00:00", activity)));
            return drawer.activity().itemCount();
        });
        assertEquals(1, count);
    }
}
