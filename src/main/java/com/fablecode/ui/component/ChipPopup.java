package com.fablecode.ui.component;

import javax.swing.BorderFactory;
import javax.swing.JPopupMenu;
import java.awt.Component;
import java.awt.Point;

/**
 * {@link ChipMenu} 的弹出容器。
 *
 * <p><b>为什么用 {@code JPopupMenu} 只当容器</b>：它自带「点击外部关闭、Esc 关闭、跨窗口
 * 层级正确、跟随屏幕边界」这些行为，自己实现既容易漏也难以可靠（尤其是窗口失焦与
 * 多显示器的情况）。这里把它的<b>视觉全部关掉</b>（无边框、无背景、无内边距），
 * 内容只剩一个完全自绘的 {@link ChipMenu} —— 外观 100% 由我们控制，视觉上不存在任何
 * {@code JPopupMenu} 的痕迹，也没有使用它的 {@code JMenuItem} 条目模型。</p>
 *
 * <p>这与「继承 {@code FDropdown}」不同：{@code FDropdown} 的问题在于条目结构被
 * {@code JPopupMenu}/{@code MenuUI} 锁死为单行文字，改不动；这里只借用一个空容器。</p>
 */
public final class ChipPopup {

    /** 承载内容的弹出容器。 */
    private final transient JPopupMenu container = new JPopupMenu();

    /** 内容面板。 */
    private final transient ChipMenu menu = new ChipMenu();

    /**
     * 创建弹出容器。
     */
    public ChipPopup() {
        container.setBorder(BorderFactory.createEmptyBorder());
        container.setOpaque(false);
        container.setFocusable(false);
        container.setLightWeightPopupEnabled(true);
        container.add(menu);
        /* 容器关闭时同步复位触发器的展开态。 */
        container.addPopupMenuListener(new javax.swing.event.PopupMenuListener() {
            @Override
            public void popupMenuWillBecomeVisible(javax.swing.event.PopupMenuEvent event) {
                /* 无需处理。 */
            }

            @Override
            public void popupMenuWillBecomeInvisible(javax.swing.event.PopupMenuEvent event) {
                if (hideListener != null) {
                    hideListener.run();
                }
            }

            @Override
            public void popupMenuCanceled(javax.swing.event.PopupMenuEvent event) {
                if (hideListener != null) {
                    hideListener.run();
                }
            }
        });
    }

    /** 容器隐藏时的回调。 */
    private transient Runnable hideListener;

    /**
     * 注册「容器已隐藏」回调，供触发器复位展开态。
     *
     * @param listener 回调
     */
    public void onHide(Runnable listener) {
        this.hideListener = listener;
    }

    /**
     * 取内容面板。
     *
     * @return 内容面板
     */
    public ChipMenu menu() {
        return menu;
    }

    /**
     * 显示在触发器上方；上方空间不足时翻到下方。
     *
     * <p>按原型 {@code bottom: 32px} 的语义：默认向上展开，与触发器底部对齐到触发器顶部
     * 之上 8px。{@code JPopupMenu} 会自行保证不超出屏幕。</p>
     *
     * @param trigger 触发器组件
     */
    public void showAbove(Component trigger) {
        menu.open();
        java.awt.Dimension preferred = menu.getPreferredSize();
        menu.setPreferredSize(preferred);
        container.setPreferredSize(preferred);
        /* y 为负表示向上展开：底部对齐触发器顶部再上移 8。 */
        Point location = new Point(0, -preferred.height - 8);
        container.show(trigger, location.x, location.y);
    }

    /**
     * 收起。
     */
    public void dismiss() {
        container.setVisible(false);
    }

    /**
     * 是否已展开。
     *
     * @return {@code true} 表示容器可见
     */
    public boolean isOpen() {
        return container.isVisible();
    }
}
