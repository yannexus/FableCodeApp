package com.fablecode.ui.icon;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 图标 markup 的解析守卫。
 *
 * <p>
 * 这里守的是「markup 里的每个属性都能被解出来」，而不是「图标节点非空」——
 * HB-024 就是这么漏过去的：{@code <line x1="6" .../>} 的四个坐标因为属性名带数字而全部没解析，
 * 图元退化成零长度线段（渲染成一个小圆点），而节点本身完全正常、测试也全绿。
 * </p>
 */
class LucideIconTest {

  /**
   * 每个图标的每个属性都必须被 {@link LucideIcon#ATTR} 匹配到。
   *
   * <p>
   * 用「markup 里 {@code =} 的个数」与「正则匹配次数」对比：任何属性名没被解析出来，两边就对不上。
   * </p>
   */
  @Test
  void everyAttributeIsParsed() {
    for (LucideIcon.Glyph glyph : LucideIcon.Glyph.values()) {
      String markup = glyph.markup();
      long equalsCount = markup.chars().filter(ch -> ch == '=').count();
      Matcher matcher = LucideIcon.ATTR.matcher(markup);
      long matched = 0;
      while (matcher.find()) {
        matched++;
      }
      assertEquals(equalsCount, matched, glyph + " has attributes that were not parsed: " + markup);
    }
  }

  /**
   * {@code <line>} 的 x1 / y1 / x2 / y2 是唯一带数字的属性名，单独钉一次。
   */
  @Test
  void lineCoordinatesAreParsed() {
    Map<String, String> attrs = new HashMap<>();
    Matcher matcher = LucideIcon.ATTR.matcher(LucideIcon.Glyph.GIT.markup());
    while (matcher.find()) {
      attrs.putIfAbsent(matcher.group(1), matcher.group(2));
    }
    assertEquals("6", attrs.get("x1"), "x1 was not parsed: " + attrs);
    assertEquals("3", attrs.get("y1"), "y1 was not parsed: " + attrs);
    assertEquals("6", attrs.get("x2"), "x2 was not parsed: " + attrs);
    assertEquals("15", attrs.get("y2"), "y2 was not parsed: " + attrs);
  }

  /**
   * 提问块头部的图标必须是完整的 Lucide {@code circle-help} 问号：弧线从左上钩到右上，
   * 再折回左下的竖笔，下方带句点。旧 markup 把 {@code M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3}
   * 误拆成「左上角一个点 + 一条大弧」，渲染出来像一枚带螺纹的硬币而不是问号，
   * 用户实测反馈「？图标明显是错的」；这里钉住正确形状防回归。
   */
  @Test
  void questionGlyphIsCircleHelp() {
    String markup = LucideIcon.Glyph.QUESTION.markup();
    assertTrue(markup.contains("<circle cx=\"12\" cy=\"12\" r=\"10\"/>"), markup);
    assertTrue(markup.contains("<path d=\"M9.09 9a3 3 0 0 1 5.83 1c0 2-3 3-3 3\"/>"), markup);
    assertTrue(markup.contains("<path d=\"M12 17h.01\"/>"), markup);
    assertFalse(markup.contains("a5 5 0"), "旧的大弧线仍在: " + markup);
  }
}
