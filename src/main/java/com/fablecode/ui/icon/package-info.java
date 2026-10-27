/**
 * 图标层：Lucide 图标几何数据、SVG path 解析与 Swing 绘制。
 *
 * <p>图标几何一律取自 Lucide（ISC 许可）24×24 视口路径，与 {@code design/ui-prototype.html}
 * 中的 {@code <symbol>} 一一对应：只描边、不填充，{@code stroke-width} 为 2，线帽与拐角均为圆角。
 * 原型里以 {@code circle}、{@code rect}、{@code line} 描述的元素已换算为等价路径数据，
 * 因此本包只需处理 path。</p>
 *
 * <p>{@link com.fablecode.ui.icon.SvgPathParser} 负责把 {@code d} 字符串解析为
 * {@link java.awt.geom.Path2D.Double}；{@link com.fablecode.ui.icon.IconName} 存放各图标的路径数据；
 * {@link com.fablecode.ui.icon.LucideIcon} 按指定尺寸与颜色绘制；
 * {@link com.fablecode.ui.icon.FableCodeIcons} 提供带缓存的工厂入口。</p>
 */
package com.fablecode.ui.icon;
