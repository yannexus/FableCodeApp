/**
 * 首期 Markdown 子集解析（{@code docs/UI_DESIGN.md} §6.2）。
 *
 * <p>刻意不引入第三方 Markdown 库：首期只需要段落、标题、列表与围栏代码，外加行内
 * 代码与加粗；引入完整实现反而会带来 HTML 执行面、不可控的样式与额外依赖。
 * 解析结果是与渲染完全解耦的 sealed 数据模型，便于单测与后续替换。</p>
 */
package com.fablecode.ui.conversation.markdown;
