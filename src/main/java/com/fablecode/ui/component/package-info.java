/**
 * 跨面板复用的轻量组件与排版工具。
 *
 * <p>这里只放「多个面板都要用、又不属于某个具体业务模块」的东西：文本截断、富文本换行
 * 等纯排版工具。业务组件分别留在 {@code ui.workbench}、{@code ui.conversation} 等模块内，
 * 不往本包堆业务逻辑（{@code docs/UI_DESIGN.md} §12 的「共享 components」职责）。</p>
 */
package com.fablecode.ui.component;
